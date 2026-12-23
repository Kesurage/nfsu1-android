/* Host test for the Android swapchain present-mode policy.
 * Build: cc -std=c11 -Wall -Wextra -Werror -fsanitize=address,undefined
 * tests/vulkan_present_mode.c -o /tmp/nfsu-present-mode-test */
#include <vulkan/vulkan.h>
#include <assert.h>
#include <string.h>
#include <stdio.h>
#include "../xboxrecomp/src/nv2a_vk/nv2a_vk_present_mode.h"

int main(void)
{
    /* Property parsing: empty/0/invalid is the safe default; 1 forces the
     * old IMMEDIATE-first policy; 2 prefers FIFO_RELAXED. */
    assert(present_mode_policy("") == 0);
    assert(present_mode_policy("0") == 0);
    assert(present_mode_policy("1") == 1);
    assert(present_mode_policy("2") == 2);
    assert(present_mode_policy("x") == 0);
    assert(present_mode_policy("01") == 0);

    VkPresentModeKHR fifo_mailbox_relaxed_immediate[4] = {
        VK_PRESENT_MODE_FIFO_KHR, VK_PRESENT_MODE_MAILBOX_KHR,
        VK_PRESENT_MODE_FIFO_RELAXED_KHR, VK_PRESENT_MODE_IMMEDIATE_KHR
    };
    VkPresentModeKHR fifo_immediate[2] = {
        VK_PRESENT_MODE_FIFO_KHR, VK_PRESENT_MODE_IMMEDIATE_KHR
    };
    VkPresentModeKHR fifo_only[1] = { VK_PRESENT_MODE_FIFO_KHR };
    VkPresentModeKHR fifo_mailbox[2] = {
        VK_PRESENT_MODE_FIFO_KHR, VK_PRESENT_MODE_MAILBOX_KHR
    };
    VkPresentModeKHR fifo_relaxed[2] = {
        VK_PRESENT_MODE_FIFO_KHR, VK_PRESENT_MODE_FIFO_RELAXED_KHR
    };

    /* Tiler GPU (Mali/PowerVR/VideoCore, policy 0): plain FIFO always.
     * Devices on these drivers showed MAILBOX and IMMEDIATE alike present
     * "successfully" while the display never receives a frame, so no
     * non-FIFO mode is trusted under the default policy. */
    assert(present_mode_select(0, 1, fifo_mailbox_relaxed_immediate, 4)
        == VK_PRESENT_MODE_FIFO_KHR);
    assert(present_mode_select(0, 1, fifo_immediate, 2) == VK_PRESENT_MODE_FIFO_KHR);
    assert(present_mode_select(0, 1, fifo_only, 1) == VK_PRESENT_MODE_FIFO_KHR);
    assert(present_mode_select(0, 1, fifo_mailbox, 2) == VK_PRESENT_MODE_FIFO_KHR);
    assert(present_mode_select(0, 1, fifo_relaxed, 2) == VK_PRESENT_MODE_FIFO_KHR);

    /* Non-tiler GPU (policy 0): previous behavior, IMMEDIATE first. */
    assert(present_mode_select(0, 0, fifo_mailbox_relaxed_immediate, 4)
        == VK_PRESENT_MODE_IMMEDIATE_KHR);
    assert(present_mode_select(0, 0, fifo_mailbox, 2) == VK_PRESENT_MODE_MAILBOX_KHR);
    assert(present_mode_select(0, 0, fifo_only, 1) == VK_PRESENT_MODE_FIFO_KHR);

    /* Policy 1 forces IMMEDIATE first even on a tiler GPU (rollback). */
    assert(present_mode_select(1, 1, fifo_mailbox_relaxed_immediate, 4)
        == VK_PRESENT_MODE_IMMEDIATE_KHR);
    assert(present_mode_select(1, 1, fifo_immediate, 2) == VK_PRESENT_MODE_IMMEDIATE_KHR);
    assert(present_mode_select(1, 1, fifo_only, 1) == VK_PRESENT_MODE_FIFO_KHR);
    assert(present_mode_select(1, 1, fifo_mailbox, 2) == VK_PRESENT_MODE_MAILBOX_KHR);

    /* Policy 2 prefers FIFO_RELAXED; on a tiler GPU relaxed is still the
     * one sanctioned non-FIFO mode (explicit user choice), plain FIFO
     * otherwise. Non-tilers keep MAILBOX after relaxed. */
    assert(present_mode_select(2, 1, fifo_relaxed, 2) == VK_PRESENT_MODE_FIFO_RELAXED_KHR);
    assert(present_mode_select(2, 1, fifo_mailbox_relaxed_immediate, 4)
        == VK_PRESENT_MODE_FIFO_RELAXED_KHR);
    assert(present_mode_select(2, 1, fifo_mailbox, 2) == VK_PRESENT_MODE_FIFO_KHR);
    assert(present_mode_select(2, 1, fifo_only, 1) == VK_PRESENT_MODE_FIFO_KHR);
    assert(present_mode_select(2, 0, fifo_mailbox, 2) == VK_PRESENT_MODE_MAILBOX_KHR);

    puts("Vulkan present-mode policy: FIFO-only tiler default, forced/relaxed overrides: PASS");
    return 0;
}
