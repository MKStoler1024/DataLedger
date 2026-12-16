package com.dataledger.app.ui.screen

import android.Manifest
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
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
            item(key = "appearance-title", contentType = "title") {
                Text(
                    text = "外观",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(top = spacing.sm),
                )
            }
            item(key = "appearance-section", contentType = "appearance") {
                AppearanceSection(config = uiConfig, onUpdate = onUpdateUiConfig)
            }
            item(key = "schedule-title", contentType = "title") {
                Column(modifier = Modifier.padding(top = spacing.lg)) {
                    HorizontalDivider(modifier = Modifier.padding(bottom = spacing.md))
                    Text("定时查询", style = MaterialTheme.typography.titleLarge)
                }
            }
            item(key = "schedule-section", contentType = "schedule") {
                ScheduleSection(
                    config = scheduleConfig,
                    onUpdate = onUpdateScheduleConfig,
                    onTest = onTestScheduledQuery,
                )
            }
            item(key = "ai-title", contentType = "title") {
                Column(
                    modifier = Modifier.padding(top = spacing.lg),
                ) {
                    HorizontalDivider(modifier = Modifier.padding(bottom = spacing.md))
                    Text(
                        text = "AI 短信解析（可选）",
                        style = MaterialTheme.typography.titleLarge,
                    )
                }
            }
            item(key = "ai-section", contentType = "ai") {
                AiSettingsSection(
                    config = aiConfig,
                    models = aiModels,
                    onFetchModels = onFetchModels,
                    onSave = onUpdateAiConfig,
                )
            }
            item(key = "plan-title", contentType = "title") {
                Column {
                    HorizontalDivider(modifier = Modifier.padding(bottom = spacing.md))
                    Text("账期设置", style = MaterialTheme.typography.titleLarge)
                    Text(
                        text = "每次查询得到的套餐余量按账期保存；到达归零日后自动进入新账期。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            items(Carrier.entries, key = { it.name }, contentType = { "plan" }) { carrier ->
                val plan = plans[carrier] ?: PlanConfig(carrier)
                PlanRow(plan = plan, onUpdate = onUpdatePlan)
            }
            item(key = "log-title", contentType = "title") {
                Column(modifier = Modifier.padding(top = spacing.lg)) {
                    HorizontalDivider(modifier = Modifier.padding(bottom = spacing.md))
                    Text("日志", style = MaterialTheme.typography.titleLarge)
                }
            }
            item(key = "log-section", contentType = "log") {
                LogSection()
            }
            item(key = "about", contentType = "about") {
                Column(
                    modifier = Modifier.padding(top = spacing.sm, bottom = spacing.xl),
                    verticalArrangement = Arrangement.spacedBy(spacing.xs),
                ) {
                    HorizontalDivider(modifier = Modifier.padding(bottom = spacing.sm))
                    Text("说明", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "短信解析顺序：AI（若启用）→ 失败回退本地规则。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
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
            Column(modifier = Modifier.weight(1f)) {
                Text("动态取色", style = MaterialTheme.typography.titleMedium)
            }
            Switch(
                checked = config.dynamicColor,
                onCheckedChange = { onUpdate(config.copy(dynamicColor = it)) },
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
                Text(
                    text = "周期性向所选运营商发送查询指令",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(
                checked = config.enabled,
                onCheckedChange = { checked ->
                    onUpdate(config.copy(enabled = checked))
                    if (checked) {
                        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) !=
                            PackageManager.PERMISSION_GRANTED
                        ) {
                            phonePermissionLauncher.launch(Manifest.permission.READ_PHONE_STATE)
                        }
                        if (config.notifyOnComplete && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            notifyPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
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

        Text("查询间隔", style = MaterialTheme.typography.titleMedium)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
            items(ScheduleConfig.INTERVAL_OPTIONS, key = { it }) { hours ->
                val selected = config.intervalHours == hours
                FilterChip(
                    selected = selected,
                    onClick = { onUpdate(config.copy(intervalHours = hours)) },
                    label = { Text("${hours} 小时") },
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
            Column(modifier = Modifier.weight(1f)) {
                Text("查询完成后系统通知", style = MaterialTheme.typography.titleMedium)
                Text(
                    text = "回复解析完成后发系统通知（需要通知权限）",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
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
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("启用 AI 短信解析", style = MaterialTheme.typography.titleMedium)
            }
            Switch(checked = enabled, onCheckedChange = { enabled = it })
        }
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
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("生成配文提示", style = MaterialTheme.typography.titleMedium)
            }
            Switch(checked = hintEnabled, onCheckedChange = { hintEnabled = it })
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("自动查询共享流量", style = MaterialTheme.typography.titleMedium)
                Text(
                    text = "移动短信出现共享流量查询提示时，自动发送 GXLL 二次查询",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(checked = autoShareQuery, onCheckedChange = { autoShareQuery = it })
        }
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
