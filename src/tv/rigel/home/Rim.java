package tv.rigel.home;

import android.content.Context;
import android.graphics.*;
import android.os.SystemClock;
import android.view.Choreographer;
import android.view.View;
import java.util.Random;

/** Draws the little war (Chase) in the track of the outermost ring. The ring itself is in rings.frag. Sizes in pixels of a 1920x1080 screen. */
final class Rim extends View implements Choreographer.FrameCallback {
    private static final int DOT = 5, STARS = 150;      // screen pixels to one pixel of a ship
    private Chase war = new Chase(System.nanoTime()); private final Stage stage; private final Sounds sounds;
    private final Bitmap ship, raider, headon, gunship, rock;
    private final float[][] stars = new float[3][STARS / 3 * 2]; private final float[] points = new float[STARS / 3 * 2];      // angle, height
    private static final int[] SKY = {0xff3a3637, 0xff6a6466, 0xffb8b0ac}; private static final float[] FAR = {0.02f, 0.05f, 0.10f};      // radians a second
    private final Paint pic = new Paint(Paint.FILTER_BITMAP_FLAG), lit = new Paint(Paint.FILTER_BITMAP_FLAG), ink = new Paint();
    private boolean running, moving = true, odd; private long last, tearAt = -1000; private float x, y;

    Rim(Context c, Stage s, Sounds h) {
        super(c); stage = s; sounds = h; setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO); lit.setColorFilter(new PorterDuffColorFilter(Game.BONE, PorterDuff.Mode.SRC_IN));
        ship = big(Game.SHIP, false); raider = big(Game.SICKLE, true); headon = big(Game.SICKLE, false); gunship = big(Game.GUNSHIP, true); rock = big(Game.ROCK, false);
        Random r = new Random(7); for (float[] l : stars) for (int i = 0; i < l.length; i += 2) { l[i] = r.nextFloat() * 6.2832f; l[i + 1] = (r.nextFloat() * 2 - 1) * 68; }
    }
    /** Sharp pixels: made big here, so that turning them later only softens the edges. One empty pixel around it. */
    private static Bitmap big(String[] s, boolean flip) {
        int w = s[0].length(), h = s.length; Bitmap b = Bitmap.createBitmap((w + 2) * DOT, (h + 2) * DOT, Bitmap.Config.ARGB_8888); Canvas c = new Canvas(b); Paint p = new Paint();
        for (int j = 0; j < h; j++) for (int i = 0; i < w; i++) { int k = Game.color(s[j].charAt(flip ? w - 1 - i : i)); if (k == 0) continue; p.setColor(k); c.drawRect((i + 1) * DOT, (j + 1) * DOT, (i + 2) * DOT, (j + 2) * DOT, p); }
        return b;
    }

    void moving(boolean on) { moving = on; if (running) start(); }
    void start() { running = true; last = 0; Choreographer.getInstance().removeFrameCallback(this); Choreographer.getInstance().postFrameCallback(this); }
    void stop() { running = false; Choreographer.getInstance().removeFrameCallback(this); }
    void tear() { tearAt = SystemClock.uptimeMillis(); }

    @Override public void doFrame(long now) {
        if (!running) return;
        if (!moving) { invalidate(); return; }                              // "moving rings" is off: an empty, quiet track
        Choreographer.getInstance().postFrameCallback(this); if (odd = !odd) return;      // 30 a second, like the rings
        float t = last == 0 ? 0.033f : Math.min(0.1f, (now - last) / 1e9f); last = now;
        if (stage.playing()) return;                                        // they fly in when the start-up is over
        war.step(t); for (float[] h : war.heard) if (at(h[1], 0) && y > -20 && y < 1100) sounds.war((int) h[0], (x - 960) / 960);      // only what is on the screen, from its own side
        for (int k = 0; k < 3; k++) for (int i = 0; i < stars[k].length; i += 2) stars[k][i] = (stars[k][i] + 6.2832f - FAR[k] * t) % 6.2832f;
        invalidate();
    }

    /** Where that is on the screen; false = above or below it. */
    private boolean at(float a, float o) { y = 540 + (Chase.R + o) * (float) Math.sin(a); if (y < -60 || y > 1140) return false; x = 960 + (Chase.R + o) * (float) Math.cos(a); return true; }

    @Override protected void onDraw(Canvas c) {
        if (stage.playing()) return; float s = getWidth() / 1920f; c.scale(s, s); long since = SystemClock.uptimeMillis() - tearAt;
        if (since >= 220) { all(c); return; }
        Random r = new Random(tearAt + since / 50); for (int b = 0; b < 9; b++) { c.save(); c.clipRect(0, b * 120, 1920, b * 120 + 120); if (r.nextInt(3) > 0) c.translate((r.nextFloat() - 0.5f) * 140, 0); all(c); c.restore(); }
    }
    private void all(Canvas c) {
        ink.setStrokeCap(Paint.Cap.SQUARE);
        for (int k = 0; k < 3; k++) { int n = 0; for (int i = 0; i < stars[k].length; i += 2) if (at(stars[k][i], stars[k][i + 1])) { points[n++] = x; points[n++] = y; } ink.setColor(SKY[k]); ink.setStrokeWidth(k == 2 ? 4 : 3); c.drawPoints(points, 0, n, ink); }
        if (!moving) return;
        for (Chase.Ship p : war.ships) {
            ink.setStrokeCap(Paint.Cap.BUTT); ink.setStrokeWidth(5);
            for (Chase.Shot q : p.shots) if (at(q.a, q.o)) { float x0 = x, y0 = y, l = (q.ours ? 30 : 18) / Chase.R; at(q.a + l, q.o); ink.setColor(q.ours ? Game.BONE : Game.R3); c.drawLine(x0, y0, x, y, ink); }
            for (Chase.Foe f : p.foes) { Bitmap b = f.kind == Chase.RAIDER ? raider : f.kind == Chase.HEADON ? headon : f.kind == Chase.GUNSHIP ? gunship : rock; put(c, b, p.a + f.gap / Chase.R, f.o, f.kind == Chase.ROCK ? f.t * f.spin : 0, f.hit > 0 ? lit : pic); }
            if (p.dead > 0 || p.safe > 0 && (int) (war.time * 14) % 2 == 0) continue;
            float a = p.at(); if (at(a, p.o)) {      // engine
                float l = 14 + 12 * ((int) (war.time * 20) % 3) + Math.min(60, p.lag * 0.12f); ink.setStrokeWidth(8); ink.setColor(Game.R3); line(c, a - 58 / Chase.R, a - (58 + l) / Chase.R, p.o + 1); ink.setStrokeWidth(4); ink.setColor(Game.BONE); line(c, a - 58 / Chase.R, a - (58 + l * 0.5f) / Chase.R, p.o + 1);
            }
            put(c, ship, a, p.o, p.vo * -0.10f, pic);
        }
        for (Chase.Bit b : war.bits) if (Math.abs(b.o) < 70 && at(b.a, b.o)) { float h = b.life < b.full * 0.35f ? b.size / 4f : b.size / 2f; ink.setColor(b.color); c.drawRect(x - h, y - h, x + h, y + h, ink); }
    }
    private void line(Canvas c, float a, float b, float o) { at(a, o); float x0 = x, y0 = y; at(b, o); c.drawLine(x0, y0, x, y, ink); }
    private void put(Canvas c, Bitmap b, float a, float o, float more, Paint p) { if (!at(a, o)) return; c.save(); c.translate(x, y); c.rotate((float) Math.toDegrees(a) + 90 + more); c.drawBitmap(b, -b.getWidth() / 2f, -b.getHeight() / 2f, p); c.restore(); }
}
