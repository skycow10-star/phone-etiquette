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

/** 학생 전화기: 교환기와 연결하고 상태를 들고 있는다. */
public class PhoneClient {

    public static class CallInfo {
        public int id, peer;
        public String peerName, peerGroup, status, note;
    }

    public static class DirEntry {
        public int num;
        public String name, group, state;
    }

    public static class InboxItem {
        public boolean memo; // false = 부재중 전화
        public int from;
        public String name, text;
        public long time;
        public boolean read;
    }

    public interface Listener {
        void onUpdate();
        void onEvent(String kind, String text, int ext);
        void onCard(String from, String text);
        void onInbox(InboxItem item);
        void onDisconnected(String why);
    }

    private final Context ctx;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService sendExec = Executors.newSingleThreadExecutor();
    private volatile Listener listener;

    public String host = "";
    public int myExt;
    public String myName = "", myGroup = "", title = "";
    public boolean connected, away;
    public List<CallInfo> calls = new ArrayList<>();
    public List<DirEntry> dir = new ArrayList<>();
    public final List<InboxItem> inbox = new ArrayList<>();
    public String lastCard = "";

    private Socket sock;
    private BufferedWriter out;
    private DatagramSocket udp;
    public AudioEngine audio;
    public final Sounds sounds;
    private volatile boolean closing;

    public PhoneClient(Context ctx) {
        this.ctx = ctx.getApplicationContext();
        this.sounds = new Sounds(this.ctx);
    }

    public void setListener(Listener l) { listener = l; }

    public void connect(String host, String name, String group, int want) {
        this.host = host;
        Thread t = new Thread(() -> {
            try {
                Socket s = new Socket();
                s.connect(new InetSocketAddress(host, PbxServer.TCP_PORT), 5000);
                s.setTcpNoDelay(true);
                s.setKeepAlive(true);
                sock = s;
                out = new BufferedWriter(new OutputStreamWriter(s.getOutputStream(), StandardCharsets.UTF_8));
                send(new Msg("hello").put("name", name).put("group", group).put("want", want));
                BufferedReader r = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8));
                String line;
                while ((line = r.readLine()) != null) {
                    if (line.isEmpty()) continue;
                    Msg m = Msg.decode(line);
                    main.post(() -> handle(m));
                }
                fail("교환기와 연결이 끊어졌습니다.");
            } catch (IOException e) {
                fail("교환기에 연결할 수 없습니다 (" + host + "). 같은 와이파이인지 확인하세요.");
            }
        }, "client-net");
        t.setDaemon(true);
        t.start();
    }

    private void fail(String why) {
        if (closing) return;
        main.post(() -> {
            connected = false;
            calls = new ArrayList<>();
            updateMedia();
            Listener l = listener;
            if (l != null) l.onDisconnected(why);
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
            case "welcome":
                myExt = m.getInt("ext", 0);
                myName = m.get("name");
                myGroup = m.get("group");
                title = m.get("title");
                connected = true;
                startUdp();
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
                if (l != null) l.onEvent(kind, m.get("text"), m.getInt("ext", 0));
                break;
            }
            case "missed":
            case "memo": {
                InboxItem it = new InboxItem();
                it.memo = m.cmd.equals("memo");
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
            default:
                break;
        }
        if (l != null) l.onUpdate();
    }

    private static int parse(String s) {
        try { return Integer.parseInt(s); } catch (NumberFormatException e) { return 0; }
    }

    private void startUdp() {
        if (udp != null) return;
        try {
            udp = new DatagramSocket();
            InetAddress srv = sock.getInetAddress();
            audio = new AudioEngine(ctx, udp, srv);
            Thread t = new Thread(() -> {
                byte[] reg = ("R" + myExt).getBytes(StandardCharsets.UTF_8);
                while (!closing && !udp.isClosed()) {
                    try { udp.send(new DatagramPacket(reg, reg.length, srv, PbxServer.UDP_PORT)); } catch (IOException ignored) { }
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
