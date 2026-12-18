package kr.edu.phonepractice;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.InterfaceAddress;
import java.net.NetworkInterface;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.LinkedBlockingQueue;

/**
 * 교실용 사내 교환기(PBX). 선생님 폰에서 실행된다.
 * - TCP: 제어 메시지 (내선 등록, 걸기, 받기, 보류, 돌려주기, 당겨받기, 메모, 상황 카드, 평가, 미션)
 * - UDP: 음성 중계
 * - UDP 브로드캐스트: 학생 폰이 교환기를 자동으로 찾도록 1초마다 알림
 * 안드로이드 API를 쓰지 않으므로 일반 자바에서도 테스트할 수 있다.
 */
public class PbxServer {
    public static final int TCP_PORT = 47100;
    public static final int UDP_PORT = 47101;
    public static final int BEACON_PORT = 47102;
    public static final int RING_MS = 3000;       // 벨 한 번 주기 (1초 울림 + 2초 쉼)
    public static final long HOLD_LIMIT_MS = 30000;
    public static final int MISSION_COUNT = 8;

    public interface Logger { void log(String s); }

    public long ringTimeoutMs = 30000;
    private final String title;
    private Logger logger;
    private volatile boolean running;
    private ServerSocket serverSocket;
    private DatagramSocket udp;
    private DatagramSocket beaconSock;

    private final Map<Integer, Ext> exts = new TreeMap<>();
    private final Map<SocketAddress, Ext> byAddr = new HashMap<>();
    private final List<Call> calls = new ArrayList<>();
    private final Map<Integer, CallRec> recs = new LinkedHashMap<Integer, CallRec>() {
        @Override protected boolean removeEldestEntry(Map.Entry<Integer, CallRec> e) { return size() > 3000; }
    };
    private final List<String[]> roster = new ArrayList<>(); // name, group, ext
    private final List<Conn> conns = Collections.synchronizedList(new ArrayList<Conn>());
    private int nextCallId = 1;
    private int nextGroupId = 1;

    // 설정 (선생님이 바꿈)
    private String phoneType = "keyphone"; // keyphone | school | custom
    private String pickupCode = "";        // custom 전용
    private String xferMethod = "button";  // custom 전용: button | flash
    private int frontDesk = 100;           // 대표번호(0번)로 걸면 울리는 내선

    static class Ext {
        int num;
        String name = "";
        String group = "";
        boolean away;
        Conn conn;
        InetSocketAddress udpAddr;
        final List<Msg> pending = new ArrayList<>();
        // 통계
        int calls, ringSum, ringCount, xferTry, xferOk, evalCount, overHold;
        long maxHold;
        double evalSum;
        int mission = 1; // 지금 연습 중인 미션 (MISSION_COUNT+1 = 모두 통과)
        long lastFullMemoAt;
        boolean online() { return conn != null; }
        String label() { return num + " " + name; }
    }

    class Conn {
        final Socket sock;
        final LinkedBlockingQueue<String> queue = new LinkedBlockingQueue<>();
        Ext ext;
        volatile boolean closed;
        Conn(Socket s) { sock = s; }
        void send(Msg m) { if (!closed) queue.offer(m.encode()); }
        void close() {
            closed = true;
            queue.offer("");
            try { sock.close(); } catch (IOException ignored) { }
        }
        boolean isTeacher() {
            InetAddress a = sock.getInetAddress();
            return a != null && a.isLoopbackAddress();
        }
    }

    static class Call {
        int id;
        int a;          // 건 사람
        int b;          // 받는 사람
        boolean active; // false = 울리는 중
        int heldBy;     // 0 = 보류 아님
        long holdStart;
        String noteA = "";
        String noteB = "";
        long ringStart, answeredAt;
        long ringMs = -1;
        int group;      // 부서 동시 호출 묶음 (0 = 아님)
        boolean consult;   // 담당자에게 먼저 알리는 통화 (평가 제외)
        int pickedBy;
        boolean viaFrontDesk;
        final Map<Integer, Long> holdMax = new HashMap<>();
    }

    /** 끝난 통화 기록 (평가·미션 판정용). */
    static class CallRec {
        int id, a, b, xferBy, pickedBy;
        long start, end, dur, ringMs = -1;
        boolean frontDeskAnswered;
        final Map<Integer, Long> holdMax = new HashMap<>();
        final Map<Integer, Boolean> evaluated = new HashMap<>();
        final Map<Integer, Integer> bestScore = new HashMap<>(); // 평가 받은 사람 → 최고 점수
    }

    public PbxServer(String title) { this.title = title == null ? "교환기" : title; }

    public void setLogger(Logger l) { logger = l; }

    private void log(String s) { Logger l = logger; if (l != null) l.log(s); }

    public boolean isRunning() { return running; }

    public synchronized void start() throws IOException {
        if (running) return;
        serverSocket = new ServerSocket();
        serverSocket.setReuseAddress(true);
        serverSocket.bind(new InetSocketAddress(TCP_PORT));
        udp = new DatagramSocket(null);
        udp.setReuseAddress(true);
        udp.bind(new InetSocketAddress(UDP_PORT));
        beaconSock = new DatagramSocket();
        beaconSock.setBroadcast(true);
        running = true;
        thread("pbx-accept", this::acceptLoop);
        thread("pbx-udp", this::udpLoop);
        thread("pbx-beacon", this::beaconLoop);
        thread("pbx-timer", this::timerLoop);
        log("교환기 시작");
    }

