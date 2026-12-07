package com.example.uiproject;

import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;

import org.json.JSONException;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends AppCompatActivity {

    public static final String EXTRA_SOURCE_URI = "source_image_uri";
    public static final String EXTRA_HISTORY_ID = "history_id";

    private static final int MAX_SIDE = 2560;

    private final ExecutorService loader = Executors.newSingleThreadExecutor();
    private static final ExecutorService stateWriter = Executors.newSingleThreadExecutor();

    private CustomCanvasView customCanvasView;
    private ChipGroup summaryChipGroup;
    private TextView hintText;
    private Button btnReset;
    private Button btnDone;
    private Bitmap sourceBitmap;
    private String historyId;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        if (savedInstanceState != null) {
            historyId = savedInstanceState.getString(EXTRA_HISTORY_ID);
        }
        if (historyId == null) {
            historyId = getIntent().getStringExtra(EXTRA_HISTORY_ID);
        }
        if (historyId == null) {
            historyId = UUID.randomUUID().toString();
        }

        customCanvasView = findViewById(R.id.customCanvasView);
        summaryChipGroup = findViewById(R.id.summaryChipGroup);
        hintText = findViewById(R.id.hintText);
        btnReset = findViewById(R.id.btnReset);
        btnDone = findViewById(R.id.btnDone);
        findViewById(R.id.backButton).setOnClickListener(v -> finish());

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

        btnDone.setOnClickListener(v -> {
            btnDone.setEnabled(false);
            ImageSaver.exportMaskedAsync(this, sourceBitmap, customCanvasView.getRegions(), maskedUri -> {
                btnDone.setEnabled(true);
                if (maskedUri == null) {
                    Toast.makeText(this, "이미지 생성에 실패했습니다", Toast.LENGTH_SHORT).show();
                    return;
                }
                saveEditState();
                Intent intent = new Intent(this, ResultActivity.class);
                intent.putExtra(ResultActivity.EXTRA_IMAGE_URI, maskedUri);
                intent.putExtra(ResultActivity.EXTRA_HISTORY_ID, historyId);
                intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                startActivity(intent);
            });
        });

        Uri sourceUri = getIntent().getParcelableExtra(EXTRA_SOURCE_URI);
        if (sourceUri == null) {
            Toast.makeText(this, "선택된 사진이 없습니다", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        boolean fromHistory = getIntent().hasExtra(EXTRA_HISTORY_ID);
        hintText.setText(R.string.hint_loading);
        loader.execute(() -> {
            EditStateStore.State saved = fromHistory ? EditStateStore.load(this, historyId) : null;
            if (saved != null) {
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    showSavedState(saved);
                });
                return;
            }
            Bitmap bitmap;
            try {
                bitmap = BitmapLoader.load(this, sourceUri, MAX_SIDE);
            } catch (Exception e) {
                bitmap = null;
            }
            Bitmap loaded = bitmap;
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                if (loaded == null) {
                    Toast.makeText(this, "사진을 불러오지 못했습니다", Toast.LENGTH_SHORT).show();
                    finish();
                    return;
                }
                startDetection(loaded);
            });
        });
    }

    private void showSavedState(EditStateStore.State state) {
        sourceBitmap = state.bitmap;
        customCanvasView.setData(state.bitmap, state.regions);
        hintText.setText(R.string.hint_tap);
        btnReset.setEnabled(true);
        btnDone.setEnabled(true);
        Toast.makeText(this, "이전 작업 상태를 불러왔습니다", Toast.LENGTH_SHORT).show();
    }

    private void saveEditState() {
        String json;
        try {
            json = EditStateStore.serialize(customCanvasView.getRegions());
        } catch (JSONException e) {
            return;
        }
        Context app = getApplicationContext();
        Bitmap source = sourceBitmap;
        String id = historyId;
        stateWriter.execute(() -> {
            try {
                EditStateStore.save(app, id, source, json);
            } catch (IOException ignored) {
            }
        });
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putString(EXTRA_HISTORY_ID, historyId);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        loader.shutdownNow();
    }

    private void startDetection(Bitmap bitmap) {
        sourceBitmap = bitmap;
        PersonalDataDetector.detect(bitmap, new PersonalDataDetector.Callback() {
            @Override
            public void onSuccess(List<MaskRegion> regions) {
                if (isFinishing() || isDestroyed()) return;
                customCanvasView.setData(bitmap, regions);
                hintText.setText(R.string.hint_tap);
                btnReset.setEnabled(true);
                btnDone.setEnabled(true);

                Map<MaskType, Integer> summary = PersonalDataDetector.summarize(regions);
                Toast.makeText(MainActivity.this, buildNotice(summary), Toast.LENGTH_LONG).show();
            }

            @Override
            public void onFailure(Exception e) {
                if (isFinishing() || isDestroyed()) return;
                customCanvasView.setData(bitmap, new ArrayList<>());
                hintText.setText(R.string.hint_tap);
                btnReset.setEnabled(true);
                btnDone.setEnabled(true);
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
