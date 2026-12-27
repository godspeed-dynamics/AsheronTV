package tv.rigel.home;

import java.util.*;

/** The arcade game, as from the 80s: 320x180 pixels, eight colours, 30 steps a second. As the screensaver it plays itself, and it can lose;
    with 'mine' set somebody plays it with the remote (Play).
    Title, then stages (waves, then the ring carrier) until the last ship is gone or stage 3 is done, then the title again. No Android in here. */
final class Game {
    static final int W = 320, H = 180;
    static final int K = 0xff000000, G1 = 0xff262324, G2 = 0xff565153, G3 = 0xff8c8684, BONE = 0xffeceae2, R1 = 0xff4a1216, R2 = 0xffa01c26, R3 = 0xfff53d49;
    final int[] px = new int[W * H];
    String clock = ""; int best; boolean newBest;
    private final int[] logo; private final int logoSize;      // the A in these colours, 0 = nothing there
    private final Random r;

    private static final int TITLE = 0, LAUNCH = 1, WAVES = 2, WARN = 3, BOSS = 4, CLEAR = 5, OVER = 6, END = 7;
    int state, stage; private int t, tick, score, lives, power, safe, dead, wave, next, shake, glitch, lx, ly, cool, flash; private float x, y, scroll; private boolean low;
    private int planetX, planetY, planetR;
    private static final class Foe { int kind, hp, t, seed, size, hit; float x, y, y0, vx, vy; }      // 0 sickle, 1 mine, 2 gunship, 3 rock, 4 turret
    private static final class Shot { float x, y, vx, vy; boolean ours, seen; int kind; }
    private static final class Bang { float x, y; int t, size; String text; }
    private static final class Bit { float x, y, vx, vy; int life, color; }
    private final List<Foe> foes = new ArrayList<>(); private final List<Shot> shots = new ArrayList<>(); private final List<Bang> bangs = new ArrayList<>(); private final List<Bit> bits = new ArrayList<>();
    private float px0, py0; private boolean prize; private float prizeX, prizeY;
    private float bx, by, turn; private int core, bossT; private final int[] outer = new int[8], inner = new int[5];
    private final float[][] stars = new float[70][3]; private final int[] land = new int[64];

    // ---- somebody at the controls. Ships fire by themselves: many remotes send only one key at a time, so nobody could steer and shoot. OK fires faster.

    static final int UP = 1, DOWN = 2, LEFT = 4, RIGHT = 8;
    boolean mine, paused; private int held, tapped; private boolean fire, go;
    void key(int side, boolean down) { if (down) { held |= side; tapped |= side; } else held &= ~side; }      // tapped: a press shorter than one step still counts
    void letGo() { held = tapped = 0; fire = false; }
    void ok() {
        if (paused) { paused = false; letGo(); }
        else if (state == TITLE) { if (t > 20 && !go) { go = true; hear(COIN); lives = 5; t = Math.max(t, 235); } }      // the title flies apart, then it starts
        else if (state == OVER && t > 40 || state == END && t > 160) to(TITLE);
        else fire = true;
    }
    boolean playing() { return state != TITLE && state != OVER && state != END; }
    void pause() { if (playing() && !paused) { paused = true; letGo(); hear(PAUSE); } }
    private void steer() {
        int k = held | tapped; tapped = 0; boolean quick = fire && cool <= 4; if (quick) { cool = 0; fire = false; }
        act((k & RIGHT) / RIGHT - (k & LEFT) / LEFT, (k & DOWN) / DOWN - (k & UP) / UP, true);
    }

    // ---- what there was to hear since somebody last looked: one bit for each sound, in the order of Sounds.FILES. The screensaver ignores it.

    static final int SHOT = 0, BEAM = 1, HIT = 2, FOE = 3, POP = 4, STONE = 5, BOOM = 6, PART = 7, POWER = 8, DIE = 9, ALARM = 10, FALL = 11, NAME = 12, COIN = 13, START = 14, AWAY = 15, WON = 16, EXTRA = 17, LOST = 18, WARP = 19, FINISH = 20, RECORD = 21, PAUSE = 22;
    int heard;
    private void hear(int s) { heard |= 1 << s; }
    /** The music that belongs to this moment: 0 the theme, 1 the battle, -1 none, so that the fanfares stand alone. */
    int music() { return state == TITLE ? go ? 1 : 0 : state == CLEAR || state == OVER || state == END ? -1 : 1; }
    private void signals() {      // the ones that belong to a moment of a state
        if (state == TITLE && t == 14) hear(NAME);
        if (state == LAUNCH) { if (t == 30) hear(START); if (t == 100) hear(AWAY); }
        if (state == WARN && t == 1) hear(ALARM);
        if (state == CLEAR) { if (t == 41) hear(WON); if (t == 84 && mine && lives < 5 && stage < last()) hear(EXTRA); }
        if (state == OVER && t == 1) hear(LOST);
        if (state == END) { if (t == 92) hear(WARP); if (t == 121) hear(FINISH); }
    }

    Game(long seed, int[] logo, int logoSize) { r = new Random(seed); this.logo = logo; this.logoSize = logoSize; for (float[] s : stars) { s[0] = r.nextInt(W); s[1] = r.nextInt(H); s[2] = 0.25f + r.nextInt(3) * 0.45f; } to(TITLE); }

    // ---- sprites

