/* Swapchain present-mode policy for Android drivers that report IMMEDIATE
 * but never composite pre-rotated frames (black screen behind running audio).
 * Host-testable pure logic; included by nv2a_vk.c after Vulkan headers. */

/* debug.nfsu.present_mode: 0 (or empty/invalid) = tiler-safe default,
 * 1 = previous IMMEDIATE-first policy, 2 = prefer FIFO_RELAXED. */
static int present_mode_policy(const char *property)
{
    if (!property[0] || !strcmp(property, "0")) return 0;
    if (!strcmp(property, "1")) return 1;
    if (!strcmp(property, "2")) return 2;
    return 0;
}

/* FIFO unless the policy/driver allows a more relaxed mode: IMMEDIATE
 * only when forced (1) or on non-tiler vendors, MAILBOX before plain FIFO.
 * FIFO_RELAXED is the policy-2 preference; MAILBOX still applies after it
 * when FIFO_RELAXED was unavailable (mode is still FIFO). */
static VkPresentModeKHR present_mode_select(int policy, int tiler_gpu,
    const VkPresentModeKHR *modes, uint32_t nm)
{
    VkPresentModeKHR mode = VK_PRESENT_MODE_FIFO_KHR;
    uint32_t i;
    if (policy == 1 || !tiler_gpu)
        for (i = 0; i < nm; i++)
            if (modes[i] == VK_PRESENT_MODE_IMMEDIATE_KHR) mode = modes[i];
    if (policy == 2)
        for (i = 0; i < nm; i++)
            if (modes[i] == VK_PRESENT_MODE_FIFO_RELAXED_KHR) mode = modes[i];
    for (i = 0; i < nm && mode == VK_PRESENT_MODE_FIFO_KHR; i++)
        if (modes[i] == VK_PRESENT_MODE_MAILBOX_KHR) mode = modes[i];
    return mode;
}
