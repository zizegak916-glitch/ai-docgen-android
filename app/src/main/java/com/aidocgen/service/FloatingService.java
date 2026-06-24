package com.aidocgen.service;

import android.animation.ValueAnimator;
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
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.view.animation.OvershootInterpolator;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;

import com.aidocgen.R;
import com.aidocgen.activity.MainActivity;

/**
 * 悬浮窗服务 v2
 *
 * 改进：
 * - 弹性开合动画
 * - 触觉反馈（点击/展开）
 * - 面板自动吸附屏幕边缘
 * - 拖拽松手自动归位
 * - 展开时背景微暗（视觉聚焦）
 */
public class FloatingService extends Service {

    private static final String CHANNEL_ID = "ai_docgen_overlay";
    private static final int NOTIFICATION_ID = 1001;

    private WindowManager windowManager;
    private View floatingView;
    private View panelView;
    private View dimView;
    private WindowManager.LayoutParams floatingParams;
    private WindowManager.LayoutParams panelParams;
    private WindowManager.LayoutParams dimParams;
    private boolean isPanelOpen = false;
    private boolean isAnimating = false;
    private Vibrator vibrator;

    // 屏幕尺寸
    private int screenWidth;
    private int screenHeight;

    @Override
    public void onCreate() {
        super.onCreate();
        windowManager = (WindowManager) getSystemService(WINDOW_SERVICE);
        vibrator = (Vibrator) getSystemService(VIBRATOR_SERVICE);

        DisplayMetrics dm = getResources().getDisplayMetrics();
        screenWidth = dm.widthPixels;
        screenHeight = dm.heightPixels;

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
        if (floatingView != null && floatingView.isAttachedToWindow()) {
            windowManager.removeView(floatingView);
        }
        removePanel();
        removeDim();
    }

    // ============================================================
    // 悬浮图标
    // ============================================================

    private void createFloatingIcon() {
        floatingView = LayoutInflater.from(this).inflate(R.layout.floating_icon, null);

        int type = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                : WindowManager.LayoutParams.TYPE_PHONE;

        floatingParams = new WindowManager.LayoutParams(
                dpToPx(56), dpToPx(56),
                type,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT
        );
        floatingParams.gravity = Gravity.TOP | Gravity.START;
        floatingParams.x = screenWidth - dpToPx(70);
        floatingParams.y = dpToPx(200);

        // 拖拽 + 点击
        setupDragAndTap();

        // 入场动画：从右侧滑入 + 弹性
        floatingView.setAlpha(0f);
        floatingView.setScaleX(0.3f);
        floatingView.setScaleY(0.3f);
        windowManager.addView(floatingView, floatingParams);

        floatingView.animate()
                .alpha(1f)
                .scaleX(1f)
                .scaleY(1f)
                .setDuration(400)
                .setInterpolator(new OvershootInterpolator(1.5f))
                .start();
    }

    private void setupDragAndTap() {
        final float[] startX = new float[2];
        final float[] startY = new float[2];
        final float[] lastX = new float[1];
        final float[] lastY = new float[1];
        final boolean[] moved = new boolean[1];

        floatingView.setOnTouchListener((v, event) -> {
            switch (event.getAction()) {
                case MotionEvent.ACTION_DOWN:
                    startX[0] = event.getRawX();
                    startX[1] = event.getRawY();
                    lastX[0] = floatingParams.x;
                    lastY[0] = floatingParams.y;
                    moved[0] = false;

                    // 按下缩放反馈
                    floatingView.animate()
                            .scaleX(0.9f).scaleY(0.9f)
                            .setDuration(100).start();
                    return true;

                case MotionEvent.ACTION_MOVE:
                    float dx = event.getRawX() - startX[0];
                    float dy = event.getRawY() - startX[1];

                    if (Math.abs(dx) > 8 || Math.abs(dy) > 8) {
                        moved[0] = true;
                    }

                    floatingParams.x = (int) (lastX[0] + dx);
                    floatingParams.y = (int) (lastY[0] + dy);
                    windowManager.updateViewLayout(floatingView, floatingParams);
                    return true;

                case MotionEvent.ACTION_UP:
                    // 恢复缩放
                    floatingView.animate()
                            .scaleX(1f).scaleY(1f)
                            .setDuration(150).start();

                    if (!moved[0]) {
                        // 点击 → 触觉反馈 + 展开面板
                        hapticClick();
                        togglePanel();
                    } else {
                        // 拖拽结束 → 自动吸附屏幕边缘
                        snapToEdge();
                    }
                    return true;
            }
            return false;
        });
    }

    /**
     * 拖拽松手后，自动吸附到最近的屏幕边缘
     */
    private void snapToEdge() {
        int currentX = floatingParams.x;
        int iconCenter = currentX + dpToPx(28);

        // 判断吸附到左边还是右边
        int targetX;
        if (iconCenter < screenWidth / 2) {
            targetX = dpToPx(8); // 吸左
        } else {
            targetX = screenWidth - dpToPx(64); // 吸右
        }

        ValueAnimator animator = ValueAnimator.ofInt(currentX, targetX);
        animator.setDuration(200);
        animator.setInterpolator(new android.view.animation.DecelerateInterpolator());
        animator.addUpdateListener(animation -> {
            floatingParams.x = (int) animation.getAnimatedValue();
            try {
                windowManager.updateViewLayout(floatingView, floatingParams);
            } catch (Exception ignored) {}
        });
        animator.start();
    }

    // ============================================================
    // 功能面板
    // ============================================================

