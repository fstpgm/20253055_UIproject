package com.example.uiproject;

import android.graphics.Path;
import android.graphics.PointF;
import android.graphics.RectF;

public class MaskRegion {
    private final String id;
    private final RectF rect;
    private final PointF[] quad;
    private MaskType type;
    private boolean isConfirmed;

    private final MaskType initialType;
    private final boolean initialConfirmed;
    private final boolean userAdded;

    public MaskRegion(String id, RectF rect, MaskType type, boolean isConfirmed) {
        this(id, rect, null, type, isConfirmed, false);
    }

    public MaskRegion(String id, RectF rect, PointF[] quad, MaskType type, boolean isConfirmed) {
        this(id, rect, quad, type, isConfirmed, false);
    }

    public MaskRegion(String id, RectF rect, PointF[] quad, MaskType type, boolean isConfirmed, boolean userAdded) {
        this(id, rect, quad, type, isConfirmed, type, isConfirmed, userAdded);
    }

    public MaskRegion(String id, RectF rect, PointF[] quad, MaskType type, boolean isConfirmed,
                      MaskType initialType, boolean initialConfirmed, boolean userAdded) {
        this.id = id;
        this.rect = rect;
        this.quad = quad;
        this.type = type;
        this.isConfirmed = isConfirmed;
        this.initialType = initialType;
        this.initialConfirmed = initialConfirmed;
        this.userAdded = userAdded;
    }

    public String getId() { return id; }
    public RectF getRect() { return rect; }
    public PointF[] getQuad() { return quad; }
    public MaskType getType() { return type; }
    public void setType(MaskType type) { this.type = type; }
    public boolean isConfirmed() { return isConfirmed; }
    public void setConfirmed(boolean confirmed) { isConfirmed = confirmed; }
    public boolean isUserAdded() { return userAdded; }
    public MaskType getInitialType() { return initialType; }
    public boolean isInitialConfirmed() { return initialConfirmed; }

    public void resetToInitial() {
        type = initialType;
        isConfirmed = initialConfirmed;
    }

    public Path toPath(float scale, float dx, float dy) {
        Path path = new Path();
        if (quad != null && quad.length == 4) {
            path.moveTo(dx + quad[0].x * scale, dy + quad[0].y * scale);
            for (int i = 1; i < 4; i++) path.lineTo(dx + quad[i].x * scale, dy + quad[i].y * scale);
            path.close();
        } else {
            path.addRect(dx + rect.left * scale, dy + rect.top * scale,
                    dx + rect.right * scale, dy + rect.bottom * scale, Path.Direction.CW);
        }
        return path;
    }

    public boolean contains(float x, float y, float slop) {
        if (quad != null && quad.length == 4 && insideQuad(x, y)) return true;
        if (quad == null && rect.contains(x, y)) return true;
        if (slop > 0) {
            PointF[] q = quad != null ? quad : new PointF[]{
                    new PointF(rect.left, rect.top), new PointF(rect.right, rect.top),
                    new PointF(rect.right, rect.bottom), new PointF(rect.left, rect.bottom)};
            for (int i = 0; i < 4; i++) {
                if (distToSegment(x, y, q[i], q[(i + 1) % 4]) <= slop) return true;
            }
        }
        return false;
    }

    private boolean insideQuad(float x, float y) {
        boolean pos = false, neg = false;
        for (int i = 0; i < 4; i++) {
            PointF a = quad[i], b = quad[(i + 1) % 4];
            float cross = (b.x - a.x) * (y - a.y) - (b.y - a.y) * (x - a.x);
            if (cross > 0) pos = true;
            if (cross < 0) neg = true;
        }
        return !(pos && neg);
    }

    private static float distToSegment(float px, float py, PointF a, PointF b) {
        float vx = b.x - a.x, vy = b.y - a.y;
        float len2 = vx * vx + vy * vy;
        float t = len2 == 0 ? 0 : Math.max(0, Math.min(1, ((px - a.x) * vx + (py - a.y) * vy) / len2));
        return (float) Math.hypot(px - (a.x + t * vx), py - (a.y + t * vy));
    }

    public float centerlineDistance(float x, float y) {
        PointF[] q = quad != null ? quad : new PointF[]{
                new PointF(rect.left, rect.top), new PointF(rect.right, rect.top),
                new PointF(rect.right, rect.bottom), new PointF(rect.left, rect.bottom)};
        PointF midLeft = new PointF((q[0].x + q[3].x) / 2f, (q[0].y + q[3].y) / 2f);
        PointF midRight = new PointF((q[1].x + q[2].x) / 2f, (q[1].y + q[2].y) / 2f);
        float halfH = (float) Math.hypot(q[3].x - q[0].x, q[3].y - q[0].y) / 2f;
        if (halfH <= 0) return Float.MAX_VALUE;
        return distToSegment(x, y, midLeft, midRight) / halfH;
    }
}
