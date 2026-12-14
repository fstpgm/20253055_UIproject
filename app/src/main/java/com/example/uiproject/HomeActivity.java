package com.example.uiproject;

import android.content.ClipData;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import androidx.appcompat.app.AppCompatActivity;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.PickVisualMediaRequest;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.recyclerview.widget.GridLayoutManager;

import com.example.uiproject.databinding.ActivityHomeBinding;

import java.io.File;
import java.util.ArrayList;

public class HomeActivity extends AppCompatActivity {

    private ActivityHomeBinding binding;
    private Uri selectedImageUri;
    //최근 작업 내역을 RecyclerView에 표시하기 위한 Adaptor
    private HistoryAdaptor historyAdaptor;
    private final Runnable historyChangedListener = this::loadHistory;

    private final ActivityResultLauncher<PickVisualMediaRequest> photoPicker =
            registerForActivityResult(
                    new ActivityResultContracts.PickMultipleVisualMedia(BatchActivity.MAX_PHOTOS),
                    uris -> {
                        if (uris == null || uris.isEmpty()) return;
                        if (uris.size() == 1) {
                            selectedImageUri = uris.get(0);
                            Intent intent = new Intent(this, MainActivity.class);
                            intent.putExtra(MainActivity.EXTRA_SOURCE_URI, selectedImageUri);
                            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                            startActivity(intent);
                            return;
                        }
                        ArrayList<Uri> list = new ArrayList<>(uris);
                        Intent intent = new Intent(this, BatchActivity.class);
                        intent.putParcelableArrayListExtra(BatchActivity.EXTRA_SOURCE_URIS, list);
                        ClipData clip = ClipData.newRawUri("", list.get(0));
                        for (int i = 1; i < list.size(); i++) clip.addItem(new ClipData.Item(list.get(i)));
                        intent.setClipData(clip);
                        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                        startActivity(intent);
                    }
            );

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        binding = ActivityHomeBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        //RecyclerView를 2열로 설정하고 HistoryAdaptor연결
        binding.historyRecyclerView.setLayoutManager(new GridLayoutManager(this, 2));
        historyAdaptor = new HistoryAdaptor(this, new File[0]);
        binding.historyRecyclerView.setAdapter(historyAdaptor);

        // 업로드 버튼 눌렀을 때 실행될 이미지 선택 기능
        binding.uploadButton.setOnClickListener(v ->{
            PickVisualMediaRequest request = new PickVisualMediaRequest.Builder()
                    // 선택가능한 미디어 종류를 지정 ImageOnly.INSTANCE로 이미지만 선택하도록함
                    .setMediaType(ActivityResultContracts.PickVisualMedia.ImageOnly.INSTANCE)
                    .build();
            photoPicker.launch(request);

        });
    }

    //앱 내부에 저장된 최근 작업 이미지 목록을 가져와 갱신
    private void loadHistory() {
        File[] files = HistoryManager.getHistory(this);
        historyAdaptor.updateFiles(files);
    }
    //홈 화면으로 돌아올 때 최근 작업 내역 새로고침
    @Override
    protected void onResume(){
        super.onResume();

        if (historyAdaptor != null)
            loadHistory();
    }

    @Override
    protected void  onStart(){
        super.onStart();

        HistoryManager.addHistoryListener(historyChangedListener);
    }

    @Override
    protected void onStop(){
        HistoryManager.removeHistoryListener(historyChangedListener);

        super.onStop();
    }
}
