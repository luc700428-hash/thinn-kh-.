/*
 * thinn-khi holiday music (r101), played in place of the weather ambience on a few holidays.
 * Synthesised here, note by note: no recordings, no samples.
 *
 * Copyright: only tunes that are in the public domain everywhere, or tunes written for this app.
 *   christmas      - "Jingle Bells" (J. L. Pierpont, 1857) and "Deck the Halls" (traditional Welsh,
 *                    18th century); both public domain. Arrangement written here.
 *   new_year       - "Auld Lang Syne" (traditional Scottish melody, words R. Burns 1788); public domain.
 *   lunar_new_year - original melody written for thinn-khi (pentatonic, plucked zither and drums).
 *   mid_autumn     - original melody written for thinn-khi (zither and flute).
 *   halloween      - original melody written for thinn-khi (music box and pizzicato bass).
 *
 * Usage: synth_festival_music <song> > song.f32   (mono float32, 22050 Hz)
 * Build: gcc -O3 -ffast-math -o synth_festival_music synth_festival_music.c -lm
 */
#include <math.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>

#define SR 22050.0f
#define PI 3.14159265358979f
static uint64_t rs = 0x2545F4914F6CDD1DULL;
static inline float U(void) { rs ^= rs << 13; rs ^= rs >> 7; rs ^= rs << 17; return (rs >> 11) * (1.0 / 9007199254740992.0); }
static inline float N(void) { float u = U() + 1e-12f, v = U(); return sqrtf(-2 * logf(u)) * cosf(2 * PI * v); }
static float hz(float m) { return 440.f * powf(2.f, (m - 69) / 12.f); }

static float *buf; static long len;
static void add(long i, float v) { if (i >= 0 && i < len) buf[i] += v; }

