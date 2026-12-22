#version 300 es
// The opening film, worked out for every pixel of whatever window it runs in: a dot lights up, rises
// as the sun, one stroke turns into a pane of frosted glass, and both fold back into thinn-khì.
// IntroScore.kt computes the uniforms; lengths are pixels from the middle of the window.
precision highp float;
precision highp int;
uniform vec2 size;
uniform vec4 sun;      // x, y, radius, flatness
uniform vec4 light;    // glow of the dot, reach of the daylight, its softness, its strength
uniform vec4 pane;     // along: middle, half length; across: top edge, bottom edge
uniform vec4 glass;    // presence, solid mint, blur, refraction
uniform vec4 edge;     // unit, lit edge, contact shade, corner
uniform vec4 stroke;   // flash, its head, frost, frame number
uniform vec4 word;     // origin x, y, scale, presence
uniform vec4 segA[19];
uniform float segP[19];
uniform vec4 arcA[5];  // middle x, y, direction of the middle of the arc (cos, sin)
uniform vec4 arcB[5];  // half opening (sin, cos), progress, -
uniform ivec2 parts;   // how many of each are drawn
out vec4 color;

const vec3 D0 = vec3(17., 80., 60.) / 255., D1 = vec3(7., 42., 32.) / 255.;
const vec3 S0 = vec3(169., 239., 208.) / 255., S1 = vec3(61., 183., 140.) / 255., S2 = vec3(10., 91., 67.) / 255.;
const vec3 G0 = vec3(244., 253., 248.) / 255., G1 = vec3(205., 240., 224.) / 255., G2 = vec3(132., 207., 174.) / 255.;
const vec3 Y0 = vec3(255., 230., 128.) / 255., Y1 = vec3(255., 201., 58.) / 255., Y2 = vec3(255., 162., 22.) / 255., YF = vec3(255., 181., 42.) / 255.;
const vec3 WM = vec3(255., 182., 43.) / 255., WL = vec3(255., 227., 158.) / 255., SHADE = vec3(224., 106., 0.) / 255.;
const vec3 MINT = vec3(127., 217., 179.) / 255., INK = vec3(244., 250., 247.) / 255., BLOOM = vec3(244., 255., 227.) / 255.;
const float CA = .7660444, SA = .6427876;

float sat(float x) { return clamp(x, 0., 1.); }
float ss(float x) { x = sat(x); return x * x * (3. - 2. * x); }
vec3 tri(vec3 a, vec3 b, vec3 c, float m, float t) {
    t = sat(t);
    if (t < m) { float q = t / m; return mix(a, b, .5 * (ss(q) + q)); }
    float q = (t - m) / (1. - m); return mix(b, c, .5 * (ss(q) + q));
}
float erf_(float x) { float s = x * x; float q = s * (1.2732395 + .147 * s) / (1. + .147 * s); return sign(x) * sqrt(max(0., 1. - exp(-q))); }
float softDisc(float d, float r, float sg) { float k = 1. / (1.41421 * sg); return .5 * (erf_((d + r) * k) - erf_((d - r) * k)); }
uint hash(uint x) { x ^= x >> 16u; x *= 0x7feb352du; x ^= x >> 15u; x *= 0x846ca68bu; x ^= x >> 16u; return x; }

