package kr.edu.phonepractice;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** 학생 전화기: 교환기와 연결하고 상태를 들고 있는다. 끊기면 같은 내선으로 다시 붙는다. */
public class PhoneClient {

    public static class CallInfo {
        public int id, peer;
        public String peerName, peerGroup, status, note;
        public boolean consult;
    }

    public static class DirEntry {
        public int num;
        public String name, group, state;
    }

    public static class RosterEntry {
        public String name, group;
        public int ext;
        public boolean taken;
    }

    public static class InboxItem {
        public String kind; // memo | missed | eval
        public int from;
        public String name, text;
        public long time;
        public boolean read;
    }

    /** 통화가 끝났을 때 교환기가 보내 주는 측정 결과. */
    public static class Result {
        public int id, peer, rings, endedBy, mission;
        public String peerName, role;
        public long dur, hold;
        public boolean xfer, picked;
        public int evalScore = -1;
        public String evalComment = "", evalFrom = "";
    }

    public interface Listener {
        void onUpdate();
        void onEvent(String kind, String text, int ext);
        void onCard(String from, String text);
        void onInbox(InboxItem item);
        void onResult(Result r);
        void onEvaluated(Result r);
        void onDisconnected(String why);
    }

    /** 시작 화면용: 명단·접속 결과만 받는다. */
    public interface LoginListener {
        void onRoster(List<RosterEntry> roster);
        void onWelcome();
        void onFail(String why);
    }

    private final Context ctx;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService sendExec = Executors.newSingleThreadExecutor();
    private volatile Listener listener;
    private volatile LoginListener loginListener;

    public String host = "";
    public int myExt;
    public String myName = "", myGroup = "", title = "";
    public boolean connected, away, teacher, reconnecting;
    public List<CallInfo> calls = new ArrayList<>();
    public List<DirEntry> dir = new ArrayList<>();
    public List<RosterEntry> roster = new ArrayList<>();
    public final List<InboxItem> inbox = new ArrayList<>();
    public final List<Result> results = new ArrayList<>();
    public List<String[]> stats = new ArrayList<>();
    public String lastCard = "";
    public int mission = 1;
    // 교환기 설정
    public String phoneType = "keyphone", pickupCode = "", xferMethod = "button";
    public int frontDesk = 100;
    public boolean muted;

    private Socket sock;
    private BufferedWriter out;
    private DatagramSocket udp;
    public AudioEngine audio;
    public final Sounds sounds;
    private volatile boolean closing;
    private String loginName, loginGroup;
    private int loginWant;
    private boolean everWelcomed;

    public PhoneClient(Context ctx) {
        this.ctx = ctx.getApplicationContext();
        this.sounds = new Sounds(this.ctx);
    }

    public void setListener(Listener l) { listener = l; }
    public void setLoginListener(LoginListener l) { loginListener = l; }

    /** 교환기에 붙어서 명단을 받는다. 접속(hello)은 login()에서. */
    public void connect(String host) {
        this.host = host;
        Thread t = new Thread(() -> runConnection(false), "client-net");
        t.setDaemon(true);
        t.start();
    }

    public void login(String name, String group, int want) {
        loginName = name;
        loginGroup = group;
        loginWant = want;
        send(new Msg("hello").put("name", name).put("group", group).put("want", want));
    }

