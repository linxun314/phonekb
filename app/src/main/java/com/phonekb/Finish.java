package com.phonekb;

/** Persistent IDs are independent of the order of the cards. */
enum Finish {
    STONE("stone","G · 砼境",0xffe8e5df,0xfffaf9f6,0xffdbd8d1,0xffb52b18,0xff262421,0xff625e58,0xffffd8cd),
    WOOD("walnut","I · 原木",0xffefe4d5,0xfffff8ec,0xffe4d5c1,0xff74442a,0xff35291f,0xff695848,0xffe7c6a5);

    final String id, title;
    final int base, surface, edge, accent, ink, muted, selected;

    Finish(String id, String title, int base, int surface, int edge, int accent,
           int ink, int muted, int selected) {
        this.id=id;
        this.title=title;
        this.base=base;
        this.surface=surface;
        this.edge=edge;
        this.accent=accent;
        this.ink=ink;
        this.muted=muted;
        this.selected=selected;
    }

    static Finish from(String id) {
        return WOOD.id.equals(id) ? WOOD : STONE;
    }
}
