/*
 * thinn-khi weather ambience, made from scratch (r101): no recordings, no samples, nothing
 * downloaded. Every sound is modelled from how it happens in nature:
 *
 *   rain    - thousands of drops: each a short impact on leaves or ground plus, for some, the
 *             ringing air bubble it traps in water (Minnaert resonance, rising in pitch as it
 *             shrinks); a soft wash of distant drops; drips from eaves.
 *   thunder - a far rumble: low noise in several rolling bursts that fade over seconds.
 *   wind    - pink noise through a slowly wandering band, swelling with gusts; leaves rustle
 *             in the gusts; a faint whistle when it is strong; sand hiss in a dust storm.
 *   birds   - a few distant birds: whistled notes, quick trills and chirps, far away in a room
 *             of trees (lowpass and a small reverb).
 *   crickets- field crickets: a 4-5 kHz tone in pulse trains, several of them, near and far.
 *
 * Usage: synth_ambience <scene> <seconds> <seed> > scene.f32   (mono float32, 44.1 kHz)
 * The output is longer than asked by the crossfade; make_weather_ambience.py folds it into a
 * seamless loop, sets the level and writes the WAV.
 *
 * Build: gcc -O3 -march=native -ffast-math -o synth_ambience synth_ambience.c -lm
 */
#include <math.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>

#define SR 44100.0
#define PI 3.14159265358979f

static uint64_t rs = 88172645463325252ULL;
static inline uint64_t xr(void) { rs ^= rs << 13; rs ^= rs >> 7; rs ^= rs << 17; return rs; }
static inline float U(void) { return (xr() >> 11) * (1.0 / 9007199254740992.0); }
static inline float N(void) { float u = U() + 1e-12f, v = U(); return sqrtf(-2 * logf(u)) * cosf(2 * PI * v); }
static inline float R(float a, float b) { return a + (b - a) * U(); }
static inline float LR(float a, float b) { return expf(logf(a) + (logf(b) - logf(a)) * U()); }

/* RBJ biquad */
typedef struct { float b0, b1, b2, a1, a2, z1, z2; } BQ;
static void bq_set(BQ *q, int type, float f, float Q) {
    float w = 2 * PI * f / SR, c = cosf(w), s = sinf(w), al = s / (2 * Q), a0;
    float b0, b1, b2, a1, a2;
    if (type == 0) { b0 = (1 - c) / 2; b1 = 1 - c; b2 = (1 - c) / 2; }        /* LP */
    else if (type == 1) { b0 = (1 + c) / 2; b1 = -(1 + c); b2 = (1 + c) / 2; } /* HP */
    else { b0 = al; b1 = 0; b2 = -al; }                                          /* BP, 0 dB peak */
    a0 = 1 + al; a1 = -2 * c; a2 = 1 - al;
    q->b0 = b0 / a0; q->b1 = b1 / a0; q->b2 = b2 / a0; q->a1 = a1 / a0; q->a2 = a2 / a0;
}
static void bq_init(BQ *q, int type, float f, float Q) { memset(q, 0, sizeof *q); bq_set(q, type, f, Q); }
static inline float bq(BQ *q, float x) {
    float y = q->b0 * x + q->z1; q->z1 = q->b1 * x - q->a1 * y + q->z2; q->z2 = q->b2 * x - q->a2 * y; return y;
}
static void filt(float *x, long n, int type, float f, float Q) { BQ q; bq_init(&q, type, f, Q); for (long i = 0; i < n; i++) x[i] = bq(&q, x[i]); }

/* pink noise (Kellet) */
typedef struct { float b0, b1, b2, b3, b4, b5, b6; } PK;
static inline float pink(PK *p) {
    float w = N() * .1f;
    p->b0 = .99886f * p->b0 + w * .0555179f; p->b1 = .99332f * p->b1 + w * .0750759f; p->b2 = .96900f * p->b2 + w * .1538520f;
    p->b3 = .86650f * p->b3 + w * .3104856f; p->b4 = .55000f * p->b4 + w * .5329522f; p->b5 = -.7616f * p->b5 - w * .0168980f;
    float y = p->b0 + p->b1 + p->b2 + p->b3 + p->b4 + p->b5 + p->b6 + w * .5362f; p->b6 = w * .115926f; return y * .2f;
}

