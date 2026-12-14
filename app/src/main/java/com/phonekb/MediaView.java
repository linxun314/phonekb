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

import java.util.HashMap;
import java.util.Map;

/** Media transport, two rockers and a system row. Seek remains a keyboard arrow. */
public class MediaView extends View {

    private static final int LONG_REPEAT_MS = 100;

    private static final int KIND_CONSUMER = 0;
    private static final int KIND_BRIGHT = 1;
    private static final int KIND_SCREENSHOT = 2;
    private static final int KIND_RECENTS = 3;
    /** PC mode: a keyboard shortcut (modifiers + keycode) instead of a consumer usage. */
    private static final int KIND_SHORTCUT = 4;

    private static final class Key {
        final RectF rect = new RectF();
        final int icon;
        final String label;
        final int kind;
        /** Consumer usage id, or +1 / -1 for the brightness pair. */
        final int code;
        /** Keyboard modifiers for KIND_SHORTCUT keys. */
        final int mods;

        Key(int icon, String label, int kind, int code) {
            this(icon, label, kind, code, 0);
        }

        Key(int icon, String label, int kind, int code, int mods) {
            this.icon = icon;
            this.label = label;
            this.kind = kind;
            this.code = code;
            this.mods = mods;
        }
    }

    private final HidManager hid;
    private final Paint ink = Ui.fill(Ui.TEXT);
    private final Paint pink = Ui.fill(Ui.MEDIA);
    private final Paint active = Ui.fill(Ui.ACCENT);
    private final Paint stroke = Ui.fill(Ui.TEXT);
    private final Paint digits;
    private final RectF glyph = new RectF();
    private final android.graphics.Path wave = new android.graphics.Path();
    private final float unit;

    private static final int BAR_PLAY = 1;
    private static final int BAR_COUNT = 3;
    private static final int BAR_PREV = 0;
    private static final int BAR_NEXT = 2;
    private final RectF[] barAreas = new RectF[BAR_COUNT];
    private static final int[] BAR_USAGES = {
            HidConstants.CONSUMER_PREV_TRACK,
            HidConstants.CONSUMER_PLAY_PAUSE,
            HidConstants.CONSUMER_NEXT_TRACK};

    /** Bottom row of the media card: -10s / +10s wide keys, repeat while held. */
    private static final int PILL_COUNT = 2;
    private static final int PILL_BACK = 0;
    private static final int PILL_FORWARD = 1;
    private final RectF[] pillAreas = new RectF[PILL_COUNT];


    /** Slots 0..9 are mapped to the rockers and system row in MediaLayout. */
    private Key[] keys;
    /** PC mode: the function keys become Windows shortcuts instead of Android keys. */
    private boolean pcMode;
    private final Map<Integer, Key> pressed = new HashMap<>();


    private int pressedBar = -1;
    private int pressedPill = -1;

    private final RectF toolpadRect = new RectF();
    private boolean toolpadRow;
    private boolean pressedToolpad;
    private Runnable touchpadAction;

    /** HID brightness usages are ignored by some OEM ROMs; the host may handle them itself. */
    public interface BrightnessListener {
        void onBrightness(boolean up);
    }

    private BrightnessListener brightnessListener;

    /** 1 = arrow keys (default), 2 = rewind / fast-forward. Debug intent can switch it. */
    private static final int SEEK_ARROW = 1;
    private static final int SEEK_CONSUMER = 2;
    private static int seekImpl = SEEK_ARROW;

    /** Debug-only hook (`--ei seek 2`) so the seek key can be swapped without a rebuild. */
    public static void setSeekImpl(int impl) {
        seekImpl = impl == SEEK_CONSUMER ? SEEK_CONSUMER : SEEK_ARROW;
    }

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable repeatBar = new Runnable() {
        @Override
        public void run() {
            if (pressedBar == BAR_PREV || pressedBar == BAR_NEXT) {
                hid.tapConsumer(BAR_USAGES[pressedBar]);
                handler.postDelayed(this, LONG_REPEAT_MS);
            } else if (pressedPill == PILL_BACK || pressedPill == PILL_FORWARD) {
                tapSkip(pressedPill == PILL_FORWARD);
                handler.postDelayed(this, LONG_REPEAT_MS);
            }
        }
    };

    public MediaView(Context context, HidManager hid) {
        super(context);
        this.hid = hid;
        unit = getResources().getDisplayMetrics().density;
        digits = Ui.text(context, 19, Ui.TEXT);
        digits.setFakeBoldText(true);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeCap(Paint.Cap.ROUND);
        for (int i = 0; i < BAR_COUNT; i++) barAreas[i] = new RectF();
        for (int i = 0; i < PILL_COUNT; i++) pillAreas[i] = new RectF();

        buildKeys();
    }

