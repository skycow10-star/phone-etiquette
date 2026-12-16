package kr.edu.phonepractice;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** 선생님 패널: 연결 안내, 명단, 전화기 종류, 상황 카드, 연습 결과. */
public final class TeacherPanel {
    private TeacherPanel() { }

    public static void show(Activity a, PhoneClient p) {
        Dialog d = new Dialog(a, android.R.style.Theme_Material_Light_NoActionBar);
        LinearLayout root = Ui.col(a);
        root.setBackgroundColor(Ui.BG);
        LinearLayout bar = Ui.row(a);
        bar.setBackgroundColor(Color.WHITE);
        bar.setPadding(Ui.dp(a, 8), 0, Ui.dp(a, 16), 0);
        Button back = Ui.button(a, "‹", Color.WHITE, Ui.INK);
        back.setTextSize(28);
        back.setOnClickListener(v -> d.dismiss());
        bar.addView(back, Ui.fixed(a, 48, 56));
        bar.addView(Ui.text(a, "선생님 패널", 18, Ui.INK, true));
        root.addView(bar, Ui.fixed(a, 0, 60));
        LinearLayout tabs = Ui.row(a);
        tabs.setBackgroundColor(Color.WHITE);
        root.addView(tabs, Ui.fixed(a, 0, 44));
        ScrollView sv = new ScrollView(a);
        LinearLayout body = Ui.col(a);
        int pad = Ui.dp(a, 16);
        body.setPadding(pad, pad, pad, pad);
        sv.addView(body);
        root.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        String[] names = {"연결", "명단", "전화기", "상황 카드", "결과"};
        TextView[] tabViews = new TextView[names.length];
        Runnable[] shows = new Runnable[names.length];
        for (int i = 0; i < names.length; i++) {
            TextView t = Ui.text(a, names[i], 14, Ui.MUTED, true);
            Ui.center(t);
            tabViews[i] = t;
            final int idx = i;
            t.setOnClickListener(v -> {
                for (int j = 0; j < tabViews.length; j++) {
                    tabViews[j].setTextColor(j == idx ? Ui.BLUE : Ui.MUTED);
                    tabViews[j].setBackgroundColor(j == idx ? Color.rgb(234, 242, 255) : Color.WHITE);
                }
                body.removeAllViews();
                shows[idx].run();
            });
            tabs.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        }
        shows[0] = () -> connectTab(a, p, body);
        shows[1] = () -> rosterTab(a, p, body);
        shows[2] = () -> phoneTab(a, p, body);
        shows[3] = () -> cardTab(a, p, body);
        shows[4] = () -> resultTab(a, p, body);
        d.setContentView(root);
        d.show();
        tabViews[0].performClick();
    }

    private static SharedPreferences prefs(Activity a) { return a.getSharedPreferences("teacher", Activity.MODE_PRIVATE); }

    // ------------------------------------------------------------ 연결 안내

