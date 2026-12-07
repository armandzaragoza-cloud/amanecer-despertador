package com.amanecer.despertador;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;

/**
 * Servicio en primer plano que reproduce el sonido de naturaleza durante el amanecer
 * y lanza la pantalla de amanecer (SunActivity).
 */
public class AlarmService extends Service {
    static final String ACTION_START = "start";
    static final String ACTION_SNOOZE = "snooze";
    static final String ACTION_DISMISS = "dismiss";
    static final String CHANNEL = "alarma_amanecer";
    static final int NOTIF_ID = 42;
    static final long AUTO_STOP_AFTER_MS = 45 * 60_000L;

    /** Estado consultable por la actividad. */
    static volatile boolean active;

    private NatureSound sound;
    private PowerManager.WakeLock wakeLock;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private long startAt, alarmAt;
    private int volume;
    private String soundId, label;
    private boolean vibrate;
    private long lastVibe;

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent != null ? intent.getAction() : null;
        Diag.log(this, "Servicio: " + action);
        if (ACTION_SNOOZE.equals(action)) {
            AlarmScheduler.snooze(this, soundId != null ? soundId : NatureSound.BIRDS, volume > 0 ? volume : 40, label, vibrate);
            stopAll();
            return START_NOT_STICKY;
        }
        if (ACTION_DISMISS.equals(action) || intent == null) {
            stopAll();
            return START_NOT_STICKY;
        }

        // ACTION_START
        if (sound != null) sound.stop();
        handler.removeCallbacksAndMessages(null);
        startAt = System.currentTimeMillis();
        alarmAt = intent.getLongExtra(AlarmScheduler.EXTRA_ALARM_AT, startAt);
        if (alarmAt < startAt) alarmAt = startAt;
        soundId = intent.getStringExtra(AlarmScheduler.EXTRA_SOUND);
        if (soundId == null) soundId = NatureSound.BIRDS;
        volume = intent.getIntExtra(AlarmScheduler.EXTRA_VOLUME, 40);
        vibrate = intent.getBooleanExtra(AlarmScheduler.EXTRA_VIBRATE, false);
        lastVibe = 0;
        label = intent.getStringExtra(AlarmScheduler.EXTRA_LABEL);
        if (label == null) label = "";

