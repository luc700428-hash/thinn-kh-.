/* ogg2wav in.ogg out.wav seconds: the first seconds of a sound as plain 16 bit samples, for afconvert. */
#include <stdio.h>
#include <stdlib.h>
#include "Bridge.h"
static void n4(FILE *f, unsigned v) { fputc(v & 255, f); fputc(v >> 8 & 255, f); fputc(v >> 16 & 255, f); fputc(v >> 24 & 255, f); }
static void n2(FILE *f, unsigned v) { fputc(v & 255, f); fputc(v >> 8 & 255, f); }
int main(int c, char **a) {
    int e = 0; if (c < 4) return 2;
    stb_vorbis *v = stb_vorbis_open_filename(a[1], &e, 0); if (!v) { fprintf(stderr, "%s: %d\n", a[1], e); return 1; }
    stb_vorbis_info i = stb_vorbis_get_info(v); long most = (long)i.sample_rate * atoi(a[3]), got = 0; int n = i.channels > 2 ? 2 : i.channels, r;
    short *b = malloc(sizeof(short) * 4096 * n); FILE *f = fopen(a[2], "wb"); if (!f) return 1;
    fwrite("RIFF", 1, 4, f); n4(f, 0); fwrite("WAVEfmt ", 1, 8, f); n4(f, 16); n2(f, 1); n2(f, n); n4(f, i.sample_rate); n4(f, i.sample_rate * n * 2); n2(f, n * 2); n2(f, 16); fwrite("data", 1, 4, f); n4(f, 0);
    while (got < most && (r = stb_vorbis_get_samples_short_interleaved(v, n, b, 4096 * n)) > 0) { if (got + r > most) r = (int)(most - got); fwrite(b, 2 * n, r, f); got += r; }
    fseek(f, 4, SEEK_SET); n4(f, (unsigned)(36 + got * n * 2)); fseek(f, 40, SEEK_SET); n4(f, (unsigned)(got * n * 2)); fclose(f); stb_vorbis_close(v); return 0;
}
