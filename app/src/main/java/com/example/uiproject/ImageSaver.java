package com.example.uiproject;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.graphics.Bitmap;
//삭제됨 Color, Paint
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.util.Log;

import androidx.core.content.FileProvider;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class ImageSaver {

    private static final String TAG = "ImageSaver";
    private static final String CACHE_DIR = "masked";
    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor();

    private ImageSaver() {}

    public interface Callback {
        void onSaved(Uri uri);
    }
    //함수 인자 수정됨.
    public static void exportMaskedAsync(Context context, Bitmap original, List<MaskRegion> regions, MaskStyle style, String emoji, int emojiBgColor, Callback callback) {
        List<MaskRegion> targets = new ArrayList<>();
        for (MaskRegion region : regions) {
            if (region.isConfirmed()) targets.add(region);
        }
        Context app = context.getApplicationContext();
        Handler main = new Handler(Looper.getMainLooper());

        EXECUTOR.execute(() -> {
            //기존 2줄 삭제 및 수정
            Uri uri;
            try{
                uri = writeMaskedToCache(app, original, targets, style, emoji, emojiBgColor);
            }catch (RuntimeException e){
                Log.e(TAG, "masked export failed", e);
                uri = null;
            }
            Uri result = uri;
            main.post(()-> callback.onSaved(result));
            //수정끝
        });
    }

    public static void saveToGalleryAsync(Context context, Uri source, Callback callback) {
        Context app = context.getApplicationContext();
        Handler main = new Handler(Looper.getMainLooper());

        EXECUTOR.execute(() -> {
            Uri uri = copyToGallery(app, source);
            main.post(() -> callback.onSaved(uri));
        });
    }
    //함수인자 수정됨
    private static Uri writeMaskedToCache(Context context, Bitmap original, List<MaskRegion> regions, MaskStyle style, String emoji, int emojiBgColor) {
        //4줄 삭제 및 수정
        Bitmap output = MaskRenderer.render(original, regions, style, emoji, emojiBgColor);
        //수정끝
        File dir = new File(context.getCacheDir(), CACHE_DIR);
        if (!dir.exists() && !dir.mkdirs()) {
            output.recycle();
            return null;
        }
        File[] old = dir.listFiles();
        if (old != null) {
            for (File f : old) f.delete();
        }

        File file = new File(dir, "SafeMask_" + System.currentTimeMillis() + ".png");
        boolean ok = false;
        try (OutputStream out = new FileOutputStream(file)) {
            ok = output.compress(Bitmap.CompressFormat.PNG, 100, out);
        } catch (Exception e) {
            Log.e(TAG, "export failed", e);
        } finally {
            output.recycle();
        }
        if (!ok) {
            file.delete();
            return null;
        }
        return FileProvider.getUriForFile(context, context.getPackageName() + ".fileprovider", file);
    }

    private static Uri copyToGallery(Context context, Uri source) {
        ContentValues values = new ContentValues();
        values.put(MediaStore.Images.Media.DISPLAY_NAME, "SafeMask_" + System.currentTimeMillis() + ".png");
        values.put(MediaStore.Images.Media.MIME_TYPE, "image/png");
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            values.put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/SafeMask");
            values.put(MediaStore.Images.Media.IS_PENDING, 1);
        }

        ContentResolver resolver = context.getContentResolver();
        Uri uri;
        try {
            uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values);
        } catch (Exception e) {
            Log.e(TAG, "insert failed", e);
            return null;
        }
        if (uri == null) return null;

        boolean ok = false;
        try (InputStream in = resolver.openInputStream(source);
             OutputStream out = resolver.openOutputStream(uri)) {
            if (in != null && out != null) {
                byte[] buffer = new byte[8192];
                int size;
                while ((size = in.read(buffer)) != -1) out.write(buffer, 0, size);
                ok = true;
            }
        } catch (Exception e) {
            Log.e(TAG, "save failed", e);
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
