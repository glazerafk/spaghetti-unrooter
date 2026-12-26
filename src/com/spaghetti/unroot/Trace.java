package com.spaghetti.unroot;

import android.graphics.drawable.Drawable;

/** Something that can be removed: a file (path is set) or an app (app is its package name). */
final class Trace {
    enum Result {
        REMOVED("Removed"), KEPT("Kept"), STILL_THERE("Still there"), NOT_CHECKED("Couldn't check");

        final String label;

        Result(String label) { this.label = label; }
    }

    final String app, path;
    /** What the row shows, and the full name for the log. */
    final String name, where, detail;
    /** Whether the package manager shows this app to us. False if only another user has it. */
    final boolean visible;
    /** The app's own icon, kept because it can't be loaded once the app is gone. */
    Drawable icon;
    boolean ticked = true;
    /** Null until a clean has finished. */
    Result result;

    private Trace(String app, String path, String name, String where, boolean visible) {
        this.app = app;
        this.path = path;
        this.name = name;
        this.where = where;
        this.visible = visible;
        detail = path != null ? path : app;
    }

    static Trace file(String path) {
        int slash = path.lastIndexOf('/');
        return new Trace(null, path, path.substring(slash + 1), path.substring(0, slash), false);
    }

    static Trace app(String id, String name, boolean visible) {
        return new Trace(id, null, name, name.equals(id) ? "App" : id, visible);
    }
}
