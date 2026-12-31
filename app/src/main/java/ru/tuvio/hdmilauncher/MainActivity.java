package ru.tuvio.hdmilauncher;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.media.tv.TvContract;
import android.media.tv.TvInputManager;
import android.media.tv.TvView;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextClock;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class MainActivity extends Activity {
    private static final String HDMI1_INPUT_ID = "com.mediatek.tvinput/.hdmi.HDMIInputService/HW4";
    private static final String PREFS_NAME = "launcher_prefs";
    private static final String KEY_APP_ORDER = "app_order";

    private TvView tvView;
    private LinearLayout menuOverlay;
    private TextView statusText;
    private GridLayout appsGrid;
    private LinearLayout hdmiCard;
    private boolean menuVisible = false;
    private String movingPackage = null;
    private final List<AppItem> apps = new ArrayList<>();

    private static class AppItem {
        final String packageName;
        final String label;
        final Drawable icon;

        AppItem(String packageName, String label, Drawable icon) {
            this.packageName = packageName;
            this.label = label;
            this.icon = icon;
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setFormat(PixelFormat.TRANSPARENT);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.TRANSPARENT);

        tvView = new TvView(this);
        tvView.setCallback(new TvView.TvInputCallback() {
            @Override
            public void onConnectionFailed(String inputId) {
                runOnUiThread(() -> showMenu("HDMI 1: нет подключения"));
            }

            @Override
            public void onDisconnected(String inputId) {
                runOnUiThread(() -> showMenu("HDMI 1 отключён"));
            }

            @Override
            public void onVideoUnavailable(String inputId, int reason) {
                if (reason == TvInputManager.VIDEO_UNAVAILABLE_REASON_WEAK_SIGNAL) {
                    runOnUiThread(() -> showMenu("Нет сигнала на HDMI 1 (приставка спит?)"));
                }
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
        menuOverlay.setBackgroundColor(Color.argb(232, 14, 17, 23));
        menuOverlay.setPadding(56, 36, 56, 36);
        menuOverlay.setVisibility(View.GONE);

        // Top bar: status + Wi-Fi + Settings + Clock
        LinearLayout topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setPadding(0, 0, 0, 24);

        statusText = new TextView(this);
        statusText.setTextColor(Color.WHITE);
        statusText.setTextSize(22);
        statusText.setTypeface(null, Typeface.BOLD);
        LinearLayout.LayoutParams statusLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        topBar.addView(statusText, statusLp);

        LinearLayout wifiBtn = makePillButton("Wi-Fi", v -> openSettings(Settings.ACTION_WIFI_SETTINGS));
        LinearLayout settingsBtn = makePillButton("Настройки", v -> openSettings(Settings.ACTION_SETTINGS));

        TextClock clock = new TextClock(this);
        clock.setFormat24Hour("HH:mm");
        clock.setFormat12Hour("HH:mm");
        clock.setTextColor(Color.WHITE);
        clock.setTextSize(24);
        clock.setTypeface(null, Typeface.BOLD);
        clock.setPadding(24, 0, 0, 0);

        topBar.addView(wifiBtn);
        topBar.addView(settingsBtn);
        topBar.addView(clock);
        menuOverlay.addView(topBar);

        // Scrollable content
        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);

        // HDMI 1 hero card
        hdmiCard = makeHdmiCard();
        content.addView(hdmiCard);

        TextView appsHeader = new TextView(this);
        appsHeader.setText("Приложения (удерживайте ОК, чтобы переместить)");
        appsHeader.setTextColor(Color.argb(180, 255, 255, 255));
        appsHeader.setTextSize(15);
        appsHeader.setPadding(4, 24, 0, 12);
        content.addView(appsHeader);

        appsGrid = new GridLayout(this);
        appsGrid.setColumnCount(5);
        content.addView(appsGrid);

        scroll.addView(content);
        menuOverlay.addView(scroll, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.MATCH_PARENT
        ));

        root.addView(menuOverlay, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
        ));

        setContentView(root);
        loadApps();
        renderApps();
    }

    private LinearLayout makePillButton(String label, View.OnClickListener listener) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.HORIZONTAL);
        box.setGravity(Gravity.CENTER);
        box.setFocusable(true);
        box.setFocusableInTouchMode(true);
        box.setPadding(24, 12, 24, 12);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        lp.setMargins(10, 0, 10, 0);
        box.setLayoutParams(lp);

        TextView tv = new TextView(this);
        tv.setText(label);
        tv.setTextColor(Color.WHITE);
        tv.setTextSize(16);
        box.addView(tv);

        applyCardBackground(box, false, false);
        box.setOnFocusChangeListener((v, hasFocus) -> {
            applyCardBackground(box, hasFocus, false);
            v.animate().scaleX(hasFocus ? 1.06f : 1f).scaleY(hasFocus ? 1.06f : 1f).setDuration(120).start();
        });
        box.setOnClickListener(listener);
        return box;
    }

    private LinearLayout makeHdmiCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setFocusable(true);
        card.setFocusableInTouchMode(true);
        card.setPadding(32, 24, 32, 24);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        lp.setMargins(4, 4, 4, 4);
        card.setLayoutParams(lp);

        TextView title = new TextView(this);
        title.setText("▶  HDMI 1  —  Приставка RockTek GX1");
        title.setTextColor(Color.WHITE);
        title.setTextSize(20);
        title.setTypeface(null, Typeface.BOLD);
        card.addView(title);

        applyCardBackground(card, false, false);
        card.setOnFocusChangeListener((v, hasFocus) -> {
            applyCardBackground(card, hasFocus, false);
            v.animate().scaleX(hasFocus ? 1.02f : 1f).scaleY(hasFocus ? 1.02f : 1f).setDuration(120).start();
        });
        card.setOnClickListener(v -> {
            hideMenu();
            tuneHdmi1();
        });
        return card;
    }

    private void applyCardBackground(View view, boolean focused, boolean moving) {
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(18f);
        if (moving) {
            bg.setColor(Color.argb(230, 42, 92, 168));
            bg.setStroke(4, Color.rgb(100, 200, 255));
        } else if (focused) {
            bg.setColor(Color.argb(230, 45, 56, 74));
            bg.setStroke(3, Color.WHITE);
        } else {
            bg.setColor(Color.argb(170, 28, 34, 46));
            bg.setStroke(1, Color.argb(60, 255, 255, 255));
        }
        view.setBackground(bg);
    }

    private void loadApps() {
        apps.clear();
        PackageManager pm = getPackageManager();
        Map<String, AppItem> found = new HashMap<>();

        Intent leanback = new Intent(Intent.ACTION_MAIN);
        leanback.addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER);
        for (ResolveInfo ri : pm.queryIntentActivities(leanback, 0)) {
            String pkg = ri.activityInfo.packageName;
            if (!pkg.equals(getPackageName()) && !found.containsKey(pkg)) {
                found.put(pkg, new AppItem(pkg, ri.loadLabel(pm).toString(), ri.loadIcon(pm)));
            }
        }

        Intent launcher = new Intent(Intent.ACTION_MAIN);
        launcher.addCategory(Intent.CATEGORY_LAUNCHER);
        for (ResolveInfo ri : pm.queryIntentActivities(launcher, 0)) {
            String pkg = ri.activityInfo.packageName;
            if (!pkg.equals(getPackageName()) && !found.containsKey(pkg)) {
                found.put(pkg, new AppItem(pkg, ri.loadLabel(pm).toString(), ri.loadIcon(pm)));
            }
        }

        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        String savedOrder = prefs.getString(KEY_APP_ORDER, "");
        if (!savedOrder.isEmpty()) {
            for (String pkg : savedOrder.split(",")) {
                AppItem item = found.remove(pkg);
                if (item != null) {
                    apps.add(item);
                }
            }
        }

        List<AppItem> remaining = new ArrayList<>(found.values());
        Collections.sort(remaining, (a, b) -> a.label.compareToIgnoreCase(b.label));
        apps.addAll(remaining);
    }

    private void saveAppOrder() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < apps.size(); i++) {
            if (i > 0) sb.append(",");
            sb.append(apps.get(i).packageName);
        }
        getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                .edit()
                .putString(KEY_APP_ORDER, sb.toString())
                .apply();
    }

    private void renderApps() {
        appsGrid.removeAllViews();
        int cardWidth = (getResources().getDisplayMetrics().widthPixels - 140) / 5;
        if (cardWidth < 180) cardWidth = 180;

        for (int i = 0; i < apps.size(); i++) {
            final int index = i;
            final AppItem item = apps.get(i);
            final boolean isMoving = item.packageName.equals(movingPackage);

            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setGravity(Gravity.CENTER);
            card.setFocusable(true);
            card.setFocusableInTouchMode(true);
            card.setPadding(16, 18, 16, 18);

            GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
            lp.width = cardWidth - 16;
            lp.height = LinearLayout.LayoutParams.WRAP_CONTENT;
            lp.setMargins(8, 8, 8, 8);
            card.setLayoutParams(lp);

            ImageView iconView = new ImageView(this);
            iconView.setImageDrawable(item.icon);
            LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(72, 72);
            iconLp.setMargins(0, 0, 0, 10);
            card.addView(iconView, iconLp);

            TextView labelView = new TextView(this);
            labelView.setText(isMoving ? "◀ " + item.label + " ▶" : item.label);
            labelView.setTextColor(Color.WHITE);
            labelView.setTextSize(14);
            labelView.setGravity(Gravity.CENTER);
            labelView.setMaxLines(1);
            labelView.setEllipsize(TextUtils.TruncateAt.END);
            card.addView(labelView);

            applyCardBackground(card, isMoving, isMoving);
            card.setOnFocusChangeListener((v, hasFocus) -> {
                applyCardBackground(card, hasFocus, item.packageName.equals(movingPackage));
                v.animate().scaleX(hasFocus ? 1.06f : 1f).scaleY(hasFocus ? 1.06f : 1f).setDuration(120).start();
            });

            card.setOnClickListener(v -> {
                if (movingPackage != null) {
                    movingPackage = null;
                    saveAppOrder();
                    renderApps();
                    return;
                }
                launchApp(item.packageName);
            });

            card.setOnLongClickListener(v -> {
                movingPackage = item.packageName;
                statusText.setText("Перемещение: стрелками двигайте, ОК — сохранить");
                renderApps();
                if (index < appsGrid.getChildCount()) {
                    appsGrid.getChildAt(index).requestFocus();
                }
                return true;
            });

            card.setOnKeyListener((v, keyCode, event) -> {
                if (event.getAction() == KeyEvent.ACTION_DOWN && item.packageName.equals(movingPackage)) {
                    int target = -1;
                    if (keyCode == KeyEvent.KEYCODE_DPAD_LEFT && index > 0) target = index - 1;
                    else if (keyCode == KeyEvent.KEYCODE_DPAD_RIGHT && index < apps.size() - 1) target = index + 1;
                    else if (keyCode == KeyEvent.KEYCODE_DPAD_UP && index >= 5) target = index - 5;
                    else if (keyCode == KeyEvent.KEYCODE_DPAD_DOWN && index + 5 < apps.size()) target = index + 5;

                    if (target != -1) {
                        Collections.swap(apps, index, target);
                        saveAppOrder();
                        renderApps();
                        appsGrid.getChildAt(target).requestFocus();
                        return true;
                    }
                }
                return false;
            });

            appsGrid.addView(card);
        }
    }

    private void launchApp(String packageName) {
        try {
            PackageManager pm = getPackageManager();
            Intent intent = pm.getLeanbackLaunchIntentForPackage(packageName);
            if (intent == null) {
                intent = pm.getLaunchIntentForPackage(packageName);
            }
            if (intent != null) {
                startActivity(intent);
            }
        } catch (Exception ignored) {
        }
    }

    private void openSettings(String action) {
        try {
            startActivity(new Intent(action));
        } catch (Exception e) {
            try {
                startActivity(new Intent(Settings.ACTION_SETTINGS));
            } catch (Exception ignored) {
            }
        }
    }

    private void tuneHdmi1() {
        try {
            tvView.reset();
            Uri uri = TvContract.buildChannelUriForPassthroughInput(HDMI1_INPUT_ID);
            tvView.tune(HDMI1_INPUT_ID, uri);
        } catch (Exception e) {
            showMenu("Не удалось открыть HDMI 1");
        }
    }

    private void showMenu(String status) {
        menuVisible = true;
        statusText.setText(status);
        menuOverlay.setVisibility(View.VISIBLE);
        hdmiCard.requestFocus();
    }

    private void hideMenu() {
        movingPackage = null;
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
            if (movingPackage != null) {
                movingPackage = null;
                statusText.setText("HDMI 1 Launcher");
                saveAppOrder();
                renderApps();
                return true;
            }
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