    private static void connectTab(Activity a, PhoneClient p, LinearLayout body) {
        String ip = MainActivity.wifiIp();
        LinearLayout c1 = Ui.card(a);
        c1.addView(Ui.text(a, "① 앱 설치", 16, Ui.INK, true));
        c1.addView(Ui.text(a, "학생 폰을 같은 와이파이에 연결하고, 인터넷 창에 아래 주소를 입력하세요.", 13, Ui.GRAY, false));
        TextView url = Ui.text(a, ip + ":" + ApkServer.PORT, 26, Ui.NAVY, true);
        Ui.center(url);
        url.setBackground(Ui.rounded(Color.rgb(234, 242, 255), Ui.dp(a, 10)));
        url.setPadding(0, Ui.dp(a, 12), 0, Ui.dp(a, 12));
        c1.addView(url, Ui.matchWrap(a, 8));
        c1.addView(Ui.text(a, "[설치 파일 받기] → 설치. 처음엔 \"출처를 알 수 없는 앱\" 허용이 한 번 필요해요.", 12, Ui.MUTED, false));
        body.addView(c1);
        LinearLayout c2 = Ui.card(a);
        c2.addView(Ui.text(a, "② 앱 열고 내 이름 고르기", 16, Ui.INK, true));
        c2.addView(Ui.text(a, "교환기는 자동으로 찾아져요. 못 찾으면 교환기 주소에 " + ip + " 를 입력하세요.", 13, Ui.GRAY, false));
        body.addView(c2, Ui.matchWrap(a, 12));
        LinearLayout c3 = Ui.card(a);
        int online = 0;
        for (PhoneClient.DirEntry e : p.dir) if (!"offline".equals(e.state)) online++;
        List<String> missing = new ArrayList<>();
        for (PhoneClient.RosterEntry r : p.roster) if (!r.taken) missing.add(r.name);
        c3.addView(Ui.text(a, "접속 현황 · " + online + (p.roster.isEmpty() ? "대" : " / " + p.roster.size() + "명"), 16, Ui.INK, true));
        if (!missing.isEmpty()) {
            c3.addView(Ui.text(a, "아직 안 들어온 학생", 12, Ui.MUTED, false));
            List<View> chips = new ArrayList<>();
            for (String n : missing) chips.add(Ui.chip(a, n, Color.rgb(255, 244, 229), Ui.DAMBER));
            c3.addView(Ui.flow(a, chips, 4), Ui.matchWrap(a, 6));
        }
        StringBuilder sb = new StringBuilder();
        for (PhoneClient.DirEntry e : p.dir) sb.append(e.num).append("  ").append(e.name).append(" (").append(e.group).append(")  ").append(stateKo(e.state)).append('\n');
        c3.addView(Ui.text(a, sb.toString(), 13, Ui.GRAY, false), Ui.matchWrap(a, 8));
        body.addView(c3, Ui.matchWrap(a, 12));
    }

    private static String stateKo(String s) {
        switch (s) {
            case "ringing": return "벨 울림";
            case "talking": return "통화 중";
            case "away": return "자리 비움";
            case "offline": return "꺼짐";
            default: return "대기";
        }
    }

    // ------------------------------------------------------------ 명단

    private static void rosterTab(Activity a, PhoneClient p, LinearLayout body) {
        SharedPreferences sp = prefs(a);
        LinearLayout c = Ui.card(a);
        c.addView(Ui.text(a, "학생 이름 (한 줄에 한 명)", 15, Ui.INK, true));
        EditText names = new EditText(a);
        names.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        names.setMinLines(6);
        names.setGravity(Gravity.TOP);
        names.setText(sp.getString("names", ""));
        names.setHint("김민지\n이준호\n정다은 …");
        c.addView(names);
        c.addView(Ui.label(a, "부서 수"));
        RadioGroup depts = new RadioGroup(a);
        depts.setOrientation(RadioGroup.HORIZONTAL);
        int saved = sp.getInt("deptCount", 4);
        for (int n = 2; n <= 5; n++) {
            RadioButton r = new RadioButton(a);
            r.setText(n + "개");
            r.setId(1000 + n);
            depts.addView(r);
            if (n == saved) r.setChecked(true);
        }
        c.addView(depts);
        c.addView(Ui.label(a, "배정"));
        RadioGroup order = new RadioGroup(a);
        order.setOrientation(RadioGroup.HORIZONTAL);
        RadioButton seq = new RadioButton(a);
        seq.setText("순서대로");
        seq.setId(2001);
        RadioButton rnd = new RadioButton(a);
        rnd.setText("무작위");
        rnd.setId(2002);
        order.addView(seq);
        order.addView(rnd);
        (sp.getBoolean("random", false) ? rnd : seq).setChecked(true);
        c.addView(order);
        body.addView(c);
        TextView preview = Ui.text(a, previewText(sp.getString("rows", "")), 13, Ui.GRAY, false);
        LinearLayout pc = Ui.card(a);
        pc.addView(Ui.text(a, "현재 명단", 15, Ui.INK, true));
        pc.addView(preview, Ui.matchWrap(a, 6));
        Button save = Ui.button(a, "명단 만들고 저장", Ui.BLUE, Color.WHITE);
        save.setOnClickListener(v -> {
            List<String> list = new ArrayList<>();
            for (String s : names.getText().toString().split("[\\n,]")) if (!s.trim().isEmpty()) list.add(s.trim());
            int dc = depts.getCheckedRadioButtonId() - 1000;
            if (dc < 2 || dc > 5) dc = 4;
            boolean random = order.getCheckedRadioButtonId() == 2002;
            if (random) Collections.shuffle(list);
            List<String[]> rows = new ArrayList<>();
            int per = (int) Math.ceil(list.size() / (double) dc);
            for (int i = 0; i < list.size(); i++) {
                int dept = per == 0 ? 0 : i / per;
                int seqNo = per == 0 ? i : i % per;
                rows.add(new String[]{list.get(i), Texts.DEPARTMENTS[dept], String.valueOf((dept + 1) * 100 + 1 + seqNo + (dept == 0 ? 0 : 0))});
            }
            String enc = Msg.encodeRows(rows);
            sp.edit().putString("names", names.getText().toString()).putInt("deptCount", dc).putBoolean("random", random).putString("rows", enc).apply();
            p.send(new Msg("roster_set").put("list", enc));
            preview.setText(previewText(enc));
            Toast.makeText(a, list.size() + "명 명단을 저장했어요.", Toast.LENGTH_SHORT).show();
        });
        body.addView(save, Ui.fixed(a, 0, 52));
        ((LinearLayout.LayoutParams) save.getLayoutParams()).topMargin = Ui.dp(a, 12);
        body.addView(pc, Ui.matchWrap(a, 12));
        body.addView(Ui.text(a, "부서마다 101~, 201~, 301~ 순서로 내선번호가 정해져요. 선생님은 100번이에요.", 12, Ui.MUTED, false), Ui.matchWrap(a, 8));
    }