    public void stop() {
        running = false;
        try { if (serverSocket != null) serverSocket.close(); } catch (IOException ignored) { }
        if (udp != null) udp.close();
        if (beaconSock != null) beaconSock.close();
        synchronized (conns) { for (Conn c : conns) c.close(); }
        log("교환기 종료");
    }

    private static void thread(String name, Runnable r) {
        Thread t = new Thread(r, name);
        t.setDaemon(true);
        t.start();
    }

    // ------------------------------------------------------------ 네트워크

    private void acceptLoop() {
        while (running) {
            try {
                Socket s = serverSocket.accept();
                s.setTcpNoDelay(true);
                s.setKeepAlive(true);
                Conn c = new Conn(s);
                conns.add(c);
                thread("pbx-w", () -> writerLoop(c));
                thread("pbx-r", () -> readerLoop(c));
            } catch (IOException e) {
                if (!running) return;
            }
        }
    }

    private void writerLoop(Conn c) {
        try {
            BufferedWriter w = new BufferedWriter(new OutputStreamWriter(c.sock.getOutputStream(), StandardCharsets.UTF_8));
            while (!c.closed) {
                String line = c.queue.take();
                if (c.closed) break;
                w.write(line);
                w.write('\n');
                if (c.queue.isEmpty()) w.flush();
            }
        } catch (Exception ignored) {
        } finally {
            c.close();
        }
    }

    private void readerLoop(Conn c) {
        try {
            BufferedReader r = new BufferedReader(new InputStreamReader(c.sock.getInputStream(), StandardCharsets.UTF_8));
            String line;
            while ((line = r.readLine()) != null) {
                if (line.isEmpty()) continue;
                Msg m = Msg.decode(line);
                if ("bye".equals(m.cmd)) break;
                synchronized (this) {
                    try { handle(c, m); } catch (Exception e) { log("오류: " + e); }
                }
            }
        } catch (IOException ignored) {
        } finally {
            synchronized (this) { disconnect(c); }
            conns.remove(c);
        }
    }

    private void udpLoop() {
        byte[] buf = new byte[4096];
        DatagramPacket p = new DatagramPacket(buf, buf.length);
        while (running) {
            try {
                p.setLength(buf.length);
                udp.receive(p);
                int len = p.getLength();
                if (len < 1) continue;
                SocketAddress from = p.getSocketAddress();
                byte type = buf[0];
                if (type == 'R') {
                    int num;
                    try { num = Integer.parseInt(new String(buf, 1, len - 1, StandardCharsets.UTF_8).trim()); }
                    catch (NumberFormatException e) { continue; }
                    synchronized (this) {
                        Ext e = exts.get(num);
                        if (e != null && e.online()) {
                            if (e.udpAddr != null && !e.udpAddr.equals(from)) byAddr.remove(e.udpAddr);
                            e.udpAddr = (InetSocketAddress) from;
                            byAddr.put(from, e);
                        }
                    }
                } else if (type == 'A') {
                    InetSocketAddress target = null;
                    synchronized (this) {
                        Ext e = byAddr.get(from);
                        if (e != null) {
                            Call c = talkingCall(e.num);
                            if (c != null) {
                                Ext peer = exts.get(other(c, e.num));
                                if (peer != null) target = peer.udpAddr;
                            }
                        }
                    }
                    if (target != null) {
                        byte[] copy = new byte[len];
                        System.arraycopy(buf, 0, copy, 0, len);
                        udp.send(new DatagramPacket(copy, len, target));
                    }
                }
            } catch (IOException e) {
                if (!running) return;
            }
        }
    }

    private void beaconLoop() {
        byte[] data = ("PBX\t" + title + "\t" + TCP_PORT).getBytes(StandardCharsets.UTF_8);
        while (running) {
            List<InetAddress> targets = new ArrayList<>();
            try { targets.add(InetAddress.getByName("255.255.255.255")); } catch (IOException ignored) { }
            try {
                for (NetworkInterface ni : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                    if (!ni.isUp() || ni.isLoopback()) continue;
                    for (InterfaceAddress ia : ni.getInterfaceAddresses()) {
                        if (ia.getBroadcast() != null) targets.add(ia.getBroadcast());
                    }
                }
            } catch (Exception ignored) { }
            for (InetAddress a : targets) {
                try { beaconSock.send(new DatagramPacket(data, data.length, a, BEACON_PORT)); } catch (Exception ignored) { }
            }
            sleep(1000);
        }
    }

    private void timerLoop() {
        while (running) {
            sleep(500);
            synchronized (this) {
                long now = System.currentTimeMillis();
                for (Call c : new ArrayList<>(calls)) {
                    if (calls.contains(c) && !c.active && now - c.ringStart > ringTimeoutMs) noAnswer(c);
                }
            }
        }
    }

    private static void sleep(long ms) {
        try { Thread.sleep(ms); } catch (InterruptedException ignored) { }
    }

    // ------------------------------------------------------------ 도우미

    private Ext ext(int n) { return exts.get(n); }

    private static int other(Call c, int n) { return c.a == n ? c.b : c.a; }

    private List<Call> callsOf(int n) {
        List<Call> out = new ArrayList<>();
        for (Call c : calls) if (c.a == n || c.b == n) out.add(c);
        return out;
    }

