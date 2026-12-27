#version 300 es
// The ring clock from the desktop wallpaper (rotor.frag), cut down for a TV: no sound, fewer shadow samples.
precision highp float;
uniform vec4 spinC, spinS;   // outer ring, middle ring, inner ring, hub
uniform vec3 hands;          // radians from 12 o'clock: hours, minutes, seconds
uniform vec2 size;           // of the surface
uniform float intro;         // 0..1 start-up: the clock builds up from the middle outwards
uniform vec2 tear;           // the whole picture torn into strips: how much, which way
uniform float bars;          // 0..10: how many bars of the outer ring are full, on the way to the screensaver
uniform float rim;           // radians: where the outermost ring stands
uniform sampler2D map;
out vec4 color;
const vec2 C = vec2(960.0, 540.0);      // centre of the clock on a 1920x1080 screen
const float ZOOM = 1.26;                 // map units per screen pixel
vec3 M(vec2 q, float lod) {
    float r = dot(q, q);
    if (r > 808201.0) return vec3(0.155, 0.22, 0.0);
    float c = 1.0, s = 0.0;
    if (r > 442225.0) { c = spinC.x; s = spinS.x; } else if (r > 215296.0) { c = spinC.y; s = spinS.y; }
    else if (r > 200704.0) {} else if (r > 87616.0) { c = spinC.z; s = spinS.z; } else if (r > 75076.0) {} else if (r > 14400.0) { c = spinC.w; s = spinS.w; }
    return textureLod(map, vec2(c * q.x + s * q.y, -s * q.x + c * q.y) / 1840.0 + 0.5, lod).rgb;
}
float hand(vec2 q, float r, float a, float tail) {
    float l = length(q), px = 1.3; if (abs(l - r) > 5.4) return 0.0;
    float d = mod(a - atan(q.x, -q.y), 6.2831853);
    return smoothstep(4.0 + px, 4.0 - px, abs(l - r)) * smoothstep(0.0, px / r, d) * smoothstep(tail, tail - px / r, d);
}
// The outermost ring is not in the map: two rails (926 to 964 and 1156 to 1194 units) with five gaps, and a sunken track between them. Below 0 = on a rail.
const float GAP[5] = float[5](0.20, 1.35, 2.90, 3.75, 5.30);
vec2 plate(float r, float a) {
    float g = 1e4; for (int i = 0; i < 5; i++) g = min(g, abs(mod(a - GAP[i] + 3.14159, 6.28318) - 3.14159) * r);
    return vec2(abs(abs(r - 1060.0) - 115.0) - 19.0, 13.0 - g);
}
float hash(vec2 p) { return fract(sin(dot(p, vec2(12.9898, 78.233))) * 43758.5453); }
void main() {
    vec2 screen = vec2(gl_FragCoord.x, size.y - gl_FragCoord.y) / size;
    if (tear.x > 0.0) { float b = floor(screen.y * 18.0); screen.x += (hash(vec2(b, tear.y)) - 0.5) * 0.28 * tear.x * step(0.4, hash(vec2(b + 7.0, tear.y))); }
    vec2 q = (screen * vec2(1920.0, 1080.0) - C) * ZOOM;
    vec3 m = M(q, 0.0); float h = m.r, shade = 0.0;
    float bevel = 0.0, r2 = dot(q, q);
    if (r2 < 857476.0) {      // the map ends here; further out lies only the outermost ring
    float gx = M(q + vec2(1.6, 0), 0.0).r - h, gy = M(q + vec2(0, 1.6), 0.0).r - h;
    bevel = clamp((gx + gy) * 2.1, -0.6, 0.9);
    // Four samples towards the light (top left) carry nearly all of the shadow; the TV's chip has no time for more.
    shade += clamp(M(q + vec2(-15.0, -3.0), 1.5).r - h, 0.0, 1.0) * 0.55 + clamp(M(q + vec2(-3.0, -15.0), 1.5).r - h, 0.0, 1.0) * 0.55;
    shade += clamp(M(q + vec2(-52.0, -12.0), 3.5).r - h, 0.0, 1.0) * 0.40 + clamp(M(q + vec2(-12.0, -52.0), 3.5).r - h, 0.0, 1.0) * 0.40;
    }
    float lit = 1.20 - 0.55 * clamp(length(screen - vec2(0.42, 0.20)), 0.0, 1.1);
    vec3 red = vec3(0.96, 0.17, 0.22), deep = vec3(0.65, 0.05, 0.09), bone = vec3(0.89, 0.84, 0.82);
    vec3 c = m.g * 0.50 * vec3(1.0, 1.0, 1.02) * lit * exp(-shade * 1.7);
    c += max(bevel, 0.0) * 0.24 - max(-bevel, 0.0) * 0.13;
    c = mix(c, deep * lit, m.b * (r2 > 442225.0 ? 0.5 : 1.0));      // the red bar at the end is the mark for "asleep": dim until it is reached
    if (bars > 0.0 && r2 > 508369.0 && r2 < 683929.0) {             // the bars lie 3.21 degrees apart, from 240.65 on the ring, 715 to 825 from the middle
        float r = sqrt(r2), a = degrees(atan(spinC.x * q.x + spinS.x * q.y, spinS.x * q.x - spinC.x * q.y));
        float k = (mod(a, 360.0) - 240.65) / 3.21, i = floor(k + 0.5);
        if (i >= 0.0 && i <= 9.0) {
            float off = abs(k - i) * 3.21 * 0.01745 * r, top = 716.0 + 108.0 * clamp(bars - i, 0.0, 1.0);
            c = mix(c, red * lit * 0.95, smoothstep(9.6, 8.0, off) * smoothstep(top, top - 1.6, r) * smoothstep(714.5, 716.0, r));
        }
    }
    if (r2 > 819025.0) {
        float r = sqrt(r2), a = atan(q.y, q.x) - rim; vec2 e = plate(r, a); float d = max(e.x, e.y), on = smoothstep(0.8, -0.8, d);
        vec2 n = e.x > e.y ? q / r * sign(r - 1060.0) * sign(abs(r - 1060.0) - 115.0) : vec2(-q.y, q.x) / r * sign(sin(a - GAP[0]) + 0.001); float edge = smoothstep(-4.5, -1.0, d) * on, face = dot(n, vec2(-0.6, -0.8));
        vec2 u = q + vec2(-20.0, -14.0); float dark = 0.0; if (on < 1.0) { vec2 f = plate(length(u), atan(u.y, u.x) - rim); dark = smoothstep(14.0, -14.0, max(f.x, f.y)); }
        vec3 metal = vec3(0.155) * lit; float t = abs(mod(a * 57.29578, 3.0) - 1.5) * r / 57.29578;
        metal *= 1.0 - 0.62 * smoothstep(3.6, 2.2, t) * smoothstep(1.0, 0.0, abs(r - 1175.0) - 8.0);      // a scale
        float s = mod(a, 6.28318); metal = mix(metal, deep * lit * 1.1, smoothstep(4.6, 3.2, abs(r - 945.0)) * step(1.6, s) * step(s, 2.05) + smoothstep(4.6, 3.2, abs(r - 945.0)) * step(4.2, s) * step(s, 4.9));
        metal += edge * (face > 0.0 ? 0.11 * face : 0.05 * face); vec3 floor_ = vec3(abs(r - 1060.0) < 115.0 ? 0.030 : 0.050) * lit * (1.0 - 0.75 * dark);
        c = mix(r < 926.0 ? c * (1.0 - 0.5 * smoothstep(905.0, 926.0, r)) : floor_, metal * (r > 1060.0 ? 2.3 : 1.45), on);
    }
    c = mix(c, red * lit, hand(q, 110.0, hands.x, 0.70));
    c = mix(c, red * lit, hand(q, 456.0, hands.y, 1.05));
    c = mix(c, bone * lit * 0.95, hand(q, 286.0, hands.z, 0.56));
    c *= mix(1.0, 0.35, smoothstep(520.0, 1050.0, length(screen * vec2(1920.0, 1080.0) - C)));
    if (intro < 1.0) {
        float r = length(q), at = r > 915.0 ? 0.72 : r > 899.0 ? 0.62 : r > 665.0 ? 0.50 : r > 448.0 ? 0.34 : r > 274.0 ? 0.19 : r > 120.0 ? 0.07 : 0.0;
        float x = clamp((intro - at) / 0.26, 0.0, 1.0); c *= x * x * (3.0 - 2.0 * x) * (1.0 + 1.6 * (1.0 - x));      // comes up a little too bright
    }
    c += (hash(gl_FragCoord.xy) - 0.5) * 0.010;      // keeps dark gradients from banding
    color = vec4(clamp(c, 0.0, 1.0), 1.0);
}
