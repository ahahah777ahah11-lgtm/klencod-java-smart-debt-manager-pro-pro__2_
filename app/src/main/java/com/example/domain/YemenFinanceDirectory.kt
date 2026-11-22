package com.example.domain

import com.example.data.local.entity.TransferCompanyEntity

enum class YemenProviderCategory(val labelAr: String) {
    BANK("المصارف والبنوك"),
    MICROFINANCE("بنوك التمويل الأصغر"),
    EXCHANGER("شبكات وشركات الصرافة"),
    E_WALLET("المحافظ الإلكترونية")
}

data class YemenFinancialProvider(
    val id: String,
    val arabicName: String,
    val englishName: String,
    val normalizedKey: String,
    val category: YemenProviderCategory,
    val serviceCode: String,
    val supportedCurrencies: List<String>,
    val regionsCoverage: String,
    val transferNotes: String,
    val keywords: List<String>,
    val accentColorHex: Long
) {
    fun toTransferCompanyEntity(isActive: Boolean = true): TransferCompanyEntity =
        TransferCompanyEntity(
            name = "$arabicName ($englishName)",
            normalizedKey = normalizedKey,
            isDefault = id in setOf("al_najm", "al_imtiyaz_express", "dadiah", "al_akoua_money", "hp", "kuraimi"),
            isActive = isActive,
            notes = "${category.labelAr} • $serviceCode"
        )
}

data class LocalRemittanceParseHint(
    val providerName: String,
    val normalizedKey: String,
    val referenceNumber: String,
    val senderName: String,
    val senderPhone: String,
    val amount: Double,
    val currency: String,
    val fees: Double
)

object YemenFinanceDirectory {

