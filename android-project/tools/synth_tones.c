/*
 * thinn-khi alarm and notification tones (r106). Every sound is synthesised here, note by note,
 * from physical and FM models: no recordings, no samples, no third-party melodies.
 *
 * Reads a score on stdin (written by tools/make_tones.py), writes stereo float32 to stdout.
 *
 *   rate <hz>                         sample rate
 *   length <s>                        seconds to render
 *   window <start> <end>              seconds that are written out (loops: the middle cycle)
 *   reverb <rt60> <damp> <predelay_ms> <size>
 *   delay <seconds> <feedback> <tone_hz>
 *   eq <low_db> <high_db>
 *   hpf <hz>                          master high-pass (phone speakers cannot play the lowest octave)
 *   master rms|peak <db> <ceiling_db>  level of the written window, then a look-ahead limiter
 *   n <inst> <t> <midi> <dur> <vel> <pan> <reverb> <delay> [seed]
 *     notes with the same seed are rendered sample-for-sample alike (their noise too), so a loop's
 *     repeated cycles are identical and its loop point has no seam
 *
 * Build: gcc -O3 -march=native -ffast-math -o synth_tones synth_tones.c -lm
 */
#include <math.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>

#define PI 3.14159265358979f
#define TAU 6.28318530717959f
static float SR = 44100.f;
static long LEN;
static float *dl, *dr, *rv, *dy;        /* dry L/R, reverb send (mono), delay send (mono) */
static uint64_t rs = 0x9E3779B97F4A7C15ULL;
static inline float U(void) { rs ^= rs << 13; rs ^= rs >> 7; rs ^= rs << 17; return (float)((rs >> 11) * (1.0 / 9007199254740992.0)); }
static inline float W(void) { return U() * 2.f - 1.f; }
static float hz(float m) { return 440.f * powf(2.f, (m - 69.f) / 12.f); }

/* One note's output goes to the dry bus with an equal-power pan, plus reverb and delay sends. */
typedef struct { long at; float gl, gr, sr, sd; } Out;
static Out out_for(float t, float pan, float rev, float dly) {
    Out o; float p = (fminf(1, fmaxf(-1, pan)) + 1) * .25f * PI;
    o.at = lroundf(t * SR); o.gl = cosf(p); o.gr = sinf(p); o.sr = rev; o.sd = dly; return o;
}
static inline void put(const Out *o, long i, float v) {
    long k = o->at + i; if (k < 0 || k >= LEN) return;
    dl[k] += v * o->gl; dr[k] += v * o->gr; rv[k] += v * o->sr; dy[k] += v * o->sd;
}
static inline void put2(const Out *o, long i, float l, float r) {
    long k = o->at + i; if (k < 0 || k >= LEN) return;
    dl[k] += l * o->gl * 1.414f; dr[k] += r * o->gr * 1.414f; rv[k] += (l + r) * .5f * o->sr; dy[k] += (l + r) * .5f * o->sd;
}
static float release(float t, float dur, float rate) { return t <= dur ? 1.f : expf(-(t - dur) * rate); }
static float attack(long i, float ms) { float n = ms * .001f * SR; return i < n ? (float)i / n : 1.f; }

/* ---- state-variable filter (Chamberlin, run twice per sample for stability) ---- */
typedef struct { float lp, bp; } Svf;
static float svf(Svf *s, float x, float fc, float q, int mode) {
    float f = 2.f * sinf(PI * fminf(fc, SR * .22f) / (2.f * SR)), d = 1.f / q, hp = 0;
    for (int k = 0; k < 2; k++) { hp = x - s->lp - d * s->bp; s->bp += f * hp; s->lp += f * s->bp; }
    return mode == 0 ? s->lp : mode == 1 ? s->bp : hp;
}

