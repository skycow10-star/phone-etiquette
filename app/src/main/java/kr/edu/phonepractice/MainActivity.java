package kr.edu.phonepractice;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 시작 화면: 교환기 찾기 → 내 이름 고르기 → 전화기 모양 → 전화기 켜기. 선생님은 교환기 시작. */
public class MainActivity extends Activity implements PhoneClient.LoginListener {
    private final Handler h = new Handler(Looper.getMainLooper());
    private EditText hostEt, nameEt, extEt;
    private Spinner deptSp;
    private TextView statusTv, pickedTv;
    private LinearLayout rosterBox, manualBox;
    private Button smartBtn, deskBtn;
    private volatile boolean listening;
    private DatagramSocket beaconSock;
    private WifiManager.MulticastLock mcLock;
    private Runnable pending;
    private PhoneClient.RosterEntry picked;
    private boolean connecting, loginRequested, teacherStarting;
    private String teacherName = "";

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (Core.client != null && Core.client.connected) {
            startActivity(new Intent(this, Core.phoneActivity(this)));
            finish();
            return;
        }
        setTitle("전화 예절 연습");
        SharedPreferences sp = prefs();
        LinearLayout root = Ui.col(this);
        root.setBackgroundColor(Ui.BG);
        int pad = Ui.dp(this, 18);
        root.setPadding(pad, pad, pad, pad);

        root.addView(Ui.text(this, "교실 사내 전화", 26, Ui.NAVY, true));
        root.addView(Ui.text(this, "모든 폰을 같은 와이파이(또는 선생님 폰 핫스팟)에 연결하세요.", 13, Ui.GRAY, false));

