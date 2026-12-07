package com.amanecer.despertador;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.view.View;

import java.util.Random;

/**
 * Cielo que pasa de noche cerrada (progress = 0) a pleno día cálido (progress = 1).
 * El amanecer avanza 0 → 1; el atardecer recorre el mismo cielo de 1 → 0.
 */
public class SkyView extends View {
    private float progress = 0f;
    private final Paint sky = new Paint();
    private final Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint sun = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint star = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint hill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float[] starX = new float[90], starY = new float[90], starR = new float[90], starP = new float[90];

    // Paradas de color: cielo alto y horizonte
    private static final float[] STOPS = {0f, 0.18f, 0.40f, 0.60f, 0.76f, 0.90f, 1f};
    private static final int[] TOP = {0xFF000000, 0xFF04051A, 0xFF1C1642, 0xFF4E2A5E, 0xFFB55E66, 0xFFF0A866, 0xFFFFE2B5};
    private static final int[] BOTTOM = {0xFF000000, 0xFF0E0716, 0xFF4A1820, 0xFFB8401E, 0xFFFF8A33, 0xFFFFC874, 0xFFFFF3DD};

    public SkyView(Context c) {
        super(c);
        Random r = new Random(7);
        for (int i = 0; i < starX.length; i++) {
            starX[i] = r.nextFloat();
            starY[i] = r.nextFloat() * 0.65f;
            starR[i] = 0.6f + r.nextFloat() * 1.8f;
            starP[i] = r.nextFloat() * 6.28f;
        }
    }

    public void setProgress(float p) {
        p = Math.max(0f, Math.min(1f, p));
        if (Math.abs(p - progress) > 0.0005f) {
            progress = p;
        }
        invalidate();
    }

    static int lerpColor(int a, int b, float t) {
        int aa = (a >>> 24), ar = (a >> 16) & 255, ag = (a >> 8) & 255, ab = a & 255;
        int ba = (b >>> 24), br = (b >> 16) & 255, bg = (b >> 8) & 255, bb = b & 255;
        return ((int) (aa + (ba - aa) * t) << 24) | ((int) (ar + (br - ar) * t) << 16)
                | ((int) (ag + (bg - ag) * t) << 8) | (int) (ab + (bb - ab) * t);
    }

    static int colorAt(int[] cols, float p) {
        for (int i = 1; i < STOPS.length; i++) {
            if (p <= STOPS[i]) {
                float t = (p - STOPS[i - 1]) / (STOPS[i] - STOPS[i - 1]);
                t = t * t * (3 - 2 * t);
                return lerpColor(cols[i - 1], cols[i], t);
            }
        }
        return cols[cols.length - 1];
    }

    static int withAlpha(int c, float a) {
        return ((int) (Math.max(0, Math.min(1, a)) * 255) << 24) | (c & 0xFFFFFF);
    }

    @Override
    protected void onDraw(Canvas c) {
        int w = getWidth(), h = getHeight();
        if (w == 0 || h == 0) return;
        float p = progress;
        int top = colorAt(TOP, p), bottom = colorAt(BOTTOM, p);
        float horizon = h * 0.78f;

        sky.setShader(new LinearGradient(0, 0, 0, horizon, top, bottom, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, sky);

        // Estrellas que se apagan con la luz
        float starA = 1f - p / 0.32f;
        if (starA > 0) {
            long t = System.currentTimeMillis();
            for (int i = 0; i < starX.length; i++) {
                float tw = 0.65f + 0.35f * (float) Math.sin(t / 700.0 + starP[i]);
                star.setColor(withAlpha(0xFFFFFF, starA * tw * 0.9f));
                c.drawCircle(starX[i] * w, starY[i] * horizon, starR[i] * getResources().getDisplayMetrics().density * 0.6f, star);
            }
        }

        // Sol: sale del horizonte a partir de ~25 % del recorrido
        float sp = Math.max(0f, Math.min(1f, (p - 0.22f) / 0.78f));
        float m = Math.min(w, h);
        float sunR = m * 0.16f;
        float cy = horizon + sunR * 1.2f - sp * (horizon * 0.62f + sunR * 1.2f);
        float cx = w * 0.5f;
        int sunCol = lerpColor(0xFFFF5A1F, 0xFFFFF6E0, sp);
        float glowA = Math.max(0f, Math.min(1f, (p - 0.1f) / 0.4f));
        if (glowA > 0) {
            float gr = Math.max(w, h) * 0.35f + m * 0.9f * sp;
            glow.setShader(new RadialGradient(cx, cy, gr,
                    new int[]{withAlpha(sunCol, 0.85f * glowA), withAlpha(sunCol, 0.25f * glowA), 0x00000000},
                    new float[]{0f, 0.35f, 1f}, Shader.TileMode.CLAMP));
            c.drawCircle(cx, cy, gr, glow);
            sun.setColor(withAlpha(sunCol, glowA));
            c.drawCircle(cx, cy, sunR, sun);
        }

        // Horizonte / colinas en silueta que se van iluminando
        int hillCol = lerpColor(0xFF000000, 0xFFE0A574, (float) Math.pow(p, 1.6));
        hill.setColor(hillCol);
        android.graphics.Path path = new android.graphics.Path();
        path.moveTo(0, horizon);
        path.cubicTo(w * 0.25f, horizon - h * 0.05f, w * 0.45f, horizon + h * 0.02f, w * 0.62f, horizon - h * 0.03f);
        path.cubicTo(w * 0.78f, horizon - h * 0.07f, w * 0.9f, horizon - h * 0.01f, w, horizon - h * 0.02f);
        path.lineTo(w, h);
        path.lineTo(0, h);
        path.close();
        c.drawPath(path, hill);
    }
}
