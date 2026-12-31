package ru.tuvio.hdmilauncher;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.media.tv.TvContract;
import android.media.tv.TvView;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

public class MainActivity extends Activity {
    private static final String HDMI1_INPUT_ID = "com.mediatek.tvinput/.hdmi.HDMIInputService/HW4";

    private TvView tvView;
    private LinearLayout menuOverlay;
    private TextView statusText;
    private boolean menuVisible = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);

        tvView = new TvView(this);
        tvView.setCallback(new TvView.TvInputCallback() {
            @Override
            public void onConnectionFailed(String inputId) {
                runOnUiThread(() -> showMenu("Ошибка подключения к HDMI 1"));
            }

            @Override
            public void onDisconnected(String inputId) {
                runOnUiThread(() -> showMenu("HDMI 1 отключён"));
            }

            @Override
            public void onVideoAvailable(String inputId) {
                runOnUiThread(() -> {
                    if (!menuVisible) {
                        menuOverlay.setVisibility(View.GONE);
                    }
                });
            }
        });
        root.addView(tvView, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
        ));

        menuOverlay = new LinearLayout(this);
        menuOverlay.setOrientation(LinearLayout.VERTICAL);
        menuOverlay.setGravity(Gravity.CENTER);
        menuOverlay.setBackgroundColor(Color.argb(210, 15, 18, 24));
        menuOverlay.setPadding(64, 48, 64, 48);
        menuOverlay.setVisibility(View.GONE);

        statusText = new TextView(this);
        statusText.setTextColor(Color.WHITE);
        statusText.setTextSize(22);
        statusText.setGravity(Gravity.CENTER);
        statusText.setPadding(0, 0, 0, 32);
        menuOverlay.addView(statusText);

        Button btnHdmi = makeButton("Включить HDMI 1", v -> {
            hideMenu();
            tuneHdmi1();
        });
        Button btnSettings = makeButton("Настройки ТВ", v -> {
            try {
                startActivity(new Intent(Settings.ACTION_SETTINGS));
            } catch (Exception ignored) {
            }
        });
        Button btnHide = makeButton("Скрыть меню", v -> hideMenu());

        menuOverlay.addView(btnHdmi);
        menuOverlay.addView(btnSettings);
        menuOverlay.addView(btnHide);

        root.addView(menuOverlay, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
        ));

        setContentView(root);
    }

    private Button makeButton(String text, View.OnClickListener listener) {
        Button btn = new Button(this);
        btn.setText(text);
        btn.setTextSize(18);
        btn.setFocusable(true);
        btn.setFocusableInTouchMode(true);
        btn.setOnClickListener(listener);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(420, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 12, 0, 12);
        btn.setLayoutParams(lp);
        return btn;
    }

    private void tuneHdmi1() {
        try {
            tvView.reset();
            Uri uri = TvContract.buildChannelUriForPassthroughInput(HDMI1_INPUT_ID);
            tvView.tune(HDMI1_INPUT_ID, uri);
        } catch (Exception e) {
            showMenu("Не удалось открыть HDMI 1: " + e.getMessage());
        }
    }

    private void showMenu(String status) {
        menuVisible = true;
        statusText.setText(status);
        menuOverlay.setVisibility(View.VISIBLE);
        menuOverlay.requestFocus();
    }

    private void hideMenu() {
        menuVisible = false;
        menuOverlay.setVisibility(View.GONE);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!menuVisible) {
            tuneHdmi1();
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        try {
            tvView.reset();
        } catch (Exception ignored) {
        }
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_BACK || keyCode == KeyEvent.KEYCODE_MENU) {
            if (menuVisible) {
                hideMenu();
            } else {
                showMenu("HDMI 1 Launcher");
            }
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }
}
