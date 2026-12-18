package com.phonekb;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.*;
import android.view.*;
import android.widget.*;
import java.util.function.Consumer;

final class AppearanceDialog {
    private AppearanceDialog() {}

    static void show(Activity a, Consumer<Finish> choose) {
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad=Ui.dpi(a,14);
        box.setPadding(pad,0,pad,pad);
        SettingsRows.addSettingsLabel(box,"外观主题");
        LinearLayout cards = new LinearLayout(a);
        box.addView(cards);
        ScrollView scroll=new ScrollView(a);
        scroll.addView(box);
        AlertDialog dialog = new AlertDialog.Builder(a).setTitle("外观与反馈")
                .setView(scroll).setPositiveButton("完成",null).create();
        for (Finish f: Finish.values()) {
            LinearLayout card=new LinearLayout(a);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setSelected(f==Ui.finish);
            card.setContentDescription(f.title);
            card.setFocusable(true);
            card.setBackground(Ui.roundedStroke(a,f.surface,f==Ui.finish?f.accent:f.edge,
                    f==Ui.finish?2:1,12));
            int inset=Ui.dpi(a,6);
            card.setPadding(inset,inset,inset,0);
            card.addView(new PairingArt(a,f),new LinearLayout.LayoutParams(-1,Ui.dpi(a,100)));
            TextView name=new TextView(a);
            name.setText((f==Ui.finish?"✓  ":"")+f.title);
            name.setTextColor(f.accent);
            name.setTextSize(15);
            name.setGravity(Gravity.CENTER);
            card.addView(name,new LinearLayout.LayoutParams(-1,Ui.dpi(a,48)));
            card.setOnClickListener(v -> {
                if (Ui.finish==f) return;
                dialog.dismiss();
                choose.accept(f);
                show(a,choose);
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,-2,1f);
            if(f==Finish.WOOD) lp.leftMargin=Ui.dpi(a,10);
            cards.addView(card,lp);
        }
        SettingsRows.addSettingsLabel(box,"触控板滚轮震动");
        SettingsRows.addSettingsChoice(box,new String[]{"关闭","开启"},
                PointerSettings.stripHaptic()?1:0,i->PointerSettings.setStripHaptic(a,i==1));
        dialog.show();
    }
}
