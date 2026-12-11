# 更新日志 / CHANGELOG

本文件记录心流手记（XinLiu Notebook / GlassNotes）各版本的重要变更。

## v15.6.0（2026-11-29）

### 架构
- **墨韵文库深度合并**：取消 `:reader` Library 模块与独立 `com.moyun.literature.MainActivity`，源码、assets、Manifest、依赖与 R8 规则全部并入 `:app`；APK 内只保留一个 LAUNCHER Activity。
- **统一导航**：文献库改为宿主页面栈中的 `Screen.Literature`，由 `XinLiuRoot` 管理返回逻辑；移除文献库独立 Application 挂接、独立 About/日志页、独立更新器与重复的「我的」页。
- **统一设置与语言**：主题继续由宿主 `MoyunPrefs("xinliu_settings")` 控制；文献库语言收进宿主「我的 → 阅读」，旧 `moyun_language` 偏好首次启动自动继承。
- **统一数据入口**：`Store.init()` 同时初始化文献 `LiteratureStore`；文献数据库文件由 `moyun.db` 改为 `xinliu.db`，覆盖安装时自动复制旧库（含 WAL/SHM/journal）。
- **统一更新与统计**：删除 `MoyunUpdater`、文库 `StatsReporter`，统一使用宿主 `XinLiuPhone` 更新链路与 `xinliu-notebook` 统计。
- **实况通知**：文献检索/阅读状态改由宿主进程上报，通知点击回到唯一 `com.notebook.dlam.MainActivity`。
- **外部可读元数据**：Manifest 增加 `android:description` 与 `appshare.*` meta-data，新增只读 `AppShareProvider`（`content://com.notebook.dlam.appshare/...`），AppShare / 应用市场可直接读取应用描述、摘要、更新日志与版本信息，不再需要手动填写。

### 构建
- versionName=15.6.0，versionCode=320；沿用 MOYUN 正式签名证书（V1 + V2 + V3 全开）。

## v15.2.0（2026-11-05）

### 新功能
- **文档自动扫描**：扫描页新增「自动 / 手动」切换。自动模式通过 CameraX `ImageAnalysis` 实时取帧，在亮度网格上做轻量边界判断（Otsu 亮区 + 最大连通域 + 行/列梯度能量，不引入 OpenCV），当纸张占画面比例达标且边界连续稳定约 0.6 秒后自动拍摄；拍完自动进入下一页，可随时暂停 / 继续，也可点快门手动补拍。
- **按检测边界裁切**：自动模式会先对拍摄结果再做一次边界检测，按纸张外接矩形裁切并留少量余量；检测失败时退回原有取景框裁切，不阻断拍摄。
- **多页管理**：取景区实时显示纸张占画面比例与稳定进度；下方展示已拍页数、逐页缩略图和识别标记；点缩略图可**重拍**（替换本页）或**删除**（仅移除本页），支持随时清空；单次扫描上限 50 页。
- **黑白 / 彩色增强**：输出可在「黑白」（灰度 Otsu 二值化）与「彩色」（分块估计纸张底色后按增益还原白色背景、保留彩色笔迹）之间切换。
- **逐页 OCR**：新增「每页 OCR」开关，拍照落盘后自动识别该页；整册「OCR 识别」会复用已识别结果，只补齐缺失页面，结果可复制或整册存为 txt。
- **输出与降级**：多页 PNG、A4 多页 PDF（逐页解码，降低多页内存峰值）；相机不可用时自动改用系统相机逐页拍摄，OCR 组件缺失或初始化失败时明确提示「OCR 不可用」，扫描与 PDF 仍可用，不崩溃。

### 构建
- versionName=15.2.0，versionCode=311；沿用既有正式签名证书（V1 + V2 + V3）。

## v15.1.0（2026-11-01）

### 新功能
- **文档编辑**：txt / md 阅读页新增「编辑」入口；编辑页含简易 Markdown 工具栏（标题 / 加粗 / 列表 / 引用 / 代码）、撤销与手动保存，800ms 防抖自动保存回应用私有目录；返回时若有改动弹窗确认保存 / 不保存 / 取消。
- **文档扫描**：文档 Tab 右上角新增扫描入口。CameraX 实时取景拍照（不可用时退回系统相机 `ACTION_IMAGE_CAPTURE`），拍照后按取景框裁切 + 灰度 Otsu 二值化，输出 PNG 文档；支持多页合成 A4 PDF（`android.graphics.pdf.PdfDocument`）。
- **OCR 扫描**：接入 `com.google.mlkit:text-recognition-chinese:16.0.1`（bundled 中文识别，无需联网下载字库）；识别结果可复制 / 存为 txt 文档；识别失败时提示「OCR 不可用」并保留普通扫描能力，不崩溃。
- **实况通知（上岛）**：复制接入 NoticeFlow `noticeflow-sdk` 源码模块，上报「笔记编辑 / 专注计时」状态；宿主未安装或未授权时静默降级。同时补齐 `NotificationCompat` 本地常驻通知兜底（专注计时进度、编辑状态）。
- **应用内热更新**：检查更新改为应用内直链解析（Release 页面 URL 自动抓取 apk 附件直链）+ 内置下载 + 拉起系统安装器，全程不跳转浏览器。
- **关于页重做**：「关于」页展示本应用信息与「墨云生态」卡片（墨云工具箱 / 墨韵文库 / MoYun Safety PC，不含服务台），点击弹窗展示安装状态、当前安装版本、云端最新版本、更新日志，底部按钮直接内置下载安装；移除「开源仓库」入口；「问题反馈」改为打开墨云 QQ 交流群；「日志」改为关于页内二级入口（「我的」列表不再有日志入口）。

