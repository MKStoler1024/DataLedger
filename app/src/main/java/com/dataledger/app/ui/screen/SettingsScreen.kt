package com.dataledger.app.ui.screen

import android.Manifest
import android.app.AlarmManager
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.dataledger.app.data.AiConfig
import com.dataledger.app.data.Carrier
import com.dataledger.app.data.PlanConfig
import com.dataledger.app.data.ScheduleConfig
import com.dataledger.app.data.ThemeMode
import com.dataledger.app.data.UiConfig
import com.dataledger.app.sms.SimCard
import com.dataledger.app.sms.SimCards
import com.dataledger.app.ui.theme.DataLedgerTheme
import com.dataledger.app.ui.theme.LocalSpacing
import com.dataledger.app.util.DiagLog
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

// TopAppBar 在 material3 1.5.0 中为 ExperimentalMaterial3Api
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    plans: Map<Carrier, PlanConfig>,
    aiConfig: AiConfig,
    aiModels: List<String>,
    uiConfig: UiConfig,
    scheduleConfig: ScheduleConfig,
    onUpdatePlan: (PlanConfig) -> Unit,
    onUpdateAiConfig: (AiConfig) -> Unit,
    onFetchModels: (String, String) -> Unit,
    onUpdateUiConfig: (UiConfig) -> Unit,
    onUpdateScheduleConfig: (ScheduleConfig) -> Unit,
    onTestScheduledQuery: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = LocalSpacing.current
    Scaffold(
        modifier = modifier,
        topBar = { TopAppBar(title = { Text("设置") }) },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(horizontal = spacing.lg, vertical = spacing.sm),
            verticalArrangement = Arrangement.spacedBy(spacing.md),
        ) {
            item(key = "appearance", contentType = "section") {
                SettingsCard("外观") {
                    AppearanceSection(config = uiConfig, onUpdate = onUpdateUiConfig)
                }
            }
            item(key = "schedule", contentType = "section") {
                SettingsCard("定时查询") {
                    ScheduleSection(
                        config = scheduleConfig,
                        onUpdate = onUpdateScheduleConfig,
                        onTest = onTestScheduledQuery,
                    )
                }
            }
            item(key = "ai", contentType = "section") {
                SettingsCard("AI 短信解析") {
                    AiSettingsSection(
                        config = aiConfig,
                        models = aiModels,
                        onFetchModels = onFetchModels,
                        onSave = onUpdateAiConfig,
                    )
                }
            }
            item(key = "plan", contentType = "section") {
                SettingsCard("账期设置") {
                    Column(verticalArrangement = Arrangement.spacedBy(spacing.md)) {
                        Carrier.entries.forEach { carrier ->
                            val plan = plans[carrier] ?: PlanConfig(carrier)
                            PlanRow(plan = plan, onUpdate = onUpdatePlan)
                        }
                    }
                }
            }
            item(key = "log", contentType = "section") {
                SettingsCard("日志") { LogSection() }
            }
        }
    }
}

@Composable
private fun SettingsCard(title: String, content: @Composable () -> Unit) {
    val spacing = LocalSpacing.current
    Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = spacing.xs),
        )
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(horizontal = spacing.lg, vertical = spacing.sm),
                verticalArrangement = Arrangement.spacedBy(spacing.xs),
            ) {
                content()
            }
        }
    }
}

