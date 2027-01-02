// Where the main thread stands at this moment, asked from another thread while it is held up: it is stopped for the few
// thousandths of a millisecond it takes to read its frames, and named afterwards. Nothing of this leaves the phone.
#import <Foundation/Foundation.h>
#import <dlfcn.h>
#import <mach/mach.h>
#import <pthread.h>
#import <stdint.h>
#import <stdio.h>
#import <string.h>
#import "../C/Bridge.h"

static thread_act_t watched;

void ThinnWatchThisThread(void) { if (!watched) watched = mach_thread_self(); }

int ThinnWhereIsIt(char *out, int room) {
    if (room > 0) out[0] = 0;
#if defined(__arm64__)
    enum { DEEP = 48 };
    const uintptr_t mask = 0x00007fffffffffffULL;
    uintptr_t at[DEEP]; int n = 0;
    if (!watched || pthread_main_np() || room < 2) return 0;
    if (thread_suspend(watched) != KERN_SUCCESS) return 0;
    // Until it goes on again nothing may be called that could wait for a lock the stopped thread holds.
    arm_thread_state64_t s; mach_msg_type_number_t count = ARM_THREAD_STATE64_COUNT;
    if (thread_get_state(watched, ARM_THREAD_STATE64, (thread_state_t)&s, &count) == KERN_SUCCESS) {
        at[n++] = (uintptr_t)arm_thread_state64_get_pc(s) & mask;
        at[n++] = (uintptr_t)arm_thread_state64_get_lr(s) & mask;
        uintptr_t fp = (uintptr_t)arm_thread_state64_get_fp(s) & mask;
        while (n < DEEP && fp != 0 && (fp & 7) == 0) {
            uintptr_t pair[2] = { 0, 0 }; vm_size_t got = 0;
            if (vm_read_overwrite(mach_task_self(), (vm_address_t)fp, sizeof pair, (vm_address_t)pair, &got) != KERN_SUCCESS || got != sizeof pair) break;
            uintptr_t back = pair[1] & mask, up = pair[0] & mask;
            if (back == 0) break;
            if (back != at[n - 1]) at[n++] = back;
            if (up <= fp) break;
            fp = up;
        }
    }
    thread_resume(watched);
    int used = 0;
    for (int i = 0; i < n && used < room - 2; i++) {
        Dl_info d; memset(&d, 0, sizeof d); int w;
        uintptr_t a = i == 0 ? at[i] : at[i] - 1;
        if (dladdr((const void *)a, &d) && d.dli_fname) {
            const char *file = strrchr(d.dli_fname, '/'); file = file ? file + 1 : d.dli_fname;
            if (d.dli_sname) w = snprintf(out + used, (size_t)(room - used), "%.24s %.150s\n", file, d.dli_sname);
            else w = snprintf(out + used, (size_t)(room - used), "%.24s +0x%lx\n", file, (unsigned long)(a - (uintptr_t)d.dli_fbase));
        } else w = snprintf(out + used, (size_t)(room - used), "0x%lx\n", (unsigned long)a);
        if (w < 0) break;
        used += w; if (used > room - 1) used = room - 1;
    }
    return n;
#else
    return 0;
#endif
}
