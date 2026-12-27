package tv.rigel.home;

import android.service.dreams.DreamService;

/** The screensaver: an 80s arcade game that plays itself (Game), shown on an old tube.
    Against burn-in: mostly black, dimmer at night, everything scrolls, and the line with the score changes sides. */
public final class Saver extends DreamService {
    @Override public void onAttachedToWindow() { super.onAttachedToWindow(); setInteractive(false); setFullscreen(true); setContentView(new Tube(this, false)); }
}
