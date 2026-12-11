package com.notebook.dlam.literature.util

import android.content.Context
import java.util.Locale

/**
 * 界面与内容语言。
 *
 * 四个档位里只有 `SIMPLIFIED` 是原始语种，其余三种都带加工，UI 必须如实标注：
 * - [TRADITIONAL]：离线词典转换，标注「机器转换」
 * - [ENGLISH] / [FRENCH]：界面文案是人工内置译文；正文与摘要按需走在线翻译，标注「机器翻译」
 *
 * **翻译范围是有意限定的**：中文语料实测 147MB（全唐诗 318 分片共 133MB），
 * 端侧与成本都不支持全量翻译，因此外语文案只覆盖界面与金句，
 * 学术摘要做短文本按需翻译，语料全文不译。
 */
enum class AppLanguage(val code: String, val label: String) {
    SIMPLIFIED("zh-CN", "简体"),
    TRADITIONAL("zh-TW", "繁體"),
    ENGLISH("en", "English"),
    FRENCH("fr", "Français");

    companion object {
        fun fromCode(code: String?): AppLanguage =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: SIMPLIFIED
    }
}

/**
 * 语言偏好存取。
 *
 * 并入心流手记后与宿主设置共用 `xinliu_settings`，避免出现第二套语言偏好。
 */
class LanguageStore(
    context: Context,
    prefsName: String = FILE
) {

    private val appContext = context.applicationContext
    private val sp = appContext.getSharedPreferences(prefsName, Context.MODE_PRIVATE)

    var language: AppLanguage
        get() {
            val current = sp.getString(KEY, null)
            if (current != null) return AppLanguage.fromCode(current)
            // 首次深度合并时继承旧文献库的语言选择
            val legacy = appContext
                .getSharedPreferences(LEGACY_FILE, Context.MODE_PRIVATE)
                .getString(KEY, null)
            if (legacy != null) sp.edit().putString(KEY, legacy).apply()
            return AppLanguage.fromCode(legacy)
        }
        set(value) = sp.edit().putString(KEY, value.code).apply()

    /** 译文是否已在设置里被关闭（离线或用户不想看机翻时用）。 */
    var translationEnabled: Boolean
        get() = sp.getBoolean(KEY_TRANS, true)
        set(value) = sp.edit().putBoolean(KEY_TRANS, value).apply()

    companion object {
        private const val FILE = "xinliu_settings"
        private const val LEGACY_FILE = "moyun_language"
        private const val KEY = "app_language"
        private const val KEY_TRANS = "translation_enabled"
    }
}

/**
 * 界面文案表。
 *
 * 只覆盖本次新增的模块与全局入口；学术检索链路沿用原有中文文案，
 * 未做全量 i18n 改造——那会把 v3.0.0 刚重写完的主链路全改一遍，回归风险不值当。
 */
object UiText {

    fun of(lang: AppLanguage, key: String): String = TABLE[lang]?.get(key) ?: TABLE[AppLanguage.SIMPLIFIED]?.get(key) ?: key

    /** 界面级文本（tab、标题、按钮、提示）。 */
    operator fun invoke(lang: AppLanguage, key: String): String = of(lang, key)

