package com.amanecer.despertador;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.NotificationManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.TimePicker;
import android.widget.Toast;

import java.util.List;

public class MainActivity extends Activity {
    static final int BG = 0xFF14101C, CARD = 0xFF231A30, ACCENT = 0xFFFF9F43, TEXT = 0xFFF5EBDD, MUTED = 0xFFB4A6C0;
    static final int[] SUNRISE_OPTIONS = {0, 5, 10, 15, 20, 30, 45};
    static final int[] SUNSET_OPTIONS = {10, 15, 20, 30, 45, 60};
    static final String CREDITS =
            "Grabaciones de freesound.org y soundbible.com, editadas por Porrumentzio para el proyecto Blanket "
            + "(github.com/rafaelmardojai/blanket). Volumen ajustado para esta app.\n\n"
            + "• Pájaros — kvgarlic (CC0)\n"
            + "• Lluvia — alex36917 (CC BY)\n"
            + "• Olas — Luftrum (CC BY)\n"
            + "• Arroyo — gluckose (CC0)\n"
            + "• Brisa — felix.blume (CC0)\n"
            + "• Noche de verano — Lisa Redfern (dominio público)\n"
            + "• Chimenea — ezwa (dominio público)";

    private float d;
    private LinearLayout list;
    private TextView nextText;
    private LinearLayout warnings;
    private NatureSound previewSound;
    private LinearLayout content;
    private Button orientButton;

    @Override
    public void onConfigurationChanged(android.content.res.Configuration c) {
        super.onConfigurationChanged(c);
        applyWidth();
    }

