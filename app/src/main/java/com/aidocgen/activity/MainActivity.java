package com.aidocgen.activity;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.Settings;
import android.view.View;
import android.widget.*;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;

import com.aidocgen.R;
import com.aidocgen.api.DocGenClient;
import com.aidocgen.service.FloatingService;
import com.aidocgen.util.AnalysisResult;

/**
 * 主界面
 * 功能：选择文件/文件夹 → 配置参数 → 分析 → 查看结果
 */
public class MainActivity extends AppCompatActivity {

    private static final int REQUEST_OVERLAY = 1001;
    private static final int REQUEST_FILE = 1002;
    private static final int REQUEST_PERMISSIONS = 1003;

    private Spinner spinnerPlatform;
    private Spinner spinnerFormat;
    private EditText editApiUrl;
    private TextView tvSelectedPath;
    private TextView tvStatus;
    private ProgressBar progressBar;
    private Button btnStart;
    private Button btnFloating;
    private LinearLayout resultSection;
    private TextView tvResult;

    private String selectedPath = null;
    private String selectedFileType = "zip"; // zip / folder / single
    private DocGenClient client;
    private SharedPreferences prefs;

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
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        handleIntent(intent);
    }

    private void initViews() {
        spinnerPlatform = findViewById(R.id.spinner_platform);
        spinnerFormat = findViewById(R.id.spinner_format);
        editApiUrl = findViewById(R.id.edit_api_url);
        tvSelectedPath = findViewById(R.id.tv_selected_path);
        tvStatus = findViewById(R.id.tv_status);
        progressBar = findViewById(R.id.progress_bar);
        btnStart = findViewById(R.id.btn_start);
        btnFloating = findViewById(R.id.btn_floating);
        resultSection = findViewById(R.id.result_section);
        tvResult = findViewById(R.id.tv_result);

        // 选择文件按钮
        findViewById(R.id.btn_pick_zip).setOnClickListener(v -> pickFile("zip"));
        findViewById(R.id.btn_pick_folder).setOnClickListener(v -> pickFolder());
        findViewById(R.id.btn_pick_single).setOnClickListener(v -> pickFile("any"));

        // 文件类型选择
        RadioGroup rgFileType = findViewById(R.id.rg_file_type);
        rgFileType.setOnCheckedChangeListener((group, checkedId) -> {
            if (checkedId == R.id.rb_zip) selectedFileType = "zip";
            else if (checkedId == R.id.rb_folder) selectedFileType = "folder";
            else selectedFileType = "single";
        });

        // 开始分析
        btnStart.setOnClickListener(v -> startAnalysis());

        // 悬浮窗开关
        btnFloating.setOnClickListener(v -> toggleFloating());

        // 保存设置
        findViewById(R.id.btn_save_settings).setOnClickListener(v -> saveSettings());
    }

    private void setupSpinners() {
        // 平台选择
        String[] platforms = {"🔍 自动检测", "🔌 Chrome 扩展", "📱 Android", "🍎 iOS"};
        ArrayAdapter<String> platformAdapter = new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_item, platforms);
        platformAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerPlatform.setAdapter(platformAdapter);

        // 输出格式
        String[] formats = {"📄 Markdown", "🌐 HTML", "📊 两者都要"};
        ArrayAdapter<String> formatAdapter = new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_item, formats);
        formatAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerFormat.setAdapter(formatAdapter);
    }

    private void handleIntent(Intent intent) {
        if (intent == null) return;
        String action = intent.getStringExtra("action");
        if ("pick_file".equals(action)) {
            pickFile("zip");
        } else if ("settings".equals(action)) {
            // 滚动到设置区
            findViewById(R.id.settings_section).postDelayed(() ->
                    findViewById(R.id.settings_section).requestFocus(), 300);
        }
    }

    // ===== 文件选择 =====

    private void pickFile(String type) {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        if ("zip".equals(type)) {
            intent.setType("application/zip");
        } else {
            intent.setType("*/*");
        }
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
                // 获取真实路径
                String path = uri.getPath();
                selectedPath = path;

                // 尝试获取文件名
                String displayName = getFileName(uri);
                tvSelectedPath.setText("已选择: " + displayName);
                tvSelectedPath.setTextColor(getResources().getColor(R.color.green));
                btnStart.setEnabled(true);
            }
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

    // ===== 分析 =====

    private void startAnalysis() {
        if (selectedPath == null) {
            Toast.makeText(this, "请先选择文件", Toast.LENGTH_SHORT).show();
            return;
        }

        String apiUrl = editApiUrl.getText().toString().trim();
        if (apiUrl.isEmpty()) {
            apiUrl = "http://your-server:5000";
        }

        String platform = getPlatformKey(spinnerPlatform.getSelectedItemPosition());
        String format = getFormatKey(spinnerFormat.getSelectedItemPosition());

        showLoading(true);
        tvStatus.setText("正在上传并分析...");

        client.analyze(apiUrl, selectedPath, platform, format, new DocGenClient.Callback() {
            @Override
            public void onSuccess(AnalysisResult result) {
                runOnUiThread(() -> {
                    showLoading(false);
                    tvStatus.setText("✅ 分析完成！平台: " + result.getPlatform());
                    showResult(result);
                });
            }

            @Override
            public void onError(String error) {
                runOnUiThread(() -> {
                    showLoading(false);
                    tvStatus.setText("❌ " + error);
                    Toast.makeText(MainActivity.this, error, Toast.LENGTH_LONG).show();
                });
            }
        });
    }

    private void showResult(AnalysisResult result) {
        resultSection.setVisibility(View.VISIBLE);
        StringBuilder sb = new StringBuilder();
        sb.append("━━━━━━━━━━━━━━━━━━━━━━━━\n");
        sb.append("📊 分析结果\n");
        sb.append("━━━━━━━━━━━━━━━━━━━━━━━━\n\n");
        sb.append("平台: ").append(result.getPlatform()).append("\n");
        sb.append("文档长度: ").append(result.getMarkdown().length()).append(" 字符\n\n");

        // 显示分析摘要
        if (result.getAnalysis() != null) {
            sb.append("详细信息:\n");
            sb.append(result.getAnalysis()).append("\n\n");
        }

        sb.append("━━━━━━━━━━━━━━━━━━━━━━━━\n");
        sb.append("📝 文档预览 (前500字)\n");
        sb.append("━━━━━━━━━━━━━━━━━━━━━━━━\n\n");
        String preview = result.getMarkdown();
        if (preview.length() > 500) preview = preview.substring(0, 500) + "...";
        sb.append(preview);

        tvResult.setText(sb.toString());

        // 查看完整文档按钮
        findViewById(R.id.btn_view_full).setOnClickListener(v -> {
            Intent intent = new Intent(this, DocPreviewActivity.class);
            intent.putExtra("markdown", result.getMarkdown());
            intent.putExtra("html", result.getHtmlDoc());
            intent.putExtra("platform", result.getPlatform());
            startActivity(intent);
        });
    }

    // ===== 悬浮窗 =====

    private void toggleFloating() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(this)) {
            Intent intent = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + getPackageName()));
            startActivityForResult(intent, REQUEST_OVERLAY);
            return;
        }

        Intent serviceIntent = new Intent(this, FloatingService.class);
        startForegroundService(serviceIntent);
        Toast.makeText(this, "✅ 悬浮窗已开启", Toast.LENGTH_SHORT).show();
    }

    // ===== 权限 =====

    private void requestPermissions() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ActivityCompat.requestPermissions(this, new String[]{
                    Manifest.permission.READ_MEDIA_IMAGES,
                    Manifest.permission.READ_MEDIA_VIDEO,
                    Manifest.permission.POST_NOTIFICATIONS
            }, REQUEST_PERMISSIONS);
        } else {
            ActivityCompat.requestPermissions(this, new String[]{
                    Manifest.permission.READ_EXTERNAL_STORAGE,
                    Manifest.permission.WRITE_EXTERNAL_STORAGE
            }, REQUEST_PERMISSIONS);
        }

        // 悬浮窗权限
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "⚠️ 请授予悬浮窗权限", Toast.LENGTH_LONG).show();
        }
    }

    // ===== 设置 =====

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

    // ===== 工具方法 =====

    private void showLoading(boolean show) {
        progressBar.setVisibility(show ? View.VISIBLE : View.GONE);
        btnStart.setEnabled(!show && selectedPath != null);
    }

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
