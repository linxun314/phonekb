package com.phonekb;

/** Landscape geometry, in physical dp. The two inner controls sit below the menu row. */
final class XboxLayout {
    float stick, lx, ly, rx, ry, dx, dy, cell, fx, fy, face, reach;
    float top, row, shoulder, menu;

    void arrange(float w, float h, float padScale, float btnScale) {
        top = Math.min(10, h * .022f);
        row = Math.min(h * .20f, Math.max(48, Math.min(58, h * .135f)));
        shoulder = Math.min(.117f*w, 105*btnScale);
        menu = Math.min(.113f*w, 94*btnScale);
        float floor = h - top;
        float midTop = top + 2*row + 12;
        float space = Math.max(1, floor - midTop);
        float outside = Math.max(1, floor - top - row - 8);
        // Reserve independent lanes. Opposite corners of adjacent face buttons never share a hit.
        float cellLimit = Math.min(.085f*w, Math.max(48, .065f*w));
        cell = Math.min(space/3, Math.min(cellLimit, Math.max(48, .118f*h*padScale)));
        stick = Math.min(space / 2, Math.min(.098f*w, Math.max(36, .213f*h*padScale)));
        lx = .123f*w;
        dx = .345f*w;
        stick = Math.min(stick, dx - lx - 1.5f * cell - .005f*w);
        rx = .605f*w;
        fx = .854f*w;
        face = Math.min(Math.min(w*.136f, outside/2) / 2.54f, Math.max(24, .092f*h*btnScale));
        reach = 1.54f * face;
        ly = Math.max(top+row+8+stick,h*.51f);
        fy = Math.max(top+row+8+reach+face,h*.51f);
        float inner = Math.max(stick,1.5f*cell);
        ry = dy = Math.min(floor-inner,Math.max(midTop+inner,h*.704f));
    }
}