        // 교환기
        LinearLayout c1 = Ui.card(this);
        c1.addView(Ui.text(this, "교환기 (선생님 폰)", 15, Ui.INK, true));
        statusTv = Ui.text(this, "교환기를 찾는 중…", 13, Ui.DGREEN, false);
        c1.addView(statusTv, Ui.matchWrap(this, 4));
        LinearLayout hr = Ui.row(this);
        hostEt = Ui.edit(this, "자동으로 찾아요 · 직접 입력: 예 192.168.0.10", false);
        hostEt.setText(sp.getString("host", ""));
        hr.addView(hostEt, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Button conn = Ui.outline(this, "연결");
        conn.setOnClickListener(v -> connect(hostEt.getText().toString().trim()));
        hr.addView(conn, Ui.fixed(this, 70, 42));
        c1.addView(hr);
        root.addView(c1, Ui.matchWrap(this, 14));

        // 이름
        LinearLayout c2 = Ui.card(this);
        c2.addView(Ui.text(this, "내 이름", 15, Ui.INK, true));
        rosterBox = Ui.col(this);
        c2.addView(rosterBox);
        pickedTv = Ui.text(this, "", 14, Ui.NAVY, true);
        pickedTv.setBackground(Ui.rounded(Color.rgb(234, 242, 255), Ui.dp(this, 10)));
        pickedTv.setPadding(Ui.dp(this, 12), Ui.dp(this, 10), Ui.dp(this, 12), Ui.dp(this, 10));
        pickedTv.setVisibility(View.GONE);
        c2.addView(pickedTv, Ui.matchWrap(this, 8));
        manualBox = Ui.col(this);
        manualBox.addView(Ui.label(this, "이름"));
        nameEt = Ui.edit(this, "예: 홍길동", false);
        nameEt.setText(sp.getString("name", ""));
        manualBox.addView(nameEt);
        manualBox.addView(Ui.label(this, "부서 (같은 부서끼리 당겨받기)"));
        deptSp = new Spinner(this);
        deptSp.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, Texts.DEPARTMENTS));
        int di = 0;
        for (int i = 0; i < Texts.DEPARTMENTS.length; i++) if (Texts.DEPARTMENTS[i].equals(sp.getString("dept", "영업부"))) di = i;
        deptSp.setSelection(di);
        manualBox.addView(deptSp);
        manualBox.addView(Ui.label(this, "내선번호 (비우면 자동)"));
        extEt = Ui.edit(this, "예: 101", true);
        extEt.setText(sp.getString("ext", ""));
        manualBox.addView(extEt);
        c2.addView(manualBox);
        root.addView(c2, Ui.matchWrap(this, 12));

        // 전화기 모양
        LinearLayout c3 = Ui.card(this);
        c3.addView(Ui.text(this, "전화기 모양", 15, Ui.INK, true));
        LinearLayout shapes = Ui.row(this);
        smartBtn = Ui.outline(this, "스마트폰 통화");
        deskBtn = Ui.outline(this, "사무실 전화기 (가로)");
        smartBtn.setOnClickListener(v -> { Core.setShape(this, "smart"); renderShape(); });
        deskBtn.setOnClickListener(v -> { Core.setShape(this, "desk"); renderShape(); });
        shapes.addView(smartBtn, Ui.weight(this, 56, 4));
        shapes.addView(deskBtn, Ui.weight(this, 56, 4));
        c3.addView(shapes, Ui.matchWrap(this, 6));
        c3.addView(Ui.text(this, "사무실 전화기는 선생님이 고른 종류(키폰 / 학교 전화기)로 보여요. 메뉴에서 언제든 바꿀 수 있어요.", 12, Ui.MUTED, false));
        root.addView(c3, Ui.matchWrap(this, 12));
        renderShape();

        Button go = Ui.button(this, "전화기 켜기", Ui.BLUE, Color.WHITE);
        go.setTextSize(18);
        go.setOnClickListener(v -> withPerms(this::studentLogin));
        root.addView(go, Ui.fixed(this, 0, 56));
        ((LinearLayout.LayoutParams) go.getLayoutParams()).topMargin = Ui.dp(this, 16);

        Button teacher = Ui.button(this, "선생님: 교환기 시작 (내선 100)", Color.rgb(40, 140, 80), Color.WHITE);
        teacher.setTextSize(16);
        teacher.setOnClickListener(v -> askTeacherName());
        root.addView(teacher, Ui.fixed(this, 0, 52));
        ((LinearLayout.LayoutParams) teacher.getLayoutParams()).topMargin = Ui.dp(this, 10);

        Button solo = Ui.outline(this, "교환기 없이 혼자 연습하기");
        solo.setOnClickListener(v -> withPerms(() -> startActivity(new Intent(this, SoloActivity.class))));
        root.addView(solo, Ui.fixed(this, 0, 48));
        ((LinearLayout.LayoutParams) solo.getLayoutParams()).topMargin = Ui.dp(this, 10);

        root.addView(Ui.text(this, "• 같은 교실에서는 떨어져 앉거나 이어폰을 쓰면 소리가 울리지 않아요.\n• 자동으로 못 찾으면 선생님 폰 화면의 주소를 입력하세요.", 12, Ui.MUTED, false), Ui.matchWrap(this, 14));

        ScrollView sv = new ScrollView(this);
        sv.addView(root);
        setContentView(sv);
        renderRoster();
    }

    private SharedPreferences prefs() { return getSharedPreferences("p", MODE_PRIVATE); }

    private void renderShape() {
        boolean desk = "desk".equals(Core.shape(this));
        smartBtn.setBackground(Ui.rounded(desk ? Color.WHITE : Color.rgb(234, 242, 255), Ui.dp(this, 12), Ui.dp(this, desk ? 1 : 2), desk ? Color.rgb(213, 217, 224) : Ui.BLUE));
        deskBtn.setBackground(Ui.rounded(desk ? Color.rgb(234, 242, 255) : Color.WHITE, Ui.dp(this, 12), Ui.dp(this, desk ? 2 : 1), desk ? Ui.BLUE : Color.rgb(213, 217, 224)));
        smartBtn.setTextColor(desk ? Ui.GRAY : Ui.NAVY);
        deskBtn.setTextColor(desk ? Ui.NAVY : Ui.GRAY);
    }

    @Override
    protected void onResume() {
        super.onResume();
        startBeaconListener();
    }

    @Override
    protected void onPause() {
        super.onPause();
        stopBeaconListener();
    }

    // ------------------------------------------------------------ 교환기 찾기와 연결

    private void startBeaconListener() {
        if (listening) return;
        listening = true;
        try {
            WifiManager wm = (WifiManager) getApplicationContext().getSystemService(Context.WIFI_SERVICE);
            mcLock = wm.createMulticastLock("beacon");
            mcLock.acquire();
        } catch (Exception ignored) { }
        Thread t = new Thread(() -> {
            try {
                DatagramSocket s = new DatagramSocket(null);
                s.setReuseAddress(true);
                s.setBroadcast(true);
                s.bind(new InetSocketAddress(PbxServer.BEACON_PORT));
                beaconSock = s;
                byte[] buf = new byte[512];
                while (listening) {
                    DatagramPacket pk = new DatagramPacket(buf, buf.length);
                    s.receive(pk);
                    String msg = new String(buf, 0, pk.getLength(), StandardCharsets.UTF_8);
                    if (!msg.startsWith("PBX\t")) continue;
                    String[] parts = msg.split("\t");
                    String ip = pk.getAddress().getHostAddress();
                    String name = parts.length > 1 ? parts[1] : "";
                    h.post(() -> {
                        if (Core.server != null) return;
                        if (!connecting && Core.client == null) {
                            statusTv.setText("교환기 발견: " + name + " (" + ip + ")");
                            hostEt.setText(ip);
                            connect(ip);
                        }
                    });
                }
            } catch (Exception e) {
                if (listening) h.post(() -> { if (Core.client == null) statusTv.setText("자동 찾기를 할 수 없어요. 주소를 직접 입력하고 [연결]을 누르세요."); });
            }
        }, "beacon-listen");
        t.setDaemon(true);
        t.start();
    }

    private void stopBeaconListener() {
        listening = false;
        if (beaconSock != null) beaconSock.close();
        beaconSock = null;
        try { if (mcLock != null && mcLock.isHeld()) mcLock.release(); } catch (Exception ignored) { }
    }

    private void connect(String host) {
        if (host.isEmpty()) { Toast.makeText(this, "교환기 주소를 입력하세요.", Toast.LENGTH_SHORT).show(); return; }
        if (Core.client != null) { Core.client.close(); Core.client = null; }
        connecting = true;
        statusTv.setText("연결 중… (" + host + ")");
        prefs().edit().putString("host", host).apply();
        PhoneClient c = new PhoneClient(this);
        c.setLoginListener(this);
        Core.client = c;
        c.connect(host);
    }

    @Override
    public void onRoster(List<PhoneClient.RosterEntry> roster) {
        connecting = false;
        if (Core.client == null) return;
        statusTv.setText("✓ 교환기에 연결됨 (" + Core.client.host + ")");
        renderRoster();
        if (loginRequested) { loginRequested = false; studentLogin(); }
    }

    @Override
    public void onWelcome() {
        PhoneClient c = Core.client;
        if (c == null) return;
        c.setLoginListener(null);
        Core.startService(this);
        if (teacherStarting) {
            teacherStarting = false;
            TeacherPanel.restore(this, c);
        }
        startActivity(new Intent(this, Core.phoneActivity(this)));
        finish();
    }

    @Override
    public void onFail(String why) {
        connecting = false;
        teacherStarting = false;
        if (Core.client != null) { Core.client.close(); Core.client = null; }
        statusTv.setText(why);
    }

    // ------------------------------------------------------------ 이름 고르기

    private void renderRoster() {
        rosterBox.removeAllViews();
        PhoneClient c = Core.client;
        List<PhoneClient.RosterEntry> roster = c == null ? new ArrayList<>() : c.roster;
        boolean has = !roster.isEmpty();
        manualBox.setVisibility(has ? View.GONE : View.VISIBLE);
        if (!has) {
            rosterBox.addView(Ui.text(this, c == null ? "교환기에 연결되면 명단이 나타나요. 명단이 없으면 아래에 직접 입력하세요." : "선생님이 명단을 등록하지 않았어요. 아래에 직접 입력하세요.", 12, Ui.MUTED, false));
            return;
        }
        rosterBox.addView(Ui.text(this, "명단에서 내 이름을 누르세요.", 12, Ui.MUTED, false));
        Map<String, List<PhoneClient.RosterEntry>> byGroup = new LinkedHashMap<>();
        for (PhoneClient.RosterEntry e : roster) {
            List<PhoneClient.RosterEntry> l = byGroup.get(e.group);
            if (l == null) { l = new ArrayList<>(); byGroup.put(e.group, l); }
            l.add(e);
        }
        for (Map.Entry<String, List<PhoneClient.RosterEntry>> g : byGroup.entrySet()) {
            rosterBox.addView(Ui.label(this, g.getKey()));
            List<View> chips = new ArrayList<>();
            for (PhoneClient.RosterEntry e : g.getValue()) {
                boolean sel = picked != null && picked.name.equals(e.name);
                Button b = Ui.button(this, e.name, sel ? Color.rgb(234, 242, 255) : Color.WHITE, e.taken && !sel ? Ui.MUTED : sel ? Ui.NAVY : Ui.INK);
                b.setTextSize(14);
                b.setBackground(Ui.rounded(sel ? Color.rgb(234, 242, 255) : Color.WHITE, Ui.dp(this, 20), Ui.dp(this, sel ? 2 : 1), sel ? Ui.BLUE : Color.rgb(213, 217, 224)));
                b.setPadding(Ui.dp(this, 14), 0, Ui.dp(this, 14), 0);
                b.setOnClickListener(v -> {
                    if (e.taken) Toast.makeText(this, e.name + " 님은 이미 접속해 있어요. 다른 폰을 끄면 이 폰으로 들어올 수 있어요.", Toast.LENGTH_LONG).show();
                    picked = e;
                    renderRoster();
                });
                b.setMinHeight(Ui.dp(this, 40));
                chips.add(b);
            }
            rosterBox.addView(Ui.flow(this, chips, 4), Ui.matchWrap(this, 4));
        }
        if (picked != null) {
            StringBuilder mates = new StringBuilder();
            for (PhoneClient.RosterEntry e : roster) if (e.group.equals(picked.group) && !e.name.equals(picked.name)) mates.append(e.name).append(' ').append(e.ext).append(", ");
            pickedTv.setText(picked.name + " · " + picked.group + " · 내선 " + picked.ext
                    + (mates.length() > 0 ? "\n같은 부서: " + mates.substring(0, mates.length() - 2) : ""));
            pickedTv.setVisibility(View.VISIBLE);
        } else pickedTv.setVisibility(View.GONE);
    }

    private void studentLogin() {
        PhoneClient c = Core.client;
        if (c == null) {
            String host = hostEt.getText().toString().trim();
            if (host.isEmpty()) { Toast.makeText(this, "교환기를 아직 못 찾았어요. 선생님 폰 화면의 주소를 입력하세요.", Toast.LENGTH_LONG).show(); return; }
            loginRequested = true;
            connect(host);
            return;
        }
        if (connecting) { loginRequested = true; return; }
        String name, group;
        int want = 0;
        if (!c.roster.isEmpty()) {
            if (picked == null) { Toast.makeText(this, "명단에서 내 이름을 누르세요.", Toast.LENGTH_SHORT).show(); return; }
            name = picked.name;
            group = picked.group;
            want = picked.ext;
        } else {
            name = nameEt.getText().toString().trim();
            group = (String) deptSp.getSelectedItem();
            try { want = Integer.parseInt(extEt.getText().toString().trim()); } catch (Exception ignored) { }
            if (name.isEmpty()) { Toast.makeText(this, "이름을 입력하세요.", Toast.LENGTH_SHORT).show(); return; }
        }
        prefs().edit().putString("name", name).putString("dept", group).putString("ext", want > 0 ? String.valueOf(want) : "").apply();
        Core.teacher = false;
        c.login(name, group, want);
    }

    // ------------------------------------------------------------ 선생님

    private void askTeacherName() {
        EditText et = Ui.edit(this, "예: 박선생", false);
        et.setText(prefs().getString("tname", ""));
        LinearLayout box = Ui.col(this);
        int pad = Ui.dp(this, 20);
        box.setPadding(pad, Ui.dp(this, 8), pad, 0);
        box.addView(Ui.text(this, "학생 화면에 보일 선생님 이름을 입력하세요.", 13, Ui.GRAY, false));
        box.addView(et);
        new AlertDialog.Builder(this).setTitle("교환기 시작")
                .setView(box)
                .setPositiveButton("시작", (d, w) -> {
                    teacherName = et.getText().toString().trim();
                    if (teacherName.isEmpty()) teacherName = "선생님";
                    prefs().edit().putString("tname", teacherName).apply();
                    withPerms(this::startTeacher);
                })
                .setNegativeButton("취소", null).show();
    }

    private void startTeacher() {
        stopBeaconListener();
        if (Core.client != null) { Core.client.close(); Core.client = null; }
        PbxServer s = new PbxServer(teacherName + " 선생님 교환기");
        new Thread(() -> {
            try {
                s.start();
                h.post(() -> {
                    Core.server = s;
                    Core.teacher = true;
                    try {
                        ApkServer apk = new ApkServer(new File(getApplicationInfo().sourceDir));
                        apk.start();
                        Core.apkServer = apk;
                    } catch (Exception ignored) { }
                    teacherStarting = true;
                    PhoneClient c = new PhoneClient(this);
                    c.setLoginListener(new PhoneClient.LoginListener() {
                        @Override public void onRoster(List<PhoneClient.RosterEntry> roster) { c.login(teacherName, "교무실", 100); }
                        @Override public void onWelcome() { MainActivity.this.onWelcome(); }
                        @Override public void onFail(String why) { MainActivity.this.onFail(why); }
                    });
                    Core.client = c;
                    c.connect("127.0.0.1");
                });
            } catch (Exception e) {
                h.post(() -> Toast.makeText(this, "교환기를 시작할 수 없습니다: " + e.getMessage(), Toast.LENGTH_LONG).show());
            }
        }).start();
    }

    // ------------------------------------------------------------ 권한

    private void withPerms(Runnable r) {
        List<String> need = new ArrayList<>();
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED)
            need.add(Manifest.permission.RECORD_AUDIO);
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            need.add(Manifest.permission.POST_NOTIFICATIONS);
        if (need.isEmpty()) { r.run(); return; }
        pending = r;
        requestPermissions(need.toArray(new String[0]), 1);
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] results) {
        super.onRequestPermissionsResult(code, perms, results);
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            if (pending != null) pending.run();
        } else {
            new AlertDialog.Builder(this).setTitle("마이크 권한 필요")
                    .setMessage("통화하려면 마이크 권한이 필요합니다. 설정 > 앱 > 전화 예절 연습 > 권한에서 허용해 주세요.")
                    .setPositiveButton("확인", null).show();
        }
        pending = null;
    }

    /** 학생에게 알려 줄 이 폰의 와이파이/핫스팟 주소 하나. */
    public static String wifiIp() {
        String fallback = null;
        try {
            for (NetworkInterface ni : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!ni.isUp() || ni.isLoopback()) continue;
                String n = ni.getName();
                if (n.startsWith("rmnet") || n.startsWith("ccmni") || n.startsWith("dummy") || n.startsWith("tun") || n.startsWith("v4-")) continue;
                for (InetAddress a : Collections.list(ni.getInetAddresses())) {
                    if (!(a instanceof Inet4Address) || a.isLoopbackAddress()) continue;
                    if (n.startsWith("wlan") || n.startsWith("ap") || n.startsWith("swlan")) return a.getHostAddress();
                    if (fallback == null) fallback = a.getHostAddress();
                }
            }
        } catch (Exception ignored) { }
        return fallback == null ? "(와이파이 연결 없음)" : fallback;
    }
}
