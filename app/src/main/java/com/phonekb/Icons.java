package com.phonekb;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;

/** Small vector icon set drawn with Canvas for the remote-style control pages. */
public final class Icons {
    private Icons() {}

    public static final int PREV = 1;
    public static final int NEXT = 2;
    public static final int PLAY_PAUSE = 3;
    public static final int STOP = 4;
    public static final int REWIND = 5;
    public static final int FORWARD = 6;
    public static final int VOL_UP = 7;
    public static final int VOL_DOWN = 8;
    public static final int MUTE = 9;
    public static final int BACK = 10;
    public static final int HOME = 11;
    public static final int MENU = 12;
    public static final int POWER = 13;
    public static final int UP_ARROW = 14;
    public static final int DOWN_ARROW = 15;
    public static final int RECENTS = 16;
    public static final int SCREENSHOT = 17;
    public static final int SUN_UP = 18;
    public static final int SUN_DOWN = 19;
    public static final int DEV_PHONE = 20;
    public static final int DEV_PC = 21;
    public static final int DEV_TV = 22;
    public static final int CHEVRON_DOWN = 23;

    public static final int KEYS = 24, PAD = 25, PLAY = 26, GAME = 27, HANDS = 28;
    public static final int ROTATE = 29, SETTINGS = 30, SPEAKER = 31, SUN = 32;

