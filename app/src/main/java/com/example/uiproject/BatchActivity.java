package com.example.uiproject;

import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResult;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.FileProvider;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import org.json.JSONException;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class BatchActivity extends AppCompatActivity {

    public static final String EXTRA_SOURCE_URIS = "source_image_uris";
    public static final int MAX_PHOTOS = 10;

    private static final int MAX_SIDE = 2560;
    private static final int WAITING = 0, RUNNING = 1, DONE = 2, FAILED = 3;

    private static class Item {
        final Uri source;
        final String historyId = UUID.randomUUID().toString();
        int state = WAITING;
        int count;
        File output;
        Bitmap thumbnail;

        Item(Uri source) {
            this.source = source;
        }
    }

    private final List<Item> items = new ArrayList<>();
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final ActivityResultLauncher<Intent> editorLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), this::onEdited);

    private TextView statusText;
    private Button[] styleButtons;
    private Button btnStart, btnSaveAll, btnShareAll;
    private ItemAdapter adapter;

    private MaskStyle style = MaskStyle.BLACK;
    private String emoji = "😊";
    private int emojiBgColor = 0xFFFFE8A1;
    private boolean running = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_batch);

        ArrayList<Uri> uris = getIntent().getParcelableArrayListExtra(EXTRA_SOURCE_URIS);
        if (uris == null || uris.isEmpty()) {
            Toast.makeText(this, "선택된 사진이 없습니다", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }
        for (Uri uri : uris) items.add(new Item(uri));

        statusText = findViewById(R.id.statusText);
        btnStart = findViewById(R.id.btnStart);
        btnSaveAll = findViewById(R.id.btnSaveAll);
        btnShareAll = findViewById(R.id.btnShareAll);
        styleButtons = new Button[]{
                findViewById(R.id.btnBlack), findViewById(R.id.btnBlur),
                findViewById(R.id.btnMosaic), findViewById(R.id.btnEmoji)
        };
        styleButtons[0].setOnClickListener(v -> selectStyle(MaskStyle.BLACK));
        styleButtons[1].setOnClickListener(v -> selectStyle(MaskStyle.SAFE_BLUR));
        styleButtons[2].setOnClickListener(v -> selectStyle(MaskStyle.SAFE_MOSAIC));
        styleButtons[3].setOnClickListener(v -> EmojiStyleDialog.show(this, emoji, emojiBgColor, (e, color) -> {
            emoji = e;
            emojiBgColor = color;
            selectStyle(MaskStyle.EMOJI);
        }));
        selectStyle(MaskStyle.BLACK);

        findViewById(R.id.backButton).setOnClickListener(v -> finish());
        btnStart.setOnClickListener(v -> startProcessing());
        btnSaveAll.setOnClickListener(v -> saveAll());
        btnShareAll.setOnClickListener(v -> shareAll());

        RecyclerView list = findViewById(R.id.batchRecyclerView);
        list.setLayoutManager(new GridLayoutManager(this, 2));
        adapter = new ItemAdapter();
        list.setAdapter(adapter);

        statusText.setText("사진 " + items.size() + "장을 선택했습니다. 가림 스타일을 고른 뒤 시작하세요.");
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        worker.shutdown();
    }

    private void selectStyle(MaskStyle selected) {
        style = selected;
        for (int i = 0; i < styleButtons.length; i++) {
            boolean on = i == selected.ordinal();
            styleButtons[i].setBackgroundResource(on ? R.drawable.round_share : R.drawable.round_save);
            styleButtons[i].setTextColor(on ? Color.WHITE : 0xFF5787DD);
        }
        styleButtons[3].setText(emoji + "\n이모지");
    }

    private void startProcessing() {
        running = true;
        btnStart.setEnabled(false);
        for (Button b : styleButtons) b.setEnabled(false);
        processNext(0);
    }

    private void processNext(int index) {
        if (isFinishing() || isDestroyed()) return;
        if (index >= items.size()) {
            onAllDone();
            return;
        }
        Item item = items.get(index);
        item.state = RUNNING;
        adapter.notifyItemChanged(index);
        statusText.setText((index + 1) + " / " + items.size() + " 처리 중...");

        worker.execute(() -> {
            Bitmap bitmap;
            try {
                bitmap = BitmapLoader.load(this, item.source, MAX_SIDE);
            } catch (Exception e) {
                bitmap = null;
            }
            Bitmap loaded = bitmap;
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                if (loaded == null) {
                    item.state = FAILED;
                    adapter.notifyItemChanged(index);
                    processNext(index + 1);
                    return;
                }
                PersonalDataDetector.detect(loaded, new PersonalDataDetector.Callback() {
                    @Override
                    public void onSuccess(List<MaskRegion> regions) {
                        maskAndSave(index, loaded, regions);
                    }

                    @Override
                    public void onFailure(Exception e) {
                        maskAndSave(index, loaded, new ArrayList<>());
                    }
                });
            });
        });
    }

    private void maskAndSave(int index, Bitmap source, List<MaskRegion> regions) {
        if (isFinishing() || isDestroyed()) return;
        Item item = items.get(index);
        int count = 0;
        for (Map.Entry<MaskType, Integer> e : PersonalDataDetector.summarize(regions).entrySet()) {
            count += e.getValue();
        }
        item.count = count;

        String json;
        try {
            json = EditStateStore.serialize(regions, style, emoji, emojiBgColor);
        } catch (JSONException e) {
            json = null;
        }
        String state = json;
        MaskStyle s = style;
        String em = emoji;
        int bg = emojiBgColor;
        Context app = getApplicationContext();

        worker.execute(() -> {
            File file = null;
            Bitmap thumb = null;
            Bitmap masked = MaskRenderer.render(source, regions, s, em, bg);
            try {
                file = HistoryManager.saveHistoryImage(app, masked, item.historyId);
                if (state != null) EditStateStore.save(app, item.historyId, source, state);
                thumb = HistoryManager.loadThumbnail(file);
            } catch (IOException | RuntimeException e) {
                file = null;
            } finally {
                masked.recycle();
                source.recycle();
            }
            File saved = file;
            Bitmap savedThumb = thumb;
            runOnUiThread(() -> {
                item.output = saved;
                item.thumbnail = savedThumb;
                item.state = saved != null ? DONE : FAILED;
                adapter.notifyItemChanged(index);
                processNext(index + 1);
            });
        });
    }

    private void onAllDone() {
        running = false;
        int done = showDoneStatus();
        btnStart.setVisibility(View.GONE);
        btnSaveAll.setVisibility(View.VISIBLE);
        btnShareAll.setVisibility(View.VISIBLE);
        if (done < items.size()) {
            Toast.makeText(this, (items.size() - done) + "장은 처리하지 못했습니다", Toast.LENGTH_SHORT).show();
        }
    }

    private int showDoneStatus() {
        int done = 0, total = 0;
        for (Item item : items) {
            if (item.state == DONE) {
                done++;
                total += item.count;
            }
        }
        statusText.setText(done + "장 완료 · 개인정보 " + total + "건을 가렸습니다");
        return done;
    }

    private ArrayList<Uri> doneUris() {
        ArrayList<Uri> uris = new ArrayList<>();
        for (Item item : items) {
            if (item.state == DONE && item.output != null && item.output.exists()) {
                uris.add(toUri(item.output));
            }
        }
        return uris;
    }

    private Uri toUri(File file) {
        return FileProvider.getUriForFile(this, getPackageName() + ".fileprovider", file);
    }

    private void saveAll() {
        ArrayList<Uri> uris = doneUris();
        if (uris.isEmpty()) {
            Toast.makeText(this, "저장할 이미지가 없습니다.", Toast.LENGTH_SHORT).show();
            return;
        }
        btnSaveAll.setEnabled(false);
        int[] finished = {0};
        int[] success = {0};
        for (Uri uri : uris) {
            ImageSaver.saveToGalleryAsync(this, uri, savedUri -> {
                finished[0]++;
                if (savedUri != null) success[0]++;
                if (finished[0] == uris.size()) {
                    btnSaveAll.setEnabled(true);
                    Toast.makeText(this, success[0] + "장을 갤러리에 저장했습니다.", Toast.LENGTH_SHORT).show();
                }
            });
        }
    }

    private void shareAll() {
        ArrayList<Uri> uris = doneUris();
        if (uris.isEmpty()) {
            Toast.makeText(this, "공유할 이미지가 없습니다.", Toast.LENGTH_SHORT).show();
            return;
        }
        Intent intent = new Intent(Intent.ACTION_SEND_MULTIPLE);
        intent.setType("image/png");
        intent.putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris);
        ClipData clip = ClipData.newRawUri("", uris.get(0));
        for (int i = 1; i < uris.size(); i++) clip.addItem(new ClipData.Item(uris.get(i)));
        intent.setClipData(clip);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        startActivity(Intent.createChooser(intent, "이미지 공유"));
    }

    private void openEditor(Item item) {
        if (running || item.state != DONE) return;
        Intent intent = new Intent(this, MainActivity.class);
        intent.putExtra(MainActivity.EXTRA_SOURCE_URI, item.source);
        intent.putExtra(MainActivity.EXTRA_HISTORY_ID, item.historyId);
        intent.putExtra(MainActivity.EXTRA_RETURN_TO_BATCH, true);
        intent.setClipData(ClipData.newRawUri("", item.source));
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        editorLauncher.launch(intent);
    }

    private void onEdited(ActivityResult result) {
        Intent data = result.getData();
        if (result.getResultCode() != RESULT_OK || data == null) return;
        String id = data.getStringExtra(MainActivity.EXTRA_HISTORY_ID);
        for (int i = 0; i < items.size(); i++) {
            Item item = items.get(i);
            if (!item.historyId.equals(id)) continue;
            item.count = data.getIntExtra(MainActivity.EXTRA_MASKED_COUNT, item.count);
            int index = i;
            File file = item.output;
            worker.execute(() -> {
                Bitmap thumb = file != null ? HistoryManager.loadThumbnail(file) : null;
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    if (thumb != null) item.thumbnail = thumb;
                    adapter.notifyItemChanged(index);
                    showDoneStatus();
                    Toast.makeText(this, (index + 1) + "번 사진을 수정했습니다", Toast.LENGTH_SHORT).show();
                });
            });
            return;
        }
    }

    private class ItemAdapter extends RecyclerView.Adapter<ItemAdapter.Holder> {

        class Holder extends RecyclerView.ViewHolder {
            final ImageView image;
            final TextView state;

            Holder(View view) {
                super(view);
                image = view.findViewById(R.id.batchImage);
                state = view.findViewById(R.id.batchState);
            }
        }

        @NonNull
        @Override
        public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            return new Holder(LayoutInflater.from(parent.getContext()).inflate(R.layout.item_batch, parent, false));
        }

        @Override
        public void onBindViewHolder(@NonNull Holder holder, int position) {
            Item item = items.get(position);
            holder.image.setImageBitmap(item.thumbnail);
            String label;
            switch (item.state) {
                case RUNNING: label = (position + 1) + ". 처리 중..."; break;
                case DONE: label = (position + 1) + ". 개인정보 " + item.count + "건 가림"; break;
                case FAILED: label = (position + 1) + ". 처리 실패"; break;
                default: label = (position + 1) + ". 대기 중"; break;
            }
            holder.state.setText(label);
            holder.itemView.setOnClickListener(v -> openEditor(item));
        }

        @Override
        public int getItemCount() {
            return items.size();
        }
    }
}
