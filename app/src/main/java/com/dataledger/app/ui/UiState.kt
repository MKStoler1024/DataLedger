package com.dataledger.app.ui

import com.dataledger.app.ledger.CarrierDashboard

/** 仪表盘互斥状态（compose-coding-rules S3：sealed interface，避免多个布尔组合出非法态） */
sealed interface DashboardUiState {
    data object Loading : DashboardUiState
    data object Empty : DashboardUiState
    data class Content(val carriers: List<CarrierDashboard>) : DashboardUiState
    data class Error(val message: String) : DashboardUiState
}