    private void buildKeys() {
        if (pcMode) {
            // Windows: screenshot = Win+Shift+S, task view = Win+Tab, lock = Win+L, context menu = Shift+F10.
            keys = new Key[]{
                    new Key(Icons.VOL_UP, "音量+", KIND_CONSUMER, HidConstants.CONSUMER_VOLUME_UP),
                    new Key(Icons.VOL_DOWN, "音量−", KIND_CONSUMER, HidConstants.CONSUMER_VOLUME_DOWN),
                    new Key(Icons.MUTE, "静音", KIND_CONSUMER, HidConstants.CONSUMER_MUTE),
                    new Key(Icons.SCREENSHOT, "截屏", KIND_SHORTCUT, HidConstants.KEY_S,
                            HidConstants.MOD_LEFT_GUI | HidConstants.MOD_LEFT_SHIFT),
                    new Key(Icons.RECENTS, "任务视图", KIND_SHORTCUT, HidConstants.KEY_TAB,
                            HidConstants.MOD_LEFT_GUI),

                    new Key(Icons.POWER, "锁屏", KIND_SHORTCUT, HidConstants.KEY_L,
                            HidConstants.MOD_LEFT_GUI),
                    new Key(Icons.PREV, "上一首", KIND_CONSUMER, HidConstants.CONSUMER_PREV_TRACK),
                    new Key(Icons.PLAY_PAUSE, "播放", KIND_CONSUMER, HidConstants.CONSUMER_PLAY_PAUSE),
                    new Key(Icons.NEXT, "下一首", KIND_CONSUMER, HidConstants.CONSUMER_NEXT_TRACK),
                    new Key(Icons.MENU, "菜单", KIND_SHORTCUT, HidConstants.KEY_F10,
                            HidConstants.MOD_LEFT_SHIFT)};
        } else {
            keys = new Key[]{
                    new Key(Icons.VOL_UP, "音量+", KIND_CONSUMER, HidConstants.CONSUMER_VOLUME_UP),
                    new Key(Icons.VOL_DOWN, "音量−", KIND_CONSUMER, HidConstants.CONSUMER_VOLUME_DOWN),
                    new Key(Icons.MUTE, "静音", KIND_CONSUMER, HidConstants.CONSUMER_MUTE),
                    new Key(Icons.SCREENSHOT, "截屏", KIND_SCREENSHOT, 0),
                    new Key(Icons.RECENTS, "多任务", KIND_RECENTS, 0),

                    new Key(Icons.SUN_DOWN, "亮度−", KIND_BRIGHT, -1),
                    new Key(Icons.SUN_UP, "亮度+", KIND_BRIGHT, 1),
                    new Key(Icons.BACK, "返回", KIND_CONSUMER, HidConstants.CONSUMER_AC_BACK),
                    new Key(Icons.HOME, "主页", KIND_CONSUMER, HidConstants.CONSUMER_AC_HOME),
                    new Key(Icons.MENU, "菜单", KIND_CONSUMER, HidConstants.CONSUMER_MENU)};
        }
    }

    /** PC mode swaps the function-key card for Windows shortcuts. */
    public void setPcMode(boolean enabled) {
        if (pcMode == enabled) return;
        pcMode = enabled;
        pressed.clear();
        buildKeys();
        layoutKeyRects();
        invalidate();
    }

    /** Portrait media page: a full-width touchpad button above the media controls. */
    public void setToolpadRow(boolean show) {
        toolpadRow = show;
        layoutKeyRects();
        invalidate();
    }

    public void setTouchpadAction(Runnable action) {
        touchpadAction = action;
    }

    public void setBrightnessListener(BrightnessListener l) {
        brightnessListener = l;
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        layoutKeyRects();
    }

    private void layoutKeyRects() {
        MediaLayout.arrange(getWidth()/unit, getHeight()/unit, pcMode, toolpadRow, (slot,l,t,r,b) -> {
            RectF area;
            if (slot < 10) area = keys[slot].rect;
            else if (slot <= MediaLayout.NEXT) area = barAreas[slot - MediaLayout.PREV];
            else if (slot <= MediaLayout.FORWARD) area = pillAreas[slot - MediaLayout.BACK];
            else area = toolpadRect;
            area.set(l * unit, t * unit, r * unit, b * unit);
        });
    }

    private void symbol(Canvas c, RectF area, int icon, float max, Paint paint) {
        float s = Math.min(max * unit, Math.min(area.width(), area.height())) / 2;
        float x = area.centerX(), y = area.centerY();
        glyph.set(x-s,y-s,x+s,y+s);
        Icons.draw(c, icon, glyph, paint);
    }