/* A smooth random curve in [0,1]: values every `step` seconds, cosine-interpolated. */
static float *smooth(long n, float step, float lo, float hi) {
    float *o = malloc(n * sizeof(float)); long k = (long)(step * SR); if (k < 1) k = 1;
    float a = R(lo, hi), b = R(lo, hi);
    for (long i = 0; i < n; i++) {
        if (i % k == 0 && i) { a = b; b = R(lo, hi); }
        float t = (float)(i % k) / k; t = .5f - .5f * cosf(PI * t);
        o[i] = a + (b - a) * t;
    }
    return o;
}

/* ---------- rain ---------- */
/* One water bubble: a sine that rises in pitch as it decays (van den Doel's model). */
static void bubble(float *out, long n, long at, float f0, float amp) {
    float d = .13f * f0 + .0072f * powf(f0, 1.5f);  /* damping, 1/s */
    float rise = R(.05f, .25f) * d;                  /* how fast the pitch climbs */
    long len = (long)(5.f / d * SR); if (len > 6000) len = 6000;
    float ph = 0;
    for (long i = 0; i < len && at + i < n; i++) {
        float t = i / SR, f = f0 * (1 + rise * t);
        ph += 2 * PI * f / SR;
        float env = expf(-d * t) * (i < 22 ? i / 22.f : 1.f);
        out[at + i] += amp * env * sinf(ph);
    }
}
/* One impact: a tiny burst of noise, brighter on leaves, duller on ground. */
static void tick(float *out, long n, long at, float amp, float decay_ms) {
    long len = (long)(decay_ms * 5e-3 * SR);
    float k = 1.f / (decay_ms * 1e-3f * SR);
    for (long i = 0; i < len && at + i < n; i++) out[at + i] += amp * N() * expf(-i * k);
}

/*
 * rate: drops a second near you; bubbles: share that ring; wash: level of the distant drops;
 * drips: eaves dripping (drips a second, 0 for none); bright: share of drops on leaves.
 */
static void rain(float *mix, long n, float rate, float bubbles, float wash, float drips, float bright, float gain) {
    float *near_ = calloc(n, sizeof(float)), *ring = calloc(n, sizeof(float)), *bed = calloc(n, sizeof(float));
    float *swell = smooth(n, 3.5f, .65f, 1.25f);
    /* Drops arrive at random (Poisson), a little more and less with the swell of the shower. */
    double t = 0;
    while (1) {
        long i = (long)(t * SR); if (i >= n) break;
        t += -logf(U() + 1e-9f) / (rate * swell[i]);
        float size = powf(U(), 2.2f);                     /* many small drops, a few big ones */
        float a = .05f + .95f * size;
        if (rate < 10) { /* a drip in still air (fog): only the soft ring, no click */ }
        else if (U() < bright) tick(near_, n, i, a * .55f, R(.25f, .9f));   /* leaves: short, bright */
        else tick(near_, n, i, a * .45f, R(.6f, 2.2f));                     /* ground: longer, duller */
        if (U() < bubbles) bubble(ring, n, i + (long)R(10, 60), LR(1100, 4200) * (1.15f - .4f * size), a * R(.08f, .22f));
    }
    /* Drips from a gutter: slower, lower, each landing in a puddle. */
    if (drips > 0) for (int s = 0; s < 3; s++) {
        double tt = R(0, 1), period = 1. / drips * R(.7f, 1.4f);
        float f = R(650, 1150);
        while (1) {
            long i = (long)(tt * SR); if (i >= n) break;
            bubble(ring, n, i, f * R(.92f, 1.08f), R(.08f, .16f));
            if (rate >= 10) tick(near_, n, i, R(.1f, .2f), 1.5f);
            tt += period * R(.85f, 1.15f);
        }
    }
    /* The rest of the shower, far away: pink noise, softened. */
    PK p = {0}; for (long i = 0; i < n; i++) bed[i] = pink(&p) * swell[i];
    filt(near_, n, 1, 450, .7f); filt(near_, n, 0, 7500, .7f); filt(near_, n, 0, 9000, .6f);
    filt(ring, n, 1, 350, .7f);
    filt(bed, n, 1, 180, .7f); filt(bed, n, 0, 2600, .6f); filt(bed, n, 0, 3800, .6f);
    for (long i = 0; i < n; i++) mix[i] += gain * (near_[i] * .55f + ring[i] + bed[i] * wash);
    free(near_); free(ring); free(bed); free(swell);
}

