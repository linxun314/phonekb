package com.phonekb;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;

/** The main pad has a shortcut row, a narrow wheel and three navigation keys.
 * Compact overlays skip the shortcuts. The keyboard split uses just the pad. */
public class ControlPadView extends View {

    public interface Listener {
        void onToggleNumpad();
        void onToggleKeyboard();
    }

    public static final int OVERLAY_NONE = 0;
    public static final int OVERLAY_NUMPAD = 1;
    public static final int OVERLAY_KEYBOARD = 2;

    private static final int PRESS_NUMPAD = 0;
    private static final int PRESS_KEYBOARD = 1;
    private static final int PRESS_BACK = 2;
    private static final int PRESS_HOME = 3;
    private static final int PRESS_RECENTS = 4;
    private static final int PRESS_SCROLL_UP = 5;
    private static final int PRESS_SCROLL_DOWN = 6;
    private static final int PRESS_MENU = 7;

    private final PadController.Output hid;
    private final PadController pad;
    private final boolean compact;
    private final StripOptions options;
    private boolean movingRail;
    private float grabX,grabY,railDx,railDy;
    private final Runnable editRail = this::beginRailEdit;

    private void beginRailEdit() {
        if (!stripDown || !stripGrab || stripDragged) return;
        movingRail = true;
        railDx = stripRect.centerX()-grabX;
        railDy = stripRect.centerY()-grabY;
        performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
        invalidate();
    }

    public void showStripSettings() { options.show(this::refreshRail); }

    private void refreshRail() {
        options.place(padRect,stripRect,unit);
        float arrow = Math.min(48*unit,stripRect.height()/3);
        scrollUpRect.set(stripRect.left,stripRect.top,stripRect.right,stripRect.top+arrow);
        scrollDownRect.set(stripRect.left,stripRect.bottom-arrow,stripRect.right,stripRect.bottom);
        stripThumbRect.setEmpty();
        invalidate();
    }
    private boolean portraitPage;
    private final Glass glass;
    private final Paint frost = Ui.fill(Glass.INK);
    private final RectF surface = new RectF();
    private float[] dots = new float[0];

    public void setPortraitPage(boolean enabled) { portraitPage = enabled; }
    private final boolean padOnly;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private Listener listener;
    private int overlay = OVERLAY_NONE;

    private final Paint ink = Ui.fill(Ui.TEXT);
    private final Paint line = Ui.fill(Ui.TEXT);
    private final Paint label;
    private final Paint pressed = Ui.fill(Ui.KEY_PRESSED);
    private final RectF symbol = new RectF();
    private final Path trail = new Path();
    private final float unit;

    private final RectF numpadRect = new RectF();
    private final RectF keyboardRect = new RectF();
    private final RectF menuRect = new RectF();
    private final RectF padRect = new RectF();
    private final RectF scrollUpRect = new RectF();
    private final RectF scrollDownRect = new RectF();
    /** 两颗箭头键 + 中间的缝 = 一整条「滚轮条」（v0.39.2）。 */
    private final RectF stripRect = new RectF();
    private final RectF backRect = new RectF();
    private final RectF homeRect = new RectF();
    private final RectF recentsRect = new RectF();
    private final RectF sensChipRect = new RectF();
    private final RectF gestChipRect = new RectF();
    private int pressedKey = -1;
    private int scrollDir;
    private boolean padActive;
    // 滚轮条状态（v0.39.2）：按住不动 = 慢速连滚，上下拖动 = 跟手滚轮。
    private boolean stripDown;
    private boolean stripDragged;
    /** 这次按下是不是真的按在滑块上（v0.40.0：只有抓到滑块才跟着手指走）。 */
    private boolean stripGrab;
    /** 按下时落在哪一半（+1 上 / -1 下）：v0.43.0 起「点滑块不拖」也按这个方向发一格。 */
    private int stripTapDir;
    /** 这次按下是不是落在上下箭头里（箭头已经发过一格，抬手时不要再补）。 */
    private boolean stripArrowDown;
    /** 按下点的 y：拖动判定（>6 dp）以它为起点，避免点箭头后原地抖一下就算拖动。 */
    private float stripDownY;
    /** 滑块当前所在的矩形（drawStrip 里更新），用于判断手指有没有抓到滑块。 */
    private final RectF stripThumbRect = new RectF();
    private float stripLastY;
    private float stripAcc;
    private float stripVel;
    private long stripLastAt;
    private float stripTouchY;
    private int stripTicks;
    private int flingDir;
    private int flingLeft;

