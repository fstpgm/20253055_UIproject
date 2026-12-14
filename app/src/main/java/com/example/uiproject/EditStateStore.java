package com.example.uiproject;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.PointF;
import android.graphics.RectF;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

public final class EditStateStore {

    private static final String FOLDER = "history/src";

    public static final class State {
        public final Bitmap bitmap;
        public final List<MaskRegion> regions;
        public final MaskStyle style;
        public final String emoji;
        public final int emojiBgColor;

        State(Bitmap bitmap, List<MaskRegion> regions, MaskStyle style, String emoji, int emojiBgColor) {
            this.bitmap = bitmap;
            this.regions = regions;
            this.style = style;
            this.emoji = emoji;
            this.emojiBgColor = emojiBgColor;
        }
    }

    private EditStateStore() {}

    public static String serialize(List<MaskRegion> regions, MaskStyle style, String emoji, int emojiBgColor)
            throws JSONException {
        JSONObject o = new JSONObject();
        o.put("style", style.name());
        o.put("emoji", emoji);
        o.put("emojiBgColor", emojiBgColor);
        o.put("regions", toJson(regions));
        return o.toString();
    }

    public static void save(Context context, String historyId, Bitmap source, String json)
            throws IOException {
        File dir = new File(context.getFilesDir(), FOLDER);
        if (!dir.exists() && !dir.mkdirs()) throw new IOException("폴더 생성 실패");

        File image = new File(dir, historyId + ".jpg");
        File imageTmp = new File(dir, historyId + ".jpg.tmp");
        try (OutputStream out = new FileOutputStream(imageTmp)) {
            if (!source.compress(Bitmap.CompressFormat.JPEG, 95, out)) throw new IOException("원본 저장 실패");
        }

        File data = new File(dir, historyId + ".json");
        File dataTmp = new File(dir, historyId + ".json.tmp");
        try (OutputStream out = new FileOutputStream(dataTmp)) {
            out.write(json.getBytes(StandardCharsets.UTF_8));
        }

        if (!imageTmp.renameTo(image) || !dataTmp.renameTo(data)) {
            imageTmp.delete();
            dataTmp.delete();
            throw new IOException("파일 변경 실패");
        }
    }

    public static State load(Context context, String historyId) {
        if (historyId == null) return null;
        File dir = new File(context.getFilesDir(), FOLDER);
        File image = new File(dir, historyId + ".jpg");
        File data = new File(dir, historyId + ".json");
        if (!image.exists() || !data.exists()) return null;

        try {
            Bitmap bitmap = BitmapFactory.decodeFile(image.getAbsolutePath());
            if (bitmap == null) return null;
            byte[] bytes = new byte[(int) data.length()];
            try (InputStream in = new FileInputStream(data)) {
                int read = 0;
                while (read < bytes.length) {
                    int n = in.read(bytes, read, bytes.length - read);
                    if (n < 0) break;
                    read += n;
                }
            }
            String text = new String(bytes, StandardCharsets.UTF_8).trim();
            if (text.startsWith("[")) {
                return new State(bitmap, fromJson(new JSONArray(text)), MaskStyle.BLACK, null, 0xFFFFE8A1);
            }
            JSONObject o = new JSONObject(text);
            return new State(bitmap, fromJson(o.getJSONArray("regions")),
                    MaskStyle.valueOf(o.optString("style", MaskStyle.BLACK.name())),
                    o.optString("emoji", null),
                    o.optInt("emojiBgColor", 0xFFFFE8A1));
        } catch (IOException | JSONException | IllegalArgumentException e) {
            return null;
        }
    }

    public static void delete(File historyImage) {
        if (historyImage == null) return;
        String name = historyImage.getName();
        if (!name.endsWith(".png")) return;
        String id = name.substring(0, name.length() - 4);
        File dir = new File(historyImage.getParentFile(), "src");
        new File(dir, id + ".jpg").delete();
        new File(dir, id + ".json").delete();
    }

    private static JSONArray toJson(List<MaskRegion> regions) throws JSONException {
        JSONArray arr = new JSONArray();
        for (MaskRegion r : regions) {
            JSONObject o = new JSONObject();
            o.put("id", r.getId());
            RectF rect = r.getRect();
            o.put("rect", new JSONArray().put(rect.left).put(rect.top).put(rect.right).put(rect.bottom));
            PointF[] quad = r.getQuad();
            if (quad != null) {
                JSONArray q = new JSONArray();
                for (PointF p : quad) q.put(p.x).put(p.y);
                o.put("quad", q);
            }
            o.put("type", r.getType().name());
            o.put("confirmed", r.isConfirmed());
            o.put("initialType", r.getInitialType().name());
            o.put("initialConfirmed", r.isInitialConfirmed());
            o.put("userAdded", r.isUserAdded());
            arr.put(o);
        }
        return arr;
    }

    private static List<MaskRegion> fromJson(JSONArray arr) throws JSONException {
        List<MaskRegion> regions = new ArrayList<>();
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.getJSONObject(i);
            JSONArray rc = o.getJSONArray("rect");
            RectF rect = new RectF((float) rc.getDouble(0), (float) rc.getDouble(1),
                    (float) rc.getDouble(2), (float) rc.getDouble(3));
            PointF[] quad = null;
            JSONArray q = o.optJSONArray("quad");
            if (q != null && q.length() == 8) {
                quad = new PointF[4];
                for (int k = 0; k < 4; k++) {
                    quad[k] = new PointF((float) q.getDouble(k * 2), (float) q.getDouble(k * 2 + 1));
                }
            }
            regions.add(new MaskRegion(
                    o.getString("id"), rect, quad,
                    MaskType.valueOf(o.getString("type")),
                    o.getBoolean("confirmed"),
                    MaskType.valueOf(o.getString("initialType")),
                    o.getBoolean("initialConfirmed"),
                    o.getBoolean("userAdded")));
        }
        return regions;
    }
}
