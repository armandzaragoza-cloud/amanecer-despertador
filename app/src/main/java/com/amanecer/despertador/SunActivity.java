package com.amanecer.despertador;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Pantalla a pantalla completa que simula la luz natural:
 * - Amanecer: el cielo y el brillo real de la pantalla suben hasta la hora de la alarma.
 * - Atardecer: luz cálida que baja hasta la oscuridad mientras el sonido se desvanece.
 * - Prueba: un amanecer acelerado de 30 segundos.
 */
public class SunActivity extends Activity {
    static final String EXTRA_MODE = "mode";
    static final String EXTRA_START = "start";
    static final String EXTRA_ALARM_AT = "alarmAt";
    static final String EXTRA_LABEL = "label";
    static final String EXTRA_DURATION = "duration";
    static final String EXTRA_SOUND = "sound";
    static final String EXTRA_VOLUME = "volume";
    static final String ACTION_CLOSE = "com.amanecer.despertador.CLOSE_SUN";

    static final int MODE_SUNRISE = 0;
    static final int MODE_SUNSET = 1;
    static final int MODE_PREVIEW = 2;

    private int mode;
    private long start, end;
    private SkyView sky;
    private TextView clock, subtitle;
    private LinearLayout controls;
    private NatureSound localSound;
    private int volume;
    private boolean finishedSunset;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final SimpleDateFormat hhmm = new SimpleDateFormat("HH:mm", Locale.getDefault());