    /** 待发的滚轮格数（正 = 手指往上）；队列上限见 STRIP_QUEUE_MAX。 */
    private int stripQueue;
    private boolean stripQueueRunning;
    private static final int STRIP_QUEUE_MAX = 6;

    /** Hold cadence is user-configurable (慢 180 / 中 120 / 快 70 ms), see PointerSettings. */
    private final Runnable scrollRepeat = new Runnable() {
        @Override
        public void run() {
            if (scrollDir != 0) {
                hid.mouseWheel(scrollDir);
                handler.postDelayed(this, PointerSettings.scrollHoldMs());
            }
        }
    };

    /**
     * 滚轮平滑队列：拖动只往 stripQueue 里加格数，这里按固定节拍一格一格发出去。
     * 以前是「一帧算几步就一口气发几步」，主机同时收到 2–3 格会跳一下，还会撞蓝牙通道上限。
     */
    private final Runnable stripQueueRun = new Runnable() {
        @Override
        public void run() {
            if (stripQueue == 0) {
                stripQueueRunning = false;
                return;
            }
            int s = stripQueue > 0 ? 1 : -1;
            stripQueue -= s;
            hid.mouseWheel(PadGestures.natural() ? -s : s);
            stripTicks++;
            if (stripTicks >= PointerSettings.STRIP_HAPTIC_EVERY) {
                stripTicks = 0;
                if (PointerSettings.stripHaptic()) haptic();
            }
            if (stripQueue != 0) {
                handler.postDelayed(this, Math.max(4, PointerSettings.stripSmoothMs()));
            } else {
                stripQueueRunning = false;
            }
        }
    };

    /** 往平滑队列里加格数（超上限丢最老的，宁可少滚一点也不要越滚越延迟）。 */
    private void enqueueStrip(int steps) {
        if (steps == 0) return;
        stripQueue += steps;
        if (stripQueue > STRIP_QUEUE_MAX) stripQueue = STRIP_QUEUE_MAX;
        if (stripQueue < -STRIP_QUEUE_MAX) stripQueue = -STRIP_QUEUE_MAX;
        if (!stripQueueRunning) {
            stripQueueRunning = true;
            handler.post(stripQueueRun);
        }
    }

    /** 快速甩一下后的惯性：再补几格滚轮（可选，默认关）。 */
    private final Runnable stripFlingRun = new Runnable() {
        @Override
        public void run() {
            if (flingLeft <= 0) return;
            flingLeft--;
            hid.mouseWheel(flingDir);
            if (flingLeft > 0) handler.postDelayed(this, 45);
        }
    };

    public ControlPadView(Context context, HidManager hid) {
        this(context, hid, false, false);
    }

    /**
     * @param compact hides the left overlay-toggle column (digits / keyboard / menu),
     *                used by the touchpad overlay opened from the keyboard page.
     */
    public ControlPadView(Context context, HidManager hid, boolean compact) {
        this(context, hid, compact, false);
    }

