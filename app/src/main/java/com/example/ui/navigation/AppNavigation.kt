package com.example.ui.navigation

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.CurrencyExchange
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.outlined.Assessment
import androidx.compose.material.icons.outlined.CurrencyExchange
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.People
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.data.local.AppDatabase
import com.example.data.local.SmartDebtDatabase
import com.example.data.remote.CloudSyncRepository
import com.example.data.repository.AccountingRepository
import com.example.ui.screens.AboutApplicationScreen
import com.example.ui.screens.AddCustomerScreen
import com.example.ui.screens.AddDebtScreen
import com.example.ui.screens.AddPaymentScreen
import com.example.ui.screens.AiAssistantScreen
import com.example.ui.screens.AiDeveloperScreen
import com.example.ui.screens.AppPermissionsScreen
import com.example.ui.screens.AppearanceSettingsScreen
import com.example.ui.screens.ApplicationSettingsScreen
import com.example.ui.screens.BackupAndRestoreScreen
import com.example.ui.screens.CloudSyncScreen
import com.example.ui.screens.CustomerDetailsScreen
import com.example.ui.screens.CustomerStatementsScreen
import com.example.ui.screens.CustomersScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.EditCustomerScreen
import com.example.ui.screens.FinancialReportsScreen
import com.example.ui.screens.FinancialTransactionsScreen
import com.example.ui.screens.IconChangerScreen
import com.example.ui.screens.ImportDatabaseScreen
import com.example.ui.screens.IncomingTransfersScreen
import com.example.ui.screens.MoreHubScreen
import com.example.ui.screens.RemindersScreen
import com.example.ui.screens.SmsHistoryScreen
import com.example.ui.screens.SmsMessagingScreen
import com.example.ui.screens.SmsTemplatesScreen
import com.example.ui.screens.TransferMatchingScreen
import com.example.ui.screens.YemenFinanceScreen
import com.example.ui.viewmodel.AuthUiState
import com.example.ui.viewmodel.CloudSyncViewModel
import com.example.ui.viewmodel.CloudSyncViewModelFactory
import com.example.ui.viewmodel.CustomerViewModel
import com.example.ui.viewmodel.CustomerViewModelFactory
import com.example.ui.viewmodel.DebtViewModel
import com.example.ui.viewmodel.DebtViewModelFactory
import com.example.ui.viewmodel.MainViewModel

private data class TopLevelNavItem(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val route: Any,
    val tag: String
)

@Composable
fun AppNavigation(
    viewModel: MainViewModel,
    debtViewModel: DebtViewModel? = null,
    customerViewModel: CustomerViewModel? = null,
    cloudSyncViewModel: CloudSyncViewModel? = null,
    navController: NavHostController? = null
) {
    val context = LocalContext.current.applicationContext
    val resolvedCloudSyncViewModel: CloudSyncViewModel = cloudSyncViewModel ?: viewModel(
        factory = CloudSyncViewModelFactory(
            CloudSyncRepository(
                context = context,
                db = SmartDebtDatabase.getInstance(context)
            )
        )
    )

    AuthenticatedAppContent(
        viewModel = viewModel,
        debtViewModel = debtViewModel,
        customerViewModel = customerViewModel,
        cloudSyncViewModel = resolvedCloudSyncViewModel,
        navControllerOverride = navController
    )
}