/* ---- modal bars: marimba, vibraphone, glockenspiel, celesta, kalimba, music box, steel pan, chimes ---- */
typedef struct { int n; float ratio[6], amp[6], decay[6]; float click, tremolo, bend, hardness; } Modal;
static void modal(const Modal *m, float t0, float midi, float dur, float vel, float pan, float rev, float dly) {
    Out o = out_for(t0, pan, rev, dly);
    float f = hz(midi), hi = fmaxf(.6f, powf(f / 523.f, .35f));
    float tail = 0; for (int k = 0; k < m->n; k++) tail = fmaxf(tail, 7.f / (m->decay[k] * hi));
    long n = (long)((fminf(tail, dur + 6.f) + .05f) * SR);
    float ph[6] = {0}, inc[6], a[6], d[6];
    for (int k = 0; k < m->n; k++) {
        float fk = f * m->ratio[k];
        inc[k] = TAU * fk / SR;
        a[k] = fk < SR * .45f ? m->amp[k] * (k == 0 ? 1.f : powf(vel, m->hardness)) : 0;
        d[k] = m->decay[k] * hi;
        ph[k] = U() * .3f;
    }
    Svf noise = {0};
    for (long i = 0; i < n; i++) {
        float t = i / SR, y = 0;
        float bend = m->bend != 0 ? powf(2.f, m->bend * expf(-t * 60.f) / 1200.f) : 1.f;
        for (int k = 0; k < m->n; k++) { if (a[k] == 0) continue; y += a[k] * sinf(ph[k]) * expf(-t * d[k]); ph[k] += inc[k] * bend; }
        if (m->tremolo > 0) y *= 1.f - m->tremolo * (.5f + .5f * sinf(TAU * 5.6f * t));
        if (i < (long)(.006f * SR)) y += m->click * vel * svf(&noise, W(), f * 3.f, 1.2f, 1) * (1.f - i / (.006f * SR));
        y *= release(t, dur, 7.f) * attack(i, .7f);
        put(&o, i, y * vel * .5f);
    }
}
static const Modal MARIMBA = {3, {1, 3.99f, 10.65f}, {1, .32f, .1f}, {2.6f, 9.f, 22.f}, .35f, 0, 0, 1.4f};
static const Modal VIBES   = {3, {1, 4.f, 10.f}, {1, .22f, .05f}, {.9f, 4.f, 12.f}, .12f, .32f, 0, 1.2f};
static const Modal GLOCK   = {4, {1, 2.76f, 5.40f, 8.93f}, {1, .38f, .18f, .08f}, {1.1f, 3.2f, 6.f, 10.f}, .25f, 0, 0, 1.f};
static const Modal CELESTA = {4, {1, 2.f, 3.f, 4.17f}, {1, .3f, .1f, .06f}, {2.2f, 5.f, 9.f, 13.f}, .1f, 0, 0, 1.3f};
static const Modal KALIMBA = {3, {1, 6.27f, 17.6f}, {1, .22f, .07f}, {2.f, 10.f, 24.f}, .4f, 0, 0, 1.2f};
static const Modal MUSICBOX= {4, {1, 2.99f, 5.77f, 9.2f}, {1, .2f, .12f, .05f}, {1.3f, 3.5f, 7.f, 12.f}, .5f, 0, 0, 1.f};
static const Modal STEEL   = {4, {1, 2.f, 3.f, 3.98f}, {1, .5f, .28f, .12f}, {2.4f, 3.6f, 5.5f, 8.f}, .3f, 0, 22.f, 1.1f};
static const Modal TUBULAR = {5, {1, 2.76f, 5.4f, 8.93f, 13.34f}, {1, .5f, .35f, .2f, .1f}, {.45f, .9f, 1.6f, 2.6f, 4.f}, .2f, 0, 0, 1.f};

/* ---- plucked strings (Karplus-Strong with a fractional allpass and a wooden body) ---- */
static void string(int nylon, float t0, float midi, float dur, float vel, float pan, float rev, float dly) {
    Out o = out_for(t0, pan, rev, dly);
    float f = hz(midi), period = SR / f;
    int L = (int)floorf(period - .5f); if (L < 2) L = 2;
    float frac = period - .5f - L, c = (1 - frac) / (1 + frac);
    float *line = calloc(L + 2, sizeof(float));
    Svf ex = {0}; float bright = 1500.f + 6000.f * vel * (nylon ? .45f : 1.f);
    for (int i = 0; i < L; i++) line[i] = svf(&ex, W(), bright, .7f, 0);
    int pos = (int)(L * (nylon ? .18f : .12f)); for (int i = L - 1; i >= pos && pos > 0; i--) line[i] -= .7f * line[i - pos];
    float t60 = nylon ? 2.4f * powf(196.f / f, .4f) : 4.f * powf(262.f / f, .45f);
    float g = powf(10.f, -3.f / (t60 * f));
    long n = (long)((fminf(t60 * 1.3f, dur + 2.5f)) * SR);
    float ap = 0, prev = 0; int w = 0;
    Svf b1 = {0}, b2 = {0}, b3 = {0};
    for (long i = 0; i < n; i++) {
        float t = i / SR;
        float x = line[w];
        float lp = .5f * (x + prev); prev = x;
        float y = c * (lp - ap) + ap;
        ap = lp;
        float damp = release(t, dur, 9.f);
        line[w] = y * g;
        w = (w + 1) % L;
        float s = x;
        if (nylon) s = .55f * s + .5f * svf(&b1, s, 102.f, 4.f, 1) + .35f * svf(&b2, s, 215.f, 3.f, 1) + .18f * svf(&b3, s, 420.f, 2.5f, 1);
        else s = .8f * s + .25f * svf(&b1, s, 240.f, 2.f, 1);
        put(&o, i, s * vel * .9f * damp);
    }
    free(line);
}

