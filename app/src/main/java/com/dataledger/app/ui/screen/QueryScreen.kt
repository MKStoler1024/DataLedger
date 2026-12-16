package com.dataledger.app.ui.screen

import android.Manifest
import android.content.pm.PackageManager
import android.content.res.Configuration
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.core.content.ContextCompat
import com.dataledger.app.data.Carrier
import com.dataledger.app.data.UsageSnapshot
import com.dataledger.app.ledger.LedgerEngine
import com.dataledger.app.ui.components.QuotaItemRow
import com.dataledger.app.ui.preview.previewCarriers
import com.dataledger.app.ui.theme.DataLedgerTheme
import com.dataledger.app.ui.theme.LocalSpacing
import com.dataledger.app.ui.util.formatMB
import com.dataledger.app.ui.util.formatMinutes
import com.dataledger.app.ui.util.formatTimestamp

/** 权限处理壳：未授权时请求 SEND_SMS + RECEIVE_SMS，授权后发送 */
@Composable
fun QueryScreen(
    onSend: (Carrier, String) -> Unit,
    snapshots: List<UsageSnapshot>,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var pending by remember { mutableStateOf<Pair<Carrier, String>?>(null) }
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val sendGranted = grants[Manifest.permission.SEND_SMS] == true
        val toSend = pending
        pending = null
        if (sendGranted && toSend != null) onSend(toSend.first, toSend.second)
    }

    QueryScaffold(
        snapshots = snapshots,
        modifier = modifier,
        onSend = { carrier, command ->
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.SEND_SMS) ==
                PackageManager.PERMISSION_GRANTED
            ) {
                onSend(carrier, command)
            } else {
                pending = carrier to command
                launcher.launch(
                    arrayOf(Manifest.permission.SEND_SMS, Manifest.permission.RECEIVE_SMS)
                )
            }
        },
    )
}

// TopAppBar 在 material3 1.5.0 中为 ExperimentalMaterial3Api
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QueryScaffold(
    snapshots: List<UsageSnapshot>,
    onSend: (Carrier, String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = LocalSpacing.current
    var selectedName by rememberSaveable { mutableStateOf(Carrier.TELECOM.name) }
    val selected = Carrier.valueOf(selectedName)
    var waitingSince by rememberSaveable { mutableStateOf(0L) }
    val latest = snapshots.filter { it.carrier == selected }.maxByOrNull { it.fetchedAt }
    val waiting = waitingSince > 0 && (latest == null || latest.fetchedAt < waitingSince)

    LaunchedEffect(latest?.fetchedAt, waitingSince) {
        if (waitingSince > 0 && latest != null && latest.fetchedAt >= waitingSince) {
            waitingSince = 0L
        }
    }

    Scaffold(
        modifier = modifier,
        topBar = { TopAppBar(title = { Text("短信查询") }) },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(spacing.lg),
            verticalArrangement = Arrangement.spacedBy(spacing.lg),
        ) {
            item(key = "select-title", contentType = "title") {
                Text("选择运营商", style = MaterialTheme.typography.titleMedium)
            }
            item(key = "select-row", contentType = "selector") {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                    items(Carrier.entries, key = { it.name }) { carrier ->
                        val isSelected = carrier.name == selectedName
                        FilterChip(
                            selected = isSelected,
                            onClick = { selectedName = carrier.name },
                            label = { Text(carrier.displayName) },
                            leadingIcon = if (isSelected) {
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

            item(key = "query-card", contentType = "card") {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(spacing.lg),
                        verticalArrangement = Arrangement.spacedBy(spacing.sm),
                    ) {
                        Text("${selected.displayName} 套餐余量", style = MaterialTheme.typography.titleLarge)
                        Text(
                            text = "发送 ${selected.dataQuery} 至 ${selected.smsNumber}，回复自动解析",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Button(
                            onClick = {
                                waitingSince = System.currentTimeMillis()
                                onSend(selected, selected.dataQuery)
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null)
                            Text(" 发送查询")
                        }
                        OutlinedButton(
                            onClick = { onSend(selected, selected.balanceQuery) },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("查询话费")
                        }
                    }
                }
            }

            item(key = "note", contentType = "note") {
                Text(
                    text = "发送后结果会自动显示在下方；AI 解析可能需要十几秒。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (waiting) {
                item(key = "waiting", contentType = "status") {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(spacing.lg),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(spacing.md),
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(spacing.xl))
                            Text(
                                text = "已发送，等待运营商回复…",
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                }
            } else {
                val snap = latest
                if (snap != null) {
                    item(key = "result-title", contentType = "title") {
                        Text(
                            text = "${selected.displayName} · 最近一次查询",
                            style = MaterialTheme.typography.titleLarge,
                        )
                    }
                    item(key = "result-summary", contentType = "summary") {
                        QueryResultCard(snap)
                    }
                    item(key = "result-meta", contentType = "meta") {
                        Text(
                            text = "查询时间：${formatTimestamp(snap.fetchedAt)} · 共 ${snap.items.size} 条",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    itemsIndexed(
                        items = snap.items,
                        key = { index, item -> "item-${snap.id}-$index-${item.resource}" },
                        contentType = { _, item -> if (item.isVoice) "voice" else "data" },
                    ) { _, item ->
                        QuotaItemRow(item = item)
                    }
                } else {
                    item(key = "no-result", contentType = "status") {
                        Text(
                            text = "还没有查询结果，点击上方「发送查询」后会显示在这里。",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun QueryResultCard(snapshot: UsageSnapshot) {
    val spacing = LocalSpacing.current
    val summary = remember(snapshot) { LedgerEngine().summarize(snapshot, 0.0) }
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(spacing.lg),
            verticalArrangement = Arrangement.spacedBy(spacing.xs),
        ) {
            Text(
                text = "剩余 ${formatMB(summary.remainingMB)}",
                style = MaterialTheme.typography.titleLarge,
            )
            Text(
                text = "已用 ${formatMB(summary.usedMB)} / 总量 ${formatMB(summary.totalMB)}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (summary.carryoverTotalMB > 0) {
                Text(
                    text = "含上月结转总量 ${formatMB(summary.carryoverTotalMB)}，剩余 ${formatMB(summary.carryoverRemainingMB)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (summary.voiceTotalMinutes > 0) {
                Text(
                    text = "通话已用 ${formatMinutes(summary.voiceUsedMinutes)} / ${formatMinutes(summary.voiceTotalMinutes)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            snapshot.aiHint?.takeIf { it.isNotBlank() }?.let { hint ->
                Text(
                    text = "AI 提示：$hint",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.secondary,
                )
            }
        }
    }
}

@Preview(name = "浅色", showBackground = true)
@Preview(name = "深色", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun QueryPreview() {
    DataLedgerTheme(dynamicColor = false) {
        QueryScaffold(
            snapshots = listOfNotNull(previewCarriers().firstOrNull()?.snapshot),
            onSend = { _, _ -> },
        )
    }
}
