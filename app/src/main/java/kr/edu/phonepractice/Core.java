package kr.edu.phonepractice;

import android.content.Context;
import android.content.Intent;
import android.os.Build;

/** 앱 전체에서 하나만 쓰는 교환기/전화기 객체. */
public final class Core {
    public static PbxServer server;
    public static ApkServer apkServer;
    public static PhoneClient client;
    public static boolean teacher;

    private Core() { }

    public static void startService(Context ctx) {
        Intent i = new Intent(ctx, PhoneService.class);
        if (Build.VERSION.SDK_INT >= 26) ctx.startForegroundService(i); else ctx.startService(i);
    }

    public static void shutdown(Context ctx) {
        if (client != null) { client.close(); client = null; }
        if (server != null) { server.stop(); server = null; }
        if (apkServer != null) { apkServer.stop(); apkServer = null; }
        teacher = false;
        ctx.stopService(new Intent(ctx, PhoneService.class));
    }

    /** 사용자가 고른 전화기 모양: smart | desk */
    public static String shape(Context ctx) {
        return ctx.getSharedPreferences("p", Context.MODE_PRIVATE).getString("shape", "smart");
    }

    public static void setShape(Context ctx, String s) {
        ctx.getSharedPreferences("p", Context.MODE_PRIVATE).edit().putString("shape", s).apply();
    }

    public static Class<?> phoneActivity(Context ctx) {
        return "desk".equals(shape(ctx)) ? DeskActivity.class : SmartActivity.class;
    }
}
