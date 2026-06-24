package com.aidocgen.service;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.graphics.PixelFormat;
import android.os.Build;
import android.os.IBinder;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.ImageView;

import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;

import com.aidocgen.R;
import com.aidocgen.activity.MainActivity;

/**
 * 悬浮窗服务
 * 显示一个可拖拽的悬浮图标，点击后展开功能面板
 */
public class FloatingService extends Service {

    private static final String CHANNEL_ID = "ai_docgen_overlay";
    private static final int NOTIFICATION_ID = 1001;

    private WindowManager windowManager;
    private View floatingView;
    private View panelView;
    private WindowManager.LayoutParams floatingParams;
    private WindowManager.LayoutParams panelParams;
    private boolean isPanelOpen = false;

    @Override
    public void onCreate() {
        super.onCreate();
        windowManager = (WindowManager) getSystemService(WINDOW_SERVICE);
        createNotificationChannel();
        startForeground(NOTIFICATION_ID, buildNotification());
        createFloatingIcon();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        return START_STICKY;
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        if (floatingView != null) {
            windowManager.removeView(floatingView);
        }
        if (panelView != null && panelView.isAttachedToWindow()) {
            windowManager.removeView(panelView);
        }
    }

    /**
     * 创建悬浮图标（可拖拽）
     */
    private void createFloatingIcon() {
        floatingView = LayoutInflater.from(this).inflate(R.layout.floating_icon, null);

        int type = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                : WindowManager.LayoutParams.TYPE_PHONE;

        DisplayMetrics dm = getResources().getDisplayMetrics();
        int screenWidth = dm.widthPixels;

        floatingParams = new WindowManager.LayoutParams(
                dpToPx(56), dpToPx(56),
                type,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT
        );
        floatingParams.gravity = Gravity.TOP | Gravity.START;
        floatingParams.x = screenWidth - dpToPx(70);
        floatingParams.y = dpToPx(200);

        // 拖拽逻辑
        final float[] touchX = new float[2];
        final float[] lastX = new float[1];
        final float[] lastY = new float[1];

        floatingView.setOnTouchListener((v, event) -> {
            switch (event.getAction()) {
                case MotionEvent.ACTION_DOWN:
                    touchX[0] = event.getRawX();
                    touchX[1] = event.getRawY();
                    lastX[0] = floatingParams.x;
                    lastY[0] = floatingParams.y;
                    return true;

                case MotionEvent.ACTION_MOVE:
                    floatingParams.x = (int) (lastX[0] + event.getRawX() - touchX[0]);
                    floatingParams.y = (int) (lastY[0] + event.getRawY() - touchX[1]);
                    windowManager.updateViewLayout(floatingView, floatingParams);
                    return true;

                case MotionEvent.ACTION_UP:
                    float dx = Math.abs(event.getRawX() - touchX[0]);
                    float dy = Math.abs(event.getRawY() - touchX[1]);
                    if (dx < 10 && dy < 10) {
                        // 点击 → 展开/收起面板
                        togglePanel();
                    }
                    return true;
            }
            return false;
        });

        windowManager.addView(floatingView, floatingParams);
    }

    /**
     * 展开功能面板
     */
    private void togglePanel() {
        if (isPanelOpen) {
            closePanel();
        } else {
            openPanel();
        }
    }

    private void openPanel() {
        if (panelView == null) {
            panelView = LayoutInflater.from(this).inflate(R.layout.floating_panel, null);

            int type = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                    ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                    : WindowManager.LayoutParams.TYPE_PHONE;

            panelParams = new WindowManager.LayoutParams(
                    dpToPx(280),
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    type,
                    WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
                    PixelFormat.TRANSLUCENT
            );
            panelParams.gravity = Gravity.TOP | Gravity.START;

            // 面板位置：在悬浮图标左边
            panelParams.x = floatingParams.x - dpToPx(230);
            panelParams.y = floatingParams.y;

            // 确保不超出屏幕
            if (panelParams.x < 0) panelParams.x = dpToPx(8);
            if (panelParams.y < 0) panelParams.y = dpToPx(8);

            // 面板按钮点击事件
            setupPanelButtons();
        }

        // 更新位置
        panelParams.x = floatingParams.x - dpToPx(230);
        panelParams.y = floatingParams.y;
        if (panelParams.x < 0) panelParams.x = dpToPx(8);

        windowManager.addView(panelView, panelParams);
        isPanelOpen = true;
    }

    private void closePanel() {
        if (panelView != null && panelView.isAttachedToWindow()) {
            windowManager.removeView(panelView);
            panelView = null;
        }
        isPanelOpen = false;
    }

    /**
     * 面板按钮事件
     */
    private void setupPanelButtons() {
        // 🔍 智能分析 — 打开主界面
        View btnAnalyze = panelView.findViewById(R.id.btn_panel_analyze);
        btnAnalyze.setOnClickListener(v -> {
            closePanel();
            Intent intent = new Intent(this, MainActivity.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            intent.putExtra("action", "analyze");
            startActivity(intent);
        });

        // 📁 选择文件
        View btnFile = panelView.findViewById(R.id.btn_panel_file);
        btnFile.setOnClickListener(v -> {
            closePanel();
            Intent intent = new Intent(this, MainActivity.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            intent.putExtra("action", "pick_file");
            startActivity(intent);
        });

        // ⚙️ 设置
        View btnSettings = panelView.findViewById(R.id.btn_panel_settings);
        btnSettings.setOnClickListener(v -> {
            closePanel();
            Intent intent = new Intent(this, MainActivity.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            intent.putExtra("action", "settings");
            startActivity(intent);
        });

        // ❌ 关闭悬浮窗
        View btnClose = panelView.findViewById(R.id.btn_panel_close);
        btnClose.setOnClickListener(v -> {
            closePanel();
            stopSelf();
        });
    }

    private void createNotificationChannel() {
        NotificationChannel channel = new NotificationChannel(
                CHANNEL_ID,
                "AI DocGen 悬浮窗",
                NotificationManager.IMPORTANCE_LOW
        );
        channel.setDescription("悬浮窗服务通知");
        NotificationManager nm = getSystemService(NotificationManager.class);
        nm.createNotificationChannel(channel);
    }

    private Notification buildNotification() {
        Intent intent = new Intent(this, MainActivity.class);
        PendingIntent pi = PendingIntent.getActivity(this, 0, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        return new NotificationCompat.Builder(this, CHANNEL_ID)
                .setContentTitle("AI DocGen")
                .setContentText("悬浮窗运行中 — 点击悬浮图标开始分析")
                .setSmallIcon(R.drawable.ic_doc)
                .setContentIntent(pi)
                .setOngoing(true)
                .build();
    }

    private int dpToPx(int dp) {
        return (int) (dp * getResources().getDisplayMetrics().density);
    }
}
