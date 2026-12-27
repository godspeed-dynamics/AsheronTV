package tv.rigel.home;

import android.content.*;
import android.content.pm.*;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.text.TextUtils;
import java.util.*;

/** Installed apps, plus what the user chose: their order, hidden ones, motion. */
final class Apps {
    static final class App { String key, name; ActivityInfo info; ComponentName at; boolean system, tv, own;      // own: the arcade game, a part of this app
        Bitmap plate; int places;      // places: how the ring was divided when the plate was painted
    }
    private static final String[] FIRST = {"com.netflix.ninja", "com.google.android.youtube.tv", "com.amazon.amazonvideo.livingroom",
        "com.stremio.one", "com.disney.disneyplus", "com.hulu.livingroomplus", "com.limelight", "com.tcl.tv"};
    private static final String PLAY = "tv.rigel.home/play";
    private final Context ctx;
    final SharedPreferences prefs;
    private final Map<String, App> known = new HashMap<>();      // keeps pictures between reloads

    Apps(Context c) { ctx = c; prefs = c.getSharedPreferences("home", 0); }

    /** Everything that can be opened, by name. Called off the main thread. */
    synchronized List<App> load() {
        PackageManager pm = ctx.getPackageManager(); Map<String, App> byPackage = new LinkedHashMap<>();
        for (String cat : new String[] {Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER})
            for (ResolveInfo r : pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(cat), 0)) {
                ActivityInfo i = r.activityInfo; boolean tv = cat.equals(Intent.CATEGORY_LEANBACK_LAUNCHER);
                boolean system = (i.applicationInfo.flags & ApplicationInfo.FLAG_SYSTEM) != 0;
                if (i.packageName.equals(ctx.getPackageName()) || byPackage.containsKey(i.packageName) || !tv && system) continue;
                App a = new App(); a.info = i; a.tv = tv; a.system = system; a.key = i.packageName;
                a.at = new ComponentName(i.packageName, i.name); a.name = r.loadLabel(pm).toString().trim();
                App old = known.get(a.key); if (old != null) { a.plate = old.plate; a.places = old.places; }
                byPackage.put(a.key, a);
            }
        try {      // the game is not an app of its own, but it looks like one
            App a = new App(); a.at = new ComponentName(ctx, Play.class); a.info = pm.getActivityInfo(a.at, 0); a.tv = a.system = a.own = true; a.key = PLAY; a.name = a.info.loadLabel(pm).toString();
            App old = known.get(a.key); if (old != null) { a.plate = old.plate; a.places = old.places; }
            byPackage.put(a.key, a);
        } catch (PackageManager.NameNotFoundException e) { throw new IllegalStateException(e); }
        known.clear(); known.putAll(byPackage);
        List<App> all = new ArrayList<>(byPackage.values());
        all.sort((a, b) -> a.name.compareToIgnoreCase(b.name));
        List<String> first = order(); if (first.isEmpty()) first = Arrays.asList(FIRST);      // then the rest by name
        List<App> sorted = new ArrayList<>(); for (String k : first) { App a = byPackage.get(k); if (a != null && !sorted.contains(a)) sorted.add(a); }
        for (App a : all) if (!sorted.contains(a)) sorted.add(a);
        return sorted;
    }

    void forget(String pkg) { synchronized (this) { App a = known.get(pkg); if (a != null) a.plate = null; } }

    /** Banner if the app has one, else its icon. Scaled down here so that a big banner does not stay in memory. */
    void paint(App a, Wheel ring) {
        if (a.plate != null && a.places == ring.slots) return;
        PackageManager pm = ctx.getPackageManager(); Drawable d = null;
        try { d = a.info.loadBanner(pm); if (d == null) d = a.info.applicationInfo.loadBanner(pm); } catch (RuntimeException | OutOfMemoryError e) { d = null; }
        boolean banner = d != null; if (!banner) d = a.info.loadIcon(pm);
        int w = banner ? 440 : 144, h = w;
        if (banner) h = d.getIntrinsicWidth() > 0 && d.getIntrinsicHeight() > 0 ? Math.max(1, Math.round(w * d.getIntrinsicHeight() / (float) d.getIntrinsicWidth())) : w * 9 / 16;
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); d.setBounds(0, 0, w, h); d.draw(new Canvas(b));
        a.plate = Plates.app(ring, b, banner, a.name); a.places = ring.slots; b.recycle();
    }

    List<String> order() { String s = prefs.getString("favorites", ""); return new ArrayList<>(s.isEmpty() ? Collections.<String>emptyList() : Arrays.asList(s.split(","))); }
    void save(List<String> f) { prefs.edit().putString("favorites", TextUtils.join(",", f)).apply(); }
    Set<String> hidden() { return new HashSet<>(prefs.getStringSet("hidden", Collections.<String>emptySet())); }
    void hide(Set<String> h) { prefs.edit().putStringSet("hidden", h).apply(); }
    boolean moving() { return prefs.getBoolean("moving", true); }
}
