package com.notebook.dlam.literature.ui.screens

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
import androidx.compose.material.icons.rounded.Article
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.background
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.notebook.dlam.literature.data.model.Poem
import com.notebook.dlam.literature.data.model.PoetryDomain
import com.notebook.dlam.literature.data.poetry.PoetryCollection
import com.notebook.dlam.literature.data.poetry.PoetryShard
import com.notebook.dlam.literature.data.repository.PoetryRepository
import com.notebook.dlam.literature.util.NetworkResult
import com.moyun.ui.component.AuroraCard
import com.moyun.ui.component.MoyunBadge
import com.moyun.ui.component.MoyunCard
import com.moyun.ui.scaffold.CapsuleTab
import com.moyun.ui.scaffold.MoyunScaffold
import com.moyun.ui.theme.MoyunTheme

/**
 * 古典语料页：诗词 / 散文 / 剧本。
 *
 * 两个诚实设计：
 * 1. **未验证语料如实标注**。清单 `verified=false` 只说明「体积与地址真实、内部结构未抽样确认」。
 *    这类分片不默认加载；若加载后解析出 0 条，提示「结构未验证」而不是「本集无内容」。
 * 2. **不假装加载全库**。整库 364 分片 / 143.2MB，默认每集只加载前几片已验证分片，
 *    页面写出「已加载 N / 共 M 分片」，点「继续加载」才真的去拉下一批。
 */
@Composable
fun PoetryScreen(
    tabs: List<CapsuleTab>,
    selectedTab: Int,
    onTabSelected: (Int) -> Unit,
    lang: com.notebook.dlam.literature.util.AppLanguage = com.notebook.dlam.literature.util.AppLanguage.SIMPLIFIED,
    repository: PoetryRepository,
) {
    val c = MoyunTheme.colors
    val manifest = remember(repository) { repository.manifest }
    var domain by remember { mutableStateOf(PoetryDomain.POETRY) }
    var openKey by remember { mutableStateOf<String?>(null) }
    val collections = remember(manifest, domain) { manifest.byDomain(domain) }

    MoyunScaffold(
        title = "古典语料",
        subtitle = "chinese-poetry（MIT）· ${manifest.totalShards} 分片 / " +
            "%.1f MB，按分片按需加载".format(manifest.totalBytes / 1048576.0),
        tabs = tabs,
        selectedTab = selectedTab,
        onTabSelected = onTabSelected,
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(PoetryDomain.entries.toList(), key = { it.name }) { d ->
                    val on = d == domain
                    Box(
                        Modifier
                            .clickable { domain = d; openKey = null }
                            .background(if (on) c.accent else c.container8, RoundedCornerShape(999.dp))
                            .padding(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Text(d.label, style = MaterialTheme.typography.labelMedium, color = if (on) c.onAccent else c.labelSecondary)
                    }
                }
            }

            val current = openKey?.let { k -> collections.firstOrNull { it.key == k } }
            if (current == null) {
                LazyColumn(
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (collections.isEmpty()) {
                        item { Text("该域暂无已入库语料", style = MaterialTheme.typography.bodySmall, color = c.labelTertiary) }
                    }
                    items(collections, key = { it.key }) { col ->
                        CollectionCard(col) { openKey = col.key }
                    }
                }
            } else {
                CollectionReader(repository = repository, collection = current, onBack = { openKey = null })
            }
        }
    }
}