    @Override protected void onDraw(Canvas c) {
        super.onDraw(c);
        RectF play = barAreas[BAR_PLAY];
        float radius = Math.min(play.width(), play.height()) * .45f;
        float y = play.centerY();
        if (toolpadRow) symbol(c, toolpadRect, Icons.PAD, 36, pressedToolpad ? active : ink);
        float waveTop = toolpadRow ? toolpadRect.bottom : 0;
        float free = play.top - waveTop;
        if (free > 38 * unit) {
            float w = toolpadRow ? getWidth() : getWidth() * .49f;
            float center = waveTop + free * .50f;
            float amplitude = Math.min(18 * unit, free * .22f);
            stroke.setStrokeWidth(unit);
            for (int i = -1; i <= 1; i++) {
                float baseline = center + amplitude * i;
                wave.rewind();
                wave.moveTo(w*.06f, baseline);
                wave.cubicTo(w*.38f,baseline - amplitude*3,w*.62f,baseline + amplitude*3,w*.94f,baseline);
                c.drawPath(wave, stroke);
            }
        }
        for (int i = 0; i < BAR_COUNT; i++) {
            Paint color = pressedBar == i ? active : ink;
            float x = barAreas[i].centerX();
            if (i == BAR_PLAY) c.drawCircle(x,y,radius,color);
            float s = Math.min(barAreas[i].width() / 2, radius * .74f);
            glyph.set(x-s, y-s, x+s, y+s);
            Icons.draw(c, i == BAR_PLAY ? Icons.PLAY : i == BAR_PREV ? Icons.PREV : Icons.NEXT,
                    glyph, i == BAR_PLAY ? pink : color);
        }
        for (int i=0; i<2; i++) drawSkip(c, pillAreas[i], i);
        rocker(c, 1, 0, Icons.SPEAKER, 2);
        if (pcMode) rocker(c, 6, 8, Icons.PLAY_PAUSE, 7);
        else rocker(c, 5, 6, Icons.SUN, -1);
        for (int i : pcMode ? PC_TOOLS : PAD_TOOLS) {
            Key key = keys[i];
            if (pressed.containsValue(key)) c.drawCircle(key.rect.centerX(), key.rect.centerY(), 20*unit, pink);
            symbol(c,key.rect,key.icon,36,pressed.containsValue(key) ? active : ink);
        }
    }

    private static final int[] PC_TOOLS = {3,4,5,9}, PAD_TOOLS = {3,4,7,8,9};

    private void rocker(Canvas c, int left, int right, int icon, int middle) {
        RectF a = keys[left].rect, b = keys[right].rect;
        float r = Math.min(38*unit, a.height()*.41f), y = a.centerY();
        boolean down = pressed.containsValue(keys[left]) || pressed.containsValue(keys[right])
                || (middle >= 0 && pressed.containsValue(keys[middle]));
        c.drawRoundRect(a.left, y-r, b.right, y+r, r,r, down ? active : ink);
        float x = (a.left + b.right) / 2;
        glyph.set(x-r,y-r,x+r,y+r);
        Icons.draw(c,icon,glyph,pink);
        if (pcMode && middle == 7) {
            symbol(c,a,Icons.PREV,42,pink);
            symbol(c,b,Icons.NEXT,42,pink);
        } else {
            float offset = (b.right - a.left) / 3;
            float tick = Math.min(12*unit,r*.42f);
            pink.setStrokeWidth(4*unit);
            pink.setStrokeCap(Paint.Cap.ROUND);
            c.drawLine(x-offset-tick,y,x-offset+tick,y,pink);
            c.drawLine(x+offset-tick,y,x+offset+tick,y,pink);
            c.drawLine(x+offset,y-tick,x+offset,y+tick,pink);
        }
    }

    private void drawSkip(Canvas c, RectF area, int i) {
        float r = Math.min(26 * unit, Math.min(area.width(),area.height()) * .34f);
        float x = area.centerX(), y = area.centerY();
        stroke.setStrokeWidth(r*.13f);
        stroke.setColor(i == pressedPill ? Ui.ACCENT : Ui.TEXT);
        c.save();
        c.translate(x,y);
        if (i == PILL_BACK) c.scale(-1,1);
        c.drawArc(-r,-r,r,r,-10,322,false,stroke);
        c.drawLine(.67f*r,-.74f*r,.62f*r,-1.13f*r,stroke);
        c.drawLine(.67f*r,-.74f*r,.31f*r,-.64f*r,stroke);
        c.restore();
        digits.setTextSize(r*.84f);
        Ui.textCenter(c,"10",x,y,digits);
        stroke.setColor(Ui.TEXT);
    }

