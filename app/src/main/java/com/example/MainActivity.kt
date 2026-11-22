package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ai.configureAppCheck
import com.example.data.remote.GoogleDriveSyncManager
import com.example.di.AppContainer
import com.example.domain.AppAutoUpdateManager
import com.example.notifications.DebtDeadlineNotifier
import com.example.notifications.DebtDeadlineScheduler
import com.example.ui.navigation.AppNavigation
import com.example.ui.theme.SmartDebtTheme
import com.example.ui.viewmodel.CloudSyncViewModel
import com.example.ui.viewmodel.CloudSyncViewModelFactory
import com.example.ui.viewmodel.CustomerViewModel
import com.example.ui.viewmodel.CustomerViewModelFactory
import com.example.ui.viewmodel.DebtViewModel
import com.example.ui.viewmodel.DebtViewModelFactory
import com.example.ui.viewmodel.MainViewModel
import com.example.ui.viewmodel.MainViewModelFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure Firebase App Check with launch intent before any UI or ViewModels
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        DebtDeadlineNotifier.ensureChannel(applicationContext)
        DebtDeadlineScheduler.syncScheduleWithPrefs(applicationContext)
        GoogleDriveSyncManager.syncScheduleIfLinked(applicationContext)
        AppAutoUpdateManager.refreshStateFromPrefs(applicationContext)
        AppAutoUpdateManager.scheduleAutomaticUpdates(applicationContext)
        val appContainer = AppContainer(applicationContext)
        CoroutineScope(Dispatchers.IO).launch {
            if (AppAutoUpdateManager.isAutoUpdateEnabled(applicationContext)) {
                AppAutoUpdateManager.runAutomaticUpdateCycle(
                    context = applicationContext,
                    db = appContainer.database,
                    reason = "STARTUP"
                )
            }
        }

        setContent {
            val viewModel: MainViewModel = viewModel(
                factory = MainViewModelFactory(appContainer)
            )
            val debtViewModel: DebtViewModel = viewModel(
                factory = DebtViewModelFactory(
                    debtDao = appContainer.debtDao,
                    paymentDao = appContainer.paymentDao
                )
            )
            val customerViewModel: CustomerViewModel = viewModel(
                factory = CustomerViewModelFactory(
                    repository = appContainer.repository,
                    customerRecordDao = appContainer.customerRecordDao
                )
            )
            val cloudSyncViewModel: CloudSyncViewModel = viewModel(
                factory = CloudSyncViewModelFactory(appContainer.cloudSyncRepository)
            )
            val settings by viewModel.settings.collectAsStateWithLifecycle()

            SmartDebtTheme(
                themeMode = settings.themeMode,
                colorSchemePreset = settings.colorSchemePreset,
                customPrimaryColorHex = settings.customPrimaryColorHex,
                iconTintPreset = settings.iconTintPreset,
                cardCornerStyle = settings.cardCornerStyle,
                compactDensity = settings.compactDensity,
                fontFamilyPreset = settings.fontFamilyPreset,
                fontScaleMultiplier = settings.fontScaleMultiplier
            ) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    AppNavigation(
                        viewModel = viewModel,
                        debtViewModel = debtViewModel,
                        customerViewModel = customerViewModel,
                        cloudSyncViewModel = cloudSyncViewModel
                    )
                }
            }
        }
    }
}