    val allProviders: List<YemenFinancialProvider> = listOf(
        // Commercial & Islamic Banks
        YemenFinancialProvider(
            id = "cac_bank",
            arabicName = "كاك بنك (التسليف التعاوني والزراعي)",
            englishName = "CAC Bank",
            normalizedKey = "cac_bank",
            category = YemenProviderCategory.BANK,
            serviceCode = "كاك موبايلي / حوالات بنكية",
            supportedCurrencies = listOf("ر.ي", "ر.س", "$"),
            regionsCoverage = "جميع محافظات الجمهورية",
            transferNotes = "حسابات جارية وتوفير، حوالات داخلية عبر الفروع وتطبيق كاك موبايلي.",
            keywords = listOf("كاك", "cac", "التسليف", "كاك بنك"),
            accentColorHex = 0xFF005A8D
        ),
        YemenFinancialProvider(
            id = "tadhamon_bank",
            arabicName = "بنك التضامن الإسلامي الدولي",
            englishName = "Tadhamon Bank",
            normalizedKey = "tadhamon_bank",
            category = YemenProviderCategory.BANK,
            serviceCode = "تضامن باي / حسابي",
            supportedCurrencies = listOf("ر.ي", "ر.س", "$"),
            regionsCoverage = "صنعاء، عدن، تعز، حضرموت، الحديدة، مأرب",
            transferNotes = "يدعم السداد والتوريد البنكي ومحفظة حسابي وحوالات الشركات.",
            keywords = listOf("التضامن", "tadhamon", "تضامن"),
            accentColorHex = 0xFF103B59
        ),
        YemenFinancialProvider(
            id = "ykb_bank",
            arabicName = "بنك اليمن والكويت",
            englishName = "Yemen Kuwait Bank",
            normalizedKey = "ykb_bank",
            category = YemenProviderCategory.BANK,
            serviceCode = "خدمة YKB Mobile",
            supportedCurrencies = listOf("ر.ي", "ر.س", "$"),
            regionsCoverage = "المحافظات الرئيسية ومراكز التجارة",
            transferNotes = "تحويلات تجارية، اعتمادات، وحوالات فورية بين الحسابات البنكية.",
            keywords = listOf("اليمن والكويت", "ykb", "kuwait"),
            accentColorHex = 0xFF0B6E4F
        ),
        YemenFinancialProvider(
            id = "saba_islamic_bank",
            arabicName = "بنك سبأ الإسلامي",
            englishName = "Saba Islamic Bank",
            normalizedKey = "saba_islamic_bank",
            category = YemenProviderCategory.BANK,
            serviceCode = "سبأ أونلاين / كاش",
            supportedCurrencies = listOf("ر.ي", "ر.س", "$"),
            regionsCoverage = "صنعاء، عدن، تعز، حضرموت، إب، ذمار",
            transferNotes = "تحويلات إسلامية، تمويل تجاري، وسداد الفواتير عبر الفروع.",
            keywords = listOf("سبأ", "saba", "سبا"),
            accentColorHex = 0xFF0D5C63
        ),
        YemenFinancialProvider(
            id = "shamil_bank",
            arabicName = "مصرف اليمن والبحرين الشامل",
            englishName = "Shamil Bank",
            normalizedKey = "shamil_bank",
            category = YemenProviderCategory.BANK,
            serviceCode = "شامل موني / تحويل بنكي",
            supportedCurrencies = listOf("ر.ي", "ر.س", "$"),
            regionsCoverage = "صنعاء، عدن، المكلا، تعز",
            transferNotes = "خدمات تجارية وحوالات إقليمية وشبكة صرف متعددة العملات.",
            keywords = listOf("الشامل", "shamil", "البحرين"),
            accentColorHex = 0xFF8B1E3F
        ),
        YemenFinancialProvider(
            id = "iby_bank",
            arabicName = "بنك اليمن الدولي",
            englishName = "International Bank of Yemen",
            normalizedKey = "iby_bank",
            category = YemenProviderCategory.BANK,
            serviceCode = "IBY Online",
            supportedCurrencies = listOf("ر.ي", "ر.س", "$"),
            regionsCoverage = "جميع المراكز التجارية الرئيسية",
            transferNotes = "التحويلات التجارية وسداد الموردين والحسابات البنكية.",
            keywords = listOf("اليمن الدولي", "iby", "international bank"),
            accentColorHex = 0xFF1D4ED8
        ),
        YemenFinancialProvider(
            id = "commercial_bank_yemen",
            arabicName = "البنك التجاري اليمني",
            englishName = "Commercial Bank of Yemen",
            normalizedKey = "commercial_bank_yemen",
            category = YemenProviderCategory.BANK,
            serviceCode = "CBY Mobile",
            supportedCurrencies = listOf("ر.ي", "ر.س", "$"),
            regionsCoverage = "صنعاء، عدن، تعز، الحديدة، حضرموت",
            transferNotes = "حسابات تجارية وتحويلات داخلية بين التجار.",
            keywords = listOf("التجاري اليمني", "commercial bank", "cby"),
            accentColorHex = 0xFF1E3A8A
        ),
        YemenFinancialProvider(
            id = "national_bank_yemen",
            arabicName = "البنك الأهلي اليمني",
            englishName = "National Bank of Yemen",
            normalizedKey = "national_bank_yemen",
            category = YemenProviderCategory.BANK,
            serviceCode = "NBY Pay",
            supportedCurrencies = listOf("ر.ي", "ر.س", "$"),
            regionsCoverage = "عدن، حضرموت، تعز، لحج، أبين، شبوة، مأرب",
            transferNotes = "انتشار واسع في المحافظات الجنوبية والشرقية مع خدمات حوالات سريعة.",
            keywords = listOf("الأهلي اليمني", "الاهلي اليمني", "nby", "national bank"),
            accentColorHex = 0xFF047857
        ),
        YemenFinancialProvider(
            id = "arab_bank_yemen",
            arabicName = "البنك العربي - اليمن",
            englishName = "Arab Bank Yemen",
            normalizedKey = "arab_bank_yemen",
            category = YemenProviderCategory.BANK,
            serviceCode = "عربي موبايل",
            supportedCurrencies = listOf("ر.ي", "ر.س", "$"),
            regionsCoverage = "صنعاء، عدن، الحديدة، تعز",
            transferNotes = "تحويلات إقليمية ودولية عبر سويفت والحسابات التجارية.",
            keywords = listOf("البنك العربي", "arab bank"),
            accentColorHex = 0xFF0284C7
        ),
        YemenFinancialProvider(
            id = "yemen_islamic_bank",
            arabicName = "البنك الإسلامي اليمني للتمويل والاستثمار",
            englishName = "Yemen Islamic Bank",
            normalizedKey = "yemen_islamic_bank",
            category = YemenProviderCategory.BANK,
            serviceCode = "الإسلامي أونلاين",
            supportedCurrencies = listOf("ر.ي", "ر.س", "$"),
            regionsCoverage = "صنعاء، عدن، إب، ذمار، تعز",
            transferNotes = "تحويلات مرابحة وتجارية وتحصيل أقساط.",
            keywords = listOf("الإسلامي اليمني", "الاسلامي اليمني", "yib"),
            accentColorHex = 0xFF166534
        ),

        // Microfinance Banks
        YemenFinancialProvider(
            id = "kuraimi",
            arabicName = "بنك الكريمي للتمويل الأصغر الإسلامي",
            englishName = "Al-Kuraimi Bank (Hasib)",
            normalizedKey = "kuraimi",
            category = YemenProviderCategory.MICROFINANCE,
            serviceCode = "كريمي جوال / حاسب / إكسبرس",
            supportedCurrencies = listOf("ر.ي", "ر.س", "$"),
            regionsCoverage = "أكثر من 120 فرع ومكتب في عموم اليمن",
            transferNotes = "رقم حاسب وتطبيق كريمي جوال (حوالات فورية بالكود والرقم المرجعي).",
            keywords = listOf("الكريمي", "كريمي", "حاسب", "kuraimi", "hasib"),
            accentColorHex = 0xFF5B21B6
        ),
        YemenFinancialProvider(
            id = "alamal_bank",
            arabicName = "بنك الأمل للتمويل الأصغر",
            englishName = "Al-Amal Microfinance Bank",
            normalizedKey = "alamal_bank",
            category = YemenProviderCategory.MICROFINANCE,
            serviceCode = "الأمل كاش / بيس",
            supportedCurrencies = listOf("ر.ي", "ر.س", "$"),
            regionsCoverage = "صنعاء، عدن، تعز، الحديدة، إب، ذمار، مأرب",
            transferNotes = "توريد الأقساط والديون التجارية وتطبيق بيس PYES.",
            keywords = listOf("الامل", "الأمل", "alamal", "pyes", "بيس"),
            accentColorHex = 0xFF0369A1
        ),
        YemenFinancialProvider(
            id = "qutaibi_bank",
            arabicName = "بنك القطيبي الإسلامي للتمويل الأصغر",
            englishName = "Al-Qutaibi Islamic Bank",
            normalizedKey = "qutaibi_bank",
            category = YemenProviderCategory.MICROFINANCE,
            serviceCode = "قطيبي إكسبرس / تطبيق القطيبي",
            supportedCurrencies = listOf("ر.ي", "ر.س", "$"),
            regionsCoverage = "عدن، حضرموت، تعز، مأرب، أبين، شبوة، لحج",
            transferNotes = "شبكة فروع واسعة في عدن والمحافظات الجنوبية وتحويلات لحظية.",
            keywords = listOf("القطيبي", "قطيبي", "qutaibi"),
            accentColorHex = 0xFF15803D
        ),
        YemenFinancialProvider(
            id = "aden_microfinance",
            arabicName = "بنك عدن للتمويل الأصغر",
            englishName = "Aden Microfinance Bank",
            normalizedKey = "aden_microfinance",
            category = YemenProviderCategory.MICROFINANCE,
            serviceCode = "حوالات عدن كاش",
            supportedCurrencies = listOf("ر.ي", "ر.س", "$"),
            regionsCoverage = "عدن والمحافظات المجاورة",
            transferNotes = "خدمات التمويل التجاري والتحصيل المحلي.",
            keywords = listOf("بنك عدن", "aden bank", "aden microfinance"),
            accentColorHex = 0xFF0F766E
        ),
        YemenFinancialProvider(
            id = "inmaa_bank",
            arabicName = "بنك الإنماء للتمويل الأصغر الإسلامي",
            englishName = "Al-Inmaa Bank",
            normalizedKey = "inmaa_bank",
            category = YemenProviderCategory.MICROFINANCE,
            serviceCode = "الإنماء باي",
            supportedCurrencies = listOf("ر.ي", "ر.س", "$"),
            regionsCoverage = "صنعاء، عدن، مأرب، حضرموت",
            transferNotes = "حوالات تجارية وإيداعات عبر الفروع والوكلاء.",
            keywords = listOf("الإنماء", "الانماء", "inmaa"),
            accentColorHex = 0xFF1D4ED8
        ),

        // Exchange & Remittance Networks
        YemenFinancialProvider(
            id = "al_najm",
            arabicName = "شبكة النجم للحوالات المالية",
            englishName = "Al Najm Network",
            normalizedKey = "al_najm",
            category = YemenProviderCategory.EXCHANGER,
            serviceCode = "أكثر من 3,500 نقطة خدمة",
            supportedCurrencies = listOf("ر.ي", "ر.س", "$"),
            regionsCoverage = "جميع مديريات ومحافظات اليمن",
            transferNotes = "مرجع الحوالة غالباً يبدأ بحرف أو رقم مكون من 7–11 خانة مع رسالة تأكيد فورية.",
            keywords = listOf("النجم", "najm", "al najm"),
            accentColorHex = 0xFFD97706
        ),
        YemenFinancialProvider(
            id = "al_imtiyaz_express",
            arabicName = "شركة الامتياز إكسبرس للصرافة",
            englishName = "Al Imtiyaz Express",
            normalizedKey = "al_imtiyaz_express",
            category = YemenProviderCategory.EXCHANGER,
            serviceCode = "شبكة الامتياز السريعة",
            supportedCurrencies = listOf("ر.ي", "ر.س", "$"),
            regionsCoverage = "انتشار شامل في المحافظات اليمنية",
            transferNotes = "سداد فوري واستلام نقدي أو إيداع لحساب العميل.",
            keywords = listOf("الامتياز", "imtiyaz"),
            accentColorHex = 0xFF087FA8
        ),
        YemenFinancialProvider(
            id = "suwaid_exchange",
            arabicName = "شبكة سويد للصرافة والتحويلات",
            englishName = "Suwaid Exchange",
            normalizedKey = "suwaid_exchange",
            category = YemenProviderCategory.EXCHANGER,
            serviceCode = "سويد موني / إكسبرس",
            supportedCurrencies = listOf("ر.ي", "ر.س", "$"),
            regionsCoverage = "صنعاء، تعز، إب، عدن، مأرب، ذمار",
            transferNotes = "من أكبر شبكات الحوالات التجارية بين الأسواق اليمنية.",
            keywords = listOf("سويد", "السويد", "suwaid"),
            accentColorHex = 0xFFB91C1C
        ),
        YemenFinancialProvider(
            id = "al_amqi_exchange",
            arabicName = "شركة العمقي وإخوانه للصرافة",
            englishName = "Al-Amqi Exchange",
            normalizedKey = "al_amqi_exchange",
            category = YemenProviderCategory.EXCHANGER,
            serviceCode = "حضرموت إكسبرس / العمقي",
            supportedCurrencies = listOf("ر.ي", "ر.س", "$"),
            regionsCoverage = "حضرموت، عدن، شبوة، المهرة، مأرب، صنعاء",
            transferNotes = "تغطية قوية في حضرموت وعدن والتحويلات السعودية واليمنية.",
            keywords = listOf("العمقي", "عمقي", "amqi"),
            accentColorHex = 0xFF0F7B53
        ),
        YemenFinancialProvider(
            id = "al_hawshabi",
            arabicName = "شركة الحوشبي للصرافة والتحويلات",
            englishName = "Al-Hawshabi Exchange",
            normalizedKey = "al_hawshabi",
            category = YemenProviderCategory.EXCHANGER,
            serviceCode = "شبكة الحوشبي",
            supportedCurrencies = listOf("ر.ي", "ر.س", "$"),
            regionsCoverage = "صنعاء، عدن، لحج، تعز، الحديدة",
            transferNotes = "صرف العملات والحوالات الداخلية والتجارية.",
            keywords = listOf("الحوشبي", "حوشبي", "hawshabi"),
            accentColorHex = 0xFF7C3AED
        ),
        YemenFinancialProvider(
            id = "dadiah",
            arabicName = "شركة دادية للصرافة",
            englishName = "Dadiah Exchange",
            normalizedKey = "dadiah",
            category = YemenProviderCategory.EXCHANGER,
            serviceCode = "دادية موني",
            supportedCurrencies = listOf("ر.ي", "ر.س", "$"),
            regionsCoverage = "صنعاء والأسواق التجارية بالمحافظات",
            transferNotes = "مدعومة افتراضياً في النظام للمطابقة التلقائية السريعة.",
            keywords = listOf("دادية", "داديه", "dadiah"),
            accentColorHex = 0xFF1D4ED8
        ),
        YemenFinancialProvider(
            id = "al_akoua_money",
            arabicName = "شركة الأقوى موني للصرافة",
            englishName = "Al Akoua Money",
            normalizedKey = "al_akoua_money",
            category = YemenProviderCategory.EXCHANGER,
            serviceCode = "الأقوى موني",
            supportedCurrencies = listOf("ر.ي", "ر.س", "$"),
            regionsCoverage = "عموم محافظات اليمن",
            transferNotes = "تحويلات سريعة وإشعارات SMS مرقمة.",
            keywords = listOf("الأقوى", "الاقوى", "akoua"),
            accentColorHex = 0xFFDC2626
        ),
        YemenFinancialProvider(
            id = "al_saifi",
            arabicName = "شركة الصيفي للصرافة والتحويلات",
            englishName = "Al-Saifi Exchange",
            normalizedKey = "al_saifi",
            category = YemenProviderCategory.EXCHANGER,
            serviceCode = "الصيفي السريع",
            supportedCurrencies = listOf("ر.ي", "ر.س", "$"),
            regionsCoverage = "عدن، تعز، مأرب، صنعاء، حضرموت",
            transferNotes = "تحويلات داخلية وتبديل عملات أجنبية للتجار.",
            keywords = listOf("الصيفي", "صيفي", "saifi"),
            accentColorHex = 0xFF0369A1
        ),
        YemenFinancialProvider(
            id = "bin_jabir",
            arabicName = "شركة بن جابر للصرافة والتحويلات",
            englishName = "Bin Jabir Exchange",
            normalizedKey = "bin_jabir",
            category = YemenProviderCategory.EXCHANGER,
            serviceCode = "بن جابر إكسبرس",
            supportedCurrencies = listOf("ر.ي", "ر.س", "$"),
            regionsCoverage = "صنعاء، مأرب، شبوة، عدن",
            transferNotes = "حوالات سريعة وموثوقة للخطوط التجارية والوقود والتجزئة.",
            keywords = listOf("بن جابر", "جابر", "jabir"),
            accentColorHex = 0xFF9333EA
        ),
        YemenFinancialProvider(
            id = "yemen_express",
            arabicName = "شبكة يمن إكسبرس",
            englishName = "Yemen Express",
            normalizedKey = "yemen_express",
            category = YemenProviderCategory.EXCHANGER,
            serviceCode = "يمن إكسبرس السريع",
            supportedCurrencies = listOf("ر.ي", "ر.س", "$"),
            regionsCoverage = "جميع المحافظات اليمنية",
            transferNotes = "استلام وإرسال الحوالات السريعة بين الوكلاء المعتمدين.",
            keywords = listOf("يمن إكسبرس", "يمن اكسبرس", "yemen express"),
            accentColorHex = 0xFFE11D48
        ),
        YemenFinancialProvider(
            id = "hp",
            arabicName = "شبكة HP للحوالات",
            englishName = "HP Transfer",
            normalizedKey = "hp",
            category = YemenProviderCategory.EXCHANGER,
            serviceCode = "HP Pay",
            supportedCurrencies = listOf("ر.ي", "ر.س", "$"),
            regionsCoverage = "وكلاء ومكاتب الصرافة",
            transferNotes = "شبكة مفعلة افتراضياً مع دعم رموز الإشعار.",
            keywords = listOf("hp", "اتش بي"),
            accentColorHex = 0xFF334155
        ),

        // Yemeni Electronic Wallets
        YemenFinancialProvider(
            id = "jawali",
            arabicName = "محفظة جوالي (WeCash)",
            englishName = "Jawali Wallet",
            normalizedKey = "jawali",
            category = YemenProviderCategory.E_WALLET,
            serviceCode = "تطبيق جوالي / QR Pay",
            supportedCurrencies = listOf("ر.ي", "ر.س"),
            regionsCoverage = "جميع المحافظات والوكلاء المعتمدون",
            transferNotes = "تحويل فوري برقم الهاتف وإشعار SMS يتضمن رقم العملية والمرسل.",
            keywords = listOf("جوالي", "jawali", "wecash"),
            accentColorHex = 0xFFE11D48
        ),
        YemenFinancialProvider(
            id = "one_cash",
            arabicName = "محفظة ون كاش",
            englishName = "ONE Cash",
            normalizedKey = "one_cash",
            category = YemenProviderCategory.E_WALLET,
            serviceCode = "ONECash App",
            supportedCurrencies = listOf("ر.ي"),
            regionsCoverage = "نقاط بيع ووكلاء في عموم اليمن",
            transferNotes = "سداد رقمي وتحويل فوري بين المحافظ مع كود تحقق.",
            keywords = listOf("ون كاش", "one cash", "onecash"),
            accentColorHex = 0xFF0284C7
        ),
        YemenFinancialProvider(
            id = "floosak",
            arabicName = "محفظة فلوسك",
            englishName = "Floosak Wallet",
            normalizedKey = "floosak",
            category = YemenProviderCategory.E_WALLET,
            serviceCode = "تطبيق فلوسك (بنك الشرق)",
            supportedCurrencies = listOf("ر.ي"),
            regionsCoverage = "عدن، حضرموت، تعز، مأرب",
            transferNotes = "دفع إلكتروني وتحويل مالي فوري عبر الهاتف.",
            keywords = listOf("فلوسك", "floosak"),
            accentColorHex = 0xFF0F7B53
        ),
        YemenFinancialProvider(
            id = "cash_wallet",
            arabicName = "محفظة كاش (تمكين)",
            englishName = "Cash Wallet",
            normalizedKey = "cash_wallet",
            category = YemenProviderCategory.E_WALLET,
            serviceCode = "CASH App",
            supportedCurrencies = listOf("ر.ي", "ر.س"),
            regionsCoverage = "صنعاء والمحافظات الشمالية والوسطى",
            transferNotes = "حوالات فورية، سداد تجار، وسحب نقدي من نقاط الصرافة.",
            keywords = listOf("محفظة كاش", "كاش باي", "cash wallet", "تمكين"),
            accentColorHex = 0xFF1E3A8A
        ),
        YemenFinancialProvider(
            id = "hesabi",
            arabicName = "محفظة حسابي (التضامن)",
            englishName = "Hesabi Wallet",
            normalizedKey = "hesabi",
            category = YemenProviderCategory.E_WALLET,
            serviceCode = "حسابي رقمي",
            supportedCurrencies = listOf("ر.ي"),
            regionsCoverage = "فروع التضامن ووكلاء الخدمة",
            transferNotes = "محفظة رقمية مربوطة ببنك التضامن للتحصيل الإلكتروني.",
            keywords = listOf("حسابي", "hesabi"),
            accentColorHex = 0xFF0A6C74
        ),
        YemenFinancialProvider(
            id = "mobile_money",
            arabicName = "خدمة موبايل موني (كاك بنك)",
            englishName = "Mobile Money",
            normalizedKey = "mobile_money",
            category = YemenProviderCategory.E_WALLET,
            serviceCode = "CAC Mobile Money",
            supportedCurrencies = listOf("ر.ي"),
            regionsCoverage = "جميع محافظات الجمهورية",
            transferNotes = "خدمة أموال إلكترونية موثوقة مرتبطة بكاك بنك.",
            keywords = listOf("موبايل موني", "mobile money"),
            accentColorHex = 0xFF0369A1
        ),
        YemenFinancialProvider(
            id = "m_floos",
            arabicName = "خدمة إم فلوس (الكريمي)",
            englishName = "M-Floos",
            normalizedKey = "m_floos",
            category = YemenProviderCategory.E_WALLET,
            serviceCode = "M-Floos Express",
            supportedCurrencies = listOf("ر.ي", "ر.س"),
            regionsCoverage = "وكلاء الكريمي في كافة المناطق",
            transferNotes = "محفظة وسداد إلكتروني لحظي من بنك الكريمي.",
            keywords = listOf("ام فلوس", "إم فلوس", "mfloos", "m-floos"),
            accentColorHex = 0xFF6D28D9
        )
    )