    private static String previewText(String enc) {
        List<String[]> rows = Msg.decodeRows(enc);
        if (rows.isEmpty()) return "아직 명단이 없어요. 명단 없이도 학생이 이름과 부서를 직접 입력해 접속할 수 있어요.";
        StringBuilder sb = new StringBuilder();
        for (String[] r : rows) sb.append(r[2]).append("  ").append(r[0]).append("  (").append(r[1]).append(")\n");
        return sb.toString();
    }

    /** 교환기를 켤 때 저장된 명단과 설정을 다시 보낸다. */
    public static void restore(Activity a, PhoneClient p) {
        SharedPreferences sp = prefs(a);
        String rows = sp.getString("rows", "");
        if (!rows.isEmpty()) p.send(new Msg("roster_set").put("list", rows));
        p.send(new Msg("config_set").put("ptype", sp.getString("ptype", "keyphone"))
                .put("pickup", sp.getString("pickup", "")).put("xfer", sp.getString("xfer", "button"))
                .put("front", sp.getInt("front", 100)));
    }

    // ------------------------------------------------------------ 전화기 종류

    private static void phoneTab(Activity a, PhoneClient p, LinearLayout body) {
        SharedPreferences sp = prefs(a);
        LinearLayout c = Ui.card(a);
        c.addView(Ui.text(a, "전화기 종류 (모든 학생에게 적용)", 15, Ui.INK, true));
        RadioGroup g = new RadioGroup(a);
        String[][] opts = {
                {"keyphone", "사무실 키폰 (기본)", "[당겨받기]·[돌려주기]·[보류] 버튼, 내선번호 + #"},
                {"school", "학교 일반 전화기", "표시창 없음 · 당겨받기 수화기 들고 # · 돌려주기 [플래시] + 내선"},
                {"custom", "직접 설정", "당겨받기 코드를 직접 입력 (키폰 모양 사용)"}};
        String cur = sp.getString("ptype", p.phoneType);
        for (int i = 0; i < opts.length; i++) {
            RadioButton r = new RadioButton(a);
            r.setText(opts[i][1] + "\n" + opts[i][2]);
            r.setId(3000 + i);
            r.setPadding(0, Ui.dp(a, 6), 0, Ui.dp(a, 6));
            g.addView(r);
            if (opts[i][0].equals(cur)) r.setChecked(true);
        }
        c.addView(g);
        c.addView(Ui.label(a, "직접 설정: 당겨받기 코드 (예: *8, **, #)"));
        EditText code = Ui.edit(a, "비우면 [당겨받기] 버튼만 사용", false);
        code.setText(sp.getString("pickup", ""));
        c.addView(code);
        body.addView(c);
        LinearLayout c2 = Ui.card(a);
        c2.addView(Ui.text(a, "대표번호 (0번) 담당", 15, Ui.INK, true));
        c2.addView(Ui.text(a, "학생이 0번으로 걸면 이 내선이 울려요. 안내 데스크 역할을 맡길 학생의 내선번호를 넣으세요.", 12, Ui.MUTED, false));
        EditText front = Ui.edit(a, "예: 100", true);
        front.setText(String.valueOf(sp.getInt("front", p.frontDesk)));
        c2.addView(front);
        body.addView(c2, Ui.matchWrap(a, 12));
        Button save = Ui.button(a, "저장하고 모든 전화기에 적용", Ui.BLUE, Color.WHITE);
        save.setOnClickListener(v -> {
            int id = g.getCheckedRadioButtonId() - 3000;
            String pt = id >= 0 && id < opts.length ? opts[id][0] : "keyphone";
            int fd = 100;
            try { fd = Integer.parseInt(front.getText().toString().trim()); } catch (Exception ignored) { }
            String pc = "custom".equals(pt) ? code.getText().toString().trim() : "";
            sp.edit().putString("ptype", pt).putString("pickup", pc).putInt("front", fd).apply();
            p.send(new Msg("config_set").put("ptype", pt).put("pickup", pc).put("xfer", "button").put("front", fd));
            Toast.makeText(a, "모든 전화기에 적용했어요.", Toast.LENGTH_SHORT).show();
        });
        body.addView(save, Ui.fixed(a, 0, 52));
        ((LinearLayout.LayoutParams) save.getLayoutParams()).topMargin = Ui.dp(a, 12);
    }

