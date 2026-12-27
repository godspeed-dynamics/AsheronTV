package tv.rigel.home;

import android.content.Context;
import android.graphics.*;
import android.os.SystemClock;
import android.view.Choreographer;
import android.view.View;

/** The three rings of plates on top of the ring clock, and the A in the middle. */
final class Stage extends View implements Choreographer.FrameCallback {
    private static final long IDLE = 25000;      // ms without a key before everything starts to drift
    Wheel apps = new Wheel("Apps", 374, 522, 12), inputs = new Wheel("Inputs", 241, 350, 10);
    Wheel system = new Wheel("System", 101, 211, 6);
    final Wheel[] wheels = {apps, inputs, system};
    int active;
    boolean moving, drifting = true;
    private final Rings rings; private final Sounds sounds;
    private final int[] top = new int[3];      // the plate at the top of each ring, to hear the next one come
    private long last, touched = SystemClock.uptimeMillis(), tearAt; private int seed;
    private boolean running, odd;
    private final Windows windows = new Windows();
    private final Bitmap logo;
    static final float[] CUT = {0, 58, 80, 112, 128, 150, 200};             // where the bands of logo.svg meet (of 200)
    private static final float[] SLIP = {0.8f, -2.4f, 0.5f, 2.8f, -1.2f, 0.4f};     // how far each one lags when a ring turns
    private static final int SURGE = 520;                                          // ms the logo is torn
    private long surgeAt = -SURGE;
    private final Rect cut = new Rect();
    private static final float PACE = 0.5f, HOLD = 1.0f, REST = 1.17f;      // start-up: speed (smaller = slower), real seconds the name stands still, and where
    // start-up, in seconds at PACE 1: the A slams together, shrinks into the hub, the rings spin in around it
    private static final float LONG = 3.5f, HIT = 0.85f;
    private static final float[][] TEARS = {{HIT, 0.32f, 1}, {1.60f, 0.20f, 0.5f}, {2.80f, 0.30f, 0.8f}};      // when, how long, how hard
    private float intro = -1;                      // time into it, below 0 = not playing
    private long introAt, asked;
    private final Paint name = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ink = new Paint(Paint.FILTER_BITMAP_FLAG), dark = new Paint(Paint.FILTER_BITMAP_FLAG), glint = new Paint(Paint.FILTER_BITMAP_FLAG), red = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final RectF at = new RectF();
    private String shown = "";
    private final Runnable wake = this::go;

    Stage(Context c, Rings r, Sounds s) {
        super(c); rings = r; sounds = s; setSoundEffectsEnabled(false); setFocusable(true); setFocusableInTouchMode(true); setDefaultFocusHighlightEnabled(false);
        name.setTypeface(Tile.bold); name.setTextSize(54); name.setLetterSpacing(0.42f); name.setColor(Tile.BONE);
        BitmapFactory.Options o = new BitmapFactory.Options(); o.inScaled = false; logo = BitmapFactory.decodeResource(getResources(), R.drawable.logo, o);
        ink.setColorFilter(new PorterDuffColorFilter(0xfff0f0f0, PorterDuff.Mode.MULTIPLY));
        red.setColorFilter(new PorterDuffColorFilter(0xb0f5303c, PorterDuff.Mode.SRC_IN));
        dark.setColorFilter(new PorterDuffColorFilter(0xff000000, PorterDuff.Mode.SRC_IN)); glint.setColorFilter(new PorterDuffColorFilter(0xff5a5557, PorterDuff.Mode.SRC_IN));
    }

    /** As many places as there are apps, so that they fill the whole ring; from 13 apps on they change over at the bottom. */
    void fit(int n) { apps = wheels[0] = apps.divided(Math.max(4, Math.min(12, n))); }
    void fitInputs(int n) { inputs = wheels[1] = inputs.divided(Math.max(4, Math.min(10, n))); }
    void fitSystem(int n) { system = wheels[2] = system.divided(Math.max(6, Math.min(8, n))); }
    Wheel wheel() { return wheels[active]; }
    void start() { running = true; touched = SystemClock.uptimeMillis(); go(); }
    void stop() { running = false; Choreographer.getInstance().removeFrameCallback(this); removeCallbacks(wake); }
    /** A key was pressed or the content changed. */
    void touch() { touched = SystemClock.uptimeMillis(); go(); }
    private void go() {
        removeCallbacks(wake); last = 0; tell(); invalidate(); if (!running) return;
        Choreographer.getInstance().removeFrameCallback(this); Choreographer.getInstance().postFrameCallback(this);
    }

