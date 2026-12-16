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
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** 시작 화면: 이름·부서 입력, 학생 전화기 또는 선생님 교환기 선택. */
public class MainActivity extends Activity {
    private EditText nameEt, extEt, hostEt;
    private Spinner deptSp;
    private TextView foundTv;
    private volatile boolean listening;
    private DatagramSocket beaconSock;
    private WifiManager.MulticastLock mcLock;
    private Runnable pending;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (Core.client != null) {
            startActivity(new Intent(this, PhoneActivity.class));
            finish();
            return;
        }
        setTitle("전화 예절 연습");
        SharedPreferences sp = getSharedPreferences("p", MODE_PRIVATE);

        LinearLayout root = Ui.col(this);
        int pad = Ui.dp(this, 20);
        root.setPadding(pad, pad, pad, pad);

        TextView head = Ui.text(this, "☎ 교실 사내 전화", 26, Color.rgb(20, 60, 120), true);
        root.addView(head);
        root.addView(Ui.text(this, "모든 폰을 같은 와이파이(또는 선생님 폰 핫스팟)에 연결하세요.", 14, Color.GRAY, false));

        root.addView(Ui.label(this, "이름"));
        nameEt = Ui.edit(this, "예: 홍길동", false);
        nameEt.setText(sp.getString("name", ""));
        root.addView(nameEt);