    /** En pantallas anchas, columna centrada de 600 dp como máximo. */
    private void applyWidth() {
        int screen = getResources().getConfiguration().screenWidthDp;
        android.widget.FrameLayout.LayoutParams lp = new android.widget.FrameLayout.LayoutParams(
                screen > 640 ? dp(600) : -1, -2, Gravity.CENTER_HORIZONTAL);
        content.setLayoutParams(lp);
    }
    static final int PICK_AUDIO = 7;
    /** Audio propio elegido en el editor abierto (uri), y su spinner. */
    private String pickedUri;
    private Spinner pickSpinner;
    private ArrayAdapter<String> pickAdapter;
    private int lastSoundPos;
    private final Handler handler = new Handler(Looper.getMainLooper());

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Orientation.apply(this);
        d = getResources().getDisplayMetrics().density;

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(BG);
        scroll.setFillViewport(true);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), dp(28), dp(20), dp(32));
        android.widget.FrameLayout holder = new android.widget.FrameLayout(this);
        holder.addView(root);
        scroll.addView(holder);
        content = root;
        applyWidth();

        TextView title = new TextView(this);
        title.setText("Amanecer");
        title.setTextSize(34);
        title.setTextColor(TEXT);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        root.addView(title);

        nextText = new TextView(this);
        nextText.setTextSize(15);
        nextText.setTextColor(MUTED);
        nextText.setPadding(0, dp(2), 0, dp(16));
        root.addView(nextText);

        warnings = new LinearLayout(this);
        warnings.setOrientation(LinearLayout.VERTICAL);
        root.addView(warnings);

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.addView(bigButton("＋  Nueva alarma", true, v -> editAlarm(null)), weight());
        actions.addView(bigButton("🌇  Atardecer", false, v -> sunsetDialog()), weight());
        root.addView(actions);

        Button test = flatButton("☀  Probar amanecer (30 s)");
        test.setOnClickListener(v -> startActivity(new Intent(this, SunActivity.class)
                .putExtra(SunActivity.EXTRA_MODE, SunActivity.MODE_PREVIEW)
                .putExtra(SunActivity.EXTRA_SOUND, NatureSound.BIRDS)
                .putExtra(SunActivity.EXTRA_VOLUME, 40)));
        root.addView(test);

        Button lockTest = flatButton("🔒  Probar con el móvil bloqueado");
        lockTest.setOnClickListener(v -> new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("Prueba con el móvil bloqueado")
                .setMessage("Dentro de 1 minuto empezará un amanecer y al minuto siguiente sonará la alarma (pájaros, volumen bajo).\n\n"
                        + "Pulsa «Empezar», bloquea el móvil y espera. Si no ocurre nada, abre «Diagnóstico» y pásame lo que ponga.")
                .setPositiveButton("Empezar", (dd, w) -> {
                    AlarmScheduler.test(this);
                    Toast.makeText(this, "Bloquea el móvil ahora", Toast.LENGTH_LONG).show();
                })
                .setNegativeButton("Cancelar", null)
                .show());
        root.addView(lockTest);

        TextView h = new TextView(this);
        h.setText("Alarmas");
        h.setTextSize(13);
        h.setAllCaps(true);
        h.setLetterSpacing(0.1f);
        h.setTextColor(MUTED);
        h.setPadding(dp(4), dp(20), 0, dp(8));
        root.addView(h);

        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        root.addView(list);

        TextView tip = new TextView(this);
        tip.setText("La luz empieza a subir antes de la hora de la alarma según los minutos de amanecer que elijas; "
                + "el sonido entra suavemente en el último tramo. Deja el móvil cargando, boca arriba y orientado hacia ti.");
        tip.setTextSize(13);
        tip.setTextColor(MUTED);
        tip.setPadding(dp(4), dp(20), dp(4), 0);
        root.addView(tip);

        Button orient = flatButton("");
        orient.setTextSize(13);
        orient.setTextColor(MUTED);
        orientButton = orient;
        orient.setText("Orientación de la pantalla: " + Orientation.name(this));
        orient.setOnClickListener(v -> {
            int sel = java.util.Arrays.asList(Orientation.IDS).indexOf(Orientation.get(this));
            new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                    .setTitle("Orientación de la pantalla")
                    .setSingleChoiceItems(Orientation.NAMES, sel, (dd, which) -> {
                        Orientation.set(this, Orientation.IDS[which]);
                        orient.setText("Orientación de la pantalla: " + Orientation.name(this));
                        Orientation.apply(this);
                        dd.dismiss();
                    })
                    .setNegativeButton("Cancelar", null)
                    .show();
        });
        root.addView(orient);

        Button diag = flatButton("Diagnóstico");
        diag.setTextSize(13);
        diag.setTextColor(MUTED);
        diag.setOnClickListener(v -> showDiag());
        root.addView(diag);

        Button credits = flatButton("Créditos de los sonidos");
        credits.setTextSize(13);
        credits.setTextColor(MUTED);
        credits.setOnClickListener(v -> new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("Créditos de los sonidos")
                .setMessage(CREDITS)
                .setPositiveButton("Cerrar", null)
                .show());
        root.addView(credits);

        setContentView(scroll);
        requestNotificationPermission();
        showLastCrash();
    }

    private void showLastCrash() {
        android.content.SharedPreferences sp = getSharedPreferences("crash", MODE_PRIVATE);
        String trace = sp.getString("trace", null);
        if (trace == null) return;
        sp.edit().remove("trace").apply();
        TextView tv = new TextView(this);
        tv.setText(trace);
        tv.setTextSize(11);
        tv.setTextIsSelectable(true);
        tv.setPadding(dp(20), dp(8), dp(20), dp(8));
        ScrollView sv = new ScrollView(this);
        sv.addView(tv);
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("La app se cerró por un error")
                .setView(sv)
                .setPositiveButton("Copiar", (dd, w) -> {
                    android.content.ClipboardManager cm = getSystemService(android.content.ClipboardManager.class);
                    cm.setPrimaryClip(android.content.ClipData.newPlainText("error", trace));
                    Toast.makeText(this, "Copiado. Pégalo en el chat.", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Cerrar", null)
                .show();
    }

    @Override
    protected void onResume() {
        super.onResume();
        Orientation.apply(this);
        refresh();
    }

    @Override
    protected void onPause() {
        stopPreview();
        super.onPause();
    }

    // ------------------------------------------------------------------

    private int dp(float v) {
        return (int) (v * d);
    }

    private LinearLayout.LayoutParams weight() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(56), 1f);
        lp.setMargins(dp(4), dp(4), dp(4), dp(4));
        return lp;
    }

    private GradientDrawable round(int color, float radius) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(radius);
        return g;
    }

    private Button bigButton(String text, boolean primary, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextSize(16);
        b.setTextColor(primary ? 0xFF2A1408 : TEXT);
        b.setBackground(round(primary ? ACCENT : CARD, dp(16)));
        b.setOnClickListener(l);
        return b;
    }

    private Button flatButton(String text) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextSize(15);
        b.setTextColor(ACCENT);
        b.setBackgroundColor(Color.TRANSPARENT);
        return b;
    }

    private void refresh() {
        String s = AlarmScheduler.nextSummary(this);
        nextText.setText(s != null ? s : "Sin alarmas activas");
        buildWarnings();
        list.removeAllViews();
        List<Alarm> alarms = Alarm.loadAll(this);
        if (alarms.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText("Aún no hay alarmas. Crea una y despiértate con la luz del amanecer.");
            empty.setTextColor(MUTED);
            empty.setTextSize(15);
            empty.setPadding(dp(4), dp(8), dp(4), dp(8));
            list.addView(empty);
        }
        for (Alarm a : alarms) list.addView(alarmRow(a));
    }

    private View alarmRow(Alarm a) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(18), dp(14), dp(12), dp(14));
        row.setBackground(round(CARD, dp(18)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(0, dp(5), 0, dp(5));
        row.setLayoutParams(lp);

        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        TextView time = new TextView(this);
        time.setText(a.timeText());
        time.setTextSize(40);
        time.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
        time.setTextColor(a.enabled ? TEXT : 0xFF6E6478);
        texts.addView(time);
        TextView info = new TextView(this);
        String sr = a.sunriseMin > 0 ? "☀ " + a.sunriseMin + " min" : "sin amanecer";
        String lab = a.label.isEmpty() ? "" : a.label + " · ";
        info.setText(lab + a.daysText() + " · " + sr + "\n♪ " + NatureSound.nameOf(a.sound));
        info.setTextSize(13);
        info.setTextColor(MUTED);
        texts.addView(info);
        row.addView(texts, new LinearLayout.LayoutParams(0, -2, 1f));

        Switch sw = new Switch(this);
        sw.setChecked(a.enabled);
        sw.setOnCheckedChangeListener((v, on) -> {
            a.enabled = on;
            Alarm.put(this, a);
            AlarmScheduler.schedule(this, a);
            if (on) toastNext(a);
            refresh();
        });
        row.addView(sw);

        row.setOnClickListener(v -> editAlarm(a));
        row.setOnLongClickListener(v -> {
            new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                    .setTitle("¿Eliminar la alarma de las " + a.timeText() + "?")
                    .setPositiveButton("Eliminar", (dd, w) -> {
                        AlarmScheduler.cancel(this, a.id);
                        Alarm.delete(this, a.id);
                        refresh();
                    })
                    .setNegativeButton("Cancelar", null)
                    .show();
            return true;
        });
        return row;
    }

    private void toastNext(Alarm a) {
        long at = a.nextAlarmTime(System.currentTimeMillis());
        long mins = (at - System.currentTimeMillis()) / 60_000L + 1;
        String msg = mins < 60 ? "Sonará dentro de " + mins + " min" : "Sonará dentro de " + (mins / 60) + " h " + (mins % 60) + " min";
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
    }

    // ------------------------------------------------------------------
    // Editor de alarma
    // ------------------------------------------------------------------

    private TextView label(String s) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(13);
        t.setTextColor(MUTED);
        t.setPadding(0, dp(14), 0, dp(4));
        return t;
    }

    private void editAlarm(Alarm existing) {
        final Alarm a = existing != null ? existing : new Alarm();
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(8), dp(20), dp(8));

        TimePicker tp = new TimePicker(this);
        tp.setIs24HourView(true);
        tp.setHour(a.hour);
        tp.setMinute(a.minute);
        box.addView(tp);

        box.addView(label("Días (ninguno = una sola vez)"));
        LinearLayout days = new LinearLayout(this);
        days.setOrientation(LinearLayout.HORIZONTAL);
        CheckBox[] dayBoxes = new CheckBox[7];
        for (int i = 0; i < 7; i++) {
            CheckBox cb = new CheckBox(this);
            cb.setText(Alarm.DAY_SHORT[i]);
            cb.setChecked((a.days & (1 << i)) != 0);
            cb.setPadding(0, 0, 0, 0);
            dayBoxes[i] = cb;
            days.addView(cb, new LinearLayout.LayoutParams(0, -2, 1f));
        }
        box.addView(days);

        box.addView(label("Duración del amanecer (luz antes de la alarma)"));
        Spinner sunrise = new Spinner(this);
        String[] srNames = new String[SUNRISE_OPTIONS.length];
        int srSel = 4;
        for (int i = 0; i < SUNRISE_OPTIONS.length; i++) {
            srNames[i] = SUNRISE_OPTIONS[i] == 0 ? "Sin amanecer" : SUNRISE_OPTIONS[i] + " minutos";
            if (SUNRISE_OPTIONS[i] == a.sunriseMin) srSel = i;
        }
        sunrise.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, srNames));
        sunrise.setSelection(srSel);
        box.addView(sunrise);

        box.addView(label("Sonido (grabaciones reales)"));
        LinearLayout soundRow = new LinearLayout(this);
        soundRow.setGravity(Gravity.CENTER_VERTICAL);
        Spinner sound = new Spinner(this);
        final int customPos = NatureSound.IDS.length;
        pickedUri = a.sound != null && a.sound.startsWith(NatureSound.URI_PREFIX) ? a.sound : null;
        java.util.ArrayList<String> items = new java.util.ArrayList<>(java.util.Arrays.asList(NatureSound.NAMES));
        items.add(pickedUri != null ? "Audio propio ✓" : "Elegir audio del móvil…");
        pickAdapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, items);
        sound.setAdapter(pickAdapter);
        pickSpinner = sound;
        lastSoundPos = pickedUri != null ? customPos : NatureSound.indexOf(a.sound);
        sound.setSelection(lastSoundPos);
        soundRow.addView(sound, new LinearLayout.LayoutParams(0, -2, 1f));
        Button listen = flatButton("▶ Escuchar");
        soundRow.addView(listen);
        box.addView(soundRow);

        box.addView(label("Volumen máximo"));
        SeekBar vol = new SeekBar(this);
        vol.setMax(100);
        vol.setProgress(a.volume);
        box.addView(vol);

        CheckBox vibe = new CheckBox(this);
        vibe.setText("Vibración suave al llegar la hora");
        vibe.setChecked(a.vibrate);
        vibe.setPadding(0, dp(10), 0, 0);
        box.addView(vibe);

        box.addView(label("Nombre (opcional)"));
        EditText name = new EditText(this);
        name.setText(a.label);
        name.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        name.setHint("Ej.: Trabajo");
        box.addView(name);

        listen.setOnClickListener(v -> {
            if (previewSound != null) {
                stopPreview();
                listen.setText("▶ Escuchar");
            } else {
                startPreview(soundIdAt(sound.getSelectedItemPosition()), vol.getProgress());
                listen.setText("■ Parar");
                handler.postDelayed(() -> {
                    stopPreview();
                    listen.setText("▶ Escuchar");
                }, 12_000);
            }
        });
        sound.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> p, View v, int pos, long id) {
                if (pos == customPos && pickedUri == null) {
                    pickAudio();
                    return;
                }
                lastSoundPos = pos;
                if (previewSound != null) startPreview(soundIdAt(pos), vol.getProgress());
            }

            @Override
            public void onNothingSelected(AdapterView<?> p) {
            }
        });
        vol.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar s, int p, boolean u) {
                if (previewSound != null) previewSound.setGain(p / 100f);
            }

            @Override
            public void onStartTrackingTouch(SeekBar s) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar s) {
            }
        });

        ScrollView sv = new ScrollView(this);
        sv.addView(box);

        AlertDialog.Builder bld = new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle(existing == null ? "Nueva alarma" : "Editar alarma")
                .setView(sv)
                .setPositiveButton("Guardar", (dlg, w) -> {
                    a.hour = tp.getHour();
                    a.minute = tp.getMinute();
                    int mask = 0;
                    for (int i = 0; i < 7; i++) if (dayBoxes[i].isChecked()) mask |= 1 << i;
                    a.days = mask;
                    a.sunriseMin = SUNRISE_OPTIONS[sunrise.getSelectedItemPosition()];
                    a.sound = soundIdAt(sound.getSelectedItemPosition());
                    a.vibrate = vibe.isChecked();
                    a.volume = Math.max(5, vol.getProgress());
                    a.label = name.getText().toString().trim();
                    a.enabled = true;
                    Alarm.put(this, a);
                    AlarmScheduler.schedule(this, a);
                    toastNext(a);
                    refresh();
                })
                .setNegativeButton("Cancelar", null);
        if (existing != null) {
            bld.setNeutralButton("Eliminar", (dlg, w) -> {
                AlarmScheduler.cancel(this, a.id);
                Alarm.delete(this, a.id);
                refresh();
            });
        }
        AlertDialog dlg = bld.create();
        dlg.setOnDismissListener(x -> stopPreview());
        dlg.show();
    }

    private String soundIdAt(int pos) {
        if (pos >= NatureSound.IDS.length) return pickedUri != null ? pickedUri : NatureSound.BIRDS;
        return NatureSound.IDS[pos];
    }

    private void pickAudio() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE)
                .setType("audio/*");
        try {
            startActivityForResult(i, PICK_AUDIO);
        } catch (Exception e) {
            Toast.makeText(this, "No se puede abrir el selector de archivos", Toast.LENGTH_SHORT).show();
            if (pickSpinner != null) pickSpinner.setSelection(lastSoundPos);
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != PICK_AUDIO || pickSpinner == null) return;
        int customPos = NatureSound.IDS.length;
        if (resultCode == RESULT_OK && data != null && data.getData() != null) {
            Uri uri = data.getData();
            try {
                getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
            } catch (Exception ignored) {
            }
            pickedUri = NatureSound.URI_PREFIX + uri;
            pickAdapter.remove(pickAdapter.getItem(customPos));
            pickAdapter.add("Audio propio ✓");
            lastSoundPos = customPos;
            pickSpinner.setSelection(customPos);
        } else {
            pickSpinner.setSelection(lastSoundPos);
        }
    }

    private void startPreview(String id, int volume) {
        stopPreview();
        previewSound = new NatureSound(this, id, false);
        previewSound.setGain(volume / 100f);
        previewSound.start();
    }

    private void stopPreview() {
        handler.removeCallbacksAndMessages(null);
        if (previewSound != null) {
            previewSound.stop();
            previewSound = null;
        }
    }

    // ------------------------------------------------------------------
    // Atardecer (para dormirse)
    // ------------------------------------------------------------------

    private void sunsetDialog() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(8), dp(20), dp(8));

        TextView intro = new TextView(this);
        intro.setText("La pantalla emitirá una luz cálida que irá bajando hasta la oscuridad mientras el sonido se apaga poco a poco.");
        intro.setTextColor(MUTED);
        box.addView(intro);

        box.addView(label("Duración"));
        Spinner dur = new Spinner(this);
        String[] names = new String[SUNSET_OPTIONS.length];
        for (int i = 0; i < names.length; i++) names[i] = SUNSET_OPTIONS[i] + " minutos";
        dur.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, names));
        dur.setSelection(3);
        box.addView(dur);

        box.addView(label("Sonido"));
        Spinner sound = new Spinner(this);
        sound.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, NatureSound.NAMES));
        sound.setSelection(NatureSound.indexOf(NatureSound.NIGHT));
        box.addView(sound);

        box.addView(label("Volumen inicial"));
        SeekBar vol = new SeekBar(this);
        vol.setMax(100);
        vol.setProgress(35);
        box.addView(vol);

        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("Atardecer")
                .setView(box)
                .setPositiveButton("Empezar", (dlg, w) -> startActivity(new Intent(this, SunActivity.class)
                        .putExtra(SunActivity.EXTRA_MODE, SunActivity.MODE_SUNSET)
                        .putExtra(SunActivity.EXTRA_DURATION, SUNSET_OPTIONS[dur.getSelectedItemPosition()] * 60_000L)
                        .putExtra(SunActivity.EXTRA_SOUND, NatureSound.IDS[sound.getSelectedItemPosition()])
                        .putExtra(SunActivity.EXTRA_VOLUME, vol.getProgress())))
                .setNegativeButton("Cancelar", null)
                .show();
    }

    // ------------------------------------------------------------------
    // Permisos
    // ------------------------------------------------------------------

    private void requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        refresh();
    }

    private void buildWarnings() {
        warnings.removeAllViews();
        if (Diag.isXiaomi()) addXiaomiCard();
        if (!ignoringBattery()) {
            addWarning("Quita la optimización de batería para que Android no detenga la alarma.", () ->
                    startActivity(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                            Uri.parse("package:" + getPackageName()))));
        }
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            addWarning("Activa las notificaciones para que la alarma pueda mostrarse.", () ->
                    startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                            .putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName())));
        }
        if (!AlarmScheduler.canExact(this)) {
            addWarning("Permite «Alarmas y recordatorios» para que suene a la hora exacta.", () ->
                    startActivity(new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                            Uri.parse("package:" + getPackageName()))));
        }
        if (Build.VERSION.SDK_INT >= 34) {
            NotificationManager nm = getSystemService(NotificationManager.class);
            if (!nm.canUseFullScreenIntent()) {
                addWarning("Permite las notificaciones a pantalla completa para ver el amanecer con el móvil bloqueado.", () ->
                        startActivity(new Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,
                                Uri.parse("package:" + getPackageName()))));
            }
        }
    }

    private void showDiag() {
        String info = "Móvil: " + Build.MANUFACTURER + " " + Build.MODEL + " · Android " + Build.VERSION.RELEASE
                + "\nApp: " + appVersion()
                + "\nNotificaciones: " + (Build.VERSION.SDK_INT < 33 || checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED ? "sí" : "NO")
                + "\nAlarmas exactas: " + (AlarmScheduler.canExact(this) ? "sí" : "NO")
                + "\nPantalla completa: " + (Build.VERSION.SDK_INT < 34 || getSystemService(NotificationManager.class).canUseFullScreenIntent() ? "sí" : "NO")
                + "\nSin restricción de batería: " + (ignoringBattery() ? "sí" : "NO")
                + "\n\n" + Diag.read(this);
        TextView tv = new TextView(this);
        tv.setText(info);
        tv.setTextSize(12);
        tv.setTextIsSelectable(true);
        tv.setPadding(dp(20), dp(8), dp(20), dp(8));
        ScrollView sv = new ScrollView(this);
        sv.addView(tv);
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("Diagnóstico")
                .setView(sv)
                .setPositiveButton("Copiar", (dd, w) -> {
                    android.content.ClipboardManager cm = getSystemService(android.content.ClipboardManager.class);
                    cm.setPrimaryClip(android.content.ClipData.newPlainText("diagnostico", info));
                    Toast.makeText(this, "Copiado. Pégalo en el chat.", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Cerrar", null)
                .show();
    }

    private String appVersion() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Exception e) {
            return "?";
        }
    }

    private boolean ignoringBattery() {
        android.os.PowerManager pm = getSystemService(android.os.PowerManager.class);
        return pm != null && pm.isIgnoringBatteryOptimizations(getPackageName());
    }

    private void openFirst(Intent... intents) {
        for (Intent i : intents) {
            try {
                startActivity(i);
                return;
            } catch (Exception ignored) {
            }
        }
        startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName())));
    }

    /** Tarjeta con los tres ajustes que MIUI/HyperOS bloquea por defecto. */
    private void addXiaomiCard() {
        android.content.SharedPreferences sp = getSharedPreferences("ui", MODE_PRIVATE);
        if (sp.getBoolean("xiaomiDone", false)) return;
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(round(0xFFFFC874, dp(14)));
        card.setPadding(dp(14), dp(12), dp(14), dp(6));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(0, 0, 0, dp(10));
        card.setLayoutParams(lp);

        TextView t = new TextView(this);
        t.setText("Xiaomi bloquea las alarmas de apps instaladas fuera de la Play Store. Activa estos tres ajustes:");
        t.setTextColor(0xFF2A1408);
        t.setTextSize(14);
        card.addView(t);

        String pkg = getPackageName();
        card.addView(xiaomiStep("1. Inicio automático → activar Amanecer", () -> openFirst(
                new Intent().setClassName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity"),
                new Intent("miui.intent.action.OP_AUTO_START").addCategory(Intent.CATEGORY_DEFAULT))));
        card.addView(xiaomiStep("2. Otros permisos → «Mostrar en pantalla de bloqueo» y «Mostrar ventanas emergentes en segundo plano»", () -> openFirst(
                new Intent("miui.intent.action.APP_PERM_EDITOR")
                        .setClassName("com.miui.securitycenter", "com.miui.permcenter.permissions.PermissionsEditorActivity")
                        .putExtra("extra_pkgname", pkg),
                new Intent("miui.intent.action.APP_PERM_EDITOR").putExtra("extra_pkgname", pkg))));
        card.addView(xiaomiStep("3. Ahorro de batería → «Sin restricciones»", () -> openFirst(
                new Intent().setClassName("com.miui.powerkeeper", "com.miui.powerkeeper.ui.HiddenAppsConfigActivity")
                        .putExtra("package_name", pkg).putExtra("package_label", "Amanecer"),
                new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + pkg)))));

        Button done = new Button(this);
        done.setText("Ya lo he hecho, ocultar");
        done.setAllCaps(false);
        done.setTextSize(13);
        done.setTextColor(0xFF6A3A10);
        done.setBackgroundColor(Color.TRANSPARENT);
        done.setOnClickListener(v -> {
            sp.edit().putBoolean("xiaomiDone", true).apply();
            refresh();
        });
        card.addView(done);
        warnings.addView(card);
    }

    private TextView xiaomiStep(String text, Runnable action) {
        TextView t = new TextView(this);
        t.setText(text + "  ›");
        t.setTextColor(0xFF2A1408);
        t.setTextSize(14);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setPadding(0, dp(10), 0, dp(4));
        t.setOnClickListener(v -> action.run());
        return t;
    }

    private void addWarning(String text, Runnable action) {
        TextView t = new TextView(this);
        t.setText("⚠  " + text + "  Tocar para abrir ajustes.");
        t.setTextColor(0xFF2A1408);
        t.setTextSize(14);
        t.setBackground(round(0xFFFFC874, dp(14)));
        t.setPadding(dp(14), dp(12), dp(14), dp(12));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 0, 0, dp(10));
        t.setLayoutParams(lp);
        t.setOnClickListener(v -> {
            try {
                action.run();
            } catch (Exception e) {
                startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName())));
            }
        });
        warnings.addView(t);
    }
}