/* ---- piano: three slightly detuned strings, stretched partials, two-stage decay, hammer ---- */
static void piano(float t0, float midi, float dur, float vel, float pan, float rev, float dly) {
    Out o = out_for(t0, pan, rev, dly);
    float f = hz(midi), B = .00035f * powf(f / 262.f, .6f), scale = powf(262.f / f, .35f);
    enum { P = 14 }; float inc[P][3], a[P], fast[P], slow[P], ph[P][3];
    float soft = .55f - .35f * vel;
    for (int k = 1; k <= P; k++) {
        float fk = f * k * sqrtf(1.f + B * k * k);
        a[k - 1] = fk < SR * .42f ? powf(k, -.95f) * expf(-(k - 1) * soft) : 0;
        fast[k - 1] = (2.4f + .55f * k) / scale; slow[k - 1] = (.32f + .1f * k) / scale;
        for (int s = 0; s < 3; s++) { float cents = (s - 1) * .7f; inc[k - 1][s] = TAU * fk * powf(2.f, cents / 1200.f) / SR; ph[k - 1][s] = U() * TAU; }
    }
    long n = (long)((dur + 1.6f) * SR); Svf hm = {0};
    for (long i = 0; i < n; i++) {
        float t = i / SR, y = 0;
        for (int k = 0; k < P; k++) {
            if (a[k] == 0) continue;
            float env = .62f * expf(-t * fast[k]) + .38f * expf(-t * slow[k]);
            y += a[k] * env * (sinf(ph[k][0]) + sinf(ph[k][1]) + sinf(ph[k][2])) * .33f;
            for (int s = 0; s < 3; s++) ph[k][s] += inc[k][s];
        }
        if (i < (long)(.005f * SR)) y += .1f * vel * svf(&hm, W(), 900.f, .8f, 0) * (1 - i / (.005f * SR));
        y *= release(t, dur, 10.f) * attack(i, 1.2f);
        put(&o, i, y * vel * .55f);
    }
}

/* ---- electric piano (FM tine) with suitcase tremolo panning ---- */
static void epiano(float t0, float midi, float dur, float vel, float pan, float rev, float dly) {
    Out o = out_for(t0, 0, rev, dly);
    float f = hz(midi), decay = .7f + f / 900.f;
    long n = (long)((dur + 1.4f) * SR);
    float pc = U() * TAU, pm = 0, pt = 0, pc2 = U() * TAU;
    float ic = TAU * f / SR, ic2 = TAU * f * 1.0009f / SR, it = TAU * f * 14.f / SR, lfo = U() * TAU;
    for (long i = 0; i < n; i++) {
        float t = i / SR;
        float I1 = vel * 1.5f * expf(-t * 2.6f) + .18f, I2 = vel * .55f * expf(-t * 28.f);
        float mod = I1 * sinf(pm) + I2 * sinf(pt);
        float y = .5f * sinf(pc + mod) + .5f * sinf(pc2 + mod * .9f);
        pc += ic; pc2 += ic2; pm += ic; pt += it;
        y *= expf(-t * decay) * release(t, dur, 7.f) * attack(i, 1.5f) * vel * .5f;
        float trem = .5f + .32f * sinf(lfo + TAU * 4.3f * t) + pan * .3f;
        put2(&o, i, y * (1 - trem) * 1.2f, y * trem * 1.2f);
    }
}

/* ---- polyBLEP saw for pads and plucks ---- */
static inline float blep(float t, float dt) {
    if (t < dt) { t /= dt; return t + t - t * t - 1.f; }
    if (t > 1.f - dt) { t = (t - 1.f) / dt; return t * t + t + t + 1.f; }
    return 0;
}
static void pad(float t0, float midi, float dur, float vel, float pan, float rev, float dly, float bright, float att) {
    Out o = out_for(t0, pan, rev, dly);
    const float det[6] = {-14, -7, -2.5f, 2.5f, 7, 14};
    float ph[6], inc[6]; for (int v = 0; v < 6; v++) { ph[v] = U(); inc[v] = hz(midi) * powf(2.f, det[v] / 1200.f) / SR; }
    long n = (long)((dur + 1.6f) * SR); Svf fl = {0}, fr = {0}; float lfo = U() * TAU;
    for (long i = 0; i < n; i++) {
        float t = i / SR, l = 0, r = 0;
        float vib = 1.f + .0025f * sinf(TAU * 4.8f * t) * fminf(1, t / .8f);
        for (int v = 0; v < 6; v++) {
            float s = 2.f * ph[v] - 1.f - blep(ph[v], inc[v] * vib);
            ph[v] += inc[v] * vib; if (ph[v] >= 1) ph[v] -= 1;
            if (v & 1) r += s; else l += s;
        }
        float cut = bright * (1.f + .18f * sinf(lfo + TAU * .23f * t));
        l = svf(&fl, l, cut, .75f, 0); r = svf(&fr, r, cut * 1.04f, .75f, 0);
        float env = fminf(1, t / att) * release(t, dur, 1.6f) * vel * .085f;
        put2(&o, i, l * env, r * env);
    }
}
static void pluck(float t0, float midi, float dur, float vel, float pan, float rev, float dly) {
    Out o = out_for(t0, pan, rev, dly);
    float ph1 = U(), ph2 = U(), ps = 0, f = hz(midi);
    float i1 = f * 1.004f / SR, i2 = f * .996f / SR;
    long n = (long)((dur + .9f) * SR); Svf fl = {0};
    for (long i = 0; i < n; i++) {
        float t = i / SR;
        float s = (2 * ph1 - 1 - blep(ph1, i1)) + (2 * ph2 - 1 - blep(ph2, i2)) + .6f * sinf(ps);
        ph1 += i1; if (ph1 >= 1) ph1 -= 1; ph2 += i2; if (ph2 >= 1) ph2 -= 1; ps += TAU * f * .5f / SR;
        float cut = 260.f + (900.f + 5200.f * vel) * expf(-t * 11.f);
        float y = svf(&fl, s, cut, 1.1f, 0) * expf(-t * 2.2f) * release(t, dur, 9.f) * attack(i, 1.f);
        put(&o, i, y * vel * .32f);
    }
}

