package com.notebook.dlam.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.Security
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector

/**
 * 墨云生态应用注册表（用于「关于」页的生态卡片）。
 *
 * 注意：不含墨云服务台（MoYunConsole）；[key] 为墨云更新服务里的 appKey。
 */
data class EcoApp(
    val key: String,
    val name: String,
    val packageName: String,
    val desc: String,
    val icon: ImageVector,
    val color: Color,
    val glyph: String
)

val ECOSYSTEM: List<EcoApp> = listOf(
    EcoApp(
        key = "MoYunWorkbox",
        name = "墨云工具箱",
        packageName = "com.dlam.work",
        desc = "设备管理 · 效率增强 · 系统工具合集",
        icon = Icons.Rounded.Build,
        color = Color(0xFF4C8DFF),
        glyph = "工"
    ),
    EcoApp(
        key = "MoYun-Safety-PC",
        name = "MoYun Safety PC",
        packageName = "com.moyun.safety.pc",
        desc = "Windows / Linux 全能安全中心",
        icon = Icons.Rounded.Security,
        color = Color(0xFF00A3A3),
        glyph = "安"
    )
)

/** 墨云 QQ 交流群（问题反馈入口，点击直接拉起 QQ 群邀请页） */
const val MOYUN_QQ_GROUP_URL =
    "https://qun.qq.com/universal-share/share?ac=1&authKey=u%2FbG5IK4Qu%2FW586bNSHiuVyEwVx73XxQLASifu%2Bgo76dT1OOQx1mx5hpH58cJMY8" +
        "&busi_data=eyJncm91cENvZGUiOiI3OTI5NjI4NDkiLCJ0b2tlbiI6IkE0WG1ZdHBwNHJKbVBlellmdEZSaHVJakFadStlUDZoZC9GZzlYai9TVW03dTcvNERnaThZRUNuV3lsQjhTR0oiLCJ1aW4iOiI0ODI3NjI2MTcifQ==" +
        "&data=Q3e01GoHpT9vujcE7Pi7xcr7upa1zgKe_DJvAFvPdTZotP6mcVXDU93wlxtLoTrzBEHsrL9BeZmOVcZyBMTqFjWY_VrdllW1CMeVcUtg_04" +
        "&svctype=5&tempid=h5_group_info"

/** 本应用在墨云更新服务里的 appKey */
const val SELF_UPDATE_APP_KEY = "XinLiuPhone"