@Composable
private fun SettingRow(
    title: String,
    description: String? = null,
    modifier: Modifier = Modifier,
    trailing: @Composable (() -> Unit)? = null,
) {
    val spacing = LocalSpacing.current
    Row(
        modifier = modifier.fillMaxWidth().padding(vertical = spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(spacing.xxs),
        ) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (description != null) {
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        trailing?.invoke()
    }
}

@Composable
private fun AppearanceSection(config: UiConfig, onUpdate: (UiConfig) -> Unit) {
    val spacing = LocalSpacing.current
    Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
        Text("主题模式", style = MaterialTheme.typography.titleMedium)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
            items(ThemeMode.entries, key = { it.name }) { mode ->
                val selected = config.themeMode == mode
                FilterChip(
                    selected = selected,
                    onClick = { onUpdate(config.copy(themeMode = mode)) },
                    label = { Text(mode.label) },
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
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SettingRow(
                title = "动态取色",
                modifier = Modifier.weight(1f),
                trailing = {
                    Switch(
                        checked = config.dynamicColor,
                        onCheckedChange = { onUpdate(config.copy(dynamicColor = it)) },
                    )
                },
            )
        }
    }
}

@Composable
private fun ScheduleSection(
    config: ScheduleConfig,
    onUpdate: (ScheduleConfig) -> Unit,
    onTest: () -> Unit,
) {
    val spacing = LocalSpacing.current
    val context = LocalContext.current
    val notifyPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* 授权结果由系统通知权限状态决定；开关本身已保存 */ }
    var sims by remember { mutableStateOf(SimCards.active(context)) }
    val phonePermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { sims = SimCards.active(context) }

    // 双卡且尚未选卡时：默认选与运营商匹配的那张卡
    LaunchedEffect(sims) {
        if (sims.size > 1 && config.subId == null) {
            val match = sims.firstOrNull { it.carrier == config.carrier } ?: sims.firstOrNull()
            if (match != null) onUpdate(config.copy(subId = match.subId))
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("启用定时查询", style = MaterialTheme.typography.titleMedium)
            }
            Switch(
                checked = config.enabled,
                onCheckedChange = { checked ->
                    val times = if (checked && config.times.isEmpty()) listOf("08:00") else config.times
                    onUpdate(config.copy(enabled = checked, times = times))
                    if (checked) {
                        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) !=
                            PackageManager.PERMISSION_GRANTED
                        ) {
                            phonePermissionLauncher.launch(Manifest.permission.READ_PHONE_STATE)
                        }
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            notifyPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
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

        Text("查询运营商", style = MaterialTheme.typography.titleMedium)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
            items(Carrier.entries, key = { it.name }) { carrier ->
                val selected = config.carrier == carrier
                FilterChip(
                    selected = selected,
                    onClick = { onUpdate(config.copy(carrier = carrier)) },
                    label = { Text(carrier.displayName) },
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

        // 只有多卡（双卡）时才显示选卡行；单卡/无卡使用系统默认卡
        if (sims.size > 1) {
            Text("发送 SIM 卡", style = MaterialTheme.typography.titleMedium)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                items(sims, key = { it.subId }) { sim ->
                    val selected = config.subId == sim.subId
                    FilterChip(
                        selected = selected,
                        onClick = {
                            onUpdate(
                                config.copy(
                                    subId = sim.subId,
                                    carrier = sim.carrier ?: config.carrier,
                                )
                            )
                        },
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
            }
        }

        var showAddTime by remember { mutableStateOf(false) }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("查询时间", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            OutlinedButton(onClick = { showAddTime = true }) { Text("添加时间") }
        }
        if (config.times.isEmpty()) {
            Text(
                text = "未设置时间",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                items(config.times, key = { it }) { t ->
                    AssistChip(
                        onClick = { onUpdate(config.copy(times = config.times - t)) },
                        label = { Text(t) },
                        trailingIcon = { Icon(Icons.Filled.Close, contentDescription = "删除 $t") },
                    )
                }
            }
        }

        val am = context.getSystemService(AlarmManager::class.java)
        val exactOk = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am?.canScheduleExactAlarms() == true
        if (!exactOk) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "精确闹钟未授权，定时可能延迟",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.weight(1f),
                )
                OutlinedButton(
                    onClick = {
                        runCatching {
                            context.startActivity(
                                Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}"))
                            )
                        }
                    }
                ) { Text("开启") }
            }
        }
        val pm = context.getSystemService(PowerManager::class.java)
        val batteryOk = pm?.isIgnoringBatteryOptimizations(context.packageName) == true
        if (!batteryOk) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "未忽略电池优化，后台定时可能被拦截",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                OutlinedButton(
                    onClick = {
                        runCatching {
                            context.startActivity(
                                Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${context.packageName}"))
                            )
                        }
                    }
                ) { Text("去设置") }
            }
        }

        if (showAddTime) {
            AddTimeDialog(
                onDismiss = { showAddTime = false },
                onPicked = { t ->
                    if (t !in config.times) onUpdate(config.copy(times = (config.times + t).sorted()))
                    showAddTime = false
                },
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("查询完成后系统通知", style = MaterialTheme.typography.titleMedium)
            }
            Switch(
                checked = config.notifyOnComplete,
                onCheckedChange = { checked ->
                    onUpdate(config.copy(notifyOnComplete = checked))
                    if (checked && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        notifyPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                },
            )
        }

        OutlinedButton(onClick = onTest, modifier = Modifier.fillMaxWidth()) {
            Text("立即测试一次（发送 + 接收 + 通知）")
        }
    }
}