    static final String[] SHIP = {
        "..RR...................",
        "..RRR..................",
        ".22RR33................",
        ".2333333333............",
        "2233wwwwwwKK33.........",
        "H2wwwwwwwwwKKwwwRRww3..",
        "2233333333333333322....",
        ".22222RRR2222..........",
        "...2233RR333...........",
        ".....22233w33..........",
        ".......2222............"};
    static final String[] ROCK = {"...2333...", ".22333w33.", ".233333333", "2233223333", "2332223332", "2333233322", ".233333221", ".22332221.", "...2221..."};
    static final String[] SICKLE = mirror("......w322.....", "...ww333222....", ".ww3...22222...", "w3......23322..", ".......H233322.", "......HH3333322", ".....HHH33333RR");
    static final String[] GUNSHIP = mirror("..........2222..........", "......22233333222.......", "....2233RR33333333322...", "..22333RR333332222333R..", ".2333333333332HH23333RR.", "22wwww33333332HH23333RRH");
    private static final String[] TURRET = {"..w......", "...w.....", "...33....", "..3HH3...", ".233332..", "22333322."};
    private static final String[] MARK = {".wwwwwww.", "wR.....Rw", "w...H...w", "w..H.H..w", "w..HHH..w", "w..H.H..w", "wR.....Rw", ".wwwwwww."};
    private static String[] mirror(String... top) { String[] a = new String[top.length * 2 - 1]; for (int i = 0; i < top.length; i++) a[i] = a[a.length - 1 - i] = top[i]; return a; }
    static int color(char c) { switch (c) { case '1': return G1; case '2': return G2; case '3': return G3; case 'w': return BONE; case 'r': return R1; case 'R': return R2; case 'H': return R3; case 'K': return K; default: return 0; } }

    private void dot(int x, int y, int c) { if (x >= 0 && x < W && y >= 0 && y < H) px[y * W + x] = c; }
    private void box(int x, int y, int w, int h, int c) { for (int j = Math.max(0, y); j < Math.min(H, y + h); j++) for (int i = Math.max(0, x); i < Math.min(W, x + w); i++) px[j * W + i] = c; }
    private void draw(String[] s, float cx, float cy, int all) { int x0 = Math.round(cx - s[0].length() / 2f), y0 = Math.round(cy - s.length / 2f); for (int j = 0; j < s.length; j++) for (int i = 0; i < s[j].length(); i++) { int c = color(s[j].charAt(i)); if (c != 0) dot(x0 + i, y0 + j, all != 0 ? all : c); } }
    private static final int[][] BAYER = {{0, 8, 2, 10}, {12, 4, 14, 6}, {3, 11, 1, 9}, {15, 7, 13, 5}};
    private static boolean dither(int x, int y, float v) { return v * 16 > BAYER[y & 3][x & 3] + 0.5f; }

    private static final String GLYPHS = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ:-.!";
    private static final String FONT = "3E5149453E" + "00427F4000" + "4261514946" + "2141454B31" + "1814127F10" + "2745454539" + "3C4A494930" + "0171090503" + "3649494936" + "064949291E" + "7E1111117E" + "7F49494936" + "3E41414122" + "7F4141221C" + "7F49494941" + "7F09090901" + "3E4149497A" + "7F0808087F" + "00417F4100" + "2040413F01" + "7F08142241" + "7F40404040" + "7F020C027F" + "7F0408107F" + "3E4141413E" + "7F09090906" + "3E4151215E" + "7F09192946" + "4649494931" + "01017F0101" + "3F4040403F" + "1F2040201F" + "3F4038403F" + "6314081463" + "0708700807" + "6151494543" + "0036360000" + "0808080808" + "0060600000" + "00005F0000";
    private static int width(String s, int k) { return s.length() * 8 * k - k; }
    private void text(String s, int x, int y, int k, int c) { for (int n = 0; n < s.length(); n++) { int g = GLYPHS.indexOf(s.charAt(n)); if (g >= 0) for (int i = 0; i < 5; i++) { int b = Integer.parseInt(FONT.substring(g * 10 + i * 2, g * 10 + i * 2 + 2), 16); for (int j = 0; j < 7; j++) if ((b >> j & 1) != 0) box(x + (n * 8 + i) * k, y + j * k, 2 * k, k, c); } } }
    private void middle(String s, int y, int k, int c) { around(s, W / 2, y, k, c); }
    private void around(String s, int cx, int y, int k, int c) { int x = cx - width(s, k) / 2; text(s, x + k, y + k, k, R1); text(s, x, y, k, c); }

    // ---- one step

    private float any(float a, float b) { return a + r.nextFloat() * (b - a); }
    private void to(int s) {
        state = s; t = 0; glitch = 9;
        if (s == TITLE) { go = false; foes.clear(); shots.clear(); bits.clear(); bangs.clear(); prize = false; score = 0; lives = 3; power = 0; stage = 0; newBest = false; lx = 40 + r.nextInt(W - 80 - logoSize); ly = 14 + r.nextInt(26); land(); sky(); }
        if (s == LAUNCH) { if (mine) { lineX = r.nextInt(17); lineY = r.nextInt(5); } stage++; foes.clear(); shots.clear(); x = -30; y = 96; dead = 0; safe = 120; wave = 0; next = 0; if (stage > 1) sky(); }
        if (s == BOSS) { bx = W + 70; by = 90; turn = 0; bossT = 0; core = full(); Arrays.fill(outer, 9); Arrays.fill(inner, 12); }
    }
    private void sky() { planetR = 22 + r.nextInt(34); planetX = 60 + r.nextInt(280); planetY = 30 + r.nextInt(110); }
    private void land() { int h = 10; for (int i = 0; i < land.length; i++) { if (r.nextInt(3) == 0) h = 7 + r.nextInt(3) * 6; land[i] = h; } }
    // the screensaver has 3 stages; somebody playing gets 5, and stage 5 is as hard as the screensaver's third
    private int last() { return mine ? 5 : 3; }
    private float hard() { return mine ? (stage + 1) / 2f : stage; }
    private boolean trench() { return stage % 3 == 2; }      // 2 and 5
    private String name() { return stage == 1 ? "FIRST CONTACT" : stage == 2 ? "THE TRENCH" : stage == last() ? "LAST STAND" : stage == 3 ? "ROCK STORM" : "THE ARMADA"; }
    private int ground(float x) { return trench() && (state == WAVES || state == WARN) ? land[Math.floorMod((int) Math.floor((x + scroll) / 16), 64)] : 0; }