    /** ringing_out / ringing_in / active / held_by_me / held_by_peer */
    private static String status(Call c, int n) {
        if (!c.active) return c.a == n ? "ringing_out" : "ringing_in";
        if (c.heldBy == 0) return "active";
        return c.heldBy == n ? "held_by_me" : "held_by_peer";
    }

    private Call talkingCall(int n) {
        for (Call c : calls) if (c.active && c.heldBy == 0 && (c.a == n || c.b == n)) return c;
        return null;
    }

    private Call findStatus(int n, String st) {
        for (Call c : callsOf(n)) if (status(c, n).equals(st)) return c;
        return null;
    }

    /** 부서 동시 호출로 같은 사람에게 여러 통이 울릴 때, 건 쪽에서는 하나만 보이게. */
    private List<Call> visibleCallsOf(int n) {
        List<Call> out = new ArrayList<>();
        List<Integer> seenGroups = new ArrayList<>();
        for (Call c : callsOf(n)) {
            if (c.group != 0 && c.a == n) {
                if (seenGroups.contains(c.group)) continue;
                seenGroups.add(c.group);
            }
            out.add(c);
        }
        return out;
    }

    private Call newCall(int a, int b) {
        Call c = new Call();
        c.id = nextCallId++;
        c.a = a;
        c.b = b;
        c.ringStart = System.currentTimeMillis();
        calls.add(c);
        return c;
    }

    private void event(Ext e, String kind, String text) { event(e, kind, text, 0); }

    private void event(Ext e, String kind, String text, int ext) {
        if (e != null && e.conn != null) e.conn.send(new Msg("event").put("kind", kind).put("text", text).put("ext", ext));
    }

    private void deliver(Ext t, Msg m) {
        if (t == null) return;
        if (t.online()) t.conn.send(m); else t.pending.add(m);
    }

    private String label(int n) {
        Ext e = ext(n);
        return e == null ? String.valueOf(n) : e.label();
    }

    private boolean busy(int n) { return !callsOf(n).isEmpty(); }

    /** 걸 수 없는 이유. 자리 비움이어도 전화는 울린다 (동료가 당겨받을 수 있게). */
    private String unavailable(Ext t) {
        if (t == null) return "notfound";
        if (!t.online()) return "offline";
        if (busy(t.num)) return "busy";
        return null;
    }

    private static String reasonText(String r) {
        switch (r) {
            case "notfound": return "없는 내선번호입니다.";
            case "offline": return "전화기가 꺼져 있습니다(접속 안 됨).";
            case "away": return "자리에 안 계십니다(자리 비움).";
            case "busy": return "통화 중입니다.";
            case "nogroup": return "그 부서에 받을 수 있는 사람이 없습니다.";
            default: return r;
        }
    }

    private String dirState(Ext e) {
        if (!e.online()) return "offline";
        List<Call> cs = callsOf(e.num);
        for (Call c : cs) if (!c.active && c.b == e.num) return "ringing";
        if (!cs.isEmpty()) return "talking";
        if (e.away) return "away";
        return "idle";
    }

    private void pushState(int n) {
        Ext e = ext(n);
        if (e == null || !e.online()) return;
        List<String[]> rows = new ArrayList<>();
        for (Call c : visibleCallsOf(n)) {
            Ext p = ext(other(c, n));
            String note = c.a == n ? c.noteA : c.noteB;
            if (c.group != 0 && c.a == n && !c.active) note = "부서 전체에 울리는 중";
            rows.add(new String[]{
                    String.valueOf(c.id),
                    String.valueOf(other(c, n)),
                    p == null ? "" : p.name,
                    p == null ? "" : p.group,
                    status(c, n),
                    note,
                    c.consult ? "1" : "0"
            });
        }
        e.conn.send(new Msg("calls").put("list", Msg.encodeRows(rows)).put("away", e.away ? 1 : 0));
    }

    private void broadcastDir() {
        List<String[]> rows = new ArrayList<>();
        for (Ext e : exts.values()) rows.add(new String[]{String.valueOf(e.num), e.name, e.group, dirState(e)});
        Msg m = new Msg("dir").put("list", Msg.encodeRows(rows));
        for (Ext e : exts.values()) if (e.online()) e.conn.send(m);
    }

    private void changed(int... nums) {
        for (int n : nums) pushState(n);
        broadcastDir();
    }

    private void missed(Ext callee, Ext caller) {
        if (callee == null || caller == null) return;
        deliver(callee, new Msg("missed").put("from", caller.num).put("name", caller.name)
                .put("group", caller.group).put("time", System.currentTimeMillis()));
    }

    private Msg configMsg() {
        return new Msg("config").put("ptype", phoneType).put("pickup", pickupCode)
                .put("xfer", xferMethod).put("front", frontDesk);
    }

    private Msg rosterMsg() {
        List<String[]> rows = new ArrayList<>();
        for (String[] r : roster) {
            Ext e = exts.get(parseInt(r[2]));
            boolean taken = e != null && e.online();
            rows.add(new String[]{r[0], r[1], r[2], taken ? "1" : "0"});
        }
        return new Msg("roster").put("list", Msg.encodeRows(rows));
    }

    private static int parseInt(String s) {
        try { return Integer.parseInt(s.trim()); } catch (Exception e) { return 0; }
    }

    // ------------------------------------------------------------ 통화 종료와 기록

