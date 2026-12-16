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
import com.dataledger.app.ledger.LedgerEngine
import com.dataledger.app.sms.SmsQuery
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

class LedgerViewModel(application: Application) : AndroidViewModel(application) {

    private val repo = LedgerRepository.get(application)
    private val engine = LedgerEngine()
    private val retry = MutableStateFlow(0)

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

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    fun retry() {
        retry.value++
    }

    fun sendSms(context: Context, carrier: Carrier, command: String) {
        try {
            SmsQuery.sendQuery(context, carrier, command)
            _messages.tryEmit("已发送 $command → ${carrier.smsNumber}")
        } catch (e: Exception) {
            _messages.tryEmit("短信发送失败：${e.message ?: "请检查短信权限"}")
        }
    }

    fun addRecord(carrier: Carrier, kind: RecordKind, amount: Double, note: String) {
        repo.addRecord(carrier, kind, amount, note)
    }

    fun deleteRecord(record: LedgerRecord) {
        repo.deleteRecord(record.id)
    }

    fun undoDelete(record: LedgerRecord) {
        repo.restoreRecord(record)
    }

    fun updatePlan(plan: PlanConfig) {
        repo.updatePlan(plan)
    }

    fun updateAiConfig(config: AiConfig) {
        repo.updateAiConfig(config)
    }
}
