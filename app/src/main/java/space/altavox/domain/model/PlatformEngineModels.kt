package space.altavox.domain.model

import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

// =========================================================================
// Engine 01: Business Intelligence
// =========================================================================

data class ProductProfitMetric(
    val productId: String,
    val name: String,
    val sku: String,
    val category: String,
    val unitsSold: Long,
    val revenueMinor: Long,
    val cogsMinor: Long,
    val grossProfitMinor: Long,
    val marginPct: Double,
    val currentStock: Long,
    val daysSinceMovement: Int
)

data class BranchMetricSummary(
    val branchId: String,
    val branchName: String,
    val salesCount: Int,
    val revenueMinor: Long,
    val grossProfitMinor: Long,
    val stockValuationMinor: Long
)

enum class DataConfidence(val label: String) {
    HISTORICAL_FACT("Historical Fact"),
    STATISTICAL_ESTIMATE("Statistical Estimate"),
    PROJECTION("Projection (Non-Guaranteed)"),
    INSUFFICIENT_DATA("Insufficient Data")
}

data class ExpenseAnomalyAlert(
    val id: String,
    val category: String,
    val amountMinor: Long,
    val baselineAvgMinor: Long,
    val multiplier: Double,
    val summary: String
)

data class UnusualTransactionAlert(
    val saleId: String,
    val receiptNumber: String,
    val totalMinor: Long,
    val reason: String,
    val severity: NotificationSeverity
)

data class BiInsight(
    val id: String,
    val title: String,
    val summary: String,
    val category: String,
    val severity: NotificationSeverity,
    val metricValue: String,
    val calculationNote: String,
    val sourceRefCount: Int,
    val confidence: DataConfidence = DataConfidence.HISTORICAL_FACT
)

data class BiSnapshot(
    val totalRevenueMinor: Long = 0L,
    val totalCogsMinor: Long = 0L,
    val grossProfitMinor: Long = 0L,
    val totalExpensesMinor: Long = 0L,
    val netProfitMinor: Long = 0L,
    val grossMarginPct: Double = 0.0,
    val netMarginPct: Double = 0.0,
    val averageOrderValueMinor: Long = 0L,
    val completedSalesCount: Int = 0,
    val repeatCustomerRatioPct: Double = 0.0,
    val inventoryValuationCostMinor: Long = 0L,
    val inventoryValuationRetailMinor: Long = 0L,
    val accountsReceivableMinor: Long = 0L,
    val accountsPayableMinor: Long = 0L,
    val workingCapitalEstimateMinor: Long = 0L,
    val topProducts: List<ProductProfitMetric> = emptyList(),
    val slowMovingProducts: List<ProductProfitMetric> = emptyList(),
    val fastMovingProducts: List<ProductProfitMetric> = emptyList(),
    val branchComparison: List<BranchMetricSummary> = emptyList(),
    val insights: List<BiInsight> = emptyList(),
    val salesTrend7dPct: Double? = null,
    val salesTrend30dPct: Double? = null,
    val projected30dCashflowMinor: Long? = null,
    val cashflowConfidence: DataConfidence = DataConfidence.INSUFFICIENT_DATA,
    val expenseAnomalies: List<ExpenseAnomalyAlert> = emptyList(),
    val unusualTransactions: List<UnusualTransactionAlert> = emptyList()
)

data class BiQueryMessage(
    val id: String,
    val question: String,
    val answer: String,
    val calculationNote: String,
    val sourceRefs: List<String>,
    val isAiGenerated: Boolean,
    val timestampMs: Long = System.currentTimeMillis()
)

// =========================================================================
// Engine 02: Business Digital Twin
// =========================================================================

enum class SimulationType(val label: String) {
    PRICE_CHANGE("Price Elasticity & Margin"),
    NEW_BRANCH("New Branch Expansion"),
    SUPPLIER_COST_SPIKE("Supplier Cost Shock"),
    HIRING_AND_OPEX("Hiring & Opex Change"),
    PROMO_DISCOUNT("Promotional Campaign")
}