    /** 통화를 목록에서 빼고, 실제로 이어졌던 통화라면 양쪽에 결과를 보낸다. */
    private void closeCall(Call c, int endedBy, int xferBy) {
        calls.remove(c);
        long now = System.currentTimeMillis();
        if (c.heldBy != 0 && c.holdStart > 0) addHold(c, c.heldBy, now - c.holdStart);
        if (!c.active || c.consult) return;
        CallRec r = new CallRec();
        r.id = c.id;
        r.a = c.a;
        r.b = c.b;
        r.start = c.answeredAt;
        r.end = now;
        r.dur = now - c.answeredAt;
        r.ringMs = c.ringMs;
        r.xferBy = xferBy;
        r.pickedBy = c.pickedBy;
        r.frontDeskAnswered = c.viaFrontDesk;
        r.holdMax.putAll(c.holdMax);
        recs.put(r.id, r);
        for (int side : new int[]{c.a, c.b}) {
            Ext e = ext(side);
            if (e == null) continue;
            e.calls++;
            Long hm = c.holdMax.get(side);
            int peer = side == c.a ? c.b : c.a;
            Ext pe = ext(peer);
            Msg m = new Msg("result").put("id", c.id).put("peer", peer)
                    .put("peerName", pe == null ? "" : pe.name)
                    .put("role", side == c.a ? "out" : "in")
                    .put("dur", r.dur)
                    .put("rings", side == c.b && c.ringMs >= 0 ? rings(c.ringMs) : 0)
                    .put("hold", hm == null ? -1 : hm)
                    .put("xfer", xferBy == side ? 1 : 0)
                    .put("picked", c.pickedBy == side ? 1 : 0)
                    .put("endedBy", endedBy)
                    .put("mission", e.mission);
            if (e.online()) e.conn.send(m);
        }
    }

    private static int rings(long ms) { return (int) (ms / RING_MS) + 1; }

    private void addHold(Call c, int who, long ms) {
        Long old = c.holdMax.get(who);
        if (old == null || ms > old) c.holdMax.put(who, ms);
        Ext e = ext(who);
        if (e != null) {
            if (ms > e.maxHold) e.maxHold = ms;
            if (ms > HOLD_LIMIT_MS) e.overHold++;
        }
        c.holdStart = 0;
    }

    private void markAnswered(Call c, int answerer) {
        long now = System.currentTimeMillis();
        c.active = true;
        c.answeredAt = now;
        c.ringMs = now - c.ringStart;
        Ext e = ext(answerer);
        if (e != null && !c.consult) {
            e.ringSum += rings(c.ringMs);
            e.ringCount++;
        }
    }

    // ------------------------------------------------------------ 명령 처리

    private void handle(Conn c, Msg m) {
        if ("getroster".equals(m.cmd)) { c.send(rosterMsg()); c.send(configMsg()); return; }
        if (c.ext == null) {
            if ("hello".equals(m.cmd)) hello(c, m);
            return;
        }
        Ext x = c.ext;
        switch (m.cmd) {
            case "dial": dial(x, m.getInt("to", -1)); break;
            case "dialgroup": dialGroup(x, m.get("group")); break;
            case "answer": answer(x); break;
            case "hangup": hangup(x); break;
            case "hold": hold(x); break;
            case "resume": resume(x); break;
            case "xfer": blindXfer(x, m.getInt("to", 0)); break;
            case "xfergroup": xferGroup(x, m.get("group")); break;
            case "consult": consult(x, m.getInt("to", 0)); break;
            case "xfer_complete": xferComplete(x); break;
            case "xfer_cancel": xferCancel(x); break;
            case "pickup": pickup(x, m.getInt("ext", 0)); break;
            case "away": x.away = m.getBool("on"); changed(x.num); break;
            case "memo": memo(x, m.getInt("to", 0), m.get("text"), m.getBool("full")); break;
            case "card": card(x, m.getInt("to", 0), m.get("text")); break;
            case "recnotice": recNotice(x, m.getBool("on")); break;
            case "eval": eval(x, m); break;
            case "setmission": x.mission = Math.max(1, Math.min(MISSION_COUNT + 1, m.getInt("level", x.mission))); sendMission(x); break;
            case "roster_set": if (c.isTeacher()) rosterSet(m); break;
            case "config_set": if (c.isTeacher()) configSet(m); break;
            case "stats": if (c.isTeacher()) c.send(statsMsg()); break;
            default: break;
        }
    }

    private void hello(Conn c, Msg m) {
        String name = m.get("name").trim();
        String group = m.get("group").trim();
        if (name.isEmpty()) name = "이름없음";
        if (group.isEmpty()) group = "영업부";
        int want = m.getInt("want", 0);
        for (String[] r : roster) {
            if (r[0].equals(name)) { group = r[1]; want = parseInt(r[2]); break; }
        }
        Ext e = null;
        if (want > 0) {
            Ext ex = exts.get(want);
            if (ex == null) {
                e = new Ext();
                e.num = want;
                exts.put(want, e);
            } else if (!ex.online()) {
                e = ex;
            } else if (ex.name.equals(name) && ex.conn != c) {
                // 와이파이가 끊겼다 다시 붙은 같은 사람: 예전 연결을 정리하고 같은 번호를 준다.
                disconnect(ex.conn);
                e = ex;
            }
        }
        if (e == null) {
            for (Ext ex : exts.values()) {
                if (!ex.online() && ex.name.equals(name) && ex.group.equals(group)) { e = ex; break; }
            }
        }
        if (e == null) {
            int n = 101;
            while (exts.containsKey(n) || rosterHasExt(n)) n++;
            e = new Ext();
            e.num = n;
            exts.put(n, e);
        }
        e.name = name;
        e.group = group;
        e.away = false;
        e.conn = c;
        c.ext = e;
        c.send(new Msg("welcome").put("ext", e.num).put("name", e.name).put("group", e.group)
                .put("title", title).put("teacher", c.isTeacher() ? 1 : 0));
        c.send(configMsg());
        sendMission(e);
        for (Msg p : e.pending) c.send(p);
        e.pending.clear();
        log(e.label() + " (" + e.group + ") 접속");
        changed(e.num);
        broadcastRoster();
    }