/* ---- instruments ---- */
static void musicbox(float t0, float m, float amp) {      /* celesta / music box */
    float f = hz(m); long at = (long)(t0 * SR), n = (long)(2.2f * SR);
    const float pk[4] = {1, 2.0f, 3.0f, 5.4f}, pa[4] = {1, .28f, .08f, .05f}, pd[4] = {1.6f, 3.f, 5.f, 9.f};
    for (long i = 0; i < n; i++) {
        float t = i / SR, y = 0;
        for (int k = 0; k < 4; k++) if (f * pk[k] < SR / 2) y += pa[k] * sinf(2 * PI * f * pk[k] * t) * expf(-t * pd[k]);
        add(at + i, amp * y * (i < 40 ? i / 40.f : 1));
    }
}
static void piano(float t0, float m, float dur, float amp) {
    float f = hz(m); long at = (long)(t0 * SR), n = (long)((dur + 1.2f) * SR);
    for (long i = 0; i < n; i++) {
        float t = i / SR, y = 0;
        for (int k = 1; k <= 7; k++) { float fk = f * k * (1 + .0004f * k * k); if (fk > SR / 2) break;
            y += sinf(2 * PI * fk * t) / powf(k, 1.6f) * expf(-t * (1.1f + .55f * k)); }
        float rel = t > dur ? expf(-(t - dur) * 6) : 1;
        add(at + i, amp * y * rel * (i < 30 ? i / 30.f : 1));
    }
}
static void pad(float t0, float m, float dur, float amp) {  /* soft strings */
    long at = (long)(t0 * SR), n = (long)((dur + .8f) * SR);
    float f1 = hz(m) * 1.002f, f2 = hz(m) * .998f;
    float lp = 0;
    for (long i = 0; i < n; i++) {
        float t = i / SR, y = 0;
        for (int k = 1; k <= 6; k++) y += (sinf(2 * PI * f1 * k * t) + sinf(2 * PI * f2 * k * t + k)) / k;
        float env = fminf(1, t / .45f) * (t > dur ? expf(-(t - dur) * 4) : 1);
        lp += .18f * (y - lp);
        add(at + i, amp * .25f * lp * env);
    }
}
static void pluck(float t0, float m, float amp, float bend) { /* zither: Karplus-Strong with a small press bend */
    float f = hz(m); int p = (int)(SR / f); if (p < 2) p = 2;
    float *d = malloc(p * sizeof(float)); for (int i = 0; i < p; i++) d[i] = N() * .5f;
    long at = (long)(t0 * SR), n = (long)(2.5f * SR); int idx = 0; float last = 0;
    for (long i = 0; i < n; i++) {
        float t = i / SR;
        int pp = (int)(p / (1 + bend * fminf(1, t * 6) * expf(-t * 1.5f))); if (pp < 2) pp = 2; if (pp > p) pp = p;
        int j = idx % pp; float y = d[j], nx = d[(j + 1) % pp];
        d[j] = .4985f * (y + nx) * (1 - .0006f * (f > 600)); last = y;
        idx++;
        add(at + i, amp * last);
    }
    free(d);
}
static void flute(float t0, float m, float dur, float amp) {
    float f = hz(m); long at = (long)(t0 * SR), n = (long)((dur + .25f) * SR); float ph = 0, br = 0;
    for (long i = 0; i < n; i++) {
        float t = i / SR, vib = t > .25f ? .006f * sinf(2 * PI * 5.2f * t) * fminf(1, (t - .25f) * 2) : 0;
        ph += 2 * PI * f * (1 + vib) / SR;
        br += .25f * (N() - br);
        float env = fminf(1, t / .08f) * (t > dur ? expf(-(t - dur) * 14) : 1);
        add(at + i, amp * env * (sinf(ph) + .18f * sinf(2 * ph) + .05f * br));
    }
}
static void bass(float t0, float m, float dur, float amp) { /* pizzicato / soft bass */
    float f = hz(m); long at = (long)(t0 * SR), n = (long)((dur + .3f) * SR);
    for (long i = 0; i < n; i++) { float t = i / SR; add(at + i, amp * (sinf(2 * PI * f * t) + .3f * sinf(4 * PI * f * t)) * expf(-t * 3.5f) * (i < 60 ? i / 60.f : 1)); }
}
static void bells(float t0, float amp) {                     /* sleigh bells: a shake of tiny jingles */
    for (int k = 0; k < 7; k++) {
        float st = t0 + k * .012f + U() * .01f, f = 5200 + U() * 2600; long at = (long)(st * SR), n = (long)(.18f * SR);
        for (long i = 0; i < n; i++) { float t = i / SR; add(at + i, amp * .25f * (sinf(2 * PI * f * t) + .5f * sinf(2 * PI * f * 1.48f * t)) * expf(-t * 28)); }
    }
}
static void drum(float t0, float amp) {                      /* small festival drum */
    long at = (long)(t0 * SR), n = (long)(.45f * SR); float ph = 0;
    for (long i = 0; i < n; i++) { float t = i / SR, f = 70 + 90 * expf(-t * 22); ph += 2 * PI * f / SR;
        add(at + i, amp * (sinf(ph) * expf(-t * 7) + .25f * N() * expf(-t * 60))); }
}
static void cymbal(float t0, float amp) {
    long at = (long)(t0 * SR), n = (long)(.6f * SR); float hp = 0, last = 0;
    for (long i = 0; i < n; i++) { float t = i / SR, x = N(); hp = .7f * (hp + x - last); last = x; add(at + i, amp * .3f * hp * expf(-t * 7)); }
}

/* ---- songs: melody as {midi, beats}, 0 = rest ---- */
typedef struct { float m, b; } Nt;
static float play(const Nt *mel, int cnt, float t0, float spb, int inst, float amp) {
    float t = t0;
    for (int i = 0; i < cnt; i++) {
        if (mel[i].m > 0) {
            float d = mel[i].b * spb;
            if (inst == 0) musicbox(t, mel[i].m, amp);
            else if (inst == 1) piano(t, mel[i].m, d * .9f, amp);
            else if (inst == 2) pluck(t, mel[i].m, amp, .012f);
            else if (inst == 3) flute(t, mel[i].m, d * .92f, amp);
        }
        t += mel[i].b * spb;
    }
    return t;
}
/* chord per bar: root midi; minor if negative */
static void chords(const int *roots, int bars, float t0, float spb, int beats, float amp, int style) {
    for (int b = 0; b < bars; b++) {
        int r = abs(roots[b]); int minor = roots[b] < 0; float t = t0 + b * beats * spb;
        int third = minor ? 3 : 4;
        if (style == 0) { pad(t, r, beats * spb, amp); pad(t, r + third, beats * spb, amp * .8f); pad(t, r + 7, beats * spb, amp * .8f); }
        bass(t, r - 12, spb, amp * 2.2f); if (beats >= 4) bass(t + 2 * spb, r - 5, spb, amp * 1.6f);
    }
}

