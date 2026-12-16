# 变更记录（遵循 Android-MD3-Knowledge 开发规则：每次改动同步本文件）

## 0.2.1 — 2026-12-16
- 修复通用兜底解析窗口：关键词后的数值才计入（`SmsParserTest.genericFallbackForOtherCarriers`）
- 替换 `SmsManager.getDefault()`（API 31+ 用 getSystemService）与 `Icons.Filled.Send`（AutoMirrored）
- 新增 GitHub Actions workflow（直接使用 runner SDK 的 sdkmanager 安装 platform 37.2 / build-tools 37.0.0）：单测 + assembleDebug + 上传 APK
- 本机最小环境：JDK 21 + Android SDK（37.2 / build-tools 37.0.0 / platform-tools）+ wrapper 9.8.1；新增 `tools/build-android.ps1`
- 验证：本地 14 测试通过 + APK 打包成功；云端 CI 通过（5m28s）

## 0.2.0 — 2026-12-16
- 构建对齐知识库样本：AGP 9.4.1 / Gradle 9.8.1 / Kotlin 2.3.21 / Compose BOM 2026.12.00 / compileSdk 37.2 / targetSdk 37；**minSdk 28（Android 9 底线）**；移除 Room/KSP、改为 JSON 文件 + 单例仓库
- 电信 108 真机格式结构化解析：多套餐条目、套餐名继承、GB/MB 归一、语音分钟、`(上月结转)` 识别；按「运营商+账期」覆盖保存快照
- 账本引擎：归零日账期（1–28）、上期快照标记、结转汇总、账期内套餐外购买汇总、话费流水
- AI 短信解析（可选）：OpenAI 兼容 chat/completions，内置系统提示词输出标准化 JSON；配文提示（hint）开关+附加要求；严格校验 + 失败回退本地解析；设置页配置区；卡片展示 AI 提示
- MD3 重构：单一主题入口 + Surface、完整浅/深 fallback、间距 token、shapes 五档、Lazy 列表 key/contentType、collectAsStateWithLifecycle、sealed UiState、四态、删除撤销、浅/深预览
- 单测：SmsParserTest / AiResultParserTest / LedgerEngineTest
- 备注：本机无 Android SDK 未实机编译；解析正则已用等价脚本对截图文本验证