    // ------------------------------------------------------------ 상황 카드

    private static void cardTab(Activity a, PhoneClient p, LinearLayout body) {
        LinearLayout c = Ui.card(a);
        c.addView(Ui.text(a, "받을 내선번호 (0 = 전체)", 14, Ui.INK, true));
        EditText to = Ui.edit(a, "0", true);
        to.setText("0");
        c.addView(to);
        c.addView(Ui.label(a, "카드 내용"));
        EditText text = new EditText(a);
        text.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        text.setMinLines(4);
        text.setGravity(Gravity.TOP);
        c.addView(text);
        Button pick = Ui.outline(a, "예시 카드 고르기");
        pick.setOnClickListener(v -> new AlertDialog.Builder(a).setTitle("예시 카드")
                .setItems(Texts.CARDS, (d, w) -> text.setText(Texts.CARDS[w])).show());
        c.addView(pick, Ui.fixed(a, 0, 44));
        body.addView(c);
        Button send = Ui.button(a, "카드 보내기", Ui.BLUE, Color.WHITE);
        send.setOnClickListener(v -> {
            String t = text.getText().toString().trim();
            if (t.isEmpty()) { Toast.makeText(a, "카드 내용을 입력하세요.", Toast.LENGTH_SHORT).show(); return; }
            int n = 0;
            try { n = Integer.parseInt(to.getText().toString().trim()); } catch (Exception ignored) { }
            p.send(new Msg("card").put("to", n).put("text", t));
        });
        body.addView(send, Ui.fixed(a, 0, 52));
        ((LinearLayout.LayoutParams) send.getLayoutParams()).topMargin = Ui.dp(a, 12);
    }

    // ------------------------------------------------------------ 연습 결과

