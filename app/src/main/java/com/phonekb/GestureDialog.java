package com.phonekb;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.view.Gravity;
import android.view.Window;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

final class GestureDialog {
    private GestureDialog() {}

    static void show(Activity activity, boolean pcMode, boolean landscape, Runnable refreshPads) {
        LinearLayout box = new LinearLayout(activity);
        box.setOrientation(LinearLayout.VERTICAL);
        int side = Ui.dpi(activity, 18);
        box.setPadding(side, Ui.dpi(activity, 6), side, 0);

        TextView gtitle = new TextView(activity);
        gtitle.setText("触控板手势");
        gtitle.setTextColor(Ui.TEXT);
        gtitle.setTextSize(17f);
        gtitle.setTypeface(null, android.graphics.Typeface.BOLD);
        gtitle.setPadding(0, Ui.dpi(activity, 4), 0, Ui.dpi(activity, 10));
        box.addView(gtitle, 0);
        SettingsRows.addSettingsLabel(box, "总开关（关掉后只剩移动 / 点击 / 双指滚动，最适合玩游戏时防误触）");
        SettingsRows.addSettingsChoice(box, new String[]{"全部关闭", "开启（默认）"}, PadGestures.on() ? 1 : 0,
                index -> {
                    PadGestures.setOn(activity, index == 1);
                    refreshPads.run();
                });

        SettingsRows.addSettingsLabel(box, "点按拖动（刚点完再按住就能拖，不用等长按）");
        SettingsRows.addSettingsChoice(box, new String[]{"关", "开（默认）"}, PadGestures.tapDrag() ? 1 : 0,
                index -> {
                    PadGestures.setTapDrag(activity, index == 1);
                    refreshPads.run();
                });

        SettingsRows.addSettingsLabel(box, "拖拽锁定（松手后左键还按着，下次点击才放下——选文字 / 拖文件很好用）");
        SettingsRows.addSettingsChoice(box, new String[]{"关", "开（默认）"}, PadGestures.dragLock() ? 1 : 0,
                index -> {
                    PadGestures.setDragLock(activity, index == 1);
                    refreshPads.run();
                });

        SettingsRows.addSettingsLabel(box, "惯性滚动（双指甩一下，松手后继续滑一节）");
        SettingsRows.addSettingsChoice(box, new String[]{"关", "开（默认）"}, PadGestures.fling() ? 1 : 0,
                index -> {
                    PadGestures.setFling(activity, index == 1);
                    refreshPads.run();
                });

        SettingsRows.addSettingsLabel(box, "自然滚动方向（内容跟着手指走，和手机一致）");
        SettingsRows.addSettingsChoice(box, new String[]{"关（默认，和以前一样）", "开"},
                PadGestures.natural() ? 1 : 0,
                index -> {
                    PadGestures.setNatural(activity, index == 1);
                    refreshPads.run();
                });

        SettingsRows.addSettingsLabel(box, "边缘续推（推到触控区边缘后继续加速，不用抬手重划）");
        SettingsRows.addSettingsChoice(box, new String[]{"关", "开（默认）"}, PadGestures.edge() ? 1 : 0,
                index -> {
                    PadGestures.setEdge(activity, index == 1);
                    refreshPads.run();
                });

        SettingsRows.addSettingsLabel(box, "误触抑制（手掌 / 一大片贴在屏幕上时不响应）");
        SettingsRows.addSettingsChoice(box, new String[]{"关", "开（默认）"}, PadGestures.palm() ? 1 : 0,
                index -> {
                    PadGestures.setPalm(activity, index == 1);
                    refreshPads.run();
                });

        SettingsRows.addSettingsLabel(box, "捏合 = Ctrl + 滚轮（缩放网页 / 图片；先试试自己的 App 认不认）");
        SettingsRows.addSettingsChoice(box, new String[]{"关（默认）", "开"}, PadGestures.pinch() ? 1 : 0,
                index -> {
                    PadGestures.setPinch(activity, index == 1);
                    refreshPads.run();
                });

        SettingsRows.addSettingsLabel(box, "电脑模式：双指横滑 = Shift + 滚轮（横向滚动）");
        SettingsRows.addSettingsChoice(box, new String[]{"关", "开（默认）"}, PadGestures.pcHScroll() ? 1 : 0,
                index -> {
                    PadGestures.setPcHScroll(activity, index == 1);
                    refreshPads.run();
                });

        SettingsRows.addSettingsLabel(box, "双指横滑动作（平板：右滑=返回；电脑：右滑=后退、左滑=前进）");
        SettingsRows.addSettingsChoice(box, new String[]{"关", "开（默认）"}, PadGestures.pcBack() ? 1 : 0,
                index -> {
                    PadGestures.setPcBack(activity, index == 1);
                    refreshPads.run();
                });

        SettingsRows.addSettingsLabel(box, "三指轻点（电脑中键，平板多任务）");
        SettingsRows.addSettingsChoice(box, new String[]{"关", "开（默认）"}, PadGestures.threeTap(activity) ? 1 : 0,
                i -> PadGestures.setThreeTap(activity,i == 1));
        SettingsRows.addSettingsLabel(box, "三指滑动（左右切换应用，上滑多任务，下滑回到桌面）");
        SettingsRows.addSettingsChoice(box, new String[]{"关", "开（默认）"}, PadGestures.three() ? 1 : 0,
                index -> {
                    PadGestures.setThree(activity, index == 1);
                    refreshPads.run();
                });

        SettingsRows.addSettingsLabel(box, "四指左右滑动");
        SettingsRows.addSettingsChoice(box, new String[]{"关（默认）", "开"}, PadGestures.four() ? 1 : 0,
                index -> {
                    PadGestures.setFour(activity, index == 1);
                    refreshPads.run();
                });

        SettingsRows.addSettingsLabel(box, pcMode ? "电脑四指动作" : "平板四指动作");
        SettingsRows.addSettingsChoice(box, new String[]{pcMode ? "虚拟桌面" : "切换应用", "切换曲目"},
                PadGestures.fourAction(activity), i -> PadGestures.setFourAction(activity,i));
        SettingsRows.addSettingsLabel(box, "批量操作");
        SettingsRows.addSettingsChoice(box, new String[]{"恢复默认手势", "全部关闭"}, -1, index -> {
            if (index == 0) {
                PadGestures.resetAll(activity);
                Toast.makeText(activity, "已恢复默认手势设置", Toast.LENGTH_SHORT).show();
            } else {
                PadGestures.setOn(activity, false);
                Toast.makeText(activity, "已关闭全部触控板手势", Toast.LENGTH_SHORT).show();
            }
            refreshPads.run();
        });

        // 结构和「手柄设置 / 按键映射」弹窗一致：整块内容在 ScrollView 里滚（标题也在里面），
        // 按钮固定在底部。用 AlertDialog 的话横屏只会渲染出前两行，所以这里用自定义 Dialog。
        final Dialog dialog = new Dialog(activity);
        ScrollView scroll = new ScrollView(activity);
        scroll.setFillViewport(false);
        scroll.addView(box);

        LinearLayout bottom = new LinearLayout(activity);
        bottom.setOrientation(LinearLayout.HORIZONTAL);
        bottom.setPadding(0, Ui.dpi(activity, 10), 0, 0);

        TextView close = new TextView(activity);
        close.setText("关闭");
        close.setTextColor(Ui.ACCENT);
        close.setTextSize(12.5f);
        close.setGravity(Gravity.CENTER);
        close.setPadding(0, Ui.dpi(activity, 10), 0, Ui.dpi(activity, 10));
        close.setBackground(Ui.roundedStroke(activity, Ui.SURFACE_2, Ui.ACCENT, 1.2f, 12));
        close.setOnClickListener(v -> {
            refreshPads.run();
            dialog.dismiss();
        });
        bottom.addView(close, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        LinearLayout outer = new LinearLayout(activity);
        outer.setOrientation(LinearLayout.VERTICAL);
        outer.setBackground(Ui.rounded(activity, Ui.SURFACE, 18));
        outer.setPadding(Ui.dpi(activity, 6), Ui.dpi(activity, 16), Ui.dpi(activity, 6), Ui.dpi(activity, 12));
        outer.addView(scroll, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        LinearLayout.LayoutParams bottomLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        bottomLp.leftMargin = Ui.dpi(activity, 12);
        bottomLp.rightMargin = Ui.dpi(activity, 12);
        outer.addView(bottom, bottomLp);
        dialog.setContentView(outer);

        Window gw = dialog.getWindow();
        if (gw != null) {
            gw.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            gw.setDimAmount(0.55f);
            gw.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            WindowManager.LayoutParams lp = new WindowManager.LayoutParams();
            lp.copyFrom(gw.getAttributes());
            lp.width = Ui.dpi(activity, landscape ? 392 : 330);
            int screenH = activity.getResources().getDisplayMetrics().heightPixels;
            lp.height = landscape ? Math.round(screenH * 0.86f)
                    : WindowManager.LayoutParams.WRAP_CONTENT;
            gw.setAttributes(lp);
        }
        dialog.show();
    }
}
