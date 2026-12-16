package com.dataledger.app.data

/** 运营商与查询指令（电信 108 格式已按 2026-12-16 真机截图核实） */
enum class Carrier(
    val displayName: String,
    val smsNumber: String,
    val dataQuery: String,
    val balanceQuery: String,
    val shareQuery: String? = null,
) {
    TELECOM("中国电信", "10001", "108", "102"),
    MOBILE("中国移动", "10086", "CXLL", "CXHF", "GXLL"),
    UNICOM("中国联通", "10010", "CXLL", "CXYE");

    companion object {
        fun fromSender(address: String): Carrier? =
            entries.firstOrNull { address.trim().endsWith(it.smsNumber) }
    }
}

/**
 * 一条套餐资源。电信 108 示例：
 * 5G畅享59元套餐:国内通话总量200分钟已使用0分钟;
 * 手机上网国内流量(09)总量6224.05MB已使用0.00(上月结转)MB;
 * packageName=套餐/流量包名；isCarryover=是否「上月结转」。
 */
data class QuotaItem(
    val packageName: String,
    val resource: String,
    val unit: String,
    val total: Double,
    val used: Double,
    val isCarryover: Boolean,
    val isVoice: Boolean,
) {
    val remaining: Double get() = (total - used).coerceAtLeast(0.0)
    val overage: Double get() = (used - total).coerceAtLeast(0.0)
}

/** 套餐资源的业务分类（用于首页分类筛选与汇总） */
enum class UsageCategory(val label: String) {
    DATA("流量"),
    VOICE("语音"),
    SMS("短信"),
    BROADBAND("宽带"),
}

fun QuotaItem.category(): UsageCategory {
    val text = resource + packageName
    return when {
        isVoice || unit == "分钟" || text.contains("通话") || text.contains("语音") -> UsageCategory.VOICE
        text.contains("短信") -> UsageCategory.SMS
        text.contains("宽带") -> UsageCategory.BROADBAND
        else -> UsageCategory.DATA
    }
}

/** 定向流量：不计入通用流量总量，单独展示 */
fun QuotaItem.isDirectional(): Boolean =
    !isVoice && (resource.contains("定向") || packageName.contains("定向"))

/** 一次短信查询得到的完整快照（同运营商同账期同卡覆盖保存，避免重复累加） */
data class UsageSnapshot(
    val id: Long,
    val carrier: Carrier,
    val phoneNumber: String?,
    val fetchedAt: Long,
    val periodKey: String,
    val items: List<QuotaItem>,
    val rawBody: String,
    val balanceYuan: Double? = null,
    /** AI 生成的配文提示（可选） */
    val aiHint: String? = null,
    /** 来源 SIM 的 subscriptionId（双卡区分；null 表示未知/默认卡） */
    val subId: Int? = null,
)

enum class RecordKind(val label: String) {
    PURCHASE("套餐外购买"),
    MANUAL_USAGE("手动记录"),
    BILL("话费余额"),
}

/** 事件型记录：套餐外购买、手动记录、话费余额 */
data class LedgerRecord(
    val id: Long,
    val carrier: Carrier,
    val timestamp: Long,
    val kind: RecordKind,
    val amount: Double,
    val note: String,
    /** 关联 SIM 的 subscriptionId（双卡区分；null 表示默认/未知） */
    val subId: Int? = null,
)

data class PlanConfig(
    val carrier: Carrier,
    val resetDay: Int = 1,
)

/** 外观设置：亮暗色手动控制 + 动态取色开关 */
enum class ThemeMode(val label: String) {
    SYSTEM("跟随系统"),
    LIGHT("浅色"),
    DARK("深色");

    companion object {
        fun fromName(name: String): ThemeMode = entries.firstOrNull { it.name == name } ?: SYSTEM
    }
}

data class UiConfig(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColor: Boolean = true,
)

/** 定时查询配置：周期发送查询短信；完成时可按开关发系统通知 */
enum class ScheduleType { FIXED_TIME, INTERVAL }

data class ScheduleConfig(
    val enabled: Boolean = false,
    val type: ScheduleType = ScheduleType.FIXED_TIME,
    /** 每天查询时间点，格式 "HH:mm"，可多个 */
    val times: List<String> = emptyList(),
    /** 星期过滤（ISO：1=周一…7=周日）；空 = 每天 */
    val daysOfWeek: Set<Int> = emptySet(),
    /** 间隔模式：首次开始时间（epoch ms）与间隔分钟 */
    val startTimeMs: Long? = null,
    val intervalMinutes: Int = 360,
    val carrier: Carrier = Carrier.TELECOM,
    val notifyOnComplete: Boolean = true,
    /** 定时查询使用的 SIM；null = 系统默认卡 */
    val subId: Int? = null,
)

/** AI 解析配置（OpenAI 兼容），默认关闭 */
data class AiConfig(
    val enabled: Boolean = false,
    val baseUrl: String = "https://api-maas.teleai.com.cn/v1",
    val model: String = "Xing4.1-Preview",
    val apiKey: String = "",
    /** 是否让 AI 输出配文提示 */
    val hintEnabled: Boolean = true,
    /** 给 AI 的额外要求（配文风格 / 提示策略等） */
    val hintInstruction: String = "",
    /** AI 首轮发现共享流量查询提示时，是否自动发起第二轮共享流量查询（移动 GXLL） */
    val autoShareQuery: Boolean = false,
)

data class LedgerState(
    val snapshots: List<UsageSnapshot> = emptyList(),
    val records: List<LedgerRecord> = emptyList(),
    val plans: Map<Carrier, PlanConfig> = emptyMap(),
    val aiConfig: AiConfig = AiConfig(),
    val uiConfig: UiConfig = UiConfig(),
    val scheduleConfig: ScheduleConfig = ScheduleConfig(),
) {
    fun plan(carrier: Carrier): PlanConfig = plans[carrier] ?: PlanConfig(carrier)
}
