package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CurrencyExchange
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.Formatters
import com.example.domain.YemenFinanceDirectory
import com.example.domain.YemenFinancialProvider
import com.example.domain.YemenProviderCategory
import com.example.ui.components.AppTopBar
import com.example.ui.components.EmptyStateView
import com.example.ui.components.SectionCard
import com.example.ui.components.WarningBanner
import com.example.ui.theme.LocalAppIconTintPalette
import com.example.ui.theme.OfficialBlue
import com.example.ui.theme.PaidGreen
import com.example.ui.viewmodel.MainViewModel
import com.example.ui.viewmodel.YemenSmsAiState

@Composable
fun YemenFinanceScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit,
    onOpenTransferMatching: (Long) -> Unit,
    onOpenTransfersHub: () -> Unit
) {
    val companies by viewModel.companies.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val smsAiState by viewModel.yemenSmsAiState.collectAsStateWithLifecycle()
    val iconPalette = LocalAppIconTintPalette.current

    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf<YemenProviderCategory?>(null) }

    // AI SMS Remittance Parser state
    var rawRemittanceSms by remember { mutableStateOf("") }
    var smsActionFeedback by remember { mutableStateOf<String?>(null) }

    // Multi-currency calculator state
    var calcAmountText by remember { mutableStateOf("1000") }
    var calcFromCurrency by remember { mutableStateOf("ر.س") }
    var calcToCurrency by remember { mutableStateOf("ر.ي") }
    var sarRateText by remember(settings.preferredYemenCurrencyRateSar) {
        mutableStateOf(Formatters.formatPlainNumber(settings.preferredYemenCurrencyRateSar))
    }
    var usdRateText by remember(settings.preferredYemenCurrencyRateUsd) {
        mutableStateOf(Formatters.formatPlainNumber(settings.preferredYemenCurrencyRateUsd))
    }

    // Quick record transfer dialog state
    var quickTransferProvider by remember { mutableStateOf<YemenFinancialProvider?>(null) }

    val companiesByKey = remember(companies) { companies.associateBy { it.normalizedKey } }
    val filteredProviders = remember(searchQuery, selectedCategory) {
        YemenFinanceDirectory.allProviders.filter { provider ->
            val matchesCat = selectedCategory == null || provider.category == selectedCategory
            val q = Formatters.normalizeName(searchQuery)
            val matchesQ = q.isBlank() ||
                Formatters.normalizeName(provider.arabicName).contains(q) ||
                provider.englishName.contains(searchQuery, ignoreCase = true) ||
                Formatters.normalizeName(provider.regionsCoverage).contains(q) ||
                provider.keywords.any { kw -> Formatters.normalizeName(kw).contains(q) }
            matchesCat && matchesQ
        }
    }

    val activeYemenCount = remember(companiesByKey) {
        YemenFinanceDirectory.allProviders.count { companiesByKey[it.normalizedKey]?.isActive == true }
    }

    val sarRate = (Formatters.parseSafeAmount(sarRateText) ?: settings.preferredYemenCurrencyRateSar).coerceAtLeast(1.0)
    val usdRate = (Formatters.parseSafeAmount(usdRateText) ?: settings.preferredYemenCurrencyRateUsd).coerceAtLeast(1.0)
    val calcInput = Formatters.parseSafeAmount(calcAmountText) ?: 0.0
    val calcOutput = remember(calcInput, calcFromCurrency, calcToCurrency, sarRate, usdRate) {
        YemenFinanceDirectory.convertYemenAmount(calcInput, calcFromCurrency, calcToCurrency, sarRate, usdRate)
    }

    Scaffold(
        topBar = {
            AppTopBar(
                title = "بنوك وشركات صرافة اليمن",
                subtitle = "$activeYemenCount من ${YemenFinanceDirectory.allProviders.size} مزوداً مفعلاً في التحويلات",
                onBack = onBack,
                actions = {
                    TextButton(onClick = onOpenTransfersHub) {
                        Text("الحوالات")
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .testTag("yemen_finance_list"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Top Banner & 1-Tap Activation for All Yemeni Providers
            item(key = "yemen_header_banner") {
                SectionCard(
                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                    modifier = Modifier.testTag("yemen_finance_summary_card")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "الدليل المالي الشامل لليمن",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "يشمل كافة البنوك التجارية والإسلامية، بنوك التمويل الأصغر، شركات الصرافة، والمحافظ الإلكترونية.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = iconPalette.primaryTint.copy(alpha = 0.14f)
                        ) {
                            Icon(
                                imageVector = Icons.Default.AccountBalance,
                                contentDescription = "المصارف اليمنية",
                                tint = iconPalette.primaryTint,
                                modifier = Modifier
                                    .padding(12.dp)
                                    .size(28.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Button(
                        onClick = { viewModel.importAllYemenProviders(selectedCategory) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("yemen_import_all_btn")
                    ) {
                        Icon(Icons.Default.DownloadDone, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            if (selectedCategory == null) {
                                "تفعيل واستيراد جميع بنوك وصرافي اليمن في القائمة"
                            } else {
                                "تفعيل جميع ${selectedCategory!!.labelAr}"
                            }
                        )
                    }
                }
            }

            // AI Yemen Remittance SMS Parser Card
            item(key = "yemen_ai_sms_parser") {
                SectionCard(modifier = Modifier.testTag("yemen_ai_sms_parser_card")) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = iconPalette.secondaryTint)
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(
                                text = "محلل رسائل الحوالات اليمنية بالذكاء الاصطناعي",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "الصق رسالة SMS أو واتساب من الكريمي أو النجم أو جوالي أو الامتياز لاستخراج المرجع والمبلغ تلقائياً",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = rawRemittanceSms,
                        onValueChange = { rawRemittanceSms = it },
                        label = { Text("نص رسالة الإشعار البنكي / الحوالة") },
                        placeholder = { Text("مثال: تم إرسال حوالة عبر النجم برقم ت/8004512 بمبلغ 50000 ر.ي من محمد علي 771234567") },
                        minLines = 2,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("yemen_sms_input")
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Button(
                        onClick = {
                            smsActionFeedback = null
                            viewModel.parseYemenRemittanceSms(rawRemittanceSms)
                        },
                        enabled = smsAiState !is YemenSmsAiState.Loading && rawRemittanceSms.isNotBlank(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("yemen_parse_sms_btn")
                    ) {
                        if (smsAiState is YemenSmsAiState.Loading) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = Color.White)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("جاري التحليل الذكي...")
                        } else {
                            Icon(Icons.Default.AutoAwesome, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("استخراج بيانات الحوالة تلقائياً")
                        }
                    }

                    when (val state = smsAiState) {
                        is YemenSmsAiState.Error -> {
                            Spacer(modifier = Modifier.height(8.dp))
                            WarningBanner(text = state.message, isError = true)
                        }
                        is YemenSmsAiState.Success -> {
                            val parsed = state.parsed
                            Spacer(modifier = Modifier.height(10.dp))
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = PaidGreen.copy(alpha = 0.1f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("yemen_parsed_preview")
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        text = if (state.isCloud) "نتيجة التحليل الذكي (Gemini):" else "نتيجة التحليل المحلي الفوري:",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = PaidGreen
                                    )
                                    Text("المزود: ${parsed.providerName}")
                                    Text("رقم المرجع: ${parsed.referenceNumber.ifBlank { "غير متوفر" }}")
                                    Text("المبلغ: ${Formatters.formatAmount(parsed.amount, parsed.currency)} (رسوم: ${Formatters.formatPlainNumber(parsed.fees)})")
                                    if (parsed.senderName.isNotBlank() || parsed.senderPhone.isNotBlank()) {
                                        Text("المرسل: ${parsed.senderName} ${parsed.senderPhone}".trim())
                                    }
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Button(
                                        onClick = {
                                            val matchedProvider = YemenFinanceDirectory.findBestProviderByText(parsed.providerName)
                                            val companyName = matchedProvider?.let { "${it.arabicName} (${it.englishName})" }
                                                ?: parsed.providerName.ifBlank { "شركة صرافة يمنية" }
                                            val ref = parsed.referenceNumber.ifBlank { "YMN-${System.currentTimeMillis().toString().takeLast(6)}" }
                                            val amt = parsed.amount.coerceAtLeast(1.0)
                                            viewModel.createIncomingTransfer(
                                                companyId = matchedProvider?.let { companiesByKey[it.normalizedKey]?.id },
                                                companyName = companyName,
                                                referenceNumber = ref,
                                                senderName = parsed.senderName,
                                                senderPhone = parsed.senderPhone,
                                                receiverName = parsed.receiverName,
                                                receiverPhone = "",
                                                originalAmount = amt,
                                                transferFees = parsed.fees,
                                                transferDate = System.currentTimeMillis(),
                                                receiptNumber = ref,
                                                notes = "${parsed.notes} (${parsed.currency})".trim(),
                                                onSuccess = { trId ->
                                                    viewModel.resetYemenSmsAiState()
                                                    rawRemittanceSms = ""
                                                    onOpenTransferMatching(trId)
                                                },
                                                onError = { err -> smsActionFeedback = err }
                                            )
                                        },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .minimumInteractiveComponentSize()
                                            .testTag("yemen_save_parsed_transfer_btn")
                                    ) {
                                        Text("تسجيل الحوالة والانتقال للمطابقة")
                                    }
                                }
                            }
                        }
                        else -> Unit
                    }

                    smsActionFeedback?.let { msg ->
                        Spacer(modifier = Modifier.height(6.dp))
                        WarningBanner(text = msg, isError = true)
                    }
                }
            }

            // Yemeni Multi-Currency Converter
            item(key = "yemen_currency_converter") {
                SectionCard(modifier = Modifier.testTag("yemen_currency_converter_card")) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.SwapHoriz, contentDescription = null, tint = iconPalette.primaryTint)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("محول العملات وأسعار الصرف المرجعية", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = calcAmountText,
                            onValueChange = { calcAmountText = it },
                            label = { Text("المبلغ") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("yemen_calc_amount_input")
                        )
                        OutlinedTextField(
                            value = sarRateText,
                            onValueChange = {
                                sarRateText = it
                                Formatters.parseSafeAmount(it)?.takeIf { r -> r >= 1.0 }?.let { r ->
                                    viewModel.updateSettings { s -> s.copy(preferredYemenCurrencyRateSar = r) }
                                }
                            },
                            label = { Text("1 ر.س = ر.ي") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = usdRateText,
                            onValueChange = {
                                usdRateText = it
                                Formatters.parseSafeAmount(it)?.takeIf { r -> r >= 1.0 }?.let { r ->
                                    viewModel.updateSettings { s -> s.copy(preferredYemenCurrencyRateUsd = r) }
                                }
                            },
                            label = { Text("1 $ = ر.ي") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("ر.ي", "ر.س", "$").forEach { cur ->
                                FilterChip(
                                    selected = calcFromCurrency == cur,
                                    onClick = { calcFromCurrency = cur },
                                    label = { Text("من $cur") }
                                )
                            }
                        }
                        Icon(Icons.Default.SwapHoriz, contentDescription = "إلى")
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("ر.ي", "ر.س", "$").forEach { cur ->
                                FilterChip(
                                    selected = calcToCurrency == cur,
                                    onClick = { calcToCurrency = cur },
                                    label = { Text(cur) }
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "المعادل التقديري: ${Formatters.formatAmount(calcOutput, calcToCurrency)}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = OfficialBlue,
                        modifier = Modifier.testTag("yemen_calc_result_text")
                    )
                }
            }

            // Directory Search & Filters
            item(key = "yemen_directory_filters") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        label = { Text("بحث في المصارف وشركات الصرافة والمحافظ (${filteredProviders.size})") },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("yemen_finance_search")
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = selectedCategory == null,
                            onClick = { selectedCategory = null },
                            label = { Text("الكل (${YemenFinanceDirectory.allProviders.size})") },
                            modifier = Modifier.testTag("yemen_cat_all")
                        )
                        YemenProviderCategory.entries.forEach { cat ->
                            val cnt = YemenFinanceDirectory.allProviders.count { it.category == cat }
                            FilterChip(
                                selected = selectedCategory == cat,
                                onClick = { selectedCategory = cat },
                                label = { Text("${cat.labelAr} ($cnt)") },
                                modifier = Modifier.testTag("yemen_cat_${cat.name}")
                            )
                        }
                    }
                }
            }

            if (filteredProviders.isEmpty()) {
                item(key = "yemen_empty") {
                    EmptyStateView(
                        icon = Icons.Default.AccountBalance,
                        title = "لا توجد نتائج مطابقة",
                        description = "جرّب البحث باسم آخر مثل الكريمي أو النجم أو كاك أو جوالي."
                    )
                }
            } else {
                items(filteredProviders, key = { it.id }) { provider ->
                    val linkedCompany = companiesByKey[provider.normalizedKey]
                    val isEnabled = linkedCompany?.isActive == true
                    val brandColor = Color(provider.accentColorHex)

                    SectionCard(
                        borderColor = if (isEnabled) PaidGreen.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                        modifier = Modifier.testTag("yemen_provider_card_${provider.id}")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(46.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(brandColor.copy(alpha = 0.14f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = categoryIcon(provider.category),
                                        contentDescription = provider.arabicName,
                                        tint = brandColor,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text(
                                        text = provider.arabicName,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "${provider.englishName} • ${provider.category.labelAr}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = brandColor,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (isEnabled) PaidGreen.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant
                            ) {
                                Text(
                                    text = if (isEnabled) "مفعّل" else "غير مفعل",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isEnabled) PaidGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "الخدمة: ${provider.serviceCode} | العملات: ${provider.supportedCurrencies.joinToString("، ")}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "التغطية: ${provider.regionsCoverage}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = provider.transferNotes,
                            style = MaterialTheme.typography.bodySmall
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { viewModel.toggleOrEnableYemenProvider(provider, linkedCompany) },
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .testTag("yemen_toggle_${provider.id}")
                            ) {
                                Icon(
                                    imageVector = if (isEnabled) Icons.Default.CheckCircle else Icons.Default.Add,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(if (isEnabled) "تعطيل" else "تفعيل بالتحويلات")
                            }
                            Button(
                                onClick = { quickTransferProvider = provider },
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .testTag("yemen_quick_transfer_${provider.id}")
                            ) {
                                Icon(Icons.Default.CurrencyExchange, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("تسجيل حوالة")
                            }
                        }
                    }
                }
            }
        }
    }

    quickTransferProvider?.let { provider ->
        QuickYemenProviderTransferDialog(
            provider = provider,
            defaultCurrency = settings.defaultCurrency,
            onDismiss = { quickTransferProvider = null },
            onSave = { ref, amount, fees, senderName, senderPhone, notes, onError ->
                viewModel.createIncomingTransfer(
                    companyId = companiesByKey[provider.normalizedKey]?.id,
                    companyName = "${provider.arabicName} (${provider.englishName})",
                    referenceNumber = ref,
                    senderName = senderName,
                    senderPhone = senderPhone,
                    receiverName = "",
                    receiverPhone = "",
                    originalAmount = amount,
                    transferFees = fees,
                    transferDate = System.currentTimeMillis(),
                    receiptNumber = ref,
                    notes = notes,
                    onSuccess = { trId ->
                        quickTransferProvider = null
                        onOpenTransferMatching(trId)
                    },
                    onError = onError
                )
            }
        )
    }
}

@Composable
private fun QuickYemenProviderTransferDialog(
    provider: YemenFinancialProvider,
    defaultCurrency: String,
    onDismiss: () -> Unit,
    onSave: (
        ref: String,
        amount: Double,
        fees: Double,
        senderName: String,
        senderPhone: String,
        notes: String,
        onError: (String) -> Unit
    ) -> Unit
) {
    var reference by remember { mutableStateOf("") }
    var amountText by remember { mutableStateOf("") }
    var feesText by remember { mutableStateOf("0") }
    var senderName by remember { mutableStateOf("") }
    var senderPhone by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var selectedCur by remember { mutableStateOf(provider.supportedCurrencies.firstOrNull() ?: defaultCurrency) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("حوالة جديدة عبر ${provider.arabicName}") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (!errorMsg.isNullOrBlank()) WarningBanner(text = errorMsg!!, isError = true)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    provider.supportedCurrencies.forEach { cur ->
                        FilterChip(
                            selected = selectedCur == cur,
                            onClick = { selectedCur = cur },
                            label = { Text(cur) }
                        )
                    }
                }
                OutlinedTextField(
                    value = reference,
                    onValueChange = { reference = it },
                    label = { Text("رقم المرجع / الحوالة *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = { Text("المبلغ ($selectedCur) *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = feesText,
                    onValueChange = { feesText = it },
                    label = { Text("الرسوم / العمولة") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = senderName,
                    onValueChange = { senderName = it },
                    label = { Text("اسم المرسل / العميل") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = senderPhone,
                    onValueChange = { senderPhone = it },
                    label = { Text("هاتف المرسل") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("ملاحظات") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(onClick = {
                val amt = Formatters.parseSafeAmount(amountText) ?: 0.0
                val fees = Formatters.parseSafeAmount(feesText) ?: 0.0
                if (amt <= 0.0) {
                    errorMsg = "يرجى إدخال مبلغ صحيح"
                    return@Button
                }
                val combinedNotes = listOfNotNull(
                    notes.trim().takeIf { it.isNotBlank() },
                    "العملة: $selectedCur"
                ).joinToString(" | ")
                onSave(reference, amt, fees, senderName, senderPhone, combinedNotes) { msg -> errorMsg = msg }
            }) { Text("حفظ ومطابقة") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("إلغاء") }
        }
    )
}

private fun categoryIcon(category: YemenProviderCategory): ImageVector = when (category) {
    YemenProviderCategory.BANK -> Icons.Default.AccountBalance
    YemenProviderCategory.MICROFINANCE -> Icons.Default.AccountBalance
    YemenProviderCategory.EXCHANGER -> Icons.Default.CurrencyExchange
    YemenProviderCategory.E_WALLET -> Icons.Default.AccountBalanceWallet
}