    boolean playing() { return intro >= 0; }
    void intro() { android.util.Log.i("RigelHome", "start-up"); intro = 0; introAt = 0; asked = SystemClock.uptimeMillis(); act(0); go(); }
    void skip() { if (intro >= 0) { android.util.Log.i("RigelHome", "start-up skipped at " + intro); intro = -1; act(LONG); touch(); } }
    /** Starts once the pictures are there, so that nothing pops in later. */
    private void play(long ms) {
        touched = ms;
        if (introAt == 0) { if (ms - asked > 2500 || ms - asked > 350 && apps.ready()) introAt = ms; else return; }
        float was = intro; intro = (ms - introAt) / 1000f * PACE; if (intro > REST) intro = Math.max(REST, intro - HOLD * PACE);
        if (was < HIT && intro >= HIT) rings.kick(1.3f);
        if (was < 1.6f && intro >= 1.6f) rings.kick(1.3f);
        if (was < 2.8f && intro >= 2.8f) { surgeAt = ms; rings.kick(0.8f); }
        if (intro >= LONG) intro = -1;
        act(intro < 0 ? LONG : intro);
    }
    /** Puts everything where it belongs at a moment of the start-up. */
    private void act(float t) {
        enter(system, t, 1.25f, 2.35f, -300); enter(inputs, t, 1.45f, 2.65f, 330); enter(apps, t, 1.65f, 3.0f, -390);
        float torn = torn(t); rings.intro(t >= LONG ? 1 : part(t, 1.0f, 2.7f), torn, (int) (t / PACE / 0.06f) % 97);
        rings.follow(apps.angle(), inputs.angle(), system.angle());
    }
    private static void enter(Wheel w, float t, float a, float b, float spin) { float x = part(t, a, b), y = 1 - x; w.enter = spin * y * y * y; w.shown = Math.min(1, x * 1.7f); }
    private static float part(float t, float a, float b) { return Math.max(0, Math.min(1, (t - a) / (b - a))); }
    private static float torn(float t) { for (float[] k : TEARS) if (t >= k[0] && t < k[0] + k[1]) return k[2] * (1 - (t - k[0]) / k[1]); return 0; }

    void clock(java.util.Date now, boolean offline) { windows.set(now, offline); invalidate(); }
    /** The bands of the A snap out of place and back. */
    void surge() { surgeAt = SystemClock.uptimeMillis(); go(); }

    void tear(Runnable then) { surgeAt = SystemClock.uptimeMillis(); tearAt = SystemClock.uptimeMillis(); seed = (int) tearAt; touch(); postDelayed(then, 230); }

    @Override public void doFrame(long now) {
        if (!running) return;
        long ms = SystemClock.uptimeMillis(); boolean idle = drifting && !moving && ms - touched > IDLE;
        Choreographer.getInstance().postFrameCallback(this);
        if (idle && (odd = !odd)) return;                 // drifting: every second refresh is enough
        float t = last == 0 ? 0.016f : Math.min(0.1f, (now - last) / 1e9f); last = now;
        if (intro >= 0) play(ms);
        boolean busy = intro >= 0 || ms - tearAt < 200 || ms - surgeAt < SURGE + 50;
        for (int i = 0; i < 3; i++) busy |= wheels[i].run(t, idle ? rings.drift[i + 1] : 0);
        rings.follow(apps.angle(), inputs.angle(), system.angle());
        listen(); invalidate();
        if (!busy) { Choreographer.getInstance().removeFrameCallback(this); if (drifting && !moving) postDelayed(wake, Math.max(50, IDLE - (ms - touched) + 50)); }
    }

    private void listen() {
        for (int i = 0; i < 3; i++) { int n = wheels[i].nearest(); if (n != top[i]) { top[i] = n; if (wheels[i].speed() != 0) sounds.notch(i, n); } }      // speed 0: only the content changed
    }

    /** The name is not on the screen, but screen readers still say it. */
    private void tell() {
        Wheel.Item i = wheel().chosen(); String s = i == null ? "" : i.name; if (s.equals(shown)) return;
        shown = s; setContentDescription(s + ", " + wheel().title); announceForAccessibility(getContentDescription());
    }