    private void haptic() {
        if (PointerSettings.fast()) return;
        performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
    }

    private void tapBar(int index) {
        hid.tapConsumer(BAR_USAGES[index]);
    }

    private void startBarRepeat(int bar) {
        pressedBar = bar;
        handler.removeCallbacks(repeatBar);
        if (bar == BAR_PREV || bar == BAR_NEXT) handler.postDelayed(repeatBar, 320);
    }

    private void stopBarRepeat() {
        handler.removeCallbacks(repeatBar);
        pressedBar = -1;
        pressedPill = -1;
    }

    /** -10s / +10s: player seek only — the arrow keys (REWIND / FAST_FORWARD as a debug fallback). */
    private void tapSkip(boolean forward) {
        if (seekImpl == SEEK_CONSUMER) {
            hid.tapConsumer(forward ? HidConstants.CONSUMER_FAST_FORWARD : HidConstants.CONSUMER_REWIND);
        } else {
            hid.tapKey(0, forward ? HidConstants.KEY_RIGHT : HidConstants.KEY_LEFT);
        }
    }

    private void activate(Key key) {
        switch (key.kind) {
            case KIND_BRIGHT: {
                boolean up = key.code > 0;
                hid.tapConsumer(up ? HidConstants.CONSUMER_BRIGHTNESS_INCREMENT
                        : HidConstants.CONSUMER_BRIGHTNESS_DECREMENT);
                if (brightnessListener != null) brightnessListener.onBrightness(up);
                break;
            }
            case KIND_SCREENSHOT:
                hid.tapKey(0, HidConstants.KEY_SYSRQ);
                break;
            case KIND_RECENTS:
                // No HID usage maps to the recents key, so use the Android keyboard shortcut.
                hid.tapKey(HidConstants.MOD_LEFT_ALT, HidConstants.KEY_TAB);
                break;
            case KIND_SHORTCUT:
                hid.tapCombo(key.mods, key.code);
                break;
            default:
                hid.tapConsumer(key.code);
                break;
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        // Never leave a key pressed when the page goes away.
        stopBarRepeat();
        super.onDetachedFromWindow();
    }

    @Override protected void onVisibilityChanged(View changedView, int visibility) {
        super.onVisibilityChanged(changedView, visibility);
        if (visibility != VISIBLE && handler != null) {
            stopBarRepeat();
            pressed.clear();
            pressedToolpad = false;
        }
    }

    private Key find(float x, float y) {
        for (Key key : keys) {
            if (key.rect.contains(x,y)) return key;
        }
        return null;
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN: {
                float x = e.getX();
                float y = e.getY();
                if (toolpadRow && toolpadRect.contains(x, y)) {
                    pressedToolpad = true;
                    performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                    if (touchpadAction != null) touchpadAction.run();
                    invalidate();
                    return true;
                }
                for (int i = 0; i < PILL_COUNT; i++) {
                    if (!pillAreas[i].contains(x, y)) continue;
                    pressedPill = i;
                    tapSkip(i == PILL_FORWARD);
                    haptic();
                    handler.removeCallbacks(repeatBar);
                    handler.postDelayed(repeatBar, 380);
                    invalidate();
                    return true;
                }
                for (int i = 0; i < BAR_COUNT; i++) {
                    if (barAreas[i].contains(x, y)) {
                        tapBar(i);
                        haptic();
                        startBarRepeat(i);
                        invalidate();
                        return true;
                    }
                }
                Key key = find(x, y);
                if (key == null) return true;
                pressed.put(e.getPointerId(0), key);
                activate(key);
                haptic();
                invalidate();
                return true;
            }
            case MotionEvent.ACTION_POINTER_DOWN: {
                int index = e.getActionIndex();
                Key key = find(e.getX(index), e.getY(index));
                if (key != null) {
                    pressed.put(e.getPointerId(index), key);
                    activate(key);
                    haptic();
                    invalidate();
                }
                return true;
            }
            case MotionEvent.ACTION_UP: {
                pressed.remove(e.getPointerId(e.getActionIndex()));
                stopBarRepeat();
                pressedToolpad = false;
                invalidate();
                return true;
            }
            case MotionEvent.ACTION_POINTER_UP: {
                pressed.remove(e.getPointerId(e.getActionIndex()));
                invalidate();
                return true;
            }
            case MotionEvent.ACTION_CANCEL: {
                pressed.clear();
                stopBarRepeat();
                pressedToolpad = false;
                invalidate();
                return true;
            }
            default:
                return true;
        }
    }
}