package com.example.uiproject;

import android.graphics.Bitmap;
import android.graphics.Point;
import android.graphics.PointF;
import android.graphics.Rect;
import android.graphics.RectF;

import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.Text;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.korean.KoreanTextRecognizerOptions;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

public class PersonalDataDetector {

    public interface Callback {
        void onSuccess(List<MaskRegion> regions);
        void onFailure(Exception e);
    }

    private static final float PADDING_RATIO = 0.15f;
    private static final float END_PADDING_RATIO = 0.3f;
    private static final float CANDIDATE_PADDING_RATIO = 0.1f;

    public static void detect(Bitmap bitmap, Callback callback) {
        InputImage image = InputImage.fromBitmap(bitmap, 0);
        TextRecognizer recognizer = TextRecognition.getClient(new KoreanTextRecognizerOptions.Builder().build());
        int imgW = bitmap.getWidth();
        int imgH = bitmap.getHeight();

        recognizer.process(image)
                .addOnSuccessListener(visionText -> {
                    List<MaskRegion> regions = new ArrayList<>();
                    List<Text.Line> nameCandidates = new ArrayList<>();
                    int[] idCounter = {0};
                    boolean foundPii = false;

                    for (Text.TextBlock block : visionText.getTextBlocks()) {
                        for (Text.Line line : block.getLines()) {
                            if (PiiTextMatcher.isStandaloneName(line.getText())) {
                                nameCandidates.add(line);
                                continue;
                            }
                            foundPii |= processLine(line, imgW, imgH, regions, idCounter);
                        }
                    }

                    for (Text.Line line : nameCandidates) {
                        if (foundPii) {
                            List<Text.Element> els = line.getElements();
                            int[][] off = offsets(els);
                            int len = off[1][els.size() - 1];
                            addMask(els, off[0], off[1], 0, len, MaskType.NAME, imgW, imgH, regions, idCounter);
                        } else {
                            processLine(line, imgW, imgH, regions, idCounter);
                        }
                    }
                    callback.onSuccess(regions);
                })
                .addOnFailureListener(callback::onFailure)
                .addOnCompleteListener(task -> recognizer.close());
    }

    private static boolean processLine(Text.Line line, int imgW, int imgH,
                                       List<MaskRegion> out, int[] idCounter) {
        List<Text.Element> elements = line.getElements();
        if (elements.isEmpty()) return false;

        int[][] off = offsets(elements);
        int[] starts = off[0], ends = off[1];
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < elements.size(); i++) {
            if (i > 0) sb.append(' ');
            sb.append(elements.get(i).getText());
        }
        String text = sb.toString();
        boolean[] taken = new boolean[text.length()];
        boolean found = false;

        for (PiiTextMatcher.Match m : PiiTextMatcher.find(text)) {
            if (addMask(elements, starts, ends, m.start, m.end, m.type, imgW, imgH, out, idCounter)) {
                for (int k = m.start; k < m.end; k++) taken[k] = true;
                found = true;
            }
        }

