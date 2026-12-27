package tv.rigel.home;

import java.util.*;

/** The little war in the outermost ring: two small ships fly round it clockwise, half a ring apart or so, each with its own enemies. It plays itself. No Android in here.
    Places are an angle (clockwise from the right) and a height above the middle of the track; lengths are pixels of a 1920x1080 screen. */
final class Chase {
    static final float R = 842, HALF = 72, V = 236;            // middle of the track, half its width, speed of the ships
    static final int RAIDER = 0, GUNSHIP = 1, HEADON = 2, ROCK = 3;
    static final class Foe { int kind, hp; float gap, goal, o, base, amp, w, t, hit, cool, spin; }      // gap: how far ahead of the ship
    static final class Shot { float a, o, v, life; boolean ours; }
    static final class Bit { float a, o, va, vo, life, full; int color, size; }
    static final class Ship { float a, o, vo, lag, safe, dead, cool, wait = 1; int hp = 3, wave; final List<Foe> foes = new ArrayList<>(); final List<Shot> shots = new ArrayList<>(); float at() { return a - lag / R; } }
    final Ship[] ships = {new Ship(), new Ship()}; final List<Bit> bits = new ArrayList<>(); float time; int kills, losses;
    /** What there was to hear in the last step: which sound (as in Game) and at what angle. */
    final List<float[]> heard = new ArrayList<>(); private void hear(int sound, float a) { heard.add(new float[] {sound, a}); }
    private final Random r;

    Chase(long seed) { r = new Random(seed); for (int i = 0; i < 2; i++) { ships[i].a = i * 2.2f + 2.4f; ships[i].lag = 500; ships[i].wave = i * 2; } }
    private float any(float a, float b) { return a + (b - a) * r.nextFloat(); }

    void step(float t) {
        heard.clear(); time += t; for (Ship s : ships) step(s, t);
        for (Iterator<Bit> i = bits.iterator(); i.hasNext(); ) { Bit b = i.next(); b.life -= t; b.a += b.va * t / R; b.o += b.vo * t; float slow = (float) Math.exp(-t * 1.8f); b.va *= slow; b.vo *= slow; if (b.life <= 0) i.remove(); }
    }

    private void step(Ship s, float t) {
        s.a = (s.a + V * t / R) % 6.2831853f; s.lag *= (float) Math.exp(-t * 1.6f); s.safe -= t; s.cool -= t; boolean up = s.dead <= 0;
        if (!up && (s.dead -= t) <= 0) { s.hp = 3; s.lag = 800; s.o = 0; s.safe = 2.5f; }
        if (s.foes.isEmpty() && (s.wait -= t) <= 0) wave(s);
        Foe aim = null; float want = 24 * (float) Math.sin(time * 0.9f + s.a);
        for (Iterator<Foe> i = s.foes.iterator(); i.hasNext(); ) {
            Foe f = i.next(); f.t += t; f.hit -= t; f.cool -= t;
            if (f.kind == HEADON) f.gap -= 400 * t; else if (f.kind == ROCK) f.gap -= V * 0.9f * t; else if (!up) f.gap += 330 * t; else f.gap += (f.goal - f.gap) * 1.1f * t;      // with nobody behind them they get away
            f.o = Math.max(-46, Math.min(46, f.base + f.amp * (float) Math.sin(f.t * f.w)));
            if (f.gap < -900 || f.gap > 1700) { i.remove(); if (s.foes.isEmpty()) s.wait = 1.2f; continue; }
            float d = f.gap + s.lag; if (up && d > 60 && d < 640 && (aim == null || f.gap < aim.gap)) aim = f;
            if (f.kind != ROCK && up && f.cool <= 0 && d > 170 && d < 700) { f.cool = f.kind == GUNSHIP ? any(0.35f, 0.9f) : any(0.9f, 2.2f); Shot x = new Shot(); x.a = s.a + (f.gap - 34) / R; x.o = f.o; x.v = V - 600; x.life = 1.6f; s.shots.add(x); hear(Game.FOE, x.a); }
            if (up && s.safe <= 0 && Math.abs(d) < 62 && Math.abs(f.o - s.o) < 34) { hurt(s); f.hp = 0; }
            if (f.hp <= 0) { hear(f.kind == GUNSHIP ? Game.BOOM : f.kind == ROCK ? Game.STONE : Game.POP, s.a + f.gap / R); boom(s.a + f.gap / R, f.o, f.kind == GUNSHIP ? 46 : f.kind == ROCK ? 16 : 24, f.kind == ROCK, f.kind == ROCK ? 0 : f.kind == HEADON ? -60 : V * 0.6f); i.remove(); kills++; if (s.foes.isEmpty()) { s.wait = 1.2f; s.hp = 3; } }
        }
        if (aim != null) want = aim.o;
        if (up) {
            if (aim != null && s.cool <= 0 && Math.abs(aim.o - s.o) < 20) { s.cool = 0.30f; Shot x = new Shot(); x.a = s.at() + 50 / R; x.o = s.o; x.v = V + 780; x.life = 0.85f; x.ours = true; s.shots.add(x); hear(Game.SHOT, x.a); }
            for (Shot x : s.shots) if (!x.ours) { float d = (x.a - s.at()) * R; d = wrap(d); if (d > 0 && d < 95 && Math.abs(x.o - s.o) < 30) want = x.o > 0 ? x.o - 48 : x.o + 48; }      // gets out of the way
            for (Foe f : s.foes) if (f.kind >= HEADON) { float d = f.gap + s.lag; if (d > -60 && d < 190 && Math.abs(f.o - s.o) < 46) want = f.o > 0 ? f.o - 62 : f.o + 62; }
            s.vo += (Math.max(-150, Math.min(150, (want - s.o) * 5)) - s.vo) * Math.min(1, t * 9); s.o = Math.max(-46, Math.min(46, s.o + s.vo * t));
        }
        for (Iterator<Shot> i = s.shots.iterator(); i.hasNext(); ) {
            Shot x = i.next(); x.a += x.v * t / R; x.life -= t; boolean gone = x.life <= 0;
            if (x.ours) { for (Foe f : s.foes) if (!gone && Math.abs(wrap((x.a - s.a) * R - f.gap)) < (f.kind == GUNSHIP ? 46 : 32) && Math.abs(x.o - f.o) < 26) { gone = true; f.hp--; f.hit = 0.09f; spark(x.a, x.o); if (f.hp > 0) hear(Game.HIT, x.a); } }
            else if (up && s.safe <= 0 && Math.abs(wrap((x.a - s.at()) * R)) < 40 && Math.abs(x.o - s.o) < 17) { gone = true; spark(x.a, x.o); hurt(s); }
            if (gone) i.remove();
        }
    }
    /** Lengths along the track, the short way round. */
    private static float wrap(float d) { float all = 6.2831853f * R; d %= all; return d > all / 2 ? d - all : d < -all / 2 ? d + all : d; }