    void step() {
        tick++; t++; signals(); if (!mine && tick % 240 == 0) { low = !low; lineX = r.nextInt(17); lineY = r.nextInt(12); order = r.nextInt(6); }      // the score line never stays: burn-in
        if (shake > 0) shake--; if (glitch > 0) glitch--; if (flash > 0) flash--; scroll += state == TITLE ? 0.6f : 1.6f; for (float[] s : stars) { s[0] -= s[2] * (state == TITLE ? 0.5f : 1.5f); if (s[0] < 0) { s[0] += W; s[1] = r.nextInt(H); } }
        planetX -= tick % 5 == 0 ? 1 : 0; if (planetX < -planetR * 2) { sky(); planetX = W + planetR * 2; }
        for (Iterator<Bit> i = bits.iterator(); i.hasNext();) { Bit b = i.next(); b.x += b.vx; b.y += b.vy; if (--b.life < 0) i.remove(); }
        for (Iterator<Bang> i = bangs.iterator(); i.hasNext();) { Bang b = i.next(); if (++b.t > (b.text != null ? 26 : 14)) i.remove(); }
        if (state == TITLE) { if (mine && !go && t > 234) t = 145; if (t > 270) to(LAUNCH); return; }
        if (state == LAUNCH) { y = 91; if (t < 74) x = 104; else if (t < 104) x += (225 - x) * 0.10f; else x += (70 - x) * 0.06f; if (t > 165) to(WAVES); return; }
        if (state == WAVES) { waves(); if (wave > 13 && foes.isEmpty() && next < -40) to(WARN); }
        if (state == WARN && t > 95) to(BOSS);
        if (state == BOSS) boss();
        if (state == CLEAR && t > 130) { if (stage >= last()) to(END); else { if (mine && lives < 5) lives++; to(LAUNCH); } return; }
        if ((state == OVER || state == END) && t > (state == END ? 260 : 170)) { to(TITLE); return; }
        if (state != OVER && state != END) ship(); foes(); shots();
        if (score > best) { if (!newBest) hear(RECORD); best = score; newBest = true; }
    }

    private Foe foe(int kind, float x, float y, int hp) { Foe f = new Foe(); f.kind = kind; f.x = x; f.y = f.y0 = y; f.hp = hp; f.seed = r.nextInt(1000); f.vx = -1.6f; foes.add(f); return f; }
    private void waves() {
        if (--next > 0 || wave > 13) return; wave++; next = 72 + r.nextInt(26); int k = wave == 5 ? 3 : r.nextInt(6); float y = any(45, 135);
        if (stage == 1 && wave < 3) k = wave - 1;
        if (mine && stage == 3 && wave % 2 == 1) k = 3;              // rock storm
        if (mine && stage == 4 && wave % 3 != 0) k = wave % 3 == 1 ? 4 : 2;      // armada: gunships and wedges
        if (k == 0) for (int i = 0; i < 6; i++) { Foe f = foe(0, W + 12 + i * 20, y, 1); f.size = 0; }
        else if (k == 1) for (int i = 0; i < 7; i++) { Foe f = foe(0, W + 12 + i * 16, r.nextInt(2) * 0 + (wave % 2 == 0 ? 34 : 146), 1); f.size = wave % 2 == 0 ? 1 : 2; f.t = -i * 10; f.x = W + 12; }      // a looping dive
        else if (k == 2) for (int i = -2; i <= 2; i++) { Foe f = foe(0, W + 14 + Math.abs(i) * 16, 90 + i * 17, 1); f.size = 3; f.vx = -2; }
        else if (k == 3) { for (int i = 0; i < 12; i++) { Foe f = foe(3, W + 10 + r.nextInt(190), 24 + r.nextInt(132), 2); f.size = 4 + r.nextInt(8); f.hp = f.size / 3; f.vx = -any(1.1f, 2.4f); f.vy = any(-0.25f, 0.25f); } next += 50; }
        else if (k == 4) { Foe f = foe(2, W + 20, y, 9 + (int) (hard() * 2)); f.vx = -1; for (int i = 0; i < 4; i++) foe(0, W + 70 + i * 18, 180 - y, 1); next += 30; }
        else for (int i = 0; i < 8; i++) { Foe f = foe(1, W + 10 + (i % 4) * 30, 34 + (i * 47) % 116, 2); f.vx = -1.2f; }
        if (wave > 3 && k != 3 && r.nextInt(2) == 0) for (int i = 0; i < 3; i++) { Foe f = foe(3, W + 20 + r.nextInt(120), 24 + r.nextInt(132), 2); f.size = 4 + r.nextInt(6); f.hp = 1 + f.size / 4; f.vx = -any(1.1f, 2); f.vy = any(-0.2f, 0.2f); }      // never quite empty
        if (trench()) for (int i = 0; i < 2; i++) { Foe f = foe(4, W + 10 + i * 64, 0, 2); f.size = r.nextInt(2); f.vx = -1.6f; }
    }

    private void foes() {
        for (Iterator<Foe> i = foes.iterator(); i.hasNext();) {
            Foe f = i.next(); f.t++; if (f.hit > 0) f.hit--; if (f.t < 0) continue;
            if (f.kind == 0) {
                if (f.size == 0) { f.x += f.vx; f.y = f.y0 + 26 * (float) Math.sin(f.x * 0.045); }
                else if (f.size == 3) { f.x += f.vx; if (f.x < 210 && f.x > 60) f.y += Math.signum(y - f.y) * 0.5f; }
                else { int s = f.size == 1 ? 1 : -1; if (f.t < 65) f.x -= 2.6f; else if (f.t < 125) { double a = (f.t - 65) / 60.0 * 6.283; f.x += -2.6f * (float) Math.cos(a); f.y += s * 2.6f * (float) Math.sin(a); } else { f.x -= 2.7f; f.y += s * 0.9f; } }
            } else if (f.kind == 2) { if (f.x > 245 || f.t > 330) f.x += f.vx; f.y += Math.signum(y - f.y) * 0.45f; }
            else if (f.kind == 4) { f.x -= 1.6f; f.y = f.size == 0 ? H - ground(f.x) - 3 : ground(f.x) + 3; }
            else { f.x += f.vx; f.y += f.vy + (f.kind == 1 ? 0.5f * (float) Math.sin(f.t * 0.07 + f.seed) : 0); }
            int rate = f.kind == 0 ? 150 : f.kind == 2 ? 34 : f.kind == 4 ? 75 : 0;
            if (rate > 0 && f.x < W - 8 && f.x > 70 && (f.t + f.seed) % Math.max(20, rate - (int) (hard() * 12)) == 0 && state != OVER) { if (f.kind == 2) for (int k = -1; k <= 1; k++) aim(f.x - 12, f.y, 2, k * 0.24f); else aim(f.x - 6, f.y, 1.9f, 0); }
            if (f.x < -24 || f.y < -30 || f.y > H + 30) i.remove(); else if (dead == 0 && safe == 0 && near(f.x, f.y, reach(f) + 4)) die();
        }
    }
    private static float reach(Foe f) { return f.kind == 2 ? 9 : f.kind == 3 ? f.size : 6; }
    private boolean near(float X, float Y, float d) { return Math.abs(X - x) < d + 4 && Math.abs(Y - y) < d - 1; }
    private void aim(float X, float Y, float v, float off) { if (mine) v *= EASY; double a = Math.atan2(y - Y, x - X) + off; shot(X, Y, v * (float) Math.cos(a), v * (float) Math.sin(a), false, 0); }
    private void shot(float X, float Y, float vx, float vy, boolean ours, int kind) { Shot s = new Shot(); s.x = X; s.y = Y; s.vx = vx; s.vy = vy; s.ours = ours; s.kind = kind; s.seen = r.nextInt(100) < 95 - stage * 2; shots.add(s); if (!ours) hear(FOE); }

