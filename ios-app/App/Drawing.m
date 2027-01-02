// Compose can hand a finished frame to a second thread to be drawn, so the main thread has its time for the app. In the
// version used here both threads then reach for Skia's one context at the same time now and then, which must not happen:
// before the main thread touches it, it lets the drawing of the frame before come to its end. A frame is still being
// put together while the one before is drawn.
#import <Foundation/Foundation.h>
#import <QuartzCore/QuartzCore.h>
#import <objc/runtime.h>
#import <stdatomic.h>
#import <stdbool.h>
#import <stdio.h>
#import <time.h>
#import <unistd.h>
#import "../C/Bridge.h"

#pragma clang diagnostic push
#pragma clang diagnostic ignored "-Wdeprecated-declarations"
static dispatch_queue_t currentQueue(void) { return dispatch_get_current_queue(); }
#pragma clang diagnostic pop

static dispatch_queue_t drawing;       // where frames are drawn, once it is known
static atomic_bool found, pending;     // pending: a frame was begun and nobody has said yet where it is drawn

// What the main thread has waited for: the frame before still being drawn, or the screen giving back one of its three pictures
// (it may hold them for a whole second). And how long a frame took on the thread that draws.
static _Atomic(int) often[3], longest[3];
static _Atomic(uint64_t) handed;
static uint64_t now(void) { return clock_gettime_nsec_np(CLOCK_UPTIME_RAW); }
static void took(int what, uint64_t since) {
    int ms = (int)((now() - since) / 1000000); if (ms < 50) return;
    atomic_fetch_add(&often[what], 1); if (ms > atomic_load(&longest[what])) atomic_store(&longest[what], ms);
}
int ThinnDrawNotes(char *out, int room) {
    return snprintf(out, (size_t)room, "waited over 50 ms: drawing %d (%d ms), screen %d (%d ms); slow frames %d (%d ms); own thread %d",
        atomic_load(&often[0]), atomic_load(&longest[0]), atomic_load(&often[1]), atomic_load(&longest[1]), atomic_load(&often[2]), atomic_load(&longest[2]), atomic_load(&found) ? 1 : 0);
}

static void settle(void) {
    if (!NSThread.isMainThread) return;
    // The very first frame may take long (its effects are being built); two threads at once in Skia would be worse than waiting.
    if (!atomic_load(&found)) for (int i = 0; i < 8000 && atomic_load(&pending) && !atomic_load(&found); i++) usleep(500);
    if (atomic_load(&found)) dispatch_sync(drawing, ^{});
}

static void *(*oldNext)(id, SEL);
static void *next(id me, SEL s) {
    uint64_t a = now(); settle(); took(0, a);
    uint64_t b = now(); void *d = oldNext(me, s); took(1, b);
    atomic_store(&handed, now()); atomic_store(&pending, d != NULL); return d;
}

static void (*oldSchedule)(id, SEL, void *, id);
static void schedule(id me, SEL s, void *d, id buffer) {
    if (!NSThread.isMainThread && !atomic_load(&found)) { drawing = currentQueue(); if (drawing) atomic_store(&found, true); }
    took(2, atomic_load(&handed)); atomic_store(&pending, false); oldSchedule(me, s, d, buffer);
}
static void (*oldPresent)(id, SEL, void *);
static void present(id me, SEL s, void *d) { atomic_store(&pending, false); oldPresent(me, s, d); }
static void (*oldRelease)(id, SEL, void *);
static void drop(id me, SEL s, void *d) { atomic_store(&pending, false); oldRelease(me, s, d); }
static void (*oldInvalidate)(id, SEL);
static void invalidate(id me, SEL s) { settle(); oldInvalidate(me, s); }   // a window closes and takes its context along

static BOOL swap(Class c, const char *name, IMP with, IMP *old) {
    Method m = class_getInstanceMethod(c, sel_registerName(name)); if (!m) return NO;
    *old = method_setImplementation(m, with); return YES;
}

BOOL ThinnDrawApart(void) {
    static BOOL done, ok; if (done) return ok; done = YES;
    Class c = objc_getClass("CMPMetalDrawablesHandler"); if (!c) return NO;
    for (NSString *s in @[@"nextDrawable", @"scheduleDrawablePresentation:onCommandBuffer:", @"presentDrawable:", @"releaseDrawable:"]) if (!class_getInstanceMethod(c, NSSelectorFromString(s))) return NO;
    ok = swap(c, "nextDrawable", (IMP)next, (IMP *)&oldNext) && swap(c, "scheduleDrawablePresentation:onCommandBuffer:", (IMP)schedule, (IMP *)&oldSchedule)
        && swap(c, "presentDrawable:", (IMP)present, (IMP *)&oldPresent) && swap(c, "releaseDrawable:", (IMP)drop, (IMP *)&oldRelease)
        && swap(CADisplayLink.class, "invalidate", (IMP)invalidate, (IMP *)&oldInvalidate);
    return ok;
}
