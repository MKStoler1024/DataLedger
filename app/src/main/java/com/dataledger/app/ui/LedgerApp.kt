package com.dataledger.app.ui

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.DataUsage
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.DataUsage
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.dataledger.app.data.RecordKind
import com.dataledger.app.ui.screen.DashboardScreen
import com.dataledger.app.ui.screen.LedgerScreen
import com.dataledger.app.ui.screen.QueryScreen
import com.dataledger.app.ui.screen.ScheduleScreen
import com.dataledger.app.ui.screen.SettingsScreen

private enum class Dest(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
) {
    Dashboard("dashboard", "账本", Icons.Filled.AccountBalance, Icons.Outlined.AccountBalance),
    Query("query", "查询", Icons.Filled.Search, Icons.Outlined.Search),
    Schedule("schedule", "定时", Icons.Filled.Alarm, Icons.Outlined.Alarm),
    Monitor("monitor", "监控", Icons.Filled.DataUsage, Icons.Outlined.DataUsage),
    Settings("settings", "设置", Icons.Filled.Settings, Icons.Outlined.Settings),
}

@Composable
fun LedgerApp(vm: LedgerViewModel) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: Dest.Dashboard.route
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val navigateTo: (Dest) -> Unit = { dest ->
        navController.navigate(dest.route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    LaunchedEffect(vm) {
        vm.messages.collect { snackbarHostState.showSnackbar(it) }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            NavigationBar {
                Dest.entries.forEach { dest ->
                    val selected = currentRoute == dest.route
                    NavigationBarItem(
                        selected = selected,
                        onClick = { navigateTo(dest) },
                        icon = {
                            Icon(
                                imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                contentDescription = null,
                            )
                        },
                        label = { Text(dest.label) },
                    )
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = Dest.Dashboard.route,
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .consumeWindowInsets(padding),
        ) {
            composable(Dest.Dashboard.route) {
                val state by vm.dashboard.collectAsStateWithLifecycle()
                DashboardScreen(
                    state = state,
                    onNavigateToQuery = { navigateTo(Dest.Query) },
                    onRetry = vm::retry,
                )
            }
            composable(Dest.Query.route) {
                val ledger by vm.ledgerState.collectAsStateWithLifecycle()
                QueryScreen(
                    onSend = { carrier, command, subId -> vm.sendSms(context, carrier, command, subId) },
                    snapshots = ledger.snapshots,
                )
            }
            composable(Dest.Schedule.route) {
                val scheduleConfig by vm.scheduleConfig.collectAsStateWithLifecycle()
                ScheduleScreen(
                    config = scheduleConfig,
                    onUpdate = vm::updateScheduleConfig,
                    onTest = vm::runScheduledQueryNow,
                )
            }
            composable(Dest.Monitor.route) {
                val records by vm.records.collectAsStateWithLifecycle()
                val localUsage by vm.localUsage.collectAsStateWithLifecycle()
                LedgerScreen(
                    records = records,
                    localUsage = localUsage,
                    onRefreshLocalUsage = vm::refreshLocalUsage,
                    onAddPurchase = { carrier, amount, note, subId ->
                        vm.addRecord(carrier, RecordKind.PURCHASE, amount, note, subId)
                    },
                    onDelete = vm::deleteRecord,
                    onUndoDelete = vm::undoDelete,
                )
            }
            composable(Dest.Settings.route) {
                val plans by vm.plans.collectAsStateWithLifecycle()
                val aiConfig by vm.aiConfig.collectAsStateWithLifecycle()
                val aiModels by vm.aiModels.collectAsStateWithLifecycle()
                val uiConfig by vm.uiConfig.collectAsStateWithLifecycle()
                val scheduleConfig by vm.scheduleConfig.collectAsStateWithLifecycle()
                SettingsScreen(
                    plans = plans,
                    aiConfig = aiConfig,
                    aiModels = aiModels,
                    uiConfig = uiConfig,
                    scheduleConfig = scheduleConfig,
                    onUpdatePlan = vm::updatePlan,
                    onUpdateAiConfig = vm::updateAiConfig,
                    onFetchModels = vm::fetchModels,
                    onUpdateUiConfig = vm::updateUiConfig,
                    onUpdateScheduleConfig = vm::updateScheduleConfig,
                    onTestScheduledQuery = vm::runScheduledQueryNow,
                )
            }
        }
    }
}
