package com.example.uiproject;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.PointF;
import android.graphics.Rect;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;

import java.util.ArrayList;
import java.util.List;

public class CustomCanvasView extends View {

    public interface OnRegionsChangedListener {
        void onRegionsChanged(List<MaskRegion> regions);
    }

    private Bitmap sourceBitmap;
    private final List<MaskRegion> maskRegions = new ArrayList<>();
    private OnRegionsChangedListener listener;
    //수정됨
    private MaskStyle maskStyle = MaskStyle.BLACK;
    private String selectedEmoji = "😊";
    private int emojiBgColor = 0xFFFFE8A1;

    public void setEmojiBgColor(int color){
        emojiBgColor = color | 0xFF000000;
        invalidate();
    }

    public int getEmojiBgColor(){
        return emojiBgColor;
    }

    public void setMaskStyle(MaskStyle style, String emoji){
        maskStyle = style;
        if (emoji != null)
            selectedEmoji = emoji;
        invalidate();
    }

    public MaskStyle getMaskStyle(){
        return maskStyle;
    }

    public String getSelectedEmoji(){
        return selectedEmoji;
    }

    //수정끝
    //삭제됨
    private Paint labelBgPaint;
    private Paint labelTextPaint;
    private Paint releasedStrokePaint;
    private Paint releasedFillPaint;
    private Paint candidateStrokePaint;
    private Paint candidateFillPaint;
    private Paint dragStrokePaint;
    private Paint dragFillPaint;
    private float labelPadH;
    private float labelPadV;
    private float labelRadius;
    private float labelGap;

    private float scale = 1f, offsetX = 0f, offsetY = 0f;

    private final int touchSlop;
    private float downX, downY, curX, curY;
    private boolean dragging = false;
    private int manualCounter = 0;

    public CustomCanvasView(Context context, AttributeSet attrs) {
        super(context, attrs);
        touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
        initPaints();
    }