    private int lineX, lineY, order;
    private boolean wipe;       // a lost ship clears the air
    private void shots() {
        if (wipe) { wipe = false; shots.removeIf(s -> !s.ours); }
        for (Iterator<Shot> i = shots.iterator(); i.hasNext();) {
            Shot s = i.next(); s.x += s.vx; s.y += s.vy; boolean gone = s.x < -8 || s.x > W + 8 || s.y < -4 || s.y > H + 4 || s.y < ground(s.x) || s.y > H - ground(s.x);
            if (!gone && s.ours) {
                for (Foe f : foes) if (f.t >= 0 && Math.abs(f.x - s.x) < reach(f) + 5 && Math.abs(f.y - s.y) < reach(f) + 1) { gone = true; f.hit = 3; if (--f.hp <= 0) kill(f); else { spark(s.x, s.y, 3); hear(HIT); } break; }
                foes.removeIf(f -> f.hp <= 0); if (!gone && state == BOSS) gone = hitBoss(s.x, s.y);
            } else if (!gone && dead == 0 && safe == 0 && Math.abs(s.x - x) < (mine ? 6 : 8) && Math.abs(s.y - y) < (mine ? 3 : 4)) { gone = true; die(); }
            if (gone) i.remove();
        }
    }
    private void spark(float X, float Y, int n) { for (int i = 0; i < n; i++) { Bit b = new Bit(); b.x = X; b.y = Y; double a = any(0, 6.283f); float v = any(0.4f, 2.6f); b.vx = (float) Math.cos(a) * v; b.vy = (float) Math.sin(a) * v; b.life = 6 + r.nextInt(16); b.color = new int[] {BONE, R3, R2, G3}[r.nextInt(4)]; bits.add(b); } }
    private void bang(float X, float Y, int size, String text) { Bang b = new Bang(); b.x = X; b.y = Y; b.size = size; b.text = text; bangs.add(b); }
    private void kill(Foe f) {
        int p = new int[] {100, 150, 800, 50, 200}[f.kind]; score += p; hear(f.kind == 2 ? BOOM : f.kind == 3 ? STONE : POP); bang(f.x, f.y, f.kind == 2 ? 20 : f.kind == 3 ? f.size + 3 : 11, null); spark(f.x, f.y, f.kind == 2 ? 30 : 10); if (f.kind == 2) { shake = 8; bang(f.x + 8, f.y - 4, 12, null); }
        if (p > 100) bang(f.x, f.y, 0, "" + p); if (f.kind == 3 && f.size > 8) for (int k = -1; k <= 1; k += 2) later.add(new float[] {f.x, f.y + k * 5, k * 0.6f});
        if (!prize && (f.kind == 2 || r.nextInt(16) == 0) && power < 4) { prize = true; prizeX = f.x; prizeY = f.y; }
    }
    private final List<float[]> later = new ArrayList<>();      // rocks that broke in two

    // ---- the one who plays

