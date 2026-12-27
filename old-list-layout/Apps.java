package tv.rigel.home;

import android.content.*;
import android.content.pm.*;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.text.TextUtils;
import java.util.*;

/** Installed apps, plus what the user chose: favorites in order, hidden ones, motion. */
final class Apps {
    static final class App { String key, name; ActivityInfo info; ComponentName at; boolean system, tv; Bitmap picture; boolean banner; }
    private static final String[] FIRST = {"com.netflix.ninja", "com.google.android.youtube.tv", "com.amazon.amazonvideo.livingroom",
        "com.stremio.one", "com.disney.disneyplus", "com.hulu.livingroomplus", "com.limelight", "com.tcl.tv"};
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
                App old = known.get(a.key); if (old != null) { a.picture = old.picture; a.banner = old.banner; }
                byPackage.put(a.key, a);
            }
        known.clear(); known.putAll(byPackage);
        List<App> all = new ArrayList<>(byPackage.values());
        all.sort((a, b) -> a.name.compareToIgnoreCase(b.name));
        if (!prefs.contains("favorites")) {
            List<String> f = new ArrayList<>(); for (String p : FIRST) if (byPackage.containsKey(p)) f.add(p);
            save(f);
        }
        return all;
    }

    void forget(String pkg) { synchronized (this) { App a = known.get(pkg); if (a != null) a.picture = null; } }

    /** Banner if the app has one, else its icon. Scaled down here so that a big banner does not stay in memory. */
    void paint(App a) {
        if (a.picture != null) return;
        PackageManager pm = ctx.getPackageManager(); Drawable d = null;
        try { d = a.info.loadBanner(pm); if (d == null) d = a.info.applicationInfo.loadBanner(pm); } catch (RuntimeException | OutOfMemoryError e) { d = null; }
        boolean banner = d != null; if (!banner) d = a.info.loadIcon(pm);
        int w = banner ? 440 : 144, h = w;
        if (banner) h = d.getIntrinsicWidth() > 0 && d.getIntrinsicHeight() > 0 ? Math.max(1, Math.round(w * d.getIntrinsicHeight() / (float) d.getIntrinsicWidth())) : w * 9 / 16;
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); d.setBounds(0, 0, w, h); d.draw(new Canvas(b));
        a.banner = banner; a.picture = b;
    }

    List<String> favorites() { String s = prefs.getString("favorites", ""); return new ArrayList<>(s.isEmpty() ? Collections.<String>emptyList() : Arrays.asList(s.split(","))); }
    void save(List<String> f) { prefs.edit().putString("favorites", TextUtils.join(",", f)).apply(); }
    Set<String> hidden() { return new HashSet<>(prefs.getStringSet("hidden", Collections.<String>emptySet())); }
    void hide(Set<String> h) { prefs.edit().putStringSet("hidden", h).apply(); }
    boolean moving() { return prefs.getBoolean("moving", true); }
}
