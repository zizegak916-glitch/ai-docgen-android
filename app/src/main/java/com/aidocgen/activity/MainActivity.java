package com.aidocgen.activity;

import android.Manifest;
import android.animation.ObjectAnimator;
import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.*;
import androidx.appcompat.app.AppCompatActivity;
import androidx.cardview.widget.CardView;
import androidx.core.app.ActivityCompat;

import com.aidocgen.R;
import com.aidocgen.api.DocGenClient;
import com.aidocgen.service.FloatingService;
import com.aidocgen.util.AnalysisResult;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.progressindicator.LinearProgressIndicator;

/**
 * 主界面 v2
 *
 * UX改进：
 * - 分区卡片设计，视觉层次清晰
 * - 文件选择后即时反馈（缩放动画+颜色变化）
 * - 分析进度条 + 骨架屏
 * - 结果卡片可展开/收起
 * - 空状态引导
 * - 错误状态内联显示
 */
public class MainActivity extends AppCompatActivity {

    private static final int REQUEST_OVERLAY = 1001;
    private static final int REQUEST_FILE = 1002;
    private static final int REQUEST_PERMISSIONS = 1003;

    // Views
    private Spinner spinnerPlatform;
    private Spinner spinnerFormat;
    private EditText editApiUrl;
    private MaterialCardView cardFile;
    private TextView tvSelectedFile;
    private TextView tvSelectedHint;
    private View fileIcon;
    private TextView tvStatus;
    private LinearProgressIndicator progressBar;
    private MaterialButton btnStart;
    private MaterialButton btnFloating;
    private LinearLayout resultSection;
    private TextView tvResult;
    private View emptyState;
    private View errorBox;
    private TextView tvError;

    // State
    private String selectedPath = null;
    private String selectedFileType = "zip";
    private String selectedFileName = null;
    private DocGenClient client;
    private SharedPreferences prefs;
    private boolean isAnalyzing = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        prefs = getSharedPreferences("aidocgen", MODE_PRIVATE);
        client = new DocGenClient();

        initViews();
        setupSpinners();
        loadSettings();
        handleIntent(getIntent());
        requestPermissions();