    private static final float SPEED = 2.3f, EASY = 0.8f;      // EASY: how fast shots come at somebody with a remote
    private void ship() {
        for (float[] q : later) { Foe f = foe(3, q[0], q[1], 1); f.size = 5; f.vx = -1.5f; f.vy = q[2]; } later.clear();
        if (dead > 0) { if (--dead == 0) { if (lives <= 0) { to(OVER); return; } x = -14; y = 90; safe = 100; } return; }
        if (safe > 0) safe--; if (x < 34) { x += 2; return; }
        if (mine && state != CLEAR) { steer(); return; }
        float wantX = 62, wantY = 90; Foe pick = null; float near = 1e9f;
        for (Foe f : foes) if (f.t >= 0 && f.x > x + 14 && f.x < W + 4) { float d = (f.x - x) * 0.5f + Math.abs(f.y - y) * 1.3f; if (d < near) { near = d; pick = f; } }
        if (pick != null) wantY = pick.y + pick.vy * 10; if (state == BOSS) { wantY = by + 10 * (float) Math.sin(t * 0.04); wantX = 54; } if (state == CLEAR) { x += t > 60 ? 4 : 0; return; }
        if (prize) { wantX = prizeX; wantY = prizeY; }
        float bestCost = 1e9f; int mx = 0, my = 0; float v = SPEED;
        for (int a = -1; a <= 1; a++) for (int b = -1; b <= 1; b++) {      // looks half a second ahead, like anybody who has played this
            float cost = 0; for (Shot s : shots) if (!s.ours && s.seen && s.x > x - 25 && s.x < x + 90) cost += danger(s.x, s.y, s.vx, s.vy, a * v, b * v, 9, 6);
            for (Foe f : foes) if (f.t >= 0 && f.x > x - 40 && f.x < x + 100) cost += danger(f.x, f.y, f.vx, f.vy, a * v, b * v, reach(f) + 11, reach(f) + 7);
            float X = x + a * v * 5, Y = y + b * v * 5, g = ground(x + 20); if (X < 16 || X > 200) cost += 60; if (Y < 24 + g || Y > H - 24 - g) cost += 120;
            cost += Math.abs(Y - wantY) * 0.09f + Math.abs(X - wantX) * 0.03f + (a == (int) px0 && b == (int) py0 ? -0.15f : 0); if (cost < bestCost) { bestCost = cost; mx = a; my = b; }
        }
        px0 = mx; py0 = my; act(mx, my, pick != null || state == BOSS);
    }
    private void act(int mx, int my, boolean shoot) {
        float v = SPEED; x = Math.max(14, Math.min(210, x + mx * v)); y = Math.max(16 + ground(x), Math.min(H - 16 - ground(x), y + my * v));
        if (prize) { prizeX -= 1; if (Math.abs(prizeX - x) < 15 && Math.abs(prizeY - y) < 11) { prize = false; power++; score += 500; hear(POWER); flash = 4; bang(x, y - 12, 0, "POWER UP"); } else if (prizeX < -8) prize = false; }
        if (--cool <= 0 && shoot) { cool = power > 2 ? 5 : 7; hear(power > 2 ? BEAM : SHOT); float X = x + 13; shot(X, y, 7, 0, true, power > 2 ? 1 : 0); if (power > 0) { shot(X - 6, y - 5, 7, 0, true, 0); shot(X - 6, y + 5, 7, 0, true, 0); } if (power > 1) { shot(X - 6, y - 5, 6.4f, -1.7f, true, 0); shot(X - 6, y + 5, 6.4f, 1.7f, true, 0); } }
    }
    private float danger(float X, float Y, float vx, float vy, float ux, float uy, float wide, float high) { float c = 0; for (int k = 1; k <= 15; k += 2) { int m = Math.min(k, 7); if (Math.abs(X + vx * k - x - ux * m) < wide + 2 && Math.abs(Y + vy * k - y - uy * m) < high) c += 40f / (k + 2); } return c; }
    private void die() { hear(DIE); dead = 60; lives--; power = Math.max(0, power - 2); shake = 14; glitch = 8; bang(x, y, 22, null); spark(x, y, 46); wipe = true; }

    // ---- the ring carrier

    private void boss() {
        bossT++; if (bx > 236) bx -= 1.2f; by = 90 + 30 * (float) Math.sin(bossT * 0.017); turn += 0.6f + (outer[0] <= 0 ? 0.3f : 0); int slow = Math.max(24, 52 - (int) (hard() * 8));
        if (bossT > 80 && dead == 0) { if (bossT % slow == 0) aim(bx - 14, by, 2.1f, any(-0.08f, 0.08f)); if (bossT % 150 == 75) for (int i = -3; i <= 3; i++) shot(bx - 14, by, -1.9f * (float) Math.cos(i * 0.2), 1.9f * (float) Math.sin(i * 0.2), false, 0);
            if (bossT % 95 == 0) for (int i = 0; i < 8; i++) if (outer[i] > 0) { double a = Math.toRadians(turn + i * 45 + 20); if (Math.cos(a) < -0.2) aim(bx + 52 * (float) Math.cos(a), by + 52 * (float) Math.sin(a), 1.7f, 0); } }
        if (dead == 0 && safe == 0 && Math.hypot(x - bx, y - by) < 60) die();
        if (core <= 0) { hear(FALL); score += 5000 * stage; shake = 40; glitch = 14; flash = 6; for (int i = 0; i < 16; i++) { bang(bx + any(-55, 55), by + any(-55, 55), 10 + r.nextInt(18), null); bangs.get(bangs.size() - 1).t = -r.nextInt(34); } for (int i = 0; i < 5; i++) spark(bx + any(-40, 40), by + any(-40, 40), 40); shots.clear(); int s = safe; to(CLEAR); safe = 200 + s; }
    }
    private int full() { return 80 + (int) (hard() * 25); }
    private static int part(double deg, int n) { return Math.floorMod((int) Math.floor(deg / (360.0 / n)), n); }
    private boolean hitBoss(float X, float Y) {
        if (bossT < 85) return X > bx - 52;      // not before it is really there
        double d = Math.hypot(X - bx, Y - by), a = Math.toDegrees(Math.atan2(Y - by, X - bx)); int[] ring = d > 44 && d < 60 ? outer : d > 27 && d < 39 ? inner : null;
        if (ring != null) { double w = a - (ring == outer ? turn : -turn * 1.4); int k = part(w, ring.length); if (ring[k] > 0 && Math.floorMod((int) Math.floor(w), 360 / ring.length) > 5) { spark(X, Y, 3); hear(HIT); if (--ring[k] == 0) { hear(PART); score += 300; shake = 6; for (int i = 0; i < 4; i++) { double b = Math.toRadians((k + 0.2 + i * 0.2) * 360 / ring.length + (ring == outer ? turn : -turn * 1.4)); float q = ring == outer ? 52 : 33; bang(bx + q * (float) Math.cos(b), by + q * (float) Math.sin(b), 12, null); spark(bx + q * (float) Math.cos(b), by + q * (float) Math.sin(b), 8); } } return true; } }
        if (d < 14) { core -= bossT > 1100 ? 3 : 1; flash = Math.max(flash, 1); spark(X, Y, 5); hear(HIT); return true; } return false;
    }

    // ---- the picture