    private boolean rosterHasExt(int n) {
        for (String[] r : roster) if (parseInt(r[2]) == n) return true;
        return false;
    }

    private void broadcastRoster() {
        Msg m = rosterMsg();
        synchronized (conns) { for (Conn c : conns) if (c.ext == null || c.isTeacher()) c.send(m); }
    }

    private void sendMission(Ext e) {
        if (e.online()) e.conn.send(new Msg("mission").put("level", e.mission));
    }

    private void disconnect(Conn c) {
        Ext e = c.ext;
        c.close();
        if (e == null || e.conn != c) return;
        for (Call call : callsOf(e.num)) {
            if (!calls.contains(call)) continue;
            int o = other(call, e.num);
            if (call.group != 0 && !call.active) {
                calls.remove(call);
                pushState(o);
                continue;
            }
            closeCall(call, e.num, 0);
            event(ext(o), "ended", label(e.num) + " 님의 연결이 끊어졌습니다.");
            pushState(o);
        }
        e.conn = null;
        if (e.udpAddr != null) byAddr.remove(e.udpAddr);
        e.udpAddr = null;
        log(e.label() + " 접속 종료");
        broadcastDir();
        broadcastRoster();
    }

    private boolean canStartCall(Ext x) {
        for (Call c : callsOf(x.num)) {
            if (!status(c, x.num).equals("held_by_me")) {
                event(x, "info", "이미 통화 중입니다. 새로 걸려면 먼저 [보류]나 [돌려주기]를 누르세요.");
                return false;
            }
        }
        return true;
    }

    private void dial(Ext x, int to) {
        if (!canStartCall(x)) return;
        boolean viaFront = false;
        if (to == 0) {
            to = frontDesk;
            viaFront = true;
            if (to == x.num) { event(x, "fail", "대표번호 담당이 나 자신입니다."); return; }
        }
        if (to == x.num) { event(x, "fail", "자기 자신에게는 걸 수 없습니다."); return; }
        Ext t = ext(to);
        String r = unavailable(t);
        if (r != null) {
            String who = viaFront ? "대표번호" : (t == null ? String.valueOf(to) : t.label());
            boolean memoOk = !r.equals("notfound");
            event(x, r.equals("busy") ? "busy" : (memoOk ? "away" : "fail"), who + ": " + reasonText(r), memoOk ? to : 0);
            if (r.equals("away") || r.equals("busy")) missed(t, x);
            return;
        }
        Call c = newCall(x.num, to);
        if (t.away) c.noteB = "자리 비움 중 · 동료가 당겨받을 수 있어요";
        if (viaFront) {
            c.viaFrontDesk = true;
            c.noteB = "대표번호로 걸려 온 전화";
            c.noteA = "대표번호 연결 중";
        }
        changed(x.num, to);
    }

    /** 부서 전체 호출: 그 부서에서 받을 수 있는 전화기가 모두 울린다. */
    private void dialGroup(Ext x, String group) {
        if (!canStartCall(x)) return;
        if (!ringGroup(x.num, group, x.name + " 님이 부서로 건 전화", "", 0)) {
            event(x, "fail", group + ": " + reasonText("nogroup"));
            return;
        }
        changed(x.num);
    }

    private boolean ringGroup(int caller, String group, String noteB, String noteA, int skip) {
        List<Ext> members = new ArrayList<>();
        for (Ext e : exts.values()) {
            if (e.group.equals(group) && e.num != caller && e.num != skip && !e.away && unavailable(e) == null) members.add(e);
        }
        if (members.isEmpty()) return false;
        int g = nextGroupId++;
        for (Ext e : members) {
            Call c = newCall(caller, e.num);
            c.group = g;
            c.noteB = noteB;
            c.noteA = noteA;
            pushState(e.num);
        }
        return true;
    }

    private void removeGroupSiblings(Call keep) {
        if (keep.group == 0) return;
        for (Call s : new ArrayList<>(calls)) {
            if (s != keep && s.group == keep.group) {
                calls.remove(s);
                pushState(s.b);
            }
        }
        keep.group = 0;
    }

    private void answer(Ext x) {
        Call c = findStatus(x.num, "ringing_in");
        if (c == null) { event(x, "info", "받을 전화가 없습니다."); return; }
        Call talking = talkingCall(x.num);
        if (talking != null) { talking.heldBy = x.num; talking.holdStart = System.currentTimeMillis(); }
        removeGroupSiblings(c);
        markAnswered(c, x.num);
        if (c.noteA.endsWith("연결하는 중")) c.noteA = c.noteA.replace("연결하는 중", "연결됨");
        changed(c.a, c.b);
    }