    private val TABLE: Map<AppLanguage, Map<String, String>> = mapOf(
        AppLanguage.SIMPLIFIED to mapOf(
            K_TAB_NEWS to "新闻", K_TAB_QUOTES to "金句",
            K_NEWS_TITLE to "新闻", K_NEWS_SUB to "公开订阅源 · 仅摘要与跳转",
            K_QUOTES_TITLE to "人民日报金句", K_QUOTES_SUB to "逐条附日期与版面，可回原文核验",
            K_REFRESH to "刷新", K_LOADING to "正在拉取…", K_EMPTY_NEWS to "没有取到内容",
            K_EMPTY_HINT to "所有订阅源本次都未返回，可稍后重试",
            K_MACHINE_TRANS to "机器翻译", K_MACHINE_CONVERT to "机器转换",
            K_STALE_WARN to "该订阅源已停更，内容并非实时新闻",
            K_OPEN_SOURCE to "在浏览器中打开原文", K_VERIFY to "核验原文",
            K_FAILED_PREFIX to "未返回", K_SUCCEEDED_PREFIX to "已聚合",
            K_NO_SUMMARY to "该源未提供摘要", K_COPY_DONE to "已复制",
            K_FAIL_TO_BROWSER to "翻译服务不可用，已显示原文",
        ),
        AppLanguage.TRADITIONAL to mapOf(
            K_TAB_NEWS to "新聞", K_TAB_QUOTES to "金句",
            K_NEWS_TITLE to "新聞", K_NEWS_SUB to "公開訂閱源 · 僅摘要與跳轉",
            K_QUOTES_TITLE to "人民日報金句", K_QUOTES_SUB to "逐條附日期與版面，可回原文核驗",
            K_REFRESH to "重新整理", K_LOADING to "正在抓取…", K_EMPTY_NEWS to "沒有取到內容",
            K_EMPTY_HINT to "所有訂閱源本次都未回傳，可稍後重試",
            K_MACHINE_TRANS to "機器翻譯", K_MACHINE_CONVERT to "機器轉換",
            K_STALE_WARN to "該訂閱源已停更，內容並非即時新聞",
            K_OPEN_SOURCE to "在瀏覽器中開啟原文", K_VERIFY to "核驗原文",
            K_FAILED_PREFIX to "未回傳", K_SUCCEEDED_PREFIX to "已聚合",
            K_NO_SUMMARY to "該源未提供摘要", K_COPY_DONE to "已複製",
            K_FAIL_TO_BROWSER to "翻譯服務不可用，已顯示原文",
        ),
        AppLanguage.ENGLISH to mapOf(
            K_TAB_NEWS to "News", K_TAB_QUOTES to "Quotes",
            K_NEWS_TITLE to "News", K_NEWS_SUB to "Public feeds · summary & link-out only",
            K_QUOTES_TITLE to "People's Daily Quotes", K_QUOTES_SUB to "Each quote carries a date and page number for verification",
            K_REFRESH to "Refresh", K_LOADING to "Loading…", K_EMPTY_NEWS to "Nothing loaded",
            K_EMPTY_HINT to "No feed responded this time. Try again later.",
            K_MACHINE_TRANS to "Machine translated", K_MACHINE_CONVERT to "Machine converted",
            K_STALE_WARN to "This feed is no longer updated; content is not live news",
            K_OPEN_SOURCE to "Open original", K_VERIFY to "Verify original",
            K_FAILED_PREFIX to "failed", K_SUCCEEDED_PREFIX to "aggregated",
            K_NO_SUMMARY to "This feed provides no summary", K_COPY_DONE to "Copied",
            K_FAIL_TO_BROWSER to "Translation unavailable, showing original",
        ),
        AppLanguage.FRENCH to mapOf(
            K_TAB_NEWS to "Actus", K_TAB_QUOTES to "Citations",
            K_NEWS_TITLE to "Actualités", K_NEWS_SUB to "Flux publics · résumé et lien seulement",
            K_QUOTES_TITLE to "Citations du Quotidien du Peuple", K_QUOTES_SUB to "Chaque citation porte une date et une page vérifiables",
            K_REFRESH to "Actualiser", K_LOADING to "Chargement…", K_EMPTY_NEWS to "Aucun contenu",
            K_EMPTY_HINT to "Aucun flux n'a répondu. Réessayez plus tard.",
            K_MACHINE_TRANS to "Traduction automatique", K_MACHINE_CONVERT to "Conversion automatique",
            K_STALE_WARN to "Ce flux n'est plus mis à jour ; contenu non actualisé",
            K_OPEN_SOURCE to "Ouvrir la source", K_VERIFY to "Vérifier l'original",
            K_FAILED_PREFIX to "en échec", K_SUCCEEDED_PREFIX to "regroupés",
            K_NO_SUMMARY to "Ce flux ne fournit pas de résumé", K_COPY_DONE to "Copié",
            K_FAIL_TO_BROWSER to "Traduction indisponible, texte original affiché",
        ),
    )

    // 键名集中定义，避免四处散落魔法字符串
    const val K_TAB_NEWS = "tab_news"
    const val K_TAB_QUOTES = "tab_quotes"
    const val K_NEWS_TITLE = "news_title"
    const val K_NEWS_SUB = "news_sub"
    const val K_QUOTES_TITLE = "quotes_title"
    const val K_QUOTES_SUB = "quotes_sub"
    const val K_REFRESH = "refresh"
    const val K_LOADING = "loading"
    const val K_EMPTY_NEWS = "empty_news"
    const val K_EMPTY_HINT = "empty_hint"
    const val K_MACHINE_TRANS = "machine_trans"
    const val K_MACHINE_CONVERT = "machine_convert"
    const val K_STALE_WARN = "stale_warn"
    const val K_OPEN_SOURCE = "open_source"
    const val K_VERIFY = "verify"
    const val K_FAILED_PREFIX = "failed_prefix"
    const val K_SUCCEEDED_PREFIX = "succeeded_prefix"
    const val K_NO_SUMMARY = "no_summary"
    const val K_COPY_DONE = "copy_done"
    const val K_FAIL_TO_BROWSER = "fail_to_browser"
}

/** 设备当前语种，用于翻译的 source/target 推断。 */
fun deviceLocale(): Locale = Locale.getDefault()
