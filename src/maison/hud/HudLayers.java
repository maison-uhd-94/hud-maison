// SPDX-License-Identifier: Apache-2.0
package maison.hud;

import android.graphics.Bitmap;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.SweepGradient;
import java.util.Random;

/**
 * Les calques du réacteur. Chacun est dessiné une seule fois, hors de l'écran, puis seulement tourné et teinté
 * à chaque image : c'est ce qui garde l'animation légère sur une tablette modeste.
 */
final class HudLayers {
    static final float SIZE = 560;
    final int width, height;
    final Bitmap back, wire, metal, inner, glow, halo, arcs;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Random random = new Random(7);

    HudLayers(int width, int height, float scale, float cx, float cy) {
        this.width = width;
        this.height = height;
        back = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        back(new Canvas(back), scale, cx, cy);
        float s = Math.min(scale, 1.5f);
        wire = disc(s); wire(canvas(wire, s));
        metal = disc(s); metal(canvas(metal, s));
        inner = disc(s); inner(canvas(inner, s));
        halo = disc(s); halo(canvas(halo, s), s);
        arcs = disc(s); arcs(canvas(arcs, s), s);
        // Une lueur floue n'a pas besoin de détails.
        glow = disc(s / 2); glow(canvas(glow, s / 2));
    }