static void reverb(void) {
    const int cd[4] = {1116, 1188, 1277, 1356}, ad[2] = {225, 556};
    float *out = calloc(len, sizeof(float));
    for (int c = 0; c < 4; c++) {
        int d = cd[c] / 2; float *line = calloc(d, sizeof(float)); int p = 0; float lp = 0;
        for (long i = 0; i < len; i++) { float y = line[p]; lp = .6f * y + .4f * lp; line[p] = buf[i] + .78f * lp; p = (p + 1) % d; out[i] += y * .25f; }
        free(line);
    }
    for (int a = 0; a < 2; a++) {
        int d = ad[a] / 2; float *line = calloc(d, sizeof(float)); int p = 0;
        for (long i = 0; i < len; i++) { float b = line[p], y = -out[i] + b; line[p] = out[i] + .5f * b; p = (p + 1) % d; out[i] = y; }
        free(line);
    }
    for (long i = 0; i < len; i++) buf[i] = buf[i] * .78f + out[i] * .32f;
    free(out);
}

/* C4 = 60 */
enum { C3 = 48, D3 = 50, E3 = 52, F3 = 53, G3 = 55, A3 = 57, B3 = 59, C4 = 60, D4 = 62, E4 = 64, F4 = 65, Fs4 = 66, G4 = 67, Gs4 = 68, A4 = 69, Bb4 = 70, B4 = 71,
       C5 = 72, D5 = 74, E5 = 76, F5 = 77, G5 = 79, Gs5 = 80, A5 = 81, C6 = 84 };

static void christmas(void) {
    float spb = 60.f / 132; float t = .3f;
    /* Jingle Bells, refrain (public domain) */
    Nt jb[] = {
        {E5,1},{E5,1},{E5,2}, {E5,1},{E5,1},{E5,2}, {E5,1},{G5,1},{C5,1.5f},{D5,.5f}, {E5,4},
        {F5,1},{F5,1},{F5,1.5f},{F5,.5f}, {F5,1},{E5,1},{E5,1},{E5,.5f},{E5,.5f}, {E5,1},{D5,1},{D5,1},{E5,1}, {D5,2},{G5,2},
        {E5,1},{E5,1},{E5,2}, {E5,1},{E5,1},{E5,2}, {E5,1},{G5,1},{C5,1.5f},{D5,.5f}, {E5,4},
        {F5,1},{F5,1},{F5,1.5f},{F5,.5f}, {F5,1},{E5,1},{E5,1},{E5,.5f},{E5,.5f}, {G5,1},{G5,1},{F5,1},{D5,1}, {C5,4}};
    int jbc[] = {C4, C4, C4, C4, F4, C4, D4, G3, C4, C4, C4, C4, F4, C4, G3, C4};
    chords(jbc, 16, t, spb, 4, .05f, 0);
    for (int b = 0; b < 64; b += 1) if (b % 2 == 0) bells(t + b * spb, .5f);
    float e = play(jb, sizeof jb / sizeof *jb, t, spb, 0, .35f);
    /* Deck the Halls (traditional, public domain) */
    t = e + spb;
    Nt dh[] = {
        {G5,1.5f},{F5,.5f},{E5,1},{D5,1}, {C5,1},{D5,1},{E5,1},{C5,1}, {D5,.5f},{E5,.5f},{F5,.5f},{D5,.5f},{E5,1.5f},{D5,.5f}, {C5,1},{B4,1},{C5,2},
        {G5,1.5f},{F5,.5f},{E5,1},{D5,1}, {C5,1},{D5,1},{E5,1},{C5,1}, {D5,.5f},{E5,.5f},{F5,.5f},{D5,.5f},{E5,1.5f},{D5,.5f}, {C5,1},{B4,1},{C5,2},
        {D5,1.5f},{E5,.5f},{F5,1},{D5,1}, {E5,1.5f},{F5,.5f},{G5,1},{D5,1}, {E5,.5f},{F5 + 1,.5f},{G5,1},{A5,.5f},{B4 + 12,.5f},{C6,1}, {B4 + 12,1},{A5,1},{G5,2},
        {G5,1.5f},{F5,.5f},{E5,1},{D5,1}, {C5,1},{D5,1},{E5,1},{C5,1}, {A5,.5f},{A5,.5f},{A5,.5f},{A5,.5f},{G5,1.5f},{F5,.5f}, {E5,1},{D5,1},{C5,2}};
    int dhc[] = {C4, F4, G3, C4, C4, F4, G3, C4, G3, C4, D4, G3, C4, F4, F4, C4};
    chords(dhc, 16, t, spb, 4, .05f, 0);
    play(dh, sizeof dh / sizeof *dh, t, spb, 1, .3f);
}

