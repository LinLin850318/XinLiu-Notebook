package com.notebook.dlam

import android.app.Application
import com.notebook.dlam.data.StatsReporter
import com.moyun.ui.core.log.MoyunLog
import com.notebook.dlam.data.LiveIsland
import com.notebook.dlam.data.Store

/**
 * 心流手记 Application 入口：初始化日志、本地文档仓库与文献库数据层。
 */
class XinLiuApp : Application() {

    override fun onCreate() {
        super.onCreate()
        runCatching {
            StatsReporter.reportIfNeeded(this, BuildConfig.VERSION_NAME, "xinliu-notebook")
        }
        instance = this
        MoyunLog.init(this, "XinLiu")
        Store.init(this)
        LiveIsland.init(this)
        // 墨韵文库已直接并入本应用：文献数据仓库由 Store 统一初始化，实况通知复用宿主进程
        runCatching { com.notebook.dlam.literature.live.LiveStatus.init() }
        MoyunLog.i("App", "心流手记启动 version=${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
    }

    companion object {
        lateinit var instance: XinLiuApp
            private set
    }
}