        root.addView(Ui.label(this, "부서 (같은 부서끼리 당겨받기 가능)"));
        deptSp = new Spinner(this);
        deptSp.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, Texts.DEPARTMENTS));
        deptSp.setSelection(Math.max(0, indexOf(Texts.DEPARTMENTS, sp.getString("dept", "영업부"))));
        root.addView(deptSp);

        root.addView(Ui.label(this, "내 내선번호 (비우면 자동 배정)"));
        extEt = Ui.edit(this, "예: 101", true);
        extEt.setText(sp.getString("ext", ""));
        root.addView(extEt);

        root.addView(Ui.label(this, "교환기(선생님 폰) 주소"));
        hostEt = Ui.edit(this, "자동으로 찾는 중… 또는 직접 입력 (예: 192.168.0.10)", false);
        hostEt.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_URI);
        hostEt.setText(sp.getString("host", ""));
        root.addView(hostEt);
        foundTv = Ui.text(this, "교환기를 찾는 중…", 13, Color.rgb(0, 120, 60), false);
        root.addView(foundTv);

        root.addView(Ui.gap(this, 16));
        Button student = Ui.button(this, "학생 전화기로 접속", Color.rgb(30, 110, 220), Color.WHITE);
        student.setTextSize(18);
        root.addView(student, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(this, 56)));
        root.addView(Ui.gap(this, 12));
        Button teacher = Ui.button(this, "선생님: 교환기 시작 (내선 100)", Color.rgb(40, 140, 80), Color.WHITE);
        teacher.setTextSize(18);
        root.addView(teacher, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(this, 56)));
        root.addView(Ui.gap(this, 12));
        TextView note = Ui.text(this,
                "• 선생님 폰 한 대에서 먼저 [교환기 시작]을 누르세요. 선생님 폰도 내선 100번 전화기로 쓸 수 있습니다.\n"
                        + "• 학교 와이파이가 기기끼리 연결을 막는 경우가 있습니다. 자동으로 못 찾으면 선생님 폰의 핫스팟을 켜고 학생 폰을 연결하세요.\n"
                        + "• 같은 교실에서는 서로 떨어져 앉거나 이어폰을 쓰면 소리가 울리지 않습니다.",
                13, Color.DKGRAY, false);
        root.addView(note);

        student.setOnClickListener(v -> withMic(this::startStudent));
        teacher.setOnClickListener(v -> withMic(this::startTeacher));

        ScrollView sv = new ScrollView(this);
        sv.addView(root);
        setContentView(sv);
    }

    private static int indexOf(String[] a, String s) {
        for (int i = 0; i < a.length; i++) if (a[i].equals(s)) return i;
        return -1;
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
                    DatagramPacket p = new DatagramPacket(buf, buf.length);
                    s.receive(p);
                    String msg = new String(buf, 0, p.getLength(), StandardCharsets.UTF_8);
                    if (!msg.startsWith("PBX\t")) continue;
                    String[] parts = msg.split("\t");
                    String ip = p.getAddress().getHostAddress();
                    String name = parts.length > 1 ? parts[1] : "";
                    runOnUiThread(() -> {
                        foundTv.setText("✔ 교환기 발견: " + name + " (" + ip + ")");
                        if (hostEt.getText().toString().trim().isEmpty() || !hostEt.hasFocus()) hostEt.setText(ip);
                    });
                }
            } catch (Exception e) {
                if (listening) runOnUiThread(() -> foundTv.setText("자동 찾기를 사용할 수 없습니다. 주소를 직접 입력하세요."));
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

    private void withMic(Runnable r) {
        if (nameEt.getText().toString().trim().isEmpty()) {
            Toast.makeText(this, "이름을 입력하세요.", Toast.LENGTH_SHORT).show();
            return;
        }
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

    private void savePrefs() {
        getSharedPreferences("p", MODE_PRIVATE).edit()
                .putString("name", nameEt.getText().toString().trim())
                .putString("dept", (String) deptSp.getSelectedItem())
                .putString("ext", extEt.getText().toString().trim())
                .putString("host", hostEt.getText().toString().trim())
                .apply();
    }

    private int wantExt() {
        try { return Integer.parseInt(extEt.getText().toString().trim()); } catch (NumberFormatException e) { return 0; }
    }

    private void startStudent() {
        String host = hostEt.getText().toString().trim();
        if (host.isEmpty()) {
            Toast.makeText(this, "교환기 주소를 입력하세요. (선생님 폰 화면 위쪽에 표시됩니다)", Toast.LENGTH_LONG).show();
            return;
        }
        savePrefs();
        stopBeaconListener();
        Core.teacher = false;
        Core.startService(this);
        Core.client = new PhoneClient(this);
        Core.client.connect(host, nameEt.getText().toString().trim(), (String) deptSp.getSelectedItem(), wantExt());
        startActivity(new Intent(this, PhoneActivity.class));
        finish();
    }

    private void startTeacher() {
        savePrefs();
        stopBeaconListener();
        PbxServer s = new PbxServer(nameEt.getText().toString().trim() + " 선생님 교환기");
        new Thread(() -> {
            try {
                s.start();
                runOnUiThread(() -> {
                    Core.server = s;
                    Core.teacher = true;
                    Core.startService(this);
                    Core.client = new PhoneClient(this);
                    Core.client.connect("127.0.0.1", nameEt.getText().toString().trim(), (String) deptSp.getSelectedItem(), 100);
                    startActivity(new Intent(this, PhoneActivity.class));
                    finish();
                });
            } catch (Exception e) {
                runOnUiThread(() -> Toast.makeText(this, "교환기를 시작할 수 없습니다: " + e.getMessage(), Toast.LENGTH_LONG).show());
            }
        }).start();
    }

    /** 이 폰의 와이파이/핫스팟 IP 주소들. */
    public static String localIps() {
        List<String> ips = new ArrayList<>();
        try {
            for (NetworkInterface ni : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!ni.isUp() || ni.isLoopback()) continue;
                String n = ni.getName();
                if (n.startsWith("rmnet") || n.startsWith("ccmni") || n.startsWith("dummy") || n.startsWith("tun")) continue;
                for (InetAddress a : Collections.list(ni.getInetAddresses())) {
                    if (a instanceof Inet4Address && !a.isLoopbackAddress()) ips.add(a.getHostAddress());
                }
            }
        } catch (Exception ignored) { }
        return ips.isEmpty() ? "(와이파이 연결 없음)" : android.text.TextUtils.join(", ", ips);
    }
}
