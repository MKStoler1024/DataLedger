package com.dataledger.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.dataledger.app.data.QuotaItem
import com.dataledger.app.ledger.CarrierDashboard
import com.dataledger.app.ledger.QuotaSummary
import com.dataledger.app.ui.theme.LocalSpacing
import com.dataledger.app.ui.util.formatMB
import com.dataledger.app.ui.util.formatMinutes

/** 一屏唯一视觉最强点：总剩余 */
@Composable
fun TotalQuotaCard(
    remainingMB: Double,
    usedMB: Double,
    totalMB: Double,
    modifier: Modifier = Modifier,
) {
    val spacing = LocalSpacing.current
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ),
    ) {
        Column(modifier = Modifier.padding(spacing.xl), verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
            Text("本月剩余流量（已查询套餐）", style = MaterialTheme.typography.titleMedium)
            Text(formatMB(remainingMB), style = MaterialTheme.typography.displayLarge)
            Text(
                "已用 ${formatMB(usedMB)} / 总量 ${formatMB(totalMB)}",
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

@Composable
fun CarrierCard(dashboard: CarrierDashboard, modifier: Modifier = Modifier) {
    val spacing = LocalSpacing.current
    val s: QuotaSummary = dashboard.summary
    Card(modifier = modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(spacing.lg), verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = dashboard.carrier.displayName,
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f),
                )
                if (dashboard.isStale) {
                    Text(
                        text = "上期数据 · 待重新查询",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
            Text(
                text = "${formatMB(s.remainingMB)} 剩余",
                style = MaterialTheme.typography.headlineMedium,
            )
            if (s.totalMB > 0) {
                LinearProgressIndicator(
                    progress = { (s.usedMB / s.totalMB).coerceIn(0.0, 1.0).toFloat() },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = spacing.xs)
                        .semantics {
                            contentDescription = "${dashboard.carrier.displayName}套餐已用比例"
                        },
                )
            }
            Text(
                text = "已用 ${formatMB(s.usedMB)} / 总量 ${formatMB(s.totalMB)}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (s.carryoverTotalMB > 0) {
                Text(
                    text = "含上月结转 ${formatMB(s.carryoverTotalMB)}，结转剩余 ${formatMB(s.carryoverRemainingMB)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (s.purchaseMB > 0) {
                Text(
                    text = "本账期套餐外购买 ${formatMB(s.purchaseMB)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (s.voiceTotalMinutes > 0) {
                Text(
                    text = "通话已用 ${formatMinutes(s.voiceUsedMinutes)} / ${formatMinutes(s.voiceTotalMinutes)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            val hint = dashboard.snapshot?.aiHint
            if (!hint.isNullOrBlank()) {
                Text(
                    text = "AI 提示：$hint",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.padding(top = spacing.xs),
                )
            }
        }
    }
}

/** 单条套餐资源：套餐名 / 资源名 / 剩余与已用；结转用文字标记（不靠颜色单独表达） */
@Composable
fun QuotaItemRow(item: QuotaItem, modifier: Modifier = Modifier) {
    val spacing = LocalSpacing.current
    Row(
        modifier = modifier.fillMaxWidth().padding(vertical = spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.packageName.ifEmpty { item.resource },
                style = MaterialTheme.typography.titleMedium,
            )
            val sub = buildString {
                append(item.resource)
                if (item.isVoice) append(" · 语音")
                if (item.isCarryover) append(" · 上月结转")
            }
            Text(
                text = sub,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = if (item.isVoice) {
                    "剩余 ${formatMinutes((item.total - item.used).coerceAtLeast(0.0))}"
                } else {
                    "剩余 ${formatMB(item.remaining)}"
                },
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text = "已用 " + if (item.isVoice) formatMinutes(item.used) else formatMB(item.used),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
