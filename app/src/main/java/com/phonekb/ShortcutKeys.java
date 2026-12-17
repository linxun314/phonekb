package com.phonekb;

import static com.phonekb.HidConstants.*;

/** Zero usage toggles a local modifier until the next shortcut. */
enum ShortcutKeys {
    CTRL("Ctrl", MOD_LEFT_CTRL, 0), ALT("Alt", MOD_LEFT_ALT, 0), SHIFT("Shift", MOD_LEFT_SHIFT, 0),
    TAB("Tab", 0, KEY_TAB), ESC("Esc", 0, KEY_ESC), COPY("复制", MOD_LEFT_CTRL, KEY_C),
    PASTE("粘贴", MOD_LEFT_CTRL, KEY_V), UP("↑", 0, KEY_UP),
    LEFT("←", 0, KEY_LEFT), DOWN("↓", 0, KEY_DOWN), RIGHT("→", 0, KEY_RIGHT);

    static final ShortcutKeys[] KEYS = values();
    final String label;
    final int modifier, usage;

    ShortcutKeys(String label, int modifier, int usage) {
        this.label = label;
        this.modifier = modifier;
        this.usage = usage;
    }
}
