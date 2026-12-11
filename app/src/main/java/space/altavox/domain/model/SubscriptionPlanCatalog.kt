package space.altavox.domain.model

enum class SubscriptionTierCode(val code: String) {
    FREE("FREE"),
    STANDARD("STANDARD"),
    ENTERPRISE("ENTERPRISE");

    companion object {
        fun fromRaw(raw: String?): SubscriptionTierCode {
            return when (raw?.trim()?.uppercase()) {
                "FREE" -> FREE
                "ENTERPRISE" -> ENTERPRISE
                else -> STANDARD
            }
        }
    }
}

data class SubscriptionTierSpec(
    val tier: SubscriptionTierCode,
    val titleEn: String,
    val titleSw: String,
    val summaryEn: String,
    val summarySw: String,
    val highlightsEn: List<String>,
    val highlightsSw: List<String>
) {
    fun title(isSw: Boolean): String = if (isSw) titleSw else titleEn
    fun summary(isSw: Boolean): String = if (isSw) summarySw else summaryEn
    fun highlights(isSw: Boolean): List<String> = if (isSw) highlightsSw else highlightsEn
}

data class ModuleEntitlementStatus(
    val key: String,
    val titleEn: String,
    val titleSw: String,
    val route: String,
    val enabled: Boolean,
    val adminControlled: Boolean,
    val minimumTier: SubscriptionTierCode
) {
    fun title(isSw: Boolean): String = if (isSw) titleSw else titleEn
}

object SubscriptionPlanCatalog {

    val TIER_SPECS: List<SubscriptionTierSpec> = listOf(
        SubscriptionTierSpec(
            tier = SubscriptionTierCode.FREE,
            titleEn = "Free Starter",
            titleSw = "Mpango wa Bure (Free)",
            summaryEn = "Essential counter POS, thermal receipts, basic stock tracking, and offline queue.",
            summarySw = "Mauzo ya kaunta (POS), risiti za joto, usimamizi wa stoo na foleni ya nje ya mtandao.",
            highlightsEn = listOf(
                "POS Billing & Scan-to-Sell checkout",
                "Basic catalog, customers & suppliers",
                "Offline sale queue & local receipts"
            ),
            highlightsSw = listOf(
                "POS ya mauzo & skana ya QR/Barcode",
                "Bidhaa, wateja na wauzaji wa msingi",
                "Mauzo nje ya mtandao & risiti"
            )
        ),
        SubscriptionTierSpec(
            tier = SubscriptionTierCode.STANDARD,
            titleEn = "Standard Business",
            titleSw = "Mpango wa Kawaida (Standard)",
            summaryEn = "Full multi-branch commerce, treasury analytics, online storefront, custom roles & exports.",
            summarySw = "Matawi mengi, uchambuzi wa hazina, duka la mtandaoni, ruhusa maalum na Excel/PDF.",
            highlightsEn = listOf(
                "Multi-branch & warehouse transfers",
                "Treasury 30d runway, VAT & P&L reports",
                "Online storefront, Lipa Namba & Pulse Studio",
                "Industry profiles: Restaurant & Pharmacy"
            ),
            highlightsSw = listOf(
                "Matawi mengi na uhamishaji wa maghala",
                "Hazina siku 30, ripoti za VAT & Faida/Hasara",
                "Duka la mtandaoni, Lipa Namba & Pulse Studio",
                "Moduli za Mgahawa (KDS) na Famasi (Rx)"
            )
        ),
        SubscriptionTierSpec(
            tier = SubscriptionTierCode.ENTERPRISE,
            titleEn = "Enterprise ERP",
            titleSw = "Mpango wa Biashara Kubwa (Enterprise)",
            summaryEn = "Complete ERP suite with TRA statutory payroll, fixed assets, fleet, projects, BOM & QC.",
            summarySw = "Mfumo kamili wa ERP: Mishahara (TRA), Mali za Kudumu, Magari, Miradi, Uzalishaji & QC.",
            highlightsEn = listOf(
                "HR & Tanzania Payroll (PAYE, NSSF, SDL, WCF)",
                "Fixed Assets Register & Monthly Depreciation GL",
                "Fleet trips/fuel, Project costing & Manufacturing BOM",
                "Quality Control (QC) inspections & full audit suite"
            ),
            highlightsSw = listOf(
                "Wafanyakazi & Mishahara ya TRA (PAYE, NSSF, SDL, WCF)",
                "Mali za Kudumu & uchakavu wa mwezi kwenda GL",
                "Safari za magari, bajeti za miradi & uzalishaji (BOM)",
                "Ukaguzi wa ubora (QC) & udhibiti kamili wa ukaguzi"
            )
        )
    )

