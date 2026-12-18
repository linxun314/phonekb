package com.phonekb;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.function.IntConsumer;

/** Shared selection and adaptive layout, with each screen's original styling. */
enum SettingsRows {
    MORE, GAMEPAD, POINTER;

    LinearLayout segment(Context ctx, String[] labels, int active, IntConsumer pick) {
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        if (this == GAMEPAD) {
            int inset = Ui.dpi(ctx, 3);
            row.setPadding(inset, inset, inset, inset);
            row.setBackground(Ui.rounded(ctx, Ui.SURFACE_2, 14));
        } else if (this == MORE) {
            row.setPadding(0, 0, 0, Ui.dpi(ctx, 2));
        }
        for (int i = 0; i < labels.length; i++) {
            final int index = i;
            TextView button = new TextView(ctx);
            button.setText(labels[i]);
            button.setGravity(Gravity.CENTER);
            button.setTextSize(this == GAMEPAD ? 13 : 12);
            LinearLayout.LayoutParams lp;
            if (this == MORE) {
                button.setSingleLine(true);
                Ui.autoSize(button, 12, 9);
                lp = new LinearLayout.LayoutParams(0, Ui.dpi(ctx, 38), 1f);
                if (i + 1 < labels.length) lp.rightMargin = Ui.dpi(ctx, 6);
            } else {
                int x = Ui.dpi(ctx, this == GAMEPAD ? 14 : 16), y = Ui.dpi(ctx, 6);
                button.setPadding(x, y, x, y);
                lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
                if (this == POINTER && i > 0) lp.leftMargin = y;
            }
            button.setOnClickListener(v -> {
                select(row, index);
                pick.accept(index);
            });
            row.addView(button, lp);
        }
        select(row, active);
        return row;
    }

    void select(LinearLayout row, int active) {
        Context ctx = row.getContext();
        for (int i = 0; i < row.getChildCount(); i++) {
            TextView button = (TextView) row.getChildAt(i);
            boolean on = i == active;
            switch (this) {
                case GAMEPAD:
                    button.setTextColor(on ? Ui.ACCENT : Ui.TEXT_DIM);
                    button.setBackground(on ? Ui.rounded(ctx, Ui.KEY_PRESSED, 12) : null);
                    break;
                case POINTER:
                    button.setTextColor(on ? Ui.ACCENT : Ui.TEXT_DIM);
                    button.setBackground(Ui.rounded(ctx, on ? Ui.KEY_PRESSED : Ui.KEY, 14));
                    button.setTypeface(null, on ? Typeface.BOLD : Typeface.NORMAL);
                    break;
                case MORE:
                    GradientDrawable shape = new GradientDrawable();
                    shape.setCornerRadius(Ui.dp(ctx, 10));
                    shape.setColor(Ui.SURFACE_2);
                    if (on) shape.setStroke(Ui.dpi(ctx, 1), Ui.ACCENT);
                    button.setBackground(shape);
                    button.setTextColor(on ? Ui.ACCENT : Ui.TEXT);
                    break;
            }
        }
    }

    void addRow(LinearLayout box, Context ctx, String label, LinearLayout seg,
                               boolean land, int topDp) {
        if (land) {
            LinearLayout row = new LinearLayout(ctx);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.addView(label(ctx, label), new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            row.addView(seg);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.topMargin = Ui.dpi(ctx, topDp);
            box.addView(row, lp);
            return;
        }
        LinearLayout.LayoutParams labelLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        labelLp.topMargin = Ui.dpi(ctx, topDp);
        box.addView(label(ctx, label), labelLp);
        LinearLayout.LayoutParams segLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        segLp.gravity = Gravity.END;
        segLp.topMargin = Ui.dpi(ctx, 6);
        box.addView(seg, segLp);
    }

    TextView label(Context ctx, String text) {
        TextView tv = new TextView(ctx);
        tv.setText(text);
        tv.setTextColor(this == GAMEPAD ? Ui.TEXT_DIM : Ui.TEXT);
        tv.setTextSize(12);
        return tv;
    }

    static void addSettingsLabel(LinearLayout box, String text) {
        TextView label = new TextView(box.getContext());
        label.setText(text);
        label.setTextSize(13);
        label.setTextColor(Ui.TEXT_DIM);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = Ui.dpi(box.getContext(), 14);
        lp.bottomMargin = Ui.dpi(box.getContext(), 6);
        box.addView(label, lp);
    }

    static void addSettingsChoice(LinearLayout box, String[] options, int selected,
                                   java.util.function.IntConsumer action) {
        box.addView(SettingsRows.MORE.segment(box.getContext(), options, selected, action),
                new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT));
    }
}
