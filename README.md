# AI DocGen - Android App

📱 Android 原生客户端，配合 AI DocGen 后端使用。

## 功能

### 🫧 悬浮窗
- 系统级悬浮图标，覆盖在任何App上方
- 可拖拽移动位置
- 点击展开功能面板：
  - 🔍 智能分析 — 一键分析当前项目
  - 📁 选择文件 — 快速选择文件
  - ⚙️ 设置 — 配置API和参数
  - ❌ 关闭 — 关闭悬浮窗

### 📂 文件选择
- **ZIP文件** — 上传压缩包
- **文件夹** — 选择整个项目目录
- **单文件** — 分析单个文件

### ⚙️ 分析参数
- 平台选择：自动检测 / Chrome / Android / iOS
- 输出格式：Markdown / HTML / 两者都要
- API地址配置

### 📝 文档预览
- Markdown模式 — 等宽字体显示
- HTML预览 — WebView渲染
- 复制到剪贴板
- 保存到本地文件
- 分享到其他App

## 安装

### 方式1：Android Studio
1. 用 Android Studio 打开项目
2. 同步 Gradle
3. 连接设备或启动模拟器
4. 点击 Run

### 方式2：命令行构建
```bash
cd ai-docgen-android
./gradlew assembleDebug
# APK 输出到 app/build/outputs/apk/debug/
```

## 使用流程

```
1. 安装App → 授予悬浮窗权限
2. 点击「🫧 开启悬浮窗」
3. 屏幕出现紫色悬浮图标
4. 点击图标 → 展开面板
5. 选择文件 → 配置参数 → 开始分析
6. 查看/复制/保存生成的文档
```

## 架构

```
com.aidocgen/
├── activity/
│   ├── MainActivity.java        # 主界面（文件选择+参数配置）
│   └── DocPreviewActivity.java   # 文档预览（Markdown/HTML）
├── service/
│   └── FloatingService.java      # 悬浮窗服务（可拖拽图标+面板）
├── api/
│   └── DocGenClient.java         # API客户端（与后端通信）
└── util/
    └── AnalysisResult.java       # 数据类
```

## 权限说明

| 权限 | 用途 |
|------|------|
| SYSTEM_ALERT_WINDOW | 悬浮窗显示 |
| INTERNET | 与后端API通信 |
| READ/WRITE_EXTERNAL_STORAGE | 读取项目文件、保存文档 |
| POST_NOTIFICATIONS | 前台服务通知 |

## 后端要求

Android App需要配合 AI DocGen 后端使用：
```bash
cd ai-docgen
pip install flask
python web.py
```
默认端口：5000

## 截图

### 主界面
- 暗色主题，Material Design 3
- 文件选择 + 参数配置 + 结果展示

### 悬浮窗
- 紫色圆形图标，可拖拽
- 展开面板：分析/文件/设置/关闭

## License

MIT License
