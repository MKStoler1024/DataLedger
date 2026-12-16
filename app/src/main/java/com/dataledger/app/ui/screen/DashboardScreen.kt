package com.dataledger.app.ui.screen

import android.content.res.Configuration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.dataledger.app.ledger.CarrierDashboard
import com.dataledger.app.ui.DashboardUiState
import com.dataledger.app.ui.components.CarrierCard
import com.dataledger.app.ui.components.EmptyState
import com.dataledger.app.ui.components.ErrorState
import com.dataledger.app.ui.components.LoadingView
import com.dataledger.app.ui.components.QuotaItemRow
import com.dataledger.app.ui.components.TotalQuotaCard
import com.dataledger.app.ui.preview.previewCarriers
import com.dataledger.app.ui.theme.DataLedgerTheme
import com.dataledger.app.ui.theme.LocalSpacing

// material3 1.5.0 中 TopAppBar 为 ExperimentalMaterial3Api（知识库版本快照 2026-12-07）
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    state: DashboardUiState,
    onNavigateToQuery: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier,
        topBar = { TopAppBar(title = { Text("流量账本") }) },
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
                    description = "向运营商发送一次免费短信指令，回复后会自动解析为套餐余量与结转明细。",
                    actionLabel = "去查询",
                    onAction = onNavigateToQuery,
                )
                is DashboardUiState.Error -> ErrorState(message = state.message, onRetry = onRetry)
                is DashboardUiState.Content -> DashboardContent(state.carriers)
            }
        }
    }
}

@Composable
private fun DashboardContent(carriers: List<CarrierDashboard>) {
    val spacing = LocalSpacing.current
    val totalRemaining = carriers.sumOf { it.summary.remainingMB }
    val totalUsed = carriers.sumOf { it.summary.usedMB }
    val total = carriers.sumOf { it.summary.totalMB }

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
        item(key = "total", contentType = "total") {
            TotalQuotaCard(remainingMB = totalRemaining, usedMB = totalUsed, totalMB = total)
        }
        carriers.forEach { carrier ->
            item(key = "card-${carrier.carrier.name}", contentType = "carrier") {
                CarrierCard(dashboard = carrier)
            }
            val snapshot = carrier.snapshot ?: return@forEach
            item(key = "header-${carrier.carrier.name}", contentType = "header") {
                Text(
                    text = "${carrier.carrier.displayName} · 套餐明细",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = spacing.sm),
                )
            }
            itemsIndexed(
                items = snapshot.items,
                key = { index, item -> "${carrier.carrier.name}-${snapshot.id}-$index-${item.resource}" },
                contentType = { _, item -> if (item.isVoice) "voice" else "data" },
            ) { _, item ->
                QuotaItemRow(item = item)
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
