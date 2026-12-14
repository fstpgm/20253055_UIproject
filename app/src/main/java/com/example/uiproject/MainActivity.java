package com.example.uiproject;

import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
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
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends AppCompatActivity {

    public static final String EXTRA_SOURCE_URI = "source_image_uri";
    public static final String EXTRA_HISTORY_ID = "history_id";
    public static final String EXTRA_RETURN_TO_BATCH = "return_to_batch";
    public static final String EXTRA_MASKED_COUNT = "masked_count";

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
    //수정
    private Button[] styleButtons;
    private boolean exporting = false;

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
        //수정
        styleButtons = new Button[]{
                findViewById(R.id.btnBlack),findViewById(R.id.btnBlur),
                findViewById(R.id.btnMosaic), findViewById(R.id.btnEmoji)
        };
        styleButtons[0].setOnClickListener(v-> selectStyle(MaskStyle.BLACK, null));
        styleButtons[1].setOnClickListener(v-> selectStyle(MaskStyle.SAFE_BLUR, null));
        styleButtons[2].setOnClickListener(v-> selectStyle(MaskStyle.SAFE_MOSAIC, null));
        styleButtons[3].setOnClickListener(v-> showEmojiDialog());
        selectStyle(MaskStyle.BLACK, null);
        //수정끝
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
            //수정
            customCanvasView.setEmojiBgColor(0xFFFFE8A1);
            selectStyle(MaskStyle.BLACK, null);
            Toast.makeText(this, "자동 탐지 결과로 되돌렸습니다", Toast.LENGTH_SHORT).show();
        });

        btnDone.setOnClickListener(v -> {
            //btnDone.setEnabled(false); 삭제됨 수정
            if (exporting) return;

            exporting =true;
            setEditingEnabled(false);
            ImageSaver.exportMaskedAsync(this, sourceBitmap, customCanvasView.getRegions(), customCanvasView.getMaskStyle(),
                    customCanvasView.getSelectedEmoji(), customCanvasView.getEmojiBgColor(), maskedUri -> {
                //btnDone.setEnabled(true) 삭제
                if (isFinishing() || isDestroyed()) return;
                exporting = false;
                setEditingEnabled(true);
                //수정끝
                if (maskedUri == null) {
                    Toast.makeText(this, "이미지 생성에 실패했습니다", Toast.LENGTH_SHORT).show();
                    return;
                }
                saveEditState();
                if (getIntent().getBooleanExtra(EXTRA_RETURN_TO_BATCH, false)) {
                    returnToBatch(maskedUri);
                    return;
                }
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
        customCanvasView.setEmojiBgColor(state.emojiBgColor);
        selectStyle(state.style, state.emoji);
        hintText.setText(R.string.hint_tap);
        setEditingEnabled(true);
        Toast.makeText(this, "이전 작업 상태를 불러왔습니다", Toast.LENGTH_SHORT).show();
    }

    private void saveEditState() {
        String json;
        try {
            json = EditStateStore.serialize(customCanvasView.getRegions(), customCanvasView.getMaskStyle(),
                    customCanvasView.getSelectedEmoji(), customCanvasView.getEmojiBgColor());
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

    private void returnToBatch(Uri maskedUri) {
        int count = 0;
        for (int n : PersonalDataDetector.summarize(customCanvasView.getRegions()).values()) count += n;
        Intent data = new Intent();
        data.putExtra(EXTRA_HISTORY_ID, historyId);
        data.putExtra(EXTRA_MASKED_COUNT, count);

        exporting = true;
        setEditingEnabled(false);
        Context app = getApplicationContext();
        String id = historyId;
        stateWriter.execute(() -> {
            Bitmap masked = null;
            try (InputStream in = app.getContentResolver().openInputStream(maskedUri)) {
                masked = BitmapFactory.decodeStream(in);
                if (masked != null) HistoryManager.saveHistoryImage(app, masked, id);
            } catch (IOException ignored) {
            } finally {
                if (masked != null) masked.recycle();
            }
            runOnUiThread(() -> {
                setResult(RESULT_OK, data);
                finish();
            });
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
                //2줄 삭제 및 수정
                setEditingEnabled(true);

                Map<MaskType, Integer> summary = PersonalDataDetector.summarize(regions);
                Toast.makeText(MainActivity.this, buildNotice(summary), Toast.LENGTH_LONG).show();
            }

            @Override
            public void onFailure(Exception e) {
                if (isFinishing() || isDestroyed()) return;
                customCanvasView.setData(bitmap, new ArrayList<>());
                hintText.setText(R.string.hint_tap);
                //2줄 삭제됨 +수정
                setEditingEnabled(true);
                Toast.makeText(MainActivity.this, "탐지 실패: " + e.getMessage(), Toast.LENGTH_SHORT).show();
            }
        });
    }
    //추가 함수
    private void setEditingEnabled(boolean enabled){
        btnReset.setEnabled(enabled);
        btnDone.setEnabled(enabled);
        customCanvasView.setEnabled(enabled);

        for (Button button : styleButtons){
            button.setEnabled(enabled);
        }
    }

    private void selectStyle(MaskStyle style, String emoji){
        customCanvasView.setMaskStyle(style, emoji);

        for (int i=0; i< styleButtons.length; i++){
            boolean selected = i ==style.ordinal();

            styleButtons[i].setBackgroundResource(selected ? R.drawable.round_share
                    : R.drawable.round_save);
            styleButtons[i].setTextColor(selected ? Color.WHITE : 0xFF5787DD);
            styleButtons[i].setSelected(selected);
        }
        styleButtons[3].setText(customCanvasView.getSelectedEmoji() + "\n이모지");
    }

    private void showEmojiDialog(){
        EmojiStyleDialog.show(this, customCanvasView.getSelectedEmoji(), customCanvasView.getEmojiBgColor(), (emoji, color) -> {
            customCanvasView.setEmojiBgColor(color);
            selectStyle(MaskStyle.EMOJI, emoji);
        });
    }
    //수정완료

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