@Composable
private fun PlanRow(plan: PlanConfig, onUpdate: (PlanConfig) -> Unit) {
    val spacing = LocalSpacing.current
    var showPicker by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${plan.carrier.displayName} · 结算日",
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = "每月 ${plan.resetDay} 日归零（账期起始日）",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            OutlinedButton(onClick = { showPicker = true }) {
                Text("选择日期")
            }
        }
    }
    if (showPicker) {
        ResetDayPickerDialog(
            current = plan.resetDay,
            onDismiss = { showPicker = false },
            onPicked = { day ->
                if (day != plan.resetDay) onUpdate(plan.copy(resetDay = day))
                showPicker = false
            },
        )
    }
}

/** 用 M3 官方 DatePickerDialog 选择结算日；取所选日期的「日」并限制在 1–28（保证每月都存在） */
@OptIn(ExperimentalMaterial3Api::class) // DatePickerDialog / rememberDatePickerState 为 ExperimentalMaterial3Api
@Composable
private fun ResetDayPickerDialog(
    current: Int,
    onDismiss: () -> Unit,
    onPicked: (Int) -> Unit,
) {
    val initial = remember(current) {
        // Material3 DatePicker 的 selectedDateMillis 以 UTC 零点表示日期
        LocalDate.now().withDayOfMonth(current.coerceIn(1, 28))
            .atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    }
    val state = rememberDatePickerState(initialSelectedDateMillis = initial)
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    val millis = state.selectedDateMillis
                    val day = if (millis != null) {
                        Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate().dayOfMonth
                    } else {
                        current
                    }
                    onPicked(day.coerceIn(1, 28))
                }
            ) { Text("确定") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    ) {
        DatePicker(state = state)
    }
}

