package com.spark.noticeflow.sdk

import android.content.Context
import android.content.Intent

/**
 * IslandSDK 极简门面（推荐接入方式）。
 *
 * 目标：让第三方接入实况通知的代码量显著少于直接用系统 Live Update
 * （不需要自己建 NotificationChannel、拼 Notification.Builder、设置 promoted-ongoing 字段）。
 *
 * 最小接入（3 行）：
 * ```kotlin
 * IslandSdk.with(context).show("正在播放", "夜曲 · 周杰伦", onClickActivity = MainActivity::class.java)
 * IslandSdk.with(context).update(progress = 60, text = "已播放 60%")
 * IslandSdk.with(context).hide()
 * ```
 *
 * 能力：
 * - [show] 上岛（标题/正文/进度/胶囊/超时）
 * - [update] 原地更新进度/正文
 * - [hide] 撤岛
 * - [wake] 唤醒实况通知（重新上岛最近一次内容；被系统/OEM 撤掉后使用）
 * - [onClickActivity] 点击岛打开指定 Activity
 * - [button] 岛上显示一个操作按钮（打开指定 Activity）
 *
 * 需要更细粒度控制（上岛目标、Focus 字段、多会话）时继续用 [NoticeFlowClient]。
 */
class IslandSdk private constructor(context: Context) {

    private val appContext = context.applicationContext
    private val client = NoticeFlowClient.get(appContext)

    /** 当前会话 ID（同一会话的 show/update/hide/wake 共用；可自行修改以支持多会话）。 */
    var sessionId: String = "island:${appContext.packageName}"

    /** 最近一次上岛请求：wake() 重新上岛时复用。 */
    private var lastRequest: SdkPostRequest? = null

    /** SDK 版本（SDK 与文档共用）。 */
    val version: String get() = SdkConstants.SDK_VERSION_NAME

    /** 绑定实况通知宿主（可省略：首次业务调用会自动绑定）。 */
    fun bind(hostPackage: String = SdkConstants.DEFAULT_HOST_PACKAGE): Boolean =
        client.bind(hostPackage)

    /** 点击岛时打开的 Activity（返回可放进请求的 intent URI）。 */
    fun onClickActivity(activity: Class<*>): String =
        Intent(appContext, activity).toUri(Intent.URI_INTENT_SCHEME)

    /** 岛上按钮：标题 + 点击打开的 Activity。 */
    fun button(title: String, activity: Class<*>): Pair<String, String> =
        title to onClickActivity(activity)

    /**
     * 上岛。
     *
     * @param progress 进度（0..progressMax）；null 表示不显示进度条
     * @param onClickActivity 点击岛打开的 Activity；null 时宿主默认打开调用方
     * @param buttonTitle/buttonActivity 岛上额外按钮（可选）
     */
    suspend fun show(
        title: String,
        text: String = "",
        progress: Int? = null,
        progressMax: Int? = null,
        capsule: String? = null,
        timeoutSec: Int = 0,
        onClickActivity: Class<*>? = null,
        buttonTitle: String? = null,
        buttonActivity: Class<*>? = null,
    ): SdkPostResult {
        val btn = if (buttonTitle != null && buttonActivity != null) button(buttonTitle, buttonActivity) else null
        val request = SdkPostRequest(
            sessionId = sessionId,
            title = title,
            text = text,
            capsule = capsule,
            progress = progress,
            progressMax = progressMax,
            timeoutSec = timeoutSec,
            clickIntentUri = onClickActivity?.let(::onClickActivity),
            extraActionTitle = btn?.first,
            extraActionIntentUri = btn?.second,
        )
        lastRequest = request
        return client.postCustom(request)
    }

    /** 原地更新：只传进度/正文，其余字段沿用最近一次请求。 */
    suspend fun update(
        progress: Int,
        progressMax: Int = 100,
        text: String? = null,
    ): SdkPostResult {
        val base = lastRequest
        val request = (base ?: SdkPostRequest(sessionId = sessionId, title = "")).copy(
            sessionId = sessionId,
            progress = progress,
            progressMax = progressMax,
            text = text ?: base?.text.orEmpty(),
        )
        lastRequest = request
        return client.update(request)
    }

    /** 撤岛。 */
    suspend fun hide(): SdkPostResult = client.dismissIsland(sessionId)

    /**
     * 唤醒实况通知：把最近一次内容重新上岛。
     *
     * 适用场景：岛被系统/OEM 撤掉、或进程被冻结后需要重新显示。
     * 尚未调用过 [show] 时抛 [SdkException]（没有可唤醒的内容）。
     */
    suspend fun wake(): SdkPostResult {
        val request = lastRequest
            ?: throw SdkException(SdkConstants.CODE_ERROR_INVALID_CONTENT, "no content to wake, call show() first")
        return client.postCustom(request)
    }

    /** 连接自检。 */
    suspend fun ping(): SdkPingResult = client.ping()

    /** 宿主信息（版本/开关/白名单/上岛模式）。 */
    suspend fun hostInfo(): SdkHostInfo = client.getHostInfo()

    companion object {
        @Volatile
        private var instance: IslandSdk? = null

        fun with(context: Context): IslandSdk =
            instance ?: synchronized(this) {
                instance ?: IslandSdk(context.applicationContext).also { instance = it }
            }
    }
}
