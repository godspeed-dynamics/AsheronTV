package tv.rigel.home;

import android.graphics.*;
import java.text.SimpleDateFormat;
import java.util.*;

/** Two windows cut into the big outer ring, like the date window of a watch: time at 9 o'clock, date at 3. The ring turns underneath. */
final class Windows {
    private static final float R0 = 541, R1 = 700, HALF = 14.5f;      // edges in pixels of a 1920x1080 screen; degrees up and down
    static final int W = 190, H = 370;
    Bitmap time, date;
    private String made = "";

    /** Draws them again if something changed. */
    void set(Date now, boolean offline) {
        String[] t = new SimpleDateFormat("h,mm,a", Locale.US).format(now).split(","), d = new SimpleDateFormat("EEE,d,MMM", Locale.US).format(now).toUpperCase(Locale.US).split(",");
        String key = String.join(" ", t) + String.join(" ", d) + offline; if (key.equals(made)) return; made = key;
        time = window(true); Canvas c = new Canvas(time);
        word(c, t[0], 158, 92, Tile.BONE, true); word(c, t[1], 240, 92, Tile.BONE, true); word(c, t[2], 284, 30, Tile.RED, true);
        date = window(false); c = new Canvas(date);
        word(c, d[0], 124, 36, Tile.GREY, true); word(c, d[1], 216, 92, Tile.BONE, true); word(c, d[2], 262, 36, Tile.GREY, true);
        if (offline) word(c, "OFFLINE", 296, 22, Tile.RED, true);
    }

    /** open: 0..1, they open from the middle like shutters. */
    void draw(Canvas c, float cx, float cy, float open) {
        if (time == null || open <= 0) return;
        c.save(); c.scale(1, open, cx, cy);
        float mid = (R0 + R1) / 2; c.drawBitmap(time, cx - mid - W / 2f, cy - H / 2f, null); c.drawBitmap(date, cx + mid - W / 2f, cy - H / 2f, null); c.restore();
    }

    private static Path shape(boolean left, float in) {
        float mid = (R0 + R1) / 2, cx = W / 2f + (left ? mid : -mid), cy = H / 2f, a = R1 - in, b = R0 + in, from = (left ? 180 : 0) - HALF, da = (float) Math.toDegrees(in / a), db = (float) Math.toDegrees(in / b);
        Path p = new Path(); p.arcTo(new RectF(cx - a, cy - a, cx + a, cy + a), from + da, 2 * (HALF - da), true);
        p.arcTo(new RectF(cx - b, cy - b, cx + b, cy + b), from + 2 * HALF - db, -2 * (HALF - db)); p.close(); return p;
    }

    /** A hole: dark floor, shadow falling in from the top left, light on the lower right lip, a red line on the side of the clock. */
    private static Bitmap window(boolean left) {
        Bitmap b = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888); Canvas c = new Canvas(b); Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        Path hole = shape(left, 0); p.setColor(0xff111010); c.drawPath(hole, p);
        c.save(); c.clipPath(shape(left, 1));
        p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(22); p.setColor(0xe0000000); p.setMaskFilter(new BlurMaskFilter(9, BlurMaskFilter.Blur.NORMAL));
        c.save(); c.translate(-4, -4); c.drawPath(hole, p); c.restore(); c.restore(); p.setMaskFilter(null);
        p.setStrokeWidth(2); p.setShader(new LinearGradient(0, 0, W, H, 0xff050505, 0xff4a4647, Shader.TileMode.CLAMP)); c.drawPath(shape(left, 1), p); p.setShader(null);
        float mid = (R0 + R1) / 2, cx = W / 2f + (left ? mid : -mid), cy = H / 2f, r = R0 + 9;
        p.setStrokeWidth(5); p.setColor(Tile.RED); c.drawArc(new RectF(cx - r, cy - r, cx + r, cy + r), (left ? 180 : 0) - 6, 12, false, p);
        return b;
    }

    private static void word(Canvas c, String s, float y, float size, int color, boolean bold) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); p.setTypeface(bold ? Tile.bold : Tile.medium); p.setTextAlign(Paint.Align.CENTER); p.setTextSize(size); p.setColor(color); c.drawText(s, W / 2f, y, p);
    }
}
