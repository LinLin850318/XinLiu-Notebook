package com.notebook.dlam.literature.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.notebook.dlam.literature.data.model.GoldenQuote
import com.notebook.dlam.literature.data.source.QuoteFeed
import com.notebook.dlam.literature.data.source.QuoteRemote
import com.notebook.dlam.literature.util.AppLanguage
import com.notebook.dlam.literature.util.ScriptConverter
import com.notebook.dlam.literature.util.TranslateClient
import com.notebook.dlam.literature.util.UiText
import com.moyun.ui.component.MoyunBadge
import com.moyun.ui.scaffold.CapsuleTab
import com.moyun.ui.scaffold.MoyunScaffold
import com.moyun.ui.theme.MoyunTheme
import java.time.LocalDate

/**
 * 金句页。
 *
 * ## 为什么每条都必须带日期与版面
 *
 * 网络流传的“人民日报金句”有大量伪造与移花接木（详见 [GoldenQuote] 的类注释与
 * `assets/quotes.json` 的 `_comment`）。判定标准是「无法在官方渠道按日期版次找到原文的，
 * 均视为伪造」，所以这里每条都渲染《人民日报》+ 日期 + 版面，并给出可点开的来源页面，
 * 让读者自己回原文核对——不替语料背书。
 *
 * 语料是**静态内置**的：人民网 RSS 实测停在 2025-06-05、报纸站返回跳转壳，
 * 没有可达的权威在线源，做成在线栏目只会永远空着。
 */
@Composable
fun QuotesScreen(
    tabs: List<CapsuleTab>,
    selectedTab: Int,
    lang: AppLanguage,
    onTabSelected: (Int) -> Unit,
    isFavorite: (String) -> Boolean,
    onToggleFavorite: (GoldenQuote) -> Unit,
) {
    val c = MoyunTheme.colors
    val context = LocalContext.current
    // 首帧先用内置语料避免闪空，随后与在线源合并（失败自动降级缓存/内置）
    var all by remember { mutableStateOf(QuoteFeed.load(context)) }
    var syncNote by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        val r = QuoteFeed.loadMerged(context)
        all = r.quotes
        syncNote = when (r.from) {
            QuoteRemote.SyncResult.Source.NETWORK -> "在线已同步 ${r.quotes.size} 条"
            QuoteRemote.SyncResult.Source.CACHE -> "网络不可用，使用离线缓存 ${r.quotes.size} 条"
            QuoteRemote.SyncResult.Source.NONE -> "在线源不可用，使用内置语料 ${r.quotes.size} 条"
        }
    }
    val today = remember { LocalDate.now() }
    val daily = remember(all) { QuoteFeed.ofDay(all, today.toEpochDay()) }
    val topics = remember(all) { listOf("全部") + QuoteFeed.topics(all) }
    var topic by remember { mutableStateOf("全部") }

    val shown = remember(all, topic) {
        if (topic == "全部") all else all.filter { it.topic == topic }
    }

    MoyunScaffold(
        title = UiText.of(lang, UiText.K_QUOTES_TITLE),
        subtitle = UiText.of(lang, UiText.K_QUOTES_SUB),
        tabs = tabs,
        selectedTab = selectedTab,
        onTabSelected = onTabSelected
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (all.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("金句语料未就绪", style = MaterialTheme.typography.bodySmall, color = c.labelTertiary)
                }
                return@Column
            }

            daily?.let {
                QuoteCard(
                    quote = it,
                    lang = lang,
                    emphasized = true,
                    favorite = isFavorite(it.id),
                    onToggleFavorite = { onToggleFavorite(it) },
                    onVerify = { openUrl(context, it.verifyUrl) },
                    labelToday = "${today.monthValue} 月 ${today.dayOfMonth} 日",
                )
            }

            syncNote?.let { note ->
                Text(
                    text = note,
                    style = MaterialTheme.typography.labelSmall,
                    color = c.labelTertiary,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp),
                )
            }

            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(topics) { name ->
                    val on = name == topic
                    Box(
                        Modifier.clickable { topic = name }
                            .background(if (on) c.accent else c.container8, RoundedCornerShape(999.dp))
                            .padding(horizontal = 12.dp, vertical = 7.dp)
                    ) {
                        Text(name, style = MaterialTheme.typography.labelMedium, color = if (on) c.onAccent else c.labelSecondary)
                    }
                }
            }

            LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(shown, key = { it.id }) { q ->
                    QuoteCard(
                        quote = q,
                        lang = lang,
                        emphasized = false,
                        favorite = isFavorite(q.id),
                        onToggleFavorite = { onToggleFavorite(q) },
                        onVerify = { openUrl(context, q.verifyUrl) },
                        labelToday = null,
                    )
                }
            }
        }
    }
}

