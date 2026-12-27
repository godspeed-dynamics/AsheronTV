package tv.rigel.home;

import android.animation.ObjectAnimator;
import android.app.Activity;
import android.app.Dialog;
import android.content.*;
import android.graphics.Typeface;
import android.media.tv.*;
import android.net.*;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.view.animation.DecelerateInterpolator;
import android.widget.*;
import java.util.*;
import java.util.concurrent.*;

public final class Home extends Activity {
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService work = Executors.newSingleThreadExecutor();
    private Apps apps;
    private List<Apps.App> all = new ArrayList<>();
    private Rings rings;
    private Stage stage;
    private Sounds sounds;
    private boolean offline;
    private String moving;            // package of the app that is being moved
    private Dialog panel;
    private TvInputManager tv;
    private ConnectivityManager wire;
    private float d;
    private boolean opening, loaded;

    private final BroadcastReceiver packages = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) { if (i.getData() != null) apps.forget(i.getData().getSchemeSpecificPart()); reload(); }
    };
    private boolean visible;
    /** Plays the start-up when the TV was just turned on; not when you come home later from an app the TV woke up in. */
    void greet() {
        sounds.here(visible && getSystemService(PowerManager.class).isInteractive());      // home may also be opened while the TV is off
        if (!visible || !getSystemService(PowerManager.class).isInteractive()) return;
        int boot = Settings.Global.getInt(getContentResolver(), Settings.Global.BOOT_COUNT, 0);
        boolean fresh = boot != apps.prefs.getInt("boot", -1), slept = apps.prefs.getBoolean("asleep", false);
        if (!fresh && !slept) return;
        boolean saver = !fresh && (Power.dreaming || SystemClock.uptimeMillis() - Power.dreamEnd < 3000);      // only the screensaver ended: Android calls that "screen on" too
        apps.prefs.edit().putInt("boot", boot).putBoolean("asleep", false).apply();
        if (saver) return;
        if (fresh || Power.woke == 0 || SystemClock.uptimeMillis() - Power.woke < 20000) stage.intro();
    }
    @Override public boolean dispatchKeyEvent(KeyEvent e) {      // any key skips it
        if (stage.playing()) { if (e.getAction() == KeyEvent.ACTION_DOWN) stage.skip(); return true; }
        return super.dispatchKeyEvent(e);
    }
    private final BroadcastReceiver ticks = new BroadcastReceiver() { @Override public void onReceive(Context c, Intent i) {
        showTime(); if (Intent.ACTION_TIME_TICK.equals(i.getAction()) && Calendar.getInstance().get(Calendar.MINUTE) % 15 == 0) stage.surge();      // like the desktop's clock
    }  };
    private final TvInputManager.TvInputCallback plugs = new TvInputManager.TvInputCallback() {
        @Override public void onInputStateChanged(String id, int s) { later(); }
        @Override public void onInputAdded(String id) { later(); }
        @Override public void onInputRemoved(String id) { later(); }
        @Override public void onInputUpdated(String id) { later(); }
        private void later() { main.removeCallbacks(redraw); main.postDelayed(redraw, 300); }
    };
    private final Runnable redraw = this::build;
    private final ConnectivityManager.NetworkCallback links = new ConnectivityManager.NetworkCallback() {
        @Override public void onAvailable(Network n) { main.post(() -> { offline = false; showTime(); }); }
        @Override public void onLost(Network n) { main.post(() -> { offline = true; showTime(); }); }
    };

    private Rim rim;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(null);
        d = getResources().getDisplayMetrics().density;
        Tile.bold = getResources().getFont(R.font.bold); Tile.medium = getResources().getFont(R.font.medium);
        apps = new Apps(this); tv = (TvInputManager) getSystemService(TV_INPUT_SERVICE); wire = getSystemService(ConnectivityManager.class);

        FrameLayout root = new FrameLayout(this); root.setClipChildren(false);
        rings = new Rings(this); rings.setMoving(apps.moving()); root.addView(rings);
        sounds = Sounds.home(this); sounds.music(heard("music")); sounds.moves(heard("moves")); stage = new Stage(this, rings, sounds); stage.drifting = apps.moving(); root.addView(stage); rim = new Rim(this, stage, sounds); rim.moving(apps.moving()); root.addView(rim);
        offline = wire.getActiveNetwork() == null;
        setContentView(root);

        IntentFilter f = new IntentFilter(); f.addDataScheme("package");
        for (String a : new String[] {Intent.ACTION_PACKAGE_ADDED, Intent.ACTION_PACKAGE_REMOVED, Intent.ACTION_PACKAGE_CHANGED, Intent.ACTION_PACKAGE_REPLACED}) f.addAction(a);
        registerReceiver(packages, f);
        Power.home = this;
        if (tv != null) tv.registerCallback(plugs, main);
        wire.registerDefaultNetworkCallback(links);
        reload();
    }

    @Override protected void onStart() {
        super.onStart(); opening = false; showTime(); visible = true; rings.used(); rings.sleepAfter(Settings.System.getInt(getContentResolver(), Settings.System.SCREEN_OFF_TIMEOUT, 300000)); startForegroundService(new Intent(this, Power.class)); greet(); rings.start(); stage.start(); rim.start();
        IntentFilter f = new IntentFilter(Intent.ACTION_TIME_TICK); f.addAction(Intent.ACTION_TIME_CHANGED); f.addAction(Intent.ACTION_TIMEZONE_CHANGED);
        registerReceiver(ticks, f);
    }
    @Override public void onUserInteraction() { super.onUserInteraction(); rings.used(); }
    @Override protected void onResume() { super.onResume(); opening = false; }
    @Override protected void onStop() { super.onStop(); visible = false; sounds.here(false); stage.system.reset(); unregisterReceiver(ticks); stage.stop(); rim.stop(); rings.stop(); }
    @Override protected void onDestroy() {
        super.onDestroy(); sounds.close(); unregisterReceiver(packages); if (Power.home == this) Power.home = null; if (tv != null) tv.unregisterCallback(plugs); wire.unregisterNetworkCallback(links);
        if (panel != null) panel.dismiss(); work.shutdownNow();
    }
    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); if (panel != null) panel.dismiss(); stopMoving(); top(); }      // Home button
    @Override public void onBackPressed() { if (moving != null) stopMoving(); else top(); }                                              // there is nothing behind home

    // ---- what is on the page

    private void reload() {
        if (work.isShutdown()) return;
        work.execute(() -> { List<Apps.App> l = apps.load(); main.post(() -> { all = l; loaded = true; build(); }); });
    }

    private void build() {
        if (isDestroyed() || !loaded) return;
        Set<String> hidden = apps.hidden(); List<Wheel.Item> l = new ArrayList<>();
        int count = 0; for (Apps.App a : all) if (!hidden.contains(a.key)) count++;
        stage.fit(count); Wheel ring = stage.apps;
        for (Apps.App a : all) if (!hidden.contains(a.key)) {
            Wheel.Item i = item(a.key, a.name, () -> start(a));
            i.menu = () -> menu(a); i.plate = a.plate; l.add(i);
            if ((a.plate == null || a.places != ring.slots) && !work.isShutdown()) work.execute(() -> { apps.paint(a, ring); main.post(() -> { i.plate = a.plate; stage.invalidate(); }); });
        }
        stage.apps.set(l); int sockets = inputs().size(); stage.fitInputs(sockets); stage.inputs.set(inputs());
        List<Wheel.Item> sys = new ArrayList<>(); sys.add(toggle("music", "Music")); sys.add(toggle("moves", "Effects"));      // first, so that they are quick to reach
        String[][] rooms = {{"settings", "Settings", Settings.ACTION_SETTINGS}, {"picture", "Picture", Settings.ACTION_DISPLAY_SETTINGS}, {"sound", "Sound", Settings.ACTION_SOUND_SETTINGS}, {"network", "Network", Settings.ACTION_WIFI_SETTINGS}, {"apps", "Apps", Settings.ACTION_MANAGE_ALL_APPLICATIONS_SETTINGS}};
        for (String[] k : rooms) if (new Intent(k[2]).resolveActivity(getPackageManager()) != null || k[0].equals("settings") || Build.HARDWARE.equals("ranchu")) sys.add(item(k[0], k[1], () -> open(new Intent(k[2]), k[1])));
        sys.add(item("options", "Options", this::options));
        stage.fitSystem(sys.size());
        for (Wheel.Item i : sys) i.plate = i.key.equals("music") || i.key.equals("moves") ? Plates.toggle(stage.system, i.name, heard(i.key)) : text(stage.system, i.name, false);
        stage.system.set(sys);
        if (stage.wheel().empty()) stage.active = stage.apps.empty() ? 2 : 0;
        stage.moving = moving != null; stage.requestFocus(); stage.touch();
    }

    private boolean heard(String key) { return apps.prefs.getBoolean(key, true); }
    private Wheel.Item toggle(String key, String name) {
        return item(key, name, () -> {
            boolean on = !heard(key); apps.prefs.edit().putBoolean(key, on).apply(); if (key.equals("music")) sounds.music(on); else { sounds.moves(on); sounds.notch(2, 0); }
            stage.announceForAccessibility(name + (on ? " on" : " off")); build();
        });
    }
    private void saver() { go(new Intent(Intent.ACTION_MAIN).setClassName("com.android.systemui", "com.android.systemui.Somnambulator")); }
    private void start(Apps.App a) { open(new Intent(Intent.ACTION_MAIN).addCategory(a.tv ? Intent.CATEGORY_LEANBACK_LAUNCHER : Intent.CATEGORY_LAUNCHER).setComponent(a.at), a.name); }

    private static Wheel.Item item(String key, String name, Runnable open) { Wheel.Item i = new Wheel.Item(); i.key = key; i.name = name; i.open = open; return i; }
    private final Map<String, android.graphics.Bitmap> texts = new HashMap<>();
    private android.graphics.Bitmap text(Wheel w, String s, boolean lit) { return texts.computeIfAbsent(w.title + w.slots + s + lit, k -> Plates.text(w, s, lit)); }

    /** HDMI and other sockets. Devices that say their name over HDMI are listed by the TV as children of the socket. */
    private List<Wheel.Item> inputs() {
        List<Wheel.Item> l = new ArrayList<>();
        if (Build.HARDWARE.equals("ranchu")) { for (int i = 1; i < 5; i++) l.add(socket("in" + i, i < 4 ? "HDMI " + i : "AV", i == 1, () -> {})); return l; }      // emulator: samples
        if (tv == null) return l;
        List<TvInputInfo> in = new ArrayList<>(); Map<String, String> child = new HashMap<>();
        for (TvInputInfo i : tv.getTvInputList()) {
            if (!i.isPassthroughInput() || i.isHidden(this)) continue;
            if (i.getParentId() != null) child.put(i.getParentId(), String.valueOf(i.loadLabel(this))); else in.add(i);
        }
        in.sort((a, b) -> { int t = Boolean.compare(b.getType() == TvInputInfo.TYPE_HDMI, a.getType() == TvInputInfo.TYPE_HDMI); return t != 0 ? t : name(a).compareToIgnoreCase(name(b)); });
        for (TvInputInfo i : in) {
            int s; try { s = tv.getInputState(i.getId()); } catch (RuntimeException e) { s = TvInputManager.INPUT_STATE_DISCONNECTED; }
            // This TV calls empty HDMI sockets "standby" and the AV socket always "connected": only a live HDMI signal says something.
            boolean on = i.getType() == TvInputInfo.TYPE_HDMI && s == TvInputManager.INPUT_STATE_CONNECTED; String dev = child.get(i.getId());
            String n = dev != null ? dev : name(i);
            l.add(socket(i.getId(), n, on, () -> open(new Intent(Intent.ACTION_VIEW, TvContract.buildChannelUriForPassthroughInput(i.getId())), n)));
        }
        return l;
    }
    private Wheel.Item socket(String id, String name, boolean on, Runnable open) { Wheel.Item i = item(id, name, open); i.plate = text(stage.inputs, name, on); return i; }
    private String name(TvInputInfo i) { CharSequence c = i.loadCustomLabel(this); if (c == null || c.length() == 0) c = i.loadLabel(this); return c == null ? "Input" : c.toString(); }

    private void open(Intent i, String name) {
        if (opening) return;
        opening = true; main.postDelayed(() -> opening = false, 1500);
        rings.kick(1); rim.tear(); stage.tear(() -> {
            try { startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | (Intent.ACTION_MAIN.equals(i.getAction()) ? Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED : Intent.FLAG_ACTIVITY_CLEAR_TASK))); }      // a settings page left open must not come back instead
            catch (ActivityNotFoundException | SecurityException e) { opening = false; Toast.makeText(this, name + " could not be opened", Toast.LENGTH_LONG).show(); }
        });
    }

    // ---- remote control: left and right turn the ring, up and down change to another one

    @Override public boolean onKeyDown(int k, KeyEvent e) {
        if (isOk(k)) { if (e.getRepeatCount() == 0) { e.startTracking(); stage.touch(); } return true; }
        int side = k == KeyEvent.KEYCODE_DPAD_LEFT ? -1 : k == KeyEvent.KEYCODE_DPAD_RIGHT ? 1 : 0;
        if (side != 0) { if (moving != null) shift(side); else { stage.wheel().turn(side); rings.kick(0.12f); stage.touch(); } return true; }
        if (k == KeyEvent.KEYCODE_DPAD_UP || k == KeyEvent.KEYCODE_DPAD_DOWN) {
            if (moving != null) return true;
            int by = k == KeyEvent.KEYCODE_DPAD_UP ? -1 : 1, n = stage.active + by; while (n >= 0 && n < 3 && stage.wheels[n].empty()) n += by;
            if (n >= 0 && n < 3) { stage.active = n; sounds.shift(by > 0); stage.touch(); } else stage.touch();
            return true;
        }
        return super.onKeyDown(k, e);
    }
    @Override public boolean onKeyLongPress(int k, KeyEvent e) { if (isOk(k)) { showMenu(); return true; } return super.onKeyLongPress(k, e); }
    @Override public boolean onKeyUp(int k, KeyEvent e) {
        if (isOk(k)) {
            if (e.isTracking() && !e.isCanceled()) { if (moving != null) stopMoving(); else if (stage.wheel().chosen() != null) stage.wheel().chosen().open.run(); }
            return true;
        }
        if (k == KeyEvent.KEYCODE_MENU) { showMenu(); return true; }
        return super.onKeyUp(k, e);
    }
    static boolean isOk(int k) { return k == KeyEvent.KEYCODE_DPAD_CENTER || k == KeyEvent.KEYCODE_ENTER || k == KeyEvent.KEYCODE_NUMPAD_ENTER || k == KeyEvent.KEYCODE_BUTTON_A; }
    private void showMenu() { Wheel.Item i = stage.wheel().chosen(); if (moving == null && i != null && i.menu != null) i.menu.run(); }
    private void top() { if (!stage.apps.empty()) { stage.active = 0; stage.apps.first(); } stage.touch(); }

    // ---- order and options

    private void shift(int by) {      // swaps with the next app that is shown
        Set<String> h = apps.hidden(); int i = -1; for (int k = 0; k < all.size(); k++) if (all.get(k).key.equals(moving)) i = k;
        int j = i + by; while (j >= 0 && j < all.size() && h.contains(all.get(j).key)) j += by;
        if (i < 0 || j < 0 || j >= all.size()) return;
        all.add(j, all.remove(i)); keep(); build(); sounds.notch(0, j);
    }
    private void keep() { List<String> l = new ArrayList<>(); for (Apps.App a : all) l.add(a.key); apps.save(l); }
    private void stopMoving() { if (moving != null) { moving = null; build(); } }

    private void menu(Apps.App a) {
        LinkedHashMap<String, Runnable> m = new LinkedHashMap<>();
        m.put("Move", () -> { moving = a.key; build(); Toast.makeText(this, "Left and right to move, OK when done", Toast.LENGTH_LONG).show(); });
        m.put("Move to the front", () -> { all.remove(a); all.add(0, a); keep(); build(); });
        m.put("Hide", () -> { Set<String> h = apps.hidden(); h.add(a.key); apps.hide(h); build(); });
        Uri pkg = Uri.fromParts("package", a.key, null);
        if (!a.own) m.put("App info", () -> go(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkg)));
        if (!a.system) m.put("Uninstall", () -> go(new Intent(Intent.ACTION_DELETE, pkg)));      // Android asks before it removes anything
        show(a.name, m);
    }

    private void options() {
        LinkedHashMap<String, Runnable> m = new LinkedHashMap<>(); boolean on = apps.moving(); Set<String> h = apps.hidden();
        m.put(on ? "Stop the rings" : "Let the rings turn", () -> { apps.prefs.edit().putBoolean("moving", !on).apply(); rings.setMoving(!on); rim.moving(!on); stage.drifting = !on; stage.touch(); });
        for (Apps.App a : all) if (h.contains(a.key)) m.put("Unhide " + a.name, () -> { h.remove(a.key); apps.hide(h); build(); });
        m.put("Play the start-up", stage::intro);
        m.put("Show the screensaver", this::saver);
        m.put("Choose the home app", () -> go(new Intent(Settings.ACTION_HOME_SETTINGS)));
        show("Options", m);
    }
    private void go(Intent i) { try { startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); } catch (ActivityNotFoundException | SecurityException e) { Toast.makeText(this, "This TV has no screen for that", Toast.LENGTH_LONG).show(); } }

    private void show(String title, LinkedHashMap<String, Runnable> items) {
        Dialog p = new Dialog(this, R.style.Panel); LinearLayout l = column(); l.setPadding(px(22), px(18), px(22), px(22)); l.setBackgroundColor(0xfa131212);
        TextView t = label(title, 20, Tile.bold, Tile.BONE); t.setPadding(0, 0, 0, px(12)); l.addView(t);
        for (Map.Entry<String, Runnable> e : items.entrySet()) {
            Tile b = new Tile(this, e.getKey(), null); b.setOnClickListener(v -> { p.dismiss(); e.getValue().run(); });
            LinearLayout.LayoutParams at = new LinearLayout.LayoutParams(px(300), px(44)); at.topMargin = px(8); l.addView(b, at);
        }
        ScrollView s = new ScrollView(this); s.setFocusable(false); s.addView(l);
        p.setContentView(s); p.setOnKeyListener((x, k, e) -> { rings.used(); return false; }); p.setOnDismissListener(x -> { if (panel == p) panel = null; }); panel = p; p.show(); l.getChildAt(1).requestFocus();
    }

    // ---- small things

    private void showTime() { if (stage != null) stage.clock(new Date(), offline); }
    private int px(float dp) { return Math.round(dp * d); }
    private LinearLayout column() { LinearLayout l = new LinearLayout(this); l.setOrientation(LinearLayout.VERTICAL); l.setClipChildren(false); l.setClipToPadding(false); return l; }
    private TextView label(String s, int dp, Typeface f, int color) { TextView t = new TextView(this); t.setText(s); t.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, dp); t.setTypeface(f); t.setTextColor(color); return t; }
}
