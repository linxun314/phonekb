package com.phonekb;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.*;
import android.view.*;
import android.widget.*;
import java.util.function.Consumer;

final class AppearanceDialog {
    private AppearanceDialog() {}

    static void addCards(Activity a,LinearLayout box, Consumer<Finish> choose) {
        LinearLayout cards=new LinearLayout(a);
        box.addView(cards);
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
                choose.accept(f);
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,-2,1f);
            if(f==Finish.WOOD) lp.leftMargin=Ui.dpi(a,10);
            cards.addView(card,lp);
        }
    }
}
