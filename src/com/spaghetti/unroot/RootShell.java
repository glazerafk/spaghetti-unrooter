package com.spaghetti.unroot;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;

/** Runs commands through whichever su this headset has. Call from a background thread. */
final class RootShell {
    private static final String[] PLACES = {
        "su", "/system/bin/su", "/system/xbin/su", "/sbin/su", "/su/bin/su",
        "/vendor/bin/su", "/data/adb/ksu/bin/su", "/debug_ramdisk/su"
    };
    private String su;

    /** Looks for a su that really gives this app uid 0. */
    boolean connect() {
        su = null;
        for (String place : PLACES) {
            String out = exec(place, "id");
            if (out != null && out.contains("uid=0(")) {
                su = place;
                return true;
            }
        }
        return false;
    }

    /** Command output, or null if root is missing or the command failed. */
    String run(String command) {
        return su == null ? null : exec(su, command);
    }

    private static String exec(String su, String command) {
        try {
            Process p = new ProcessBuilder(su, "-c", command)
                    .redirectError(ProcessBuilder.Redirect.to(new File("/dev/null"))).start();
            p.getOutputStream().close();
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            try (InputStream in = p.getInputStream()) {
                for (int n; (n = in.read(buffer)) > 0; ) out.write(buffer, 0, n);
            }
            return p.waitFor() == 0 ? out.toString("UTF-8") : null;
        } catch (Exception e) {
            return null; // no su here
        }
    }
}
