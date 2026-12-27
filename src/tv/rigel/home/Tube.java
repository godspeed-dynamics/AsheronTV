package tv.rigel.home;

import android.content.*;
import android.graphics.*;
import android.view.Choreographer;
import android.view.View;
import java.text.SimpleDateFormat;
import java.util.*;

/** Shows the arcade game on an old tube, for the screensaver (Saver) and for playing it (Play). */
final class Tube extends View implements Choreographer.FrameCallback {
    private static final int LOGO = 62;
    final Game game; private final Bitmap picture = Bitmap.createBitmap(Game.W, Game.H, Bitmap.Config.ARGB_8888);
    private final Paint big = new Paint(), lines = new Paint(); private final Rect all = new Rect(); private final Matrix roll = new Matrix(); private final BitmapShader gaps;
    private final SharedPreferences prefs; private final SimpleDateFormat time = new SimpleDateFormat("h:mm a", Locale.US);
    private final String bestKey; private int beat, saved; private final Sounds sounds; private boolean quiet, still;      // still: the pause is on the screen, nothing more to draw

    /** mine: played with the remote, with a high score of its own. */
    Tube(Context c, boolean mine) {
        super(c); bestKey = mine ? "playBest" : "best"; setBackgroundColor(Color.BLACK); prefs = c.getSharedPreferences("home", 0); big.setFilterBitmap(false);
        BitmapFactory.Options o = new BitmapFactory.Options(); o.inScaled = false; Bitmap b = BitmapFactory.decodeResource(getResources(), R.drawable.logo, o); int[] a = new int[LOGO * LOGO];
        for (int j = 0; j < LOGO; j++) for (int i = 0; i < LOGO; i++) { int p = b.getPixel((int) ((i + 0.5f) * b.getWidth() / LOGO), (int) ((j + 0.5f) * b.getHeight() / LOGO)); a[j * LOGO + i] = Color.alpha(p) < 128 ? 0 : Color.green(p) < 110 ? Game.R3 : Game.BONE; }
        b.recycle(); game = new Game(System.nanoTime(), a, LOGO); game.mine = mine; sounds = mine ? Sounds.arcade(c, prefs.getBoolean("music", true)) : null; game.best = saved = prefs.getInt(bestKey, mine ? 10000 : 20000);
        Bitmap g = Bitmap.createBitmap(1, 6, Bitmap.Config.ARGB_8888); g.setPixel(0, 0, 0x18000000); g.setPixel(0, 4, 0x38000000); g.setPixel(0, 5, 0x78000000);
        gaps = new BitmapShader(g, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT); lines.setShader(gaps);
    }
    @Override protected void onAttachedToWindow() { super.onAttachedToWindow(); run(true); }
    @Override protected void onDetachedFromWindow() { super.onDetachedFromWindow(); run(false); }
    void run(boolean on) { Choreographer.getInstance().removeFrameCallback(this); still = false; if (on) Choreographer.getInstance().postFrameCallback(this); else { keep(); if (sounds != null) { sounds.hold(); quiet = true; } } }
    private void keep() { if (game.best > saved) prefs.edit().putInt(bestKey, saved = game.best).apply(); }

    void close() { if (sounds != null) sounds.close(); }
    private void sound() {      // the pause holds what was playing and lets it go on afterwards
        if (sounds == null) { game.heard = 0; return; }
        if (game.paused != quiet) { quiet = game.paused; if (quiet) sounds.hold(); else sounds.goOn(); }
        if (!game.paused) sounds.score(game.music());
        if (game.heard != 0) { sounds.play(game.heard); game.heard = 0; }
    }

    @Override public void doFrame(long now) {
        Choreographer.getInstance().postFrameCallback(this); if ((++beat & 1) != 0) return;      // 30 a second
        if (beat % 60 == 0) { Calendar c = Calendar.getInstance(); int h = c.get(Calendar.HOUR_OF_DAY); game.clock = time.format(c.getTime()).toUpperCase(Locale.US); big.setAlpha(h >= 22 || h < 7 ? 205 : 255); keep(); }
        if (!game.paused) { still = false; game.step(); } else if (still) return; else still = true;
        sound();
        game.paint(); picture.setPixels(game.px, 0, Game.W, 0, 0, Game.W, Game.H); invalidate();
    }
    @Override protected void onDraw(Canvas c) {
        all.set(0, 0, getWidth(), getHeight()); c.drawBitmap(picture, null, all, big);
        roll.setTranslate(0, beat / 3600 % 6); gaps.setLocalMatrix(roll); c.drawRect(all, lines);      // the dark lines move on by one pixel a minute
    }
}