    fun findBestProviderByText(text: String): YemenFinancialProvider? {
        val norm = Formatters.normalizeName(text)
        if (norm.isBlank()) return null
        return allProviders.firstOrNull { provider ->
            provider.keywords.any { kw -> norm.contains(Formatters.normalizeName(kw)) } ||
                norm.contains(Formatters.normalizeName(provider.arabicName)) ||
                norm.contains(provider.englishName.lowercase())
        }
    }

    fun convertYemenAmount(
        amount: Double,
        fromCurrency: String,
        toCurrency: String,
        sarToYerRate: Double,
        usdToYerRate: Double
    ): Double {
        if (amount <= 0.0) return 0.0
        val safeSar = sarToYerRate.coerceAtLeast(1.0)
        val safeUsd = usdToYerRate.coerceAtLeast(1.0)
        val inYer = when (fromCurrency) {
            "ر.س", "SAR" -> amount * safeSar
            "$", "USD" -> amount * safeUsd
            else -> amount
        }
        return when (toCurrency) {
            "ر.س", "SAR" -> inYer / safeSar
            "$", "USD" -> inYer / safeUsd
            else -> inYer
        }
    }

    fun extractLocalRemittanceHint(rawSms: String): LocalRemittanceParseHint {
        val normalizedText = Formatters.convertArabicDigitsToEnglish(rawSms)
        val matchedProvider = findBestProviderByText(normalizedText)

        // Detect currency
        val currency = when {
            normalizedText.contains("سعودي") || normalizedText.contains("ر.س") || normalizedText.contains("SAR", ignoreCase = true) -> "ر.س"
            normalizedText.contains("دولار") || normalizedText.contains("$") || normalizedText.contains("USD", ignoreCase = true) -> "$"
            else -> "ر.ي"
        }

        // Detect reference number (e.g., ت/8000011, ref 123456, برقم 78945612, 8-12 digits not starting with 77/73/71/70/78 phone)
        val refRegex = Regex("(?:رقم\\s*(?:الحوالة|المرجع|العملية|الاشعار|الإشعار|السند)?\\s*[:#\\-]?\\s*|مرجع\\s*[:#\\-]?\\s*|ت/)([\\u0600-\\u06FFa-zA-Z0-9/\\-]{4,20})")
        val refMatch = refRegex.find(normalizedText)
        val phoneMatch = Regex("\\b(?:00967|\\+?967)?(7[01378]\\d{7})\\b").find(normalizedText)
        val phone = phoneMatch?.groupValues?.getOrNull(1).orEmpty()

        val fallbackRef = if (refMatch == null) {
            Regex("\\b\\d{6,14}\\b").findAll(normalizedText)
                .map { it.value }
                .firstOrNull { it != phone }
                .orEmpty()
        } else {
            val rawGroup = refMatch.groupValues[1]
            if (normalizedText.contains("ت/$rawGroup")) "ت/$rawGroup" else rawGroup
        }

        // Detect amount near amount keywords or largest number not equal to phone/ref
        val amountKeywordRegex = Regex("(?:مبلغ|المبلغ|قيمة|بمبلغ|amount)\\s*[:\\-]?\\s*([0-9][0-9,.]*)")
        val kwAmount = amountKeywordRegex.find(normalizedText)
            ?.groupValues?.getOrNull(1)
            ?.let { Formatters.parseSafeAmount(it) }
            ?: 0.0

        val amount = if (kwAmount > 0.0) {
            kwAmount
        } else {
            Regex("\\b\\d[0-9,.]{1,12}\\b").findAll(normalizedText)
                .mapNotNull { Formatters.parseSafeAmount(it.value) }
                .filter { v -> v > 0.0 && v.toLong().toString() != phone && v.toLong().toString() != fallbackRef }
                .maxOrNull() ?: 0.0
        }

        // Detect fees if mentioned
        val feesRegex = Regex("(?:رسوم|عمولة|الرسوم|العمولة)\\s*[:\\-]?\\s*([0-9][0-9,.]*)")
        val fees = feesRegex.find(normalizedText)?.groupValues?.getOrNull(1)?.let { Formatters.parseSafeAmount(it) } ?: 0.0

        // Detect sender name
        val senderRegex = Regex("(?:من\\s*(?:الأخ|الاخ|العميل|المرسل)?|المرسل\\s*[:\\-]?)\\s*([\\u0621-\\u064A\\s]{4,40})")
        val senderName = senderRegex.find(normalizedText)?.groupValues?.getOrNull(1)?.trim()?.take(40).orEmpty()

        return LocalRemittanceParseHint(
            providerName = matchedProvider?.let { "${it.arabicName} (${it.englishName})" } ?: "شركة صرافة يمنية",
            normalizedKey = matchedProvider?.normalizedKey ?: "yemen_exchange",
            referenceNumber = fallbackRef,
            senderName = senderName,
            senderPhone = phone,
            amount = amount,
            currency = currency,
            fees = fees
        )
    }
}
