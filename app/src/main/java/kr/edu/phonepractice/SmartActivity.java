package kr.edu.phonepractice;

import android.app.AlertDialog;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/** 스마트폰 통화 앱 모양. */
public class SmartActivity extends BasePhoneActivity {
    private final StringBuilder digits = new StringBuilder();
    // 키패드(대기) 화면
    private LinearLayout keypadScreen, chipRow;
    private TextView meTv, hintTv, numberTv, subTv, reconnTv;
    private Button awayBtn;
    private TextView[] tabLabels;
    // 당겨받기 알림
    private LinearLayout banner;
    private TextView bannerSub;
    // 통화 화면
    private LinearLayout callScreen, heldCard, gridBox, consultBox, incomingBox, deptBox;
    private TextView callTop, avatar, nameTv, infoTv, statusTv, callHint, heldTv;
    private LinearLayout holdBtn, muteBtn, spkBtn, recBtn;
    private TextView holdLbl, muteLbl, spkLbl, recLbl;
    private long callStart;
    private int lastActiveId = -1;
    private final Runnable ticker = new Runnable() {
        @Override public void run() { if (callScreen != null && callScreen.getVisibility() == View.VISIBLE) updateTimer(); h.postDelayed(this, 1000); }
    };

    @Override protected String opsMode() { return "smart"; }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (p == null) return;
        FrameLayout root = new FrameLayout(this);
        root.addView(buildKeypad());
        root.addView(buildCall());
        root.addView(buildBanner(), new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP));
        setContentView(root);
        h.post(ticker);
    }

    @Override
    protected void onDestroy() {
        h.removeCallbacks(ticker);
        super.onDestroy();
    }

    // ------------------------------------------------------------ 키패드 화면

    private View buildKeypad() {
        keypadScreen = Ui.col(this);
        keypadScreen.setBackgroundColor(Color.WHITE);
        LinearLayout body = Ui.col(this);
        int pad = Ui.dp(this, 16);
        body.setPadding(pad, Ui.dp(this, 10), pad, 0);

        LinearLayout top = Ui.row(this);
        meTv = Ui.text(this, "", 14, Color.rgb(55, 65, 81), true);
        top.addView(meTv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        awayBtn = Ui.outline(this, "자리 비움");
        awayBtn.setTextSize(12);
        awayBtn.setOnClickListener(v -> p.send(new Msg("away").put("on", p.away ? 0 : 1)));
        top.addView(awayBtn, Ui.fixed(this, 92, 34));
        body.addView(top, Ui.fixed(this, 0, 44));

        reconnTv = Ui.chip(this, "다시 연결하는 중…", Color.rgb(255, 244, 229), Ui.DAMBER);
        body.addView(reconnTv, Ui.matchWrap(this, 4));

        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        chipRow = Ui.row(this);
        hs.addView(chipRow);
        body.addView(hs, Ui.matchWrap(this, 6));

        hintTv = Ui.hint(this, "");
        body.addView(hintTv, Ui.matchWrap(this, 8));

        numberTv = Ui.text(this, "", 38, Color.rgb(17, 24, 39), false);
        Ui.center(numberTv);
        numberTv.setLetterSpacing(0.08f);
        body.addView(numberTv, Ui.matchWrap(this, 12));
        subTv = Ui.text(this, "", 14, Ui.BLUE, true);
        Ui.center(subTv);
        body.addView(subTv, Ui.matchWrap());

        GridLayout grid = new GridLayout(this);
        grid.setColumnCount(3);
        String[] keys = {"1", "2", "3", "4", "5", "6", "7", "8", "9", "*", "0", "#"};
        for (String k : keys) {
            Button kb = Ui.button(this, k, Color.rgb(238, 241, 245), Color.rgb(17, 24, 39));
            kb.setTextSize(28);
            kb.setBackground(Ui.oval(Color.rgb(238, 241, 245)));
            kb.setOnClickListener(v -> { p.sounds.key(k.charAt(0)); digits.append(k); renderNumber(); });
            if (k.equals("0")) kb.setOnLongClickListener(v -> { digits.append("+"); renderNumber(); return true; });
            GridLayout.LayoutParams lp = new GridLayout.LayoutParams(GridLayout.spec(GridLayout.UNDEFINED, 1f), GridLayout.spec(GridLayout.UNDEFINED, 1f));
            lp.width = Ui.dp(this, 72);
            lp.height = Ui.dp(this, 72);
            lp.setGravity(Gravity.CENTER);
            lp.setMargins(0, Ui.dp(this, 6), 0, Ui.dp(this, 6));
            grid.addView(kb, lp);
        }
        body.addView(grid, Ui.matchWrap(this, 6));

        LinearLayout bottom = Ui.row(this);
        Button pick = Ui.outline(this, "당겨받기");
        pick.setTextSize(13);
        pick.setOnClickListener(v -> onPickup());
        FrameLayout pickWrap = new FrameLayout(this);
        pickWrap.addView(pick, new FrameLayout.LayoutParams(Ui.dp(this, 84), Ui.dp(this, 44), Gravity.CENTER));
        bottom.addView(pickWrap, new LinearLayout.LayoutParams(0, Ui.dp(this, 80), 1f));
        LinearLayout call = Ui.roundButton(this, R.drawable.ic_phone, null, Ui.GREEN, Color.WHITE, 0, 70);
        call.setContentDescription("통화");
        call.setOnClickListener(v -> onCall());
        FrameLayout callWrap = new FrameLayout(this);
        callWrap.addView(call, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
        bottom.addView(callWrap, new LinearLayout.LayoutParams(0, Ui.dp(this, 80), 1f));
        FrameLayout delWrap = new FrameLayout(this);
        View del = Ui.icon(this, R.drawable.ic_back, Ui.MUTED);
        del.setContentDescription("지우기");
        del.setPadding(Ui.dp(this, 10), Ui.dp(this, 10), Ui.dp(this, 10), Ui.dp(this, 10));
        del.setOnClickListener(v -> { if (digits.length() > 0) digits.setLength(digits.length() - 1); renderNumber(); });
        del.setOnLongClickListener(v -> { digits.setLength(0); renderNumber(); return true; });
        delWrap.addView(del, new FrameLayout.LayoutParams(Ui.dp(this, 50), Ui.dp(this, 50), Gravity.CENTER));
        bottom.addView(delWrap, new LinearLayout.LayoutParams(0, Ui.dp(this, 80), 1f));
        body.addView(bottom, Ui.matchWrap(this, 4));

        android.widget.ScrollView sv = new android.widget.ScrollView(this);
        sv.addView(body);
        keypadScreen.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // 아래 탭
        LinearLayout tabs = Ui.row(this);
        tabs.setBackgroundColor(Color.WHITE);
        int[] icons = {R.drawable.ic_book, R.drawable.ic_clock, R.drawable.ic_practice, R.drawable.ic_guide, R.drawable.ic_menu};
        String[] names = {"전화번호부", "최근·메모", "연습", "예절 가이드", "메뉴"};
        tabLabels = new TextView[names.length];
        for (int i = 0; i < names.length; i++) {
            LinearLayout t = Ui.col(this);
            t.setGravity(Gravity.CENTER);
            t.addView(Ui.icon(this, icons[i], Ui.MUTED), Ui.fixed(this, 22, 22));
            TextView l = Ui.text(this, names[i], 11, Ui.MUTED, false);
            tabLabels[i] = l;
            t.addView(l);
            final int idx = i;
            t.setOnClickListener(v -> {
                if (idx == 0) directory();
                else if (idx == 1) inbox();
                else if (idx == 2) practiceMenu();
                else if (idx == 3) showText("전화 예절 가이드", Texts.guide("keyphone"));
                else moreMenu();
            });
            tabs.addView(t, new LinearLayout.LayoutParams(0, Ui.dp(this, 62), 1f));
        }
        View line = new View(this);
        line.setBackgroundColor(Ui.LINE);
        keypadScreen.addView(line, Ui.fixed(this, 0, 1));
        keypadScreen.addView(tabs);
        return keypadScreen;
    }

    private View buildBanner() {
        banner = Ui.col(this);
        banner.setBackground(Ui.rounded(Color.rgb(31, 36, 48), Ui.dp(this, 18)));
        int pd = Ui.dp(this, 14);
        banner.setPadding(pd, pd, pd, pd);
        LinearLayout r = Ui.row(this);
        FrameLayout ic = new FrameLayout(this);
        ic.setBackground(Ui.oval(Ui.RED));
        ic.addView(Ui.icon(this, R.drawable.ic_phone, Color.WHITE), new FrameLayout.LayoutParams(Ui.dp(this, 20), Ui.dp(this, 20), Gravity.CENTER));
        r.addView(ic, Ui.fixed(this, 36, 36));
        LinearLayout t = Ui.col(this);
        t.setPadding(Ui.dp(this, 10), 0, 0, 0);
        t.addView(Ui.text(this, "같은 부서 전화가 울립니다", 15, Color.WHITE, true));
        bannerSub = Ui.text(this, "", 13, Color.rgb(201, 206, 216), false);
        t.addView(bannerSub);
        r.addView(t);
        banner.addView(r);
        LinearLayout bt = Ui.row(this);
        Button ign = Ui.button(this, "무시", Color.rgb(31, 36, 48), Color.WHITE);
        ign.setBackground(Ui.rounded(Color.rgb(31, 36, 48), Ui.dp(this, 20), Ui.dp(this, 1), Color.rgb(75, 82, 98)));
        ign.setOnClickListener(v -> banner.setVisibility(View.GONE));
        Button go = Ui.button(this, "당겨받기", Ui.AMBER, Ui.INK);
        go.setBackground(Ui.rounded(Ui.AMBER, Ui.dp(this, 20)));
        go.setOnClickListener(v -> onPickup());
        bt.addView(ign, new LinearLayout.LayoutParams(0, Ui.dp(this, 42), 1f));
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(0, Ui.dp(this, 42), 2f);
        glp.leftMargin = Ui.dp(this, 8);
        bt.addView(go, glp);
        banner.addView(bt, Ui.matchWrap(this, 10));
        FrameLayout wrap = new FrameLayout(this);
        int m = Ui.dp(this, 12);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(m, m, m, m);
        wrap.addView(banner, lp);
        banner.setVisibility(View.GONE);
        return wrap;
    }

    // ------------------------------------------------------------ 통화 화면 (어두운)

    private View buildCall() {
        callScreen = Ui.col(this);
        callScreen.setBackgroundColor(Ui.DARK);
        callScreen.setGravity(Gravity.CENTER_HORIZONTAL);
        int pad = Ui.dp(this, 20);
        callScreen.setPadding(pad, Ui.dp(this, 24), pad, Ui.dp(this, 28));

        heldCard = Ui.row(this);
        heldCard.setBackground(Ui.rounded(Color.rgb(38, 43, 53), Ui.dp(this, 16)));
        heldCard.setPadding(Ui.dp(this, 14), Ui.dp(this, 12), Ui.dp(this, 14), Ui.dp(this, 12));
        heldTv = Ui.text(this, "", 14, Ui.AMBER, false);
        heldCard.addView(heldTv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        heldCard.addView(Ui.icon(this, R.drawable.ic_hold, Ui.AMBER), Ui.fixed(this, 22, 22));
        callScreen.addView(heldCard, Ui.matchWrap());

        callTop = Ui.text(this, "", 13, Color.rgb(169, 177, 191), false);
        callScreen.addView(callTop, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        ((LinearLayout.LayoutParams) callTop.getLayoutParams()).topMargin = Ui.dp(this, 16);
        avatar = Ui.text(this, "", 38, Color.WHITE, true);
        Ui.center(avatar);
        avatar.setBackground(Ui.oval(Color.rgb(59, 91, 169)));
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(Ui.dp(this, 96), Ui.dp(this, 96));
        alp.topMargin = Ui.dp(this, 12);
        callScreen.addView(avatar, alp);
        nameTv = Ui.text(this, "", 30, Color.WHITE, true);
        callScreen.addView(nameTv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        infoTv = Ui.text(this, "", 15, Color.rgb(201, 206, 216), false);
        callScreen.addView(infoTv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        statusTv = Ui.text(this, "", 15, Color.rgb(143, 224, 174), false);
        callScreen.addView(statusTv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        callHint = Ui.text(this, "", 13, Color.rgb(243, 217, 164), false);
        callHint.setBackground(Ui.rounded(Color.rgb(42, 47, 58), Ui.dp(this, 14)));
        callHint.setPadding(Ui.dp(this, 12), Ui.dp(this, 10), Ui.dp(this, 12), Ui.dp(this, 10));
        callHint.setLineSpacing(0, 1.2f);
        callScreen.addView(callHint, Ui.matchWrap(this, 14));
        callScreen.addView(Ui.spacer(this), new LinearLayout.LayoutParams(1, 0, 1f));

        // 통화 중 버튼 6개
        gridBox = Ui.col(this);
        LinearLayout r1 = Ui.row(this), r2 = Ui.row(this);
        holdBtn = Ui.roundButton(this, R.drawable.ic_hold, "보류", Ui.DARK2, Color.WHITE, Color.rgb(229, 231, 235), 64);
        LinearLayout xferBtn = Ui.roundButton(this, R.drawable.ic_xfer, "돌려주기", Ui.DARK2, Color.WHITE, Color.rgb(229, 231, 235), 64);
        muteBtn = Ui.roundButton(this, R.drawable.ic_mute, "음소거", Ui.DARK2, Color.WHITE, Color.rgb(229, 231, 235), 64);
        spkBtn = Ui.roundButton(this, R.drawable.ic_speaker, "스피커", Ui.DARK2, Color.WHITE, Color.rgb(229, 231, 235), 64);
        recBtn = Ui.roundButton(this, R.drawable.ic_rec, "녹음", Ui.DARK2, Color.WHITE, Color.rgb(229, 231, 235), 64);
        LinearLayout memoBtn = Ui.roundButton(this, R.drawable.ic_memo, "메모 작성", Ui.DARK2, Color.WHITE, Color.rgb(229, 231, 235), 64);
        holdLbl = (TextView) holdBtn.getChildAt(1);
        muteLbl = (TextView) muteBtn.getChildAt(1);
        spkLbl = (TextView) spkBtn.getChildAt(1);
        recLbl = (TextView) recBtn.getChildAt(1);
        for (View v : new View[]{holdBtn, xferBtn, muteBtn}) r1.addView(v, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        for (View v : new View[]{spkBtn, recBtn, memoBtn}) r2.addView(v, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        gridBox.addView(r1);
        gridBox.addView(r2, Ui.matchWrap(this, 18));
        callScreen.addView(gridBox, Ui.matchWrap());
        holdBtn.setOnClickListener(v -> onHold());
        xferBtn.setOnClickListener(v -> xferDialog());
        muteBtn.setOnClickListener(v -> { p.setMuted(!p.muted); render(); });
        spkBtn.setOnClickListener(v -> { if (p.audio != null) { p.audio.setSpeaker(!p.audio.isSpeaker()); render(); } });
        recBtn.setOnClickListener(v -> toggleRecording());
        memoBtn.setOnClickListener(v -> memoForm(0, ""));

        // 대표번호 담당: 부서 바로 돌려주기
        deptBox = Ui.col(this);
        callScreen.addView(deptBox, Ui.matchWrap(this, 10));

        // 돌려주기(먼저 알리기) 중 버튼
        consultBox = Ui.col(this);
        Button done = Ui.button(this, "넘겨주기 완료", Ui.AMBER, Ui.INK);
        done.setTextSize(17);
        done.setBackground(Ui.rounded(Ui.AMBER, Ui.dp(this, 28)));
        done.setOnClickListener(v -> p.send(new Msg("xfer_complete")));
        Button back = Ui.button(this, "담당자가 못 받으면: 고객에게 돌아가기", Ui.DARK, Color.WHITE);
        back.setBackground(Ui.rounded(Ui.DARK, Ui.dp(this, 26), Ui.dp(this, 1), Color.rgb(75, 82, 98)));
        back.setOnClickListener(v -> p.send(new Msg("xfer_cancel")));
        consultBox.addView(done, Ui.fixed(this, 0, 56));
        consultBox.addView(back, Ui.fixed(this, 0, 52));
        ((LinearLayout.LayoutParams) back.getLayoutParams()).topMargin = Ui.dp(this, 10);
        callScreen.addView(consultBox, Ui.matchWrap());

        // 수신: 거절 / 받기
        incomingBox = Ui.row(this);
        LinearLayout decline = Ui.roundButton(this, R.drawable.ic_phone, "거절", Ui.RED, Color.WHITE, Color.rgb(229, 231, 235), 76);
        decline.getChildAt(0).setRotation(135);
        LinearLayout accept = Ui.roundButton(this, R.drawable.ic_phone, "받기", Ui.GREEN, Color.WHITE, Color.rgb(229, 231, 235), 76);
        decline.setOnClickListener(v -> p.send(new Msg("hangup")));
        accept.setOnClickListener(v -> p.send(new Msg("answer")));
        incomingBox.addView(decline, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        incomingBox.addView(accept, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        callScreen.addView(incomingBox, Ui.matchWrap(this, 10));

        // 끊기
        LinearLayout end = Ui.roundButton(this, R.drawable.ic_phone, null, Ui.RED, Color.WHITE, 0, 72);
        end.setContentDescription("끊기");
        end.getChildAt(0).setRotation(135);
        end.setTag("end");
        end.setOnClickListener(v -> p.send(new Msg("hangup")));
        LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        elp.topMargin = Ui.dp(this, 20);
        callScreen.addView(end, elp);
        callScreen.setVisibility(View.GONE);
        return callScreen;
    }

    // ------------------------------------------------------------ 동작

    private void onCall() {
        String d = digits.toString();
        if (d.isEmpty()) { toast("번호를 누르세요. 대표번호는 0이에요."); return; }
        digits.setLength(0);
        renderNumber();
        if (!p.pickupCode.isEmpty() && d.equals(p.pickupCode)) { p.send(new Msg("pickup")); return; }
        if (d.startsWith("**") && d.length() > 2) { p.send(new Msg("pickup").put("ext", parse(d.substring(2)))); return; }
        int n = parse(d.replace("#", ""));
        if (n < 0 || (n == 0 && !d.startsWith("0"))) { toast("올바른 번호가 아닙니다: " + d); return; }
        p.send(new Msg("dial").put("to", n));
    }

    private void onPickup() {
        String d = digits.toString().replaceAll("[^0-9]", "");
        digits.setLength(0);
        renderNumber();
        banner.setVisibility(View.GONE);
        if (!d.isEmpty()) p.send(new Msg("pickup").put("ext", parse(d)));
        else p.send(new Msg("pickup"));
    }

    private void onHold() {
        if (p.find("held_by_me") != null && p.find("active") == null) p.send(new Msg("resume"));
        else if (p.find("active") != null) p.send(new Msg("hold"));
    }

    /** 돌려주기: 내선번호 또는 부서. */
    private void xferDialog() {
        if (p.find("active") == null && p.find("held_by_me") == null) { toast("돌려줄 통화가 없습니다."); return; }
        LinearLayout box = Ui.col(this);
        int pad = Ui.dp(this, 20);
        box.setPadding(pad, Ui.dp(this, 8), pad, 0);
        box.addView(Ui.text(this, "담당자 내선번호를 입력하세요.", 14, Ui.GRAY, false));
        EditText num = Ui.edit(this, "예: 201", true);
        box.addView(num);
        box.addView(Ui.text(this, "\n• 먼저 알리고 넘기기(권장): 고객은 대기음을 듣고, 담당자에게 먼저 용건을 알린 뒤 [넘겨주기 완료].\n• 바로 넘기기: 담당자 전화가 곧바로 울려요.", 13, Ui.MUTED, false));
        List<String> gs = groups();
        if (!gs.isEmpty()) {
            box.addView(Ui.label(this, "또는 부서 전체로 (먼저 받는 사람과 연결)"));
            List<View> chips = new ArrayList<>();
            AlertDialog[] holder = new AlertDialog[1];
            for (String g : gs) {
                Button gb = Ui.outline(this, g);
                gb.setTextSize(13);
                gb.setOnClickListener(v -> { p.send(new Msg("xfergroup").put("group", g)); if (holder[0] != null) holder[0].dismiss(); });
                chips.add(gb);
            }
            box.addView(Ui.flow(this, chips, 3), Ui.matchWrap(this, 6));
            holder[0] = new AlertDialog.Builder(this).setTitle("돌려주기").setView(box)
                    .setPositiveButton("먼저 알리고 넘기기", (d, w) -> { int n = parse(num.getText().toString()); if (n > 0) p.send(new Msg("consult").put("to", n)); })
                    .setNeutralButton("바로 넘기기", (d, w) -> { int n = parse(num.getText().toString()); if (n > 0) p.send(new Msg("xfer").put("to", n)); })
                    .setNegativeButton("취소", null).show();
            return;
        }
        new AlertDialog.Builder(this).setTitle("돌려주기").setView(box)
                .setPositiveButton("먼저 알리고 넘기기", (d, w) -> { int n = parse(num.getText().toString()); if (n > 0) p.send(new Msg("consult").put("to", n)); })
                .setNeutralButton("바로 넘기기", (d, w) -> { int n = parse(num.getText().toString()); if (n > 0) p.send(new Msg("xfer").put("to", n)); })
                .setNegativeButton("취소", null).show();
    }

    // ------------------------------------------------------------ 그리기

    private void renderNumber() {
        String d = digits.toString();
        numberTv.setText(d.isEmpty() ? " " : d);
        String sub = "";
        if (d.equals("0")) sub = "대표번호 (안내 데스크)";
        else {
            int n = parse(d);
            for (PhoneClient.DirEntry e : p.dir) if (e.num == n) sub = e.name + " · " + e.group;
        }
        subTv.setText(sub.isEmpty() ? " " : sub);
    }

    private void updateTimer() {
        if (callStart > 0 && p.find("active") != null) {
            long s = (System.currentTimeMillis() - callStart) / 1000;
            String rec = p.audio != null && p.audio.isRecording() ? "   ● 녹음 중" : "";
            statusTv.setText(String.format(java.util.Locale.KOREA, "통화 중 %02d:%02d", s / 60, s % 60) + rec);
        }
    }

    private static String initial(String name) {
        return name == null || name.isEmpty() ? "?" : name.substring(0, 1);
    }

    @Override
    protected void render() {
        if (p == null || meTv == null) return;
        PhoneClient.CallInfo active = p.find("active");
        PhoneClient.CallInfo ringIn = p.find("ringing_in");
        PhoneClient.CallInfo ringOut = p.find("ringing_out");
        PhoneClient.CallInfo heldMe = p.find("held_by_me");
        PhoneClient.CallInfo heldPeer = p.find("held_by_peer");
        boolean consult = consultState();
        boolean inCall = !p.calls.isEmpty();

        // 키패드 화면
        meTv.setText(p.connected ? "내선 " + p.myExt + " · " + p.myName + " · " + p.myGroup : "연결 중… (" + p.host + ")");
        awayBtn.setText(p.away ? "자리 비움 해제" : "자리 비움");
        reconnTv.setVisibility(p.reconnecting ? View.VISIBLE : View.GONE);
        hintTv.setText(hintText());
        tabLabels[1].setText(p.unreadCount() > 0 ? "최근·메모 (" + p.unreadCount() + ")" : "최근·메모");
        chipRow.removeAllViews();
        for (PhoneClient.DirEntry d : sameGroup()) {
            int col;
            String st;
            switch (d.state) {
                case "ringing": col = Ui.DRED; st = "울림"; break;
                case "talking": col = Ui.DAMBER; st = "통화중"; break;
                case "away": col = Color.rgb(95, 102, 114); st = "자리비움"; break;
                case "offline": col = Color.rgb(95, 102, 114); st = "꺼짐"; break;
                default: col = Ui.DGREEN; st = "대기"; break;
            }
            TextView c = Ui.text(this, "● " + d.num + " " + d.name + "  " + st, 13, col, true);
            c.setBackground(Ui.rounded(Color.WHITE, Ui.dp(this, 16), Ui.dp(this, d.state.equals("ringing") ? 2 : 1), d.state.equals("ringing") ? Ui.RED : Color.rgb(227, 230, 236)));
            c.setPadding(Ui.dp(this, 10), Ui.dp(this, 6), Ui.dp(this, 10), Ui.dp(this, 6));
            final int num = d.num;
            final boolean ringing = d.state.equals("ringing");
            c.setOnClickListener(v -> {
                if (ringing) p.send(new Msg("pickup").put("ext", num));
                else { digits.setLength(0); digits.append(num); renderNumber(); }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.rightMargin = Ui.dp(this, 6);
            chipRow.addView(c, lp);
        }
        if (chipRow.getChildCount() == 0) chipRow.addView(Ui.text(this, "같은 부서(" + p.myGroup + ") 동료 전화기가 아직 없어요.", 12, Ui.MUTED, false));
        renderNumber();

        // 당겨받기 알림
        PhoneClient.DirEntry ring = ringingColleague();
        if (ring != null && !inCall) {
            if (banner.getVisibility() != View.VISIBLE || !bannerSub.getText().toString().startsWith(String.valueOf(ring.num))) {
                bannerSub.setText(ring.num + " " + ring.name + " 님 자리");
                banner.setVisibility(View.VISIBLE);
            }
        } else banner.setVisibility(View.GONE);

        // 통화 화면
        keypadScreen.setVisibility(inCall ? View.GONE : View.VISIBLE);
        callScreen.setVisibility(inCall ? View.VISIBLE : View.GONE);
        if (!inCall) { lastActiveId = -1; callStart = 0; return; }

        PhoneClient.CallInfo main = consult ? (active != null ? active : ringOut)
                : ringIn != null ? ringIn : active != null ? active : ringOut != null ? ringOut : heldMe != null ? heldMe : heldPeer;
        if (active != null && active.id != lastActiveId) { lastActiveId = active.id; callStart = System.currentTimeMillis(); }
        heldCard.setVisibility(consult ? View.VISIBLE : View.GONE);
        if (consult) heldTv.setText(heldMe.peerName + " · 내선 " + heldMe.peer + "\n보류 중 · 대기음을 듣고 있어요");
        avatar.setText(initial(main.peerName));
        nameTv.setText(main.peerName.isEmpty() ? String.valueOf(main.peer) : main.peerName);
        infoTv.setText("내선 " + main.peer + (main.peerGroup.isEmpty() ? "" : " · " + main.peerGroup) + (main.note.isEmpty() ? "" : "\n" + main.note));
        Ui.center(infoTv);
        String top;
        if (ringIn != null && !consult) { top = "내선 전화 수신"; statusTv.setText(""); }
        else if (consult) { top = "담당자에게 먼저 알리는 중"; if (active == null) statusTv.setText("연결 중…"); }
        else if (ringOut != null) { top = "전화 거는 중"; statusTv.setText("연결 중… (뚜르르)"); }
        else if (heldMe != null && active == null) { top = "보류 중"; statusTv.setText("상대방은 대기음을 듣고 있어요"); }
        else if (heldPeer != null) { top = "상대방이 보류했어요"; statusTv.setText("♪ 대기음"); }
        else top = "";
        callTop.setText(top);
        callTop.setVisibility(top.isEmpty() ? View.GONE : View.VISIBLE);
        if (active != null) updateTimer();
        callHint.setText(hintText());

        boolean talking = active != null || (heldMe != null && !consult);
        gridBox.setVisibility(talking && !consult && ringIn == null ? View.VISIBLE : View.GONE);
        consultBox.setVisibility(consult ? View.VISIBLE : View.GONE);
        incomingBox.setVisibility(ringIn != null && !consult ? View.VISIBLE : View.GONE);
        callScreen.findViewWithTag("end").setVisibility(ringIn != null && !consult ? View.GONE : View.VISIBLE);

        holdLbl.setText(heldMe != null && active == null ? "보류 해제" : "보류");
        setOn(holdBtn, heldMe != null && active == null);
        muteLbl.setText(p.muted ? "음소거 켜짐" : "음소거");
        setOn(muteBtn, p.muted);
        boolean spk = p.audio != null && p.audio.isSpeaker();
        setOn(spkBtn, spk);
        boolean rec = p.audio != null && p.audio.isRecording();
        recLbl.setText(rec ? "녹음 중" : "녹음");
        setOn(recBtn, rec);

        // 대표번호 담당이면 부서 버튼
        deptBox.removeAllViews();
        if (active != null && !consult && p.myExt == p.frontDesk) {
            deptBox.addView(Ui.text(this, "부서로 돌려주기", 13, Color.rgb(201, 206, 216), true));
            List<View> chips = new ArrayList<>();
            for (String g : groups()) {
                if (g.equals(p.myGroup)) continue;
                Button gb = Ui.button(this, g, Ui.DARK2, Color.WHITE);
                gb.setTextSize(13);
                gb.setOnClickListener(v -> p.send(new Msg("xfergroup").put("group", g)));
                chips.add(gb);
            }
            deptBox.addView(Ui.flow(this, chips, 3), Ui.matchWrap(this, 6));
        }
    }

    private void setOn(LinearLayout btn, boolean on) {
        View circle = btn.getChildAt(0);
        circle.setBackground(Ui.oval(on ? Color.WHITE : Ui.DARK2));
        android.widget.ImageView ic = (android.widget.ImageView) ((FrameLayout) circle).getChildAt(0);
        ic.setColorFilter(on ? Ui.DARK : Color.WHITE, android.graphics.PorterDuff.Mode.SRC_IN);
    }
}