    private float dp(float v) {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics());
    }

    private float sp(float v) {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, v, getResources().getDisplayMetrics());
    }

    private void initPaints() {
        //삭제됨

        labelBgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        labelBgPaint.setStyle(Paint.Style.FILL);

        labelTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        labelTextPaint.setColor(Color.WHITE);
        labelTextPaint.setFakeBoldText(true);

        releasedStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        releasedStrokePaint.setStyle(Paint.Style.STROKE);
        releasedStrokePaint.setStrokeWidth(dp(1.5f));
        releasedStrokePaint.setPathEffect(new DashPathEffect(new float[]{dp(4), dp(3)}, 0));
        releasedFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        releasedFillPaint.setStyle(Paint.Style.FILL);

        candidateStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        candidateStrokePaint.setStyle(Paint.Style.STROKE);
        candidateStrokePaint.setStrokeWidth(dp(2f));
        candidateStrokePaint.setColor(0xFFFF1493);
        candidateStrokePaint.setPathEffect(new DashPathEffect(new float[]{dp(5), dp(3)}, 0));
        candidateFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        candidateFillPaint.setStyle(Paint.Style.FILL);
        candidateFillPaint.setColor(0x26FF1493);

        dragStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        dragStrokePaint.setStyle(Paint.Style.STROKE);
        dragStrokePaint.setStrokeWidth(dp(2));
        dragStrokePaint.setColor(MaskType.MANUAL.getColor());
        dragStrokePaint.setPathEffect(new DashPathEffect(new float[]{dp(6), dp(4)}, 0));
        dragFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        dragFillPaint.setStyle(Paint.Style.FILL);
        dragFillPaint.setColor(0x66000000);

        labelPadH = dp(5);
        labelPadV = dp(2);
        labelRadius = dp(4);
        labelGap = dp(1);
    }

    public void setData(Bitmap bitmap, List<MaskRegion> regions) {
        this.sourceBitmap = bitmap;
        maskRegions.clear();
        maskRegions.addAll(regions);
        invalidate();
        notifyChanged();
    }

    public List<MaskRegion> getRegions() {
        return maskRegions;
    }

    public void setOnRegionsChangedListener(OnRegionsChangedListener l) {
        this.listener = l;
    }

    public void resetEdits() {
        for (int i = maskRegions.size() - 1; i >= 0; i--) {
            MaskRegion r = maskRegions.get(i);
            if (r.isUserAdded()) maskRegions.remove(i);
            else r.resetToInitial();
        }
        invalidate();
        notifyChanged();
    }

    private void notifyChanged() {
        if (listener != null) listener.onRegionsChanged(maskRegions);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (sourceBitmap == null || getWidth() == 0 || getHeight() == 0) return;

        float viewWidth = getWidth();
        float viewHeight = getHeight();
        float bitmapWidth = sourceBitmap.getWidth();
        float bitmapHeight = sourceBitmap.getHeight();

        scale = Math.min(viewWidth / bitmapWidth, viewHeight / bitmapHeight);
        offsetX = (viewWidth - bitmapWidth * scale) / 2f;
        offsetY = (viewHeight - bitmapHeight * scale) / 2f;

        Rect srcRect = new Rect(0, 0, (int) bitmapWidth, (int) bitmapHeight);
        RectF dstRect = new RectF(offsetX, offsetY, offsetX + bitmapWidth * scale, offsetY + bitmapHeight * scale);
        canvas.drawBitmap(sourceBitmap, srcRect, dstRect, null);

        for (MaskRegion region : maskRegions) {
            if (region.isConfirmed()) continue;
            if (region.getType() == MaskType.OTHER) {
                canvas.drawPath(region.toPath(scale, offsetX, offsetY), candidateFillPaint);
                canvas.drawPath(region.toPath(scale, offsetX, offsetY), candidateStrokePaint);
                continue;
            }
            int color = region.getType().getColor();
            releasedFillPaint.setColor((color & 0x00FFFFFF) | 0x26000000);
            releasedStrokePaint.setColor(color);
            canvas.drawPath(region.toPath(scale, offsetX, offsetY), releasedFillPaint);
            canvas.drawPath(region.toPath(scale, offsetX, offsetY), releasedStrokePaint);
        }

        List<MaskRegion> drawn = new ArrayList<>();
        for (MaskRegion region : maskRegions) {
            if (!region.isConfirmed()) continue;
            //수정됨
            canvas.save();
            canvas.clipRect(dstRect);
            canvas.translate(offsetX, offsetY);
            canvas.scale(scale, scale);
            MaskRenderer.draw(canvas, region, maskStyle, selectedEmoji, emojiBgColor);
            canvas.restore();
            //수정끝
            drawn.add(region);
        }

        for (MaskRegion region : drawn) {
            drawLabel(canvas, region);
        }

        if (dragging) {
            RectF r = new RectF(Math.min(downX, curX), Math.min(downY, curY),
                    Math.max(downX, curX), Math.max(downY, curY));
            canvas.drawRect(r, dragFillPaint);
            canvas.drawRect(r, dragStrokePaint);
        }
    }

    private void drawLabel(Canvas canvas, MaskRegion region) {
        PointF[] q = region.getQuad();
        float cx, cy, w, h, angle;
        if (q != null && q.length == 4) {
            float x0 = offsetX + q[0].x * scale, y0 = offsetY + q[0].y * scale;
            float x1 = offsetX + q[1].x * scale, y1 = offsetY + q[1].y * scale;
            float x3 = offsetX + q[3].x * scale, y3 = offsetY + q[3].y * scale;
            cx = 0;
            cy = 0;
            for (PointF p : q) {
                cx += offsetX + p.x * scale;
                cy += offsetY + p.y * scale;
            }
            cx /= 4f;
            cy /= 4f;
            w = (float) Math.hypot(x1 - x0, y1 - y0);
            h = (float) Math.hypot(x3 - x0, y3 - y0);
            angle = (float) Math.toDegrees(Math.atan2(y1 - y0, x1 - x0));
        } else {
            RectF r = region.getRect();
            cx = offsetX + r.centerX() * scale;
            cy = offsetY + r.centerY() * scale;
            w = r.width() * scale;
            h = r.height() * scale;
            angle = 0;
        }

        canvas.save();
        canvas.rotate(angle, cx, cy);
        drawLabel(canvas, region.getType(), new RectF(cx - w / 2f, cy - h / 2f, cx + w / 2f, cy + h / 2f));
        canvas.restore();
    }

    private void drawLabel(Canvas canvas, MaskType type, RectF box) {
        float innerW = box.width() - labelGap * 2;
        float innerH = box.height() - labelGap * 2;
        if (innerW <= 0 || innerH <= 0) return;

        float maxSize = sp(12);
        float minSize = sp(7);
        float size = Math.max(minSize, Math.min(maxSize, (innerH - labelPadV * 2) * 0.8f));
        labelTextPaint.setTextSize(size);

        String[] candidates = {type.getLabel(), "🔒 " + type.getDisplayName(), type.getDisplayName()};
        String text = candidates[candidates.length - 1];
        for (String c : candidates) {
            if (labelTextPaint.measureText(c) + labelPadH * 2 <= innerW) {
                text = c;
                break;
            }
        }
        float textW = labelTextPaint.measureText(text);
        if (textW + labelPadH * 2 > innerW) {
            size = Math.max(minSize, size * (innerW - labelPadH * 2) / textW);
            labelTextPaint.setTextSize(size);
            textW = labelTextPaint.measureText(text);
        }

        Paint.FontMetrics fm = labelTextPaint.getFontMetrics();
        float textH = fm.descent - fm.ascent;
        float w = textW + labelPadH * 2;
        float h = textH + labelPadV * 2;

        float left = box.centerX() - w / 2f;
        float top = box.centerY() - h / 2f;

        RectF bg = new RectF(left, top, left + w, top + h);
        labelBgPaint.setColor(type.getColor());
        canvas.drawRoundRect(bg, labelRadius, labelRadius, labelBgPaint);
        canvas.drawText(text, left + labelPadH, top + labelPadV - fm.ascent, labelTextPaint);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        //수정됨
        if (sourceBitmap == null || !isEnabled()) return false;
        //수정끝
        float x = event.getX(), y = event.getY();

        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = curX = x;
                downY = curY = y;
                dragging = false;
                return true;

            case MotionEvent.ACTION_MOVE:
                curX = x;
                curY = y;
                if (!dragging && Math.hypot(x - downX, y - downY) > touchSlop) {
                    dragging = true;
                    if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
                }
                if (dragging) invalidate();
                return true;

            case MotionEvent.ACTION_UP:
                curX = x;
                curY = y;
                if (dragging) {
                    dragging = false;
                    addManualRegion();
                } else if (Math.hypot(x - downX, y - downY) <= touchSlop) {
                    performClick();
                    handleTap(x, y);
                }
                invalidate();
                return true;

            case MotionEvent.ACTION_CANCEL:
                dragging = false;
                invalidate();
                return true;
        }
        return super.onTouchEvent(event);
    }

    @Override
    public boolean performClick() {
        return super.performClick();
    }

    private PointF toImage(float x, float y) {
        return new PointF((x - offsetX) / scale, (y - offsetY) / scale);
    }

    private void handleTap(float x, float y) {
        PointF p = toImage(x, y);
        MaskRegion target = findNearest(p, 0);
        if (target == null) target = findNearest(p, dp(8) / scale);
        if (target == null) return;

        if (target.isConfirmed()) {
            if (target.getType() == MaskType.MANUAL && !target.isUserAdded()) target.resetToInitial();
            else target.setConfirmed(false);
        } else if (target.getType() == MaskType.OTHER) {
            target.setType(MaskType.MANUAL);
            target.setConfirmed(true);
        } else {
            target.setConfirmed(true);
        }
        notifyChanged();
    }

    private MaskRegion findNearest(PointF p, float slop) {
        MaskRegion best = null;
        float bestDist = Float.MAX_VALUE;
        for (MaskRegion r : maskRegions) {
            if (!r.contains(p.x, p.y, slop)) continue;
            float d = r.centerlineDistance(p.x, p.y);
            if (r.isConfirmed()) d -= 0.05f;
            if (d < bestDist) {
                bestDist = d;
                best = r;
            }
        }
        return best;
    }

    private void addManualRegion() {
        PointF a = toImage(Math.min(downX, curX), Math.min(downY, curY));
        PointF b = toImage(Math.max(downX, curX), Math.max(downY, curY));
        RectF r = new RectF(
                Math.max(0, a.x), Math.max(0, a.y),
                Math.min(sourceBitmap.getWidth(), b.x), Math.min(sourceBitmap.getHeight(), b.y));
        float minSize = dp(8) / scale;
        if (r.width() < minSize || r.height() < minSize) return;

        maskRegions.add(new MaskRegion("manual_" + (manualCounter++), r, null, MaskType.MANUAL, true, true));
        notifyChanged();
    }
}
