# 流量账本 DataLedger

短信自动查询运营商套餐余量（电信 108 结构化解析），可选 AI API 解析与配文提示；月度归零、结转识别、套餐外购买记录。双卡支持。Material Design 3，Android 9+。

## 许可证

GPL-3.0-only，见 [LICENSE](LICENSE)。

## 功能

- 短信查询：电信 108 / 移动 CXLL / 联通 CXLL → 自动解析套餐余量（流量/语音/短信/宽带分类，含上月结转）
- 双卡：识别 SIM 与运营商，查询、定时、首页、监控均按卡区分；单卡走系统默认卡
- AI 解析（可选）：OpenAI 兼容接口，失败回退本地规则；可生成配文提示
- 监控：本机系统流量（NetworkStatsManager）+ App 排行；套餐外购买记录
- 定时查询：间隔 1–24h，开机自启动，查询完成系统通知
- 外观：跟随系统 / 浅色 / 深色 + 动态取色

## 短信指令

- 电信 `108` → 10001；`102` 话费
- 移动 `CXLL` → 10086；`CXHF` 话费
- 联通 `CXLL` → 10010；`CXYE` 话费

## 构建

minSdk 28。`./gradlew :app:assembleDebug`（或 `tools\build-android.ps1`）。云端 CI 见 [MKStoler1024/DataLedger](https://github.com/MKStoler1024/DataLedger)。

## 结构

```
app/src/main/java/com/dataledger/app/
├── data/        Model / LedgerStore(JSON) / LedgerRepository(单例)
├── ledger/      LedgerEngine（账期、结转/购买汇总）
├── sms/         SmsParser / SmsQuery / SmsReceiver / SmsQueue / SmsProcessWorker
│                ScheduledQueryWorker / QueryScheduler / QueryNotifier / BootReceiver / SimCards
│                AiSmsInterpreter / AiResultParser
├── monitor/     LocalUsageReader（本机系统流量）
├── util/        MiniJson
└── ui/          theme / components / screen / preview / LedgerViewModel / LedgerApp
```
