package space.altavox.domain.catalog

import space.altavox.domain.model.Business
import space.altavox.domain.model.IndustryCapability
import space.altavox.domain.model.IndustryCapabilityResolver

/**
 * Universal POS Master Feature Specification v1.0
 *
 * Consolidates 22 enterprise POS/ERP capability domains (~595 benchmark capabilities)
 * into a single typed, honest, auditable specification anchored to this codebase.
 *
 * Core Engineering Rule:
 * Never claim a feature is IMPLEMENTED unless backed by real code in this repo.
 * Features requiring external provider credentials, licences, or fiscal certification
 * are explicitly classified as PROVIDER_REQUIRED.
 */
enum class FeatureClassification(val labelEn: String, val labelSw: String) {
    CORE_REQUIRED("Core Required", "Msingi wa Lazima"),
    BUSINESS_TYPE_CONFIGURABLE("Industry Configurable", "Kwa Aina ya Biashara"),
    SUBSCRIPTION_TIER("Subscription Tier", "Kifurushi cha Usajili"),
    EXTERNAL_PROVIDER_REQUIRED("External Provider", "Inahitaji Mtoa Huduma"),
    NEXT_PHASE("Next Phase", "Awamu Ijayo")
}

enum class FeatureRepoStatus(val labelEn: String, val labelSw: String) {
    IMPLEMENTED("Implemented", "Imekamilika"),
    PARTIAL("Partial", "Sehemu"),
    PROVIDER_REQUIRED("Provider Required", "Inahitaji Mtoa Huduma"),
    PLANNED("Planned", "Imepangwa")
}

enum class SpecDomain(val code: String, val titleEn: String, val titleSw: String) {
    DOM_01_POS("DOM-01", "Sales & POS Terminal", "Mauzo & POS"),
    DOM_02_CATALOG("DOM-02", "Product & Catalog", "Bidhaa & Katalogi"),
    DOM_03_INVENTORY("DOM-03", "Inventory & Warehouse", "Stoo & Ghala"),
    DOM_04_PROCUREMENT("DOM-04", "Procurement & Suppliers", "Manunuzi & Wasambazaji"),
    DOM_05_CRM("DOM-05", "Customers, Debt & CRM", "Wateja, Madeni & CRM"),
    DOM_06_FINANCE("DOM-06", "Accounting & Finance", "Uhasibu & Fedha"),
    DOM_07_HR_ADMIN("DOM-07", "Staff, RBAC & HR", "Wafanyakazi, RBAC & HR"),
    DOM_08_REPORTS_BI("DOM-08", "Reports, BI & Analytics", "Ripoti & Uchambuzi BI"),
    DOM_09_SAAS("DOM-09", "Multi-Tenant SaaS", "Biashara Nyingi (SaaS)"),
    DOM_10_PLATFORM_ADMIN("DOM-10", "Super Admin Console", "Utawala Mkuu"),
    DOM_11_OFFLINE_SYNC("DOM-11", "Offline-First & Sync", "Offline & Sync"),
    DOM_12_PAYMENTS("DOM-12", "Payments & Fiscalization", "Malipo & TRA EFD/VFD"),
    DOM_13_MESSAGING("DOM-13", "SMS, WhatsApp & Comm", "SMS, WhatsApp & Mawasiliano"),
    DOM_14_RESTAURANT("DOM-14", "Restaurant & Hospitality", "Mgahawa & Hoteli"),
    DOM_15_PHARMACY("DOM-15", "Pharmacy & Healthcare", "Famasia & Afya"),
    DOM_16_OMNICHANNEL("DOM-16", "E-commerce & Omnichannel", "Duka la Mtandaoni"),
    DOM_17_SECURITY("DOM-17", "Security, Compliance & Audit", "Usalama, Utiifu & Ukaguzi"),
    DOM_18_AI_AUTOMATION("DOM-18", "Automation & AI Copilot", "Otomatiki & AI Copilot"),
    DOM_19_HARDWARE("DOM-19", "Hardware & Peripherals", "Vifaa & Printa"),
    DOM_20_STATIONERY("DOM-20", "Stationery & Print Studio", "Stationery & Uchapishaji"),
    DOM_21_FRANCHISE("DOM-21", "Franchise & Enterprise Ops", "Matawi & Biashara Kubwa"),
    DOM_22_RECOVERY("DOM-22", "Backup, Recovery & Portability", "Chelezo & Urejeshaji")
}

