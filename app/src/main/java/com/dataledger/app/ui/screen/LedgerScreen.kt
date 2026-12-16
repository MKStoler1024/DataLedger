package com.dataledger.app.ui.screen

import android.content.Intent
import android.content.res.Configuration
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.dataledger.app.data.Carrier
import com.dataledger.app.data.LedgerRecord
import com.dataledger.app.data.RecordKind
import com.dataledger.app.monitor.AppUsage
import com.dataledger.app.monitor.LocalUsageResult
import com.dataledger.app.sms.SimCard
import com.dataledger.app.sms.SimCards
import com.dataledger.app.ui.theme.DataLedgerTheme
import com.dataledger.app.ui.theme.LocalSpacing
import com.dataledger.app.ui.util.formatMB
import com.dataledger.app.ui.util.formatTimestamp
import kotlinx.coroutines.launch

/**
 * 「监控」页：
 * 1) 本机系统移动流量（NetworkStatsManager，需「使用情况访问」权限）+ App 用量排行；
 * 2) 套餐外购买记录（手动记账）。
 */
// TopAppBar 在 material3 1.5.0 中为 ExperimentalMaterial3Api
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LedgerScreen(
    records: List<LedgerRecord>,
    localUsage: LocalUsageResult?,
    onRefreshLocalUsage: () -> Unit,
    onAddPurchase: (Carrier, Double, String, Int?) -> Unit,
    onDelete: (LedgerRecord) -> Unit,
    onUndoDelete: (LedgerRecord) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val spacing = LocalSpacing.current
    var showAdd by rememberSaveable { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var sims by remember { mutableStateOf(SimCards.active(context)) }

    LaunchedEffect(Unit) { onRefreshLocalUsage() }

    // 从系统「使用情况访问」设置页返回时自动刷新；同时刷新 SIM 列表
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                sims = SimCards.active(context)
                onRefreshLocalUsage()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Scaffold(
        modifier = modifier,
        topBar = { TopAppBar(title = { Text("流量监控") }) },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            FloatingActionButton(onClick = { showAdd = true }) {
                Icon(Icons.Filled.Add, contentDescription = "记一笔套餐外购买")
            }
        },
    ) { padding ->
        val purchases = records
            .filter { it.kind == RecordKind.PURCHASE }
            .sortedByDescending { it.timestamp }

        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(
                start = spacing.lg,
                end = spacing.lg,
                top = spacing.sm,
                bottom = spacing.fabClearance,
            ),
            verticalArrangement = Arrangement.spacedBy(spacing.sm),
        ) {
            item(key = "local-title", contentType = "title") {
                Text("本机流量（系统统计）", style = MaterialTheme.typography.titleLarge)
            }
            item(key = "local-card", contentType = "local") {
                when (val usage = localUsage) {
                    null -> Card(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(spacing.lg),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(spacing.md),
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(spacing.xl))
                            Text("正在读取系统流量统计…", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    LocalUsageResult.NoPermission -> Card(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(spacing.lg),
                            verticalArrangement = Arrangement.spacedBy(spacing.sm),
                        ) {
                            Text("需要「使用情况访问」权限", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "用于读取系统统计的本机移动流量与 App 排行，与运营商短信余量互为校验。",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Button(
                                onClick = {
                                    runCatching {
                                        context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
                                    }
                                },
                                modifier = Modifier.fillMaxWidth(),
                            ) { Text("去开启权限") }
                        }
                    }
                    is LocalUsageResult.Error -> Card(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(spacing.lg),
                            verticalArrangement = Arrangement.spacedBy(spacing.sm),
                        ) {
                            Text("读取失败：${usage.message}", style = MaterialTheme.typography.bodyMedium)
                            OutlinedButton(onClick = onRefreshLocalUsage) { Text("重试") }
                        }
                    }
                    is LocalUsageResult.Ok -> LocalUsageCard(usage, sims)
                }
            }

            item(key = "purchase-title", contentType = "title") {
                Text(
                    text = "套餐外购买记录",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(top = spacing.lg),
                )
            }
            if (purchases.isEmpty()) {
                item(key = "purchase-empty", contentType = "status") {
                    Text(
                        text = "还没有记录，点击右下角记一笔套餐外购买（流量包/加油包等）。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                items(purchases, key = { it.id }, contentType = { "purchase" }) { record ->
                    val simLabel = record.subId?.let { id ->
                        sims.firstOrNull { it.subId == id }?.let { "SIM ${it.slotIndex + 1}" }
                    }
                    PurchaseRow(
                        record = record,
                        simLabel = simLabel,
                        onDelete = {
                            onDelete(record)
                            scope.launch {
                                val result = snackbarHostState.showSnackbar(
                                    message = "已删除这条记录",
                                    actionLabel = "撤销",
                                    duration = SnackbarDuration.Short,
                                )
                                if (result == SnackbarResult.ActionPerformed) onUndoDelete(record)
                            }
                        },
                    )
                }
            }
        }
    }

    if (showAdd) {
        AddPurchaseDialog(
            sims = sims,
            onDismiss = { showAdd = false },
            onConfirm = { carrier, amount, note, subId ->
                onAddPurchase(carrier, amount, note, subId)
                showAdd = false
            },
        )
    }
}

