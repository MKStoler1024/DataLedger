// AGP 9.0+ 内建 Kotlin 支持：不再应用 org.jetbrains.kotlin.android（见 Android-MD3-Knowledge
// 07-Development-Rules/compose-coding-rules.md「2026-11-16 实证补充」）。
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
}