@Composable
private fun CollectionCard(col: PoetryCollection, onOpen: () -> Unit) {
    val c = MoyunTheme.colors
    MoyunCard(
        modifier = Modifier.fillMaxWidth(),
        onClick = onOpen,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = when (col.domain) {
                    PoetryDomain.POETRY -> Icons.Rounded.AutoStories
                    PoetryDomain.PROSE -> Icons.Rounded.Description
                    PoetryDomain.DRAMA -> Icons.Rounded.Article
                },
                contentDescription = null, tint = c.accent, modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(col.displayName, style = MaterialTheme.typography.titleSmall, color = c.labelPrimary)
                Spacer(Modifier.height(2.dp))
                Text(
                    "${col.domain.label} · ${col.fileCount} 分片 · %.1f MB".format(col.totalBytes / 1048576.0),
                    style = MaterialTheme.typography.labelSmall, color = c.labelTertiary,
                )
            }
            if (col.verifiedCount < col.fileCount) {
                MoyunBadge(text = "已验证 ${col.verifiedCount}/${col.fileCount}", color = c.warning)
                Spacer(Modifier.width(6.dp))
            }
            Icon(Icons.Rounded.KeyboardArrowRight, null, tint = c.labelTertiary, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
private fun CollectionReader(repository: PoetryRepository, collection: PoetryCollection, onBack: () -> Unit) {
    val c = MoyunTheme.colors
    val verified = remember(collection) { collection.verifiedShards }

    var poems by remember(collection.key) { mutableStateOf<List<Poem>>(emptyList()) }
    var loadedShards by remember(collection.key) { mutableIntStateOf(0) }
    var loading by remember(collection.key) { mutableStateOf(true) }
    // 结构未验证的分片默认不加载；用户可显式拉取，拉取后若解析为空会明确提示
    var unverifiedPoems by remember(collection.key) { mutableStateOf<List<Poem>>(emptyList()) }
    var unverifiedNotice by remember(collection.key) { mutableStateOf<String?>(null) }
    var unverifiedLoading by remember(collection.key) { mutableStateOf(false) }
    var notice by remember(collection.key) { mutableStateOf<String?>(null) }
    var reading by remember(collection.key) { mutableStateOf<Poem?>(null) }
    var reloadKey by remember(collection.key) { mutableIntStateOf(0) }

    // 首次进入加载一批；点「继续加载」只增量拉 nextBatch，不重复拉已加载的
    LaunchedEffect(collection.key, reloadKey) {
        loading = true; notice = null
        val batch = if (reloadKey == 0) verified.take(PoetryRepository.DEFAULT_SHARDS)
        else verified.take(loadedShards + PoetryRepository.DEFAULT_SHARDS).drop(loadedShards)
        if (batch.isEmpty()) { loading = false; return@LaunchedEffect }
        val outcomes = repository.loadShards(batch)
        val fresh = outcomes.flatMap { it.poems }
        poems = (poems + fresh).distinctBy { it.key() }
        loadedShards += batch.size
        notice = outcomes.filter { it.failed }
            .joinToString("；") { "${it.displayName}：${it.error}" }
            .ifBlank { null }
        if (poems.isEmpty() && notice == null && outcomes.any { it.poems.isEmpty() }) {
            notice = "分片下载成功但未解析出条目，可能是结构未验证或字段名不在兼容列表内"
        }
        loading = false
    }

    LaunchedEffect(unverifiedLoading) {
        if (!unverifiedLoading) return@LaunchedEffect
        val batch = collection.shards.filter { !it.verified }.take(PoetryRepository.DEFAULT_SHARDS)
        val outcomes = repository.loadShards(batch)
        unverifiedPoems = outcomes.flatMap { it.poems }.distinctBy { it.key() }
        unverifiedNotice = if (unverifiedPoems.isEmpty()) {
            "这些分片下载成功但未解析出条目：结构未验证，字段名可能不在兼容列表内"
        } else null
        unverifiedLoading = false
    }

    reading?.let { PoemDetail(poem = it, onBack = { reading = null }); return }

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "${collection.displayName} · ${poems.size} 首 · 已加载 $loadedShards/${verified.size} 验证分片",
                    style = MaterialTheme.typography.titleSmall,
                    color = c.labelPrimary,
                    modifier = Modifier.weight(1f),
                    maxLines = 2,
                )
                Text("返回", style = MaterialTheme.typography.labelMedium, color = c.accent, modifier = Modifier.clickable(onClick = onBack).padding(horizontal = 6.dp, vertical = 4.dp))
            }
        }
        if (verified.isEmpty()) {
            item { MoyunBadge(text = "本集全部分片结构未验证，未默认加载", color = c.warning) }
        }
        val unverified = collection.shards.filter { !it.verified }
        if (unverified.isNotEmpty()) {
            item {
                Column {
                    Text(
                        text = if (unverifiedLoading) "正在拉取未验证分片…"
                        else "加载未验证分片（${unverified.size} 个，结构未抽样确认）",
                        style = MaterialTheme.typography.labelMedium,
                        color = c.accent,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = !unverifiedLoading) {
                                unverifiedLoading = true
                                unverifiedNotice = null
                            }
                            .padding(vertical = 10.dp),
                    )
                    unverifiedNotice?.let {
                        Text(it, style = MaterialTheme.typography.labelSmall, color = c.warning)
                    }
                }
            }
        }
        notice?.let { msg ->
            item {
                AuroraCard(title = "加载提示", subtitle = msg) {
                    Row(Modifier.clickable { reloadKey++ }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Refresh, null, tint = c.accent, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("重试本批", style = MaterialTheme.typography.labelMedium, color = c.accent)
                    }
                }
            }
        }
        when {
            loading && poems.isEmpty() -> item {
                Box(Modifier.fillMaxWidth().height(160.dp), contentAlignment = Alignment.Center) {
                    Text("正在拉取分片…", style = MaterialTheme.typography.bodySmall, color = c.labelTertiary)
                }
            }
            poems.isEmpty() && verified.isEmpty() -> Unit
            poems.isEmpty() -> item { Text("本批分片没有可解析内容", style = MaterialTheme.typography.bodySmall, color = c.labelTertiary) }
            else -> {
                items(poems + unverifiedPoems, key = { it.key() }) { p -> PoemRow(p) { reading = p } }
                if (loadedShards < verified.size) {
                    item {
                        Text(
                            text = "继续加载分片（剩 ${verified.size - loadedShards}）",
                            style = MaterialTheme.typography.labelMedium,
                            color = c.accent,
                            modifier = Modifier.fillMaxWidth().clickable { reloadKey++ }.padding(vertical = 12.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PoemRow(poem: Poem, onOpen: () -> Unit) {
    val c = MoyunTheme.colors
    MoyunCard(modifier = Modifier.fillMaxWidth(), onClick = onOpen) {
        Text(poem.title, style = MaterialTheme.typography.titleSmall, color = c.labelPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        val sub = listOfNotNull(poem.byline().ifBlank { null }, poem.contextLabel().ifBlank { null }).joinToString(" · ")
        if (sub.isNotBlank()) {
            Spacer(Modifier.height(3.dp))
            Text(sub, style = MaterialTheme.typography.labelSmall, color = c.labelTertiary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.height(6.dp))
        Text(
            poem.lines.take(2).joinToString(" "),
            style = MaterialTheme.typography.bodySmall, color = c.labelSecondary,
            maxLines = 2, overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun PoemDetail(poem: Poem, onBack: () -> Unit) {
    val c = MoyunTheme.colors
    LazyColumn(
        contentPadding = PaddingValues(start = 22.dp, end = 22.dp, top = 14.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        item {
            Text(poem.title, style = MaterialTheme.typography.headlineSmall, color = c.labelPrimary)
            Spacer(Modifier.height(6.dp))
            Text(
                listOfNotNull(poem.byline().ifBlank { null }, poem.collection).joinToString(" · "),
                style = MaterialTheme.typography.labelSmall, color = c.labelTertiary,
            )
            Spacer(Modifier.height(18.dp))
        }
        items(poem.lines.size) { i ->
            Text(
                poem.lines[i],
                style = MaterialTheme.typography.bodyLarge,
                color = c.labelPrimary,
                modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
            )
        }
        poem.extra["comment"]?.let { cm ->
            item {
                Spacer(Modifier.height(14.dp))
                val parts = cm.split("\n").filter { it.isNotBlank() }
                AuroraCard(title = "批注", subtitle = "") {
                    parts.forEach { Text(it, style = MaterialTheme.typography.bodySmall, color = c.labelSecondary) }
                }
            }
        }
        poem.extra["abstract"]?.let { ab ->
            item {
                Spacer(Modifier.height(14.dp))
                AuroraCard(title = "集子简介", subtitle = "") {
                    Text(ab, style = MaterialTheme.typography.bodySmall, color = c.labelSecondary)
                }
            }
        }
        item {
            Spacer(Modifier.height(12.dp))
            Text("返回", style = MaterialTheme.typography.labelMedium, color = c.accent, modifier = Modifier.clickable(onClick = onBack).padding(vertical = 8.dp))
        }
    }
}