    private void runConnection(boolean isReconnect) {
        try {
            Socket s = new Socket();
            s.connect(new InetSocketAddress(host, PbxServer.TCP_PORT), 5000);
            s.setTcpNoDelay(true);
            s.setKeepAlive(true);
            sock = s;
            out = new BufferedWriter(new OutputStreamWriter(s.getOutputStream(), StandardCharsets.UTF_8));
            if (isReconnect && loginName != null) {
                send(new Msg("hello").put("name", loginName).put("group", loginGroup).put("want", myExt > 0 ? myExt : loginWant));
            } else {
                send(new Msg("getroster"));
            }
            BufferedReader r = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8));
            String line;
            while ((line = r.readLine()) != null) {
                if (line.isEmpty()) continue;
                Msg m = Msg.decode(line);
                main.post(() -> handle(m));
            }
            lost("교환기와 연결이 끊어졌습니다.");
        } catch (IOException e) {
            lost("교환기에 연결할 수 없습니다 (" + host + "). 같은 와이파이인지 확인하세요.");
        }
    }

    /** 연결이 끊기면: 이미 접속했던 전화기는 자동으로 다시 붙는다. */
    private void lost(String why) {
        if (closing) return;
        out = null;
        main.post(() -> {
            connected = false;
            calls = new ArrayList<>();
            updateMedia();
            if (everWelcomed) {
                reconnecting = true;
                Listener l = listener;
                if (l != null) l.onUpdate();
                main.postDelayed(() -> {
                    if (closing) return;
                    Thread t = new Thread(() -> runConnection(true), "client-reconnect");
                    t.setDaemon(true);
                    t.start();
                }, 2000);
            } else {
                LoginListener ll = loginListener;
                if (ll != null) ll.onFail(why);
                Listener l = listener;
                if (l != null) l.onDisconnected(why);
            }
        });
    }

    public void send(Msg m) {
        final String line = m.encode();
        sendExec.execute(() -> {
            try {
                BufferedWriter w = out;
                if (w == null) return;
                w.write(line);
                w.write('\n');
                w.flush();
            } catch (IOException ignored) { }
        });
    }

    private void handle(Msg m) {
        Listener l = listener;
        switch (m.cmd) {
            case "roster": {
                List<RosterEntry> list = new ArrayList<>();
                for (String[] r : Msg.decodeRows(m.get("list"))) {
                    if (r.length < 4) continue;
                    RosterEntry e = new RosterEntry();
                    e.name = r[0];
                    e.group = r[1];
                    e.ext = parse(r[2]);
                    e.taken = "1".equals(r[3]);
                    list.add(e);
                }
                roster = list;
                LoginListener ll = loginListener;
                if (ll != null) ll.onRoster(list);
                break;
            }
            case "welcome":
                myExt = m.getInt("ext", 0);
                myName = m.get("name");
                myGroup = m.get("group");
                title = m.get("title");
                teacher = m.getBool("teacher");
                connected = true;
                reconnecting = false;
                everWelcomed = true;
                startUdp();
                LoginListener ll = loginListener;
                if (ll != null) ll.onWelcome();
                break;
            case "config":
                phoneType = m.get("ptype").isEmpty() ? "keyphone" : m.get("ptype");
                pickupCode = m.get("pickup");
                xferMethod = m.get("xfer").isEmpty() ? "button" : m.get("xfer");
                frontDesk = m.getInt("front", 100);
                break;
            case "mission":
                mission = m.getInt("level", 1);
                break;
            case "calls": {
                List<CallInfo> list = new ArrayList<>();
                for (String[] r : Msg.decodeRows(m.get("list"))) {
                    if (r.length < 6) continue;
                    CallInfo c = new CallInfo();
                    c.id = parse(r[0]);
                    c.peer = parse(r[1]);
                    c.peerName = r[2];
                    c.peerGroup = r[3];
                    c.status = r[4];
                    c.note = r[5];
                    c.consult = r.length > 6 && "1".equals(r[6]);
                    list.add(c);
                }
                calls = list;
                away = m.getBool("away");
                updateMedia();
                break;
            }
            case "dir": {
                List<DirEntry> list = new ArrayList<>();
                for (String[] r : Msg.decodeRows(m.get("list"))) {
                    if (r.length < 4) continue;
                    DirEntry d = new DirEntry();
                    d.num = parse(r[0]);
                    d.name = r[1];
                    d.group = r[2];
                    d.state = r[3];
                    list.add(d);
                }
                dir = list;
                break;
            }
            case "event": {
                String kind = m.get("kind");
                if (kind.equals("busy") || kind.equals("away") || kind.equals("noanswer")
                        || kind.equals("fail") || kind.equals("rejected")) sounds.busy();
                else if (kind.equals("ended") || kind.equals("transferred") || kind.equals("pickedup")) sounds.hangupBeep();
                else if (kind.equals("mission")) sounds.notifyBeep();
                if (l != null) l.onEvent(kind, m.get("text"), m.getInt("ext", 0));
                break;
            }
            case "missed":
            case "memo": {
                InboxItem it = new InboxItem();
                it.kind = m.cmd;
                it.from = m.getInt("from", 0);
                it.name = m.get("name");
                it.text = m.get("text");
                it.time = m.getLong("time", System.currentTimeMillis());
                inbox.add(0, it);
                sounds.notifyBeep();
                if (l != null) l.onInbox(it);
                break;
            }
            case "card":
                lastCard = m.get("text");
                sounds.notifyBeep();
                if (l != null) l.onCard(m.get("from"), m.get("text"));
                break;
            case "result": {
                Result r = new Result();
                r.id = m.getInt("id", 0);
                r.peer = m.getInt("peer", 0);
                r.peerName = m.get("peerName");
                r.role = m.get("role");
                r.dur = m.getLong("dur", 0);
                r.rings = m.getInt("rings", 0);
                r.hold = m.getLong("hold", -1);
                r.xfer = m.getBool("xfer");
                r.picked = m.getBool("picked");
                r.endedBy = m.getInt("endedBy", 0);
                r.mission = m.getInt("mission", mission);
                results.add(0, r);
                if (l != null) l.onResult(r);
                break;
            }
            case "evaluated": {
                int id = m.getInt("id", 0);
                Result r = null;
                for (Result x : results) if (x.id == id) { r = x; break; }
                if (r == null) { r = new Result(); r.id = id; r.peerName = m.get("from"); results.add(0, r); }
                r.evalScore = m.getInt("score", 0);
                r.evalComment = m.get("comment");
                r.evalFrom = m.get("from");
                InboxItem it = new InboxItem();
                it.kind = "eval";
                it.name = m.get("from");
                it.text = "★" + r.evalScore + "  " + r.evalComment;
                it.time = System.currentTimeMillis();
                inbox.add(0, it);
                if (l != null) l.onEvaluated(r);
                break;
            }
            case "stats":
                stats = Msg.decodeRows(m.get("list"));
                break;
            default:
                break;
        }
        if (l != null) l.onUpdate();
    }

    private static int parse(String s) {
        try { return Integer.parseInt(s.trim()); } catch (Exception e) { return 0; }
    }

    private void startUdp() {
        if (udp != null && !udp.isClosed()) return;
        try {
            udp = new DatagramSocket();
            InetAddress srv = sock.getInetAddress();
            audio = new AudioEngine(ctx, udp, srv);
            audio.setMuted(muted);
            Thread t = new Thread(() -> {
                while (!closing && !udp.isClosed()) {
                    try {
                        byte[] reg = ("R" + myExt).getBytes(StandardCharsets.UTF_8);
                        InetAddress target = sock != null ? sock.getInetAddress() : srv;
                        udp.send(new DatagramPacket(reg, reg.length, target, PbxServer.UDP_PORT));
                    } catch (IOException ignored) { }
                    try { Thread.sleep(2000); } catch (InterruptedException ignored) { }
                }
            }, "client-reg");
            t.setDaemon(true);
            t.start();
        } catch (IOException ignored) { }
    }

    public CallInfo find(String status) {
        for (CallInfo c : calls) if (c.status.equals(status)) return c;
        return null;
    }

    public boolean idle() { return calls.isEmpty(); }

    public void setMuted(boolean m) {
        muted = m;
        if (audio != null) audio.setMuted(m);
    }

    /** 통화 상태에 맞춰 음성/벨소리/연결음을 바꾼다. */
    private void updateMedia() {
        CallInfo active = find("active");
        CallInfo heldPeer = find("held_by_peer");
        CallInfo ringIn = find("ringing_in");
        CallInfo ringOut = find("ringing_out");
        if (audio != null) {
            if (active != null) audio.setMode(AudioEngine.MODE_TALK);
            else if (heldPeer != null) audio.setMode(AudioEngine.MODE_HOLD_MUSIC);
            else audio.setMode(AudioEngine.MODE_NONE);
            if (active == null && audio.isRecording()) {
                java.io.File f = audio.stopRecording();
                Listener l = listener;
                if (l != null && f != null) l.onEvent("info", "녹음이 저장되었습니다: " + f.getName(), 0);
            }
        }
        if (ringIn != null && active == null) sounds.startRing(); else sounds.stopRing();
        if (ringOut != null && active == null) sounds.startRingback(); else sounds.stopRingback();
    }

    public int unreadCount() {
        int n = 0;
        for (InboxItem i : inbox) if (!i.read) n++;
        return n;
    }

    public boolean hasUnreadMemo() {
        for (InboxItem i : inbox) if (!i.read && !"eval".equals(i.kind)) return true;
        return false;
    }

    public void close() {
        closing = true;
        sounds.stopRing();
        sounds.stopRingback();
        sendExec.execute(() -> {
            try {
                BufferedWriter w = out;
                if (w != null) { w.write(new Msg("bye").encode()); w.write('\n'); w.flush(); }
            } catch (IOException ignored) { }
            try { if (sock != null) sock.close(); } catch (IOException ignored) { }
        });
        sendExec.shutdown();
        if (audio != null) audio.close();
        if (udp != null) udp.close();
        sounds.release();
    }
}
