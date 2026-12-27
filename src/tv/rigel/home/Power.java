package tv.rigel.home;

import android.app.*;
import android.content.*;
import android.os.*;
import android.util.Log;

/** Watches the TV being turned off and on. Runs all the time, also while another app is open; that is why it is a service. */
public final class Power extends Service {
    static long woke, dreamEnd = -60000;      // when the screen came on, when the screensaver ended by a key
    static boolean dreaming;
    static Home home;
    private final Handler main = new Handler(Looper.getMainLooper());
    private PowerManager power;
    private Notification note;

    private final BroadcastReceiver events = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            String a = i.getAction(); Log.i("RigelHome", a.substring(a.lastIndexOf('.') + 1) + ", interactive " + power.isInteractive());
            if (Intent.ACTION_SCREEN_OFF.equals(a)) {
                woke = 0; dreamEnd = -60000; getSharedPreferences("home", 0).edit().putBoolean("asleep", true).apply(); homeSoon(1200);
            } else if (Intent.ACTION_DREAMING_STARTED.equals(a)) dreaming = true;
            else if (Intent.ACTION_DREAMING_STOPPED.equals(a)) {
                dreaming = false; boolean on = power.isInteractive(); dreamEnd = on ? SystemClock.uptimeMillis() : -60000;
                if (!on) homeSoon(600);      // with the screen already off, the TV was really turned off
            } else {
                main.removeCallbacks(goHome); woke = SystemClock.uptimeMillis(); if (home != null) home.greet();
            }
        }
    };

    /** The TV always wakes up in the app that was open last. So go home while it is off: then it wakes up here, and an app
        that the PC opens at power-on (Moonlight) still comes out on top. */
    private final Runnable goHome = () -> {
        if (dreaming || power.isInteractive()) return;      // only the screensaver: the film behind it stays open
        Log.i("RigelHome", "off: going home");
        try { startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).setPackage(getPackageName()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); }
        catch (RuntimeException e) { Log.w("RigelHome", "could not go home", e); }
    };
    private void homeSoon(long ms) {
        power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "asherontv:home").acquire(ms + 3000);
        main.removeCallbacks(goHome); main.postDelayed(goHome, ms);
    }

    @Override public void onCreate() {
        super.onCreate(); power = getSystemService(PowerManager.class);
        getSystemService(NotificationManager.class).createNotificationChannel(new NotificationChannel("power", "Start on AsheronTV", NotificationManager.IMPORTANCE_MIN));
        note = new Notification.Builder(this, "power").setSmallIcon(R.drawable.icon).setContentTitle("AsheronTV").setContentText("Starts here when the TV is turned on").build();
        IntentFilter f = new IntentFilter(Intent.ACTION_SCREEN_OFF);
        for (String a : new String[] {Intent.ACTION_SCREEN_ON, Intent.ACTION_DREAMING_STARTED, Intent.ACTION_DREAMING_STOPPED}) f.addAction(a);
        registerReceiver(events, f);
    }
    @Override public int onStartCommand(Intent i, int flags, int id) { startForeground(1, note); return START_STICKY; }      // Android wants this after every start, also when it already runs
    @Override public void onDestroy() { super.onDestroy(); unregisterReceiver(events); main.removeCallbacksAndMessages(null); }
    @Override public IBinder onBind(Intent i) { return null; }
}