    void paint() {
        Arrays.fill(px, K); space(); if (state == TITLE) title(); else play();
        if (paused) { box(90, 62, 140, 58, K); middle("PAUSED", 70, 2, BONE); middle("OK: GO ON", 93, 1, R3); middle("BACK: QUIT", 106, 1, G3); return; }
        if (glitch > 0) { int[] row = new int[W]; for (int j = 0; j < H; j += 6) { int off = r.nextInt(3) == 0 ? 0 : (r.nextInt(81) - 40) * glitch / 9; for (int k = j; k < Math.min(H, j + 6); k++) { for (int i = 0; i < W; i++) { int q = i - off; row[i] = q < 0 || q >= W ? K : px[k * W + q]; } System.arraycopy(row, 0, px, k * W, W); } } }
        else if (shake > 0) { int dx = r.nextInt(5) - 2, dy = r.nextInt(3) - 1; int[] c = px.clone(); for (int j = 0; j < H; j++) for (int i = 0; i < W; i++) { int a = i + dx, b = j + dy; px[j * W + i] = a < 0 || a >= W || b < 0 || b >= H ? K : c[b * W + a]; } }
    }
    private void space() {
        for (float[] s : stars) dot((int) s[0], (int) s[1], s[2] > 1 ? G3 : s[2] > 0.5f ? G2 : G1);
        int R = planetR; for (int j = -R; j <= R; j++) for (int i = -R; i <= R; i++) if (i * i + j * j <= R * R) { double z = Math.sqrt(R * R - i * i - j * j), l = (-i * 0.6 - j * 0.5 + z * 0.35) / R; int X = planetX + i, Y = planetY + j; dot(X, Y, dither(X, Y, (float) l * 1.1f) ? ((j + R) / 7 % 3 == 0 ? R2 : R1) : dither(X, Y, 0.3f) ? R1 : K); }
        for (int i = -R * 2; i <= R * 2; i++) for (int k = 0; k < 2; k++) { double q = R * (1.95 - k * 0.3), e = 1 - i * i / (q * q); if (e < 0) continue; int h = (int) Math.round(Math.sqrt(e) * R * 0.32); dot(planetX + i, planetY + h - i / 5, k == 0 ? G2 : G1); if (i * i + (h + i / 5.0) * (h + i / 5.0) > R * R) dot(planetX + i, planetY - h - i / 5, k == 0 ? G2 : G1); }
    }
    private void title() {
        float p = logoSize / 200f; int[] cut = {0, 58, 80, 112, 128, 150, 200};
        for (int b = 0; b < 6; b++) { int in = Math.max(0, 14 + b * 2 - t), off = in * in * (b % 2 == 0 ? -1 : 1); if (t > 235) off += (t - 235) * (t - 235) / 4 * (b % 2 == 0 ? 1 : -1); if (t % 90 > 84 && r.nextBoolean()) off += r.nextInt(25) - 12;
            for (int j = Math.round(cut[b] * p); j < Math.round(cut[b + 1] * p); j++) for (int i = 0; i < logoSize; i++) { int c = logo[j * logoSize + i]; if (c != 0) dot(lx + i + off, ly + j, c); } }
        int mid = lx + logoSize / 2, y0 = ly + logoSize + 8; String n = "ASHERONTV"; int many = Math.min(9, Math.max(0, (t - 28) / 3)), x0 = Math.max(6, Math.min(W - 150, mid - width(n, 2) / 2)); if (t < 240) { text(n.substring(0, many), x0 + 2, y0 + 2, 2, R2); text(n.substring(0, many), x0, y0, 2, BONE); }
        if (t > 70 && t < 240) { if (t / 14 % 2 == 0) text(mine ? "PRESS OK" : "INSERT COIN", x0 + (mine ? 39 : 27), y0 + 24, 1, R3); text("HI " + six(best), x0 + 35, y0 + 40, 1, G3); text(clock, x0 + (142 - width(clock, 1)) / 2, y0 + 54, 1, BONE); }
    }
    private static String six(int n) { String s = "" + n; return "000000".substring(Math.min(6, s.length())) + s; }