/* ---------- thunder ---------- */
static void thunder(float *mix, long n, long at, float amp, float dist) {
    long len = (long)(R(5.5f, 8.f) * SR); if (at + len > n) len = n - at; if (len <= 0) return;
    float *x = calloc(len, sizeof(float));
    PK p = {0};
    /* A few rolls, each a swell and a fade, the later ones softer. */
    int rolls = 3 + (int)(U() * 3);
    float starts[6], peaks[6], lens[6];
    for (int r = 0; r < rolls; r++) { starts[r] = r == 0 ? 0 : R(.3f, 3.2f); peaks[r] = r == 0 ? 1 : R(.35f, .8f); lens[r] = R(1.2f, 3.f); }
    float lo = 950 - 600 * dist;   /* phone speakers need the 150-500 Hz part of the rumble */
    BQ a, b; bq_init(&a, 0, lo, .7f); bq_init(&b, 0, lo * .7f, .7f);
    for (long i = 0; i < len; i++) {
        float t = i / SR, e = 0;
        for (int r = 0; r < rolls; r++) {
            float u = t - starts[r]; if (u < 0) continue;
            float atk = .25f + .5f * dist;
            e += peaks[r] * (u < atk ? u / atk : expf(-(u - atk) / lens[r]));
        }
        x[i] = bq(&b, bq(&a, pink(&p) * 3.f)) * e;
    }
    filt(x, len, 1, 28, .7f);
    for (long i = 0; i < len; i++) mix[at + i] += amp * x[i];
    free(x);
}

/* A nearer strike, for the thunder cue: a tearing crack that drops into a long rumble. */
static void strike(float *mix, long n, float near_) {
    long at = (long)(.05 * SR);
    float *c = calloc(n, sizeof(float));
    /* The crack: bursts of noise over a few hundred milliseconds, losing their top as they go. */
    int bursts = 6 + (int)(U() * 6); float when = 0;
    for (int b = 0; b < bursts; b++) {
        long st = at + (long)(when * SR), len = (long)(R(.02f, .09f) * SR); float a = R(.4f, 1.f) * (1 - .06f * b);
        for (long i = 0; i < len && st + i < n; i++) c[st + i] += a * N() * expf(-4.f * i / len);
        when += R(.015f, .07f);
    }
    BQ q; bq_init(&q, 0, 5000, .7f);
    for (long i = 0; i < n; i++) {
        if ((i & 255) == 0) bq_set(&q, 0, 300 + 4500 * expf(-(float)(i - at) / (.35f * SR)) * near_, .7f);
        c[i] = bq(&q, c[i]);
    }
    for (long i = 0; i < n; i++) mix[i] += c[i] * (.5f + .9f * near_);
    thunder(mix, n, at + (long)(R(.05f, .25f) * SR), 2.2f, 1 - near_);
    free(c);
}

/* ---------- wind ---------- */
/*
 * strength 0..1: centre of the band, how hard the gusts are, rustling leaves and whistle.
 * sand: hiss of blown sand (dust storm).
 */
static void wind(float *mix, long n, float strength, float leaves, float whistle, float sand, float gain) {
    float *gust = smooth(n, R(2.f, 3.5f), 0, 1), *drift = smooth(n, 5.f, 0, 1);
    float *body = calloc(n, sizeof(float)), *rust = calloc(n, sizeof(float)), *wh = calloc(n, sizeof(float)), *hiss = calloc(n, sizeof(float));
    PK p = {0}, p2 = {0};
    BQ band; bq_init(&band, 2, 400, .8f);
    BQ w1; bq_init(&w1, 2, 900, 18);
    for (long i = 0; i < n; i++) {
        float g = gust[i] * gust[i] * (3 - 2 * gust[i]);
        float level = .35f + .65f * (strength * g + (1 - strength) * .5f);
        if ((i & 63) == 0) {
            bq_set(&band, 2, 180 + 520 * strength * (.4f + .6f * g) + 120 * drift[i], .6f + .4f * strength);
            bq_set(&w1, 2, 650 + 700 * g * strength + 200 * drift[i], 22);
        }
        float x = pink(&p);
        body[i] = bq(&band, x) * level * 2.2f;
        wh[i] = bq(&w1, pink(&p2)) * g * g * 3.f;
        /* Leaves: short grains of noise, more of them as the gust rises. */
        if (U() < (leaves * (.0015f + .02f * g))) {
            long len = (long)R(80, 900); float a = R(.05f, .35f) * (.3f + g);
            for (long k = 0; k < len && i + k < n; k++) rust[i + k] += a * N() * sinf(PI * k / len);
        }
        if (sand > 0 && U() < sand * (.01f + .06f * g)) {
            long len = (long)R(20, 200); float a = R(.05f, .2f) * (.2f + g);
            for (long k = 0; k < len && i + k < n; k++) hiss[i + k] += a * N() * expf(-3.f * k / len);
        }
    }
    filt(body, n, 1, 60, .7f); filt(body, n, 0, 1800, .7f);
    filt(rust, n, 1, 1500, .7f); filt(rust, n, 0, 7000, .7f);
    filt(hiss, n, 1, 2500, .7f); filt(hiss, n, 0, 9000, .7f);
    for (long i = 0; i < n; i++) mix[i] += gain * (body[i] + rust[i] * leaves * .6f + wh[i] * whistle * .05f + hiss[i] * sand * .7f);
    free(gust); free(drift); free(body); free(rust); free(wh); free(hiss);
}

