package com.moyun.ui.scaffold

import androidx.compose.runtime.staticCompositionLocalOf

/**
 * 全局文本变换钩子，用于在不改各页面文案的前提下支持简繁切换。
 *
 * 默认是恒等函数，因此**未显式提供时行为与原来完全一致**，
 * 其它 App（墨云天气、服务台等）复用本模块不受影响。
 *
 * 墨韵文库在 AppRoot 里按当前语言提供实际实现：
 * - 简体 / 外语：恒等（外语仅覆盖界面标签，正文不译，见 app 侧说明）
 * - 繁體：调用离线词典转换
 *
 * 注意这是**渲染期变换**，不改动数据源文本；繁体会在 UI 上标注「机器转换」。
 */
val LocalTextTransform = staticCompositionLocalOf<(String) -> String> { { it } }
