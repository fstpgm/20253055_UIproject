package com.example.uiproject;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Set;

public class HistoryManager {

    private static final String FOLDER = "history";

    private static final Handler mainHandler = new Handler(Looper.getMainLooper());
    private static final Set<Runnable> listeners = new HashSet<>();
    public static void addHistoryListener(Runnable listener){
        listeners.add(listener);
    }
    public static void removeHistoryListener(Runnable listener){
        listeners.remove(listener);
    }
    private static void notifyHistoryChanged(){
        mainHandler.post(() -> {
            for (Runnable listener : new HashSet<>(listeners)){
                listener.run();
            }
        });
    }
    //1. 가림 완료 이미지를 앱 내부 저장소에 저장하는 기능
    public static File saveHistoryImage(Context context, Bitmap bitmap, String historyId)
    throws IOException {
        if (bitmap == null)
            throw new IllegalArgumentException("이미지가 없습니다.");

        File dir = new File(context.getFilesDir(), FOLDER);

        if (!dir.exists() && !dir.mkdirs())
            throw new IOException("폴더 생성 실패");

        File file = new File(dir, historyId + ".png");

        File tempFile = new File(dir, historyId + ".tmp");

        try {
            try (FileOutputStream out = new FileOutputStream(tempFile)) {
                boolean success = bitmap.compress(Bitmap.CompressFormat.PNG, 100, out);

                if (!success) {
                    throw new IOException("이미지 저장 실패");
                }
            }
            if (!tempFile.renameTo(file)) {
                throw new IOException("파일 변경 실패");
            }
        } catch (IOException e) {
            tempFile.delete();
            throw e;
        }

        notifyHistoryChanged();
        return file;
    }


    //2. 저장된 이미지를 최신순으로 가져오기
    public static File[] getHistory(Context context) {
        File dir = new File(context.getFilesDir(), FOLDER);

        if (!dir.exists()) {
            return new File[0];
        }

        File[] files = dir.listFiles(file -> file.isFile() && file.getName().endsWith(".png"));

        if (files == null)
            return new File[0];

        Arrays.sort(files, Comparator.comparingLong(File::lastModified).reversed());

        return files;
    }
    //3. 이미지 썸네일 만들기
    public static Bitmap loadThumbnail(File file){
        if (file == null || !file.exists())
            return null;

        BitmapFactory.Options options = new BitmapFactory.Options();

        options.inJustDecodeBounds = true;

        BitmapFactory.decodeFile(file.getAbsolutePath(), options);

        if (options.outWidth <= 0 || options.outHeight <= 0)
            return null;

        int sampleSize = 1;

        while (options.outWidth/ sampleSize > 300 || options.outHeight / sampleSize > 300) {
            sampleSize *= 2;
        }

        options.inJustDecodeBounds = false;
        options.inSampleSize = sampleSize;

        return BitmapFactory.decodeFile(file.getAbsolutePath(), options);
    }
    //4. 최근 작업 이미지 삭제
    public static synchronized boolean deleteHistoryImage(File file){
        if (file==null || !file.exists()){
            return false;
        }

        boolean deleted = file.delete();

        if (deleted){
            EditStateStore.delete(file);
            notifyHistoryChanged();
        }
        return deleted;
    }
}
