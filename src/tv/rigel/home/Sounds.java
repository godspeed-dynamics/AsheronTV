package tv.rigel.home;

import android.content.Context;
import android.media.*;
import android.os.*;
import java.util.*;

/** Plays the sounds that sounds.py makes. One for the home screen (theme, turning ring), one for the arcade game.
    They go out as game sound: that way the volume keys of the remote work on them, and nothing that plays music is stopped. */
final class Sounds {
    private static final float THEME = 0.22f, NOTCH = 0.15f, SHIFT = 0.15f, ARCADE_THEME = 0.34f, BATTLE = 0.24f;      // how loud, 0 to 1
    private static final long STEP = 40;                                                    // ms between two steps of a fade
    private final SoundPool pool; private final Set<Integer> ready = new HashSet<>();
    private final Handler main = new Handler(Looper.getMainLooper());

    private Sounds(int streams) {
        pool = new SoundPool.Builder().setMaxStreams(streams).setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()).build();
        pool.setOnLoadCompleteListener((p, id, status) -> { if (status == 0) ready.add(id); else android.util.Log.w("RigelHome", "sound " + id + " did not load"); for (Loop l : loops) for (int k : l.ids) if (k == id) fade(); });
    }
    private int once(int id, float loud, float rate, int rank) { return ready.contains(id) ? pool.play(id, loud, loud, rank, 0, rate) : 0; }

    // ---- home screen

    /** Music that goes round and round, and comes and goes softly. With two files the first one is more to the left, the second one to the right. */
    private final class Loop {
        final int[] ids, streams; final float loud; final boolean again; float level; boolean want; long in = 2500, out = 350;      // again: starts from the beginning each time; in, out: ms
        Loop(Context c, float loud, boolean again, int... files) { this.loud = loud; this.again = again; ids = new int[files.length]; streams = new int[files.length]; for (int i = 0; i < files.length; i++) ids[i] = pool.load(c, files[i], 1); loops.add(this); }
        void want(boolean yes) { if (want != yes) { want = yes; fade(); } }
        /** One step; true while there is more to do. */
        boolean step() {
            float to = want && music && !other ? 1 : 0; for (int id : ids) if (!ready.contains(id)) return false; if (to == level) return false;
            if (level == 0) for (int i = 0; i < ids.length; i++) if (streams[i] == 0) streams[i] = pool.play(ids[i], 0, 0, 99, -1, 1); else pool.resume(streams[i]);
            level = to > level ? Math.min(1, level + STEP / (float) in) : Math.max(0, level - STEP / (float) out); float v = loud * level * level;
            for (int i = 0; i < ids.length; i++) { boolean two = ids.length > 1; pool.setVolume(streams[i], two && i == 1 ? v * 0.25f : v, two && i == 0 ? v * 0.25f : v); if (level == 0) { if (again) { pool.stop(streams[i]); streams[i] = 0; } else pool.pause(streams[i]); } }
            return level != to;
        }
    }
    private final List<Loop> loops = new ArrayList<>(); private Loop theme, battle;
    private int notch, in_, out; private boolean music = true, moves = true, here, other, held;
    private AudioManager audio;
    private final AudioManager.AudioPlaybackCallback players = new AudioManager.AudioPlaybackCallback() { @Override public void onPlaybackConfigChanged(List<AudioPlaybackConfiguration> l) { listen(l); } };
    private void watch(Context c) { audio = c.getSystemService(AudioManager.class); audio.registerAudioPlaybackCallback(players, main); listen(audio.getActivePlaybackConfigurations()); }

    static Sounds home(Context c) {
        Sounds s = new Sounds(16); s.theme = s.new Loop(c, THEME, false, R.raw.theme_l, R.raw.theme_r); s.notch = s.pool.load(c, R.raw.notch, 1); s.in_ = s.pool.load(c, R.raw.ring_in, 1); s.out = s.pool.load(c, R.raw.ring_out, 1); for (int i = 0; i < WAR.length; i++) if (WAR[i] != 0) s.far[i] = s.pool.load(c, WAR[i], 1); s.watch(c); return s;
    }
    /** Music from another app (Spotify in the background): ours makes room. */
    private void listen(List<AudioPlaybackConfiguration> l) { boolean m = false; for (AudioPlaybackConfiguration p : l) m |= p.getAudioAttributes().getUsage() == AudioAttributes.USAGE_MEDIA; if (m != other) { other = m; fade(); } }
    void music(boolean on) { music = on; fade(); }
    void moves(boolean on) { moves = on; }
    /** The home screen came or went. */
    void here(boolean yes) { here = yes; theme.want(yes); }

    private final Runnable fader = this::fade;
    private void fade() { main.removeCallbacks(fader); if (held) return; boolean more = false; for (Loop l : loops) more |= l.step(); if (more) main.postDelayed(fader, STEP); }

    private static final float[] RING = {0.82f, 1, 1.2f}, WEAR = {1, 0.95f, 1.03f, 0.92f, 0.98f};      // apps, inputs, settings: the bigger, the deeper; and no two plates quite alike
    /** A plate came to the top. The ring lurches, scrapes on and locks. */
    void notch(int ring, int plate) { if (moves && here) once(notch, NOTCH, RING[ring] * WEAR[Math.floorMod(plate, WEAR.length)], 1); }
    /** To another ring, towards the middle or away from it. */
    void shift(boolean in) { if (moves && here) once(in ? in_ : out, SHIFT, 1, 2); }

    // the little war on the outermost ring: the arcade's sounds, far away. All of them stay below the theme.
    private static final int[] WAR = {R.raw.a_shot, 0, R.raw.a_hit, R.raw.a_foe, R.raw.a_pop, R.raw.a_rock, R.raw.a_boom, 0, 0, R.raw.a_die};      // places as in Game
    private static final float[] FAR = {.090f, 0, .038f, .092f, .080f, .070f, .085f, 0, 0, .085f};
    private final int[] far = new int[WAR.length]; private int volley;
    /** side: -1 the left edge of the screen, 1 the right one. */
    void war(int sound, float side) {
        if (!moves || !here || other || !ready.contains(far[sound])) return; float v = FAR[sound], p = Math.max(-1, Math.min(1, side)) * 0.75f;
        pool.play(far[sound], v * Math.min(1, 1 - p), v * Math.min(1, 1 + p), 0, 0, sound == Game.SHOT ? WEAR[volley++ % WEAR.length] : 1);
    }

    // ---- arcade: one sound for each bit of Game.heard

    private static final int[] FILES = {R.raw.a_shot, R.raw.a_beam, R.raw.a_hit, R.raw.a_foe, R.raw.a_pop, R.raw.a_rock, R.raw.a_boom, R.raw.a_part, R.raw.a_power, R.raw.a_die, R.raw.a_warn, R.raw.a_fall,
        R.raw.a_title, R.raw.a_coin, R.raw.a_stage, R.raw.a_launch, R.raw.a_clear, R.raw.a_extra, R.raw.a_over, R.raw.a_warp, R.raw.a_end, R.raw.a_record, R.raw.a_pause};
    private static final float[] LOUD = {.27f, .30f, .14f, .36f, .42f, .42f, .65f, .50f, .60f, .80f, .55f, .85f, .60f, .60f, .60f, .55f, .65f, .55f, .65f, .60f, .70f, .45f, .50f};
    private final int[] game = new int[FILES.length];

    /** music: the switch on the home screen counts here too. */
    static Sounds arcade(Context c, boolean music) {
        Sounds s = new Sounds(16); s.music = music; s.theme = s.new Loop(c, ARCADE_THEME, false, R.raw.theme_l, R.raw.theme_r); s.battle = s.new Loop(c, BATTLE, true, R.raw.battle);
        s.theme.in = 900; s.theme.out = 1400; s.battle.in = 700; s.battle.out = 500; for (int i = 0; i < FILES.length; i++) s.game[i] = s.pool.load(c, FILES[i], 1); s.watch(c); return s;
    }
    /** 0 the theme, 1 the battle, -1 none; from one to the other they cross over. */
    void score(int which) { theme.want(which == 0); battle.want(which == 1); }
    private int shots;
    /** The later in the list, the more important: with all voices busy a shot is left out, never a fanfare. */
    void play(int heard) {
        if (music && !other) heard &= ~(1 << Game.NAME | 1 << Game.START);      // these two tunes stand in for the music when there is none
        for (int i = FILES.length - 1; i >= 0; i--) if ((heard >> i & 1) != 0) once(game[i], LOUD[i], i <= Game.BEAM ? WEAR[shots++ % WEAR.length] : 1, i);
    }
    void hold() { held = true; pool.autoPause(); }
    void goOn() { held = false; pool.autoResume(); fade(); }

    void close() { main.removeCallbacksAndMessages(null); if (audio != null) audio.unregisterAudioPlaybackCallback(players); pool.release(); }
}