        Notification n = buildNotification();
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
        } else {
            startForeground(NOTIF_ID, n);
        }
        active = true;

        PowerManager pm = getSystemService(PowerManager.class);
        if (wakeLock == null) {
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "amanecer:alarm");
            wakeLock.setReferenceCounted(false);
        }
        wakeLock.acquire(AUTO_STOP_AFTER_MS + (alarmAt - startAt) + 60_000L);

        sound = new NatureSound(this, soundId, true);
        sound.setGain(0f);
        sound.start();

        // Intento de abrir la pantalla directamente (si el sistema lo permite)
        try {
            startActivity(sunIntent(this).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (Exception e) {
            Diag.log(this, "No se pudo abrir la pantalla directamente: " + e.getClass().getSimpleName());
        }
        if (Build.VERSION.SDK_INT >= 34 && !getSystemService(NotificationManager.class).canUseFullScreenIntent()) {
            Diag.log(this, "AVISO: sin permiso de pantalla completa");
        }
        handler.post(tick);
        return START_NOT_STICKY;
    }

    private Intent sunIntent(Context c) {
        return new Intent(c, SunActivity.class)
                .putExtra(SunActivity.EXTRA_MODE, SunActivity.MODE_SUNRISE)
                .putExtra(SunActivity.EXTRA_START, startAt)
                .putExtra(SunActivity.EXTRA_ALARM_AT, alarmAt)
                .putExtra(SunActivity.EXTRA_LABEL, label);
    }

    /**
     * Curva de volumen suave: silencio durante casi todo el amanecer; en el último tramo
     * entra casi inaudible y crece despacio; tras la hora de la alarma sigue subiendo
     * durante 3 minutos hasta el volumen elegido.
     */
    private float gainAt(long now) {
        long d = alarmAt - startAt;
        float g;
        if (d <= 0) {
            g = 0.45f + 0.55f * Math.min(1f, (now - startAt) / 180_000f);
        } else {
            long soundStart = alarmAt - Math.min(d / 2, 10 * 60_000L);
            if (now < soundStart) g = 0f;
            else if (now < alarmAt) g = 0.6f * (float) Math.sqrt((now - soundStart) / (double) (alarmAt - soundStart));
            else g = 0.6f + 0.4f * Math.min(1f, (now - alarmAt) / 180_000f);
        }
        return g * volume / 100f;
    }

    /** Vibración suave en pulsos cortos cada 8 s a partir de la hora de la alarma, cada vez algo más fuerte. */
    private void maybeVibrate(long now) {
        if (!vibrate || now < alarmAt || now - lastVibe < 8000) return;
        lastVibe = now;
        float k = Math.min(1f, (now - alarmAt) / 180_000f);
        int amp = (int) (40 + 160 * k);
        try {
            android.os.Vibrator v = getSystemService(android.os.Vibrator.class);
            if (v == null || !v.hasVibrator()) return;
            android.os.VibrationEffect e = android.os.VibrationEffect.createWaveform(
                    new long[]{0, 180, 220, 180}, new int[]{0, amp, 0, amp}, -1);
            v.vibrate(e, new android.media.AudioAttributes.Builder()
                    .setUsage(android.media.AudioAttributes.USAGE_ALARM).build());
        } catch (Exception ignored) {
        }
    }

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            long now = System.currentTimeMillis();
            if (sound != null) sound.setGain(gainAt(now));
            maybeVibrate(now);
            if (now > alarmAt + AUTO_STOP_AFTER_MS) {
                stopAll();
                return;
            }
            handler.postDelayed(this, 250);
        }
    };

    private Notification buildNotification() {
        NotificationManager nm = getSystemService(NotificationManager.class);
        NotificationChannel ch = new NotificationChannel(CHANNEL, "Alarma amanecer", NotificationManager.IMPORTANCE_HIGH);
        ch.setSound(null, null);
        ch.setDescription("Despertador con amanecer progresivo");
        ch.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
        nm.createNotificationChannel(ch);

        int fl = PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE;
        PendingIntent full = PendingIntent.getActivity(this, 10, sunIntent(this), fl);
        PendingIntent snooze = PendingIntent.getService(this, 11,
                new Intent(this, AlarmService.class).setAction(ACTION_SNOOZE), fl);
        PendingIntent dismiss = PendingIntent.getService(this, 12,
                new Intent(this, AlarmService.class).setAction(ACTION_DISMISS), fl);

        String when = new java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault()).format(new java.util.Date(alarmAt));
        String title = label != null && !label.isEmpty() ? label : "Amaneciendo…";
        return new Notification.Builder(this, CHANNEL)
                .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                .setContentTitle(title)
                .setContentText("Alarma de las " + when + " · " + NatureSound.nameOf(soundId))
                .setCategory(Notification.CATEGORY_ALARM)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setOngoing(true)
                .setFullScreenIntent(full, true)
                .setContentIntent(full)
                .addAction(new Notification.Action.Builder(null, "Posponer " + AlarmScheduler.SNOOZE_MINUTES + " min", snooze).build())
                .addAction(new Notification.Action.Builder(null, "Detener", dismiss).build())
                .build();
    }

    private void stopAll() {
        active = false;
        handler.removeCallbacksAndMessages(null);
        if (sound != null) {
            sound.stop();
            sound = null;
        }
        if (wakeLock != null && wakeLock.isHeld()) wakeLock.release();
        sendBroadcast(new Intent(SunActivity.ACTION_CLOSE).setPackage(getPackageName()));
        stopForeground(STOP_FOREGROUND_REMOVE);
        stopSelf();
    }

    @Override
    public void onDestroy() {
        active = false;
        handler.removeCallbacksAndMessages(null);
        if (sound != null) sound.stop();
        if (wakeLock != null && wakeLock.isHeld()) wakeLock.release();
        super.onDestroy();
    }
}