@Composable
private fun LocalUsageCard(usage: LocalUsageResult.Ok, sims: List<SimCard>) {
    val spacing = LocalSpacing.current
    val totalMB = usage.totalBytes / (1024.0 * 1024.0)
    val topMax = usage.apps.maxOfOrNull { it.bytes } ?: 0L
    val topSimMax = usage.perSim.maxOfOrNull { it.bytes } ?: 0L
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(spacing.lg),
            verticalArrangement = Arrangement.spacedBy(spacing.sm),
        ) {
            Text("本机移动数据已用", style = MaterialTheme.typography.titleMedium)
            Text(formatMB(totalMB), style = MaterialTheme.typography.headlineMedium)
            Text(
                text = "由系统 NetworkStatsManager 统计，本账期（按结算日）移动数据",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (sims.size > 1) {
                if (usage.perSim.isEmpty()) {
                    Text(
                        text = "当前机型未返回分卡用量，仅显示合计",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Text("按 SIM 卡", style = MaterialTheme.typography.titleMedium)
                    usage.perSim.forEach { su ->
                        val sim = sims.firstOrNull { it.subId == su.subId }
                        Column(verticalArrangement = Arrangement.spacedBy(spacing.xxs)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = sim?.displayName ?: "SIM",
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    text = formatMB(su.bytes / (1024.0 * 1024.0)),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (topSimMax > 0) {
                                LinearProgressIndicator(
                                    progress = { (su.bytes.toFloat() / topSimMax.toFloat()).coerceIn(0f, 1f) },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }
                }
            }
            if (usage.apps.isEmpty()) {
                Text(
                    text = "本账期暂无 App 用量记录",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Text("App 用量排行", style = MaterialTheme.typography.titleMedium)
                usage.apps.take(10).forEach { app ->
                    AppUsageRow(app = app, topBytes = topMax)
                }
            }
        }
    }
}

@Composable
private fun AppUsageRow(app: AppUsage, topBytes: Long) {
    val spacing = LocalSpacing.current
    Column(verticalArrangement = Arrangement.spacedBy(spacing.xxs)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = app.label,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = formatMB(app.bytes / (1024.0 * 1024.0)),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (topBytes > 0) {
            LinearProgressIndicator(
                progress = { (app.bytes.toFloat() / topBytes.toFloat()).coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun PurchaseRow(record: LedgerRecord, simLabel: String?, onDelete: () -> Unit) {
    val spacing = LocalSpacing.current
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = buildString {
                    simLabel?.let { append(it).append(" · ") }
                    append(record.carrier.displayName)
                    append(" · 套餐外购买")
                },
                style = MaterialTheme.typography.titleMedium,
            )
            val sub = formatTimestamp(record.timestamp) + if (record.note.isNotBlank()) " · ${record.note}" else ""
            Text(
                text = sub,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(formatMB(record.amount), style = MaterialTheme.typography.titleMedium)
        IconButton(onClick = onDelete) {
            Icon(Icons.Filled.Delete, contentDescription = "删除这条套餐外购买记录")
        }
    }
}

@Composable
private fun AddPurchaseDialog(
    sims: List<SimCard>,
    onDismiss: () -> Unit,
    onConfirm: (Carrier, Double, String, Int?) -> Unit,
) {
    val spacing = LocalSpacing.current
    var carrier by remember { mutableStateOf(Carrier.TELECOM) }
    var selectedSubId by remember { mutableStateOf(-1) }
    var amountText by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    val amount = amountText.toDoubleOrNull()
    val valid = amount != null && amount.isFinite() && amount > 0

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("记一笔套餐外购买") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                Text("运营商", style = MaterialTheme.typography.titleMedium)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                    items(Carrier.entries, key = { it.name }) { c ->
                        val selected = c == carrier
                        FilterChip(
                            selected = selected,
                            onClick = { carrier = c },
                            label = { Text(c.displayName) },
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
                if (sims.size > 1) {
                    Text("SIM 卡", style = MaterialTheme.typography.titleMedium)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                        item(key = "sim-default") {
                            val selected = selectedSubId == -1
                            FilterChip(
                                selected = selected,
                                onClick = { selectedSubId = -1 },
                                label = { Text("默认") },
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
                        items(sims, key = { it.subId }) { sim ->
                            val selected = selectedSubId == sim.subId
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    selectedSubId = sim.subId
                                    sim.carrier?.let { carrier = it }
                                },
                                label = { Text("SIM ${sim.slotIndex + 1}") },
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
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = { Text("流量（MB）") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("备注（可选，如加油包/流量包名）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val a = amount ?: return@TextButton
                    if (valid) onConfirm(carrier, a, note.trim(), selectedSubId.takeIf { it >= 0 && sims.size > 1 })
                },
                enabled = valid,
            ) {
                Text("保存", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

@Preview(name = "浅色", showBackground = true)
@Preview(name = "深色", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun MonitoringPreview() {
    DataLedgerTheme(dynamicColor = false) {
        LedgerScreen(
            records = listOf(
                LedgerRecord(1, Carrier.TELECOM, 1_800_000_000_000L, RecordKind.PURCHASE, 2048.0, "校园流量包"),
            ),
            localUsage = LocalUsageResult.Ok(
                totalBytes = 2L * 1024 * 1024 * 1024,
                apps = listOf(
                    AppUsage("com.tencent.mm", "微信", 1024L * 1024 * 1024),
                    AppUsage("com.ss.android.ugc.aweme", "抖音", 512L * 1024 * 1024),
                ),
            ),
            onRefreshLocalUsage = {},
            onAddPurchase = { _, _, _, _ -> },
            onDelete = {},
            onUndoDelete = {},
        )
    }
}
