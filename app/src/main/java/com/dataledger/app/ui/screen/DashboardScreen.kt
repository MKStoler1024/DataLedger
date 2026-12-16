package com.dataledger.app.ui.screen

import android.content.res.Configuration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.DataUsage
import androidx.compose.material.icons.outlined.SimCard
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.dataledger.app.data.QuotaItem
import com.dataledger.app.data.UsageCategory
import com.dataledger.app.data.category
import com.dataledger.app.ledger.CarrierDashboard
import com.dataledger.app.ledger.LedgerEngine
import com.dataledger.app.ledger.QuotaSummary
import com.dataledger.app.sms.SimCard
import com.dataledger.app.sms.SimCards
import com.dataledger.app.ui.DashboardUiState
import com.dataledger.app.ui.components.EmptyState
import com.dataledger.app.ui.components.ErrorState
import com.dataledger.app.ui.components.LoadingView
import com.dataledger.app.ui.components.QuotaItemRow
import com.dataledger.app.ui.preview.previewCarriers
import com.dataledger.app.ui.theme.DataLedgerTheme
import com.dataledger.app.ui.theme.LocalSpacing
import com.dataledger.app.ui.util.formatMB
import com.dataledger.app.ui.util.formatMinutes
import com.dataledger.app.ui.util.sizeTexts

// TopAppBar 在 material3 1.5.0 中为 ExperimentalMaterial3Api
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    state: DashboardUiState,
    onNavigateToQuery: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var sims by remember { mutableStateOf(SimCards.active(context)) }
    // 授予通话权限后从设置/查询页返回时刷新 SIM 列表
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) sims = SimCards.active(context)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val periodLabel = (state as? DashboardUiState.Content)?.carriers?.firstOrNull()?.periodKey
        ?.let { "$it 账期" } ?: "运营商短信账本"

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("流量账本")
                        Text(
                            text = if (sims.isNotEmpty()) sims.joinToString(" / ") { it.displayName } else periodLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                },
            )
        },
        floatingActionButton = {
            if (state is DashboardUiState.Content) {
                FloatingActionButton(onClick = onNavigateToQuery) {
                    Icon(Icons.Filled.Search, contentDescription = "短信查询")
                }
            }
        },
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            when (state) {
                DashboardUiState.Loading -> LoadingView()
                DashboardUiState.Empty -> EmptyState(
                    title = "还没有流量数据",
                    description = "发送一次短信查询即可。",
                    actionLabel = "去查询",
                    onAction = onNavigateToQuery,
                )
                is DashboardUiState.Error -> ErrorState(message = state.message, onRetry = onRetry)
                is DashboardUiState.Content -> DashboardContent(
                    carriers = state.carriers,
                    sims = sims,
                    onNavigateToQuery = onNavigateToQuery,
                )
            }
        }
    }
}

private fun simLabel(sims: List<SimCard>, subId: Int?): String? {
    if (subId == null) return null
    val sim = sims.firstOrNull { it.subId == subId }
    return if (sim != null) "卡${sim.slotIndex + 1}" else "卡"
}