/* ---------- birds ---------- */
static void note(float *o, long n, long at, float f0, float f1, float dur, float amp, float vib) {
    long len = (long)(dur * SR); float ph = 0;
    for (long i = 0; i < len && at + i < n; i++) {
        float u = (float)i / len, f = f0 + (f1 - f0) * (u * u * (3 - 2 * u)) + vib * f0 * sinf(2 * PI * 28 * i / SR);
        ph += 2 * PI * f / SR;
        float env = sinf(PI * u); env *= env;
        o[at + i] += amp * env * (sinf(ph) + .12f * sinf(2 * ph));
    }
}
/* A few birds far away: each sings a phrase of its own now and then. */
static void birds(float *mix, long n, float many, float gain) {
    float *b = calloc(n, sizeof(float));
    int count = 2 + (int)(many * 3);
    for (int s = 0; s < count; s++) {
        int kind = s % 3; float base = R(2600, 4200), amp = R(.25f, 1.f);
        double t = R(.5f, 4.f);
        while (t < n / SR - 2) {
            long at = (long)(t * SR);
            if (kind == 0) {          /* whistler: two to four sliding notes */
                int k = 2 + (int)(U() * 3); long p = at;
                for (int j = 0; j < k; j++) { float d = R(.14f, .32f); float f = base * R(.85f, 1.2f); note(b, n, p, f, f * R(.9f, 1.15f), d, amp, .004f); p += (long)((d + R(.05f, .14f)) * SR); }
            } else if (kind == 1) {   /* trill: quick falling notes */
                int k = 6 + (int)(U() * 8); long p = at; float d = R(.035f, .06f);
                for (int j = 0; j < k; j++) { note(b, n, p, base * 1.3f, base * .95f, d, amp * .7f, 0); p += (long)(d * 1.35f * SR); }
            } else {                  /* chirps: one or two quick rising notes */
                int k = 1 + (int)(U() * 2); long p = at;
                for (int j = 0; j < k; j++) { note(b, n, p, base * .8f, base * 1.35f, R(.05f, .09f), amp * .8f, 0); p += (long)(R(.12f, .2f) * SR); }
            }
            t += R(2.5f, 7.f) / (.6f + many);
        }
    }
    /* Far away among trees: duller, and a short tail of echoes. */
    filt(b, n, 0, 6000, .7f); filt(b, n, 1, 1500, .7f);
    float *r = calloc(n, sizeof(float));
    long d1 = (long)(.031 * SR), d2 = (long)(.047 * SR), d3 = (long)(.071 * SR), d4 = (long)(.113 * SR);
    for (long i = 0; i < n; i++) {
        float y = b[i];
        if (i >= d1) y += .30f * r[i - d1]; if (i >= d2) y += .22f * r[i - d2];
        if (i >= d3) y += .15f * b[i - d3]; if (i >= d4) y += .10f * r[i - d4];
        r[i] = y * .7f;
    }
    filt(r, n, 0, 4500, .6f);
    for (long i = 0; i < n; i++) mix[i] += gain * (b[i] * .55f + r[i] * .45f);
    free(b); free(r);
}

/* ---------- crickets ---------- */
static void crickets(float *mix, long n, int count, float gain) {
    float *c = calloc(n, sizeof(float));
    for (int s = 0; s < count; s++) {
        float f = R(4100, 5000), amp = s < 2 ? R(.6f, 1.f) : R(.15f, .4f);
        float chirp = R(.38f, .62f);                   /* seconds between chirps */
        int pulses = 3 + (int)(U() * 2);
        double t = R(0, chirp);
        float ph = R(0, 6.28f);
        while (t < n / SR) {
            long at = (long)(t * SR);
            for (int p = 0; p < pulses; p++) {
                long len = (long)(.016 * SR), start = at + (long)(p * .036 * SR);
                for (long i = 0; i < len && start + i < n; i++) {
                    float u = (float)i / len, env = sinf(PI * u);
                    c[start + i] += amp * env * sinf(ph + 2 * PI * f * (start + i) / SR) * (p == pulses - 1 ? .7f : 1.f);
                }
            }
            t += chirp * R(.96f, 1.04f) + (U() < .06f ? R(.5f, 2.5f) : 0);
        }
    }
    filt(c, n, 0, 7000, .7f);
    for (long i = 0; i < n; i++) mix[i] += gain * c[i];
    free(c);
}

