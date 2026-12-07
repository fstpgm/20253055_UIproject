package com.example.uiproject;

import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.net.Uri;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.PopupMenu;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.core.content.FileProvider;
import androidx.recyclerview.widget.RecyclerView;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class HistoryAdaptor extends RecyclerView.Adapter<HistoryAdaptor.ViewHolder> {
    private File[] files;
    private final Context context;

    //이미지 파일 목록과 Context를 전달 받는 생성자
    public HistoryAdaptor(Context context, File[] files){
        this.context = context;
        this.files = files;
    }

    // history.xml을 불러와 RecyclerVView의 아이템 생성 및 크기 설정
    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType){
        View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.history, parent, false);

        int screenWidth = context.getResources().getDisplayMetrics().widthPixels;

        int itemSize = (screenWidth - dpToPx(40)-dpToPx(24))/2;

        RecyclerView.LayoutParams params = new RecyclerView.LayoutParams(itemSize, itemSize);

        params.setMargins(dpToPx(6), dpToPx(6), dpToPx(6), dpToPx(6));
        view.setLayoutParams(params);
        return new ViewHolder(view);
    }

    //dp 단위를 화면 픽셀 단위로 변환
    private int dpToPx(int dp){
        float density = context.getResources().getDisplayMetrics().density;

        return (int)(dp*density + 0.5f);
    }


    //각 아이템에 이미지와 파일명 작업날짜 연결
    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position){
        File file = files[position];

        Bitmap bitmap = HistoryManager.loadThumbnail(file);
        holder.imageView.setImageBitmap(bitmap);

        holder.fileName.setText(file.getName());

        SimpleDateFormat dateFormat = new SimpleDateFormat("'IMG_'yyyy.MM.dd HH:mm", Locale.getDefault());
        String workDate = dateFormat.format(new Date(file.lastModified()));
        holder.date.setText(workDate);


        holder.menuButton.setOnClickListener(v-> {
            showMenu(v, file);
        });

        holder.itemView.setOnClickListener(v -> openResult(file));
    }

    private void openResult(File file) {
        if (!file.exists()) {
            Toast.makeText(context, "이미지를 찾을 수 없습니다.", Toast.LENGTH_SHORT).show();
            return;
        }
        Uri uri = FileProvider.getUriForFile(context, context.getPackageName() + ".fileprovider", file);
        String name = file.getName();
        Intent intent = new Intent(context, ResultActivity.class);
        intent.putExtra(ResultActivity.EXTRA_IMAGE_URI, uri);
        intent.putExtra(ResultActivity.EXTRA_HISTORY_ID, name.substring(0, name.length() - 4));
        intent.putExtra(ResultActivity.EXTRA_FROM_HISTORY, true);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        context.startActivity(intent);
    }



    private void showMenu(View view, File file){
        PopupMenu popup = new PopupMenu(context, view);
        popup.getMenu().add("삭제하기");
        popup.setOnMenuItemClickListener(item -> {
            showDeleteDialog(file);
            return true;
        });

        popup.show();
    }

    private void showDeleteDialog(File file){
        new AlertDialog.Builder(context)
                .setTitle("작업 내역 삭제")
                .setMessage("해당 작업 내역을 삭제하시겠습니까?")
                .setNegativeButton("취소", null)
                .setPositiveButton("삭제", (dialog, which) -> {
                if (HistoryManager.deleteHistoryImage(file)){
                    Toast.makeText(context, "삭제되었습니다.", Toast.LENGTH_SHORT).show();}
                else{
                    Toast.makeText(context, "삭제에 실패했습니다.", Toast.LENGTH_SHORT).show();
                }
                }).show();
    }

    //저장된 전체 이미지 개수 반환
    @Override
    public int getItemCount(){
        return files.length;
    }

    //최근 작업 이미지 목록 갱신
    public void updateFiles(File[] newFiles){
        this.files = newFiles;
        notifyDataSetChanged();
    }

    //아이템의 이미지 및 텍스트 뷰를 보관하여 재사용
    public static class ViewHolder extends RecyclerView.ViewHolder{
        ImageView imageView;
        TextView fileName;
        TextView date;
        TextView menuButton;

        public ViewHolder(@NonNull View itemView){
            super(itemView);

            imageView = itemView.findViewById(R.id.historyImage);
            fileName = itemView.findViewById(R.id.historyFileName);
            date = itemView.findViewById(R.id.historyDate);
            menuButton = itemView.findViewById(R.id.historyMenu);
        }
    }
}
