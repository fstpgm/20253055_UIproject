package com.example.uiproject;

import android.app.Activity;
import android.content.Context;
import android.icu.text.BreakIterator;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;

import yuku.ambilwarna.AmbilWarnaDialog;

public final class EmojiStyleDialog {

    public interface Listener {
        void onApply(String emoji, int bgColor);
    }

    private EmojiStyleDialog() {}

    public static void show(Activity activity, String currentEmoji, int currentBgColor, Listener listener){
        EditText input = new EditText(activity);

        input.setSingleLine(true);
        input.setTextSize(28);
        input.setGravity(Gravity.CENTER);
        input.setHint("키보드에서 이모지를 선택하세요.");
        input.setText(currentEmoji);
        input.selectAll();

        int[] draftColor = {currentBgColor};
        LinearLayout content = new LinearLayout(activity);
        content.setOrientation(LinearLayout.VERTICAL);
        int padding = (int)(20* activity.getResources().getDisplayMetrics().density);
        content.setPadding(padding, padding/2, padding, 0);

        TextView preview = new TextView(activity);

        preview.setGravity(Gravity.CENTER);
        preview.setTextSize(26);
        preview.setPadding(0, padding/2, 0, padding/2);
        preview.setText((input.getText().toString()));
        preview.setBackgroundColor(draftColor[0]);

        content.addView(preview);
        content.addView(input);

        Button colorButton = new Button(activity);
        colorButton.setText("배경색 선택");
        content.addView(colorButton);

        input.addTextChangedListener(new TextWatcher() {
            @Override
            public void afterTextChanged(Editable s) {

            }

            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {

            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                preview.setText(s.toString());
            }
        });

        colorButton.setOnClickListener(v->{
            InputMethodManager keyboard =(InputMethodManager) activity.getSystemService(Context.INPUT_METHOD_SERVICE);
            if (keyboard != null){
                keyboard.hideSoftInputFromWindow(input.getWindowToken(), 0);
            }
            AmbilWarnaDialog picker = new AmbilWarnaDialog(
                    activity, draftColor[0], false, new AmbilWarnaDialog.OnAmbilWarnaListener() {
                @Override
                public void onCancel(AmbilWarnaDialog dialog) {

                }

                @Override
                public void onOk(AmbilWarnaDialog dialog, int color) {
                    draftColor[0] = color | 0xFF000000;

                    preview.setBackgroundColor(draftColor[0]);
                }
            }
            );
            picker.show();
        });
        AlertDialog dialog = new AlertDialog.Builder(activity)
                .setTitle("이모지 가림 설정")
                .setView(content)
                .setPositiveButton("적용", null)
                .setNegativeButton("취소", null)
                .create();
        dialog.show();
        input.requestFocus();

        if (dialog.getWindow() != null){
            dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
        }

        input.post(()-> {
            InputMethodManager keyboard = (InputMethodManager) activity.getSystemService(Context.INPUT_METHOD_SERVICE);
            if (keyboard != null){
                keyboard.showSoftInput(input, InputMethodManager.SHOW_IMPLICIT);
            }
        });

        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String emoji = input.getText().toString().trim();

            if (!isSingleEmoji(emoji)){
                input.setError("이모지 한 개를 입력하세요");
                return;
            }
            listener.onApply(emoji, draftColor[0]);

            dialog.dismiss();
        });
    }

    private static boolean isSingleEmoji(String value){
        if (value.isEmpty() || value.length() > 64)
            return false;

        BreakIterator iterator = BreakIterator.getCharacterInstance();
        iterator.setText(value);
        iterator.first();

        if (iterator.next() != value.length())
            return false;
        for (int i = 0; i< value.length();){
            int cp = value.codePointAt(i);

            if (android.icu.lang.UCharacter.hasBinaryProperty(
                    cp, android.icu.lang.UProperty.EMOJI
            ) && !Character.isDigit(cp) && cp!='#' && cp!= '*'){
                return true;
            }
            if (cp == 0x20E3)
                return true;

            i+= Character.charCount(cp);
        }
        return false;
    }
}