/* ---- flute: breathy sine with a chiff, delayed vibrato ---- */
static void flute(float t0, float midi, float dur, float vel, float pan, float rev, float dly) {
    Out o = out_for(t0, pan, rev, dly);
    float f = hz(midi), ph = 0; long n = (long)((dur + .5f) * SR); Svf br = {0};
    for (long i = 0; i < n; i++) {
        float t = i / SR;
        float vib = 1.f + .004f * sinf(TAU * 5.2f * t) * fminf(1, fmaxf(0, (t - .25f) / .4f));
        float bend = powf(2.f, -25.f * expf(-t * 30.f) / 1200.f);
        float y = sinf(ph) + .22f * sinf(2 * ph) + .07f * sinf(3 * ph);
        ph += TAU * f * vib * bend / SR;
        float env = fminf(1, t / .06f) * (1.f + .15f * expf(-t * 12.f)) * release(t, dur, 14.f);
        float breath = svf(&br, W(), f * 2.f, 1.5f, 1) * (.18f + .5f * expf(-t * 25.f));
        put(&o, i, (y * .6f + breath) * env * vel * .42f);
    }
}

/* ---- bells: Risset additive bell; glass: FM bell with a bright sheen ---- */
static void bell(float t0, float midi, float dur, float vel, float pan, float rev, float dly) {
    Out o = out_for(t0, pan, rev, dly);
    static const float r[11] = {.56f, .56f, .92f, .92f, 1.19f, 1.7f, 2.f, 2.74f, 3.f, 3.76f, 4.07f};
    static const float off[11] = {0, 1, 0, 1.7f, 0, 0, 0, 0, 0, 0, 0};
    static const float a[11] = {1, .67f, 1, 1.8f, 2.67f, 1.67f, 1.46f, 1.33f, 1.33f, 1, 1.33f};
    static const float d[11] = {1, .9f, .65f, .55f, .325f, .35f, .25f, .2f, .15f, .1f, .075f};
    float f = hz(midi) / 1.19f, T = fmaxf(1.2f, dur) * 2.2f; long n = (long)(T * SR); float ph[11] = {0};
    for (long i = 0; i < n; i++) {
        float t = i / SR, y = 0;
        for (int k = 0; k < 11; k++) { float fk = f * r[k] + off[k]; if (fk > SR * .45f) continue; y += a[k] * sinf(ph[k]) * expf(-t / (d[k] * T * .32f)); ph[k] += TAU * fk / SR; }
        put(&o, i, y * attack(i, .8f) * vel * .07f);
    }
}
static void glass(float t0, float midi, float dur, float vel, float pan, float rev, float dly) {
    Out o = out_for(t0, pan, rev, dly);
    float f = hz(midi), pc = 0, pm = 0, ps = 0; long n = (long)((dur + 2.6f) * SR);
    for (long i = 0; i < n; i++) {
        float t = i / SR;
        float I = vel * 2.2f * expf(-t * 7.f) + .25f;
        float y = sinf(pc + I * sinf(pm)) * expf(-t * 1.5f) + .28f * sinf(ps) * expf(-t * 3.2f);
        pc += TAU * f / SR; pm += TAU * f * 3.5f / SR; ps += TAU * f * 2.003f / SR;
        put(&o, i, y * release(t, dur, 3.f) * attack(i, .5f) * vel * .4f);
    }
}

/* ---- water drop, air swell ---- */
static void drop(float t0, float midi, float vel, float pan, float rev, float dly) {
    Out o = out_for(t0, pan, rev, dly);
    float f = hz(midi), ph = 0; long n = (long)(.35f * SR);
    for (long i = 0; i < n; i++) {
        float t = i / SR, fr = f * (1.f + 1.1f * (1.f - expf(-t * 45.f)));
        float y = sinf(ph) * expf(-t * 22.f) * attack(i, .4f); ph += TAU * fr / SR;
        put(&o, i, y * vel * .5f);
    }
}
static void air(float t0, float midi, float dur, float vel, float pan, float rev, float dly) {
    Out o = out_for(t0, pan, rev, dly);
    long n = (long)(dur * SR); Svf a = {0}, b = {0};
    for (long i = 0; i < n; i++) {
        float t = i / SR, x = t / dur, cut = hz(midi) * (1.f + 1.5f * x);
        float env = sinf(PI * fminf(1, x)) * sinf(PI * fminf(1, x));
        put2(&o, i, svf(&a, W(), cut, 2.f, 1) * env * vel * .2f, svf(&b, W(), cut * 1.1f, 2.f, 1) * env * vel * .2f);
    }
}

