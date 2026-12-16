package kr.edu.phonepractice;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioDeviceInfo;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioRecord;
import android.media.AudioTrack;
import android.media.MediaRecorder;
import android.media.audiofx.AcousticEchoCanceler;
import android.media.audiofx.NoiseSuppressor;
import android.os.Build;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.TimeUnit;

/** 마이크 → UDP, UDP → 스피커. 보류 대기음과 통화 녹음도 담당. */
public class AudioEngine {
    public static final int RATE = 16000;
    public static final int FRAME_SAMPLES = 320; // 20ms
    public static final int FRAME_BYTES = FRAME_SAMPLES * 2;

    public static final int MODE_NONE = 0, MODE_TALK = 1, MODE_HOLD_MUSIC = 2;

    private final Context ctx;
    private final AudioManager am;
    private final DatagramSocket udp;
    private final InetAddress server;
    private volatile int mode = MODE_NONE;
    private volatile boolean speaker;
    private volatile boolean closed;
    private volatile boolean muted;

    private final ArrayBlockingQueue<byte[]> playQ = new ArrayBlockingQueue<>(12);
    private final ArrayBlockingQueue<byte[]> recQ = new ArrayBlockingQueue<>(50);

    private Thread micThread, playThread;
    private volatile boolean micRun, playRun;

    private volatile WavWriter recorder;
    private final Object recLock = new Object();

    public AudioEngine(Context ctx, DatagramSocket udp, InetAddress server) {
        this.ctx = ctx.getApplicationContext();
        this.am = (AudioManager) ctx.getSystemService(Context.AUDIO_SERVICE);
        this.udp = udp;
        this.server = server;
        Thread rx = new Thread(this::recvLoop, "audio-rx");
        rx.setDaemon(true);
        rx.start();
    }

    public int getMode() { return mode; }

    public synchronized void setMode(int m) {
        if (closed || m == mode) return;
        mode = m;
        stopMic();
        stopPlay();
        playQ.clear();
        if (m == MODE_TALK) {
            am.setMode(AudioManager.MODE_IN_COMMUNICATION);
            applySpeaker();
            startPlay();
            startMic();
        } else if (m == MODE_HOLD_MUSIC) {
            am.setMode(AudioManager.MODE_IN_COMMUNICATION);
            applySpeaker();
            startPlay();
        } else {
            am.setMode(AudioManager.MODE_NORMAL);
            clearSpeaker();
        }
    }

    public void setMuted(boolean m) { muted = m; }

    public boolean isMuted() { return muted; }

    public boolean isSpeaker() { return speaker; }

    public void setSpeaker(boolean on) {
        speaker = on;
        if (mode != MODE_NONE) applySpeaker();
    }

    @SuppressWarnings("deprecation")
    private void applySpeaker() {
        try {
            if (Build.VERSION.SDK_INT >= 31) {
                if (speaker) {
                    for (AudioDeviceInfo d : am.getAvailableCommunicationDevices()) {
                        if (d.getType() == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER) { am.setCommunicationDevice(d); break; }
                    }
                } else {
                    am.clearCommunicationDevice();
                }
            } else {
                am.setSpeakerphoneOn(speaker);
            }
        } catch (Exception ignored) { }
    }

    @SuppressWarnings("deprecation")
    private void clearSpeaker() {
        try {
            if (Build.VERSION.SDK_INT >= 31) am.clearCommunicationDevice();
            else am.setSpeakerphoneOn(false);
        } catch (Exception ignored) { }
    }

    // ---------------------------------------------------------- 마이크

    private void startMic() {
        micRun = true;
        micThread = new Thread(this::micLoop, "audio-mic");
        micThread.start();
    }

    private void stopMic() {
        micRun = false;
        if (micThread != null) {
            try { micThread.join(500); } catch (InterruptedException ignored) { }
            micThread = null;
        }
    }

