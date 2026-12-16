package com.dataledger.app.ui.components

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.dataledger.app.ui.theme.LocalSpacing

/** 分组小标题（借鉴 MAA-Meow 的 SectionHeader：小号、低对比、不抢内容） */
@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    val spacing = LocalSpacing.current
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier.padding(start = spacing.xs, bottom = spacing.xs),
    )
}