/* ---------- scenes ---------- */
static void scene(const char *s, float *m, long n) {
    if (!strcmp(s, "drizzle")) { rain(m, n, 180, .35f, .35f, .9f, .55f, 1); wind(m, n, .15f, .2f, 0, 0, .12f); }
    else if (!strcmp(s, "light_rain")) { rain(m, n, 420, .35f, .55f, .6f, .5f, 1); wind(m, n, .2f, .3f, 0, 0, .12f); }
    else if (!strcmp(s, "moderate_rain")) { rain(m, n, 1100, .32f, .9f, .4f, .5f, 1); wind(m, n, .3f, .3f, 0, 0, .15f); }
    else if (!strcmp(s, "heavy_rain")) { rain(m, n, 2600, .3f, 1.5f, 0, .45f, 1); wind(m, n, .45f, .2f, 0, 0, .2f); }
    else if (!strcmp(s, "thunderstorm")) {
        rain(m, n, 1800, .3f, 1.2f, 0, .45f, 1); wind(m, n, .5f, .3f, .2f, 0, .22f);
        thunder(m, n, (long)(R(1, 4) * SR), 1.6f, .8f); thunder(m, n, (long)(R(13, 17) * SR), 1.2f, .9f);
    } else if (!strcmp(s, "severe_thunderstorm")) {
        rain(m, n, 3200, .3f, 1.8f, 0, .45f, 1); wind(m, n, .8f, .5f, .6f, 0, .35f);
        thunder(m, n, (long)(R(.5f, 2) * SR), 1.8f, .55f); thunder(m, n, (long)(R(9, 11) * SR), 1.2f, .9f); thunder(m, n, (long)(R(17, 19) * SR), 1.4f, .75f);
    } else if (!strcmp(s, "sunny")) { wind(m, n, .18f, .35f, 0, 0, .25f); birds(m, n, .9f, .065f); }
    else if (!strcmp(s, "cloudy_day")) { wind(m, n, .3f, .3f, 0, 0, .3f); birds(m, n, .3f, .05f); }
    else if (!strcmp(s, "clear_night")) { wind(m, n, .1f, .15f, 0, 0, .14f); crickets(m, n, 6, .036f); }
    else if (!strcmp(s, "cloudy_night")) { wind(m, n, .25f, .3f, 0, 0, .22f); crickets(m, n, 3, .03f); }
    else if (!strcmp(s, "fog")) { wind(m, n, .08f, .05f, 0, 0, .2f); rain(m, n, .8f, 1, 0, .2f, 0, .7f); }
    else if (!strcmp(s, "dense_fog")) { wind(m, n, .05f, 0, 0, 0, .2f); rain(m, n, .4f, 1, 0, .1f, 0, .6f); }
    else if (!strcmp(s, "haze")) { wind(m, n, .2f, .2f, 0, 0, .25f); birds(m, n, 0, .025f); }
    else if (!strncmp(s, "strike", 6)) { strike(m, n, s[6] ? (s[6] - '0') / 5.f : .5f); }
    else if (!strcmp(s, "dust_storm")) { wind(m, n, .95f, 0, .5f, .6f, .45f); }
    else if (!strcmp(s, "light_snow")) { wind(m, n, .12f, 0, 0, 0, .22f); }
    else if (!strcmp(s, "moderate_snow")) { wind(m, n, .35f, 0, .15f, 0, .28f); }
    else if (!strcmp(s, "heavy_snow")) { wind(m, n, .85f, 0, .6f, .15f, .38f); }
    else { fprintf(stderr, "unknown scene %s\n", s); exit(2); }
}

int main(int argc, char **argv) {
    if (argc < 4) { fprintf(stderr, "usage: %s scene seconds seed\n", argv[0]); return 2; }
    rs ^= strtoull(argv[3], 0, 10) * 0x9E3779B97F4A7C15ULL; for (int i = 0; i < 20; i++) xr();
    long n = (long)(atof(argv[2]) * SR);
    float *m = calloc(n, sizeof(float));
    scene(argv[1], m, n);
    fwrite(m, sizeof(float), n, stdout);
    return 0;
}
