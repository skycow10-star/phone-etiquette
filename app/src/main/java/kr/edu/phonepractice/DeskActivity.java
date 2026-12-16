package kr.edu.phonepractice;

import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.List;

/**
 * 사무실 전화기 모양 (가로 화면). 교환기 설정에 따라
 * 사무실 키폰(버튼형) 또는 학교 일반 전화기(플래시형)로 그린다.
 */
public class DeskActivity extends BasePhoneActivity {
    private boolean school;
    private boolean offhook, speakerMode, xferMode, endedWhileOff;
    private final StringBuilder digits = new StringBuilder();
    private String lastDialed = "";
    private int prevCalls;
    private long callStart;
    private int lastActiveId = -1;

    private FrameLayout handsetBox;
    private View handset;
    private TextView handsetLbl;
    private TextView lcd1, lcd2, lcdTop, statusTitle, statusSub;
    private View msgLamp;
    private LinearLayout blfBox, cardBox;
    private TextView postit, memoBtnTv;
    private final java.util.Map<String, Button> fkeys = new java.util.HashMap<>();
    private final java.util.Map<String, View> fleds = new java.util.HashMap<>();
    private final Runnable tick = new Runnable() {
        @Override public void run() { if (p != null && p.find("active") != null) render(); h.postDelayed(this, 1000); }
    };
    private final Runnable dialZero = () -> {
        if (digits.toString().equals("0")) { digits.setLength(0); handleNumber("0"); }
    };