data class SimulationInput(
    val name: String,
    val type: SimulationType,
    val horizonDays: Int = 90,
    val priceChangePct: Double = 0.0,
    val demandVolumeChangePct: Double = 0.0,
    val costInflationPct: Double = 0.0,
    val extraMonthlyOpexMinor: Long = 0L,
    val initialCapexMinor: Long = 0L,
    val promoDiscountPct: Double = 0.0
)

data class ScenarioCaseProjection(
    val caseLabel: String, // BEST, BASE, WORST
    val projectedRevenueMinor: Long,
    val projectedCogsMinor: Long,
    val projectedGrossProfitMinor: Long,
    val projectedOpexMinor: Long,
    val projectedNetProfitMinor: Long,
    val deltaVsBaselineNetMinor: Long,
    val requiredWorkingCapitalMinor: Long,
    val estimatedPaybackMonths: Double?,
    val stockoutRiskLevel: String
)

data class SimulationComparisonResult(
    val baselineRevenueMinor: Long,
    val baselineNetProfitMinor: Long,
    val horizonDays: Int,
    val bestCase: ScenarioCaseProjection,
    val baseCase: ScenarioCaseProjection,
    val worstCase: ScenarioCaseProjection,
    val disclaimer: String = "ESTIMATE ONLY — NON-AUTHORITATIVE SIMULATION. DOES NOT MODIFY REAL LEDGER OR INVENTORY.",
    val dataQualityNotes: List<String> = emptyList()
)