    private final BroadcastReceiver closer = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (mode == MODE_SUNRISE) finish();
        }
    };

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Orientation.apply(this);
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true);
            setTurnScreenOn(true);
        }
        Window w = getWindow();
        w.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
                | WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
                | WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON);
        if (Build.VERSION.SDK_INT >= 28) {
            w.getAttributes().layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        }

        float d = getResources().getDisplayMetrics().density;
        FrameLayout root = new FrameLayout(this);
        sky = new SkyView(this);
        root.addView(sky, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        column = col;

        clock = new TextView(this);
        clock.setTextSize(72);
        clock.setTextColor(Color.WHITE);
        clock.setGravity(Gravity.CENTER);
        clock.setTypeface(android.graphics.Typeface.create("sans-serif-light", android.graphics.Typeface.NORMAL));
        clock.setShadowLayer(12, 0, 0, 0x66000000);
        col.addView(clock);

        subtitle = new TextView(this);
        subtitle.setTextSize(18);
        subtitle.setTextColor(0xDDFFFFFF);
        subtitle.setGravity(Gravity.CENTER);
        subtitle.setShadowLayer(8, 0, 0, 0x66000000);
        col.addView(subtitle);

        View spacer = new View(this);
        col.addView(spacer, new LinearLayout.LayoutParams(1, 0, 1f));

        controls = new LinearLayout(this);
        controls.setOrientation(LinearLayout.HORIZONTAL);
        controls.setGravity(Gravity.CENTER);
        col.addView(controls, new LinearLayout.LayoutParams(-1, -2));
        applyLayout();
        root.addView(col, new FrameLayout.LayoutParams(-1, -1));
        setContentView(root);
        hideSystemBars();

        setupFromIntent(getIntent());
        android.app.KeyguardManager km = getSystemService(android.app.KeyguardManager.class);
        Diag.log(this, "Pantalla de luz abierta (modo " + mode + (km != null && km.isKeyguardLocked() ? ", móvil bloqueado)" : ")"));

        IntentFilter f = new IntentFilter(ACTION_CLOSE);
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(closer, f, Context.RECEIVER_NOT_EXPORTED);
        else registerReceiver(closer, f);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        if (localSound != null) {
            localSound.stop();
            localSound = null;
        }
        setupFromIntent(intent);
    }

    private void setupFromIntent(Intent i) {
        mode = i.getIntExtra(EXTRA_MODE, MODE_SUNRISE);
        long now = System.currentTimeMillis();
        controls.removeAllViews();
        finishedSunset = false;
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        if (mode == MODE_SUNRISE) {
            start = i.getLongExtra(EXTRA_START, now);
            end = i.getLongExtra(EXTRA_ALARM_AT, now);
            String label = i.getStringExtra(EXTRA_LABEL);
            subtitle.setText(label != null && !label.isEmpty() ? label : "Buenos días");
            controls.addView(pill("Posponer " + AlarmScheduler.SNOOZE_MINUTES + " min", false, v -> {
                startService(new Intent(this, AlarmService.class).setAction(AlarmService.ACTION_SNOOZE));
                finish();
            }));
            controls.addView(pill("Detener", true, v -> {
                startService(new Intent(this, AlarmService.class).setAction(AlarmService.ACTION_DISMISS));
                finish();
            }));
        } else if (mode == MODE_SUNSET) {
            start = now;
            end = now + i.getLongExtra(EXTRA_DURATION, 30 * 60_000L);
            volume = i.getIntExtra(EXTRA_VOLUME, 50);
            subtitle.setText("Atardecer · " + NatureSound.nameOf(i.getStringExtra(EXTRA_SOUND)));
            localSound = new NatureSound(this, i.getStringExtra(EXTRA_SOUND), false);
            localSound.setGain(volume / 100f);
            localSound.start();
            controls.addView(pill("Terminar", true, v -> finish()));
        } else {
            start = now;
            end = now + 30_000L;
            volume = i.getIntExtra(EXTRA_VOLUME, 70);
            subtitle.setText("Prueba de amanecer (30 s)");
            localSound = new NatureSound(this, i.getStringExtra(EXTRA_SOUND), false);
            localSound.setGain(0f);
            localSound.start();
            controls.addView(pill("Cerrar", true, v -> finish()));
        }
        handler.removeCallbacks(frame);
        handler.post(frame);
    }

    private LinearLayout column;

    @Override
    public void onConfigurationChanged(android.content.res.Configuration c) {
        super.onConfigurationChanged(c);
        applyLayout();
    }

    /** Ajusta márgenes, tamaño del reloj y ancho de los botones a vertical u horizontal. */
    private void applyLayout() {
        float d = getResources().getDisplayMetrics().density;
        android.content.res.Configuration c = getResources().getConfiguration();
        boolean land = c.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE;
        boolean shortScreen = c.screenHeightDp < 500;
        column.setPadding((int) (24 * d), (int) ((land ? (shortScreen ? 16 : 40) : 72) * d),
                (int) (24 * d), (int) ((land ? (shortScreen ? 16 : 32) : 48) * d));
        clock.setTextSize(shortScreen ? 56 : (c.smallestScreenWidthDp >= 600 ? 96 : 72));
        int maxW = (int) (Math.min(c.screenWidthDp - 48, 520) * d);
        LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) controls.getLayoutParams();
        lp.width = maxW;
        lp.gravity = Gravity.CENTER_HORIZONTAL;
        controls.setLayoutParams(lp);
        sky.invalidate();
    }

    private Button pill(String text, boolean primary, View.OnClickListener l) {
        float d = getResources().getDisplayMetrics().density;
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextSize(18);
        b.setTextColor(primary ? 0xFF2A1A10 : Color.WHITE);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(40 * d);
        bg.setColor(primary ? 0xF2FFF1D6 : 0x40FFFFFF);
        bg.setStroke((int) (1 * d), 0x80FFFFFF);
        b.setBackground(bg);
        b.setPadding((int) (28 * d), (int) (14 * d), (int) (28 * d), (int) (14 * d));
        b.setOnClickListener(l);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, (int) (64 * d), 1f);
        lp.setMargins((int) (8 * d), 0, (int) (8 * d), 0);
        b.setLayoutParams(lp);
        return b;
    }

    private final Runnable frame = new Runnable() {
        @Override
        public void run() {
            long now = System.currentTimeMillis();
            float t = end > start ? (now - start) / (float) (end - start) : 1f;
            t = Math.max(0f, Math.min(1f, t));
            float p;
            if (mode == MODE_SUNSET) {
                p = 1f - t;
                if (localSound != null) localSound.setGain(volume / 100f * (float) Math.pow(1f - t, 1.3));
                if (t >= 1f && !finishedSunset) onSunsetDone();
            } else if (mode == MODE_PREVIEW) {
                p = t;
                if (localSound != null) localSound.setGain(volume / 100f * (t < 0.5f ? 0f : (t - 0.5f) * 2f));
            } else {
                // Si no hubo amanecer (posponer), la luz sube en pocos segundos
                p = end > start ? t : Math.min(1f, (now - start) / 4000f);
            }
            sky.setProgress(p);
            setBrightness(p);
            clock.setText(hhmm.format(new Date(now)));
            int txt = p > 0.75f ? 0xFF3A2414 : Color.WHITE;
            clock.setTextColor(txt);
            subtitle.setTextColor((txt & 0xFFFFFF) | 0xDD000000);
            clock.setAlpha(mode == MODE_SUNSET ? 0.25f + 0.75f * p : 0.35f + 0.65f * Math.min(1f, p * 2f));
            handler.postDelayed(this, finishedSunset ? 1000 : 60);
        }
    };

    private void setBrightness(float p) {
        WindowManager.LayoutParams lp = getWindow().getAttributes();
        float bri = 0.005f + 0.995f * (float) Math.pow(p, 1.8);
        if (Math.abs(lp.screenBrightness - bri) > 0.002f) {
            lp.screenBrightness = bri;
            getWindow().setAttributes(lp);
        }
    }

    private void onSunsetDone() {
        finishedSunset = true;
        if (localSound != null) {
            localSound.stop();
            localSound = null;
        }
        subtitle.setText("Buenas noches");
        controls.setAlpha(0.3f);
        // Dejar que la pantalla se apague sola, sin volver a una pantalla brillante
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }

    private void hideSystemBars() {
        if (Build.VERSION.SDK_INT >= 30) {
            WindowInsetsController c = getWindow().getInsetsController();
            if (c != null) {
                c.hide(WindowInsets.Type.statusBars() | WindowInsets.Type.navigationBars());
                c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            }
        } else {
            getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        }
    }

    @Override
    public void onBackPressed() {
        // En modo alarma se exige pulsar Posponer o Detener
        if (mode != MODE_SUNRISE) super.onBackPressed();
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        if (localSound != null) localSound.stop();
        try {
            unregisterReceiver(closer);
        } catch (Exception ignored) {
        }
        super.onDestroy();
    }
}
