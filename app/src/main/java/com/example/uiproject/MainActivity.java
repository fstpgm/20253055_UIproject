package com.example.uiproject;

import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.View;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public class MainActivity extends AppCompatActivity {

    private CustomCanvasView customCanvasView;
    private ChipGroup summaryChipGroup;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        customCanvasView = findViewById(R.id.customCanvasView);
        summaryChipGroup = findViewById(R.id.summaryChipGroup);
        MaterialButton btnReset = findViewById(R.id.btnReset);
        MaterialButton btnSave = findViewById(R.id.btnSave);

        Bitmap sampleBitmap = BitmapFactory.decodeResource(getResources(), R.drawable.sample_image4);

        View chipContainer = findViewById(R.id.chipContainer);
        summaryChipGroup.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            int h = b - t;
            if (h > chipContainer.getMinimumHeight()) chipContainer.setMinimumHeight(h);
        });

        customCanvasView.setOnRegionsChangedListener(regions ->
                showSummaryChips(PersonalDataDetector.summarize(regions)));

        btnReset.setOnClickListener(v -> {
            customCanvasView.resetEdits();
            Toast.makeText(this, "자동 탐지 결과로 되돌렸습니다", Toast.LENGTH_SHORT).show();
        });

        btnSave.setOnClickListener(v -> {
            btnSave.setEnabled(false);
            Toast.makeText(this, "저장 중...", Toast.LENGTH_SHORT).show();
            ImageSaver.saveMaskedImageAsync(this, sampleBitmap, customCanvasView.getRegions(), savedUri -> {
                btnSave.setEnabled(true);
                Toast.makeText(this, savedUri != null ? "갤러리 저장 성공!" : "저장 실패", Toast.LENGTH_SHORT).show();
            });
        });

        PersonalDataDetector.detect(sampleBitmap, new PersonalDataDetector.Callback() {
            @Override
            public void onSuccess(List<MaskRegion> regions) {
                customCanvasView.setData(sampleBitmap, regions);
                btnReset.setEnabled(true);
                btnSave.setEnabled(true);

                Map<MaskType, Integer> summary = PersonalDataDetector.summarize(regions);
                Toast.makeText(MainActivity.this, buildNotice(summary), Toast.LENGTH_LONG).show();
            }

            @Override
            public void onFailure(Exception e) {
                Toast.makeText(MainActivity.this, "탐지 실패: " + e.getMessage(), Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void showSummaryChips(Map<MaskType, Integer> summary) {
        summaryChipGroup.removeAllViews();
        if (summary.isEmpty()) {
            Chip chip = new Chip(this);
            chip.setText("탐지된 개인정보 없음");
            summaryChipGroup.addView(chip);
            return;
        }
        for (Map.Entry<MaskType, Integer> e : summary.entrySet()) {
            Chip chip = new Chip(this);
            chip.setText(e.getKey().getDisplayName() + " " + e.getValue());
            chip.setChipBackgroundColor(ColorStateList.valueOf(e.getKey().getColor()));
            chip.setTextColor(Color.WHITE);
            summaryChipGroup.addView(chip);
        }
    }

    private String buildNotice(Map<MaskType, Integer> summary) {
        if (summary.isEmpty()) return "가릴 개인정보를 찾지 못했습니다";
        List<String> parts = new ArrayList<>();
        for (Map.Entry<MaskType, Integer> e : summary.entrySet()) {
            parts.add(e.getKey().getDisplayName() + " " + e.getValue() + "건");
        }
        return TextUtils.join(", ", parts) + "을 가렸습니다";
    }
}
