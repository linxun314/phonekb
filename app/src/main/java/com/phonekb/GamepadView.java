package com.phonekb;

import android.app.Dialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

import java.util.HashMap;
import java.util.Map;

/**
 * Gamepad page, floating "handheld console" layout (PPSSPP / Dolphin style): the movement pad
 * sits in the bottom-left thumb zone, ABXY in the bottom-right, L1/R1 float at the sides and
 * SELECT/START sit in the middle below them. The middle of the page stays empty, so nothing is
 * drawn over the game picture when the tablet mirrors it.
 *
 * <p>The movement pad has two shapes: four direction buttons or a round disc that is held and
 * slid (8 directions including diagonals). Both clusters are scaled by their own continuous
 * size factor (60%-150%), adjusted from the 「移动盘」 chip in the top-left corner.
 */
public final class GamepadView extends View {
    public static final int PAD_BUTTONS = 0;
    public static final int PAD_DISC = 1;
    /** Analog thumb stick on the left zone: drag the knob, it emits X/Y axes (and optionally hat). */
    public static final int PAD_STICK = 2;

    private static final int KIND_DPAD = 0;
    private static final int KIND_FACE = 1;
    private static final int KIND_PILL = 2;
    /** v0.43.0 十字功能键：额外的四个可编程键（默认发方向 ↑↓←→）。 */
    private static final int KIND_CROSS = 3;

    private static final float SCALE_MIN = 0.60f;
    /** Key geometry as a fraction of the d-pad ring radius (shared by layout and hit-testing). */
    private static final float DPAD_KEY_RATIO = 0.74f;
    private static final float DPAD_ARM_RATIO = 0.60f;
    private static final float FACE_R_RATIO = 0.42f;
    private static final float FACE_OFF_RATIO = 0.62f;
    private static final float SCALE_MAX = 2.00f;
    private static final float SCALE_DEFAULT = 1.00f;
    private static final int SCALE_STEPS = 90;

    /** Gamepad page layout: floating keys (default) or the full-body controller skin. */
    public static final int LAYOUT_FLOAT = 0;
    public static final int LAYOUT_SKIN = 1;
    /** v0.44.0 Xbox 机身：横屏专用（竖屏自动退回「皮肤」排布）。 */
    public static final int LAYOUT_XBOX = 2;
    private static final long EDIT_PRESS_MS = 3000;

    /** Gamepad page touch-pad placement: off / one visible panel in the middle / the whole empty area. */
    public static final int TOUCH_OFF = 0;
    public static final int TOUCH_PANEL = 1;
    public static final int TOUCH_FULL = 2;

    private static final int MOUSE_LEFT = 1;
    private static final int MOUSE_RIGHT = 2;
    private static final long TAP_MAX_MS = 220;

    /** Centred hat value; see {@link HidManager#neutralHat} — configurable in 更多设置. */
    private static int HAT_NEUTRAL = 0x0F;

    /** Applies the host-compatibility choice for the centred hat value. */
    public static void setNeutralHat(int value) {
        if (value < 0 || value > 0x0F) return;
        HAT_NEUTRAL = value;
        HidManager.neutralHat = value;
    }
    /**
     * A tap shorter than this can slip between two host polls, so the host only ever sees the
     * key as already released. The button bit is held slightly longer instead of dropping the tap.
     */
    private static final long MIN_HOLD_MS = 34L;
    private long lastStickSendAt;
    private boolean stickSendScheduled;
    private static final String[] DIR_NAMES = {"上", "右上", "右", "右下", "下", "左下", "左", "左上"};

    private static final class Btn {
        final RectF rect = new RectF();
        final int bit;
        final int kind;
        final int labelColor;
        /** Face buttons change their printed letter when the layout (Xbox / PS / Switch) changes. */
        String label;
        int fill;
        boolean pressed;
        float radius;
        long downAt;
        boolean releasePending;

        Btn(int bit, int kind, String label, int fill, int labelColor) {
            this.bit = bit;
            this.kind = kind;
            this.label = label;
            this.fill = fill;
            this.labelColor = labelColor;
        }
    }

    private final HidManager hid;
    private final SharedPreferences prefs;
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint iconPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint labelPaint;
    private final Paint smallPaint;
    private final Paint chipPaint;
    private final Paint discStroke;
    private final Paint edgePaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final Btn up = new Btn(HidConstants.GP_UP, KIND_DPAD, "", Ui.KEY, Ui.TEXT);
    private final Btn down = new Btn(HidConstants.GP_DOWN, KIND_DPAD, "", Ui.KEY, Ui.TEXT);
    private final Btn left = new Btn(HidConstants.GP_LEFT, KIND_DPAD, "", Ui.KEY, Ui.TEXT);
    private final Btn right = new Btn(HidConstants.GP_RIGHT, KIND_DPAD, "", Ui.KEY, Ui.TEXT);
    private final Btn l1 = new Btn(HidConstants.GP_L1, KIND_PILL, "L1", Ui.KEY, Ui.TEXT);
    private final Btn r1 = new Btn(HidConstants.GP_R1, KIND_PILL, "R1", Ui.KEY, Ui.TEXT);
    private final Btn x = new Btn(HidConstants.GP_X, KIND_FACE, "X", 0xFF98CBFF, Ui.TEXT);
    private final Btn y = new Btn(HidConstants.GP_Y, KIND_FACE, "Y", 0xFFFFE391, Ui.TEXT);
    private final Btn a = new Btn(HidConstants.GP_A, KIND_FACE, "A", 0xFF97DCB8, Ui.TEXT);
    private final Btn b = new Btn(HidConstants.GP_B, KIND_FACE, "B", 0xFFFF9FA9, Ui.TEXT);
    private final Btn select = new Btn(HidConstants.GP_SELECT, KIND_PILL, "SELECT", Ui.KEY, Ui.TEXT);
    private final Btn start = new Btn(HidConstants.GP_START, KIND_PILL, "START", Ui.KEY, Ui.TEXT);

    private final Btn l2 = new Btn(HidConstants.GP_L2, KIND_PILL, "LT", Ui.KEY, Ui.TEXT);
    private final Btn r2 = new Btn(HidConstants.GP_R2, KIND_PILL, "RT", Ui.KEY, Ui.TEXT);

    /** v0.43.0 十字功能键（额外四个可编程键，默认 = 方向 ↑↓←→）。 */
    private final Btn cUp = new Btn(HidConstants.GP_CU, KIND_CROSS, "", Ui.KEY, Ui.TEXT);
    private final Btn cDown = new Btn(HidConstants.GP_CD, KIND_CROSS, "", Ui.KEY, Ui.TEXT);
    private final Btn cLeft = new Btn(HidConstants.GP_CL, KIND_CROSS, "", Ui.KEY, Ui.TEXT);
    private final Btn cRight = new Btn(HidConstants.GP_CR, KIND_CROSS, "", Ui.KEY, Ui.TEXT);

    private final Btn[] all = {up, down, left, right, l1, r1, l2, r2, x, y, a, b, select, start,
            cUp, cDown, cLeft, cRight};
    private final Map<Integer, Btn> pointers = new HashMap<>();
    /** Gamepad buttons sent to the host, i.e. after the per-key mapping. */
    private int mask;
    /** D-pad directions sent through the hat switch (also after the mapping). */
    private int dirMask;
    /** Mouse buttons currently held by a key that is mapped to the mouse. */
    private int mouseMask;
    /** Physical key that currently drives the keyboard report (only one HID key fits in a report). */
    private Btn keyBtn;
    /** Physical key that currently drives the consumer (media) report. */
    private Btn consumerBtn;
    private final RectF chipRect = new RectF();
    private final RectF discRect = new RectF();

    private int padType;
    private float padScale;
    private float btnScale;
    /** Percentages that actually fit this screen after clamping (shown in the settings dialog). */
    private int realPadPercent = 100;
    private int realBtnPercent = 100;
    /** Right stick axis: 0 = Rx / Ry (standard), 1 = Z / Rz (older hosts / some games). */
    private int stickAxisMode;
    private boolean hatCompat;
    private int touchMode;
    private boolean touchMoveOnly;
    private boolean haptics;
    /** 「极速模式」: no haptics, no cosmetic redraws for stick movement, lower stick report rate. */
    private boolean fastMode;
    /** Big-key mode: hides shoulders, menu keys and sticks so the two thumb clusters can fill the page. */
    private boolean bigKeys;
    /** Cached static skin layer (body, rings, stick sockets) so a frame is mostly one blit. */
    private android.graphics.Bitmap skinCache;
    private boolean skinCacheDirty = true;
    private final android.os.Vibrator vibrator;
    private final RectF touchRect = new RectF();
    private final RectF touchChipRect = new RectF();
    private boolean touchChipPressed;

    // v0.23: on-demand touch pad overlay - a floating panel on the right that the thumb can reach
    // without letting go of the phone, opened from the 「触控板」 chip in the top-right corner.
    private static final long HOLD_LONG_PRESS_MS = 260;
    private static final float TP_PANEL_W_LAND_DP = 392f;
    private static final float TP_PANEL_H_LAND_DP = 420f;
    // The scroll column and the nav stack share the right edge. The nav keys are what a thumb
    // reaches for most, so they are tall and the scroll column is only a short stub above them.
    private static final float TP_SCROLL_W_DP = 52f;
    private static final float TP_SCROLL_H_DP = 104f;
    private static final float TP_NAV_W_DP = 78f;
    private static final float TP_NAV_H_DP = 34f;
    private static final float TP_NAV_GAP_DP = 8f;
    private static final float TP_PANEL_W_PORT_DP = 232f;
    private static final float TP_PANEL_H_PORT_DP = 400f;
    private final RectF tpChipRect = new RectF();
    private boolean tpChipPressed;
    private boolean tpOpen;
    private float tpOffsetDp;
    private final RectF tpPanelRect = new RectF();
    private final RectF tpHandleRect = new RectF();
    private final RectF[] tpNavRects = {new RectF(), new RectF(), new RectF()};
    private final RectF tpScrollRect = new RectF();
    private final RectF scratch = new RectF();
    private int tpScrollPressed;
    private boolean holdPressed;
    private boolean holdDragging;
    private float holdDownX;
    private float holdStartOffsetDp;
    private int navPressed = -1;
    private final Runnable holdLongPress = () -> {
        if (!holdPressed) return;
        holdDragging = true;
        buzz(14);
        invalidate();
    };
    // Scroll keys repeat like the keyboard-page trackpad: one step on press, then every 110 ms.
    private final Runnable tpScrollRepeat = new Runnable() {
        @Override
        public void run() {
            if (!tpOpen || tpScrollPressed == 0 || hid == null) return;
            hid.mouseWheel(tpScrollPressed);
            postDelayed(this, 110);
        }
    };

    // touch-pad gesture state (mirrors TouchpadView so both feel identical)
    private static final int TP_NONE = 0;
    private static final int TP_PAD = 1;
    private int tpMode = TP_NONE;
    private int tpPointerId = -1;
    private boolean tpMoved;
    private boolean tpScrolled;
    private int tpMaxPointers;
    private float tpLastX;
    private float tpLastY;
    private float tpDownX;
    private float tpDownY;
    private float tpAccumX;
    private float tpAccumY;
    private float tpScrollAcc;
    private float tpLastScrollY;
    private long tpDownTime;
    private int discHat = HAT_NEUTRAL;
    private int discPointer = -1;
    // v0.31: the movement pad can also be a real analog stick (X/Y axes, knob follows the thumb).
    private int padStickPointer = -1;
    private int padStickHat = HAT_NEUTRAL;
    private boolean padStickHatCompat;
    private boolean landscapeLayout;
    private float padCx;
    private float padCy;
    private float padHalf;
    private float faceCx;
    private float faceCy;
    private float faceRingR;

    // ---- v0.24: full-body controller skin, analog sticks and the free layout editor
    private int layoutMode;
    /** v0.43.0：十字功能键开关（默认开）。 */
    private boolean crossOn = true;
    /** v0.44.0：当前是否走 Xbox 机身布局（仅横屏）。 */
    private boolean xboxActive;
    private final Path bodyPath = new Path();
    private android.graphics.CornerPathEffect crossCorner;
    private float crossCornerSize;
    private final Path crossPath = new Path();
    private final Path arrowPath = new Path();
    private float crossCx, crossCy, crossArm, crossThick;
    private final XboxLayout xbox = new XboxLayout();
    private final Paint satin = new Paint(Paint.ANTI_ALIAS_FLAG);
    private android.graphics.Shader finish, backdrop, grip;
    private final Btn[] arms = {cUp,cDown,cLeft,cRight};
    /** v0.43.0：手柄页全屏（沉浸式，点空白 / 点角标退出）。 */
    private boolean fullscreen;
    private final RectF exitChipRect = new RectF();
    /** 顶栏上的「全屏」入口（v0.43.0）。 */
    private final RectF fsChipRect = new RectF();
    private boolean fsChipPressed;
    private boolean exitChipPressed;
    private FullscreenListener fullscreenListener;

    /** 让 MainActivity 隐藏 / 恢复顶栏与页签行。 */
    public interface FullscreenListener {
        void onGamepadFullscreen(boolean full);
    }
    private boolean editing;
    private final RectF bodyRect = new RectF();
    private final RectF stickLRect = new RectF();
    private final RectF stickRRect = new RectF();
    /** Bigger invisible grab areas so a thumb that lands slightly off still grabs the stick. */
    private final RectF stickLZone = new RectF();
    private final RectF stickRZone = new RectF();
    private static boolean debugLog;
    private final RectF editBarLeft = new RectF();
    private final RectF editBarRight = new RectF();
    private final RectF editScratch = new RectF();
    private final RectF editBarFull = new RectF();
    private final Map<String, float[]> liveOffsets = new HashMap<>();
    private int stickLPointer = -1;
    private int stickRPointer = -1;
    private int lx;
    private int ly;
    private int rx;
    private int ry;
    private String editTarget;
    private float editLastX;
    private float editLastY;
    private boolean editMoved;
    private boolean blankPressed;
    private final Runnable editPress = () -> {
        if (!blankPressed || editing) return;
        blankPressed = false;
        setEditing(true);
        buzz(16);
    };

    public GamepadView(Context c, HidManager hid) {
        super(c);
        this.hid = hid;
        this.prefs = c.getSharedPreferences("phonekb", Context.MODE_PRIVATE);
        padType = prefs.getInt("gp_pad_type", PAD_BUTTONS);
        padScale = clampScale(prefs.getFloat("gp_pad_scale", SCALE_DEFAULT));
        btnScale = clampScale(prefs.getFloat("gp_btn_scale", SCALE_DEFAULT));
        hatCompat = prefs.getBoolean("gp_hat_compat", false);
        padStickHatCompat = prefs.getBoolean("gp_stick_hat", false);
        if (hid != null) hid.setHatCompat(hatCompat);
        touchMode = clampTouchMode(prefs.getInt("gp_touch_mode", TOUCH_PANEL));
        touchMoveOnly = prefs.getBoolean("gp_touch_move_only", false);
        tpOffsetDp = prefs.getFloat("gp_tp_offset", 0f);
        haptics = prefs.getBoolean("gp_haptics", true);
        fastMode = prefs.getBoolean("gp_fast", false);
        bigKeys = prefs.getBoolean("gp_big", false);
        crossOn = prefs.getBoolean("gp_cross", true);
        stickAxisMode = prefs.getInt("gp_rstick_axis", 0) == 1 ? 1 : 0;
        if (hid != null) hid.setStickAxisRz(stickAxisMode == 1);
        layoutMode = clampLayout(prefs.getInt("gp_layout", bigKeys ? LAYOUT_FLOAT : LAYOUT_XBOX));
        vibrator = (android.os.Vibrator) c.getSystemService(Context.VIBRATOR_SERVICE);
        labelPaint = Ui.text(c, 20, Ui.TEXT);
        smallPaint = Ui.text(c, 12, Ui.TEXT);
        chipPaint = Ui.text(c, 11, Ui.TEXT);
        iconPaint.setStyle(Paint.Style.STROKE);
        iconPaint.setStrokeCap(Paint.Cap.ROUND);
        iconPaint.setStrokeJoin(Paint.Join.ROUND);
        discStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        discStroke.setStyle(Paint.Style.STROKE);
        discStroke.setColor(blend(Ui.KEY, Ui.TEXT, 0.10f));
        discStroke.setStrokeWidth(dp(1.2f));
        edgePaint.setStyle(Paint.Style.STROKE);
        edgePaint.setStrokeWidth(dp(1.2f));
        GamepadMap.init(c);
        applyFaceLabels();
    }

    private float dp(float v) {
        return Ui.dp(getContext(), v);
    }

    private int dpi(float v) {
        return Math.round(Ui.dp(getContext(), v));
    }

    private static float clampScale(float scale) {
        return Math.max(SCALE_MIN, Math.min(SCALE_MAX, scale));
    }

    public boolean isHaptics() {
        return haptics;
    }

    public void setHaptics(boolean enabled) {
        haptics = enabled;
        prefs.edit().putBoolean("gp_haptics", enabled).apply();
    }

    /** Debug helper: three 60ms pulses so adb can verify the vibration actually fires. */
    public void selfTestHaptics() {
        for (int i = 0; i < 3; i++) {
            postDelayed(() -> buzz(60), i * 300L);
        }
    }

    /** Haptics run on their own thread: the Vibrator call is IPC and used to block the UI thread. */
    private final java.util.concurrent.ExecutorService buzzExecutor =
            java.util.concurrent.Executors.newSingleThreadExecutor(r -> {
                Thread t = new Thread(r, "phonekb-buzz");
                t.setDaemon(true);
                return t;
            });

