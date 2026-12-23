# Helio G100 / Infinix Hot 50 4G presentation fixes

This fork ships three device-targeted fixes on top of the upstream RC: a
black-screen recovery path for MediaTek Helio (Mali tiler) devices, an early
submit policy change for the same GPUs, and full-screen cutout rendering for
notched phones like the Infinix Hot 50 4G. All changes are in the Android
presentation path; no graphics quality setting is lowered.

## The reported failures

- **Black screen after pressing Start** on a Helio G100 (Mali-G57 MC2, the
  same GPU family as the Poco investigation device): audio and input keep
  running; the swapchain never shows a frame. The historical reports (#40,
  upstream black-screen fix in `cb522a0`) had the same symptom shape: a
  presentation path that keeps rendering behind a dead surface.
- **Performance**: races running at low, uneven frame rates on the Helio G100
  even at minimum settings, while much slower pipeline stages were measured
  healthy on the same GPU family.
- **Notch/cutout**: the Infinix Hot 50 4G has a centred punch hole in its
  display. The game window stopped at the cutout inset, so landscape play
  showed a black band on the camera edge.

## Black screen: present mode and acquire recovery

`create_swapchain()` previously preferred `VK_PRESENT_MODE_IMMEDIATE_KHR`
whenever the driver reported it. That comment came from the Switch port, where
nvnflinger composes IMMEDIATE frames without tearing. On Android, several
MediaTek Mali driver builds report IMMEDIATE but silently drop pre-rotated
swapchain frames: every submission succeeds, no error is surfaced, and the
display never updates while the game continues behind it.

The policy now is `nv2a_vk_present_mode.h`:

- On tiler GPUs (Mali, PowerVR, VideoCore, and ARM/Imagination vendor IDs),
  IMMEDIATE is not selected automatically. MAILBOX is preferred, then FIFO.
- `debug.nfsu.present_mode=1` restores the previous IMMEDIATE-first policy,
  `=2` prefers FIFO_RELAXED, `0` (or any invalid value) is the safe default.
- Non-tiler drivers (Adreno etc.) keep the previous behavior.

Two more dead-chain detectors were added to the flip loop:

- **Repeated acquire timeouts**: the 100 ms bounded acquire returning
  `VK_TIMEOUT` was silently dropped as pacing. After 30 consecutive
  timeouts with no frame ever presented on the current chain, the chain is
  rebuilt (`ANDROID_REBUILD_SWAPCHAIN`).
- **Unexpected acquire errors**: errors other than SUCCESS/SUBOPTIMAL/
  OUT_OF_DATE/SURFACE_LOST (for example DEVICE_LOST) previously fell
  through and kept presenting to a dead chain. They now trigger a swapchain
  rebuild, or a full surface rebuild for DEVICE_LOST.

The counters reset on every successful swapchain rebuild.

## Performance: early submits off by default on Mali tilers

`docs/poco-gpu-menu.md` measured the effect of the early-submit threshold
(`debug.nfsu.vk_kick`, default 300 draws) on the same Mali-G57 GPU family as
the Helio G100: with kick=0, the combined queue interval fell from
**11.54 ms to 6.60 ms** with an identical recorded workload (16 passes,
13 blits, 18 barriers, ~625 draws and ~65,200 indices per frame unchanged),
with the same renderer flips/s. Each extra `vkQueueSubmit` costs a tiler
driver a full queue round-trip.

The packaged default now applies that measured policy on Mali devices:
`kick_due()` checks the physical device name; on a Mali GPU with no explicit
`RECOMP_VK_KICK`/`debug.nfsu.vk_kick` override, the threshold defaults to 0
(early submits off) instead of 300. Adreno and desktop drivers keep 300.
The property/env override still takes precedence on both vendors, so
`debug.nfsu.vk_kick=300` restores the upstream behavior on a Helio G100 for
testing.

## Infinix Hot 50 4G: notch/cutout

The Hot 50 4G's display has a centred punch hole. The manifest now sets
`android:windowLayoutInDisplayCutoutMode="shortEdges"` on `GameActivity`, and
the activity's fullscreen routine also sets
`LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES` on the window attributes. The
game window extends under the cutout, and with system bars hidden the SDL
surface covers the whole display in landscape instead of stopping at the
inset edge (which previously left a black band at the camera side).

## Validation

- Host unit test `tests/vulkan_present_mode.c` (ASan/UBSan): policy parsing,
  tiler-safe selection, forced and relaxed overrides, MAILBOX fallback —
  all pass.
- Host syntax check of `nv2a_vk.c` with the Android defines and
  register-block/TLS build flags: passes with the same warning count as
  upstream (no new warnings).
- The kick/submit change reuses the already-tested `kick_due` code path; its
  only new branch is the Mali device-name check, exercised by the same
  startup log line that reports the threshold.

No device hardware was available for this fork's on-device validation: the
Helio G100/Hot 50 4G results are inferred from the same-GPU-family Poco
measurements in `docs/poco-gpu-menu.md` and the code paths touched.
