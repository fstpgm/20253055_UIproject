package com.example.uiproject;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.util.Log;

import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class ImageSaver {

    private static final String TAG = "ImageSaver";
    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor();

    public interface Callback {
        void onSaved(Uri uri);
    }

    public static void saveMaskedImageAsync(Context context, Bitmap original, List<MaskRegion> regions, Callback callback) {
        List<Path> paths = new ArrayList<>();
        for (MaskRegion region : regions) {
            if (region.isConfirmed()) paths.add(region.toPath(1f, 0f, 0f));
        }
        Context app = context.getApplicationContext();
        Handler main = new Handler(Looper.getMainLooper());

        EXECUTOR.execute(() -> {
            Uri uri = save(app, original, paths);
            main.post(() -> callback.onSaved(uri));
        });
    }

    private static Uri save(Context context, Bitmap original, List<Path> paths) {
        Bitmap output = original.copy(Bitmap.Config.ARGB_8888, true);
        Canvas canvas = new Canvas(output);

        Paint maskPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        maskPaint.setColor(Color.BLACK);
        maskPaint.setStyle(Paint.Style.FILL);

        for (Path p : paths) canvas.drawPath(p, maskPaint);

        ContentValues values = new ContentValues();
        values.put(MediaStore.Images.Media.DISPLAY_NAME, "SafeMask_" + System.currentTimeMillis() + ".png");
        values.put(MediaStore.Images.Media.MIME_TYPE, "image/png");
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            values.put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/SafeMask");
            values.put(MediaStore.Images.Media.IS_PENDING, 1);
        }

        ContentResolver resolver = context.getContentResolver();
        Uri uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values);
        if (uri == null) return null;

        boolean ok = false;
        try (OutputStream out = resolver.openOutputStream(uri)) {
            ok = out != null && output.compress(Bitmap.CompressFormat.PNG, 100, out);
        } catch (Exception e) {
            Log.e(TAG, "저장 실패", e);
        } finally {
            output.recycle();
        }

        if (!ok) {
            resolver.delete(uri, null, null);
            return null;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ContentValues done = new ContentValues();
            done.put(MediaStore.Images.Media.IS_PENDING, 0);
            resolver.update(uri, done, null, null);
        }
        return uri;
    }
}