    private void play() {
        if (state == LAUNCH || state == END) carrier(); if (trench() && (state == WAVES || state == WARN)) walls();
        if (mine) line();      // behind the ships, so that it does not hide yours, but in front of the trench
        if (state == BOSS) rings();
        for (Foe f : foes) if (f.t >= 0) { int all = f.hit > 1 ? BONE : 0;
            if (f.kind == 0) { draw(SICKLE, f.x, f.y, all); if (tick / 3 % 2 == 0) box(Math.round(f.x) + 7, Math.round(f.y), 3, 1, R3); } else if (f.kind == 1) { wheel(f.x, f.y, 5, 7.4f, f.t * 7, 3, all != 0 ? all : G3); box(Math.round(f.x) - 1, Math.round(f.y) - 1, 3, 3, f.t / 8 % 2 == 0 ? R3 : R2); }
            else if (f.kind == 2) { draw(GUNSHIP, f.x, f.y, all); if (tick / 2 % 2 == 0) box(Math.round(f.x) + 12, Math.round(f.y) - 1, 5, 3, R3); } else if (f.kind == 3) rock(f, all); else if (f.size == 0) draw(TURRET, f.x, f.y - 1, all); else { String[] u = TURRET.clone(); Collections.reverse(Arrays.asList(u)); draw(u, f.x, f.y + 1, all); } }
        for (Shot s : shots) { int X = Math.round(s.x), Y = Math.round(s.y); if (s.ours) { box(X - (s.kind == 1 ? 12 : 5), Y, s.kind == 1 ? 14 : 7, 1, BONE); if (s.kind == 1) { box(X - 9, Y - 1, 9, 3, R3); box(X - 11, Y, 13, 1, BONE); } } else { box(X - 1, Y - 2, 3, 5, tick / 2 % 2 == 0 ? R3 : R2); box(X - 2, Y - 1, 5, 3, tick / 2 % 2 == 0 ? R3 : R2); dot(X, Y, BONE); } }
        if (prize) { draw(MARK, prizeX, prizeY, tick / 4 % 4 == 0 ? BONE : 0); }
        if (state != OVER && state != END && dead == 0 && (safe == 0 || state == LAUNCH || state == CLEAR || tick / 2 % 2 == 0) && !(state == LAUNCH && t < 74)) { draw(SHIP, x, y, 0); int l = 3 + tick / 2 % 3 * 2; box(Math.round(x) - 12 - l, Math.round(y), l, 1, R3); box(Math.round(x) - 12 - l / 2, Math.round(y) - 1, l / 2, 3, BONE); }
        for (Bit b : bits) dot((int) b.x, (int) b.y, b.life < 5 ? R1 : b.color);
        for (Bang b : bangs) if (b.t >= 0) { if (b.text != null) { text(b.text, Math.round(b.x) - width(b.text, 1) / 2, Math.round(b.y) - b.t / 3, 1, b.t / 3 % 2 == 0 ? BONE : R3); continue; }
            float R = b.size * Math.min(1, (b.t + 2) / 7f), hole = b.t < 5 ? 0 : b.size * (b.t - 4) / 10f; int q = Math.round(R); for (int j = -q; j <= q; j++) for (int i = -q; i <= q; i++) { double d = Math.hypot(i, j) + ((i * 7 + j * 13 & 3) - 1.5) * 0.8; if (d > R || d < hole) continue; int X = Math.round(b.x) + i, Y = Math.round(b.y) + j; double u = (d - hole) / (R - hole + 0.01); if (b.t > 8 && !dither(X, Y, 1.5f - b.t / 14f)) continue; dot(X, Y, b.t < 2 ? BONE : u < 0.35 ? BONE : u < 0.7 ? R3 : b.t > 9 ? R1 : R2); } }
        words();
    }
    private void words() { if (!mine) line(); signs(); }
    private void line() {
        int y0 = low ? H - 12 - lineY : 5 + lineY; if (state != END && (state != LAUNCH || t > 130)) {
            if (!mine || trench()) box(0, y0 - 3, W, 13, K); int[][] all = {{0, 1, 2}, {0, 2, 1}, {1, 0, 2}, {1, 2, 0}, {2, 0, 1}, {2, 1, 0}}; int[] wide = {90, 71, width(clock, 1)}; int gap = (W - 24 - wide[0] - wide[1] - wide[2]) / 2, X = 4 + lineX;
            for (int k : all[order]) {
                if (k == 0) { text(six(score), X, y0, 1, G3); for (int i = 0; i < lives; i++) { int L = X + 54 + i * 11; box(L, y0 + 3, 8, 2, G3); box(L + 1, y0 + 1, 3, 5, R2); dot(L + 8, y0 + 4, G3); } }
                else if (k == 1) text("HI " + six(best), X, y0, 1, newBest && tick / 6 % 2 == 0 ? R3 : G2); else text(clock, X, y0, 1, G3);
                X += wide[k] + gap;
            }
        }
    }
    private void signs() {
        boolean on = tick / 7 % 2 == 0;
        if (state == LAUNCH && t > 30 && t < 150) { around("STAGE " + stage, 240, 40, 2, BONE); if (on) around(name(), 240, 62, 1, R3); if (mine && stage == 1) { around("ARROWS: STEER", 240, 128, 1, G3); around("TAP OK: FASTER", 240, 141, 1, G3); } }
        if (state == WARN) { if (on) { middle("WARNING", 74, 3, R3); } for (int i = 0; i < 2; i++) for (int q = 0; q < W; q++) for (int k = 0; k < 5; k++) if ((q + k + tick * (i == 0 ? 1 : -1) & 15) < 8) dot(q, (i == 0 ? 60 : 108) + k, R2); }
        if (state == BOSS && bossT > 60) { int w = Math.max(0, core) * 100 / full(), Y = low ? 8 : H - 11; box(109, Y - 1, 102, 5, G2); box(110, Y, 100, 3, K); box(110, Y, w, 3, R3); }
        if (state == CLEAR && t > 40) { middle("STAGE CLEAR", 60, 2, BONE); if (t > 60) middle("BONUS " + 5000 * stage, 86, 1, R3); if (t > 80 && mine && lives < 5 && stage < last()) middle("EXTRA SHIP", 102, 1, BONE); }
        if (state == OVER) { middle("GAME OVER", 66, 3, R3); if (newBest && on) middle("NEW HIGH SCORE", 98, 1, BONE); middle(six(score), 112, 1, G3); }
        if (state == END && t > 120) { middle("MISSION COMPLETE", 60, 2, BONE); middle("SCORE " + six(score), 86, 1, R3); if (newBest && on) middle("NEW HIGH SCORE", 102, 1, BONE); }
    }
    private void wheel(float cx, float cy, float r0, float r1, float deg, int n, int c) { int q = (int) Math.ceil(r1); for (int j = -q; j <= q; j++) for (int i = -q; i <= q; i++) { double d = Math.hypot(i, j); if (d < r0 || d > r1) continue; double a = Math.toDegrees(Math.atan2(j, i)) + deg; if (Math.floorMod((int) a, 360 / n) > 360 / n * 0.22) dot(Math.round(cx) + i, Math.round(cy) + j, c); } }
    private void rock(Foe f, int all) { int R = f.size; for (int j = -R - 1; j <= R + 1; j++) for (int i = -R - 1; i <= R + 1; i++) { double a = Math.atan2(j, i) + f.t * 0.03 * (f.seed % 2 == 0 ? 1 : -1), e = R * (0.82 + 0.12 * Math.sin(a * 3 + f.seed) + 0.09 * Math.sin(a * 7 + f.seed * 2)); if (Math.hypot(i, j) > e) continue; int X = Math.round(f.x) + i, Y = Math.round(f.y) + j; double l = (-i - j) / (2.0 * R) + 0.45; dot(X, Y, all != 0 ? all : dither(X, Y, (float) l) ? G3 : dither(X, Y, (float) l + 0.5f) ? G2 : G1); } }

