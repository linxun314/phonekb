package com.phonekb;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.text.TextUtils;
import android.util.DisplayMetrics;
import android.util.Log;
import android.view.Gravity;
import android.view.Menu;
import android.view.MotionEvent;
import android.view.Window;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

public class MainActivity extends Activity {

    private static final String TAG = "PhoneKB";

    private static final String[] TAB_NAMES = {"键盘", "触控板", "媒体", "手柄", "双手"};
    private static final int TAB_KEYBOARD = 0;
    private static final int TAB_TOUCHPAD = 1;
    private static final int TAB_MEDIA = 2;
    private static final int TAB_GAMEPAD = 3;
    private static final int TAB_TWOHAND = 4;

    private static final int OVERLAY_NONE = 0;
    private static final int OVERLAY_NUMPAD = 1;
    private static final int OVERLAY_KEYBOARD = 2;
    private static final int OVERLAY_TOUCHPAD = 3;

    private static final int REQ_PERM = 100;
    private static final int REQ_ENABLE = 101;
    private static final int REQ_DISCOVERABLE = 102;

    private HidManager hid;
    private SharedPreferences prefs;

    private LinearLayout chrome;
    private FrameLayout contentFrame;
    private FrameLayout overlayLayer;
    private LinearLayout overlayPanel;
    private TextView overlayTitle;
    private NumpadView numpadView;
    private KeyboardView overlayKeyboard;
    private ControlPadView overlayTouchpad;
    private TextView statusDot;
    private TextView statusTitle;
    private TextView remotePill;
    private boolean requestingRemote;

    @Override protected void onResume() {
        super.onResume();
        remoteHandler.removeCallbacks(checkRemoteExit);
        VolumeRemoteService.onChange=this::refreshRemote;
        if (requestingRemote) {
            requestingRemote=false;
            if (VolumeRemoteService.available() || remotePermissionGranted())
                VolumeRemoteService.arm(true);
        }
        refreshRemote();
    }

    private final Handler remoteHandler=new Handler(Looper.getMainLooper());
    private final Runnable checkRemoteExit=()->{
        boolean interactive=getSystemService(android.os.PowerManager.class).isInteractive();
        boolean locked=getSystemService(android.app.KeyguardManager.class).isKeyguardLocked();
        android.util.Log.i("PhoneKB-Remote","stopped interactive="+interactive+" locked="+locked);
        if (interactive && !locked) VolumeRemoteService.arm(false);
    };

    @Override protected void onStop() {
        if (isFinishing()) VolumeRemoteService.arm(false);
        else if (!isChangingConfigurations() && VolumeRemoteService.requested())
            remoteHandler.postDelayed(checkRemoteExit,900);
        super.onStop();
    }

    private void refreshRemote() {
        if (remotePill==null) return;
        boolean on=VolumeRemoteService.enabled();
        remotePill.setText(on?"● 息屏遥控":"☾ 息屏遥控");
        remotePill.setSelected(on);
        remotePill.setContentDescription("息屏遥控"+(on?"已开启":"已关闭")+"，长按设置");
        remotePill.setTextColor(on?0xff483982:Glass.INK);
        remotePill.setBackground(Ui.roundedStroke(this,on?0xffd6d0ff:0x77ffffff,0xeeffffff,1,24));
    }

    private boolean remotePermissionGranted() {
        String list=android.provider.Settings.Secure.getString(getContentResolver(),
                android.provider.Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        if (list==null) return false;
        android.content.ComponentName service=new android.content.ComponentName(this,VolumeRemoteService.class);
        for (String item:list.split(":"))
            if (service.equals(android.content.ComponentName.unflattenFromString(item))) return true;
        return false;
    }

    private void toggleRemote() {
        if (VolumeRemoteService.available()) {
            VolumeRemoteService.arm(!VolumeRemoteService.enabled());
            refreshRemote();
            if (VolumeRemoteService.enabled()) toast("保持在 PhoneKB，息屏后用音量键翻页");
            return;
        }
        new AlertDialog.Builder(this).setTitle("开启息屏遥控")
                .setMessage("请在系统无障碍设置中开启「PhoneKB 息屏遥控」。系统会允许服务过滤按键，应用只处理音量键，不读取屏幕内容或保存按键记录。连接设备后在本页息屏，音量＋向上、音量－向下。亮屏或切走应用恢复音量控制。部分系统会拦截息屏按键。")
                .setNegativeButton("取消",null).setPositiveButton("前往设置",(dialog,which)->{
                    try {
                        requestingRemote=true;
                        startActivity(new Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS));
                    } catch (android.content.ActivityNotFoundException ex) {
                        requestingRemote=false;
                        toast("请手动打开系统无障碍设置");
                    }
                }).show();
    }

    private void remoteOptions() { remoteOptions(false); }