@Composable
private fun QuoteCard(
    quote: GoldenQuote,
    lang: AppLanguage,
    emphasized: Boolean,
    favorite: Boolean,
    onToggleFavorite: () -> Unit,
    onVerify: () -> Unit,
    labelToday: String?,
) {
    val c = MoyunTheme.colors

    // 外语档位才走在线翻译；失败降级为原文并如实标注，不静默显示半截译文
    val display by produceState(initialValue = quote.text, key1 = quote.id, key2 = lang) {
        value = when (lang) {
            AppLanguage.TRADITIONAL -> ScriptConverter.toTraditional(quote.text)
            AppLanguage.ENGLISH, AppLanguage.FRENCH ->
                TranslateClient.translate(quote.text, lang).text
            AppLanguage.SIMPLIFIED -> quote.text
        }
    }

    val sourceLabel = remember(lang, quote) {
        when (lang) {
            AppLanguage.TRADITIONAL -> ScriptConverter.toTraditional(quote.sourceLabel())
            else -> quote.sourceLabel()
        }
    }

    Column(
        Modifier.fillMaxWidth()
            .background(if (emphasized) c.accentContainer else c.card, RoundedCornerShape(16.dp))
            .padding(if (emphasized) 20.dp else 14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                if (emphasized) Icons.Rounded.AutoStories else Icons.Rounded.Description,
                contentDescription = null,
                tint = if (emphasized) c.accent else c.labelTertiary,
                modifier = Modifier.size(if (emphasized) 20.dp else 15.dp)
            )
            Spacer(Modifier.width(6.dp))
            if (labelToday != null) {
                Text(labelToday, style = MaterialTheme.typography.labelMedium, color = c.accent)
            } else if (quote.topic.isNotBlank()) {
                MoyunBadge(text = quote.topic, color = c.accent)
            }
            Spacer(Modifier.weight(1f))
            Box(
                Modifier.size(30.dp).clickable(onClick = onToggleFavorite),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (favorite) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                    contentDescription = if (favorite) "已收藏" else "收藏",
                    tint = if (favorite) c.accent else c.labelTertiary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        Spacer(Modifier.height(if (emphasized) 12.dp else 8.dp))
        Text(
            text = display,
            style = if (emphasized) MaterialTheme.typography.titleLarge else MaterialTheme.typography.bodyLarge,
            color = c.labelPrimary,
            maxLines = if (emphasized) 8 else 4,
            overflow = TextOverflow.Ellipsis
        )

        Spacer(Modifier.height(10.dp))
        Text(
            text = buildString {
                append("—— ")
                append(sourceLabel)
                val byline = quote.byline()
                if (byline.isNotBlank()) append("  ").append(byline)
            },
            style = MaterialTheme.typography.labelSmall,
            color = c.labelSecondary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )

        // 加工痕迹必须显式声明：机翻与机转都不能冒充原文
        when (lang) {
            AppLanguage.ENGLISH, AppLanguage.FRENCH -> {
                Spacer(Modifier.height(6.dp))
                MoyunBadge(text = UiText.of(lang, UiText.K_MACHINE_TRANS), color = c.warning)
            }
            AppLanguage.TRADITIONAL -> {
                Spacer(Modifier.height(6.dp))
                MoyunBadge(text = UiText.of(lang, UiText.K_MACHINE_CONVERT), color = c.warning)
            }
            AppLanguage.SIMPLIFIED -> Unit
        }

        if (quote.verifyUrl.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.clickable(onClick = onVerify)
            ) {
                Icon(Icons.Rounded.OpenInNew, contentDescription = null, tint = c.accent, modifier = Modifier.size(13.dp))
                Spacer(Modifier.width(4.dp))
                Text(
                    text = UiText.of(lang, UiText.K_VERIFY) + " · " + quote.verifyUrl.removePrefix("https://").substringBefore('/'),
                    style = MaterialTheme.typography.labelSmall,
                    color = c.accent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

private fun openUrl(context: android.content.Context, url: String) {
    if (url.isBlank()) return
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
}