    private void rings() {
        int cx = Math.round(bx), cy = Math.round(by); for (int j = -60; j <= 60; j++) for (int i = -60; i <= 60; i++) {
            double d = Math.hypot(i, j); int[] ring = d > 44 && d < 60 ? outer : d > 27 && d < 39 ? inner : null; int X = cx + i, Y = cy + j;
            if (ring == null) { if (d < 14) { double l = (-i - j) / 28.0 + 0.5; dot(X, Y, d < 5 ? (tick / 4 % 2 == 0 ? BONE : R3) : d < 7.5 ? R2 : flash > 0 && d < 12 ? BONE : dither(X, Y, (float) l) ? G3 : G2); } else if (d < 27 && (Math.abs(i - j) < 2 || Math.abs(i + j) < 2)) dot(X, Y, G1); continue; }
            double w = Math.toDegrees(Math.atan2(j, i)) - (ring == outer ? turn : -turn * 1.4); int k = part(w, ring.length), in = Math.floorMod((int) Math.floor(w), 360 / ring.length); if (ring[k] <= 0 || in < 6) continue;
            double lo = ring == outer ? 44 : 27, hi = ring == outer ? 60 : 39, l = (-i - j) / d * 0.35 + 0.45; boolean edge = d > hi - 1.6 || d < lo + 1.6 || in < 9;
            dot(X, Y, edge ? (l > 0.45 ? G3 : G2) : ring[k] < 5 && dither(X, Y, 0.5f) ? R1 : Math.abs(d - (lo + hi) / 2) < 2.4 && in % 12 < 4 ? (ring[k] > 4 ? R2 : R3) : dither(X, Y, (float) l) ? G2 : G1);
        }
    }
    private void walls() { for (int X = 0; X < W; X++) { int w = (int) Math.floor(X + scroll), h = land[Math.floorMod(Math.floorDiv(w, 16), 64)], q = Math.floorMod(w, 16); for (int k = 0; k < h; k++) { int e = h - 1 - k, c = q == 0 ? K : e == 0 ? G3 : e == 1 ? G2 : q == 1 ? G2 : e == 4 && q > 4 && q < 12 ? (Math.floorDiv(w, 16) % 3 == 0 ? R2 : G2) : dither(X, k, 0.35f) ? G2 : G1; dot(X, H - 1 - k, c); dot(X, k, c); } } }

    /** The mother ship: the rings of the home screen with the A in the hub. The rings turn until their gaps are in line, then the small ship
        shoots out through them. At the very end it flies back in, and the mother ship jumps. */
    private void carrier() {
        boolean end = state == END; float cx = 82, cy = 91, in = Math.max(0, 42 - t), jump = 0; if (end) { cx = 160 + in * in * 0.14f; jump = t > 100 ? (t - 100) / 14f : 0; } else { cx -= in * in * 0.1f; if (t > 100) cx -= (t - 100) * (t - 100) / 9f; }
        if (cx < -90) return; if (jump > 1) { if (t < 128) { int l = (128 - t) * 13; box(160 - l, 91, l * 2, 1 + (128 - t) / 8, BONE); box(160 - l * 2, 92, l * 4, 1, R3); } return; }
        float w = Math.max(0, 66 - t), a1 = w * w * 0.05f, a2 = -w * w * 0.075f + (end ? 60 : 0); if (!end && t > 112) { a1 += t - 112; a2 -= (t - 112) * 1.5f; }
        boolean open = w == 0 && (end ? t < 84 : t < 112); int X0 = Math.round(cx), Y0 = Math.round(cy);
        for (int j = -80; j <= 80; j++) for (int i = -80; i <= 80; i++) {
            int d2 = i * i + j * j; if (d2 > 80 * 80 || X0 + i < 0 || X0 + i >= W) continue; double d = Math.sqrt(d2), a = Math.toDegrees(Math.atan2(j, i)), l = d < 1 ? 0.5 : (-i - j) / d * 0.36 + 0.5; int X = X0 + i, Y = Y0 + j, c = 0;
            if (d > 58) { double u = ((a - a1) % 90 + 90) % 90; if (u < 13 || u > 77) continue; int part = Math.floorMod((int) Math.floor((a - a1) / 90), 4); boolean edge = d > 78 || d < 60 || u < 14.5 || u > 75.5;
                if (edge) c = l > 0.4 ? BONE : G3; else if (part == 1 && d > 62 && d < 76 && u > 20 && u < 70) c = ((int) (u - 20)) % 5 < 2 ? ((u - 20) / 5 < tick / 6 % 14 ? R3 : G1) : G2; else if (d > 67.5 && d < 70.5) c = (int) u % 7 < 3 ? (part == 3 ? R2 : BONE) : G2; else if ((int) u % 16 == 0) c = G2; else c = dither(X, Y, (float) l) ? BONE : G3; }
            else if (d > 36 && d < 54) { double u = ((a - a2) % 120 + 120) % 120; if (u < 18 || u > 102) continue; boolean edge = d > 52.2 || d < 37.8 || u < 20 || u > 100; c = edge ? (l > 0.4 ? G3 : G2) : d > 43 && d < 47 ? (u > 34 && u < 86 ? R2 : G1) : (int) u % 12 == 0 ? G1 : dither(X, Y, (float) l) ? G3 : G2; }
            else if (d < 31) { c = d > 29 ? (l > 0.4 ? BONE : G3) : d > 26.5 ? ((a + tick * 5) % 360 + 360) % 360 < 70 ? R3 : G1 : K; }
            else if (d < 36 && (Math.abs(i) < 3 || Math.abs(j) < 3) && !(open && Math.abs(j) < 9)) c = G2;
            if (c == 0) continue; if (jump > 0) { Y = Y0 + Math.round(j * (1 - jump)); if (r.nextFloat() < jump) c = BONE; } dot(X, Y, c);
        }
        if (jump == 0) { int n = 32; for (int j = 0; j < n; j++) for (int i = 0; i < n; i++) { int c = logo[(j * logoSize / n) * logoSize + i * logoSize / n]; if (c != 0) dot(X0 - n / 2 + i, Y0 - n / 2 + j, c); } }
        if (open) for (int i = 0; i < 9; i++) for (int s = -1; s <= 1; s += 2) box(X0 + (end ? -1 : 1) * (34 + i * 6), Y0 + s * 9, 2, 1, (end ? 8 - i : i) == tick / 2 % 9 ? BONE : R3);      // the runway lights
        if (end && t < 80) { float X = Math.min(132, -70 + t * 2.55f); draw(SHIP, X, 91, 0); box(Math.round(X) - 16, 91, 4, 1, R3); }
    }
    boolean started() { return state == LAUNCH && t == 1; }
}