    fun specFor(tier: SubscriptionTierCode): SubscriptionTierSpec =
        TIER_SPECS.first { it.tier == tier }

    fun tierOf(business: Business?): SubscriptionTierCode =
        SubscriptionTierCode.fromRaw(business?.subscriptionTier)

    fun entitlementsOf(business: Business?): List<ModuleEntitlementStatus> {
        val b = business ?: return emptyList()
        return listOf(
            ModuleEntitlementStatus(
                key = "HR_PAYROLL",
                titleEn = "HR & TRA Payroll",
                titleSw = "Wafanyakazi & Mishahara",
                route = "HR_PAYROLL",
                enabled = b.enableHrPayroll,
                adminControlled = true,
                minimumTier = SubscriptionTierCode.ENTERPRISE
            ),
            ModuleEntitlementStatus(
                key = "FIXED_ASSETS",
                titleEn = "Fixed Assets & NBV",
                titleSw = "Mali za Kudumu",
                route = "FIXED_ASSETS",
                enabled = b.enableAssets,
                adminControlled = true,
                minimumTier = SubscriptionTierCode.ENTERPRISE
            ),
            ModuleEntitlementStatus(
                key = "FLEET",
                titleEn = "Fleet & Fuel Logs",
                titleSw = "Magari & Mafuta",
                route = "FLEET_PROJECTS",
                enabled = b.enableFleet,
                adminControlled = true,
                minimumTier = SubscriptionTierCode.ENTERPRISE
            ),
            ModuleEntitlementStatus(
                key = "PROJECTS",
                titleEn = "Projects & Costing",
                titleSw = "Miradi & Bajeti",
                route = "FLEET_PROJECTS",
                enabled = b.enableProjects,
                adminControlled = true,
                minimumTier = SubscriptionTierCode.ENTERPRISE
            ),
            ModuleEntitlementStatus(
                key = "QUALITY",
                titleEn = "Quality Control (QC)",
                titleSw = "Ukaguzi wa Ubora (QC)",
                route = "OPERATIONS_HUB",
                enabled = b.enableQuality,
                adminControlled = true,
                minimumTier = SubscriptionTierCode.ENTERPRISE
            ),
            ModuleEntitlementStatus(
                key = "MANUFACTURING_BOM",
                titleEn = "Manufacturing BOM",
                titleSw = "Uzalishaji (BOM & WIP)",
                route = "OPERATIONS_HUB",
                enabled = b.enableManufacturingBom,
                adminControlled = false,
                minimumTier = SubscriptionTierCode.STANDARD
            ),
            ModuleEntitlementStatus(
                key = "RESTAURANT",
                titleEn = "Restaurant & KDS",
                titleSw = "Mgahawa & Jikoni (KDS)",
                route = "POS",
                enabled = b.enableRestaurantModule,
                adminControlled = false,
                minimumTier = SubscriptionTierCode.STANDARD
            ),
            ModuleEntitlementStatus(
                key = "PHARMACY",
                titleEn = "Pharmacy & Rx FEFO",
                titleSw = "Famasi & FEFO",
                route = "INVENTORY",
                enabled = b.enablePharmacyModule,
                adminControlled = false,
                minimumTier = SubscriptionTierCode.STANDARD
            )
        )
    }

    fun isErpRouteEntitled(business: Business?, route: String): Boolean {
        val b = business ?: return false
        return when (route.trim().uppercase()) {
            "HR_PAYROLL" -> b.enableHrPayroll
            "FIXED_ASSETS" -> b.enableAssets
            "FLEET_PROJECTS" -> b.enableFleet || b.enableProjects
            else -> true
        }
    }
}
