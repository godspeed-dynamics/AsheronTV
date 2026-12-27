package tv.rigel.home;

import android.graphics.*;
import java.util.*;

/** One ring of plates. The chosen plate stands at the top; the ring turns to bring it there. All sizes in pixels of a 1920x1080 screen. */
final class Wheel {
    static final class Item { String key, name; boolean lit; Bitmap plate; Runnable open, menu; }
    final String title;
    final float r0, r1, step;       // inner and outer edge, degrees from one plate to the next
    final int slots;
    private List<Item> items = new ArrayList<>();
    private int target;             // counts on past the end, so that the ring never has to run back
    private float pos, speed;       // in plates
    private float loose;            // degrees it has drifted while nobody was there
    float enter, shown = 1;         // start-up: degrees still to spin, part of the plates that is there
    private final Bitmap frame, moveFrame;
    private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);

    Wheel(String title, float r0, float r1, int slots) {
        this.title = title; this.r0 = r0; this.r1 = r1; this.slots = slots; step = 360f / slots;
        frame = Plates.frame(this, Tile.RED); moveFrame = Plates.frame(this, Tile.BONE);
    }

    /** The same ring divided into n places. A new object, because plates are painted on another thread. */
    Wheel divided(int n) {
        if (n == slots) return this;
        Wheel w = new Wheel(title, r0, r1, n); w.items = items; w.target = Math.min(at(target), Math.max(0, items.size() - 1)); w.pos = w.target; w.loose = loose; w.enter = enter; w.shown = shown; return w;
    }

    /** Darker, not see-through: the ring underneath must not show. */
    private static final ColorFilter[] SHADE = new ColorFilter[33];
    private void light(float l) {
        int i = Math.max(0, Math.min(32, Math.round(l * 32))), g = i * 255 / 32;
        if (SHADE[i] == null) SHADE[i] = new PorterDuffColorFilter(Color.rgb(g, g, g), PorterDuff.Mode.MULTIPLY);
        paint.setColorFilter(i == 32 ? null : SHADE[i]);
    }

    private int around() { return Math.max(slots, items.size()); }
    private int at(int i) { return Math.floorMod(i, around()); }
    Item chosen() { int i = at(target); return i < items.size() ? items.get(i) : null; }
    boolean ready() { for (Item i : items) if (i.plate == null) return false; return !items.isEmpty(); }
    boolean empty() { return items.isEmpty(); }

    /** New content; stays on the same item if it is still there. */
    void set(List<Item> l) {
        Item was = chosen(); int old = at(target); items = l; if (l.isEmpty()) return;
        int i = -1; for (int k = 0; was != null && k < l.size(); k++) if (l.get(k).key.equals(was.key)) i = k;
        target = i >= 0 ? i : was == null ? 0 : Math.min(old, l.size() - 1); pos = target; speed = 0;
    }

    void turn(int by) { if (items.size() < 2) return; do target += by; while (at(target) >= items.size()); }
    /** The first one at the top at once, for when nobody is looking. */
    void reset() { target = 0; pos = 0; speed = 0; }
    void first() { if (items.isEmpty()) return; int n = around(), i = at(target); target += i <= n / 2 ? -i : n - i; }

    /** Moves on by t seconds; true while it is still turning. */
    boolean run(float t, float drift) {
        if (drift != 0) loose = (loose + drift * t) % 360;
        else if (loose != 0) { if (loose > 180) loose -= 360; if (loose < -180) loose += 360; loose *= (float) Math.exp(-t * 7); if (Math.abs(loose) < 0.05f) loose = 0; }
        for (float left = t; left > 0; left -= 0.008f) {      // a spring with a slight overshoot
            float s = Math.min(left, 0.008f); speed += ((target - pos) * 210 - speed * 21) * s; pos += speed * s;
        }
        if (Math.abs(target - pos) < 0.002f && Math.abs(speed) < 0.02f) { pos = target; speed = 0; }
        return pos != target || loose != 0 || drift != 0;
    }
    float speed() { return speed; }
    int nearest() { return Math.round(pos); }      // the plate that is closest to the top
    float angle() { return (-pos * step + loose + enter) % 360; }

    void draw(Canvas c, float cx, float cy, boolean active, float glitch, int seed, boolean moving) {
        if (items.isEmpty() || shown <= 0) return;
        int from = (int) Math.ceil(pos - slots / 2f);      // more apps than places: they change over at the bottom
        for (int i = from; i < from + slots; i++) if (i != target) plate(c, cx, cy, i, active);
        if (Math.abs(target - pos) > slots / 2f) return;
        Item it = chosen(); if (it == null) return;
        float a = (target - pos) * step + loose + enter, mid = (r0 + r1) / 2;
        c.save(); c.rotate(a, cx, cy);
        if (active) c.scale(1.08f, 1.08f, cx, cy - mid);
        float x = cx - frame.getWidth() / 2f, y = cy - r1 - Plates.PAD;
        paint.setAlpha(255); light(active ? 1 : 0.7f);
        if (glitch > 0.02f && active) {
            Random r = new Random(seed + (int) (glitch * 5)); int bands = 7; float h = frame.getHeight() / (float) bands;
            for (int i = 0; i < bands; i++) {
                c.save(); c.clipRect(x - 80, y + i * h, x + frame.getWidth() + 80, y + (i + 1) * h); c.translate(r.nextInt(3) == 0 ? 0 : (r.nextFloat() - 0.5f) * 90 * glitch, 0);
                if (it.plate != null) c.drawBitmap(it.plate, cx - it.plate.getWidth() / 2f, y, paint); c.drawBitmap(frame, x, y, paint); c.restore();
            }
        } else {
            if (it.plate != null) c.drawBitmap(it.plate, cx - it.plate.getWidth() / 2f, y, paint);
            if (active) c.drawBitmap(moving ? moveFrame : frame, x, y, paint);
        }
        c.restore();
    }

    private void plate(Canvas c, float cx, float cy, int i, boolean active) {
        if (Math.floorMod(i - target, slots) >= shown * slots) return;
        int k = at(i); if (k >= items.size() || items.get(k).plate == null) return;
        float off = i - pos, a = off * step + loose + enter, down = (1 - (float) Math.cos(Math.toRadians(a))) / 2;      // 0 at the top, 1 at the bottom
        float light = (1 - 0.5f * down) * (active ? 0.86f : 0.66f);
        c.save(); c.rotate(a, cx, cy); light(light); paint.setAlpha(255);
        c.drawBitmap(items.get(k).plate, cx - items.get(k).plate.getWidth() / 2f, cy - r1 - Plates.PAD, paint); c.restore();
    }
}
