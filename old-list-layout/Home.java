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
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.concurrent.*;

public final class Home extends Activity {
    private static final int COLUMNS = 5, SIDE = 48, GAP = 16;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService work = Executors.newSingleThreadExecutor();
    private final List<List<Tile>> rows = new ArrayList<>();
    private Apps apps;
    private List<Apps.App> all = new ArrayList<>();
    private Rings rings;
    private Steady scroll;
    private LinearLayout list;
    private TextView time, date, net;
    private String moving;            // package of the favorite that is being moved
    private Dialog panel;
    private TvInputManager tv;
    private ConnectivityManager wire;
    private float d;
    private boolean opening, loaded;

    /** A scroller that never moves by itself when the focus changes; we decide where it goes. */
    private static final class Steady extends ScrollView {
        Steady(Context c) { super(c); setVerticalScrollBarEnabled(false); setClipChildren(false); setFocusable(false); }
        @Override protected int computeScrollDeltaToGetChildRectOnScreen(android.graphics.Rect r) { return 0; }
    }
    private static final class SteadyRow extends HorizontalScrollView {
        SteadyRow(Context c) { super(c); setHorizontalScrollBarEnabled(false); setClipChildren(false); setClipToPadding(false); setFocusable(false); }
        @Override protected int computeScrollDeltaToGetChildRectOnScreen(android.graphics.Rect r) { return 0; }
    }