    /** Draws one icon centered inside the given box, using the paint's color. */
    public static void draw(Canvas canvas, int icon, RectF box, Paint fillPaint) {
        float s = Math.min(box.width(), box.height()) * 0.66f;
        float cx = box.centerX();
        float cy = box.centerY();
        Path path = new Path();
        Paint stroke = new Paint(fillPaint);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(s * 0.11f);
        stroke.setStrokeCap(Paint.Cap.ROUND);
        stroke.setStrokeJoin(Paint.Join.ROUND);

        switch (icon) {
            case KEYS: case PAD: case PLAY: case GAME: case HANDS:
            case ROTATE: case SETTINGS: case SPEAKER: case SUN:
                drawSymbol(canvas, icon, cx, cy, s, fillPaint, stroke, path);
                break;
            case PREV: {
                path.moveTo(cx + 0.40f * s, cy - 0.38f * s);
                path.lineTo(cx + 0.40f * s, cy + 0.38f * s);
                path.lineTo(cx - 0.10f * s, cy);
                path.close();
                canvas.drawPath(path, fillPaint);
                canvas.drawRoundRect(new RectF(cx - 0.46f * s, cy - 0.38f * s,
                        cx - 0.30f * s, cy + 0.38f * s), 0.05f * s, 0.05f * s, fillPaint);
                break;
            }
            case NEXT: {
                path.moveTo(cx - 0.40f * s, cy - 0.38f * s);
                path.lineTo(cx - 0.40f * s, cy + 0.38f * s);
                path.lineTo(cx + 0.10f * s, cy);
                path.close();
                canvas.drawPath(path, fillPaint);
                canvas.drawRoundRect(new RectF(cx + 0.30f * s, cy - 0.38f * s,
                        cx + 0.46f * s, cy + 0.38f * s), 0.05f * s, 0.05f * s, fillPaint);
                break;
            }
            case PLAY_PAUSE: {
                path.moveTo(cx - 0.46f * s, cy - 0.40f * s);
                path.lineTo(cx - 0.46f * s, cy + 0.40f * s);
                path.lineTo(cx - 0.02f * s, cy);
                path.close();
                canvas.drawPath(path, fillPaint);
                canvas.drawRoundRect(new RectF(cx + 0.14f * s, cy - 0.40f * s,
                        cx + 0.26f * s, cy + 0.40f * s), 0.05f * s, 0.05f * s, fillPaint);
                canvas.drawRoundRect(new RectF(cx + 0.32f * s, cy - 0.40f * s,
                        cx + 0.44f * s, cy + 0.40f * s), 0.05f * s, 0.05f * s, fillPaint);
                break;
            }
            case STOP: {
                canvas.drawRoundRect(new RectF(cx - 0.30f * s, cy - 0.30f * s,
                        cx + 0.30f * s, cy + 0.30f * s), 0.08f * s, 0.08f * s, fillPaint);
                break;
            }
            case REWIND: {
                path.moveTo(cx + 0.18f * s, cy - 0.34f * s);
                path.lineTo(cx - 0.30f * s, cy);
                path.lineTo(cx + 0.18f * s, cy + 0.34f * s);
                path.close();
                canvas.drawPath(path, fillPaint);
                path.reset();
                path.moveTo(cx + 0.48f * s, cy - 0.34f * s);
                path.lineTo(cx, cy);
                path.lineTo(cx + 0.48f * s, cy + 0.34f * s);
                path.close();
                canvas.drawPath(path, fillPaint);
                break;
            }
            case FORWARD: {
                path.moveTo(cx - 0.18f * s, cy - 0.34f * s);
                path.lineTo(cx + 0.30f * s, cy);
                path.lineTo(cx - 0.18f * s, cy + 0.34f * s);
                path.close();
                canvas.drawPath(path, fillPaint);
                path.reset();
                path.moveTo(cx - 0.48f * s, cy - 0.34f * s);
                path.lineTo(cx, cy);
                path.lineTo(cx - 0.48f * s, cy + 0.34f * s);
                path.close();
                canvas.drawPath(path, fillPaint);
                break;
            }
            case VOL_UP: {
                speaker(path, cx, cy, s);
                canvas.drawPath(path, fillPaint);
                canvas.drawArc(new RectF(cx - 0.30f * s, cy - 0.26f * s,
                        cx + 0.22f * s, cy + 0.26f * s), -52f, 104f, false, stroke);
                canvas.drawArc(new RectF(cx - 0.46f * s, cy - 0.42f * s,
                        cx + 0.38f * s, cy + 0.42f * s), -52f, 104f, false, stroke);
                break;
            }
            case VOL_DOWN: {
                speaker(path, cx, cy, s);
                canvas.drawPath(path, fillPaint);
                canvas.drawArc(new RectF(cx - 0.30f * s, cy - 0.26f * s,
                        cx + 0.22f * s, cy + 0.26f * s), -52f, 104f, false, stroke);
                break;
            }
            case MUTE: {
                speaker(path, cx, cy, s);
                canvas.drawPath(path, fillPaint);
                canvas.drawLine(cx + 0.08f * s, cy - 0.24f * s, cx + 0.42f * s, cy + 0.22f * s, stroke);
                canvas.drawLine(cx + 0.42f * s, cy - 0.24f * s, cx + 0.08f * s, cy + 0.22f * s, stroke);
                break;
            }
            case BACK: {
                canvas.drawLine(cx + 0.38f * s, cy, cx - 0.34f * s, cy, stroke);
                path.moveTo(cx - 0.04f * s, cy - 0.30f * s);
                path.lineTo(cx - 0.36f * s, cy);
                path.lineTo(cx - 0.04f * s, cy + 0.30f * s);
                canvas.drawPath(path, stroke);
                break;
            }
            case HOME: {
                path.moveTo(cx - 0.42f * s, cy + 0.04f * s);
                path.lineTo(cx, cy - 0.40f * s);
                path.lineTo(cx + 0.42f * s, cy + 0.04f * s);
                canvas.drawPath(path, stroke);
                path.reset();
                path.moveTo(cx - 0.30f * s, cy - 0.02f * s);
                path.lineTo(cx - 0.30f * s, cy + 0.40f * s);
                path.lineTo(cx + 0.30f * s, cy + 0.40f * s);
                path.lineTo(cx + 0.30f * s, cy - 0.02f * s);
                canvas.drawPath(path, stroke);
                break;
            }
            case RECENTS: {
                RectF backCard = new RectF(cx - 0.38f * s, cy - 0.38f * s, cx + 0.20f * s, cy + 0.20f * s);
                canvas.drawRoundRect(backCard, 0.08f * s, 0.08f * s, stroke);
                RectF frontCard = new RectF(cx - 0.14f * s, cy - 0.14f * s, cx + 0.42f * s, cy + 0.42f * s);
                canvas.drawRoundRect(frontCard, 0.08f * s, 0.08f * s, stroke);
                break;
            }
            case SCREENSHOT: {
                canvas.drawRoundRect(new RectF(cx - 0.46f * s, cy - 0.30f * s,
                        cx + 0.46f * s, cy + 0.34f * s), 0.10f * s, 0.10f * s, stroke);
                canvas.drawCircle(cx - 0.02f * s, cy + 0.02f * s, 0.16f * s, stroke);
                canvas.drawRoundRect(new RectF(cx + 0.12f * s, cy - 0.38f * s,
                        cx + 0.32f * s, cy - 0.24f * s), 0.04f * s, 0.04f * s, fillPaint);
                break;
            }
            case SUN_UP:
            case SUN_DOWN: {
                float sc = cx - 0.12f * s;
                canvas.drawCircle(sc, cy, 0.19f * s, stroke);
                for (int i = 0; i < 8; i++) {
                    double a = Math.PI * i / 4.0;
                    float dx = (float) Math.cos(a);
                    float dy = (float) Math.sin(a);
                    canvas.drawLine(sc + dx * 0.28f * s, cy + dy * 0.28f * s,
                            sc + dx * 0.42f * s, cy + dy * 0.42f * s, stroke);
                }
                canvas.drawLine(cx + 0.24f * s, cy, cx + 0.46f * s, cy, stroke);
                if (icon == SUN_UP) {
                    canvas.drawLine(cx + 0.35f * s, cy - 0.11f * s, cx + 0.35f * s, cy + 0.11f * s, stroke);
                }
                break;
            }
            case MENU: {
                for (int i = -1; i <= 1; i++) {
                    float y = cy + i * 0.28f * s;
                    canvas.drawLine(cx - 0.32f * s, y, cx + 0.32f * s, y, stroke);
                }
                break;
            }
            case POWER: {
                canvas.drawArc(new RectF(cx - 0.34f * s, cy - 0.30f * s,
                        cx + 0.34f * s, cy + 0.38f * s), -60f, 300f, false, stroke);
                canvas.drawLine(cx, cy - 0.44f * s, cx, cy - 0.02f * s, stroke);
                break;
            }
            case UP_ARROW: {
                canvas.drawLine(cx, cy + 0.36f * s, cx, cy - 0.34f * s, stroke);
                canvas.drawLine(cx - 0.26f * s, cy - 0.08f * s, cx, cy - 0.34f * s, stroke);
                canvas.drawLine(cx + 0.26f * s, cy - 0.08f * s, cx, cy - 0.34f * s, stroke);
                break;
            }
            case DOWN_ARROW: {
                canvas.drawLine(cx, cy - 0.36f * s, cx, cy + 0.34f * s, stroke);
                canvas.drawLine(cx - 0.26f * s, cy + 0.08f * s, cx, cy + 0.34f * s, stroke);
                canvas.drawLine(cx + 0.26f * s, cy + 0.08f * s, cx, cy + 0.34f * s, stroke);
                break;
            }
            case DEV_PHONE: {
                canvas.drawRoundRect(new RectF(cx - 0.30f * s, cy - 0.46f * s,
                        cx + 0.30f * s, cy + 0.46f * s), 0.10f * s, 0.10f * s, stroke);
                canvas.drawLine(cx - 0.10f * s, cy + 0.33f * s, cx + 0.10f * s, cy + 0.33f * s, stroke);
                break;
            }
            case DEV_PC: {
                canvas.drawRoundRect(new RectF(cx - 0.46f * s, cy - 0.44f * s,
                        cx + 0.46f * s, cy + 0.16f * s), 0.09f * s, 0.09f * s, stroke);
                canvas.drawLine(cx, cy + 0.16f * s, cx, cy + 0.42f * s, stroke);
                canvas.drawLine(cx - 0.22f * s, cy + 0.42f * s, cx + 0.22f * s, cy + 0.42f * s, stroke);
                break;
            }
            case DEV_TV: {
                canvas.drawRoundRect(new RectF(cx - 0.46f * s, cy - 0.42f * s,
                        cx + 0.46f * s, cy + 0.26f * s), 0.11f * s, 0.11f * s, stroke);
                canvas.drawLine(cx - 0.40f * s, cy + 0.44f * s, cx + 0.40f * s, cy + 0.44f * s, stroke);
                break;
            }
            case CHEVRON_DOWN: {
                path.moveTo(cx - 0.32f * s, cy - 0.15f * s);
                path.lineTo(cx, cy + 0.17f * s);
                path.lineTo(cx + 0.32f * s, cy - 0.15f * s);
                canvas.drawPath(path, stroke);
                break;
            }
            default:
                break;
        }
    }

