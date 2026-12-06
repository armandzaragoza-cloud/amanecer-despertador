package com.amanecer.despertador;

import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;

/**
 * Sintetizador procedural de sonidos de naturaleza. No usa archivos de audio:
 * todo se genera en tiempo real (ruido filtrado, gotas, olas, pájaros, grillos...).
 */
public class NatureSound {
    public static final String BIRDS = "birds";
    public static final String RAIN = "rain";
    public static final String WAVES = "waves";
    public static final String STREAM = "stream";
    public static final String WIND = "wind";
    public static final String CRICKETS = "crickets";

    public static final String[] IDS = {BIRDS, RAIN, WAVES, STREAM, WIND, CRICKETS};
    public static final String[] NAMES = {
            "Pájaros del bosque", "Lluvia suave", "Olas del mar",
            "Arroyo", "Viento entre árboles", "Grillos nocturnos"};

    public static String nameOf(String id) {
        for (int i = 0; i < IDS.length; i++) if (IDS[i].equals(id)) return NAMES[i];
        return NAMES[0];
    }

    public static int indexOf(String id) {
        for (int i = 0; i < IDS.length; i++) if (IDS[i].equals(id)) return i;
        return 0;
    }

    static final int SR = 22050;

    private final String type;
    private final boolean alarmStream;
    private volatile float targetGain = 0f;
    private volatile boolean running;
    private Thread thread;
    private AudioTrack track;

    public NatureSound(String type, boolean alarmStream) {
        this.type = type;
        this.alarmStream = alarmStream;
    }

    /** Ganancia 0..1 (se suaviza internamente para evitar chasquidos). */
    public void setGain(float g) {
        targetGain = Math.max(0f, Math.min(1f, g));
    }