    private final BroadcastReceiver packages = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) { if (i.getData() != null) apps.forget(i.getData().getSchemeSpecificPart()); reload(); }
    };
    private final BroadcastReceiver ticks = new BroadcastReceiver() { @Override public void onReceive(Context c, Intent i) { showTime(); } };
    private final TvInputManager.TvInputCallback plugs = new TvInputManager.TvInputCallback() {
        @Override public void onInputStateChanged(String id, int s) { later(); }
        @Override public void onInputAdded(String id) { later(); }
        @Override public void onInputRemoved(String id) { later(); }
        @Override public void onInputUpdated(String id) { later(); }
        private void later() { main.removeCallbacks(redraw); main.postDelayed(redraw, 300); }
    };
    private final Runnable redraw = this::build;
    private final ConnectivityManager.NetworkCallback links = new ConnectivityManager.NetworkCallback() {
        @Override public void onAvailable(Network n) { main.post(() -> net.setVisibility(View.GONE)); }
        @Override public void onLost(Network n) { main.post(() -> net.setVisibility(View.VISIBLE)); }
    };

    @Override protected void onCreate(Bundle b) {
        super.onCreate(null);
        d = getResources().getDisplayMetrics().density;
        Tile.bold = getResources().getFont(R.font.bold); Tile.medium = getResources().getFont(R.font.medium);
        apps = new Apps(this); tv = (TvInputManager) getSystemService(TV_INPUT_SERVICE); wire = getSystemService(ConnectivityManager.class);

        FrameLayout root = new FrameLayout(this); root.setClipChildren(false);
        rings = new Rings(this); rings.setMoving(apps.moving()); root.addView(rings);
        scroll = new Steady(this); root.addView(scroll);
        LinearLayout page = column(); page.setPadding(0, px(34), 0, px(48)); scroll.addView(page);
        time = label("", 54, Tile.bold, Tile.BONE); time.setPadding(px(SIDE), 0, 0, 0); time.setIncludeFontPadding(false); page.addView(time);
        date = label("", 17, Tile.medium, Tile.GREY); date.setPadding(px(SIDE), 0, 0, 0); page.addView(date);
        net = label("No internet connection", 15, Tile.bold, Tile.RED); net.setPadding(px(SIDE), px(6), 0, 0); page.addView(net);
        net.setVisibility(wire.getActiveNetwork() == null ? View.VISIBLE : View.GONE);
        View air = new View(this); page.addView(air, new LinearLayout.LayoutParams(1, px(112)));
        list = column(); page.addView(list);
        setContentView(root);

        IntentFilter f = new IntentFilter(); f.addDataScheme("package");
        for (String a : new String[] {Intent.ACTION_PACKAGE_ADDED, Intent.ACTION_PACKAGE_REMOVED, Intent.ACTION_PACKAGE_CHANGED, Intent.ACTION_PACKAGE_REPLACED}) f.addAction(a);
        registerReceiver(packages, f);
        if (tv != null) tv.registerCallback(plugs, main);
        wire.registerDefaultNetworkCallback(links);
        reload();
    }

    @Override protected void onStart() {
        super.onStart(); opening = false; showTime(); rings.start();
        IntentFilter f = new IntentFilter(Intent.ACTION_TIME_TICK); f.addAction(Intent.ACTION_TIME_CHANGED); f.addAction(Intent.ACTION_TIMEZONE_CHANGED);
        registerReceiver(ticks, f);
    }
    @Override protected void onResume() { super.onResume(); opening = false; }
    @Override protected void onStop() { super.onStop(); unregisterReceiver(ticks); rings.stop(); }
    @Override protected void onDestroy() {
        super.onDestroy(); unregisterReceiver(packages); if (tv != null) tv.unregisterCallback(plugs); wire.unregisterNetworkCallback(links);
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
        Object was = getCurrentFocus() == null ? null : getCurrentFocus().getTag();
        int keep = 0; for (List<Tile> r : rows) for (Tile t : r) if (t.isFocused()) keep = rows.indexOf(r);
        Map<String, Integer> slides = new HashMap<>();
        for (int i = 0; i < list.getChildCount(); i++) if (list.getChildAt(i) instanceof SteadyRow) slides.put((String) list.getChildAt(i).getTag(), list.getChildAt(i).getScrollX());
        list.removeAllViews(); rows.clear();
        Map<String, Apps.App> by = new HashMap<>(); for (Apps.App a : all) by.put(a.key, a);
        Set<String> hidden = apps.hidden();

        List<Tile> fav = new ArrayList<>();
        for (String k : apps.favorites()) if (by.containsKey(k)) fav.add(appTile(by.get(k), "fav:"));
        row("Favorites", fav, 204, 115, slides);
        row("Inputs", inputs(), 160, 58, slides);
        List<Tile> rest = new ArrayList<>(); for (Apps.App a : all) if (!hidden.contains(a.key)) rest.add(appTile(a, "app:"));
        for (int i = 0; i < rest.size(); i += COLUMNS) row(i == 0 ? "All apps" : null, rest.subList(i, Math.min(rest.size(), i + COLUMNS)), 160, 90, slides);
        List<Tile> sys = new ArrayList<>();
        sys.add(action("TV settings", new Intent(Settings.ACTION_SETTINGS)));
        sys.add(action("Network", new Intent(Settings.ACTION_WIFI_SETTINGS)));
        Tile o = new Tile(this, "Home options", null); o.setTag("options"); o.setOnClickListener(v -> options()); sys.add(o);
        row("System", sys, 160, 58, slides);

        Tile at = null; for (List<Tile> r : rows) for (Tile t : r) if (t.getTag().equals(was)) at = t;
        if (at == null) at = rows.get(Math.min(keep, rows.size() - 1)).get(0);
        final Tile go = at; go.requestFocus(); list.post(() -> follow(go, false));
    }

    private void row(String name, List<Tile> tiles, int w, int h, Map<String, Integer> slides) {
        if (tiles.isEmpty()) return;
        if (name != null) { TextView t = label(name, 15, Tile.bold, Tile.GREY); t.setPadding(px(SIDE), px(18), 0, 0); list.addView(t); }
        SteadyRow s = new SteadyRow(this); s.setPadding(px(SIDE), px(9), px(SIDE), px(7)); s.setTag(name);
        LinearLayout line = new LinearLayout(this); line.setClipChildren(false); s.addView(line);
        for (Tile t : tiles) { LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(px(w), px(h)); if (line.getChildCount() > 0) p.leftMargin = px(GAP); line.addView(t, p); }
        list.addView(s); rows.add(new ArrayList<>(tiles));
        Integer x = name == null ? null : slides.get(name); if (x != null && x > 0) s.post(() -> s.scrollTo(x, 0));
    }

    private Tile appTile(Apps.App a, String kind) {
        Tile t = new Tile(this, a.name, null); t.setTag(kind + a.key); t.setMoving(kind.equals("fav:") && a.key.equals(moving));
        if (a.picture != null) t.setPicture(a.picture, a.banner);
        else if (!work.isShutdown()) work.execute(() -> { apps.paint(a); main.post(() -> t.setPicture(a.picture, a.banner)); });
        t.setOnClickListener(v -> { if (moving != null) stopMoving(); else open(t, new Intent(Intent.ACTION_MAIN).addCategory(a.tv ? Intent.CATEGORY_LEANBACK_LAUNCHER : Intent.CATEGORY_LAUNCHER).setComponent(a.at)); });
        t.setOnLongClickListener(v -> { if (moving == null) menu(a); return true; });
        return t;
    }

    private Tile action(String name, Intent i) { Tile t = new Tile(this, name, null); t.setTag("do:" + name); t.setOnClickListener(v -> open(t, i)); return t; }

    /** HDMI and other sockets. Devices that say their name over HDMI are listed by the TV as children of the socket. */
    private List<Tile> inputs() {
        List<Tile> l = new ArrayList<>();
        if (Build.HARDWARE.equals("ranchu")) { for (int i = 1; i < 4; i++) { Tile t = new Tile(this, "HDMI " + i, i == 1 ? "Connected" : "Nothing connected"); t.setOn(i == 1); t.setTag("in:" + i); l.add(t); } return l; }      // emulator: samples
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
            Tile t = new Tile(this, name(i), dev != null ? dev : on ? "Connected" : null);
            t.setOn(on); t.setTag("in:" + i.getId());
            t.setOnClickListener(v -> open(t, new Intent(Intent.ACTION_VIEW, TvContract.buildChannelUriForPassthroughInput(i.getId()))));
            l.add(t);
        }
        return l;
    }
    private String name(TvInputInfo i) { CharSequence c = i.loadCustomLabel(this); if (c == null || c.length() == 0) c = i.loadLabel(this); return c == null ? "Input" : c.toString(); }

    private void open(Tile t, Intent i) {
        if (opening) return;
        opening = true; main.postDelayed(() -> opening = false, 1500);
        rings.kick(1); t.tear(() -> {
            try { startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)); }
            catch (ActivityNotFoundException | SecurityException e) { opening = false; Toast.makeText(this, t.title + " could not be opened", Toast.LENGTH_LONG).show(); }
        });
    }

    // ---- remote control

    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        int k = e.getKeyCode(); boolean arrow = k >= KeyEvent.KEYCODE_DPAD_UP && k <= KeyEvent.KEYCODE_DPAD_RIGHT;
        if (k == KeyEvent.KEYCODE_MENU && getCurrentFocus() instanceof Tile) { if (e.getAction() == KeyEvent.ACTION_UP && moving == null) getCurrentFocus().performLongClick(); return true; }
        if (!arrow) return super.dispatchKeyEvent(e);
        if (e.getAction() == KeyEvent.ACTION_DOWN) step(k);
        return true;
    }

    private void step(int k) {
        int r = -1, c = -1; for (int i = 0; i < rows.size(); i++) { int j = rows.get(i).indexOf(getCurrentFocus()); if (j >= 0) { r = i; c = j; } }
        if (r < 0) { if (!rows.isEmpty()) rows.get(0).get(0).requestFocus(); return; }
        int side = k == KeyEvent.KEYCODE_DPAD_LEFT ? -1 : k == KeyEvent.KEYCODE_DPAD_RIGHT ? 1 : 0;
        if (moving != null) { if (side != 0) shift(side); return; }
        List<Tile> row = rows.get(r); Tile to = null;
        if (side != 0) { if (c + side >= 0 && c + side < row.size()) to = row.get(c + side); }
        else {
            int n = r + (k == KeyEvent.KEYCODE_DPAD_UP ? -1 : 1); if (n < 0 || n >= rows.size()) return;
            int mid = middle(row.get(c)), best = Integer.MAX_VALUE;
            for (Tile t : rows.get(n)) { int off = Math.abs(middle(t) - mid); if (off < best) { best = off; to = t; } }
        }
        if (to != null) { to.requestFocus(); rings.ratchet(); to.playSoundEffect(SoundEffectConstants.CLICK); follow(to, true); }
    }
    private static int middle(Tile t) { int[] at = new int[2]; t.getLocationInWindow(at); return at[0] + t.getWidth() / 2; }

    /** Brings a tile into view: first row = top of the page, others a bit above the middle. */
    private void follow(Tile t, boolean smooth) {
        if (!t.isAttachedToWindow() || !t.isFocused()) return;
        SteadyRow s = (SteadyRow) t.getParent().getParent(); int left = t.getLeft(), x = s.getScrollX(), room = s.getWidth() - 2 * px(SIDE);
        int nx = left < x ? left : t.getRight() > x + room ? t.getRight() - room : x;
        boolean first = !rows.isEmpty() && rows.get(0).contains(t);
        int end = Math.max(0, scroll.getChildAt(0).getHeight() - scroll.getHeight());
        int ny = first ? 0 : Math.max(0, Math.min(end, s.getTop() + list.getTop() - (scroll.getHeight() - s.getHeight()) / 2));
        rings.setDim(ny > px(60));
        if (!smooth) { s.scrollTo(nx, 0); scroll.scrollTo(0, ny); return; }
        slide(s, "scrollX", nx); slide(scroll, "scrollY", ny);
    }
    private static void slide(View v, String what, int to) { ObjectAnimator a = ObjectAnimator.ofInt(v, what, to); a.setAutoCancel(true); a.setDuration(190); a.setInterpolator(new DecelerateInterpolator(1.6f)); a.start(); }
    private void top() { if (!rows.isEmpty()) { Tile t = rows.get(0).get(0); t.requestFocus(); follow(t, true); } }

    // ---- favorites and options

    private void shift(int by) {
        List<String> f = apps.favorites(); int i = f.indexOf(moving), j = i + by;
        while (j >= 0 && j < f.size() && !installed(f.get(j))) j += by;      // skip apps that are gone
        if (i < 0 || j < 0 || j >= f.size()) return;
        f.add(j, f.remove(i)); apps.save(f); build();
    }
    private boolean installed(String k) { for (Apps.App a : all) if (a.key.equals(k)) return true; return false; }
    private void stopMoving() { if (moving != null) { moving = null; build(); } }

    private void menu(Apps.App a) {
        List<String> f = apps.favorites(); boolean fav = f.contains(a.key); Set<String> h = apps.hidden(); boolean hid = h.contains(a.key);
        LinkedHashMap<String, Runnable> m = new LinkedHashMap<>();
        if (fav) m.put("Move", () -> { moving = a.key; build(); for (Tile t : rows.get(0)) if (t.getTag().equals("fav:" + a.key)) { t.requestFocus(); follow(t, true); } Toast.makeText(this, "Left and right to move, OK when done", Toast.LENGTH_LONG).show(); });
        m.put(fav ? "Remove from favorites" : "Add to favorites", () -> { if (fav) f.remove(a.key); else f.add(a.key); apps.save(f); build(); });
        m.put(hid ? "Show in All apps" : "Hide from All apps", () -> { if (hid) h.remove(a.key); else h.add(a.key); apps.hide(h); build(); });
        Uri pkg = Uri.fromParts("package", a.key, null);
        m.put("App info", () -> go(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkg)));
        if (!a.system) m.put("Uninstall", () -> go(new Intent(Intent.ACTION_DELETE, pkg)));      // Android asks before it removes anything
        show(a.name, m);
    }

    private void options() {
        LinkedHashMap<String, Runnable> m = new LinkedHashMap<>(); boolean on = apps.moving(); Set<String> h = apps.hidden();
        m.put(on ? "Stop the rings" : "Let the rings turn", () -> { apps.prefs.edit().putBoolean("moving", !on).apply(); rings.setMoving(!on); });
        for (Apps.App a : all) if (h.contains(a.key)) m.put("Unhide " + a.name, () -> { h.remove(a.key); apps.hide(h); build(); });
        m.put("Choose the home app", () -> go(new Intent(Settings.ACTION_HOME_SETTINGS)));
        show("Home options", m);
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
        p.setContentView(s); p.setOnDismissListener(x -> { if (panel == p) panel = null; }); panel = p; p.show(); l.getChildAt(1).requestFocus();
    }

    // ---- small things

    private void showTime() {
        Date now = new Date();
        time.setText(new SimpleDateFormat("h:mm a", Locale.US).format(now)); date.setText(new SimpleDateFormat("EEEE, MMMM d", Locale.US).format(now));
    }
    private int px(float dp) { return Math.round(dp * d); }
    private LinearLayout column() { LinearLayout l = new LinearLayout(this); l.setOrientation(LinearLayout.VERTICAL); l.setClipChildren(false); l.setClipToPadding(false); return l; }
    private TextView label(String s, int dp, Typeface f, int color) { TextView t = new TextView(this); t.setText(s); t.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, dp); t.setTypeface(f); t.setTextColor(color); return t; }
}