/* ---- bass: round sine with a little bite ---- */
static void bass(float t0, float midi, float dur, float vel, float pan, float rev, float dly) {
    Out o = out_for(t0, pan, rev, dly);
    float f = hz(midi), ph = 0, ps = U(); long n = (long)((dur + .3f) * SR); Svf fl = {0};
    for (long i = 0; i < n; i++) {
        float t = i / SR;
        float saw = 2 * ps - 1 - blep(ps, f / SR); ps += f / SR; if (ps >= 1) ps -= 1;
        float y = sinf(ph) + .25f * sinf(2 * ph) + .35f * svf(&fl, saw, 380.f + 900.f * vel * expf(-t * 9.f), .9f, 0);
        ph += TAU * f / SR;
        put(&o, i, y * expf(-t * .9f) * release(t, dur, 22.f) * attack(i, 3.f) * vel * .34f);
    }
}

/* ---- soft drums ---- */
static void drum(const char *k, float t0, float vel, float pan, float rev) {
    Out o = out_for(t0, pan, rev, 0); Svf a = {0}, b = {0};
    if (!strcmp(k, "kick")) {
        long n = (long)(.45f * SR); float ph = 0;
        for (long i = 0; i < n; i++) { float t = i / SR, f = 46.f + 95.f * expf(-t * 28.f);
            float y = sinf(ph) * expf(-t * 7.5f) + .08f * svf(&a, W(), 2500.f, 1, 1) * expf(-t * 160.f); ph += TAU * f / SR;
            put(&o, i, y * vel * .45f * attack(i, .5f)); }
    } else if (!strcmp(k, "snare")) {
        long n = (long)(.3f * SR); float ph = 0;
        for (long i = 0; i < n; i++) { float t = i / SR;
            float y = .45f * sinf(ph) * expf(-t * 22.f) + .6f * svf(&a, W(), 3800.f, .7f, 1) * expf(-t * 17.f); ph += TAU * 185.f / SR;
            put(&o, i, y * vel * .3f); }
    } else if (!strcmp(k, "rim")) {
        long n = (long)(.08f * SR);
        for (long i = 0; i < n; i++) { float t = i / SR; put(&o, i, svf(&a, W(), 1900.f, 6.f, 1) * expf(-t * 60.f) * vel * .55f); }
    } else if (!strcmp(k, "brush")) {
        long n = (long)(.35f * SR);
        for (long i = 0; i < n; i++) { float t = i / SR; float y = svf(&a, W(), 5200.f, .6f, 0) - svf(&b, W(), 900.f, .6f, 0) * .3f;
            put(&o, i, y * fminf(1, t / .012f) * expf(-t * 9.f) * vel * .16f); }
    } else if (!strcmp(k, "hat")) {
        long n = (long)(.09f * SR);
        for (long i = 0; i < n; i++) { float t = i / SR; put(&o, i, svf(&a, W(), 8200.f, .7f, 2) * expf(-t * 48.f) * vel * .13f); }
    } else if (!strcmp(k, "ohat")) {
        long n = (long)(.4f * SR);
        for (long i = 0; i < n; i++) { float t = i / SR; put(&o, i, svf(&a, W(), 7600.f, .7f, 2) * expf(-t * 8.f) * vel * .09f); }
    } else if (!strcmp(k, "shaker")) {
        long n = (long)(.12f * SR);
        for (long i = 0; i < n; i++) { float t = i / SR; put(&o, i, svf(&a, W(), 6400.f, 1.5f, 1) * fminf(1, t / .018f) * expf(-t * 30.f) * vel * .16f); }
    } else if (!strcmp(k, "snap")) {
        long n = (long)(.1f * SR);
        for (long i = 0; i < n; i++) { float t = i / SR; put(&o, i, svf(&a, W(), 2600.f, 3.f, 1) * expf(-t * 45.f) * vel * .5f); }
    } else if (!strcmp(k, "clap")) {
        long n = (long)(.25f * SR);
        for (long i = 0; i < n; i++) { float t = i / SR, burst = t < .03f ? (fmodf(t, .01f) < .004f ? 1.f : .25f) : expf(-(t - .03f) * 20.f);
            put(&o, i, svf(&a, W(), 1500.f, 1.8f, 1) * burst * vel * .45f); }
    }
}

