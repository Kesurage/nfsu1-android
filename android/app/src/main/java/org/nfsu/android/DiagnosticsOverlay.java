package org.nfsu.android;

import android.content.Intent;
import android.net.Uri;
import android.os.Environment;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.io.File;

/**
 * Diagnostics surface shown by the Android view system (not the game's Vulkan
 * renderer), so it stays visible even when the game surface is black.
 * Presents counters and offers display restart, sharing the log, and
 * toggling the tiler-black-screen workarounds without adb or a PC.
 */
final class DiagnosticsOverlay {
    private final GameActivity activity;
    private final LinearLayout panel;
    private final TextView text;
    private final android.os.Handler ui = new android.os.Handler(
            android.os.Looper.getMainLooper());
    private final Runnable refresher = new Runnable() {
        @Override public void run() {
            if (panel.getParent() == null) return;
            refresh();
            ui.postDelayed(this, 1000);
        }
    };

    DiagnosticsOverlay(final GameActivity activity) {
        this.activity = activity;
        panel = new LinearLayout(activity);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(12, 10, 12, 10);
        panel.setBackgroundColor(0xCC101820);
        text = new TextView(activity);
        text.setTextColor(0xFFE8F3F8);
        text.setTextSize(11);
        text.setTypeface(android.graphics.Typeface.MONOSPACE);
        panel.addView(text);

        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        Button restart = new Button(activity);
        restart.setText("Restart display");
        restart.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View view) {
                GameActivity.nativeRestartDisplay();
            }
        });
        Button share = new Button(activity);
        share.setText("Share log");
        share.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View view) { shareLog(); }
        });
        Button hide = new Button(activity);
        hide.setText("Close");
        hide.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View view) { detach(); }
        });
        row.addView(restart);
        row.addView(share);
        row.addView(hide);
        panel.addView(row);
    }

    /** Read one native counter snapshot and rebuild the status text. */
    private void refresh() {
        long[] d = null;
        try {
            d = GameActivity.nativeDiagSnapshot();
        } catch (UnsatisfiedLinkError ignored) {
            text.setText("Diagnostics unavailable");
            return;
        }
        if (d == null || d.length < 17) {
            text.setText("Diagnostics unavailable");
            return;
        }
        String gpu = "";
        try {
            gpu = GameActivity.nativeDiagGpu();
        } catch (UnsatisfiedLinkError ignored) { }
        StringBuilder b = new StringBuilder();
        b.append("GPU ").append(gpu).append('\n');
        b.append("Renderer ").append(d[16] != 0 ? "headless" : (d[15] != 0 ? "ready" : "starting")).append('\n');
        b.append("flips ").append(d[0]).append("  drew ").append(d[1]).append("  acquired ").append(d[2]).append('\n');
        b.append("presented ").append(d[3]).append("  ok ").append(d[4]).append('\n');
        b.append("acquire TO ").append(d[5]).append("  errors ").append(d[6]).append(d[7]).append('\n');
        b.append("rebuilds sc ").append(d[8]).append("  surf ").append(d[9]).append('\n');
        b.append("swapchain ").append(d[11]).append('x').append(d[12])
                .append("  mode ").append(presentModeName((int) d[13]))
                .append("  rot ").append(d[14]).append('\n');
        b.append("window gen ").append(d[10]).append('\n');
        // The single most useful line: rendering works but nothing was shown.
        if (d[1] > 0 && d[4] == 0) {
            b.append("⚠ Rendering but zero frames reached the display — tap Restart display.\n");
        }
        text.setText(b.toString());
    }

    private static String presentModeName(int mode) {
        switch (mode) {
            case 0: return "IMMEDIATE";       // VK_PRESENT_MODE_IMMEDIATE_KHR
            case 1: return "MAILBOX";
            case 2: return "FIFO";
            case 3: return "FIFO_RELAXED";
            default: return "mode " + mode;
        }
    }

    void attach(android.view.ViewGroup parent) {
        if (panel.getParent() != null) return;
        android.widget.RelativeLayout.LayoutParams params =
                new android.widget.RelativeLayout.LayoutParams(
                        android.view.ViewGroup.LayoutParams.WRAP_CONTENT,
                        android.view.ViewGroup.LayoutParams.WRAP_CONTENT);
        params.addRule(android.widget.RelativeLayout.ALIGN_PARENT_TOP);
        params.addRule(android.widget.RelativeLayout.ALIGN_PARENT_START);
        parent.addView(panel, params);
        ui.removeCallbacks(refresher);
        ui.post(refresher);
    }

    boolean attached() {
        return panel.getParent() != null;
    }

    void detach() {
        ui.removeCallbacks(refresher);
        android.view.ViewGroup parent =
                panel.getParent() instanceof android.view.ViewGroup
                        ? (android.view.ViewGroup) panel.getParent() : null;
        if (parent != null) parent.removeView(panel);
    }

    /** Hand the current log files to the system share sheet; no PC needed. */
    private void shareLog() {
        File root = activity.getExternalFilesDir(null);
        if (root == null) root = activity.getFilesDir();
        StringBuilder body = new StringBuilder();
        String[] names = { "nfsu1.log", "nfsu1.previous.log", "logs/all.log", "logs/graphics.log" };
        for (String name : names) {
            File file = new File(root, name);
            if (file.exists()) {
                try {
                    java.io.FileInputStream in = new java.io.FileInputStream(file);
                    try {
                        java.util.Scanner scanner = new java.util.Scanner(in, "UTF-8")
                                .useDelimiter("\\A");
                        if (scanner.hasNext()) body.append(scanner.next());
                    } finally { in.close(); }
                } catch (java.io.IOException ignored) { }
            }
        }
        Intent share = new Intent(Intent.ACTION_SEND);
        share.setType("text/plain");
        if (body.length() > 0) {
            // Text is bounded by the rotated 32MB cap; trim to the last 2MB.
            int keep = Math.min(body.length(), 2 * 1024 * 1024);
            share.putExtra(Intent.EXTRA_TEXT, body.substring(body.length() - keep));
        } else {
            share.putExtra(Intent.EXTRA_TEXT, "No log file found in " + root);
        }
        activity.startActivity(Intent.createChooser(share, "Share NFSU log"));
    }
}
