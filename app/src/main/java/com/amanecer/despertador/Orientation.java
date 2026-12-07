package com.amanecer.despertador;

import android.app.Activity;
import android.content.Context;
import android.content.pm.ActivityInfo;

/** Orientación elegida por el usuario para toda la app. Por defecto: horizontal en tablet, vertical en móvil. */
public final class Orientation {
    private Orientation() {
    }

    public static final String AUTO = "auto", PORTRAIT = "portrait", LANDSCAPE = "landscape";
    public static final String[] IDS = {PORTRAIT, LANDSCAPE, AUTO};
    public static final String[] NAMES = {"Vertical", "Horizontal", "Automática (según el sensor)"};

    public static boolean isTablet(Context c) {
        return c.getResources().getConfiguration().smallestScreenWidthDp >= 600;
    }

    public static String get(Context c) {
        String def = isTablet(c) ? LANDSCAPE : PORTRAIT;
        return c.getSharedPreferences("ui", Context.MODE_PRIVATE).getString("orientation", def);
    }

    public static void set(Context c, String id) {
        c.getSharedPreferences("ui", Context.MODE_PRIVATE).edit().putString("orientation", id).apply();
    }

    public static String name(Context c) {
        String id = get(c);
        for (int i = 0; i < IDS.length; i++) if (IDS[i].equals(id)) return NAMES[i];
        return NAMES[0];
    }

    public static void apply(Activity a) {
        String id = get(a);
        int o;
        if (PORTRAIT.equals(id)) o = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT;
        else if (LANDSCAPE.equals(id)) o = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE;
        else o = ActivityInfo.SCREEN_ORIENTATION_FULL_USER;
        if (a.getRequestedOrientation() != o) a.setRequestedOrientation(o);
    }
}
