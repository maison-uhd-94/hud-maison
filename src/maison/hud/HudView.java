// SPDX-License-Identifier: Apache-2.0
package maison.hud;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.DashPathEffect;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.PorterDuffXfermode;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.view.View;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** L'habillage. Tout est dessiné dans un repère de 1280 de large, puis mis à l'échelle de l'écran. */
final class HudView extends View {
    private static final float W = 1280, H = 744, PW = 336, PH = 214;
    private static final int CYAN = 0xFF35CDFF, AMBER = 0xFFFFA838, ICE = 0xFF78E8FF, ORANGE = 0xFFFF9632;
    private static final int WHITE = 0xFFFFFFFF, SOFT = 0xFF86A7B4, PALE = 0xFF8FD8EE;
    /** Les calques survivent à la vue : la demande suivante s'affiche tout de suite. */
    private static HudLayers cache;

    private final HudState state;
    private final boolean docked;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG), image = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final RectF box = new RectF();
    private final PorterDuffXfermode add = new PorterDuffXfermode(PorterDuff.Mode.ADD);
    private final Typeface light, medium, bold;
    private final SimpleDateFormat clock = new SimpleDateFormat("HH:mm", Locale.FRENCH), day = new SimpleDateFormat("EEEE d MMMM", Locale.FRENCH);
    private final float density;

    private volatile HudLayers layers;
    private boolean building;
    private final Bitmap[] panels = new Bitmap[6];
    private int panelVersion = -1;
    private String time = "", date = "";
    private long minute = -1, last;
    private final float[] hot = new float[6];
    private final float[][] rays = new float[4][720];
    private final int[] rayCount = new int[4];
    private float spin, level, shown, r = 53, g = 205, b = 255;
    private int color = CYAN, tinted;
    private String said = "", wrapped = "";
    private float wrappedSize;
    private final List<String> lines = new ArrayList<String>();
    private PorterDuffColorFilter tint;

    HudView(Context context, HudState state, boolean docked) {
        super(context);
        this.state = state;
        this.docked = docked;
        density = context.getResources().getDisplayMetrics().density;
        light = font(state.light, Typeface.DEFAULT);
        medium = font(state.medium, Typeface.DEFAULT);
        bold = font(state.bold, Typeface.DEFAULT_BOLD);
    }

    private static Typeface font(String file, Typeface other) {
        try { return file == null ? other : Typeface.createFromFile(file); } catch (RuntimeException broken) { return other; }
    }

    @Override protected void onMeasure(int widthSpec, int heightSpec) {
        if (!docked) { super.onMeasure(widthSpec, heightSpec); return; }
        int wide = Math.min(MeasureSpec.getMode(widthSpec) == MeasureSpec.UNSPECIFIED ? Integer.MAX_VALUE : MeasureSpec.getSize(widthSpec), Math.round(620 * density));
        setMeasuredDimension(wide, Math.round(104 * density));
    }

    // ---- outils de dessin

    private static int alpha(int color, float a) { return HudLayers.alpha(color, a); }

    private void text(Canvas c, String t, float x, float y, float size, int color, Paint.Align align, Typeface face) {
        paint.setStyle(Paint.Style.FILL);
        paint.setTypeface(face);
        paint.setTextSize(size);
        paint.setTextAlign(align);
        paint.setColor(color);
        c.drawText(t, x, y, paint);
    }

    private void left(Canvas c, String t, float x, float y, float size, int color) { text(c, t, x, y, size, color, Paint.Align.LEFT, medium); }
    private void right(Canvas c, String t, float x, float y, float size, int color) { text(c, t, x, y, size, color, Paint.Align.RIGHT, medium); }
    private void middle(Canvas c, String t, float x, float y, float size, int color) { text(c, t, x, y, size, color, Paint.Align.CENTER, medium); }

    private void rect(Canvas c, float x, float y, float w, float h, int color) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(color);
        c.drawRect(x, y, x + w, y + h, paint);
    }

    private void line(Canvas c, int color, float width, float... p) {
        path.reset();
        path.moveTo(p[0], p[1]);
        for (int i = 2; i < p.length; i += 2) path.lineTo(p[i], p[i + 1]);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(width);
        paint.setColor(color);
        c.drawPath(path, paint);
    }

    private void fill(Canvas c, int color, float... p) {
        path.reset();
        path.moveTo(p[0], p[1]);
        for (int i = 2; i < p.length; i += 2) path.lineTo(p[i], p[i + 1]);
        path.close();
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(color);
        c.drawPath(path, paint);
    }

    // ---- relevés : redessinés seulement quand une valeur change

    private void head(Canvas c, String title, boolean right) {
        if (right) line(c, CYAN, 1.3f, 300, 26, 120, 26, 108, 14, 0, 14); else line(c, CYAN, 1.3f, 0, 26, 180, 26, 192, 14, 300, 14);
        rect(c, right ? 264 : 0, 30, 36, 3, CYAN);
        text(c, title, right ? 300 : 0, 17, 18, WHITE, right ? Paint.Align.RIGHT : Paint.Align.LEFT, bold);
    }

    private void row(Canvas c, String name, String value, float x, float y) {
        left(c, name, x, y, 14.5f, SOFT);
        right(c, value, x + 145, y, 14.5f, 0xFFEAFAFF);
    }

    private void panel(Canvas c, int which, HudData d) {
        switch (which) {
            case 0:
                head(c, "Peugeot e-208", false);
                text(c, d.show(HudData.KM), 0, 92, 62, WHITE, Paint.Align.LEFT, light);
                left(c, "km", paint.measureText(d.show(HudData.KM)) + 8, 92, 20, PALE);
                row(c, "Batterie", d.show(HudData.BATTERY, "%"), 155, 62);
                row(c, "Prise", "on".equals(d.raw(HudData.CHARGING)) ? "en charge" : "on".equals(d.raw(HudData.PLUG)) ? "branchée" : "off".equals(d.raw(HudData.PLUG)) ? "débranchée" : "–", 155, 84);
                row(c, "Compteur", d.has(HudData.ODOMETER) ? d.thousands(HudData.ODOMETER) + " km" : "–", 155, 106);
                float full = d.number(HudData.BATTERY, 0) / 100;
                for (int i = 0; i < 34; i++) {
                    float x = i * 8.8f;
                    fill(c, i / 34f < full ? alpha(full < .2f ? ORANGE : CYAN, Math.min(1, .45f + i * .03f)) : 0x218CBED2, x + 5, 122, x + 11, 122, x + 6, 140, x, 140);
                }
                left(c, "0", 0, 157, 13, 0xFF6F909D);
                middle(c, "50", 150, 157, 13, 0xFF6F909D);
                right(c, "100 %", 300, 157, 13, 0xFF6F909D);
                break;
            case 1:
                head(c, "Volets", false);
                int open = 0, known = 0;
                for (int i = 0; i < 4; i++) if (d.has(HudData.SHUTTERS + i)) { known++; if ("1".equals(d.raw(HudData.SHUTTERS + i))) open++; }
                String count = known == 0 ? "–" : String.valueOf(open);
                text(c, count, 0, 92, 62, WHITE, Paint.Align.LEFT, light);
                left(c, "sur 4 " + (open == 1 ? "ouvert" : "ouverts"), paint.measureText(count) + 10, 92, 20, PALE);
                String[] names = {"Salon", "S. à m.", "Palier", "Cuisine"};
                for (int i = 0; i < 4; i++) {
                    float x = i * 76;
                    String s = d.raw(HudData.SHUTTERS + i);
                    boolean up = "1".equals(s);
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(1);
                    paint.setColor(0x99B4DCEB);
                    c.drawRect(x + .5f, 108.5f, x + 62.5f, 158.5f, paint);
                    if (up) {
                        paint.setShader(new LinearGradient(0, 108, 0, 158, 0xA635CDFF, 0x1435CDFF, Shader.TileMode.CLAMP));
                        rect(c, x + 3, 115, 57, 41, WHITE);
                        paint.setShader(null);
                    }
                    if (s.isEmpty()) middle(c, "?", x + 31, 141, 20, SOFT);
                    else for (int y = 111; y < (up ? 116 : 156); y += 5) rect(c, x + 3, y, 57, 3.2f, 0xFF7D909A);
                    middle(c, names[i], x + 31, 177, 14, up ? 0xFFEAFAFF : SOFT);
                }
                break;
            case 2:
                head(c, "Températures", false);
                String[] rooms = {"Salon", "Cuisine", "Poêle"};
                for (int i = 0; i < 3; i++) {
                    float y = 62 + i * 40, v = d.number(HudData.INSIDE + i, -99), f = Math.max(0, Math.min(1, (v - 15) / 15));
                    left(c, rooms[i], 0, y, 15, 0xFFA9C6D1);
                    right(c, d.show(HudData.INSIDE + i, "°C"), 300, y, 21, WHITE);
                    rect(c, 0, y + 12, 300, 1, 0x4096C8DC);
                    for (int j = 0; j <= 30; j++) rect(c, j * 10 - .5f, y + (j % 5 == 0 ? 5 : 8), 1.4f, j % 5 == 0 ? 7 : 4, v > -99 && j / 30f < f ? CYAN : 0x4D96C8DC);
                    if (v > -99) fill(c, WHITE, f * 300, y + 14, f * 300 - 5, y + 21, f * 300 + 5, y + 21);
                }
                break;
            case 3:
                head(c, "Dehors", true);
                text(c, d.show(HudData.OUTSIDE), 300, 92, 62, WHITE, Paint.Align.RIGHT, light);
                right(c, "°C" + (d.weather().isEmpty() ? "" : ", " + d.weather()), 300, 114, 16, PALE);
                row(c, "Humidité", d.show(HudData.HUMIDITY, "%"), 0, 50);
                row(c, "Vent", d.show(HudData.WIND, "km/h"), 0, 72);
                row(c, "Pression", d.has(HudData.PRESSURE) ? d.thousands(HudData.PRESSURE) + " hPa" : "–", 0, 94);
                float rise = d.clock(HudData.SUNRISE, 7), set = d.clock(HudData.SUNSET, 19), noon = (rise + set) / 2, horizon = 150;
                rect(c, 0, horizon, 300, 1, 0x5996C8DC);
                float[] curve = new float[122];
                for (int i = 0; i <= 60; i++) { curve[i * 2] = i * 5; curve[i * 2 + 1] = horizon - sun(i * .4f, noon, rise); }
                line(c, 0xB335CDFF, 1.5f, curve);
                Calendar now = Calendar.getInstance();
                float h = now.get(Calendar.HOUR_OF_DAY) + now.get(Calendar.MINUTE) / 60f, sy = horizon - sun(h, noon, rise);
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(h > rise && h < set ? 0x55FFE2A0 : 0x5578E8FF);
                c.drawCircle(h * 12.5f, sy, 9, paint);
                paint.setColor(h > rise && h < set ? 0xFFFFE2A0 : WHITE);
                c.drawCircle(h * 12.5f, sy, 5, paint);
                left(c, "lever " + d.hour(HudData.SUNRISE), 0, 196, 13.5f, SOFT);
                right(c, "coucher " + d.hour(HudData.SUNSET), 300, 196, 13.5f, SOFT);
                break;
            case 4:
                head(c, "Piscine", true);
                text(c, d.show(HudData.POOL), 300, 92, 62, WHITE, Paint.Align.RIGHT, light);
                right(c, "°C dans l'eau", 300, 114, 16, PALE);
                row(c, "pH", d.show(HudData.PH), 0, 50);
                row(c, "Redox", d.show(HudData.REDOX, "mV"), 0, 72);
                row(c, "Filtration", "marche".equals(d.raw(HudData.FILTER_ON)) ? "jusqu'à " + d.hour(HudData.FILTER_OFF) : d.has(HudData.FILTER_ON) ? d.hour(HudData.FILTER_ON) + " à " + d.hour(HudData.FILTER_OFF) : "–", 0, 94);
                for (int j = 0; j < 3; j++) {
                    float[] wave = new float[102];
                    for (int i = 0; i <= 50; i++) { wave[i * 2] = i * 6; wave[i * 2 + 1] = 142 + j * 8 + (float) Math.sin(i * .23 + j * 2) * 4; }
                    line(c, alpha(CYAN, .85f - j * .28f), 1.5f, wave);
                }
                for (String alert : d.alerts()) if (alert.startsWith("Chlore")) text(c, "Traitement au chlore demandé", 300, 186, 15, ORANGE, Paint.Align.RIGHT, bold);
                break;
            default:
                head(c, "À surveiller", true);
                String[] alerts = d.alerts();
                if (alerts.length == 0) right(c, d.has(HudData.WEATHER) ? "Rien à signaler" : "–", 300, 64, 17, 0xFFEAFAFF);
                for (int i = 0; i < alerts.length && i < 4; i++) {
                    String[] parts = alerts[i].split(":", 2);
                    float y = 60 + i * 30;
                    fill(c, ORANGE, 0, y - 11, 8, y - 5, 0, y + 1);
                    left(c, parts[0], 18, y, 15, 0xFFEAFAFF);
                    if (parts.length > 1) text(c, parts[1], 300, y, 15, ORANGE, Paint.Align.RIGHT, bold);
                    rect(c, 18, y + 9, 282, 1, 0x2996C8DC);
                }
        }
    }

    private static float sun(float hour, float noon, float rise) {
        return (float) (Math.cos((hour - noon) / 24 * Math.PI * 2) - Math.cos((rise - noon) / 24 * Math.PI * 2)) * 17;
    }

    private void refreshPanels(float s) {
        int version = state.dataVersion;
        long now = System.currentTimeMillis(), m = now / 60000;
        if (m == minute && version == panelVersion && panels[0] != null) return;
        if (m != minute) { Date d = new Date(now); time = clock.format(d); date = day.format(d); }
        minute = m;
        panelVersion = version;
        HudData data = state.data;
        int pw = Math.round(PW * s), ph = Math.round(PH * s);
        for (int i = 0; i < 6; i++) {
            if (panels[i] == null || panels[i].getWidth() != pw) panels[i] = Bitmap.createBitmap(pw, ph, Bitmap.Config.ARGB_8888);
            else panels[i].eraseColor(0);
            Canvas c = new Canvas(panels[i]);
            c.scale(s, s);
            c.translate(18, 6);
            panel(c, i, data);
        }
    }

    // ---- animation

    private void ease(String voice, float dt) {
        boolean thinking = "processing".equals(voice);
        int goal = thinking ? AMBER : "responding".equals(voice) ? ICE : CYAN;
        float k = Math.min(1, dt * 5);
        r += (Color.red(goal) - r) * k; g += (Color.green(goal) - g) * k; b += (Color.blue(goal) - b) * k;
        color = Color.rgb(Math.round(r), Math.round(g), Math.round(b));
        if (tint == null || color != tinted) { tint = new PorterDuffColorFilter(color, PorterDuff.Mode.SRC_IN); tinted = color; }
        level += ((state.reactive ? state.level : 0) - level) * Math.min(1, dt * 14);
        spin += dt * (thinking ? 109 : 12.6f + level * 52);
        String answer = state.answer;
        if (!answer.startsWith(said) || said.isEmpty()) shown = 0;
        said = answer;
        shown += dt * 3.4f;
        // La réponse reste à l'écran après la voix : tout montrer.
        if ("idle".equals(voice)) shown = 1e6f;
        for (int i = 0; i < 6; i++) hot[i] += (((state.topics >> i & 1) == 1 ? 1 : 0) - hot[i]) * k;
    }

    private void layer(Canvas c, Bitmap bitmap, float cx, float cy, float degrees, float scale, float opacity, boolean lit) {
        c.save();
        c.translate(cx, cy);
        c.rotate(degrees);
        float half = HudLayers.SIZE / 2 * scale;
        box.set(-half, -half, half, half);
        image.setAlpha(Math.round(255 * Math.min(1, opacity)));
        image.setColorFilter(lit ? tint : null);
        image.setXfermode(lit ? add : null);
        c.drawBitmap(bitmap, null, box, image);
        c.restore();
    }

    private void ring(Canvas c, float cx, float cy, long now, boolean thinking) {
        rayCount[0] = rayCount[1] = rayCount[2] = rayCount[3] = 0;
        double t = now;
        for (int i = 0; i < 180; i++) {
            float m = Math.abs(i - 90) / 90f;
            float w = thinking ? .5f + .5f * (float) Math.sin(i * .21 - t / 100) : (float) Math.abs(Math.sin(i * .7 + t / 170) * Math.sin(i * .23 - t / 240));
            float h = 3 + (thinking ? 15 * w : level * 30 * w * (.4f + .6f * m));
            double a = i * Math.PI / 90 - Math.PI / 2;
            float x = (float) Math.cos(a), y = (float) Math.sin(a);
            int k = Math.min(3, (int) (w * 4)), n = rayCount[k];
            float[] p = rays[k];
            p[n] = cx + x * 167; p[n + 1] = cy + y * 167; p[n + 2] = cx + x * (167 + h); p[n + 3] = cy + y * (167 + h);
            rayCount[k] = n + 4;
        }
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1.8f);
        for (int k = 0; k < 4; k++) if (rayCount[k] > 0) { paint.setColor(alpha(color, .4f + k * .2f)); c.drawLines(rays[k], 0, rayCount[k], paint); }
    }

    private void centre(Canvas c, float cx, float cy, long now, float radius) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(WHITE);
        paint.setShader(new RadialGradient(cx, cy, radius, alpha(color, .16f + level * .35f), 0xE600080C, Shader.TileMode.CLAMP));
        c.drawCircle(cx, cy, radius, paint);
        paint.setShader(null);
        path.reset();
        for (int i = 0; i < 120; i++) {
            double a = i * Math.PI / 60;
            float q = radius * (.925f + level * .0875f * (float) Math.sin(a * 9 + now / 110.0) + level * .05f * (float) Math.sin(a * 17 - now / 80.0));
            float x = cx + (float) Math.cos(a) * q, y = cy + (float) Math.sin(a) * q;
            if (i == 0) path.moveTo(x, y); else path.lineTo(x, y);
        }
        path.close();
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1.6f);
        paint.setColor(color);
        c.drawPath(path, paint);
    }

    private void wrap(String text, float size, float width) {
        if (text.equals(wrapped) && size == wrappedSize) return;
        wrapped = text;
        wrappedSize = size;
        lines.clear();
        paint.setTypeface(medium);
        paint.setTextSize(size);
        String current = "";
        for (String word : text.split(" ")) {
            String next = current.isEmpty() ? word : current + " " + word;
            if (!current.isEmpty() && paint.measureText(next) > width) { lines.add(current); current = word; } else current = next;
        }
        if (!current.isEmpty()) lines.add(current);
    }

    /** La réponse, mot par mot. Une longue réponse défile : on voit toujours les mots en train d'être dits. */
    private void answer(Canvas c, String text, float cx, float top, float size, float width, int rows, Paint.Align align) {
        wrap(text, size, width);
        int word = 0, first = 0, reached = 0;
        for (int i = 0; i < lines.size(); i++) { if (word < shown) reached = i; word += words(lines.get(i)); }
        if (reached >= rows) first = reached - rows + 1;
        word = 0;
        for (int i = 0; i < lines.size() && i < first + rows; i++) {
            String line = lines.get(i);
            int count = words(line);
            if (i >= first) {
                paint.setTypeface(medium);
                paint.setTextSize(size);
                float x = align == Paint.Align.CENTER ? cx - paint.measureText(line) / 2 : cx, y = top + (i - first) * size * 1.26f;
                if (shown >= word + count) left(c, line, x, y, size, 0xFFF0FCFF);
                else if (shown > word) {
                    String[] parts = line.split(" ");
                    for (int j = 0; j < parts.length && word + j < shown; j++) {
                        left(c, parts[j], x, y, size, alpha(0xFFF0FCFF, shown - word - j));
                        x += paint.measureText(parts[j] + " ");
                    }
                }
            }
            word += count;
        }
    }

    private static int words(String line) { int n = 1; for (int i = 0; i < line.length(); i++) if (line.charAt(i) == ' ') n++; return n; }

    private String label(String voice) {
        switch (voice) {
            case "listening": return "Écoute";
            case "processing": return "Réflexion";
            case "responding": return "Réponse";
            default: return state.answer.isEmpty() ? "Prêt" : "Réponse";
        }
    }

    @Override protected void onDraw(Canvas c) {
        long now = SystemClock.uptimeMillis();
        float dt = last == 0 ? 0 : Math.min(.05f, (now - last) / 1000f);
        last = now;
        String voice = state.voice;
        ease(voice, dt);
        if (docked) docked(c, now, voice); else full(c, now, voice);
        postInvalidateOnAnimation();
    }

    private void full(Canvas c, long now, String voice) {
        final int width = getWidth(), height = getHeight();
        if (width < 2 || height < 2) return;
        final float s = Math.min(width / W, height / H);
        float w = width / s, h = height / s, extra = h - H;
        final float cx = w / 2, cy = 318 + extra * .42f;
        float ox = (w - W) / 2;
        boolean thinking = "processing".equals(voice);
        HudLayers l = layers;
        if (l == null || l.width != width || l.height != height) l = layers = cache != null && cache.width == width && cache.height == height ? cache : null;
        c.drawColor(alpha(0xFF000000, state.background));
        if (l == null) build(width, height, s, cx, cy);
        refreshPanels(Math.min(s, 1.5f));
        if (l != null && state.background >= 1) { image.setColorFilter(null); image.setXfermode(null); image.setAlpha(255); c.drawBitmap(l.back, 0, 0, image); }
        c.save();
        c.scale(s, s);

        // liaisons des relevés vers le réacteur
        for (int i = 0; i < 6; i++) {
            boolean onLeft = i < 3;
            int j = i % 3;
            float x = ox + (onLeft ? 34 : 946), y = (j == 0 ? 46 : j == 1 ? 274 : 506) + extra * (.25f + j * .17f);
            float d = onLeft ? 1 : -1, sx = onLeft ? x + 300 : x, sy = y + 14, angle = (onLeft ? (float) Math.PI : 0) + d * (j == 0 ? .66f : j == 1 ? .02f : -.66f);
            float ex = cx + (float) Math.cos(angle) * 270, ey = cy + (float) Math.sin(angle) * 270, bend = sx + d * (j == 2 ? 40 : 16);
            line(c, alpha(0xFF96CDE1, .22f + .2f * hot[i]), 1, sx, sy, bend, sy, ex, ey);
            if (hot[i] > .03f) {
                paint.setShader(new LinearGradient(onLeft ? x - 34 : x + 334, 0, onLeft ? x + 300 : x, 0, alpha(CYAN, .22f * hot[i]), alpha(CYAN, 0), Shader.TileMode.CLAMP));
                rect(c, x - 34, y - 6, 368, 206, WHITE);
                paint.setShader(null);
                paint.setPathEffect(new DashPathEffect(new float[] {22, 16}, -(now / 22f) % 38));
                line(c, alpha(color, .3f * hot[i]), 6, sx, sy, bend, sy, ex, ey);
                line(c, alpha(color, hot[i]), 2.2f, sx, sy, bend, sy, ex, ey);
                paint.setPathEffect(null);
            }
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(hot[i] > .4f ? WHITE : 0xB3AAD7E8);
            c.drawCircle(ex, ey, 3, paint);
            // Quand Jarvis parle d'un relevé, les autres s'effacent un peu.
            float most = 0;
            for (float one : hot) most = Math.max(most, one);
            image.setColorFilter(null);
            image.setXfermode(null);
            image.setAlpha(Math.round(255 * (.92f - .24f * most + .32f * hot[i] * most)));
            box.set(x - 18, y - 6, x - 18 + PW, y - 6 + PH);
            c.drawBitmap(panels[i], null, box, image);
        }

        if (l != null) {
            layer(c, l.glow, cx, cy, 0, 1 + level * .08f, .75f + level * .25f, true);
            layer(c, l.wire, cx, cy, -spin * .35f, 1, 1, false);
            layer(c, l.metal, cx, cy, spin * .16f, 1, 1, false);
            layer(c, l.arcs, cx, cy, -spin * .7f, 1, 1, true);
            ring(c, cx, cy, now, thinking);
            float swell = 1 + level * .035f;
            layer(c, l.halo, cx, cy, spin * .4f, swell, .9f + level * .1f, true);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(3);
            paint.setColor(0xE6FFFFFF);
            c.drawCircle(cx, cy, 134 * swell, paint);
            layer(c, l.inner, cx, cy, -spin * 1.3f, 1, 1, false);
            layer(c, l.inner, cx, cy, spin * .9f, .8f, .45f, false);
        } else {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(8);
            paint.setColor(color);
            c.drawCircle(cx, cy, 134, paint);
        }
        centre(c, cx, cy, now, 80);
        middle(c, time, cx, cy + 8, 42, WHITE);
        middle(c, label(voice), cx, cy + 32, 16, color);
        middle(c, date, cx, 17, 15, 0xFFCFEAF4);

        // échange
        float base = h - H, tone = state.textScale;
        path.reset();
        for (int x = -250; x <= 250; x += 5) {
            float y = 622 + base * .9f + (float) (Math.sin(x * .09 + now / 90.0) * Math.sin(x * .031 - now / 210.0)) * level * 15 * (1 - Math.abs(x) / 250f);
            if (x == -250) path.moveTo(cx + x, y); else path.lineTo(cx + x, y);
        }
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1.4f);
        paint.setColor(alpha(color, .7f));
        c.drawPath(path, paint);
        String command = state.command, reply = state.answer;
        if (reply.isEmpty()) {
            if (command.isEmpty()) middle(c, "listening".equals(voice) ? "Je t'écoute" : thinking ? "Un instant" : "", cx, 668 + base, 25, SOFT);
            else {
                wrap(command, 23 * tone, 560);
                for (int i = 0; i < lines.size() && i < 2; i++) middle(c, lines.get(i), cx, 660 + base + i * 29 * tone, 23 * tone, WHITE);
            }
        } else {
            boolean longer = reply.length() > 95;
            if (!command.isEmpty()) middle(c, shorten(command, 16, 540), cx, 648 + base, 16, 0xFF8FB0BD);
            answer(c, reply, cx, 680 + base - (longer ? 4 : 0), (longer ? 19 : 23) * tone, 560, tone > 1.2f ? 2 : longer ? 3 : 2, Paint.Align.CENTER);
        }
        c.restore();
    }

    private String shorten(String text, float size, float width) {
        paint.setTypeface(medium);
        paint.setTextSize(size);
        if (paint.measureText(text) <= width) return text;
        while (text.length() > 1 && paint.measureText(text + "…") > width) text = text.substring(0, text.length() - 1);
        return text.trim() + "…";
    }

    /** Prépare les calques hors du fil d'affichage. En attendant, un simple anneau suit la voix. */
    private void build(final int width, final int height, final float s, final float cx, final float cy) {
        if (building) return;
        building = true;
        Thread worker = new Thread(new Runnable() { @Override public void run() {
            try {
                HudLayers made = new HudLayers(width, height, s, cx, cy);
                cache = made;
                layers = made;
            } catch (OutOfMemoryError full) {
                // L'anneau simple reste à l'écran.
                return;
            }
            building = false;
        } }, "hud-layers");
        worker.setPriority(Thread.MIN_PRIORITY + 2);
        worker.start();
    }

    static void release() { cache = null; }

    /** Mode ancré : une petite bulle en bas, le tableau de bord reste visible. */
    private void docked(Canvas c, long now, String voice) {
        c.save();
        c.scale(density, density);
        float w = getWidth() / density, h = getHeight() / density;
        box.set(1, 1, w - 1, h - 1);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xF2060C10);
        c.drawRoundRect(box, 14, 14, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1);
        paint.setColor(alpha(color, .6f));
        c.drawRoundRect(box, 14, 14, paint);
        float cx = 54, cy = h / 2;
        for (int i = 3; i >= 0; i--) {
            paint.setStrokeWidth(3 + i * 4);
            paint.setColor(alpha(color, i == 0 ? 1 : (.3f + .4f * level) / i));
            c.drawCircle(cx, cy, 27 * (1 + level * .08f), paint);
        }
        box.set(cx - 38, cy - 38, cx + 38, cy + 38);
        paint.setStrokeWidth(3);
        paint.setColor(alpha(color, .8f));
        for (int i = 0; i < 3; i++) c.drawArc(box, spin * 1.4f + i * 120, 62, false, paint);
        centre(c, cx, cy, now, 20);
        String command = state.command, reply = state.answer;
        left(c, reply.isEmpty() || command.isEmpty() ? label(voice) : shorten(command, 14, w - 130), 110, 30, 14, SOFT);
        float size = 17 * Math.min(1.3f, state.textScale);
        if (reply.isEmpty()) left(c, shorten(command.isEmpty() ? "Je t'écoute" : command, size, w - 130), 110, 56, size, WHITE);
        else answer(c, reply, 110, 55, size, w - 130, 2, Paint.Align.LEFT);
        c.restore();
    }
}