    private void hangup(Ext x) {
        String[] order = {"active", "ringing_out", "ringing_in", "held_by_peer", "held_by_me"};
        Call f = null;
        for (String st : order) { f = findStatus(x.num, st); if (f != null) break; }
        if (f == null) return;
        int o = other(f, x.num);
        Ext oe = ext(o);
        if (!f.active) {
            if (f.a == x.num) {
                // 건 쪽이 끊음: 부서 호출이면 모두 취소
                List<Integer> notify = new ArrayList<>();
                for (Call s : new ArrayList<>(calls)) {
                    if (s == f || (f.group != 0 && s.group == f.group)) {
                        calls.remove(s);
                        notify.add(s.b);
                    }
                }
                if (f.group == 0) {
                    event(oe, "ended", label(x.num) + " 님이 전화를 끊었습니다(부재중 전화).");
                    missed(oe, x);
                }
                for (int n : notify) pushState(n);
                changed(x.num);
                return;
            } else {
                calls.remove(f);
                if (f.group != 0) { changed(x.num); return; }
                event(oe, "rejected", label(x.num) + " 님이 전화를 받지 않았습니다.", x.num);
            }
        } else {
            closeCall(f, x.num, 0);
            event(oe, "ended", "상대방(" + label(x.num) + ")이 전화를 끊었습니다.");
        }
        changed(x.num, o);
    }

    private void hold(Ext x) {
        Call c = talkingCall(x.num);
        if (c == null) { event(x, "info", "보류할 통화가 없습니다."); return; }
        c.heldBy = x.num;
        c.holdStart = System.currentTimeMillis();
        changed(c.a, c.b);
    }

    private void resume(Ext x) {
        Call c = findStatus(x.num, "held_by_me");
        if (c == null) { event(x, "info", "보류 중인 통화가 없습니다."); return; }
        Call talking = talkingCall(x.num);
        if (talking != null) {
            talking.heldBy = x.num;
            talking.holdStart = System.currentTimeMillis();
            pushState(other(talking, x.num));
        }
        long now = System.currentTimeMillis();
        if (c.holdStart > 0) {
            long held = now - c.holdStart;
            addHold(c, x.num, held);
            if (held > HOLD_LIMIT_MS) event(x, "holdlong", "보류가 " + (held / 1000) + "초였어요. 30초가 넘으면 중간에 한 번 안내해 주세요.");
        }
        c.heldBy = 0;
        changed(c.a, c.b);
    }

    /** 돌려줄 고객 통화 찾기: 지금 말하는 통화 또는 (다른 통화가 없을 때) 내가 보류한 통화. */
    private Call customerCall(Ext x) {
        Call c = talkingCall(x.num);
        if (c != null && callsOf(x.num).size() == 1) return c;
        Call held = findStatus(x.num, "held_by_me");
        if (held != null && callsOf(x.num).size() == 1) return held;
        return null;
    }

    private void blindXfer(Ext x, int to) {
        Call c = customerCall(x);
        if (c == null) {
            event(x, "info", callsOf(x.num).size() > 1 ? "담당자와 통화 중이면 [넘겨주기 완료]를 누르세요." : "돌려줄 통화가 없습니다.");
            return;
        }
        x.xferTry++;
        int y = other(c, x.num);
        if (to == 0) to = frontDesk;
        if (to == x.num || to == y) { event(x, "fail", "그 번호로는 돌려줄 수 없습니다."); return; }
        Ext t = ext(to);
        String r = unavailable(t);
        if (r != null) {
            event(x, "fail", "돌려주기 실패 - " + (t == null ? String.valueOf(to) : t.label()) + ": "
                    + reasonText(r) + " 통화는 그대로 유지됩니다.");
            return;
        }
        if (c.heldBy != 0) c.heldBy = 0;
        closeCall(c, x.num, x.num);
        x.xferOk++;
        Call n = newCall(y, to);
        n.noteA = x.name + " 님이 " + t.label() + "(으)로 연결하는 중";
        n.noteB = x.name + " 님이 돌려준 전화";
        event(x, "transferred", label(y) + " 님 전화를 " + t.label() + "(으)로 돌려드렸습니다.");
        changed(x.num, y, to);
    }

    private void xferGroup(Ext x, String group) {
        Call c = customerCall(x);
        if (c == null) { event(x, "info", "돌려줄 통화가 없습니다."); return; }
        x.xferTry++;
        int y = other(c, x.num);
        List<Ext> members = new ArrayList<>();
        for (Ext e : exts.values()) {
            if (e.group.equals(group) && e.num != x.num && e.num != y && !e.away && unavailable(e) == null) members.add(e);
        }
        if (members.isEmpty()) {
            event(x, "fail", "돌려주기 실패 - " + group + ": " + reasonText("nogroup") + " 통화는 그대로 유지됩니다.");
            return;
        }
        closeCall(c, x.num, x.num);
        x.xferOk++;
        ringGroup(y, group, x.name + " 님이 " + group + "(으)로 돌려준 전화", "", x.num);
        event(x, "transferred", label(y) + " 님 전화를 " + group + "(으)로 돌려드렸습니다.");
        changed(x.num, y);
    }

