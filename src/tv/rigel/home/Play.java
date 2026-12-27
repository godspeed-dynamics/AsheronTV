package tv.rigel.home;

import android.app.Activity;
import android.os.Bundle;
import android.view.KeyEvent;

/** The arcade game to play yourself, opened from its plate on the app ring. Arrows steer, OK starts and fires faster, Back pauses and then quits.
    It does not keep the screen on: after 5 minutes without a key the screensaver comes as everywhere else, and the game waits in its pause. */
public final class Play extends Activity {
    private Tube tube;

    @Override protected void onCreate(Bundle b) { super.onCreate(null); tube = new Tube(this, true); setContentView(tube); }
    @Override protected void onStart() { super.onStart(); tube.run(true); }
    @Override protected void onStop() { super.onStop(); tube.game.pause(); tube.run(false); }
    @Override protected void onDestroy() { super.onDestroy(); tube.run(false); tube.close(); }
    @Override public void onWindowFocusChanged(boolean on) { super.onWindowFocusChanged(on); if (!on) { tube.game.letGo(); tube.game.pause(); } }

    private static int side(int k) {
        switch (k) { case KeyEvent.KEYCODE_DPAD_UP: return Game.UP; case KeyEvent.KEYCODE_DPAD_DOWN: return Game.DOWN; case KeyEvent.KEYCODE_DPAD_LEFT: return Game.LEFT; case KeyEvent.KEYCODE_DPAD_RIGHT: return Game.RIGHT; default: return 0; }
    }
    @Override public boolean onKeyDown(int k, KeyEvent e) {
        int s = side(k); boolean first = e.getRepeatCount() == 0;
        if (s != 0) { if (first) tube.game.key(s, true); return true; }
        if (Home.isOk(k)) { if (first) tube.game.ok(); return true; }
        if (k == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE || k == KeyEvent.KEYCODE_MENU) { if (first) { if (tube.game.paused) tube.game.ok(); else tube.game.pause(); } return true; }
        return super.onKeyDown(k, e);
    }
    @Override public boolean onKeyUp(int k, KeyEvent e) { int s = side(k); if (s == 0) return super.onKeyUp(k, e); tube.game.key(s, false); return true; }
    @Override public void onBackPressed() { if (tube.game.playing() && !tube.game.paused) tube.game.pause(); else finish(); }
}
