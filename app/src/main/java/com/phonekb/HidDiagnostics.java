package com.phonekb;

import android.content.Intent;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import java.util.function.Consumer;

/** Synthetic HID input for the existing adb test commands. */
final class HidDiagnostics {
    private HidDiagnostics() {}

    /**
     * Debug: drive the pointer at 240 Hz for a few seconds (`--ei mousetest 1`) so the report
     * cadence can be measured on the host side without touching the screen.
     */
    static void startMouseStress(HidManager hid, Consumer<String> notifyUser, int durationMs) {
        final Handler handler = new Handler(Looper.getMainLooper());
        final long end = android.os.SystemClock.uptimeMillis() + durationMs;
        handler.postDelayed(new Runnable() {
            int tick;

            @Override
            public void run() {
                if (hid == null || android.os.SystemClock.uptimeMillis() > end) {
                    notifyUser.accept("指针压力测试结束");
                    return;
                }
                tick++;
                int dx = (tick % 20 < 10) ? 3 : -3;
                hid.mouseMove(dx, 0);
                handler.postDelayed(this, 4);
            }
        }, 800);
    }

    /**
     * Debug: walk every gamepad control one at a time (`--ei gpsweep 1`) so the host's
     * 「游戏控制器 → 属性 → 测试」 page can be checked key by key. Each step is toasted and logged.
     */
    static void startGamepadSweep(HidManager hid, Consumer<String> notifyUser) {
        final int[] masks = {HidConstants.GP_A, HidConstants.GP_B, HidConstants.GP_X, HidConstants.GP_Y,
                HidConstants.GP_L1, HidConstants.GP_R1, HidConstants.GP_L2, HidConstants.GP_R2,
                HidConstants.GP_SELECT, HidConstants.GP_START,
                0, 0, 0, 0, 0, 0, 0, 0};
        final int[] hats = {15, 15, 15, 15, 15, 15, 15, 15, 15, 15, 0, 1, 2, 3, 4, 5, 6, 7};
        final String[] names = {"A", "B", "X", "Y", "L1", "R1", "LT", "RT", "SELECT", "START",
                "方向 上", "方向 右上", "方向 右", "方向 右下", "方向 下", "方向 左下", "方向 左", "方向 左上"};
        final Handler handler = new Handler(Looper.getMainLooper());
        handler.postDelayed(new Runnable() {
            int step = -1;

            @Override
            public void run() {
                step++;
                if (step >= names.length) step = 0;
                if (hid == null) return;
                hid.sendGamepadFull(masks[step], hats[step], 0, 0, 0, 0);
                Log.i("PhoneKB", "gpsweep " + (step + 1) + "/" + names.length + " " + names[step]);
                notifyUser.accept("手柄自检 " + (step + 1) + "/" + names.length + "：" + names[step]);
                handler.postDelayed(() -> {
                    if (hid != null) hid.sendGamepadFull(0, 15, 0, 0, 0, 0);
                }, 520);
                handler.postDelayed(this, 900);
            }
        }, 600);
    }

    static void runTests(Intent intent, HidManager hid) {
        int gpTest = intent.getIntExtra("gptest", 0);
        if (gpTest > 0) {
            new Thread(() -> runGamepadSelfTest(hid, gpTest), "gamepad-self-test").start();
        }
        // Debug/test hook: N fast keyboard taps (down, 8 ms, up) so logcat can prove that every
        // keyboard edge reaches the host (before v0.41 newest-wins swallowed the down report).
        int kbTest = intent.getIntExtra("kbtest", 0);
        if (kbTest > 0) {
            new Thread(() -> {
                HidManager manager = hid;
                if (manager == null) return;
                sleepQuietly(1200);
                for (int i = 0; i < kbTest; i++) {
                    Log.i("PhoneKB-KB", "kbtest tap " + i);
                    manager.keyboardPress(0, HidConstants.KEY_A);
                    sleepQuietly(8);
                    manager.keyboardRelease();
                    sleepQuietly(150);
                }
            }, "keyboard-self-test").start();
        }
        // Debug/test hook: fire the brightness consumer usages so the host can capture them
        // with "adb shell getevent" (adb cannot tap the on-screen brightness keys).
        if (intent.getIntExtra("brighttest", 0) == 1) {
            new Thread(() -> {
                if (hid == null) return;
                sleepQuietly(1200);
                for (int i = 0; i < 2; i++) {
                    hid.tapConsumer(HidConstants.CONSUMER_BRIGHTNESS_INCREMENT);
                    sleepQuietly(600);
                    hid.tapConsumer(HidConstants.CONSUMER_BRIGHTNESS_DECREMENT);
                    sleepQuietly(600);
                }
            }, "brightness-self-test").start();
        }
    }