    private void consult(Ext x, int to) {
        Call talking = talkingCall(x.num);
        Call held = findStatus(x.num, "held_by_me");
        if (talking == null && held == null) { event(x, "info", "돌려줄 통화가 없습니다."); return; }
        if (to == 0) to = frontDesk;
        Ext t = ext(to);
        String r = unavailable(t);
        int customer = talking != null ? other(talking, x.num) : other(held, x.num);
        if (to == x.num || to == customer) r = "self";
        x.xferTry++;
        if (r != null) {
            event(x, "fail", "돌려주기 실패 - " + (t == null ? String.valueOf(to) : t.label()) + ": "
                    + (r.equals("self") ? "그 번호로는 돌려줄 수 없습니다." : reasonText(r)) + " 통화는 그대로 유지됩니다.");
            return;
        }
        if (talking != null) { talking.heldBy = x.num; talking.holdStart = System.currentTimeMillis(); }
        Call n = newCall(x.num, to);
        n.consult = true;
        n.noteA = "담당자 연결 중 (보류: " + label(customer) + ")";
        n.noteB = x.name + " 님이 전화를 넘겨주려고 합니다";
        changed(x.num, to, customer);
    }

    private void xferComplete(Ext x) {
        Call held = findStatus(x.num, "held_by_me");
        Call cur = findStatus(x.num, "active");
        if (cur == null) cur = findStatus(x.num, "ringing_out");
        if (held == null || cur == null) {
            event(x, "info", "먼저 [돌려주기]로 담당자에게 전화를 거세요.");
            return;
        }
        int y = other(held, x.num);
        int z = other(cur, x.num);
        held.heldBy = 0;
        closeCall(held, x.num, x.num);
        calls.remove(cur);
        x.xferOk++;
        Call n = newCall(y, z);
        if (cur.active) markAnswered(n, z);
        n.noteA = x.name + " 님이 연결해 준 전화";
        n.noteB = x.name + " 님이 연결해 준 전화";
        event(x, "transferred", label(y) + " 님 전화를 " + label(z) + "(으)로 넘겨드렸습니다.");
        event(ext(z), "info", label(y) + " 님과 연결되었습니다.");
        changed(x.num, y, z);
    }

    /** 담당자 통화를 끊고 고객에게 돌아간다. */
    private void xferCancel(Ext x) {
        Call held = findStatus(x.num, "held_by_me");
        if (held == null) { event(x, "info", "보류 중인 고객 통화가 없습니다."); return; }
        for (Call c : callsOf(x.num)) {
            if (c == held) continue;
            int o = other(c, x.num);
            calls.remove(c);
            event(ext(o), "ended", label(x.num) + " 님이 연결을 취소했습니다.");
            pushState(o);
        }
        resume(x);
    }

    private void pickup(Ext x, int target) {
        for (Call c : callsOf(x.num)) {
            if (!status(c, x.num).equals("held_by_me")) {
                event(x, "info", "통화 중에는 당겨받을 수 없습니다.");
                return;
            }
        }
        Call found = null;
        for (Call c : calls) {
            if (c.active || c.b == x.num || c.a == x.num) continue;
            Ext b = ext(c.b);
            if (b == null) continue;
            boolean match = target > 0 ? c.b == target : b.group.equals(x.group);
            if (match && (found == null || c.ringStart < found.ringStart)) found = c;
        }
        if (found == null) {
            event(x, "fail", target > 0 ? target + "번에 울리는 전화가 없습니다."
                    : "같은 부서(" + x.group + ")에 울리는 전화가 없습니다.");
            return;
        }
        int old = found.b;
        removeGroupSiblings(found);
        found.b = x.num;
        found.pickedBy = x.num;
        markAnswered(found, x.num);
        found.noteB = label(old) + " 자리 전화를 당겨받음";
        found.noteA = x.name + " 님이 대신 받았습니다";
        event(ext(old), "pickedup", x.label() + " 님이 내 전화를 당겨받았습니다.");
        changed(old, found.a, x.num);
    }

    private void noAnswer(Call c) {
        if (c.group != 0) {
            for (Call s : new ArrayList<>(calls)) {
                if (s != c && s.group == c.group) { calls.remove(s); pushState(s.b); }
            }
        }
        calls.remove(c);
        Ext caller = ext(c.a);
        Ext callee = ext(c.b);
        if (c.group != 0) {
            event(caller, "noanswer", "부서에서 아무도 전화를 받지 않습니다.", 0);
        } else {
            event(caller, "noanswer", label(c.b) + " 님이 전화를 받지 않습니다.", c.b);
            event(callee, "info", label(c.a) + " 님의 전화를 놓쳤습니다.");
            missed(callee, caller);
        }
        changed(c.a, c.b);
    }

    private void memo(Ext x, int to, String text, boolean full) {
        Ext t = ext(to);
        if (t == null) { event(x, "fail", to + "번은 없는 내선번호입니다."); return; }
        if (full) x.lastFullMemoAt = System.currentTimeMillis();
        deliver(t, new Msg("memo").put("from", x.num).put("name", x.name).put("text", text)
                .put("time", System.currentTimeMillis()));
        event(x, "info", t.label() + " 님께 메모를 전달했습니다.");
        if (full) checkMemoMission(x);
    }

