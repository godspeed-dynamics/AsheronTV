package tv.rigel.home;

import android.graphics.*;
import android.text.TextPaint;
import android.text.TextUtils;

/** Draws the plates of a ring once, bent to its curve, as they look at the top of the ring. */
final class Plates {
    static final int PAD = 5;
    private static final float GAP = 7;      // pixels between two plates

    private static float half(Wheel w) { return (float) Math.toRadians(w.step / 2) - GAP / (w.r0 + w.r1); }
    private static int width(Wheel w) { return (int) Math.ceil(2 * w.r1 * Math.sin(half(w))) + 2 * PAD; }
    private static int height(Wheel w) { return (int) Math.ceil(w.r1 - w.r0 * Math.cos(half(w))) + 2 * PAD; }

    private static Path shape(Wheel w, float in) {
        float cx = width(w) / 2f, cy = w.r1 + PAD, deg = (float) Math.toDegrees(half(w)), a = w.r1 - in, b = w.r0 + in;
        float da = deg - (float) Math.toDegrees(in / a), db = deg - (float) Math.toDegrees(in / b);
        Path p = new Path(); p.arcTo(new RectF(cx - a, cy - a, cx + a, cy + a), -90 - da, 2 * da, true);
        p.arcTo(new RectF(cx - b, cy - b, cx + b, cy + b), -90 + db, -2 * db); p.close(); return p;
    }

    static Bitmap frame(Wheel w, int color) {
        Bitmap b = Bitmap.createBitmap(width(w), height(w), Bitmap.Config.ARGB_8888);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(6); p.setStrokeJoin(Paint.Join.ROUND); p.setColor(color);
        new Canvas(b).drawPath(shape(w, 2), p); return b;
    }

    /** Bends a flat picture into the plate's shape and gives it an edge. */
    private static Bitmap bend(Wheel w, Bitmap flat) {
        int nx = 24, ny = 4; float[] v = new float[(nx + 1) * (ny + 1) * 2]; float cx = width(w) / 2f, cy = w.r1 + PAD, h = half(w) * 1.02f;
        for (int y = 0, i = 0; y <= ny; y++) for (int x = 0; x <= nx; x++) {
            double a = (x / (double) nx * 2 - 1) * h; float r = w.r1 + 1 - (w.r1 - w.r0 + 2) * y / ny;
            v[i++] = cx + (float) Math.sin(a) * r; v[i++] = cy - (float) Math.cos(a) * r;
        }
        Bitmap out = Bitmap.createBitmap(width(w), height(w), Bitmap.Config.ARGB_8888); Canvas c = new Canvas(out);
        c.drawBitmapMesh(flat, nx, ny, v, 0, null, 0, new Paint(Paint.FILTER_BITMAP_FLAG));
        Paint cut = new Paint(Paint.ANTI_ALIAS_FLAG); cut.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.CLEAR));
        Path rest = shape(w, 0); rest.setFillType(Path.FillType.INVERSE_WINDING); c.drawPath(rest, cut);
        Paint e = new Paint(Paint.ANTI_ALIAS_FLAG); e.setStyle(Paint.Style.STROKE); e.setStrokeWidth(2); e.setColor(0x38ffffff); c.drawPath(shape(w, 1), e);
        flat.recycle(); return out;
    }

    private static Bitmap flat(Wheel w) {
        Bitmap b = Bitmap.createBitmap(Math.round(half(w) * (w.r0 + w.r1)), Math.round(w.r1 - w.r0), Bitmap.Config.ARGB_8888);
        b.eraseColor(0xff201e1f); return b;
    }

    /** picture: a banner (fills the plate) or an icon (gets the name under it). */
    static Bitmap app(Wheel w, Bitmap picture, boolean banner, String name) {
        Bitmap b = flat(w); Canvas c = new Canvas(b); Paint p = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG); int W = b.getWidth(), H = b.getHeight();
        if (banner) {
            float pw = picture.getWidth(), ph = picture.getHeight();
            float fill = Math.max(W / pw, H / ph), fit = Math.min(W / pw, H / ph), s = Math.min(fill, fit * 1.06f);      // cut off next to nothing: names go up to the edge
            Matrix m = new Matrix(); m.setScale(s, s); m.postTranslate((W - pw * s) / 2, (H - ph * s) / 2);
            Bitmap whole = picture.copy(Bitmap.Config.ARGB_8888, true); Canvas under = new Canvas(whole); under.drawColor(picture.getPixel(picture.getWidth() / 2, 2) | 0xff000000); under.drawBitmap(picture, 0, 0, null);
            BitmapShader sides = new BitmapShader(whole, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP); sides.setLocalMatrix(m);      // its edge runs on to the end of the plate: no seam
            p.setShader(sides); c.drawRect(0, 0, W, H, p); p.setShader(null); whole.recycle();
        } else {
            float s = H * 0.50f; c.drawBitmap(picture, null, new RectF((W - s) / 2, H * 0.12f, (W + s) / 2, H * 0.12f + s), p);
            words(c, name, W, H * 0.85f, 23, Tile.BONE);
        }
        return bend(w, b);
    }

    /** A switch: a red line while it is on, grey while it is off. */
    static Bitmap toggle(Wheel w, String name, boolean on) {
        Bitmap b = flat(w); Canvas c = new Canvas(b); int W = b.getWidth(), H = b.getHeight();
        words(c, name, W, H / 2f + 4, 28, on ? Tile.BONE : 0xff777173);
        Paint p = new Paint(); p.setColor(on ? Tile.RED : 0xff454142); c.drawRect(W * 0.3f, H - 30, W * 0.7f, H - 23, p); return bend(w, b);
    }

    static Bitmap text(Wheel w, String name, boolean lit) {
        Bitmap b = flat(w); Canvas c = new Canvas(b); int W = b.getWidth(), H = b.getHeight();
        words(c, name, W, H / 2f + 10, 28, Tile.BONE);
        if (lit) { Paint p = new Paint(); p.setColor(Tile.RED); c.drawRect(W * 0.3f, H - 20, W * 0.7f, H - 14, p); }
        return bend(w, b);
    }

    private static void words(Canvas c, String s, int width, float y, float size, int color) {
        TextPaint t = new TextPaint(Paint.ANTI_ALIAS_FLAG); t.setTypeface(Tile.bold); t.setTextAlign(Paint.Align.CENTER); t.setColor(color); t.setTextSize(size);
        float room = width - (width < 130 ? 16 : 26), w = t.measureText(s); if (w > room) t.setTextSize(Math.max(size * (width < 130 ? 0.7f : 0.78f), size * room / w));
        c.drawText(TextUtils.ellipsize(s, t, room, TextUtils.TruncateAt.END).toString(), width / 2f, y, t);
    }
}