### 构建
- versionName=15.1.0，versionCode=308；沿用既有正式签名证书（V1 + V2 + V3 全开）。

## v14.0.2（2026-09-19）

### 新功能 / 改进
- **通知上岛体验优化**：上岛总开关 / 高优先级 heads-up 开关可持久化切换；重要(IMPORTANCE_HIGH)渠道、Heads-up、`setFullScreenIntent`、锁屏公开、前台服务通知齐备，`PendingIntent` 统一 `FLAG_IMMUTABLE`。
- **跨应用紧急预警上岛**：独立高优先级渠道 `emergency_alert`（地震/气象等），`CATEGORY_ALARM` + 全屏 + Heads-up + 常驻，与日常提醒隔离；`EmergencyAlertReceiver` 可广播/直接触发，设置页提供一键测试入口。
- **厂商通知引导完善**：按 `Build.MANUFACTURER` 识别小米/OPPO/vivo/华为/荣耀等机型并跳转系统官方通知设置页；无公开 API 时用高优先级通知兜底并诚实说明。
- **对接统一更新服务**：更新检测 URL 维持 `https://gitee.com/Xie-2010/MoYun-UpdateService/raw/master/config/xinliu-phone.json`。
- **文档扫描"真扫描化"**：由单张存图升级为多页采集 + 白边自动裁剪 + 灰度/文档高对比滤镜（ColorMatrix）+ 官方 `android.graphics.pdf.PdfDocument` 多页 A4 PDF 导出与分享。诚实降级：四点透视校正依赖厂商闭源视觉 SDK（OPPO 文档用私有 `DocRectificationClient.edgeDetect`），未引入庞大闭源二进制，倾斜文档不自动拉直。

### 构建
- 版本号 versionName=14.0.2，versionCode=302；沿用既有正式签名证书，未更换 keystore。

## v14.0.1（2026-09-19）

### 新功能
- **通知“上岛”总开关与厂商适配**：上岛设置页新增可持久化的“上岛总开关”与“高优先级 heads-up / 亮屏”开关；按 `Build.MANUFACTURER` 识别机型（小米/OPPO/vivo/华为/荣耀/三星/魅族等），跳转对应系统官方通知设置页引导开启悬浮通知 / 流体云 / 灵动胶囊 / 焦点通知。无公开 API 的厂商用高优先级通知兜底。
- **跨应用紧急预警上岛**：新增独立高优先级渠道 `emergency_alert`（地震/气象等），`CATEGORY_ALARM` + heads-up + `setFullScreenIntent` + 锁屏公开 + 常驻不消失，与日常提醒隔离，不被普通通知盖掉；新增 `EmergencyAlertReceiver` 可由广播/内部直接触发，设置页提供一键测试入口。

### 改进
- **通知规范对齐官方 API**：重要(IMPORTANCE_HIGH)通知渠道、Heads-up、`setFullScreenIntent`、锁屏公开、前台服务通知齐备；所有 `PendingIntent` 使用 `FLAG_IMMUTABLE`，兼容 Android 14/15/16，不崩溃。
- **借鉴“实况通知”蓝本**：按岛类型独立渠道、NotificationListenerService 镜像 + 无障碍保活 + specialUse 前台服务的架构继续沿用；仅使用公开系统 API，不引入任何厂商私有 SDK。

### 修复
- **无线调试配对**（沿用上一提交 af0de4e）：使用 Maven 官方 `org.conscrypt:conscrypt-android` 修复 Android 14/15/16 系统隐藏 API 失效导致的 TLS1.3 Exporter Keying Material 导出失败，配对握手/密钥导出链路完整、无半成品 TODO。

### 构建
- 版本号 versionName=14.0.1，versionCode=301；沿用既有正式签名证书，未更换 keystore。

## v13.9.9
- 修复无线调试连接 / 公共目录保存 / 系统级上岛与岛上按钮。

## v13.9.0
- 版本号与构建信息统一改由 BuildConfig 读取，关于页不再硬编码版本号。
