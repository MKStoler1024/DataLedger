package com.dataledger.app.ui.screen

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.Card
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.core.content.ContextCompat
import com.dataledger.app.data.Carrier
import com.dataledger.app.ui.theme.DataLedgerTheme
import com.dataledger.app.ui.theme.LocalSpacing

/** 权限处理壳：未授权时请求 SEND_SMS + RECEIVE_SMS，授权后发送 */
@Composable
fun QueryScreen(onSend: (Carrier, String) -> Unit, modifier: Modifier = Modifier) {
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
private fun QueryScaffold(onSend: (Carrier, String) -> Unit, modifier: Modifier = Modifier) {
    val spacing = LocalSpacing.current
    var selectedName by rememberSaveable { mutableStateOf(Carrier.TELECOM.name) }
    val selected = Carrier.valueOf(selectedName)

    Scaffold(
        modifier = modifier,
        topBar = { TopAppBar(title = { Text("短信查询") }) },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(spacing.lg),
            verticalArrangement = Arrangement.spacedBy(spacing.lg),
        ) {
            Text("选择运营商", style = MaterialTheme.typography.titleMedium)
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
                        onClick = { onSend(selected, selected.dataQuery) },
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

            Text(
                text = "电信 108 回复按套餐逐条列出「总量 / 已使用 / (上月结转)」；解析后按账期覆盖保存，重复查询不会累加。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Preview(name = "浅色", showBackground = true)
@Preview(name = "深色", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun QueryPreview() {
    DataLedgerTheme(dynamicColor = false) {
        QueryScaffold(onSend = { _, _ -> })
    }
}
