# 心流手记（Xinliu Notebook）v15.6.0

> 文档管理、扫描 OCR、笔记、待办、专注与学术文献库 · 包名 `com.notebook.dlam` · 单包适配手机 / 平板 / 折叠屏

本版本为**源码重建版**：上一版仓库仅保留构建产物，本次重建完整工程，UI 统一到墨云设计系统。

## 功能

- **文档**：导入 txt / md / pdf / 图片（SAF，复制进应用私有目录）、列表与搜索、最近打开、重命名、删除；Markdown 渲染阅读（标题/引用/列表/代码/粗体/行内代码）与字号、行距实时调节；PDF 逐页渲染、宽度自适应。
- **文档编辑**（v15.1.0）：txt / md 阅读页「编辑」入口，简易 Markdown 工具栏（标题 / 加粗 / 列表 / 引用 / 代码）+ 撤销 + 保存，800ms 防抖自动保存，返回时提示保存。
- **文档扫描 / OCR**（v15.1.0）：CameraX 拍照（不可用时退回系统相机），裁切框 + 灰度 Otsu 二值化输出 PNG，多页合成 A4 PDF；ML Kit 中文 OCR（bundled）结果可复制 / 存为 txt，失败提示「OCR 不可用」不崩溃。
- **笔记**：Markdown 纯文本编辑，600ms 防抖自动保存 + 退出兜底保存，字数统计、置顶。
- **待办**：优先级（低/中/高）、勾选完成、移到今天、今日/全部/未完成筛选。
- **专注**：15/25/45 分钟番茄钟 + 5 分钟休息、环形进度、今日次数与时长、最近 7 天柱状图（全局单例，切 Tab 不丢）；计时状态上岛 + 本地常驻通知兜底。
- **墨韵文库（15.6.0 深度合并）**：原独立 Library 模块与 `com.moyun.literature.MainActivity` 已删除，71 个 Kotlin 文件、assets 与依赖全部并入 `:app`；文献检索、收藏、阅读、书架作为宿主内页面栈运行，和文档/笔记共用主题、语言、日志、更新与返回栈。
- **实况通知**：NoticeFlow `noticeflow-sdk` 源码模块，上报「笔记编辑 / 专注计时 / 文献检索与阅读」；宿主未安装 / 未授权静默降级。
- **我的 / 关于**：外观三态、存储占用、检查更新（应用内直链下载安装）；关于页含墨云生态卡片（安装状态 / 云端版本 / 更新日志 / 内置下载）、日志二级入口、QQ 群反馈。

## 技术栈

| 层 | 技术 |
| --- | --- |
| UI | Kotlin 2.3.10 · Jetpack Compose（BOM 2026.02）· Material3 |
| 设计系统 | `moyun-ui`（ColorOS 17 令牌 + MoYun-Log 液态玻璃胶囊底栏） |
| 存储 | 文档/笔记/待办/专注：`filesDir/xinliu/` JSON 索引 + 原始文件；文献库：SQLite `xinliu.db`（旧 `moyun.db` 首次启动自动继承） |
| 扫描 / OCR | CameraX 1.4.2 · ML Kit text-recognition-chinese 16.0.1（bundled）· PdfDocument |
| 上岛 | `noticeflow-sdk`（源码模块，Binder 自定义协议） |
| 更新 | `MoyunUpdate`：MoYun-Releases 主源 + MoYun-UpdateService 兜底，应用内下载安装 |

## 构建

```powershell
# local.properties: sdk.dir + MOYUN_*（不入库）
pwsh -File ..\..\tools\build.ps1 -Repo . -Task ":app:assembleSignedRelease"
```

- 版本：`versionCode 320` / `versionName 15.6.0`，minSdk 26 / target 36 / compile 36，R8 + 资源压缩。
- APK 体积约 45 MB：主要是 ML Kit 中文 OCR 离线识别包（bundled）与文献库离线简繁词典。
- 签名：MOYUN 证书（`CN=MOYUN`），V1 + V2 + V3 全开。
- ⚠️ 与 v14.0.6（XinLiu 证书）不能覆盖安装，请卸载旧版后安装本版。

## 外部可读的应用元数据

安装包内同时写入 `android:description`、`app_info.json`、`changelog.json`，并通过只读 `ContentProvider` 暴露，AppShare / 应用市场 / 分享工具无需 root 或解包即可读取：

- `content://com.notebook.dlam.appshare/app_info.json`
- `content://com.notebook.dlam.appshare/changelog.json`
- `content://com.notebook.dlam.appshare/changelog.txt`
- `ContentResolver.call(uri, "info", null, null)` 返回描述、摘要、更新日志与完整 JSON
- `PackageManager.getApplicationInfo(pkg, GET_META_DATA)` 可读 `appshare.description`、`appshare.changelog`、`appshare.version_name` 等字段

## 更新链路

主源 `MoYun-Releases/apps.json`（键 `XinLiuPhone`）→ 兜底 `MoYun-UpdateService/config/xinliu-phone.json`。

© 心流手记 · 哆啦A梦（Xie-2010）
