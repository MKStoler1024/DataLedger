package com.dataledger.app.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.dataledger.app.data.QuotaItem
import com.dataledger.app.data.category
import com.dataledger.app.ui.theme.LocalSpacing
import com.dataledger.app.ui.util.formatMB
import com.dataledger.app.ui.util.formatMinutes

/** 单条套餐资源：套餐名 / 资源名 / 分类与结转标记 / 剩余与已用 */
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
                append(" · ").append(item.category().label)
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
                text = if (item.category().label == "语音") {
                    "剩余 ${formatMinutes((item.total - item.used).coerceAtLeast(0.0))}"
                } else {
                    "剩余 ${formatMB(item.remaining)}"
                },
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text = "已用 " + if (item.category().label == "语音") formatMinutes(item.used) else formatMB(item.used),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
