package com.amanecer.despertador;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import java.util.List;

/** Programa las alarmas en AlarmManager. El disparo ocurre al INICIO del amanecer. */
public final class AlarmScheduler {
    private AlarmScheduler() {
    }

    static final String ACTION_FIRE = "com.amanecer.despertador.FIRE";
    static final String EXTRA_ID = "id";
    static final String EXTRA_ALARM_AT = "alarmAt";
    static final String EXTRA_SOUND = "sound";
    static final String EXTRA_VOLUME = "volume";
    static final String EXTRA_LABEL = "label";
    static final String EXTRA_VIBRATE = "vibrate";
    static final int SNOOZE_REQUEST = 900000;
    static final int SNOOZE_MINUTES = 9;

    private static PendingIntent firePi(Context c, int requestCode, Intent extras) {
        Intent i = new Intent(c, AlarmReceiver.class).setAction(ACTION_FIRE);
        if (extras != null) i.putExtras(extras);
        return PendingIntent.getBroadcast(c, requestCode, i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private static PendingIntent showPi(Context c) {
        return PendingIntent.getActivity(c, 1, new Intent(c, MainActivity.class),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    public static boolean canExact(Context c) {
        AlarmManager am = c.getSystemService(AlarmManager.class);
        return Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms();
    }

    private static void setAt(Context c, long triggerAt, PendingIntent op) {
        AlarmManager am = c.getSystemService(AlarmManager.class);
        Diag.log(c, "Programada: empieza " + new java.text.SimpleDateFormat("EEE HH:mm:ss", java.util.Locale.getDefault())
                .format(new java.util.Date(triggerAt)) + (canExact(c) ? "" : " (NO exacta)"));
        if (canExact(c)) {
            am.setAlarmClock(new AlarmManager.AlarmClockInfo(triggerAt, showPi(c)), op);
        } else {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, op);
        }
    }

    public static void schedule(Context c, Alarm a) {
        cancel(c, a.id);
        if (!a.enabled) return;
        long now = System.currentTimeMillis();
        long alarmAt = a.nextAlarmTime(now);
        long trigger = alarmAt - a.sunriseMin * 60_000L;
        if (trigger < now + 1500) trigger = now + 1500; // amanecer más corto si no da tiempo
        Intent x = new Intent();
        x.putExtra(EXTRA_ID, a.id);
        x.putExtra(EXTRA_ALARM_AT, alarmAt);
        x.putExtra(EXTRA_SOUND, a.sound);
        x.putExtra(EXTRA_VOLUME, a.volume);
        x.putExtra(EXTRA_LABEL, a.label);
        x.putExtra(EXTRA_VIBRATE, a.vibrate);
        setAt(c, trigger, firePi(c, a.id, x));
    }

    /** Programa la siguiente repetición tras haber sonado (o desactiva si es de una vez). */
    public static void afterFired(Context c, int id, long firedAlarmAt) {
        Alarm a = Alarm.get(c, id);
        if (a == null) return;
        if (a.days == 0) {
            a.enabled = false;
            Alarm.put(c, a);
            return;
        }
        long alarmAt = a.nextAlarmTime(firedAlarmAt + 1000);
        long trigger = Math.max(alarmAt - a.sunriseMin * 60_000L, System.currentTimeMillis() + 1500);
        Intent x = new Intent();
        x.putExtra(EXTRA_ID, a.id);
        x.putExtra(EXTRA_ALARM_AT, alarmAt);
        x.putExtra(EXTRA_SOUND, a.sound);
        x.putExtra(EXTRA_VOLUME, a.volume);
        x.putExtra(EXTRA_LABEL, a.label);
        x.putExtra(EXTRA_VIBRATE, a.vibrate);
        setAt(c, trigger, firePi(c, a.id, x));
    }

    public static void snooze(Context c, String sound, int volume, String label, boolean vibrate) {
        long at = System.currentTimeMillis() + SNOOZE_MINUTES * 60_000L;
        Intent x = new Intent();
        x.putExtra(EXTRA_ID, -1);
        x.putExtra(EXTRA_ALARM_AT, at);
        x.putExtra(EXTRA_SOUND, sound);
        x.putExtra(EXTRA_VOLUME, volume);
        x.putExtra(EXTRA_LABEL, label);
        x.putExtra(EXTRA_VIBRATE, vibrate);
        setAt(c, at, firePi(c, SNOOZE_REQUEST, x));
    }

    /** Alarma de prueba: el amanecer empieza en 1 minuto y la alarma suena al minuto siguiente. */
    public static void test(Context c) {
        long now = System.currentTimeMillis();
        Intent x = new Intent();
        x.putExtra(EXTRA_ID, -2);
        x.putExtra(EXTRA_ALARM_AT, now + 120_000L);
        x.putExtra(EXTRA_SOUND, NatureSound.BIRDS);
        x.putExtra(EXTRA_VOLUME, 40);
        x.putExtra(EXTRA_LABEL, "Prueba con el móvil bloqueado");
        setAt(c, now + 60_000L, firePi(c, SNOOZE_REQUEST + 1, x));
    }

    public static void cancel(Context c, int id) {
        AlarmManager am = c.getSystemService(AlarmManager.class);
        am.cancel(firePi(c, id, null));
    }

    public static void rescheduleAll(Context c) {
        List<Alarm> list = Alarm.loadAll(c);
        for (Alarm a : list) schedule(c, a);
    }

    /** Texto con la próxima alarma activa, o null. */
    public static String nextSummary(Context c) {
        long now = System.currentTimeMillis();
        long best = Long.MAX_VALUE;
        for (Alarm a : Alarm.loadAll(c)) {
            if (!a.enabled) continue;
            best = Math.min(best, a.nextAlarmTime(now));
        }
        if (best == Long.MAX_VALUE) return null;
        long mins = (best - now) / 60_000L + 1;
        long h = mins / 60, m = mins % 60;
        if (h == 0) return "Suena dentro de " + m + " min";
        return "Suena dentro de " + h + " h " + m + " min";
    }
}
