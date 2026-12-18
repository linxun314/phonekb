package com.phonekb;

import android.app.Activity;

final class GestureDialog {
    static void show(Activity activity, boolean pcMode, boolean landscape, Runnable refreshPads) {
        ControlPage page=new ControlPage(activity,"触控板手势");
        page.toggle("启用手势",PadGestures.on(),on->{ PadGestures.setOn(activity,on); refreshPads.run(); });
        page.section("拖动");
        page.gesture(1,"双击按住拖动",PadGestures.tapDrag(),on->{ PadGestures.setTapDrag(activity,on); refreshPads.run(); });
        page.toggle("拖拽锁定 · 再点一次松开",PadGestures.dragLock(),on->{ PadGestures.setDragLock(activity,on); refreshPads.run(); });
        page.section("滚动与防误触");
        page.gesture(2,"惯性滚动",PadGestures.fling(),on->{ PadGestures.setFling(activity,on); refreshPads.run(); });
        page.gesture(2,"自然滚动",PadGestures.natural(),on->{ PadGestures.setNatural(activity,on); refreshPads.run(); });
        page.toggle("边缘续推",PadGestures.edge(),on->{ PadGestures.setEdge(activity,on); refreshPads.run(); });
        page.toggle("手掌误触抑制",PadGestures.palm(),on->{ PadGestures.setPalm(activity,on); refreshPads.run(); });
        page.section("双指");
        page.gesture(2,"捏合缩放 · Ctrl + 滚轮",PadGestures.pinch(),on->{ PadGestures.setPinch(activity,on); refreshPads.run(); });
        page.gesture(2,"电脑横向滚动",PadGestures.pcHScroll(),on->{ PadGestures.setPcHScroll(activity,on); refreshPads.run(); });
        page.gesture(2,"双指横滑导航",PadGestures.pcBack(),on->{ PadGestures.setPcBack(activity,on); refreshPads.run(); });
        page.section("多指");
        page.gesture(3,"三指轻点",PadGestures.threeTap(activity),on->{ PadGestures.setThreeTap(activity,on); refreshPads.run(); });
        page.gesture(3,"三指滑动",PadGestures.three(),on->{ PadGestures.setThree(activity,on); refreshPads.run(); });
        page.gesture(4,"四指左右滑动",PadGestures.four(),on->{ PadGestures.setFour(activity,on); refreshPads.run(); });
        page.choices("四指动作",new String[]{pcMode?"虚拟桌面":"切换应用","切换曲目"},
                PadGestures.fourAction(activity),i->PadGestures.setFourAction(activity,i));
        page.section("还原");
        page.row(Icons.ROTATE,"恢复默认手势",()->{
            PadGestures.resetAll(activity);
            refreshPads.run();
            page.leave(()->show(activity,pcMode,landscape,refreshPads));
        });
        page.show();
    }
}