@Composable
private fun DashboardContent(
    carriers: List<CarrierDashboard>,
    sims: List<SimCard>,
    onNavigateToQuery: () -> Unit,
) {
    val spacing = LocalSpacing.current
    val engine = remember { LedgerEngine() }
    var categoryName by rememberSaveable { mutableStateOf("ALL") }
    var simFilter by rememberSaveable { mutableStateOf(-1) }
    val selectedCategory = categoryName.takeIf { it != "ALL" }?.let { UsageCategory.valueOf(it) }
    val selectedSimId: Int? = simFilter.takeIf { it >= 0 }
    val unattributedOnly = simFilter == -2

    val rows = remember(carriers, selectedCategory, simFilter) {
        carriers
            .filter {
                when {
                    unattributedOnly -> it.simSubId == null
                    selectedSimId != null -> it.simSubId == selectedSimId
                    else -> true
                }
            }
            .map { d ->
                val all = d.snapshot?.items.orEmpty()
                val items = if (selectedCategory == null) all else all.filter { it.category() == selectedCategory }
                Triple(d, engine.summarizeItems(items, d.summary.purchaseMB), items)
            }
    }
    val hasUnattributed = remember(carriers) {
        carriers.any { it.simSubId == null && it.snapshot != null }
    }
    // 选中的卡还没有任何快照时给出占位（便于双卡用户知道去哪张卡查询）
    val missingSims = remember(carriers, sims, simFilter, selectedCategory) {
        if (selectedCategory != null || unattributedOnly) emptyList()
        else sims.filter { sim ->
            (selectedSimId == null || selectedSimId == sim.subId) &&
                carriers.none { it.simSubId == sim.subId }
        }
    }
    val summaries = rows.map { it.second }
    val totalRemainingMB = summaries.sumOf { it.remainingMB }
    val totalUsedMB = summaries.sumOf { it.usedMB }
    val totalMB = summaries.sumOf { it.totalMB }
    val carryoverRemaining = summaries.sumOf { it.carryoverRemainingMB }
    val voiceTotal = summaries.sumOf { it.voiceTotalMinutes }
    val voiceUsed = summaries.sumOf { it.voiceUsedMinutes }
    val totalPurchase = summaries.sumOf { it.purchaseMB }
    val directionalTotal = summaries.sumOf { it.directionalTotalMB }
    val directionalUsed = summaries.sumOf { it.directionalUsedMB }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = spacing.lg,
            end = spacing.lg,
            top = spacing.sm,
            bottom = spacing.fabClearance,
        ),
        verticalArrangement = Arrangement.spacedBy(spacing.sm),
    ) {
        item(key = "hero", contentType = "hero") {
            HeroCard(
                category = selectedCategory,
                remainingMB = totalRemainingMB,
                usedMB = totalUsedMB,
                totalMB = totalMB,
                carryoverRemainingMB = carryoverRemaining,
                voiceTotal = voiceTotal,
                voiceUsed = voiceUsed,
                purchaseMB = totalPurchase,
                directionalTotal = directionalTotal,
                directionalUsed = directionalUsed,
            )
        }

        item(key = "categories", contentType = "chips") {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                val options = listOf<UsageCategory?>(null) + UsageCategory.entries
                items(options, key = { it?.name ?: "ALL" }) { category ->
                    val selected = selectedCategory == category
                    FilterChip(
                        selected = selected,
                        onClick = { categoryName = category?.name ?: "ALL" },
                        label = { Text(category?.label ?: "全部") },
                        leadingIcon = if (selected) {
                            {
                                Icon(
                                    Icons.Filled.Check,
                                    contentDescription = null,
                                    modifier = Modifier.size(FilterChipDefaults.IconSize),
                                )
                            }
                        } else null,
                    )
                }
            }
        }

        if (sims.size > 1) {
            item(key = "sim-filter", contentType = "chips") {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                    item(key = "sim-all") {
                        val selected = simFilter == -1
                        FilterChip(
                            selected = selected,
                            onClick = { simFilter = -1 },
                            label = { Text("全部 SIM 卡") },
                            leadingIcon = if (selected) {
                                {
                                    Icon(
                                        Icons.Filled.Check,
                                        contentDescription = null,
                                        modifier = Modifier.size(FilterChipDefaults.IconSize),
                                    )
                                }
                            } else null,
                        )
                    }
                    items(sims, key = { "sim-${it.subId}" }) { sim ->
                        val selected = selectedSimId == sim.subId
                        FilterChip(
                            selected = selected,
                            onClick = { simFilter = sim.subId },
                            label = { Text(sim.displayName) },
                            leadingIcon = if (selected) {
                                {
                                    Icon(
                                        Icons.Filled.Check,
                                        contentDescription = null,
                                        modifier = Modifier.size(FilterChipDefaults.IconSize),
                                    )
                                }
                            } else null,
                        )
                    }
                    if (hasUnattributed) {
                        item(key = "sim-unattributed") {
                            val selected = unattributedOnly
                            FilterChip(
                                selected = selected,
                                onClick = { simFilter = -2 },
                                label = { Text("未区分卡") },
                                leadingIcon = if (selected) {
                                    {
                                        Icon(
                                            Icons.Filled.Check,
                                            contentDescription = null,
                                            modifier = Modifier.size(FilterChipDefaults.IconSize),
                                        )
                                    }
                                } else null,
                            )
                        }
                    }
                }
            }
        }

        missingSims.forEach { sim ->
            item(key = "missing-${sim.subId}", contentType = "carrier") {
                Card(
                    onClick = onNavigateToQuery,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(spacing.lg),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Outlined.SimCard,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Column(modifier = Modifier.weight(1f).padding(start = spacing.sm)) {
                            Text(
                                text = sim.displayName,
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Text(
                                text = "还没有该卡的查询数据，点击去查询",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }

        rows.forEach { (dashboard, summary, items) ->
            val sim = simLabel(sims, dashboard.simSubId)
            item(key = "carrier-${dashboard.carrier.name}-${dashboard.simSubId}", contentType = "carrier") {
                CarrierSummaryCard(dashboard = dashboard, summary = summary, simLabel = sim)
            }
            item(key = "header-${dashboard.carrier.name}-${dashboard.simSubId}", contentType = "header") {
                Text(
                    text = buildString {
                        sim?.let { append(it).append(" · ") }
                        append(dashboard.carrier.displayName)
                        append(" · 套餐明细")
                    },
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = spacing.sm),
                )
            }
            item(key = "details-${dashboard.carrier.name}-${dashboard.simSubId}", contentType = "details") {
                if (items.isEmpty()) {
                    Text(
                        text = if (dashboard.snapshot == null) "还没有查询数据"
                        else "该分类下暂无套餐数据",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = spacing.sm),
                    )
                } else {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(horizontal = spacing.lg, vertical = spacing.xs)) {
                            items.forEachIndexed { index, item ->
                                if (index > 0) HorizontalDivider()
                                QuotaItemRow(item = item)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroCard(
    category: UsageCategory?,
    remainingMB: Double,
    usedMB: Double,
    totalMB: Double,
    carryoverRemainingMB: Double,
    voiceTotal: Double,
    voiceUsed: Double,
    purchaseMB: Double,
    directionalTotal: Double = 0.0,
    directionalUsed: Double = 0.0,
) {
    val spacing = LocalSpacing.current
    val isVoice = category == UsageCategory.VOICE
    val isOther = category == UsageCategory.SMS || category == UsageCategory.BROADBAND
    val size = sizeTexts(totalMB, usedMB)
    val mainText = when {
        isOther -> "—"
        isVoice -> formatMinutes((voiceTotal - voiceUsed).coerceAtLeast(0.0))
        else -> size.remaining
    }
    val usedText = when {
        isOther -> "—"
        isVoice -> formatMinutes(voiceUsed)
        else -> size.used
    }
    val totalText = when {
        isOther -> "—"
        isVoice -> formatMinutes(voiceTotal)
        else -> size.total
    }
    val progress = when {
        isOther -> 0f
        isVoice -> if (voiceTotal > 0) (voiceUsed / voiceTotal).coerceIn(0.0, 1.0).toFloat() else 0f
        else -> if (totalMB > 0) (usedMB / totalMB).coerceIn(0.0, 1.0).toFloat() else 0f
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ),
    ) {
        Column(
            modifier = Modifier.padding(spacing.xl),
            verticalArrangement = Arrangement.spacedBy(spacing.sm),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (category == null) "本月剩余流量" else "${category.label}剩余",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(mainText, style = MaterialTheme.typography.displayMedium)
                }
                Surface(
                    shape = MaterialTheme.shapes.extraLarge,
                    color = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(spacing.fabClearance),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Outlined.DataUsage,
                            contentDescription = null,
                            modifier = Modifier.padding(spacing.lg),
                        )
                    }
                }
            }
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { contentDescription = "本月已用比例" },
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(spacing.xl),
            ) {
                MiniStat("已用", usedText)
                MiniStat("总量", totalText)
                if (category == null || category == UsageCategory.DATA) {
                    MiniStat("结转剩余", formatMB(carryoverRemainingMB))
                }
            }
            if (directionalTotal > 0 && (category == null || category == UsageCategory.DATA)) {
                val dir = sizeTexts(directionalTotal, directionalUsed)
                Text(
                    text = "定向流量剩余 ${dir.remaining}（已用 ${dir.used} / 总量 ${dir.total}）",
                    style = MaterialTheme.typography.bodySmall,
                )
                LinearProgressIndicator(
                    progress = { (directionalUsed / directionalTotal).coerceIn(0.0, 1.0).toFloat() },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (category == null && purchaseMB > 0) {
                Text(
                    text = "本账期套餐外购买 ${formatMB(purchaseMB)}",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

@Composable
private fun MiniStat(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelMedium)
        Text(value, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun CarrierSummaryCard(
    dashboard: CarrierDashboard,
    summary: QuotaSummary,
    simLabel: String?,
) {
    val spacing = LocalSpacing.current
    val s = summary
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(spacing.lg),
            verticalArrangement = Arrangement.spacedBy(spacing.xs),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Outlined.SimCard,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
                Column(modifier = Modifier.weight(1f).padding(start = spacing.sm)) {
                    Text(
                        text = buildString {
                            simLabel?.let { append(it).append(" · ") }
                            append(dashboard.carrier.displayName)
                        },
                        style = MaterialTheme.typography.titleLarge,
                    )
                    Text(
                        text = buildString {
                            if (dashboard.isStale) append("上期数据 · 需重新查询")
                            else append("账期 ${dashboard.periodKey}")
                            if (s.purchaseMB > 0) append(" · 套餐外购买 ${formatMB(s.purchaseMB)}")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (dashboard.isStale) MaterialTheme.colorScheme.error
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (s.totalMB > 0) {
                val size = sizeTexts(s.totalMB, s.usedMB)
                Text("${size.remaining} 剩余", style = MaterialTheme.typography.headlineMedium)
                LinearProgressIndicator(
                    progress = { (s.usedMB / s.totalMB).coerceIn(0.0, 1.0).toFloat() },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = spacing.xs)
                        .semantics { contentDescription = "${dashboard.carrier.displayName}套餐已用比例" },
                )
                Text(
                    text = "已用 ${size.used} / 总量 ${size.total}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (s.carryoverTotalMB > 0) {
                    Text(
                        text = "含上月结转 ${formatMB(s.carryoverTotalMB)}，剩余 ${formatMB(s.carryoverRemainingMB)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (s.directionalTotalMB > 0) {
                val dir = sizeTexts(s.directionalTotalMB, s.directionalUsedMB)
                Text(
                    text = "定向流量剩余 ${dir.remaining}（已用 ${dir.used} / 总量 ${dir.total}）",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                LinearProgressIndicator(
                    progress = { (s.directionalUsedMB / s.directionalTotalMB).coerceIn(0.0, 1.0).toFloat() },
                    modifier = Modifier.fillMaxWidth().padding(top = spacing.xxs),
                )
            }
            if (s.voiceTotalMinutes > 0) {
                Text(
                    text = "通话已用 ${formatMinutes(s.voiceUsedMinutes)} / ${formatMinutes(s.voiceTotalMinutes)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (s.totalMB == 0.0 && s.voiceTotalMinutes == 0.0 && s.itemCount == 0) {
                Text(
                    text = "该分类下暂无数据",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            val hint = dashboard.snapshot?.aiHint
            if (!hint.isNullOrBlank()) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.fillMaxWidth().padding(top = spacing.xs),
                ) {
                    Text(
                        text = "AI 提示：$hint",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(spacing.sm),
                    )
                }
            }
        }
    }
}

@Preview(name = "浅色", showBackground = true)
@Preview(name = "深色", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun DashboardContentPreview() {
    DataLedgerTheme(dynamicColor = false) {
        DashboardScreen(
            state = DashboardUiState.Content(previewCarriers()),
            onNavigateToQuery = {},
            onRetry = {},
        )
    }
}
