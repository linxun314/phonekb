package com.phonekb;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.Handler;
import android.os.Looper;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;

/** Toolbar button that sends the HID power key when held for 0.6 s (avoids accidental taps). */
public class PowerButtonView extends View {
    public interface Listener {
        void onPowerLongPress();
    }

    private static final long HOLD_MS = 600;

    private final Paint ring = Ui.fill(0xff9985ed);
    private final Paint iconPaint = Ui.fill(Ui.TEXT);
    private final Paint iconDimPaint = Ui.fill(Ui.TEXT_DIM);
    private final RectF rect = new RectF();
    private final RectF iconBox = new RectF();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private long began;

    private Listener listener;
    private boolean pressed;
    private boolean fired;

    private final Runnable fire = new Runnable() {
        @Override
        public void run() {
            if (!pressed || fired || !isShown() || !hasWindowFocus()) return;
            fired = true;
            performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
            if (listener != null) listener.onPowerLongPress();
            invalidate();
        }
    };

    public PowerButtonView(Context context) {
        super(context);
        setContentDescription("长按 0.6 秒发送电源键");
        ring.setStyle(Paint.Style.STROKE);
        ring.setStrokeCap(Paint.Cap.ROUND);
        ring.setStrokeWidth(2 * getResources().getDisplayMetrics().density);
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    public void setConnected(boolean connected) {
        if (iconPaint == null) return;
        invalidate();
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        rect.set(0, 0, w, h);
        float side = Math.min(w, h) * 0.62f;
        float cx = w / 2f;
        float cy = h / 2f;
        iconBox.set(cx - side / 2f, cy - side / 2f, cx + side / 2f, cy + side / 2f);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (pressed) {
            float progress = Math.min(1f,(android.os.SystemClock.uptimeMillis()-began)/(float)HOLD_MS);
            float inset = rect.width()*.09f;
            canvas.drawArc(inset,inset,getWidth()-inset,getHeight()-inset,-90,360*progress,false,ring);
            if (!fired && progress<1) postInvalidateOnAnimation();
        }
        Icons.draw(canvas, Icons.POWER, iconBox, fired ? iconDimPaint : iconPaint);
    }

    private void cancelHold() {
        handler.removeCallbacks(fire);
        pressed = fired = false;
        invalidate();
    }

    @Override protected void onDetachedFromWindow() {
        cancelHold();
        super.onDetachedFromWindow();
    }

    @Override public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if (!focused) cancelHold();
    }

    @Override protected void onVisibilityChanged(View view,int visibility) {
        super.onVisibilityChanged(view,visibility);
        if (visibility!=VISIBLE && pressed) cancelHold();
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN: {
                began = android.os.SystemClock.uptimeMillis();
                pressed = true;
                fired = false;
                handler.removeCallbacks(fire);
                handler.postDelayed(fire, HOLD_MS);
                invalidate();
                return true;
            }
            case MotionEvent.ACTION_MOVE: {
                if (pressed && !rect.contains(e.getX(), e.getY())) {
                    cancelHold();
                }
                return true;
            }
            case MotionEvent.ACTION_POINTER_DOWN:
            case MotionEvent.ACTION_POINTER_UP:
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL: {
                cancelHold();
                return true;
            }
            default:
                return true;
        }
    }
}