    private void togglePanel() {
        if (isAnimating) return;
        if (isPanelOpen) {
            closePanel();
        } else {
            openPanel();
        }
    }

    private void openPanel() {
        isAnimating = true;

        // 背景变暗
        addDim();

        // 创建面板
        panelView = LayoutInflater.from(this).inflate(R.layout.floating_panel, null);

        int type = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                : WindowManager.LayoutParams.TYPE_PHONE;

        panelParams = new WindowManager.LayoutParams(
                dpToPx(260),
                WindowManager.LayoutParams.WRAP_CONTENT,
                type,
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
                PixelFormat.TRANSLUCENT
        );
        panelParams.gravity = Gravity.TOP | Gravity.START;

        // 面板位置：在图标旁边，确保不超出屏幕
        int panelX = floatingParams.x - dpToPx(210);
        if (panelX < dpToPx(8)) panelX = dpToPx(8);
        if (panelX + dpToPx(260) > screenWidth) panelX = screenWidth - dpToPx(268);

        int panelY = floatingParams.y - dpToPx(20);
        if (panelY < dpToPx(80)) panelY = dpToPx(80); // 避开状态栏
        if (panelY + dpToPx(280) > screenHeight) panelY = screenHeight - dpToPx(288);

        panelParams.x = panelX;
        panelParams.y = panelY;

        // 入场动画：从0缩放 + 淡入
        panelView.setAlpha(0f);
        panelView.setScaleX(0.6f);
        panelView.setScaleY(0.6f);
        panelView.setPivotX(dpToPx(floatingParams.x > screenWidth / 2 ? 260 : 0));
        panelView.setPivotY(0);

        setupPanelButtons();
        windowManager.addView(panelView, panelParams);

        panelView.animate()
                .alpha(1f)
                .scaleX(1f)
                .scaleY(1f)
                .setDuration(250)
                .setInterpolator(new OvershootInterpolator(1.2f))
                .withEndAction(() -> isAnimating = false)
                .start();

        isPanelOpen = true;
    }

    private void closePanel() {
        isAnimating = true;

        if (panelView != null) {
            panelView.animate()
                    .alpha(0f)
                    .scaleX(0.7f)
                    .scaleY(0.7f)
                    .setDuration(180)
                    .withEndAction(() -> {
                        removePanel();
                        isAnimating = false;
                    })
                    .start();
        }

        removeDim();
        isPanelOpen = false;
    }

    private void removePanel() {
        if (panelView != null && panelView.isAttachedToWindow()) {
            try { windowManager.removeView(panelView); } catch (Exception ignored) {}
        }
        panelView = null;
    }

    private void addDim() {
        if (dimView != null) return;

        dimView = new View(this);
        dimView.setBackgroundColor(0x30000000); // 半透明黑

        int type = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                : WindowManager.LayoutParams.TYPE_PHONE;

        dimParams = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                type,
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
                PixelFormat.TRANSLUCENT
        );

        dimView.setAlpha(0f);
        windowManager.addView(dimView, dimParams);
        dimView.animate().alpha(1f).setDuration(200).start();
    }

    private void removeDim() {
        if (dimView != null) {
            dimView.animate().alpha(0f).setDuration(150).withEndAction(() -> {
                if (dimView != null && dimView.isAttachedToWindow()) {
                    try { windowManager.removeView(dimView); } catch (Exception ignored) {}
                }
                dimView = null;
            }).start();
        }
    }

    // ============================================================
    // 面板按钮
    // ============================================================

    private void setupPanelButtons() {
        // 🔍 智能分析
        setupPanelButton(R.id.btn_panel_analyze, () -> {
            closePanel();
            launchMain("analyze");
        });

        // 📁 选择文件
        setupPanelButton(R.id.btn_panel_file, () -> {
            closePanel();
            launchMain("pick_file");
        });

        // ⚙️ 设置
        setupPanelButton(R.id.btn_panel_settings, () -> {
            closePanel();
            launchMain("settings");
        });

        // ❌ 关闭悬浮窗
        setupPanelButton(R.id.btn_panel_close, () -> {
            hapticClick();
            closePanel();
            stopSelf();
        });
    }

    private void setupPanelButton(int id, Runnable action) {
        View btn = panelView.findViewById(id);
        if (btn == null) return;
        btn.setOnClickListener(v -> {
            hapticClick();
            action.run();
        });

        // 按下缩放反馈
        btn.setOnTouchListener((v, event) -> {
            switch (event.getAction()) {
                case MotionEvent.ACTION_DOWN:
                    v.animate().scaleX(0.95f).scaleY(0.95f).setDuration(80).start();
                    break;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    v.animate().scaleX(1f).scaleY(1f).setDuration(120).start();
                    break;
            }
            return false; // 让onClick也能触发
        });
    }

    private void launchMain(String action) {
        Intent intent = new Intent(this, MainActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        intent.putExtra("action", action);
        startActivity(intent);
    }

    // ============================================================
    // 工具方法
    // ============================================================

    private void hapticClick() {
        if (vibrator == null) return;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vibrator.vibrate(VibrationEffect.createOneShot(20, VibrationEffect.DEFAULT_AMPLITUDE));
        } else {
            vibrator.vibrate(20);
        }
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
                .setContentText("悬浮窗运行中 — 点击图标开始分析")
                .setSmallIcon(R.drawable.ic_doc)
                .setContentIntent(pi)
                .setOngoing(true)
                .build();
    }

    private int dpToPx(int dp) {
        return (int) (dp * getResources().getDisplayMetrics().density);
    }
}