    private void card(Ext x, int to, String text) {
        Msg m = new Msg("card").put("from", x.name).put("text", text);
        if (to == 0) {
            for (Ext e : exts.values()) if (e != x && e.online()) e.conn.send(m);
            event(x, "info", "모든 전화기에 상황 카드를 보냈습니다.");
        } else {
            Ext t = ext(to);
            if (t == null) { event(x, "fail", to + "번은 없는 내선번호입니다."); return; }
            deliver(t, m);
            event(x, "info", t.label() + " 님께 상황 카드를 보냈습니다.");
        }
    }

    private void recNotice(Ext x, boolean on) {
        Call c = talkingCall(x.num);
        if (c == null) return;
        event(ext(other(c, x.num)), "recnotice",
                on ? "상대방(" + x.label() + ")이 통화 녹음을 시작했습니다." : "상대방이 녹음을 멈췄습니다.");
    }

    // ------------------------------------------------------------ 평가와 미션

    private void eval(Ext x, Msg m) {
        int id = m.getInt("id", 0);
        int to = m.getInt("to", 0);
        CallRec r = recs.get(id);
        Ext t = ext(to);
        if (t == null || r == null) return;
        if (!((r.a == x.num && r.b == to) || (r.b == x.num && r.a == to) || r.xferBy == to)) return;
        if (Boolean.TRUE.equals(r.evaluated.get(x.num * 10000 + to))) return;
        r.evaluated.put(x.num * 10000 + to, true);
        int score = Math.max(1, Math.min(5, m.getInt("score", 3)));
        t.evalSum += score;
        t.evalCount++;
        Integer best = r.bestScore.get(to);
        if (best == null || score > best) r.bestScore.put(to, score);
        deliver(t, new Msg("evaluated").put("id", id).put("from", x.name).put("score", score)
                .put("checks", m.get("checks")).put("comment", m.get("comment")));
        checkMission(t, r, score);
    }

    /** 미션 판정. 상대 평가 4점 이상 + 미션별 조건. */
    private void checkMission(Ext t, CallRec r, int score) {
        if (t.mission > MISSION_COUNT || score < 4) return;
        boolean ok;
        switch (t.mission) {
            case 1: ok = r.b == t.num && r.ringMs >= 0 && rings(r.ringMs) <= 3 && r.pickedBy != t.num; break;
            case 2: ok = r.a == t.num; break;
            case 3: ok = t.lastFullMemoAt >= r.start && t.lastFullMemoAt <= r.end + 180000; break;
            case 4: { Long h = r.holdMax.get(t.num); ok = h != null && h <= HOLD_LIMIT_MS; break; }
            case 5: ok = r.xferBy == t.num; break;
            case 6: ok = r.pickedBy == t.num; break;
            case 7: ok = r.frontDeskAnswered && r.b == t.num && r.xferBy == t.num; break;
            case 8: ok = r.dur >= 60000; break;
            default: ok = false;
        }
        if (ok) passMission(t);
    }

    /** 메모 미션: 평가를 먼저 받고 메모를 나중에 보낸 경우. */
    private void checkMemoMission(Ext x) {
        if (x.mission != 3) return;
        long now = System.currentTimeMillis();
        for (CallRec r : recs.values()) {
            Integer best = r.bestScore.get(x.num);
            if ((r.a == x.num || r.b == x.num) && now - r.end < 180000 && best != null && best >= 4) {
                passMission(x);
                return;
            }
        }
    }

    private void passMission(Ext t) {
        int passed = t.mission;
        t.mission++;
        sendMission(t);
        event(t, "mission", "미션 " + passed + " 통과! " + (t.mission > MISSION_COUNT ? "모든 미션을 마쳤어요." : "다음 미션이 열렸어요."));
    }

    // ------------------------------------------------------------ 선생님 설정

    private void rosterSet(Msg m) {
        roster.clear();
        for (String[] r : Msg.decodeRows(m.get("list"))) {
            if (r.length >= 3 && !r[0].trim().isEmpty()) roster.add(new String[]{r[0].trim(), r[1].trim(), r[2].trim()});
        }
        broadcastRoster();
    }

    private void configSet(Msg m) {
        String pt = m.get("ptype");
        if (pt.equals("keyphone") || pt.equals("school") || pt.equals("custom")) phoneType = pt;
        pickupCode = m.get("pickup");
        String xm = m.get("xfer");
        xferMethod = xm.equals("flash") ? "flash" : "button";
        int fd = m.getInt("front", frontDesk);
        if (fd > 0) frontDesk = fd;
        Msg cm = configMsg();
        synchronized (conns) { for (Conn c : conns) c.send(cm); }
    }

    private Msg statsMsg() {
        List<String[]> rows = new ArrayList<>();
        for (Ext e : exts.values()) {
            rows.add(new String[]{
                    String.valueOf(e.num), e.name, e.group,
                    String.valueOf(e.calls),
                    e.ringCount == 0 ? "" : String.format(java.util.Locale.US, "%.1f", e.ringSum / (double) e.ringCount),
                    e.maxHold == 0 ? "" : String.valueOf(e.maxHold / 1000),
                    e.xferOk + "/" + e.xferTry,
                    e.evalCount == 0 ? "" : String.format(java.util.Locale.US, "%.1f", e.evalSum / e.evalCount),
                    String.valueOf(Math.min(e.mission, MISSION_COUNT + 1)),
                    e.online() ? "1" : "0",
                    String.valueOf(e.overHold)
            });
        }
        return new Msg("stats").put("list", Msg.encodeRows(rows));
    }

    // 테스트용
    synchronized int callCount() { return calls.size(); }
}