@IgnoreExtraProperties
data class SimulationScenarioRecord(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val name: String = "",
    val scenarioType: String = SimulationType.PRICE_CHANGE.name,
    val horizonDays: Long = 90L,
    val parametersSummary: String = "",
    val baseProjectedNetMinor: Long = 0L,
    val bestProjectedNetMinor: Long = 0L,
    val worstProjectedNetMinor: Long = 0L,
    val status: String = "SAVED_ESTIMATE",
    val createdByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

// =========================================================================
// Engine 03: Profit Protection System
// =========================================================================

@IgnoreExtraProperties
data class RiskAlert(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val branchId: String = "",
    val category: String = "MARGIN_EROSION", // EXCESSIVE_DISCOUNT, NEGATIVE_MARGIN, CASH_VARIANCE, STOCK_SHRINKAGE, UNRECONCILED_PAYMENT, EXCESSIVE_REFUNDS, COST_SPIKE
    val severity: String = "WARNING", // INFO, WARNING, CRITICAL
    val title: String = "",
    val explanation: String = "",
    val evidenceSummary: String = "",
    val referenceType: String = "",
    val referenceId: String = "",
    val estimatedImpactMinor: Long = 0L,
    val status: String = "OPEN", // OPEN, INVESTIGATING, RESOLVED, FALSE_POSITIVE
    val resolutionNote: String = "",
    val assignedUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

// =========================================================================
// Engine 04: Universal Business DNA + Manufacturing BOMs
// =========================================================================

enum class IndustryProfile(
    val displayName: String,
    val categoryGroup: String,
    val highlights: String
) {
    RETAIL("General Retail", "Commerce", "Fast barcode checkout, multi-price tiers, loyalty"),
    SUPERMARKET("Supermarket / Grocery", "Commerce", "High-throughput lanes, weighted items, expiry FEFO"),
    WHOLESALE("Wholesale & Cash-and-Carry", "Commerce", "Tiered bulk pricing, B2B invoices & credit"),
    RESTAURANT("Restaurant & Cafe", "Hospitality", "Floor tables, Kitchen Display Queue, recipes"),
    HOSPITALITY("Hotel & Lounge", "Hospitality", "Table tabs, split bills, service charges"),
    PHARMACY("Pharmacy & Chemist", "Healthcare", "Rx validation, batch FEFO, quarantine hold"),
    HEALTHCARE("Clinic & Medical Supplies", "Healthcare", "Patient supply dispensing & regulated stock"),
    HARDWARE("Hardware & Building", "Trade", "Quotations, cut/length UOMs, delivery dispatch"),
    FASHION("Fashion & Apparel", "Specialty", "Size & color attribute matrix, exchanges"),
    ELECTRONICS("Electronics & Telecom", "Specialty", "IMEI / serial tracking, warranty certificates"),
    MANUFACTURING("Manufacturing & Bakery", "Production", "Raw material BOMs & finished goods orders"),
    DISTRIBUTION("Distribution / Field Sales", "Supply", "Van stock transfers, regional pricing"),
    LOGISTICS("Warehouse & Logistics", "Supply", "Multi-warehouse bins & transfer manifests"),
    STATIONERY("Stationery & Bookshop", "Services", "Notebooks, school supplies, office stationery & books"),
    STATIONERY_AND_SERVICES("Stationery & Services", "Services", "Stationery retail, printing, photocopying, binding & secretarial services"),
    SERVICES("Professional Services", "Services", "Time/service billing, appointments & quotes"),
    ECOMMERCE("Omnichannel E-Commerce", "Digital", "QR catalog verification & external sync hooks"),
    AGRICULTURE("Agriculture & Agribusiness", "Production", "Seasonal inputs, harvest lots & farm traceability")
}

@IgnoreExtraProperties
data class ProductionBom(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val finishedProductId: String = "",
    val finishedProductName: String = "",
    val outputQtyPerBatch: Long = 1L,
    val components: List<Map<String, Any>> = emptyList(), // productId, productName, qtyRequired, unitCostMinor
    val unitProductionCostMinor: Long = 0L,
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@IgnoreExtraProperties
data class ProductionOrder(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val orderNumber: String = "",
    val bomId: String = "",
    val finishedProductId: String = "",
    val finishedProductName: String = "",
    val branchId: String = "",
    val plannedQty: Long = 1L,
    val producedQty: Long = 0L,
    val wasteQty: Long = 0L,
    val estimatedCostMinor: Long = 0L,
    val status: String = "PLANNED", // PLANNED, IN_PROGRESS, COMPLETED, CANCELLED
    val createdByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

// =========================================================================
// Engine 05: Smart Voice Commerce (Swahili & English)
// =========================================================================

enum class VoiceActionType {
    ADD_TO_CART,
    REMOVE_FROM_CART,
    SELECT_CUSTOMER,
    QUERY_STOCK,
    QUERY_BI,
    NAVIGATE_SCREEN,
    UNKNOWN
}

data class VoiceParsedLine(
    val rawPhrase: String,
    val matchedProductId: String?,
    val matchedProductName: String,
    val quantity: Long,
    val unitHint: String,
    val unitPriceMinor: Long,
    val confidence: Double
)

data class VoiceIntentResult(
    val rawText: String,
    val detectedLanguage: String, // "sw", "en", "mixed"
    val actionType: VoiceActionType,
    val parsedLines: List<VoiceParsedLine> = emptyList(),
    val matchedCustomerId: String? = null,
    val matchedCustomerName: String? = null,
    val targetScreenRoute: String? = null,
    val queryPrompt: String? = null,
    val humanReadableSummary: String = "",
    val warnings: List<String> = emptyList(),
    val requiresUserConfirmation: Boolean = true
)

// =========================================================================
// Engine 06: Universal Commerce Identity & Warranties
// =========================================================================

@IgnoreExtraProperties
data class WarrantyRecord(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val upiCode: String = "",
    val saleId: String = "",
    val receiptNumber: String = "",
    val productId: String = "",
    val productName: String = "",
    val serialNumber: String = "",
    val customerName: String = "",
    val warrantyMonths: Long = 12L,
    val expiryIso: String = "",
    val verificationHash: String = "",
    val status: String = "ACTIVE", // ACTIVE, CLAIMED, EXPIRED, VOIDED
    @ServerTimestamp val createdAt: Timestamp? = null
)

data class QrVerificationResult(
    val valid: Boolean,
    val entityType: String, // RECEIPT, PRODUCT, WARRANTY, BATCH
    val entityId: String,
    val upiCode: String,
    val summary: String,
    val hashPreview: String,
    val publicFields: Map<String, String>
)

// =========================================================================
// Engine 07: Autonomous Replenishment Network
// =========================================================================

data class ReplenishmentRecommendation(
    val productId: String,
    val productName: String,
    val sku: String,
    val branchId: String,
    val branchName: String,
    val currentStock: Long,
    val minStockLevel: Long,
    val avgDailySales: Double,
    val daysOfCover: Double,
    val safetyStock: Long,
    val suggestedOrderQty: Long,
    val estimatedUnitCostMinor: Long,
    val estimatedTotalCostMinor: Long,
    val recommendedSupplierId: String?,
    val recommendedSupplierName: String,
    val urgency: String, // CRITICAL, HIGH, MEDIUM
    val rationale: String,
    val observedSoldUnits30d: Long = 0L,
    val velocityConfidence: DataConfidence = DataConfidence.HISTORICAL_FACT
)

data class BranchTransferSuggestion(
    val productName: String,
    val sku: String,
    val fromBranchId: String,
    val fromBranchName: String,
    val fromProductId: String,
    val fromAvailableQty: Long,
    val toBranchId: String,
    val toBranchName: String,
    val toProductId: String,
    val toCurrentQty: Long,
    val suggestedTransferQty: Long
)

// =========================================================================
// Engine 08: Business Command Center
// =========================================================================

@IgnoreExtraProperties
data class ConversationChannel(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val name: String = "",
    val channelType: String = "GROUP", // DM, GROUP, BRANCH, CHANNEL, ALERTS
    val branchId: String = "",
    val topic: String = "",
    val pinnedMessagePreview: String = "",
    val lastMessagePreview: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@IgnoreExtraProperties
data class TeamMessage(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val conversationId: String = "",
    val senderUid: String = "",
    val senderName: String = "",
    val senderRole: String = "",
    val body: String = "",
    val replyToId: String = "",
    val replyPreview: String = "",
    val linkedEntityType: String = "", // SALE, PURCHASE, RISK_ALERT, PRODUCT, REPORT
    val linkedEntityId: String = "",
    val reactionsSummary: String = "",
    val isPinned: Boolean = false,
    val isBotResponse: Boolean = false,
    val readByUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    val conversationType: String = "GROUP"
)

// =========================================================================
// Engine 09: Business Health Score
// =========================================================================

data class HealthDimensionScore(
    val key: String,
    val title: String,
    val score: Int?, // null => Insufficient data
    val weightPct: Int,
    val statusLabel: String, // STRONG, HEALTHY, WATCH, CRITICAL, INSUFFICIENT_DATA
    val formulaDescription: String,
    val evidenceSummary: String,
    val recommendedAction: String
)

data class BusinessHealthEvaluation(
    val overallScore: Int?,
    val gradeLabel: String,
    val confidencePct: Int,
    val dimensions: List<HealthDimensionScore>,
    val disclaimer: String = "Operational telemetry score only — NOT a certified financial or credit rating."
)

@IgnoreExtraProperties
data class BusinessHealthSnapshot(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val overallScore: Long = 0L,
    val confidencePct: Long = 0L,
    val gradeLabel: String = "",
    val summary: String = "",
    val dimensionScoresSummary: String = "",
    val createdByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

// =========================================================================
// Engine 10: Universal POS Marketplace
// =========================================================================

data class MarketplaceAppSpec(
    val appKey: String,
    val name: String,
    val category: String, // PAYMENTS, ACCOUNTING, DELIVERY, ECOMMERCE, LOGISTICS, INDUSTRY, REPORTING
    val shortDescription: String,
    val requiredScopes: List<String>,
    val requiresWebhookSecret: Boolean,
    val disclaimerNote: String
)

@IgnoreExtraProperties
data class IntegrationConnection(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val appKey: String = "",
    val appName: String = "",
    val category: String = "",
    val status: String = "CATALOG_ONLY", // CATALOG_ONLY, CONFIGURED, SANDBOX_TESTED, DISABLED
    val webhookUrl: String = "",
    val maskedApiKey: String = "",
    val lastTestResult: String = "",
    val scopesSummary: String = "",
    val updatedByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@IgnoreExtraProperties
data class QhseEvent(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val branchId: String = "",
    val worksiteName: String = "",
    val eventType: String = "HAZARD",
    val severity: String = "MEDIUM",
    val title: String = "",
    val description: String = "",
    val status: String = "OPEN",
    val correctiveAction: String = "",
    val dueDateIso: String = "",
    val resolutionNote: String = "",
    val reportedByUid: String = "",
    val reportedByName: String = "",
    val assignedToUid: String = "",
    val assignedToName: String = "",
    val updatedByUid: String = "",
    val updatedByName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)