    public synchronized void start() {
        if (running) return;
        running = true;
        int minBuf = AudioTrack.getMinBufferSize(SR, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT);
        track = new AudioTrack.Builder()
                .setAudioAttributes(new AudioAttributes.Builder()
                        .setUsage(alarmStream ? AudioAttributes.USAGE_ALARM : AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build())
                .setAudioFormat(new AudioFormat.Builder()
                        .setSampleRate(SR)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build())
                .setBufferSizeInBytes(Math.max(minBuf, 8192) * 2) // múltiplo de 2 bytes (PCM 16 bits mono)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build();
        track.play();
        thread = new Thread(this::loop, "NatureSound");
        thread.setPriority(Thread.MAX_PRIORITY);
        thread.start();
    }

    public synchronized void stop() {
        running = false;
        if (thread != null) {
            try {
                thread.join(600);
            } catch (InterruptedException ignored) {
            }
        }
        if (track != null) {
            try {
                track.stop();
            } catch (Exception ignored) {
            }
            track.release();
            track = null;
        }
    }

    // ------------------------------------------------------------------
    // Motor de síntesis
    // ------------------------------------------------------------------

    private long seed = System.nanoTime() | 1;

    private float rnd() { // 0..1
        seed ^= seed << 13;
        seed ^= seed >>> 7;
        seed ^= seed << 17;
        return ((seed >>> 40) & 0xFFFFFF) / (float) 0x1000000;
    }

    private float white() {
        return rnd() * 2f - 1f;
    }

    // Ruido rosa (filtro de Paul Kellet)
    private float b0, b1, b2, b3, b4, b5, b6;

    private float pink() {
        float w = white();
        b0 = 0.99886f * b0 + w * 0.0555179f;
        b1 = 0.99332f * b1 + w * 0.0750759f;
        b2 = 0.96900f * b2 + w * 0.1538520f;
        b3 = 0.86650f * b3 + w * 0.3104856f;
        b4 = 0.55000f * b4 + w * 0.5329522f;
        b5 = -0.7616f * b5 - w * 0.0168980f;
        float out = b0 + b1 + b2 + b3 + b4 + b5 + b6 + w * 0.5362f;
        b6 = w * 0.115926f;
        return out * 0.11f;
    }

    private float brownState;

    private float brown() {
        brownState = (brownState + 0.02f * white()) / 1.02f;
        return brownState * 3.5f;
    }

    /** Filtro biquad (RBJ). */
    static final class Biquad {
        float a1, a2, b0, b1, b2, x1, x2, y1, y2;

        void bandpass(float f, float q) {
            double w = 2 * Math.PI * f / SR, al = Math.sin(w) / (2 * q), a0 = 1 + al;
            b0 = (float) (al / a0);
            b1 = 0;
            b2 = (float) (-al / a0);
            a1 = (float) (-2 * Math.cos(w) / a0);
            a2 = (float) ((1 - al) / a0);
        }

        void lowpass(float f, float q) {
            double w = 2 * Math.PI * f / SR, al = Math.sin(w) / (2 * q), cs = Math.cos(w), a0 = 1 + al;
            b0 = (float) ((1 - cs) / 2 / a0);
            b1 = (float) ((1 - cs) / a0);
            b2 = b0;
            a1 = (float) (-2 * cs / a0);
            a2 = (float) ((1 - al) / a0);
        }

        void highpass(float f, float q) {
            double w = 2 * Math.PI * f / SR, al = Math.sin(w) / (2 * q), cs = Math.cos(w), a0 = 1 + al;
            b0 = (float) ((1 + cs) / 2 / a0);
            b1 = (float) (-(1 + cs) / a0);
            b2 = b0;
            a1 = (float) (-2 * cs / a0);
            a2 = (float) ((1 - al) / a0);
        }

        float p(float x) {
            float y = b0 * x + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2;
            x2 = x1;
            x1 = x;
            y2 = y1;
            y1 = y;
            return y;
        }
    }

    /** Ruido suavizado de baja frecuencia (para ráfagas, modulaciones...). */
    final class SlowNoise {
        float cur, target, step;
        final float rateHz;
        int left;

        SlowNoise(float rateHz) {
            this.rateHz = rateHz;
        }

        float next() {
            if (left <= 0) {
                left = (int) (SR / rateHz * (0.5f + rnd()));
                target = rnd();
                step = (target - cur) / left;
            }
            left--;
            cur += step;
            return cur;
        }
    }

    // --- Pájaros ---
    final class Bird {
        float base, phase, noteT, noteLen, f0, f1, gap, amp, vib, vibRate, vibPh, pan;
        int notesLeft;
        float wait;

        Bird() {
            newSpecies();
            wait = 0.3f + rnd() * 4f;
        }

        void newSpecies() {
            base = 1800 + rnd() * 3200;
            amp = 0.05f + rnd() * 0.12f;
            vib = rnd() < 0.4f ? 0.04f + rnd() * 0.08f : 0f;
            vibRate = 25 + rnd() * 45;
        }

        void newSong() {
            notesLeft = 2 + (int) (rnd() * 7);
            if (rnd() < 0.15f) newSpecies();
            newNote();
        }

        void newNote() {
            noteLen = 0.035f + rnd() * 0.13f;
            float spread = 0.15f + rnd() * 0.5f;
            boolean up = rnd() < 0.5f;
            f0 = base * (up ? 1 - spread * 0.5f : 1 + spread * 0.5f);
            f1 = base * (up ? 1 + spread * 0.5f : 1 - spread * 0.5f);
            noteT = 0;
            gap = 0.02f + rnd() * 0.1f;
        }

        float next() {
            final float dt = 1f / SR;
            if (wait > 0) {
                wait -= dt;
                if (wait <= 0 && notesLeft == 0) newSong();
                return 0;
            }
            if (notesLeft <= 0) {
                wait = 0.8f + rnd() * 5f;
                return 0;
            }
            float x = noteT / noteLen;
            if (x >= 1) {
                notesLeft--;
                if (notesLeft > 0) {
                    newNote();
                    wait = gap;
                } else {
                    wait = 1f + rnd() * 6f;
                }
                return 0;
            }
            float f = f0 + (f1 - f0) * (x * x * (3 - 2 * x));
            if (vib > 0) {
                vibPh += vibRate * dt;
                f *= 1 + vib * (float) Math.sin(2 * Math.PI * vibPh);
            }
            phase += f * dt;
            if (phase > 1) phase -= 1;
            float env = (float) Math.sin(Math.PI * x);
            env *= env;
            noteT += dt;
            double ang = 2 * Math.PI * phase;
            return amp * env * (float) (Math.sin(ang) + 0.18 * Math.sin(2 * ang));
        }
    }

    // --- Gotas / burbujas / grillos (osciladores con decaimiento) ---
    static final class Blip {
        float freq, fGlide, phase, amp, decay;
        boolean on;
    }

    private final Blip[] blips = new Blip[24];

    private void spawnBlip(float freq, float glide, float amp, float decaySec) {
        for (Blip b : blips) {
            if (!b.on) {
                b.on = true;
                b.freq = freq;
                b.fGlide = glide;
                b.phase = 0;
                b.amp = amp;
                b.decay = (float) Math.exp(-1.0 / (decaySec * SR));
                return;
            }
        }
    }

    private float blipsNext() {
        float s = 0;
        for (Blip b : blips) {
            if (!b.on) continue;
            b.phase += b.freq / SR;
            if (b.phase > 1) b.phase -= 1;
            b.freq *= b.fGlide;
            s += b.amp * (float) Math.sin(2 * Math.PI * b.phase);
            b.amp *= b.decay;
            if (b.amp < 0.0005f) b.on = false;
        }
        return s;
    }

    private void loop() {
        for (int i = 0; i < blips.length; i++) blips[i] = new Blip();
        final int N = 1024;
        short[] buf = new short[N];
        float gain = 0f;

        Biquad f1 = new Biquad(), f2 = new Biquad(), f3 = new Biquad(), f4 = new Biquad();
        SlowNoise s1 = new SlowNoise(0.15f), s2 = new SlowNoise(12f), s3 = new SlowNoise(0.4f);
        Bird[] birds = {new Bird(), new Bird(), new Bird(), new Bird()};
        float wavePhase = 0, wavePeriod = 9f;
        float[] cricketFreq = {4300, 4700, 5100};
        float[] cricketT = {0, 0.3f, 0.55f};
        float[] cricketPer = {0.85f, 1.1f, 0.7f};
        float[] cricketAmp = {0.16f, 0.10f, 0.07f};
        float[] cricketPh = new float[3];
        int counter = 0;
        float fade = 0f; // fundido de entrada inicial

        switch (type) {
            case RAIN:
                f1.highpass(500, 0.7f);
                f2.lowpass(5500, 0.7f);
                break;
            case STREAM:
                f1.bandpass(900, 0.9f);
                f2.bandpass(2600, 1.2f);
                break;
            case WIND:
                f2.lowpass(1800, 0.7f);
                break;
            case BIRDS:
                f1.lowpass(500, 0.7f);
                f2.bandpass(3000, 0.8f);
                break;
            case CRICKETS:
                f1.lowpass(400, 0.7f);
                break;
            default:
                break;
        }

        while (running) {
            for (int n = 0; n < N; n++) {
                float s = 0;
                switch (type) {
                    case RAIN: {
                        float hiss = f2.p(f1.p(pink())) * 0.55f;
                        float rumble = brown() * 0.06f;
                        if (rnd() < 45f / SR) spawnBlip(1800 + rnd() * 4200, 0.9999f, 0.02f + rnd() * 0.05f, 0.004f + rnd() * 0.01f);
                        if (rnd() < 2.5f / SR) spawnBlip(700 + rnd() * 900, 1.00005f, 0.1f + rnd() * 0.1f, 0.012f + rnd() * 0.02f);
                        s = hiss * (0.85f + 0.3f * s3.next()) + rumble + blipsNext();
                        break;
                    }
                    case WAVES: {
                        wavePhase += 1f / (SR * wavePeriod);
                        if (wavePhase >= 1) {
                            wavePhase -= 1;
                            wavePeriod = 7f + rnd() * 6f;
                        }
                        float x = wavePhase;
                        float env = x < 0.35f ? (float) Math.pow(x / 0.35f, 2) : (float) Math.exp(-(x - 0.35f) * 4.5f);
                        if ((counter & 63) == 0) f1.lowpass(250 + 1700 * env, 0.6f);
                        float body = f1.p(brown() * 0.6f + pink() * 0.5f);
                        if ((counter & 63) == 0) f2.highpass(1500, 0.7f);
                        float foam = f2.p(pink()) * env * env * 0.35f;
                        s = body * (0.15f + 0.9f * env) + foam;
                        break;
                    }
                    case STREAM: {
                        float m = s2.next();
                        float water = f1.p(pink()) * (0.35f + 0.6f * m) + f2.p(pink()) * (0.2f + 0.5f * (1 - m));
                        if (rnd() < 18f / SR) spawnBlip(350 + rnd() * 1100, 1.00012f, 0.03f + rnd() * 0.06f, 0.015f + rnd() * 0.04f);
                        s = water * 0.9f + blipsNext();
                        break;
                    }
                    case WIND: {
                        float g = s1.next();
                        float g2 = s3.next();
                        if ((counter & 127) == 0) f1.bandpass(180 + 700 * g * g2 + 80, 1.4f);
                        float n1 = brown() * 0.7f + pink() * 0.4f;
                        float leaves = f2.p(pink()) * 0.12f * g * g;
                        s = f1.p(n1) * (0.25f + 1.1f * g) + leaves;
                        break;
                    }
                    case BIRDS: {
                        float g = s1.next();
                        float bg = f1.p(brown()) * (0.08f + 0.1f * g) + f2.p(pink()) * 0.025f * g;
                        float b = 0;
                        for (Bird bird : birds) b += bird.next();
                        s = bg + b;
                        break;
                    }
                    case CRICKETS: {
                        float bg = f1.p(brown()) * 0.08f * (0.6f + 0.6f * s1.next());
                        float c = 0;
                        for (int k = 0; k < 3; k++) {
                            cricketT[k] += 1f / SR;
                            if (cricketT[k] > cricketPer[k]) cricketT[k] -= cricketPer[k];
                            float t = cricketT[k];
                            float env = 0;
                            if (t < 0.12f) {
                                float pulse = (t % 0.03f) / 0.03f;
                                env = pulse < 0.6f ? (float) Math.sin(Math.PI * pulse / 0.6f) : 0f;
                            }
                            cricketPh[k] += cricketFreq[k] / SR;
                            if (cricketPh[k] > 1) cricketPh[k] -= 1;
                            c += cricketAmp[k] * env * (float) Math.sin(2 * Math.PI * cricketPh[k]);
                        }
                        s = bg + c;
                        break;
                    }
                    default:
                        s = pink() * 0.3f;
                }
                counter++;
                if (fade < 1f) fade += 1f / (SR * 1.5f);
                gain += (targetGain - gain) * 0.0004f;
                float out = s * gain * Math.min(1f, fade) * 3.2f;
                out = (float) Math.tanh(out); // limitador suave
                buf[n] = (short) (out * 30000);
            }
            AudioTrack t = track;
            if (t == null) break;
            t.write(buf, 0, N);
        }
    }
}