static void new_year(void) {
    float spb = 60.f / 80; float t = .4f;
    /* Auld Lang Syne (traditional, public domain), verse then refrain */
    Nt al[] = {
        {C4,1},
        {F4,1.5f},{F4,.5f},{F4,1},{A4,1}, {G4,1.5f},{F4,.5f},{G4,1},{A4,1}, {F4,1.5f},{F4,.5f},{A4,1},{C5,1}, {D5,3},{D5,1},
        {C5,1.5f},{A4,.5f},{A4,1},{F4,1}, {G4,1.5f},{F4,.5f},{G4,1},{A4,1}, {F4,1.5f},{D4,.5f},{D4,1},{C4,1}, {F4,3},{D5,1},
        {C5,1.5f},{A4,.5f},{A4,1},{F4,1}, {G4,1.5f},{F4,.5f},{G4,1},{D5,1}, {C5,1.5f},{A4,.5f},{A4,1},{C5,1}, {D5,3},{F5,1},
        {C5,1.5f},{A4,.5f},{A4,1},{F4,1}, {G4,1.5f},{F4,.5f},{G4,1},{A4,1}, {F4,1.5f},{D4,.5f},{D4,1},{C4,1}, {F4,4}};
    float bar0 = t + spb; /* after the pickup */
    int alc[] = {F3, C4, F3, Bb4 - 12, F3, C4, -D4, F3, F3, C4, F3, Bb4 - 12, F3, C4, -D4, F3};
    chords(alc, 16, bar0, spb, 4, .06f, 0);
    play(al, sizeof al / sizeof *al, t, spb, 1, .34f);
    play(al, sizeof al / sizeof *al, t, spb, 0, .08f); /* a music box an octave of shimmer over the piano */
}

static void lunar_new_year(void) {
    float spb = 60.f / 126; float t = .3f;
    /* Original melody, C major pentatonic (C D E G A) */
    Nt m[] = {
        {G4,.5f},{A4,.5f},{C5,.5f},{A4,.5f}, {G4,1},{E4,1}, {G4,.5f},{A4,.5f},{G4,.5f},{E4,.5f}, {D4,2},
        {E4,.5f},{G4,.5f},{A4,.5f},{C5,.5f}, {D5,1},{C5,1}, {A4,.5f},{C5,.5f},{A4,.5f},{G4,.5f}, {E4,2},
        {C5,.5f},{D5,.5f},{E5,.5f},{D5,.5f}, {C5,1},{A4,1}, {C5,.5f},{A4,.5f},{G4,.5f},{A4,.5f}, {C5,2},
        {D5,.5f},{C5,.5f},{A4,.5f},{G4,.5f}, {E4,1},{G4,1}, {A4,.5f},{G4,.5f},{E4,.5f},{D4,.5f}, {C4,2},
        {G4,.5f},{A4,.5f},{C5,.5f},{A4,.5f}, {G4,1},{E4,1}, {G4,.5f},{A4,.5f},{G4,.5f},{E4,.5f}, {D4,2},
        {E5,.5f},{D5,.5f},{C5,.5f},{A4,.5f}, {G4,1},{A4,1}, {C5,.5f},{D5,.5f},{E5,.5f},{D5,.5f}, {C5,3}};
    int n = sizeof m / sizeof *m; float e = play(m, n, t, spb, 2, .55f);
    play(m, n, t, spb, 3, .10f); /* a quiet flute doubling */
    int roots[] = {C4, G3, C4, A3, C4, A3, G3, C4, C4, G3, A3, C4};
    for (int b = 0; b < 12; b++) bass(t + b * 2 * spb, roots[b] - 12, spb, .3f);
    for (float x = t; x < e; x += spb) { drum(x, (fmodf((x - t) / spb, 2) < .5f) ? .35f : .2f); if (fmodf((x - t) / spb, 4) > 2.5f) cymbal(x + spb * .5f, .25f); }
}

