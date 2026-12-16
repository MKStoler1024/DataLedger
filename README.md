# 流量账本 DataLedger

手机端流量监测 + 账本应用：短信自动查询运营商套餐余量（按电信 108 真机格式结构化解析），可选 AI API 解析与配文提示，月度归零、结转识别、套餐外购买全记录。Material Design 3（Jetpack Compose），Android 9（API 28）为底线。

## 许可证

本项目以 **GNU General Public License v3.0（GPL-3.0-only）** 发布，详见 [LICENSE](LICENSE)。

## 市调结论（为什么自建）

| 方案 | 成熟度 | 问题 |
|---|---|---|
| 官方APP（移动掌厅/联通手厅/电信欢GO） | 成熟 | 广告重、无自动账本、需手动翻页 |
| [leekleak/traffic-light](https://github.com/leekleak/traffic-light)（96k⭐，GPL-3.0） | 成熟 | Shizuku 统计**手机侧消耗**，不查运营商侧余额/账单 |
| [Kvotka](https://github.com/jakubhekal/kvotka) | 较成熟 | 同上，系统统计口径 |
| [SmsForwarder](https://github.com/pppscn/SmsForwarder)（22k⭐） | 成熟 | 短信转发动机，不是账本 |
| 逆向官方APP登录查询 | — | 签名校验 + 接口加密 + 改版即挂，不走这条路 |

**市场空白**：没有现成开源方案做「运营商短信结构化解析 + 月度账本（归零/结转/套餐外）」→ 自建，走**短信查询路线**。

## 技术路线

```
用户点「发送查询」/ 定时 Worker → SmsQuery 发免费指令 → 运营商回复（长短信会拆成多个 PDU 分片）
   → SmsReceiver：按发件人拼接分片 → 写入 SmsQueue → 入队 WorkManager（立即返回，不阻塞广播）
   → SmsProcessWorker（后台）：
       AI 已启用 → AiSmsInterpreter（OpenAI 兼容，读超时 60s）→ AiResultParser 严格校验 JSON
       失败/未启用 → 本地 SmsParser（正则结构化解析）
       → LedgerRepository 按「运营商 + 账期」覆盖保存快照（重复查询不累加）
       → notifyOnComplete 时发系统通知（QueryNotifier）
   → LedgerEngine 汇总：剩余 / 结转 / 语音 / 套餐外购买
   → 查询页 / 仪表盘通过 StateFlow 自动刷新显示结果
```

**为什么不用 goAsync 等 AI**：BroadcastReceiver 约 10 秒就会 ANR（真机实测 AI 17 秒即触发 `ANR in com.dataledger.app`，Reason 为 `SMS_RECEIVED` 广播）。所以接收器只做毫秒级入队，AI 解析交给 WorkManager Worker。

短信指令（公开核实；电信 108 格式已用真机截图核实）：

- 电信 `108` → 10001（套餐余量）；`102` → 10001（话费）
- 移动 `CXLL` → 10086；`CXHF` → 10086
- 联通 `CXLL` → 10010；`CXYE` → 10010

### 电信 108 格式解析规则

真机原文（2026-12-16）：

```
尊敬的客户:您当前查询的号码 15303651701，您的各项套餐使用情况如下：
5G畅享59元套餐:国内通话总量200分钟已使用0分钟;
手机上网国内流量(09)总量6224.05MB已使用0.00(上月结转)MB;
手机上网国内流量(09)总量10240.00MB已使用0.00MB;
100G校园通用流量包:手机上网国内流量(08)总量102400.00MB已使用102400.00MB;
40G校园通用流量包:手机上网国内流量(08)总量40960.00MB已使用23900.98MB;
校园100分钟超值包:国内通话总量100分钟已使用1分钟;
如查询更多信息，请登陆www.189.cn或下载电信营业厅。
```

- 取「如下：」之后正文、截掉尾部「如查询更多信息」
- 按 `;` 拆条；每条 `总量 X 已使用 Y`
- 带冒号的条目新起套餐名，不带冒号的继承上一个套餐名
- `已使用 X(上月结转)Y` → `isCarryover = true`（结转来自短信标记，不靠猜）
- `单位 MB/GB/KB` 归一到 MB（1GB=1024MB）；`分钟` 标记 `isVoice`
- 解析结果：`QuotaItem(packageName, resource, unit, total, used, isCarryover, isVoice)`

## AI 短信解析（可选，可关闭）

设置页「AI 短信解析」：

- API 地址（OpenAI 兼容，例 `https://api.openai.com/v1`，自动补 `/chat/completions`）
- 模型、API Key
- 「生成配文提示」开关 + 「配文提示要求」（附加指令，如“剩余不足 10% 时提醒购买流量包；口语化”）
- 仅当启用且地址/模型/Key 完整时才调用；**任何网络/鉴权/格式错误自动回退本地规则**，不影响记账
- 请求超时：连接 10s / 读取 25s；响应超过 200k 字符截断
- Key 与短信正文会发往所填 API 地址，Key 存在本机 `files/ledger.json`

AI 必须输出的标准化 JSON（`AiResultParser` 严格校验，数字非负有限、无效条目丢弃）：

```json
{
  "phone_number": "15303651701",
  "balance_yuan": 46.8,
  "items": [
    {"package_name": "5G畅享59元套餐", "resource": "手机上网国内流量(09)", "unit": "MB",
     "total": 6224.05, "used": 0.0, "is_carryover": true, "is_voice": false}
  ],
  "purchase": {"detected": false, "mb": 0},
  "hint": "本月还有 6GB 结转流量，月底清零前记得用完"
}
```

`hint` 即配文提示，显示在仪表盘运营商卡片上。系统提示词内置解析规则（见 `AiSmsInterpreter.DEFAULT_RULES`），用户可追加要求但不得改变 JSON 结构。

## 账本模型

- **账期**按运营商归零日（1–28）划分：未到归零日仍属上一账期 → 到达归零日自动进入新账期（即每月归零）
- **快照覆盖**：同一运营商同一账期只保留最近一次查询（运营商回复是累计值，不能累加）
- **结转**：来自短信里的「(上月结转)」标记，单独汇总结转总量/剩余
- **套餐外购买**：购买确认短信自动记流水，或流水页手动「记一笔」，按账期累计
- **话费余额**：余额回复记 BILL 流水（金额单位元）
- 上期快照仍在时，仪表盘标注「上期数据 · 待重新查询」

## 外观 / 定时查询 / 通知

- **外观**（设置页）：主题模式 跟随系统 / 浅色 / 深色（手动立即生效并持久化）+ 动态取色开关；系统栏图标明暗跟随应用主题
- **定时查询**（设置页）：开关、运营商、间隔（1/3/6/12/24 小时）；`PeriodicWorkRequest` 唯一周期任务；「立即测试一次」走完整链路（发送 → 回复 → AI 解析 → 通知）
- **开机自启动**：`BOOT_COMPLETED` → `BootReceiver` 幂等恢复定时任务；应用启动时也会重新应用一次
- **查询完成系统通知**：发送回复解析成功后发通知（剩余/结转/AI 提示），受设置开关控制，Android 13+ 会请求通知权限
- **查询页结果**：点「发送查询」后显示“已发送，等待运营商回复…”；回复解析完成自动显示最近一次查询的汇总、AI 提示与分条明细

## 构建

底线 Android 9（API 28）；工具版本按知识库样本工程（2026-11-23 实证编译通过）：

| 工具 | 版本 |
|---|---|
| AGP | 9.4.1（内建 Kotlin，不应用 kotlin.android 插件） |
| Gradle | 9.8.1（wrapper 已带入） |
| Kotlin + Compose 插件 | 2.3.21 |
| Compose BOM | 2026.12.00（material3 1.5.0 / Compose 1.13.1） |
| compileSdk / targetSdk | 37（compileSdkMinor 2）/ 37 |
| lifecycle | 2.11.1 |

```bash
# 本机已配好最小环境（tools/：JDK 21 + Android SDK 37.2 + build-tools），一键构建：
.\tools\build-android.ps1
# 等价于在 DataLedger 下：
#   java -cp gradle/wrapper/gradle-wrapper.jar org.gradle.wrapper.GradleWrapperMain :app:testDebugUnitTest :app:assembleDebug
```

### 验证结果（2026-12-16）

- 本机：`:app:testDebugUnitTest` 通过（14 个测试：SmsParser 6 / AiResultParser 4 / LedgerEngine 4），`:app:assembleDebug` 通过，产出 `app/build/outputs/apk/debug/app-debug.apk`（约 63MB）
- 云端 GitHub Actions：`.github/workflows/android.yml`，仓库 [MKStoler1024/DataLedger](https://github.com/MKStoler1024/DataLedger)（私有），push 自动跑单测 + 打包 + 上传 APK 产物，最近一次运行通过（5m28s）
- 仍存留的 deprecation 警告（不阻断构建）：`PasswordVisualTransformation`、旧版 `Slider` 重载，后续按 material3 新 API 迁移

首次使用：

1. 「设置」→ 选运营商、归零日；如需 AI 填地址/模型/Key 并保存
2. 「查询」→ 选电信 → 发送查询（授权短信权限）
3. 收到 108 回复 → 自动落账 → 「账本」查看套餐明细与结转；「流水」查看购买/余额记录

## 结构

```
app/src/main/java/com/dataledger/app/
├── data/        Model / LedgerStore(JSON 文件) / LedgerRepository(单例)
├── ledger/      LedgerEngine（账期归零、结转/购买汇总）
├── sms/         SmsParser（电信结构化 + 兜底）/ SmsQuery / SmsReceiver
│                AiSmsInterpreter（OpenAI 兼容 HTTP）/ AiResultParser（严格 JSON 校验）
├── util/        MiniJson（纯 Kotlin 迷你 JSON 解析，用于 AI 输出）
└── ui/
    ├── theme/   Color(完整浅/深 fallback) / Shape(五档) / Spacing(token) / Theme(唯一入口 + Surface)
    ├── components/ StateViews（加载/空/错误）/ QuotaCards（总剩余/运营商卡/套餐条目）
    ├── screen/  Dashboard / Query / Ledger / Settings（浅色+深色 @Preview）
    ├── preview/ 预览样本（与电信截图一致）
    └── LedgerViewModel / UiState（sealed 状态）/ LedgerApp（NavigationBar + NavHost）
```

`res/values/strings.xml` 仅保留应用名；主题在 Compose 层定义。

## MD3 知识库对照（[lwhhz/Android-MD3-Knowledge](https://github.com/lwhhz/Android-MD3-Knowledge)）

已完整阅读：`AI-INSTRUCTIONS.md`、`07-Development-Rules/` 三篇、`01-Foundations/`（spacing / shape-system / typography 等）、`02-Components/`（cards / chips / navigation-bar / progress-indicator 等）、`03-Android-Compose/`（material-theme / color-scheme / components-api / typography / window-insets / implementation-deltas）、`00-Metadata/version-tracking.md` 当前快照、`09-Sample-Apps/PrismGallery` 样本工程配置。

落地对照：

- 单一 `MaterialTheme` 入口 + 外层 `Surface`；浅/深/动态取色三路径，静态回退完整（material-theme / color-scheme）
- 组件不写裸色值/裸字号/裸圆角（C1–C3），圆角仅主题五档（4/8/12/16/28）
- 间距走 `LocalSpacing` token（2/4/8/12/16/24/32，8dp 基线）
- 列表 `LazyColumn`/`LazyRow` + `key` + `contentType`（B3 / T4 / P2）
- ViewModel 状态用 `collectAsStateWithLifecycle`（T2），UiState 用 `sealed interface`（S3）
- 四态齐全：加载/空（带下一步动作）/错误（可重试）/有内容；删除用 Snackbar + 撤销（E1–E4）
- 屏幕与可复用组件分层，组件无状态、状态向下事件向上（S1/S2/S4）
- `@OptIn(ExperimentalMaterial3Api::class)` 均有原因注释（TopAppBar 在 1.5.0 为实验 API）（R1）
- 关键屏幕 `@Preview` 覆盖浅色/深色（Q1）
- 构建版本从 `version-tracking.md` 与 PrismGallery 样本取，不猜版本号（V2 / V3 / V4）
- 未用 baseline NavigationBar 之外的 Expressive 实验组件；NavigationBar 保持 4 个目的地 3–5 范围