    /** Debug only: presses every gamepad control once so a host-side getevent log can verify it. */
    private static void runGamepadSelfTest(HidManager manager, int mode) {
        if (manager == null) return;
        Thread self = Thread.currentThread();
        sleepQuietly(1800);
        int[] buttons = {HidConstants.GP_A, HidConstants.GP_B, HidConstants.GP_X, HidConstants.GP_Y,
                HidConstants.GP_L1, HidConstants.GP_R1, HidConstants.GP_SELECT, HidConstants.GP_START};
        int[] dirs = {HidConstants.GP_UP, HidConstants.GP_RIGHT, HidConstants.GP_DOWN, HidConstants.GP_LEFT};
        if (mode == 1 || mode == 3) {
            for (int b : buttons) {
                if (self.isInterrupted()) return;
                gamepadPulse(manager, b);
            }
        }
        if (mode == 2 || mode == 3) {
            for (int b : dirs) {
                if (self.isInterrupted()) return;
                gamepadPulse(manager, b);
            }
        }
        if (mode == 4) {
            gamepadPulse(manager, HidConstants.GP_UP | HidConstants.GP_RIGHT);
            gamepadPulse(manager, HidConstants.GP_DOWN | HidConstants.GP_LEFT);
        }
        if (mode == 5) {
            for (int hat = 0; hat <= 7; hat++) {
                if (self.isInterrupted()) return;
                manager.sendGamepadHat(hat);
                sleepQuietly(400);
                manager.sendGamepadHat(0x0F);
                sleepQuietly(250);
            }
        }
        if (mode == 6) {
            // 30 taps, 120 ms apart: a human tap cadence. Host side must see all 30 press edges.
            for (int i = 0; i < 30; i++) {
                if (self.isInterrupted()) return;
                manager.sendGamepad(HidConstants.GP_A);
                sleepQuietly(26);
                manager.sendGamepad(0);
                sleepQuietly(94);
            }
        }
        if (mode == 7) {
            // 10 taps, 55 ms apart: faster than any host poll window - stress test for the queue.
            for (int i = 0; i < 10; i++) {
                if (self.isInterrupted()) return;
                manager.sendGamepad(HidConstants.GP_A);
                sleepQuietly(20);
                manager.sendGamepad(0);
                sleepQuietly(35);
            }
        }
        if (mode == 9) {
            // Every control once, with the full 4-axis report (both sticks) included.
            int[] keys = {HidConstants.GP_A, HidConstants.GP_B, HidConstants.GP_X, HidConstants.GP_Y,
                    HidConstants.GP_L1, HidConstants.GP_R1, HidConstants.GP_L2, HidConstants.GP_R2,
                    HidConstants.GP_SELECT, HidConstants.GP_START,
                    HidConstants.GP_UP, HidConstants.GP_DOWN, HidConstants.GP_LEFT, HidConstants.GP_RIGHT};
            for (int k : keys) {
                if (self.isInterrupted()) return;
                manager.sendGamepadFull(k, 0x0F, 0, 0, 0, 0);
                sleepQuietly(180);
                manager.sendGamepadFull(0, 0x0F, 0, 0, 0, 0);
                sleepQuietly(120);
            }
            // left stick sweep, then right stick sweep
            for (int i = -3; i <= 3; i++) {
                if (self.isInterrupted()) return;
                manager.sendGamepadFull(0, 0x0F, i * 40, 0, 0, 0);
                sleepQuietly(120);
            }
            for (int i = -3; i <= 3; i++) {
                if (self.isInterrupted()) return;
                manager.sendGamepadFull(0, 0x0F, 0, 0, i * 40, 0);
                sleepQuietly(120);
            }
            for (int i = -3; i <= 3; i++) {
                if (self.isInterrupted()) return;
                manager.sendGamepadFull(0, 0x0F, 0, 0, 0, i * 40);
                sleepQuietly(120);
            }
        }
        if (mode == 10) {
            // right stick only: does the host see ABS_RX / ABS_RY at all?
            for (int i = 0; i < 5; i++) {
                if (self.isInterrupted()) return;
                manager.sendGamepadFull(0, 0x0F, 0, 0, 100, 0);
                sleepQuietly(300);
                manager.sendGamepadFull(0, 0x0F, 0, 0, -100, 0);
                sleepQuietly(300);
                manager.sendGamepadFull(0, 0x0F, 0, 0, 0, 100);
                sleepQuietly(300);
                manager.sendGamepadFull(0, 0x0F, 0, 0, 0, -100);
                sleepQuietly(300);
            }
            manager.sendGamepadFull(0, 0x0F, 0, 0, 0, 0);
        }
        if (mode == 8) {
            // Flood the queue exactly like an active joystick would, then press A. The press must
            // not wait behind the backlog: legacy FIFO queued it, the coalescing sender does not.
            for (int i = 0; i < 200; i++) {
                manager.sendGamepadFull(0, 0x0F, (i % 200) - 100, 0, 0, 0);
            }
            manager.sendGamepad(HidConstants.GP_A);
            sleepQuietly(120);
            manager.sendGamepad(0);
        }
        manager.sendGamepad(0);
        Log.i("PhoneKB-GP", "self-test done mode=" + mode
                + " drops=" + HidManager.takeDropCount() + " retries=" + HidManager.takeRetryCount());
    }

    private static void gamepadPulse(HidManager manager, int mask) {
        manager.sendGamepad(mask);
        sleepQuietly(320);
        manager.sendGamepad(0);
        sleepQuietly(240);
    }

    private static void sleepQuietly(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

}
