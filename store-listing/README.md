# 应用商店资料包

这个目录存放可直接提交到应用宝、豌豆荚、华为/小米/OPPO/vivo 商店的文本资料。

## 自动读取的真实边界

APK 能自带并被系统/外部应用读取的字段只有：包名、应用名、图标、版本号、`android:description`、Manifest `meta-data`、assets/META-INF 文件与只读 `ContentProvider`。

AppShare、RESHARE 和厂商商店的「应用介绍 / 更新日志 / 宣传图」都不读取 APK 内的这些文件：

- AppShare 新增应用时，只从 `PackageManager` 取应用名、包名、图标；介绍、宣传图、更新日志、备案号从小米商店 `app.market.xiaomi.com/apm/app/package/{包名}` 的 `MiAppBean` 拉取。小米商店没有该包时，介绍、截图、日志留空。
- RESHARE 新增版本时，只解析 APK 的 label、packageName、versionName、versionCode、minSdk、targetSdk、signature；介绍、更新日志、截图按包名从 `shareapi.resourceshare.top` 后端拉取。
- 应用宝、豌豆荚与华为/小米/OPPO/vivo 商店的简介与更新日志，都在各自开发者后台的服务端资料里。

结论：所谓「自动读取」是平台从自己的服务端数据库读取，不是解析安装包。APK 内写多少份 JSON 都不会改变平台侧的空资料。

## 现在能自动完成的部分

- AppShare 发版接口 `publishVersion` 支持 `updateLog` 参数，脚本已传入完整 15.6.0 更新日志，版本记录会带日志。
- 心流手记 15.6.0 已用 AppShare 登记证书（SHA-256 `f4ee7bf9…`）重签并发布成功：`versionId=356285`、`appMainId=21964`。
- 平台资料文案统一放在本目录，`应用信息.json` 可作为批量导入/API 提交的数据源。

## 仍需平台侧补齐的部分

要让 AppShare 在「新增应用」时自动带出介绍、宣传图和更新日志，必须让 `com.notebook.dlam` 在小米商店有公开条目；要让 RESHARE 自动带出，必须在 RESHARE 后端已有该包的完整资料；其他商店同理。这一步属于上架/后台资料，不是 APK 代码能绕过的。

## 可直接粘贴/导入

- `zh-CN/应用名称.txt`
- `zh-CN/一句话简介.txt`
- `zh-CN/完整描述.txt`
- `zh-CN/更新日志.txt`
- `zh-CN/关键词.txt`
- `zh-CN/应用信息.json`（支持批量导入的平台可直接用）

APK 内同时写入 `assets/app_info.json`、`assets/store_metadata.json`、`META-INF/app_info.json`、`fastlane/metadata/android/zh-CN/`，供能够解析安装包的工具读取；这些文件不作为 AppShare/RESHARE/厂商商店的自动读取来源。
