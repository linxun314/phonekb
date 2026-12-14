package com.phonekb;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.function.IntConsumer;

/** Draw the tab and page as one shape. Only the individual tab Views handle clicks. */
final class ModePanel extends LinearLayout {
    private final Paint fill = Ui.fill(Ui.TRACKPAD);
    private final Path edge = new Path();
    private final LinearLayout rail;
    private final float density;
    private int active;

    ModePanel(Context context, String[] names, IntConsumer select) {
        super(context);
        density = getResources().getDisplayMetrics().density;
        setOrientation(HORIZONTAL);
        setWillNotDraw(false);
        rail = new LinearLayout(context);
        rail.setOrientation(VERTICAL);
        rail.setGravity(Gravity.TOP);
        addView(rail, new LayoutParams(Math.max(Math.round(60 * density), Ui.dpi(context, 70)), -1));
        for (int i = 0; i < names.length; i++) {
            final int index = i;
            TextView item = new Tab(context, i);
            item.setText(names[i]);
            item.setOnClickListener(v -> select.accept(index));
            rail.addView(item, new LayoutParams(-1, 0, 1));
        }
    }

    void select(int index, boolean fullscreen) {
        active = index;
        rail.setVisibility(fullscreen ? GONE : VISIBLE);
        for (int i = 0; i < rail.getChildCount(); i++) {
            rail.getChildAt(i).setSelected(i == index);
        }
        fill.setColor(Ui.modeColor(index));
        invalidate();
    }

    @Override protected void onMeasure(int ws, int hs) {
        int height = MeasureSpec.getSize(hs);
        int extra = Math.max(0, height - Ui.dpi(getContext(), 98) * rail.getChildCount());
        if (extra != rail.getPaddingBottom()) rail.setPadding(0, 0, 0, extra);
        super.onMeasure(ws, hs);
    }

    @Override protected void onDraw(Canvas canvas) {
        if (rail.getVisibility() == GONE) {
            canvas.drawColor(fill.getColor());
            return;
        }
        View tab = rail.getChildAt(active);
        float x = rail.getWidth(), h = getHeight(), w = getWidth();
        float top = tab.getTop(), bottom = tab.getBottom();
        float r = Math.min(28 * density, Math.min(x * .43f, tab.getHeight() * .4f));
        float a = Math.min(r, top / 2), b = Math.min(r, (h - bottom) / 2);
        edge.rewind();
        edge.moveTo(x + a, 0);
        edge.lineTo(w - r, 0);
        edge.quadTo(w, 0, w, r);
        edge.lineTo(w, h - r);
        edge.quadTo(w, h, w - r, h);
        edge.lineTo(x + b, h);
        edge.quadTo(x, h, x, h - b);
        edge.lineTo(x, bottom + b);
        edge.quadTo(x, bottom, x - b, bottom);
        edge.lineTo(r, bottom);
        edge.quadTo(0, bottom, 0, bottom - r);
        edge.lineTo(0, top + r);
        edge.quadTo(0, top, r, top);
        edge.lineTo(x - a, top);
        edge.quadTo(x, top, x, top - a);
        edge.lineTo(x, a);
        edge.quadTo(x, 0, x + a, 0);
        edge.close();
        canvas.drawPath(edge, fill);
    }

    private static final class Tab extends TextView {
        private final int icon;
        private final Paint pen = Ui.fill(Ui.TEXT);
        private final RectF box = new RectF();

        Tab(Context context, int index) {
            super(context);
            icon = Icons.KEYS + index;
            setGravity(Gravity.CENTER);
            setTextColor(Ui.TEXT);
            setTypeface(Typeface.DEFAULT_BOLD);
            setSingleLine();
            Ui.autoSize(this, 14, 10);
        }

        @Override protected void onSizeChanged(int w, int h, int oldW, int oldH) {
            super.onSizeChanged(w, h, oldW, oldH);
            int side = Math.min(Ui.dpi(getContext(), 43), h / 2);
            setPadding(0, side, 0, 0);
            float y = (h - side) / 2f - Ui.dp(getContext(), 10);
            box.set((w-side)/2f, y, (w+side)/2f, y+side);
        }

        @Override protected void onDraw(Canvas c) {
            super.onDraw(c);
            Icons.draw(c, icon, box, pen);
        }
    }
}