@Composable
private fun AuthenticatedAppContent(
    viewModel: MainViewModel,
    debtViewModel: DebtViewModel?,
    customerViewModel: CustomerViewModel?,
    cloudSyncViewModel: CloudSyncViewModel,
    navControllerOverride: NavHostController?
) {
    val context = LocalContext.current.applicationContext
    val navController = navControllerOverride ?: rememberNavController()
    val smartDb = remember(context) { SmartDebtDatabase.getInstance(context) }
    val resolvedDebtViewModel: DebtViewModel = debtViewModel ?: viewModel(
        factory = DebtViewModelFactory(
            debtDao = smartDb.debtDao(),
            paymentDao = smartDb.paymentDao()
        )
    )
    val resolvedCustomerViewModel: CustomerViewModel = customerViewModel ?: viewModel(
        factory = CustomerViewModelFactory(
            repository = AccountingRepository(smartDb),
            customerRecordDao = AppDatabase.getInstance(context).customerDao()
        )
    )
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        viewModel.events.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    val topLevelItems = remember {
        listOf(
            TopLevelNavItem("الرئيسية", Icons.Filled.Dashboard, Icons.Outlined.Dashboard, RouteDashboard, "nav_dashboard"),
            TopLevelNavItem("العملاء", Icons.Filled.People, Icons.Outlined.People, RouteCustomers, "nav_customers"),
            TopLevelNavItem("الحوالات", Icons.Filled.CurrencyExchange, Icons.Outlined.CurrencyExchange, RouteIncomingTransfers, "nav_transfers"),
            TopLevelNavItem("التقارير", Icons.Filled.Assessment, Icons.Outlined.Assessment, RouteFinancialReports, "nav_reports"),
            TopLevelNavItem("المزيد", Icons.Filled.GridView, Icons.Outlined.GridView, RouteMoreHub, "nav_more")
        )
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination

    val isTopLevel = currentDestination?.let { dest ->
        dest.hasRoute<RouteDashboard>() ||
            dest.hasRoute<RouteCustomers>() ||
            dest.hasRoute<RouteIncomingTransfers>() ||
            dest.hasRoute<RouteFinancialReports>() ||
            dest.hasRoute<RouteMoreHub>()
    } ?: true

    fun navigateTopLevel(route: Any) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    fun navigateToAddDebt(customerId: Long = -1L) {
        navController.navigate(RouteAddDebt(customerId)) {
            launchSingleTop = true
        }
    }

    fun popBackSafely() {
        if (navController.previousBackStackEntry != null) {
            navController.popBackStack()
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            contentWindowInsets = WindowInsets.safeDrawing,
            bottomBar = {
                if (!useRail && isTopLevel) {
                    NavigationBar(
                        windowInsets = WindowInsets.navigationBars
                    ) {
                        topLevelItems.forEach { item ->
                            val selected = currentDestination?.hasRoute(item.route::class) == true
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTopLevel(item.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = item.label
                                    )
                                },
                                label = {
                                    Text(item.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                },
                                modifier = Modifier.testTag(item.tag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail && isTopLevel) {
                    NavigationRail {
                        topLevelItems.forEach { item ->
                            val selected = currentDestination?.hasRoute(item.route::class) == true
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTopLevel(item.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = item.label
                                    )
                                },
                                label = { Text(item.label) },
                                modifier = Modifier.testTag(item.tag)
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    NavHost(
                        navController = navController,
                        startDestination = RouteDashboard,
                        enterTransition = {
                            fadeIn(animationSpec = tween(180)) +
                                slideInHorizontally(animationSpec = tween(180)) { fullWidth -> fullWidth / 12 }
                        },
                        exitTransition = {
                            fadeOut(animationSpec = tween(140))
                        },
                        popEnterTransition = {
                            fadeIn(animationSpec = tween(160))
                        },
                        popExitTransition = {
                            fadeOut(animationSpec = tween(160)) +
                                slideOutHorizontally(animationSpec = tween(160)) { fullWidth -> fullWidth / 12 }
                        },
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 880.dp)
                    ) {
                        // 1. Dashboard
                        composable<RouteDashboard> {
                            DashboardScreen(
                                viewModel = viewModel,
                                debtViewModel = resolvedDebtViewModel,
                                onNavigateAddDebt = { navigateToAddDebt() },
                                onNavigateAddPayment = { navController.navigate(RouteAddPayment()) { launchSingleTop = true } },
                                onNavigateAddCustomer = { navController.navigate(RouteAddCustomer) { launchSingleTop = true } },
                                onNavigateTransfers = { navigateTopLevel(RouteIncomingTransfers) },
                                onNavigateSms = { navController.navigate(RouteSmsMessaging()) { launchSingleTop = true } },
                                onNavigateImport = { navController.navigate(RouteImportDatabase) { launchSingleTop = true } },
                                onNavigateCustomers = { navigateTopLevel(RouteCustomers) },
                                onNavigateTransactions = { navController.navigate(RouteFinancialTransactions) { launchSingleTop = true } },
                                onNavigateReports = { navigateTopLevel(RouteFinancialReports) },
                                onNavigateAiAssistant = { navController.navigate(RouteAiAssistant) { launchSingleTop = true } },
                                onNavigateCustomerDetails = { id -> navController.navigate(RouteCustomerDetails(id)) },
                                onNavigateCloudSync = { navController.navigate(RouteCloudSync) { launchSingleTop = true } },
                                onNavigateYemenFinance = { navController.navigate(RouteYemenFinance) { launchSingleTop = true } },
                                onNavigateIconChanger = { navController.navigate(RouteIconChanger) { launchSingleTop = true } },
                                onNavigateReminders = { navController.navigate(RouteReminders) { launchSingleTop = true } }
                            )
                        }

                        // 2. Customers
                        composable<RouteCustomers> {
                            CustomersScreen(
                                customerViewModel = resolvedCustomerViewModel,
                                onOpenCustomerDetails = { id -> navController.navigate(RouteCustomerDetails(id)) },
                                onOpenAddCustomer = { navController.navigate(RouteAddCustomer) },
                                onOpenSms = { id -> navController.navigate(RouteSmsMessaging(id)) },
                                onOpenStatement = { id -> navController.navigate(RouteCustomerStatements(id)) }
                            )
                        }

                        // 3. Customer Details
                        composable<RouteCustomerDetails> { entry ->
                            val route = entry.toRoute<RouteCustomerDetails>()
                            CustomerDetailsScreen(
                                customerId = route.customerId,
                                viewModel = viewModel,
                                onBack = { popBackSafely() },
                                onEdit = { id -> navController.navigate(RouteEditCustomer(id)) },
                                onAddDebt = { id -> navigateToAddDebt(id) },
                                onAddPayment = { id -> navController.navigate(RouteAddPayment(id)) { launchSingleTop = true } },
                                onOpenStatement = { id -> navController.navigate(RouteCustomerStatements(id)) },
                                onOpenSms = { id -> navController.navigate(RouteSmsMessaging(id)) },
                                onOpenTransferMatching = { trId -> navController.navigate(RouteTransferMatching(trId)) }
                            )
                        }

                        // 4. Add Customer
                        composable<RouteAddCustomer> {
                            AddCustomerScreen(
                                viewModel = viewModel,
                                onBack = { popBackSafely() },
                                onSaved = { newId ->
                                    popBackSafely()
                                    navController.navigate(RouteCustomerDetails(newId))
                                }
                            )
                        }

                        // 5. Edit Customer
                        composable<RouteEditCustomer> { entry ->
                            val route = entry.toRoute<RouteEditCustomer>()
                            EditCustomerScreen(
                                customerId = route.customerId,
                                viewModel = viewModel,
                                onBack = { popBackSafely() }
                            )
                        }

                        // 6. Add Debt
                        composable<RouteAddDebt> { entry ->
                            val route = entry.toRoute<RouteAddDebt>()
                            AddDebtScreen(
                                preselectedCustomerId = route.customerId,
                                viewModel = viewModel,
                                onBack = { popBackSafely() }
                            )
                        }

                        // 7. Add Payment
                        composable<RouteAddPayment> { entry ->
                            val route = entry.toRoute<RouteAddPayment>()
                            AddPaymentScreen(
                                preselectedCustomerId = route.customerId,
                                viewModel = viewModel,
                                onBack = { navController.popBackStack() }
                            )
                        }

                        // 8. Financial Transactions
                        composable<RouteFinancialTransactions> {
                            FinancialTransactionsScreen(
                                viewModel = viewModel,
                                onBack = { navController.popBackStack() },
                                onOpenCustomer = { cid -> navController.navigate(RouteCustomerDetails(cid)) }
                            )
                        }

                        // 9. Incoming Transfers
                        composable<RouteIncomingTransfers> {
                            IncomingTransfersScreen(
                                viewModel = viewModel,
                                onOpenTransferMatching = { trId -> navController.navigate(RouteTransferMatching(trId)) },
                                onOpenYemenFinance = { navController.navigate(RouteYemenFinance) { launchSingleTop = true } }
                            )
                        }

                        // 10. Transfer Matching
                        composable<RouteTransferMatching> { entry ->
                            val route = entry.toRoute<RouteTransferMatching>()
                            TransferMatchingScreen(
                                transferId = route.transferId,
                                viewModel = viewModel,
                                onBack = { navController.popBackStack() },
                                onOpenCustomer = { cid -> navController.navigate(RouteCustomerDetails(cid)) }
                            )
                        }

                        // 11. SMS Messaging
                        composable<RouteSmsMessaging> { entry ->
                            val route = entry.toRoute<RouteSmsMessaging>()
                            SmsMessagingScreen(
                                preselectedCustomerId = route.preselectedCustomerId,
                                viewModel = viewModel,
                                onBack = { navController.popBackStack() },
                                onOpenTemplates = { navController.navigate(RouteSmsTemplates) },
                                onOpenHistory = { navController.navigate(RouteSmsHistory) }
                            )
                        }

                        // 12. SMS Templates
                        composable<RouteSmsTemplates> {
                            SmsTemplatesScreen(
                                viewModel = viewModel,
                                onBack = { navController.popBackStack() }
                            )
                        }

                        // 13. SMS History
                        composable<RouteSmsHistory> {
                            SmsHistoryScreen(
                                viewModel = viewModel,
                                onBack = { navController.popBackStack() }
                            )
                        }

                        // 14. Reminders
                        composable<RouteReminders> {
                            RemindersScreen(
                                viewModel = viewModel,
                                onBack = { navController.popBackStack() }
                            )
                        }

                        // 15. Financial Reports
                        composable<RouteFinancialReports> {
                            FinancialReportsScreen(
                                viewModel = viewModel,
                                onOpenCustomerDetails = { id -> navController.navigate(RouteCustomerDetails(id)) },
                                onOpenCustomerStatements = { id -> navController.navigate(RouteCustomerStatements(id)) }
                            )
                        }

                        // 16. Customer Statements
                        composable<RouteCustomerStatements> { entry ->
                            val route = entry.toRoute<RouteCustomerStatements>()
                            CustomerStatementsScreen(
                                preselectedCustomerId = route.customerId,
                                viewModel = viewModel,
                                onBack = { navController.popBackStack() }
                            )
                        }

                        // 17. Import Database
                        composable<RouteImportDatabase> {
                            ImportDatabaseScreen(
                                viewModel = viewModel,
                                onBack = { navController.popBackStack() }
                            )
                        }

                        // 18. Backup and Restore
                        composable<RouteBackupAndRestore> {
                            BackupAndRestoreScreen(
                                viewModel = viewModel,
                                onBack = { navController.popBackStack() }
                            )
                        }

                        // 19. AI Assistant
                        composable<RouteAiAssistant> {
                            AiAssistantScreen(
                                viewModel = viewModel,
                                onBack = { navController.popBackStack() },
                                onOpenSettings = { navController.navigate(RouteApplicationSettings) },
                                onOpenYemenFinance = { navController.navigate(RouteYemenFinance) { launchSingleTop = true } },
                                onOpenReminders = { navController.navigate(RouteReminders) { launchSingleTop = true } }
                            )
                        }

                        // 20. AI Developer
                        composable<RouteAiDeveloper> {
                            AiDeveloperScreen(
                                viewModel = viewModel,
                                onBack = { navController.popBackStack() }
                            )
                        }

                        // 21. Appearance Settings
                        composable<RouteAppearanceSettings> {
                            AppearanceSettingsScreen(
                                viewModel = viewModel,
                                onBack = { navController.popBackStack() },
                                onOpenIconChanger = { navController.navigate(RouteIconChanger) { launchSingleTop = true } }
                            )
                        }

                        // 22. Application Settings
                        composable<RouteApplicationSettings> {
                            ApplicationSettingsScreen(
                                viewModel = viewModel,
                                onBack = { navController.popBackStack() },
                                onOpenIconChanger = { navController.navigate(RouteIconChanger) { launchSingleTop = true } },
                                onOpenYemenFinance = { navController.navigate(RouteYemenFinance) { launchSingleTop = true } },
                                onOpenReminders = { navController.navigate(RouteReminders) { launchSingleTop = true } },
                                onOpenPermissions = { navController.navigate(RouteAppPermissions) { launchSingleTop = true } }
                            )
                        }

                        // 23. About Application
                        composable<RouteAboutApplication> {
                            AboutApplicationScreen(
                                onBack = { navController.popBackStack() }
                            )
                        }

                        // 24. Google Drive Linking & Daily Sync
                        composable<RouteCloudSync> {
                            CloudSyncScreen(
                                cloudSyncViewModel = cloudSyncViewModel,
                                onBack = { popBackSafely() }
                            )
                        }

                        // 25. Multi-Feature Icon Changer & Modern Style Studio
                        composable<RouteIconChanger> {
                            IconChangerScreen(
                                viewModel = viewModel,
                                onBack = { popBackSafely() },
                                onOpenAppearanceSettings = { navController.navigate(RouteAppearanceSettings) { launchSingleTop = true } }
                            )
                        }

                        // 26. Yemen Banks, Exchangers & Wallets Directory
                        composable<RouteYemenFinance> {
                            YemenFinanceScreen(
                                viewModel = viewModel,
                                onBack = { popBackSafely() },
                                onOpenTransferMatching = { trId -> navController.navigate(RouteTransferMatching(trId)) },
                                onOpenTransfersHub = { navigateTopLevel(RouteIncomingTransfers) }
                            )
                        }

                        // 27. App Permissions & Privacy
                        composable<RouteAppPermissions> {
                            AppPermissionsScreen(
                                onBack = { popBackSafely() }
                            )
                        }

                        // More Hub
                        composable<RouteMoreHub> {
                            MoreHubScreen(
                                onOpenTransactions = { navController.navigate(RouteFinancialTransactions) },
                                onOpenStatements = { navController.navigate(RouteCustomerStatements()) },
                                onOpenSmsMessaging = { navController.navigate(RouteSmsMessaging()) },
                                onOpenSmsTemplates = { navController.navigate(RouteSmsTemplates) },
                                onOpenSmsHistory = { navController.navigate(RouteSmsHistory) },
                                onOpenReminders = { navController.navigate(RouteReminders) },
                                onOpenImport = { navController.navigate(RouteImportDatabase) },
                                onOpenBackup = { navController.navigate(RouteBackupAndRestore) },
                                onOpenAiAssistant = { navController.navigate(RouteAiAssistant) },
                                onOpenAiDeveloper = { navController.navigate(RouteAiDeveloper) },
                                onOpenAppearance = { navController.navigate(RouteAppearanceSettings) },
                                onOpenAppSettings = { navController.navigate(RouteApplicationSettings) },
                                onOpenAbout = { navController.navigate(RouteAboutApplication) },
                                onOpenCloudSync = { navController.navigate(RouteCloudSync) },
                                onOpenYemenFinance = { navController.navigate(RouteYemenFinance) },
                                onOpenIconChanger = { navController.navigate(RouteIconChanger) },
                                onOpenAppPermissions = { navController.navigate(RouteAppPermissions) }
                            )
                        }
                    }
                }
            }
        }
    }
}
