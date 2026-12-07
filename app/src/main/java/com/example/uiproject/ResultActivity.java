package com.example.uiproject;

import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.util.Log;
import android.widget.Toast;


import androidx.appcompat.app.AppCompatActivity;

import com.example.uiproject.databinding.ActivityResultBinding;

import java.io.IOException;
import java.io.InputStream;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.UUID;

public class ResultActivity extends AppCompatActivity {

    private ActivityResultBinding binding;
    private Uri imageUri;

    public static final String EXTRA_IMAGE_URI = "masked_image_uri";
    public static final String EXTRA_HISTORY_ID = "history_id";
    public static final String EXTRA_FROM_HISTORY = "from_history";

    private boolean fromHistory;

    private String historyId;
    //같은 결과 화면에서 자동 저장이 여러번 실행 되는거 방지
    private boolean historySaveStart = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        binding = ActivityResultBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());



        fromHistory = getIntent().getBooleanExtra(EXTRA_FROM_HISTORY, false);

        if (savedInstanceState != null){
            historyId = savedInstanceState.getString("historyId");
        }

        if (historyId == null){
            historyId = getIntent().getStringExtra(EXTRA_HISTORY_ID);
        }

        if (historyId == null){
            historyId = UUID.randomUUID().toString();
        }

        loadImage();

        binding.saveButton.setOnClickListener(v -> saveImage());
        binding.shareButton.setOnClickListener(v -> shareImage());
        binding.backButton.setOnClickListener(v -> {
            Intent intent = new Intent(ResultActivity.this, HomeActivity.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP
                    | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            startActivity(intent);
            finish();
        });
        binding.editButton.setOnClickListener(v -> editAgain());
    }

    private void editAgain() {
        if (!fromHistory) {
            finish();
            return;
        }
        if (imageUri == null) {
            showToast("수정할 이미지가 없습니다.");
            return;
        }
        Intent intent = new Intent(this, MainActivity.class);
        intent.putExtra(MainActivity.EXTRA_SOURCE_URI, imageUri);
        intent.putExtra(MainActivity.EXTRA_HISTORY_ID, historyId);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        startActivity(intent);
        finish();
    }

    @Override
    protected void onSaveInstanceState(Bundle outState){
        super.onSaveInstanceState(outState);

        outState.putString("historyId", historyId);
    }

    //결과 이미지 표시
    private void loadImage() {
        imageUri = getIntent().getParcelableExtra(EXTRA_IMAGE_URI);

        try {
            if (imageUri == null) {
                throw new Exception("이미지 없음");
            }
            //imageUri에서 데이터를 가져온 뒤에 화면에 표시할 수 있는 Bitmap 객체로 변환
            try (InputStream input =
                         getContentResolver().openInputStream(imageUri)) {
                Bitmap bitmap = BitmapFactory.decodeStream(input);

                if (bitmap == null) {
                    throw new Exception("이미지 읽기 실패");
                }
                binding.imageView.setImageBitmap(bitmap);
                //결과 이미지 로딩 성공 시 최근 작업 내역에 자동저장
                if(!fromHistory && !historySaveStart){
                    historySaveStart = true;
                    addCompletedImageToHistory(bitmap);
                }
            }

            // 성공하면 successText는 XML 설정 그대로 유지

        } catch (Exception e) {
            imageUri = null;
            binding.resultText.setText("이미지를 가져오지 못했습니다");
            binding.resultText.setTextColor(Color.RED);
        }
    }
    //가림 완료 이미지를 별도의 스레드에서 앱 내부 저장소에 자동 저장
    private void addCompletedImageToHistory(Bitmap finalBitmap){
        if (finalBitmap == null)
            return;

        ExecutorService executor = Executors.newSingleThreadExecutor();

        //가림 완료 이미지를 백그라운드에서 저장하고, 성공 또는 실패 여부를 로그에 기록한 뒤 Executor를 종료
        executor.execute(()-> {
            try {
                HistoryManager.saveHistoryImage(getApplicationContext(), finalBitmap, historyId);
                Log.d("SAFREMASK", " 최근 작업내역 저장 완료");
            } catch (IOException e) {
                Log.d("SAFEMASK", "최근 내역 저장 실패", e);
            } finally {
                executor.shutdown();
            }
        });
    }

    //갤러리에 저장
    private void saveImage() {
        if (imageUri == null) {
            showToast("저장할 이미지가 없습니다.");
            return;
        }

        binding.saveButton.setEnabled(false);
        ImageSaver.saveToGalleryAsync(this, imageUri, savedUri -> {
            binding.saveButton.setEnabled(true);
            showToast(savedUri != null ? "갤러리에 저장되었습니다." : "저장에 실패했습니다.");
        });
    }

    // 외부 앱 공유
    private void shareImage() {
        if (imageUri == null) {
            showToast("공유할 이미지가 없습니다.");
            return;
        }
        //다른 앱으로 데이터 보내기, 타입 설정, 인텐트에 URI 데이터 넣기, 임시접근권한 부여
        Intent intent = new Intent(Intent.ACTION_SEND);
        intent.setType("image/png");
        intent.putExtra(Intent.EXTRA_STREAM, imageUri);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);

        startActivity(Intent.createChooser(intent, "이미지 공유"));
    }

    private void showToast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }
}
