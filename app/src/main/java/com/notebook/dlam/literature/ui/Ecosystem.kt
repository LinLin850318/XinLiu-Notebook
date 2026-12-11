package com.notebook.dlam.literature.ui

import android.content.Context
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Security
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.moyun.ui.core.MoyunUpdate

/**
 * 墨云生态应用注册表（「关于」页生态卡片用）。
 *
 * 仅列本轮要求的三个 App，**不含墨云服务台（MoYunConsole）**；
 * appKey 与 `MoYun-Releases/apps.json` 的顶层键一致，用于查询云端最新版本。
 */
data class EcoApp(
    val key: String,
    val name: String,
    val packageName: String,
    val desc: String,
    val glyph: String,
    val color: Color,
    val icon: ImageVector,
    /** false = 非 Android 安装包（如 Windows 便携版），只下载不拉起安装器 */
    val androidInstaller: Boolean = true
)

val ECOSYSTEM: List<EcoApp> = listOf(
    EcoApp(
        key = "MoYunWorkbox",
        name = "墨云工具箱",
        packageName = "com.dlam.work",
        desc = "应用管理 / 性能工具 / 日志（Android）",
        glyph = "工",
        color = Color(0xFF17A2B8),
        icon = Icons.Rounded.Build
    ),
    EcoApp(
        key = "XinLiuPhone",
        name = "心流手记",
        packageName = "com.notebook.dlam",
        desc = "文档 / 笔记 / 待办 / 专注（手机·平板）",
        glyph = "心",
        color = Color(0xFF4C8DFF),
        icon = Icons.Rounded.EditNote
    ),
    EcoApp(
        key = "MoYun-Safety-PC",
        name = "MoYun Safety PC",
        packageName = "com.moyun.safety.pc",
        desc = "Windows 全能安全中心（电脑便携版）",
        glyph = "安",
        color = Color(0xFF00A3A3),
        icon = Icons.Rounded.Security,
        androidInstaller = false
    )
)

/** 墨云 QQ 交流群（问题反馈入口） */
const val MOYUN_QQ_GROUP_URL =
    "https://qun.qq.com/universal-share/share?ac=1&authKey=u%2FbG5IK4Qu%2FW586bNSHiuVyEwVx73XxQLASifu%2Bgo76dT1OOQx1mx5hpH58cJMY8" +
        "&busi_data=eyJncm91cENvZGUiOiI3OTI5NjI4NDkiLCJ0b2tlbiI6IkE0WG1ZdHBwNHJKbVBlellmdEZSaHVJakFadStlUDZoZC9GZzlYai9TVW03dTcvNERnaThZRUNuV3lsQjhTR0oiLCJ1aW4iOiI0ODI3NjI2MTcifQ==" +
        "&data=Q3e01GoHpT9vujcE7Pi7xcr7upa1zgKe_DJvAFvPdTZotP6mcVXDU93wlxtLoTrzBEHsrL9BeZmOVcZyBMTqFjWY_VrdllW1CMeVcUtg_04" +
        "&svctype=5&tempid=h5_group_info"

/** 已安装版本名；未安装返回 null */
fun installedVersionName(context: Context, packageName: String): String? = runCatching {
    @Suppress("DEPRECATION")
    context.packageManager.getPackageInfo(packageName, 0)?.versionName
}.getOrNull()

/** 是否已安装 */
fun isInstalled(context: Context, packageName: String): Boolean =
    installedVersionName(context, packageName) != null

/**
 * 查询某 appKey 的云端最新版本（与主应用共用 MoYun 统一更新协议）。
 * `currentVersionCode = 0` 保证一定能拿到云端 latest 节点，不因本地版本判断而漏。
 */
suspend fun fetchLatestRelease(appKey: String): Result<MoyunUpdate.Release> = runCatching {
    when (val result = MoyunUpdate.check(appKey, 0, "0.0.0")) {
        is MoyunUpdate.CheckResult.Available -> result.release
        is MoyunUpdate.CheckResult.UpToDate ->
            throw IllegalStateException("云端未返回可安装版本")

        is MoyunUpdate.CheckResult.Failed ->
            throw IllegalStateException(result.message)
    }
}
