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
import com.dataledger.app.sms.SimCard
import com.dataledger.app.sms.SimCards
import com.dataledger.app.ui.components.QuotaItemRow
import com.dataledger.app.ui.preview.previewCarriers
import com.dataledger.app.ui.theme.DataLedgerTheme
import com.dataledger.app.ui.theme.LocalSpacing
import com.dataledger.app.ui.util.formatMB
import com.dataledger.app.ui.util.formatMinutes
import com.dataledger.app.ui.util.formatTimestamp
import com.dataledger.app.ui.util.sizeTexts
import kotlinx.coroutines.delay

/** 权限与 SIM 检测壳：按 SIM/号段自动识别运营商；双卡可选发送 SIM */
@Composable
fun QueryScreen(
    onSend: (Carrier, String, Int?) -> Unit,
    snapshots: List<UsageSnapshot>,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var sims by remember { mutableStateOf(SimCards.active(context)) }
    var pending by remember { mutableStateOf<Triple<Carrier, String, Int?>?>(null) }

    val detectedCarrier = remember(sims) {
        sims.mapNotNull { it.carrier }.firstOrNull()
            ?: SimCards.fromPhoneNumber(SimCards.lineNumber(context))
    }

    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val sendGranted = grants[Manifest.permission.SEND_SMS] == true
        sims = SimCards.active(context)
        val toSend = pending
        pending = null
        if (sendGranted && toSend != null) onSend(toSend.first, toSend.second, toSend.third)
    }

    QueryScaffold(
        snapshots = snapshots,
        sims = sims,
        detectedCarrier = detectedCarrier,
        modifier = modifier,
        onSend = { carrier, command, subId ->
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.SEND_SMS) ==
                PackageManager.PERMISSION_GRANTED
            ) {
                onSend(carrier, command, subId)
            } else {
                pending = Triple(carrier, command, subId)
                launcher.launch(
                    arrayOf(
                        Manifest.permission.SEND_SMS,
                        Manifest.permission.RECEIVE_SMS,
                        Manifest.permission.READ_PHONE_STATE,
                    )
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
    sims: List<SimCard>,
    detectedCarrier: Carrier?,
    onSend: (Carrier, String, Int?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = LocalSpacing.current
    var selectedName by rememberSaveable { mutableStateOf("") }
    val selected = runCatching { Carrier.valueOf(selectedName) }.getOrDefault(Carrier.TELECOM)
    var selectedSubId by rememberSaveable { mutableStateOf(-1) }
    var waitingSince by rememberSaveable { mutableStateOf(0L) }
    var timedOut by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(sims, detectedCarrier) {
        if (selectedName.isEmpty()) {
            selectedName = (detectedCarrier ?: Carrier.TELECOM).name
        }
        if (selectedSubId == -1) {
            selectedSubId = sims.firstOrNull { it.carrier?.name == selectedName }?.subId
                ?: sims.firstOrNull()?.subId ?: -1
        }
    }
    // 单卡/无卡时走系统默认卡（传 null）；只有检测到多张 SIM 才传具体 subId
    val subId: Int? = selectedSubId.takeIf { it >= 0 && sims.size > 1 }
    val latest = snapshots
        .filter { it.carrier == selected && (subId == null || it.subId == null || it.subId == subId) }
        .maxByOrNull { it.fetchedAt }
    // 等待完成判断不区分卡归属：只要该运营商有空快照晚于发送时间就算回复到了
    val newestForCarrier = snapshots.filter { it.carrier == selected }.maxByOrNull { it.fetchedAt }
    val waiting = waitingSince > 0 && (newestForCarrier == null || newestForCarrier.fetchedAt < waitingSince)

    LaunchedEffect(newestForCarrier?.fetchedAt, waitingSince) {
        if (waitingSince > 0 && newestForCarrier != null && newestForCarrier.fetchedAt >= waitingSince) {
            waitingSince = 0L
            timedOut = false
        }
    }

    // 切换运营商/卡时清除等待态，避免把另一张卡的等待误显示出来
    LaunchedEffect(selectedName, selectedSubId) {
        waitingSince = 0L
        timedOut = false
    }

    // 90 秒没等到回复 → 结束等待并给出超时提示
    LaunchedEffect(waitingSince) {
        if (waitingSince > 0) {
            delay(90_000)
            if (waitingSince > 0) {
                waitingSince = 0L
                timedOut = true
            }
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
                Column(verticalArrangement = Arrangement.spacedBy(spacing.xxs)) {
                    Text("选择运营商", style = MaterialTheme.typography.titleMedium)
                    if (detectedCarrier != null) {
                        Text(
                            text = "已根据 SIM 卡 / 号码自动识别：${detectedCarrier.displayName}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
            item(key = "select-row", contentType = "selector") {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                    items(Carrier.entries, key = { it.name }) { carrier ->
                        val isSelected = carrier.name == selectedName
                        FilterChip(
                            selected = isSelected,
                            onClick = {
                                selectedName = carrier.name
                                sims.firstOrNull { it.carrier == carrier }?.let { selectedSubId = it.subId }
                            },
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
            if (sims.size > 1) {
                item(key = "sim-title", contentType = "title") {
                    Text("发送 SIM 卡", style = MaterialTheme.typography.titleMedium)
                }
                item(key = "sim-row", contentType = "selector") {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                        items(sims, key = { it.subId }) { sim ->
                            val isSelected = selectedSubId == sim.subId
                            FilterChip(
                                selected = isSelected,
                                onClick = {
                                    selectedSubId = sim.subId
                                    sim.carrier?.let { selectedName = it.name }
                                },
                                label = { Text(sim.displayName) },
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
            }

            item(key = "query-card", contentType = "card") {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(spacing.lg),
                        verticalArrangement = Arrangement.spacedBy(spacing.sm),
                    ) {
                        Text("${selected.displayName} 套餐余量", style = MaterialTheme.typography.titleLarge)
                        Button(
                            onClick = {
                                timedOut = false
                                waitingSince = System.currentTimeMillis()
                                onSend(selected, selected.dataQuery, subId)
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null)
                            Text(" 发送查询")
                        }
                        OutlinedButton(
                            onClick = { onSend(selected, selected.balanceQuery, subId) },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("查询话费")
                        }
                        selected.shareQuery?.let { shareCmd ->
                            OutlinedButton(
                                onClick = { onSend(selected, shareCmd, subId) },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text("查询共享流量")
                            }
                        }
                    }
                }
            }

            item(key = "note", contentType = "note") {
                Text(
                    text = "发送后结果自动显示在下方。",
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
                if (timedOut) {
                    item(key = "timeout", contentType = "status") {
                        Card(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = "等待超时，请确认短信已发出后重试。",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.padding(spacing.lg),
                            )
                        }
                    }
                }
                val snap = latest
                if (snap != null) {
                    item(key = "result-title", contentType = "title") {
                        val snapSimLabel = snap.subId?.let { id ->
                            sims.firstOrNull { it.subId == id }?.let { "SIM ${it.slotIndex + 1}" }
                        }
                        Text(
                            text = buildString {
                                snapSimLabel?.let { append(it).append(" · ") }
                                append(selected.displayName)
                                append(" · 最近一次查询")
                            },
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
    val size = sizeTexts(summary.totalMB, summary.usedMB)
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(spacing.lg),
            verticalArrangement = Arrangement.spacedBy(spacing.xs),
        ) {
            Text(
                text = "剩余 ${size.remaining}",
                style = MaterialTheme.typography.titleLarge,
            )
            Text(
                text = "已用 ${size.used} / 总量 ${size.total}",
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
            if (summary.directionalTotalMB > 0) {
                val dir = sizeTexts(summary.directionalTotalMB, summary.directionalUsedMB)
                Text(
                    text = "定向流量剩余 ${dir.remaining}（已用 ${dir.used} / 总量 ${dir.total}）",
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
            sims = emptyList(),
            detectedCarrier = Carrier.TELECOM,
            onSend = { _, _, _ -> },
        )
    }
}