void main() {
    vec2 at = vec2(gl_FragCoord.x, size.y - gl_FragCoord.y);
    vec2 p = at - .5 * size;
    float hd = .5 * length(size), K = edge.x, R = sun.z;
    vec3 c = mix(D0, D1, ss(length(p) / hd));
    vec2 d = p - sun.xy; float ds = length(d);

    // Daylight spreads from the sun.
    float day = light.w * ss((light.y - ds) / light.z + .5);
    if (day > 0.) {
        vec3 sky = tri(S0, S1, S2, .5, .5 + (.55 * p.x + .50 * p.y) / (1.55 * hd));
        sky = mix(sky, BLOOM, .26 * exp(-(ds * ds) / (4.4 * R * R + 1.)));
        float e = exp(-ds / (R * 1.6 + 60. * K));
        vec3 md = vec3(43., 174., 124.) / 255. + vec3(.16, .05, 0.) * e;
        c = mix(mix(c, md, day), mix(md, sky, day), day);
    }
    // The halo of the dot while it is still dark.
    if (light.x > 0.) {
        float q = max(ds - R, 0.) / (R * 1.5 + 14. * K), h = light.x * exp(-q * 1.9) * (1. - day);
        c += (vec3(1., .78, .30) - c) * h * vec3(.55, .45, .25);
    }
    vec2 un = vec2(p.x * CA + p.y * SA, p.x * SA - p.y * CA);   // along and across the stroke
    float up = (d.x * SA - d.y * CA) / max(R, 1.);
    vec3 behind = c, disc = mix(tri(Y0, Y1, Y2, .42, (.95 - up) / 1.70), YF, sun.w);

    float hl = pane.y, nt = pane.z, nb = pane.w, ht = .5 * (nt - nb);
    float sc = sat(R - ds + .5);
    if (sc > 0.) {
        vec3 s = disc;
        if (glass.x > 0. && edge.z > 0.) {
            float q = (un.y - nt) / (120. * K);
            if (q > -.05) {
                q = max(q, 0.); float a = q < .35 ? .42 - .8 * q : .14 * (1. - (q - .35) / .65);
                s = mix(s, SHADE, sat(a) * edge.z * ss((hl - abs(un.x - pane.x)) / (60. * K) + .5));
            }
        }
        c = mix(c, s, sc);
    }

    if (glass.x > 0.) {
        float rad = min(min(hl, ht), max(ht * edge.w, min(ht, 8. * K)));
        vec2 q = vec2(abs(un.x - pane.x) - (hl - rad), abs(un.y - .5 * (nt + nb)) - (ht - rad));
        float a = sat(.5 - (length(max(q, 0.)) + min(max(q.x, q.y), 0.) - rad)) * glass.x;
        if (stroke.x > 0.) {
            float e = abs(un.y - nt), in_ = ss((stroke.y - un.x) / (180. * K)) * ss((un.x - (stroke.y - 1500. * K)) / (1300. * K));
            c = mix(c, vec3(1.), sat(stroke.x * in_ * (exp(-e / (16. * K)) * .65 + exp(-e / (70. * K)) * .28)));
        }
        if (a > 0.) {
            vec3 g = tri(G0, G1, G2, .45, (nt - un.y) / max(760. * K, hd * 1.15));
            // What lies behind, seen through glass that frosts over.
            float v = sat(softDisc(length(d + vec2(SA, -CA) * glass.w), R, max(glass.z, .7)));
            g = mix(g, mix(WL, WM, pow(max(v, 1e-5), .8)), v);
            g = mix(mix(mix(behind, disc, v), G0, .30), g, ss(stroke.z * 1.6));
            if (edge.y > 0.) {
                float e = (nt - un.y) / (34. * K);
                if (e < 1. && e > -.1) { e = max(e, 0.); g = mix(g, vec3(1.), edge.y * (e < .3 ? .85 - 1.7666667 * e : .32 * (1. - (e - .3) / .7))); }
                g = mix(g, vec3(1.), sat(2.7 * K + .5 - abs(nt - un.y - 2. * K)) * .95 * edge.y);
                float f = (un.y - nb) / (26. * K);
                if (f < 1. && f >= 0.) g = mix(g, vec3(1.), .55 * (1. - f) * (1. - f) * edge.y);
            }
            c = mix(c, mix(g, MINT, glass.y), a);
        }
    }

    // The letters, drawn stroke by stroke.
    if (parts.x > 0 && word.w > 0.) {
        vec2 w = (p - word.xy) / word.z;
        if (w.x > -20. && w.x < 860. && w.y > -175. && w.y < 20.) {
            float best = 0.;
            for (int i = 0; i < 19; i++) {
                if (i >= parts.x) break;
                vec2 b = segA[i].zw - segA[i].xy, q = w - segA[i].xy;
                q -= b * sat(dot(q, b) / max(dot(b, b), 1e-4));
                best = max(best, sat((10.5 * min(1., segP[i] * 1.2) - length(q)) * word.z + .5) * sat(segP[i] * 4.));
            }
            for (int i = 0; i < 5; i++) {
                if (i >= parts.y) break;
                vec2 q = w - arcA[i].xy; vec2 m = arcA[i].zw, o = arcB[i].xy;
                q = vec2(abs(q.x * m.y - q.y * m.x), q.x * m.x + q.y * m.y);
                float r = arcB[i].w, e = o.y * q.x > o.x * q.y ? length(q - o * r) : abs(length(q) - r);
                best = max(best, sat((10.5 * min(1., arcB[i].z * 1.2) - e) * word.z + .5) * sat(arcB[i].z * 4.));
            }
            c = mix(c, INK, best * word.w);
        }
    }
    // Triangular dither keeps the gradients free of bands.
    ivec2 g = ivec2(at); uint h = hash(uint(g.x * 1973 + g.y * 9277 + (int(stroke.w) & 7) * 26699) | 1u);
    float n = (float(h & 0xffffu) - float(h >> 16u)) / 65536. * .9;
    color = vec4(clamp(c, 0., 1.) + n / 255., 1.);
}