    private void hurt(Ship s) { if (--s.hp > 0) { s.safe = 0.9f; hear(Game.HIT, s.at()); return; } hear(Game.DIE, s.at()); boom(s.at(), s.o, 40, false, V * 0.7f); s.dead = 2.6f; losses++; }

    private void wave(Ship s) {
        int kind = new int[] {RAIDER, ROCK, HEADON, RAIDER, GUNSHIP}[s.wave++ % 5], n = kind == GUNSHIP ? 1 : kind == ROCK ? 6 : kind == HEADON ? 5 : 3 + r.nextInt(2); float phase = any(0, 6);
        for (int i = 0; i < n; i++) {
            Foe f = new Foe(); f.kind = kind; f.hp = kind == GUNSHIP ? 9 : kind == RAIDER ? 2 : 1; f.cool = any(0.8f, 2.5f); f.spin = any(-90, 90);
            if (kind == RAIDER) { f.goal = 250 + i * 105; f.gap = 1050 + i * 130; f.amp = 42; f.w = 1.9f; f.t = phase - i * 0.45f; }
            else if (kind == GUNSHIP) { f.goal = 390; f.gap = 1200; f.amp = 30; f.w = 0.9f; }
            else if (kind == HEADON) { f.gap = 1250 + Math.abs(i - 2) * 75 + (i > 2 ? 230 : 0); f.base = (i - 2) * 21; f.amp = 10; f.w = 2.5f; }
            else { f.gap = 950 + i * 120; f.base = any(-44, 44); f.t = any(0, 9); }
            s.foes.add(f);
        }
    }
    private void spark(float a, float o) { for (int i = 0; i < 4; i++) bit(a, o, any(-130, 130) + V / 2, any(-110, 110), any(0.12f, 0.3f), 4, Game.BONE); }
    private void boom(float a, float o, int n, boolean stone, float along) {
        for (int i = 0; i < n; i++) { double w = any(0, 6.283f); float v = any(20, 60 + n * 5); int k = r.nextInt(4); bit(a, o, along + v * (float) Math.cos(w), v * 0.62f * (float) Math.sin(w), any(0.35f, 1.1f), r.nextInt(3) == 0 ? 10 : 6, stone ? (k < 2 ? Game.G3 : Game.G2) : k == 0 ? Game.BONE : k == 1 ? Game.R2 : Game.R3); }
    }
    private void bit(float a, float o, float va, float vo, float life, int size, int color) { if (bits.size() > 160) return; Bit b = new Bit(); b.a = a; b.o = o; b.va = va; b.vo = vo; b.life = b.full = life; b.size = size; b.color = color; bits.add(b); }
}