    /**
     * @param padOnly draws only the big trackpad card (no scroll column, no bottom nav,
     *                no left toggles). Used as the top half of the portrait keyboard page.
     */
    public ControlPadView(Context context, PadController.Output hid, boolean compact, boolean padOnly) {
        super(context);
        this.hid = hid;
        this.compact = compact;
        options = new StripOptions(context);
        this.padOnly = padOnly;
        pad = new PadController(this, hid);
        unit = getResources().getDisplayMetrics().density;
        glass = new Glass(unit);
        label = Ui.text(context, 14, Ui.TEXT);
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeCap(Paint.Cap.ROUND);
        PointerSettings.init(context);
        PadGestures.init(context);
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    /** Highlights the left toggle matching the currently open overlay. */
    public void setOverlay(int mode) {
        overlay = mode;
        invalidate();
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        float width = w / unit, height = h / unit;
        if (padOnly) {
            padRect.set(0, 0, w, h);
        } else {
            float top = compact || portraitPage ? 0 : 48;
            float bottom = height - Math.min(76, Math.max(48, height * .1f));
            if (!compact && !portraitPage) {
                row(0, top, width, numpadRect, keyboardRect, menuRect, gestChipRect, sensChipRect);
            }
            row(bottom, height, width, backRect, homeRect, recentsRect);
            padRect.set(0, top * unit, w, bottom * unit);
            refreshRail();
        }
        pad.setPadBounds(padRect);
        surface.set(10 * unit, 3 * unit, w - 10 * unit, padRect.bottom - 4 * unit);
        int nx = Math.max(0, (int)(padRect.width() / unit - 40) / 19);
        int ny = Math.max(0, (int)(padRect.height() / unit - 36) / 19);
        dots = new float[2 * nx * ny];
        int i = 0;
        for (int y = 0; y < ny; y++) for (int x = 0; x < nx; x++) {
            dots[i++] = padRect.centerX() + (x - (nx - 1) / 2f) * 19 * unit;
            dots[i++] = padRect.centerY() + (y - (ny - 1) / 2f) * 19 * unit;
        }
    }

    private void row(float top, float bottom, float width, RectF... cells) {
        float step = width / cells.length;
        for (int i = 0; i < cells.length; i++) {
            cells[i].set(step * i * unit, top * unit, step * (i + 1) * unit, bottom * unit);
        }
    }

    private void button(Canvas c, RectF area, int glyph, boolean down) {
        float half = Math.min(19 * unit, Math.min(area.width(), area.height()) * .42f);
        float x = area.centerX(), y = area.centerY();
        if (down) c.drawCircle(x, y, half, pressed);
        symbol.set(x - half, y - half, x + half, y + half);
        Icons.draw(c, glyph, symbol, ink);
    }

    @Override protected void onDraw(Canvas c) {
        super.onDraw(c);
        if (portraitPage) glass.panel(c, surface, 30 * unit, false);
        if ((portraitPage || padOnly) && dots.length > 0) {
            frost.setColor(0x35495799);
            frost.setStrokeWidth(1.2f * unit);
            frost.setStrokeCap(Paint.Cap.ROUND);
            c.drawPoints(dots, frost);
        }
        if (!compact && !portraitPage) {
            if (pressedKey == PRESS_NUMPAD || overlay == OVERLAY_NUMPAD)
                c.drawCircle(numpadRect.centerX(), numpadRect.centerY(), 20 * unit, pressed);
            Ui.textCenter(c, "123", numpadRect.centerX(), numpadRect.centerY(), label);
            button(c, keyboardRect, Icons.KEYS, pressedKey == PRESS_KEYBOARD || overlay == OVERLAY_KEYBOARD);
            button(c, menuRect, Icons.MENU, pressedKey == PRESS_MENU);
            label.setColor(PadGestures.on() ? Ui.TEXT : Ui.TEXT_DIM);
            Ui.textCenter(c, PadGestures.on() ? "手势" : "已关", gestChipRect.centerX(), gestChipRect.centerY(), label);
            label.setColor(Ui.TEXT);
            Ui.textCenter(c, PointerSettings.speedLabel(getContext()), sensChipRect.centerX(), sensChipRect.centerY(), label);
        }
        if (!padOnly) {
            button(c, backRect, Icons.BACK, pressedKey == PRESS_BACK);
            button(c, homeRect, Icons.HOME, pressedKey == PRESS_HOME);
            button(c, recentsRect, Icons.RECENTS, pressedKey == PRESS_RECENTS);
            drawStrip(c);
        }
        // Local touch feedback only. Never claim to know the remote cursor position.
        if (padActive && !PointerSettings.fast()) {
            c.save();
            c.clipRect(padRect);
            line.setStrokeWidth(1.5f * unit);
            c.drawCircle(contactX, contactY, 21 * unit, line);
            c.restore();
        } else if ((portraitPage || padOnly) && padRect.height() > 100 * unit) {
            c.save();
            c.translate(padRect.centerX(), padRect.centerY());
            c.scale(unit, unit);
            trail.rewind();
            trail.moveTo(-8,-16); trail.lineTo(12,1); trail.lineTo(4,2);
            trail.lineTo(9,12); trail.lineTo(4,15); trail.lineTo(-2,4);
            trail.lineTo(-8,10); trail.close();
            frost.setColor(0x408582c8);
            c.drawPath(trail,frost);
            c.translate(0,-2);
            frost.setColor(0xffffffff);
            c.drawPath(trail,frost);
            c.restore();
        }
    }

    private float contactX, contactY;
    private boolean forwardTouch(MotionEvent event) {
        boolean handled = pad.onTouch(event);
        if (!PointerSettings.fast()) {
            contactX = event.getX();
            contactY = event.getY();
            postInvalidateOnAnimation();
        }
        return handled;
    }

    public void showSensitivityDialog() {
        SensitivityDialog.show(getContext(), this::invalidate);
    }

    private void haptic() {
        performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
    }

    /**
     * 手指是不是按在滑块上（命中区比滑块本身放宽一圈，方便抓）。
     * stripThumbRect 只在绘制时更新；还没画过时按轨道中心兜底。
     */
    private boolean stripThumbHit(float x, float y) {
        float half = Math.max(24 * unit, stripThumbRect.height() / 2 + 6 * unit);
        float center = stripThumbRect.isEmpty() ? stripRect.centerY() : stripThumbRect.centerY();
        return stripRect.contains(x,y) && Math.abs(y - center) <= half;
    }

    /**
     * 滚轮条按下：
     * <ul>
     *   <li><b>抓住滑块（grab = true）</b>：v0.40.2 起 <b>彻底屏蔽上下键</b> —— 不发任何滚轮
     *       报文、不点箭头、也不排连滚，只有手指真的移动满一格才发（完全跟手）。</li>
     *   <li><b>点箭头 / 点轨道空白（grab = false）</b>：立刻发一格，并把箭头点亮；按住 150 ms
     *       后进入连续慢滚。</li>
     * </ul>
     *
     * @param tapDir 点一下要发哪一格（上半区 = +1 往上，下半区 = -1 往下）
     * @param grab   手指是不是按在滑块上：只有 true 才会跟着手指拖动
     */
    private void beginStrip(float y, int tapDir, boolean grab) {
        PointerSettings.init(getContext());
        handler.removeCallbacks(stripFlingRun);
        flingLeft = 0;
        stripDown = true;
        stripGrab = grab;
        stripDragged = false;
        stripAcc = 0f;
        stripVel = 0f;
        stripTicks = 0;
        stripLastY = y;
        stripDownY = y;
        stripTapDir = tapDir;
        stripLastAt = SystemClock.uptimeMillis();
        if (grab) {
            haptic();
            // 抓滑块：上下键完全静默（不发格、不亮箭头、不排连滚），滑块跟着手指走。
            stripTouchY = y;
            scrollDir = 0;
            pressedKey = -1;
            handler.removeCallbacks(scrollRepeat);
            if (HidManager.timingLogging()) {
                Log.i("PhoneKB-Pad", "strip grab press: arrows muted, no wheel");
            }
            invalidate();
            return;
        }
        stripTouchY = y; // 点箭头 / 轨道：滑块留在中间，这里只是记录手指位置
        scrollDir = tapDir;
        pressedKey = tapDir > 0 ? PRESS_SCROLL_UP : PRESS_SCROLL_DOWN;
        hid.mouseWheel(tapDir);
        haptic();
        handler.removeCallbacks(scrollRepeat);
        // 第一次重复稍微等一会儿：先把「点一下」和「按住」区分开，再进入连续慢速滚动
        handler.postDelayed(scrollRepeat, 150);
        invalidate();
    }

    /** 滚轮条拖动：手指每走 stripStepDp 就发一格滚轮（只有抓住滑块时才跟手）。 */
    private void moveStrip(float y) {
        if (!stripGrab) return; // 点的是箭头 / 轨道空白：只保留「按住连滚」，滑块不动
        long now = SystemClock.uptimeMillis();
        float dt = Math.max(1f, now - stripLastAt);
        float dy = y - stripLastY;
        stripVel = stripVel * 0.6f + (dy / dt) * 0.4f;
        stripLastY = y;
        stripLastAt = now;
        stripTouchY = y;
        float step = Ui.dp(getContext(), PointerSettings.stripStepDp());
        if (step <= 0f) return;
        stripAcc -= dy; // 手指往上走记为正
        int steps = 0;
        while (stripAcc >= step) {
            steps++;
            stripAcc -= step;
        }
        while (stripAcc <= -step) {
            steps--;
            stripAcc += step;
        }
        if (steps == 0) {
            invalidate();
            return;
        }
        if (!stripDragged) {
            stripDragged = true;
            handler.removeCallbacks(scrollRepeat);
            scrollDir = 0;
        }
        // v0.40.2：拖滑块时不点亮任何箭头（箭头只属于「点箭头 / 点轨道」的那条路）。
        if (HidManager.timingLogging()) {
            Log.i("PhoneKB-Pad", "strip drag steps=" + steps + " (arrows stay dark)");
        }
        enqueueStrip(steps);
        invalidate();
    }

    /** 抬手：停连滚；开了惯性且是快速甩动时，再补几格。 */
    private void endStrip(boolean allowFling) {
        handler.removeCallbacks(editRail);
        if (movingRail) {
            if (allowFling) options.save(); else options.load();
            movingRail = false;
            allowFling = false;
            refreshRail();
        }
        handler.removeCallbacks(scrollRepeat);
        boolean wasDown = stripDown;
        stripDown = false;
        scrollDir = 0;
        pressedKey = -1;
        // v0.43.0：按在滑块上但没拖（单击）也发一格 —— 以前这条完全静默，用户以为滑块坏了。
        if (wasDown && allowFling && stripGrab && !stripDragged && !stripArrowDown) {
            hid.mouseWheel(stripTapDir);
            if (HidManager.timingLogging()) {
                Log.i("PhoneKB-Pad", "strip thumb tap -> wheel " + stripTapDir);
            }
        }
        if (wasDown && allowFling && stripDragged && stripVel != 0f && stripQueue == 0) {
            startStripFling(stripVel);
        }
        stripVel = 0f;
        stripDragged = false;
        stripGrab = false;
        stripArrowDown = false;
        invalidate();
    }

    private void startStripFling(float vel) {
        if (!PointerSettings.stripFling()) return;
        float dp = Math.max(0.5f, Ui.dp(getContext(), 1f));
        float dpPerMs = Math.abs(vel) / dp;
        int ticks = Math.round(dpPerMs * 4f);
        if (ticks <= 0) return;
        if (ticks > 4) ticks = 4;
        // 手指往下 = moveStrip 里的负方向，滚轮方向跟它保持一致。
        int dir = vel > 0f ? -1 : 1;
        flingDir = PadGestures.natural() ? -dir : dir;
        flingLeft = ticks;
        handler.removeCallbacks(stripFlingRun);
        handler.postDelayed(stripFlingRun, 40);
    }

    /**
     * 滚轮条（v0.40.0，macOS 胶囊滑块 F 版）：磨砂胶囊轨道 + 顶部一道很淡的高光 + 上下两个细
     * chevron + 一根常驻的 30 dp 磨砂白滑块（中间三条细纹）。按住拖动时滑块变亮、变粗一点点并
     * 跟着手指走，对应方向的箭头同时提亮；断开时整体压暗。
     */
    private void drawStrip(Canvas c) {
        if (stripRect.isEmpty()) return;
        button(c, scrollUpRect, Icons.UP_ARROW, pressedKey == PRESS_SCROLL_UP);
        button(c, scrollDownRect, Icons.DOWN_ARROW, pressedKey == PRESS_SCROLL_DOWN);
        boolean grab = stripDown && stripGrab;
        float x = stripRect.centerX(), top = scrollUpRect.bottom, bottom = scrollDownRect.top;
        float half = Math.min((bottom - top) / 2, (grab ? 42 : 36) * unit);
        float y = grab && !movingRail ? Math.max(top + half, Math.min(bottom - half, stripTouchY)) : stripRect.centerY();
        float r = Math.min(stripRect.width()/2, (options.width/2f + (grab ? 2 : 0))*unit);
        if (r <= 0 || half <= 0) return;
        frost.setColor(0x248583bf);
        c.drawRoundRect(x-r,top,x+r,bottom,r,r,frost);
        stripThumbRect.set(x - r, y - half, x + r, y + half);
        frost.setColor(grab ? 0xffb2a4ff : 0xffffffff);
        c.drawRoundRect(stripThumbRect, r, r, frost);
        frost.setColor(0xff918db7);
        for (int i = -1; i <= 1; i++) c.drawLine(x-5*unit,y+i*4*unit,x+5*unit,y+i*4*unit,frost);
    }

    /**
     * 调试用：把滚轮条摆成「正在拖动」的样子（pct = 0..100 手指在条上的位置），
     * 4 秒后自动复原。截图验证用，MIUI 上没法用 adb 模拟真实触摸。
     */
    public void debugShowStripActive(int pct) {
        if (stripRect.isEmpty()) return;
        int p = Math.max(0, Math.min(100, pct));
        stripDown = true;
        stripGrab = true;
        stripDragged = true;
        stripTouchY = stripRect.top + stripRect.height() * p / 100f;
        pressedKey = -1; // v0.40.2：拖滑块时上下键不点亮
        invalidate();
        handler.postDelayed(() -> {
            stripDown = false;
            stripGrab = false;
            stripDragged = false;
            pressedKey = -1;
            invalidate();
        }, 4000);
    }

    /**
     * 调试用：模拟「点了箭头」的样子 —— 箭头提亮、滑块留在中间一动不动（v0.40.0）。
     */
    public void debugShowStripTap(int dir) {
        if (stripRect.isEmpty()) return;
        stripDown = true;
        stripGrab = false;
        stripDragged = false;
        pressedKey = dir >= 0 ? PRESS_SCROLL_UP : PRESS_SCROLL_DOWN;
        invalidate();
        handler.postDelayed(() -> {
            stripDown = false;
            pressedKey = -1;
            invalidate();
        }, 4000);
    }

    /**
     * 调试用（v0.40.2）：走真实的「抓住滑块按下」路径 —— 用来证明这时候
     * 一个滚轮报文都不发（配 --ei hidlog 1 看 logcat 里有没有 sent id=3）、箭头也不亮。
     */
    public void debugGrabPress() {
        if (stripRect.isEmpty()) return;
        float y = stripRect.centerY() + Ui.dp(getContext(), 6);
        beginStrip(y, +1, true);
        handler.postDelayed(() -> endStrip(false), 6000); // long enough to screenshot
    }

    /**
     * 调试用（v0.43.0）：走真实分支验证「点上下箭头一定发滚轮」——
     * 1 = 点上半箭头，2 = 点下半箭头，3 = 点滑块中间（不拖）。配 --ei hidlog 1 看 logcat。
     */
    public void debugStripSendTest(int which) {
        if (stripRect.isEmpty()) return;
        float y;
        int dir;
        if (which == 1) {
            y = scrollUpRect.centerY();
            dir = 1;
            stripArrowDown = true;
        } else if (which == 2) {
            y = scrollDownRect.centerY();
            dir = -1;
            stripArrowDown = true;
        } else {
            y = stripRect.centerY();
            dir = 1;
            stripArrowDown = false;
        }
        stripDownY = y;
        stripTapDir = dir;
        stripGrab = false;
        stripDragged = false;
        stripDown = true;
        beginStrip(y, dir, false);
        android.util.Log.i("PhoneKB-Pad", "striptest which=" + which + " onArrow=" + stripArrowDown
                + " y=" + Math.round(y) + " dir=" + dir);
        handler.postDelayed(() -> endStrip(true), 240);
    }

    private void resetPressed() {
        pressedKey = -1;
        invalidate();
    }

    void cancelInput() {
        pad.cancel();
        padActive = false;
        handler.removeCallbacks(stripFlingRun);
        handler.removeCallbacks(stripQueueRun);
        stripQueue = 0;
        stripQueueRunning = false;
        endStrip(false);
    }

    @Override protected void onVisibilityChanged(View changedView, int visibility) {
        super.onVisibilityChanged(changedView, visibility);
        if (visibility != VISIBLE && pad != null) cancelInput();
        if (visibility == VISIBLE && options != null && !padOnly) { options.load(); refreshRail(); }
    }

    @Override protected void onDetachedFromWindow() {
        cancelInput();
        super.onDetachedFromWindow();
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN: {
                float x = e.getX();
                float y = e.getY();
                if (padOnly) {
                    if (padRect.contains(x, y)) {
                        padActive = true;
                        return forwardTouch(e);
                    }
                    return true;
                }
                if (!compact && !portraitPage) {
                    if (numpadRect.contains(x, y)) {
                        pressedKey = PRESS_NUMPAD;
                        haptic();
                        if (listener != null) listener.onToggleNumpad();
                        invalidate();
                        return true;
                    }
                    if (keyboardRect.contains(x, y)) {
                        pressedKey = PRESS_KEYBOARD;
                        haptic();
                        if (listener != null) listener.onToggleKeyboard();
                        invalidate();
                        return true;
                    }
                    if (menuRect.contains(x, y)) {
                        pressedKey = PRESS_MENU;
                        hid.tapConsumer(HidConstants.CONSUMER_MENU);
                        haptic();
                        invalidate();
                        return true;
                    }
                }
                if (!sensChipRect.isEmpty() && sensChipRect.contains(x, y)) {
                    haptic();
                    showSensitivityDialog();
                    return true;
                }
                if (!gestChipRect.isEmpty() && gestChipRect.contains(x, y)) {
                    boolean next = !PadGestures.on();
                    PadGestures.setOn(getContext(), next);
                    haptic();
                    invalidate();
                    android.widget.Toast.makeText(getContext(),
                            next ? "已开启触控板手势"
                                    : "已关闭触控板手势（只剩移动 / 点击 / 双指滚动）",
                            android.widget.Toast.LENGTH_SHORT).show();
                    return true;
                }
                if (!stripRect.isEmpty() && stripRect.contains(x, y)) {
                    // 点上半区 = 上一格，下半区 = 下一格。
                    // v0.40.0：只有手指真的落在滑块上才进入「抓着滑」；点箭头 / 点轨道空白
                    // 时滑块一动不动，只让箭头提亮（不然滑块会跟着乱跳）。
                    // v0.43.0：落在上下箭头里永远算「点箭头」（立刻发一格），不会再被滑块命中区吃掉。
                    boolean onArrow = scrollUpRect.contains(x, y) || scrollDownRect.contains(x, y);
                    boolean grab = !onArrow && stripThumbHit(x, y);
                    if (grab) {
                        grabX=x; grabY=y;
                        handler.removeCallbacks(stripQueueRun);
                        stripQueueRunning=false; stripQueue=0;
                        handler.postDelayed(editRail,500);
                    }
                    stripArrowDown = onArrow;
                    beginStrip(y, y < stripRect.centerY() ? 1 : -1, grab);
                    return true;
                }
                if (backRect.contains(x, y)) {
                    pressedKey = PRESS_BACK;
                    hid.tapConsumer(HidConstants.CONSUMER_AC_BACK);
                    haptic();
                    invalidate();
                    return true;
                }
                if (homeRect.contains(x, y)) {
                    pressedKey = PRESS_HOME;
                    hid.tapConsumer(HidConstants.CONSUMER_AC_HOME);
                    haptic();
                    invalidate();
                    return true;
                }
                if (recentsRect.contains(x, y)) {
                    pressedKey = PRESS_RECENTS;
                    hid.tapCombo(HidConstants.MOD_LEFT_GUI, HidConstants.KEY_TAB);
                    haptic();
                    invalidate();
                    return true;
                }
                if (padRect.contains(x, y)) {
                    padActive = true;
                    return forwardTouch(e);
                }
                return true;
            }
            case MotionEvent.ACTION_POINTER_DOWN:
            case MotionEvent.ACTION_POINTER_UP:
            case MotionEvent.ACTION_MOVE: {
                if (padActive) return forwardTouch(e);
                if (stripDown) {
                    if (movingRail) {
                        options.move(padRect,stripRect,e.getX()+railDx,e.getY()+railDy,unit);
                        refreshRail();
                        return true;
                    }
                    if (stripGrab && !stripDragged && !stripArrowDown) {
                        if (Math.hypot(e.getX()-grabX,e.getY()-grabY) <= 5*unit) return true;
                        handler.removeCallbacks(editRail);
                        stripDragged = true;
                    }
                    if (!stripGrab) {
                        // v0.43.0：本来点的是箭头 / 轨道空白，只要手指纵向移动超过 6 dp 就转成拖动，
                        // 这样「抓着滑块滑」和「按在箭头附近滑」都能滚，滑块不再只能靠正中那 74 dp 抓。
                        if (Math.abs(e.getY() - stripDownY) > Ui.dp(getContext(), 6f)) {
                            stripGrab = true;
                            stripDragged = true;
                            stripLastY = stripDownY;
                            stripLastAt = SystemClock.uptimeMillis();
                            stripAcc = 0f;
                            handler.removeCallbacks(scrollRepeat);
                            scrollDir = 0;
                            pressedKey = -1;
                            if (HidManager.timingLogging()) {
                                Log.i("PhoneKB-Pad", "strip: press turned into drag");
                            }
                        }
                    }
                    moveStrip(e.getY());
                    return true;
                }
                return true;
            }
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL: {
                if (padActive) {
                    boolean handled = forwardTouch(e);
                    padActive = false;
                    resetPressed();
                    return handled;
                }
                endStrip(e.getActionMasked() == MotionEvent.ACTION_UP);
                resetPressed();
                return true;
            }
            default:
                return true;
        }
    }
}
