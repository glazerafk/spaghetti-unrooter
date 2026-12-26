package com.spaghetti.unroot;

import android.app.Activity;
import android.app.Dialog;
import android.content.res.Configuration;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.TextView;

/** A dialog with two buttons. Back or a tap outside cancels it. */
final class Popup extends Dialog {
    private final Activity owner;
    private final Button left, right;

    Popup(Activity owner, String title, String body) {
        super(owner, R.style.Popup);
        this.owner = owner;
        setContentView(R.layout.popup);
        ((TextView) findViewById(R.id.popup_title)).setText(title);
        ((TextView) findViewById(R.id.popup_body)).setText(body);
        left = findViewById(R.id.popup_left);
        right = findViewById(R.id.popup_right);
        fit();
    }

    Popup left(String label, Runnable action) {
        set(left, label, action);
        return this;
    }

    /** The right button deletes something, so it is yellow. */
    Popup rightDeletes(String label, Runnable action) {
        right.setBackgroundResource(R.drawable.button_yellow);
        set(right, label, action);
        return this;
    }

    Popup rightCloses(String label) {
        right.setBackgroundResource(R.drawable.button_pale);
        set(right, label, null);
        return this;
    }

    private void set(Button button, String label, Runnable action) {
        button.setText(label);
        button.setOnClickListener(v -> {
            dismiss();
            if (action != null) action.run();
        });
    }

    /** 460dp wide, or less if the app's window is small. */
    void fit() {
        Configuration window = owner.getResources().getConfiguration();
        float density = owner.getResources().getDisplayMetrics().density;
        int width = Math.min(460, window.screenWidthDp - 48);
        getWindow().setLayout(Math.round(width * density), ViewGroup.LayoutParams.WRAP_CONTENT);
    }
}