/* ---- reverb: 8-line feedback delay network with input diffusion and damping ---- */
typedef struct { float *b; int n, w; } Line;
static float line_tap(Line *l) { return l->b[l->w]; }
static void line_push(Line *l, float v) { l->b[l->w] = v; l->w = (l->w + 1) % l->n; }
static void reverb(float rt60, float damp, float predelay_ms, float size, float *wl, float *wr) {
    static const int base[8] = {1123, 1291, 1447, 1619, 1783, 1931, 2083, 2251};
    static const int apl[4] = {142, 107, 379, 277};
    Line L[8], A[4], P; float g[8], lp[8] = {0};
    float k = SR / 44100.f;
    for (int i = 0; i < 8; i++) { L[i].n = (int)(base[i] * size * k); L[i].b = calloc(L[i].n, sizeof(float)); L[i].w = 0; g[i] = powf(10.f, -3.f * L[i].n / (rt60 * SR)); }
    for (int i = 0; i < 4; i++) { A[i].n = (int)(apl[i] * k); A[i].b = calloc(A[i].n, sizeof(float)); A[i].w = 0; }
    P.n = (int)(predelay_ms * .001f * SR) + 1; P.b = calloc(P.n, sizeof(float)); P.w = 0;
    float hl = 0, hr = 0, ll = 0, lr = 0, hpc = expf(-TAU * 160.f / SR), lpc = expf(-TAU * 9000.f / SR);
    for (long n = 0; n < LEN; n++) {
        float x = line_tap(&P); line_push(&P, rv[n]);
        for (int i = 0; i < 4; i++) { float d = line_tap(&A[i]), v = x + .6f * d; line_push(&A[i], v); x = d - .6f * v; }
        float s[8];
        for (int i = 0; i < 8; i++) { float y = line_tap(&L[i]); lp[i] += (1 - damp) * (y - lp[i]); s[i] = lp[i]; }
        for (int h = 1; h < 8; h <<= 1)
            for (int i = 0; i < 8; i += h << 1)
                for (int j = i; j < i + h; j++) { float a = s[j], b = s[j + h]; s[j] = a + b; s[j + h] = a - b; }
        for (int i = 0; i < 8; i++) line_push(&L[i], s[i] * .35355339f * g[i] + x * ((i & 1) ? -.35f : .35f));
        float ol = lp[0] - lp[2] + lp[4] - lp[6] + .5f * (lp[1] + lp[5]);
        float orr = lp[1] - lp[3] + lp[5] - lp[7] + .5f * (lp[2] - lp[6]);
        hl = hpc * (hl + ol - ll); ll = ol; hr = hpc * (hr + orr - lr); lr = orr;
        wl[n] = hl; wr[n] = hr;
    }
    float zl = 0, zr = 0;
    for (long n = 0; n < LEN; n++) { zl += (1 - lpc) * (wl[n] - zl); zr += (1 - lpc) * (wr[n] - zr); wl[n] = zl; wr[n] = zr; }
    for (int i = 0; i < 8; i++) free(L[i].b);
    for (int i = 0; i < 4; i++) free(A[i].b);
    free(P.b);
}

/* ---- ping-pong delay ---- */
static void delay_fx(float sec, float fb, float tone, float *wl, float *wr) {
    int n = (int)(sec * SR); if (n < 1) return;
    float *bl = calloc(n, sizeof(float)), *br = calloc(n, sizeof(float)); int w = 0; float zl = 0, zr = 0, c = 1 - expf(-TAU * tone / SR);
    for (long i = 0; i < LEN; i++) {
        float ol = bl[w], orr = br[w];
        zl += c * (ol - zl); zr += c * (orr - zr);
        bl[w] = dy[i] + zr * fb; br[w] = zl * fb;
        w = (w + 1) % n; wl[i] += zl; wr[i] += zr;
    }
    free(bl); free(br);
}

/* ---- biquads for the master ---- */
typedef struct { float b0, b1, b2, a1, a2, x1, x2, y1, y2; } Bq;
static Bq shelf(float f, float db, int high) {
    float A = powf(10.f, db / 40.f), w = TAU * f / SR, cw = cosf(w), sw = sinf(w), al = sw / 2.f * sqrtf(2.f), sa = 2 * sqrtf(A) * al; Bq q = {0}; float a0;
    if (high) { q.b0 = A * ((A + 1) + (A - 1) * cw + sa); q.b1 = -2 * A * ((A - 1) + (A + 1) * cw); q.b2 = A * ((A + 1) + (A - 1) * cw - sa);
        a0 = (A + 1) - (A - 1) * cw + sa; q.a1 = 2 * ((A - 1) - (A + 1) * cw); q.a2 = (A + 1) - (A - 1) * cw - sa; }
    else { q.b0 = A * ((A + 1) - (A - 1) * cw + sa); q.b1 = 2 * A * ((A - 1) - (A + 1) * cw); q.b2 = A * ((A + 1) - (A - 1) * cw - sa);
        a0 = (A + 1) + (A - 1) * cw + sa; q.a1 = -2 * ((A - 1) + (A + 1) * cw); q.a2 = (A + 1) + (A - 1) * cw - sa; }
    q.b0 /= a0; q.b1 /= a0; q.b2 /= a0; q.a1 /= a0; q.a2 /= a0; return q;
}
static Bq highpass(float f) {
    float w = TAU * f / SR, cw = cosf(w), al = sinf(w) / (2 * .7071f), a0 = 1 + al; Bq q = {0};
    q.b0 = (1 + cw) / 2 / a0; q.b1 = -(1 + cw) / a0; q.b2 = (1 + cw) / 2 / a0; q.a1 = -2 * cw / a0; q.a2 = (1 - al) / a0; return q;
}
static float bq(Bq *q, float x) { float y = q->b0 * x + q->b1 * q->x1 + q->b2 * q->x2 - q->a1 * q->y1 - q->a2 * q->y2; q->x2 = q->x1; q->x1 = x; q->y2 = q->y1; q->y1 = y; return y; }