        for (int i = 0; i < elements.size(); i++) {
            if (overlaps(taken, starts[i], ends[i])) continue;
            Rect box = elements.get(i).getBoundingBox();
            if (box == null) continue;
            PointF[] quad = elementQuad(elements.get(i));
            if (quad == null) continue;
            padQuad(quad, imgW, imgH, CANDIDATE_PADDING_RATIO, CANDIDATE_PADDING_RATIO);
            out.add(new MaskRegion("region_" + (idCounter[0]++), boundsOf(quad), quad, MaskType.OTHER, false));
        }
        return found;
    }

    private static int[][] offsets(List<Text.Element> elements) {
        int[] starts = new int[elements.size()];
        int[] ends = new int[elements.size()];
        int pos = 0;
        for (int i = 0; i < elements.size(); i++) {
            if (i > 0) pos++;
            starts[i] = pos;
            pos += elements.get(i).getText().length();
            ends[i] = pos;
        }
        return new int[][]{starts, ends};
    }

    private static boolean addMask(List<Text.Element> elements, int[] starts, int[] ends, int s, int e,
                                   MaskType type, int imgW, int imgH, List<MaskRegion> out, int[] idCounter) {
        PointF[] quad = spanToQuad(elements, starts, ends, s, e);
        if (quad == null) return false;
        padQuad(quad, imgW, imgH);
        out.add(new MaskRegion("region_" + (idCounter[0]++), boundsOf(quad), quad, type, true));
        return true;
    }

    private static PointF[] spanToQuad(List<Text.Element> elements, int[] starts, int[] ends, int s, int e) {
        int first = -1, last = -1;
        for (int i = 0; i < elements.size(); i++) {
            if (ends[i] <= s || starts[i] >= e) continue;
            if (first < 0) first = i;
            last = i;
        }
        if (first < 0) return null;

        PointF[] a = elementQuad(elements.get(first));
        PointF[] b = elementQuad(elements.get(last));
        if (a == null || b == null) return null;

        float fs = (Math.max(s, starts[first]) - starts[first]) / (float) (ends[first] - starts[first]);
        float fe = (Math.min(e, ends[last]) - starts[last]) / (float) (ends[last] - starts[last]);

        return new PointF[]{
                lerp(a[0], a[1], fs),
                lerp(b[0], b[1], fe),
                lerp(b[3], b[2], fe),
                lerp(a[3], a[2], fs),
        };
    }

    private static PointF[] elementQuad(Text.Element el) {
        Point[] cp = el.getCornerPoints();
        if (cp != null && cp.length == 4) {
            return new PointF[]{new PointF(cp[0]), new PointF(cp[1]), new PointF(cp[2]), new PointF(cp[3])};
        }
        Rect r = el.getBoundingBox();
        if (r == null) return null;
        return new PointF[]{new PointF(r.left, r.top), new PointF(r.right, r.top),
                new PointF(r.right, r.bottom), new PointF(r.left, r.bottom)};
    }

    private static PointF lerp(PointF p, PointF q, float t) {
        return new PointF(p.x + (q.x - p.x) * t, p.y + (q.y - p.y) * t);
    }

    private static void padQuad(PointF[] q, int imgW, int imgH) {
        padQuad(q, imgW, imgH, END_PADDING_RATIO, PADDING_RATIO);
    }

    private static void padQuad(PointF[] q, int imgW, int imgH, float endRatio, float sideRatio) {
        float ux = q[1].x - q[0].x, uy = q[1].y - q[0].y;
        float vx = q[3].x - q[0].x, vy = q[3].y - q[0].y;
        float ul = (float) Math.hypot(ux, uy), vl = (float) Math.hypot(vx, vy);
        if (ul == 0 || vl == 0) return;
        ux /= ul; uy /= ul; vx /= vl; vy /= vl;
        float pu = vl * endRatio;
        float pv = vl * sideRatio;

        float[][] sign = {{-1, -1}, {1, -1}, {1, 1}, {-1, 1}};
        for (int i = 0; i < 4; i++) {
            q[i].x = clamp(q[i].x + sign[i][0] * ux * pu + sign[i][1] * vx * pv, 0, imgW);
            q[i].y = clamp(q[i].y + sign[i][0] * uy * pu + sign[i][1] * vy * pv, 0, imgH);
        }
    }

    private static float clamp(float v, float lo, float hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    private static RectF boundsOf(PointF[] q) {
        RectF r = new RectF(q[0].x, q[0].y, q[0].x, q[0].y);
        for (PointF p : q) r.union(p.x, p.y);
        return r;
    }

    private static boolean overlaps(boolean[] taken, int s, int e) {
        for (int k = s; k < e && k < taken.length; k++) if (taken[k]) return true;
        return false;
    }

    public static Map<MaskType, Integer> summarize(List<MaskRegion> regions) {
        Map<MaskType, Integer> counts = new EnumMap<>(MaskType.class);
        for (MaskRegion r : regions) {
            if (!r.isConfirmed() || !r.getType().isSensitive()) continue;
            Integer c = counts.get(r.getType());
            counts.put(r.getType(), c == null ? 1 : c + 1);
        }
        return counts;
    }
}
