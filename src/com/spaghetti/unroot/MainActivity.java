package com.spaghetti.unroot;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class MainActivity extends Activity {
    private static final String NAME = "Spaghetti Unroot 2.2";
    private static final String ORIGINAL = "https://github.com/RandomShitTest/DeRootify";
    private static final String LIST_APPS =
            "for u in $(ls /data/user); do pm list packages --user $u; done; true";
    private static final int UNINSTALL = 1;

    private enum Stage { SCANNING, SCANNED, CLEANING, CLEANED }

    private final RootShell shell = new RootShell();
    private Stage stage = Stage.SCANNING;
    private boolean rooted;
    /** Root was there, but the command that looks for files failed. */
    private boolean fileScanFailed;
    private List<Trace> traces = new ArrayList<>();
    private final List<String> uninstallQueue = new ArrayList<>();
    private boolean uninstalling;
    private final StringBuilder report = new StringBuilder();

    private TextView headline, body, headName, headSecond;
    private View heads, headBox;
    private StrandsView strands;
    private LinearLayout list;
    private Button mainButton, rescan;
    private Popup popup;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        buildScreen();
        scan();
    }

    /** The layouts depend on the window width, so a resize builds them again from the same state. */
    @Override
    public void onConfigurationChanged(Configuration config) {
        super.onConfigurationChanged(config);
        buildScreen();
        show();
        if (popup != null && popup.isShowing()) popup.fit();
    }

    @Override
    protected void onDestroy() {
        if (popup != null) popup.dismiss();
        super.onDestroy();
    }

    // ---- Work ----

    private void scan() {
        stage = Stage.SCANNING;
        show();
        new Thread(() -> {
            boolean root = shell.connect();
            List<Trace> files = root ? findFiles() : new ArrayList<>();
            List<Trace> found = new ArrayList<>();
            if (files != null) found.addAll(files);
            found.addAll(findApps(root));
            onScreen(() -> {
                rooted = root;
                fileScanFailed = files == null;
                traces = found;
                stage = Stage.SCANNED;
                note("Scan: root " + (root ? "active" : "not available") + ", " + found.size() + " found");
                if (fileScanFailed) note("  Files couldn't be checked");
                for (Trace t : found) note("  " + t.detail);
                show();
            });
        }).start();
    }

    /** Known files on this headset, or null if they couldn't be checked. Needs root. */
    private List<Trace> findFiles() {
        List<String> paths = knownPaths();
        String out = shell.run("for f in " + String.join(" ", paths) + "; do [ -e $f ] && echo $f; done; true");
        if (out == null) return null;
        List<Trace> found = new ArrayList<>();
        for (String line : out.split("\n")) {
            String path = line.trim();
            if (paths.contains(path)) found.add(Trace.file(path));
        }
        return found;
    }

    private List<Trace> findApps(boolean root) {
        Set<String> installed = root ? listApps() : null;
        List<Trace> found = new ArrayList<>();
        for (String[] app : Leftovers.APPS) {
            boolean visible = isInstalled(app[0]);
            if (visible || installed != null && installed.contains("package:" + app[0])) {
                found.add(Trace.app(app[0], app[1], visible));
            }
        }
        return found;
    }

    /** "package:name" for every app of every user, or null if that couldn't be read. */
    private Set<String> listApps() {
        String out = shell.run(LIST_APPS);
        // The command ends in "true", so a failed listing shows up as no packages at all.
        if (out == null || !out.contains("package:")) return null;
        return new HashSet<>(Arrays.asList(out.split("\\s+")));
    }

    private boolean isInstalled(String app) {
        try {
            getPackageManager().getApplicationInfo(app, 0);
            return true;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    private static List<String> knownPaths() {
        List<String> paths = new ArrayList<>(Arrays.asList(Leftovers.FILES));
        paths.addAll(Arrays.asList(Leftovers.DOWNLOADS));
        return paths;
    }

    private List<Trace> ticked() {
        List<Trace> chosen = new ArrayList<>();
        for (Trace t : traces) if (t.ticked) chosen.add(t);
        return chosen;
    }

    private void askThenClean() {
        List<Trace> chosen = ticked();
        if (stage != Stage.SCANNED || uninstalling || chosen.isEmpty()) return;
        if (!rooted) {
            // Android asks about each app itself.
            uninstallQueue.clear();
            for (Trace t : chosen) uninstallQueue.add(t.app);
            uninstalling = true;
            rescan.setEnabled(false);
            uninstallNext();
            return;
        }
        int apps = 0;
        for (Trace t : chosen) if (t.app != null) apps++;
        int files = chosen.size() - apps;
        String what = files == 0 ? count(apps, "app")
                : apps == 0 ? count(files, "file")
                : count(files, "file") + " and " + count(apps, "app");
        open(new Popup(this, "Delete " + things(chosen.size()) + "?", what + ". You can't undo this.")
                .left("Cancel", null)
                .rightDeletes("Delete", () -> clean(chosen)));
    }

    private void clean(List<Trace> chosen) {
        if (stage != Stage.SCANNED) return;
        stage = Stage.CLEANING;
        show();
        List<Trace> all = traces;
        new Thread(() -> {
            for (Trace t : chosen) {
                if (t.path == null) continue;
                // Singularity mounts this folder over system paths, so let go of those first.
                if (t.path.equals("/data/adb/sound_overlay")) {
                    shell.run("umount -l /product/overlay; umount -l /system_ext/etc/bootanim/meta-horizonos.glb");
                }
                shell.run("rm -rf " + t.path);
            }
            // Files are checked now, because removing the root manager can end root access.
            for (Trace t : all) t.result = Trace.Result.KEPT;
            for (Trace t : chosen) if (t.path != null) t.result = checkFile(t.path);
            for (Trace t : chosen) if (t.app != null) shell.run("pm uninstall " + t.app);
            checkApps(chosen);
            onScreen(() -> {
                for (Trace t : all) note(t.result.label + ": " + t.detail);
                stage = Stage.CLEANED;
                show();
            });
        }).start();
    }

    private Trace.Result checkFile(String path) {
        String out = shell.run("[ -e " + path + " ] && echo there || echo gone");
        if (out == null) return Trace.Result.NOT_CHECKED;
        if (out.contains("there")) return Trace.Result.STILL_THERE;
        return out.contains("gone") ? Trace.Result.REMOVED : Trace.Result.NOT_CHECKED;
    }

    private void checkApps(List<Trace> chosen) {
        // Apps that only another user has can't be looked up without root.
        boolean hidden = false;
        for (Trace t : chosen) if (t.app != null && !t.visible) hidden = true;
        Set<String> installed = hidden ? listApps() : null;
        for (Trace t : chosen) {
            if (t.app == null) continue;
            if (isInstalled(t.app) || installed != null && installed.contains("package:" + t.app)) {
                t.result = Trace.Result.STILL_THERE;
            } else {
                t.result = t.visible || installed != null ? Trace.Result.REMOVED : Trace.Result.NOT_CHECKED;
            }
        }
    }

    private void uninstallNext() {
        if (uninstallQueue.isEmpty()) {
            uninstalling = false;
            scan();
            return;
        }
        Intent ask = new Intent(Intent.ACTION_UNINSTALL_PACKAGE, Uri.parse("package:" + uninstallQueue.remove(0)));
        startActivityForResult(ask.putExtra(Intent.EXTRA_RETURN_RESULT, true), UNINSTALL);
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        if (request == UNINSTALL && uninstalling) uninstallNext();
    }

    private void reboot() {
        new Thread(() -> {
            if (shell.run("svc power reboot || reboot") == null) {
                onScreen(() -> toast("Reboot didn't work, hold the power button instead"));
            }
        }).start();
    }

    /** Runs on the main thread, unless the activity is already gone. */
    private void onScreen(Runnable update) {
        runOnUiThread(() -> {
            if (!isFinishing() && !isDestroyed()) update.run();
        });
    }

    // ---- Screen ----

    private void buildScreen() {
        setContentView(R.layout.main);
        headline = findViewById(R.id.headline);
        body = findViewById(R.id.body);
        strands = findViewById(R.id.strands);
        heads = findViewById(R.id.heads);
        headBox = findViewById(R.id.head_box);
        headName = findViewById(R.id.head_name);
        headSecond = findViewById(R.id.head_second);
        list = findViewById(R.id.list);
        mainButton = findViewById(R.id.main_button);
        rescan = findViewById(R.id.rescan);
        rescan.setOnClickListener(v -> {
            if (!busy()) scan();
        });
        findViewById(R.id.copy_log).setOnClickListener(v -> copyReport());
        findViewById(R.id.about).setOnClickListener(v -> about());
    }

    private boolean busy() {
        return stage == Stage.SCANNING || stage == Stage.CLEANING || uninstalling;
    }

    private void show() {
        list.removeAllViews();
        heads.setVisibility(View.GONE);
        mainButton.setVisibility(View.GONE);
        rescan.setEnabled(!busy());
        if (stage == Stage.SCANNING) strands.start(getColor(R.color.white));
        else if (stage == Stage.CLEANING) strands.start(getColor(R.color.semolina));
        else strands.stop();

        switch (stage) {
            case SCANNING:
                say("Scanning", "Looking for root, leftover files and root apps.");
                break;
            case SCANNED:
                if (traces.isEmpty()) showNothingFound();
                else showFound();
                break;
            case CLEANING:
                say("Deleting " + things(ticked().size()), "Keep the app open until this finishes.");
                showTraces(true);
                break;
            case CLEANED:
                showResults();
                break;
        }
    }

    private void say(String head, String text) {
        headline.setText(head);
        body.setText(text);
    }

    private void showFound() {
        if (!rooted) {
            say("Root apps found, but no root access", "You can uninstall these apps. To find leftover files too, "
                    + "allow Spaghetti Unroot in your root manager, then rescan.");
        } else {
            say("Root is on, " + things(traces.size()) + " found", "Uncheck anything you want to keep."
                    + (fileScanFailed ? " Files couldn't be checked, rescan to try again." : ""));
        }
        showTraces(false);
        mainButton.setBackgroundResource(R.drawable.main_yellow);
        mainButton.setOnClickListener(v -> askThenClean());
        mainButton.setVisibility(View.VISIBLE);
        updateCount();
    }

    private void updateCount() {
        int chosen = ticked().size();
        mainButton.setEnabled(chosen > 0);
        mainButton.setText(chosen == 0 ? "Nothing checked" : (rooted ? "Delete " : "Uninstall ") + chosen);
    }

    private void showTraces(boolean locked) {
        heads("Name", "Where", true);
        for (Trace t : traces) {
            View row = addRow(t.name, t.where);
            row.setActivated(t.ticked);
            row.setAccessibilityDelegate(new CheckBoxRole());
            if (locked) continue;
            row.setBackgroundResource(R.drawable.pointer_fill);
            row.setForeground(getDrawable(R.drawable.focus_light));
            row.setFocusable(true);
            row.setOnClickListener(v -> {
                t.ticked = !t.ticked;
                v.setActivated(t.ticked);
                v.sendAccessibilityEvent(AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED);
                updateCount();
            });
        }
    }

    /** Lists what was looked for, so an empty result still says something. */
    private void showNothingFound() {
        if (!rooted) {
            say("No root found", "Leftover files can only be checked while root is on.");
        } else if (fileScanFailed) {
            say("Root is on, but the scan failed", "Rescan to try again.");
        } else {
            say("Root is on, nothing found", "None of the known leftovers are here. Reboot to turn root off.");
        }
        heads("Checked", "Result", false);
        Map<String, Integer> folders = new LinkedHashMap<>();
        for (String path : knownPaths()) {
            folders.merge(path.substring(0, path.lastIndexOf('/')), 1, Integer::sum);
        }
        for (Map.Entry<String, Integer> folder : folders.entrySet()) {
            String result = !rooted ? "Needs root" : fileScanFailed ? "Couldn't check"
                    : noneOf(folder.getValue(), "known name");
            useWords(addRow(folder.getKey(), result), false);
        }
        View apps = addRow("Installed apps", noneOf(Leftovers.APPS.length, "known root app"));
        ((TextView) apps.findViewById(R.id.name)).setTypeface(Typeface.SANS_SERIF);
        useWords(apps, false);
        if (rooted) showReboot();
    }

    private void showResults() {
        int left = 0;
        boolean rootLost = false;
        heads("Name", "Result", false);
        for (Trace t : traces) {
            boolean removed = t.result == Trace.Result.REMOVED;
            boolean failed = !removed && t.result != Trace.Result.KEPT;
            if (!removed) left++;
            if (t.path != null && t.result == Trace.Result.NOT_CHECKED) rootLost = true;
            View row = addRow(t.name, t.result.label);
            useWords(row, failed);
            if (removed) ((TextView) row.findViewById(R.id.name)).setTextColor(getColor(R.color.soft));
            if (failed) ((TextView) row.findViewById(R.id.second)).setTextColor(getColor(R.color.white));
        }
        say(left == 0 ? "Done, everything on the list is gone" : "Done, " + things(left) + " left",
                rootLost ? "Root stopped working, so some files couldn't be checked. Reboot to turn root off."
                        : left == 0 ? "Reboot to turn root off."
                        : "Reboot to turn root off. Rescan first if you want to try again.");
        showReboot();
    }

    private void showReboot() {
        mainButton.setText("Reboot");
        mainButton.setEnabled(true);
        mainButton.setBackgroundResource(R.drawable.main_pale);
        mainButton.setOnClickListener(v -> reboot());
        mainButton.setVisibility(View.VISIBLE);
    }

    private void heads(String first, String second, boolean boxes) {
        headName.setText(first);
        headSecond.setText(second);
        headBox.setVisibility(boxes ? View.INVISIBLE : View.GONE);
        heads.setVisibility(getResources().getBoolean(R.bool.wide) ? View.VISIBLE : View.GONE);
    }

    /** Adds a row and the line under it. */
    private View addRow(String name, String second) {
        View row = getLayoutInflater().inflate(R.layout.row, list, false);
        ((TextView) row.findViewById(R.id.name)).setText(name);
        ((TextView) row.findViewById(R.id.second)).setText(second);
        list.addView(row);
        View line = new View(this);
        line.setBackgroundColor(getColor(R.color.hair));
        int height = Math.max(1, Math.round(getResources().getDisplayMetrics().density));
        list.addView(line, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, height));
        return row;
    }

    /** For rows without a checkbox, whose second column is words instead of a path. */
    private void useWords(View row, boolean bold) {
        row.findViewById(R.id.box).setVisibility(View.GONE);
        TextView second = row.findViewById(R.id.second);
        second.setTypeface(bold ? Typeface.DEFAULT_BOLD : Typeface.SANS_SERIF);
        // The line height is stored as extra spacing for the old font, so set it again.
        if (Build.VERSION.SDK_INT >= 28) {
            second.setLineHeight(getResources().getDimensionPixelSize(R.dimen.second_line));
        }
    }

    /** Makes a row read as a checkbox to screen readers. */
    private static final class CheckBoxRole extends View.AccessibilityDelegate {
        @Override
        public void onInitializeAccessibilityNodeInfo(View row, AccessibilityNodeInfo info) {
            super.onInitializeAccessibilityNodeInfo(row, info);
            info.setClassName(CheckBox.class.getName());
            info.setCheckable(true);
            info.setChecked(row.isActivated());
        }

        @Override
        public void onInitializeAccessibilityEvent(View row, AccessibilityEvent event) {
            super.onInitializeAccessibilityEvent(row, event);
            event.setClassName(CheckBox.class.getName());
            event.setChecked(row.isActivated());
        }
    }

    // ---- Dialogs and log ----

    /** One dialog at a time, so a double tap can't stack two. */
    private void open(Popup next) {
        if (popup != null && popup.isShowing()) return;
        popup = next;
        popup.show();
    }

    private void about() {
        open(new Popup(this, NAME, "github.com/glazerafk/spaghetti-unrooter\n\n"
                + "Based on DeRootify by RandomShitTest.\ngithub.com/RandomShitTest/DeRootify\n\n"
                + "Free, not for sale.")
                .left("Open DeRootify", this::openOriginal)
                .rightCloses("Close"));
    }

    private void openOriginal() {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(ORIGINAL)));
        } catch (Exception e) {
            toast("No browser found");
        }
    }

    private void note(String line) { report.append(line).append('\n'); }

    private void copyReport() {
        String text = NAME + " on " + Build.MODEL + " (" + Build.DEVICE + "), Android "
                + Build.VERSION.RELEASE + "\n" + report;
        ((ClipboardManager) getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("Report", text));
        toast("Log copied");
    }

    // ---- Small helpers ----

    private static String count(int n, String what) { return n + " " + what + (n == 1 ? "" : "s"); }
    private static String things(int n) { return count(n, "thing"); }
    private static String noneOf(int n, String what) { return count(n, what) + (n == 1 ? ", not found" : ", none found"); }
    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_LONG).show(); }
}
