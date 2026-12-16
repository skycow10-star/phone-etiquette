package kr.edu.phonepractice;

import java.net.URLDecoder;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 한 줄짜리 제어 메시지: cmd\tkey=value\tkey=value (값은 URL 인코딩). */
public final class Msg {
    public final String cmd;
    private final Map<String, String> fields = new LinkedHashMap<>();

    public Msg(String cmd) { this.cmd = cmd; }

    public Msg put(String k, Object v) {
        fields.put(k, v == null ? "" : String.valueOf(v));
        return this;
    }

    public String get(String k) {
        String v = fields.get(k);
        return v == null ? "" : v;
    }

    public int getInt(String k, int def) {
        try { return Integer.parseInt(get(k).trim()); } catch (NumberFormatException e) { return def; }
    }

    public long getLong(String k, long def) {
        try { return Long.parseLong(get(k).trim()); } catch (NumberFormatException e) { return def; }
    }

    public boolean getBool(String k) {
        String v = get(k);
        return "1".equals(v) || "true".equals(v);
    }

    public String encode() {
        StringBuilder sb = new StringBuilder(enc(cmd));
        for (Map.Entry<String, String> e : fields.entrySet()) {
            sb.append('\t').append(enc(e.getKey())).append('=').append(enc(e.getValue()));
        }
        return sb.toString();
    }

    public static Msg decode(String line) {
        String[] parts = line.split("\t", -1);
        Msg m = new Msg(dec(parts[0]));
        for (int i = 1; i < parts.length; i++) {
            int eq = parts[i].indexOf('=');
            if (eq < 0) continue;
            m.fields.put(dec(parts[i].substring(0, eq)), dec(parts[i].substring(eq + 1)));
        }
        return m;
    }

    public static String enc(String s) {
        try { return URLEncoder.encode(s == null ? "" : s, "UTF-8"); } catch (Exception e) { return ""; }
    }

    public static String dec(String s) {
        try { return URLDecoder.decode(s, "UTF-8"); } catch (Exception e) { return ""; }
    }

    /** 여러 행(행마다 여러 칸)을 한 문자열로. */
    public static String encodeRows(List<String[]> rows) {
        StringBuilder sb = new StringBuilder();
        for (int r = 0; r < rows.size(); r++) {
            if (r > 0) sb.append(';');
            String[] row = rows.get(r);
            for (int i = 0; i < row.length; i++) {
                if (i > 0) sb.append(',');
                sb.append(enc(row[i]));
            }
        }
        return sb.toString();
    }

    public static List<String[]> decodeRows(String s) {
        List<String[]> out = new ArrayList<>();
        if (s == null || s.isEmpty()) return out;
        for (String r : s.split(";", -1)) {
            String[] cells = r.split(",", -1);
            for (int i = 0; i < cells.length; i++) cells[i] = dec(cells[i]);
            out.add(cells);
        }
        return out;
    }
}
