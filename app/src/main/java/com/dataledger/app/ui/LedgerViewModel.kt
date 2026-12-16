package com.dataledger.app.ui

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.dataledger.app.data.AiConfig
import com.dataledger.app.data.Carrier
import com.dataledger.app.data.LedgerRecord
import com.dataledger.app.data.LedgerRepository
import com.dataledger.app.data.PlanConfig
import com.dataledger.app.data.RecordKind
import com.dataledger.app.data.ScheduleConfig
import com.dataledger.app.data.UiConfig
import com.dataledger.app.data.LedgerState
import com.dataledger.app.ledger.LedgerEngine
import com.dataledger.app.monitor.LocalUsageReader
import com.dataledger.app.monitor.LocalUsageResult
import com.dataledger.app.sms.AiSmsInterpreter
import com.dataledger.app.sms.QueryScheduler
import com.dataledger.app.sms.SmsQuery
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class LedgerViewModel(application: Application) : AndroidViewModel(application) {

    private val repo = LedgerRepository.get(application)
    private val engine = LedgerEngine()
    private val retry = MutableStateFlow(0)

    init {
        // 应用启动/升级后幂等恢复定时任务（开机由 BootReceiver 再恢复一次）
        viewModelScope.launch(Dispatchers.IO) {
            val app = getApplication<Application>()
            QueryScheduler.apply(app, repo.state.value.scheduleConfig)
            // 旧快照（subId=null）自动归属到匹配的 SIM，避免双卡筛选后变成“谁都不算”
            repo.state.value.snapshots
                .filter { it.subId == null }
                .forEach { snap ->
                    val subId = com.dataledger.app.sms.SimCards.matchSnapshot(app, snap.carrier, snap.phoneNumber)
                    if (subId != null) repo.updateSnapshotSubId(snap.id, subId)
                }
        }
    }

    val ledgerState: StateFlow<LedgerState> =
        repo.state.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LedgerState())

    val dashboard: StateFlow<DashboardUiState> =
        combine(repo.state, retry) { state, _ -> state }
            .map { state ->
                runCatching {
                    val carriers = engine.dashboard(state, System.currentTimeMillis())
                        .filter { it.snapshot != null }
                    if (carriers.isEmpty()) DashboardUiState.Empty
                    else DashboardUiState.Content(carriers)
                }.getOrElse { DashboardUiState.Error("账本数据读取失败，请重试") }
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DashboardUiState.Loading)

    val records: StateFlow<List<LedgerRecord>> =
        repo.state.map { s -> s.records.sortedByDescending { it.timestamp } }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val plans: StateFlow<Map<Carrier, PlanConfig>> =
        repo.state.map { it.plans }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    val aiConfig: StateFlow<AiConfig> =
        repo.state.map { it.aiConfig }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AiConfig())

    private val _aiModels = MutableStateFlow<List<String>>(emptyList())
    val aiModels: StateFlow<List<String>> = _aiModels.asStateFlow()

    /** 拉取模型列表；若当前模型不在列表里，优先选天翼（Xing）模型 */
    fun fetchModels(baseUrl: String, apiKey: String) {
        viewModelScope.launch(Dispatchers.IO) {
            AiSmsInterpreter.fetchModels(baseUrl, apiKey)
                .onSuccess { list ->
                    _aiModels.value = list
                    _messages.tryEmit("获取到 ${list.size} 个模型")
                    val cfg = repo.state.value.aiConfig
                    if (list.isNotEmpty() && (cfg.model.isBlank() || cfg.model !in list)) {
                        AiSmsInterpreter.pickPreferredModel(list)?.let { picked ->
                            repo.updateAiConfig(cfg.copy(model = picked))
                        }
                    }
                }
                .onFailure { _messages.tryEmit("获取模型失败：${it.message ?: "请检查地址与 Key"}") }
        }
    }

    val uiConfig: StateFlow<UiConfig> =
        repo.state.map { it.uiConfig }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiConfig())

    val scheduleConfig: StateFlow<ScheduleConfig> =
        repo.state.map { it.scheduleConfig }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ScheduleConfig())

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    private val _localUsage = MutableStateFlow<LocalUsageResult?>(null)
    val localUsage: StateFlow<LocalUsageResult?> = _localUsage.asStateFlow()

    /** 读取本机系统移动流量（需「使用情况访问」权限；无权限时返回 NoPermission 由 UI 引导授权） */
    fun refreshLocalUsage() {
        viewModelScope.launch(Dispatchers.IO) {
            val state = repo.state.value
            val engine = LedgerEngine()
            val resetDay = state.plan(Carrier.TELECOM).resetDay
            val now = System.currentTimeMillis()
            val periodKey = engine.currentPeriod(now, resetDay)
            val (start, end) = engine.periodRange(periodKey, resetDay)
            _localUsage.value = LocalUsageReader.queryMobile(
                getApplication<Application>(),
                start,
                now.coerceAtMost(end),
                sims = com.dataledger.app.sms.SimCards.active(getApplication<Application>()).map { it.subId to it.iccid },
            )
        }
    }

    fun retry() {
        retry.value++
    }

    fun sendSms(context: Context, carrier: Carrier, command: String, subId: Int? = null) {
        val appContext = context.applicationContext
        // SmsManager 调用/OEM 实现可能阻塞，不能在主线程执行
        viewModelScope.launch(Dispatchers.IO) {
            try {
                SmsQuery.sendQuery(appContext, carrier, command, subId)
                _messages.tryEmit("已发送 $command → ${carrier.smsNumber}")
            } catch (e: Exception) {
                _messages.tryEmit("短信发送失败：${e.message ?: "请检查短信权限"}")
            }
        }
    }

    fun addRecord(carrier: Carrier, kind: RecordKind, amount: Double, note: String, subId: Int? = null) {
        viewModelScope.launch(Dispatchers.IO) { repo.addRecord(carrier, kind, amount, note, subId = subId) }
    }

    fun deleteRecord(record: LedgerRecord) {
        viewModelScope.launch(Dispatchers.IO) { repo.deleteRecord(record.id) }
    }

    fun undoDelete(record: LedgerRecord) {
        viewModelScope.launch(Dispatchers.IO) { repo.restoreRecord(record) }
    }

    fun updatePlan(plan: PlanConfig) {
        viewModelScope.launch(Dispatchers.IO) { repo.updatePlan(plan) }
    }

    fun updateAiConfig(config: AiConfig) {
        viewModelScope.launch(Dispatchers.IO) { repo.updateAiConfig(config) }
    }

    fun updateUiConfig(config: UiConfig) {
        viewModelScope.launch(Dispatchers.IO) { repo.updateUiConfig(config) }
    }

    fun updateScheduleConfig(config: ScheduleConfig) {
        viewModelScope.launch(Dispatchers.IO) {
            repo.updateScheduleConfig(config)
            QueryScheduler.apply(getApplication<Application>(), config)
        }
    }

    /** 立即测试定时查询完整链路（发送 → 回复 → AI 解析 → 通知） */
    fun runScheduledQueryNow() {
        QueryScheduler.runTestNow(getApplication<Application>())
        _messages.tryEmit("已触发定时查询测试")
    }
}