    private void logo(Canvas c, float cx, float cy) {
        float turn = 0; for (Wheel w : wheels) turn += w.speed(); turn = Math.max(-9, Math.min(9, turn));
        long since = SystemClock.uptimeMillis() - surgeAt; float g = since < SURGE ? 1 - since / (float) SURGE : 0;
        boolean start = intro >= 0 && intro < HIT; if (start) g = 0.75f; else if (intro >= HIT && intro < HIT + 0.3f) g = 1 - (intro - HIT) / 0.3f;
        java.util.Random r = g > 0 ? new java.util.Random(surgeAt * 31 + (intro >= 0 ? (long) (intro / PACE / 0.06f) : since / 52)) : null;      // a new tear every 52 ms: jumps, no gliding
        for (int i = 0; i < SLIP.length; i++) {
            float x = turn * SLIP[i];
            if (start) { float in = 1 - part(intro, 0.05f + i * 0.07f, 0.33f + i * 0.07f); if (in >= 1) continue; x += in * in * in * (i % 2 == 0 ? -420 : 420); }      // slams in from the sides
            if (r != null) {
                float jump = r.nextFloat() * 2 - 1; boolean out = r.nextFloat() < 0.35f + 0.6f * g;
                if (out) x += Math.signum(jump) * (12 + 62 * Math.abs(jump)) * (0.35f + 0.65f * g);
                if (out && r.nextFloat() < 0.5f * g) band(c, i, cx - x * 0.7f, cy, red);      // an echo on the other side
            }
            band(c, i, cx + x - 1.6f, cy - 1.6f, dark); band(c, i, cx + x + 1.3f, cy + 1.3f, glint); band(c, i, cx + x, cy, ink);      // inlaid: light comes from the top left
        }
    }
    private void band(Canvas c, int i, float x, float y, Paint p) {
        float w = logo.getWidth(), k = w / 200, s = 140 / 200f; cut.set(0, Math.round(CUT[i] * k), (int) w, Math.round(CUT[i + 1] * k));
        at.set(x - 70, y - 70 + cut.top / k * s, x + 70, y - 70 + cut.bottom / k * s); c.drawBitmap(logo, cut, at, p);
    }

    @Override protected void onDraw(Canvas c) {
        float s = getWidth() / 1920f; c.save(); c.scale(s, s); float cx = 960, cy = getHeight() / s / 2;
        float tear = Math.max(0, 1 - (SystemClock.uptimeMillis() - tearAt) / 150f);
        float torn = intro < 0 ? 0 : torn(intro);
        if (torn > 0) {      // the picture tears into strips
            java.util.Random r = new java.util.Random((int) (intro / PACE / 0.06f) * 7919L); int n = 9; float h = 1080f / n;
            for (int i = 0; i < n; i++) { c.save(); c.clipRect(0, i * h, 1920, (i + 1) * h); if (r.nextFloat() < 0.65f) c.translate((r.nextFloat() - 0.5f) * 420 * torn, 0); all(c, cx, cy, tear); c.restore(); }
        } else all(c, cx, cy, tear);
        c.restore();
    }

    private void all(Canvas c, float cx, float cy, float tear) {
        windows.draw(c, cx, cy, intro < 0 ? 1 : part(intro, 2.55f, 2.85f));
        for (int i = 0; i < 3; i++) if (i != active) wheels[i].draw(c, cx, cy, false, 0, 0, false);
        wheels[active].draw(c, cx, cy, true, tear, seed, moving);
        if (intro < 0) { logo(c, cx, cy); return; }
        float x = part(intro, 1.15f, 1.75f), k = 1 + 2.6f * (1 - x * x * (3 - 2 * x));      // big at first, then it drops into the hub
        c.save(); c.scale(k, k, cx, cy); logo(c, cx, cy); c.restore();
        int letters = Math.round(9 * part(intro, 0.45f, 0.85f)); float gone = part(intro, 1.18f, 1.30f);
        if (letters > 0 && gone < 1) { name.setAlpha(Math.round(255 * (1 - gone))); String s = "ASHERONTV"; c.drawText(s, 0, letters, cx - (name.measureText(s) - 54 * 0.42f) / 2, cy + 300, name); }
    }
}
