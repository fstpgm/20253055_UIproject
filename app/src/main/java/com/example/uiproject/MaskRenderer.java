package com.example.uiproject;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PointF;
import android.graphics.RectF;
import android.graphics.Shader;

import java.util.List;

public final class MaskRenderer {
    private MaskRenderer() {}

    public static Bitmap render(Bitmap original, List<MaskRegion> regions, MaskStyle style, String emoji, int emojiBgColor) {
        Bitmap output = original.copy(Bitmap.Config.ARGB_8888, true);
        Canvas canvas = new Canvas(output);
        for (MaskRegion region : regions) {
            if (region.isConfirmed()) draw(canvas, region, style, emoji, emojiBgColor);
        }
        return output;
    }

    public static void draw(Canvas canvas, MaskRegion region, MaskStyle style, String emoji, int emojiBgColor){
        PointF[] q = region.getQuad();
        float cx, cy, w, h, angle;
        if (q != null && q.length == 4) {
            cx = (q[0].x + q[1].x + q[2].x + q[3].x) / 4f;
            cy = (q[0].y + q[1].y + q[2].y + q[3].y) / 4f;
            w = Math.max(dist(q[0], q[1]), dist(q[3], q[2]));
            h = Math.max(dist(q[0], q[3]), dist(q[1], q[2]));
            angle = (float) Math.toDegrees(Math.atan2(q[1].y - q[0].y, q[1].x - q[0].x));
        } else {
            RectF r = region.getRect();
            cx = r.centerX();
            cy = r.centerY();
            w = r.width();
            h = r.height();
            angle = 0f;
        }
        if (w <= 0 || h <= 0) return;

        float margin = 2f;
        RectF box = new RectF(cx - w / 2f - margin, cy - h / 2f - margin, cx + w / 2f + margin, cy + h / 2f + margin);

        canvas.save();
        canvas.rotate(angle, cx, cy);
        fill(canvas, box, style, emoji, emojiBgColor);
        canvas.restore();
    }

    private static float dist(PointF a, PointF b) {
        return (float) Math.hypot(b.x - a.x, b.y - a.y);
    }

    private static void fill(Canvas canvas, RectF box, MaskStyle style, String emoji, int emojiBgColor){
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

        paint.setColor(
                style == MaskStyle.BLACK ? Color.BLACK:
                        style == MaskStyle.EMOJI ? (emojiBgColor | 0xFF000000):
                                0xFF999999
        );

        canvas.save();
        canvas.clipRect(box);
        canvas.drawRect(box, paint);

        switch (style){
            case SAFE_BLUR:
                paint.setShader(new LinearGradient(
                        box.left, box.top, box.right, box.bottom,
                        new int[]{
                                0xFFD6D6D6,
                                0xFF8C8C8C,
                                0xFFBDBDBD,
                                0xFF969696,
                                0xFFD1D1D1
                        }, null, Shader.TileMode.CLAMP
                ));
                canvas.drawRect(box, paint);
                break;

            case SAFE_MOSAIC:
                int[] colors = {
                        0xFF777777,
                        0xFFAAAAAA,
                        0xFFCCCCCC,
                        0xFF999999,
                        0xFFE0E0E0
                };
                float tile = Math.max(1f, box.height() / 3f);

                int colums = Math.min(128, Math.max(1, (int)Math.ceil(box.width()/ tile)));

                float w = box.width() / colums;
                float h = box.height() / 3f;

                for (int row = 0; row < 3; row++){
                    for (int col = 0; col<colums; col++){
                        paint.setColor(colors[(row*3+col*7 + col / 3) % colors.length]);
                        canvas.drawRect(box.left + col*w, box.top + row*h, box.left + (col+1)* w, box.top + (row+1)* h, paint);
                    }
                }
                break;

            case EMOJI:
                if (emoji == null || emoji.isEmpty())
                    break;

                paint.setAntiAlias(true);
                paint.setColor(Color.BLACK);
                paint.setTextAlign(Paint.Align.CENTER);
                paint.setTextSize(box.height() * 0.75f);

                float width = paint.measureText(emoji);

                if (width > box.width()){
                    paint.setTextSize(
                            paint.getTextSize()* box.width()/width
                    );
                    width = paint.measureText(emoji);
                }
                if (width<=0 || !Float.isFinite(width))
                    break;
                int count = Math.min(128, Math.max(1, (int)(box.width() / width)));

                float step = box.width() / count;

                float y = box.centerY() - ( paint.ascent() + paint.descent())/ 2f;

                for (int i = 0; i < count; i++){
                    canvas.drawText(emoji, box.left + (i+0.5f)*step, y, paint);
                }
                break;

            default:
                break;
        }

        canvas.restore();
    }
}
