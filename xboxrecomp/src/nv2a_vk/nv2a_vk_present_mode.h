/* Swapchain present-mode policy for Android drivers that report IMMEDIATE
 * or MAILBOX while never compositing frames to the display (black screen
 * behind running audio). Host-testable pure logic; included by nv2a_vk.c
 * after Vulkan headers. */

/* debug.nfsu.present_mode: 0 (or empty/invalid) = tiler-safe default,
 * 1 = previous IMMEDIATE-first policy, 2 = prefer FIFO_RELAXED. */
static int present_mode_policy(const char *property)
{
    if (!property[0] || !strcmp(property, "0")) return 0;
    if (!strcmp(property, "1")) return 1;
    if (!strcmp(property, "2")) return 2;
    return 0;
}

/* FIFO unless the policy/driver allows a more relaxed mode. Tiler GPUs
 * (Mali/PowerVR/VideoCore) get plain FIFO under the default policy: users
 * saw MAILBOX and IMMEDIATE alike present "successfully" while the display
 * stayed black, so on those GPUs every non-FIFO mode is untrustworthy and
 * plain FIFO is the only mode the driver must honor. The game paces itself
 * (vblank emulation), so FIFO's queueing costs one slot, not a frame of
 * latency. */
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
            if (mode == VK_PRESENT_MODE_FIFO_KHR && modes[i] == VK_PRESENT_MODE_FIFO_RELAXED_KHR)
                mode = modes[i];
    /* MAILBOX upgrade: non-tiler vendors only, or an explicit policy-1
     * rollback to the full previous behavior. Under policy 2 a tiler GPU
     * falls back to plain FIFO when FIFO_RELAXED is unavailable: the user
     * asked for relaxed, not for another mode the driver may silently drop. */
    for (i = 0; i < nm && mode == VK_PRESENT_MODE_FIFO_KHR; i++)
        if (modes[i] == VK_PRESENT_MODE_MAILBOX_KHR && (!tiler_gpu || policy == 1))
            mode = modes[i];
    return mode;
}