    /**
     * Short vibration; does not depend on the system "touch vibration" switch like
     * performHapticFeedback. Posted to a worker thread so the touch handler never waits for it.
     */
    private void buzz(int ms) {
        if (fastMode || !haptics || vibrator == null) return;
        final android.os.Vibrator v = vibrator;
        buzzExecutor.execute(() -> {
            try {
                if (!v.hasVibrator()) return;
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                    v.vibrate(android.os.VibrationEffect.createOneShot(
                            ms, android.os.VibrationEffect.DEFAULT_AMPLITUDE));
                } else {
                    v.vibrate(ms);
                }
            } catch (Exception ignored) {
            }
        });
    }

    private static int clampTouchMode(int mode) {
        return mode == TOUCH_FULL ? TOUCH_FULL : (mode == TOUCH_OFF ? TOUCH_OFF : TOUCH_PANEL);
    }

    private static String touchModeLabel(int mode) {
        if (mode == TOUCH_OFF) return "关";
        return mode == TOUCH_FULL ? "全屏" : "中间";
    }

    // ------------------------------------------------------------- public API

    public int getPadType() {
        return padType;
    }

    /**
     * Compatibility switch for hosts that still decode the d-pad with the descriptor cached from an
     * older pairing (every direction lands one position counter-clockwise). Enabling it makes the
     * d-pad send pre-compensated hat values so the host lands on the intended direction; the only
     * casualty is the up-left diagonal, which such hosts cannot represent.
     */
    public boolean isHatCompat() {
        return hatCompat;
    }

    public void setHatCompat(boolean enabled) {
        hatCompat = enabled;
        prefs.edit().putBoolean("gp_hat_compat", enabled).apply();
        if (hid != null) hid.setHatCompat(enabled);
        resetInput();
        invalidate();
    }

    public void setPadType(int type) {
        int next = type == PAD_DISC ? PAD_DISC : (type == PAD_STICK ? PAD_STICK : PAD_BUTTONS);
        if (next == padType) return;
        resetInput();
        padType = next;
        padStickPointer = -1;
        padStickHat = HAT_NEUTRAL;
        prefs.edit().putInt("gp_pad_type", padType).apply();
        invalidate();
    }

    /** 「摇杆同时发方向键」: the analog pad also emits a hat so d-pad-only hosts react. */
    public boolean isPadStickHatCompat() {
        return padStickHatCompat;
    }

    public void setPadStickHatCompat(boolean enabled) {
        padStickHatCompat = enabled;
        prefs.edit().putBoolean("gp_stick_hat", enabled).apply();
        if (!enabled && padStickHat != HAT_NEUTRAL) {
            padStickHat = HAT_NEUTRAL;
            send();
        }
        invalidate();
    }

    private static int clampLayout(int mode) {
        return mode == LAYOUT_SKIN ? LAYOUT_SKIN : (mode == LAYOUT_XBOX ? LAYOUT_XBOX : LAYOUT_FLOAT);
    }

    /** 竖屏下「Xbox」没有意义，自动按「皮肤」渲染。 */
    private boolean skinLike() {
        return layoutMode == LAYOUT_SKIN || (layoutMode == LAYOUT_XBOX && !landscapeLayout);
    }

    public int getLayoutMode() {
        return layoutMode;
    }

    /** Switches between the floating keys and the full-body controller skin (remembered). */
    public void setLayoutMode(int mode) {
        int next = clampLayout(mode);
        if (next == layoutMode) return;
        resetInput();
        layoutMode = next;
        prefs.edit().putInt("gp_layout", layoutMode).apply();
        setTouchpadOpen(false);
        if (editing) setEditing(false);
        skinCacheDirty = true;
        layout();
        invalidate();
    }

    public int getTouchMode() {
        return touchMode;
    }

    public void setTouchMode(int mode) {
        int next = clampTouchMode(mode);
        if (next == touchMode) return;
        touchMode = next;
        prefs.edit().putInt("gp_touch_mode", touchMode).apply();
        resetTouchPad();
        invalidate();
    }

    /** Cycles 关 → 中间 → 全屏 → 关 with the small 「触控」 chip in the top bar. */
    public void cycleTouchMode() {
        int next = touchMode == TOUCH_OFF ? TOUCH_PANEL : (touchMode == TOUCH_PANEL ? TOUCH_FULL : TOUCH_OFF);
        setTouchMode(next);
    }

    public boolean isTouchMoveOnly() {
        return touchMoveOnly;
    }

    public void setTouchMoveOnly(boolean enabled) {
        touchMoveOnly = enabled;
        prefs.edit().putBoolean("gp_touch_move_only", enabled).apply();
        resetTouchPad();
        invalidate();
    }

    /** Size factor of the movement pad itself (0.6 - 1.5), independent of the page layout. */
    public float getPadScale() {
        return padScale;
    }

    public void setPadScale(float scale) {
        float next = clampScale(scale);
        if (Math.abs(next - padScale) < 0.0005f) return;
        padScale = next;
        prefs.edit().putFloat("gp_pad_scale", padScale).apply();
        skinCacheDirty = true;
        invalidate();
    }

    /** Percentage of the movement pad that actually fits the current screen. */
    public int getRealPadPercent() {
        return realPadPercent;
    }

    /** Percentage of the action keys that actually fits the current screen. */
    public int getRealBtnPercent() {
        return realBtnPercent;
    }

    /** 0 = right stick on Rx/Ry (standard), 1 = on Z/Rz (older hosts, some games). */
    public int getStickAxisMode() {
        return stickAxisMode;
    }

    /** Switching this swaps the HID report descriptor, so the host has to pair again. */
    public void setStickAxisMode(int mode) {
        int next = mode == 1 ? 1 : 0;
        if (next == stickAxisMode) return;
        stickAxisMode = next;
        prefs.edit().putInt("gp_rstick_axis", next).apply();
        if (hid != null) hid.setStickAxisRz(next == 1);
        invalidate();
    }

    /** Size factor of the action keys: ABXY, L1/R1, LB/LT, SELECT/START (0.6 - 2.0). */
    public float getBtnScale() {
        return btnScale;
    }

    public void setBtnScale(float scale) {
        float next = clampScale(scale);
        if (Math.abs(next - btnScale) < 0.0005f) return;
        btnScale = next;
        prefs.edit().putFloat("gp_btn_scale", btnScale).apply();
        skinCacheDirty = true;
        invalidate();
    }

    private void resetTouchPad() {
        tpMode = TP_NONE;
        tpMoved = false;
        tpScrolled = false;
        tpMaxPointers = 0;
        tpAccumX = 0f;
        tpAccumY = 0f;
        tpScrollAcc = 0f;
    }

    /**
     * Drop every held button / stick / hat and tell the host. Called when the page is hidden, the
     * activity pauses or the device disconnects — otherwise the host keeps the last "pressed" state
     * forever (Windows shows the button lit until something else is sent).
     */
    public void releaseAll() {
        resetInput();
        invalidate();
    }

    @Override
    protected void onVisibilityChanged(View changedView, int visibility) {
        super.onVisibilityChanged(changedView, visibility);
        if (visibility != VISIBLE) releaseAll();
    }

    @Override
    protected void onDetachedFromWindow() {
        releaseAll();
        super.onDetachedFromWindow();
    }

    private void resetInput() {
        resetTouchPad();
        pointers.clear();
        mask = 0;
        dirMask = 0;
        if (mouseMask != 0) {
            mouseMask = 0;
            if (hid != null) hid.mouseButtons(0);
        }
        if (keyBtn != null) {
            keyBtn = null;
            if (hid != null) hid.keyboardRelease();
        }
        if (consumerBtn != null) {
            consumerBtn = null;
            if (hid != null) hid.consumerUp();
        }
        for (Btn btn : all) btn.pressed = false;
        if (discPointer != -1) {
            discPointer = -1;
            setDiscHat(HAT_NEUTRAL);
        }
        stickLPointer = -1;
        stickRPointer = -1;
        padStickPointer = -1;
        padStickHat = HAT_NEUTRAL;
        lx = 0;
        ly = 0;
        rx = 0;
        ry = 0;
        if (hid != null) hid.sendGamepadFull(0, HAT_NEUTRAL, 0, 0, 0, 0);
    }

    // ---------------------------------------------------------------- layout

    private void layout() {
        float w = getWidth();
        float h = getHeight();
        if (w <= 0f || h <= 0f) return;
        landscapeLayout = w > h * 1.2f;

        // All geometry is computed in dp space first, then converted back to pixels, because dp()
        // already includes the UI layout scale (1.15 on wide screens) - mixing raw pixels and dp
        // made the keys smaller than designed and pushed the landscape row off the bottom.
        final float unit = dp(1f);
        final float wDp = w / unit;
        final float hDp = h / unit;
        final float e = 16f;   // page edge margin (dp)
        final float be = 14f;  // bottom edge margin (dp)

        chipRect.set(dp(14), dp(10), dp(14) + dp(78), dp(10) + dp(27));

        float padBaseDp = landscapeLayout ? Math.min(wDp * 0.0665f, 58f)
                : Math.min(wDp * 0.1375f, 64f);
        padBaseDp = Math.max(36f, padBaseDp);
        float rBaseDp = landscapeLayout ? Math.min(wDp * 0.0335f, 31f)
                : Math.min(wDp * 0.069f, 30f);
        rBaseDp = Math.max(15f, rBaseDp);
        // Upper bounds for the 200% slider: clamp to what the page can actually hold, otherwise the
        // two thumb clusters would grow straight into each other.
        float maxPadDp = landscapeLayout ? Math.min(wDp * 0.105f, 72f) : Math.min(wDp * 0.18f, 86f);
        float maxFaceDp = landscapeLayout ? Math.min(wDp * 0.052f, 40f) : Math.min(wDp * 0.092f, 44f);
        padBaseDp = Math.min(padBaseDp, maxPadDp);
        rBaseDp = Math.min(rBaseDp, maxFaceDp);

        // Both thumb clusters grow from the bottom corners, so a large size would push them into
        // each other. Scale both down proportionally in that case instead of overlapping keys.
        float ps = padScale;
        float bs = btnScale;
        // Full page width (minus the page margins) is available now: the 200% slider needs the room.
        float limitDp = wDp - e * 2f;
        float spanDp = padBaseDp * 1.43f * ps + rBaseDp * 2.48f * bs;
        if (spanDp > limitDp && spanDp > 0f) {
            float f = limitDp / spanDp;
            ps *= f;
            bs *= f;
        }

        // --- movement pad (bottom-left thumb zone)
        // Xbox-style: the two thumb clusters are pulled inwards (not glued to the corners) and sit
        // on the same baseline, which leaves a usable touch panel between them.
        float clusterInset = dp(landscapeLayout ? 40f : 0f);
        float s = padBaseDp * ps * unit;
        float arm = s * 0.93f;
        padHalf = arm + s / 2f;
        padCx = dp(e) + padHalf + clusterInset;
        padCy = h - dp(landscapeLayout ? 34f : 52f) - padHalf;

        float discR = padHalf * 0.98f;
        discRect.set(padCx - discR, padCy - discR, padCx + discR, padCy + discR);

        if (padType == PAD_BUTTONS) {
            up.rect.set(padCx - s / 2, padCy - arm - s / 2, padCx + s / 2, padCy - arm + s / 2);
            down.rect.set(padCx - s / 2, padCy + arm - s / 2, padCx + s / 2, padCy + arm + s / 2);
            left.rect.set(padCx - arm - s / 2, padCy - s / 2, padCx - arm + s / 2, padCy + s / 2);
            right.rect.set(padCx + arm - s / 2, padCy - s / 2, padCx + arm + s / 2, padCy + s / 2);
        }

        // --- ABXY diamond (bottom-right thumb zone)
        float r = rBaseDp * bs * unit;
        float off = r * 1.48f;
        float faceHalf = off + r;
        faceCx = w - dp(e) - faceHalf - clusterInset;
        faceCy = padCy;
        faceRingR = faceHalf;
        y.rect.set(faceCx - r, faceCy - off - r, faceCx + r, faceCy - off + r);
        x.rect.set(faceCx - off - r, faceCy - r, faceCx - off + r, faceCy + r);
        b.rect.set(faceCx + off - r, faceCy - r, faceCx + off + r, faceCy + r);
        a.rect.set(faceCx - r, faceCy + off - r, faceCx + r, faceCy + off + r);
        x.radius = r;
        y.radius = r;
        a.radius = r;
        b.radius = r;

        // v0.43.0: the cross keys are placed at the end of layout(), once every other key is known.

        // --- shoulder keys: mid sides in portrait (thumb reach), top row in landscape.
        // L1/LT sit as a pair on the left, RT/R1 as a pair on the right, so the floating layout
        // offers the same four shoulders as the skin layout (it used to have L1/R1 only).
        float sh = Math.min(dp(38) * bs, h * 0.11f);
        float gapS = dp(6);
        float sw;
        if (landscapeLayout) {
            sw = Math.min(dp(96) * bs, wDp * 0.22f * unit);
        } else {
            // Four pills have to share one row: 2*e margins + 3 gaps, split in four.
            float fit = (wDp - e * 2f - 18f) / 4f * unit;
            sw = Math.min(dp(84) * bs, Math.max(dp(48), fit));
        }
        float shoulderTop;
        if (landscapeLayout) {
            shoulderTop = dp(e);
        } else {
            float clusterTop = Math.min(padCy - padHalf, faceCy - faceHalf);
            // Leave room for the disc hint ("按住滑动换方向") between the shoulder row and the pad.
            shoulderTop = Math.max(dp(48), clusterTop - dp(38) - sh);
        }
        l1.rect.set(dp(e), shoulderTop, dp(e) + sw, shoulderTop + sh);
        l2.rect.set(l1.rect.right + gapS, shoulderTop, l1.rect.right + gapS + sw, shoulderTop + sh);
        r1.rect.set(w - dp(e) - sw, shoulderTop, w - dp(e), shoulderTop + sh);
        r2.rect.set(r1.rect.left - gapS - sw, shoulderTop, r1.rect.left - gapS, shoulderTop + sh);

        // In landscape the shoulder row sits at the very top, so the settings chip moves to the
        // bottom centre (free space between the two thumb clusters) instead of hiding behind L1.
        if (landscapeLayout) {
            float chipLeft = (w - dp(78)) / 2f;
            float chipTop = h - dp(be) - dp(27);
            chipRect.set(chipLeft, chipTop, chipLeft + dp(78), chipTop + dp(27));
        }

        // The 「触控」 quick toggle sits right next to the settings chip in both orientations.
        touchChipRect.set(chipRect.right + dp(8), chipRect.top,
                chipRect.right + dp(8) + dp(84), chipRect.bottom);

        // v0.23: the 「触控板」 chip sits in the top-right corner - one thumb slide from R1, so the
        // right hand can open the floating touch pad without moving the grip.
        float tpW = dp(82);
        float tpChipTop = landscapeLayout ? (shoulderTop + sh + dp(10)) : dp(10);
        tpChipRect.set(w - dp(e) - tpW, tpChipTop, w - dp(e), tpChipTop + dp(27));
        // v0.43.0「全屏」入口紧挨着「触控板」左侧
        float fsW = dp(64);
        fsChipRect.set(tpChipRect.left - dp(8) - fsW, tpChipTop, tpChipRect.left - dp(8), tpChipTop + dp(27));

        // --- select / start stay in the top band (portrait: right of the settings chip;
        //     landscape: between the shoulder keys) so they can never collide with the clusters.
        float mh = dp(27) * bs;
        float mw = dp(68) * bs;
        float leftBound;
        float rightBound;
        float menuTop;
        if (landscapeLayout) {
            leftBound = dp(e) + sw + dp(12);
            rightBound = w - dp(e) - sw - dp(12);
            menuTop = (shoulderTop + sh / 2f) - mh / 2f;
        } else {
            leftBound = touchChipRect.right + dp(10);
            rightBound = tpChipRect.left - dp(10);
            menuTop = dp(10);
        }
        float space = Math.max(dp(60), rightBound - leftBound);
        mw = Math.min(mw, (space - dp(8)) / 2f);
        float menuCx = (leftBound + rightBound) / 2f;
        select.rect.set(menuCx - dp(4) - mw, menuTop, menuCx - dp(4), menuTop + mh);
        start.rect.set(menuCx + dp(4), menuTop, menuCx + dp(4) + mw, menuTop + mh);

        xboxActive = layoutMode == LAYOUT_XBOX && landscapeLayout;
        if (xboxActive) {
            layoutXbox(w, h, getResources().getDisplayMetrics().density);
        } else if (skinLike()) {
            layoutSkin(w, h, unit);
        }
        if (!xboxActive) applyStoredOffsets();

        // --- touch pad: one visible panel in the middle of the page, or the whole empty area
        float tpLeft;
        float tpTop;
        float tpRight;
        float tpBottom;
        if (landscapeLayout) {
            float gapLeft = padCx + padHalf + dp(28);
            float gapRight = faceCx - faceHalf - dp(28);
            float maxW = Math.max(dp(120), gapRight - gapLeft);
            float pw = Math.min(Math.min(w * 0.40f, dp(352)), maxW);
            float ph = Math.min(dp(190), hDp * 0.58f * unit);
            float cx = (gapLeft + gapRight) / 2f;
            float cy = dp(56) + sh + ph / 2f;
            tpLeft = cx - pw / 2f;
            tpRight = cx + pw / 2f;
            tpTop = cy - ph / 2f;
            tpBottom = cy + ph / 2f;
        } else {
            tpLeft = dp(e);
            tpRight = w - dp(e);
            float availTop = select.rect.bottom + dp(14);
            float availBottom = shoulderTop - dp(14);
            float ph = Math.min(dp(320), availBottom - availTop);
            ph = Math.max(dp(140), ph);
            tpTop = availTop + Math.max(0f, (availBottom - availTop - ph) / 2f);
            tpBottom = tpTop + ph;
        }
        if (tpRight - tpLeft < dp(80) || tpBottom - tpTop < dp(60)) {
            touchRect.setEmpty();
        } else {
            touchRect.set(tpLeft, tpTop, tpRight, tpBottom);
        }

        if (skinLike()) {
            // The skin draws its own body; a middle touch panel would sit on top of the artwork.
            touchRect.setEmpty();
        }

        // --- floating touch pad overlay: right side by default, horizontally adjustable
        if (!xboxActive) placeCross(w, h);
        else touchRect.set(crossOn ? cRight.rect.right + 1 : w * .30f,
                start.rect.bottom + dp(4), stickRRect.left - 1, h - dp(10));
        if (!tpOpen) {
            tpPanelRect.setEmpty();
            tpHandleRect.setEmpty();
            tpScrollRect.setEmpty();
            for (int i = 0; i < 3; i++) tpNavRects[i].setEmpty();
            return;
        }
        float pw = landscapeLayout ? Math.min(dp(TP_PANEL_W_LAND_DP), w * 0.46f)
                : Math.min(dp(TP_PANEL_W_PORT_DP), w * 0.60f);
        float ph = landscapeLayout ? Math.min(dp(TP_PANEL_H_LAND_DP), h - dp(10))
                : Math.min(dp(TP_PANEL_H_PORT_DP), h * 0.55f);
        // Landscape keeps ~130 dp free on the right so the ABXY cluster stays visible next to it;
        // portrait keeps the pad narrow enough that the left thumb still owns the d-pad.
        float panelRight = w - dp(landscapeLayout ? 130f : 40f) - dp(tpOffsetDp);
        panelRight = Math.min(panelRight, w - dp(8));
        panelRight = Math.max(panelRight, dp(8) + pw);
        float panelLeft = panelRight - pw;
        // Landscape: the pad sits right under the shoulder row (L1/SELECT/START/R1) and runs almost to
        // the bottom edge, which is what makes it feel like a real controller panel. Only when the user
        // drags it so far right that it would swallow its own toggle chip do we start below the chip.
        // Landscape: the pad is a full-height column on the right (level with the shoulder row and
        // running down to the bottom edge), which is what makes it read as a controller panel. The
        // ABXY cluster stays visible to its right, the d-pad to its left.
        float panelTop = landscapeLayout ? dp(0) : (h - dp(66) - ph);
        panelTop = Math.max(dp(0), Math.min(panelTop, h - dp(6) - ph));
        if (xboxActive) {
            panelTop = chipRect.bottom + dp(4);
            ph = Math.min(ph, h - panelTop - dp(6));
        }
        tpPanelRect.set(panelLeft, panelTop, panelRight, panelTop + ph);
        android.util.Log.i("PhoneKB-TP", "overlay dp: left=" + Math.round(panelLeft / unit)
                + " right=" + Math.round(panelRight / unit)
                + " top=" + Math.round(panelTop / unit)
                + " bottom=" + Math.round((panelTop + ph) / unit)
                + " wDp=" + Math.round(wDp) + " hDp=" + Math.round(hDp));

        tpHandleRect.set(panelLeft + dp(10), panelTop + dp(10),
                panelLeft + dp(32), panelTop + dp(32));
        float colW = dp(TP_SCROLL_W_DP);
        float colTop = panelTop + dp(44);
        tpScrollRect.set(panelRight - dp(10) - colW, colTop,
                panelRight - dp(10), colTop + dp(TP_SCROLL_H_DP));
        float navH = dp(TP_NAV_H_DP);
        float navGap = dp(TP_NAV_GAP_DP);
        float navBlockH = navH * 3 + navGap * 2;
        float navRight = panelRight - dp(10);
        float navBottom = panelTop + ph - dp(10);
        for (int i = 0; i < 3; i++) {
            float top0 = navBottom - navBlockH + i * (navH + navGap);
            tpNavRects[i].set(navRight - dp(TP_NAV_W_DP), top0, navRight, top0 + navH);
        }
    }

    /**
     * v0.43.0: the four extra cross keys. This runs last so it can dodge every other key: it walks a
     * list of candidate spots (band between the clusters, above / below the movement pad, centre) and
     * takes the first one that does not collide with anything. Shrinks twice before giving up.
     */
    private void placeCross(float w, float h) {
        cUp.rect.setEmpty();
        cDown.rect.setEmpty();
        cLeft.rect.setEmpty();
        cRight.rect.setEmpty();
        if (!crossOn) return;
        RectF probe = new RectF();
        for (int attempt = 0; attempt < 3; attempt++) {
            float cs = Math.max(dp(20), padHalf * (attempt == 0 ? 0.42f : attempt == 1 ? 0.34f : 0.28f));
            float carm = cs * 0.96f;
            float half = carm + cs / 2f;
            float midX = (padCx + faceCx) / 2f;
            float[][] cands = {
                    {padCx + padHalf + dp(12) + half, padCy},
                    {faceCx - faceRingR - dp(12) - half, padCy},
                    {midX, padCy},
                    {midX, padCy - padHalf - dp(12) - half},
                    {midX, padCy + padHalf + dp(12) + half},
                    {padCx, padCy + padHalf + dp(12) + half},
                    {padCx, padCy - padHalf - dp(12) - half},
                    {w / 2f, (modelTop() + padCy) / 2f},
            };
            for (float[] c : cands) {
                probe.set(c[0] - half, c[1] - half, c[0] + half, c[1] + half);
                if (crossSpotFree(probe)) {
                    setCrossRects(c[0], c[1], cs, carm);
                    return;
                }
            }
        }
        // Nothing free (tiny screens): fall back to the middle of the page anyway.
        setCrossRects((padCx + faceCx) / 2f, padCy, Math.max(dp(20), padHalf * 0.28f),
                Math.max(dp(20), padHalf * 0.28f) * 0.96f);
    }

    private void setCrossRects(float ccx, float ccy, float cs, float carm) {
        cUp.rect.set(ccx - cs / 2f, ccy - carm - cs / 2f, ccx + cs / 2f, ccy - carm + cs / 2f);
        cDown.rect.set(ccx - cs / 2f, ccy + carm - cs / 2f, ccx + cs / 2f, ccy + carm + cs / 2f);
        cLeft.rect.set(ccx - carm - cs / 2f, ccy - cs / 2f, ccx - carm + cs / 2f, ccy + cs / 2f);
        cRight.rect.set(ccx + carm - cs / 2f, ccy - cs / 2f, ccx + carm + cs / 2f, ccy + cs / 2f);
    }

    private float modelTop() {
        return bodyRect.isEmpty() ? dp(48) : bodyRect.top;
    }

    /** True when the square does not touch any existing key, stick, ring or chip. */
    private boolean crossSpotFree(RectF box) {
        if (!bodyRect.isEmpty() && (box.left < bodyRect.left + dp(4) || box.right > bodyRect.right - dp(4)
                || box.top < bodyRect.top + dp(4) || box.bottom > bodyRect.bottom - dp(4))) {
            return false;
        }
        RectF[] rects = {up.rect, down.rect, left.rect, right.rect, l1.rect, l2.rect, r1.rect, r2.rect,
                select.rect, start.rect, stickLRect, stickRRect, chipRect, touchChipRect, tpChipRect,
                fsChipRect, touchRect, tpPanelRect, exitChipRect};
        for (RectF r : rects) {
            if (!r.isEmpty() && RectF.intersects(r, box)) return false;
        }
        if (!discRect.isEmpty() && circleHits(box, discRect.centerX(), discRect.centerY(),
                Math.max(discRect.width(), discRect.height()) / 2f)) {
            return false;
        }
        return !circleHits(box, faceCx, faceCy, faceRingR);
    }

    private boolean circleHits(RectF box, float cx, float cy, float r) {
        float nx = Math.max(box.left, Math.min(cx, box.right));
        float ny = Math.max(box.top, Math.min(cy, box.bottom));
        float dx = cx - nx;
        float dy = cy - ny;
        return dx * dx + dy * dy < r * r;
    }

    // ------------------------------------------------------- controller skin

    /**
     * Full-body controller skin: one rounded body with the d-pad ring on the left, the ABXY ring on
     * the right, LB/LT / RB/RT stacked on the shoulders, the two sticks and the menu keys in the
     * middle. Geometry is expressed as fractions of the body so portrait and landscape both work.
     */
    private void layoutSkin(float w, float h, float unit) {
        bodyRect.set(dp(16), dp(46), w - dp(16), h - dp(12));
        float bw = bodyRect.width();
        float bh = bodyRect.height();
        if (bw <= 0f || bh <= 0f) return;
        boolean land = landscapeLayout;

        chipRect.set(dp(14), dp(10), dp(14) + dp(78), dp(10) + dp(27));
        touchChipRect.set(chipRect.right + dp(8), chipRect.top,
                chipRect.right + dp(8) + dp(84), chipRect.bottom);
        tpChipRect.set(w - dp(16) - dp(82), dp(10), w - dp(16), dp(10) + dp(27));

        // Ergonomics-first layout (see docs/设计原则.md):
        //  - landscape (the way this page is used): shoulders on the top edge where the index
        //    fingers rest, d-pad and ABXY in one horizontal band, each stick on the inner side of
        //    its own cluster, menu keys top-centre. Nothing stacks vertically any more, so a 200%
        //    cluster really is twice the size of a 100% one instead of being capped by the height.
        //  - portrait: clusters side by side on top, each stick straight below its cluster,
        //    shoulders in the mid band, menu keys bottom-centre. Width is the limit here, so the
        //    settings dialog reports the percentage that actually fits.
        float ringPad = dp(8);

        // Shoulder and menu keys scale with the button slider as well (they used to be fixed);
        // big-key mode hides them completely so the clusters can use the whole page.
        float sw = bigKeys ? 0f : Math.min(dp(84) * btnScale, dp(140));
        float sh = bigKeys ? 0f : Math.min(dp(30) * btnScale, dp(46));
        float mw = bigKeys ? 0f : Math.min(dp(64) * btnScale, dp(106));
        float mh = bigKeys ? 0f : Math.min(dp(30) * btnScale, dp(44));
        // Sticks keep a fixed, thumb-sized radius: growing them with the slider made the reach
        // worse, and the pads themselves are what the slider is for.
        float sr = bigKeys ? 0f : dp(land ? 44 : 40);

        float padBase = land ? Math.min(bh * 0.19f, bw * 0.10f) : Math.min(bw * 0.145f, bh * 0.10f);
        float faceBase = padBase * (FACE_OFF_RATIO + FACE_R_RATIO);

        // The clusters hang from just below the shoulder band and grow downwards, so a large size
        // can never slide under the shoulder keys. maxR is the biggest pad that still fits; the
        // sliders are clamped to it and the dialog reports the real percentage.
        float clusterTop = land ? bodyRect.top + dp(10) + sh + dp(14) : bodyRect.top + dp(18);
        float availV = bodyRect.bottom - dp(12) - clusterTop;
        if (bigKeys) {
            // Nothing else on the page: use the full height and centre the two clusters.
            availV = bodyRect.height() - dp(24);
        }
        // Big-key mode in portrait stacks the two clusters (d-pad on top, ABXY below) instead of
        // putting them side by side, which is the only way to make them really large on a phone.
        boolean stacked = bigKeys && !land;
        float maxR = stacked ? (bodyRect.height() - dp(40)) / 4f : availV / 2f;
        float widthLimit;
        if (bigKeys) {
            widthLimit = bw / 2f - dp(20);
        } else if (land) {
            // Clusters on the left/right edges with their sticks between them.
            widthLimit = bw / 2f - dp(26) - ringPad - sr - dp(14);
        } else {
            // Portrait: two clusters side by side, so both diameters must fit next to each other.
            widthLimit = (bw - ringPad * 4f - dp(16)) / 4f;
        }
        maxR = Math.min(maxR, widthLimit);
        maxR = Math.max(dp(30), maxR);
        if (stacked) {
            padCx = bodyRect.centerX();
            faceCx = padCx;
            padCy = bodyRect.centerY() - dp(10) - maxR;
            faceCy = bodyRect.centerY() + dp(10) + maxR;
        } else if (bigKeys) {
            clusterTop = bodyRect.centerY() - maxR;
        }

        float padR = Math.min(padBase * padScale, maxR);
        float faceSpan = Math.min(faceBase * btnScale, maxR);
        faceSpan = Math.max(dp(22), faceSpan);
        padR = Math.max(dp(26), padR);
        // Percentages that actually fit this screen; the dialog shows them next to the sliders.
        realPadPercent = Math.round(Math.min(padScale, maxR / Math.max(1f, padBase)) * 100f);
        realBtnPercent = Math.round(Math.min(btnScale, maxR / Math.max(1f, faceBase)) * 100f);

        if (!stacked) {
            padCy = clusterTop + padR;
            faceCy = padCy;
        }
        if (stacked) {
            // centres were fixed above; keep the size that fitted vertically
        } else if (land) {
            padCx = bodyRect.left + dp(18) + padR;
            faceCx = bodyRect.right - dp(18) - faceSpan;
        } else {
            float pairMargin = Math.max(dp(8),
                    (bw - (padR + faceSpan) * 2f - ringPad * 4f) / 2f);
            padCx = bodyRect.left + pairMargin + padR + ringPad;
            faceCx = bodyRect.right - pairMargin - faceSpan - ringPad;
        }
        padHalf = padR;
        discRect.set(padCx - padR, padCy - padR, padCx + padR, padCy + padR);

        float s = padR * DPAD_KEY_RATIO;
        float arm = padR * DPAD_ARM_RATIO;
        up.rect.set(padCx - s / 2f, padCy - arm - s / 2f, padCx + s / 2f, padCy - arm + s / 2f);
        down.rect.set(padCx - s / 2f, padCy + arm - s / 2f, padCx + s / 2f, padCy + arm + s / 2f);
        left.rect.set(padCx - arm - s / 2f, padCy - s / 2f, padCx - arm + s / 2f, padCy + s / 2f);
        right.rect.set(padCx + arm - s / 2f, padCy - s / 2f, padCx + arm + s / 2f, padCy + s / 2f);

        // ABXY keeps the classic diamond shape: key radius and spacing scale together, so the four
        // buttons stay apart instead of swallowing each other at large sizes.
        float off = faceSpan / (1f + FACE_R_RATIO / FACE_OFF_RATIO);
        float fr = off * (FACE_R_RATIO / FACE_OFF_RATIO);
        y.rect.set(faceCx - fr, faceCy - off - fr, faceCx + fr, faceCy - off + fr);
        x.rect.set(faceCx - off - fr, faceCy - fr, faceCx - off + fr, faceCy + fr);
        b.rect.set(faceCx + off - fr, faceCy - fr, faceCx + off + fr, faceCy + fr);
        a.rect.set(faceCx - fr, faceCy + off - fr, faceCx + fr, faceCy + off + fr);
        y.radius = fr;
        x.radius = fr;
        a.radius = fr;
        b.radius = fr;
        faceRingR = faceSpan + ringPad;

        // Sticks: landscape keeps them in the cluster band (inner side of each cluster), portrait
        // puts them straight below their own cluster so the thumb only travels down.
        float sxL = 0f;
        float sxR = 0f;
        float sy = 0f;
        // The left socket is redundant when the movement pad itself is an analog stick.
        boolean hideLeftStick = bigKeys || padType == PAD_STICK;
        if (bigKeys) {
            stickLRect.setEmpty();
            stickRRect.setEmpty();
            stickLZone.setEmpty();
            stickRZone.setEmpty();
        } else {
            if (land) {
                sy = padCy;
                sxL = padCx + padR + dp(14) + sr;
                sxR = faceCx - faceSpan - dp(14) - sr;
            } else {
                sy = padCy + padR + dp(18) + sr;
                sxL = padCx;
                sxR = faceCx;
            }
            stickRRect.set(sxR - sr, sy - sr, sxR + sr, sy + sr);
            // Grab area is deliberately much larger than the drawn socket - the old 1.55x radius
            // meant a thumb that landed 1 cm off started dragging the touch pad instead, which read
            // as "the right stick does not work".
            float grab = sr * 1.45f;
            stickRZone.set(sxR - grab, sy - grab, sxR + grab, sy + grab);
            if (hideLeftStick) {
                stickLRect.setEmpty();
                stickLZone.setEmpty();
            } else {
                stickLRect.set(sxL - sr, sy - sr, sxL + sr, sy + sr);
                stickLZone.set(sxL - grab, sy - grab, sxL + grab, sy + grab);
            }
        }

        if (bigKeys) {
            l1.rect.setEmpty();
            l2.rect.setEmpty();
            r1.rect.setEmpty();
            r2.rect.setEmpty();
        } else if (land) {
            float gap = dp(8);
            float ly = bodyRect.top + dp(10);
            l1.rect.set(bodyRect.left + dp(10), ly, bodyRect.left + dp(10) + sw, ly + sh);
            l2.rect.set(l1.rect.right + gap, ly, l1.rect.right + gap + sw, ly + sh);
            float rx = bodyRect.right - dp(10) - sw;
            r1.rect.set(rx, ly, rx + sw, ly + sh);
            r2.rect.set(rx - gap - sw, ly, rx - gap, ly + sh);
        } else {
            // +30dp: the stick grab area reaches 1.45x the painted radius, so the shoulder row has
            // to start below it - at 22dp the top third of L1/R1 was being eaten by the stick.
            float ly = Math.max(stickLRect.bottom, stickRRect.bottom) + dp(30);
            l1.rect.set(bodyRect.left + dp(12), ly, bodyRect.left + dp(12) + sw, ly + sh);
            l2.rect.set(l1.rect.left, l1.rect.bottom + dp(6), l1.rect.left + sw, l1.rect.bottom + dp(6) + sh);
            float rx = bodyRect.right - dp(12) - sw;
            r1.rect.set(rx, ly, rx + sw, ly + sh);
            r2.rect.set(rx, r1.rect.bottom + dp(6), rx + sw, r1.rect.bottom + dp(6) + sh);
        }

        // Menu keys: top centre in landscape (between the shoulder pairs), bottom centre in portrait.
        if (bigKeys) {
            l1.rect.setEmpty();
            l2.rect.setEmpty();
            r1.rect.setEmpty();
            r2.rect.setEmpty();
            select.rect.setEmpty();
            start.rect.setEmpty();
        } else {
            float menuCx = bodyRect.centerX();
            float menuCy = land ? bodyRect.top + dp(10) + mh / 2f
                    : bodyRect.bottom - dp(14) - mh / 2f;
            select.rect.set(menuCx - dp(6) - mw, menuCy - mh / 2f, menuCx - dp(6), menuCy + mh / 2f);
            start.rect.set(menuCx + dp(6), menuCy - mh / 2f, menuCx + dp(6) + mw, menuCy + mh / 2f);
        }
        if (debugLog) {
            android.util.Log.d("PhoneKB-GP", "skin land=" + land + " w=" + w + " h=" + h
                    + " body=" + bodyRect + " ring=" + padR + " pad=(" + padCx + "," + padCy + ")"
                    + " l1=" + l1.rect + " l2=" + l2.rect + " r2=" + r2.rect
                    + " stickL=" + stickLRect + " stickR=" + stickRRect
                    + " ring=" + padR + " face=" + faceSpan + " padR%=" + realPadPercent
                    + " btn%=" + realBtnPercent);
        }
    }

    /** Debug switch for {@code --ei gplog 1}. */
    public void setDebugLog(boolean on) {
        debugLog = on;
    }

    /** 「极速模式」 state (no haptics, fewer cosmetic redraws). */
    public boolean isFastMode() {
        return fastMode;
    }

    public void setFastMode(boolean on) {
        fastMode = on;
        prefs.edit().putBoolean("gp_fast", on).apply();
        skinCacheDirty = true;
        invalidate();
    }

    /** Big-key mode: the clusters take the whole page (no shoulders / menu keys / sticks). */
    public boolean isBigKeys() {
        return bigKeys;
    }

    public void setBigKeys(boolean on) {
        bigKeys = on;
        prefs.edit().putBoolean("gp_big", on).apply();
        if (on && !skinLike()) {
            // Only the full-body skin implements big-key mode (clusters fill the page, shoulders and
            // menu keys hidden). Silently doing nothing in the floating layout read as "keys broke".
            setLayoutMode(LAYOUT_SKIN);
            android.widget.Toast.makeText(getContext(),
                    "大键模式只在「皮肤」布局生效，已切到皮肤", android.widget.Toast.LENGTH_SHORT).show();
        }
        skinCacheDirty = true;
        requestLayout();
        invalidate();
    }

    // -------------------------------------------------------- layout offsets

    /** Items the free layout editor can move; the key names also end up in SharedPreferences. */
    private static final String[] OFFSET_ITEMS =
            {"pad", "face", "cross", "l1", "r1", "l2", "r2", "select", "start", "stickL", "stickR"};

    private String offsetKey(String name) {
        return "gp_off2" + (layoutMode == LAYOUT_SKIN ? "s" : "f")
                + (landscapeLayout ? "l" : "p") + name;
    }

    private float[] offsetOf(String name) {
        float[] live = liveOffsets.get(name);
        if (live != null) return live;
        String key = offsetKey(name);
        return new float[]{prefs.getFloat(key + "_x", 0f), prefs.getFloat(key + "_y", 0f)};
    }

    /** Applies every saved per-item offset (portrait and landscape are stored separately). */
    private void applyStoredOffsets() {
        final float pad = dp(4);
        final RectF base = new RectF();
        for (String name : OFFSET_ITEMS) {
            float[] o = offsetOf(name);
            if (o[0] == 0f && o[1] == 0f) continue;
            float dx = dp(o[0]);
            float dy = dp(o[1]);
            if (!bodyRect.isEmpty()) {
                rawRect(name, base);
                if (!base.isEmpty()) {
                    if (base.left + dx < bodyRect.left + pad) dx = bodyRect.left + pad - base.left;
                    if (base.right + dx > bodyRect.right - pad) dx = bodyRect.right - pad - base.right;
                    if (base.top + dy < bodyRect.top + pad) dy = bodyRect.top + pad - base.top;
                    if (base.bottom + dy > bodyRect.bottom - pad) dy = bodyRect.bottom - pad - base.bottom;
                }
            }
            if ("pad".equals(name)) {
                padCx += dx;
                padCy += dy;
                discRect.offset(dx, dy);
                up.rect.offset(dx, dy);
                down.rect.offset(dx, dy);
                left.rect.offset(dx, dy);
                right.rect.offset(dx, dy);
            } else if ("face".equals(name)) {
                faceCx += dx;
                faceCy += dy;
                x.rect.offset(dx, dy);
                y.rect.offset(dx, dy);
                a.rect.offset(dx, dy);
                b.rect.offset(dx, dy);
            } else if ("cross".equals(name)) {
                cUp.rect.offset(dx, dy);
                cDown.rect.offset(dx, dy);
                cLeft.rect.offset(dx, dy);
                cRight.rect.offset(dx, dy);
            } else if ("l1".equals(name)) {
                l1.rect.offset(dx, dy);
            } else if ("r1".equals(name)) {
                r1.rect.offset(dx, dy);
            } else if ("l2".equals(name)) {
                l2.rect.offset(dx, dy);
            } else if ("r2".equals(name)) {
                r2.rect.offset(dx, dy);
            } else if ("select".equals(name)) {
                select.rect.offset(dx, dy);
            } else if ("start".equals(name)) {
                start.rect.offset(dx, dy);
            } else if ("stickL".equals(name)) {
                stickLRect.offset(dx, dy);
                stickLZone.offset(dx, dy);
            } else if ("stickR".equals(name)) {
                stickRRect.offset(dx, dy);
                stickRZone.offset(dx, dy);
            }
        }
        skinCacheDirty = true;
    }

    private void nudgeOffset(String name, float ddx, float ddy) {
        float[] cur = offsetOf(name);
        liveOffsets.put(name, new float[]{cur[0] + ddx, cur[1] + ddy});
    }

    private void persistOffset(String name) {
        float[] cur = liveOffsets.get(name);
        if (cur == null) return;
        String key = offsetKey(name);
        prefs.edit().putFloat(key + "_x", cur[0]).putFloat(key + "_y", cur[1]).apply();
    }

    /** Debug/recovery: drops custom positions for every layout + orientation combination. */
    public void resetAllLayoutOffsets() {
        liveOffsets.clear();
        SharedPreferences.Editor editor = prefs.edit();
        for (String mode : new String[]{"s", "f"}) {
            for (String orient : new String[]{"l", "p"}) {
                for (String name : OFFSET_ITEMS) {
                    String key = "gp_off" + mode + orient + name;
                    editor.remove(key + "_x").remove(key + "_y");
                }
            }
        }
        editor.apply();
        skinCacheDirty = true;
        layout();
        invalidate();
    }

    /** Drops every custom position for the current layout + orientation. */
    public void resetLayoutOffsets() {
        liveOffsets.clear();
        SharedPreferences.Editor editor = prefs.edit();
        for (String name : OFFSET_ITEMS) {
            String key = offsetKey(name);
            editor.remove(key + "_x").remove(key + "_y");
        }
        editor.apply();
        layout();
        invalidate();
    }

    private RectF itemRect(String name, RectF out) {
        out.setEmpty();
        if ("pad".equals(name)) {
            out.set(discRect);
            if (padType == PAD_BUTTONS) {
                out.union(up.rect);
                out.union(down.rect);
                out.union(left.rect);
                out.union(right.rect);
            }
        } else if ("face".equals(name)) {
            out.set(x.rect);
            out.union(y.rect);
            out.union(a.rect);
            out.union(b.rect);
        } else if ("cross".equals(name)) {
            out.set(cUp.rect);
            out.union(cDown.rect);
            out.union(cLeft.rect);
            out.union(cRight.rect);
        } else if ("l1".equals(name)) {
            out.set(l1.rect);
        } else if ("r1".equals(name)) {
            out.set(r1.rect);
        } else if ("l2".equals(name)) {
            out.set(l2.rect);
        } else if ("r2".equals(name)) {
            out.set(r2.rect);
        } else if ("select".equals(name)) {
            out.set(select.rect);
        } else if ("start".equals(name)) {
            out.set(start.rect);
        } else if ("stickL".equals(name)) {
            out.set(stickLRect);
        } else if ("stickR".equals(name)) {
            out.set(stickRRect);
        }
        return out;
    }

    /** Same as {@link #itemRect} but without the touch slop inflation; used to keep keys on screen. */
    private RectF rawRect(String name, RectF out) {
        itemRect(name, out);
        if (!out.isEmpty()) out.inset(dp(6), dp(6));
        return out;
    }

    private String itemAt(float px, float py) {
        if (containsBtn(up, px, py) || containsBtn(down, px, py)
                || containsBtn(left, px, py) || containsBtn(right, px, py)
                || (!discRect.isEmpty() && discRect.contains(px, py))) {
            return "pad";
        }
        if (containsBtn(x, px, py) || containsBtn(y, px, py)
                || containsBtn(a, px, py) || containsBtn(b, px, py)) {
            return "face";
        }
        if (containsBtn(cUp, px, py) || containsBtn(cDown, px, py)
                || containsBtn(cLeft, px, py) || containsBtn(cRight, px, py)) {
            return "cross";
        }
        if (!l1.rect.isEmpty() && l1.rect.contains(px, py)) return "l1";
        if (!r1.rect.isEmpty() && r1.rect.contains(px, py)) return "r1";
        if (!l2.rect.isEmpty() && l2.rect.contains(px, py)) return "l2";
        if (!r2.rect.isEmpty() && r2.rect.contains(px, py)) return "r2";
        if (!select.rect.isEmpty() && select.rect.contains(px, py)) return "select";
        if (!start.rect.isEmpty() && start.rect.contains(px, py)) return "start";
        if (!stickLRect.isEmpty() && stickLRect.contains(px, py)) return "stickL";
        if (!stickRRect.isEmpty() && stickRRect.contains(px, py)) return "stickR";
        return null;
    }

    private static boolean containsBtn(Btn btn, float px, float py) {
        if (btn.rect.isEmpty()) return false;
        if (btn.kind == KIND_FACE) {
            float dx = px - btn.rect.centerX();
            float dy = py - btn.rect.centerY();
            float limit = btn.radius * 1.06f;
            return dx * dx + dy * dy <= limit * limit;
        }
        return btn.rect.contains(px, py);
    }

    // ------------------------------------------------------- analog sticks

    private void updateStick(boolean isLeft, float px, float py) {
        RectF r = isLeft ? stickLRect : stickRRect;
        if (r.isEmpty()) return;
        float cx = r.centerX();
        float cy = r.centerY();
        float rad = Math.max(dp(8), r.width() / 2f);
        float nx = (px - cx) / rad;
        float ny = (py - cy) / rad;
        float len = (float) Math.hypot(nx, ny);
        if (len > 1f) {
            nx /= len;
            ny /= len;
        }
        int ax = Math.round(nx * 127f);
        int ay = Math.round(ny * 127f);
        if (isLeft) {
            if (ax == lx && ay == ly) return;
            lx = ax;
            ly = ay;
        } else {
            if (ax == rx && ay == ry) return;
            rx = ax;
            ry = ay;
        }
        // Touch screens report at 120-240 Hz while the host polls at ~125 Hz; sending every sample
        // floods the Bluetooth queue and pushes button presses behind joystick frames.
        final int minGap = fastMode ? 20 : 8;
        long now = SystemClock.uptimeMillis();
        if (now - lastStickSendAt >= minGap) {
            lastStickSendAt = now;
            stickSendScheduled = false;
            send();
        } else if (!stickSendScheduled) {
            stickSendScheduled = true;
            postDelayed(() -> {
                stickSendScheduled = false;
                lastStickSendAt = SystemClock.uptimeMillis();
                send();
            }, minGap - (now - lastStickSendAt));
        }
        // Fast mode used to skip this redraw, which left the knob frozen while the axes kept moving.
        // Redraw just the stick's own rect instead: cheap enough for fast mode, and the knob follows.
        invalidateStick(isLeft);
    }

    /** Redraw one stick's own area (cheap), including the room the knob travels through. */
    private void invalidateStick(boolean isLeft) {
        invalidateStickArea(isLeft ? stickLRect : stickRRect);
    }

    private void invalidateStickArea(RectF area) {
        if (area.isEmpty()) {
            invalidate();
            return;
        }
        int margin = (int) dp(16);
        invalidate((int) area.left - margin, (int) area.top - margin,
                (int) area.right + margin, (int) area.bottom + margin);
    }

    /** The tracked finger vanished (up event swallowed, window lost focus): recentre, never freeze. */
    private void resetStick(boolean isLeft) {
        if (isLeft) {
            stickLPointer = -1;
            lx = 0;
            ly = 0;
        } else {
            stickRPointer = -1;
            rx = 0;
            ry = 0;
        }
        send();
        invalidateStick(isLeft);
    }

    private void resetPadStick() {
        padStickPointer = -1;
        padStickHat = HAT_NEUTRAL;
        lx = 0;
        ly = 0;
        send();
        invalidateStickArea(discRect);
    }

    /**
     * Analog movement pad (v0.31): the whole disc is the touch area, the knob follows the thumb and
     * the output is the L stick axes (lx/ly). When "摇杆同时发方向键" is on we additionally emit a
     * hat switch value, which is what old console-style emulators expect.
     */
    private void updatePadStick(float px, float py) {
        if (discRect.isEmpty()) return;
        float cx = discRect.centerX();
        float cy = discRect.centerY();
        float rad = Math.max(dp(8), discRect.width() / 2f);
        float nx = (px - cx) / rad;
        float ny = (py - cy) / rad;
        float len = (float) Math.hypot(nx, ny);
        if (len > 1f) {
            nx /= len;
            ny /= len;
            len = 1f;
        }
        int ax = Math.round(nx * 127f);
        int ay = Math.round(ny * 127f);
        int hat = HAT_NEUTRAL;
        if (padStickHatCompat && len > 0.22f) {
            double deg = Math.toDegrees(Math.atan2(ny, nx));
            int dir = (int) Math.round((deg + 90.0) / 45.0) % 8;
            if (dir < 0) dir += 8;
            hat = dir;
        }
        if (ax == lx && ay == ly && hat == padStickHat) return;
        lx = ax;
        ly = ay;
        padStickHat = hat;
        // Same throttle as the sockets: report at most every 8 ms so button presses never queue
        // behind a flood of analog frames.
        final int minGap = fastMode ? 20 : 8;
        long now = SystemClock.uptimeMillis();
        if (now - lastStickSendAt >= minGap) {
            lastStickSendAt = now;
            stickSendScheduled = false;
            send();
        } else if (!stickSendScheduled) {
            stickSendScheduled = true;
            postDelayed(() -> {
                stickSendScheduled = false;
                lastStickSendAt = SystemClock.uptimeMillis();
                send();
            }, minGap - (now - lastStickSendAt));
        }
        invalidateStickArea(discRect);
    }

    /**
     * Debug only: replays a scripted finger so the whole UI path (hit zone -> stick -> HID) can be
     * exercised over adb, which MIUI refuses to drive with `input tap`.
     * 1 = tap A, 2 = right stick drag, 3 = left stick drag, 4 = every face/shoulder key once.
     */
    public void debugSyntheticTouch(final int scenario) {
        final android.os.Handler handler = new android.os.Handler(android.os.Looper.getMainLooper());
        final long t0 = SystemClock.uptimeMillis();
        if (scenario == 5 || scenario == 6) {
            // Analog movement pad: 5 = press and hold at "up-right", 6 = release.
            if (discRect.isEmpty()) return;
            final float cx = discRect.centerX();
            final float cy = discRect.centerY();
            final float d = discRect.width() * 0.30f;
            if (scenario == 5) {
                post(() -> dispatchTouchEvent(debugEvent(t0, t0, MotionEvent.ACTION_DOWN, cx, cy)));
                handler.postDelayed(() -> dispatchTouchEvent(
                        debugEvent(t0, t0 + 60, MotionEvent.ACTION_MOVE, cx + d, cy - d)), 60);
            } else {
                handler.postDelayed(() -> dispatchTouchEvent(
                        debugEvent(t0, t0 + 60, MotionEvent.ACTION_UP, cx + d, cy - d)), 60);
            }
            return;
        }
        if (scenario == 2 || scenario == 3) {
            final RectF r = scenario == 2 ? stickRRect : stickLRect;
            if (r.isEmpty()) return;
            final float cx = r.centerX();
            final float cy = r.centerY();
            final float dx = r.width() * 0.36f;
            post(() -> dispatchTouchEvent(debugEvent(t0, t0, MotionEvent.ACTION_DOWN, cx, cy)));
            handler.postDelayed(() -> dispatchTouchEvent(
                    debugEvent(t0, t0 + 60, MotionEvent.ACTION_MOVE, cx + dx * 0.5f, cy)), 60);
            handler.postDelayed(() -> dispatchTouchEvent(
                    debugEvent(t0, t0 + 120, MotionEvent.ACTION_MOVE, cx + dx, cy)), 120);
            handler.postDelayed(() -> dispatchTouchEvent(
                    debugEvent(t0, t0 + 260, MotionEvent.ACTION_UP, cx + dx, cy)), 260);
            return;
        }
        final java.util.List<float[]> spots = new java.util.ArrayList<>();
        if (scenario == 4) {
            for (Btn btn : all) {
                if (btn.kind == KIND_DPAD) continue;
                spots.add(new float[]{btn.rect.centerX(), btn.rect.centerY()});
            }
        } else {
            Btn a = null;
            for (Btn btn : all) if (btn.kind == KIND_FACE && "A".equals(btn.label)) a = btn;
            if (a == null) return;
            spots.add(new float[]{a.rect.centerX(), a.rect.centerY()});
        }
        long at = 0;
        for (float[] p : spots) {
            final float x = p[0], y = p[1];
            final long downAt = t0 + at;
            handler.postDelayed(() -> dispatchTouchEvent(
                    debugEvent(downAt, downAt, MotionEvent.ACTION_DOWN, x, y)), at);
            handler.postDelayed(() -> dispatchTouchEvent(
                    debugEvent(downAt, downAt + 70, MotionEvent.ACTION_UP, x, y)), at + 70);
            at += 220;
        }
    }

    private MotionEvent debugEvent(long downTime, long eventTime, int action, float x, float y) {
        MotionEvent ev = MotionEvent.obtain(downTime, eventTime, action, x, y, 0);
        return ev;
    }

    /** 全屏下抬手：点角标 = 退出；点空白（没有落到任何按键/摇杆）也退出。 */
    private boolean handleFullscreenUp(MotionEvent e) {
        if (!fullscreen) return false;
        if (exitChipPressed) {
            exitChipPressed = false;
            invalidate();
            setFullscreen(false);
            return true;
        }
        return false;
    }

    private void releaseBtn(Btn btn) {
        btn.releasePending = false;
        if (countPointers(btn) > 0 || !btn.pressed) return;
        btn.pressed = false;
        applyRelease(btn);
        invalidate();
        send();
    }

    // ---------------------------------------------------- the layout editor

    public boolean isEditing() {
        return editing;
    }

    /** Enters / leaves the free layout editor (blue dashed boxes, drag any key to move it). */
    public void setEditing(boolean on) {
        if (on && xboxActive) {
            android.widget.Toast.makeText(getContext(), "浮键和皮肤布局支持拖动编辑", android.widget.Toast.LENGTH_SHORT).show();
            return;
        }
        if (editing == on) return;
        editing = on;
        removeCallbacks(editPress);
        blankPressed = false;
        editTarget = null;
        editLastX = 0f;
        editLastY = 0f;
        editMoved = false;
        resetInput();
        invalidate();
    }

    @Override
    protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        if (visibility != VISIBLE && editing) {
            // Switching pages hides the view without destroying it: never keep the editor armed.
            setEditing(false);
        }
    }

    private boolean handleEditTouch(MotionEvent e) {
        int action = e.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            float x0 = e.getX();
            float y0 = e.getY();
            if (editBarLeft.contains(x0, y0)) {
                resetAllLayoutOffsets();
                buzz(10);
                return true;
            }
            if (editBarRight.contains(x0, y0)) {
                setEditing(false);
                buzz(10);
                return true;
            }
            editTarget = itemAt(x0, y0);
            editLastX = x0;
            editLastY = y0;
            editMoved = false;
            invalidate();
            return true;
        }
        if (action == MotionEvent.ACTION_MOVE && editTarget != null) {
            float dx = e.getX() - editLastX;
            float dy = e.getY() - editLastY;
            if (Math.abs(dx) > dp(0.6f) || Math.abs(dy) > dp(0.6f)) {
                editLastX = e.getX();
                editLastY = e.getY();
                editMoved = true;
                nudgeOffset(editTarget, dx / dp(1f), dy / dp(1f));
                layout();
                invalidate();
            }
            return true;
        }
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            if (editTarget != null && editMoved) {
                persistOffset(editTarget);
                buzz(8);
            }
            editTarget = null;
            editMoved = false;
            invalidate();
            return true;
        }
        return true;
    }

    // ------------------------------------------------------------ skin paint

    /**
     * Static skin layer (body, ring outlines, stick sockets). Painting it costs ~40 round-rect and
     * circle ops plus a few labels per frame; caching it turns a frame into one bitmap blit, which is
     * what makes fast taps land on time even while a stick is being dragged.
     */
    private void drawSkinBody(Canvas canvas, boolean connected) {
        final int w = getWidth();
        final int h = getHeight();
        if (w <= 0 || h <= 0) return;
        if (skinCache == null || skinCacheDirty
                || skinCache.getWidth() != w || skinCache.getHeight() != h) {
            buildSkinCache(w, h);
        }
        if (skinCache != null) canvas.drawBitmap(skinCache, 0f, 0f, null);
        // Only the stick knobs move, so they stay live.
        drawStickKnob(canvas, stickLRect, lx, ly, "L");
        drawStickKnob(canvas, stickRRect, rx, ry, "R");
    }

    private void buildSkinCache(int w, int h) {
        try {
            skinCache = android.graphics.Bitmap.createBitmap(
                    w, h, android.graphics.Bitmap.Config.ARGB_8888);
        } catch (OutOfMemoryError e) {
            skinCache = null;
            skinCacheDirty = false;
            return;
        }
        Canvas c = new Canvas(skinCache);
        float rad = dp(landscapeLayout ? 34f : 42f);
        fillPaint.setColor(0xFF2C3042);
        c.drawRoundRect(bodyRect, rad, rad, fillPaint);
        edgePaint.setColor(0xFF363A4E);
        edgePaint.setStrokeWidth(dp(2f));
        c.drawRoundRect(bodyRect, rad, rad, edgePaint);

        edgePaint.setColor(0xFFD3DAE7);
        edgePaint.setStrokeWidth(dp(2.2f));
        c.drawCircle(padCx, padCy, padHalf, edgePaint);
        if (faceRingR > 0f) c.drawCircle(faceCx, faceCy, faceRingR, edgePaint);
        drawStickSocket(c, stickLRect, "L");
        drawStickSocket(c, stickRRect, "R");
        edgePaint.setStrokeWidth(dp(1.2f));
        edgePaint.setAlpha(255);
        skinCacheDirty = false;
    }

    /** Static part of a stick: dark cup, rim, crosshair ticks and the caption. Goes into skinCache. */
    private void drawStickSocket(Canvas canvas, RectF r, String label) {
        if (r.isEmpty()) return;
        float cx = r.centerX();
        float cy = r.centerY();
        float rad = r.width() / 2f;
        fillPaint.setColor(0xFF181D29);
        canvas.drawCircle(cx, cy, rad, fillPaint);
        edgePaint.setColor(0xFFD3DAE7);
        edgePaint.setStrokeWidth(dp(2.2f));
        edgePaint.setAlpha(210);
        canvas.drawCircle(cx, cy, rad, edgePaint);
        edgePaint.setAlpha(255);
        edgePaint.setColor(0x66D3DAE7);
        edgePaint.setStrokeWidth(dp(1.6f));
        for (int i = 0; i < 4; i++) {
            double ang = Math.toRadians(i * 90);
            float tx = (float) Math.cos(ang);
            float ty = (float) Math.sin(ang);
            canvas.drawLine(cx + tx * rad * 0.72f, cy + ty * rad * 0.72f,
                    cx + tx * rad * 0.92f, cy + ty * rad * 0.92f, edgePaint);
        }
        if (!landscapeLayout) {
            smallPaint.setTextSize(dp(9));
            smallPaint.setColor(0x99D3DAE7);
            smallPaint.setTextAlign(Paint.Align.CENTER);
            canvas.drawText("摇杆", cx, cy + rad + dp(12), smallPaint);
            smallPaint.setTextSize(dp(10));
        }
    }

    /** Moving part of a stick (knob + letter); drawn live on top of the cached socket. */
    private void drawStickKnob(Canvas canvas, RectF r, int ax, int ay, String label) {
        if (r.isEmpty()) return;
        float cx = r.centerX();
        float cy = r.centerY();
        float rad = r.width() / 2f;
        boolean active = ax != 0 || ay != 0;
        float travel = rad * 0.52f;
        float kx = cx + travel * (ax / 127f);
        float ky = cy + travel * (ay / 127f);
        fillPaint.setColor(active ? Ui.ACCENT : 0xFFEDF0F6);
        canvas.drawCircle(kx, ky, rad * 0.54f, fillPaint);
        smallPaint.setColor(active ? Ui.BG : 0xFF3E4657);
        smallPaint.setTextAlign(Paint.Align.CENTER);
        smallPaint.setTextSize(dp(13));
        canvas.drawText(label, kx, ky + dp(4.5f), smallPaint);
        smallPaint.setTextSize(dp(10));
        smallPaint.setColor(Ui.TEXT);
    }

    private void drawEditOverlay(Canvas canvas) {
        float barTop = dp(8);
        float barBottom = barTop + dp(34);
        editBarRight.set(getWidth() - dp(12) - dp(62), barTop + dp(4),
                getWidth() - dp(12), barBottom - dp(4));
        editBarLeft.set(editBarRight.left - dp(8) - dp(54), barTop + dp(4),
                editBarRight.left - dp(8), barBottom - dp(4));
        fillPaint.setColor(Ui.SURFACE);
        editBarFull.set(dp(8), barTop, getWidth() - dp(8), barBottom);
        canvas.drawRoundRect(editBarFull, dp(10), dp(10), fillPaint);

        smallPaint.setColor(Ui.TEXT);
        smallPaint.setTextAlign(Paint.Align.LEFT);
        smallPaint.setTextSize(dp(11));
        canvas.drawText("拖动按键 · 松手保存", dp(20), barTop + dp(22), smallPaint);

        fillPaint.setColor(Ui.SURFACE_2);
        canvas.drawRoundRect(editBarLeft, dp(9), dp(9), fillPaint);
        smallPaint.setColor(Ui.TEXT);
        smallPaint.setTextAlign(Paint.Align.CENTER);
        canvas.drawText("重置", editBarLeft.centerX(), editBarLeft.centerY() + dp(4), smallPaint);
        fillPaint.setColor(Ui.ACCENT);
        canvas.drawRoundRect(editBarRight, dp(9), dp(9), fillPaint);
        smallPaint.setColor(Ui.BG);
        canvas.drawText("完成", editBarRight.centerX(), editBarRight.centerY() + dp(4), smallPaint);

        edgePaint.setColor(Ui.ACCENT);
        edgePaint.setStrokeWidth(dp(1.6f));
        edgePaint.setPathEffect(new DashPathEffect(new float[]{dp(5), dp(4)}, 0f));
        for (String name : OFFSET_ITEMS) {
            RectF box = itemRect(name, editScratch);
            if (box.isEmpty()) continue;
            float rr = dp(10);
            canvas.drawRoundRect(box, rr, rr, edgePaint);
        }
        edgePaint.setPathEffect(null);
        edgePaint.setStrokeWidth(dp(1.2f));
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        skinCacheDirty = true;
        layout();
    }

    // ------------------------------------------------------------------ draw

    @Override
    protected void onDraw(Canvas canvas) {
        layout();
        boolean connected = hid != null && hid.isConnected();
        if (xboxActive) {
            drawXbox(canvas, connected);
            return;
        }
        if (skinLike()) drawSkinBody(canvas, connected);
        drawTouchLayer(canvas, connected);
        if (fullscreen) {
            drawExitChip(canvas);
        } else if (!editing) {
            // The editor paints its own bar over this row, so skip the chips while editing.
            drawTouchChip(canvas, connected);
            drawSettingsChip(canvas, connected);
            drawFullscreenChip(canvas, connected);
            drawTouchpadChip(canvas, connected);
        }
        if (padType == PAD_DISC) {
            drawDisc(canvas, connected);
        } else if (padType == PAD_STICK) {
            drawPadStick(canvas, connected);
        } else {
            drawDpadKey(canvas, up, connected);
            drawDpadKey(canvas, down, connected);
            drawDpadKey(canvas, left, connected);
            drawDpadKey(canvas, right, connected);
        }
        if (crossOn) {
            drawCrossKey(canvas, cUp, connected);
            drawCrossKey(canvas, cDown, connected);
            drawCrossKey(canvas, cLeft, connected);
            drawCrossKey(canvas, cRight, connected);
        }
        drawFace(canvas, x, connected);
        drawFace(canvas, y, connected);
        drawFace(canvas, a, connected);
        drawFace(canvas, b, connected);
        if (debugLog) {
            android.util.Log.d("PhoneKB-GP", "draw mode=" + layoutMode + " l2=" + l2.rect
                    + " fill=" + Integer.toHexString(l2.fill) + " r2=" + r2.rect);
            android.util.Log.d("PhoneKB-GP", "cross on=" + crossOn + " mode=" + layoutMode
                    + " up=" + cUp.rect + " left=" + cLeft.rect
                    + " padCx=" + padCx + " padCy=" + padCy + " padHalf=" + padHalf
                    + " faceCx=" + faceCx + " faceCy=" + faceCy + " faceRingR=" + faceRingR);
        }
        drawPill(canvas, l1, connected);
        drawPill(canvas, l2, connected);
        drawPill(canvas, r1, connected);
        drawPill(canvas, r2, connected);
        drawPill(canvas, select, connected);
        drawPill(canvas, start, connected);
        drawTouchpadOverlay(canvas, connected);
        if (editing) drawEditOverlay(canvas);
    }

    /** Draws the 「触控」 quick toggle (关 / 中间 / 全屏) right next to the settings chip. */
    private void drawTouchChip(Canvas canvas, boolean connected) {
        boolean on = touchMode != TOUCH_OFF;
        fillPaint.setColor(touchChipPressed ? blend(Ui.SURFACE_2, Ui.ACCENT, 0.30f) : Ui.SURFACE_2);
        canvas.drawRoundRect(touchChipRect, dp(12), dp(12), fillPaint);
        if (on) {
            edgePaint.setColor(Ui.ACCENT);
            edgePaint.setAlpha(150);
            canvas.drawRoundRect(touchChipRect, dp(12), dp(12), edgePaint);
            edgePaint.setAlpha(255);
        }
        chipPaint.setColor(!connected ? Ui.TEXT_DIM : (on ? Ui.ACCENT : Ui.TEXT));
        chipPaint.setTextAlign(Paint.Align.CENTER);
        String label = "触控 " + touchModeLabel(touchMode);
        Ui.fitText(chipPaint, label, touchChipRect.width() - dp(14), dp(7));
        float ty = touchChipRect.centerY() - (chipPaint.descent() + chipPaint.ascent()) / 2f;
        canvas.drawText(label, touchChipRect.centerX(), ty, chipPaint);
    }

    /** The 「触控板」 chip in the top-right corner: toggles the floating touch pad overlay. */
    private void drawTouchpadChip(Canvas canvas, boolean connected) {
        fillPaint.setColor(tpChipPressed ? blend(Ui.SURFACE_2, Ui.ACCENT, 0.30f) : Ui.SURFACE_2);
        canvas.drawRoundRect(tpChipRect, dp(12), dp(12), fillPaint);
        edgePaint.setColor(Ui.ACCENT);
        edgePaint.setStrokeWidth(dp(1.2f));
        edgePaint.setAlpha(tpOpen ? 255 : 150);
        canvas.drawRoundRect(tpChipRect, dp(12), dp(12), edgePaint);
        edgePaint.setAlpha(255);
        edgePaint.setStrokeWidth(dp(1.4f));
        chipPaint.setColor(!connected ? Ui.TEXT_DIM : Ui.ACCENT);
        chipPaint.setTextAlign(Paint.Align.CENTER);
        String label = "触控板";
        Ui.fitText(chipPaint, label, tpChipRect.width() - dp(14), dp(7));
        float ty = tpChipRect.centerY() - (chipPaint.descent() + chipPaint.ascent()) / 2f;
        canvas.drawText(label, tpChipRect.centerX(), ty, chipPaint);
    }

    /**
     * The floating touch pad: stays on top of the thumb clusters, only covers ~45% of the width, and
     * can be slid left/right with the grip in its top-left corner. Tapping outside does NOT close it,
     * so the left thumb keeps steering while the right thumb moves the pointer.
     */
    private void drawTouchpadOverlay(Canvas canvas, boolean connected) {
        if (!tpOpen || tpPanelRect.isEmpty()) return;

        scratch.set(tpPanelRect);
        scratch.offset(0f, dp(5));
        fillPaint.setColor(0x55000000);
        canvas.drawRoundRect(scratch, dp(20), dp(20), fillPaint);

        fillPaint.setColor(blend(Ui.SURFACE, Ui.BG, 0.16f));
        canvas.drawRoundRect(tpPanelRect, dp(20), dp(20), fillPaint);
        edgePaint.setColor(holdDragging ? Ui.ACCENT : blend(Ui.SURFACE_2, Ui.TEXT, 0.22f));
        edgePaint.setStrokeWidth(holdDragging ? dp(2f) : dp(1.2f));
        canvas.drawRoundRect(tpPanelRect, dp(20), dp(20), edgePaint);
        edgePaint.setStrokeWidth(dp(1.4f));

        // grip (hold ~260 ms, then slide left/right; released position is remembered)
        fillPaint.setColor(holdDragging ? Ui.ACCENT : Ui.SURFACE_2);
        canvas.drawRoundRect(tpHandleRect, dp(7), dp(7), fillPaint);
        iconPaint.setColor(holdDragging ? Ui.BG : Ui.TEXT_DIM);
        iconPaint.setStrokeWidth(dp(1.6f));
        float gx = tpHandleRect.centerX();
        float gy = tpHandleRect.centerY();
        Path arrow = new Path();
        arrow.moveTo(gx - dp(6), gy);
        arrow.lineTo(gx - dp(2.5f), gy - dp(3));
        arrow.moveTo(gx - dp(6), gy);
        arrow.lineTo(gx - dp(2.5f), gy + dp(3));
        arrow.moveTo(gx + dp(6), gy);
        arrow.lineTo(gx + dp(2.5f), gy - dp(3));
        arrow.moveTo(gx + dp(6), gy);
        arrow.lineTo(gx + dp(2.5f), gy + dp(3));
        canvas.drawPath(arrow, iconPaint);

        smallPaint.setTextAlign(Paint.Align.LEFT);
        smallPaint.setTextSize(dp(11f));
        smallPaint.setColor(Ui.TEXT_DIM);
        canvas.drawText("触控板", tpHandleRect.right + dp(8),
                gy - (smallPaint.descent() + smallPaint.ascent()) / 2f, smallPaint);

        if (holdDragging) {
            smallPaint.setTextAlign(Paint.Align.CENTER);
            smallPaint.setTextSize(dp(11f));
            smallPaint.setColor(Ui.ACCENT);
            canvas.drawText("左右拖动 · 松手保存",
                    tpPanelRect.centerX(), tpHandleRect.centerY() + dp(4), smallPaint);
        }

        // scroll column (kept short so it never runs into the nav stack)
        if (!tpScrollRect.isEmpty()) {
            float cx = tpScrollRect.centerX();
            float midY = tpScrollRect.centerY();
            float upY = tpScrollRect.top + dp(20);
            float downY = tpScrollRect.bottom - dp(20);
            fillPaint.setColor(blend(Ui.SURFACE, Ui.SURFACE_2, 0.75f));
            canvas.drawRoundRect(tpScrollRect, dp(12), dp(12), fillPaint);
            // Upper half = scroll up, lower half = scroll down; hold repeats. The pressed half lights
            // up so it is obvious these chevrons are keys and not decoration.
            if (tpScrollPressed != 0) {
                float[] radii;
                if (tpScrollPressed > 0) {
                    radii = new float[]{dp(12), dp(12), dp(12), dp(12), 0, 0, 0, 0};
                    scratch.set(tpScrollRect.left, tpScrollRect.top, tpScrollRect.right, midY);
                } else {
                    radii = new float[]{0, 0, 0, 0, dp(12), dp(12), dp(12), dp(12)};
                    scratch.set(tpScrollRect.left, midY, tpScrollRect.right, tpScrollRect.bottom);
                }
                fillPaint.setColor(blend(Ui.SURFACE_2, Ui.ACCENT, 0.35f));
                Path lit = new Path();
                lit.addRoundRect(scratch, radii, Path.Direction.CW);
                canvas.drawPath(lit, fillPaint);
            }
            iconPaint.setStrokeWidth(dp(2f));
            iconPaint.setColor(tpScrollPressed > 0 ? Ui.ACCENT : Ui.TEXT_DIM);
            Path chev = new Path();
            chev.moveTo(cx - dp(7), upY + dp(4));
            chev.lineTo(cx, upY);
            chev.lineTo(cx + dp(7), upY + dp(4));
            canvas.drawPath(chev, iconPaint);
            iconPaint.setColor(tpScrollPressed < 0 ? Ui.ACCENT : Ui.TEXT_DIM);
            Path chev2 = new Path();
            chev2.moveTo(cx - dp(7), downY - dp(4));
            chev2.lineTo(cx, downY);
            chev2.lineTo(cx + dp(7), downY - dp(4));
            canvas.drawPath(chev2, iconPaint);
        }

        // back / home / recents stacked vertically in the bottom-right corner
        String[] navLabels = {"返回", "主页", "后台"};
        for (int i = 0; i < 3; i++) {
            RectF r = tpNavRects[i];
            if (r.isEmpty()) continue;
            boolean pressed = navPressed == i;
            fillPaint.setColor(pressed ? blend(Ui.SURFACE_2, Ui.ACCENT, 0.35f) : blend(Ui.SURFACE, Ui.KEY, 0.85f));
            canvas.drawRoundRect(r, dp(9), dp(9), fillPaint);
            smallPaint.setTextAlign(Paint.Align.CENTER);
            smallPaint.setTextSize(dp(13f));
            smallPaint.setColor(pressed ? Ui.ACCENT : Ui.TEXT);
            float ty = r.centerY() - (smallPaint.descent() + smallPaint.ascent()) / 2f;
            canvas.drawText(navLabels[i], r.centerX(), ty, smallPaint);
        }

        // centre ring + hints
        float ccx = tpPanelRect.centerX() - dp(18);
        float ccy = tpPanelRect.centerY() - dp(6);
        edgePaint.setColor(blend(Ui.BG, Ui.TEXT, 0.45f));
        canvas.drawCircle(ccx, ccy, dp(8), edgePaint);
        fillPaint.setColor(Ui.TEXT_DIM);
        canvas.drawCircle(ccx, ccy, dp(2.6f), fillPaint);

        smallPaint.setTextAlign(Paint.Align.CENTER);
        smallPaint.setTextSize(dp(12.5f));
        smallPaint.setColor(Ui.TEXT_DIM);
        canvas.drawText("触控区", ccx, ccy + dp(24), smallPaint);
        smallPaint.setTextSize(dp(9.5f));
        String hint = touchMoveOnly
                ? "单指移动 · 双指滑＝滚动"
                : "单指移动 · 轻点＝左键 · 双指点击＝右键";
        Ui.fitText(smallPaint, hint, tpPanelRect.width() - dp(96), dp(7));
        canvas.drawText(hint, ccx, ccy + dp(40), smallPaint);
    }

    /** Paints the touch pad: a visible panel in the middle, or a faint hint over the empty area. */
    private void drawTouchLayer(Canvas canvas, boolean connected) {
        if (touchMode == TOUCH_OFF || touchRect.isEmpty()) return;
        smallPaint.setTextAlign(Paint.Align.CENTER);
        if (touchMode == TOUCH_FULL) {
            float cx = touchRect.centerX();
            float cy = touchRect.centerY();
            smallPaint.setTextSize(dp(13f));
            smallPaint.setColor(blend(Ui.BG, Ui.TEXT, 0.30f));
            canvas.drawText("空白处 ＝ 触控区", cx, cy - dp(8), smallPaint);
            smallPaint.setTextSize(dp(9.5f));
            smallPaint.setColor(blend(Ui.BG, Ui.TEXT, 0.20f));
            String hint = "单指移动 · 轻点＝左键 · 双指点击＝右键 · 双指滑＝滚动";
            Ui.fitText(smallPaint, hint, touchRect.width() - dp(24), dp(7));
            canvas.drawText(hint, cx, cy + dp(12), smallPaint);
            return;
        }

        // TOUCH_PANEL: visible rounded panel with a small tag, target ring and hint text.
        fillPaint.setColor(blend(Ui.BG, Ui.SURFACE, 0.55f));
        canvas.drawRoundRect(touchRect, dp(18), dp(18), fillPaint);
        edgePaint.setColor(blend(Ui.SURFACE_2, Ui.TEXT, 0.18f));
        edgePaint.setStrokeWidth(dp(1.2f));
        canvas.drawRoundRect(touchRect, dp(18), dp(18), edgePaint);
        edgePaint.setStrokeWidth(dp(1.4f));

        float cx = touchRect.centerX();
        float cy = touchRect.centerY();
        // Landscape panels are short: fall back to a compact ring + label row so nothing spills out.
        boolean compact = touchRect.height() < dp(104);

        if (!compact) {
            smallPaint.setTextSize(dp(10f));
            smallPaint.setColor(Ui.TEXT_DIM);
            smallPaint.setTextAlign(Paint.Align.LEFT);
            canvas.drawText("触控板", touchRect.left + dp(14), touchRect.top + dp(18), smallPaint);
        }

        float ringY = compact ? cy : cy - dp(14);
        edgePaint.setColor(blend(Ui.BG, Ui.TEXT, 0.45f));
        canvas.drawCircle(cx, ringY, dp(7), edgePaint);
        fillPaint.setColor(Ui.TEXT_DIM);
        canvas.drawCircle(cx, ringY, dp(2.4f), fillPaint);

        String hint = touchMoveOnly
                ? "单指移动 · 双指滑＝滚动（只移动）"
                : "单指移动 · 轻点＝左键 · 双指点击＝右键";
        if (compact) {
            smallPaint.setTextSize(dp(12f));
            smallPaint.setColor(Ui.TEXT_DIM);
            smallPaint.setTextAlign(Paint.Align.LEFT);
            float ty = ringY - (smallPaint.descent() + smallPaint.ascent()) / 2f;
            canvas.drawText("触控区", cx + dp(16), ty, smallPaint);
            return;
        }

        smallPaint.setTextAlign(Paint.Align.CENTER);
        smallPaint.setTextSize(dp(12.5f));
        smallPaint.setColor(Ui.TEXT_DIM);
        canvas.drawText("触控区", cx, cy + dp(8), smallPaint);
        smallPaint.setTextSize(dp(9.5f));
        Ui.fitText(smallPaint, hint, touchRect.width() - dp(24), dp(7));
        canvas.drawText(hint, cx, cy + dp(26), smallPaint);
    }

    private void drawSettingsChip(Canvas canvas, boolean connected) {
        fillPaint.setColor(Ui.SURFACE_2);
        canvas.drawRoundRect(chipRect, dp(12), dp(12), fillPaint);
        chipPaint.setColor(connected ? Ui.TEXT : Ui.TEXT_DIM);
        chipPaint.setTextAlign(Paint.Align.LEFT);
        float ty = chipRect.centerY() - (chipPaint.descent() + chipPaint.ascent()) / 2f;
        canvas.drawText("移动盘", chipRect.left + dp(12), ty, chipPaint);
        iconPaint.setColor(Ui.TEXT_DIM);
        iconPaint.setStrokeWidth(dp(1.6f));
        float ax = chipRect.right - dp(14);
        float ay = chipRect.centerY() - dp(1.5f);
        Path chev = new Path();
        chev.moveTo(ax - dp(3.5f), ay - dp(2));
        chev.lineTo(ax, ay + dp(2));
        chev.lineTo(ax + dp(3.5f), ay - dp(2));
        canvas.drawPath(chev, iconPaint);
    }

    private void drawDisc(Canvas canvas, boolean connected) {
        float cx = discRect.centerX();
        float cy = discRect.centerY();
        float r = discRect.width() / 2f;
        fillPaint.setColor(Ui.KEY);
        canvas.drawCircle(cx, cy, r, fillPaint);
        canvas.drawCircle(cx, cy, r, discStroke);
        if (discHat != HAT_NEUTRAL) {
            float center = -90f + discHat * 45f;
            Path sector = new Path();
            sector.moveTo(cx, cy);
            sector.arcTo(new RectF(discRect), center - 22.5f, 45f, false);
            sector.close();
            fillPaint.setColor(blend(Ui.KEY, Ui.ACCENT, 0.30f));
            canvas.drawPath(sector, fillPaint);
        }
        fillPaint.setColor(blend(Ui.KEY, Ui.TEXT, 0.22f));
        for (int i = 0; i < 4; i++) {
            double ang = Math.toRadians(45 + i * 90);
            canvas.drawCircle(cx + (float) Math.cos(ang) * r * 0.86f,
                    cy + (float) Math.sin(ang) * r * 0.86f, dp(1.6f), fillPaint);
        }
        int lit = litDirs(discHat);
        float offset = r * 0.60f;
        float arrow = r * 0.44f;
        drawDiscChevron(canvas, cx, cy - offset, 0, arrow,
                connected ? ((lit & 1) != 0 ? Ui.ACCENT : Ui.TEXT) : Ui.TEXT_DIM);
        drawDiscChevron(canvas, cx + offset, cy, 2, arrow,
                connected ? ((lit & 2) != 0 ? Ui.ACCENT : Ui.TEXT) : Ui.TEXT_DIM);
        drawDiscChevron(canvas, cx, cy + offset, 4, arrow,
                connected ? ((lit & 4) != 0 ? Ui.ACCENT : Ui.TEXT) : Ui.TEXT_DIM);
        drawDiscChevron(canvas, cx - offset, cy, 6, arrow,
                connected ? ((lit & 8) != 0 ? Ui.ACCENT : Ui.TEXT) : Ui.TEXT_DIM);
        fillPaint.setColor(Ui.SURFACE_2);
        canvas.drawCircle(cx, cy, r * 0.15f, fillPaint);
        fillPaint.setColor(Ui.TEXT_DIM);
        canvas.drawCircle(cx, cy, r * 0.055f, fillPaint);
        smallPaint.setTextSize(dp(swTextSize()));
        smallPaint.setColor(discHat == HAT_NEUTRAL || !connected ? Ui.TEXT_DIM : Ui.ACCENT);
        String hint = discHat == HAT_NEUTRAL ? "按住滑动换方向" : "当前：" + DIR_NAMES[discHat];
        if (skinLike()) {
            // The skin paints its own ring; no hint needed.
        } else if (landscapeLayout) {
            // Landscape is short: put the hint under the pad. Above it sits L1, to the right the
            // touch panel, so below the disc is the only free spot.
            smallPaint.setTextAlign(Paint.Align.CENTER);
            Ui.fitText(smallPaint, hint, r * 2.2f, dp(7));
            float hintY = cy + r + dp(14);
            if (hintY > getHeight() - dp(4)) hintY = cy - r - dp(8);
            canvas.drawText(hint, cx, hintY, smallPaint);
        } else {
            smallPaint.setTextAlign(Paint.Align.CENTER);
            Ui.fitText(smallPaint, hint, r * 1.9f, dp(7));
            float hintY = cy + r + dp(16);
            if (hintY > getHeight() - dp(6)) hintY = cy - r - dp(10);
            canvas.drawText(hint, cx, hintY, smallPaint);
        }
    }

    private float swTextSize() {
        return 11f * Math.max(0.85f, Math.min(1.35f, padScale));
    }

    private static int litDirs(int hat) {
        switch (hat) {
            case 0: return 1;
            case 1: return 1 | 2;
            case 2: return 2;
            case 3: return 2 | 4;
            case 4: return 4;
            case 5: return 4 | 8;
            case 6: return 8;
            case 7: return 8 | 1;
            default: return 0;
        }
    }

    /** Analog thumb stick: dark socket, four ticks, knob that follows the thumb 1:1. */
    private void drawPadStick(Canvas canvas, boolean connected) {
        if (discRect.isEmpty()) return;
        float cx = discRect.centerX();
        float cy = discRect.centerY();
        float r = discRect.width() / 2f;
        fillPaint.setColor(Ui.KEY);
        canvas.drawCircle(cx, cy, r, fillPaint);
        canvas.drawCircle(cx, cy, r, discStroke);

        iconPaint.setStyle(Paint.Style.STROKE);
        iconPaint.setStrokeCap(Paint.Cap.ROUND);
        iconPaint.setStrokeWidth(dp(2f));
        iconPaint.setColor(connected ? Ui.TEXT : Ui.TEXT_DIM);
        for (int i = 0; i < 4; i++) {
            double ang = Math.toRadians(45 + i * 90);
            float c = (float) Math.cos(ang);
            float s = (float) Math.sin(ang);
            canvas.drawLine(cx + c * r * 0.74f, cy + s * r * 0.74f,
                    cx + c * r * 0.90f, cy + s * r * 0.90f, iconPaint);
        }
        iconPaint.setStyle(Paint.Style.FILL);

        boolean active = padStickPointer != -1 || lx != 0 || ly != 0;
        float travel = r * 0.52f;
        float kx = cx + travel * (lx / 127f);
        float ky = cy + travel * (ly / 127f);
        fillPaint.setColor(active ? blend(Ui.TEXT, Ui.ACCENT, 0.35f) : Ui.TEXT);
        canvas.drawCircle(kx, ky, r * 0.54f, fillPaint);
        fillPaint.setColor(Ui.TEXT_DIM);
        canvas.drawCircle(cx, cy, r * 0.09f, fillPaint);

        smallPaint.setTextSize(dp(swTextSize()));
        smallPaint.setColor(active ? Ui.ACCENT : Ui.TEXT_DIM);
        String hint;
        if (active && padStickHat != HAT_NEUTRAL) {
            hint = "拖动中：" + DIR_NAMES[padStickHat];
        } else if (active) {
            hint = "拖动中（X/Y 模拟轴）";
        } else {
            hint = padStickHatCompat ? "按住拖动 · 同时发方向键" : "按住拖动 · 摇杆头跟手";
        }
        float hintY = cy + r + dp(16);
        if (hintY > getHeight() - dp(6)) hintY = cy - r - dp(10);
        canvas.drawText(hint, cx, hintY, smallPaint);
    }

    private void drawDiscChevron(Canvas canvas, float cx, float cy, int dir, float size, int color) {
        iconPaint.setColor(color);
        iconPaint.setStrokeWidth(Math.max(dp(2.2f), size * 0.22f));
        Path path = new Path();
        float half = size * 0.5f;
        if (dir == 0) {
            path.moveTo(cx - half, cy + half * 0.45f);
            path.lineTo(cx, cy - half * 0.55f);
            path.lineTo(cx + half, cy + half * 0.45f);
        } else if (dir == 2) {
            path.moveTo(cx - half * 0.45f, cy - half);
            path.lineTo(cx + half * 0.55f, cy);
            path.lineTo(cx - half * 0.45f, cy + half);
        } else if (dir == 4) {
            path.moveTo(cx - half, cy - half * 0.45f);
            path.lineTo(cx, cy + half * 0.55f);
            path.lineTo(cx + half, cy - half * 0.45f);
        } else {
            path.moveTo(cx + half * 0.45f, cy - half);
            path.lineTo(cx - half * 0.55f, cy);
            path.lineTo(cx + half * 0.45f, cy + half);
        }
        canvas.drawPath(path, iconPaint);
    }

    private void drawDpadKey(Canvas canvas, Btn btn, boolean connected) {
        fillPaint.setColor(btn.pressed ? Ui.KEY_PRESSED : btn.fill);
        float corner = btn.rect.width() * 0.30f;
        canvas.drawRoundRect(btn.rect, corner, corner, fillPaint);
        RectF box = new RectF(btn.rect);
        box.inset(btn.rect.width() * 0.26f, btn.rect.height() * 0.26f);
        iconPaint.setColor(connected ? Ui.TEXT : Ui.TEXT_DIM);
        float stroke = Math.min(box.width(), box.height()) * 0.17f;
        iconPaint.setStrokeWidth(stroke);
        float cx = box.centerX();
        float cy = box.centerY();
        float half = Math.min(box.width(), box.height()) * 0.30f;
        Path path = new Path();
        boolean vertical = btn == up || btn == down || btn == cUp || btn == cDown;
        if (vertical) {
            float dir = (btn == up || btn == cUp) ? -1f : 1f;
            path.moveTo(cx - half, cy - dir * half * 0.5f);
            path.lineTo(cx, cy + dir * half * 0.9f);
            path.lineTo(cx + half, cy - dir * half * 0.5f);
        } else {
            float dir = (btn == left || btn == cLeft) ? -1f : 1f;
            path.moveTo(cx - dir * half * 0.5f, cy - half);
            path.lineTo(cx + dir * half * 0.9f, cy);
            path.lineTo(cx - dir * half * 0.5f, cy + half);
        }
        canvas.drawPath(path, iconPaint);
    }

    /** 十字功能键：画得比方向键小一点（它是「额外的」），按下会亮。 */
    private void drawCrossKey(Canvas canvas, Btn btn, boolean connected) {
        if (btn.rect.isEmpty()) return;
        drawDpadKey(canvas, btn, connected);
    }

    /** 「全屏」入口：点一下进入沉浸式手柄页（顶栏与页签收起）。 */
    private void drawFullscreenChip(Canvas canvas, boolean connected) {
        fillPaint.setColor(fsChipPressed ? blend(Ui.SURFACE_2, Ui.ACCENT, 0.30f) : Ui.SURFACE_2);
        canvas.drawRoundRect(fsChipRect, dp(12), dp(12), fillPaint);
        edgePaint.setColor(Ui.ACCENT);
        edgePaint.setStrokeWidth(dp(1.2f));
        edgePaint.setAlpha(150);
        canvas.drawRoundRect(fsChipRect, dp(12), dp(12), edgePaint);
        edgePaint.setAlpha(255);
        chipPaint.setColor(connected ? Ui.ACCENT : Ui.TEXT_DIM);
        chipPaint.setTextAlign(Paint.Align.CENTER);
        Ui.fitText(chipPaint, "全屏", fsChipRect.width() - dp(12), dp(7));
        float ty = fsChipRect.centerY() - (chipPaint.descent() + chipPaint.ascent()) / 2f;
        canvas.drawText("全屏", fsChipRect.centerX(), ty, chipPaint);
    }

    /** 全屏时的「退出全屏」小角标：3 秒后变淡但还能点，避免找不到出口。 */
    private void drawExitChip(Canvas canvas) {
        float w = dp(84);
        float h = dp(27);
        exitChipRect.set(getWidth() - dp(12) - w, dp(10), getWidth() - dp(12), dp(10) + h);
        fillPaint.setColor(exitChipPressed ? blend(Ui.SURFACE_2, Ui.ACCENT, 0.35f) : Ui.SURFACE_2);
        canvas.drawRoundRect(exitChipRect, dp(12), dp(12), fillPaint);
        edgePaint.setColor(Ui.ACCENT);
        edgePaint.setStrokeWidth(dp(1.3f));
        edgePaint.setAlpha(exitChipPressed ? 255 : 150);
        canvas.drawRoundRect(exitChipRect, dp(12), dp(12), edgePaint);
        edgePaint.setAlpha(255);
        chipPaint.setColor(Ui.ACCENT);
        chipPaint.setTextAlign(Paint.Align.CENTER);
        Ui.fitText(chipPaint, "退出全屏", exitChipRect.width() - dp(12), dp(7));
        float ty = exitChipRect.centerY() - (chipPaint.descent() + chipPaint.ascent()) / 2f;
        canvas.drawText("退出全屏", exitChipRect.centerX(), ty, chipPaint);
    }

    /** 进入 / 退出全屏（沉浸式手柄）；MainActivity 通过 listener 收起顶栏与页签。 */
    void restoreFullscreen() { fullscreen = true; }

    public void setFullscreen(boolean on) {
        if (fullscreen == on) return;
        releaseAll();
        fullscreen = on;
        exitChipPressed = false;
        if (!on) exitChipRect.setEmpty();
        if (fullscreenListener != null) fullscreenListener.onGamepadFullscreen(on);
        invalidate();
    }

    public boolean isFullscreen() {
        return fullscreen;
    }

    public void setFullscreenListener(FullscreenListener l) {
        fullscreenListener = l;
    }

    /** 十字功能键开关（prefs: gp_cross）。 */
    public void setCrossOn(boolean on) {
        crossOn = on;
        prefs.edit().putBoolean("gp_cross", on).apply();
        resetInput();
        invalidate();
    }

    public boolean crossOn() {
        return crossOn;
    }

    private void drawFace(Canvas canvas, Btn btn, boolean connected) {
        fillPaint.setColor(btn.pressed ? blend(btn.fill, 0xFFFFFFFF, 0.22f) : btn.fill);
        canvas.drawCircle(btn.rect.centerX(), btn.rect.centerY(), btn.radius, fillPaint);
        labelPaint.setColor(connected ? btn.labelColor : Ui.TEXT_DIM);
        labelPaint.setTextSize(btn.radius * 0.62f);
        Ui.fitText(labelPaint, btn.label, btn.radius * 1.5f, dp(7));
        Ui.textCenter(canvas, btn.label, btn.rect.centerX(), btn.rect.centerY(), labelPaint);
    }

    private void drawPill(Canvas canvas, Btn btn, boolean connected) {
        if (btn.rect.isEmpty()) return;
        fillPaint.setColor(btn.pressed ? Ui.KEY_PRESSED : btn.fill);
        float radius = Math.min(btn.rect.height() / 2f, dp(16));
        canvas.drawRoundRect(btn.rect, radius, radius, fillPaint);
        smallPaint.setTextAlign(Paint.Align.CENTER);
        smallPaint.setTextSize(btn.rect.height() * 0.40f);
        smallPaint.setColor(connected ? Ui.TEXT : Ui.TEXT_DIM);
        Ui.fitText(smallPaint, btn.label, btn.rect.width() - dp(10), dp(6));
        Ui.textCenter(canvas, btn.label, btn.rect.centerX(), btn.rect.centerY(), smallPaint);
    }

    private static int blend(int base, int over, float f) {
        int br = (base >> 16) & 0xFF, bg = (base >> 8) & 0xFF, bb = base & 0xFF;
        int or = (over >> 16) & 0xFF, og = (over >> 8) & 0xFF, ob = over & 0xFF;
        int r = Math.round(br + (or - br) * f);
        int g = Math.round(bg + (og - bg) * f);
        int b = Math.round(bb + (ob - bb) * f);
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }


    private static void center(RectF box, float x, float y, float half, float d) {
        box.set((x-half)*d,(y-half)*d,(x+half)*d,(y+half)*d);
    }

    private void layoutXbox(float width, float height, float d) {
        float w = width/d, h = height/d;
        XboxLayout g = xbox;
        g.arrange(w,h,padScale,btnScale);
        if (bodyRect.width() != width || bodyRect.height() != height || finish == null) {
            bodyRect.set(0,0,width,height);
            backdrop = new android.graphics.LinearGradient(0,0,0,height,0xff24262b,0xff101115,android.graphics.Shader.TileMode.CLAMP);
            finish = new android.graphics.LinearGradient(0,-1,0,1,0xff414349,0xff191a1f,android.graphics.Shader.TileMode.CLAMP);
            grip = new android.graphics.RadialGradient(0,-.22f,1.25f,0xff131519,0xff44464b,android.graphics.Shader.TileMode.CLAMP);
        }
        for (Btn btn : all) btn.rect.setEmpty();
        discRect.setEmpty();
        touchChipRect.setEmpty(); tpChipRect.setEmpty();
        fsChipRect.setEmpty(); exitChipRect.setEmpty();
        float t = g.top, end = t+g.row, edge = w*.035f, sw = g.shoulder;
        l2.rect.set(edge*d,t*d,(edge+sw)*d,end*d);
        l1.rect.set((edge+sw+7)*d,t*d,(edge+2*sw+7)*d,end*d);
        r2.rect.set((w-edge-sw)*d,t*d,(w-edge)*d,end*d);
        r1.rect.set((w-edge-2*sw-7)*d,t*d,(w-edge-sw-7)*d,end*d);
        chipRect.set((w/2-42)*d,t*d,(w/2+42)*d,end*d);
        select.rect.set((w/2-g.menu-7)*d,(end+6)*d,(w/2-7)*d,(end+6+g.row)*d);
        start.rect.set((w/2+7)*d,(end+6)*d,(w/2+g.menu+7)*d,(end+6+g.row)*d);

        center(stickLRect,g.lx,g.ly,g.stick,d);
        center(stickRRect,g.rx,g.ry,g.stick,d);
        stickLZone.set(stickLRect); stickRZone.set(stickRRect);
        if (crossOn) {
            crossCx = g.dx*d; crossCy = g.dy*d;
            crossArm = crossThick = g.cell*d;
            center(cUp.rect,g.dx,g.dy-g.cell,g.cell/2,d);
            center(cDown.rect,g.dx,g.dy+g.cell,g.cell/2,d);
            center(cLeft.rect,g.dx-g.cell,g.dy,g.cell/2,d);
            center(cRight.rect,g.dx+g.cell,g.dy,g.cell/2,d);
        }
        faceCx = g.fx*d; faceCy = g.fy*d; faceRingR = (g.face+g.reach)*d;
        center(x.rect,g.fx-g.reach,g.fy,g.face,d);
        center(y.rect,g.fx,g.fy-g.reach,g.face,d);
        center(b.rect,g.fx+g.reach,g.fy,g.face,d);
        center(a.rect,g.fx,g.fy+g.reach,g.face,d);
        x.radius = y.radius = a.radius = b.radius = g.face*d;
    }

    private void xboxStick(Canvas c, RectF area, int horizontal, int vertical) {
        float r = area.width()/2;
        c.save();
        c.translate(area.centerX(),area.centerY());
        c.scale(r,r);
        satin.setColor(0xff797b82);
        c.drawCircle(0,0,1,satin);
        satin.setColor(0xff0e0f12);
        c.drawCircle(0,0,.986f,satin);
        satin.setStrokeWidth(.022f);
        for (int i=0; i<8; i++) {
            satin.setColor(i%2==0 ? 0xffff8529 : 0xff84858d);
            c.drawLine(0,-.96f,0,i%2==0 ? -.86f : -.91f,satin);
            c.rotate(45);
        }
        c.translate(horizontal*.29f/127,vertical*.29f/127);
        satin.setColor(0xff06070a);
        c.drawCircle(0,.047f,.76f,satin);
        satin.setColor(0xffa2a4aa);
        c.drawCircle(0,0,.74f,satin);
        satin.setShader(finish);
        c.drawCircle(0,0,.72f,satin);
        satin.setShader(null);
        if (!fastMode) {
            satin.setColor(0x759c9ea6);
            for (int i=0; i<80; i++) {
                c.drawLine(-.018f,-.70f,.018f,-.61f,satin);
                c.rotate(4.5f);
            }
        }
        satin.setShader(grip);
        c.drawCircle(0,0,.59f,satin);
        satin.setShader(null);
        c.restore();
    }

    private void xboxKey(Canvas c, Btn btn) {
        RectF box = btn.rect;
        boolean face = btn.kind == KIND_FACE;
        float hw = box.width()/2, hh = box.height()/2;
        float rad = face ? 1 : .32f;
        c.save();
        c.translate(box.centerX(),box.centerY() + (btn.pressed ? hh*.065f : 0));
        c.scale(hw,hh);
        satin.setColor(0xff08090b);
        c.drawRoundRect(-1,-.99f,1,1.07f,rad,rad,satin);
        satin.setColor(btn.pressed ? 0xffff9a50 : 0xff909197);
        c.drawRoundRect(-.98f,-.96f,.98f,.96f,rad,rad,satin);
        satin.setColor(0xff131519);
        if (!btn.pressed) satin.setShader(finish);
        c.drawRoundRect(-.96f,-.91f,.96f,.96f,rad,rad,satin);
        satin.setShader(null);
        c.restore();
        satin.setTextAlign(Paint.Align.CENTER);
        satin.setFakeBoldText(face);
        satin.setColor(!face ? 0xfff0f1f6 : btn == x ? 0xff50b5ff : btn == y ? 0xffffcd44
                : btn == a ? 0xff73d779 : 0xffff595a);
        satin.setTextSize(face ? hh*.92f : Math.min(hh*.74f,hw*3f/btn.label.length()));
        Ui.textCenter(c,btn.label,box.centerX(),box.centerY() + (btn.pressed ? hh*.065f : 0),satin);
    }

    private void drawXbox(Canvas c, boolean connected) {
        satin.setShader(backdrop);
        c.drawRect(bodyRect,satin);
        satin.setShader(null);
        for (Btn btn : all) if (!btn.rect.isEmpty() && btn.kind != KIND_CROSS) xboxKey(c,btn);
        xboxStick(c,stickLRect,lx,ly);
        xboxStick(c,stickRRect,rx,ry);
        if (crossOn) drawCrossPlate(c,connected);
        float cx = chipRect.centerX(), cy = chipRect.centerY(), u = chipRect.height()/48;
        c.save();
        c.translate(cx,cy); c.scale(u,u);
        satin.setStrokeWidth(1);
        for (int i=0; i<12; i++) {
            satin.setColor(i==5 ? 0xffff842b : 0xff65676d);
            float n = 52+i*6;
            c.drawLine(n,-2,n,2,satin); c.drawLine(-n,-2,-n,2,satin);
        }
        bodyPath.rewind();
        bodyPath.moveTo(-23,-12); bodyPath.lineTo(-1,4); bodyPath.lineTo(-14,1);
        bodyPath.lineTo(-17,11); bodyPath.close();
        satin.setColor(0xffff7c21);
        c.drawPath(bodyPath,satin);
        satin.setColor(0xffeeeeee);
        for (int i=0;i<3;i++) c.drawCircle(7+i*7,0,1.8f,satin);
        c.restore();
        drawTouchpadOverlay(c,connected);
    }

    private void xboxMenu() {
        releaseAll();
        new android.app.AlertDialog.Builder(getContext())
                .setItems(new String[]{fullscreen ? "退出全屏" : "进入全屏", "手柄设置", "按键映射",
                        tpOpen ? "关闭触控板" : "打开触控板"}, (dialog,i) -> {
                    if (i == 0) setFullscreen(!fullscreen);
                    else if (i == 1) showSettingsDialog();
                    else if (i == 2) showMappingDialog();
                    else setTouchpadOpen(!tpOpen);
                }).show();
    }

    /** The cross d-pad is one connected plate; each arm is still its own button. */
    private void drawCrossPlate(Canvas canvas, boolean connected) {
        float thick = crossThick;
        float cx = crossCx;
        float cy = crossCy;
        float h = thick / 2f;
        float a = crossArm + h;

        // 12-point plus outline (clockwise from the top-left of the upper arm)
        crossPath.reset();
        crossPath.moveTo(cx - h, cy - a);
        crossPath.lineTo(cx + h, cy - a);
        crossPath.lineTo(cx + h, cy - h);
        crossPath.lineTo(cx + a, cy - h);
        crossPath.lineTo(cx + a, cy + h);
        crossPath.lineTo(cx + h, cy + h);
        crossPath.lineTo(cx + h, cy + a);
        crossPath.lineTo(cx - h, cy + a);
        crossPath.lineTo(cx - h, cy + h);
        crossPath.lineTo(cx - a, cy + h);
        crossPath.lineTo(cx - a, cy - h);
        crossPath.lineTo(cx - h, cy - h);
        crossPath.close();

        fillPaint.setColor(connected ? 0xff35363b : 0xff2d2e33);
        if (crossCorner == null || crossCornerSize != thick) {
            crossCornerSize = thick;
            crossCorner = new android.graphics.CornerPathEffect(thick * .15f);
        }
        fillPaint.setPathEffect(crossCorner);
        edgePaint.setPathEffect(crossCorner);
        canvas.drawPath(crossPath, fillPaint);
        fillPaint.setPathEffect(null);

        // highlight the pressed arm (a filled arm rect, clipped visually by the arm itself)
        for (Btn btn : arms) {
            if (!btn.pressed) continue;
            fillPaint.setColor(blend(0xFF272C35, Ui.ACCENT, 0.55f));
            canvas.drawRect(btn.rect.left, btn.rect.top, btn.rect.right, btn.rect.bottom, fillPaint);
        }

        // faint seams that hint at the four independent arms
        if (edgePaint != null) {
            edgePaint.setStyle(Paint.Style.STROKE);
            edgePaint.setStrokeWidth(dp(0.9f));
            edgePaint.setColor(0x2AFFFFFF);
            canvas.drawLine(cx - h, cy - h, cx + h, cy - h, edgePaint);
            canvas.drawLine(cx - h, cy + h, cx + h, cy + h, edgePaint);
            canvas.drawLine(cx - h, cy - h, cx - h, cy + h, edgePaint);
            canvas.drawLine(cx + h, cy - h, cx + h, cy + h, edgePaint);
            // outline of the whole plate
            edgePaint.setStrokeWidth(dp(1.0f));
            edgePaint.setColor(0xff898b91);
            canvas.drawPath(crossPath, edgePaint);
            edgePaint.setPathEffect(null);
            edgePaint.setStyle(Paint.Style.FILL);
        }

        // centre pivot
        fillPaint.setColor(0xFF151920);
        canvas.drawCircle(cx, cy, thick * 0.17f, fillPaint);

        // chevrons on each arm
        float ch = thick * 0.16f;
        drawChevron(canvas, cx, cy - crossArm, ch, -1f);
        drawChevron(canvas, cx, cy + crossArm, ch, 1f);
        drawChevronSide(canvas, cx - crossArm, cy, ch, -1f);
        drawChevronSide(canvas, cx + crossArm, cy, ch, 1f);
    }

    private void drawChevron(Canvas canvas, float cx, float cy, float half, float dir) {
        arrowPath.reset();
        arrowPath.moveTo(cx - half, cy - dir * half * 0.45f);
        arrowPath.lineTo(cx, cy + dir * half * 0.55f);
        arrowPath.lineTo(cx + half, cy - dir * half * 0.45f);
        edgePaint.setStyle(Paint.Style.STROKE);
        edgePaint.setStrokeWidth(dp(1.7f));
        edgePaint.setColor(0xFFE2E7F0);
        canvas.drawPath(arrowPath, edgePaint);
        edgePaint.setStyle(Paint.Style.FILL);
    }

    private void drawChevronSide(Canvas canvas, float cx, float cy, float half, float dir) {
        arrowPath.reset();
        arrowPath.moveTo(cx - dir * half * 0.45f, cy - half);
        arrowPath.lineTo(cx + dir * half * 0.55f, cy);
        arrowPath.lineTo(cx - dir * half * 0.45f, cy + half);
        edgePaint.setStyle(Paint.Style.STROKE);
        edgePaint.setStrokeWidth(dp(1.7f));
        edgePaint.setColor(0xFFE2E7F0);
        canvas.drawPath(arrowPath, edgePaint);
        edgePaint.setStyle(Paint.Style.FILL);
    }

    private Btn hit(float x, float y) {
        // Slightly enlarged hit zones: a fast tap often lands a few dp off the drawn key, and
        // making the user aim exactly costs more perceived responsiveness than the rare mis-hit.
        final float slop = xboxActive ? 0 : dp(6f);
        for (Btn btn : all) {
            if (btn.rect.isEmpty()) continue;
            if (xboxActive && btn.kind != KIND_FACE) {
                if (btn.rect.contains(x,y)) return btn;
                continue;
            }
            if (btn.kind == KIND_DPAD && padType != PAD_BUTTONS) continue;
            if (btn.kind == KIND_FACE) {
                float dx = x - btn.rect.centerX();
                float dy = y - btn.rect.centerY();
                float limit = xboxActive ? btn.radius : btn.radius * 1.06f + slop;
                if (dx * dx + dy * dy <= limit * limit) return btn;
            } else if (x >= btn.rect.left - slop && x <= btn.rect.right + slop
                    && y >= btn.rect.top - slop && y <= btn.rect.bottom + slop) {
                return btn;
            }
        }
        return null;
    }

    // ----------------------------------------------------------------- touch

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        int action = e.getActionMasked();
        if (editing) return handleEditTouch(e);
        if (action == MotionEvent.ACTION_DOWN) {
            if (xboxActive && chipRect.contains(e.getX(),e.getY())) {
                xboxMenu();
                return true;
            }
            if (fullscreen) {
                if (exitChipRect.contains(e.getX(), e.getY())) {
                    exitChipPressed = true;
                    buzz(8);
                    invalidate();
                    return true;
                }
            }
            if (!fullscreen && chipRect.contains(e.getX(), e.getY())) {
                buzz(10);
                showSettingsDialog();
                return true;
            }
            if (touchChipRect.contains(e.getX(), e.getY())) {
                buzz(10);
                touchChipPressed = true;
                invalidate();
                return true;
            }
            if (fsChipRect.contains(e.getX(), e.getY())) {
                fsChipPressed = true;
                buzz(8);
                invalidate();
                return true;
            }
            if (tpChipRect.contains(e.getX(), e.getY())) {
                buzz(10);
                tpChipPressed = true;
                invalidate();
                return true;
            }
            // The in-page touch pad is a real, visible panel: it owns every touch inside it, even
            // when a freely moved key happens to sit underneath. Without this the pad would fire
            // the key below it, and holding there would arm the layout editor by accident.
            if (!tpOpen && touchMode == TOUCH_PANEL && inTouchArea(e.getX(), e.getY())) {
                removeCallbacks(editPress);
                blankPressed = false;
                startTouchPad(e, e.getActionIndex());
                return true;
            }
            if (!xboxActive && !tpOpen && touchMode == TOUCH_OFF && !inTouchArea(e.getX(), e.getY())
                    && hit(e.getX(), e.getY()) == null) {
                // Long-press empty space to jump straight into the layout editor.
                blankPressed = true;
                removeCallbacks(editPress);
                postDelayed(editPress, EDIT_PRESS_MS);
            }
            if (tpOpen && !tpPanelRect.isEmpty() && tpMode != TP_PAD && e.getPointerCount() == 1
                    && !tpPanelRect.contains(e.getX(), e.getY())) {
                // Tapping outside the pad closes it (same as the keyboard page overlay). The tap is
                // swallowed on purpose: otherwise the game key underneath would fire by accident.
                setTouchpadOpen(false);
                return true;
            }
        }
        if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_POINTER_DOWN) {
            int index = e.getActionIndex();
            float x = e.getX(index);
            float y = e.getY(index);
            if (tpOpen && !tpPanelRect.isEmpty() && e.getPointerCount() == 1) {
                if (tpHandleRect.contains(x, y)) {
                    // Long press to grab the grip, then slide left/right; the node is saved on release.
                    holdPressed = true;
                    holdDragging = false;
                    holdDownX = x;
                    holdStartOffsetDp = tpOffsetDp;
                    removeCallbacks(holdLongPress);
                    postDelayed(holdLongPress, HOLD_LONG_PRESS_MS);
                    return true;
                }
                for (int i = 0; i < 3; i++) {
                    if (tpNavRects[i].contains(x, y)) {
                        navPressed = i;
                        buzz(8);
                        invalidate();
                        return true;
                    }
                }
                if (!tpScrollRect.isEmpty() && tpScrollRect.contains(x, y)) {
                    // Upper half scrolls up, lower half scrolls down; holding repeats.
                    startTpScroll(y < tpScrollRect.centerY() ? 1 : -1);
                    return true;
                }
            }
            if (tpOpen && tpPanelRect.contains(x, y) && tpMode != TP_PAD) {
                // Overlay wins over whatever sits underneath it (it can overlap ABXY at high sizes).
                // A second finger must fall through to the TP_PAD branch below, otherwise the two-finger
                // tap (right click) and two-finger scroll would restart on the new pointer.
                startTouchPad(e, index);
                return true;
            }
            // A key drawn under the finger always wins, even when a stick's grab zone reaches over it.
            // Before this the stick zone (ring * 1.45) could swallow the whole R1/L1 pill, which made
            // the shoulder buttons look broken ("有时用不了").
            Btn btn = hit(x, y);
            if (btn != null) {
                pointers.put(e.getPointerId(index), btn);
                if (!btn.pressed) {
                    btn.pressed = true;
                    btn.releasePending = false;
                    btn.downAt = SystemClock.uptimeMillis();
                    applyPress(btn);
                    // Report first: haptics/drawing cost 2-5 ms and used to delay the key itself.
                    send();
                    invalidate();
                    buzz(10);
                }
                return true;
            }
            if (xboxActive || skinLike()) {
                if (stickLPointer == -1 && (stickLZone.contains(x, y) || stickLRect.contains(x, y))) {
                    stickLPointer = e.getPointerId(index);
                    updateStick(true, x, y);
                    return true;
                }
                if (stickRPointer == -1 && (stickRZone.contains(x, y) || stickRRect.contains(x, y))) {
                    stickRPointer = e.getPointerId(index);
                    updateStick(false, x, y);
                    return true;
                }
            }
            if (padType == PAD_STICK && padStickPointer == -1 && inDisc(x, y)) {
                padStickPointer = e.getPointerId(index);
                updatePadStick(x, y);
                return true;
            }
            if (padType == PAD_DISC && inDisc(x, y)) {
                discPointer = e.getPointerId(index);
                updateDisc(x, y);
                return true;
            }
            // Nothing else grabbed this finger: it belongs to the touch pad.
            if (tpMode == TP_PAD) {
                tpMaxPointers = Math.max(tpMaxPointers, e.getPointerCount());
                if (tpMaxPointers >= 2) {
                    tpLastScrollY = averageY(e);
                    tpScrollAcc = 0f;
                }
                return true;
            }
            if (touchMode != TOUCH_OFF && inTouchArea(x, y)) {
                startTouchPad(e, index);
                return true;
            }
            return true;
        }
        if (action == MotionEvent.ACTION_MOVE) {
            if (holdPressed && holdDragging) {
                tpOffsetDp = holdStartOffsetDp + (e.getX() - holdDownX) / dp(1f);
                invalidate();
                return true;
            }
            // The in-page touch pad only owns its own pointer: other fingers must keep feeding the
            // sticks and buttons, otherwise a stray finger freezes the joystick mid-game.
            if (tpMode == TP_PAD) {
                handleTouchPadMove(e);
            }
            if (blankPressed) {
                removeCallbacks(editPress);
                blankPressed = false;
            }
            if (stickLPointer != -1) {
                int idx = e.findPointerIndex(stickLPointer);
                if (idx >= 0) updateStick(true, e.getX(idx), e.getY(idx));
                else resetStick(true);
            }
            if (stickRPointer != -1) {
                int idx = e.findPointerIndex(stickRPointer);
                if (idx >= 0) updateStick(false, e.getX(idx), e.getY(idx));
                else resetStick(false);
            }
            if (padStickPointer != -1) {
                int idx = e.findPointerIndex(padStickPointer);
                if (idx >= 0) updatePadStick(e.getX(idx), e.getY(idx));
                else resetPadStick();
            }
            if (discPointer != -1) {
                int idx = e.findPointerIndex(discPointer);
                if (idx >= 0) updateDisc(e.getX(idx), e.getY(idx));
            }
            return true;
        }
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_POINTER_UP) {
            int pointerId = e.getPointerId(e.getActionIndex());
            if (fullscreen && exitChipPressed && action == MotionEvent.ACTION_UP) {
                exitChipPressed = false;
                buzz(10);
                setFullscreen(false);
                return true;
            }
            if (fullscreen && !xboxActive) {
                // 全屏：抬手时如果落在空白处（没按任何键）就退出，符合「再点一下就退出」的直觉。
                boolean onKey = hit(e.getX(), e.getY()) != null
                        || inDisc(e.getX(), e.getY()) || inTouchArea(e.getX(), e.getY())
                        || exitChipRect.contains(e.getX(), e.getY());
                if (!onKey && action == MotionEvent.ACTION_UP) {
                    setFullscreen(false);
                    buzz(10);
                    return true;
                }
            }
            if (fsChipPressed && action == MotionEvent.ACTION_UP) {
                fsChipPressed = false;
                setTouchpadOpen(false);
                setFullscreen(true);
                buzz(10);
                return true;
            }
            if (fsChipPressed) {
                fsChipPressed = false;
                invalidate();
            }
            if (tpChipPressed && action == MotionEvent.ACTION_UP) {
                tpChipPressed = false;
                setTouchpadOpen(!tpOpen);
                buzz(10);
                return true;
            }
            if (holdPressed && action == MotionEvent.ACTION_UP) {
                removeCallbacks(holdLongPress);
                boolean dragged = holdDragging;
                holdPressed = false;
                holdDragging = false;
                if (dragged) {
                    prefs.edit().putFloat("gp_tp_offset", tpOffsetDp).apply();
                    buzz(10);
                }
                invalidate();
                return true;
            }
            if (tpScrollPressed != 0 && action == MotionEvent.ACTION_UP) {
                stopTpScroll();
                return true;
            }
            if (navPressed >= 0 && action == MotionEvent.ACTION_UP) {
                int which = navPressed;
                navPressed = -1;
                performNav(which);
                invalidate();
                return true;
            }
            if (touchChipPressed && action == MotionEvent.ACTION_UP) {
                touchChipPressed = false;
                cycleTouchMode();
                buzz(10);
                return true;
            }
            if (tpMode == TP_PAD && pointerId == tpPointerId) {
                finishTouchPad();
                return true;
            }
            if (tpMode == TP_PAD && pointerId != stickLPointer && pointerId != stickRPointer
                    && pointerId != padStickPointer && pointerId != discPointer && !pointers.containsKey(pointerId)) {
                // A secondary finger lifted; keep tracking the primary one.
                tpMaxPointers = Math.max(1, e.getPointerCount() - 1);
                tpLastScrollY = averageY(e);
                return true;
            }
            if (pointerId == padStickPointer) {
                padStickPointer = -1;
                padStickHat = HAT_NEUTRAL;
                lx = 0;
                ly = 0;
                send();
                invalidate();
                return true;
            }
            if (padType == PAD_DISC && pointerId == discPointer) {
                discPointer = -1;
                setDiscHat(HAT_NEUTRAL);
                invalidate();
                return true;
            }
            removeCallbacks(editPress);
            blankPressed = false;
            if (pointerId == stickLPointer) {
                stickLPointer = -1;
                lx = 0;
                ly = 0;
                send();
                invalidate();
                return true;
            }
            if (pointerId == stickRPointer) {
                stickRPointer = -1;
                rx = 0;
                ry = 0;
                send();
                invalidate();
                return true;
            }
            Btn btn = pointers.remove(pointerId);
            if (btn != null && countPointers(btn) == 0) {
                long held = SystemClock.uptimeMillis() - btn.downAt;
                if (held < MIN_HOLD_MS && !btn.releasePending) {
                    btn.releasePending = true;
                    postDelayed(() -> releaseBtn(btn), Math.max(1L, MIN_HOLD_MS - held));
                } else if (!btn.releasePending) {
                    releaseBtn(btn);
                }
            }
            return true;
        }
        if (action == MotionEvent.ACTION_CANCEL) {
            pointers.clear();
            mask = 0;
            dirMask = 0;
            if (mouseMask != 0) {
                mouseMask = 0;
                if (hid != null) hid.mouseButtons(0);
            }
            keyBtn = null;
            consumerBtn = null;
            if (hid != null) {
                hid.keyboardRelease();
                hid.consumerUp();
            }
            for (Btn btn : all) btn.pressed = false;
            if (discPointer != -1) {
                discPointer = -1;
                setDiscHat(HAT_NEUTRAL);
            }
            resetTouchPad();
            touchChipPressed = false;
            tpChipPressed = false;
            navPressed = -1;
            stopTpScroll();
            removeCallbacks(holdLongPress);
            removeCallbacks(editPress);
            blankPressed = false;
            holdPressed = false;
            holdDragging = false;
            stickLPointer = -1;
            stickRPointer = -1;
            lx = 0;
            ly = 0;
            rx = 0;
            ry = 0;
            invalidate();
            send();
            return true;
        }
        return true;
    }

    // -------------------------------------------------------------- touch pad

    // ------------------------------------------------------- touch pad overlay

    /** Opens / closes the floating touch pad overlay (remembered per session, not persisted). */
    public void setTouchpadOpen(boolean open) {
        if (tpOpen == open) return;
        tpOpen = open;
        navPressed = -1;
        stopTpScroll();
        holdPressed = false;
        holdDragging = false;
        removeCallbacks(holdLongPress);
        removeCallbacks(editPress);
        blankPressed = false;
        resetTouchPad();
        layout();
        invalidate();
    }

    public boolean isTouchpadOpen() {
        return tpOpen;
    }

    /** Horizontal offset of the overlay in dp; positive moves it further away from the right edge. */
    public void setTouchpadOffsetDp(float dpOffset) {
        tpOffsetDp = dpOffset;
        layout();
        invalidate();
    }

    private void startTpScroll(int dir) {
        tpScrollPressed = dir;
        buzz(10);
        if (hid != null) hid.mouseWheel(dir);
        removeCallbacks(tpScrollRepeat);
        postDelayed(tpScrollRepeat, 220);
        invalidate();
    }

    private void stopTpScroll() {
        if (tpScrollPressed == 0) {
            removeCallbacks(tpScrollRepeat);
            return;
        }
        tpScrollPressed = 0;
        removeCallbacks(tpScrollRepeat);
        invalidate();
    }

    private void performNav(int which) {
        if (hid == null) {
            buzz(10);
            return;
        }
        buzz(10);
        if (which == 0) {
            hid.tapConsumer(HidConstants.CONSUMER_AC_BACK);
        } else if (which == 1) {
            hid.tapConsumer(HidConstants.CONSUMER_AC_HOME);
        } else {
            hid.tapCombo(HidConstants.MOD_LEFT_GUI, HidConstants.KEY_TAB);
        }
    }

    private boolean inTouchArea(float x, float y) {
        // The sticks own their whole grab circle; falling through to the touch pad here is what made
        // a slightly-off thumb move the pointer instead of the right stick.
        if ((xboxActive || skinLike())
                && (stickLZone.contains(x, y) || stickRZone.contains(x, y))) {
            return false;
        }
        if (touchMode == TOUCH_PANEL) return touchRect.contains(x, y);
        // Full mode: every empty pixel, but keep a palm guard along the screen edge.
        float guard = dp(10);
        return x > guard && y > guard && x < getWidth() - guard && y < getHeight() - guard;
    }

    private void startTouchPad(MotionEvent e, int index) {
        removeCallbacks(editPress);
        blankPressed = false;
        tpMode = TP_PAD;
        tpPointerId = e.getPointerId(index);
        tpDownX = e.getX(index);
        tpDownY = e.getY(index);
        tpLastX = tpDownX;
        tpLastY = tpDownY;
        tpDownTime = System.currentTimeMillis();
        tpMoved = false;
        tpScrolled = false;
        tpMaxPointers = e.getPointerCount();
        tpAccumX = 0f;
        tpAccumY = 0f;
        tpScrollAcc = 0f;
        tpLastScrollY = averageY(e);
        invalidate();
    }

    private void handleTouchPadMove(MotionEvent e) {
        int idx = e.findPointerIndex(tpPointerId);
        if (idx < 0) return;
        if (e.getPointerCount() >= 2) {
            float y = averageY(e);
            float dy = y - tpLastScrollY;
            tpLastScrollY = y;
            tpScrollAcc += dy;
            float step = PointerSettings.scrollStepPx(getContext(), 20f);
            int steps = (int) (tpScrollAcc / step);
            if (steps != 0) {
                tpScrollAcc -= steps * step;
                tpScrolled = true;
                if (hid != null) hid.mouseWheel(steps);
            }
            return;
        }
        tpMaxPointers = Math.max(tpMaxPointers, 1);
        // Replay every sample the system batched into this event: using only the last point makes
        // fast flicks undershoot (the in-between movement is simply lost).
        float px = tpLastX;
        float py = tpLastY;
        int hist = e.getHistorySize();
        for (int i = 0; i < hist; i++) {
            float hx = e.getHistoricalX(idx, i);
            float hy = e.getHistoricalY(idx, i);
            float gain = PointerSettings.gain(getContext(), hx - px, hy - py);
            tpAccumX += (hx - px) * gain;
            tpAccumY += (hy - py) * gain;
            px = hx;
            py = hy;
        }
        float x = e.getX(idx);
        float y = e.getY(idx);
        float gain = PointerSettings.gain(getContext(), x - px, y - py);
        tpAccumX += (x - px) * gain;
        tpAccumY += (y - py) * gain;
        tpLastX = x;
        tpLastY = y;
        int dx = (int) tpAccumX;
        int dy = (int) tpAccumY;
        if (dx != 0 || dy != 0) {
            tpAccumX -= dx;
            tpAccumY -= dy;
            if (hid != null) hid.mouseMove(dx, dy, e.getEventTime());
        }
        float movedX = Math.abs(x - tpDownX);
        float movedY = Math.abs(y - tpDownY);
        if (!tpMoved && (movedX > dp(6) || movedY > dp(6))) tpMoved = true;
    }

    private void finishTouchPad() {
        long held = System.currentTimeMillis() - tpDownTime;
        if (!tpMoved && !tpScrolled && held < TAP_MAX_MS && !touchMoveOnly && hid != null) {
            buzz(16);
            hid.mouseClick(tpMaxPointers >= 2 ? MOUSE_RIGHT : MOUSE_LEFT);
        }
        resetTouchPad();
        tpPointerId = -1;
        invalidate();
    }

    private float averageY(MotionEvent e) {
        float sum = 0f;
        int n = e.getPointerCount();
        for (int i = 0; i < n; i++) sum += e.getY(i);
        return n == 0 ? 0f : sum / n;
    }

    private boolean inDisc(float x, float y) {
        if (discRect.isEmpty()) return false;
        float dx = x - discRect.centerX();
        float dy = y - discRect.centerY();
        float r = discRect.width() / 2f;
        return dx * dx + dy * dy <= (r * 1.08f) * (r * 1.08f);
    }

    private void updateDisc(float x, float y) {
        float dx = x - discRect.centerX();
        float dy = y - discRect.centerY();
        float r = discRect.width() / 2f;
        if (Math.hypot(dx, dy) < r * 0.25f) {
            setDiscHat(HAT_NEUTRAL);
            invalidate();
            return;
        }
        double deg = Math.toDegrees(Math.atan2(dy, dx));
        int hat = (int) Math.round((deg + 90.0) / 45.0) % 8;
        if (hat < 0) hat += 8;
        if (hat != discHat) {
            setDiscHat(hat);
            buzz(10);
            invalidate();
        }
    }

    private void setDiscHat(int hat) {
        discHat = hat;
        if (hid != null) hid.sendGamepadWithHat(mask, hat);
    }

    private int countPointers(Btn btn) {
        int n = 0;
        for (Btn b : pointers.values()) {
            if (b == btn) n++;
        }
        return n;
    }

    private void send() {
        if (hid == null) return;
        int hat = padType == PAD_DISC ? discHat
                : (padType == PAD_STICK ? padStickHat : hatFromMask(dirMask));
        int out = mask;
        if (PointerSettings.ltCompat()) {
            // Hosts/games that only map BTN_TL / BTN_TR ignore the trigger buttons 9 and 10.
            if ((mask & HidConstants.GP_L2) != 0) out |= HidConstants.GP_L1;
            if ((mask & HidConstants.GP_R2) != 0) out |= HidConstants.GP_R1;
        }
        hid.sendGamepadFull(out, hat, lx, ly, rx, ry);
    }

    /** Hat value for the four d-pad bits (same encoding the HID manager uses). */
    private static int hatFromMask(int buttons) {
        int dx = 0;
        int dy = 0;
        if ((buttons & HidConstants.GP_RIGHT) != 0) dx += 1;
        if ((buttons & HidConstants.GP_LEFT) != 0) dx -= 1;
        if ((buttons & HidConstants.GP_DOWN) != 0) dy += 1;
        if ((buttons & HidConstants.GP_UP) != 0) dy -= 1;
        if (dx == 0 && dy == 0) return HAT_NEUTRAL;
        if (dx == 0) return dy > 0 ? 4 : 0;
        if (dy == 0) return dx > 0 ? 2 : 6;
        if (dx > 0) return dy < 0 ? 1 : 3;
        return dy > 0 ? 5 : 7;
    }


    // --------------------------------------------------------------- mapping

    /** Applies the per-key mapping of one physical key press (gamepad / keyboard / mouse / media). */
    private void applyPress(Btn btn) {
        GamepadMap.Target t = GamepadMap.target(btn.bit);
        if (t.type == GamepadMap.T_GAME) {
            if (GamepadMap.isDirection(t)) dirMask |= t.value;
            else mask |= t.value;
            return;
        }
        if (t.type == GamepadMap.T_KEY) {
            // Only one key code fits into a HID keyboard report, so remember which key owns it.
            keyBtn = btn;
            if (hid != null) hid.keyboardPress(t.mod, t.value);
            return;
        }
        if (t.type == GamepadMap.T_MOUSE) {
            mouseMask |= t.value;
            if (hid != null) hid.mouseButtons(mouseMask);
            return;
        }
        if (t.type == GamepadMap.T_CONSUMER) {
            consumerBtn = btn;
            if (hid != null) hid.consumerDown(t.value);
        }
    }

    /** Applies the release of one physical key, handing the keyboard/media report to a still-held key. */
    private void applyRelease(Btn btn) {
        GamepadMap.Target t = GamepadMap.target(btn.bit);
        if (t.type == GamepadMap.T_GAME) {
            if (GamepadMap.isDirection(t)) dirMask &= ~t.value;
            else mask &= ~t.value;
            return;
        }
        if (t.type == GamepadMap.T_KEY) {
            if (keyBtn == btn) {
                // Hand the one key code slot to another held key before falling back to "no key".
                Btn next = nextHeld(GamepadMap.T_KEY, btn);
                keyBtn = next;
                if (hid != null) {
                    if (next == null) hid.keyboardRelease();
                    else {
                        GamepadMap.Target nt = GamepadMap.target(next.bit);
                        hid.keyboardPress(nt.mod, nt.value);
                    }
                }
            }
            return;
        }
        if (t.type == GamepadMap.T_MOUSE) {
            mouseMask &= ~t.value;
            if (hid != null) hid.mouseButtons(mouseMask);
            return;
        }
        if (t.type == GamepadMap.T_CONSUMER) {
            if (consumerBtn == btn) {
                Btn next = nextHeld(GamepadMap.T_CONSUMER, btn);
                consumerBtn = next;
                if (hid != null) {
                    if (next == null) hid.consumerUp();
                    else hid.consumerDown(GamepadMap.target(next.bit).value);
                }
            }
        }
    }

    /** Another still-pressed physical key whose target is of the given type. */
    private Btn nextHeld(int type, Btn except) {
        for (Btn b : all) {
            if (b == except || !b.pressed) continue;
            if (GamepadMap.target(b.bit).type == type) return b;
        }
        return null;
    }

    /** Re-reads the face button labels after the layout (Xbox / PS / Switch) or a mapping changed. */
    private void applyFaceLabels() {
        x.label = GamepadMap.faceLabel(HidConstants.GP_X);
        y.label = GamepadMap.faceLabel(HidConstants.GP_Y);
        a.label = GamepadMap.faceLabel(HidConstants.GP_A);
        b.label = GamepadMap.faceLabel(HidConstants.GP_B);
        invalidate();
    }

    /** Re-opens the mapping after the dialog changed something. */
    private void onMappingChanged() {
        applyFaceLabels();
        // Targets of held keys may have changed; drop everything so the host is not left with a
        // stuck key or button.
        if (hid != null) {
            hid.keyboardRelease();
            hid.consumerUp();
            hid.mouseButtons(0);
        }
        keyBtn = null;
        consumerBtn = null;
        mouseMask = 0;
        releaseAll();
    }

    /** 「按键映射」 dialog: physical key list, one target picker row per key, 3 slots + face layout. */
    public void showMappingDialog() {
        final Context ctx = getContext();
        final Dialog dialog = new Dialog(ctx);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setCanceledOnTouchOutside(true);
        final boolean land = getResources().getConfiguration().orientation
                == android.content.res.Configuration.ORIENTATION_LANDSCAPE;

        LinearLayout root = new LinearLayout(ctx);
        root.setOrientation(LinearLayout.VERTICAL);

        TextView title = new TextView(ctx);
        title.setText("按键映射");
        title.setTextColor(Ui.TEXT);
        title.setTextSize(17);
        title.setTypeface(null, android.graphics.Typeface.BOLD);

        TextView sub = new TextView(ctx);
        sub.setText("点一行选「哪个键」，再选「发什么」。三套配置可以给不同游戏用。");
        sub.setTextColor(Ui.TEXT_DIM);
        sub.setTextSize(11.5f);
        sub.setLineSpacing(dpi(2), 1f);
        sub.setPadding(0, dpi(5), 0, dpi(10));

        // Slot row: 配置 1 / 2 / 3
        TextView slotLabel = settingsLabel(ctx, "当前配置（三套可以给不同游戏用）");
        slotLabel.setPadding(0, dpi(2), 0, dpi(6));
        root.addView(slotLabel);
        LinearLayout slotRow = segment(ctx, new String[]{"配置 1", "配置 2", "配置 3"},
                GamepadMap.slot(), which -> {
                    GamepadMap.setSlot(ctx, which);
                    onMappingChanged();
                    dialog.dismiss();
                    showMappingDialog();
                });
        root.addView(slotRow);

        // Face layout row: Xbox / PS / Switch
        TextView faceTitle = settingsLabel(ctx, "面键布局");
        faceTitle.setPadding(0, dpi(12), 0, dpi(6));
        root.addView(faceTitle);
        LinearLayout faceRow = segment(ctx, GamepadMap.FACE_NAMES, GamepadMap.faceLayout(), which -> {
            GamepadMap.setFaceLayout(ctx, which);
            onMappingChanged();
            dialog.dismiss();
            showMappingDialog();
        });
        root.addView(faceRow);

        TextView hint = new TextView(ctx);
        hint.setText("面键布局只换印字和 A/B、X/Y 的位置（Switch 习惯）；下面的映射改的是这个键实际发什么，两件事互不冲突。");
        hint.setTextColor(Ui.TEXT_DIM);
        hint.setTextSize(10.5f);
        hint.setLineSpacing(dpi(2), 1f);
        hint.setPadding(0, dpi(6), 0, dpi(14));
        root.addView(hint);

        // One row per physical key.
        for (int i = 0; i < GamepadMap.PHYS.length; i++) {
            final int bit = GamepadMap.PHYS[i];
            GamepadMap.Target t = GamepadMap.target(bit);
            LinearLayout row = new LinearLayout(ctx);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dpi(12), dpi(9), dpi(12), dpi(9));
            row.setBackground(Ui.rounded(ctx, Ui.SURFACE_2, 10));
            row.setClickable(true);
            row.setOnClickListener(v -> {
                dialog.dismiss();
                showTargetPicker(bit);
            });

            TextView name = new TextView(ctx);
            name.setText(GamepadMap.physName(bit));
            name.setTextColor(Ui.TEXT);
            name.setTextSize(12.5f);
            name.setSingleLine(true);
            name.setIncludeFontPadding(false);
            row.addView(name, new LinearLayout.LayoutParams(0,
                    LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

            TextView value = new TextView(ctx);
            value.setText(t.label);
            value.setTextColor(GamepadMap.isDefault(bit) ? Ui.TEXT_DIM : Ui.ACCENT);
            value.setTextSize(12f);
            value.setSingleLine(true);
            value.setEllipsize(android.text.TextUtils.TruncateAt.END);
            value.setIncludeFontPadding(false);
            value.setGravity(Gravity.END);
            value.setMaxWidth(dpi(150));
            row.addView(value, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT));

            LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT);
            rowLp.topMargin = dpi(4);
            root.addView(row, rowLp);
        }

        // Bottom buttons: 恢复默认 / 关闭
        LinearLayout bottom = new LinearLayout(ctx);
        bottom.setOrientation(LinearLayout.HORIZONTAL);
        bottom.setPadding(0, dpi(12), 0, 0);
        TextView reset = new TextView(ctx);
        reset.setText("恢复默认");
        reset.setTextColor(Ui.TEXT);
        reset.setTextSize(12.5f);
        reset.setGravity(Gravity.CENTER);
        reset.setPadding(0, dpi(10), 0, dpi(10));
        reset.setBackground(Ui.rounded(ctx, Ui.SURFACE_2, 12));
        reset.setOnClickListener(v -> {
            GamepadMap.resetCurrentSlot(ctx);
            onMappingChanged();
            dialog.dismiss();
            showMappingDialog();
        });
        LinearLayout.LayoutParams resetLp = new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        resetLp.rightMargin = dpi(10);
        bottom.addView(reset, resetLp);

        TextView close = new TextView(ctx);
        close.setText("关闭");
        close.setTextColor(Ui.ACCENT);
        close.setTextSize(12.5f);
        close.setGravity(Gravity.CENTER);
        close.setPadding(0, dpi(10), 0, dpi(10));
        close.setBackground(Ui.roundedStroke(ctx, Ui.SURFACE_2, Ui.ACCENT, 1.2f, 12));
        close.setOnClickListener(v -> dialog.dismiss());
        bottom.addView(close, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        // Same structure as the settings dialog: the whole list scrolls, the buttons stay pinned.
        // Landscape is only ~393dp tall, so the window is bounded and the content scrolls.
        LinearLayout box = new LinearLayout(ctx);
        box.setOrientation(LinearLayout.VERTICAL);
        box.addView(title);
        box.addView(sub);
        box.addView(root);
        ScrollView scroll = new ScrollView(ctx);
        scroll.setFillViewport(false);
        scroll.addView(box);
        LinearLayout outer = new LinearLayout(ctx);
        outer.setOrientation(LinearLayout.VERTICAL);
        outer.setBackground(Ui.rounded(ctx, Ui.SURFACE, 18));
        outer.setPadding(dpi(18), dpi(16), dpi(18), dpi(12));
        outer.addView(scroll, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        outer.addView(bottom);
        dialog.setContentView(outer);
        Window w = dialog.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            w.setDimAmount(0.5f);
            w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            WindowManager.LayoutParams lp = new WindowManager.LayoutParams();
            lp.copyFrom(w.getAttributes());
            lp.width = dpi(land ? 392 : 330);
            int screenH = getResources().getDisplayMetrics().heightPixels;
            lp.height = land ? Math.round(screenH * 0.86f) : WindowManager.LayoutParams.WRAP_CONTENT;
            w.setAttributes(lp);
        }
        dialog.show();
    }

    /**
     * Debug helper: remaps the B button to the space bar, presses and releases it, then restores the
     * default mapping. Used by adb to prove the mapping path really emits key reports.
     */
    public void debugMappingSelfTest() {
        final Context ctx = getContext();
        final int spaceId = 18; // 「空格」 in GamepadMap.TARGETS
        final int before = GamepadMap.targetId(HidConstants.GP_B);
        GamepadMap.setTarget(ctx, HidConstants.GP_B, spaceId);
        applyFaceLabels();
        android.util.Log.i("PhoneKB-GP", "map: B -> " + GamepadMap.target(HidConstants.GP_B).label
                + " (was id " + before + ")");
        b.pressed = true;
        applyPress(b);
        send();
        postDelayed(() -> {
            b.pressed = false;
            applyRelease(b);
            send();
            android.util.Log.i("PhoneKB-GP", "map: released, mask=" + mask + " dir=" + dirMask);
            GamepadMap.setTarget(ctx, HidConstants.GP_B, before);
            applyFaceLabels();
        }, 260);
    }

    private boolean land() {
        return getResources().getConfiguration().orientation
                == android.content.res.Configuration.ORIENTATION_LANDSCAPE;
    }

    /** Debug helper: opens the target picker for one physical key (adb cannot tap the dialog). */
    public void debugShowTargetPicker(int physBit) {
        showTargetPicker(physBit);
    }

    /** Second step: pick what the given physical key should send. */
    private void showTargetPicker(final int physBit) {
        final Context ctx = getContext();
        final Dialog dialog = new Dialog(ctx);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setCanceledOnTouchOutside(true);

        LinearLayout root = new LinearLayout(ctx);
        root.setOrientation(LinearLayout.VERTICAL);

        TextView title = new TextView(ctx);
        title.setText(GamepadMap.physName(physBit) + " 发送");
        title.setTextColor(Ui.TEXT);
        title.setTextSize(16);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        root.addView(title);

        String current = GamepadMap.target(physBit).label;
        TextView sub = new TextView(ctx);
        sub.setText("现在： " + current);
        sub.setTextColor(Ui.TEXT_DIM);
        sub.setTextSize(11.5f);
        sub.setPadding(0, dpi(4), 0, dpi(8));
        root.addView(sub);

        LinearLayout list = new LinearLayout(ctx);
        list.setOrientation(LinearLayout.VERTICAL);
        String group = null;
        int selected = GamepadMap.targetId(physBit);
        for (final GamepadMap.Target t : GamepadMap.TARGETS) {
            if (t.group != null && !t.group.equals(group)) {
                group = t.group;
                TextView head = new TextView(ctx);
                head.setText(group);
                head.setTextColor(Ui.TEXT_DIM);
                head.setTextSize(11);
                head.setPadding(0, dpi(10), 0, dpi(5));
                list.addView(head);
            }
            TextView item = new TextView(ctx);
            item.setText(t.label);
            item.setTextSize(12.5f);
            item.setSingleLine(true);
            item.setEllipsize(android.text.TextUtils.TruncateAt.END);
            item.setIncludeFontPadding(false);
            item.setPadding(dpi(12), dpi(10), dpi(12), dpi(10));
            boolean on = t.id == selected;
            item.setTextColor(on ? Ui.ACCENT : Ui.TEXT);
            item.setBackground(on
                    ? Ui.roundedStroke(ctx, Ui.SURFACE_2, Ui.ACCENT, 1.2f, 10)
                    : Ui.rounded(ctx, Ui.SURFACE_2, 10));
            item.setClickable(true);
            item.setOnClickListener(v -> {
                GamepadMap.setTarget(ctx, physBit, t.id);
                onMappingChanged();
                dialog.dismiss();
                showMappingDialog();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = dpi(4);
            list.addView(item, lp);
        }
        root.addView(list);

        TextView close = new TextView(ctx);
        close.setText("取消");
        close.setTextColor(Ui.ACCENT);
        close.setTextSize(12.5f);
        close.setGravity(Gravity.CENTER);
        close.setPadding(0, dpi(10), 0, dpi(10));
        close.setOnClickListener(v -> dialog.dismiss());
        LinearLayout.LayoutParams closeLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        closeLp.topMargin = dpi(10);

        // Same structure as the settings dialog: the whole target list scrolls, 取消 stays pinned.
        ScrollView scroll = new ScrollView(ctx);
        scroll.setFillViewport(false);
        scroll.addView(root);
        LinearLayout outer = new LinearLayout(ctx);
        outer.setOrientation(LinearLayout.VERTICAL);
        outer.setBackground(Ui.rounded(ctx, Ui.SURFACE, 18));
        outer.setPadding(dpi(18), dpi(16), dpi(18), dpi(12));
        outer.addView(scroll, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        outer.addView(close, closeLp);

        dialog.setContentView(outer);
        Window w = dialog.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            w.setDimAmount(0.5f);
            w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            WindowManager.LayoutParams lp = new WindowManager.LayoutParams();
            lp.copyFrom(w.getAttributes());
            lp.width = dpi(land() ? 392 : 330);
            int screenH = getResources().getDisplayMetrics().heightPixels;
            lp.height = land() ? Math.round(screenH * 0.86f) : WindowManager.LayoutParams.WRAP_CONTENT;
            w.setAttributes(lp);
        }
        dialog.show();
    }

    // -------------------------------------------------------------- settings

    /** Opens the 「手柄设置」 dialog (movement pad type + two independent size sliders). */
    public void showSettingsDialog() {
        final Context ctx = getContext();
        final Dialog dialog = new Dialog(ctx);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        final int originalLayout = layoutMode;
        final int originalType = padType;
        final boolean originalStickHat = padStickHatCompat;
        final float originalPadScale = padScale;
        final float originalBtnScale = btnScale;
        final boolean originalCompat = hatCompat;
        final int originalTouch = touchMode;
        final boolean originalMoveOnly = touchMoveOnly;
        final boolean originalHaptics = haptics;
        final boolean originalFast = fastMode;
        final int originalAxis = stickAxisMode;
        final boolean originalBig = bigKeys;

        final boolean land = getResources().getConfiguration().orientation
                == android.content.res.Configuration.ORIENTATION_LANDSCAPE;

        LinearLayout box = new LinearLayout(ctx);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dpi(20), land ? dpi(12) : dpi(18), dpi(20), land ? dpi(10) : dpi(16));
        box.setBackground(Ui.rounded(ctx, Ui.SURFACE, 22));

        TextView title = new TextView(ctx);
        title.setText("手柄设置");
        title.setTextColor(Ui.TEXT);
        title.setTextSize(17);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        box.addView(title);

        final int[] typeHolder = {padType};
        LinearLayout typeRow = segment(ctx, new String[]{"按键", "圆盘", "摇杆"}, padType, which -> {
            typeHolder[0] = which == 0 ? PAD_BUTTONS : (which == 1 ? PAD_DISC : PAD_STICK);
            setPadType(typeHolder[0]);
        });
        final int[] layoutHolder = {layoutMode};
        LinearLayout layoutRow = segment(ctx, new String[]{"浮键", "皮肤", "Xbox"}, layoutMode, which -> {
            layoutHolder[0] = clampLayout(which);
            setLayoutMode(layoutHolder[0]);
        });
        addOption(box, ctx, "布局（Xbox 机身只在横屏生效）", layoutRow, land, land ? 10 : 16);

        TextView editEntry = new TextView(ctx);
        editEntry.setText("编辑布局 · 拖动按键改位置");
        editEntry.setTextColor(Ui.ACCENT);
        editEntry.setTextSize(12);
        editEntry.setPadding(0, dpi(land ? 6 : 10), 0, 0);
        editEntry.setOnClickListener(v -> {
            dialog.dismiss();
            setEditing(true);
        });
        box.addView(editEntry);

        TextView mapEntry = new TextView(ctx);
        mapEntry.setText("按键映射 · 每个键改成别的功能（配置 1/2/3 · 面键布局）");
        mapEntry.setTextColor(Ui.ACCENT);
        mapEntry.setTextSize(12);
        mapEntry.setPadding(0, dpi(land ? 6 : 10), 0, 0);
        mapEntry.setOnClickListener(v -> {
            dialog.dismiss();
            showMappingDialog();
        });
        box.addView(mapEntry);

        final boolean[] crossHolder = {crossOn};
        LinearLayout crossRow = segment(ctx, new String[]{"关", "开"}, crossOn ? 1 : 0, which -> {
            crossHolder[0] = which == 1;
            setCrossOn(crossHolder[0]);
        });
        addOption(box, ctx, "十字功能键（额外 4 个可编程键，默认发方向键）", crossRow, land, land ? 8 : 14);

        TextView fsEntry = new TextView(ctx);
        fsEntry.setText("进入全屏手柄 · 沉浸式，点空白或右上角退出");
        fsEntry.setTextColor(Ui.ACCENT);
        fsEntry.setTextSize(12);
        fsEntry.setPadding(0, dpi(land ? 6 : 10), 0, 0);
        fsEntry.setOnClickListener(v -> {
            dialog.dismiss();
            setFullscreen(true);
        });
        box.addView(fsEntry);

        addOption(box, ctx, "移动盘类型", typeRow, land, land ? 8 : 14);

        final boolean[] stickHatHolder = {padStickHatCompat};
        LinearLayout stickHatRow = segment(ctx, new String[]{"关", "开"}, padStickHatCompat ? 1 : 0, which -> {
            stickHatHolder[0] = which == 1;
            setPadStickHatCompat(stickHatHolder[0]);
        });
        addOption(box, ctx, "摇杆同时发方向键", stickHatRow, land, land ? 7 : 12);

        LinearLayout.LayoutParams padLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        padLp.topMargin = land ? dpi(9) : dpi(14);
        box.addView(settingsLabel(ctx, "移动盘大小"), padLp);
        box.addView(sliderRow(ctx, padScale, this::setPadScale));
        box.addView(realPercentLabel(ctx, true));

        LinearLayout.LayoutParams btnLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        btnLp.topMargin = land ? dpi(7) : dpi(12);
        box.addView(settingsLabel(ctx, "按键大小（ABXY / 肩键 / 菜单键）"), btnLp);
        box.addView(sliderRow(ctx, btnScale, this::setBtnScale));
        box.addView(realPercentLabel(ctx, false));

        final boolean[] compatHolder = {hatCompat};
        LinearLayout compatRow = segment(ctx, new String[]{"正常", "修正一格"}, hatCompat ? 1 : 0, which -> {
            compatHolder[0] = which == 1;
            setHatCompat(compatHolder[0]);
        });
        addOption(box, ctx, "方向键方向", compatRow, land, land ? 7 : 14);

        final int[] touchHolder = {touchMode};
        int touchIndex = touchMode == TOUCH_OFF ? 0 : (touchMode == TOUCH_FULL ? 2 : 1);
        LinearLayout touchRow = segment(ctx, new String[]{"关", "中间", "全屏"}, touchIndex, which -> {
            touchHolder[0] = which == 0 ? TOUCH_OFF : (which == 2 ? TOUCH_FULL : TOUCH_PANEL);
            setTouchMode(touchHolder[0]);
        });
        addOption(box, ctx, "手柄页触控板", touchRow, land, land ? 7 : 14);

        final boolean[] hapticHolder = {haptics};
        LinearLayout hapticRow = segment(ctx, new String[]{"开", "关"}, haptics ? 0 : 1, which -> {
            hapticHolder[0] = which == 0;
            setHaptics(hapticHolder[0]);
            if (hapticHolder[0]) buzz(12);
        });
        addOption(box, ctx, "震动反馈", hapticRow, land, land ? 7 : 12);

        final boolean[] fastHolder = {fastMode};
        LinearLayout fastRow = segment(ctx, new String[]{"关", "开"}, fastMode ? 1 : 0, which -> {
            fastHolder[0] = which == 1;
            setFastMode(fastHolder[0]);
        });
        addOption(box, ctx, "极速模式（关震动 / 少重绘）", fastRow, land, land ? 7 : 12);

        final boolean[] moveHolder = {touchMoveOnly};
        LinearLayout moveRow = segment(ctx, new String[]{"完整", "只移动"}, touchMoveOnly ? 1 : 0, which -> {
            moveHolder[0] = which == 1;
            setTouchMoveOnly(moveHolder[0]);
        });
        addOption(box, ctx, "触控点击", moveRow, land, land ? 7 : 12);

        final int[] axisHolder = {stickAxisMode};
        LinearLayout axisRow = segment(ctx, new String[]{"RX/RY", "Z/RZ"}, stickAxisMode, which -> {
            axisHolder[0] = which;
            setStickAxisMode(axisHolder[0]);
        });
        addOption(box, ctx, "右摇杆轴向（Z/RZ 需重新配对）", axisRow, land, land ? 7 : 12);

        final boolean[] bigHolder = {bigKeys};
        LinearLayout bigRow = segment(ctx, new String[]{"关", "开"}, bigKeys ? 1 : 0, which -> {
            bigHolder[0] = which == 1;
            setBigKeys(bigHolder[0]);
        });
        addOption(box, ctx, "大键模式（隐藏肩键 / 摇杆 / 菜单键 → 按键可放到最大）", bigRow, land, land ? 7 : 12);

        TextView hint = new TextView(ctx);
        hint.setText("按键都在拇指自然位置上；上方「实际 N%」是本屏能放下的真实尺寸。\n"
                + "摇杆抓取范围已放大到 1.9 倍半径，触控板不会再抢走摇杆附近的触点。\n"
                + "右摇杆没反应：先看是不是游戏只认 Z/RZ —— 改成「Z/RZ」后在平板重新配对一次。\n"
                + "方向键偏一格用「修正一格」；极速模式不震动、摇杆不重绘，按键更跟手。\n"
                + "觉得按键还是不够大：打开「大键模式」，两组键会占满整页（肩键/摇杆/菜单键先收起来）。\n"
                + "移动盘选「摇杆」：整块圆盘都能按，摇杆头跟手，推的是左摇杆 X/Y 轴；老模拟器只认方向键的话，"
                + "把「摇杆同时发方向键」打开。");
        hint.setTextColor(Ui.TEXT_DIM);
        hint.setTextSize(11);
        LinearLayout.LayoutParams hintLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        hintLp.topMargin = land ? dpi(6) : dpi(10);
        box.addView(hint, hintLp);

        LinearLayout buttons = new LinearLayout(ctx);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        buttons.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams buttonsLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        buttonsLp.topMargin = land ? dpi(8) : dpi(14);
        TextView cancel = new TextView(ctx);
        cancel.setText("取消");
        cancel.setTextColor(Ui.TEXT_DIM);
        cancel.setTextSize(13);
        cancel.setGravity(Gravity.CENTER);
        cancel.setPadding(dpi(14), dpi(9), dpi(14), dpi(9));
        cancel.setOnClickListener(v -> {
            setLayoutMode(originalLayout);
            setPadType(originalType);
            setPadStickHatCompat(originalStickHat);
            setPadScale(originalPadScale);
            setBtnScale(originalBtnScale);
            setHatCompat(originalCompat);
            setTouchMode(originalTouch);
            setTouchMoveOnly(originalMoveOnly);
            setHaptics(originalHaptics);
            setFastMode(originalFast);
            setStickAxisMode(originalAxis);
            setBigKeys(originalBig);
            dialog.dismiss();
        });
        TextView save = new TextView(ctx);
        save.setText("保存");
        save.setTextColor(Ui.BG);
        save.setTextSize(13);
        save.setTypeface(null, android.graphics.Typeface.BOLD);
        save.setGravity(Gravity.CENTER);
        save.setPadding(dpi(22), dpi(9), dpi(22), dpi(9));
        save.setBackground(Ui.rounded(ctx, Ui.ACCENT, 18));
        save.setOnClickListener(v -> {
            setPadType(typeHolder[0]);
            setHatCompat(compatHolder[0]);
            setTouchMode(touchHolder[0]);
            setTouchMoveOnly(moveHolder[0]);
            setHaptics(hapticHolder[0]);
            setFastMode(fastHolder[0]);
            dialog.dismiss();
        });
        LinearLayout.LayoutParams cancelLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        cancelLp.rightMargin = dpi(8);
        buttons.addView(cancel, cancelLp);
        buttons.addView(save, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        // Landscape has very little vertical room, so the option list scrolls while the 取消/保存
        // row stays pinned at the bottom of the dialog.
        LinearLayout outer = new LinearLayout(ctx);
        outer.setOrientation(LinearLayout.VERTICAL);
        outer.setBackground(Ui.rounded(ctx, Ui.SURFACE, 22));
        outer.setPadding(dpi(20), land ? dpi(12) : dpi(18), dpi(20), land ? dpi(10) : dpi(16));
        box.setBackground(null);
        box.setPadding(0, 0, 0, 0);

        ScrollView scroller = new ScrollView(ctx);
        scroller.setFillViewport(false);
        scroller.addView(box);
        outer.addView(scroller, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        LinearLayout.LayoutParams pinnedLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        pinnedLp.gravity = Gravity.END;
        pinnedLp.topMargin = land ? dpi(8) : dpi(14);
        outer.addView(buttons, pinnedLp);
        dialog.setContentView(outer);
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            window.setDimAmount(0.45f);
            window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            WindowManager.LayoutParams lp = new WindowManager.LayoutParams();
            lp.copyFrom(window.getAttributes());
            lp.width = Math.round(dp(land ? 392 : 330));
            // Landscape is only ~393dp tall: bound the window so the content scrolls instead of
            // being clipped by the screen edge.
            int screenH = getResources().getDisplayMetrics().heightPixels;
            lp.height = land ? Math.round(screenH * 0.86f) : WindowManager.LayoutParams.WRAP_CONTENT;
            window.setAttributes(lp);
        }
        dialog.show();
    }

    private interface ScalePick {
        void onScale(float scale);
    }

    private static int scaleToProgress(float scale) {
        float t = (clampScale(scale) - SCALE_MIN) / (SCALE_MAX - SCALE_MIN);
        return Math.round(t * SCALE_STEPS);
    }

    private static float progressToScale(int progress) {
        return SCALE_MIN + (SCALE_MAX - SCALE_MIN) * (progress / (float) SCALE_STEPS);
    }

    /**
     * Adds one labelled option group: stacked (label above, buttons right aligned) in portrait, and
     * on a single line in landscape where vertical room is scarce.
     */
    private void addOption(LinearLayout box, Context ctx, String label, LinearLayout seg,
                           boolean land, int topMarginDp) {
        if (land) {
            LinearLayout row = new LinearLayout(ctx);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.addView(settingsLabel(ctx, label), new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            row.addView(seg, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.topMargin = dpi(topMarginDp);
            box.addView(row, lp);
            return;
        }
        LinearLayout.LayoutParams labelLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        labelLp.topMargin = dpi(topMarginDp);
        box.addView(settingsLabel(ctx, label), labelLp);
        LinearLayout.LayoutParams segLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        segLp.gravity = Gravity.END;
        segLp.topMargin = dpi(6);
        box.addView(seg, segLp);
    }

    private LinearLayout sliderRow(Context ctx, float value, ScalePick pick) {
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        final TextView valueText = new TextView(ctx);
        valueText.setTextColor(Ui.ACCENT);
        valueText.setTextSize(13);
        valueText.setGravity(Gravity.END);
        valueText.setSingleLine(true);
        valueText.setText(Math.round(clampScale(value) * 100) + "%");
        SeekBar bar = new SeekBar(ctx);
        bar.setMax(SCALE_STEPS);
        bar.setProgressTintList(ColorStateList.valueOf(Ui.ACCENT));
        bar.setThumbTintList(ColorStateList.valueOf(Ui.ACCENT));
        bar.setProgress(scaleToProgress(value));
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                float scale = progressToScale(progress);
                pick.onScale(scale);
                valueText.setText(Math.round(scale * 100) + "%");
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
            }
        });
        LinearLayout.LayoutParams barLp = new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        LinearLayout.LayoutParams valueLp = new LinearLayout.LayoutParams(dpi(46),
                LinearLayout.LayoutParams.WRAP_CONTENT);
        LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        rowLp.topMargin = dpi(2);
        row.addView(bar, barLp);
        row.addView(valueText, valueLp);
        row.setLayoutParams(rowLp);
        return row;
    }

    /**
     * Small line under a size slider that reports the percentage which really fits the screen - the
     * slider alone used to promise 200% while the layout silently capped at about 137%.
     */
    private TextView realPercentLabel(Context ctx, boolean pad) {
        TextView tv = new TextView(ctx);
        int[] holder = pad ? new int[]{realPadPercent} : new int[]{realBtnPercent};
        tv.setText("本屏实际 " + holder[0] + "%");
        tv.setTextColor(holder[0] < 95 ? Ui.WARN : Ui.TEXT_DIM);
        tv.setTextSize(10);
        return tv;
    }

    private TextView settingsLabel(Context ctx, String text) {
        TextView tv = new TextView(ctx);
        tv.setText(text);
        tv.setTextColor(Ui.TEXT_DIM);
        tv.setTextSize(12);
        return tv;
    }

    private interface Pick {
        void onPick(int index);
    }

    private LinearLayout segment(Context ctx, String[] labels, int selected, Pick pick) {
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setBackground(Ui.rounded(ctx, Ui.SURFACE_2, 14));
        row.setPadding(dpi(3), dpi(3), dpi(3), dpi(3));
        TextView[] views = new TextView[labels.length];
        final int[] current = {selected};
        for (int i = 0; i < labels.length; i++) {
            final int index = i;
            TextView tv = new TextView(ctx);
            tv.setText(labels[i]);
            tv.setTextSize(13);
            tv.setGravity(Gravity.CENTER);
            tv.setPadding(dpi(14), dpi(6), dpi(14), dpi(6));
            tv.setOnClickListener(v -> {
                current[0] = index;
                for (int k = 0; k < views.length; k++) styleSegment(ctx, views[k], k == index);
                pick.onPick(index);
            });
            views[i] = tv;
            row.addView(tv);
        }
        for (int k = 0; k < views.length; k++) styleSegment(ctx, views[k], k == selected);
        return row;
    }

    private void styleSegment(Context ctx, TextView tv, boolean selected) {
        tv.setTextColor(selected ? Ui.ACCENT : Ui.TEXT_DIM);
        tv.setBackground(selected ? Ui.rounded(ctx, Ui.KEY_PRESSED, 12) : null);
    }
}