    @SuppressWarnings("MissingPermission")
    private void micLoop() {
        int min = AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
        AudioRecord rec;
        try {
            rec = new AudioRecord(MediaRecorder.AudioSource.VOICE_COMMUNICATION, RATE,
                    AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, Math.max(min, FRAME_BYTES * 4));
            if (rec.getState() != AudioRecord.STATE_INITIALIZED) { rec.release(); return; }
        } catch (Exception e) {
            return;
        }
        AcousticEchoCanceler aec = null;
        NoiseSuppressor ns = null;
        try {
            if (AcousticEchoCanceler.isAvailable()) { aec = AcousticEchoCanceler.create(rec.getAudioSessionId()); if (aec != null) aec.setEnabled(true); }
            if (NoiseSuppressor.isAvailable()) { ns = NoiseSuppressor.create(rec.getAudioSessionId()); if (ns != null) ns.setEnabled(true); }
        } catch (Exception ignored) { }
        byte[] frame = new byte[FRAME_BYTES];
        try {
            rec.startRecording();
            while (micRun) {
                int got = 0;
                while (got < FRAME_BYTES && micRun) {
                    int n = rec.read(frame, got, FRAME_BYTES - got);
                    if (n <= 0) break;
                    got += n;
                }
                if (got < FRAME_BYTES) continue;
                if (muted) java.util.Arrays.fill(frame, (byte) 0);
                byte[] pkt = new byte[FRAME_BYTES + 1];
                pkt[0] = 'A';
                System.arraycopy(frame, 0, pkt, 1, FRAME_BYTES);
                try { udp.send(new DatagramPacket(pkt, pkt.length, server, PbxServer.UDP_PORT)); } catch (IOException ignored) { }
                WavWriter w = recorder;
                if (w != null) {
                    byte[] in = recQ.poll();
                    w.write(mix(frame, in));
                }
            }
        } catch (Exception ignored) {
        } finally {
            try { rec.stop(); } catch (Exception ignored) { }
            rec.release();
            if (aec != null) aec.release();
            if (ns != null) ns.release();
        }
    }

    private static byte[] mix(byte[] a, byte[] b) {
        if (b == null) return a.clone();
        byte[] out = new byte[FRAME_BYTES];
        for (int i = 0; i < FRAME_BYTES; i += 2) {
            int sa = (short) ((a[i] & 0xff) | (a[i + 1] << 8));
            int sb = (short) ((b[i] & 0xff) | (b[i + 1] << 8));
            int s = Math.max(-32768, Math.min(32767, sa + sb));
            out[i] = (byte) s;
            out[i + 1] = (byte) (s >> 8);
        }
        return out;
    }

    // ---------------------------------------------------------- 수신/재생

    private void recvLoop() {
        byte[] buf = new byte[4096];
        DatagramPacket p = new DatagramPacket(buf, buf.length);
        while (!closed) {
            try {
                p.setLength(buf.length);
                udp.receive(p);
                if (p.getLength() != FRAME_BYTES + 1 || buf[0] != 'A') continue;
                if (mode != MODE_TALK) continue;
                byte[] f = new byte[FRAME_BYTES];
                System.arraycopy(buf, 1, f, 0, FRAME_BYTES);
                if (!playQ.offer(f)) { playQ.poll(); playQ.offer(f); }
                if (recorder != null && !recQ.offer(f)) { recQ.poll(); recQ.offer(f); }
            } catch (IOException e) {
                if (closed || udp.isClosed()) return;
            }
        }
    }

    private void startPlay() {
        playRun = true;
        playThread = new Thread(this::playLoop, "audio-play");
        playThread.start();
    }

    private void stopPlay() {
        playRun = false;
        if (playThread != null) {
            try { playThread.join(500); } catch (InterruptedException ignored) { }
            playThread = null;
        }
    }

