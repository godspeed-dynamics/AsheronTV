package tv.rigel.home;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.*;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;

/** One plate with its top right corner cut off: an app, an input or an action. */
final class Tile extends View {
    static final int PLATE = 0xf0181616, EDGE = 0xff2b2728, RED = 0xfff53d49, BONE = 0xffeceae2, GREY = 0xffaea8a9;
    static Typeface bold, medium;
    final String title;
    private String note;
    private Bitmap picture;
    private boolean banner, on, moving;
    private float glitch, d;
    private int seed;
    private final Path shape = new Path();
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG), edge = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint text = new TextPaint(Paint.ANTI_ALIAS_FLAG);

    Tile(Context c, String title, String note) {
        super(c);
        this.title = title; this.note = note; d = getResources().getDisplayMetrics().density;
        setFocusable(true); setFocusableInTouchMode(true); setClickable(true);
        setContentDescription(note == null ? title : title + ", " + note);
        edge.setStyle(Paint.Style.STROKE);
    }

    void setPicture(Bitmap b, boolean isBanner) { picture = b; banner = isBanner; invalidate(); }
    void setOn(boolean lit) { on = lit; invalidate(); }
    void setMoving(boolean m) { moving = m; invalidate(); }

    @Override public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo i) {
        super.onInitializeAccessibilityNodeInfo(i); i.setClassName("android.widget.Button");
    }

    @Override protected void onFocusChanged(boolean has, int dir, Rect r) {
        super.onFocusChanged(has, dir, r);
        animate().scaleX(has ? 1.07f : 1).scaleY(has ? 1.07f : 1).setDuration(130).start();
        setZ(has ? 1 : 0); invalidate();
    }

    /** A short tear, like a click on the desktop; then does the job. */
    void tear(Runnable then) {
        seed = (int) System.nanoTime();
        ValueAnimator a = ValueAnimator.ofFloat(1, 0); a.setDuration(140);
        a.addUpdateListener(v -> { glitch = (float) v.getAnimatedValue(); invalidate(); });
        a.start(); postDelayed(then, 110);
    }

    @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
        float cut = Math.min(14 * d, h * 0.28f);
        shape.reset(); shape.moveTo(0, 0); shape.lineTo(w - cut, 0); shape.lineTo(w, cut); shape.lineTo(w, h); shape.lineTo(0, h); shape.close();
    }

    @Override protected void onDraw(Canvas c) {
        if (glitch <= 0.02f) { plate(c); return; }
        int h = getHeight(), bands = 7; java.util.Random r = new java.util.Random(seed + (int) (glitch * 5));
        for (int i = 0; i < bands; i++) {
            float x = r.nextInt(3) == 0 ? 0 : (r.nextFloat() - 0.5f) * 44 * d * glitch;
            c.save(); c.clipRect(-40 * d, h * i / (float) bands, getWidth() + 40 * d, h * (i + 1) / (float) bands); c.translate(x, 0); plate(c); c.restore();
        }
    }

    private void plate(Canvas c) {
        int w = getWidth(), h = getHeight(); boolean f = isFocused();
        fill.setShader(null); fill.setColor(PLATE); c.drawPath(shape, fill);
        if (picture != null && banner) {      // fills the plate, middle part if the shape differs
            float s = Math.max(w / (float) picture.getWidth(), h / (float) picture.getHeight());
            Matrix m = new Matrix(); m.setScale(s, s); m.postTranslate((w - picture.getWidth() * s) / 2, (h - picture.getHeight() * s) / 2);
            BitmapShader b = new BitmapShader(picture, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP); b.setLocalMatrix(m);
            fill.setColor(0xffffffff); fill.setShader(b); c.drawPath(shape, fill); fill.setShader(null);
        } else {
            float pad = 14 * d, x = pad;
            if (picture != null) {
                float s = h * 0.48f; c.drawBitmap(picture, null, new RectF(x, (h - s) / 2, x + s, (h + s) / 2), fill); x += s + 10 * d;
            } else if (on) { fill.setColor(RED); c.drawRect(0, 0, 4 * d, h, fill); }
            text.setTypeface(bold); text.setTextSize(15 * d); text.setColor(BONE);
            float mid = h / 2f + 5.5f * d, room = w - x - pad * 0.7f;
            c.drawText(TextUtils.ellipsize(title, text, room, TextUtils.TruncateAt.END).toString(), x, note == null ? mid : mid - 8 * d, text);
            if (note != null) {
                text.setTypeface(medium); text.setTextSize(12 * d); text.setColor(GREY);
                c.drawText(TextUtils.ellipsize(note, text, room, TextUtils.TruncateAt.END).toString(), x, mid + 9 * d, text);
            }
        }
        edge.setColor(f ? moving ? BONE : RED : EDGE); edge.setStrokeWidth(f ? 3 * d : d); c.drawPath(shape, edge);
    }
}
