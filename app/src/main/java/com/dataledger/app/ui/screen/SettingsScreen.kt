package com.dataledger.app.ui.screen

import android.Manifest
import android.content.res.Configuration
import android.os.Build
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.tooling.preview.Preview
import com.dataledger.app.data.AiConfig
import com.dataledger.app.data.Carrier
import com.dataledger.app.data.PlanConfig
import com.dataledger.app.data.ScheduleConfig
import com.dataledger.app.data.ThemeMode
import com.dataledger.app.data.UiConfig
import com.dataledger.app.ui.theme.DataLedgerTheme
import com.dataledger.app.ui.theme.LocalSpacing
import kotlin.math.roundToInt

// TopAppBar 在 material3 1.5.0 中为 ExperimentalMaterial3Api
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    plans: Map<Carrier, PlanConfig>,
    aiConfig: AiConfig,
    uiConfig: UiConfig,
    scheduleConfig: ScheduleConfig,
    onUpdatePlan: (PlanConfig) -> Unit,
    onUpdateAiConfig: (AiConfig) -> Unit,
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
                    Text(
                        text = "WorkManager 周期任务：按间隔发送查询短信，开机后自动恢复。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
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
                AiSettingsSection(config = aiConfig, onSave = onUpdateAiConfig)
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
            item(key = "about", contentType = "about") {
                Column(
                    modifier = Modifier.padding(top = spacing.sm, bottom = spacing.xl),
                    verticalArrangement = Arrangement.spacedBy(spacing.xs),
                ) {
                    HorizontalDivider(modifier = Modifier.padding(bottom = spacing.sm))
                    Text("说明", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "· 短信解析顺序：AI（若启用且配置完整）→ 失败回退本地规则；\n" +
                            "· 电信 108 已按真机格式逐条解析「套餐 / 资源 / 总量 / 已使用 / (上月结转)」；\n" +
                            "· 启用 AI 后，短信正文会发送到所填 API 地址，API Key 与本机账本保存在同一数据文件中。",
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
                Text("动态取色（Material You）", style = MaterialTheme.typography.titleMedium)
                Text(
                    text = "Android 12+ 跟随壁纸取色；关闭后使用内置主题色",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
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
            Switch(checked = config.enabled, onCheckedChange = { onUpdate(config.copy(enabled = it)) })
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
    var sliderValue by remember(plan.resetDay) { mutableFloatStateOf(plan.resetDay.toFloat()) }
    Column(verticalArrangement = Arrangement.spacedBy(spacing.xxs)) {
        Text(
            text = "${plan.carrier.displayName} · 每月 ${plan.resetDay} 日归零",
            style = MaterialTheme.typography.titleMedium,
        )
        Slider(
            value = sliderValue,
            onValueChange = { sliderValue = it },
            onValueChangeFinished = {
                val day = sliderValue.roundToInt().coerceIn(1, 28)
                if (day != plan.resetDay) onUpdate(plan.copy(resetDay = day))
            },
            valueRange = 1f..28f,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun AiSettingsSection(config: AiConfig, onSave: (AiConfig) -> Unit) {
    val spacing = LocalSpacing.current
    var enabled by remember(config) { mutableStateOf(config.enabled) }
    var baseUrl by remember(config) { mutableStateOf(config.baseUrl) }
    var model by remember(config) { mutableStateOf(config.model) }
    var apiKey by remember(config) { mutableStateOf(config.apiKey) }
    var hintEnabled by remember(config) { mutableStateOf(config.hintEnabled) }
    var instruction by remember(config) { mutableStateOf(config.hintInstruction) }

    Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("启用 AI 短信解析", style = MaterialTheme.typography.titleMedium)
                Text(
                    text = "关闭时只使用本地规则；开启后短信正文会发送到下方 API 地址。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(checked = enabled, onCheckedChange = { enabled = it })
        }
        OutlinedTextField(
            value = baseUrl,
            onValueChange = { baseUrl = it },
            label = { Text("API 地址（OpenAI 兼容）") },
            supportingText = { Text("例：https://api.openai.com/v1，自动补 /chat/completions") },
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
                Text(
                    text = "AI 在解析结果里附带一句消费提示，显示在运营商卡片上。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(checked = hintEnabled, onCheckedChange = { hintEnabled = it })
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
                    )
                )
            },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("保存 AI 设置")
        }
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
            uiConfig = UiConfig(),
            scheduleConfig = ScheduleConfig(),
            onUpdatePlan = {},
            onUpdateAiConfig = {},
            onUpdateUiConfig = {},
            onUpdateScheduleConfig = {},
            onTestScheduledQuery = {},
        )
    }
}