data class FeatureSpecEntry(
    val id: String,
    val domain: SpecDomain,
    val submodule: String,
    val titleEn: String,
    val titleSw: String,
    val classification: FeatureClassification,
    val repoStatus: FeatureRepoStatus,
    val isTanzaniaPriority: Boolean,
    val routeOrModule: String,
    val permissionKey: String,
    val offlineSupport: String,
    val securityNote: String,
    val externalDependency: String = "None",
    val industryCapability: IndustryCapability? = null,
    val testEvidence: String = "Manual/UI inspection"
)

data class DomainSpecSummary(
    val domain: SpecDomain,
    val total: Int,
    val implemented: Int,
    val partial: Int,
    val providerRequired: Int,
    val planned: Int,
    val tanzaniaPriority: Int
)

data class MasterFeatureSpecSummary(
    val total: Int,
    val implemented: Int,
    val partial: Int,
    val providerRequired: Int,
    val planned: Int,
    val tanzaniaPriorityCount: Int,
    val byClassification: Map<FeatureClassification, Int>,
    val byDomain: List<DomainSpecSummary>
)

object MasterFeatureSpecCatalog {
    const val SPEC_VERSION = "1.0.0"
    const val BENCHMARK_CAPABILITY_COUNT = 595
    const val BENCHMARK_DOMAIN_COUNT = 22

    val entries: List<FeatureSpecEntry> by lazy {
        MasterFeatureSpecDomainsA.entries + MasterFeatureSpecDomainsB.entries
    }

    fun filter(
        query: String = "",
        domain: SpecDomain? = null,
        classification: FeatureClassification? = null,
        repoStatus: FeatureRepoStatus? = null,
        tanzaniaPriorityOnly: Boolean = false,
        activeCapabilities: Set<IndustryCapability>? = null
    ): List<FeatureSpecEntry> {
        val q = query.trim().lowercase()
        return entries.filter { item ->
            (domain == null || item.domain == domain) &&
                (classification == null || item.classification == classification) &&
                (repoStatus == null || item.repoStatus == repoStatus) &&
                (!tanzaniaPriorityOnly || item.isTanzaniaPriority) &&
                (activeCapabilities == null || isActiveForCapabilities(item, activeCapabilities)) &&
                (q.isEmpty() ||
                    item.id.lowercase().contains(q) ||
                    item.titleEn.lowercase().contains(q) ||
                    item.titleSw.lowercase().contains(q) ||
                    item.submodule.lowercase().contains(q) ||
                    item.routeOrModule.lowercase().contains(q) ||
                    item.externalDependency.lowercase().contains(q))
        }
    }

    fun isActiveForCapabilities(
        entry: FeatureSpecEntry,
        capabilities: Set<IndustryCapability>
    ): Boolean = entry.industryCapability == null || entry.industryCapability in capabilities

    fun activeEntriesForBusiness(business: Business?): List<FeatureSpecEntry> {
        val caps = IndustryCapabilityResolver.resolveForBusiness(business)
        return entries.filter { isActiveForCapabilities(it, caps) }
    }

    fun summarize(source: List<FeatureSpecEntry> = entries): MasterFeatureSpecSummary {
        val byDomain = SpecDomain.entries.map { dom ->
            val items = source.filter { it.domain == dom }
            DomainSpecSummary(
                domain = dom,
                total = items.size,
                implemented = items.count { it.repoStatus == FeatureRepoStatus.IMPLEMENTED },
                partial = items.count { it.repoStatus == FeatureRepoStatus.PARTIAL },
                providerRequired = items.count { it.repoStatus == FeatureRepoStatus.PROVIDER_REQUIRED },
                planned = items.count { it.repoStatus == FeatureRepoStatus.PLANNED },
                tanzaniaPriority = items.count { it.isTanzaniaPriority }
            )
        }
        return MasterFeatureSpecSummary(
            total = source.size,
            implemented = source.count { it.repoStatus == FeatureRepoStatus.IMPLEMENTED },
            partial = source.count { it.repoStatus == FeatureRepoStatus.PARTIAL },
            providerRequired = source.count { it.repoStatus == FeatureRepoStatus.PROVIDER_REQUIRED },
            planned = source.count { it.repoStatus == FeatureRepoStatus.PLANNED },
            tanzaniaPriorityCount = source.count { it.isTanzaniaPriority },
            byClassification = FeatureClassification.entries.associateWith { cls ->
                source.count { it.classification == cls }
            },
            byDomain = byDomain
        )
    }
}
