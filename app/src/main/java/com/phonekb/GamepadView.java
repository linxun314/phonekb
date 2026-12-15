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
    private long lastStickSendAt;
    private boolean stickSendScheduled;
    private final Runnable flushStick = () -> {
        stickSendScheduled = false;
        lastStickSendAt = SystemClock.uptimeMillis();
        send();
    };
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
    /** Cached static skin layer (body, rings, stick sockets) so a frame is mostly one blit. */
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
    // v0.31: the movement pad can also be a real analog stick (X/Y axes, knob follows the thumb).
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
    private boolean blankPressed;

    private final XboxEditor editor;
    private final RectF crossBounds = new RectF();
    private final RectF[] movable = {stickLRect,stickRRect,crossBounds,l2.rect,l1.rect,
            r1.rect,r2.rect,select.rect,start.rect,x.rect,y.rect,b.rect,a.rect};
    private int toolPressed = -1;

    public GamepadView(Context c, HidManager hid) {
        super(c);
        this.hid = hid;
        this.prefs = c.getSharedPreferences("phonekb", Context.MODE_PRIVATE);
        editor = new XboxEditor(prefs);
        padScale = clampScale(prefs.getFloat("gp_pad_scale", SCALE_DEFAULT));
        btnScale = clampScale(prefs.getFloat("gp_btn_scale", SCALE_DEFAULT));
        hatCompat = prefs.getBoolean("gp_hat_compat", false);
        padStickHatCompat = prefs.getBoolean("gp_stick_hat", true);
        if (hid != null) hid.setHatCompat(hatCompat);
        touchMode = clampTouchMode(prefs.getInt("gp_touch_mode", TOUCH_PANEL));
        touchMoveOnly = prefs.getBoolean("gp_touch_move_only", false);
        tpOffsetDp = prefs.getFloat("gp_tp_offset", 0f);
        haptics = prefs.getBoolean("gp_haptics", true);
        fastMode = prefs.getBoolean("gp_fast", false);
        crossOn = prefs.getBoolean("gp_cross", true);
        stickAxisMode = prefs.getInt("gp_rstick_axis", 0) == 1 ? 1 : 0;
        if (hid != null) hid.setStickAxisRz(stickAxisMode == 1);
        layoutMode = LAYOUT_XBOX;
        prefs.edit().putInt("gp_layout", LAYOUT_XBOX).remove("gp_big").apply();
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

    /** 「摇杆同时发方向键」: the analog pad also emits a hat so d-pad-only hosts react. */
    public boolean isPadStickHatCompat() {
        return padStickHatCompat;
    }

    public void setPadStickHatCompat(boolean enabled) {
        padStickHatCompat = enabled;
        prefs.edit().putBoolean("gp_stick_hat", enabled).apply();
        if (stickLPointer != -1) {
            send();
        }
        invalidate();
    }

    public int getLayoutMode() { return LAYOUT_XBOX; }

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
        removeCallbacks(flushStick);
        stickSendScheduled = false;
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
        stickLPointer = -1;
        stickRPointer = -1;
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
        landscapeLayout = w > h;
        xboxActive = true;
        float unit = getResources().getDisplayMetrics().density;
        layoutXbox(w,h,unit);
        touchRect.set(crossOn ? cRight.rect.right + 1 : w * .30f,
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
        invalidate();
    }

    private void updateStick(boolean isLeft, float px, float py) {
        RectF r = isLeft ? stickLRect : stickRRect;
        if (r.isEmpty()) return;
        float cx = r.centerX();
        float cy = r.centerY();
        float rad = Math.max(dp(8), r.width() / 2f);
        rad *= .72f;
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
        final int minGap = fastMode ? 5 : 8;
        long now = SystemClock.uptimeMillis();
        if (now - lastStickSendAt >= minGap) {
            if (stickSendScheduled) removeCallbacks(flushStick);
            flushStick.run();
        } else if (!stickSendScheduled) {
            stickSendScheduled = true;
            postDelayed(flushStick, minGap - (now - lastStickSendAt));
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

    /**
     * Debug only: replays a scripted finger so the whole UI path (hit zone -> stick -> HID) can be
     * exercised over adb, which MIUI refuses to drive with `input tap`.
     * 1 = tap A, 2 = right stick drag, 3 = left stick drag, 4 = every face/shoulder key once.
     */
    public void debugSyntheticTouch(final int scenario) {
        if (scenario == 7 || scenario == 8) {
            // Detached probe exercises the production touch handler, never the connected host.
            GamepadView probe = new GamepadView(getContext(),null);
            probe.haptics = false;
            probe.layout(0,0,getWidth(),getHeight());
            if (scenario==8) probe.verifyEditor();
            else probe.verifySticks();
            return;
        }
        final android.os.Handler handler = new android.os.Handler(android.os.Looper.getMainLooper());
        final long t0 = SystemClock.uptimeMillis();
        if (scenario < 1 || scenario > 4) return;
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

    private void probeDrag(RectF key,float dx,float dy) {
        float px=key.centerX(), py=key.centerY();
        long now=SystemClock.uptimeMillis();
        for (int action:new int[]{MotionEvent.ACTION_DOWN,MotionEvent.ACTION_MOVE,MotionEvent.ACTION_UP}) {
            MotionEvent event=MotionEvent.obtain(now,now,action,action==0?px:px+dx,action==0?py:py+dy,0);
            onTouchEvent(event);
            event.recycle();
            layout();
        }
    }

    private void verifyEditor() {
        editXbox();
        activateTool(1);
        float original=a.rect.centerY(), other=x.rect.centerY(), delta=dp(12);
        probeDrag(a.rect,0,delta);
        boolean ok=Math.abs(a.rect.centerY()-original-delta)<1 && x.rect.centerY()>other;
        activateTool(2);
        probeDrag(a.rect,0,delta);
        float moved=a.rect.centerY();
        ok &= Math.abs(moved-original-2*delta)<1 && Math.abs(x.rect.centerY()-other-delta)<1;
        probeDrag(a.rect,x.rect.centerX()-a.rect.centerX(),x.rect.centerY()-moved);
        ok &= a.rect.centerY()==moved && !a.pressed && pointers.isEmpty();
        probeDrag(a.rect,0,getHeight());
        ok &= a.rect.centerY()==moved;
        activateTool(1);
        ok &= a.rect.centerY()==original;
        activateTool(0);
        activateTool(2);
        ok &= tpOpen;
        activateTool(2);
        android.util.Log.i("PhoneKB-GP","editor group/single/collision/reset/close/overlay passed="
                +(ok && !tpOpen && !editor.editing));
    }

    private void verifySticks() {
        MotionEvent.PointerProperties[] ids = new MotionEvent.PointerProperties[3];
        MotionEvent.PointerCoords[] points = new MotionEvent.PointerCoords[3];
        RectF[] boxes = {stickLRect,stickRRect,a.rect};
        for (int i=0; i<3; i++) {
            ids[i] = new MotionEvent.PointerProperties();
            ids[i].id = i+3;
            points[i] = new MotionEvent.PointerCoords();
            points[i].x = boxes[i].centerX();
            points[i].y = boxes[i].centerY();
        }
        long now = SystemClock.uptimeMillis();
        boolean ok = true;
        int[] actions = {0,5|(1<<8),2,5|(2<<8),6|(2<<8),6|(1<<8),1};
        int[] counts = {1,2,2,3,3,2,1};
        for (int i=0;i<actions.length;i++) {
            if (i==2) {
                points[0].x += boxes[0].width()*.36f;
                points[1].y -= boxes[1].height()*.36f;
            }
            MotionEvent event = MotionEvent.obtain(now,now+i,actions[i],counts[i],ids,points,
                    0,0,1,1,0,0,android.view.InputDevice.SOURCE_TOUCHSCREEN,0);
            onTouchEvent(event);
            event.recycle();
            if (i>=2 && i<=4) ok &= lx==127 && ry==-127 && ly==0 && rx==0;
            if (i==3) ok &= a.pressed;
            if (i>=4) ok &= !a.pressed;
            if (i==5) ok &= lx==127 && ry==0;
        }
        ok &= lx==0 && ly==0 && rx==0 && ry==0 && pointers.isEmpty();
        android.util.Log.i("PhoneKB-GP","dual stick + A + independent release passed="+ok);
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
        send();
        invalidate();
    }

    // ---------------------------------------------------- Xbox geometry

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        layout();
    }

    // ------------------------------------------------------------------ draw

    @Override
    protected void onDraw(Canvas canvas) {
        layout();
        drawXbox(canvas, hid != null && hid.isConnected());
    }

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
        float t = g.top, end = t+g.row, edge = w*.035f;
        float sw = Math.min(g.shoulder, Math.max(48,(w/2-edge-106)/2));
        l2.rect.set(edge*d,t*d,(edge+sw)*d,end*d);
        l1.rect.set((edge+sw+7)*d,t*d,(edge+2*sw+7)*d,end*d);
        r2.rect.set((w-edge-sw)*d,t*d,(w-edge)*d,end*d);
        r1.rect.set((w-edge-2*sw-7)*d,t*d,(w-edge-sw-7)*d,end*d);
        float half = Math.min(116,Math.max(96,w/2-edge-2*sw-10));
        editor.bar.set(w/2-half,t,w/2+half,t+Math.max(48,g.row));
        chipRect.set(editor.bar.left*d,t*d,editor.bar.right*d,editor.bar.bottom*d);
        select.rect.set((w/2-g.menu-7)*d,(end+6)*d,(w/2-7)*d,(end+6+g.row)*d);
        start.rect.set((w/2+7)*d,(end+6)*d,(w/2+g.menu+7)*d,(end+6+g.row)*d);

        center(stickLRect,g.lx,g.ly,g.stick,d);
        center(stickRRect,g.rx,g.ry,g.stick,d);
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
        if (crossOn) center(crossBounds,g.dx,g.dy,1.5f*g.cell,d);
        else crossBounds.setEmpty();
        editor.arrange(w,h,d,movable);
        if (crossOn) {
            float dx=crossBounds.centerX()-crossCx, dy=crossBounds.centerY()-crossCy;
            crossCx+=dx; crossCy+=dy;
            cUp.rect.offset(dx,dy); cDown.rect.offset(dx,dy);
            cLeft.rect.offset(dx,dy); cRight.rect.offset(dx,dy);
        }
        stickLZone.set(stickLRect); stickRZone.set(stickRRect);
        float slop=Math.min(6*d,Math.max(0,Math.max(
                Math.abs(stickLRect.centerX()-stickRRect.centerX()),
                Math.abs(stickLRect.centerY()-stickRRect.centerY()))-stickLRect.width())/2);
        stickLZone.inset(-slop,-slop); stickRZone.inset(-slop,-slop);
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
        float density=getResources().getDisplayMetrics().density;
        c.save();
        c.scale(density,density);
        editor.draw(c,toolPressed,fullscreen,tpOpen);
        c.restore();
        drawTouchpadOverlay(c,connected);
    }

    void editXbox() {
        releaseAll();
        setTouchpadOpen(false);
        layout();
        editor.begin();
        invalidate();
    }

    private int toolAt(float x,float y) {
        return chipRect.contains(x,y) ? (int)((x-chipRect.left)*(editor.editing?4:3)/chipRect.width()) : -1;
    }

    private void activateTool(int index) {
        if (editor.editing) editor.command(index);
        else {
            releaseAll();
            if (index==0) setFullscreen(!fullscreen);
            else if (index==1) showSettingsDialog();
            else setTouchpadOpen(!tpOpen);
        }
        layout();
        invalidate();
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
        if (action==MotionEvent.ACTION_DOWN) toolPressed=toolAt(e.getX(),e.getY());
        if (toolPressed>=0) {
            int index=toolPressed;
            if (action==MotionEvent.ACTION_UP || action==MotionEvent.ACTION_CANCEL) {
                toolPressed=-1;
                if (action==MotionEvent.ACTION_UP && index==toolAt(e.getX(),e.getY())) activateTool(index);
            }
            invalidate();
            return true;
        }
        if (editor.editing) {
            editor.touch(e,getResources().getDisplayMetrics().density);
            invalidate();
            return true;
        }
        if (action == MotionEvent.ACTION_DOWN) {
            if (fullscreen) {
                if (exitChipRect.contains(e.getX(), e.getY())) {
                    exitChipPressed = true;
                    buzz(8);
                    invalidate();
                    return true;
                }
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
            if (!tpOpen && touchMode == TOUCH_PANEL && hit(e.getX(),e.getY())==null
                    && inTouchArea(e.getX(), e.getY())) {
                blankPressed = false;
                startTouchPad(e, e.getActionIndex());
                return true;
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
            if (xboxActive) {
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
                    && !pointers.containsKey(pointerId)) {
                // A secondary finger lifted; keep tracking the primary one.
                tpMaxPointers = Math.max(1, e.getPointerCount() - 1);
                tpLastScrollY = averageY(e);
                return true;
            }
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
                releaseBtn(btn);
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
            resetTouchPad();
            touchChipPressed = false;
            tpChipPressed = false;
            navPressed = -1;
            stopTpScroll();
            removeCallbacks(holdLongPress);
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
        if ((xboxActive)
                && (stickLZone.contains(x, y) || stickRZone.contains(x, y))) {
            return false;
        }
        if (touchMode == TOUCH_PANEL) return touchRect.contains(x, y);
        // Full mode: every empty pixel, but keep a palm guard along the screen edge.
        float guard = dp(10);
        return x > guard && y > guard && x < getWidth() - guard && y < getHeight() - guard;
    }

    private void startTouchPad(MotionEvent e, int index) {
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

    private int countPointers(Btn btn) {
        int n = 0;
        for (Btn b : pointers.values()) {
            if (b == btn) n++;
        }
        return n;
    }

    private void send() {
        if (debugLog) android.util.Log.i("PhoneKB-GP", "axes="+lx+","+ly+","+rx+","+ry+" buttons="+mask);
        if (hid == null) return;
        int hat = hatFromMask(dirMask);
        if (hat == HAT_NEUTRAL && padStickHatCompat && lx*lx + ly*ly > 28*28) {
            hat = ((int)Math.round(Math.atan2(lx, -ly) * 4 / Math.PI)) & 7;
        }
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
        final boolean originalStickHat = padStickHatCompat;
        final float originalPadScale = padScale;
        final float originalBtnScale = btnScale;
        final boolean originalCompat = hatCompat;
        final int originalTouch = touchMode;
        final boolean originalMoveOnly = touchMoveOnly;
        final boolean originalHaptics = haptics;
        final boolean originalFast = fastMode;
        final int originalAxis = stickAxisMode;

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

        TextView position = new TextView(ctx);
        position.setText("编辑按键位置  ·  拖动调整，点整组切换 ABXY 单键");
        position.setTextColor(Ui.ACCENT);
        position.setTextSize(13);
        position.setMinHeight(dpi(48));
        position.setGravity(android.view.Gravity.CENTER_VERTICAL);
        position.setOnClickListener(v -> { dialog.dismiss(); editXbox(); });
        box.addView(position);

        TextView mapEntry = new TextView(ctx);
        mapEntry.setMinHeight(dpi(48));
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
        fsEntry.setText("进入全屏手柄 · 点顶部中央 ⋯ 退出");
        fsEntry.setTextColor(Ui.ACCENT);
        fsEntry.setTextSize(12);
        fsEntry.setPadding(0, dpi(land ? 6 : 10), 0, 0);
        fsEntry.setOnClickListener(v -> {
            dialog.dismiss();
            setFullscreen(true);
        });
        box.addView(fsEntry);


        final boolean[] stickHatHolder = {padStickHatCompat};
        LinearLayout stickHatRow = segment(ctx, new String[]{"关", "开"}, padStickHatCompat ? 1 : 0, which -> {
            stickHatHolder[0] = which == 1;
            setPadStickHatCompat(stickHatHolder[0]);
        });
        addOption(box, ctx, "摇杆同时发方向键", stickHatRow, land, land ? 7 : 12);

        LinearLayout.LayoutParams padLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        padLp.topMargin = land ? dpi(9) : dpi(14);
        box.addView(settingsLabel(ctx, "双摇杆与十字键大小"), padLp);
        box.addView(sliderRow(ctx, padScale, this::setPadScale));

        LinearLayout.LayoutParams btnLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        btnLp.topMargin = land ? dpi(7) : dpi(12);
        box.addView(settingsLabel(ctx, "按键大小（ABXY / 肩键 / 菜单键）"), btnLp);
        box.addView(sliderRow(ctx, btnScale, this::setBtnScale));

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

        TextView hint = new TextView(ctx);
        hint.setText("左摇杆可同时发送方向键。右摇杆默认 RX/RY，如需改用 Z/RZ，请在对方设备忘记手机后重新配对。");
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
            setPadStickHatCompat(originalStickHat);
            setPadScale(originalPadScale);
            setBtnScale(originalBtnScale);
            setHatCompat(originalCompat);
            setTouchMode(originalTouch);
            setTouchMoveOnly(originalMoveOnly);
            setHaptics(originalHaptics);
            setFastMode(originalFast);
            setStickAxisMode(originalAxis);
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
