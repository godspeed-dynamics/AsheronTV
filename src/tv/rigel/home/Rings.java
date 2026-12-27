package tv.rigel.home;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.opengl.GLES30;
import android.opengl.GLSurfaceView;
import android.opengl.GLUtils;
import android.os.SystemClock;
import android.util.Log;
import android.view.Choreographer;
import java.io.InputStream;
import java.util.Calendar;
import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;

/** The live ring clock behind everything. Drawn at 960x540 (720p was too much for this TV: 28 fps, uneven) and scaled up by the screen hardware. */
final class Rings extends GLSurfaceView implements GLSurfaceView.Renderer {
    private static final int FRAME = 33, STILL = 1000;      // ms between pictures: moving, not moving
    private static final float PARK = 50;                   // degrees: all bars of the outer ring stand between the time and the top edge
    private volatile long used = SystemClock.uptimeMillis(), sleepAfter = 300000;
    private float bars;
    private float rim = 20, before = PARK;                 // the outermost ring: the other way round, geared to the outer one
    private int rimAt, barsAt, introAt, tearAt, program, spinC, spinS, hands, size, width, height;
    private final float[] turn = {PARK, -40, 75, 10}, cos = new float[4], sin = new float[4];
    private float push;      // a surge that dies down
    private double clock = Math.random() * 1000;      // seconds, for the drifting load
    private long last;
    private volatile boolean moving = true;
    private volatile long busyUntil;
    private volatile float intro = 1, tear, tearSeed;
    final float[] drift = new float[4];      // degrees a second each ring would turn on the desktop; Stage uses it when idle
    private boolean running;
    private long drawn;
    /** In step with the screen: every second refresh while moving, else once a second. */
    private final Choreographer.FrameCallback beat = new Choreographer.FrameCallback() {
        @Override public void doFrame(long now) {
            if (!running) return;
            boolean busy = moving || now < busyUntil || intro < 1 || tear > 0;
            if (now - drawn > (FRAME - 8) * 1000000L) { drawn = now; requestRender(); }
            if (busy) Choreographer.getInstance().postFrameCallback(this); else Choreographer.getInstance().postFrameCallbackDelayed(this, STILL);
        }
    };

    Rings(Context c) {
        super(c);
        setEGLContextClientVersion(3);
        setEGLConfigChooser(8, 8, 8, 0, 0, 0);
        setPreserveEGLContextOnPause(true);
        getHolder().setFixedSize(960, 540);
        setRenderer(this);
        setRenderMode(RENDERMODE_WHEN_DIRTY);
        setFocusable(false);
    }

    /** A key was pressed: the count to the screensaver starts again. */
    void used() { used = SystemClock.uptimeMillis(); }
    void sleepAfter(int ms) { sleepAfter = Math.max(10000, ms); }
    void setMoving(boolean on) { if (!on) queueEvent(() -> turn[0] = PARK); moving = on; kick(); }
    /** Start-up: how much of the clock is there, and how badly the picture is torn. */
    void intro(float there, float torn, float seed) { boolean change = there != intro || torn != tear; intro = there; tear = torn; tearSeed = seed; if (change && !moving) kick(); }
    /** The three inner rings turn with the plates that lie on them. */
    void follow(float a, float b, float c) {
        if (a == turn[1] && b == turn[2] && c == turn[3]) return;
        turn[1] = a; turn[2] = b; turn[3] = c; boolean asleep = !moving && System.nanoTime() > busyUntil; busyUntil = System.nanoTime() + 300000000L; if (asleep) kick();
    }
    /** The outer ring surges (on the desktop: a bass note). */
    void kick(float p) { if (moving) queueEvent(() -> push = Math.min(1.3f, push + p)); }
    void start() { onResume(); running = true; kick(); }
    void stop() { running = false; Choreographer.getInstance().removeFrameCallback(beat); onPause(); }
    private void kick() { if (running) { Choreographer.getInstance().removeFrameCallback(beat); Choreographer.getInstance().postFrameCallback(beat); } }

