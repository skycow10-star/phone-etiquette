package kr.edu.phonepractice;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.media.MediaPlayer;
import android.media.MediaRecorder;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** 혼자 연습: 폰의 음성 합성이 고객 대사를 읽고, 학생은 대답을 녹음한다. */
public class SoloActivity extends Activity {
    private final Handler h = new Handler(Looper.getMainLooper());
    private TextToSpeech tts;
    private boolean ttsReady;
    private Scripts.Situation sit;
    private int sitIdx, step = -1;
    private String mode = "smart", myName = "", myGroup = "";
    private LinearLayout log;
    private ScrollView logScroll;
    private Button nextBtn, recBtn;
    private TextView progressTv;
    private MediaRecorder recorder;
    private File recFile;
    private MediaPlayer player;
    private final List<File> answers = new ArrayList<>();

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        PhoneClient p = Core.client;
        if (p != null) {
            myName = p.myName;
            myGroup = p.myGroup;
            mode = "desk".equals(Core.shape(this)) ? ("school".equals(p.phoneType) ? "school" : "keyphone") : "smart";
        } else {
            myName = getSharedPreferences("p", MODE_PRIVATE).getString("name", "나");
            myGroup = getSharedPreferences("p", MODE_PRIVATE).getString("dept", "영업부");
        }
        tts = new TextToSpeech(this, status -> {
            if (status == TextToSpeech.SUCCESS) {
                int r = tts.setLanguage(Locale.KOREAN);
                ttsReady = r != TextToSpeech.LANG_MISSING_DATA && r != TextToSpeech.LANG_NOT_SUPPORTED;
                tts.setSpeechRate(0.95f);
            }
            if (!ttsReady) h.post(() -> Toast.makeText(this, "이 폰에서 한국어 음성 합성을 쓸 수 없어요. 글자로 보여 드릴게요.", Toast.LENGTH_LONG).show());
        });
        tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
            @Override public void onStart(String id) { }
            @Override public void onDone(String id) { h.post(() -> nextBtn.setEnabled(true)); }
            @Override public void onError(String id) { h.post(() -> nextBtn.setEnabled(true)); }
        });
        int idx = getIntent().getIntExtra("situation", -1);
        buildUi();
        if (idx >= 0) start(idx); else pickSituation();
    }

    @Override
    protected void onDestroy() {
        stopRecording(false);
        if (tts != null) { tts.stop(); tts.shutdown(); }
        if (player != null) { player.release(); player = null; }
        super.onDestroy();
    }

    private void pickSituation() {
        String[] items = new String[Scripts.ALL.length];
        for (int i = 0; i < items.length; i++) items[i] = Scripts.ALL[i].title + "  ·  " + Scripts.ALL[i].desc;
        new AlertDialog.Builder(this).setTitle("어떤 상황을 연습할까요?")
                .setItems(items, (d, w) -> start(w))
                .setOnCancelListener(d -> finish())
                .show();
    }

    private void buildUi() {
        LinearLayout root = Ui.col(this);
        root.setBackgroundColor(Ui.BG);
        LinearLayout bar = Ui.row(this);
        bar.setBackgroundColor(Color.WHITE);
        bar.setPadding(Ui.dp(this, 16), 0, Ui.dp(this, 16), 0);
        LinearLayout tt = Ui.col(this);
        tt.addView(Ui.text(this, "혼자 연습", 18, Ui.INK, true));
        progressTv = Ui.text(this, "", 12, Ui.MUTED, false);
        tt.addView(progressTv);
        bar.addView(tt, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Button other = Ui.outline(this, "다른 상황");
        other.setTextSize(13);
        other.setOnClickListener(v -> pickSituation());
        bar.addView(other, Ui.fixed(this, 92, 36));
        root.addView(bar, Ui.fixed(this, 0, 62));

        logScroll = new ScrollView(this);
        log = Ui.col(this);
        int pad = Ui.dp(this, 16);
        log.setPadding(pad, pad, pad, pad);
        logScroll.addView(log);
        root.addView(logScroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout ctl = Ui.row(this);
        ctl.setPadding(pad, Ui.dp(this, 10), pad, Ui.dp(this, 16));
        ctl.setBackgroundColor(Color.WHITE);
        Button again = Ui.outline(this, "다시 듣기");
        again.setOnClickListener(v -> speakCurrent());
        ctl.addView(again, Ui.weight(this, 52, 4));
        recBtn = Ui.button(this, "대답 녹음", Ui.DRED, Color.WHITE);
        recBtn.setOnClickListener(v -> toggleRecord());
        ctl.addView(recBtn, Ui.weight(this, 52, 4));
        nextBtn = Ui.button(this, "다음", Ui.BLUE, Color.WHITE);
        nextBtn.setOnClickListener(v -> next());
        ctl.addView(nextBtn, Ui.weight(this, 52, 4));
        root.addView(ctl);
        setContentView(root);
    }

    private void start(int idx) {
        stopRecording(false);
        sitIdx = idx;
        sit = Scripts.ALL[idx];
        step = -1;
        answers.clear();
        log.removeAllViews();
        addInfo("상황: " + sit.title + " · " + sit.desc + "\n상대: " + sit.other + "\n\n파란 칸의 대사를 소리 내어 말하고 [대답 녹음]으로 녹음해 보세요.");
        next();
    }

    private void next() {
        if (recorder != null) stopRecording(true);
        step++;
        if (sit == null) return;
        if (step >= sit.lines.length) { finishSituation(); return; }
        progressTv.setText(sit.title + " · " + (step + 1) + " / " + sit.lines.length);
        Scripts.Line l = sit.lines[step];
        recBtn.setVisibility(View.GONE);
        nextBtn.setEnabled(true);
        switch (l.role) {
            case Scripts.CUST:
            case Scripts.MGR:
                addBubble(Scripts.MGR.equals(l.role) ? "담당자" : sit.other, Scripts.fill(l.text, myName, myGroup), false);
                speakCurrent();
                break;
            case Scripts.ME:
                addBubble("나 · 이렇게 말해 보세요", Scripts.fill(l.text, myName, myGroup), true);
                recBtn.setVisibility(View.VISIBLE);
                recBtn.setText("대답 녹음");
                break;
            case Scripts.ACT:
                addAct(l.actFor(mode));
                break;
            default:
                addTip(l.text);
        }
        scrollDown();
    }

    private void speakCurrent() {
        if (sit == null || step < 0 || step >= sit.lines.length) return;
        Scripts.Line l = sit.lines[step];
        if (!(Scripts.CUST.equals(l.role) || Scripts.MGR.equals(l.role))) return;
        if (!ttsReady) return;
        nextBtn.setEnabled(false);
        tts.speak(Scripts.fill(l.text, myName, myGroup), TextToSpeech.QUEUE_FLUSH, null, "line" + step);
        h.postDelayed(() -> nextBtn.setEnabled(true), 8000);
    }

    private void toggleRecord() {
        if (recorder != null) { stopRecording(true); return; }
        if (Build.VERSION.SDK_INT >= 23 && checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 2);
            return;
        }
        File dir = new File(getFilesDir(), "solo");
        if (!dir.exists()) dir.mkdirs();
        recFile = new File(dir, "혼자연습_" + sit.title.replace(" ", "") + "_" + (answers.size() + 1) + "_"
                + new java.text.SimpleDateFormat("MMdd_HHmmss", Locale.KOREA).format(new java.util.Date()) + ".m4a");
        try {
            recorder = Build.VERSION.SDK_INT >= 31 ? new MediaRecorder(this) : new MediaRecorder();
            recorder.setAudioSource(MediaRecorder.AudioSource.MIC);
            recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
            recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
            recorder.setAudioSamplingRate(44100);
            recorder.setAudioEncodingBitRate(96000);
            recorder.setOutputFile(recFile.getAbsolutePath());
            recorder.prepare();
            recorder.start();
            recBtn.setText("● 녹음 끝내기");
        } catch (Exception e) {
            recorder = null;
            Toast.makeText(this, "녹음을 시작할 수 없어요.", Toast.LENGTH_SHORT).show();
        }
    }

    private void stopRecording(boolean keep) {
        if (recorder == null) return;
        try { recorder.stop(); } catch (Exception e) { keep = false; }
        recorder.release();
        recorder = null;
        if (keep && recFile != null) {
            answers.add(recFile);
            addPlay("내 대답 " + answers.size(), recFile);
            recBtn.setText("다시 녹음");
        }
    }

    private void finishSituation() {
        progressTv.setText(sit.title + " · 끝");
        recBtn.setVisibility(View.GONE);
        addInfo("연습 끝! 내 대답을 다시 들어 보고, 첫인사·복창·마무리 인사를 잘했는지 스스로 확인해 보세요.");
        nextBtn.setText("처음부터");
        nextBtn.setOnClickListener(v -> { nextBtn.setText("다음"); nextBtn.setOnClickListener(x -> next()); start(sitIdx); });
        scrollDown();
    }

    // ------------------------------------------------------------ 말풍선

    private void addBubble(String who, String text, boolean me) {
        LinearLayout b = Ui.col(this);
        b.addView(Ui.text(this, who, 11, me ? Ui.BLUE : Ui.MUTED, true));
        TextView t = Ui.text(this, text, 16, Ui.INK, false);
        t.setLineSpacing(0, 1.2f);
        t.setBackground(Ui.rounded(me ? Color.rgb(234, 242, 255) : Color.WHITE, Ui.dp(this, 14), Ui.dp(this, me ? 2 : 1), me ? Color.rgb(191, 213, 247) : Color.rgb(230, 232, 236)));
        t.setPadding(Ui.dp(this, 12), Ui.dp(this, 10), Ui.dp(this, 12), Ui.dp(this, 10));
        b.addView(t, Ui.matchWrap(this, 3));
        log.addView(b, Ui.matchWrap(this, 10));
    }

    private void addAct(String text) {
        TextView t = Ui.text(this, "버튼  " + text, 14, Color.WHITE, true);
        t.setBackground(Ui.rounded(Color.rgb(59, 63, 70), Ui.dp(this, 10)));
        t.setPadding(Ui.dp(this, 12), Ui.dp(this, 9), Ui.dp(this, 12), Ui.dp(this, 9));
        log.addView(t, Ui.matchWrap(this, 10));
    }

    private void addTip(String text) { log.addView(Ui.hint(this, text), Ui.matchWrap(this, 10)); }

    private void addInfo(String text) {
        TextView t = Ui.text(this, text, 13, Ui.GRAY, false);
        t.setLineSpacing(0, 1.2f);
        log.addView(t, Ui.matchWrap(this, 6));
    }

    private void addPlay(String label, File f) {
        Button b = Ui.outline(this, "▶ " + label + " 듣기");
        b.setTextSize(13);
        b.setOnClickListener(v -> {
            if (player != null) { player.release(); player = null; }
            try {
                player = new MediaPlayer();
                player.setDataSource(f.getAbsolutePath());
                player.prepare();
                player.start();
            } catch (Exception e) { Toast.makeText(this, "재생할 수 없어요.", Toast.LENGTH_SHORT).show(); }
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, Ui.dp(this, 40));
        lp.topMargin = Ui.dp(this, 6);
        lp.gravity = Gravity.END;
        log.addView(b, lp);
        scrollDown();
    }

    private void scrollDown() { logScroll.post(() -> logScroll.fullScroll(View.FOCUS_DOWN)); }
}
