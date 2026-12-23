package org.nfsu.android;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.view.View;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * Workarounds for Android GPUs that report a working swapchain while never
 * showing a frame (the Helio G100 / Mali black screen). Written into
 * nfsu1x_env.txt next to the game runtime, read by the native renderer at
 * boot — no adb, setprop or PC required. Defaults are the safe path:
 * plain FIFO present mode and compositor-side rotation.
 */
final class GraphicsSettingsDialog {
    /** env-file keys; the native side reads these names directly. */
    private static final String PRESENT_MODE_KEY = "NFSU_VK_PRESENT_MODE";
    private static final String PREROTATE_KEY = "NFSU_VK_PREROTATE";

    static void show(final Activity activity) {
        final File file = settingsFile(activity);

        View form = activity.getLayoutInflater().inflate(
                R.layout.graphics_settings, null);
        final RadioGroup presentMode = form.findViewById(R.id.present_mode_group);
        final RadioGroup prerotate = form.findViewById(R.id.prerotate_group);

        // Value semantics: present mode 0 = tiler-safe FIFO default,
        // 1 = IMMEDIATE-first (old policy), 2 = FIFO_RELAXED preference.
        // Prerotate: 0 = compositor rotation (safe), 1 = native pre-rotation.
        selectByTag(presentMode, readValue(file, PRESENT_MODE_KEY), "0");
        selectByTag(prerotate, readValue(file, PREROTATE_KEY), "0");

        new AlertDialog.Builder(activity)
                .setTitle(R.string.graphics_settings_title)
                .setView(form)
                .setPositiveButton(R.string.graphics_settings_save,
                        new DialogInterface.OnClickListener() {
                            @Override public void onClick(DialogInterface dialog, int which) {
                                String mode = tagOf(presentMode);
                                String rot = tagOf(prerotate);
                                try {
                                    write(file, PRESENT_MODE_KEY, mode, PREROTATE_KEY, rot);
                                } catch (IOException exception) {
                                    android.util.Log.e("GraphicsSettings",
                                            "Cannot save settings", exception);
                                    android.widget.Toast.makeText(activity,
                                            R.string.graphics_settings_save_failed,
                                            android.widget.Toast.LENGTH_LONG).show();
                                }
                            }
                        })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private static File settingsFile(Activity activity) {
        File root = activity.getExternalFilesDir(null);
        if (root == null) root = activity.getFilesDir();
        return new File(root, "nfsu1x_env.txt");
    }

    private static String readValue(File file, String key) {
        if (!file.exists()) return "";
        try {
            java.io.FileInputStream in = new java.io.FileInputStream(file);
            try {
                java.util.Scanner scanner = new java.util.Scanner(in, "UTF-8");
                while (scanner.hasNextLine()) {
                    String line = scanner.nextLine().trim();
                    if (line.startsWith(key + "="))
                        return line.substring(key.length() + 1).trim();
                }
            } finally { in.close(); }
        } catch (IOException ignored) { }
        return "";
    }

    /** Check the radio button whose android:tag equals value, or fallback. */
    private static void selectByTag(RadioGroup group, String value, String fallback) {
        for (int i = 0; i < group.getChildCount(); i++) {
            RadioButton button = (RadioButton) group.getChildAt(i);
            if (button.getTag() != null && button.getTag().equals(value)) {
                button.setChecked(true);
                return;
            }
        }
        for (int i = 0; i < group.getChildCount(); i++) {
            RadioButton button = (RadioButton) group.getChildAt(i);
            if (button.getTag() != null && button.getTag().equals(fallback)) {
                button.setChecked(true);
                return;
            }
        }
    }

    private static String tagOf(RadioGroup group) {
        int id = group.getCheckedRadioButtonId();
        if (id < 0) return "0";
        View selected = group.findViewById(id);
        Object tag = selected != null ? selected.getTag() : null;
        return tag != null ? tag.toString() : "0";
    }

    /** Rewrite the env file with the two settings, preserving other lines. */
    private static void write(File file, String keyA, String valueA,
            String keyB, String valueB) throws IOException {
        List<String> lines = new ArrayList<>();
        if (file.exists()) {
            java.io.FileInputStream in = new java.io.FileInputStream(file);
            try {
                java.util.Scanner scanner = new java.util.Scanner(in, "UTF-8");
                while (scanner.hasNextLine()) {
                    String line = scanner.nextLine();
                    if (line.startsWith(keyA + "=") || line.startsWith(keyB + "=")) continue;
                    if (!line.trim().isEmpty()) lines.add(line);
                }
            } finally { in.close(); }
        }
        lines.add(keyA + "=" + valueA);
        lines.add(keyB + "=" + valueB);
        OutputStream out = new FileOutputStream(file);
        try {
            StringBuilder content = new StringBuilder();
            for (String line : lines) content.append(line).append('\n');
            out.write(content.toString().getBytes("UTF-8"));
        } finally { out.close(); }
    }
}