@Composable
private fun AiSettingsSection(
    config: AiConfig,
    models: List<String>,
    onFetchModels: (String, String) -> Unit,
    onSave: (AiConfig) -> Unit,
) {
    val spacing = LocalSpacing.current
    var enabled by remember(config) { mutableStateOf(config.enabled) }
    var baseUrl by remember(config) { mutableStateOf(config.baseUrl) }
    var model by remember(config) { mutableStateOf(config.model) }
    var apiKey by remember(config) { mutableStateOf(config.apiKey) }
    var hintEnabled by remember(config) { mutableStateOf(config.hintEnabled) }
    var autoShareQuery by remember(config) { mutableStateOf(config.autoShareQuery) }
    var instruction by remember(config) { mutableStateOf(config.hintInstruction) }

    Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
        SettingRow(
            title = "启用 AI 短信解析",
            trailing = {
                Switch(checked = enabled, onCheckedChange = { enabled = it })
            },
        )
        OutlinedTextField(
            value = baseUrl,
            onValueChange = { baseUrl = it },
            label = { Text("API 地址（OpenAI 兼容）") },
            supportingText = { Text("天翼：https://api-maas.teleai.com.cn/v1") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = model,
            onValueChange = { model = it },
            label = { Text("模型") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedButton(
            onClick = { onFetchModels(baseUrl.trim(), apiKey.trim()) },
            modifier = Modifier.fillMaxWidth(),
        ) { Text("获取模型列表") }
        if (models.isNotEmpty()) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                items(models, key = { it }) { name ->
                    val selected = model == name
                    FilterChip(
                        selected = selected,
                        onClick = { model = name },
                        label = { Text(name) },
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
            value = apiKey,
            onValueChange = { apiKey = it },
            label = { Text("API Key") },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            modifier = Modifier.fillMaxWidth(),
        )
        SettingRow(
            title = "生成配文提示",
            trailing = {
                Switch(checked = hintEnabled, onCheckedChange = { hintEnabled = it })
            },
        )
        SettingRow(
            title = "自动查询共享流量",
            trailing = {
                Switch(checked = autoShareQuery, onCheckedChange = { autoShareQuery = it })
            },
        )
        OutlinedTextField(
            value = instruction,
            onValueChange = { instruction = it },
            label = { Text("配文提示要求（可选）") },
            supportingText = { Text("例如：剩余不足 10% 时提醒购买流量包；配文简短口语化") },
            minLines = 2,
            modifier = Modifier.fillMaxWidth(),
        )
        Button(
            onClick = {
                onSave(
                    AiConfig(
                        enabled = enabled,
                        baseUrl = baseUrl.trim(),
                        model = model.trim(),
                        apiKey = apiKey.trim(),
                        hintEnabled = hintEnabled,
                        hintInstruction = instruction.trim(),
                        autoShareQuery = autoShareQuery,
                    )
                )
            },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("保存 AI 设置")
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddTimeDialog(
    onDismiss: () -> Unit,
    onPicked: (String) -> Unit,
) {
    val state = rememberTimePickerState(initialHour = 8, initialMinute = 0, is24Hour = true)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("添加查询时间") },
        text = { TimeInput(state = state) },
        confirmButton = {
            TextButton(
                onClick = { onPicked(String.format("%02d:%02d", state.hour, state.minute)) }
            ) { Text("确定") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

@Composable
private fun LogSection() {
    val spacing = LocalSpacing.current
    val context = LocalContext.current
    var dialogLines by remember { mutableStateOf<List<String>?>(null) }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(spacing.sm),
    ) {
        OutlinedButton(
            onClick = { dialogLines = DiagLog.lines() },
            modifier = Modifier.weight(1f),
        ) { Text("查看日志") }
        OutlinedButton(
            onClick = { DiagLog.share(context) },
            modifier = Modifier.weight(1f),
        ) { Text("分享日志") }
        OutlinedButton(
            onClick = { DiagLog.clear() },
            modifier = Modifier.weight(1f),
        ) { Text("清空") }
    }

    dialogLines?.let { lines ->
        AlertDialog(
            onDismissRequest = { dialogLines = null },
            title = { Text("日志（${lines.size} 行）") },
            text = {
                Box(
                    modifier = Modifier
                        .heightIn(max = 420.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    Text(
                        text = if (lines.isEmpty()) "暂无日志" else lines.joinToString("\n"),
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { DiagLog.share(context) }) { Text("分享") }
            },
            dismissButton = {
                TextButton(onClick = { dialogLines = null }) { Text("关闭") }
            },
        )
    }
}

@Preview(name = "浅色", showBackground = true)
@Preview(name = "深色", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun SettingsPreview() {
    DataLedgerTheme(dynamicColor = false) {
        SettingsScreen(
            plans = mapOf(Carrier.TELECOM to PlanConfig(Carrier.TELECOM, 1)),
            aiConfig = AiConfig(),
            aiModels = emptyList(),
            uiConfig = UiConfig(),
            scheduleConfig = ScheduleConfig(),
            onUpdatePlan = {},
            onUpdateAiConfig = {},
            onFetchModels = { _, _ -> },
            onUpdateUiConfig = {},
            onUpdateScheduleConfig = {},
            onTestScheduledQuery = {},
        )
    }
}
