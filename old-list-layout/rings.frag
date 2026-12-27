#version 300 es
// The ring clock from the desktop wallpaper (rotor.frag), cut down for a TV: no sound, fewer shadow samples.
precision highp float;
uniform vec4 spinC, spinS;   // outer ring, middle ring, inner ring, hub
uniform vec3 hands;          // radians from 12 o'clock: hours, minutes, seconds
uniform vec2 size;           // of the surface
uniform float dim;           // 0..1: darker while the lists are scrolled over it
uniform sampler2D map;
out vec4 color;
const vec2 C = vec2(1405.0, 455.0);      // centre of the clock on a 1920x1080 screen
const float ZOOM = 1.18;                 // map units per screen pixel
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
float hash(vec2 p) { return fract(sin(dot(p, vec2(12.9898, 78.233))) * 43758.5453); }
void main() {
    vec2 screen = vec2(gl_FragCoord.x, size.y - gl_FragCoord.y) / size;
    vec2 q = (screen * vec2(1920.0, 1080.0) - C) * ZOOM;
    vec3 m = M(q, 0.0); float h = m.r, shade = 0.0;
    float gx = M(q + vec2(1.6, 0), 0.0).r - h, gy = M(q + vec2(0, 1.6), 0.0).r - h;
    float bevel = clamp((gx + gy) * 2.1, -0.6, 0.9);
    // Four samples towards the light (top left) carry nearly all of the shadow; the TV's chip has no time for more.
    shade += clamp(M(q + vec2(-15.0, -3.0), 1.5).r - h, 0.0, 1.0) * 0.55 + clamp(M(q + vec2(-3.0, -15.0), 1.5).r - h, 0.0, 1.0) * 0.55;
    shade += clamp(M(q + vec2(-52.0, -12.0), 3.5).r - h, 0.0, 1.0) * 0.40 + clamp(M(q + vec2(-12.0, -52.0), 3.5).r - h, 0.0, 1.0) * 0.40;
    float lit = 1.20 - 0.55 * clamp(length(screen - vec2(0.55, 0.15)), 0.0, 1.1);
    vec3 red = vec3(0.96, 0.17, 0.22), deep = vec3(0.65, 0.05, 0.09), bone = vec3(0.89, 0.84, 0.82);
    vec3 c = m.g * 0.50 * vec3(1.0, 1.0, 1.02) * lit * exp(-shade * 1.7);
    c += max(bevel, 0.0) * 0.24 - max(-bevel, 0.0) * 0.13;
    c = mix(c, deep * lit, m.b);
    c = mix(c, red * lit, hand(q, 110.0, hands.x, 0.70));
    c = mix(c, red * lit, hand(q, 456.0, hands.y, 1.05));
    c = mix(c, bone * lit * 0.95, hand(q, 286.0, hands.z, 0.56));
    c *= mix(0.30, 1.0, smoothstep(0.05, 0.55, screen.x)) * mix(1.0, 0.45, smoothstep(0.45, 1.0, screen.y)) * (1.0 - 0.6 * dim);
    c += (hash(gl_FragCoord.xy) - 0.5) * 0.010;      // keeps dark gradients from banding
    color = vec4(clamp(c, 0.0, 1.0), 1.0);
}
