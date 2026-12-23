/* Presentation diagnostics snapshot for the Android overlay. The renderer
 * is one black-box statics file; this small ABI lets Java (which owns a
 * window Android composites even when the Vulkan surface never lights up)
 * show what the renderer did, without any logcat or adb access. */
#ifndef NV2A_VK_DIAG_H
#define NV2A_VK_DIAG_H

#include <stdint.h>

typedef struct Nv2aPresentDiag {
    /* Monotonic counters since process start. */
    uint64_t flips;             /* flip() calls with a swapchain */
    uint64_t drew;              /* flips that rendered guest content */
    uint64_t acquired;          /* successful vkAcquireNextImageKHR */
    uint64_t presents;          /* vkQueuePresentKHR calls made */
    uint64_t presents_ok;       /* those that returned SUCCESS/SUBOPTIMAL */
    uint64_t acquire_timeouts;
    uint64_t acquire_errors;
    uint64_t present_errors;
    uint64_t swapchain_rebuilds;
    uint64_t surface_rebuilds;
    /* State of the current swapchain. */
    uint64_t generation;        /* native window generation */
    uint32_t width, height;     /* current swapchain extent */
    uint32_t present_mode;      /* VkPresentModeKHR value */
    uint32_t prerotate;         /* rotation used (0..3) */
    uint32_t inited;            /* renderer reached ready() success */
    uint32_t headless;
    uint32_t acquire_watchdog_pending; /* 1 when the watchdog is counting */
} Nv2aPresentDiag;

/* nv2a_vk.c defines these (single translation unit holds all state). */
void nv2a_vk_present_diag(Nv2aPresentDiag *out);
void nv2a_vk_present_diag_gpu(char *name, size_t capacity);
void nv2a_vk_restart_display(void);

#endif
