package com.dataledger.app.ui.screen

import android.Manifest
import android.app.AlarmManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.content.pm.PackageManager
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.dataledger.app.data.Carrier
import com.dataledger.app.data.ScheduleConfig
import com.dataledger.app.data.ScheduleType
import com.dataledger.app.sms.SimCards
import com.dataledger.app.ui.theme.LocalSpacing

private val DAY_NAMES = listOf("一", "二", "三", "四", "五", "六", "日")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScheduleScreen(
    config: ScheduleConfig,
    onUpdate: (ScheduleConfig) -> Unit,
    onTest: () -> Unit,
) {
    val spacing = LocalSpacing.current
    val context = LocalContext.current
    val sims = remember { SimCards.active(context) }
    var showAddTime by rememberSaveable { mutableStateOf(false) }

    Scaffold(
        topBar = { TopAppBar(title = { Text("定时查询") }) },
        floatingActionButton = {
            if (config.type == ScheduleType.FIXED_TIME) {
                FloatingActionButton(onClick = { showAddTime = true }) {
                    Icon(Icons.Filled.Add, contentDescription = "添加时间")
                }
            }
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(spacing.lg),
            verticalArrangement = Arrangement.spacedBy(spacing.md),
        ) {
            item(key = "enable") {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(horizontal = spacing.lg, vertical = spacing.xs)) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = spacing.sm),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text("启用定时查询", style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    if (config.enabled) "已开启" else "已关闭",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Switch(
                                checked = config.enabled,
                                onCheckedChange = { checked ->
                                    if (checked && config.type == ScheduleType.FIXED_TIME && config.times.isEmpty()) {
                                        onUpdate(config.copy(enabled = true, times = listOf("08:00")))
                                    } else {
                                        onUpdate(config.copy(enabled = checked))
                                    }
                                    if (checked) {
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                            val am = context.getSystemService(AlarmManager::class.java)
                                            if (am?.canScheduleExactAlarms() != true) {
                                                runCatching {
                                                    context.startActivity(
                                                        Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}"))
                                                    )
                                                }
                                            }
                                        }
                                    }
                                },
                            )
                        }
                        HorizontalDivider()
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = spacing.sm),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                        ) {
                            ScheduleType.entries.forEach { type ->
                                val selected = config.type == type
                                FilterChip(
                                    selected = selected,
                                    onClick = { onUpdate(config.copy(type = type)) },
                                    label = { Text(if (type == ScheduleType.FIXED_TIME) "固定时间" else "间隔") },
                                    leadingIcon = if (selected) {
                                        { Icon(Icons.Filled.Check, null, Modifier.size(FilterChipDefaults.IconSize)) }
                                    } else null,
                                )
                            }
                        }
                    }
                }
            }

            if (config.type == ScheduleType.FIXED_TIME) {
                item(key = "days") {
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(spacing.lg), verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                            Text("重复（不选=每天）", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
                                items(DAY_NAMES.indices.toList(), key = { it }) { i ->
                                    val day = i + 1
                                    val selected = config.daysOfWeek.isEmpty() || day in config.daysOfWeek
                                    FilterChip(
                                        selected = selected,
                                        onClick = {
                                            val current = if (config.daysOfWeek.isEmpty()) (1..7).toSet() else config.daysOfWeek
                                            val next = if (day in current) current - day else current + day
                                            onUpdate(config.copy(daysOfWeek = if (next.isEmpty()) emptySet() else next).let {
                                                if (next.size == 7) it.copy(daysOfWeek = emptySet()) else it
                                            })
                                        },
                                        label = { Text(DAY_NAMES[i]) },
                                    )
                                }
                            }
                        }
                    }
                }
                if (config.times.isEmpty()) {
                    item(key = "empty") {
                        Text("还没有时间，点右下角添加", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                } else {
                    items(config.times.sorted(), key = { it }) { t ->
                        Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = spacing.lg, vertical = spacing.sm),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(t, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.weight(1f))
                                IconButton(onClick = { onUpdate(config.copy(times = config.times - t)) }) {
                                    Icon(Icons.Filled.Delete, contentDescription = "删除 $t")
                                }
                            }
                        }
                    }
                }
            } else {
                item(key = "interval") {
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(spacing.lg), verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                            Text("间隔", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                                items(listOf(30, 60, 180, 360, 720, 1440), key = { it }) { m ->
                                    val selected = config.intervalMinutes == m
                                    FilterChip(
                                        selected = selected,
                                        onClick = {
                                            onUpdate(config.copy(intervalMinutes = m, startTimeMs = config.startTimeMs ?: System.currentTimeMillis()))
                                        },
                                        label = { Text(if (m < 60) "$m 分钟" else "${m / 60} 小时") },
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item(key = "target") {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(spacing.lg), verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                        Text("发送目标", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                            items(Carrier.entries, key = { it.name }) { carrier ->
                                val selected = config.carrier == carrier
                                FilterChip(
                                    selected = selected,
                                    onClick = { onUpdate(config.copy(carrier = carrier)) },
                                    label = { Text(carrier.displayName) },
                                )
                            }
                        }
                        if (sims.size > 1) {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                                items(sims, key = { it.subId }) { sim ->
                                    val selected = config.subId == sim.subId
                                    FilterChip(
                                        selected = selected,
                                        onClick = { onUpdate(config.copy(subId = sim.subId, carrier = sim.carrier ?: config.carrier)) },
                                        label = { Text(sim.displayName) },
                                    )
                                }
                            }
                        }
                        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text("查询完成后通知", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                            Switch(checked = config.notifyOnComplete, onCheckedChange = { onUpdate(config.copy(notifyOnComplete = it)) })
                        }
                    }
                }
            }

            item(key = "permissions") {
                val am = context.getSystemService(AlarmManager::class.java)
                val exactOk = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am?.canScheduleExactAlarms() == true
                val pm = context.getSystemService(PowerManager::class.java)
                val batteryOk = pm?.isIgnoringBatteryOptimizations(context.packageName) == true
                val notifyOk = context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED || Build.VERSION.SDK_INT < 33
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(spacing.lg), verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                        Text("运行保障", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        PermissionRow("精确闹钟", exactOk, "系统设置") {
                            runCatching {
                                context.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}")))
                            }
                        }
                        PermissionRow("忽略电池优化", batteryOk, "去设置") {
                            runCatching {
                                context.startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${context.packageName}")))
                            }
                        }
                        PermissionRow("通知权限", notifyOk, "应用设置") {
                            runCatching {
                                context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
                            }
                        }
                        PermissionRow("自启动 / 后台运行", false, "应用详情") {
                            runCatching {
                                context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")))
                            }
                        }
                    }
                }
            }

            item(key = "test") {
                Button(onClick = onTest, modifier = Modifier.fillMaxWidth()) { Text("立即测试一次") }
            }
        }
    }

    if (showAddTime) {
        val state = rememberTimePickerState(initialHour = 8, initialMinute = 0, is24Hour = true)
        AlertDialog(
            onDismissRequest = { showAddTime = false },
            title = { Text("添加查询时间") },
            text = { TimeInput(state = state) },
            confirmButton = {
                TextButton(onClick = {
                    val t = String.format("%02d:%02d", state.hour, state.minute)
                    if (t !in config.times) onUpdate(config.copy(times = (config.times + t).sorted()))
                    showAddTime = false
                }) { Text("确定") }
            },
            dismissButton = { TextButton(onClick = { showAddTime = false }) { Text("取消") } },
        )
    }
}

@Composable
private fun PermissionRow(title: String, ok: Boolean, action: String, onAction: () -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                if (ok) "已开启" else "未开启",
                style = MaterialTheme.typography.bodySmall,
                color = if (ok) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
            )
        }
        if (!ok) OutlinedButton(onClick = onAction) { Text(action) }
    }
}
