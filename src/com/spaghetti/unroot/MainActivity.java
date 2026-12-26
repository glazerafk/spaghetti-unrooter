// Modified from DeRootify v1.2.0 by RandomShitTest
// https://github.com/RandomShitTest/DeRootify - see LICENSE. Not for sale.
package com.spaghetti.unroot;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.RelativeSizeSpan;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;


import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class MainActivity extends Activity {

    private static final int REQ_STORAGE = 1001;
    private static final int STEP_DELAY_MS = 650;

    private TextView rootStatus, statusLine, log, footer, toggleDetails, buildInfo;
    private TextView btnDiagnose, btnCopyLog;
    private TextView txtChangeHeadset, txtChangeTool;
    private ProgressBar progress;
    private Button btnClean, btnRecheck, btnSecondary, btnRemoveSelf, btnTryWithoutRoot, btnNukeTmp;
    private Button btnConfirmHeadset, btnConfirmTool;
    private LinearLayout setupGroup, progressGroup, headsetGroup, toolGroup;
    private LinearLayout cellQuest2, cellQuest3, cellQuest3s, cellQuestPro;
    private Handler mainHandler = new Handler(Looper.getMainLooper());
    private StringBuilder logBuf = new StringBuilder();
    private boolean isRooted = false;
    private boolean running = false;
    private boolean hasRunOnce = false;
    private boolean detailsShown = false;
    private boolean forcedNoRoot = false;
    private String selectedHeadset = null;
    private String selectedTool = null;
    private String pendingHeadset = null;
    private String pendingTool = null;
    // Tap-7-times-on-the-logo unlock for the last-resort "wipe all of tmp" tool.
    private int logoTapCount = 0;
    private long lastLogoTapAt = 0;
    private static final long LOGO_TAP_WINDOW_MS = 3000;

    private void onLogoTappedForNukeUnlock() {
        long now = System.currentTimeMillis();
        if (now - lastLogoTapAt > LOGO_TAP_WINDOW_MS) logoTapCount = 0;
        lastLogoTapAt = now;
        logoTapCount++;
        if (logoTapCount >= 7) {
            logoTapCount = 0;
            if (btnNukeTmp.getVisibility() != View.VISIBLE) {
                btnNukeTmp.setVisibility(View.VISIBLE);
                Toast.makeText(this, "Last-resort tool unlocked", Toast.LENGTH_SHORT).show();
            }
        }
    }

    private void showNukeWarning1() {
        new AlertDialog.Builder(this)
                .setTitle("Warning 1 of 3")
                .setMessage("This will permanently delete EVERYTHING inside /data/local/tmp, "
                        + "not just the files this app knows about. Anything else stored "
                        + "there, including files other apps or the system may be using, "
                        + "will be erased too.")
                .setPositiveButton("Continue", (d, w) -> showNukeWarning2())
                .setNegativeButton("Cancel", null)
                .setCancelable(false)
                .show();
    }

    private void showNukeWarning2() {
        new AlertDialog.Builder(this)
                .setTitle("Warning 2 of 3")
                .setMessage("This is NOT recommended for normal use. Only use this if "
                        + "the regular cleanup failed and you have no other way to "
                        + "clear out leftover root-tool files. The authors are not responsible "
                        + "for any damage to your headset, data loss, or instability that "
                        + "results from using this.")
                .setPositiveButton("Continue", (d, w) -> showNukeWarning3())
                .setNegativeButton("Cancel", null)
                .setCancelable(false)
                .show();
    }

    private void showNukeWarning3() {
        new AlertDialog.Builder(this)
                .setTitle("Warning 3 of 3 - Final confirmation")
                .setMessage("Last chance: tapping \"Delete everything in tmp\" below will wipe "
                        + "the entire /data/local/tmp directory right now. This cannot be "
                        + "undone. This is a last resort only. Proceed?")
                .setPositiveButton("Delete everything in tmp", (d, w) -> wipeTmpCompletely())
                .setNegativeButton("Cancel", null)
                .setCancelable(false)
                .show();
    }

    private void wipeTmpCompletely() {
        Toast.makeText(this, "Wiping /data/local/tmp...", Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            boolean ok = tryRunAsRoot("find /data/local/tmp -mindepth 1 -exec rm -rf {} +");
            mainHandler.post(() -> Toast.makeText(this,
                    ok ? "/data/local/tmp has been wiped" : "Wipe failed - superuser denied or unavailable",
                    Toast.LENGTH_LONG).show());
        }).start();
    }

    // Root managers that have their own "grant superuser to this app" screen.
    private static final String[] ROOT_MANAGER_APPS = {
        "com.sukisu.nova",
        "com.sukisu.ultra",
        "com.resukisu.resukisu",
        "com.topjohnwu.magisk",
        "com.singularity.magisk",
        "io.github.vvb2060.magisk",
        "eu.chainfire.supersu",
        "com.noshufou.android.su",
        "com.koushikdutta.superuser",
        "com.thirdparty.superuser",
        "com.kingouser.com",
        "com.kingroot.kinguser",
        "com.kingo.root",
        "me.weishu.kernelsu",
        "com.rifsxd.ksunext",
        "me.bmax.apatch",
        "org.matrix.vector.manager",
        "org.lsposed.manager",
        "com.zachspong.temprootremovejb",
        "com.ramdroid.appquarantine",
        "com.ramdroid.appquarantinepro",
        "com.koushikdutta.rommanager",
        "com.koushikdutta.rommanager.license",
        "com.dimonvideo.luckypatcher",
        "com.chelpus.lackypatch",
        "com.formyhm.hideroot"
    };

    // Known root-exploit apps (not managers) - each gets a package to uninstall and,
    // where known, an "open" shortcut in the status screen.
    private static final String[] EXPLOIT_PKGS = { "tir.am.isu", "com.raspsu.app", "com.lumi.singularity" };
    private static final String[] EXPLOIT_LABELS = { "Tiramisu", "RASPSU", "Singularity" };

    private static final String OTHER_TOOL = "Other / not sure";
    private static final String[] TOOL_LABELS = { "Tiramisu", "RASPSU", "Singularity", OTHER_TOOL };

    // Everything deroot should offer to uninstall, including the exploit apps themselves.
    private static final String[] KNOWN_ROOT_PKGS;
    static {
        KNOWN_ROOT_PKGS = new String[ROOT_MANAGER_APPS.length + EXPLOIT_PKGS.length];
        System.arraycopy(ROOT_MANAGER_APPS, 0, KNOWN_ROOT_PKGS, 0, ROOT_MANAGER_APPS.length);
        System.arraycopy(EXPLOIT_PKGS, 0, KNOWN_ROOT_PKGS, ROOT_MANAGER_APPS.length, EXPLOIT_PKGS.length);
    }

    private static final String[] TMP_LEFTOVERS = {
        "/data/local/tmp/tiramisu",
        "/data/local/tmp/.tiramisu",
        "/data/local/tmp/.tcmd",
        "/data/local/tmp/run-out.txt",
        "/data/local/tmp/tiramisu-q2",
        "/data/local/tmp/mochi",
        "/data/local/tmp/mochi.log",
        "/data/local/tmp/q2.log",
        "/data/local/tmp/q2root.log",
        "/data/local/tmp/frida-server",
        "/data/local/tmp/.raspsu",
        "/data/local/tmp/.rh",
        "/data/local/tmp/fugu",
        "/data/local/tmp/dfpoison",
        "/data/local/tmp/e2e.dex",
        "/data/local/tmp/magisk.apk",
        "/data/local/tmp/singularity_magisk.sh",
        "/data/local/tmp/singularity_usb_switches",
        "/data/local/tmp/singularity_usb_pause",
        "/data/local/tmp/kugel_q2",
        "/data/local/tmp/kugel.log",
        "/data/local/tmp/payload_chain.sh",
        "/data/local/tmp/payload_chain.log",
        "/data/local/tmp/stager.log",
        "/data/local/tmp/stager.err",
        "/data/local/tmp/rdbg_cred.ko",
        "/data/local/tmp/uv.ko",
        "/data/local/tmp/flip.ko",
        "/data/local/tmp/cfg_patched.bin",
        "/data/local/tmp/out_inject.spec",
        "/data/local/tmp/out_libas.spec",
        "/data/local/tmp/out_cfg.spec",
        "/data/local/tmp/out_cfg_pe.spec",
        "/data/local/tmp/hide_mc2.pid",
        "/data/local/tmp/hide_mc2.log",
        "/data/local/tmp/empty_mc2.so",
        "/data/local/tmp/meta-horizonos.glb",
        "/data/local/tmp/StartupSoundOverlay.apk",
        "/data/local/tmp/gamepad_toggle.sh",
        "/data/local/tmp/gamepad-cache-patched.txt",
        "/data/local/tmp/persistent_port.sh",
        "/data/local/tmp/remove_modules.sh",
        "/data/local/tmp/soft_reboot.sh",
        "/data/local/tmp/disable_ota.sh",
        "/data/local/tmp/bootanimation.sh",
        "/data/adb/sound_overlay"
    };

    // Fallback su binary locations, tried if the bare "su" command isn't resolvable
    // via this app process's PATH (some root managers don't put it on PATH for apps).
    private static final String[] SU_PATHS = {
        "su",
        "/system/bin/su",
        "/system/xbin/su",
        "/sbin/su",
        "/su/bin/su",
        "/vendor/bin/su",
        "/data/adb/ksu/bin/su",
        "/debug_ramdisk/su"
    };

    private static final String ORIGINAL_REPO = "RandomShitTest/DeRootify";
    private static final String MY_REPO = "glazerafk/spaghetti-unrooter";
    private static final String BUILD_BRANCH = "Modified build";
    private static final String BUILD_TAG = "v1.0";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        rootStatus = (TextView) findViewById(R.id.rootStatus);
        statusLine = (TextView) findViewById(R.id.statusLine);
        log = (TextView) findViewById(R.id.log);
        footer = (TextView) findViewById(R.id.footer);
        progress = (ProgressBar) findViewById(R.id.progress);
        btnClean = (Button) findViewById(R.id.btnClean);
        btnRecheck = (Button) findViewById(R.id.btnRecheck);
        btnSecondary = (Button) findViewById(R.id.btnSecondary);
        btnRemoveSelf = (Button) findViewById(R.id.btnRemoveSelf);
        btnNukeTmp = (Button) findViewById(R.id.btnNukeTmp);
        btnTryWithoutRoot = (Button) findViewById(R.id.btnTryWithoutRoot);
        btnConfirmHeadset = (Button) findViewById(R.id.btnConfirmHeadset);
        btnConfirmTool = (Button) findViewById(R.id.btnConfirmTool);
        cellQuest2 = (LinearLayout) findViewById(R.id.cellQuest2);
        cellQuest3 = (LinearLayout) findViewById(R.id.cellQuest3);
        cellQuest3s = (LinearLayout) findViewById(R.id.cellQuest3s);
        cellQuestPro = (LinearLayout) findViewById(R.id.cellQuestPro);
        setupGroup = (LinearLayout) findViewById(R.id.setupGroup);
        progressGroup = (LinearLayout) findViewById(R.id.progressGroup);
        headsetGroup = (LinearLayout) findViewById(R.id.headsetGroup);
        toolGroup = (LinearLayout) findViewById(R.id.toolGroup);
        toggleDetails = (TextView) findViewById(R.id.toggleDetails);
        buildInfo = (TextView) findViewById(R.id.buildInfo);
        buildInfo.setText(BUILD_TAG + "  \u00b7  based on DeRootify v1.2.0 by RandomShitTest\ngithub.com/" + ORIGINAL_REPO);
        buildInfo.setOnClickListener(v -> showAboutDialog());
        btnDiagnose = (TextView) findViewById(R.id.btnDiagnose);
        btnCopyLog = (TextView) findViewById(R.id.btnCopyLog);
        btnDiagnose.setOnClickListener(v -> runDiagnose());
        btnCopyLog.setOnClickListener(v -> copyLogToClipboard());
        txtChangeHeadset = (TextView) findViewById(R.id.txtChangeHeadset);
        txtChangeTool = (TextView) findViewById(R.id.txtChangeTool);
        txtChangeHeadset.setOnClickListener(v -> {
            if (!running) reopenHeadsetPicker();
        });
        txtChangeTool.setOnClickListener(v -> {
            if (!running) showToolPicker();
        });

        btnClean.setOnClickListener(v -> onDeRootNowClicked());
        btnRecheck.setOnClickListener(v -> checkRoot());
        btnRemoveSelf.setOnClickListener(v -> new Thread(() -> {
            deleteDownloadedApk();
            mainHandler.post(() -> requestUninstall(getPackageName()));
        }).start());
        btnTryWithoutRoot.setOnClickListener(v -> {
            forcedNoRoot = true;
            ensurePermissionThenClean();
        });
        btnNukeTmp.setOnClickListener(v -> showNukeWarning1());
        cellQuest2.setOnClickListener(v -> { onHeadsetCellTapped("Quest 2"); });
        cellQuest3.setOnClickListener(v -> { onHeadsetCellTapped("Quest 3"); });
        cellQuest3s.setOnClickListener(v -> { onHeadsetCellTapped("Quest 3S"); });
        cellQuestPro.setOnClickListener(v -> { onHeadsetCellTapped("Quest Pro"); });
        btnConfirmHeadset.setOnClickListener(v -> onHeadsetConfirmed());
        btnConfirmTool.setOnClickListener(v -> onToolConfirmed());
        findViewById(R.id.imgLogo).setOnClickListener(v -> { onLogoTappedForNukeUnlock(); });
        toggleDetails.setOnClickListener(v -> {
            detailsShown = !detailsShown;
            log.setVisibility(detailsShown ? View.VISIBLE : View.GONE);
            toggleDetails.setText(detailsShown ? "Hide details \u25B4" : "Show details \u25BE");
        });

        startOnboarding();
    }

    /** Tries to auto-detect the headset model; falls back to asking the user. */
    private String detectHeadset() {
        String device = Build.DEVICE;
        if (device == null) return null;
        switch (device.toLowerCase()) {
            case "hollywood": return "Quest 2";
            case "eureka": return "Quest 3";
            case "panther": return "Quest 3S";
            case "seacliff": return "Quest Pro";
            default: return null;
        }
    }

    private void startOnboarding() {
        String detected = detectHeadset();
        headsetGroup.setVisibility(View.VISIBLE);
        btnConfirmTool.setVisibility(View.GONE);
        txtChangeHeadset.setVisibility(View.GONE);
        rootStatus.setText("Select your headset");
        pendingHeadset = detected;
        highlightHeadsetCell(detected);
        updateConfirmHeadsetText();
    }

    /** Hides everything that only makes sense once a cleanup run has actually happened,
     *  so going back to pick a different headset/tool doesn't leave it dangling on screen. */
    private void hideRunArtifacts() {
        progressGroup.setVisibility(View.GONE);
        toggleDetails.setVisibility(View.GONE);
        btnCopyLog.setVisibility(View.GONE);
        log.setVisibility(View.GONE);
        detailsShown = false;
        toggleDetails.setText("Show details \u25BE");
        btnRemoveSelf.setVisibility(View.GONE);
        footer.setText("");
    }

    private void reopenHeadsetPicker() {
        toolGroup.setVisibility(View.GONE);
        btnConfirmTool.setVisibility(View.GONE);
        txtChangeTool.setVisibility(View.GONE);
        setupGroup.setVisibility(View.GONE);
        btnClean.setVisibility(View.GONE);
        txtChangeHeadset.setVisibility(View.GONE);
        hideRunArtifacts();
        pendingHeadset = selectedHeadset;
        headsetGroup.setVisibility(View.VISIBLE);
        rootStatus.setText("Select your headset");
        rootStatus.setTextColor(0xFFFFFFFF);
        highlightHeadsetCell(pendingHeadset);
        updateConfirmHeadsetText();
    }

    private void updateConfirmHeadsetText() {
        setConfirmText(btnConfirmHeadset, pendingHeadset);
    }

    private void setConfirmText(Button btn, String selection) {
        if (selection == null) {
            btn.setText("Confirm");
            btn.setEnabled(false);
            btn.setBackgroundResource(R.drawable.card_outline_disabled);
            btn.setTextColor(0xFF565656);
            return;
        }
        String full = "Confirm\n[ " + selection + " ]";
        SpannableString s = new SpannableString(full);
        s.setSpan(new RelativeSizeSpan(0.6f), full.indexOf('\n') + 1, full.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        btn.setText(s);
        btn.setEnabled(true);
        btn.setBackgroundResource(R.drawable.card_ghost_confirm);
        btn.setTextColor(0xFFFFFFFF);
    }

    private LinearLayout cellFor(String label) {
        if (label == null) return null; // headset not recognized
        switch (label) {
            case "Quest 2": return cellQuest2;
            case "Quest 3": return cellQuest3;
            case "Quest 3S": return cellQuest3s;
            case "Quest Pro": return cellQuestPro;
            default: return null;
        }
    }

    private void highlightHeadsetCell(String label) {
        cellQuest2.setBackgroundResource(R.drawable.card_outline_gray);
        cellQuest3.setBackgroundResource(R.drawable.card_outline_gray);
        cellQuest3s.setBackgroundResource(R.drawable.card_outline_gray);
        cellQuestPro.setBackgroundResource(R.drawable.card_outline_gray);
        LinearLayout match = cellFor(label);
        if (match != null) match.setBackgroundResource(R.drawable.card_outline_orange);
    }

    private void onHeadsetCellTapped(String label) {
        pendingHeadset = label;
        highlightHeadsetCell(label);
        updateConfirmHeadsetText();
    }

    private void onHeadsetConfirmed() {
        if (pendingHeadset == null) return;
        selectedHeadset = pendingHeadset;
        txtChangeHeadset.setText(selectedHeadset + " (change)");
        txtChangeHeadset.setVisibility(View.VISIBLE);
        headsetGroup.setVisibility(View.GONE);
        showToolPicker();
    }

    private void showToolPicker() {
        setupGroup.setVisibility(View.GONE);
        btnClean.setVisibility(View.GONE);
        txtChangeTool.setVisibility(View.GONE);
        hideRunArtifacts();
        if (toolGroup.getChildCount() == 0) buildToolCards();
        rootStatus.setText("Select the tool\nyou used to root with");
        rootStatus.setTextColor(0xFFFFFFFF);
        pendingTool = selectedTool != null ? selectedTool : detectInstalledTool();
        toolGroup.setVisibility(View.VISIBLE);
        btnConfirmTool.setVisibility(View.VISIBLE);
        highlightToolCard(pendingTool);
        updateConfirmToolText();
    }

    /** Auto-selects whichever known exploit app is actually installed, so most people never
     *  need to pick manually. Only used the first time through, not when changing tools. */
    private String detectInstalledTool() {
        PackageManager pm = getPackageManager();
        for (int i = 0; i < EXPLOIT_PKGS.length; i++) {
            if (pm.getLaunchIntentForPackage(EXPLOIT_PKGS[i]) != null) {
                return EXPLOIT_LABELS[i];
            }
        }
        return null;
    }

    private void updateConfirmToolText() {
        setConfirmText(btnConfirmTool, pendingTool);
    }

    /** Builds one card per known root tool, 2 per row, so adding more later is just a data change. */
    private void buildToolCards() {
        toolGroup.removeAllViews();
        LinearLayout row = null;
        for (int i = 0; i < TOOL_LABELS.length; i++) {
            if (i % 2 == 0) {
                row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                if (i > 0) rowLp.topMargin = dpToPx(10);
                row.setLayoutParams(rowLp);
                toolGroup.addView(row);
            }
            final String label = TOOL_LABELS[i];
            TextView card = new TextView(this);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dpToPx(52), 1f);
            if (i % 2 == 0) lp.setMarginEnd(dpToPx(5));
            else lp.setMarginStart(dpToPx(5));
            card.setLayoutParams(lp);
            card.setGravity(android.view.Gravity.CENTER);
            card.setBackgroundResource(R.drawable.card_outline_gray);
            card.setTextColor(0xFFFFFFFF);
            card.setTextSize(14);
            card.setTypeface(null, android.graphics.Typeface.BOLD);
            card.setTag(label);
            card.setText(label);
            card.setOnClickListener(v -> onToolCardTapped(label));
            row.addView(card);
        }
    }

    private void highlightToolCard(String label) {
        for (int i = 0; i < toolGroup.getChildCount(); i++) {
            LinearLayout row = (LinearLayout) toolGroup.getChildAt(i);
            for (int j = 0; j < row.getChildCount(); j++) {
                TextView card = (TextView) row.getChildAt(j);
                boolean match = card.getTag() != null && card.getTag().equals(label);
                card.setBackgroundResource(match ? R.drawable.card_outline_orange : R.drawable.card_outline_gray);
            }
        }
    }

    private void onToolCardTapped(String label) {
        pendingTool = label;
        highlightToolCard(label);
        updateConfirmToolText();
    }

    private void onToolConfirmed() {
        if (pendingTool == null) return;
        selectedTool = pendingTool;
        txtChangeTool.setText(selectedTool + " (change)");
        txtChangeTool.setVisibility(View.VISIBLE);
        toolGroup.setVisibility(View.GONE);
        btnConfirmTool.setVisibility(View.GONE);
        checkRoot();
    }

    private int dpToPx(int dp) {
        return Math.round(dp * getResources().getDisplayMetrics().density);
    }

    private void showAboutDialog() {
        String message = "Spaghetti Unroot\n\n"
                + "Branch: " + BUILD_BRANCH + "\n"
                + "Version: " + BUILD_TAG + "\n\n"
                + "Open source cleanup tool for Tiramisu, RASPSU, and Singularity root"
                + " leftovers on Meta Quest headsets.\n\n"
                + "Modified from DeRootify v1.2.0 by RandomShitTest.\nOriginal: https://github.com/" + ORIGINAL_REPO + "\nFree software, not for sale.";
        new AlertDialog.Builder(this)
                .setTitle("About")
                .setMessage(message)
                .setPositiveButton("Open GitHub", (dialog, which) ->
                        startActivity(new Intent(Intent.ACTION_VIEW,
                                Uri.parse("https://github.com/" + MY_REPO))))
                .setNegativeButton("Close", null)
                .show();
    }

    private void copyLogToClipboard() {
        ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        cm.setPrimaryClip(ClipData.newPlainText("Spaghetti Unroot log", logBuf.toString()));
        Toast.makeText(this, "Log copied to clipboard", Toast.LENGTH_SHORT).show();
    }

    /** Gathers device/root diagnostic info and copies it to the clipboard as one block,
     *  the same information we'd otherwise ask someone to collect by hand for support. */
    private void runDiagnose() {
        Toast.makeText(this, "Running diagnostics...", Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            StringBuilder sb = new StringBuilder();
            sb.append("Spaghetti Unroot diagnostic\n");
            sb.append("Build: ").append(BUILD_BRANCH).append(" / ").append(BUILD_TAG).append("\n");
            sb.append("Headset: ").append(selectedHeadset != null ? selectedHeadset : "not selected").append("\n");
            sb.append("Tool: ").append(selectedTool != null ? selectedTool : "not selected").append("\n");
            sb.append("Device: ").append(Build.MANUFACTURER).append(" ").append(Build.MODEL)
                    .append(" (").append(Build.DEVICE).append(")\n");
            sb.append("Android: ").append(Build.VERSION.RELEASE).append(" (SDK ").append(Build.VERSION.SDK_INT).append(")\n");

            String idOutput = runAsRootCaptureOutput("id");
            sb.append("su reachable: ").append(idOutput != null ? "yes" : "no").append("\n");
            if (idOutput != null) sb.append("id: ").append(idOutput.trim()).append("\n");

            String managerFound = "none detected";
            PackageManager pm = getPackageManager();
            for (String pkg : ROOT_MANAGER_APPS) {
                try {
                    ApplicationInfo info = pm.getApplicationInfo(pkg, 0);
                    managerFound = pm.getApplicationLabel(info).toString() + " (" + pkg + ")";
                    break;
                } catch (PackageManager.NameNotFoundException e) {
                    // keep looking
                }
            }
            sb.append("Root manager: ").append(managerFound).append("\n");

            String exploitFound = "none detected";
            for (int i = 0; i < EXPLOIT_PKGS.length; i++) {
                if (pm.getLaunchIntentForPackage(EXPLOIT_PKGS[i]) != null) {
                    exploitFound = EXPLOIT_LABELS[i] + " (" + EXPLOIT_PKGS[i] + ")";
                    break;
                }
            }
            sb.append("Exploit app installed: ").append(exploitFound).append("\n");

            final String text = sb.toString();
            mainHandler.post(() -> {
                ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                cm.setPrimaryClip(ClipData.newPlainText("Spaghetti Unroot diagnostic", text));
                Toast.makeText(this, "Diagnostic info copied to clipboard", Toast.LENGTH_LONG).show();
            });
        }).start();
    }

    private Intent exploitLaunchIntent() {
        for (int i = 0; i < EXPLOIT_PKGS.length; i++) {
            if (EXPLOIT_LABELS[i].equals(selectedTool)) {
                return getPackageManager().getLaunchIntentForPackage(EXPLOIT_PKGS[i]);
            }
        }
        return null;
    }

    private void checkRoot() {
        if (running) return;
        rootStatus.setText("Checking root status...");
        rootStatus.setTextColor(0xFFFFFFFF);
        setupGroup.setVisibility(View.GONE);
        btnSecondary.setVisibility(View.GONE);
        btnTryWithoutRoot.setVisibility(View.GONE);
        new Thread(() -> {
            boolean rooted = tryRunAsRoot("id");
            String managerPkg = null;
            String managerLabel = null;
            if (!rooted) {
                PackageManager pm = getPackageManager();
                for (String pkg : ROOT_MANAGER_APPS) {
                    try {
                        ApplicationInfo info = pm.getApplicationInfo(pkg, 0);
                        managerPkg = pkg;
                        managerLabel = pm.getApplicationLabel(info).toString();
                        break;
                    } catch (PackageManager.NameNotFoundException e) {
                        // not installed, keep looking
                    }
                }
            }
            final String foundPkg = managerPkg;
            final String foundLabel = managerLabel;

            mainHandler.post(() -> {
                isRooted = rooted;
                if (isRooted) {
                    rootStatus.setText("Root is active, ready to remove");
                    rootStatus.setTextColor(0xFF66BB6A);
                    setCleanVisible(true);
                } else if (foundPkg != null) {
                    // State C: a manager is installed, but hasn't granted this app superuser
                    rootStatus.setText("Root app found, but this app has no root access.\nOpen " + foundLabel + " and grant Spaghetti Unroot superuser");
                    rootStatus.setTextColor(0xFFDE7170);
                    setupGroup.setVisibility(View.VISIBLE);
                    final String launchPkg = foundPkg;
                    Intent managerLaunch = getPackageManager().getLaunchIntentForPackage(launchPkg);
                    setSecondaryAction("Open " + foundLabel, foundLabel + " has no launcher",
                            managerLaunch, v -> {
                                Intent launch = getPackageManager().getLaunchIntentForPackage(launchPkg);
                                if (launch != null) startActivity(launch);
                            });
                    btnTryWithoutRoot.setVisibility(View.VISIBLE);
                    setCleanVisible(true);
                } else {
                    // State D: nothing rooted, no manager found at all
                    rootStatus.setText("No active root or root manager found.\nOld exploit files can only be checked while root is active.");
                    rootStatus.setTextColor(0xFFE5A542);
                    setupGroup.setVisibility(View.VISIBLE);
                    if (exploitLaunchIntent() != null) {
                        setSecondaryAction("Open " + selectedTool, "", exploitLaunchIntent(), v -> {
                            Intent launch = exploitLaunchIntent();
                            if (launch != null) startActivity(launch);
                        });
                    }
                    btnTryWithoutRoot.setVisibility(View.VISIBLE);
                    setCleanVisible(false);
                }
            });
        }).start();
    }

    /** Shows btnSecondary as a working launch button if the target is actually installed and
     *  has a launcher, otherwise shows it disabled with a clear "not installed" label instead
     *  of silently doing nothing when tapped. */
    private void setSecondaryAction(String workingText, String missingText, Intent launchIntent, View.OnClickListener onClick) {
        btnSecondary.setVisibility(View.VISIBLE);
        if (launchIntent != null) {
            btnSecondary.setText(workingText);
            btnSecondary.setEnabled(true);
            btnSecondary.setBackgroundResource(R.drawable.card_outline_gray);
            btnSecondary.setTextColor(0xFFFFFFFF);
            btnSecondary.setOnClickListener(onClick);
        } else {
            btnSecondary.setText(missingText);
            btnSecondary.setEnabled(false);
            btnSecondary.setBackgroundResource(R.drawable.card_outline_disabled);
            btnSecondary.setTextColor(0xFF565656);
        }
    }

    /** DeRoot Now is hidden entirely unless a real deroot path is available: either this app
     *  genuinely has root (states A and B) or a manager exists to attempt without it (state C). */
    private void setCleanVisible(boolean visible) {
        btnClean.setVisibility(visible ? View.VISIBLE : View.GONE);
        btnClean.setEnabled(visible);
    }

    private void onDeRootNowClicked() {
        if (running) return;
        if (!isRooted) {
            forcedNoRoot = true;
            ensurePermissionThenClean();
            return;
        }
        btnClean.setEnabled(false);
        new Thread(() -> {
            ArrayList<String> files = findLeftoverFiles();
            if (files == null) {
                mainHandler.post(() -> {
                    Toast.makeText(this, "Root access was lost. Checking again.", Toast.LENGTH_LONG).show();
                    checkRoot();
                });
                return;
            }
            ArrayList<String> found = new ArrayList<>(files);
            found.addAll(findRootApps());
            mainHandler.post(() -> {
                btnClean.setEnabled(true);
                if (isFinishing()) return;
                new AlertDialog.Builder(this)
                        .setTitle("Permanently remove these?")
                        .setMessage(found.isEmpty()
                                ? "No known root files or apps were found. Continue to check Downloads, then reboot to end temporary root."
                                : String.join("\n", found) + "\n\nKnown root files in Downloads are removed too.")
                        .setPositiveButton("Continue", (d, w) -> ensurePermissionThenClean())
                        .setNegativeButton("Cancel", null)
                        .show();
            });
        }).start();
    }

    /** Known leftover files that exist right now, or null if root was not available to look. */
    private ArrayList<String> findLeftoverFiles() {
        ArrayList<String> found = new ArrayList<>();
        String out = runAsRootCaptureOutput("for f in " + String.join(" ", TMP_LEFTOVERS)
                + "; do [ -e $f ] && echo $f; done; true");
        if (out == null) return null;
        for (String l : out.split("\n")) if (!l.trim().isEmpty()) found.add(l.trim());
        return found;
    }

    /** Known root apps installed for any user (root), or for this user (no root). */
    private ArrayList<String> findRootApps() {
        ArrayList<String> found = new ArrayList<>();
        ArrayList<Integer> users = isRooted ? listUserIds() : new ArrayList<>();
        for (String pkg : KNOWN_ROOT_PKGS) {
            boolean present = false;
            for (int uid : users) present |= packageExistsForUser(pkg, uid);
            if (!present) {
                try {
                    getPackageManager().getApplicationInfo(pkg, 0);
                    present = true;
                } catch (PackageManager.NameNotFoundException e) {
                    // not installed
                }
            }
            if (present) found.add(pkg);
        }
        return found;
    }

    private void ensurePermissionThenClean() {
        if (!isRooted && !forcedNoRoot) return;
        boolean haveWrite = checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE)
                == PackageManager.PERMISSION_GRANTED;
        boolean haveRead = checkSelfPermission(android.Manifest.permission.READ_EXTERNAL_STORAGE)
                == PackageManager.PERMISSION_GRANTED;
        if (haveWrite && haveRead) {
            runCleanup();
        } else {
            requestPermissions(new String[]{
                    android.Manifest.permission.WRITE_EXTERNAL_STORAGE,
                    android.Manifest.permission.READ_EXTERNAL_STORAGE
            }, REQ_STORAGE);
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_STORAGE) {
            runCleanup();
        }
    }

    private void setStatus(String text) {
        mainHandler.post(() -> statusLine.setText(text));
    }

    private void logLine(String s) {
        mainHandler.post(() -> {
            logBuf.append(s).append("\n");
            log.setText(logBuf.toString().trim());
        });
    }

    private void updateProgress(int pct) {
        mainHandler.post(() -> progress.setProgress(pct));
    }

    private void sleep(long ms) {
        try { Thread.sleep(ms); } catch (InterruptedException ignored) {}
    }

    private void runCleanup() {
        if (running) return;
        running = true;
        hasRunOnce = true;
        logBuf = new StringBuilder();
        mainHandler.post(() -> {
            setCleanVisible(false);
            btnRecheck.setEnabled(false);
            btnRemoveSelf.setVisibility(View.GONE);
            progressGroup.setVisibility(View.VISIBLE);
            toggleDetails.setVisibility(View.VISIBLE);
            btnCopyLog.setVisibility(View.VISIBLE);
            footer.setText("");
            log.setText("");
        });

        new Thread(() -> {
            updateProgress(5);
            setStatus("Starting...");
            if (selectedHeadset != null || selectedTool != null) {
                logLine("Target: " + (selectedHeadset != null ? selectedHeadset : "unknown headset")
                        + " + " + (selectedTool != null ? selectedTool : "unknown tool"));
            }
            if (forcedNoRoot) {
                logLine("Running without confirmed root access, at your request");
            }
            sleep(STEP_DELAY_MS);

            // Step 1: /data/local/tmp leftovers
            setStatus("Scanning exploit leftovers...");
            updateProgress(15);
            sleep(STEP_DELAY_MS);
            if (forcedNoRoot) {
                logLine("Skipped exploit-leftover cleanup, no root access");
            } else {
                // Some tools (Singularity) bind-mount files over system paths - deleting the
                // source alone doesn't undo an active mount, so unmount those first.
                tryRunAsRoot("umount -l /product/overlay; umount -l /system_ext/etc/bootanim/meta-horizonos.glb; true");
                boolean suOk = tryRunAsRoot("rm -rf " + String.join(" ", TMP_LEFTOVERS));
                sleep(400);
                if (suOk) {
                    ArrayList<String> left = findLeftoverFiles();
                    logLine(left == null ? "Files deleted, but the result could not be checked" : left.isEmpty() ? "No known exploit leftovers remain"
                            : "Could not remove: " + String.join(", ", left));
                } else {
                    logLine("Root access lost mid-run, exploit-leftover cleanup skipped");
                }
            }
            updateProgress(40);
            setStatus("Exploit leftovers handled");
            sleep(STEP_DELAY_MS);

            // Step 2: root manager apps, silently uninstalled via su
            setStatus("Scanning installed packages...");
            updateProgress(50);
            sleep(STEP_DELAY_MS);

            if (forcedNoRoot) {
                logLine("Skipped root-manager app removal, no root access");
            } else {
                ArrayList<Integer> userIds = listUserIds();
                ArrayList<String> removed = new ArrayList<>();
                for (String pkg : KNOWN_ROOT_PKGS) {
                    boolean foundAny = false;
                    for (int uid : userIds) {
                        if (packageExistsForUser(pkg, uid)) {
                            foundAny = true;
                            setStatus("Removing " + pkg + "...");
                            tryRunAsRoot("pm uninstall --user " + uid + " " + pkg);
                            sleep(350);
                        }
                    }
                    if (foundAny) removed.add(pkg);
                }
                sleep(300);
                if (!removed.isEmpty()) {
                    ArrayList<String> still = findRootApps();
                    removed.removeAll(still);
                    if (!removed.isEmpty()) logLine("Root apps removed: " + String.join(", ", removed));
                    if (!still.isEmpty()) logLine("Could not remove: " + String.join(", ", still));
                } else {
                    logLine("No root-manager apps found installed");
                }
            }
            updateProgress(75);
            setStatus("Root-manager apps handled");
            sleep(STEP_DELAY_MS);

            // Step 3: Downloads folder leftovers
            setStatus("Scanning Downloads folder...");
            updateProgress(85);
            sleep(STEP_DELAY_MS);
            boolean haveWrite = checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE)
                    == PackageManager.PERMISSION_GRANTED;
            if (!haveWrite) {
                logLine("Storage permission not granted, Downloads cleanup skipped");
            } else {
                File downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
                String[] knownNames = { "tiramisu.apk", "gilla_content_hook_embedded.js", "gilla_content_hook_embedded.txt" };
                ArrayList<String> deleted = new ArrayList<>();
                for (String name : knownNames) {
                    File f = new File(downloads, name);
                    if (f.exists() && f.delete()) deleted.add(name);
                }
                sleep(300);
                if (!deleted.isEmpty()) {
                    logLine("Downloads cleaned: " + String.join(", ", deleted));
                } else {
                    logLine("Downloads folder was already clean");
                }
            }
            updateProgress(100);
            setStatus("Done");
            sleep(300);

            final boolean ranWithoutRoot = forcedNoRoot;
            mainHandler.post(() -> {
                footer.setText("Check the details above, then reboot and reopen this app to confirm root is gone.");
                btnRecheck.setEnabled(true);
                btnRemoveSelf.setVisibility(View.VISIBLE);
                running = false;
                forcedNoRoot = false;
                showCleanupCompleteState(ranWithoutRoot);
            });
        }).start();
    }

    /** Shown right after a cleanup run finishes, instead of silently re-running the full
     *  diagnostic checkRoot() scan - which would otherwise report things we just removed
     *  on purpose (like the manager app) as if something had gone wrong. */
    private void showCleanupCompleteState(boolean ranWithoutRoot) {
        isRooted = false;
        if (ranWithoutRoot) {
            rootStatus.setText("Done, but this ran without root, so it's possible it didn't fully work.\nRunning this with root is the most reliable way to fully deroot.");
            rootStatus.setTextColor(0xFFE5A542);
        } else {
            rootStatus.setText("Cleanup finished. Reboot to end temporary root.");
            rootStatus.setTextColor(0xFF66BB6A);
        }
        setCleanVisible(false);
        setupGroup.setVisibility(View.VISIBLE);
        btnTryWithoutRoot.setVisibility(View.GONE);
        btnSecondary.setVisibility(View.GONE);
        if (ranWithoutRoot) {
            // Android shows its own uninstall confirmation for each app.
            for (String pkg : findRootApps()) requestUninstall(pkg);
        } else {
            btnSecondary.setText("Reboot headset now");
            btnSecondary.setEnabled(true);
            btnSecondary.setBackgroundResource(R.drawable.card_outline_gray);
            btnSecondary.setTextColor(0xFFFFFFFF);
            btnSecondary.setVisibility(View.VISIBLE);
            btnSecondary.setOnClickListener(v -> new Thread(() -> {
                if (!tryRunAsRoot("svc power reboot || reboot")) mainHandler.post(() -> Toast.makeText(this,
                        "Couldn't reboot. Hold the power button and choose Restart.", Toast.LENGTH_LONG).show());
            }).start());
        }
    }

    private void requestUninstall(String pkg) {
        startActivity(new Intent(Intent.ACTION_DELETE, Uri.parse("package:" + pkg)));
    }

    private ArrayList<Integer> listUserIds() {
        ArrayList<Integer> ids = new ArrayList<>();
        String out = runAsRootCaptureOutput("pm list users");
        if (out != null) {
            Matcher m = Pattern.compile("UserInfo\\{(\\d+):").matcher(out);
            while (m.find()) {
                ids.add(Integer.parseInt(m.group(1)));
            }
        }
        if (ids.isEmpty()) ids.add(0);
        return ids;
    }

    private boolean packageExistsForUser(String pkg, int userId) {
        String out = runAsRootCaptureOutput("pm list packages --user " + userId + " " + pkg);
        return out != null && java.util.Arrays.asList(out.split("\\s+")).contains("package:" + pkg);
    }

    /** Deletes any downloaded DeRootify APK from Downloads before self-uninstalling, since the
     *  installed filename varies by version/source (DeRootify.apk, DeRootify-v1.0.2.apk, etc). */
    private void deleteDownloadedApk() {
        try {
            if (checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE)
                    != PackageManager.PERMISSION_GRANTED) {
                return;
            }
            File downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
            File[] files = downloads.listFiles();
            if (files == null) return;
            for (File f : files) {
                String name = f.getName().toLowerCase();
                if (name.endsWith(".apk") && (name.contains("spaghetti-unroot") || name.contains("spaghettiunroot"))) {
                    f.delete();
                }
            }
        } catch (Exception e) {
            // Best effort - the app uninstalls itself regardless of this outcome.
        }
    }

    private boolean tryRunAsRoot(String cmd) {
        for (String suPath : SU_PATHS) {
            try {
                Process p = Runtime.getRuntime().exec(new String[]{suPath, "-c", cmd});
                int code = p.waitFor();
                if (code == 0) return true;
            } catch (Exception e) {
                // this su path didn't resolve - try the next one
            }
        }
        return false;
    }

    private String runAsRootCaptureOutput(String cmd) {
        for (String suPath : SU_PATHS) {
            try {
                Process p = Runtime.getRuntime().exec(new String[]{suPath, "-c", cmd});
                BufferedReader out = new BufferedReader(new InputStreamReader(p.getInputStream()));
                StringBuilder sb = new StringBuilder();
                String l;
                while ((l = out.readLine()) != null) sb.append(l).append("\n");
                int code = p.waitFor();
                if (code == 0) return sb.toString();
            } catch (Exception e) {
                // this su path didn't resolve - try the next one
            }
        }
        return null;
    }
}