    @Override public void onSurfaceCreated(GL10 gl, EGLConfig config) {
        String vert = "#version 300 es\nvoid main(){vec2 p=vec2(gl_VertexID==1?3.0:-1.0,gl_VertexID==2?3.0:-1.0);gl_Position=vec4(p,0.0,1.0);}";
        program = GLES30.glCreateProgram();
        GLES30.glAttachShader(program, compile(GLES30.GL_VERTEX_SHADER, vert));
        GLES30.glAttachShader(program, compile(GLES30.GL_FRAGMENT_SHADER, read(R.raw.rings)));
        GLES30.glLinkProgram(program);
        spinC = GLES30.glGetUniformLocation(program, "spinC"); spinS = GLES30.glGetUniformLocation(program, "spinS");
        rimAt = GLES30.glGetUniformLocation(program, "rim"); barsAt = GLES30.glGetUniformLocation(program, "bars"); introAt = GLES30.glGetUniformLocation(program, "intro"); tearAt = GLES30.glGetUniformLocation(program, "tear");
        hands = GLES30.glGetUniformLocation(program, "hands"); size = GLES30.glGetUniformLocation(program, "size");
        int[] t = new int[1]; GLES30.glGenTextures(1, t, 0); GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, t[0]);
        BitmapFactory.Options o = new BitmapFactory.Options(); o.inScaled = false;
        Bitmap b = BitmapFactory.decodeResource(getResources(), R.drawable.rings, o);
        GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, b, 0); b.recycle();
        GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D);
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR_MIPMAP_LINEAR);
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR);
    }

    @Override public void onSurfaceChanged(GL10 gl, int w, int h) { width = w; height = h; GLES30.glViewport(0, 0, w, h); }

    @Override public void onDrawFrame(GL10 gl) {
        long now = System.nanoTime(); float t = last == 0 ? 0 : Math.min(0.2f, (now - last) / 1e9f); last = now;
        if (moving) spin(t);
        float full = intro < 1 ? 0 : Math.min(10, (SystemClock.uptimeMillis() - used) * 10f / sleepAfter);
        bars = full > bars && full - bars < 0.5f ? full : bars + (full - bars) * (1 - (float) Math.exp(-t * 7));      // a key lets them run empty
        for (int i = 0; i < 4; i++) {
            double a = Math.toRadians(turn[i]); cos[i] = (float) Math.cos(a); sin[i] = (float) Math.sin(a);
        }
        Calendar c = Calendar.getInstance();
        double s = c.get(Calendar.HOUR) * 3600 + c.get(Calendar.MINUTE) * 60 + c.get(Calendar.SECOND);
        double x = Math.min(1, c.get(Calendar.MILLISECOND) / 300.0) - 1, step = moving ? 1 + 2.4 * x * x * x + 1.4 * x * x : 1;
        s += step - 1;      // the hand clicks to the new second, a little too far and back
        double y = 1 - Math.max(0, Math.min(1, (intro - 0.25) / 0.75)), swing = 1 - y * y * y;      // start-up: the hands swing round from 12
        GLES30.glUseProgram(program);
        GLES30.glUniform4fv(spinC, 1, cos, 0); GLES30.glUniform4fv(spinS, 1, sin, 0);
        GLES30.glUniform3f(hands, rad((s / 120 % 360) * swing), rad((s / 10 % 360) * swing), rad((s * 6 % 360) * swing));
        float moved = turn[0] - before; before = turn[0]; if (moved > 180) moved -= 360; if (moved < -180) moved += 360; rim = (rim - moved * 0.75f) % 360;
        GLES30.glUniform1f(rimAt, (float) Math.toRadians(rim)); GLES30.glUniform1f(barsAt, bars); GLES30.glUniform1f(introAt, intro); GLES30.glUniform2f(tearAt, tear, tearSeed);
        GLES30.glUniform2f(size, width, height);
        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 3);
    }

    /** Same formulas as RingClock.qml on the desktop. An app may not read the TV's load, so a slow drift stands in for it. */
    private void spin(float t) {
        clock += t; Calendar c = Calendar.getInstance(); float h = c.get(Calendar.HOUR_OF_DAY) + c.get(Calendar.MINUTE) / 60f;
        float night = h >= 23 || h < 5.5f ? 1 : h >= 20 ? (h - 20) / 3 : h < 7.5f ? (7.5f - h) / 2 : 0, calm = 1 - 0.5f * night;
        float cpu = drift(0.05f, 0.45f, 23, 0), gpu = drift(0.15f, 0.80f, 31, 2), heat = drift(0, 0.4f, 67, 4);
        if (SystemClock.uptimeMillis() - used > Math.min(15000, sleepAfter / 10) && intro >= 1) {      // glides, always forwards, to where the bars can be read
            float way = ((PARK - turn[0]) % 360 + 360) % 360; if (way > 359) way -= 360;
            turn[0] = (turn[0] + Math.signum(way) * Math.min(Math.abs(way), Math.min(Math.abs(way) * 1.1f, 34) * t)) % 360;
        } else turn[0] = (turn[0] + t * (calm + 26 * cpu + 85 * push)) % 360;
        drift[1] = -(calm * 1.5f + 30 * gpu); drift[2] = calm * 2.5f; drift[3] = -(calm * 5 + 20 * heat);
        push = push < 0.01f ? 0 : push * (float) Math.exp(-t * 6);
    }
    /** Wanders between two values; two waves that never line up, so it does not repeat visibly. */
    private float drift(float lo, float hi, double period, double at) {
        double w = 0.5 + 0.3 * Math.sin(clock * 2 * Math.PI / period + at) + 0.2 * Math.sin(clock * 2 * Math.PI / (period * 0.37) + at * 2);
        return lo + (hi - lo) * (float) w;
    }

    private static float rad(double deg) { return (float) Math.toRadians(((deg % 360) + 360) % 360); }

    private static int compile(int type, String src) {
        int s = GLES30.glCreateShader(type); GLES30.glShaderSource(s, src); GLES30.glCompileShader(s);
        int[] ok = new int[1]; GLES30.glGetShaderiv(s, GLES30.GL_COMPILE_STATUS, ok, 0);
        if (ok[0] == 0) Log.e("RigelHome", "shader: " + GLES30.glGetShaderInfoLog(s));
        return s;
    }

    private String read(int id) {
        try (InputStream in = getResources().openRawResource(id)) {
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream(); byte[] b = new byte[8192];
            for (int n; (n = in.read(b)) > 0; ) out.write(b, 0, n);
            return out.toString("UTF-8");
        } catch (java.io.IOException e) { throw new RuntimeException(e); }
    }
}
