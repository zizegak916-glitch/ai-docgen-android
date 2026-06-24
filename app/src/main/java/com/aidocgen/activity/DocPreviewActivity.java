package com.aidocgen.activity;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.os.Bundle;
import android.os.Environment;
import android.view.View;
import android.widget.*;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;

import com.aidocgen.R;
import com.google.android.material.tabs.TabLayout;

import java.io.File;
import java.io.FileOutputStream;

/**
 * 文档预览 v2
 *
 * UX改进：
 * - Toolbar返回按钮
 * - Tab切换动画
 * - 操作栏反馈
 * - 保存成功提示
 */
public class DocPreviewActivity extends AppCompatActivity {

    private TextView tvMarkdown;
    private android.webkit.WebView webView;
    private String markdown;
    private String htmlDoc;
    private String platform;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_doc_preview);

        markdown = getIntent().getStringExtra("markdown");
        htmlDoc = getIntent().getStringExtra("html");
        platform = getIntent().getStringExtra("platform");

        tvMarkdown = findViewById(R.id.tv_markdown);
        webView = findViewById(R.id.webview);

        tvMarkdown.setText(markdown);

        // WebView
        webView.getSettings().setJavaScriptEnabled(false);
        webView.getSettings().setDefaultTextEncodingName("UTF-8");
        webView.loadDataWithBaseURL(null, htmlDoc, "text/html", "UTF-8", null);
        webView.setVisibility(View.GONE);

        setupToolbar();
        setupTabs();
        setupButtons();
    }

    private void setupToolbar() {
        Toolbar toolbar = findViewById(R.id.toolbar);
        toolbar.setNavigationOnClickListener(v -> {
            finish();
            overrideTransition(R.anim.slide_out_right, R.anim.slide_in_left);
        });
    }

    private void setupTabs() {
        TabLayout tabs = findViewById(R.id.tab_layout);
        tabs.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener() {
            @Override
            public void onTabSelected(TabLayout.Tab tab) {
                if (tab.getPosition() == 0) {
                    tvMarkdown.setVisibility(View.VISIBLE);
                    webView.setVisibility(View.GONE);
                } else {
                    tvMarkdown.setVisibility(View.GONE);
                    webView.setVisibility(View.VISIBLE);
                }
            }
            @Override
            public void onTabUnselected(TabLayout.Tab tab) {}
            @Override
            public void onTabReselected(TabLayout.Tab tab) {}
        });
    }

    private void setupButtons() {
        // 复制
        findViewById(R.id.btn_copy).setOnClickListener(v -> {
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            cm.setPrimaryClip(ClipData.newPlainText("docgen", markdown));
            Toast.makeText(this, "✅ 已复制到剪贴板", Toast.LENGTH_SHORT).show();
        });

        // 保存
        findViewById(R.id.btn_save).setOnClickListener(v -> saveToFile());

        // 分享
        findViewById(R.id.btn_share).setOnClickListener(v -> {
            android.content.Intent intent = new android.content.Intent(android.content.Intent.ACTION_SEND);
            intent.setType("text/plain");
            intent.putExtra(android.content.Intent.EXTRA_TEXT, markdown);
            intent.putExtra(android.content.Intent.EXTRA_SUBJECT, platform + " 项目文档");
            startActivity(android.content.Intent.createChooser(intent, "分享文档"));
        });
    }

    private void saveToFile() {
        try {
            File dir = new File(Environment.getExternalStoragePublicDirectory(
                    Environment.DIRECTORY_DOCUMENTS), "AI-DocGen");
            dir.mkdirs();

            File file = new File(dir, platform + "_docs.md");
            FileOutputStream fos = new FileOutputStream(file);
            fos.write(markdown.getBytes("UTF-8"));
            fos.close();

            Toast.makeText(this, "✅ 已保存到 Documents/AI-DocGen/", Toast.LENGTH_LONG).show();
        } catch (Exception e) {
            Toast.makeText(this, "❌ 保存失败: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    @Override
    public void onBackPressed() {
        super.onBackPressed();
        overrideTransition(R.anim.slide_out_right, R.anim.slide_in_left);
    }
}