    @Override protected String opsMode() { return school ? "school" : "keyphone"; }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (p == null) return;
        build();
        h.post(tick);
    }

    @Override
    protected void onDestroy() {
        h.removeCallbacks(tick);
        p.sounds.stopDialTone();
        super.onDestroy();
    }

    private void build() {
        school = "school".equals(p.phoneType);
        fkeys.clear();
        fleds.clear();
        LinearLayout root = Ui.row(this);
        root.setGravity(Gravity.FILL);
        int pad = Ui.dp(this, 10);
        root.setPadding(pad, pad, pad, pad);
        root.setBackgroundColor(school ? Color.rgb(207, 201, 188) : Color.rgb(220, 221, 217));
        root.addView(buildHandset(), new LinearLayout.LayoutParams(Ui.dp(this, 132), ViewGroup.LayoutParams.MATCH_PARENT));
        View center = school ? buildSchoolBody() : buildKeyphoneBody();
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
        clp.leftMargin = Ui.dp(this, 10);
        root.addView(center, clp);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(Ui.dp(this, 250), ViewGroup.LayoutParams.MATCH_PARENT);
        rlp.leftMargin = Ui.dp(this, 10);
        root.addView(buildSide(), rlp);
        setContentView(root);
    }

    // ------------------------------------------------------------ 수화기

    private View buildHandset() {
        handsetBox = new FrameLayout(this);
        int recess = school ? Color.rgb(226, 222, 210) : Color.rgb(203, 204, 199);
        handsetBox.setBackground(Ui.rounded(recess, Ui.dp(this, 22)));
        FrameLayout hs = new FrameLayout(this);
        int body = school ? Color.rgb(244, 242, 236) : Color.rgb(59, 63, 70);
        int cap = school ? Color.rgb(230, 227, 218) : Color.rgb(74, 79, 87);
        hs.setBackground(Ui.rounded(body, Ui.dp(this, 30), Ui.dp(this, 1), school ? Color.rgb(214, 210, 198) : Color.rgb(40, 44, 50)));
        View ear = new View(this);
        ear.setBackground(Ui.rounded(cap, Ui.dp(this, 14)));
        hs.addView(ear, new FrameLayout.LayoutParams(Ui.dp(this, 62), Ui.dp(this, 34), Gravity.TOP | Gravity.CENTER_HORIZONTAL));
        ((FrameLayout.LayoutParams) ear.getLayoutParams()).topMargin = Ui.dp(this, 16);
        View mouth = new View(this);
        mouth.setBackground(Ui.rounded(cap, Ui.dp(this, 14)));
        hs.addView(mouth, new FrameLayout.LayoutParams(Ui.dp(this, 62), Ui.dp(this, 34), Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL));
        ((FrameLayout.LayoutParams) mouth.getLayoutParams()).bottomMargin = Ui.dp(this, 16);
        hs.setContentDescription("수화기");
        hs.setOnClickListener(v -> onHandset());
        handset = hs;
        FrameLayout.LayoutParams hlp = new FrameLayout.LayoutParams(Ui.dp(this, 96), ViewGroup.LayoutParams.MATCH_PARENT, Gravity.CENTER_HORIZONTAL);
        hlp.topMargin = Ui.dp(this, 10);
        hlp.bottomMargin = Ui.dp(this, 30);
        handsetBox.addView(hs, hlp);
        handsetLbl = Ui.text(this, "", 11, Ui.GRAY, true);
        Ui.center(handsetLbl);
        handsetBox.addView(handsetLbl, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM));
        ((FrameLayout.LayoutParams) handsetLbl.getLayoutParams()).bottomMargin = Ui.dp(this, 8);
        return handsetBox;
    }

    // ------------------------------------------------------------ 사무실 키폰 몸체

    private View buildKeyphoneBody() {
        LinearLayout c = Ui.col(this);
        LinearLayout lcd = Ui.col(this);
        lcd.setBackground(Ui.rounded(Color.rgb(183, 199, 157), Ui.dp(this, 8), Ui.dp(this, 4), Color.rgb(58, 62, 68)));
        lcd.setPadding(Ui.dp(this, 10), Ui.dp(this, 5), Ui.dp(this, 10), Ui.dp(this, 4));
        lcdTop = Ui.text(this, "", 11, Color.rgb(51, 70, 31), false);
        lcd.addView(lcdTop);
        lcd1 = Ui.text(this, "", 19, Color.rgb(29, 42, 16), true);
        lcd1.setSingleLine(true);
        lcd.addView(lcd1);
        lcd2 = Ui.text(this, "", 13, Color.rgb(29, 42, 16), false);
        lcd2.setSingleLine(true);
        lcd.addView(lcd2);
        LinearLayout soft = Ui.row(this);
        String[] softNames = {"전화번호부", "메모", "녹음", "자리비움"};
        for (String s : softNames) {
            TextView t = Ui.text(this, s, 10, Color.rgb(43, 58, 24), false);
            Ui.center(t);
            soft.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
        lcd.addView(soft);
        c.addView(lcd, Ui.matchWrap());
        // 소프트키
        LinearLayout sk = Ui.row(this);
        for (int i = 0; i < 4; i++) {
            Button b = Ui.button(this, "", Color.rgb(169, 171, 166), Ui.INK);
            b.setContentDescription(softNames[i]);
            final int idx = i;
            b.setOnClickListener(v -> {
                if (idx == 0) directory();
                else if (idx == 1) inbox();
                else if (idx == 2) toggleRecording();
                else p.send(new Msg("away").put("on", p.away ? 0 : 1));
            });
            sk.addView(b, Ui.weight(this, 18, 4));
        }
        c.addView(sk, Ui.matchWrap(this, 4));
        LinearLayout lower = Ui.row(this);
        lower.setGravity(Gravity.TOP);
        lower.addView(buildKeypad(false), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1.6f));
        LinearLayout fk = Ui.col(this);
        String[][] fns = {{"보류", "hold"}, {"돌려주기", "xfer"}, {"당겨받기", "pickup"}, {"재다이얼", "redial"}, {"스피커", "speaker"}};
        for (String[] f : fns) fk.addView(fkey(f[0]), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        LinearLayout.LayoutParams flp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
        flp.leftMargin = Ui.dp(this, 8);
        lower.addView(fk, flp);
        c.addView(lower, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        ((LinearLayout.LayoutParams) lower.getLayoutParams()).topMargin = Ui.dp(this, 6);
        return c;
    }

    private View fkey(String name) {
        FrameLayout f = new FrameLayout(this);
        Button b = Ui.button(this, "    " + name, Color.rgb(74, 79, 87), Color.WHITE);
        b.setTextSize(13);
        b.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        b.setOnClickListener(v -> onFn(name));
        f.addView(b, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        View led = new View(this);
        led.setBackground(Ui.oval(Color.rgb(154, 157, 159)));
        FrameLayout.LayoutParams llp = new FrameLayout.LayoutParams(Ui.dp(this, 8), Ui.dp(this, 8), Gravity.CENTER_VERTICAL | Gravity.START);
        llp.leftMargin = Ui.dp(this, 9);
        f.addView(led, llp);
        led.setElevation(Ui.dp(this, 4));
        fkeys.put(name, b);
        fleds.put(name, led);
        FrameLayout wrap = new FrameLayout(this);
        FrameLayout.LayoutParams wl = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        wl.setMargins(0, Ui.dp(this, 3), 0, Ui.dp(this, 3));
        wrap.addView(f, wl);
        return wrap;
    }

    private View buildKeypad(boolean ovalKeys) {
        GridLayout g = new GridLayout(this);
        g.setColumnCount(3);
        g.setRowCount(4);
        String[][] keys = {{"1", ""}, {"2", "ABC"}, {"3", "DEF"}, {"4", "GHI"}, {"5", "JKL"}, {"6", "MNO"},
                {"7", "PQRS"}, {"8", "TUV"}, {"9", "WXYZ"}, {"*", ""}, {"0", ""}, {"#", ""}};
        for (String[] k : keys) {
            Button b = Ui.button(this, k[1].isEmpty() ? k[0] : k[0] + " " + k[1], Color.rgb(247, 246, 242), Ui.INK);
            b.setTextSize(k[1].isEmpty() ? 20 : 17);
            b.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
            b.setBackground(Ui.rounded(ovalKeys ? Color.rgb(251, 250, 246) : Color.rgb(247, 246, 242), Ui.dp(this, ovalKeys ? 22 : 9), Ui.dp(this, 1), Color.rgb(196, 193, 183)));
            b.setOnClickListener(v -> onKey(k[0].charAt(0)));
            GridLayout.LayoutParams lp = new GridLayout.LayoutParams(GridLayout.spec(GridLayout.UNDEFINED, 1f), GridLayout.spec(GridLayout.UNDEFINED, 1f));
            lp.width = 0;
            lp.height = 0;
            lp.setMargins(Ui.dp(this, 4), Ui.dp(this, 3), Ui.dp(this, 4), Ui.dp(this, 3));
            g.addView(b, lp);
        }
        return g;
    }

    // ------------------------------------------------------------ 학교 일반 전화기 몸체

    private View buildSchoolBody() {
        LinearLayout c = Ui.col(this);
        c.setBackground(Ui.rounded(Color.rgb(238, 235, 225), Ui.dp(this, 18), Ui.dp(this, 1), Color.rgb(217, 213, 201)));
        c.setPadding(Ui.dp(this, 14), Ui.dp(this, 10), Ui.dp(this, 14), Ui.dp(this, 8));
        LinearLayout top = Ui.row(this);
        TextView label = Ui.text(this, "내선 " + p.myExt, 15, Color.rgb(51, 51, 51), true);
        Ui.center(label);
        label.setBackground(Ui.rounded(Color.rgb(201, 240, 122), Ui.dp(this, 3), Ui.dp(this, 1), Color.rgb(169, 201, 94)));
        top.addView(label, Ui.fixed(this, 130, 30));
        top.addView(Ui.spacer(this));
        LinearLayout lampBox = Ui.col(this);
        lampBox.setGravity(Gravity.CENTER_HORIZONTAL);
        msgLamp = new View(this);
        lampBox.addView(msgLamp, Ui.fixed(this, 80, 20));
        lampBox.addView(Ui.text(this, "메시지 램프", 9, Ui.MUTED, false));
        lampBox.setOnClickListener(v -> inbox());
        top.addView(lampBox);
        c.addView(top, Ui.matchWrap());
        c.addView(buildKeypad(true), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        LinearLayout bottom = Ui.row(this);
        LinearLayout small = Ui.col(this);
        small.addView(smallBtn("벨선택/송화차단"));
        small.addView(smallBtn("플래시"));
        bottom.addView(small);
        bottom.addView(Ui.spacer(this));
        Button redial = Ui.button(this, "재다이얼", Color.rgb(94, 98, 102), Color.WHITE);
        redial.setTextSize(12);
        redial.setBackground(Ui.oval(Color.rgb(94, 98, 102)));
        redial.setOnClickListener(v -> onFn("재다이얼"));
        bottom.addView(redial, Ui.fixed(this, 60, 60));
        c.addView(bottom, Ui.matchWrap(this, 4));
        return c;
    }

    private View smallBtn(String name) {
        LinearLayout box = Ui.row(this);
        Button b = Ui.button(this, "", Color.rgb(163, 166, 168), Ui.INK);
        b.setContentDescription(name);
        b.setOnClickListener(v -> onFn(name));
        box.addView(b, Ui.fixed(this, 52, 18));
        TextView t = Ui.text(this, "  " + name, 12, Color.rgb(43, 47, 53), true);
        box.addView(t);
        box.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 4));
        fkeys.put(name, b);
        return box;
    }

    // ------------------------------------------------------------ 오른쪽: 상태·사용법·포스트잇

    private View buildSide() {
        LinearLayout s = Ui.col(this);
        if (school) {
            LinearLayout st = Ui.col(this);
            st.setBackground(Ui.rounded(Color.rgb(31, 36, 48), Ui.dp(this, 10)));
            st.setPadding(Ui.dp(this, 10), Ui.dp(this, 6), Ui.dp(this, 10), Ui.dp(this, 6));
            st.addView(Ui.text(this, "연습 도우미 · 실제 전화기엔 표시창이 없어요", 9, Color.rgb(169, 177, 191), false));
            statusTitle = Ui.text(this, "", 16, Color.WHITE, true);
            statusTitle.setSingleLine(true);
            st.addView(statusTitle);
            statusSub = Ui.text(this, "", 11, Color.rgb(213, 218, 227), false);
            statusSub.setSingleLine(true);
            st.addView(statusSub);
            s.addView(st, Ui.matchWrap());
        } else {
            LinearLayout head = Ui.row(this);
            head.addView(Ui.text(this, p.myGroup + " 동료 · 빨강 = 울림", 10, Ui.GRAY, true), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            head.addView(Ui.text(this, "메시지 ", 10, Ui.GRAY, true));
            msgLamp = new View(this);
            msgLamp.setOnClickListener(v -> inbox());
            head.addView(msgLamp, Ui.fixed(this, 24, 9));
            s.addView(head, Ui.matchWrap());
            blfBox = Ui.col(this);
            blfBox.setBackground(Ui.rounded(Color.rgb(203, 204, 199), Ui.dp(this, 8)));
            blfBox.setPadding(Ui.dp(this, 5), Ui.dp(this, 5), Ui.dp(this, 5), Ui.dp(this, 5));
            s.addView(blfBox, Ui.matchWrap(this, 4));
        }
        cardBox = Ui.col(this);
        cardBox.setBackground(Ui.rounded(Color.WHITE, Ui.dp(this, 4)));
        cardBox.setPadding(Ui.dp(this, 7), Ui.dp(this, 5), Ui.dp(this, 7), Ui.dp(this, 5));
        s.addView(cardBox, Ui.matchWrap(this, 6));
        postit = Ui.text(this, "", 12, Color.rgb(74, 58, 0), false);
        postit.setBackgroundColor(Color.rgb(255, 233, 138));
        postit.setPadding(Ui.dp(this, 9), Ui.dp(this, 7), Ui.dp(this, 9), Ui.dp(this, 7));
        postit.setRotation(-1.2f);
        postit.setLineSpacing(0, 1.15f);
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        plp.topMargin = Ui.dp(this, 6);
        s.addView(postit, plp);
        LinearLayout menu = Ui.row(this);
        String[] names = {"번호부", "메모", "연습", "메뉴"};
        for (int i = 0; i < names.length; i++) {
            Button b = Ui.button(this, names[i], Color.rgb(246, 242, 234), Color.rgb(58, 50, 38));
            b.setTextSize(12);
            b.setBackground(Ui.rounded(Color.rgb(246, 242, 234), Ui.dp(this, 8), Ui.dp(this, 1), Color.rgb(207, 198, 182)));
            final int idx = i;
            b.setOnClickListener(v -> {
                if (idx == 0) directory();
                else if (idx == 1) inbox();
                else if (idx == 2) practiceMenu();
                else moreMenu();
            });
            if (i == 1) memoBtnTv = b;
            menu.addView(b, Ui.weight(this, 34, 2));
        }
        s.addView(menu, Ui.matchWrap(this, 6));
        return s;
    }

    // ------------------------------------------------------------ 동작

    private void setOffhook(boolean on) {
        offhook = on;
        endedWhileOff = false;
        if (!on) {
            p.sounds.stopDialTone();
            digits.setLength(0);
            xferMode = false;
            speakerMode = false;
            if (p.audio != null) p.audio.setSpeaker(false);
        }
    }

    private void onHandset() {
        if (!offhook) {
            setOffhook(true);
            if (p.find("ringing_in") != null) p.send(new Msg("answer"));
            else if (p.idle()) p.sounds.startDialTone();
        } else {
            if (consultState()) p.send(new Msg("xfer_complete"));
            else if (xferMode && p.find("held_by_me") != null) {
                toast("고객이 보류 중이에요. " + (school ? "[플래시]" : "[보류]") + "로 돌아가거나 담당자에게 걸어 돌려주세요.");
                return;
            } else if (!p.idle()) p.send(new Msg("hangup"));
            setOffhook(false);
        }
        render();
    }

    private void onKey(char k) {
        p.sounds.key(k);
        if (!offhook) { setOffhook(true); speakerMode = true; }
        PhoneClient.CallInfo active = p.find("active");
        if (active != null && !xferMode) { flashLcd(String.valueOf(k)); return; }
        if (p.find("ringing_in") != null && p.find("active") == null) return;
        digits.append(k);
        String d = digits.toString();
        if (school) {
            if (d.equals("#") && !xferMode) { digits.setLength(0); p.send(new Msg("pickup")); }
            else if (d.equals("0")) { h.removeCallbacks(dialZero); h.postDelayed(dialZero, 1500); }
            else if (d.matches("\\d{3}")) { digits.setLength(0); h.removeCallbacks(dialZero); handleNumber(d); }
            else if (!d.matches("\\d*")) digits.setLength(0);
        } else {
            if (!p.pickupCode.isEmpty() && d.equals(p.pickupCode) && !xferMode) { digits.setLength(0); p.send(new Msg("pickup")); }
            else if (k == '#') {
                String num = d.substring(0, d.length() - 1);
                digits.setLength(0);
                if (num.matches("\\d+")) handleNumber(num);
            }
        }
        render();
    }

    private void handleNumber(String num) {
        int n = parse(num);
        lastDialed = num;
        p.sounds.stopDialTone();
        if (xferMode) {
            xferMode = false;
            p.send(new Msg("consult").put("to", n));
        } else {
            p.send(new Msg("dial").put("to", n));
        }
    }

    private void onFn(String name) {
        PhoneClient.CallInfo active = p.find("active");
        PhoneClient.CallInfo heldMe = p.find("held_by_me");
        switch (name) {
            case "보류":
                if (consultState()) { p.send(new Msg("xfer_cancel")); xferMode = false; }
                else if (xferMode) { p.send(new Msg("resume")); xferMode = false; }
                else if (active != null) p.send(new Msg("hold"));
                else if (heldMe != null) p.send(new Msg("resume"));
                break;
            case "돌려주기":
                if (consultState()) p.send(new Msg("xfer_complete"));
                else if (xferMode) { p.send(new Msg("resume")); xferMode = false; }
                else if (active != null) { p.send(new Msg("hold")); xferMode = true; digits.setLength(0); }
                else toast("통화 중일 때 돌려줄 수 있어요.");
                break;
            case "플래시":
                if (consultState()) { p.send(new Msg("xfer_cancel")); xferMode = false; }
                else if (xferMode) { p.send(new Msg("resume")); xferMode = false; }
                else if (active != null) { p.send(new Msg("hold")); xferMode = true; digits.setLength(0); }
                else if (heldMe != null) p.send(new Msg("resume"));
                else toast("플래시는 통화 중에 써요. (돌려주기·잠깐 대기)");
                break;
            case "당겨받기":
                if (!offhook) setOffhook(true);
                p.sounds.stopDialTone();
                String d = digits.toString().replaceAll("[^0-9]", "");
                digits.setLength(0);
                if (!d.isEmpty()) p.send(new Msg("pickup").put("ext", parse(d)));
                else p.send(new Msg("pickup"));
                break;
            case "재다이얼":
                if (lastDialed.isEmpty()) { toast("다시 걸 번호가 없어요."); break; }
                if (!offhook) { setOffhook(true); speakerMode = true; }
                handleNumber(lastDialed);
                break;
            case "스피커":
                if (!offhook) {
                    setOffhook(true);
                    speakerMode = true;
                    if (p.audio != null) p.audio.setSpeaker(true);
                    if (p.find("ringing_in") != null) p.send(new Msg("answer"));
                    else if (p.idle()) p.sounds.startDialTone();
                } else {
                    speakerMode = !speakerMode;
                    if (p.audio != null) p.audio.setSpeaker(speakerMode);
                }
                break;
            case "벨선택/송화차단":
                if (!p.idle()) { p.setMuted(!p.muted); toast(p.muted ? "송화차단: 상대에게 내 목소리가 안 들려요." : "송화차단 해제"); }
                else toast("벨소리는 휴대폰에 설정된 벨소리를 써요.");
                break;
            default:
                break;
        }
        render();
    }

    private void flashLcd(String s) {
        if (lcd2 != null) lcd2.setText("눌린 키: " + s);
    }

    @Override
    protected void dialFromList(int num) {
        if (!offhook) { setOffhook(true); speakerMode = true; }
        handleNumber(String.valueOf(num));
        render();
    }

    // ------------------------------------------------------------ 그리기

    @Override
    protected void render() {
        if (p == null || cardBox == null) return;
        if (school != "school".equals(p.phoneType)) { build(); }
        PhoneClient.CallInfo active = p.find("active");
        PhoneClient.CallInfo ringIn = p.find("ringing_in");
        PhoneClient.CallInfo ringOut = p.find("ringing_out");
        PhoneClient.CallInfo heldMe = p.find("held_by_me");
        PhoneClient.CallInfo heldPeer = p.find("held_by_peer");
        boolean consult = consultState();

        int nCalls = p.calls.size();
        if (offhook && prevCalls > 0 && nCalls == 0) endedWhileOff = true;
        if (nCalls > 0) endedWhileOff = false;
        prevCalls = nCalls;
        if (xferMode && heldMe == null && !consult) xferMode = false;
        if (active != null && active.id != lastActiveId) { lastActiveId = active.id; callStart = System.currentTimeMillis(); }
        if (!p.idle()) p.sounds.stopDialTone();

        // 수화기
        handset.setRotation(offhook ? -9 : 0);
        handset.setTranslationX(offhook ? Ui.dp(this, 10) : 0);
        handset.setTranslationY(offhook ? -Ui.dp(this, 6) : 0);
        handset.setElevation(offhook ? Ui.dp(this, 10) : Ui.dp(this, 2));
        boolean ringing = ringIn != null && active == null;
        handsetLbl.setText(offhook ? "수화기 들림 · 누르면 내려놓기" : ringing ? "벨이 울려요 · 눌러서 들기" : "누르면 수화기 들기");
        handsetLbl.setTextColor(offhook ? Ui.DGREEN : ringing ? Ui.DRED : Ui.GRAY);
        int recess = school ? Color.rgb(226, 222, 210) : Color.rgb(203, 204, 199);
        handsetBox.setBackground(ringing ? Ui.rounded(recess, Ui.dp(this, 22), Ui.dp(this, 3), Ui.RED) : Ui.rounded(recess, Ui.dp(this, 22)));

        // 상태 글자
        String l1, l2;
        if (p.reconnecting) { l1 = "다시 연결 중…"; l2 = "와이파이 확인 중"; }
        else if (ringing) { l1 = "전화 왔습니다"; l2 = who(ringIn); }
        else if (consult) {
            PhoneClient.CallInfo cur = active != null ? active : ringOut;
            l1 = (active != null ? "담당자 " : "호출 중 ") + cur.peer + " " + cur.peerName;
            l2 = "보류: " + heldMe.peer + " " + heldMe.peerName + " · " + (school ? "알리고 수화기 내려놓기" : "알리고 수화기 내려놓기");
        } else if (xferMode) {
            l1 = "돌려주기: " + digits + "_";
            l2 = "고객 대기 중 · " + (school ? "내선번호 3자리" : "내선번호 + #");
        } else if (active != null) {
            long s = callStart > 0 ? (System.currentTimeMillis() - callStart) / 1000 : 0;
            l1 = String.format(java.util.Locale.KOREA, "통화 중 %02d:%02d", s / 60, s % 60) + (p.muted ? " (송화차단)" : "");
            l2 = who(active);
        } else if (ringOut != null) { l1 = "연결 중…"; l2 = who(ringOut); }
        else if (heldMe != null) { l1 = "보류 중"; l2 = who(heldMe); }
        else if (heldPeer != null) { l1 = "상대방 보류"; l2 = who(heldPeer) + " · ♪"; }
        else if (endedWhileOff) { l1 = "통화 종료"; l2 = "수화기를 내려놓으세요"; }
        else if (offhook) { l1 = digits.length() == 0 ? "발신음" : digits.toString(); l2 = school ? "내선번호를 누르세요" : "내선번호 + #"; }
        else { l1 = p.away ? "자리 비움" : "대기"; int u = p.unreadCount(); l2 = u > 0 ? "새 메모·부재중 " + u + "건" : ""; }
        if (school) { statusTitle.setText(l1); statusSub.setText(l2); }
        else {
            lcd1.setText(l1);
            lcd2.setText(l2);
            lcdTop.setText(p.myExt + " " + p.myName + " · " + p.myGroup + "    " + new java.text.SimpleDateFormat("MM/dd HH:mm", java.util.Locale.KOREA).format(new java.util.Date()));
        }

        // 램프
        boolean lamp = p.hasUnreadMemo() || ringing;
        msgLamp.setBackground(Ui.rounded(lamp ? Color.rgb(239, 59, 66) : (school ? Color.rgb(58, 61, 66) : Color.rgb(154, 157, 159)), Ui.dp(this, 10)));
        if (memoBtnTv != null) memoBtnTv.setText(p.unreadCount() > 0 ? "메모 (" + p.unreadCount() + ")" : "메모");

        // 기능 키 불빛
        if (!school) {
            led("보류", heldMe != null && !xferMode && !consult ? Color.rgb(239, 59, 66) : 0, false);
            led("돌려주기", xferMode || consult ? Color.rgb(245, 158, 11) : 0, xferMode || consult);
            led("당겨받기", 0, ringingColleague() != null && p.idle());
            led("스피커", speakerMode && offhook ? Color.rgb(34, 197, 94) : 0, false);
            renderBlf();
        } else {
            Button fl = fkeys.get("플래시");
            if (fl != null) fl.setBackground(Ui.rounded(xferMode || consult ? Ui.AMBER : Color.rgb(163, 166, 168), Ui.dp(this, 9)));
            Button mt = fkeys.get("벨선택/송화차단");
            if (mt != null) mt.setBackground(Ui.rounded(p.muted ? Ui.AMBER : Color.rgb(163, 166, 168), Ui.dp(this, 9)));
        }

        renderCard(active, ringing, consult);
        postit.setText(hintText());
    }

    private void led(String key, int color, boolean highlight) {
        View l = fleds.get(key);
        if (l != null) l.setBackground(Ui.oval(color == 0 ? Color.rgb(154, 157, 159) : color));
        Button b = fkeys.get(key);
        if (b != null) {
            b.setBackground(Ui.rounded(highlight ? Color.rgb(242, 181, 68) : Color.rgb(74, 79, 87), Ui.dp(this, 8)));
            b.setTextColor(highlight ? Ui.INK : Color.WHITE);
        }
    }

    private void renderBlf() {
        blfBox.removeAllViews();
        List<PhoneClient.DirEntry> mates = sameGroup();
        LinearLayout row = null;
        int count = Math.max(4, Math.min(6, mates.size() + (mates.size() % 2)));
        for (int i = 0; i < count; i++) {
            if (i % 2 == 0) { row = Ui.row(this); blfBox.addView(row, Ui.matchWrap(this, i == 0 ? 0 : 4)); }
            PhoneClient.DirEntry d = i < mates.size() ? mates.get(i) : null;
            LinearLayout k = Ui.row(this);
            k.setBackground(Ui.rounded(Color.rgb(236, 237, 234), Ui.dp(this, 6)));
            k.setPadding(Ui.dp(this, 6), 0, Ui.dp(this, 6), 0);
            View led = new View(this);
            int c = Color.rgb(154, 157, 159);
            if (d != null) {
                switch (d.state) {
                    case "ringing": c = Color.rgb(239, 59, 66); break;
                    case "talking": c = Color.rgb(245, 158, 11); break;
                    case "idle": c = Color.rgb(34, 197, 94); break;
                    default: break;
                }
            }
            led.setBackground(Ui.oval(c));
            k.addView(led, Ui.fixed(this, 9, 9));
            TextView t = Ui.text(this, d == null ? "" : "  " + d.num + " " + d.name, 12, Ui.INK, false);
            t.setSingleLine(true);
            k.addView(t);
            if (d != null) {
                final int num = d.num;
                final boolean ring = d.state.equals("ringing");
                k.setOnClickListener(v -> {
                    if (ring) { if (!offhook) setOffhook(true); p.sounds.stopDialTone(); p.send(new Msg("pickup").put("ext", num)); }
                    else dialFromList(num);
                });
            }
            LinearLayout.LayoutParams lp = Ui.weight(this, 28, 0);
            lp.setMargins(Ui.dp(this, 2), 0, Ui.dp(this, 2), 0);
            row.addView(k, lp);
        }
    }

    private void renderCard(PhoneClient.CallInfo active, boolean ringing, boolean consult) {
        cardBox.removeAllViews();
        TextView title = Ui.text(this, school ? "학교 전화기 사용법" : "전화 사용법", 11, Ui.NAVY, true);
        cardBox.addView(title);
        String[][] rows = school ? new String[][]{
                {"call", "내선 걸기", "수화기 들고 내선번호"},
                {"pickup", "당겨받기", "수화기 들고 #"},
                {"xfer", "돌려주기", "[플래시] + 내선 → 내려놓기"},
                {"back", "안 받으면", "[플래시] → 고객과 통화"}}
                : new String[][]{
                {"call", "내선 걸기", "내선번호 + #"},
                {"pickup", "당겨받기", "수화기 들고 [당겨받기]"},
                {"xfer", "돌려주기", "[돌려주기] + 내선 + # → 내려놓기"},
                {"back", "안 받으면", "[보류] → 고객과 다시 통화"}};
        String hi = "";
        if (consult) hi = "back";
        else if (xferMode || active != null) hi = "xfer";
        else if (ringingColleague() != null) hi = "pickup";
        else if (offhook && !ringing) hi = "call";
        for (String[] r : rows) {
            LinearLayout line = Ui.row(this);
            boolean on = r[0].equals(hi);
            if (on) line.setBackground(Ui.rounded(Color.rgb(255, 241, 194), Ui.dp(this, 3)));
            line.setPadding(Ui.dp(this, 3), Ui.dp(this, 2), Ui.dp(this, 3), Ui.dp(this, 2));
            line.addView(Ui.text(this, r[1], 11, Color.rgb(55, 65, 81), on), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.8f));
            TextView v = Ui.text(this, r[2], 11, Color.rgb(17, 24, 39), true);
            v.setGravity(Gravity.END);
            line.addView(v, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.6f));
            cardBox.addView(line);
        }
    }
}