static void mid_autumn(void) {
    float spb = 60.f / 72; float t = .5f;
    /* Original melody, pentatonic, slow; zither plays, flute answers */
    Nt m[] = {
        {E5,1.5f},{D5,.5f},{C5,1},{A4,1}, {G4,2},{A4,2}, {C5,1},{D5,1},{E5,1},{G5,1}, {E5,4},
        {D5,1.5f},{E5,.5f},{D5,1},{C5,1}, {A4,2},{G4,2}, {A4,1},{C5,1},{D5,1},{E5,1}, {C5,4}};
    int n = sizeof m / sizeof *m;
    float e = play(m, n, t, spb, 2, .5f);
    play(m, n, e, spb, 3, .2f);
    int roots[] = {A3, C4, C4, -A3, G3, -A3, A3, C4};
    for (int b = 0; b < 8; b++) { pad(t + b * 4 * spb, roots[b] < 0 ? -roots[b] : roots[b], 4 * spb, .035f); pad(e + b * 4 * spb, abs(roots[b]), 4 * spb, .035f); }
    for (int b = 0; b < 16; b++) pluck(t + b * 4 * spb + 2 * spb, abs(roots[b % 8]) - 12, .25f, .008f);
}

static void halloween(void) {
    float spb = 60.f / 104; float t = .3f;
    /* Original melody, A minor, playful */
    Nt m[] = {
        {A4,.5f},{C5,.5f},{E5,.5f},{C5,.5f}, {D5,.5f},{B4,.5f},{Gs4,.5f},{B4,.5f}, {A4,.5f},{C5,.5f},{E5,.5f},{A5,.5f}, {Gs5,1},{E5,1},
        {F5,.5f},{E5,.5f},{D5,.5f},{C5,.5f}, {B4,.5f},{C5,.5f},{D5,.5f},{B4,.5f}, {A4,.5f},{E4,.5f},{A4,.5f},{C5,.5f}, {A4,2},
        {E5,.5f},{F5,.5f},{E5,.5f},{D5,.5f}, {C5,.5f},{D5,.5f},{C5,.5f},{B4,.5f}, {A4,.5f},{B4,.5f},{C5,.5f},{E5,.5f}, {D5,1},{B4,1},
        {C5,.5f},{B4,.5f},{A4,.5f},{Gs4,.5f}, {A4,.5f},{B4,.5f},{C5,.5f},{D5,.5f}, {E5,.5f},{Gs4,.5f},{B4,.5f},{E5,.5f}, {A4,2}};
    int n = sizeof m / sizeof *m;
    float e = play(m, n, t, spb, 0, .38f);
    play(m, n, e + spb, spb, 0, .3f);
    int r[] = {-A3, E3, -A3, E3, -D3, E3, -A3, -A3};
    for (int pass = 0; pass < 2; pass++) for (int b = 0; b < 16; b++) {
        float x = (pass ? e + spb : t) + b * 2 * spb; int root = abs(r[b % 8]);
        bass(x, root, spb * .5f, .35f); bass(x + spb, root + 7 - 12, spb * .5f, .25f);
    }
}

int main(int argc, char **argv) {
    if (argc < 2) return 2;
    len = (long)(75 * SR); buf = calloc(len, sizeof(float));
    if (!strcmp(argv[1], "christmas")) christmas();
    else if (!strcmp(argv[1], "new_year")) new_year();
    else if (!strcmp(argv[1], "lunar_new_year")) lunar_new_year();
    else if (!strcmp(argv[1], "mid_autumn")) mid_autumn();
    else if (!strcmp(argv[1], "halloween")) halloween();
    else return 2;
    reverb();
    /* trim to the music plus a short tail */
    long end = len; while (end > 0 && fabsf(buf[end - 1]) < 1e-4f) end--;
    end += (long)(.6f * SR); if (end > len) end = len;
    fwrite(buf, sizeof(float), end, stdout);
    return 0;
}
