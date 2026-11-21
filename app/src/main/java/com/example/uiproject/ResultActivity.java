package com.example.uiproject;

import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.example.uiproject.databinding.ActivityResultBinding;

import java.io.InputStream;

public class ResultActivity extends AppCompatActivity {

    private ActivityResultBinding binding;
    private Uri imageUri;

    public static final String EXTRA_IMAGE_URI = "masked_image_uri";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        binding = ActivityResultBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        loadImage();

        binding.saveButton.setOnClickListener(v -> saveImage());
        binding.shareButton.setOnClickListener(v -> shareImage());
        binding.backButton.setOnClickListener(v -> finish());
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
            }

            // 성공하면 successText는 XML 설정 그대로 유지

        } catch (Exception e) {
            imageUri = null;
            binding.resultText.setText("이미지를 가져오지 못했습니다");
            binding.resultText.setTextColor(Color.RED);
        }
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