    private static Bitmap disc(float s) { int size = Math.round(SIZE * s); return Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888); }

    private static Canvas canvas(Bitmap bitmap, float s) {
        Canvas c = new Canvas(bitmap);
        c.scale(s, s);
        c.translate(SIZE / 2, SIZE / 2);
        return c;
    }

    static int alpha(int color, float alpha) {
        return Color.argb(Math.round(255 * Math.max(0, Math.min(1, alpha))), Color.red(color), Color.green(color), Color.blue(color));
    }

    private void arc(Canvas c, float r, float from, float sweep, float stroke, int color) {
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(stroke);
        paint.setColor(color);
        c.drawArc(new RectF(-r, -r, r, r), from, sweep, false, paint);
    }

    private void bar(Canvas c, float degrees, float r1, float r2, float thick, int color) {
        c.save();
        c.rotate(degrees);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(color);
        c.drawRect(r1, -thick / 2, r2, thick / 2, paint);
        c.restore();
    }

    private static Path polygon(float... p) {
        Path path = new Path();
        path.moveTo(p[0], p[1]);
        for (int i = 2; i < p.length; i += 2) path.lineTo(p[i], p[i + 1]);
        path.close();
        return path;
    }

    private void back(Canvas c, float s, float cx, float cy) {
        c.drawColor(0xFF000000);
        c.scale(s, s);
        float w = width / s, h = height / s;
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new RadialGradient(cx, cy, 620, new int[] {0xFF062231, 0xFF020B11, 0xFF000000}, new float[] {0, .5f, 1}, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, paint);
        paint.setShader(null);
        paint.setColor(0x1A78C8E6);
        for (float x = 20; x < w; x += 24) for (float y = 20; y < h; y += 24) c.drawRect(x, y, x + 1, y + 1, paint);
        plate(c, h, polygon(cx - 296, -2, cx + 296, -2, cx + 270, 28, cx + 88, 28, cx + 74, 42, cx - 74, 42, cx - 88, 28, cx - 270, 28));
        for (int side = 0; side < 2; side++) {
            float o = side == 0 ? 0 : w, d = side == 0 ? 1 : -1;
            plate(c, h, polygon(o - 2 * d, h - 28, o + 210 * d, h - 28, o + 236 * d, h + 2, o - 2 * d, h + 2));
            plate(c, h, polygon(o - 2 * d, -2, o + 150 * d, -2, o + 128 * d, 16, o - 2 * d, 16));
            for (int i = 0; i < 9; i++) {
                float x = 30 + i * 13;
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(alpha(0xFF35CDFF, .75f - i * .07f));
                c.drawPath(polygon(o + x * d, h - 20, o + (x + 8) * d, h - 20, o + (x + 4) * d, h - 10, o + (x - 4) * d, h - 10), paint);
            }
        }
        c.translate(cx, cy);
        int thin = 0x4D96D7EB;
        arc(c, 292, 30, 34, 1, thin);
        arc(c, 292, 116, 34, 1, thin);
    }

    private void plate(Canvas c, float h, Path path) {
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new LinearGradient(0, 0, 0, h, new int[] {0xFF20282D, 0xFF0A0E11, 0xFF080C0F, 0xFF1C2429}, new float[] {0, .06f, .94f, 1}, Shader.TileMode.CLAMP));
        c.drawPath(path, paint);
        paint.setShader(null);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1);
        paint.setColor(0x47AACDDC);
        c.drawPath(path, paint);
    }

    private void wire(Canvas c) {
        arc(c, 266, 0, 360, 1, 0x47BEE1EE);
        for (int i = 0; i < 7; i++) arc(c, 266, random.nextFloat() * 360, 7 + random.nextFloat() * 28, 2.4f, 0xD9E1F5FC);
        for (int i = 0; i < 72; i++) if (random.nextFloat() > .35f) bar(c, i * 5, 255, 258 + random.nextFloat() * 6, 1.6f, alpha(0xFFC8E6F0, .2f + random.nextFloat() * .5f));
        for (int i = 0; i < 3; i++) {
            c.save();
            c.rotate(i * 120 + 23);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0xFFDFF6FF);
            c.drawPath(polygon(270, 0, 278, -4, 278, 4), paint);
            c.restore();
        }
    }

    /** Plaques graphite de longueurs inégales. */
    private void metal(Canvas c) {
        float[] parts = {.62f, .2f, .2f, .95f, .34f, .12f, .7f, .2f, .48f, .26f, .8f, .12f, .4f, .3f};
        float sum = 0;
        for (float part : parts) sum += part;
        SweepGradient steel = new SweepGradient(0, 0,
            new int[] {0xFF11171B, 0xFF262F35, 0xFF0B0F12, 0xFF566269, 0xFF12181C, 0xFF2A343A, 0xFF4A565D, 0xFF11171B},
            new float[] {0, .16f, .36f, .48f, .62f, .76f, .87f, 1});
        float at = 0;
        for (int i = 0; i < parts.length; i++) {
            float sweep = parts[i] / sum * 360, r2 = i % 3 == 1 ? 237 : 246, r1 = i % 4 == 2 ? 214 : 206;
            Path path = new Path();
            path.arcTo(new RectF(-r2, -r2, r2, r2), at, sweep - 1.7f);
            path.arcTo(new RectF(-r1, -r1, r1, r1), at + sweep - 1.7f, -(sweep - 1.7f));
            path.close();
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0xFF000000);
            paint.setShader(steel);
            c.drawPath(path, paint);
            paint.setShader(null);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(.9f);
            paint.setColor(0x61CDE8F2);
            c.drawPath(path, paint);
            if (sweep > 23) for (int j = 0; j < 4; j++) {
                float a = at + sweep / 2 + (j - 1.5f) * 2;
                bar(c, a, r1 + 9, r2 - 9, 3.2f, 0xFF000000);
                bar(c, a + .5f, r1 + 9, r2 - 9, .7f, 0x59B4DCEB);
            }
            at += sweep;
        }
    }

    private void inner(Canvas c) {
        float[][] rings = {{108, 5, .55f}, {98, 1, .55f}, {90, 9, .2f}};
        for (float[] ring : rings) {
            float a = random.nextFloat() * 360;
            for (int i = 0; i < 4; i++) {
                float sweep = 20 + random.nextFloat() * 50;
                arc(c, ring[0], a, sweep, ring[1], alpha(0xFFC3DEE8, ring[2]));
                a += sweep + 14 + random.nextFloat() * 23;
            }
        }
    }

    // Les trois calques suivants sont blancs : la vue leur donne la couleur du moment.
    private void glow(Canvas c) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xFF000000);
        paint.setShader(new RadialGradient(0, 0, 275, new int[] {0x00FFFFFF, 0x00FFFFFF, 0x80FFFFFF, 0x2EFFFFFF, 0x00FFFFFF}, new float[] {0, .26f, .49f, .66f, 1}, Shader.TileMode.CLAMP));
        c.drawRect(-280, -280, 280, 280, paint);
        paint.setShader(null);
    }

    private void halo(Canvas c, float s) {
        for (float blur : new float[] {30, 15, 6}) {
            paint.setMaskFilter(new BlurMaskFilter(blur, BlurMaskFilter.Blur.NORMAL));
            arc(c, 134, 0, 360, 9, 0xE6FFFFFF);
        }
        paint.setMaskFilter(null);
        arc(c, 134, 0, 360, 8, 0xFFFFFFFF);
        arc(c, 122, 0, 360, 1, 0xCCFFFFFF);
        for (int i = 0; i < 90; i++) bar(c, i * 4, 143, i % 5 == 0 ? 151 : 147, 1.2f, 0xE6FFFFFF);
    }

    private void arcs(Canvas c, float s) {
        float[][] rings = {{196, 4, .95f, 0, 52, 17, 74, 10, 40, 29}, {161, 6, .55f, 57, 13, 13, 13, 63, 34, 13}};
        for (int pass = 0; pass < 2; pass++) {
            paint.setMaskFilter(pass == 0 ? new BlurMaskFilter(8, BlurMaskFilter.Blur.NORMAL) : null);
            for (float[] ring : rings) {
                float a = ring[3], gap = ring[0] > 180 ? 23 : 18;
                for (int i = 4; i < ring.length; i++) { arc(c, ring[0], a, ring[i], ring[1], alpha(0xFFFFFFFF, ring[2])); a += ring[i] + gap; }
            }
        }
        paint.setMaskFilter(null);
    }
}
