package kr.edu.phonepractice;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.Ringtone;
import android.media.RingtoneManager;
import android.media.ToneGenerator;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.VibrationEffect;
import android.os.Vibrator;

/** 벨소리, 연결음(뚜르르), 통화중음, 알림음. */
public class Sounds {
    private final Context ctx;
    private final Handler h = new Handler(Looper.getMainLooper());
    private ToneGenerator tone;
    private Ringtone ring;
    private boolean ringing, ringback;

    public Sounds(Context ctx) {
        this.ctx = ctx;
        try { tone = new ToneGenerator(AudioManager.STREAM_VOICE_CALL, 80); } catch (Exception ignored) { }
    }

    private final Runnable ringLoop = new Runnable() {
        @Override public void run() {
            if (!ringing) return;
            try { if (ring != null && !ring.isPlaying()) ring.play(); } catch (Exception ignored) { }
            vibrate();
            h.postDelayed(this, 2000);
        }
    };

    public void startRing() {
        if (ringing) return;
        ringing = true;
        try {
            if (ring == null) {
                Uri u = RingtoneManager.getActualDefaultRingtoneUri(ctx, RingtoneManager.TYPE_RINGTONE);
                if (u == null) u = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION);
                ring = RingtoneManager.getRingtone(ctx, u);
                if (ring != null) {
                    ring.setAudioAttributes(new AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build());
                    if (Build.VERSION.SDK_INT >= 28) ring.setLooping(true);
                }
            }
        } catch (Exception ignored) { }
        h.post(ringLoop);
    }

    public void stopRing() {
        ringing = false;
        h.removeCallbacks(ringLoop);
        try { if (ring != null) ring.stop(); } catch (Exception ignored) { }
    }

    @SuppressWarnings("deprecation")
    private void vibrate() {
        try {
            Vibrator v = (Vibrator) ctx.getSystemService(Context.VIBRATOR_SERVICE);
            if (v == null) return;
            if (Build.VERSION.SDK_INT >= 26) v.vibrate(VibrationEffect.createOneShot(600, VibrationEffect.DEFAULT_AMPLITUDE));
            else v.vibrate(600);
        } catch (Exception ignored) { }
    }

    public void startRingback() {
        if (ringback || tone == null) return;
        ringback = true;
        try { tone.startTone(ToneGenerator.TONE_SUP_RINGTONE); } catch (Exception ignored) { }
    }

    public void stopRingback() {
        if (!ringback) return;
        ringback = false;
        try { if (tone != null) tone.stopTone(); } catch (Exception ignored) { }
    }

    private boolean dialTone;

    public void startDialTone() {
        if (dialTone || tone == null) return;
        dialTone = true;
        try { tone.startTone(ToneGenerator.TONE_SUP_DIAL); } catch (Exception ignored) { }
    }

    public void stopDialTone() {
        if (!dialTone) return;
        dialTone = false;
        try { if (tone != null) tone.stopTone(); } catch (Exception ignored) { }
    }

    /** 키패드 누를 때 나는 소리. */
    public void key(char k) {
        if (tone == null) return;
        int t;
        switch (k) {
            case '0': t = ToneGenerator.TONE_DTMF_0; break;
            case '1': t = ToneGenerator.TONE_DTMF_1; break;
            case '2': t = ToneGenerator.TONE_DTMF_2; break;
            case '3': t = ToneGenerator.TONE_DTMF_3; break;
            case '4': t = ToneGenerator.TONE_DTMF_4; break;
            case '5': t = ToneGenerator.TONE_DTMF_5; break;
            case '6': t = ToneGenerator.TONE_DTMF_6; break;
            case '7': t = ToneGenerator.TONE_DTMF_7; break;
            case '8': t = ToneGenerator.TONE_DTMF_8; break;
            case '9': t = ToneGenerator.TONE_DTMF_9; break;
            case '*': t = ToneGenerator.TONE_DTMF_S; break;
            case '#': t = ToneGenerator.TONE_DTMF_P; break;
            default: return;
        }
        try {
            if (dialTone) { tone.stopTone(); dialTone = false; }
            tone.startTone(t, 120);
        } catch (Exception ignored) { }
    }

    public void busy() {
        if (tone == null) return;
        try { tone.startTone(ToneGenerator.TONE_SUP_BUSY, 2500); } catch (Exception ignored) { }
    }

    public void hangupBeep() {
        if (tone == null) return;
        try { tone.startTone(ToneGenerator.TONE_PROP_PROMPT, 300); } catch (Exception ignored) { }
    }

    public void notifyBeep() {
        if (tone == null) return;
        try { tone.startTone(ToneGenerator.TONE_PROP_BEEP2, 300); } catch (Exception ignored) { }
    }

    public void release() {
        stopDialTone();
        stopRing();
        stopRingback();
        try { if (tone != null) tone.release(); } catch (Exception ignored) { }
        tone = null;
    }
}
