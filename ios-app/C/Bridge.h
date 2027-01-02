#pragma once
/* stb_vorbis (public domain, Sean Barrett): only what the app calls. */
typedef struct stb_vorbis stb_vorbis;
typedef struct { char *alloc_buffer; int alloc_buffer_length_in_bytes; } stb_vorbis_alloc;
typedef struct { unsigned int sample_rate; int channels; unsigned int setup_memory_required; unsigned int setup_temp_memory_required; unsigned int temp_memory_required; int max_frame_size; } stb_vorbis_info;
extern stb_vorbis *stb_vorbis_open_filename(const char *filename, int *error, const stb_vorbis_alloc *alloc_buffer);
extern stb_vorbis_info stb_vorbis_get_info(stb_vorbis *f);
extern unsigned int stb_vorbis_stream_length_in_samples(stb_vorbis *f);
extern int stb_vorbis_get_samples_short_interleaved(stb_vorbis *f, int channels, short *buffer, int num_shorts);
extern int stb_vorbis_seek_start(stb_vorbis *f);
extern void stb_vorbis_close(stb_vorbis *f);
/* App/Drawing.m: makes it safe to draw on a thread of its own; false where that is not possible. */
#include <objc/objc.h>
extern BOOL ThinnDrawApart(void);
extern int ThinnDrawNotes(char *out, int room);
/* App/Watch.m: called once on the main thread; then, from any other thread, writes down where the main thread stands. */
extern void ThinnWatchThisThread(void);
extern int ThinnWhereIsIt(char *out, int room);
