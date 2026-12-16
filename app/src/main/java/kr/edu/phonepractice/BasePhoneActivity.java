package kr.edu.phonepractice;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.Intent;
import android.graphics.Color;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaPlayer;
import android.media.MediaRecorder;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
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

/** 스마트폰 모드와 사무실 전화기 모드가 함께 쓰는 동작과 대화상자. */
public abstract class BasePhoneActivity extends Activity implements PhoneClient.Listener {
    protected PhoneClient p;
    protected final Handler h = new Handler(Looper.getMainLooper());
    protected final SimpleDateFormat hm = new SimpleDateFormat("HH:mm", Locale.KOREA);
    private MediaPlayer player;
    private AlertDialog resultDialog;

    /** 지금 화면을 다시 그린다. */
    protected abstract void render();

    /** 스크립트에 보여 줄 버튼 조작 종류: smart | keyphone | school */
    protected abstract String opsMode();

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        p = Core.client;
        if (p == null) { startActivity(new Intent(this, MainActivity.class)); finish(); return; }
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (p != null) { p.setListener(this); render(); }
    }

    @Override
    protected void onDestroy() {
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

    protected void quit() {
        Core.shutdown(this);
        startActivity(new Intent(this, MainActivity.class));
        finish();
    }

    protected void switchShape() {
        String next = "desk".equals(Core.shape(this)) ? "smart" : "desk";
        Core.setShape(this, next);
        startActivity(new Intent(this, Core.phoneActivity(this)));
        finish();
    }

    // ------------------------------------------------------------ 공통 도우미

    protected void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_LONG).show(); }

    protected static int parse(String s) {
        try { return Integer.parseInt(s.trim()); } catch (Exception e) { return 0; }
    }

    protected String who(PhoneClient.CallInfo c) {
        return c.peer + " " + c.peerName + (c.peerGroup.isEmpty() ? "" : " (" + c.peerGroup + ")");
    }

    protected boolean consultState() {
        PhoneClient.CallInfo held = p.find("held_by_me");
        return held != null && (p.find("active") != null || p.find("ringing_out") != null);
    }

    protected List<PhoneClient.DirEntry> sameGroup() {
        List<PhoneClient.DirEntry> out = new ArrayList<>();
        for (PhoneClient.DirEntry d : p.dir) if (d.num != p.myExt && d.group.equals(p.myGroup)) out.add(d);
        return out;
    }

    protected PhoneClient.DirEntry ringingColleague() {
        for (PhoneClient.DirEntry d : sameGroup()) if ("ringing".equals(d.state)) return d;
        return null;
    }

    protected List<String> groups() {
        List<String> g = new ArrayList<>();
        for (PhoneClient.DirEntry d : p.dir) if (!g.contains(d.group) && !d.group.isEmpty()) g.add(d.group);
        return g;
    }

    protected String stateKo(String s) {
        switch (s) {
            case "ringing": return "벨 울림";
            case "talking": return "통화 중";
            case "away": return "자리 비움";
            case "offline": return "꺼짐";
            default: return "대기";
        }
    }

    /** 전체 화면에 가까운 대화상자. */
    protected Dialog sheet(String title, View content) {
        Dialog d = new Dialog(this, android.R.style.Theme_Material_Light_NoActionBar);
        LinearLayout root = Ui.col(this);
        root.setBackgroundColor(Ui.BG);
        LinearLayout bar = Ui.row(this);
        bar.setBackgroundColor(Color.WHITE);
        bar.setPadding(Ui.dp(this, 8), 0, Ui.dp(this, 16), 0);
        Button back = Ui.button(this, "‹", Color.WHITE, Ui.INK);
        back.setTextSize(28);
        back.setOnClickListener(v -> d.dismiss());
        bar.addView(back, Ui.fixed(this, 48, 56));
        bar.addView(Ui.text(this, title, 18, Ui.INK, true));
        root.addView(bar, Ui.fixed(this, 0, 60));
        ScrollView sv = new ScrollView(this);
        int pad = Ui.dp(this, 16);
        content.setPadding(pad, pad, pad, pad);
        sv.addView(content);
        root.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        d.setContentView(root);
        d.show();
        return d;
    }

    protected void showText(String title, String text) {
        TextView t = Ui.text(this, text, 15, Ui.INK, false);
        t.setLineSpacing(0, 1.25f);
        LinearLayout box = Ui.col(this);
        box.addView(t);
        sheet(title, box);
    }

    protected void showCard(String title, String text) {
        if (text == null || text.isEmpty()) return;
        TextView t = Ui.text(this, text, 18, Color.rgb(40, 20, 100), false);
        int pad = Ui.dp(this, 22);
        t.setPadding(pad, Ui.dp(this, 12), pad, pad);
        t.setLineSpacing(0, 1.25f);
        new AlertDialog.Builder(this).setTitle(title).setView(t).setPositiveButton("확인", null).show();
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
        if (kind.equals("mission")) {
            new AlertDialog.Builder(this).setTitle("미션 통과!").setMessage(text)
                    .setPositiveButton("미션 보기", (d, w) -> missions()).setNegativeButton("닫기", null).show();
            return;
        }
        toast(text);
    }

    @Override public void onCard(String from, String text) { showCard("상황 카드 (" + from + ")", text); }

    @Override
    public void onInbox(PhoneClient.InboxItem item) {
        toast("memo".equals(item.kind) ? item.from + " " + item.name + " 님의 메모가 왔습니다." : "부재중 전화: " + item.from + " " + item.name);
    }

    @Override
    public void onEvaluated(PhoneClient.Result r) {
        toast(r.evalFrom + " 님이 평가를 보냈어요: ★" + r.evalScore + (r.evalComment.isEmpty() ? "" : "  \"" + r.evalComment + "\""));
    }

    @Override
    public void onDisconnected(String why) {
        if (isFinishing()) return;
        new AlertDialog.Builder(this).setTitle("연결 끊김")
                .setMessage(why)
                .setPositiveButton("처음 화면으로", (d, w) -> quit())
                .setCancelable(false).show();
    }

    // ------------------------------------------------------------ 통화 결과 + 상대 평가

    @Override
    public void onResult(PhoneClient.Result r) {
        if (resultDialog != null && resultDialog.isShowing()) resultDialog.dismiss();
        LinearLayout box = Ui.col(this);
        int pad = Ui.dp(this, 20);
        box.setPadding(pad, Ui.dp(this, 4), pad, 0);
        box.addView(Ui.text(this, r.peer + " " + r.peerName + " 님과 " + dur(r.dur), 13, Ui.MUTED, false));
        box.addView(Ui.label(this, "자동으로 잰 기록"));
        if ("in".equals(r.role) && r.rings > 0)
            box.addView(metric(r.picked ? "당겨받기" : "벨 울린 뒤 받기", r.rings + "번", r.rings <= 3, r.rings <= 3 ? "3번 안에 받았어요" : "벨 3번 안에 받도록 해 봐요"));
        if (r.hold >= 0)
            box.addView(metric("보류 시간", (r.hold / 1000) + "초", r.hold <= PbxServer.HOLD_LIMIT_MS,
                    r.hold <= PbxServer.HOLD_LIMIT_MS ? "30초 안에 돌아왔어요" : "30초가 넘으면 중간에 \"조금만 더 기다려 주시겠습니까?\"로 안내해요"));
        if (r.xfer) box.addView(metric("돌려주기", "성공", true, "담당자에게 연결했어요"));
        if ("in".equals(r.role) && !r.xfer)
            box.addView(metric("먼저 끊지 않기", r.endedBy == r.peer ? "통과" : "다시", r.endedBy == r.peer,
                    r.endedBy == r.peer ? "상대가 끊은 뒤 끊었어요" : "받은 쪽은 상대가 끊을 때까지 기다려요"));
        box.addView(Ui.label(this, r.peerName + " 님을 평가해 주세요"));
        final CheckBox[] checks = new CheckBox[Texts.EVAL_ITEMS.length];
        for (int i = 0; i < checks.length; i++) {
            checks[i] = new CheckBox(this);
            checks[i].setText(Texts.EVAL_ITEMS[i]);
            checks[i].setTextSize(14);
            checks[i].setChecked(true);
            box.addView(checks[i]);
        }
        EditText comment = Ui.edit(this, "한 줄 칭찬·조언 (선택)", false);
        box.addView(comment);
        ScrollView sv = new ScrollView(this);
        sv.addView(box);
        resultDialog = new AlertDialog.Builder(this).setTitle("통화 결과")
                .setView(sv)
                .setPositiveButton("평가 보내기", (d, w) -> {
                    int n = 0;
                    StringBuilder bits = new StringBuilder();
                    for (CheckBox c : checks) { if (c.isChecked()) n++; bits.append(c.isChecked() ? '1' : '0'); }
                    int score = Math.max(1, Math.round(n * 5f / checks.length));
                    p.send(new Msg("eval").put("id", r.id).put("to", r.peer).put("score", score)
                            .put("checks", bits.toString()).put("comment", comment.getText().toString().trim()));
                    toast("평가를 보냈어요 (★" + score + ")");
                })
                .setNegativeButton("건너뛰기", null)
                .show();
    }

    private String dur(long ms) {
        long s = ms / 1000;
        return (s / 60) + "분 " + (s % 60) + "초";
    }

    private View metric(String label, String val, boolean ok, String note) {
        LinearLayout r = Ui.row(this);
        r.setPadding(0, Ui.dp(this, 6), 0, Ui.dp(this, 6));
        int c = ok ? Ui.DGREEN : Ui.DAMBER;
        r.addView(Ui.icon(this, ok ? R.drawable.ic_check : R.drawable.ic_warn, c), Ui.fixed(this, 20, 20));
        LinearLayout t = Ui.col(this);
        t.setPadding(Ui.dp(this, 10), 0, 0, 0);
        t.addView(Ui.text(this, label, 14, Ui.INK, true));
        t.addView(Ui.text(this, note, 12, Ui.MUTED, false));
        r.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        r.addView(Ui.text(this, val, 15, c, true));
        return r;
    }

    // ------------------------------------------------------------ 목록 대화상자

    protected void directory() {
        List<PhoneClient.DirEntry> list = new ArrayList<>(p.dir);
        String[] items = new String[list.size() + 1];
        items[0] = "0  대표번호 (안내 데스크 · " + p.frontDesk + ")";
        for (int i = 0; i < list.size(); i++) {
            PhoneClient.DirEntry d = list.get(i);
            items[i + 1] = d.num + "  " + d.name + "  (" + d.group + ")  - " + stateKo(d.state) + (d.num == p.myExt ? "  ← 나" : "");
        }
        new AlertDialog.Builder(this).setTitle("전화번호부 (누르면 걸기)")
                .setItems(items, (dd, w) -> dialFromList(w == 0 ? 0 : list.get(w - 1).num))
                .setPositiveButton("닫기", null).show();
    }

    /** 전화번호부에서 고른 번호로 걸기 (모드마다 다를 수 있음). */
    protected void dialFromList(int num) { p.send(new Msg("dial").put("to", num)); }

    protected void inbox() {
        List<PhoneClient.InboxItem> list = new ArrayList<>(p.inbox);
        if (list.isEmpty()) { toast("받은 메모, 부재중 전화, 평가가 없습니다."); return; }
        String[] items = new String[list.size()];
        for (int i = 0; i < list.size(); i++) {
            PhoneClient.InboxItem it = list.get(i);
            String time = hm.format(new Date(it.time));
            String what = "memo".equals(it.kind) ? "메모 - " + it.from + " " + it.name
                    : "missed".equals(it.kind) ? "부재중 전화 - " + it.from + " " + it.name
                    : "받은 평가 - " + it.name + "  " + it.text;
            items[i] = (it.read ? "" : "● ") + time + "  " + what;
        }
        new AlertDialog.Builder(this).setTitle("메모 · 부재중 · 평가")
                .setItems(items, (dd, w) -> {
                    PhoneClient.InboxItem it = list.get(w);
                    it.read = true;
                    render();
                    if ("eval".equals(it.kind)) { showCard("받은 평가 (" + it.name + ")", it.text); return; }
                    String msg = "memo".equals(it.kind) ? it.text
                            : it.from + " " + it.name + " 님이 " + hm.format(new Date(it.time)) + "에 전화했습니다.\n바로 회신 전화를 드리세요.";
                    new AlertDialog.Builder(this).setTitle("memo".equals(it.kind) ? it.from + " " + it.name + " 님의 메모" : "부재중 전화")
                            .setMessage(msg)
                            .setPositiveButton("전화 걸기", (a, b2) -> dialFromList(it.from))
                            .setNegativeButton("닫기", null).show();
                })
                .setNeutralButton("모두 읽음", (dd, w) -> { for (PhoneClient.InboxItem it : p.inbox) it.read = true; render(); })
                .setPositiveButton("닫기", null).show();
    }

    // ------------------------------------------------------------ 전언 메모 (필수 항목 검사)

    protected void memoForm(int toExt, String callerDefault) {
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
        AlertDialog d = new AlertDialog.Builder(this).setTitle("전언 메모 작성")
                .setView(sv)
                .setPositiveButton("보내기", null)
                .setNegativeButton("취소", null).create();
        d.setOnShowListener(x -> d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            int t = parse(to.getText().toString());
            if (t <= 0) { to.setError("받는 분 내선번호를 입력하세요."); return; }
            List<String> missing = new ArrayList<>();
            if (caller.getText().toString().trim().isEmpty()) missing.add("전화하신 분");
            if (phone.getText().toString().trim().isEmpty()) missing.add("연락처");
            if (body.getText().toString().trim().isEmpty()) missing.add("용건");
            Runnable send = () -> {
                String text = "받는 분: " + t + "\n"
                        + "전화하신 분: " + caller.getText().toString().trim() + "\n"
                        + "연락처: " + phone.getText().toString().trim() + "\n"
                        + "용건: " + body.getText().toString().trim() + "\n"
                        + "회신: " + (callback.isChecked() ? "요망" : "필요 없음") + "\n"
                        + "받은 시각: " + hm.format(new Date()) + "\n"
                        + "받은 사람: " + p.myExt + " " + p.myName + " (" + p.myGroup + ")";
                p.send(new Msg("memo").put("to", t).put("text", text).put("full", missing.isEmpty() ? 1 : 0));
                d.dismiss();
            };
            if (missing.isEmpty()) { send.run(); return; }
            if (missing.contains("연락처")) phone.setError("연락처가 비어 있어요. 회신하려면 꼭 필요해요.");
            new AlertDialog.Builder(this).setTitle("메모 점검")
                    .setMessage("빠진 항목: " + android.text.TextUtils.join(", ", missing) + "\n\n담당자가 다시 연락하려면 이 내용이 필요해요.")
                    .setPositiveButton("채우기", null)
                    .setNegativeButton("그래도 보내기", (a, b2) -> send.run()).show();
        }));
        d.show();
    }

    // ------------------------------------------------------------ 녹음

    protected File recDir() {
        File d = new File(getFilesDir(), "recordings");
        if (!d.exists()) d.mkdirs();
        return d;
    }

    protected void toggleRecording() {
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
        String name = "통화_" + new SimpleDateFormat("MMdd_HHmmss", Locale.KOREA).format(new Date())
                + "_" + active.peer + "_" + active.peerName.replaceAll("[^0-9A-Za-z가-힣]", "") + ".wav";
        try {
            p.audio.startRecording(new File(recDir(), name));
            p.send(new Msg("recnotice").put("on", 1));
            toast("녹음 시작 (상대방에게 녹음 알림이 갑니다)");
        } catch (Exception e) {
            toast("녹음을 시작할 수 없습니다.");
        }
        render();
    }

    protected void recordings() {
        List<File> all = new ArrayList<>();
        File[] a = recDir().listFiles();
        if (a != null) all.addAll(Arrays.asList(a));
        File[] solo = new File(getFilesDir(), "solo").listFiles();
        if (solo != null) all.addAll(Arrays.asList(solo));
        if (all.isEmpty()) { toast("녹음 파일이 없습니다. 통화 중 [녹음]을 눌러 보세요."); return; }
        all.sort((x, y) -> Long.compare(y.lastModified(), x.lastModified()));
        String[] names = new String[all.size()];
        for (int i = 0; i < all.size(); i++) names[i] = all.get(i).getName().replaceAll("\\.(wav|m4a)$", "");
        new AlertDialog.Builder(this).setTitle("녹음 듣기")
                .setItems(names, (dd, w) -> playRecording(all.get(w)))
                .setPositiveButton("닫기", null).show();
    }

    protected void playRecording(File f) {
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
                .setPositiveButton("정지", (x, y) -> stopPlayer())
                .setNegativeButton("삭제", (x, y) -> {
                    stopPlayer();
                    new AlertDialog.Builder(this).setTitle("녹음 삭제")
                            .setMessage(f.getName() + "\n이 녹음을 지울까요? 되돌릴 수 없습니다.")
                            .setPositiveButton("삭제", (q, r) -> { if (f.delete()) toast("삭제했습니다."); })
                            .setNegativeButton("취소", null).show();
                })
                .setOnDismissListener(x -> stopPlayer())
                .show();
    }

    protected void stopPlayer() {
        if (player != null) {
            try { player.stop(); } catch (Exception ignored) { }
            player.release();
            player = null;
        }
    }

    // ------------------------------------------------------------ 연습: 스크립트, 미션, 바꿔 말하기

    protected void practiceMenu() {
        String[] items = {"미션 (" + Math.min(p.mission, PbxServer.MISSION_COUNT) + "단계)", "상황별 스크립트", "혼자 연습", "바꿔 말하기 · 쿠션어", "예절 가이드"};
        new AlertDialog.Builder(this).setTitle("연습").setItems(items, (d, w) -> {
            if (w == 0) missions();
            else if (w == 1) scriptList();
            else if (w == 2) startActivity(new Intent(this, SoloActivity.class));
            else if (w == 3) phrases();
            else showText("전화 예절 가이드", Texts.guide(p.phoneType));
        }).show();
    }

    protected void moreMenu() {
        List<String> items = new ArrayList<>(Arrays.asList(
                "연습 (미션·스크립트·혼자 연습)", "녹음 듣기", "마이크·스피커 점검",
                "desk".equals(Core.shape(this)) ? "스마트폰 모양으로 바꾸기" : "사무실 전화기 모양으로 바꾸기",
                p.away ? "자리 비움 해제" : "자리 비움"));
        if (p.teacher) items.add("선생님 패널");
        items.add("전화기 끄기");
        new AlertDialog.Builder(this).setTitle("메뉴").setItems(items.toArray(new String[0]), (d, w) -> {
            String s = items.get(w);
            if (s.startsWith("연습")) practiceMenu();
            else if (s.startsWith("녹음")) recordings();
            else if (s.startsWith("마이크")) micTest();
            else if (s.contains("모양으로")) switchShape();
            else if (s.startsWith("자리 비움")) p.send(new Msg("away").put("on", p.away ? 0 : 1));
            else if (s.equals("선생님 패널")) TeacherPanel.show(this, p);
            else onBackPressed();
        }).show();
    }

    protected void scriptList() {
        String[] items = new String[Scripts.ALL.length];
        for (int i = 0; i < items.length; i++) items[i] = Scripts.ALL[i].title + "  ·  " + Scripts.ALL[i].desc;
        new AlertDialog.Builder(this).setTitle("상황별 스크립트").setItems(items, (d, w) -> showScript(w)).show();
    }

    protected void showScript(int idx) {
        Scripts.Situation s = Scripts.ALL[idx];
        LinearLayout box = Ui.col(this);
        String modeName = "school".equals(opsMode()) ? "학교 전화기" : "keyphone".equals(opsMode()) ? "사무실 키폰" : "스마트폰";
        box.addView(Ui.text(this, s.desc + "  ·  내 전화기: " + modeName, 13, Ui.MUTED, false));
        for (Scripts.Line l : s.lines) {
            View v;
            switch (l.role) {
                case Scripts.ACT: {
                    TextView t = Ui.text(this, "버튼  " + l.actFor(opsMode()), 14, Color.WHITE, true);
                    t.setBackground(Ui.rounded(Color.rgb(59, 63, 70), Ui.dp(this, 10)));
                    t.setPadding(Ui.dp(this, 12), Ui.dp(this, 9), Ui.dp(this, 12), Ui.dp(this, 9));
                    v = t;
                    break;
                }
                case Scripts.TIP:
                    v = Ui.hint(this, l.text);
                    break;
                default: {
                    LinearLayout b = Ui.col(this);
                    String whoName = Scripts.ME.equals(l.role) ? "나 (" + p.myGroup + " " + p.myName + ")"
                            : Scripts.MGR.equals(l.role) ? "담당자" : s.other;
                    int c = Scripts.ME.equals(l.role) ? Ui.BLUE : Scripts.MGR.equals(l.role) ? Color.rgb(124, 58, 237) : Ui.MUTED;
                    int bg = Scripts.ME.equals(l.role) ? Color.rgb(234, 242, 255) : Scripts.MGR.equals(l.role) ? Color.rgb(243, 238, 255) : Color.WHITE;
                    b.addView(Ui.text(this, whoName, 11, c, true));
                    TextView t = Ui.text(this, Scripts.fill(l.text, p.myName, p.myGroup), 15, Ui.INK, false);
                    t.setBackground(Ui.rounded(bg, Ui.dp(this, 12), Ui.dp(this, 1), Color.rgb(230, 232, 236)));
                    t.setPadding(Ui.dp(this, 12), Ui.dp(this, 9), Ui.dp(this, 12), Ui.dp(this, 9));
                    t.setLineSpacing(0, 1.2f);
                    b.addView(t, Ui.matchWrap(this, 3));
                    v = b;
                }
            }
            box.addView(v, Ui.matchWrap(this, 10));
        }
        Button solo = Ui.button(this, "이 상황 혼자 연습하기", Ui.BLUE, Color.WHITE);
        solo.setOnClickListener(x -> {
            Intent i = new Intent(this, SoloActivity.class);
            i.putExtra("situation", idx);
            startActivity(i);
        });
        box.addView(solo, Ui.fixed(this, 0, 52));
        ((LinearLayout.LayoutParams) solo.getLayoutParams()).topMargin = Ui.dp(this, 16);
        sheet(s.title + " 스크립트", box);
    }

    protected void missions() {
        LinearLayout box = Ui.col(this);
        int level = p.mission;
        box.addView(Ui.text(this, level > PbxServer.MISSION_COUNT ? "모든 미션을 통과했어요!" : level + "단계 연습 중 · " + (level - 1) + "개 통과", 14, Ui.MUTED, false));
        for (int i = 0; i < Texts.MISSIONS.length; i++) {
            int n = i + 1;
            boolean done = n < level, now = n == level;
            LinearLayout r = Ui.row(this);
            r.setBackground(Ui.rounded(Color.WHITE, Ui.dp(this, 12), Ui.dp(this, now ? 2 : 1), now ? Ui.BLUE : Color.rgb(230, 232, 236)));
            r.setPadding(Ui.dp(this, 12), Ui.dp(this, 10), Ui.dp(this, 12), Ui.dp(this, 10));
            TextView badge = Ui.text(this, done ? "✓" : String.valueOf(n), 15, Color.WHITE, true);
            Ui.center(badge);
            badge.setBackground(Ui.oval(done ? Ui.GREEN : now ? Ui.BLUE : Color.rgb(156, 163, 175)));
            r.addView(badge, Ui.fixed(this, 32, 32));
            LinearLayout t = Ui.col(this);
            t.setPadding(Ui.dp(this, 12), 0, 0, 0);
            t.addView(Ui.text(this, Texts.MISSIONS[i][0], 15, done || now ? Ui.INK : Ui.MUTED, true));
            t.addView(Ui.text(this, Texts.MISSIONS[i][2], 12, Ui.MUTED, false));
            r.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            final int si = parse(Texts.MISSIONS[i][1]);
            r.setOnClickListener(v -> showScript(si));
            box.addView(r, Ui.matchWrap(this, 8));
        }
        box.addView(Ui.hint(this, "미션을 누르면 해당 스크립트가 열려요. 통과는 통화가 끝난 뒤 상대 평가가 오면 자동으로 판정돼요."), Ui.matchWrap(this, 12));
        sheet("미션", box);
    }

    protected void phrases() {
        LinearLayout box = Ui.col(this);
        LinearLayout c1 = Ui.card(this);
        LinearLayout head = Ui.row(this);
        head.addView(Ui.text(this, "이렇게 말하지 말고", 12, Ui.MUTED, true), new LinearLayout.LayoutParams(0, -2, 0.8f));
        head.addView(Ui.text(this, "이렇게 말해요", 12, Ui.MUTED, true), new LinearLayout.LayoutParams(0, -2, 1.4f));
        c1.addView(head);
        for (String[] pr : Texts.PHRASES) {
            LinearLayout r = Ui.row(this);
            r.setPadding(0, Ui.dp(this, 8), 0, Ui.dp(this, 8));
            TextView a = Ui.text(this, pr[0], 14, Ui.DRED, false);
            a.setPaintFlags(a.getPaintFlags() | android.graphics.Paint.STRIKE_THRU_TEXT_FLAG);
            r.addView(a, new LinearLayout.LayoutParams(0, -2, 0.8f));
            r.addView(Ui.text(this, pr[1], 14, Ui.INK, true), new LinearLayout.LayoutParams(0, -2, 1.4f));
            c1.addView(r);
        }
        box.addView(c1);
        LinearLayout c2 = Ui.card(this);
        c2.addView(Ui.text(this, "쿠션어", 15, Ui.INK, true));
        c2.addView(Ui.text(this, "부탁하거나 거절할 때 앞에 붙이면 부드러워져요.", 12, Ui.MUTED, false));
        List<View> chips = new ArrayList<>();
        for (String s : Texts.CUSHIONS) chips.add(Ui.chip(this, s, Color.rgb(234, 242, 255), Ui.NAVY));
        c2.addView(Ui.flow(this, chips, 3), Ui.matchWrap(this, 8));
        box.addView(c2, Ui.matchWrap(this, 12));
        sheet("바꿔 말하기", box);
    }

    // ------------------------------------------------------------ 마이크·스피커 점검

    protected void micTest() {
        if (p.find("active") != null) { toast("통화 중에는 점검할 수 없어요."); return; }
        LinearLayout box = Ui.col(this);
        LinearLayout c1 = Ui.card(this);
        c1.addView(Ui.text(this, "1. 마이크", 16, Ui.INK, true));
        c1.addView(Ui.text(this, "\"아—\" 하고 말해 보세요. 막대가 올라가면 정상이에요.", 13, Ui.GRAY, false));
        ProgressBar bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(100);
        c1.addView(bar, Ui.fixed(this, 0, 24));
        TextView micOk = Ui.text(this, "", 14, Ui.DGREEN, true);
        c1.addView(micOk);
        box.addView(c1);
        LinearLayout c2 = Ui.card(this);
        c2.addView(Ui.text(this, "2. 스피커", 16, Ui.INK, true));
        c2.addView(Ui.text(this, "귀에 대고 [삐 소리 듣기]를 눌러 보세요.", 13, Ui.GRAY, false));
        Button beep = Ui.button(this, "삐 소리 듣기", Color.rgb(238, 241, 245), Ui.INK);
        beep.setOnClickListener(v -> p.sounds.busy());
        c2.addView(beep, Ui.fixed(this, 0, 46));
        box.addView(c2, Ui.matchWrap(this, 12));
        if (!p.teacher) {
            LinearLayout c3 = Ui.card(this);
            c3.addView(Ui.text(this, "3. 시험 전화", 16, Ui.INK, true));
            c3.addView(Ui.text(this, "선생님 전화기(100)로 걸어서 서로 잘 들리는지 확인해요.", 13, Ui.GRAY, false));
            Button call = Ui.button(this, "선생님께 시험 전화", Color.rgb(231, 246, 236), Ui.DGREEN);
            c3.addView(call, Ui.fixed(this, 0, 46));
            box.addView(c3, Ui.matchWrap(this, 12));
            call.setTag("call");
        }
        box.addView(Ui.text(this, "같은 교실에서는 스피커를 끄고, 가능하면 이어폰을 쓰세요. 소리가 울리지 않아요.", 12, Ui.MUTED, false), Ui.matchWrap(this, 12));
        final boolean[] run = {true};
        Thread t = new Thread(() -> {
            int rate = 16000;
            int min = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
            AudioRecord rec;
            try {
                rec = new AudioRecord(MediaRecorder.AudioSource.MIC, rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, Math.max(min, 4096));
                rec.startRecording();
            } catch (Exception e) {
                h.post(() -> micOk.setText("마이크를 열 수 없어요. 권한을 확인하세요."));
                return;
            }
            short[] buf = new short[1024];
            int peak = 0;
            while (run[0]) {
                int n = rec.read(buf, 0, buf.length);
                long sum = 0;
                for (int i = 0; i < n; i++) sum += Math.abs(buf[i]);
                int lvl = n > 0 ? (int) Math.min(100, (sum / n) / 40) : 0;
                peak = Math.max(peak, lvl);
                final int show = lvl;
                final boolean ok = peak > 25;
                h.post(() -> { bar.setProgress(show); if (ok) micOk.setText("✓ 마이크 정상"); });
            }
            try { rec.stop(); } catch (Exception ignored) { }
            rec.release();
        }, "mic-test");
        t.start();
        Dialog d = sheet("마이크·스피커 점검", box);
        View call = box.findViewWithTag("call");
        if (call != null) call.setOnClickListener(v -> { run[0] = false; d.dismiss(); dialFromList(100); });
        d.setOnDismissListener(x -> run[0] = false);
    }

    // ------------------------------------------------------------ 상태별 힌트

    protected String hintText() {
        PhoneClient.CallInfo active = p.find("active");
        PhoneClient.CallInfo ringIn = p.find("ringing_in");
        PhoneClient.CallInfo ringOut = p.find("ringing_out");
        PhoneClient.CallInfo heldMe = p.find("held_by_me");
        PhoneClient.CallInfo heldPeer = p.find("held_by_peer");
        String intro = p.myGroup + " " + p.myName;
        String mode = opsMode();
        if (p.reconnecting) return "와이파이가 잠깐 끊겨 다시 연결하는 중이에요. 내선번호는 그대로예요.";
        if (!p.connected) return "교환기에 연결하는 중이에요.";
        if (ringIn != null) {
            if (ringIn.note.contains("대표번호")) return "대표번호 전화예요. 회사 이름으로 받으세요: \"감사합니다. ○○상사입니다.\"";
            if (ringIn.note.contains("넘겨주려고")) return "동료가 고객 전화를 넘겨주려고 해요. 받아서 어떤 용건인지 들으세요.";
            return "벨 3번 안에 받고: \"감사합니다. " + intro + "입니다.\"";
        }
        if (consultState()) {
            String done = "smart".equals(mode) ? "[넘겨주기 완료]" : "수화기 내려놓기";
            String back = "smart".equals(mode) ? "[고객에게 돌아가기]" : "school".equals(mode) ? "[플래시]" : "[보류]";
            return "담당자에게: \"" + heldMe.peerName + " 님께서 ○○ 건으로 전화하셨습니다.\" → " + done
                    + "\n담당자가 못 받으면 " + back + "로 고객에게 돌아가세요.";
        }
        if (active != null) {
            if (active.note.contains("당겨받음"))
                return "\"" + active.note.replace(" 자리 전화를 당겨받음", "").replaceAll("^\\d+ ", "") + " 님 자리 전화 대신 받았습니다. " + intro + "입니다.\"\n담당자가 없으면 메모를 남기세요.";
            String xfer = "smart".equals(mode) ? "[돌려주기]" : "school".equals(mode) ? "[플래시] → 내선번호" : "[돌려주기] → 내선번호 + #";
            return "용건을 메모하며 듣고 복창하세요.\n돌려줄 때: \"잠시만 기다려 주시겠습니까?\" → " + xfer;
        }
        if (ringOut != null) return "상대가 받으면: \"안녕하세요. " + intro + "입니다. ○○○님 계십니까?\"";
        if (heldMe != null) return "보류 중이에요. 30초 안에 돌아와서: \"기다려 주셔서 감사합니다.\"";
        if (heldPeer != null) return "상대방이 보류했어요. 대기음이 끝날 때까지 기다리세요.";
        PhoneClient.DirEntry ring = ringingColleague();
        if (ring != null) {
            String how = "smart".equals(mode) ? "[당겨받기]" : "school".equals(mode) ? "수화기 들고 #" : "수화기 들고 [당겨받기]";
            return ring.num + " " + ring.name + " 님 전화가 울려요. 자리에 없으면 " + how + ".";
        }
        if ("school".equals(mode)) return "수화기를 들고 내선번호를 누르면 바로 걸려요. 대표번호는 0.";
        if ("keyphone".equals(mode)) return "수화기를 들고 내선번호 + #. 대표번호는 0 + #.";
        return "번호를 누르고 초록 버튼. 같은 부서 전화가 울리면 [당겨받기].";
    }
}