typedef struct { char inst[16]; float t, m, d, v, p, r, y; unsigned seed; } Ev;

int main(void) {
    char line[512], mmode[8] = "peak";
    float length = 10, ws = 0, we = -1, rt = 1.6f, damp = .35f, pre = 18, size = 1, dsec = 0, dfb = 0, dtone = 3500, eqlo = 0, eqhi = 0;
    float mlevel = -3, mceil = -1.5f, hpf = 28.f;
    Ev *ev = NULL; int ne = 0, cap = 0;
    while (fgets(line, sizeof line, stdin)) {
        Ev e;
        if (sscanf(line, "rate %f", &SR) == 1) continue;
        if (sscanf(line, "length %f", &length) == 1) continue;
        if (sscanf(line, "window %f %f", &ws, &we) == 2) continue;
        if (sscanf(line, "reverb %f %f %f %f", &rt, &damp, &pre, &size) == 4) continue;
        if (sscanf(line, "delay %f %f %f", &dsec, &dfb, &dtone) == 3) continue;
        if (sscanf(line, "eq %f %f", &eqlo, &eqhi) == 2) continue;
        if (sscanf(line, "hpf %f", &hpf) == 1) continue;
        if (sscanf(line, "master %7s %f %f", mmode, &mlevel, &mceil) == 3) continue;
        int got = sscanf(line, "n %15s %f %f %f %f %f %f %f %u", e.inst, &e.t, &e.m, &e.d, &e.v, &e.p, &e.r, &e.y, &e.seed);
        if (got >= 8) {
            if (got == 8) e.seed = (unsigned)ne;
            if (ne == cap) { cap = cap ? cap * 2 : 256; ev = realloc(ev, cap * sizeof(Ev)); }
            ev[ne++] = e;
        }
    }
    LEN = (long)(length * SR);
    dl = calloc(LEN, sizeof(float)); dr = calloc(LEN, sizeof(float)); rv = calloc(LEN, sizeof(float)); dy = calloc(LEN, sizeof(float));
    for (int i = 0; i < ne; i++) {
        Ev *e = &ev[i]; const char *k = e->inst;
        uint64_t z = (uint64_t)e->seed * 0x9E3779B97F4A7C15ULL + 0x632BE59BD9B4E019ULL;
        z = (z ^ (z >> 30)) * 0xBF58476D1CE4E5B9ULL; z = (z ^ (z >> 27)) * 0x94D049BB133111EBULL; rs = (z ^ (z >> 31)) | 1;
        if (!strcmp(k, "marimba")) modal(&MARIMBA, e->t, e->m, e->d, e->v, e->p, e->r, e->y);
        else if (!strcmp(k, "vibes")) modal(&VIBES, e->t, e->m, e->d, e->v, e->p, e->r, e->y);
        else if (!strcmp(k, "glock")) modal(&GLOCK, e->t, e->m, e->d, e->v, e->p, e->r, e->y);
        else if (!strcmp(k, "celesta")) modal(&CELESTA, e->t, e->m, e->d, e->v, e->p, e->r, e->y);
        else if (!strcmp(k, "kalimba")) modal(&KALIMBA, e->t, e->m, e->d, e->v, e->p, e->r, e->y);
        else if (!strcmp(k, "musicbox")) modal(&MUSICBOX, e->t, e->m, e->d, e->v, e->p, e->r, e->y);
        else if (!strcmp(k, "steel")) modal(&STEEL, e->t, e->m, e->d, e->v, e->p, e->r, e->y);
        else if (!strcmp(k, "tubular")) modal(&TUBULAR, e->t, e->m, e->d, e->v, e->p, e->r, e->y);
        else if (!strcmp(k, "harp")) string(0, e->t, e->m, e->d, e->v, e->p, e->r, e->y);
        else if (!strcmp(k, "nylon")) string(1, e->t, e->m, e->d, e->v, e->p, e->r, e->y);
        else if (!strcmp(k, "piano")) piano(e->t, e->m, e->d, e->v, e->p, e->r, e->y);
        else if (!strcmp(k, "ep")) epiano(e->t, e->m, e->d, e->v, e->p, e->r, e->y);
        else if (!strcmp(k, "pad")) pad(e->t, e->m, e->d, e->v, e->p, e->r, e->y, 1800.f, .5f);
        else if (!strcmp(k, "strings")) pad(e->t, e->m, e->d, e->v, e->p, e->r, e->y, 2600.f, .35f);
        else if (!strcmp(k, "warmpad")) pad(e->t, e->m, e->d, e->v, e->p, e->r, e->y, 900.f, .8f);
        else if (!strcmp(k, "pluck")) pluck(e->t, e->m, e->d, e->v, e->p, e->r, e->y);
        else if (!strcmp(k, "flute")) flute(e->t, e->m, e->d, e->v, e->p, e->r, e->y);
        else if (!strcmp(k, "bell")) bell(e->t, e->m, e->d, e->v, e->p, e->r, e->y);
        else if (!strcmp(k, "glass")) glass(e->t, e->m, e->d, e->v, e->p, e->r, e->y);
        else if (!strcmp(k, "drop")) drop(e->t, e->m, e->v, e->p, e->r, e->y);
        else if (!strcmp(k, "air")) air(e->t, e->m, e->d, e->v, e->p, e->r, e->y);
        else if (!strcmp(k, "bass")) bass(e->t, e->m, e->d, e->v, e->p, e->r, e->y);
        else drum(k, e->t, e->v, e->p, e->r);
    }
    float *wl = calloc(LEN, sizeof(float)), *wr = calloc(LEN, sizeof(float));
    reverb(rt, damp, pre, size, wl, wr);
    if (dsec > 0) delay_fx(dsec, dfb, dtone, wl, wr);
    Bq h1 = highpass(hpf), h2 = highpass(hpf), lo1 = shelf(180.f, eqlo, 0), lo2 = shelf(180.f, eqlo, 0), hi1 = shelf(3800.f, eqhi, 1), hi2 = shelf(3800.f, eqhi, 1);
    /* gentle glue compressor (stereo-linked RMS) */
    float env = 0, gain = 1, at = expf(-1.f / (.015f * SR)), rl = expf(-1.f / (.22f * SR)), ec = expf(-1.f / (.03f * SR));
    for (long n = 0; n < LEN; n++) {
        float l = dl[n] + wl[n], r = dr[n] + wr[n];
        l = bq(&hi1, bq(&lo1, bq(&h1, l))); r = bq(&hi2, bq(&lo2, bq(&h2, r)));
        env = ec * env + (1 - ec) * (l * l + r * r) * .5f;
        float lvl = 10.f * log10f(env + 1e-12f), over = lvl - (-20.f), want = over > 0 ? powf(10.f, -over * (1 - 1 / 1.8f) / 20.f) : 1.f;
        gain = want < gain ? at * gain + (1 - at) * want : rl * gain + (1 - rl) * want;
        dl[n] = l * gain; dr[n] = r * gain;
    }
    long s0 = lroundf(ws * SR), s1 = we > 0 ? lroundf(we * SR) : LEN; if (s1 > LEN) s1 = LEN;
    /* level of the written window: RMS or peak */
    double acc = 0; float pk = 1e-9f;
    for (long n = s0; n < s1; n++) { acc += (double)dl[n] * dl[n] + (double)dr[n] * dr[n]; pk = fmaxf(pk, fmaxf(fabsf(dl[n]), fabsf(dr[n]))); }
    float rms = sqrtf((float)(acc / (2.0 * (s1 - s0) + 1)));
    float k = !strcmp(mmode, "rms") ? powf(10.f, mlevel / 20.f) / (rms + 1e-9f) : powf(10.f, mlevel / 20.f) / pk;
    /* look-ahead limiter, offline: min-hold over +-la, box-smoothed (never above the need), slow release */
    float c = powf(10.f, mceil / 20.f); long la = (long)(.002f * SR), w2 = 2 * la + 1;
    float *req = malloc(LEN * sizeof(float)), *hold = malloc(LEN * sizeof(float));
    for (long n = 0; n < LEN; n++) { float a = fmaxf(fabsf(dl[n]), fabsf(dr[n])) * k; req[n] = a > c ? c / a : 1.f; }
    for (long n = 0; n < LEN; n++) { float m = 1; for (long j = n - la; j <= n + la; j++) if (j >= 0 && j < LEN && req[j] < m) m = req[j]; hold[n] = m; }
    float g = 1, rel = 1 - expf(-1.f / (.12f * SR));
    float *o = malloc((s1 - s0) * 2 * sizeof(float));
    for (long n = 0; n < LEN; n++) {
        double run = 0; for (long j = n - la; j <= n + la; j++) run += (j >= 0 && j < LEN) ? hold[j] : 1.f;
        float s = (float)(run / w2); if (s > hold[n]) s = hold[n];
        g = fminf(s, g + (1 - g) * rel);
        if (n >= s0 && n < s1) { o[(n - s0) * 2] = dl[n] * k * g; o[(n - s0) * 2 + 1] = dr[n] * k * g; }
    }
    fwrite(o, sizeof(float), (s1 - s0) * 2, stdout);
    return 0;
}
