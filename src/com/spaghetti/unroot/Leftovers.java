package com.spaghetti.unroot;

/**
 * Known root traces. These lists come from DeRootify by RandomShitTest:
 * https://github.com/RandomShitTest/DeRootify (see LICENSE).
 */
final class Leftovers {
    /** Package name, friendly name. Root managers go last so root keeps working while the rest is removed. */
    static final String[][] APPS = {
        {"tir.am.isu", "Tiramisu"},
        {"com.raspsu.app", "RASPSU"},
        {"com.lumi.singularity", "Singularity"},
        {"com.sukisu.nova", "SukiSU Nova"},
        {"com.sukisu.ultra", "SukiSU Ultra"},
        {"com.resukisu.resukisu", "ReSukiSU"},
        {"com.topjohnwu.magisk", "Magisk"},
        {"com.singularity.magisk", "Magisk (Singularity)"},
        {"io.github.vvb2060.magisk", "Magisk (alpha)"},
        {"eu.chainfire.supersu", "SuperSU"},
        {"com.noshufou.android.su", "com.noshufou.android.su"},
        {"com.koushikdutta.superuser", "com.koushikdutta.superuser"},
        {"com.thirdparty.superuser", "com.thirdparty.superuser"},
        {"com.kingouser.com", "com.kingouser.com"},
        {"com.kingroot.kinguser", "com.kingroot.kinguser"},
        {"com.kingo.root", "com.kingo.root"},
        {"me.weishu.kernelsu", "KernelSU"},
        {"com.rifsxd.ksunext", "KernelSU Next"},
        {"me.bmax.apatch", "APatch"},
        {"org.matrix.vector.manager", "Vector"},
        {"org.lsposed.manager", "LSPosed"},
        {"com.zachspong.temprootremovejb", "com.zachspong.temprootremovejb"},
        {"com.ramdroid.appquarantine", "com.ramdroid.appquarantine"},
        {"com.ramdroid.appquarantinepro", "com.ramdroid.appquarantinepro"},
        {"com.koushikdutta.rommanager", "com.koushikdutta.rommanager"},
        {"com.koushikdutta.rommanager.license", "com.koushikdutta.rommanager.license"},
        {"com.dimonvideo.luckypatcher", "com.dimonvideo.luckypatcher"},
        {"com.chelpus.lackypatch", "com.chelpus.lackypatch"},
        {"com.formyhm.hideroot", "com.formyhm.hideroot"},
    };

    static final String[] FILES = {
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
        "/data/adb/sound_overlay",
    };

    static final String[] DOWNLOADS = {
        "/data/media/0/Download/tiramisu.apk",
        "/data/media/0/Download/gilla_content_hook_embedded.js",
        "/data/media/0/Download/gilla_content_hook_embedded.txt",
    };

    private Leftovers() {}
}
