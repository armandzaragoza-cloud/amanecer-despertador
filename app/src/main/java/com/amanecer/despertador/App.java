package com.amanecer.despertador;

import android.app.Application;

import java.io.PrintWriter;
import java.io.StringWriter;

/** Guarda el último error para mostrarlo al volver a abrir la app. */
public class App extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        final Thread.UncaughtExceptionHandler prev = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((t, e) -> {
            try {
                StringWriter sw = new StringWriter();
                e.printStackTrace(new PrintWriter(sw));
                String trace = sw.toString();
                if (trace.length() > 6000) trace = trace.substring(0, 6000);
                getSharedPreferences("crash", MODE_PRIVATE).edit()
                        .putString("trace", "Hilo: " + t.getName() + "\nAndroid " + android.os.Build.VERSION.RELEASE
                                + " · " + android.os.Build.MANUFACTURER + " " + android.os.Build.MODEL + "\n\n" + trace)
                        .commit();
            } catch (Throwable ignored) {
            }
            if (prev != null) prev.uncaughtException(t, e);
        });
    }
}