    private static void speaker(Path p, float cx, float cy, float s) {
        p.reset();
        p.moveTo(cx - 0.46f * s, cy - 0.17f * s);
        p.lineTo(cx - 0.28f * s, cy - 0.17f * s);
        p.lineTo(cx - 0.06f * s, cy - 0.40f * s);
        p.lineTo(cx - 0.06f * s, cy + 0.40f * s);
        p.lineTo(cx - 0.28f * s, cy + 0.17f * s);
        p.lineTo(cx - 0.46f * s, cy + 0.17f * s);
        p.close();
    }

    private static void drawSymbol(Canvas c, int icon, float x, float y, float size,
            Paint ink, Paint line, Path p) {
        c.save();
        c.translate(x, y);
        c.scale(size / 24, size / 24);
        line.setStrokeWidth(2);
        switch (icon) {
            case KEYS:
                c.drawRoundRect(-12,-8,12,8,3,3,line);
                for (int i=-8;i<=8;i+=4) for (int k=-4;k<=0;k+=4) c.drawCircle(i,k,1,ink);
                c.drawLine(-5,4,5,4,line);
                break;
            case PAD:
                c.drawRoundRect(-12,-9,12,9,3,3,line);
                p.moveTo(-4,-5); p.lineTo(6,0); p.lineTo(1,1); p.lineTo(0,6);
                p.close(); c.drawPath(p,ink);
                break;
            case PLAY:
                p.moveTo(-7,-10); p.lineTo(10,0); p.lineTo(-7,10); p.close();
                c.drawPath(p,ink); c.drawPath(p,line);
                break;
            case GAME:
                p.moveTo(-6,-8); p.lineTo(6,-8);
                p.cubicTo(12,-8,16,13,8,9); p.lineTo(4,5); p.lineTo(-4,5);
                p.lineTo(-8,9); p.cubicTo(-16,13,-12,-8,-6,-8);
                c.drawPath(p,ink);
                line.setColor(Ui.BG);
                c.drawLine(-8,-1,-3,-1,line); c.drawLine(-5.5f,-3.5f,-5.5f,1.5f,line);
                c.drawPoint(4,0,line); c.drawPoint(8,-3,line);
                break;
            case HANDS:
                for (int side=0;side<2;side++) {
                    c.save(); c.translate(-7,0); c.rotate(15);
                    c.drawRoundRect(-5,0,5,11,5,5,ink);
                    for (int i=0;i<4;i++) c.drawLine(-4+i*2.7f,4,-4+i*2.7f,-10+Math.abs(i-1)*2,line);
                    c.drawLine(3,5,6,-1,line);
                    c.restore(); c.scale(-1,1);
                }
                break;
            case ROTATE:
                c.drawRoundRect(-10,-6,10,6,2,2,line);
                c.drawArc(-9,-11,9,11,212,75,false,line);
                c.drawArc(-9,-11,9,11,32,75,false,line);
                for (int i=0;i<2;i++) {
                    c.drawLine(3,-10,0,-13,line); c.drawLine(3,-10,-1,-8,line); c.rotate(180);
                }
                break;
            case SETTINGS:
            case SUN:
                c.drawCircle(0,0,icon == SUN ? 5 : 7,line);
                if (icon == SETTINGS) c.drawCircle(0,0,2.5f,line);
                for (int i=0;i<8;i++) {
                    c.drawLine(0,icon == SUN ? 8 : 7,0,10,line); c.rotate(45);
                }
                break;
            case SPEAKER:
                p.moveTo(-10,-4); p.lineTo(-6,-4); p.lineTo(0,-9); p.lineTo(0,9);
                p.lineTo(-6,4); p.lineTo(-10,4); p.close(); c.drawPath(p,ink);
                c.drawArc(0,-5,10,5,-50,100,false,line);
                c.drawArc(-5,-10,15,10,-48,96,false,line);
                break;
        }
        c.restore();
    }
}
