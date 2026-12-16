package com.dataledger.app.ui.screen

import android.content.res.Configuration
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import com.dataledger.app.data.Carrier
import com.dataledger.app.data.LedgerRecord
import com.dataledger.app.data.RecordKind
import com.dataledger.app.ui.components.EmptyState
import com.dataledger.app.ui.theme.DataLedgerTheme
import com.dataledger.app.ui.theme.LocalSpacing
import com.dataledger.app.ui.util.formatMB
import com.dataledger.app.ui.util.formatTimestamp
import com.dataledger.app.ui.util.formatYuan
import kotlinx.coroutines.launch

private const val FILTER_ALL = "ALL"

// TopAppBar 在 material3 1.5.0 中为 ExperimentalMaterial3Api
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LedgerScreen(
    records: List<LedgerRecord>,
    onAdd: (Carrier, RecordKind, Double, String) -> Unit,
    onDelete: (LedgerRecord) -> Unit,
    onUndoDelete: (LedgerRecord) -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = LocalSpacing.current
    var showAdd by rememberSaveable { mutableStateOf(false) }
    var filter by rememberSaveable { mutableStateOf(FILTER_ALL) }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    Scaffold(
        modifier = modifier,
        topBar = { TopAppBar(title = { Text("流水") }) },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            FloatingActionButton(onClick = { showAdd = true }) {
                Icon(Icons.Filled.Add, contentDescription = "记一笔")
            }
        },
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            val filterOptions = listOf(FILTER_ALL to "全部") + RecordKind.entries.map { it.name to it.label }
            LazyRow(
                modifier = Modifier.fillMaxWidth().padding(horizontal = spacing.lg, vertical = spacing.sm),
                horizontalArrangement = Arrangement.spacedBy(spacing.sm),
            ) {
                items(filterOptions, key = { it.first }) { (key, label) ->
                    val selected = filter == key
                    FilterChip(
                        selected = selected,
                        onClick = { filter = key },
                        label = { Text(label) },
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

            val shown = if (filter == FILTER_ALL) records else records.filter { it.kind.name == filter }
            if (shown.isEmpty()) {
                EmptyState(
                    title = if (records.isEmpty()) "还没有记录" else "该分类下暂无记录",
                    description = "套餐外购买、手动记录与话费余额会显示在这里。",
                    actionLabel = "记一笔",
                    onAction = { showAdd = true },
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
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
                    items(shown, key = { it.id }, contentType = { it.kind.name }) { record ->
                        RecordRow(
                            record = record,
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
    }

    if (showAdd) {
        AddRecordDialog(
            onDismiss = { showAdd = false },
            onConfirm = { carrier, kind, amount, note ->
                onAdd(carrier, kind, amount, note)
                showAdd = false
            },
        )
    }
}

@Composable
private fun RecordRow(record: LedgerRecord, onDelete: () -> Unit) {
    val spacing = LocalSpacing.current
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "${record.carrier.displayName} · ${record.kind.label}",
                style = MaterialTheme.typography.titleMedium,
            )
            val sub = formatTimestamp(record.timestamp) + if (record.note.isNotBlank()) " · ${record.note}" else ""
            Text(
                text = sub,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(
            text = if (record.kind == RecordKind.BILL) formatYuan(record.amount) else formatMB(record.amount),
            style = MaterialTheme.typography.titleMedium,
        )
        IconButton(onClick = onDelete) {
            Icon(
                Icons.Filled.Delete,
                contentDescription = "删除这条${record.kind.label}记录",
            )
        }
    }
}

@Composable
private fun AddRecordDialog(
    onDismiss: () -> Unit,
    onConfirm: (Carrier, RecordKind, Double, String) -> Unit,
) {
    val spacing = LocalSpacing.current
    var carrier by remember { mutableStateOf(Carrier.TELECOM) }
    var kind by remember { mutableStateOf(RecordKind.PURCHASE) }
    var amountText by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    val amount = amountText.toDoubleOrNull()
    val valid = amount != null && amount.isFinite() && amount > 0

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("记一笔") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(spacing.sm),
            ) {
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
                Text("类型", style = MaterialTheme.typography.titleMedium)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                    items(RecordKind.entries, key = { it.name }) { k ->
                        val selected = k == kind
                        FilterChip(
                            selected = selected,
                            onClick = { kind = k },
                            label = { Text(k.label) },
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
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = { Text(if (kind == RecordKind.BILL) "金额（元）" else "流量（MB）") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("备注（可选）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val a = amount ?: return@TextButton
                    if (valid) onConfirm(carrier, kind, a, note.trim())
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
private fun LedgerPreview() {
    DataLedgerTheme(dynamicColor = false) {
        LedgerScreen(
            records = listOf(
                LedgerRecord(1, Carrier.TELECOM, 1_800_000_000_000L, RecordKind.PURCHASE, 2048.0, "校园流量包"),
                LedgerRecord(2, Carrier.TELECOM, 1_799_000_000_000L, RecordKind.BILL, 46.8, "话费余额"),
            ),
            onAdd = { _, _, _, _ -> },
            onDelete = {},
            onUndoDelete = {},
        )
    }
}
