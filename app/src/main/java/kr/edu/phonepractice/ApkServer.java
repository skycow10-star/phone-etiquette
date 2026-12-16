package kr.edu.phonepractice;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;

/** 선생님 폰에서 이 앱의 설치 파일을 나눠 주는 아주 작은 웹 서버 (포트 8080). */
public class ApkServer {
    public static final int PORT = 8080;
    private final File apk;
    private volatile boolean running;
    private ServerSocket ss;

    public ApkServer(File apk) { this.apk = apk; }

    public void start() {
        running = true;
        Thread t = new Thread(() -> {
            try {
                ss = new ServerSocket();
                ss.setReuseAddress(true);
                ss.bind(new InetSocketAddress(PORT));
                while (running) {
                    Socket s = ss.accept();
                    Thread h = new Thread(() -> serve(s), "apk-client");
                    h.setDaemon(true);
                    h.start();
                }
            } catch (IOException ignored) { }
        }, "apk-server");
        t.setDaemon(true);
        t.start();
    }

    public void stop() {
        running = false;
        try { if (ss != null) ss.close(); } catch (IOException ignored) { }
    }

    private void serve(Socket s) {
        try {
            s.setSoTimeout(15000);
            BufferedReader r = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8));
            String first = r.readLine();
            if (first == null) { s.close(); return; }
            String line;
            while ((line = r.readLine()) != null && !line.isEmpty()) { /* 헤더 무시 */ }
            String path = first.split(" ").length > 1 ? first.split(" ")[1] : "/";
            OutputStream out = s.getOutputStream();
            if (path.startsWith("/PhonePractice.apk")) {
                String head = "HTTP/1.1 200 OK\r\n"
                        + "Content-Type: application/vnd.android.package-archive\r\n"
                        + "Content-Length: " + apk.length() + "\r\n"
                        + "Content-Disposition: attachment; filename=\"PhonePractice.apk\"\r\n"
                        + "Connection: close\r\n\r\n";
                out.write(head.getBytes(StandardCharsets.US_ASCII));
                try (InputStream in = new FileInputStream(apk)) {
                    byte[] buf = new byte[64 * 1024];
                    int n;
                    while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                }
            } else {
                String html = "<!doctype html><html lang=\"ko\"><head><meta charset=\"utf-8\">"
                        + "<meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">"
                        + "<title>전화 예절 연습 설치</title></head>"
                        + "<body style=\"font-family:sans-serif;padding:24px;line-height:1.6\">"
                        + "<h2>전화 예절 연습 앱 설치</h2>"
                        + "<p>아래 버튼을 눌러 내려받은 뒤, 알림이나 다운로드 목록에서 파일을 열어 설치하세요.</p>"
                        + "<p><a href=\"/PhonePractice.apk\" style=\"display:inline-block;background:#1E6EDC;color:#fff;"
                        + "padding:14px 22px;border-radius:12px;text-decoration:none;font-weight:bold\">설치 파일 받기</a></p>"
                        + "<p style=\"color:#555\">처음 설치할 때 \"출처를 알 수 없는 앱 설치\"를 한 번 허용해야 해요.</p>"
                        + "</body></html>";
                byte[] body = html.getBytes(StandardCharsets.UTF_8);
                String head = "HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: "
                        + body.length + "\r\nConnection: close\r\n\r\n";
                out.write(head.getBytes(StandardCharsets.US_ASCII));
                out.write(body);
            }
            out.flush();
        } catch (IOException ignored) {
        } finally {
            try { s.close(); } catch (IOException ignored) { }
        }
    }
}
