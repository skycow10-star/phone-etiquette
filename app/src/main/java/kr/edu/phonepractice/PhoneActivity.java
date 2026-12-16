package kr.edu.phonepractice;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Color;
import android.media.MediaPlayer;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** 사무실 전화기 화면. */
public class PhoneActivity extends Activity implements PhoneClient.Listener {
    private static final int C_BLUE = Color.rgb(30, 110, 220);
    private static final int C_GREEN = Color.rgb(30, 150, 70);
    private static final int C_RED = Color.rgb(210, 50, 50);
    private static final int C_KEY = Color.rgb(236, 239, 244);
    private static final int C_FN = Color.rgb(255, 244, 214);
    private static final int C_MENU = Color.rgb(226, 236, 250);

    private PhoneClient p;
    private TextView headerTv, ipTv, lcd1, lcd2, lcd3, hintTv, digitsTv, cardTv;
    private LinearLayout blfRow;
    private Button btnCall, btnEnd, btnHold, btnXfer, btnPickup, btnSpeaker, btnRec, btnAway, btnInbox;
    private final StringBuilder digits = new StringBuilder();
    private final Handler h = new Handler(Looper.getMainLooper());
    private final SimpleDateFormat hm = new SimpleDateFormat("HH:mm", Locale.KOREA);
    private boolean blink;
    private MediaPlayer player;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        p = Core.client;
        if (p == null) { startActivity(new Intent(this, MainActivity.class)); finish(); return; }
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        setTitle(Core.teacher ? "선생님 전화기 · 교환기" : "사무실 전화기");
        build();
        p.setListener(this);
        render();
        h.post(blinker);
    }

    private final Runnable blinker = new Runnable() {
        @Override public void run() {
            blink = !blink;
            renderBlf();
            h.postDelayed(this, 500);
        }
    };

    @Override
    protected void onDestroy() {
        h.removeCallbacks(blinker);
        if (p != null && Core.client == p) p.setListener(null);
        stopPlayer();
        super.onDestroy();
    }

    @Override
    public void onBackPressed() {
        new AlertDialog.Builder(this).setTitle("전화기 끄기")
                .setMessage(Core.teacher ? "교환기를 끄면 모든 학생의 통화가 끊어집니다. 끌까요?" : "전화기를 끄고 처음 화면으로 갈까요?")
                .setPositiveButton("끄기", (d, w) -> quit())
                .setNegativeButton("취소", null).show();
    }

    private void quit() {
        Core.shutdown(this);
        startActivity(new Intent(this, MainActivity.class));
        finish();
    }

    // ------------------------------------------------------------ 화면 만들기

    private void build() {
        LinearLayout root = Ui.col(this);
        int pad = Ui.dp(this, 10);
        root.setPadding(pad, pad, pad, pad);
        root.setBackgroundColor(Color.rgb(246, 247, 250));

        LinearLayout top = Ui.row(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        headerTv = Ui.text(this, "", 16, Color.rgb(20, 40, 80), true);
        top.addView(headerTv, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        btnAway = Ui.button(this, "자리 비움", Color.rgb(220, 220, 220), Color.BLACK);
        btnAway.setTextSize(13);
        top.addView(btnAway, new LinearLayout.LayoutParams(Ui.dp(this, 96), Ui.dp(this, 36)));
        root.addView(top);

        ipTv = Ui.text(this, "", 12, Color.rgb(0, 110, 60), false);
        root.addView(ipTv);

        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        blfRow = Ui.row(this);
        hs.addView(blfRow);
        LinearLayout.LayoutParams hlp = Ui.matchWrap();
        hlp.topMargin = Ui.dp(this, 4);
        root.addView(hs, hlp);

        // LCD
        LinearLayout lcd = Ui.col(this);
        lcd.setBackground(Ui.rounded(Color.rgb(196, 214, 170), Ui.dp(this, 10)));
        lcd.setPadding(Ui.dp(this, 12), Ui.dp(this, 8), Ui.dp(this, 12), Ui.dp(this, 8));
        lcd1 = Ui.text(this, "", 20, Color.rgb(20, 40, 20), true);
        lcd2 = Ui.text(this, "", 15, Color.rgb(30, 50, 30), false);
        lcd3 = Ui.text(this, "", 13, Color.rgb(40, 70, 40), false);
        lcd.addView(lcd1);
        lcd.addView(lcd2);
        lcd.addView(lcd3);
        LinearLayout.LayoutParams llp = Ui.matchWrap();
        llp.topMargin = Ui.dp(this, 6);
        root.addView(lcd, llp);

        hintTv = Ui.text(this, "", 13, Color.rgb(120, 70, 0), false);
        hintTv.setBackground(Ui.rounded(Color.rgb(255, 248, 225), Ui.dp(this, 8)));
        hintTv.setPadding(Ui.dp(this, 10), Ui.dp(this, 6), Ui.dp(this, 10), Ui.dp(this, 6));
        LinearLayout.LayoutParams hp = Ui.matchWrap();
        hp.topMargin = Ui.dp(this, 6);
        root.addView(hintTv, hp);

        cardTv = Ui.text(this, "", 13, Color.rgb(60, 40, 120), false);
        cardTv.setBackground(Ui.rounded(Color.rgb(236, 230, 252), Ui.dp(this, 8)));
        cardTv.setPadding(Ui.dp(this, 10), Ui.dp(this, 6), Ui.dp(this, 10), Ui.dp(this, 6));
        LinearLayout.LayoutParams cp = Ui.matchWrap();
        cp.topMargin = Ui.dp(this, 6);
        root.addView(cardTv, cp);
        cardTv.setOnClickListener(v -> showCard("상황 카드", p.lastCard));

        digitsTv = Ui.text(this, "", 30, Color.BLACK, true);
        Ui.center(digitsTv);
        digitsTv.setMinHeight(Ui.dp(this, 44));
        root.addView(digitsTv, Ui.matchWrap());

        // 키패드
        String[][] keys = {{"1", "2", "3"}, {"4", "5", "6"}, {"7", "8", "9"}, {"*", "0", "#"}};
        for (String[] r : keys) {
            LinearLayout row = Ui.row(this);
            for (String k : r) {
                Button kb = Ui.button(this, k, C_KEY, Color.BLACK);
                kb.setTextSize(22);
                kb.setOnClickListener(v -> { digits.append(k); renderDigits(); });
                row.addView(kb, Ui.weight(this, 50, 3));
            }
            root.addView(row);
        }

        LinearLayout act = Ui.row(this);
        btnCall = Ui.button(this, "통화", C_GREEN, Color.WHITE);
        btnCall.setTextSize(18);
        Button del = Ui.button(this, "⌫ 지우기", C_KEY, Color.BLACK);
        btnEnd = Ui.button(this, "끊기", C_RED, Color.WHITE);
        btnEnd.setTextSize(18);
        act.addView(btnCall, Ui.weight(this, 54, 3));
        act.addView(del, Ui.weight(this, 54, 3));
        act.addView(btnEnd, Ui.weight(this, 54, 3));
        root.addView(act);

        LinearLayout fn = Ui.row(this);
        btnHold = Ui.button(this, "보류", C_FN, Color.BLACK);
        btnXfer = Ui.button(this, "돌려주기", C_FN, Color.BLACK);
        btnPickup = Ui.button(this, "당겨받기", C_FN, Color.BLACK);
        fn.addView(btnHold, Ui.weight(this, 48, 3));
        fn.addView(btnXfer, Ui.weight(this, 48, 3));
        fn.addView(btnPickup, Ui.weight(this, 48, 3));
        root.addView(fn);

        LinearLayout fn2 = Ui.row(this);
        btnSpeaker = Ui.button(this, "스피커", C_FN, Color.BLACK);
        btnRec = Ui.button(this, "녹음", C_FN, Color.BLACK);
        Button memoBtn = Ui.button(this, "메모 작성", C_FN, Color.BLACK);
        fn2.addView(btnSpeaker, Ui.weight(this, 48, 3));
        fn2.addView(btnRec, Ui.weight(this, 48, 3));
        fn2.addView(memoBtn, Ui.weight(this, 48, 3));
        root.addView(fn2);

        LinearLayout menu = Ui.row(this);
        Button dirBtn = Ui.button(this, "전화번호부", C_MENU, Color.BLACK);
        btnInbox = Ui.button(this, "메모·부재중", C_MENU, Color.BLACK);
        Button recList = Ui.button(this, "녹음 듣기", C_MENU, Color.BLACK);
        menu.addView(dirBtn, Ui.weight(this, 44, 3));
        menu.addView(btnInbox, Ui.weight(this, 44, 3));
        menu.addView(recList, Ui.weight(this, 44, 3));
        root.addView(menu);

        LinearLayout menu2 = Ui.row(this);
        Button guide = Ui.button(this, "예절 가이드", C_MENU, Color.BLACK);
        menu2.addView(guide, Ui.weight(this, 44, 3));
        if (Core.teacher) {
            Button tp = Ui.button(this, "선생님 패널", Color.rgb(210, 240, 215), Color.BLACK);
            menu2.addView(tp, Ui.weight(this, 44, 3));
            tp.setOnClickListener(v -> teacherPanel());
        }
        Button off = Ui.button(this, "전화기 끄기", C_MENU, Color.BLACK);
        menu2.addView(off, Ui.weight(this, 44, 3));
        root.addView(menu2);

        // 동작 연결
        del.setOnClickListener(v -> { if (digits.length() > 0) digits.setLength(digits.length() - 1); renderDigits(); });
        del.setOnLongClickListener(v -> { digits.setLength(0); renderDigits(); return true; });
        btnCall.setOnClickListener(v -> onCall());
        btnEnd.setOnClickListener(v -> p.send(new Msg("hangup")));
        btnHold.setOnClickListener(v -> onHold());
        btnXfer.setOnClickListener(v -> onXfer());
        btnPickup.setOnClickListener(v -> onPickup());
        btnSpeaker.setOnClickListener(v -> {
            if (p.audio == null) return;
            p.audio.setSpeaker(!p.audio.isSpeaker());
            render();
        });
        btnRec.setOnClickListener(v -> onRec());
        memoBtn.setOnClickListener(v -> memoForm(0, ""));
        btnAway.setOnClickListener(v -> p.send(new Msg("away").put("on", p.away ? 0 : 1)));
        dirBtn.setOnClickListener(v -> directory());
        btnInbox.setOnClickListener(v -> inbox());
        recList.setOnClickListener(v -> recordings());
        guide.setOnClickListener(v -> showText("전화 예절 가이드", Texts.GUIDE));
        off.setOnClickListener(v -> onBackPressed());

        ScrollView sv = new ScrollView(this);
        sv.addView(root);
        setContentView(sv);
    }

    // ------------------------------------------------------------ 그리기

    private void renderDigits() {
        digitsTv.setText(digits.length() == 0 ? " " : digits.toString());
    }

    private String who(PhoneClient.CallInfo c) {
        return c.peer + " " + c.peerName + (c.peerGroup.isEmpty() ? "" : " (" + c.peerGroup + ")");
    }

    private void render() {
        if (p == null) return;
        String me = p.connected ? "내선 " + p.myExt + " · " + p.myName + " · " + p.myGroup : "연결 중… (" + p.host + ")";
        headerTv.setText(me);
        btnAway.setText(p.away ? "자리 비움 해제" : "자리 비움");
        btnAway.setBackground(Ui.rounded(p.away ? Color.rgb(255, 200, 80) : Color.rgb(220, 220, 220), Ui.dp(this, 10)));
        if (Core.teacher) {
            ipTv.setText("교환기 주소: " + MainActivity.localIps() + "  (학생 폰에 입력)");
            ipTv.setVisibility(View.VISIBLE);
        } else {
            ipTv.setVisibility(View.GONE);
        }

        PhoneClient.CallInfo active = p.find("active");
        PhoneClient.CallInfo ringIn = p.find("ringing_in");
        PhoneClient.CallInfo ringOut = p.find("ringing_out");
        PhoneClient.CallInfo heldMe = p.find("held_by_me");
        PhoneClient.CallInfo heldPeer = p.find("held_by_peer");
        boolean consult = heldMe != null && (active != null || ringOut != null);
        String myIntro = p.myGroup + " " + p.myName;

        String l1, l2 = "", l3 = "", hint;
        if (!p.connected) {
            l1 = "교환기에 연결 중…";
            hint = "연결이 안 되면 [전화기 끄기] 후 교환기 주소를 확인하세요.";
        } else if (ringIn != null) {
            l1 = "☎ 전화 왔습니다";
            l2 = who(ringIn);
            l3 = ringIn.note;
            if (ringIn.note.contains("넘겨주려고")) {
                hint = "동료가 고객 전화를 넘겨주려고 합니다. 받아서 어떤 용건인지 들으세요.";
            } else {
                hint = "벨이 3번 울리기 전에 [통화]를 누르고: \"감사합니다. " + myIntro + "입니다.\"";
            }
        } else if (consult) {
            PhoneClient.CallInfo cur = active != null ? active : ringOut;
            l1 = active != null ? "담당자와 통화 중" : "담당자 호출 중…";
            l2 = "담당자: " + who(cur);
            l3 = "보류 중: " + who(heldMe);
            hint = active != null
                    ? "담당자에게: \"" + heldMe.peerName + " 님께서 ○○ 건으로 전화하셨습니다. 연결해 드리겠습니다.\" → [넘겨주기 완료]\n담당자가 못 받으면 [끊기] 후 [보류 해제]로 고객에게 돌아가세요."
                    : "담당자가 받으면 용건을 알리고 [넘겨주기 완료]를 누르세요. (울리는 중에 눌러도 넘어갑니다)";
        } else if (active != null) {
            l1 = "통화 중";
            l2 = who(active);
            l3 = active.note;
            if (active.note.contains("당겨받음")) {
                hint = "당겨받았을 때: \"" + active.note.replace(" 자리 전화를 당겨받음", "") + " 님 자리 전화 대신 받았습니다. " + myIntro + "입니다.\"\n담당자가 없으면 [메모 작성]으로 전언 메모를 남기세요.";
            } else {
                hint = "용건을 메모하며 듣고 복창해서 확인하세요.\n돌려줄 때: \"잠시만 기다려 주시겠습니까? 담당자에게 연결해 드리겠습니다.\"";
            }
        } else if (ringOut != null) {
            l1 = "연결 중… (뚜르르)";
            l2 = who(ringOut);
            l3 = ringOut.note;
            hint = "상대가 받으면: \"안녕하세요. " + myIntro + "입니다. ○○○님 계십니까?\"";
        } else if (heldMe != null) {
            l1 = "보류 중";
            l2 = who(heldMe);
            l3 = "상대방은 대기음을 듣고 있습니다";
            hint = "오래 기다리게 하지 마세요. [보류 해제] 후: \"기다려 주셔서 감사합니다.\"";
        } else if (heldPeer != null) {
            l1 = "상대방이 보류했습니다";
            l2 = who(heldPeer);
            l3 = "♪ 대기음";
            hint = "상대방이 돌아올 때까지 기다리세요.";
        } else {
            l1 = p.away ? "자리 비움" : "대기";
            l2 = hm.format(new Date()) + "  " + (p.title == null ? "" : p.title);
            int unread = p.unreadCount();
            l3 = unread > 0 ? "새 메모·부재중 " + unread + "건" : "";
            hint = "내선번호를 누르고 [통화]. 같은 부서 전화가 울리면 [당겨받기] 또는 *8.";
        }
        lcd1.setText(l1);
        lcd2.setText(l2);
        lcd2.setVisibility(l2.isEmpty() ? View.GONE : View.VISIBLE);
        lcd3.setText(l3);
        lcd3.setVisibility(l3.isEmpty() ? View.GONE : View.VISIBLE);
        hintTv.setText("💡 " + hint);

        cardTv.setText("📋 상황 카드: " + p.lastCard);
        cardTv.setVisibility(p.lastCard.isEmpty() ? View.GONE : View.VISIBLE);

        btnCall.setText(ringIn != null ? "받기" : "통화");
        btnHold.setText(heldMe != null && !consult ? "보류 해제" : (consult ? "고객과 통화" : "보류"));
        btnXfer.setText(consult ? "넘겨주기 완료" : "돌려주기");
        btnXfer.setBackground(Ui.rounded(consult ? Color.rgb(255, 200, 80) : C_FN, Ui.dp(this, 10)));
        boolean spk = p.audio != null && p.audio.isSpeaker();
        btnSpeaker.setText(spk ? "스피커 켜짐" : "스피커");
        btnSpeaker.setBackground(Ui.rounded(spk ? Color.rgb(255, 200, 80) : C_FN, Ui.dp(this, 10)));
        boolean rec = p.audio != null && p.audio.isRecording();
        btnRec.setText(rec ? "● 녹음 중" : "녹음");
        btnRec.setTextColor(rec ? C_RED : Color.BLACK);
        int unread = p.unreadCount();
        btnInbox.setText(unread > 0 ? "메모·부재중 (" + unread + ")" : "메모·부재중");
        renderDigits();
        renderBlf();
    }

    /** 같은 부서 동료 전화기 상태 램프 (울리면 깜빡임, 누르면 당겨받기/걸기). */
    private void renderBlf() {
        if (p == null) return;
        blfRow.removeAllViews();
        for (PhoneClient.DirEntry d : p.dir) {
            if (d.num == p.myExt || !d.group.equals(p.myGroup)) continue;
            int bg;
            String st;
            switch (d.state) {
                case "ringing": bg = blink ? Color.rgb(255, 80, 80) : Color.rgb(255, 210, 210); st = "울림"; break;
                case "talking": bg = Color.rgb(255, 170, 90); st = "통화중"; break;
                case "away": bg = Color.rgb(200, 200, 200); st = "자리비움"; break;
                case "offline": bg = Color.rgb(235, 235, 235); st = "꺼짐"; break;
                default: bg = Color.rgb(170, 225, 170); st = "대기"; break;
            }
            Button lamp = Ui.button(this, d.num + " " + d.name + "\n" + st, bg, Color.BLACK);
            lamp.setTextSize(12);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.dp(this, 92), Ui.dp(this, 46));
            lp.setMargins(Ui.dp(this, 2), 0, Ui.dp(this, 2), 0);
            final int num = d.num;
            final boolean ringing = d.state.equals("ringing");
            lamp.setOnClickListener(v -> {
                if (ringing) p.send(new Msg("pickup").put("ext", num));
                else { digits.setLength(0); digits.append(num); renderDigits(); }
            });
            blfRow.addView(lamp, lp);
        }
        if (blfRow.getChildCount() == 0) {
            blfRow.addView(Ui.text(this, "같은 부서(" + p.myGroup + ") 동료 전화기가 아직 없습니다.", 12, Color.GRAY, false));
        }
    }

    // ------------------------------------------------------------ 버튼 동작

    private void onCall() {
        PhoneClient.CallInfo ringIn = p.find("ringing_in");
        if (ringIn != null) { p.send(new Msg("answer")); return; }
        String d = digits.toString();
        if (d.isEmpty()) { toast("내선번호를 누르세요."); return; }
        digits.setLength(0);
        renderDigits();
        if (d.equals("*8")) { p.send(new Msg("pickup")); return; }
        if (d.startsWith("**") && d.length() > 2) {
            p.send(new Msg("pickup").put("ext", parse(d.substring(2))));
            return;
        }
        int n = parse(d);
        if (n <= 0) { toast("올바른 번호가 아닙니다: " + d); return; }
        if (p.find("active") != null) {
            toast("통화 중입니다. 다른 사람에게 넘기려면 [돌려주기]를 누르세요.");
            digits.append(d);
            renderDigits();
            return;
        }
        p.send(new Msg("dial").put("to", n));
    }

    private void onHold() {
        PhoneClient.CallInfo active = p.find("active");
        PhoneClient.CallInfo heldMe = p.find("held_by_me");
        if (heldMe != null) p.send(new Msg("resume"));
        else if (active != null) p.send(new Msg("hold"));
        else toast("보류할 통화가 없습니다.");
    }

    private void onXfer() {
        PhoneClient.CallInfo active = p.find("active");
        PhoneClient.CallInfo heldMe = p.find("held_by_me");
        PhoneClient.CallInfo ringOut = p.find("ringing_out");
        if (heldMe != null && (active != null || ringOut != null)) {
            p.send(new Msg("xfer_complete"));
            return;
        }
        if (active == null && heldMe == null) { toast("돌려줄 통화가 없습니다."); return; }
        LinearLayout box = Ui.col(this);
        int pad = Ui.dp(this, 20);
        box.setPadding(pad, Ui.dp(this, 8), pad, 0);
        box.addView(Ui.text(this, "누구에게 돌려줄까요? 담당자 내선번호를 입력하세요.", 14, Color.DKGRAY, false));
        EditText num = Ui.edit(this, "예: 201", true);
        num.setText(digits.toString().replaceAll("[^0-9]", ""));
        box.addView(num);
        box.addView(Ui.text(this, "\n• 먼저 알리고 넘기기(권장): 고객은 보류되고, 담당자에게 먼저 용건을 알린 뒤 [넘겨주기 완료].\n• 바로 넘기기: 담당자 전화가 곧바로 울립니다.", 13, Color.GRAY, false));
        new AlertDialog.Builder(this).setTitle("돌려주기")
                .setView(box)
                .setPositiveButton("먼저 알리고 넘기기", (dd, w) -> {
                    int n = parse(num.getText().toString());
                    if (n > 0) { p.send(new Msg("consult").put("to", n)); digits.setLength(0); renderDigits(); }
                })
                .setNeutralButton("바로 넘기기", (dd, w) -> {
                    int n = parse(num.getText().toString());
                    if (n > 0) { p.send(new Msg("xfer").put("to", n)); digits.setLength(0); renderDigits(); }
                })
                .setNegativeButton("취소", null).show();
    }

    private void onPickup() {
        String d = digits.toString().replaceAll("[^0-9]", "");
        digits.setLength(0);
        renderDigits();
        if (!d.isEmpty()) p.send(new Msg("pickup").put("ext", parse(d)));
        else p.send(new Msg("pickup"));
    }

    private void onRec() {
        if (p.audio == null) return;
        if (p.audio.isRecording()) {
            File f = p.audio.stopRecording();
            p.send(new Msg("recnotice").put("on", 0));
            if (f != null) toast("녹음 저장: " + f.getName());
            render();
            return;
        }
        PhoneClient.CallInfo active = p.find("active");
        if (active == null) { toast("통화 중일 때만 녹음할 수 있습니다."); return; }
        File dir = recDir();
        String name = "통화_" + new SimpleDateFormat("MMdd_HHmmss", Locale.KOREA).format(new Date())
                + "_" + active.peer + "_" + active.peerName.replaceAll("[^0-9A-Za-z가-힣]", "") + ".wav";
        try {
            p.audio.startRecording(new File(dir, name));
            p.send(new Msg("recnotice").put("on", 1));
            toast("녹음 시작 (상대방에게 녹음 알림이 갑니다)");
        } catch (Exception e) {
            toast("녹음을 시작할 수 없습니다.");
        }
        render();
    }

    private File recDir() {
        File d = new File(getFilesDir(), "recordings");
        if (!d.exists()) d.mkdirs();
        return d;
    }

    // ------------------------------------------------------------ 대화상자

    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_LONG).show(); }

    private static int parse(String s) {
        try { return Integer.parseInt(s.trim()); } catch (NumberFormatException e) { return 0; }
    }

    private void showText(String title, String text) {
        TextView t = Ui.text(this, text, 15, Color.rgb(30, 30, 30), false);
        int pad = Ui.dp(this, 20);
        t.setPadding(pad, Ui.dp(this, 10), pad, pad);
        t.setLineSpacing(0, 1.2f);
        ScrollView sv = new ScrollView(this);
        sv.addView(t);
        new AlertDialog.Builder(this).setTitle(title).setView(sv).setPositiveButton("닫기", null).show();
    }

    private void showCard(String title, String text) {
        if (text == null || text.isEmpty()) return;
        TextView t = Ui.text(this, text, 18, Color.rgb(40, 20, 100), false);
        int pad = Ui.dp(this, 22);
        t.setPadding(pad, Ui.dp(this, 12), pad, pad);
        t.setLineSpacing(0, 1.25f);
        new AlertDialog.Builder(this).setTitle("📋 " + title).setView(t).setPositiveButton("확인", null).show();
    }

    private String stateKo(String s) {
        switch (s) {
            case "ringing": return "벨 울림";
            case "talking": return "통화 중";
            case "away": return "자리 비움";
            case "offline": return "꺼짐";
            default: return "대기";
        }
    }

    private void directory() {
        List<PhoneClient.DirEntry> list = new ArrayList<>(p.dir);
        String[] items = new String[list.size()];
        for (int i = 0; i < list.size(); i++) {
            PhoneClient.DirEntry d = list.get(i);
            items[i] = d.num + "  " + d.name + "  (" + d.group + ")  - " + stateKo(d.state) + (d.num == p.myExt ? "  ← 나" : "");
        }
        new AlertDialog.Builder(this).setTitle("전화번호부 (누르면 번호 입력)")
                .setItems(items, (dd, w) -> {
                    digits.setLength(0);
                    digits.append(list.get(w).num);
                    renderDigits();
                })
                .setPositiveButton("닫기", null).show();
    }

    private void inbox() {
        List<PhoneClient.InboxItem> list = new ArrayList<>(p.inbox);
        if (list.isEmpty()) { toast("받은 메모나 부재중 전화가 없습니다."); return; }
        String[] items = new String[list.size()];
        for (int i = 0; i < list.size(); i++) {
            PhoneClient.InboxItem it = list.get(i);
            String time = hm.format(new Date(it.time));
            items[i] = (it.read ? "" : "● ") + time + "  "
                    + (it.memo ? "✉ 메모 - " + it.from + " " + it.name : "☎ 부재중 전화 - " + it.from + " " + it.name);
        }
        new AlertDialog.Builder(this).setTitle("메모·부재중")
                .setItems(items, (dd, w) -> {
                    PhoneClient.InboxItem it = list.get(w);
                    it.read = true;
                    render();
                    if (it.memo) {
                        new AlertDialog.Builder(this).setTitle("✉ " + it.from + " " + it.name + " 님의 메모")
                                .setMessage(it.text)
                                .setPositiveButton("전화 걸기", (a, b) -> p.send(new Msg("dial").put("to", it.from)))
                                .setNegativeButton("닫기", null).show();
                    } else {
                        new AlertDialog.Builder(this).setTitle("☎ 부재중 전화")
                                .setMessage(it.from + " " + it.name + " 님이 " + hm.format(new Date(it.time)) + "에 전화했습니다.\n바로 회신 전화를 드리세요.")
                                .setPositiveButton("전화 걸기", (a, b) -> p.send(new Msg("dial").put("to", it.from)))
                                .setNegativeButton("닫기", null).show();
                    }
                })
                .setNeutralButton("모두 읽음", (dd, w) -> { for (PhoneClient.InboxItem it : p.inbox) it.read = true; render(); })
                .setPositiveButton("닫기", null).show();
    }

    /** 전언 메모 양식. toExt: 받는 사람 기본값, caller: 전화하신 분 기본값 */
    private void memoForm(int toExt, String callerDefault) {
        PhoneClient.CallInfo active = p.find("active");
        if (toExt == 0 && active != null && active.note.contains("당겨받음")) {
            toExt = parse(active.note.split(" ")[0]);
            callerDefault = active.peerName + (active.peerGroup.isEmpty() ? "" : " (" + active.peerGroup + ")");
        }
        LinearLayout box = Ui.col(this);
        int pad = Ui.dp(this, 20);
        box.setPadding(pad, Ui.dp(this, 4), pad, 0);
        box.addView(Ui.label(this, "받는 분 내선번호"));
        EditText to = Ui.edit(this, "예: 102", true);
        if (toExt > 0) to.setText(String.valueOf(toExt));
        box.addView(to);
        box.addView(Ui.label(this, "전화하신 분 (소속·이름)"));
        EditText caller = Ui.edit(this, "예: 한빛상사 김민수 과장", false);
        caller.setText(callerDefault);
        box.addView(caller);
        box.addView(Ui.label(this, "연락처"));
        EditText phone = Ui.edit(this, "예: 010-0000-0000 또는 내선", false);
        box.addView(phone);
        box.addView(Ui.label(this, "용건"));
        EditText body = Ui.edit(this, "예: 견적서 금액 확인 요청", false);
        body.setSingleLine(false);
        body.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        body.setMinLines(2);
        box.addView(body);
        CheckBox callback = new CheckBox(this);
        callback.setText("회신 전화 요망");
        callback.setChecked(true);
        box.addView(callback);
        ScrollView sv = new ScrollView(this);
        sv.addView(box);
        new AlertDialog.Builder(this).setTitle("✉ 전언 메모 작성")
                .setView(sv)
                .setPositiveButton("보내기", (dd, w) -> {
                    int t = parse(to.getText().toString());
                    if (t <= 0) { toast("받는 분 내선번호를 입력하세요."); return; }
                    String text = "받는 분: " + t + "\n"
                            + "전화하신 분: " + caller.getText().toString().trim() + "\n"
                            + "연락처: " + phone.getText().toString().trim() + "\n"
                            + "용건: " + body.getText().toString().trim() + "\n"
                            + "회신: " + (callback.isChecked() ? "요망" : "필요 없음") + "\n"
                            + "받은 시각: " + hm.format(new Date()) + "\n"
                            + "받은 사람: " + p.myExt + " " + p.myName + " (" + p.myGroup + ")";
                    p.send(new Msg("memo").put("to", t).put("text", text));
                })
                .setNegativeButton("취소", null).show();
    }

    private void recordings() {
        File[] files = recDir().listFiles();
        if (files == null || files.length == 0) { toast("녹음 파일이 없습니다. 통화 중 [녹음]을 눌러 보세요."); return; }
        Arrays.sort(files, (a, b) -> Long.compare(b.lastModified(), a.lastModified()));
        String[] names = new String[files.length];
        for (int i = 0; i < files.length; i++) names[i] = "▶ " + files[i].getName().replace(".wav", "");
        new AlertDialog.Builder(this).setTitle("녹음 듣기")
                .setItems(names, (dd, w) -> playRecording(files[w]))
                .setPositiveButton("닫기", null).show();
    }

    private void playRecording(File f) {
        stopPlayer();
        try {
            player = new MediaPlayer();
            player.setDataSource(f.getAbsolutePath());
            player.prepare();
            player.start();
        } catch (Exception e) {
            toast("재생할 수 없습니다.");
            return;
        }
        new AlertDialog.Builder(this).setTitle("재생 중")
                .setMessage(f.getName())
                .setPositiveButton("정지", (a, b) -> stopPlayer())
                .setNegativeButton("삭제", (a, b) -> {
                    stopPlayer();
                    new AlertDialog.Builder(this).setTitle("녹음 삭제")
                            .setMessage(f.getName() + "\n이 녹음을 지울까요? 되돌릴 수 없습니다.")
                            .setPositiveButton("삭제", (x, y) -> { if (f.delete()) toast("삭제했습니다."); })
                            .setNegativeButton("취소", null).show();
                })
                .setOnDismissListener(d -> stopPlayer())
                .show();
    }

    private void stopPlayer() {
        if (player != null) {
            try { player.stop(); } catch (Exception ignored) { }
            player.release();
            player = null;
        }
    }

    private void teacherPanel() {
        LinearLayout box = Ui.col(this);
        int pad = Ui.dp(this, 18);
        box.setPadding(pad, Ui.dp(this, 6), pad, 0);
        box.addView(Ui.text(this, "교환기 주소: " + MainActivity.localIps(), 14, Color.rgb(0, 110, 60), true));
        box.addView(Ui.label(this, "접속한 전화기"));
        StringBuilder sb = new StringBuilder();
        int online = 0;
        for (PhoneClient.DirEntry d : p.dir) {
            if (!d.state.equals("offline")) online++;
            sb.append(d.num).append("  ").append(d.name).append("  (").append(d.group).append(")  - ").append(stateKo(d.state)).append('\n');
        }
        box.addView(Ui.text(this, "총 " + online + "대 접속\n" + sb, 14, Color.DKGRAY, false));
        box.addView(Ui.label(this, "상황 카드 보내기"));
        EditText to = Ui.edit(this, "받을 내선번호 (0 = 전체)", true);
        to.setText("0");
        box.addView(to);
        EditText text = Ui.edit(this, "카드 내용", false);
        text.setSingleLine(false);
        text.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        text.setMinLines(3);
        box.addView(text);
        Button pick = Ui.button(this, "예시 카드 고르기", C_MENU, Color.BLACK);
        box.addView(pick, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(this, 44)));
        pick.setOnClickListener(v -> new AlertDialog.Builder(this).setTitle("예시 카드")
                .setItems(Texts.CARDS, (d, w) -> text.setText(Texts.CARDS[w])).show());
        ScrollView sv = new ScrollView(this);
        sv.addView(box);
        new AlertDialog.Builder(this).setTitle("선생님 패널")
                .setView(sv)
                .setPositiveButton("카드 보내기", (d, w) -> {
                    String t = text.getText().toString().trim();
                    if (t.isEmpty()) { toast("카드 내용을 입력하세요."); return; }
                    p.send(new Msg("card").put("to", parse(to.getText().toString().isEmpty() ? "0" : to.getText().toString())).put("text", t));
                })
                .setNegativeButton("닫기", null).show();
    }

    // ------------------------------------------------------------ 교환기 알림

    @Override public void onUpdate() { render(); }

    @Override
    public void onEvent(String kind, String text, int ext) {
        if ((kind.equals("away") || kind.equals("noanswer") || kind.equals("busy") || kind.equals("rejected")) && ext > 0) {
            new AlertDialog.Builder(this).setTitle("연결되지 않았습니다")
                    .setMessage(text + "\n\n메모를 남기시겠어요?")
                    .setPositiveButton("메모 남기기", (d, w) -> memoForm(ext, p.myName + " (" + p.myGroup + ", 내선 " + p.myExt + ")"))
                    .setNegativeButton("닫기", null).show();
            return;
        }
        toast(text);
    }

    @Override
    public void onCard(String from, String text) { showCard("상황 카드 (" + from + ")", text); }

    @Override
    public void onInbox(PhoneClient.InboxItem item) {
        toast(item.memo ? "✉ " + item.from + " " + item.name + " 님의 메모가 왔습니다." : "☎ 부재중 전화: " + item.from + " " + item.name);
    }

    @Override
    public void onDisconnected(String why) {
        if (isFinishing()) return;
        render();
        new AlertDialog.Builder(this).setTitle("연결 끊김")
                .setMessage(why)
                .setPositiveButton("처음 화면으로", (d, w) -> quit())
                .setCancelable(false).show();
    }
}
