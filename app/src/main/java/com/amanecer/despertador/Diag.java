package com.amanecer.despertador;

import android.content.Context;
import android.content.SharedPreferences;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Registro breve de eventos (últimas 40 líneas) para diagnosticar alarmas que no suenan. */
public final class Diag {
    private Diag() {
    }

    public static synchronized void log(Context c, String msg) {
        try {
            SharedPreferences sp = c.getSharedPreferences("diag", Context.MODE_PRIVATE);
            String line = new SimpleDateFormat("dd/MM HH:mm:ss", Locale.getDefault()).format(new Date()) + "  " + msg;
            String old = sp.getString("log", "");
            String all = line + "\n" + old;
            String[] lines = all.split("\n");
            if (lines.length > 40) {
                StringBuilder sb = new StringBuilder();
                for (int i = 0; i < 40; i++) sb.append(lines[i]).append('\n');
                all = sb.toString();
            }
            sp.edit().putString("log", all).commit();
        } catch (Exception ignored) {
        }
    }

    public static String read(Context c) {
        String s = c.getSharedPreferences("diag", Context.MODE_PRIVATE).getString("log", "");
        return s.isEmpty() ? "(sin eventos todavía)" : s;
    }

    public static boolean isXiaomi() {
        String m = (android.os.Build.MANUFACTURER + " " + android.os.Build.BRAND).toLowerCase(Locale.ROOT);
        return m.contains("xiaomi") || m.contains("redmi") || m.contains("poco");
    }
}
