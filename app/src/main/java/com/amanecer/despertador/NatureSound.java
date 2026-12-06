package com.amanecer.despertador;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.net.Uri;

/**
 * Reproduce grabaciones reales de naturaleza en bucle (res/raw) o un audio elegido
 * por el usuario, con un volumen que se puede subir o bajar de forma gradual.
 */
public class NatureSound {
    public static final String BIRDS = "birds";
    public static final String RAIN = "rain";
    public static final String WAVES = "waves";
    public static final String STREAM = "stream";
    public static final String WIND = "wind";
    public static final String NIGHT = "night";
    public static final String FIRE = "fire";
    public static final String NONE = "none";
    /** Prefijo para audios elegidos por el usuario: "uri:content://..." */
    public static final String URI_PREFIX = "uri:";

    public static final String[] IDS = {BIRDS, RAIN, WAVES, STREAM, WIND, NIGHT, FIRE, NONE};
    public static final String[] NAMES = {
            "Pájaros al amanecer", "Lluvia suave", "Olas del mar", "Arroyo",
            "Brisa", "Noche de verano (grillos)", "Chimenea", "Sin sonido (solo luz)"};
    private static final int[] RES = {
            R.raw.snd_birds, R.raw.snd_rain, R.raw.snd_waves, R.raw.snd_stream,
            R.raw.snd_wind, R.raw.snd_night, R.raw.snd_fire, 0};

    public static String nameOf(String id) {
        if (id != null && id.startsWith(URI_PREFIX)) return "Audio propio";
        for (int i = 0; i < IDS.length; i++) if (IDS[i].equals(id)) return NAMES[i];
        return NAMES[0];
    }

    /** Índice en IDS; los ids antiguos o desconocidos se convierten en pájaros. */
    public static int indexOf(String id) {
        if ("crickets".equals(id)) return 5;
        for (int i = 0; i < IDS.length; i++) if (IDS[i].equals(id)) return i;
        return 0;
    }

    private final Context ctx;
    private final String id;
    private final boolean alarmStream;
    private MediaPlayer player;
    private float gain = 0f;

    public NatureSound(Context ctx, String id, boolean alarmStream) {
        this.ctx = ctx.getApplicationContext();
        this.id = id == null ? BIRDS : id;
        this.alarmStream = alarmStream;
    }

    /** Ganancia 0..1. Se aplica una curva perceptual: los valores bajos son muy suaves. */
    public void setGain(float g) {
        gain = Math.max(0f, Math.min(1f, g));
        MediaPlayer p = player;
        if (p != null) {
            float v = gain * gain;
            try {
                p.setVolume(v, v);
            } catch (Exception ignored) {
            }
        }
    }

    public synchronized void start() {
        if (player != null || NONE.equals(id)) return;
        try {
            MediaPlayer p = new MediaPlayer();
            p.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(alarmStream ? AudioAttributes.USAGE_ALARM : AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build());
            if (id.startsWith(URI_PREFIX)) {
                p.setDataSource(ctx, Uri.parse(id.substring(URI_PREFIX.length())));
            } else {
                int res = RES[indexOf(id)];
                if (res == 0) return;
                android.content.res.AssetFileDescriptor afd = ctx.getResources().openRawResourceFd(res);
                p.setDataSource(afd.getFileDescriptor(), afd.getStartOffset(), afd.getLength());
                afd.close();
            }
            p.setLooping(true);
            p.prepare();
            player = p;
            setGain(gain);
            p.start();
        } catch (Exception e) {
            // Si el audio propio ya no existe, usar los pájaros
            if (id.startsWith(URI_PREFIX)) {
                NatureSound fallback = new NatureSound(ctx, BIRDS, alarmStream);
                fallback.gain = gain;
                fallback.start();
                player = fallback.player;
            }
        }
    }

    public synchronized void stop() {
        if (player != null) {
            try {
                player.stop();
            } catch (Exception ignored) {
            }
            player.release();
            player = null;
        }
    }
}
