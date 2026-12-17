package com.phonekb;

public class ShortcutChecks {
    public static void main(String[] args) {
        int[] usages = {0,0,0,43,41,6,25,82,80,81,79};
        int[] mods = {1,4,2,0,0,1,1,0,0,0,0};
        if (ShortcutKeys.KEYS.length != usages.length) throw new AssertionError();
        for (int i = 0; i < usages.length; i++) {
            ShortcutKeys k = ShortcutKeys.KEYS[i];
            if (k.usage != usages[i] || k.modifier != mods[i]) throw new AssertionError(k);
        }
        System.out.println("11 shortcut mappings passed");
    }
}