    private void remoteOptions(boolean previewVideo) {
        SharedPreferences p=getSharedPreferences(VolumeRemoteService.PREFS,MODE_PRIVATE);
        LinearLayout box=new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20),dp(8),dp(20),dp(8));
        android.widget.Spinner mode=new android.widget.Spinner(this);
        mode.setAdapter(new android.widget.ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,
                new String[]{"上下方向键","Page Up / Page Down","鼠标滚轮","左右方向键","短视频模式"}));
        mode.setSelection(previewVideo ? VideoScroll.MODE : p.getInt("mode",0));
        box.addView(mode,-1,dp(52));
        android.widget.Spinner strength=new android.widget.Spinner(this);
        strength.setAdapter(new android.widget.ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,
                new String[]{"滑动力度 · 轻度","滑动力度 · 标准","滑动力度 · 强力"}));
        strength.setSelection(p.getInt("video_strength",1));
        strength.setVisibility(mode.getSelectedItemPosition()==VideoScroll.MODE?View.VISIBLE:View.GONE);
        box.addView(strength,-1,dp(48));
        mode.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            public void onItemSelected(android.widget.AdapterView<?> parent,View v,int index,long id) {
                strength.setVisibility(index==VideoScroll.MODE?View.VISIBLE:View.GONE);
            }
            public void onNothingSelected(android.widget.AdapterView<?> parent) {}
        });
        android.widget.CheckBox reverse=new android.widget.CheckBox(this);
        android.widget.CheckBox repeat=new android.widget.CheckBox(this);
        android.widget.CheckBox vibrate=new android.widget.CheckBox(this);
        reverse.setText("反转音量键方向");
        reverse.setChecked(p.getBoolean("reverse",false));
        repeat.setText("长按连续翻页");
        repeat.setChecked(p.getBoolean("repeat",true));
        vibrate.setText("翻页振动");
        vibrate.setChecked(p.getBoolean("vibrate",false));
        box.addView(reverse,-1,dp(48));
        box.addView(repeat,-1,dp(48));
        android.widget.Spinner speed=new android.widget.Spinner(this);
        int[] times={250,500,750,1000};
        speed.setAdapter(new android.widget.ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,
                new String[]{"连翻间隔 250 毫秒","连翻间隔 500 毫秒","连翻间隔 750 毫秒","连翻间隔 1 秒"}));
        speed.setSelection(p.getInt("interval",500)/250-1);
        speed.setEnabled(repeat.isChecked());
        repeat.setOnCheckedChangeListener((button,checked)->speed.setEnabled(checked));
        box.addView(speed,-1,dp(48));
        box.addView(vibrate,-1,dp(48));
        ScrollView scroll=new ScrollView(this);
        scroll.addView(box);
        new AlertDialog.Builder(this).setTitle("息屏遥控").setView(scroll)
                .setNegativeButton("取消",null).setPositiveButton("保存",(dialog,which)->
                        p.edit().putInt("mode",mode.getSelectedItemPosition())
                        .putInt("video_strength",strength.getSelectedItemPosition())
                        .putBoolean("reverse",reverse.isChecked()).putBoolean("repeat",repeat.isChecked())
                        .putBoolean("vibrate",vibrate.isChecked())
                        .putInt("interval",times[speed.getSelectedItemPosition()]).apply()).show();
    }

    private ModePanel modePanel;
    private LinearLayout keyboardUpper;
    private TextView padOptions;
    private LinearLayout root;
    private TextView more;
    private Community community;
    private final TextView[] tabs = new TextView[TAB_NAMES.length];
    private TextView footer;
    private TextView swapPill;
    private boolean twoHandSwapped;
    /** 平板模式 = Android tablet; 电脑模式 = Windows PC. Same Bluetooth HID link either way. */
    private boolean pcMode;

    private final View[] pages = new View[TAB_NAMES.length];
    private KeyboardView keyboardView;
    private ControlPadView touchpadView;
    private MediaView mediaView;
    private GamepadView gamepadView;
    /** 进全屏手柄前是不是竖屏（退出时还原用，v0.43.0）。 */
    private int previousOrientation;
    /** 手柄全屏状态（锁横屏会重建 Activity，必须用字段带着走）。 */
    private boolean gamepadFullscreen;
    private TwoHandView twoHandView;

    private FrameLayout oneHandContainer;
    private OneHandDeckView deckView;
    private LinearLayout thumbContainer;
    private FrameLayout thumbEmpty;
    private KeyboardView thumbKeyboard;

    private boolean landscape;
    private boolean oneHandMode;
    private boolean thumbMode;
    private boolean rightHanded = true;
    private int currentTab = TAB_KEYBOARD;
    private int overlay = OVERLAY_NONE;

    private static final float SPLIT_DEFAULT = 0.42f;
    private static final float SPLIT_MIN = 0.30f;
    private static final float SPLIT_MAX = 0.62f;
    private static final float[] SPLIT_SNAPS = {0.38f, 0.42f, 0.5f};

    private static final float DOCK_TOUCH_DEFAULT = 1f;
    private static final float DOCK_TOUCH_MIN = 0.45f;
    private static final float DOCK_MEDIA_DEFAULT = 1f;
    private static final float DOCK_MEDIA_MIN = 0.55f;

    private float kbSplit = SPLIT_DEFAULT;
    private LinearLayout splitColumn;
    private ControlPadView splitPadView;
    private View splitKeyboardCard;
    private SplitHandleView splitHandle;
    private DockPage touchDock;
    private DockPage mediaDock;

    private final HidManager.Listener hidListener = new HidManager.Listener() {
        @Override
        public void onHidStatus(int state, String title, String detail) {
            applyStatus();
        }
    };

    /** Debug-only override: pretend this display is narrower (adb --ei simw). */
    private int simWidthDp;
    /** Debug-only override: pretend the system font scale is different (adb --ef simfont). */
    private float simFontScale;

    private final Runnable retryIfError = new Runnable() {
        @Override
        public void run() {
            if (hid == null) return;
            // Tap the status text to retry: a hard error restarts the profile, anything that is
            // not connected just re-attempts the last host (and resets the reconnect backoff).
            if (Build.VERSION.SDK_INT >= 31 && checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT)
                    != PackageManager.PERMISSION_GRANTED) { ensurePermission(); return; }
            if (hid.getState() == HidManager.STATE_ERROR) hid.start();
            else if (!hid.isConnected()) hid.retryConnect();
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        // Adaptive UI: read the debug simulation extras before anything calls Ui.dp().
        Intent launchIntent = getIntent();
        simWidthDp = launchIntent != null ? launchIntent.getIntExtra("simw", 0) : 0;
        simFontScale = launchIntent != null ? launchIntent.getFloatExtra("simfont", 0f) : 0f;
        int uiSizeExtra = launchIntent != null ? launchIntent.getIntExtra("uisize", -1) : -1;
        if (uiSizeExtra >= 0 && uiSizeExtra <= Ui.UI_SIZE_LARGE) {
            Ui.writeManualMode(this, uiSizeExtra);
        }
        Ui.setSimulation(simWidthDp, simFontScale);
        Ui.init(this);
        PointerSettings.init(this);
        PadGestures.init(this);
        // Draw edge-to-edge and let installInsetsPadding() turn the reported insets into
        // padding. That is the only reliable way to be correct on notch/gesture-bar devices.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            getWindow().setDecorFitsSystemWindows(false);
        }
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if (launchIntent != null && launchIntent.getBooleanExtra("wake", false)) {
            // Debug extra (--ez wake true): force the display on so adb screencap works
            // even when the phone has gone to sleep.
            setTurnScreenOn(true);
            setShowWhenLocked(true);
        }
        getWindow().setStatusBarColor(Ui.BG);
        getWindow().setNavigationBarColor(Ui.BG);
        prefs = getSharedPreferences("phonekb", MODE_PRIVATE);
        rightHanded = prefs.getBoolean("right_handed", true);
        // 单手 page removed in v0.37.6; a leftover true pref would hide every tab with no way back.
        oneHandMode = false;
        if (prefs.getBoolean("one_hand", false)) prefs.edit().putBoolean("one_hand", false).apply();
        twoHandSwapped = prefs.getBoolean("twohand_swapped", false);
        currentTab = Math.max(0, Math.min(TAB_NAMES.length - 1, prefs.getInt("last_tab", TAB_KEYBOARD)));
        landscape = getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE;
        kbSplit = Math.max(SPLIT_MIN, Math.min(SPLIT_MAX,
                prefs.getFloat("kb_split_full", SPLIT_DEFAULT)));
        pcMode = prefs.getInt("device_mode", 0) == 1;
        GamepadView.setNeutralHat(prefs.getInt("gp_null_hat", 0x0F));
        PointerSettings.init(this);
        HidManager.mouseGapMs = PointerSettings.reportMs();

        hid = HidManager.get(this);
        hid.setListener(hidListener);

        community = new Community(this, prefs);
        setContentView(buildUi());
        applyStatus();
        applyModeVisibility();
        applyIntentExtras(getIntent());
        if (currentTab == TAB_GAMEPAD && !getIntent().hasExtra("tab")) gamepadView.setFullscreen(true);
        startKeepAlive();
        maybeShowFirstRunHelp();
        community.checkIfDue();
        if (contentFrame != null) contentFrame.post(this::applyImmersive);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        if (intent == null) return;
        int newSimW = intent.getIntExtra("simw", simWidthDp);
        float newSimF = intent.getFloatExtra("simfont", simFontScale);
        boolean hasUiSize = intent.hasExtra("uisize");
        if (hasUiSize) {
            Ui.writeManualMode(this, intent.getIntExtra("uisize", Ui.readManualMode(this)));
        }
        setIntent(intent);
        if (hasUiSize || newSimW != simWidthDp
                || Math.abs(newSimF - simFontScale) > 0.001f) {
            // Metrics changed: rebuild every view from scratch so the new scale is applied
            // everywhere (view sizes are baked in at construction time).
            recreate();
            return;
        }
        applyIntentExtras(intent);
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        Ui.setSimulation(simWidthDp, simFontScale);
        Ui.init(this);
        landscape = newConfig.orientation == Configuration.ORIENTATION_LANDSCAPE;
        int keepOverlay = overlay;
        setContentView(buildUi());
        applyStatus();
        applyModeVisibility();
        setOverlay(keepOverlay);
        if (contentFrame != null) contentFrame.post(this::applyImmersive);
    }

    @Override
    protected void onStart() {
        super.onStart();
        ensurePermission();
    }

    @Override
    protected void onPause() {
        // Leaving the foreground must not leave a key/button held on the host (Windows keeps it lit otherwise).
        if (touchpadView != null) touchpadView.cancelInput();
        if (splitPadView != null) splitPadView.cancelInput();
        if (overlayTouchpad != null) overlayTouchpad.cancelInput();
        if (twoHandView != null) twoHandView.cancelInput();
        if (hid != null) hid.releaseAllInputs();
        if (gamepadView != null) gamepadView.releaseAll();
        VolumeRemoteService.onChange=null;
        super.onPause();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) {
            applyImmersive();
            if (padOptions != null) padOptions.setText(PointerSettings.speedLabel(this));
        }
    }

    @Override
    protected void onDestroy() {
        // Do NOT unregister HID or stop KeepAliveService here: MIUI destroys the activity
        // when it goes to background, which used to drop the HID registration and made the
        // tablet silently lose keyboard/mouse input. KeepAliveService owns the HID lifetime.
        super.onDestroy();
    }

    // ------------------------------------------------------------------- UI

    private View buildUi() {
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.BG);

        chrome = new LinearLayout(this);
        chrome.setOrientation(LinearLayout.VERTICAL);
        buildChrome();
        root.addView(chrome, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        contentFrame = new FrameLayout(this);
        buildContent();
        buildOverlay();
        root.addView(contentFrame, new LinearLayout.LayoutParams(-1, 0, 1f));
        modePanel = null;
        if (!landscape) {
            modePanel = new ModePanel(this, TAB_NAMES, this::selectTab);
            root.addView(modePanel, new LinearLayout.LayoutParams(-1,
                    Math.round(78 * getResources().getDisplayMetrics().density)));
        }

        footer = new TextView(this);
        footer.setText("PhoneKB v0.59.1 · 蓝牙 HID · 平板 / 电脑 · 键盘 / 触控板 / 媒体 / 手柄");
        footer.setTextColor(Ui.TEXT_DIM);
        footer.setTextSize(11);
        footer.setGravity(Gravity.CENTER);
        footer.setPadding(0, dp(3), 0, dp(3));
        // The footer is hidden in both orientations: in portrait the keyboard is docked to
        // the very bottom, so there is no room (and no need) for a status line.
        footer.setVisibility(View.GONE);
        root.addView(footer, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // Window insets: instead of guessing status-bar heights, pad the real root view with
        // whatever the system reports (cutouts, gesture bar, foldable hinge included). This
        // keeps the layout correct on every device the app might be installed on.
        installInsetsPadding(root);

        // Narrow-screen simulation: run the exact same UI on a narrower, left-aligned strip
        // of this display, so layout problems are reachable from adb without another phone.
        int sim = Ui.simulatedWidthDp();
        if (sim > 0 && sim < Ui.realWidthDp()) {
            FrameLayout holder = new FrameLayout(this);
            holder.setBackgroundColor(Ui.BG);
            DisplayMetrics dm = getResources().getDisplayMetrics();
            // In portrait the simulated window is exactly sim dp wide. In landscape the same
            // device would be wider by its aspect ratio, so scale the width accordingly.
            int designWidthDp = sim;
            if (landscape) {
                float realLandscapeDp = dm.widthPixels / Math.max(1f, dm.density);
                designWidthDp = Math.round(sim * realLandscapeDp / Math.max(1f, Ui.realWidthDp()));
            }
            int simPx = Math.min(dm.widthPixels, Math.max(dp(240), Math.round(Ui.dp(this, designWidthDp))));
            FrameLayout.LayoutParams holderLp = new FrameLayout.LayoutParams(
                    simPx, ViewGroup.LayoutParams.MATCH_PARENT);
            holderLp.gravity = Gravity.START | Gravity.TOP;
            holder.addView(root, holderLp);
            return holder;
        }
        return root;
    }

    /** Pads {@code view} by the real system bar / cutout insets (API 30+ and legacy). */
    private void installInsetsPadding(View view) {
        if (view == null) return;
        view.setOnApplyWindowInsetsListener((v, insets) -> {
            int left;
            int top;
            int right;
            int bottom;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                android.graphics.Insets cut = insets.getInsets(WindowInsets.Type.displayCutout());
                android.graphics.Insets bars = insets.getInsets(WindowInsets.Type.systemBars());
                left = Math.max(cut.left, bars.left);
                top = Math.max(cut.top, bars.top);
                right = Math.max(cut.right, bars.right);
                bottom = Math.max(cut.bottom, bars.bottom);
            } else {
                left = insets.getSystemWindowInsetLeft();
                top = insets.getSystemWindowInsetTop();
                right = insets.getSystemWindowInsetRight();
                bottom = insets.getSystemWindowInsetBottom();
            }
            if (v.getPaddingLeft() != left || v.getPaddingTop() != top
                    || v.getPaddingRight() != right || v.getPaddingBottom() != bottom) {
                v.setPadding(left, top, right, bottom);
            }
            return insets;
        });
        view.requestApplyInsets();
    }

    private void buildChrome() {
        int hit = Math.round(48 * getResources().getDisplayMetrics().density);
        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(12), 0, dp(3), 0);
        chrome.addView(bar, new LinearLayout.LayoutParams(-1, landscape ? hit : Math.max(hit, dp(60))));
        statusDot = new TextView(this) {
            final android.graphics.Paint stroke = Ui.fill(Glass.INK);
            final android.graphics.Path mark = new android.graphics.Path();
            @Override protected void onDraw(android.graphics.Canvas c) {
                c.save();
                c.translate(getWidth()/2f,getHeight()/2f);
                float d = getResources().getDisplayMetrics().density;
                c.scale(d,d);
                stroke.setColor(getCurrentTextColor());
                stroke.setStyle(android.graphics.Paint.Style.STROKE);
                stroke.setStrokeWidth(1.8f);
                mark.rewind();
                mark.moveTo(-6,-6); mark.lineTo(5,5); mark.lineTo(0,10);
                mark.lineTo(0,-10); mark.lineTo(5,-5); mark.lineTo(-6,6);
                c.drawPath(mark,stroke);
                c.restore();
            }
        };
        statusDot.setLayoutParams(new LinearLayout.LayoutParams(dp(18),hit));
        bar.addView(statusDot);
        statusTitle = plainText("未连接", landscape ? 14 : 18, Ui.TEXT);
        statusTitle.setPadding(dp(8), 0, dp(4), 0);
        statusTitle.setSingleLine(true);
        statusTitle.setEllipsize(TextUtils.TruncateAt.END);
        statusTitle.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        statusTitle.setOnClickListener(v -> showDeviceSheet());
        statusDot.setOnClickListener(v -> showDeviceSheet());
        statusDot.setContentDescription("蓝牙设备管理");
        statusTitle.setOnLongClickListener(v -> { showDeviceSheet(); return true; });
        bar.addView(statusTitle, new LinearLayout.LayoutParams(0, -1, 1.5f));
        remotePill=plainText("",13,Glass.INK);
        remotePill.setGravity(Gravity.CENTER);
        remotePill.setSingleLine();
        Ui.autoSize(remotePill,13,10);
        remotePill.setOnClickListener(v->toggleRemote());
        remotePill.setOnLongClickListener(v->{ remoteOptions(); return true; });
        bar.addView(remotePill,Math.round(hit*1.9f),hit);
        refreshRemote();
        for (int i = 0; i < tabs.length; i++) {
            tabs[i] = null;
            if (!landscape) continue;
            final int index = i;
            TextView tab = plainText(TAB_NAMES[i], 14, Ui.TEXT);
            tab.setSingleLine();
            Ui.autoSize(tab, 14, 10);
            tab.setOnClickListener(v -> selectTab(index));
            tabs[i] = tab;
            bar.addView(tab, new LinearLayout.LayoutParams(hit, -1, .25f));
        }
        swapPill = plainText("互换", 13, Ui.TEXT);
        swapPill.setOnClickListener(v -> toggleTwoHandSwap());
        bar.addView(swapPill, hit, hit);
        IconView rotate = new IconView(this, Icons.ROTATE, Ui.TEXT);
        rotate.setContentDescription("旋转，长按跟随系统");
        rotate.setOnClickListener(v -> toggleOrientation());
        rotate.setOnLongClickListener(v -> { resetOrientationToSystem(); return true; });
        bar.addView(rotate, hit, hit);
        PowerButtonView power = new PowerButtonView(this);
        power.setListener(() -> hid.tapConsumer(HidConstants.CONSUMER_POWER));
        bar.addView(power, hit, hit);
        more = plainText("⋯", 24, Glass.INK);
        more.setSingleLine();
        more.setContentDescription("更多");
        more.setOnClickListener(this::showActions);
        bar.addView(more, hit, hit);
        refreshSwapPill();
    }

    private void showActions(View anchor) {
        PopupMenu menu = new PopupMenu(this, anchor);
        String[] items = {hid.isConnected() ? "配对新设备" : "开始配对",
                pcMode ? "切换到平板模式" : "切换到电脑模式", "重新连接", "更多设置",
                "使用说明", "问题反馈", "版本与更新"};
        for (int i = 0; i < items.length; i++) menu.getMenu().add(0, i+1, i, items[i]);
        if (hid.isConnected()) menu.getMenu().findItem(3).setVisible(false);
        menu.setOnMenuItemClickListener(item -> {
            switch (item.getItemId()) {

                case 1: beginPairing(); break;
                case 2: setPcMode(!pcMode); break;
                case 3: retryIfError.run(); break;
                case 4: showMoreSettingsDialog(); break;
                case 5: showHelpDialog(); break;
                case 6: community.feedback(TAB_NAMES[currentTab], pcMode); break;
                case 7: community.settings(); break;
            }
            return true;
        });
        menu.show();
    }

    private TextView plainText(String text, float sp, int color) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(sp);
        tv.setTextColor(color);
        tv.setGravity(Gravity.CENTER);
        tv.setTypeface(android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL));
        return tv;
    }

    private int dp(float value) {
        return (int) Ui.dp(this, value);
    }

    private void showModeMenu(View anchor) {
        PopupMenu menu = new PopupMenu(this, anchor);
        menu.getMenu().add(Menu.NONE, 0, 0, "平板（Android）");
        menu.getMenu().add(Menu.NONE, 1, 1, "电脑（Windows）");
        menu.setOnMenuItemClickListener(item -> {
            setPcMode(item.getItemId() == 1);
            return true;
        });
        menu.show();
    }

    private void buildContent() {
        if (contentFrame == null) return;
        splitColumn = null;
        keyboardUpper = null;
        splitPadView = null;
        splitKeyboardCard = null;
        splitHandle = null;
        padOptions = null;
        touchDock = null;
        mediaDock = null;
        keyboardView = new KeyboardView(this, hid);
        keyboardView.setPanelBackground(Ui.KEYBOARD);
        keyboardView.setLayout(prefs.getInt("kb_layout", KeyboardView.LAYOUT_PHONE));
        keyboardView.setListener(layout -> {
            prefs.edit().putInt("kb_layout", layout).apply();
            toast(layout == KeyboardView.LAYOUT_COMPUTER ? "已切换到电脑布局"
                    : layout == KeyboardView.LAYOUT_PHONE_T9 ? "已切换到手机九键（拼音）"
                    : "已切换到手机布局（26 键）");
        });
        keyboardView.setTouchpadAction(() -> toggleOverlay(OVERLAY_TOUCHPAD));
        keyboardView.setPcMode(pcMode);
        touchpadView = new ControlPadView(this, hid);
        touchpadView.setPortraitPage(!landscape);
        touchpadView.setListener(new ControlPadView.Listener() {
            @Override
            public void onToggleNumpad() {
                toggleOverlay(OVERLAY_NUMPAD);
            }

            @Override
            public void onToggleKeyboard() {
                toggleOverlay(OVERLAY_KEYBOARD);
            }
        });
        mediaView = new MediaView(this, hid);
        mediaView.setPcMode(pcMode);
        if (!landscape) {
            mediaView.setToolpadRow(true);
            mediaView.setTouchpadAction(() -> toggleOverlay(OVERLAY_TOUCHPAD));
        }
        gamepadView = new GamepadView(this, hid);
        // v0.43.0: 全屏手柄 = 收起顶栏 / 页签 / 底栏，锁横屏，进沉浸式；退出时全部还原。
        gamepadView.setFullscreenListener(full -> {
            gamepadFullscreen = full;
            refreshChrome();
            if (chrome != null) chrome.setVisibility(full ? View.GONE : View.VISIBLE);
            if (footer != null) footer.setVisibility(View.GONE);
            if (full) {
                previousOrientation = getRequestedOrientation();
                setRequestedOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE);
            } else {
                setRequestedOrientation(previousOrientation);
            }
            if (contentFrame != null) contentFrame.post(this::applyImmersive);
        });
        if (gamepadFullscreen) gamepadView.restoreFullscreen();
        twoHandView = new TwoHandView(this, hid);
        twoHandView.setListener(new TwoHandView.Listener() {
            @Override
            public void onToggleNumpad() {
                toggleOverlay(OVERLAY_NUMPAD);
            }

            @Override
            public void onToggleKeyboard() {
                toggleOverlay(OVERLAY_KEYBOARD);
            }
        });
        // Portrait: the keyboard page becomes touchpad (top) + docked keyboard (bottom)
        // so the keys keep normal phone-keyboard proportions instead of stretching.
        pages[TAB_KEYBOARD] = landscape ? keyboardView : buildPortraitKeyboardPage();
        if (landscape) {
            pages[TAB_TOUCHPAD] = touchpadView;
            pages[TAB_MEDIA] = mediaView;
        } else {
            touchDock = new DockPage("dock_touch_full", DOCK_TOUCH_DEFAULT, DOCK_TOUCH_MIN);
            pages[TAB_TOUCHPAD] = buildDockPage(touchDock, touchpadView);
            mediaDock = new DockPage("dock_media_full", DOCK_MEDIA_DEFAULT, DOCK_MEDIA_MIN);
            pages[TAB_MEDIA] = buildDockPage(mediaDock, mediaView);
        }
        pages[TAB_GAMEPAD] = gamepadView;
        pages[TAB_TWOHAND] = twoHandView;
        twoHandView.setSwapped(twoHandSwapped);
        for (View page : pages) {
            page.setVisibility(View.GONE);
            contentFrame.addView(page, matchParent());
        }

        oneHandContainer = new FrameLayout(this);
        oneHandContainer.setVisibility(View.GONE);
        contentFrame.addView(oneHandContainer, matchParent());

        deckView = new OneHandDeckView(this, hid);
        deckView.setListener(this::switchToThumbKeyboard);
        deckView.setRightHanded(rightHanded);
        oneHandContainer.addView(deckView, matchParent());

        thumbContainer = new LinearLayout(this);
        oneHandContainer.addView(thumbContainer, matchParent());
        thumbEmpty = new FrameLayout(this);
        buildThumbEmpty();
        thumbKeyboard = new KeyboardView(this, hid, true);
        applyOneHandLayout();
    }

    /**
     * Portrait keyboard page: a bare touchpad card on top and the keyboard docked to the
     * bottom, with a draggable divider between them so the user can trade height between
     * the two halves. The ratio is remembered across launches.
     */
    private View buildPortraitKeyboardPage() {
        splitColumn = new LinearLayout(this);
        splitColumn.setOrientation(LinearLayout.VERTICAL);


        splitPadView = new ControlPadView(this, hid, true, true);
        splitPadView.setBackground(Ui.rounded(this, Ui.KEYBOARD, 24));
        keyboardUpper = new LinearLayout(this);
        keyboardUpper.setOrientation(LinearLayout.VERTICAL);
        ModePanel shortcuts = new ModePanel(this, TAB_NAMES, this::selectTab);
        shortcuts.select(TAB_KEYBOARD,false);
        keyboardUpper.addView(shortcuts, -1, Math.round(78 * getResources().getDisplayMetrics().density));
        keyboardUpper.addView(splitPadView, new LinearLayout.LayoutParams(-1,0,1));
        splitColumn.addView(keyboardUpper, new LinearLayout.LayoutParams(-1,0,kbSplit));

        splitHandle = new SplitHandleView(this);
        splitHandle.setShare(kbSplit);
        splitHandle.setListener(new SplitHandleView.Listener() {
            @Override
            public void onDrag(float rawY) {
                dragPortraitSplit(rawY);
            }

            @Override
            public void onCommit() {
                prefs.edit().putFloat("kb_split_full", kbSplit).apply();
            }

            @Override
            public void onReset() {
                applyPortraitSplit(SPLIT_DEFAULT);
                prefs.edit().putFloat("kb_split_full", SPLIT_DEFAULT).apply();
                toast("已恢复默认比例");
            }
        });
        splitColumn.addView(splitHandle, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, splitHandleHeightPx()));

        FrameLayout keyboardCard = new FrameLayout(this);
        keyboardCard.setBackground(Ui.roundedTop(this, Ui.SURFACE, 22));
        keyboardCard.setClipToOutline(true);
        keyboardView.setPanelBackground(Ui.KEYBOARD);
        keyboardCard.addView(keyboardView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        splitKeyboardCard = keyboardCard;
        LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f - kbSplit);
        splitColumn.addView(keyboardCard, cardLp);
        return splitColumn;
    }

    private int splitHandleHeightPx() {
        return Math.round(48 * getResources().getDisplayMetrics().density);
    }

    /**
     * Portrait dock page: the controls sit on the bottom inside a resizable panel and
     * the area above it is left empty, so the whole function area can be pulled down
     * into comfortable thumb reach. The divider sits on the panel's top edge.
     */
    private View buildDockPage(DockPage page, View content) {
        page.share = Math.max(page.min, Math.min(page.max, prefs.getFloat(page.key, page.def)));
        page.column = new LinearLayout(this);
        page.column.setOrientation(LinearLayout.VERTICAL);

        FrameLayout blankFrame = new FrameLayout(this);
        page.blank = blankFrame;
        page.column.addView(blankFrame, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f - page.share));

        page.handle = new SplitHandleView(this);
        page.handle.setDockMode(true, page.min, page.max);
        page.handle.setShare(page.share);
        page.handle.setListener(new SplitHandleView.Listener() {
            @Override
            public void onDrag(float rawY) {
                dragDockPage(page, rawY);
            }

            @Override
            public void onCommit() {
                prefs.edit().putFloat(page.key, page.share).apply();
            }

            @Override
            public void onReset() {
                applyDockShare(page, page.def);
                prefs.edit().putFloat(page.key, page.def).apply();
                toast("已恢复默认比例");
            }
        });
        LinearLayout heading = new LinearLayout(this);
        heading.setGravity(Gravity.CENTER_VERTICAL);
        heading.setPadding(dp(16),0,dp(10),0);
        boolean track = page == touchDock;
        TextView title = plainText(track ? "触控板" : "媒体", 26, Glass.INK);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        heading.addView(title);
        page.handle.setContentDescription("拖动调整高度，双击复位");
        heading.addView(page.handle, new LinearLayout.LayoutParams(0,-1,1));
        if (track) {
            padOptions = plainText( PointerSettings.speedLabel(this), 16, Ui.TEXT_DIM);
            android.graphics.drawable.Drawable controls = new android.graphics.drawable.Drawable() {
                private final android.graphics.Paint pen = Ui.fill(0xff65677a);
                private final android.graphics.RectF area = new android.graphics.RectF();
                @Override public void draw(android.graphics.Canvas c) {
                    area.set(getBounds());
                    Icons.draw(c,Icons.SETTINGS,area,pen);
                }
                @Override public void setAlpha(int alpha) { pen.setAlpha(alpha); }
                @Override public void setColorFilter(android.graphics.ColorFilter filter) { pen.setColorFilter(filter); }
                @Override public int getOpacity() { return android.graphics.PixelFormat.TRANSLUCENT; }
            };
            controls.setBounds(0,0,dp(26),dp(26));
            padOptions.setCompoundDrawables(controls,null,null,null);
            padOptions.setContentDescription("触控板设置与手势");
            padOptions.setOnClickListener(v -> showPadOptions());
            heading.addView(padOptions, new LinearLayout.LayoutParams(Math.max(dp(90),splitHandleHeightPx()), -1));
        }
        page.column.addView(heading, new LinearLayout.LayoutParams(-1, splitHandleHeightPx()));

        FrameLayout panel = new FrameLayout(this);
        panel.addView(content, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        // Keep six media rows or five pad bands reachable on short screens.
        // Re-evaluate on size changes without overwriting the user's saved preference.
        page.column.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, priorRight, ob) -> {
            if (b - t != ob - ot) applyDockShare(page, page.share);
        });
        page.panel = panel;
        page.column.addView(panel, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, page.share));
        return page.column;
    }

    /** Maps a raw finger Y to the docked-panel share while the divider is dragged. */
    private void dragDockPage(DockPage page, float rawY) {
        if (page.column == null || page.column.getHeight() <= 0) return;
        int[] location = new int[2];
        page.column.getLocationOnScreen(location);
        float available = page.column.getHeight() - splitHandleHeightPx();
        if (available <= 0) return;
        float dividerCenter = rawY - location[1] - splitHandleHeightPx() / 2f;
        applyDockShare(page, 1f - dividerCenter / available);
    }

    /** Applies the docked-panel share (percent of the content area) to the layout. */
    private void applyDockShare(DockPage page, float share) {
        float available = page.column.getHeight() - splitHandleHeightPx();
        float required = (page == mediaDock ? 288 : 240) * getResources().getDisplayMetrics().density;
        float min = available > 0 ? Math.max(page.min, required / available) : page.min;
        share = Math.min(page.max, Math.max(min, share));
        page.share = share;
        if (page.blank != null) {
            LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) page.blank.getLayoutParams();
            float blankWeight = 1f - share;
            if (lp.weight != blankWeight) {
                lp.weight = blankWeight;
                page.blank.setLayoutParams(lp);
            }
        }
        if (page.panel != null) {
            LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) page.panel.getLayoutParams();
            if (lp.weight != share) {
                lp.weight = share;
                page.panel.setLayoutParams(lp);
            }
        }
        if (page.handle != null) page.handle.setShare(share);
    }

    private static final class DockPage {
        final String key;
        final float def;
        final float min;
        final float max = 1f;
        float share;
        LinearLayout column;
        View blank;
        SplitHandleView handle;
        View panel;

        DockPage(String key, float def, float min) {
            this.key = key;
            this.def = def;
            this.min = min;
        }
    }

    /** Maps a raw finger Y to the touch-area share while the divider is dragged. */
    private void dragPortraitSplit(float rawY) {
        if (splitColumn == null || splitColumn.getHeight() <= 0) return;
        int[] location = new int[2];
        splitColumn.getLocationOnScreen(location);
        float available = splitColumn.getHeight() - splitHandleHeightPx();
        if (available <= 0) return;
        float padPx = rawY - location[1] - splitHandleHeightPx() / 2f;
        applyPortraitSplit(padPx / available);
    }

    /** Applies the touch-area share (0.30..0.62) with snapping to the three presets. */
    private void applyPortraitSplit(float share) {
        share = Math.max(SPLIT_MIN, Math.min(SPLIT_MAX, share));
        for (float target : SPLIT_SNAPS) {
            if (Math.abs(share - target) < 0.014f) {
                share = target;
                break;
            }
        }
        kbSplit = share;
        if (keyboardUpper != null) {
            LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) keyboardUpper.getLayoutParams();
            if (lp.weight != share) {
                lp.weight = share;
                keyboardUpper.setLayoutParams(lp);
            }
        }
        if (splitKeyboardCard != null) {
            LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) splitKeyboardCard.getLayoutParams();
            float keyboardWeight = 1f - share;
            if (lp.weight != keyboardWeight) {
                lp.weight = keyboardWeight;
                splitKeyboardCard.setLayoutParams(lp);
            }
        }
        if (splitHandle != null) splitHandle.setShare(share);
    }

    private FrameLayout.LayoutParams matchParent() {
        return new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT);
    }

    private void buildThumbEmpty() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        TextView switchBtn = plainText("切到遥控台", 18, Ui.TEXT);
        switchBtn.setSingleLine(true);
        switchBtn.setBackground(Ui.rounded(this, Ui.SURFACE_2, 16));
        switchBtn.setOnClickListener(v -> switchToDeck());
        LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(Ui.dpi(this, 200), Ui.dpi(this, 62));
        box.addView(switchBtn, bLp);

        TextView handBtn = plainText("切换左右手", 14, Ui.TEXT_DIM);
        handBtn.setSingleLine(true);
        handBtn.setPadding(0, dp(14), 0, dp(14));
        handBtn.setOnClickListener(v -> toggleHand());
        box.addView(handBtn, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        thumbEmpty.addView(box, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
    }

    private void applyOneHandLayout() {
        if (thumbContainer == null) return;
        thumbContainer.removeAllViews();
        thumbContainer.setOrientation(landscape ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        LinearLayout.LayoutParams emptyLp;
        LinearLayout.LayoutParams keyboardLp;
        if (landscape) {
            emptyLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 0.38f);
            keyboardLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 0.62f);
        } else {
            emptyLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 0.38f);
            keyboardLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 0.62f);
        }
        if (rightHanded) {
            thumbContainer.addView(thumbEmpty, emptyLp);
            thumbContainer.addView(thumbKeyboard, keyboardLp);
        } else {
            thumbContainer.addView(thumbKeyboard, keyboardLp);
            thumbContainer.addView(thumbEmpty, emptyLp);
        }
    }

    private void buildOverlay() {
        if (contentFrame == null) return;
        overlayLayer = new FrameLayout(this);
        overlayLayer.setVisibility(View.GONE);

        View scrim = new View(this);
        scrim.setBackgroundColor(0xB3000000);
        scrim.setOnClickListener(v -> setOverlay(OVERLAY_NONE));
        overlayLayer.addView(scrim, matchParent());

        overlayPanel = new LinearLayout(this);
        overlayPanel.setOrientation(LinearLayout.VERTICAL);
        overlayPanel.setBackground(Ui.rounded(this, Ui.SURFACE, 20));
        int pad = dp(12);
        overlayPanel.setPadding(pad, dp(8), pad, pad);

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        overlayTitle = plainText("", 15, Ui.TEXT);
        overlayTitle.setGravity(Gravity.START);
        header.addView(overlayTitle, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView close = plainText("收起", 14, Ui.ACCENT);
        close.setPadding(dp(12), dp(6), dp(12), dp(6));
        close.setOnClickListener(v -> setOverlay(OVERLAY_NONE));
        header.addView(close, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        overlayPanel.addView(header, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        numpadView = new NumpadView(this, hid);
        overlayPanel.addView(numpadView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        overlayKeyboard = new KeyboardView(this, hid, true);
        overlayPanel.addView(overlayKeyboard, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        overlayTouchpad = new ControlPadView(this, hid, true);
        overlayPanel.addView(overlayTouchpad, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        DisplayMetrics dm = getResources().getDisplayMetrics();
        FrameLayout.LayoutParams lp;
        if (landscape) {
            int panelW = (int) (dm.widthPixels * 0.66f);
            int panelH = (int) (dm.heightPixels * 0.86f);
            lp = new FrameLayout.LayoutParams(panelW, panelH);
            lp.gravity = Gravity.CENTER;
        } else {
            // Portrait: dock the sheet to the bottom like a keyboard, otherwise the tall
            // stretched panel turns every key into a narrow strip.
            int panelH = (int) (dm.heightPixels * 0.45f);
            lp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, panelH);
            lp.gravity = Gravity.BOTTOM;
            lp.leftMargin = dp(6);
            lp.rightMargin = dp(6);
            overlayPanel.setBackground(Ui.roundedTop(this, Ui.SURFACE, 22));
        }
        overlayLayer.addView(overlayPanel, lp);
        contentFrame.addView(overlayLayer, matchParent());
    }

    private void toggleOverlay(int mode) {
        if (overlay == mode) setOverlay(OVERLAY_NONE);
        else setOverlay(mode);
    }

    private void setOverlay(int mode) {
        overlay = mode;
        if (overlayLayer != null) {
            overlayLayer.setVisibility(mode == OVERLAY_NONE ? View.GONE : View.VISIBLE);
        }
        if (numpadView != null) {
            numpadView.setVisibility(mode == OVERLAY_NUMPAD ? View.VISIBLE : View.GONE);
        }
        if (overlayKeyboard != null) {
            overlayKeyboard.setVisibility(mode == OVERLAY_KEYBOARD ? View.VISIBLE : View.GONE);
        }
        if (overlayTouchpad != null) {
            overlayTouchpad.setVisibility(mode == OVERLAY_TOUCHPAD ? View.VISIBLE : View.GONE);
        }
        if (overlayTitle != null) {
            overlayTitle.setText(mode == OVERLAY_NUMPAD ? "数字键盘"
                    : (mode == OVERLAY_TOUCHPAD ? "触控板" : "键盘"));
        }
        if (touchpadView != null) touchpadView.setOverlay(mode);
        if (twoHandView != null) twoHandView.setOverlay(mode);
    }

    // ------------------------------------------------------------- navigation

    @Override public void onBackPressed() {
        if (overlay != OVERLAY_NONE) setOverlay(OVERLAY_NONE);
        else if (gamepadFullscreen) gamepadView.setFullscreen(false);
        else super.onBackPressed();
    }

    private void selectTab(int index) {
        if (index < 0 || index >= TAB_NAMES.length) return;
        if (gamepadFullscreen && index != TAB_GAMEPAD) gamepadView.setFullscreen(false);
        boolean changed = currentTab != index;
        currentTab = index;
        oneHandMode = false;
        thumbMode = false;
        prefs.edit().putInt("last_tab", currentTab).putBoolean("one_hand", false).apply();
        setOverlay(OVERLAY_NONE);
        applyModeVisibility();
        refreshChrome();
        if (changed && index == TAB_GAMEPAD && gamepadView.getLayoutMode() == GamepadView.LAYOUT_XBOX)
            gamepadView.setFullscreen(true);
        if (changed && !PointerSettings.fast() && android.animation.ValueAnimator.areAnimatorsEnabled()) {
            View page = pages[index];
            page.setAlpha(.78f);
            page.animate().alpha(1f).setDuration(130).start();
        }
    }

    private void toggleOneHand() {
        oneHandMode = !oneHandMode;
        thumbMode = false;
        prefs.edit().putBoolean("one_hand", oneHandMode).apply();
        applyModeVisibility();
        refreshChrome();
    }

    private void toggleHand() {
        rightHanded = !rightHanded;
        prefs.edit().putBoolean("right_handed", rightHanded).apply();
        if (deckView != null) deckView.setRightHanded(rightHanded);
        applyOneHandLayout();
        applyModeVisibility();
        refreshChrome();
    }

    /** 双手 page: swap the touchpad and the button board (left/right in landscape, top/bottom in portrait). */
    private void toggleTwoHandSwap() {
        twoHandSwapped = !twoHandSwapped;
        prefs.edit().putBoolean("twohand_swapped", twoHandSwapped).apply();
        if (twoHandView != null) twoHandView.setSwapped(twoHandSwapped);
        refreshSwapPill();
    }

    private void refreshSwapPill() {
        if (swapPill == null) return;
        boolean show = !oneHandMode && currentTab == TAB_TWOHAND;
        swapPill.setVisibility(show ? View.VISIBLE : View.GONE);
        swapPill.setTextColor(twoHandSwapped ? Ui.ACCENT : Ui.TEXT);
        swapPill.setBackground(twoHandSwapped
                ? Ui.roundedStroke(this, Ui.SURFACE_2, Ui.ACCENT, 1.5f, 12)
                : Ui.rounded(this, Ui.SURFACE_2, 12));
    }

    private void switchToThumbKeyboard() {
        thumbMode = true;
        applyModeVisibility();
        refreshChrome();
    }

    private void switchToDeck() {
        thumbMode = false;
        applyModeVisibility();
        refreshChrome();
    }

    private void applyModeVisibility() {
        for (int i = 0; i < pages.length; i++) {
            View page = pages[i];
            if (page == null) continue;
            page.setVisibility(!oneHandMode && i == currentTab ? View.VISIBLE : View.GONE);
        }
        if (oneHandContainer != null) {
            oneHandContainer.setVisibility(oneHandMode ? View.VISIBLE : View.GONE);
        }
        if (deckView != null) {
            deckView.setVisibility(oneHandMode && !thumbMode ? View.VISIBLE : View.GONE);
        }
        if (thumbContainer != null) {
            thumbContainer.setVisibility(oneHandMode && thumbMode ? View.VISIBLE : View.GONE);
        }
    }

    /** 平板 / 电脑: same Bluetooth HID link, different key set, wording and pairing steps. */
    private void setPcMode(boolean enabled) {
        boolean changed = pcMode != enabled;
        pcMode = enabled;
        if (changed) prefs.edit().putInt("device_mode", enabled ? 1 : 0).apply();
        if (keyboardView != null) {
            keyboardView.setPcMode(enabled);
            if (enabled && keyboardView.getLayout() != KeyboardView.LAYOUT_COMPUTER) {
                // Windows needs Ctrl / Alt / Win, which only the PC-style layout carries.
                keyboardView.setLayout(KeyboardView.LAYOUT_COMPUTER);
            }
        }
        if (mediaView != null) mediaView.setPcMode(enabled);
        refreshChrome();
        applyStatus();
        if (changed) {
            toast(enabled ? "已切换到电脑模式 · 直连 Windows" : "已切换到平板模式 · 直连 Android");
        }
    }

    private void refreshChrome() {
        for (int i = 0; i < tabs.length; i++) {
            TextView tab = tabs[i];
            if (tab == null) continue;
            boolean selected = !oneHandMode && i == currentTab;
            tab.setTextColor(selected ? Ui.TEXT : Ui.TEXT_DIM);
            tab.setSelected(selected);
            int accent = i == TAB_KEYBOARD ? Ui.KEYBOARD : 0xffd9d4ff;
            tab.setBackground(selected ? Ui.rounded(this, accent, 16) : null);
            tab.setVisibility(oneHandMode ? View.GONE : View.VISIBLE);
        }

        boolean typing = currentTab == TAB_KEYBOARD;
        if (modePanel != null) modePanel.select(currentTab, gamepadFullscreen || typing);
        if (!landscape) statusTitle.setTextSize(typing ? 15 : 18);
        if (currentTab == TAB_GAMEPAD && gamepadFullscreen && gamepadView.getLayoutMode() == GamepadView.LAYOUT_XBOX) root.setBackgroundColor(0xff141518);
        else if (currentTab == TAB_GAMEPAD) root.setBackgroundColor(Ui.BG);
        else root.setBackground(Glass.background());
        getWindow().setStatusBarColor(currentTab == TAB_GAMEPAD ? Ui.BG : 0xfff7f9ff);
        getWindow().setNavigationBarColor(currentTab == TAB_GAMEPAD ? Ui.BG : 0xffe6efff);
        if (padOptions != null) padOptions.setText(PointerSettings.speedLabel(this));
        refreshSwapPill();
        // Immersive gamepad hides the whole bar; keep it hidden after an orientation rebuild too.
        if (chrome != null) chrome.setVisibility(gamepadFullscreen ? View.GONE : View.VISIBLE);
        if (footer != null && gamepadFullscreen) footer.setVisibility(View.GONE);
    }

    private void applyStatus() {
        if (hid == null) return;
        int state = hid.getState();
        String title = hid.getStatusTitle();
        String detail = hid.getStatusDetail();
        int color;
        if (state == HidManager.STATE_CONNECTED) color = Ui.OK;
        else if (state == HidManager.STATE_ERROR) color = Ui.ERR;
        else if (state == HidManager.STATE_WAITING || state == HidManager.STATE_REGISTERING) color = Ui.WARN;
        else color = Ui.TEXT_DIM;
        if (statusDot != null) statusDot.setTextColor(color);
        if (statusTitle != null) {
            String text = hid.isConnected() ? (TextUtils.isEmpty(detail) ? "已连接" : detail)
                    : state == HidManager.STATE_REGISTERING || hid.isSwitching()
                      || "正在重新连接".equals(title) ? "连接中…" : "未连接";
            statusTitle.setText(text + "  ›");
            statusTitle.setContentDescription(title + " " + detail + (pcMode ? " 电脑模式" : " 平板模式"));
        }
        refreshChrome();
    }

    // ------------------------------------------------------------- bluetooth

    private void ensurePermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(new String[]{Manifest.permission.BLUETOOTH_CONNECT}, REQ_PERM);
                return;
            }
        }
        startBluetooth();
    }

    private void startBluetooth() {
        BluetoothAdapter adapter = BluetoothAdapter.getDefaultAdapter();
        if (adapter == null) {
            toast("此设备不支持蓝牙");
            return;
        }
        if (!adapter.isEnabled()) {
            try {
                startActivityForResult(new Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE), REQ_ENABLE);
            } catch (Exception e) {
                toast("请先在系统设置中打开蓝牙");
            }
            return;
        }
        hid.start();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_PERM) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                startBluetooth();
            } else {
                toast("需要蓝牙权限才能模拟键盘");
            }
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_ENABLE) {
            if (resultCode == RESULT_OK) startBluetooth();
            else toast("蓝牙未打开");
        } else if (requestCode == REQ_DISCOVERABLE) {
            if (resultCode > 0) showPairingDialog();
            else toast("手机未开启可发现，无法配对");
        }
    }

    private void beginPairing() {
        if (Build.VERSION.SDK_INT >= 31 && checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT)
                != PackageManager.PERMISSION_GRANTED) {
            ensurePermission();
            return;
        }
        try {
            Intent discoverable = new Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE);
            discoverable.putExtra(BluetoothAdapter.EXTRA_DISCOVERABLE_DURATION, 300);
            startActivityForResult(discoverable, REQ_DISCOVERABLE);
        } catch (Exception e) {
            toast("无法开启蓝牙可发现模式");
        }
    }

    // ---------------------------------------------------------------- dialogs

    private void showPairingDialog() {
        String message = pcMode
                ? "1. 手机现已可被蓝牙搜索 5 分钟\n"
                + "2. 电脑上打开 设置 → 蓝牙和其他设备 → 添加设备 → 蓝牙，点你的手机（名字和手机「设置 → 我的设备」里显示的一致）\n"
                + "3. 电脑和手机都确认配对码后，手机顶部会显示「已连接 · 电脑名」\n\n"
                + "电脑不需要装任何软件：Windows 10 / 11 自带蓝牙 HID 键盘驱动，配对完就是一把键盘 + 鼠标 + 媒体键 + 手柄。\n"
                + "如果电脑里还留着旧的配对记录，先在 设置 → 蓝牙和其他设备 里「删除设备」，再重新配一次。\n"
                + "若状态显示注册失败：请先在手机设置中强制停止其他蓝牙键盘应用，再点状态文字重试。"
                : "1. 手机现已可被蓝牙搜索 5 分钟\n"
                + "2. 打开平板 设置 → 蓝牙，在「可用设备」里点你的手机（名字和手机「设置 → 我的设备」里显示的一致）\n"
                + "3. 两端确认配对码后，手机顶部会显示「已连接」\n\n"
                + "如果平板里还留着旧的配对记录，先点「忘记/取消配对」，再重新配一次。\n"
                + "若状态显示注册失败：请先在手机设置中强制停止其他蓝牙键盘应用，再点状态文字重试。";
        new AlertDialog.Builder(this)
                .setTitle(pcMode ? "在电脑上配对手机" : "在平板上配对手机")
                .setMessage(message)
                .setPositiveButton("知道了", null)
                .show();
    }

    private void showHelpDialog() {
        new AlertDialog.Builder(this)
                .setTitle("使用说明")
                .setMessage((pcMode ? "电脑模式 · Windows" : "平板模式 · Android")
                        + "\n\n连接设备\n点顶栏设备名管理连接，长按也可打开设备列表。点左上角蓝牙图标可打开设备管理。右上角 ••• 可配对、切换模式、调整设置和查看更新。旋转图标长按恢复自动旋转。"
                        + "\n\n键盘\n竖屏点顶栏「键盘」切换模式。工具栏可切换 26 键、九键和电脑布局。九键点按选字母，长按发数字。中文转换由对方输入法完成。"
                        + "\n\n触控板\n单指移动或点击，双指滚动或点按右键。三指轻点调多任务或电脑中键，左右滑切换应用。竖屏点右上方倍速可调手势、灵敏度或呼出小键盘。右侧点按滚一格，按住箭头连滚，拖滑块滚动。"
                        + "\n\n媒体\n中间播放或暂停，两侧切换曲目。快退和快进发送方向键，步长由播放器决定。音量中间点按静音。部分平板不支持亮度键。"
                        + "\n\n手柄\n可改按键映射、摇杆及按键大小。横屏 Xbox 点顶部中间的 ••• 可退出全屏、打开设置或映射。"
                        + "\n\n双手\n点顶栏互换触控区与按键区。竖屏键盘、触控板、媒体页都能拖动短横条调整比例，双击恢复默认。"
                        + "\n\n连接异常\n先检查蓝牙权限和连接目标。点错误状态重试，确认没有其他蓝牙键盘应用占用 HID。仍无响应时可在对方设备上忘记手机再配对。")
                .setPositiveButton("知道了", null)
                .setNeutralButton("更多设置", (dialog, which) -> showMoreSettingsDialog())
                .show();
    }

    /** Auto / small / standard / large UI scale; changing it recreates the activity. */
    private void showUiSizeDialog() {
        String[] items = {"自动适配（推荐）", "小（界面更紧凑）", "标准", "大（界面更宽松）"};
        int current = Math.max(0, Math.min(items.length - 1, Ui.readManualMode(this)));
        new AlertDialog.Builder(this)
                .setTitle("界面大小")
                .setSingleChoiceItems(items, current, (dialog, which) -> {
                    Ui.writeManualMode(this, which);
                    dialog.dismiss();
                    recreate();
                })
                .setNegativeButton("取消", null)
                .show();
    }

    /** Choice callback for the compact segmented rows inside 「更多设置」. */
    private interface Choice {
        void onPick(int index);
    }

    private void showMoreSettingsDialog() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int side = Ui.dpi(this, 18);
        box.setPadding(side, Ui.dpi(this, 6), side, 0);

        addSettingsLabel(box, "设备类型（键盘发到哪台设备）");
        addSettingsChoice(box, new String[]{"平板（Android）", "电脑（Windows）"},
                pcMode ? 1 : 0,
                index -> setPcMode(index == 1));

        addSettingsLabel(box, "指针点击方式");
        addSettingsChoice(box, new String[]{"抬手点击（默认）", "按下即点"},
                PointerSettings.clickDown() ? 1 : 0,
                index -> PointerSettings.setClickDown(this, index == 1));

        addSettingsLabel(box, "指针上报节奏（越小越跟手，越大越省蓝牙）");
        int[] gapValues = {2, 6, 9, 12};
        String[] gapLabels = {"2 ms 极速（旧行为）", "6 ms 跟手", "9 ms 标准（默认）", "12 ms 省蓝牙"};
        int gapIndex = 2;
        int storedGap = PointerSettings.reportMs();
        for (int i = 0; i < gapValues.length; i++) if (gapValues[i] == storedGap) gapIndex = i;
        addSettingsChoice(box, gapLabels, gapIndex, index -> {
            PointerSettings.setReportMs(this, gapValues[index]);
            HidManager.mouseGapMs = gapValues[index];
            toast("指针节奏已改为每 " + gapValues[index] + " ms 一份报告");
        });

        addSettingsChoice(box, new String[]{"滚动条位置与大小"}, -1, index -> touchpadView.showStripSettings());
        addSettingsLabel(box, "触控板手势（拖动 / 惯性 / 三指四指 / 捏合）");
        addSettingsChoice(box, new String[]{"全部关闭", "开启（默认）"}, PadGestures.on() ? 1 : 0,
                index -> {
                    PadGestures.setOn(this, index == 1);
                    refreshPads();
                });
        addSettingsChoice(box, new String[]{"手势详细设置…", "恢复默认手势"}, -1, index -> {
            if (index == 0) {
                showGestureDialog();
            } else {
                PadGestures.resetAll(this);
                refreshPads();
                toast("已恢复默认手势设置");
            }
        });

        addSettingsLabel(box, "长按拖拽阈值");
        final int[] pressValues = {250, 350, 450};
        int pressIndex = 1;
        for (int i = 0; i < pressValues.length; i++) {
            if (pressValues[i] == PointerSettings.longPressMs()) pressIndex = i;
        }
        addSettingsChoice(box, new String[]{"250 ms", "350 ms（默认）", "450 ms"}, pressIndex,
                index -> PointerSettings.setLongPressMs(this, pressValues[index]));

        addSettingsLabel(box, "手柄 LT / RT 兼容（同时发 L1 / R1）");
        addSettingsChoice(box, new String[]{"关（默认）", "开（老游戏只认 L1/R1）"},
                PointerSettings.ltCompat() ? 1 : 0,
                index -> PointerSettings.setLtCompat(this, index == 1));

        addSettingsLabel(box, "设备抢连守护（切到别的设备后，原设备自己连回来时自动切回）");
        addSettingsChoice(box, new String[]{"关", "开（默认）"}, hid != null && hid.guardEnabled() ? 1 : 0,
                index -> {
                    if (hid != null) hid.setGuardEnabled(index == 1);
                    toast(index == 1 ? "已开启设备抢连守护" : "已关闭设备抢连守护");
                });

        addSettingsLabel(box, "手柄方向键居中值（游戏里方向一直亮 / 一直按着时换一个试）");
        int[] hatValues = {0x0F, 8, 0};
        String[] hatLabels = {"15（标准，默认）", "8", "0"};
        int hatIndex = 0;
        int storedHat = prefs.getInt("gp_null_hat", 0x0F);
        for (int i = 0; i < hatValues.length; i++) if (hatValues[i] == storedHat) hatIndex = i;
        addSettingsChoice(box, hatLabels, hatIndex, index -> {
            prefs.edit().putInt("gp_null_hat", hatValues[index]).apply();
            GamepadView.setNeutralHat(hatValues[index]);
            toast("方向键居中值已改为 " + hatValues[index] + "，回游戏里再试一次");
        });

        addSettingsLabel(box, "极速模式（少震动 / 移动中不重绘）");
        addSettingsChoice(box, new String[]{"关", "开（更跟手，默认）"},
                PointerSettings.fast() ? 1 : 0,
                index -> PointerSettings.setFast(this, index == 1));

        addSettingsLabel(box, "其他");
        addSettingsChoice(box, new String[]{"界面大小…", "指针延迟测量"}, -1, index -> {
            if (index == 0) {
                showUiSizeDialog();
            } else {
                showPointerLatency();
            }
        });

        android.widget.ScrollView scroll = new android.widget.ScrollView(this);
        scroll.addView(box);
        new AlertDialog.Builder(this)
                .setTitle("更多设置")
                .setView(scroll)
                .setPositiveButton("关闭", null)
                .show();
    }

    /** Gesture switches (v0.39.0): every switch that changes what the touch surface recognises. */
    private void showPadOptions() {
        String[] actions = {"灵敏度与滚轮", "触控板手势", "数字键盘", "浮层键盘", "发送菜单键", "更多设置", "滚动条位置与大小"};
        new AlertDialog.Builder(this).setTitle("触控板").setItems(actions,(dialog, i) -> {
            switch (i) {
                case 0: touchpadView.showSensitivityDialog(); break;
                case 1: showGestureDialog(); break;
                case 2: toggleOverlay(OVERLAY_NUMPAD); break;
                case 3: toggleOverlay(OVERLAY_KEYBOARD); break;
                case 4: hid.tapConsumer(HidConstants.CONSUMER_MENU); break;
                case 5: showMoreSettingsDialog(); break;
                case 6: touchpadView.showStripSettings(); break;
            }
        }).show();
    }

    private void showGestureDialog() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int side = Ui.dpi(this, 18);
        box.setPadding(side, Ui.dpi(this, 6), side, 0);

        TextView gtitle = new TextView(this);
        gtitle.setText("触控板手势");
        gtitle.setTextColor(Ui.TEXT);
        gtitle.setTextSize(17f);
        gtitle.setTypeface(null, android.graphics.Typeface.BOLD);
        gtitle.setPadding(0, Ui.dpi(this, 4), 0, Ui.dpi(this, 10));
        box.addView(gtitle, 0);
        addSettingsLabel(box, "总开关（关掉后只剩移动 / 点击 / 双指滚动，最适合玩游戏时防误触）");
        addSettingsChoice(box, new String[]{"全部关闭", "开启（默认）"}, PadGestures.on() ? 1 : 0,
                index -> {
                    PadGestures.setOn(this, index == 1);
                    refreshPads();
                });

        addSettingsLabel(box, "点按拖动（刚点完再按住就能拖，不用等长按）");
        addSettingsChoice(box, new String[]{"关", "开（默认）"}, PadGestures.tapDrag() ? 1 : 0,
                index -> {
                    PadGestures.setTapDrag(this, index == 1);
                    refreshPads();
                });

        addSettingsLabel(box, "拖拽锁定（松手后左键还按着，下次点击才放下——选文字 / 拖文件很好用）");
        addSettingsChoice(box, new String[]{"关", "开（默认）"}, PadGestures.dragLock() ? 1 : 0,
                index -> {
                    PadGestures.setDragLock(this, index == 1);
                    refreshPads();
                });

        addSettingsLabel(box, "惯性滚动（双指甩一下，松手后继续滑一节）");
        addSettingsChoice(box, new String[]{"关", "开（默认）"}, PadGestures.fling() ? 1 : 0,
                index -> {
                    PadGestures.setFling(this, index == 1);
                    refreshPads();
                });

        addSettingsLabel(box, "自然滚动方向（内容跟着手指走，和手机一致）");
        addSettingsChoice(box, new String[]{"关（默认，和以前一样）", "开"},
                PadGestures.natural() ? 1 : 0,
                index -> {
                    PadGestures.setNatural(this, index == 1);
                    refreshPads();
                });

        addSettingsLabel(box, "边缘续推（推到触控区边缘后继续加速，不用抬手重划）");
        addSettingsChoice(box, new String[]{"关", "开（默认）"}, PadGestures.edge() ? 1 : 0,
                index -> {
                    PadGestures.setEdge(this, index == 1);
                    refreshPads();
                });

        addSettingsLabel(box, "误触抑制（手掌 / 一大片贴在屏幕上时不响应）");
        addSettingsChoice(box, new String[]{"关", "开（默认）"}, PadGestures.palm() ? 1 : 0,
                index -> {
                    PadGestures.setPalm(this, index == 1);
                    refreshPads();
                });

        addSettingsLabel(box, "捏合 = Ctrl + 滚轮（缩放网页 / 图片；先试试自己的 App 认不认）");
        addSettingsChoice(box, new String[]{"关（默认）", "开"}, PadGestures.pinch() ? 1 : 0,
                index -> {
                    PadGestures.setPinch(this, index == 1);
                    refreshPads();
                });

        addSettingsLabel(box, "电脑模式：双指横滑 = Shift + 滚轮（横向滚动）");
        addSettingsChoice(box, new String[]{"关", "开（默认）"}, PadGestures.pcHScroll() ? 1 : 0,
                index -> {
                    PadGestures.setPcHScroll(this, index == 1);
                    refreshPads();
                });

        addSettingsLabel(box, "双指横滑动作（平板：右滑=返回；电脑：右滑=后退、左滑=前进）");
        addSettingsChoice(box, new String[]{"关", "开（默认）"}, PadGestures.pcBack() ? 1 : 0,
                index -> {
                    PadGestures.setPcBack(this, index == 1);
                    refreshPads();
                });

        addSettingsLabel(box, "三指轻点（电脑中键，平板多任务）");
        addSettingsChoice(box, new String[]{"关", "开（默认）"}, PadGestures.threeTap(this) ? 1 : 0,
                i -> PadGestures.setThreeTap(this,i == 1));
        addSettingsLabel(box, "三指滑动（左右切换应用，上滑多任务，下滑回到桌面）");
        addSettingsChoice(box, new String[]{"关", "开（默认）"}, PadGestures.three() ? 1 : 0,
                index -> {
                    PadGestures.setThree(this, index == 1);
                    refreshPads();
                });

        addSettingsLabel(box, "四指左右滑动");
        addSettingsChoice(box, new String[]{"关（默认）", "开"}, PadGestures.four() ? 1 : 0,
                index -> {
                    PadGestures.setFour(this, index == 1);
                    refreshPads();
                });

        addSettingsLabel(box, pcMode ? "电脑四指动作" : "平板四指动作");
        addSettingsChoice(box, new String[]{pcMode ? "虚拟桌面" : "切换应用", "切换曲目"},
                PadGestures.fourAction(this), i -> PadGestures.setFourAction(this,i));
        addSettingsLabel(box, "批量操作");
        addSettingsChoice(box, new String[]{"恢复默认手势", "全部关闭"}, -1, index -> {
            if (index == 0) {
                PadGestures.resetAll(this);
                toast("已恢复默认手势设置");
            } else {
                PadGestures.setOn(this, false);
                toast("已关闭全部触控板手势");
            }
            refreshPads();
        });

        // 结构和「手柄设置 / 按键映射」弹窗一致：整块内容在 ScrollView 里滚（标题也在里面），
        // 按钮固定在底部。用 AlertDialog 的话横屏只会渲染出前两行，所以这里用自定义 Dialog。
        final Dialog dialog = new Dialog(this);
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(false);
        scroll.addView(box);

        LinearLayout bottom = new LinearLayout(this);
        bottom.setOrientation(LinearLayout.HORIZONTAL);
        bottom.setPadding(0, Ui.dpi(this, 10), 0, 0);

        TextView close = new TextView(this);
        close.setText("关闭");
        close.setTextColor(Ui.ACCENT);
        close.setTextSize(12.5f);
        close.setGravity(Gravity.CENTER);
        close.setPadding(0, Ui.dpi(this, 10), 0, Ui.dpi(this, 10));
        close.setBackground(Ui.roundedStroke(this, Ui.SURFACE_2, Ui.ACCENT, 1.2f, 12));
        close.setOnClickListener(v -> {
            refreshPads();
            dialog.dismiss();
        });
        bottom.addView(close, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        LinearLayout outer = new LinearLayout(this);
        outer.setOrientation(LinearLayout.VERTICAL);
        outer.setBackground(Ui.rounded(this, Ui.SURFACE, 18));
        outer.setPadding(Ui.dpi(this, 6), Ui.dpi(this, 16), Ui.dpi(this, 6), Ui.dpi(this, 12));
        outer.addView(scroll, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        LinearLayout.LayoutParams bottomLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        bottomLp.leftMargin = Ui.dpi(this, 12);
        bottomLp.rightMargin = Ui.dpi(this, 12);
        outer.addView(bottom, bottomLp);
        dialog.setContentView(outer);

        Window gw = dialog.getWindow();
        if (gw != null) {
            gw.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            gw.setDimAmount(0.55f);
            gw.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            WindowManager.LayoutParams lp = new WindowManager.LayoutParams();
            lp.copyFrom(gw.getAttributes());
            lp.width = Ui.dpi(this, landscape ? 392 : 330);
            int screenH = getResources().getDisplayMetrics().heightPixels;
            lp.height = landscape ? Math.round(screenH * 0.86f)
                    : WindowManager.LayoutParams.WRAP_CONTENT;
            gw.setAttributes(lp);
        }
        dialog.show();
    }

    /** Repaints every trackpad surface after a gesture / pointer setting changed. */
    private void refreshPads() {
        if (touchpadView != null) touchpadView.invalidate();
        if (splitPadView != null) splitPadView.invalidate();
        if (overlayTouchpad != null) overlayTouchpad.invalidate();
    }

    // ------------------------------------------------------------ 设备切换

    private static String hostTypeName(BluetoothDevice d) {
        int t = HidManager.hostTypeOf(d);
        return t == 2 ? "电脑" : (t == 1 ? "平板 / 手机" : "其他");
    }

    private static int iconForType(int type) {
        return type == 2 ? Icons.DEV_PC : (type == 3 ? Icons.DEV_TV : Icons.DEV_PHONE);
    }

    private static int hostTypeOf(BluetoothDevice d) {
        return HidManager.hostTypeOf(d);
    }

    private static String deviceName(BluetoothDevice d) {
        try {
            String n = d.getName();
            return n == null || n.isEmpty() ? d.getAddress() : n;
        } catch (Exception e) {
            return "未知设备";
        }
    }

    private static String relativeTime(long at) {
        if (at <= 0L) return "没连过";
        long span = System.currentTimeMillis() - at;
        if (span < 60_000L) return "刚刚";
        if (span < 3_600_000L) return (span / 60_000L) + " 分钟前";
        if (span < 6 * 3_600_000L) return (span / 3_600_000L) + " 小时前";
        if (span < 48 * 3_600_000L) {
            java.text.SimpleDateFormat f = new java.text.SimpleDateFormat("昨天 HH:mm", java.util.Locale.CHINA);
            return f.format(new java.util.Date(at));
        }
        return (span / 86_400_000L) + " 天前";
    }

    /** 「设备」panel: choose which bonded host the keyboard talks to — no re-pairing needed. */
    private void showDeviceSheet() {
        if (hid == null) {
            Log.w(TAG, "showDeviceSheet: hid null");
            return;
        }
        final java.util.List<BluetoothDevice> hosts = hid.bondedHosts();
        Log.i(TAG, "showDeviceSheet hosts=" + hosts.size() + " landscape=" + landscape);
        final BluetoothDevice current = hid.currentHost();

        final Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(18), dp(14), dp(18), dp(14));
        box.setBackground(Ui.rounded(this, Ui.SURFACE, 20));

        TextView title = plainText("设备管理", 18, Ui.TEXT);
        title.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        box.addView(title);
        TextView sub = plainText("已保存 " + hosts.size() + " 台 · 点一下就能换，不用重新配对", 11, Ui.TEXT_DIM);
        sub.setPadding(0, dp(4), 0, dp(10));
        box.addView(sub);
        if (!hid.isConnected()) {
            TextView reason = plainText(hid.getStatusDetail(), 13, Ui.TEXT_DIM);
            box.addView(reason);
            TextView retry = plainText("重新连接", 15, Ui.ACCENT);
            retry.setOnClickListener(v -> { dialog.dismiss(); retryIfError.run(); });
            box.addView(retry, -1, dp(48));
        }

        if (hosts.isEmpty()) {
            TextView empty = plainText("还没有配对过的设备，点下面「配对新设备…」先配一次", 12, Ui.TEXT_DIM);
            empty.setPadding(0, dp(6), 0, dp(12));
            box.addView(empty);
        }
        for (final BluetoothDevice d : hosts) {
            boolean isCurrent = current != null && current.equals(d);
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(10), dp(8), dp(10), dp(8));
            row.setBackground(Ui.rounded(this, Ui.SURFACE_2, 14));

            FrameLayout badge = new FrameLayout(this);
            badge.setBackground(Ui.rounded(this, Ui.SURFACE, 16));
            IconView glyph = new IconView(this, iconForType(hostTypeOf(d)),
                    isCurrent ? Ui.ACCENT : Ui.TEXT_DIM);
            badge.addView(glyph, new FrameLayout.LayoutParams(dp(16), dp(16), Gravity.CENTER));
            row.addView(badge, new LinearLayout.LayoutParams(dp(32), dp(32)));

            LinearLayout texts = new LinearLayout(this);
            texts.setOrientation(LinearLayout.VERTICAL);
            texts.setPadding(dp(10), 0, dp(8), 0);
            texts.setClipToPadding(true);
            row.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            TextView name = plainText(deviceName(d), 14, Ui.TEXT);
            if (isCurrent) {
                // A green dot in front of the name replaces the old 「● 已连接」 label: the row's right
                // side is now taken by the 断开 button (v0.37.7).
                android.text.SpannableString dotName =
                        new android.text.SpannableString("● " + deviceName(d));
                dotName.setSpan(new android.text.style.ForegroundColorSpan(Ui.OK), 0, 1,
                        android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                name.setText(dotName);
            }
            name.setSingleLine(true);
            name.setEllipsize(TextUtils.TruncateAt.END);
            name.setGravity(Gravity.START);
            name.setIncludeFontPadding(false);
            texts.addView(name);
            TextView subLine = plainText(hostTypeName(d) + " · " + relativeTime(hid.lastSeen(d)), 10, Ui.TEXT_DIM);
            subLine.setGravity(Gravity.START);
            subLine.setSingleLine(true);
            subLine.setEllipsize(TextUtils.TruncateAt.END);
            subLine.setIncludeFontPadding(false);
            texts.addView(subLine);

            if (isCurrent) {
                TextView cut = plainText("断开", 11, Ui.ERR);
                cut.setGravity(Gravity.CENTER);
                cut.setBackground(Ui.roundedStroke(this, Ui.SURFACE, Ui.ERR, 1.4f, 13));
                cut.setPadding(dp(12), dp(4), dp(12), dp(4));
                cut.setOnClickListener(v -> {
                    dialog.dismiss();
                    hid.disconnectCurrent();
                    toast("已断开 · 点「切换」可以连回来");
                    // Re-open the list so the row flips to 「切换」 right away.
                    getWindow().getDecorView().postDelayed(this::showDeviceSheet, 1400);
                });
                row.addView(cut);
            } else {
                TextView go = plainText("切换", 11, Ui.ACCENT);
                go.setGravity(Gravity.CENTER);
                go.setBackground(Ui.rounded(this, Ui.SURFACE, 12));
                go.setPadding(dp(10), dp(4), dp(10), dp(4));
                row.addView(go);
            }

            row.setOnClickListener(v -> {
                if (current != null && current.equals(d)) {
                    toast("现在连的就是这台");
                    return;
                }
                dialog.dismiss();
                hid.switchTo(d);
            });
            LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rowLp.topMargin = dp(6);
            box.addView(row, rowLp);
        }

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setPadding(0, dp(12), 0, 0);
        box.addView(actions);

        TextView refresh = plainText("刷新列表", 12, Ui.TEXT);
        refresh.setGravity(Gravity.CENTER);
        refresh.setBackground(Ui.rounded(this, Ui.SURFACE_2, 12));
        refresh.setOnClickListener(v -> {
            dialog.dismiss();
            box.postDelayed(this::showDeviceSheet, 120);
        });
        LinearLayout.LayoutParams halfLp = new LinearLayout.LayoutParams(0, dp(38), 1f);
        halfLp.rightMargin = dp(8);
        actions.addView(refresh, halfLp);

        TextView pair = plainText("配对新设备…", 12, Ui.ACCENT);
        pair.setGravity(Gravity.CENTER);
        pair.setBackground(Ui.rounded(this, Ui.SURFACE_2, 12));
        pair.setOnClickListener(v -> {
            dialog.dismiss();
            beginPairing();
        });
        actions.addView(pair, new LinearLayout.LayoutParams(0, dp(38), 1f));

        TextView note = plainText("蓝牙 HID 一次只能连一台主机；切换时会先松开所有按住的键", 10, Ui.TEXT_DIM);
        note.setPadding(0, dp(10), 0, 0);
        box.addView(note);

        dialog.setContentView(box);
        Window w = dialog.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            int width = landscape
                    ? Math.min(getResources().getDisplayMetrics().widthPixels - dp(48), dp(360))
                    : getResources().getDisplayMetrics().widthPixels - dp(16);
            w.setLayout(width, ViewGroup.LayoutParams.WRAP_CONTENT);
            w.setGravity(landscape ? Gravity.CENTER : Gravity.BOTTOM);
            w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            WindowManager.LayoutParams lp = w.getAttributes();
            lp.dimAmount = 0.6f;
            w.setAttributes(lp);
        }
        dialog.show();
    }

    private void addSettingsLabel(LinearLayout box, String text) {
        TextView label = new TextView(this);
        label.setText(text);
        label.setTextSize(13);
        label.setTextColor(Ui.TEXT_DIM);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = Ui.dpi(this, 14);
        lp.bottomMargin = Ui.dpi(this, 6);
        box.addView(label, lp);
    }

    private void addSettingsChoice(LinearLayout box, String[] options, int selected, Choice action) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        final TextView[] buttons = new TextView[options.length];
        for (int i = 0; i < options.length; i++) {
            TextView button = new TextView(this);
            button.setText(options[i]);
            button.setGravity(Gravity.CENTER);
            button.setTextSize(12);
            button.setSingleLine(true);
            Ui.autoSize(button, 12, 9);
            styleSettingsChoice(button, i == selected);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                    Ui.dpi(this, 38), 1f);
            lp.rightMargin = i == options.length - 1 ? 0 : Ui.dpi(this, 6);
            row.addView(button, lp);
            buttons[i] = button;
        }
        row.setPadding(0, 0, 0, Ui.dpi(this, 2));
        box.addView(row, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        for (int i = 0; i < buttons.length; i++) {
            final int index = i;
            buttons[i].setOnClickListener(v -> {
                for (int j = 0; j < buttons.length; j++) {
                    styleSettingsChoice(buttons[j], j == index);
                }
                action.onPick(index);
            });
        }
    }

    private void styleSettingsChoice(TextView button, boolean selected) {
        android.graphics.drawable.GradientDrawable shape = new android.graphics.drawable.GradientDrawable();
        shape.setCornerRadius(Ui.dp(this, 10));
        shape.setColor(Ui.SURFACE_2);
        if (selected) {
            shape.setStroke(Ui.dpi(this, 1), Ui.ACCENT);
        }
        button.setBackground(shape);
        button.setTextColor(selected ? Ui.ACCENT : Ui.TEXT);
    }

    /** Prints the pointer p50/p95 measured on the phone side (last 128 moves). */
    private void showPointerLatency() {
        String summary = HidManager.takePointerLatencySummary();
        if (summary == null) {
            toast("还没有指针数据：先去触控板滑几下再点这里");
            return;
        }
        android.util.Log.i("PhoneKB-Latency", summary);
        new AlertDialog.Builder(this)
                .setTitle("指针延迟")
                .setMessage(summary + "\n\nage = 手指动作到这一包报告发出的时间\ncost = 这一包报告本身的发送耗时")
                .setPositiveButton("知道了", null)
                .show();
    }

    private void maybeShowFirstRunHelp() {
        if (prefs.getBoolean("help_shown", false) || getIntent().hasExtra("community")) return;
        prefs.edit().putBoolean("help_shown", true).apply();
        showWelcome();
    }

    private void showWelcome() {
        new AlertDialog.Builder(this).setTitle("用手机控制哪台设备？")
                .setMessage("对方无需安装应用。请先打开蓝牙，再选择设备类型开始配对。连接后在触控板轻划，试试移动光标。")
                .setPositiveButton("平板", (d, i) -> { setPcMode(false); selectTab(TAB_TOUCHPAD); beginPairing(); })
                .setNeutralButton("电脑", (d, i) -> { setPcMode(true); selectTab(TAB_TOUCHPAD); beginPairing(); })
                .setNegativeButton("先体验", null).show();
    }

    /**
     * Debug: walk every gamepad control one at a time (`--ei gpsweep 1`) so the host's
     * 「游戏控制器 → 属性 → 测试」 page can be checked key by key. Each step is toasted and logged.
     */
    /**
     * Debug: drive the pointer at 240 Hz for a few seconds (`--ei mousetest 1`) so the report
     * cadence can be measured on the host side without touching the screen.
     */
    private void startMouseStress(int durationMs) {
        final android.os.Handler handler = new android.os.Handler(android.os.Looper.getMainLooper());
        final long end = android.os.SystemClock.uptimeMillis() + durationMs;
        handler.postDelayed(new Runnable() {
            int tick;

            @Override
            public void run() {
                if (hid == null || android.os.SystemClock.uptimeMillis() > end) {
                    toast("指针压力测试结束");
                    return;
                }
                tick++;
                int dx = (tick % 20 < 10) ? 3 : -3;
                hid.mouseMove(dx, 0);
                handler.postDelayed(this, 4);
            }
        }, 800);
    }

    private void startGamepadSweep() {
        final int[] masks = {HidConstants.GP_A, HidConstants.GP_B, HidConstants.GP_X, HidConstants.GP_Y,
                HidConstants.GP_L1, HidConstants.GP_R1, HidConstants.GP_L2, HidConstants.GP_R2,
                HidConstants.GP_SELECT, HidConstants.GP_START,
                0, 0, 0, 0, 0, 0, 0, 0};
        final int[] hats = {15, 15, 15, 15, 15, 15, 15, 15, 15, 15, 0, 1, 2, 3, 4, 5, 6, 7};
        final String[] names = {"A", "B", "X", "Y", "L1", "R1", "LT", "RT", "SELECT", "START",
                "方向 上", "方向 右上", "方向 右", "方向 右下", "方向 下", "方向 左下", "方向 左", "方向 左上"};
        final android.os.Handler handler = new android.os.Handler(android.os.Looper.getMainLooper());
        handler.postDelayed(new Runnable() {
            int step = -1;

            @Override
            public void run() {
                step++;
                if (step >= names.length) step = 0;
                if (hid == null) return;
                hid.sendGamepadFull(masks[step], hats[step], 0, 0, 0, 0);
                Log.i(TAG, "gpsweep " + (step + 1) + "/" + names.length + " " + names[step]);
                toast("手柄自检 " + (step + 1) + "/" + names.length + "：" + names[step]);
                handler.postDelayed(() -> {
                    if (hid != null) hid.sendGamepadFull(0, 15, 0, 0, 0, 0);
                }, 520);
                handler.postDelayed(this, 900);
            }
        }, 600);
    }

    private void toast(String message) {
        android.widget.Toast.makeText(this, message, android.widget.Toast.LENGTH_SHORT).show();
    }

    // --------------------------------------------------------- orientation

    /** Top-bar 「旋转」 button: force the opposite orientation without touching system settings. */
    private void toggleOrientation() {
        boolean portraitNow = getResources().getConfiguration().orientation
                == Configuration.ORIENTATION_PORTRAIT;
        setRequestedOrientation(portraitNow
                ? android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
                : android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
        toast(portraitNow ? "已切到横屏（长按「旋转」恢复跟随系统）" : "已切到竖屏（长按「旋转」恢复跟随系统）");
    }

    /** Long-press 「旋转」: hand orientation control back to the system auto-rotate setting. */
    private void resetOrientationToSystem() {
        setRequestedOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED);
        toast("已恢复跟随系统旋转");
    }

    // -------------------------------------------------------- intent extras

    private void applyIntentExtras(Intent intent) {
        if (intent == null) return;
        // Debug/test hook: adb cannot change the system rotation without WRITE_SETTINGS,
        // so the app can force its own orientation for automated screenshots.
        if (intent.hasExtra("orient")) {
            int orient = intent.getIntExtra("orient", 0);
            if (orient == 1) {
                setRequestedOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
            } else if (orient == 2) {
                setRequestedOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE);
            } else {
                setRequestedOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED);
            }
        }
        if (intent.hasExtra("gpsweep")) startGamepadSweep();
        if (intent.hasExtra("devlist")) {
            Log.i(TAG, "devlist requested, landscape=" + landscape);
            // A main-looper handler, not view.postDelayed: the forced orientation change recreates the
            // activity, and a pending view.post on the destroyed hierarchy would never run.
            new Handler(Looper.getMainLooper()).postDelayed(this::showDeviceSheet, 1600);
        }
        // Debug/test hook: same call as tapping 「断开」 on the connected row, so the muted
        // auto-reconnect can be checked from adb (there is no way to tap in MIUI).
        if (intent.hasExtra("devcut")) {
            int ms = Math.max(500, intent.getIntExtra("devcut", 6000));
            new Handler(Looper.getMainLooper()).postDelayed(() -> {
                if (hid != null) hid.disconnectCurrent();
            }, ms);
        }
        int preview=intent.getIntExtra("remoteoptions",0);
        if (preview==1 || preview==2)
            new Handler(Looper.getMainLooper()).postDelayed(()->remoteOptions(preview==2),900);
        if (intent.getIntExtra("padcheck",0)==1) PadProbe.check(this);
        if (intent.hasExtra("mousetest")) {
            int ms = intent.getIntExtra("mousetest", 0);
            if (ms < 1000) ms = 4000;
            startMouseStress(ms);
        }
        if (intent.hasExtra("mousegap")) {
            int gap = Math.max(1, intent.getIntExtra("mousegap", 9));
            PointerSettings.setReportMs(this, gap);
            HidManager.mouseGapMs = gap;
        }
        if (intent.hasExtra("gpnull")) {
            int v = intent.getIntExtra("gpnull", 0x0F);
            prefs.edit().putInt("gp_null_hat", v).apply();
            GamepadView.setNeutralHat(v);
        }
        // Debug/test hook: same code path as the top-bar 平板 / 电脑 switch.
        if (intent.hasExtra("devmode")) {
            setPcMode(intent.getIntExtra("devmode", 0) != 0);
        }
        // Debug/test hook: same code path as the 双手 page 「互换」 button.
        if (intent.hasExtra("twoswap")) {
            twoHandSwapped = intent.getIntExtra("twoswap", 1) != 0;
            prefs.edit().putBoolean("twohand_swapped", twoHandSwapped).apply();
            if (twoHandView != null) twoHandView.setSwapped(twoHandSwapped);
            refreshSwapPill();
        }
        // Debug/test hook: same code path as the top-bar 「旋转」 button.
        if (intent.hasExtra("rotate")) {
            contentFrame.post(this::toggleOrientation);
        }
        // Debug/test hook: pick the keyboard layout / page without tapping (adb cannot tap).
        if (intent.hasExtra("kblayout") && keyboardView != null) {
            keyboardView.setLayout(intent.getIntExtra("kblayout", KeyboardView.LAYOUT_PHONE));
        }
        if (intent.hasExtra("kbpage") && keyboardView != null) {
            keyboardView.setPage(intent.getIntExtra("kbpage", KeyboardView.PAGE_LETTERS));
        }
        // Debug/test hook: set the portrait touch-area / keyboard split without dragging.
        if (intent.hasExtra("kbsplit")) {
            applyPortraitSplit(intent.getIntExtra("kbsplit", 42) / 100f);
            prefs.edit().putFloat("kb_split_full", kbSplit).apply();
        }
        // Debug/test hook: set the docked touchpad / media panel heights without dragging.
        if (touchDock != null && intent.hasExtra("touchsplit")) {
            applyDockShare(touchDock, intent.getIntExtra("touchsplit", 80) / 100f);
            prefs.edit().putFloat(touchDock.key, touchDock.share).apply();
        }
        if (mediaDock != null && intent.hasExtra("mediasplit")) {
            applyDockShare(mediaDock, intent.getIntExtra("mediasplit", 78) / 100f);
            prefs.edit().putFloat(mediaDock.key, mediaDock.share).apply();
        }
        boolean changed = false;
        if (intent.hasExtra("tab")) {
            int tab = intent.getIntExtra("tab", TAB_KEYBOARD);
            if (tab >= 0 && tab < TAB_NAMES.length) {
                if (gamepadFullscreen && tab != TAB_GAMEPAD) gamepadView.setFullscreen(false);
                currentTab = tab;
                oneHandMode = false;
                thumbMode = false;
                changed = true;
            }
        }
        if (intent.hasExtra("onehand")) {
            oneHandMode = intent.getIntExtra("onehand", 1) != 0;
            changed = true;
        }
        if (intent.hasExtra("thumb")) {
            thumbMode = intent.getIntExtra("thumb", 1) != 0;
            changed = true;
        }
        if (intent.hasExtra("hand")) {
            rightHanded = intent.getIntExtra("hand", 1) != 0;
            if (deckView != null) deckView.setRightHanded(rightHanded);
            applyOneHandLayout();
            changed = true;
        }
        applyModeVisibility();
        applyStatus();
        if (intent.hasExtra("overlay")) {
            setOverlay(intent.getIntExtra("overlay", OVERLAY_NONE));
        } else if (changed) {
            setOverlay(OVERLAY_NONE);
        }
        if (intent.hasExtra("pair_dialog")) showPairingDialog();
        if (intent.hasExtra("community")) {
            int page = intent.getIntExtra("community", 0);
            new Handler(Looper.getMainLooper()).postDelayed(() -> {
                if (isDestroyed() || isFinishing()) return;
                if (page == 1) showWelcome();
                if (page == 2) community.feedback(TAB_NAMES[currentTab], pcMode);
                if (page == 3) community.settings();
            }, 900);
        }
        if (intent.hasExtra("help")) showHelpDialog();
        if (intent.getIntExtra("uisizedlg", 0) == 1) contentFrame.post(this::showUiSizeDialog);
        if (intent.getIntExtra("ptrlat", 0) == 1) contentFrame.post(this::showPointerLatency);
        if (intent.getIntExtra("moredlg", 0) == 1) contentFrame.post(this::showMoreSettingsDialog);
        // Debug/test hook: fire the new media keys once so the tablet can log them via getevent.
        // 1 = tap every new key, 2 = hold the 2x key (mouse left down/up), 3 = hold rewind/fast-forward.
        int mediaTest = intent.getIntExtra("mediatest", 0);
        if (mediaTest == 1 && hid != null) {
            contentFrame.postDelayed(() -> hid.tapConsumer(HidConstants.CONSUMER_PREV_TRACK), 500);
            contentFrame.postDelayed(() -> hid.tapConsumer(HidConstants.CONSUMER_PLAY_PAUSE), 1000);
            contentFrame.postDelayed(() -> hid.tapConsumer(HidConstants.CONSUMER_NEXT_TRACK), 1500);
        } else if (mediaTest == 2 && hid != null) {
            contentFrame.postDelayed(() -> hid.tapKey(0, HidConstants.KEY_SYSRQ), 800);
            contentFrame.postDelayed(() -> hid.tapKey(HidConstants.MOD_LEFT_ALT, HidConstants.KEY_TAB), 2000);
        } else if (mediaTest == 3 && hid != null) {
            contentFrame.postDelayed(() -> hid.tapConsumer(HidConstants.CONSUMER_BRIGHTNESS_DECREMENT), 800);
            contentFrame.postDelayed(() -> hid.tapConsumer(HidConstants.CONSUMER_BRIGHTNESS_INCREMENT), 1600);
        }
        // Debug/test hook: open the collapsed 平板/电脑 menu so it can be screenshotted.
        if (intent.getIntExtra("modemenu", 0) == 1) {
            new Handler(Looper.getMainLooper()).postDelayed(() -> {
                if (!isFinishing() && !isDestroyed()) showModeMenu(more);
            }, 900);
        }
        // Show the same menu as a tap on the header ellipsis.
        if (intent.getIntExtra("moremenu", 0) == 1) {
            new Handler(Looper.getMainLooper()).postDelayed(() -> {
                if (!isFinishing() && !isDestroyed()) showActions(more);
            }, 700);
        }
        // Debug/test hook: movement pad type / size, and the settings dialog screenshot.
        if (gamepadView != null && intent.hasExtra("gppad")) {
            gamepadView.setPadScale(intent.getIntExtra("gppad", 100) / 100f);
        }
        if (gamepadView != null && intent.hasExtra("gpbtn")) {
            gamepadView.setBtnScale(intent.getIntExtra("gpbtn", 100) / 100f);
        }
        if (gamepadView != null && intent.hasExtra("gpsize")) {
            float both = intent.getIntExtra("gpsize", 100) / 100f;
            gamepadView.setPadScale(both);
            gamepadView.setBtnScale(both);
        }
        if (gamepadView != null && intent.hasExtra("gpcompat")) {
            gamepadView.setHatCompat(intent.getIntExtra("gpcompat", 0) == 1);
        }
        if (gamepadView != null && intent.hasExtra("gpstickhat")) {
            gamepadView.setPadStickHatCompat(intent.getIntExtra("gpstickhat", 0) == 1);
        }
        if (gamepadView != null && intent.hasExtra("gptouch")) {
            gamepadView.setTouchMode(intent.getIntExtra("gptouch", 1));
        }
        if (gamepadView != null && intent.getIntExtra("gpbuzz", 0) == 1) {
            contentFrame.postDelayed(gamepadView::selfTestHaptics, 900);
        }
        if (gamepadView != null && intent.hasExtra("gptouchx")) {
            gamepadView.setTouchMoveOnly(intent.getIntExtra("gptouchx", 0) == 1);
        }
        if (gamepadView != null && intent.hasExtra("gpfast")) {
            gamepadView.setFastMode(intent.getIntExtra("gpfast", 0) == 1);
        }
        if (gamepadView != null && intent.hasExtra("gphaptic")) {
            gamepadView.setHaptics(intent.getIntExtra("gphaptic", 1) == 1);
        }
        if (gamepadView != null && intent.hasExtra("gprz")) {
            gamepadView.setStickAxisMode(intent.getIntExtra("gprz", 0));
        }
        // Debug/test hook: pointer sensitivity, so adb screenshots can cover every chip state.
        if (intent.hasExtra("sens")) {
            PointerSettings.setSpeed(this, intent.getIntExtra("sens", 100) / 100f);
        }
        if (intent.hasExtra("rows")) {
            PointerSettings.setRows(this, intent.getIntExtra("rows", 3));
        }
        if (intent.hasExtra("accel")) {
            PointerSettings.setAccel(this, intent.getIntExtra("accel", 1) == 1);
        }
        if (touchpadView != null) touchpadView.invalidate();
        if (touchpadView != null && intent.getIntExtra("sensdialog", 0) == 1) {
            contentFrame.postDelayed(touchpadView::showSensitivityDialog, 700);
        }
        if (gamepadView != null && intent.getIntExtra("gplog", 0) == 1) {
            gamepadView.setDebugLog(true);
        }
        if (gamepadView != null && intent.getIntExtra("gpsim", 0) > 0) {
            final int scenario = intent.getIntExtra("gpsim", 0);
            new Handler(Looper.getMainLooper()).postDelayed(() -> {
                if (currentTab == TAB_GAMEPAD) gamepadView.debugSyntheticTouch(scenario);
            }, 900);
        }
        if (gamepadView != null && intent.getIntExtra("gpdialog", 0) == 1) {
            new Handler(Looper.getMainLooper()).postDelayed(() -> gamepadView.showSettingsDialog(), 900);
        }
        // Debug/test hook: 1 = 按键映射 dialog, 2 = the target picker of the A button, 3 = self test.
        // A main-looper Handler is used on purpose: --ei orient recreates the activity and a
        // View.postDelayed callback on the old view hierarchy would never run.
        final int gpmap = intent.getIntExtra("gpmap", 0);
        if (gamepadView != null && gpmap != 0) {
            new Handler(Looper.getMainLooper()).postDelayed(() -> {
                if (gpmap == 1) gamepadView.showMappingDialog();
                else if (gpmap == 2) gamepadView.debugShowTargetPicker(HidConstants.GP_A);
                else if (gpmap == 3) gamepadView.debugMappingSelfTest();
            }, 1600);
        }
        // Debug/test hook: open the gesture settings dialog so it can be screenshotted.
        if (intent.getIntExtra("stripdlg",0)==1) {
            new Handler(Looper.getMainLooper()).postDelayed(() -> touchpadView.showStripSettings(),900);
        }
        if (intent.getIntExtra("pgdlg", 0) == 1) {
            new Handler(Looper.getMainLooper()).postDelayed(this::showGestureDialog, 1600);
        }
        // Debug/test hook: open the pointer sensitivity dialog (speed / wheel rows / hold cadence).
        if (intent.getIntExtra("sensdlg", 0) == 1) {
            new Handler(Looper.getMainLooper()).postDelayed(
                    () -> SensitivityDialog.show(this, this::refreshPads), 1600);
        }
        // Debug/test hook: 1 = show the scroll strip in its "dragging" look for screenshots
        // (MIUI rejects adb input tap, so a real drag cannot be simulated). Value = finger position %.
        if (touchpadView != null && intent.hasExtra("striptest")) {
            final int pct = intent.getIntExtra("striptest", 50);
            new Handler(Looper.getMainLooper()).postDelayed(() -> {
                if (currentTab == TAB_TOUCHPAD) touchpadView.debugShowStripActive(pct);
            }, 1700);
        }
        // Debug/test hook: 1 = upper arrow lit, 2 = lower arrow lit, while the slider stays put
        // (verifies "tapping the arrows does not move the thumb"). v0.40.0.
        if (touchpadView != null && intent.hasExtra("striptap")) {
            final int dir = intent.getIntExtra("striptap", 1);
            new Handler(Looper.getMainLooper()).postDelayed(() -> {
                if (currentTab == TAB_TOUCHPAD) touchpadView.debugShowStripTap(dir);
            }, 1700);
        }
        // Debug/test hook (v0.40.2): press on the scroll-strip THUMB through the real path.
        // With --ei hidlog 1 the logcat must show "strip grab press: arrows muted, no wheel"
        // and no "sent id=3" report — proof that grabbing the thumb no longer fires the arrows.
        if (intent.getIntExtra("striptest", 0) > 0) {
            final int which = intent.getIntExtra("striptest", 1);
            new Handler(Looper.getMainLooper()).postDelayed(() -> {
                if (touchpadView != null && currentTab == TAB_TOUCHPAD) touchpadView.debugStripSendTest(which);
                else Log.i("PhoneKB-Pad", "striptest skipped: touchpad page not visible");
            }, 1800);
        }
        if (touchpadView != null && intent.hasExtra("stripgrab")) {
            new Handler(Looper.getMainLooper()).postDelayed(() -> {
                if (currentTab == TAB_TOUCHPAD) touchpadView.debugGrabPress();
            }, 1700);
        }
        // Debug/test hook: the floating touch pad overlay (adb cannot tap it) and its offset.
        if (gamepadView != null && intent.hasExtra("gptp")) {
            gamepadView.setTouchpadOpen(intent.getIntExtra("gptp", 0) == 1);
        }
        if (gamepadView != null && intent.hasExtra("gptpoff")) {
            gamepadView.setTouchpadOffsetDp(intent.getIntExtra("gptpoff", 0));
        }
        // Debug/test hook: 1 = arrow keys (default), 2 = rewind / fast-forward for the media ±10s keys.
        if (intent.hasExtra("seek")) {
            MediaView.setSeekImpl(intent.getIntExtra("seek", 1));
        }
        // Debug/test hook: emit a fixed gamepad sequence so the host input events can be captured
        // with "adb shell getevent" (adb cannot tap the on-screen gamepad).
        if (intent.hasExtra("hidlog")) HidManager.setTimingLog(intent.getIntExtra("hidlog",0)==1);
        // Debug/test hook: press a key, wobble inside the 9 dp slop, release — proves slop works.
        if (intent.getIntExtra("kbslop", 0) == 1) {
            new Handler(Looper.getMainLooper()).postDelayed(() -> {
                if (keyboardView != null && currentTab == TAB_KEYBOARD) keyboardView.debugSlopTest();
                else Log.i("PhoneKB-KB", "slop test skipped: keyboard page not visible");
            }, 2000);
        }
        // Debug/test hook: log every keyboard hit / move-out / release with coordinates and hold time
        // so "点了没出字" and "按 A 出 B" can be told apart from a real logcat trace.
        if (intent.getIntExtra("keylog", 0) == 1) {
            if (keyboardView != null) keyboardView.setKeyLog(true);
            if (thumbKeyboard != null) thumbKeyboard.setKeyLog(true);
            if (overlayKeyboard != null) overlayKeyboard.setKeyLog(true);
        }
        // Debug/test hook: show the 9-key letter strip for a screenshot (--ei t9pop 1), or walk the
        // whole path "press pad 7 → slide one cell → lift" so logcat proves the letter went out.
        if (intent.getIntExtra("t9pop", 0) == 1) {
            new Handler(Looper.getMainLooper()).postDelayed(() -> {
                if (keyboardView != null && currentTab == TAB_KEYBOARD) keyboardView.debugShowT9Popup();
                else Log.i("PhoneKB-KB", "t9 popup skipped: keyboard page not visible");
            }, 2000);
        }
        if (intent.getIntExtra("t9test", 0) == 1) {
            new Handler(Looper.getMainLooper()).postDelayed(() -> {
                if (keyboardView != null && currentTab == TAB_KEYBOARD) keyboardView.debugT9Test();
                else Log.i("PhoneKB-KB", "t9 test skipped: keyboard page not visible");
            }, 2000);
        }
        // Debug/test hook (v0.43.0): enter / leave the immersive gamepad, and toggle the cross keys.
        if (intent.hasExtra("gpcross")) {
            if (gamepadView != null) gamepadView.setCrossOn(intent.getIntExtra("gpcross", 1) != 0);
        }
        if (intent.getIntExtra("gpedit",0)==1) {
            new Handler(Looper.getMainLooper()).postDelayed(() -> {
                if (gamepadView!=null && currentTab==TAB_GAMEPAD) gamepadView.editXbox();
            },2100);
        }
        if (intent.getIntExtra("gpfull", 0) == 1) {
            new Handler(Looper.getMainLooper()).postDelayed(() -> {
                if (gamepadView != null && currentTab == TAB_GAMEPAD) gamepadView.setFullscreen(true);
                else Log.i("PhoneKB-GP", "gpfull skipped: gamepad page not visible");
            }, 1500);
        }
        if (intent.getIntExtra("hidlegacy", 0) == 1) HidManager.setLegacySend(true);
        int gpTest = intent.getIntExtra("gptest", 0);
        if (gpTest > 0) {
            new Thread(() -> runGamepadSelfTest(gpTest), "gamepad-self-test").start();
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
    private void runGamepadSelfTest(int mode) {
        HidManager manager = hid;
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

    // ------------------------------------------------------------- immersive

    private void applyImmersive() {
        View decor = getWindow().getDecorView();
        if (decor.getWindowToken() == null) return;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            WindowInsetsController controller = getWindow().getInsetsController();
            if (controller == null) return;
            if (landscape) {
                controller.hide(WindowInsets.Type.statusBars() | WindowInsets.Type.navigationBars());
                controller.setSystemBarsBehavior(
                        WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            } else {
                int light = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                        | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                controller.setSystemBarsAppearance(light, light);
                controller.show(WindowInsets.Type.statusBars() | WindowInsets.Type.navigationBars());
            }
        } else {
            if (landscape) {
                decor.setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                        | View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
            } else {
                decor.setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
            }
        }
    }

    // --------------------------------------------------------------- service

    private void startKeepAlive() {
        try {
            Intent service = new Intent(this, KeepAliveService.class);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(service);
            else startService(service);
        } catch (Exception e) {
            Log.w(TAG, "keepalive start failed", e);
        }
    }
}