    private static void resultTab(Activity a, PhoneClient p, LinearLayout body) {
        p.send(new Msg("stats"));
        TextView loading = Ui.text(a, "불러오는 중…", 13, Ui.MUTED, false);
        body.addView(loading);
        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            body.removeAllViews();
            List<String[]> rows = p.stats;
            int n = 0;
            double ringSum = 0, evalSum = 0;
            int ringN = 0, evalN = 0, over = 0;
            for (String[] r : rows) {
                if (r.length < 11) continue;
                n++;
                if (!r[4].isEmpty()) { ringSum += Double.parseDouble(r[4]); ringN++; }
                if (!r[7].isEmpty()) { evalSum += Double.parseDouble(r[7]); evalN++; }
                try { over += Integer.parseInt(r[10]); } catch (Exception ignored) { }
            }
            LinearLayout tiles = Ui.row(a);
            tiles.addView(tile(a, "평균 벨 횟수", ringN == 0 ? "-" : String.format(java.util.Locale.KOREA, "%.1f번", ringSum / ringN)), Ui.weight(a, 0, 3));
            tiles.addView(tile(a, "보류 30초 초과", over + "건"), Ui.weight(a, 0, 3));
            tiles.addView(tile(a, "상대 평가", evalN == 0 ? "-" : String.format(java.util.Locale.KOREA, "%.1f점", evalSum / evalN)), Ui.weight(a, 0, 3));
            body.addView(tiles);
            LinearLayout table = Ui.card(a);
            table.addView(row(a, new String[]{"학생", "벨 평균", "최장 보류", "돌려주기", "평가", "미션"}, true, null));
            StringBuilder csv = new StringBuilder("내선,이름,부서,통화수,벨평균,최장보류(초),돌려주기(성공/시도),평가평균,미션단계\n");
            for (String[] r : rows) {
                if (r.length < 11) continue;
                boolean[] bad = {false,
                        !r[4].isEmpty() && Double.parseDouble(r[4]) > 3,
                        !r[5].isEmpty() && Integer.parseInt(r[5]) > 30,
                        r[6].startsWith("0/") && !r[6].equals("0/0"),
                        !r[7].isEmpty() && Double.parseDouble(r[7]) < 3.5,
                        false};
                int lvl = Integer.parseInt(r[8]);
                table.addView(row(a, new String[]{r[0] + " " + r[1], r[4].isEmpty() ? "—" : r[4] + "번", r[5].isEmpty() ? "—" : r[5] + "초",
                        r[6], r[7].isEmpty() ? "—" : r[7], lvl > PbxServer.MISSION_COUNT ? "완료" : lvl + "단계"}, false, bad));
                csv.append(r[0]).append(',').append(r[1]).append(',').append(r[2]).append(',').append(r[3]).append(',')
                        .append(r[4]).append(',').append(r[5]).append(',').append(r[6]).append(',').append(r[7]).append(',').append(Math.min(lvl, PbxServer.MISSION_COUNT + 1) - 1).append('\n');
            }
            body.addView(table, Ui.matchWrap(a, 12));
            body.addView(Ui.text(a, "주황색은 기준을 넘은 항목이에요 (벨 3번, 보류 30초, 평가 3.5점).", 12, Ui.MUTED, false), Ui.matchWrap(a, 6));
            Button share = Ui.outline(a, "결과 파일로 내보내기 (CSV)");
            share.setOnClickListener(v -> {
                Intent i = new Intent(Intent.ACTION_SEND);
                i.setType("text/plain");
                i.putExtra(Intent.EXTRA_SUBJECT, "전화 예절 연습 결과");
                i.putExtra(Intent.EXTRA_TEXT, csv.toString());
                a.startActivity(Intent.createChooser(i, "결과 보내기"));
            });
            body.addView(share, Ui.fixed(a, 0, 48));
            ((LinearLayout.LayoutParams) share.getLayoutParams()).topMargin = Ui.dp(a, 12);
            Button refresh = Ui.outline(a, "새로 고침");
            refresh.setOnClickListener(v -> { body.removeAllViews(); resultTab(a, p, body); });
            body.addView(refresh, Ui.fixed(a, 0, 48));
            ((LinearLayout.LayoutParams) refresh.getLayoutParams()).topMargin = Ui.dp(a, 8);
        }, 600);
    }

    private static View tile(Activity a, String label, String val) {
        LinearLayout t = Ui.card(a);
        t.addView(Ui.text(a, label, 11, Ui.MUTED, true));
        t.addView(Ui.text(a, val, 20, Ui.INK, true));
        return t;
    }

    private static View row(Activity a, String[] cells, boolean head, boolean[] bad) {
        LinearLayout r = Ui.row(a);
        r.setPadding(0, Ui.dp(a, 7), 0, Ui.dp(a, 7));
        float[] w = {1.6f, 0.9f, 0.9f, 0.8f, 0.6f, 0.8f};
        for (int i = 0; i < cells.length; i++) {
            boolean b = bad != null && bad[i];
            TextView t = Ui.text(a, cells[i], head ? 11 : 12, head ? Ui.MUTED : b ? Ui.DAMBER : Ui.INK, head || b || i == 0);
            r.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, w[i]));
        }
        return r;
    }
}