        // 入场动画
        playEntryAnimation();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        handleIntent(intent);
    }

    // ============================================================
    // 初始化
    // ============================================================

    private void initViews() {
        spinnerPlatform = findViewById(R.id.spinner_platform);
        spinnerFormat = findViewById(R.id.spinner_format);
        editApiUrl = findViewById(R.id.edit_api_url);
        cardFile = findViewById(R.id.card_file);
        tvSelectedFile = findViewById(R.id.tv_selected_file);
        tvSelectedHint = findViewById(R.id.tv_selected_hint);
        fileIcon = findViewById(R.id.file_icon);
        tvStatus = findViewById(R.id.tv_status);
        progressBar = findViewById(R.id.progress_bar);
        btnStart = findViewById(R.id.btn_start);
        btnFloating = findViewById(R.id.btn_floating);
        resultSection = findViewById(R.id.result_section);
        tvResult = findViewById(R.id.tv_result);
        emptyState = findViewById(R.id.empty_state);
        errorBox = findViewById(R.id.error_box);
        tvError = findViewById(R.id.tv_error);

        // 文件类型选择
        RadioGroup rgFileType = findViewById(R.id.rg_file_type);
        rgFileType.setOnCheckedChangeListener((group, checkedId) -> {
            if (checkedId == R.id.rb_zip) selectedFileType = "zip";
            else if (checkedId == R.id.rb_folder) selectedFileType = "folder";
            else selectedFileType = "single";
        });

        // 文件选择卡片点击
        cardFile.setOnClickListener(v -> {
            if (selectedFileType.equals("folder")) {
                pickFolder();
            } else {
                pickFile(selectedFileType.equals("zip") ? "zip" : "any");
            }
        });

        // 选择文件按钮（快捷入口）
        findViewById(R.id.btn_pick_zip).setOnClickListener(v -> pickFile("zip"));
        findViewById(R.id.btn_pick_folder).setOnClickListener(v -> pickFolder());
        findViewById(R.id.btn_pick_single).setOnClickListener(v -> pickFile("any"));

        // 分析按钮
        btnStart.setOnClickListener(v -> startAnalysis());

        // 悬浮窗
        btnFloating.setOnClickListener(v -> toggleFloating());

        // 保存设置
        findViewById(R.id.btn_save_settings).setOnClickListener(v -> saveSettings());
    }

    private void setupSpinners() {
        String[] platforms = {"自动检测", "Chrome 扩展", "Android", "iOS"};
        spinnerPlatform.setAdapter(new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_item, platforms));

        String[] formats = {"Markdown", "HTML", "两者都要"};
        spinnerFormat.setAdapter(new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_item, formats));
    }

    // ============================================================
    // 入场动画
    // ============================================================

    private void playEntryAnimation() {
        View[] cards = {
                findViewById(R.id.card_file_type),
                cardFile,
                findViewById(R.id.card_params),
                btnStart,
                btnFloating
        };

        for (int i = 0; i < cards.length; i++) {
            View card = cards[i];
            if (card == null) continue;
            card.setAlpha(0f);
            card.setTranslationY(40f);
            card.animate()
                    .alpha(1f)
                    .translationY(0f)
                    .setStartDelay(i * 80L)
                    .setDuration(350)
                    .setInterpolator(new DecelerateInterpolator(1.5f))
                    .start();
        }
    }

    // ============================================================
    // 文件选择
    // ============================================================

    private void pickFile(String type) {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("zip".equals(type) ? "application/zip" : "*/*");
        startActivityForResult(intent, REQUEST_FILE);
    }

    private void pickFolder() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        startActivityForResult(intent, REQUEST_FILE);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQUEST_FILE && resultCode == Activity.RESULT_OK && data != null) {
            Uri uri = data.getData();
            if (uri != null) {
                selectedPath = uri.getPath();
                selectedFileName = getFileName(uri);
                updateFileCard();
            }
        }
    }

    /**
     * 更新文件选择卡片状态
     */
    private void updateFileCard() {
        if (selectedPath != null) {
            // 已选择文件
            tvSelectedFile.setText(selectedFileName);
            tvSelectedFile.setTextColor(getResources().getColor(R.color.green));
            tvSelectedHint.setText("点击重新选择");
            tvSelectedHint.setTextColor(getResources().getColor(R.color.muted));

            // 更新图标
            if (fileIcon instanceof TextView) {
                ((TextView) fileIcon).setText("✅");
            }

            // 卡片高亮动画
            cardFile.setStrokeColor(getResources().getColor(R.color.green));
            cardFile.animate().scaleX(1.02f).scaleY(1.02f).setDuration(200)
                    .withEndAction(() -> cardFile.animate().scaleX(1f).scaleY(1f).setDuration(150).start())
                    .start();

            // 启用分析按钮
            btnStart.setEnabled(true);
            btnStart.setAlpha(1f);

            // 隐藏空状态
            if (emptyState != null) emptyState.setVisibility(View.GONE);
        }
    }

    private String getFileName(Uri uri) {
        String name = "未知文件";
        try (android.database.Cursor cursor = getContentResolver().query(uri, null, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                int idx = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME);
                if (idx >= 0) name = cursor.getString(idx);
            }
        } catch (Exception ignored) {}
        return name;
    }

    // ============================================================
    // 分析
    // ============================================================

    private void startAnalysis() {
        if (selectedPath == null || isAnalyzing) return;

        String apiUrl = editApiUrl.getText().toString().trim();
        if (apiUrl.isEmpty()) {
            showError("请先配置API地址");
            return;
        }

        isAnalyzing = true;
        showProgress(true);
        hideError();
        resultSection.setVisibility(View.GONE);

        tvStatus.setText("正在上传并分析...");
        tvStatus.setTextColor(getResources().getColor(R.color.muted));

        String platform = getPlatformKey(spinnerPlatform.getSelectedItemPosition());
        String format = getFormatKey(spinnerFormat.getSelectedItemPosition());

        client.analyze(apiUrl, selectedPath, platform, format, new DocGenClient.Callback() {
            @Override
            public void onSuccess(AnalysisResult result) {
                runOnUiThread(() -> {
                    isAnalyzing = false;
                    showProgress(false);
                    tvStatus.setText("✅ 分析完成");
                    tvStatus.setTextColor(getResources().getColor(R.color.green));
                    showResult(result);
                });
            }

            @Override
            public void onError(String error) {
                runOnUiThread(() -> {
                    isAnalyzing = false;
                    showProgress(false);
                    tvStatus.setText("分析失败");
                    tvStatus.setTextColor(getResources().getColor(R.color.red));
                    showError(error);
                });
            }
        });
    }

    private void showProgress(boolean show) {
        progressBar.setVisibility(show ? View.VISIBLE : View.GONE);
        btnStart.setEnabled(!show && selectedPath != null);
        btnStart.setText(show ? "分析中..." : "🚀 开始分析");
    }

    private void showResult(AnalysisResult result) {
        resultSection.setVisibility(View.VISIBLE);
        emptyState.setVisibility(View.GONE);

        StringBuilder sb = new StringBuilder();
        sb.append("平台: ").append(result.getPlatform()).append("\n");
        sb.append("文档: ").append(result.getMarkdown().length()).append(" 字符\n\n");

        // 分析摘要
        if (result.getAnalysis() != null) {
            String analysis = result.getAnalysis();
            if (analysis.length() > 300) analysis = analysis.substring(0, 300) + "...";
            sb.append(analysis);
        }

        tvResult.setText(sb.toString());

        // 展开动画
        resultSection.setAlpha(0f);
        resultSection.setTranslationY(20f);
        resultSection.animate()
                .alpha(1f).translationY(0f)
                .setDuration(300)
                .setInterpolator(new DecelerateInterpolator())
                .start();

        // 查看完整文档
        findViewById(R.id.btn_view_full).setOnClickListener(v -> {
            Intent intent = new Intent(this, DocPreviewActivity.class);
            intent.putExtra("markdown", result.getMarkdown());
            intent.putExtra("html", result.getHtmlDoc());
            intent.putExtra("platform", result.getPlatform());
            startActivity(intent);
            overridePendingTransition(R.anim.slide_in_right, R.anim.slide_out_left);
        });
    }

    // ============================================================
    // 错误处理
    // ============================================================

    private void showError(String msg) {
        errorBox.setVisibility(View.VISIBLE);
        tvError.setText(msg);
        errorBox.setAlpha(0f);
        errorBox.animate().alpha(1f).setDuration(200).start();
    }

    private void hideError() {
        errorBox.setVisibility(View.GONE);
    }

    // ============================================================
    // 悬浮窗
    // ============================================================

    private void toggleFloating() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(this)) {
            Intent intent = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + getPackageName()));
            startActivityForResult(intent, REQUEST_OVERLAY);
            Toast.makeText(this, "请授予悬浮窗权限", Toast.LENGTH_LONG).show();
            return;
        }

        Intent serviceIntent = new Intent(this, FloatingService.class);
        startForegroundService(serviceIntent);

        // 按钮反馈
        btnFloating.setText("🫧 悬浮窗已开启");
        btnFloating.setEnabled(false);
        Toast.makeText(this, "✅ 悬浮窗已开启 — 图标在屏幕右侧", Toast.LENGTH_SHORT).show();
    }

    // ============================================================
    // 权限
    // ============================================================

    private void requestPermissions() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ActivityCompat.requestPermissions(this, new String[]{
                    Manifest.permission.READ_MEDIA_IMAGES,
                    Manifest.permission.POST_NOTIFICATIONS
            }, REQUEST_PERMISSIONS);
        } else {
            ActivityCompat.requestPermissions(this, new String[]{
                    Manifest.permission.READ_EXTERNAL_STORAGE,
                    Manifest.permission.WRITE_EXTERNAL_STORAGE
            }, REQUEST_PERMISSIONS);
        }
    }

    // ============================================================
    // 设置
    // ============================================================

    private void saveSettings() {
        prefs.edit()
                .putString("api_url", editApiUrl.getText().toString())
                .putInt("platform", spinnerPlatform.getSelectedItemPosition())
                .putInt("format", spinnerFormat.getSelectedItemPosition())
                .apply();
        Toast.makeText(this, "✅ 设置已保存", Toast.LENGTH_SHORT).show();
    }

    private void loadSettings() {
        editApiUrl.setText(prefs.getString("api_url", ""));
        spinnerPlatform.setSelection(prefs.getInt("platform", 0));
        spinnerFormat.setSelection(prefs.getInt("format", 0));
    }

    // ============================================================
    // Intent处理
    // ============================================================

    private void handleIntent(Intent intent) {
        if (intent == null) return;
        String action = intent.getStringExtra("action");
        if ("pick_file".equals(action)) {
            new Handler(Looper.getMainLooper()).postDelayed(() -> pickFile("zip"), 300);
        }
    }

    // ============================================================
    // 工具
    // ============================================================

    private String getPlatformKey(int pos) {
        switch (pos) {
            case 1: return "chrome";
            case 2: return "android";
            case 3: return "ios";
            default: return "auto";
        }
    }

    private String getFormatKey(int pos) {
        switch (pos) {
            case 0: return "md";
            case 1: return "html";
            default: return "both";
        }
    }
}
