package com.example.ui.navigation

import kotlinx.serialization.Serializable

@Serializable data object RouteDashboard
@Serializable data object RouteCustomers
@Serializable data class RouteCustomerDetails(val customerId: Long)
@Serializable data object RouteAddCustomer
@Serializable data class RouteEditCustomer(val customerId: Long)
@Serializable data class RouteAddDebt(val customerId: Long = -1L)
@Serializable data class RouteAddPayment(val customerId: Long = -1L)
@Serializable data object RouteFinancialTransactions
@Serializable data object RouteIncomingTransfers
@Serializable data class RouteTransferMatching(val transferId: Long)
@Serializable data class RouteSmsMessaging(val preselectedCustomerId: Long = -1L)
@Serializable data object RouteSmsTemplates
@Serializable data object RouteSmsHistory
@Serializable data object RouteReminders
@Serializable data object RouteFinancialReports
@Serializable data class RouteCustomerStatements(val customerId: Long = -1L)
@Serializable data object RouteImportDatabase
@Serializable data object RouteBackupAndRestore
@Serializable data object RouteAiAssistant
@Serializable data object RouteAiDeveloper
@Serializable data object RouteAppearanceSettings
@Serializable data object RouteApplicationSettings
@Serializable data object RouteAboutApplication
@Serializable data object RouteCloudSync
@Serializable data object RouteIconChanger
@Serializable data object RouteYemenFinance
@Serializable data object RouteAppPermissions
@Serializable data object RouteMoreHub

object AppDestinations {
    const val ROUTE_DASHBOARD = "dashboard"
    const val ROUTE_ADD_DEBT = "add_debt"

    val ALL_REQUIRED_SCREEN_NAMES = listOf(
        "Dashboard",
        "Customers",
        "CustomerDetails",
        "AddCustomer",
        "EditCustomer",
        "AddDebt",
        "AddPayment",
        "FinancialTransactions",
        "IncomingTransfers",
        "TransferMatching",
        "SmsMessaging",
        "SmsTemplates",
        "SmsHistory",
        "Reminders",
        "FinancialReports",
        "CustomerStatements",
        "ImportDatabase",
        "BackupAndRestore",
        "AiAssistant",
        "AiDeveloper",
        "AppearanceSettings",
        "ApplicationSettings",
        "AboutApplication",
        "IconChanger",
        "YemenFinance",
        "AppPermissions"
    )
}