    private void playLoop() {
        int min = AudioTrack.getMinBufferSize(RATE, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT);
        AudioTrack track;
        try {
            track = new AudioTrack(
                    new AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build(),
                    new AudioFormat.Builder().setSampleRate(RATE)
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build(),
                    Math.max(min, FRAME_BYTES * 4), AudioTrack.MODE_STREAM, AudioManager.AUDIO_SESSION_ID_GENERATE);
        } catch (Exception e) {
            return;
        }
        byte[] silence = new byte[FRAME_BYTES];
        HoldMusic music = new HoldMusic();
        try {
            track.play();
            while (playRun) {
                if (mode == MODE_HOLD_MUSIC) {
                    track.write(music.next(), 0, FRAME_BYTES);
                    continue;
                }
                byte[] f = playQ.poll(40, TimeUnit.MILLISECONDS);
                // 지연이 쌓이면 오래된 프레임을 버린다.
                while (playQ.size() > 4) f = playQ.poll();
                track.write(f != null ? f : silence, 0, FRAME_BYTES);
            }
        } catch (Exception ignored) {
        } finally {
            try { track.stop(); } catch (Exception ignored) { }
            track.release();
        }
    }

    /** 간단한 보류 대기음 (직접 만든 짧은 멜로디). */
    static class HoldMusic {
        private static final double[] NOTES = {523.25, 659.25, 783.99, 659.25, 587.33, 698.46, 880.0, 698.46,
                523.25, 659.25, 783.99, 1046.5, 987.77, 783.99, 587.33, 0};
        private int sample;

        byte[] next() {
            byte[] out = new byte[FRAME_BYTES];
            int noteLen = RATE * 4 / 10; // 0.4초
            for (int i = 0; i < FRAME_SAMPLES; i++) {
                int idx = (sample / noteLen) % NOTES.length;
                int pos = sample % noteLen;
                double f = NOTES[idx];
                double env = Math.min(1.0, pos / 400.0) * Math.max(0.0, 1.0 - pos / (double) noteLen);
                double v = f == 0 ? 0 : Math.sin(2 * Math.PI * f * sample / RATE) * 0.6 + Math.sin(4 * Math.PI * f * sample / RATE) * 0.15;
                int s = (int) (v * env * 6000);
                out[2 * i] = (byte) s;
                out[2 * i + 1] = (byte) (s >> 8);
                sample++;
            }
            return out;
        }
    }

    // ---------------------------------------------------------- 녹음

    public boolean isRecording() { return recorder != null; }

    public void startRecording(File f) throws IOException {
        synchronized (recLock) {
            if (recorder != null) return;
            recQ.clear();
            recorder = new WavWriter(f);
        }
    }

    public File stopRecording() {
        synchronized (recLock) {
            WavWriter w = recorder;
            recorder = null;
            if (w == null) return null;
            try { Thread.sleep(60); } catch (InterruptedException ignored) { }
            w.close();
            return w.file;
        }
    }

    public void close() {
        closed = true;
        stopRecording();
        setModeForce(MODE_NONE);
    }

    private synchronized void setModeForce(int m) {
        stopMic();
        stopPlay();
        mode = m;
        try { am.setMode(AudioManager.MODE_NORMAL); } catch (Exception ignored) { }
        clearSpeaker();
    }

    static class WavWriter {
        final File file;
        private final RandomAccessFile raf;
        private int dataLen;

        WavWriter(File f) throws IOException {
            file = f;
            raf = new RandomAccessFile(f, "rw");
            raf.setLength(0);
            raf.write(new byte[44]);
        }

        synchronized void write(byte[] b) {
            try { raf.write(b); dataLen += b.length; } catch (IOException ignored) { }
        }

        synchronized void close() {
            try {
                raf.seek(0);
                raf.writeBytes("RIFF");
                raf.writeInt(Integer.reverseBytes(36 + dataLen));
                raf.writeBytes("WAVE");
                raf.writeBytes("fmt ");
                raf.writeInt(Integer.reverseBytes(16));
                raf.writeShort(Short.reverseBytes((short) 1));
                raf.writeShort(Short.reverseBytes((short) 1));
                raf.writeInt(Integer.reverseBytes(RATE));
                raf.writeInt(Integer.reverseBytes(RATE * 2));
                raf.writeShort(Short.reverseBytes((short) 2));
                raf.writeShort(Short.reverseBytes((short) 16));
                raf.writeBytes("data");
                raf.writeInt(Integer.reverseBytes(dataLen));
                raf.close();
            } catch (IOException ignored) { }
        }
    }
}
