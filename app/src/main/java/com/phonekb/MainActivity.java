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
        remotePill.setTextColor(on?Ui.ACCENT:Ui.TEXT);
        remotePill.setBackground(Ui.roundedStroke(this,on?Ui.KEY_PRESSED:0x77ffffff,0xeeffffff,1,24));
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
        ControlPage remote=new ControlPage(this,"息屏遥控");
        LinearLayout box=remote.body;
        remote.section("音量键操作");
        TextView hint=plainText("",16,Ui.TEXT);
        hint.setBackground(Ui.rounded(this,Ui.SURFACE,16));
        box.addView(hint,-1,dp(76));
        remote.section("翻页方式");
        android.widget.Spinner mode=new android.widget.Spinner(this);
        mode.setAdapter(new android.widget.ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,
                new String[]{"上下方向键","Page Up / Page Down","鼠标滚轮","左右方向键"}));
        int initial=previewVideo ? VideoScroll.MODE : p.getInt("mode",0);
        mode.setSelection(initial==VideoScroll.MODE?0:initial);
        android.widget.RadioGroup tabs=new android.widget.RadioGroup(this);
        tabs.setOrientation(LinearLayout.HORIZONTAL);
        for(String label:new String[]{"阅读","短视频"}) {
            android.widget.RadioButton option=new android.widget.RadioButton(this);
            option.setId(View.generateViewId());
            option.setText(label);
            option.setTextColor(Ui.TEXT);
            option.setButtonTintList(android.content.res.ColorStateList.valueOf(Ui.ACCENT));
            tabs.addView(option,new LinearLayout.LayoutParams(0,dp(52),1));
        }
        tabs.check(tabs.getChildAt(initial==VideoScroll.MODE?1:0).getId());
        box.addView(tabs);
        mode.setVisibility(initial==VideoScroll.MODE?View.GONE:View.VISIBLE);
        box.addView(mode,-1,dp(52));
        android.widget.Spinner strength=new android.widget.Spinner(this);
        strength.setAdapter(new android.widget.ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,
                new String[]{"滑动力度 · 轻度","滑动力度 · 标准","滑动力度 · 强力"}));
        strength.setSelection(p.getInt("video_strength",1));
        strength.setVisibility(tabs.getCheckedRadioButtonId()==tabs.getChildAt(1).getId()?View.VISIBLE:View.GONE);
        box.addView(strength,-1,dp(48));
        android.widget.Switch reverse=new android.widget.Switch(this);
        Runnable describe=()->{
            boolean video=tabs.getCheckedRadioButtonId()==tabs.getChildAt(1).getId();
            String up=video?"上一条":"上一页", down=video?"下一条":"下一页";
            hint.setText("＋   "+(reverse.isChecked()?down:up)+"       ｜       −   "+(reverse.isChecked()?up:down));
        };
        reverse.setOnCheckedChangeListener((v,on)->describe.run());
        describe.run();
        tabs.setOnCheckedChangeListener((group,id)->{
            boolean video=group.getChildAt(1).getId()==id;
            mode.setVisibility(video?View.GONE:View.VISIBLE);
            strength.setVisibility(video?View.VISIBLE:View.GONE);
            describe.run();
        });
        android.widget.Switch repeat=new android.widget.Switch(this);
        android.widget.Switch vibrate=new android.widget.Switch(this);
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
        remote.section("保存后，点主界面顶部的「息屏遥控」启用");
        remote.row(Icons.BACK,"保存并返回",()->{
                        p.edit().putInt("mode",tabs.getCheckedRadioButtonId()==tabs.getChildAt(1).getId()?VideoScroll.MODE:mode.getSelectedItemPosition())
                        .putInt("video_strength",strength.getSelectedItemPosition())
                        .putBoolean("reverse",reverse.isChecked()).putBoolean("repeat",repeat.isChecked())
                        .putBoolean("vibrate",vibrate.isChecked())
                        .putInt("interval",times[speed.getSelectedItemPosition()]).apply();
            remote.dialog.dismiss();
        });
        remote.show();
    }

    private ModePanel modePanel;
    private LinearLayout keyboardUpper;
    private TextView padOptions;
    private LinearLayout root;
    private IconView more;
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
        Ui.applyFinish(Finish.from(getSharedPreferences("phonekb", MODE_PRIVATE).getString("finish", null)));
        setTheme(getResources().getIdentifier(Ui.wood() ? "Walnut" : "PhoneKB", "style", getPackageName()));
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
        twoHandSwapped = prefs.getBoolean("twohand_swapped", true);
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
        footer.setText("PhoneKB v3.0.0-beta.1 · 蓝牙 HID · 平板 / 电脑 · 键盘 / 触控板 / 媒体 / 手柄 / 双手");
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
            final android.graphics.Paint stroke = Ui.fill(Ui.TEXT);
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
        remotePill=plainText("",13,Ui.TEXT);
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
        more = new IconView(this,Icons.SETTINGS,Ui.TEXT);
        more.setInset(.15f);
        more.setContentDescription("设置");
        more.setOnClickListener(this::showActions);
        bar.addView(more, hit, hit);
        refreshSwapPill();
    }

    private void showActions(View anchor) {
        showMoreSettingsDialog();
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
        TextView expand=plainText("双击横条恢复全高",13,Ui.TEXT_DIM);
        blankFrame.addView(expand,new FrameLayout.LayoutParams(-1,dp(48),Gravity.BOTTOM));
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
        TextView title = plainText(track ? "触控板" : "媒体", 26, Ui.TEXT);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        heading.addView(title);
        page.handle.setContentDescription("拖动调整高度，双击复位");
        heading.addView(page.handle, new LinearLayout.LayoutParams(0,-1,1));
        if (track) {
            padOptions = plainText( PointerSettings.speedLabel(this), 16, Ui.TEXT_DIM);
            android.graphics.drawable.Drawable controls = new android.graphics.drawable.Drawable() {
                private final android.graphics.Paint pen = Ui.fill(Ui.TEXT_DIM);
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
            int accent = Ui.KEY_PRESSED;
            tab.setBackground(selected ? Ui.rounded(this, accent, 16) : null);
            tab.setVisibility(oneHandMode ? View.GONE : View.VISIBLE);
        }

        boolean typing = currentTab == TAB_KEYBOARD;
        if (modePanel != null) modePanel.select(currentTab, gamepadFullscreen || typing);
        if (!landscape) statusTitle.setTextSize(typing ? 15 : 18);
        if (currentTab == TAB_GAMEPAD && gamepadFullscreen && gamepadView.getLayoutMode() == GamepadView.LAYOUT_XBOX) root.setBackgroundColor(Ui.BG);
        else if (currentTab == TAB_GAMEPAD) root.setBackgroundColor(Ui.BG);
        else root.setBackground(Glass.background());
        getWindow().setStatusBarColor(Ui.BG);
        getWindow().setNavigationBarColor(Ui.BG);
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
                .setNeutralButton("设置", (dialog, which) -> showMoreSettingsDialog())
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

    private void showMoreSettingsDialog() {
        ControlPage page=new ControlPage(this,"设置");
        page.section("外观");
        AppearanceDialog.addCards(this,page.body,next->{
            page.dialog.dismiss();
            applyFinish(next);
            showMoreSettingsDialog();
        });
        page.section("控制");
        page.row(Icons.KEYS,"键盘与输入",this::keyboardOptions);
        page.row(Icons.PAD,"指针与手势",()->pointerOptions(false));
        page.row(Icons.GAME,"手柄与映射",()->controllerOptions(page));
        page.row(Icons.POWER,"息屏遥控",this::remoteOptions);
        page.section("系统");
        page.row(Icons.DEV_PC,"连接与兼容性",()->connectionOptions(page));
        page.row(Icons.SETTINGS,"高级设置",this::advancedOptions);
        page.row(Icons.MENU,"关于 PhoneKB",this::aboutOptions);
        page.show();
    }

    private void keyboardOptions() {
        ControlPage page=new ControlPage(this,"键盘与输入");
        page.choices("键盘布局",new String[]{"电脑键盘","手机 · 26 键","手机 · 九键"},
                keyboardView.getLayout(),index->{
                    keyboardView.setLayout(index);
                    prefs.edit().putInt("kb_layout",index).apply();
                });
        page.section("显示");
        page.row(Icons.SETTINGS,"界面大小",this::showUiSizeDialog);
        page.show();
    }

    private void connectionOptions(ControlPage parent) {
        ControlPage page=new ControlPage(this,"连接与兼容性");
        page.choices("控制设备类型",new String[]{"平板 · Android","电脑 · Windows"},pcMode?1:0,i->setPcMode(i==1));
        page.section("蓝牙");
        page.row(Icons.DEV_PHONE,"设备管理",()->page.leave(()->parent.leave(this::showDeviceSheet)));
        page.row(Icons.DEV_PC,"配对新设备",()->page.leave(()->parent.leave(this::beginPairing)));
        if(!hid.isConnected()) page.row(Icons.ROTATE,"重新连接",()->page.leave(()->parent.leave(retryIfError)));
        page.toggle("设备抢连守护",hid.guardEnabled(),on->hid.setGuardEnabled(on));
        page.show();
    }

    private void aboutOptions() {
        ControlPage page=new ControlPage(this,"关于 PhoneKB");
        page.section("PhoneKB · 蓝牙遥控");
        page.row(Icons.KEYS,"使用说明",this::showHelpDialog);
        page.row(Icons.MENU,"问题反馈",()->community.feedback(TAB_NAMES[currentTab],pcMode));
        page.row(Icons.ROTATE,"版本与更新",community::settings);
        page.show();
    }

    private void controllerOptions(ControlPage parent) {
        ControlPage page=new ControlPage(this,"手柄与映射");
        page.row(Icons.GAME,"手柄设置与布局",()->page.leave(()->parent.leave(gamepadView::showSettingsDialog)));
        page.row(Icons.KEYS,"按键映射",()->page.leave(()->parent.leave(gamepadView::showMappingDialog)));
        page.section("兼容性");
        page.toggle("LT / RT 同时发送 L1 / R1",PointerSettings.ltCompat(),on->PointerSettings.setLtCompat(this,on));
        int[] hatValues = {0x0F, 8, 0};
        String[] hatLabels = {"15（标准，默认）", "8", "0"};
        int hatIndex = 0;
        int storedHat = prefs.getInt("gp_null_hat", 0x0F);
        for (int i = 0; i < hatValues.length; i++) if (hatValues[i] == storedHat) hatIndex = i;
        page.choices("方向键居中值", hatLabels, hatIndex, index -> {
            prefs.edit().putInt("gp_null_hat", hatValues[index]).apply();
            GamepadView.setNeutralHat(hatValues[index]);
            toast("方向键居中值已改为 " + hatValues[index] + "，回游戏里再试一次");
        });

        page.show();
    }

    private void advancedOptions() {
        ControlPage page=new ControlPage(this,"高级设置");
        int[] gapValues = {2, 6, 9, 12};
        String[] gapLabels = {"2 ms 极速（旧行为）", "6 ms 跟手", "9 ms 标准（默认）", "12 ms 省蓝牙"};
        int gapIndex = 2;
        int storedGap = PointerSettings.reportMs();
        for (int i = 0; i < gapValues.length; i++) if (gapValues[i] == storedGap) gapIndex = i;
        page.choices("指针发送间隔", gapLabels, gapIndex, index -> {
            PointerSettings.setReportMs(this, gapValues[index]);
            HidManager.mouseGapMs = gapValues[index];
            toast("指针节奏已改为每 " + gapValues[index] + " ms 一份报告");
        });

        page.section("性能");
        page.toggle("极速模式",PointerSettings.fast(),on->PointerSettings.setFast(this,on));
        page.row(Icons.PAD,"指针延迟测量",this::showPointerLatency);
        page.show();
    }

    private void pointerOptions(boolean quick) {
        ControlPage page=new ControlPage(this,"指针与手势");
        if(quick) {
            page.section("快捷操作");
            page.row(Icons.KEYS,"数字键盘",()->page.leave(()->toggleOverlay(OVERLAY_NUMPAD)));
            page.row(Icons.KEYS,"浮层键盘",()->page.leave(()->toggleOverlay(OVERLAY_KEYBOARD)));
            page.row(Icons.MENU,"发送菜单键",()->page.leave(()->hid.tapConsumer(HidConstants.CONSUMER_MENU)));
        }
        page.section("指针");
        TextView speed=plainText("指针灵敏度    "+PointerSettings.speedLabel(this),16,Ui.TEXT);
        page.body.addView(speed,-1,dp(44));
        android.widget.SeekBar slider=new android.widget.SeekBar(this);
        slider.setContentDescription("指针灵敏度");
        slider.setMax(Math.round((PointerSettings.SPEED_MAX-PointerSettings.SPEED_MIN)*10));
        slider.setProgress(Math.round((PointerSettings.speed()-PointerSettings.SPEED_MIN)*10));
        slider.setThumbTintList(android.content.res.ColorStateList.valueOf(Ui.ACCENT));
        slider.setProgressTintList(android.content.res.ColorStateList.valueOf(Ui.ACCENT));
        slider.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener(){
            public void onStartTrackingTouch(android.widget.SeekBar v) {}
            public void onStopTrackingTouch(android.widget.SeekBar v) {}
            public void onProgressChanged(android.widget.SeekBar v,int n,boolean user) {
                if (!user) return;
                PointerSettings.setSpeed(MainActivity.this,PointerSettings.SPEED_MIN+n*.1f);
                speed.setText("指针灵敏度    "+PointerSettings.speedLabel(MainActivity.this));
                if (padOptions!=null) padOptions.setText(PointerSettings.speedLabel(MainActivity.this));
            }
        });
        page.body.addView(slider,-1,dp(48));
        page.row(Icons.PAD,"指针加速与滚轮",()->SensitivityDialog.show(this,()->{
            slider.setProgress(Math.round((PointerSettings.speed()-PointerSettings.SPEED_MIN)*10));
            speed.setText("指针灵敏度    "+PointerSettings.speedLabel(this));
            refreshPads();
        }));
        page.row(Icons.UP_ARROW,"滚动条位置与大小",touchpadView::showStripSettings);
        page.toggle("滚轮振动",PointerSettings.stripHaptic(),on->PointerSettings.setStripHaptic(this,on));
        page.section("触控板手势");

        page.row(Icons.HANDS,"手势设置与恢复默认",this::showGestureDialog);
        page.choices("点击方式",new String[]{"抬手点击","按下即点"},PointerSettings.clickDown()?1:0,
                i->PointerSettings.setClickDown(this,i==1));
        int value=PointerSettings.longPressMs();
        page.choices("长按拖拽",new String[]{"250 ms","350 ms · 默认","450 ms"},value==250?0:value==450?2:1,
                i->PointerSettings.setLongPressMs(this,250+i*100));
        page.show();
    }

    private void showAppearance() { showMoreSettingsDialog(); }

    private void applyFinish(Finish next) {
            if (Ui.finish == next) return;
            prefs.edit().putString("finish", next.id).apply();
            Ui.applyFinish(next);
            getTheme().applyStyle(getResources().getIdentifier(Ui.wood() ? "Walnut" : "PhoneKB", "style", getPackageName()), true);
            int savedOverlay = overlay;
            boolean full = gamepadView != null && gamepadView.isFullscreen();
            setContentView(buildUi());
            if (full && currentTab == TAB_GAMEPAD) gamepadView.setFullscreen(true);
            applyStatus();
            applyModeVisibility();
            setOverlay(savedOverlay);
            refreshChrome();
            root.post(this::applyImmersive);
    }

    private void showPadOptions() { pointerOptions(true); }

    private void showGestureDialog() {
        GestureDialog.show(this, pcMode, landscape, this::refreshPads);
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

        ControlPage devices=new ControlPage(this,"设备管理");
        Dialog dialog=devices.dialog;
        LinearLayout box=devices.body;
        devices.choices("控制设备类型",new String[]{"平板 · Android","电脑 · Windows"},pcMode?1:0,i->setPcMode(i==1));
        devices.section("蓝牙设备");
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
            new Handler(Looper.getMainLooper()).postDelayed(this::showDeviceSheet,120);
        });
        LinearLayout.LayoutParams halfLp = new LinearLayout.LayoutParams(0, dp(48), 1f);
        halfLp.rightMargin = dp(8);
        actions.addView(refresh, halfLp);

        TextView pair = plainText("配对新设备…", 12, Ui.ACCENT);
        pair.setGravity(Gravity.CENTER);
        pair.setBackground(Ui.rounded(this, Ui.SURFACE_2, 12));
        pair.setOnClickListener(v -> {
            dialog.dismiss();
            beginPairing();
        });
        actions.addView(pair, new LinearLayout.LayoutParams(0, dp(48), 1f));

        TextView note = plainText("蓝牙 HID 一次只能连一台主机；切换时会先松开所有按住的键", 10, Ui.TEXT_DIM);
        note.setPadding(0, dp(10), 0, 0);
        box.addView(note);

        devices.show();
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
        Dialog dialog = new Dialog(this, android.R.style.Theme_Material_Light_NoActionBar);
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        installInsetsPadding(scroll);
        scroll.setBackground(Glass.background());
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setPadding(dp(24),dp(28),dp(24),dp(20));
        scroll.addView(box);
        box.addView(plainText("PhoneKB",24,Ui.ACCENT));
        TextView title = plainText("连接设备",34,Ui.TEXT);
        title.setPadding(0,dp(32),0,dp(8));
        box.addView(title);
        box.addView(plainText("打开蓝牙，对方无需安装应用",15,Ui.TEXT_DIM));
        box.addView(new PairingArt(this), new LinearLayout.LayoutParams(-1,dp(192)));
        boolean[] computer = {pcMode};
        box.addView(SettingsRows.MORE.segment(this,new String[]{"平板","电脑"},
                pcMode ? 1 : 0, index -> computer[0] = index == 1));
        TextView pair = plainText("开始配对",19,0xffffffff);
        android.graphics.drawable.GradientDrawable face = new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{Ui.wood()?0xff986442:0xffd7452c,Ui.ACCENT});
        face.setCornerRadius(dp(28));
        pair.setBackground(face);
        pair.setOnClickListener(v -> {
            dialog.dismiss();
            setPcMode(computer[0]);
            selectTab(TAB_TOUCHPAD);
            beginPairing();
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1,dp(56));
        lp.topMargin = dp(24);
        box.addView(pair,lp);
        TextView skip = plainText("先体验",15,Ui.TEXT_DIM);
        skip.setOnClickListener(v -> dialog.dismiss());
        box.addView(skip,new LinearLayout.LayoutParams(-1,dp(56)));
        dialog.setContentView(scroll);
        dialog.show();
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
        Handler callbacks = new Handler(Looper.getMainLooper());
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
        if (intent.hasExtra("gpsweep")) HidDiagnostics.startGamepadSweep(hid, this::toast);
        if (intent.hasExtra("devlist")) {
            Log.i(TAG, "devlist requested, landscape=" + landscape);
            // A main-looper handler, not view.postDelayed: the forced orientation change recreates the
            // activity, and a pending view.post on the destroyed hierarchy would never run.
            callbacks.postDelayed(this::showDeviceSheet, 1600);
        }
        // Debug/test hook: same call as tapping 「断开」 on the connected row, so the muted
        // auto-reconnect can be checked from adb (there is no way to tap in MIUI).
        if (intent.hasExtra("devcut")) {
            int ms = Math.max(500, intent.getIntExtra("devcut", 6000));
            callbacks.postDelayed(() -> {
                if (hid != null) hid.disconnectCurrent();
            }, ms);
        }
        int preview=intent.getIntExtra("remoteoptions",0);
        if (preview==1 || preview==2)
            callbacks.postDelayed(()->remoteOptions(preview==2),900);
        if (intent.getIntExtra("padcheck",0)==1) PadProbe.check(this);
        if (intent.hasExtra("mousetest")) {
            int ms = intent.getIntExtra("mousetest", 0);
            if (ms < 1000) ms = 4000;
            HidDiagnostics.startMouseStress(hid, this::toast, ms);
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
            callbacks.postDelayed(() -> {
                if (isDestroyed() || isFinishing()) return;
                if (page == 1) showWelcome();
                if (page == 2) community.feedback(TAB_NAMES[currentTab], pcMode);
                if (page == 3) community.settings();
            }, 900);
        }
        if (intent.hasExtra("help")) showHelpDialog();
        if (intent.getIntExtra("uisizedlg", 0) == 1) contentFrame.post(this::showUiSizeDialog);
        if (intent.getIntExtra("ptrlat", 0) == 1) contentFrame.post(this::showPointerLatency);
        if (intent.getIntExtra("moredlg", 0) == 1) callbacks.postDelayed(this::showMoreSettingsDialog,900);
        if (intent.getIntExtra("pointerpage",0)==1) callbacks.postDelayed(this::showPadOptions,900);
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
            callbacks.postDelayed(() -> {
                if (!isFinishing() && !isDestroyed()) showModeMenu(more);
            }, 900);
        }
        // Show the same menu as a tap on the header ellipsis.
        if (intent.getIntExtra("moremenu", 0) == 1) {
            callbacks.postDelayed(() -> {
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
            callbacks.postDelayed(() -> {
                if (currentTab == TAB_GAMEPAD) gamepadView.debugSyntheticTouch(scenario);
            }, 900);
        }
        if (gamepadView != null && intent.getIntExtra("gpdialog", 0) == 1) {
            callbacks.postDelayed(() -> gamepadView.showSettingsDialog(), 900);
        }
        // Debug/test hook: 1 = 按键映射 dialog, 2 = the target picker of the A button, 3 = self test.
        // A main-looper Handler is used on purpose: --ei orient recreates the activity and a
        // View.postDelayed callback on the old view hierarchy would never run.
        final int gpmap = intent.getIntExtra("gpmap", 0);
        if (gamepadView != null && gpmap != 0) {
            callbacks.postDelayed(() -> {
                if (gpmap == 1) gamepadView.showMappingDialog();
                else if (gpmap == 2) gamepadView.debugShowTargetPicker(HidConstants.GP_A);
                else if (gpmap == 3) gamepadView.debugMappingSelfTest();
            }, 1600);
        }
        // Debug/test hook: open the gesture settings dialog so it can be screenshotted.
        if (intent.getIntExtra("stripdlg",0)==1) {
            callbacks.postDelayed(() -> touchpadView.showStripSettings(),900);
        }
        if (intent.getIntExtra("appearance",0)==1) callbacks.postDelayed(this::showAppearance,900);
        if (intent.getIntExtra("pgdlg", 0) == 1) {
            callbacks.postDelayed(this::showGestureDialog, 1600);
        }
        // Debug/test hook: open the pointer sensitivity dialog (speed / wheel rows / hold cadence).
        if (intent.getIntExtra("sensdlg", 0) == 1) {
            callbacks.postDelayed(
                    () -> SensitivityDialog.show(this, this::refreshPads), 1600);
        }
        // Debug/test hook: 1 = show the scroll strip in its "dragging" look for screenshots
        // (MIUI rejects adb input tap, so a real drag cannot be simulated). Value = finger position %.
        if (touchpadView != null && intent.hasExtra("striptest")) {
            final int pct = intent.getIntExtra("striptest", 50);
            callbacks.postDelayed(() -> {
                if (currentTab == TAB_TOUCHPAD) touchpadView.debugShowStripActive(pct);
            }, 1700);
        }
        // Debug/test hook: 1 = upper arrow lit, 2 = lower arrow lit, while the slider stays put
        // (verifies "tapping the arrows does not move the thumb"). v0.40.0.
        if (touchpadView != null && intent.hasExtra("striptap")) {
            final int dir = intent.getIntExtra("striptap", 1);
            callbacks.postDelayed(() -> {
                if (currentTab == TAB_TOUCHPAD) touchpadView.debugShowStripTap(dir);
            }, 1700);
        }
        // Debug/test hook (v0.40.2): press on the scroll-strip THUMB through the real path.
        // With --ei hidlog 1 the logcat must show "strip grab press: arrows muted, no wheel"
        // and no "sent id=3" report — proof that grabbing the thumb no longer fires the arrows.
        if (intent.getIntExtra("striptest", 0) > 0) {
            final int which = intent.getIntExtra("striptest", 1);
            callbacks.postDelayed(() -> {
                if (touchpadView != null && currentTab == TAB_TOUCHPAD) touchpadView.debugStripSendTest(which);
                else Log.i("PhoneKB-Pad", "striptest skipped: touchpad page not visible");
            }, 1800);
        }
        if (touchpadView != null && intent.hasExtra("stripgrab")) {
            callbacks.postDelayed(() -> {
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
            callbacks.postDelayed(() -> {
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
            callbacks.postDelayed(() -> {
                if (keyboardView != null && currentTab == TAB_KEYBOARD) keyboardView.debugShowT9Popup();
                else Log.i("PhoneKB-KB", "t9 popup skipped: keyboard page not visible");
            }, 2000);
        }
        if (intent.getIntExtra("t9test", 0) == 1) {
            callbacks.postDelayed(() -> {
                if (keyboardView != null && currentTab == TAB_KEYBOARD) keyboardView.debugT9Test();
                else Log.i("PhoneKB-KB", "t9 test skipped: keyboard page not visible");
            }, 2000);
        }
        // Debug/test hook (v0.43.0): enter / leave the immersive gamepad, and toggle the cross keys.
        if (intent.hasExtra("gpcross")) {
            if (gamepadView != null) gamepadView.setCrossOn(intent.getIntExtra("gpcross", 1) != 0);
        }
        if (intent.getIntExtra("gpedit",0)==1) {
            callbacks.postDelayed(() -> {
                if (gamepadView!=null && currentTab==TAB_GAMEPAD) gamepadView.editXbox();
            },2100);
        }
        if (intent.getIntExtra("gpfull", 0) == 1) {
            callbacks.postDelayed(() -> {
                if (gamepadView != null && currentTab == TAB_GAMEPAD) gamepadView.setFullscreen(true);
                else Log.i("PhoneKB-GP", "gpfull skipped: gamepad page not visible");
            }, 1500);
        }
        if (intent.getIntExtra("hidlegacy", 0) == 1) HidManager.setLegacySend(true);
        HidDiagnostics.runTests(intent, hid);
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