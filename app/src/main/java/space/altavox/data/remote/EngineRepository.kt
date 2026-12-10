package space.altavox.data.remote

import space.altavox.data.local.PosDatabase
import space.altavox.data.local.SimulationScenarioEntity
import space.altavox.domain.engines.BusinessDnaEngine
import space.altavox.domain.engines.CommerceIdentityEngine
import space.altavox.domain.model.Business
import space.altavox.domain.model.BusinessHealthEvaluation
import space.altavox.domain.model.BusinessHealthSnapshot
import space.altavox.domain.model.ConversationChannel
import space.altavox.domain.model.IntegrationConnection
import space.altavox.domain.model.MarketplaceAppSpec
import space.altavox.domain.model.PosRole
import space.altavox.domain.model.Product
import space.altavox.domain.model.QhseEvent
import space.altavox.domain.model.ProductionBom
import space.altavox.domain.model.ProductionOrder
import space.altavox.domain.model.RiskAlert
import space.altavox.domain.model.RolePermissionMatrix
import space.altavox.domain.model.SimulationComparisonResult
import space.altavox.domain.model.SimulationInput
import space.altavox.domain.model.SimulationScenarioRecord
import space.altavox.domain.model.TeamMessage
import space.altavox.domain.model.WarrantyRecord
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

/**
 * Modular repository for Engines 02, 03, 04 (Production), 06 (Warranties),
 * 08 (Command Center), 09 (Health Snapshots), 10 (Marketplace), and multi-business workspace switching.
 */
class EngineRepository(
    private val db: FirebaseFirestore,
    private val localDb: PosDatabase? = null,
    private val auth: FirebaseAuth,
    private val onAdminRulesFallback: () -> Unit = {}
) {
    private fun requireUid(): String =
        auth.currentUser?.uid ?: throw IllegalStateException("Authentication required.")

    private val platformAdminAllowed: Boolean
        get() = PlatformAdminSession.isPlatformAdminFor(auth.currentUser?.uid)

    private fun newDocId(prefix: String): String =
        "${prefix}_${UUID.randomUUID().toString().replace("-", "").take(16)}"

    private fun sanitizeId(raw: String): String =
        raw.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(120).ifBlank { UUID.randomUUID().toString() }

    private fun <T> safeFlow(path: String, block: (String) -> Flow<List<T>>): Flow<List<T>> = flow {
        val uid = requireUid()
        emitAll(
            block(uid).catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val ex = firestoreError ?: (error as? Exception)
                if (ex != null && auth.currentUser?.uid == uid) {
                    handleFirestoreError(ex, OperationType.LIST, path)
                }
                throw error
            }
        )
    }

    // -------------------------------------------------------------------------
    // Observations
    // -------------------------------------------------------------------------
    fun observeRiskAlerts(businessId: String): Flow<List<RiskAlert>> {
        val path = "businesses/$businessId/risk_alerts"
        return safeFlow(path) { uid ->
            db.collection("businesses").document(businessId).collection("risk_alerts")
                .resilientAdminSnapshotsFlow(uid, platformAdminAllowed, onPermissionFallback = onAdminRulesFallback) {
                    it.toObjects(RiskAlert::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
        }
    }

    fun observeQhseEvents(businessId: String, canViewAll: Boolean): Flow<List<QhseEvent>> {
        val path = "businesses/$businessId/qhse_events"
        return safeFlow(path) { uid ->
            val collection = db.collection("businesses").document(businessId).collection("qhse_events")
            if (canViewAll) {
                collection.resilientAdminSnapshotsFlow(
                    uid = uid,
                    platformAdmin = true,
                    onPermissionFallback = { if (platformAdminAllowed) onAdminRulesFallback() }
                ) { snapshot ->
                    snapshot.toObjects(QhseEvent::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                }
            } else {
                collection.whereEqualTo("reportedByUid", uid)
                    .snapshots()
                    .map { snapshot ->
                        snapshot.toObjects(QhseEvent::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                            .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                    }
            }
        }
    }

    fun observeSimulations(businessId: String): Flow<List<SimulationScenarioRecord>> {
        val path = "businesses/$businessId/simulations"
        return safeFlow(path) { uid ->
            db.collection("businesses").document(businessId).collection("simulations")
                .resilientAdminSnapshotsFlow(uid, platformAdminAllowed, onPermissionFallback = onAdminRulesFallback) {
                    it.toObjects(SimulationScenarioRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
        }
    }

    fun observeBoms(businessId: String): Flow<List<ProductionBom>> {
        val path = "businesses/$businessId/boms"
        return safeFlow(path) { uid ->
            db.collection("businesses").document(businessId).collection("boms")
                .resilientAdminSnapshotsFlow(uid, platformAdminAllowed, onPermissionFallback = onAdminRulesFallback) {
                    it.toObjects(ProductionBom::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
        }
    }

    fun observeProductionOrders(businessId: String): Flow<List<ProductionOrder>> {
        val path = "businesses/$businessId/production_orders"
        return safeFlow(path) { uid ->
            db.collection("businesses").document(businessId).collection("production_orders")
                .resilientAdminSnapshotsFlow(uid, platformAdminAllowed, onPermissionFallback = onAdminRulesFallback) {
                    it.toObjects(ProductionOrder::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
        }
    }

    fun observeWarranties(businessId: String): Flow<List<WarrantyRecord>> {
        val path = "businesses/$businessId/warranty_records"
        return safeFlow(path) { uid ->
            db.collection("businesses").document(businessId).collection("warranty_records")
                .resilientAdminSnapshotsFlow(uid, platformAdminAllowed, onPermissionFallback = onAdminRulesFallback) {
                    it.toObjects(WarrantyRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
        }
    }

    fun observeConversations(businessId: String): Flow<List<ConversationChannel>> {
        val path = "businesses/$businessId/conversations"
        return safeFlow(path) { uid ->
            db.collection("businesses").document(businessId).collection("conversations")
                .memberScopedQuery(uid, platformAdmin = false)
                .snapshots()
                .map { it.toObjects(ConversationChannel::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
        }
    }

    fun observeMutedConversationIds(businessId: String): Flow<List<String>> {
        return safeFlow("users/${auth.currentUser?.uid.orEmpty()}/conversation_preferences") { uid ->
            db.collection("users").document(uid).collection("conversation_preferences")
                .whereEqualTo("businessId", businessId)
                .snapshots()
                .map { snapshot ->
                    snapshot.documents.mapNotNull { document ->
                        document.getString("conversationId")
                            ?.takeIf { document.getBoolean("isMuted") == true }
                    }
                }
        }
    }

    fun observeTeamMessages(businessId: String): Flow<List<TeamMessage>> {
        val path = "businesses/$businessId/team_messages"
        return safeFlow(path) { uid ->
            db.collection("businesses").document(businessId).collection("team_messages")
                .memberScopedQuery(uid, platformAdmin = false)
                .snapshots()
                .map { snap ->
                    snap.toObjects(TeamMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.createdAt?.toDate()?.time ?: 0L }
                }
        }
    }

    fun observeMutedConversationIds(businessId: String): Flow<List<String>> {
        val path = "users/${auth.currentUser?.uid.orEmpty()}/conversation_preferences"
        return safeFlow(path) { uid ->
            db.collection("users").document(uid).collection("conversation_preferences")
                .whereEqualTo("businessId", businessId)
                .snapshots()
                .map { snapshot ->
                    snapshot.documents.mapNotNull { document ->
                        document.getBoolean("isMuted")
                            ?.takeIf { it }
                            ?.let { document.getString("conversationId") }
                    }
                }
        }
    }

    fun observeHealthSnapshots(businessId: String): Flow<List<BusinessHealthSnapshot>> {
        val path = "businesses/$businessId/health_snapshots"
        return safeFlow(path) { uid ->
            db.collection("businesses").document(businessId).collection("health_snapshots")
                .resilientAdminSnapshotsFlow(uid, platformAdminAllowed, onPermissionFallback = onAdminRulesFallback) {
                    it.toObjects(BusinessHealthSnapshot::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
        }
    }

    fun observeIntegrationConnections(businessId: String): Flow<List<IntegrationConnection>> {
        val path = "businesses/$businessId/integration_connections"
        return safeFlow(path) { uid ->
            db.collection("businesses").document(businessId).collection("integration_connections")
                .resilientAdminSnapshotsFlow(uid, platformAdminAllowed, onPermissionFallback = onAdminRulesFallback) {
                    it.toObjects(IntegrationConnection::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
        }
    }

    // -------------------------------------------------------------------------
    // Multi-Business Workspace Creator
    // -------------------------------------------------------------------------
    suspend fun createAdditionalBusiness(
        name: String,
        businessType: String,
        industryProfiles: List<String>,
        currency: String,
        country: String,
        ownerDisplayName: String,
        ownerEmail: String
    ): Result<Pair<String, String>> {
        return try {
            val uid = requireUid()
            val businessId = newDocId("biz")
            val branchId = newDocId("br")
            val whId = newDocId("wh")
            val cleanOwner = ownerDisplayName.ifBlank { "Business Owner" }.take(80)
            val bizRef = db.collection("businesses").document(businessId)

            bizRef.set(
                mapOf(
                    "name" to name.take(120),
                    "businessType" to businessType.ifBlank { "Retail" }.take(60),
                    "industryProfiles" to industryProfiles.take(24),
                    "country" to country.ifBlank { "Tanzania" }.take(80),
                    "currency" to currency.ifBlank { "TZS" }.take(10),
                    "baseCurrency" to currency.ifBlank { "TZS" }.take(10),
                    "fxRatesSummary" to "USD=2650;KES=20.5;EUR=2880",
                    "fiscalPeriodLabel" to "FY2026",
                    "timezone" to "Africa/Dar_es_Salaam",
                    "taxRateBps" to 1800L,
                    "tinNumber" to "",
                    "vatNumber" to "",
                    "address" to country.take(240),
                    "phone" to "",
                    "receiptFooter" to "Thank you for your business!",
                    "printerWidthMm" to 80L,
                    "enableRestaurantModule" to industryProfiles.any { it == "RESTAURANT" || it == "HOSPITALITY" },
                    "enablePharmacyModule" to industryProfiles.any { it == "PHARMACY" || it == "HEALTHCARE" },
                    "taxInclusivePricing" to false,
                    "allowNegativeStock" to false,
                    "profitAlertMaxDiscountPct" to 20L,
                    "profitAlertMinMarginPct" to 10L,
                    "profitAlertCashVarianceMinor" to 500000L,
                    "ownerId" to uid,
                    "memberUids" to listOf(uid),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            val batch = db.batch()
            batch.set(
                bizRef.collection("branches").document(branchId),
                mapOf(
                    "businessId" to businessId,
                    "ownerId" to uid,
                    "memberUids" to listOf(uid),
                    "name" to "Main Branch",
                    "code" to "HQ-01",
                    "address" to country.take(240),
                    "phone" to "",
                    "managerName" to cleanOwner,
                    "isMain" to true,
                    "isActive" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                bizRef.collection("warehouses").document(whId),
                mapOf(
                    "businessId" to businessId,
                    "ownerId" to uid,
                    "memberUids" to listOf(uid),
                    "branchId" to branchId,
                    "name" to "Primary Storefront Warehouse",
                    "location" to "HQ-01",
                    "isDefault" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                bizRef.collection("members").document(sanitizeId(uid)),
                mapOf(
                    "businessId" to businessId,
                    "ownerId" to uid,
                    "memberUids" to listOf(uid),
                    "userId" to uid,
                    "displayName" to cleanOwner,
                    "email" to ownerEmail.take(150),
                    "role" to PosRole.BUSINESS_OWNER.name,
                    "branchId" to branchId,
                    "permissions" to RolePermissionMatrix.defaultPermissionsFor(PosRole.BUSINESS_OWNER).map { it.name },
                    "isActive" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(businessId to branchId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "businesses")
            Result.failure(e)
        }
    }

    // -------------------------------------------------------------------------
    // Engine 02: Save Digital Twin Simulation
    // -------------------------------------------------------------------------
    suspend fun saveSimulation(
        business: Business,
        input: SimulationInput,
        result: SimulationComparisonResult
    ): Result<String> {
        return try {
            val uid = requireUid()
            val simId = newDocId("sim")
            val summary = "Horizon=${input.horizonDays}d | Price=${input.priceChangePct}% | Demand=${input.demandVolumeChangePct}% | Cost=${input.costInflationPct}%"
            db.collection("businesses").document(business.id)
                .collection("simulations").document(simId)
                .set(
                    mapOf(
                        "businessId" to business.id,
                        "ownerId" to business.ownerId,
                        "memberUids" to business.memberUids,
                        "name" to input.name.take(140),
                        "scenarioType" to input.type.name,
                        "horizonDays" to input.horizonDays.toLong(),
                        "parametersSummary" to summary,
                        "baseProjectedNetMinor" to result.baseCase.projectedNetProfitMinor,
                        "bestProjectedNetMinor" to result.bestCase.projectedNetProfitMinor,
                        "worstProjectedNetMinor" to result.worstCase.projectedNetProfitMinor,
                        "status" to "SAVED_ESTIMATE",
                        "createdByUid" to uid,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()

            localDb?.simulationScenarioDao()?.upsert(
                SimulationScenarioEntity(
                    id = simId,
                    businessId = business.id,
                    name = input.name,
                    scenarioType = input.type.name,
                    parametersJson = summary,
                    resultJson = "best=${result.bestCase.projectedNetProfitMinor},base=${result.baseCase.projectedNetProfitMinor},worst=${result.worstCase.projectedNetProfitMinor}",
                    createdByUid = uid
                )
            )
            Result.success(simId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "businesses/${business.id}/simulations")
            Result.failure(e)
        }
    }

    // -------------------------------------------------------------------------
    // Engine 03: Persist & Update Profit Protection Alerts
    // -------------------------------------------------------------------------
    suspend fun syncRiskAlerts(business: Business, evaluated: List<RiskAlert>): Result<Int> {
        return try {
            val uid = requireUid()
            val col = db.collection("businesses").document(business.id).collection("risk_alerts")
            val existingIds = col.resilientAdminGet(uid, platformAdminAllowed, onPermissionFallback = onAdminRulesFallback)
                .documents.map { it.id }.toSet()
            val batch = db.batch()
            var createdCount = 0
            evaluated.filter { !existingIds.contains(sanitizeId(it.id)) }.take(25).forEach { alert ->
                val docId = sanitizeId(alert.id)
                batch.set(
                    col.document(docId),
                    mapOf(
                        "businessId" to business.id,
                        "ownerId" to business.ownerId,
                        "memberUids" to business.memberUids,
                        "branchId" to alert.branchId,
                        "category" to alert.category,
                        "severity" to alert.severity,
                        "title" to alert.title.take(160),
                        "explanation" to alert.explanation.take(400),
                        "evidenceSummary" to alert.evidenceSummary.take(240),
                        "referenceType" to alert.referenceType,
                        "referenceId" to alert.referenceId,
                        "estimatedImpactMinor" to alert.estimatedImpactMinor,
                        "status" to "OPEN",
                        "resolutionNote" to "",
                        "assignedUid" to "",
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                createdCount++
            }
            if (createdCount > 0) batch.commit().await()
            Result.success(createdCount)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "businesses/${business.id}/risk_alerts")
            Result.failure(e)
        }
    }

    suspend fun updateRiskAlertStatus(
        business: Business,
        alertId: String,
        newStatus: String,
        resolutionNote: String
    ): Result<Unit> {
        return try {
            val uid = requireUid()
            db.collection("businesses").document(business.id)
                .collection("risk_alerts").document(alertId)
                .update(
                    mapOf(
                        "status" to newStatus,
                        "resolutionNote" to resolutionNote.take(240),
                        "assignedUid" to uid,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "businesses/${business.id}/risk_alerts/$alertId")
            Result.failure(e)
        }
    }

    suspend fun createQhseEvent(
        business: Business,
        draft: QhseEvent,
        actorName: String,
        actorRole: String
    ): Result<String> {
        val path = "businesses/${business.id}/qhse_events"
        return try {
            val uid = requireUid()
            val cleanTitle = draft.title.trim()
            val cleanDescription = draft.description.trim()
            val dueDate = draft.dueDateIso.trim()
            require(cleanTitle.length in 3..120) { "Title must contain 3-120 characters." }
            require(cleanDescription.length in 5..1200) { "Description must contain 5-1200 characters." }
            require(draft.eventType in setOf("HAZARD", "NEAR_MISS", "INCIDENT", "AUDIT_FINDING")) {
                "Select a valid QHSE event type."
            }
            require(draft.severity in setOf("LOW", "MEDIUM", "HIGH", "CRITICAL")) {
                "Select a valid severity."
            }
            require(draft.branchId.isBlank() || draft.branchId.matches(Regex("^[A-Za-z0-9_-]{1,128}$"))) {
                "Branch ID is invalid."
            }
            require(dueDate.isBlank() || runCatching { java.time.LocalDate.parse(dueDate) }.isSuccess) {
                "Due date must use a valid YYYY-MM-DD date."
            }

            val eventId = newDocId("qhse")
            val bizRef = db.collection("businesses").document(business.id)
            val eventRef = bizRef.collection("qhse_events").document(eventId)
            val auditRef = bizRef.collection("audit_logs").document(newDocId("aud"))
            val cleanActorName = actorName.trim().ifBlank { "Staff" }.take(100)
            val cleanRole = actorRole.trim().take(60)
            val batch = db.batch()
            batch.set(
                eventRef,
                mapOf(
                    "businessId" to business.id,
                    "ownerId" to business.ownerId,
                    "memberUids" to business.memberUids,
                    "branchId" to draft.branchId,
                    "worksiteName" to draft.worksiteName.trim().take(120),
                    "eventType" to draft.eventType,
                    "severity" to draft.severity,
                    "title" to cleanTitle,
                    "description" to cleanDescription,
                    "status" to "OPEN",
                    "correctiveAction" to draft.correctiveAction.trim().take(1000),
                    "dueDateIso" to dueDate,
                    "resolutionNote" to "",
                    "reportedByUid" to uid,
                    "reportedByName" to cleanActorName,
                    "assignedToUid" to "",
                    "assignedToName" to "",
                    "updatedByUid" to uid,
                    "updatedByName" to cleanActorName,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                auditRef,
                qhseAuditMap(
                    business = business,
                    actorUid = uid,
                    actorName = cleanActorName,
                    actorRole = cleanRole,
                    action = "REPORT_QHSE_EVENT",
                    eventId = eventId,
                    details = "${draft.severity} ${draft.eventType}: $cleanTitle",
                    branchId = draft.branchId
                )
            )
            batch.commit().await()
            Result.success(eventId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateQhseEventStatus(
        business: Business,
        event: QhseEvent,
        newStatus: String,
        resolutionNote: String,
        actorName: String,
        actorRole: String
    ): Result<Unit> {
        val path = "businesses/${business.id}/qhse_events/${event.id}"
        return try {
            val uid = requireUid()
            require(event.businessId == business.id && event.id.isNotBlank()) { "QHSE event does not belong to this business." }
            require(
                (event.status == "OPEN" && newStatus == "IN_PROGRESS") ||
                    (event.status == "IN_PROGRESS" && newStatus == "RESOLVED")
            ) { "QHSE action has an invalid status transition." }
            val cleanResolution = resolutionNote.trim().take(500)
            if (newStatus == "RESOLVED") {
                require(cleanResolution.length >= 3) { "Add a resolution note before closing this action." }
            }

            val cleanActorName = actorName.trim().ifBlank { "Staff" }.take(100)
            val cleanRole = actorRole.trim().take(60)
            val assignedUid = if (newStatus == "IN_PROGRESS") uid else event.assignedToUid
            val assignedName = if (newStatus == "IN_PROGRESS") cleanActorName else event.assignedToName
            val bizRef = db.collection("businesses").document(business.id)
            val eventRef = bizRef.collection("qhse_events").document(event.id)
            val auditRef = bizRef.collection("audit_logs").document(newDocId("aud"))
            val batch = db.batch()
            batch.update(
                eventRef,
                mapOf(
                    "status" to newStatus,
                    "assignedToUid" to assignedUid,
                    "assignedToName" to assignedName,
                    "resolutionNote" to cleanResolution,
                    "updatedByUid" to uid,
                    "updatedByName" to cleanActorName,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                auditRef,
                qhseAuditMap(
                    business = business,
                    actorUid = uid,
                    actorName = cleanActorName,
                    actorRole = cleanRole,
                    action = if (newStatus == "RESOLVED") "RESOLVE_QHSE_ACTION" else "START_QHSE_ACTION",
                    eventId = event.id,
                    details = "${event.title.take(120)} → $newStatus",
                    branchId = event.branchId
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    private fun qhseAuditMap(
        business: Business,
        actorUid: String,
        actorName: String,
        actorRole: String,
        action: String,
        eventId: String,
        details: String,
        branchId: String
    ): Map<String, Any> = mapOf(
        "businessId" to business.id,
        "ownerId" to business.ownerId,
        "memberUids" to business.memberUids,
        "actorUid" to actorUid,
        "actorName" to actorName.take(100),
        "actorRole" to actorRole.take(60),
        "action" to action.take(80),
        "entityType" to "QHSE_EVENT",
        "entityId" to eventId.take(128),
        "details" to details.take(500),
        "branchId" to branchId.take(128),
        "createdAt" to FieldValue.serverTimestamp()
    )

    // -------------------------------------------------------------------------
    // Engine 04: Manufacturing BOMs & Production Orders
    // -------------------------------------------------------------------------
    suspend fun saveBom(
        business: Business,
        finishedProduct: Product,
        componentProduct: Product,
        componentQty: Long,
        outputQtyPerBatch: Long,
        notes: String
    ): Result<String> {
        return try {
            requireUid()
            val bomId = newDocId("bom")
            val unitCost = componentQty * componentProduct.purchasePriceMinor
            val compList = listOf(
                mapOf(
                    "productId" to componentProduct.id,
                    "productName" to componentProduct.name,
                    "qtyRequired" to componentQty,
                    "unitCostMinor" to componentProduct.purchasePriceMinor
                )
            )
            db.collection("businesses").document(business.id)
                .collection("boms").document(bomId)
                .set(
                    mapOf(
                        "businessId" to business.id,
                        "ownerId" to business.ownerId,
                        "memberUids" to business.memberUids,
                        "finishedProductId" to finishedProduct.id,
                        "finishedProductName" to finishedProduct.name.take(160),
                        "outputQtyPerBatch" to outputQtyPerBatch.coerceAtLeast(1L),
                        "components" to compList,
                        "unitProductionCostMinor" to (unitCost / outputQtyPerBatch.coerceAtLeast(1L)),
                        "notes" to notes.take(240),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(bomId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "businesses/${business.id}/boms")
            Result.failure(e)
        }
    }

    suspend fun createAndCompleteProductionOrder(
        business: Business,
        bom: ProductionBom,
        branchId: String,
        batches: Long,
        productsById: Map<String, Product>
    ): Result<String> {
        return try {
            val uid = requireUid()
            val bizRef = db.collection("businesses").document(business.id)
            val orderId = newDocId("prod")
            val orderNum = "MFG-${System.currentTimeMillis().toString().takeLast(6)}"
            val plannedUnits = bom.outputQtyPerBatch * batches.coerceAtLeast(1L)
            val estCost = BusinessDnaEngine.computeBomBatchCostMinor(bom, productsById, batches)

            db.runTransaction { tx ->
                val finRef = bizRef.collection("products").document(bom.finishedProductId)
                val finSnap = tx.get(finRef)
                val compReads = bom.components.mapNotNull { comp ->
                    val pid = comp["productId"]?.toString().orEmpty()
                    val qtyNeeded = ((comp["qtyRequired"] as? Number)?.toLong() ?: 1L) * batches
                    if (pid.isBlank()) null else Triple(bizRef.collection("products").document(pid), qtyNeeded, comp["productName"]?.toString() ?: "Material")
                }.map { it to tx.get(it.first) }

                compReads.forEach { (triple, snap) ->
                    val (ref, qtyNeeded, name) = triple
                    if (snap.exists()) {
                        val prev = snap.getLong("stockQty") ?: 0L
                        if (prev < qtyNeeded && !business.allowNegativeStock) {
                            throw IllegalStateException("Insufficient raw material: $name (need $qtyNeeded, have $prev)")
                        }
                        tx.update(ref, mapOf("stockQty" to (prev - qtyNeeded).coerceAtLeast(0L), "updatedAt" to FieldValue.serverTimestamp()))
                    }
                }

                if (finSnap.exists()) {
                    val prevFin = finSnap.getLong("stockQty") ?: 0L
                    tx.update(finRef, mapOf("stockQty" to (prevFin + plannedUnits), "updatedAt" to FieldValue.serverTimestamp()))
                }

                tx.set(
                    bizRef.collection("production_orders").document(orderId),
                    mapOf(
                        "businessId" to business.id,
                        "ownerId" to business.ownerId,
                        "memberUids" to business.memberUids,
                        "orderNumber" to orderNum,
                        "bomId" to bom.id,
                        "finishedProductId" to bom.finishedProductId,
                        "finishedProductName" to bom.finishedProductName,
                        "branchId" to branchId,
                        "plannedQty" to plannedUnits,
                        "producedQty" to plannedUnits,
                        "wasteQty" to 0L,
                        "estimatedCostMinor" to estCost,
                        "status" to "COMPLETED",
                        "createdByUid" to uid,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()
            Result.success(orderNum)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "businesses/${business.id}/production_orders")
            Result.failure(e)
        }
    }

    suspend fun startProductionWorkOrder(
        business: Business,
        bom: ProductionBom,
        branchId: String,
        batches: Long,
        productsById: Map<String, Product>
    ): Result<String> {
        return try {
            val uid = requireUid()
            val bizRef = db.collection("businesses").document(business.id)
            val orderId = newDocId("prod")
            val orderNum = "WIP-${System.currentTimeMillis().toString().takeLast(6)}"
            val safeBatches = batches.coerceAtLeast(1L)
            val plannedUnits = bom.outputQtyPerBatch * safeBatches
            val estCost = BusinessDnaEngine.computeBomBatchCostMinor(bom, productsById, safeBatches)

            db.runTransaction { tx ->
                val compReads = bom.components.mapNotNull { comp ->
                    val pid = comp["productId"]?.toString().orEmpty()
                    val qtyNeeded = ((comp["qtyRequired"] as? Number)?.toLong() ?: 1L) * safeBatches
                    if (pid.isBlank()) null else Triple(bizRef.collection("products").document(pid), qtyNeeded, comp["productName"]?.toString() ?: "Material")
                }.map { it to tx.get(it.first) }

                compReads.forEach { (triple, snap) ->
                    val (ref, qtyNeeded, name) = triple
                    if (snap.exists()) {
                        val prev = snap.getLong("stockQty") ?: 0L
                        if (prev < qtyNeeded && !business.allowNegativeStock) {
                            throw IllegalStateException("Insufficient raw material: $name (need $qtyNeeded, have $prev)")
                        }
                        tx.update(ref, mapOf("stockQty" to (prev - qtyNeeded).coerceAtLeast(0L), "updatedAt" to FieldValue.serverTimestamp()))
                    }
                }

                tx.set(
                    bizRef.collection("production_orders").document(orderId),
                    mapOf(
                        "businessId" to business.id,
                        "ownerId" to business.ownerId,
                        "memberUids" to business.memberUids,
                        "orderNumber" to orderNum,
                        "bomId" to bom.id,
                        "finishedProductId" to bom.finishedProductId,
                        "finishedProductName" to bom.finishedProductName,
                        "branchId" to branchId,
                        "plannedQty" to plannedUnits,
                        "producedQty" to 0L,
                        "wasteQty" to 0L,
                        "estimatedCostMinor" to estCost,
                        "status" to "IN_PROGRESS",
                        "createdByUid" to uid,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()
            Result.success(orderNum)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "businesses/${business.id}/production_orders")
            Result.failure(e)
        }
    }

    suspend fun completeProductionWorkOrder(
        business: Business,
        order: ProductionOrder,
        producedQty: Long,
        wasteQty: Long
    ): Result<Unit> {
        return try {
            requireUid()
            require(producedQty >= 0L && wasteQty >= 0L && (producedQty + wasteQty) > 0L) {
                "Enter produced or waste quantity greater than zero."
            }
            val bizRef = db.collection("businesses").document(business.id)
            val orderRef = bizRef.collection("production_orders").document(order.id)
            val finRef = bizRef.collection("products").document(order.finishedProductId)

            db.runTransaction { tx ->
                val ordSnap = tx.get(orderRef)
                val currentStatus = ordSnap.getString("status") ?: order.status
                require(currentStatus == "IN_PROGRESS" || currentStatus == "PLANNED") {
                    "Order ${order.orderNumber} is already $currentStatus"
                }
                val finSnap = tx.get(finRef)
                if (finSnap.exists() && producedQty > 0L) {
                    val prevFin = finSnap.getLong("stockQty") ?: 0L
                    tx.update(
                        finRef,
                        mapOf(
                            "stockQty" to (prevFin + producedQty),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                tx.update(
                    orderRef,
                    mapOf(
                        "producedQty" to producedQty,
                        "wasteQty" to wasteQty,
                        "status" to "COMPLETED",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "businesses/${business.id}/production_orders/${order.id}")
            Result.failure(e)
        }
    }

    // -------------------------------------------------------------------------
    // Engine 06: Issue Digital Warranty Certificate
    // -------------------------------------------------------------------------
    suspend fun issueWarrantyRecord(
        business: Business,
        product: Product,
        receiptNumber: String,
        saleId: String,
        customerName: String,
        serialNumber: String,
        warrantyMonths: Long,
        expiryIso: String
    ): Result<String> {
        return try {
            requireUid()
            val warId = newDocId("war")
            val upi = CommerceIdentityEngine.generateUpiCode("WAR", business.id, warId)
            val hash = CommerceIdentityEngine.sha256Hex("${business.id}|$upi|${product.id}|$serialNumber|$receiptNumber")
            db.collection("businesses").document(business.id)
                .collection("warranty_records").document(warId)
                .set(
                    mapOf(
                        "businessId" to business.id,
                        "ownerId" to business.ownerId,
                        "memberUids" to business.memberUids,
                        "upiCode" to upi,
                        "saleId" to saleId,
                        "receiptNumber" to receiptNumber,
                        "productId" to product.id,
                        "productName" to product.name.take(160),
                        "serialNumber" to serialNumber.take(80),
                        "customerName" to customerName.ifBlank { "Retail Customer" }.take(120),
                        "warrantyMonths" to warrantyMonths.coerceIn(1L, 240L),
                        "expiryIso" to expiryIso,
                        "verificationHash" to hash,
                        "status" to "ACTIVE",
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(upi)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "businesses/${business.id}/warranty_records")
            Result.failure(e)
        }
    }

    // -------------------------------------------------------------------------
    // Engine 08: Business Command Center Channels & Messages
    // -------------------------------------------------------------------------
    suspend fun ensureDefaultChannels(business: Business, branchId: String): Result<Unit> {
        return try {
            requireUid()
            val col = db.collection("businesses").document(business.id).collection("conversations")
            val existing = col.memberScopedQuery(auth.currentUser?.uid.orEmpty(), platformAdmin = false).get().await()
            val existingIds = existing.documents.map { it.id }.toSet()
            val defaults = listOf(
                Triple("ch_general", "General Operations", "GROUP"),
                Triple("ch_alerts", "Operational Alerts & Audits", "ALERTS"),
                Triple("ch_branch", "Branch Floor Dispatch", "BRANCH")
            ).filterNot { it.first in existingIds }
            if (defaults.isEmpty()) return Result.success(Unit)
            val batch = db.batch()
            defaults.forEach { (id, name, type) ->
                batch.set(
                    col.document(id),
                    mapOf(
                        "businessId" to business.id,
                        "ownerId" to business.ownerId,
                        "memberUids" to business.memberUids,
                        "name" to name,
                        "channelType" to type,
                        "branchId" to branchId,
                        "topic" to "Tenant workspace coordination & @PosBot links",
                        "pinnedMessagePreview" to "",
                        "lastMessagePreview" to "Channel initialized",
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun createChannel(
        business: Business,
        name: String,
        channelType: String,
        branchId: String,
        topic: String,
        directMemberUid: String? = null
    ): Result<String> {
        return try {
            val creatorUid = requireUid()
            require(channelType in setOf("DM", "GROUP", "BRANCH", "CHANNEL", "ALERTS")) { "Unsupported conversation type." }
            val conversationMembers = if (channelType == "DM") {
                val peerUid = directMemberUid?.trim().orEmpty()
                val businessMemberUids = (business.memberUids + business.ownerId).filter(String::isNotBlank).toSet()
                require(peerUid.isNotBlank() && peerUid != creatorUid) { "Choose another active teammate for a direct message." }
                require(creatorUid in businessMemberUids && peerUid in businessMemberUids) { "Direct messages are limited to this business's active members." }
                listOf(creatorUid, peerUid).sorted()
            } else {
                business.memberUids.filter(String::isNotBlank).distinct().sorted()
            }
            val chId = if (channelType == "DM") {
                "dm_${CommerceIdentityEngine.sha256Hex("${business.id}|${conversationMembers.joinToString("|")}")}"
            } else {
                newDocId("ch")
            }
            val channelRef = db.collection("businesses").document(business.id)
                .collection("conversations").document(chId)
            val channelData = mapOf(
                "businessId" to business.id,
                "ownerId" to business.ownerId,
                "memberUids" to conversationMembers,
                "name" to name.take(100),
                "channelType" to channelType,
                "branchId" to branchId,
                "topic" to topic.take(180),
                "pinnedMessagePreview" to "",
                "lastMessagePreview" to "",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (channelType == "DM") {
                db.runTransaction { transaction ->
                    val existing = transaction.get(channelRef)
                    if (existing.exists()) {
                        val existingMembers = (existing.get("memberUids") as? List<*>)
                            ?.filterIsInstance<String>()
                            ?.toSet()
                            .orEmpty()
                        require(existing.getString("channelType") == "DM" && existingMembers == conversationMembers.toSet()) {
                            "A direct-message conversation already exists with incompatible participants."
                        }
                    } else {
                        transaction.set(channelRef, channelData)
                    }
                    chId
                }.await()
            } else {
                channelRef.set(channelData).await()
            }
            Result.success(chId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "businesses/${business.id}/conversations")
            Result.failure(e)
        }
    }

    suspend fun sendTeamMessage(
        business: Business,
        conversationId: String,
        senderName: String,
        senderRole: String,
        body: String,
        replyToId: String = "",
        replyPreview: String = "",
        linkedEntityType: String = "",
        linkedEntityId: String = "",
        isBotResponse: Boolean = false,
        conversationType: String = "GROUP",
        conversationMemberUids: List<String>? = null
    ): Result<String> {
        return try {
            val uid = requireUid()
            val messageMemberUids = (conversationMemberUids?.takeIf { it.isNotEmpty() } ?: business.memberUids)
                .filter(String::isNotBlank)
                .distinct()
                .sorted()
            require(uid in messageMemberUids) { "You are not a participant in this conversation." }
            require(conversationType in setOf("DM", "GROUP", "BRANCH", "CHANNEL", "ALERTS")) { "Unsupported conversation type." }
            val msgId = newDocId("msg")
            val bizRef = db.collection("businesses").document(business.id)
            val batch = db.batch()
            batch.set(
                bizRef.collection("team_messages").document(msgId),
                mapOf(
                    "businessId" to business.id,
                    "ownerId" to business.ownerId,
                    "memberUids" to messageMemberUids,
                    "conversationId" to conversationId,
                    "conversationType" to conversationType,
                    "senderUid" to uid,
                    "senderName" to senderName.take(100),
                    "senderRole" to senderRole.take(60),
                    "body" to body.take(1000),
                    "replyToId" to replyToId,
                    "replyPreview" to replyPreview.take(120),
                    "linkedEntityType" to linkedEntityType,
                    "linkedEntityId" to linkedEntityId,
                    "reactionsSummary" to "",
                    "isPinned" to false,
                    "isBotResponse" to isBotResponse,
                    "readByUids" to listOf(uid),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                bizRef.collection("conversations").document(conversationId),
                mapOf(
                    "lastMessagePreview" to body.take(90),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(msgId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "businesses/${business.id}/team_messages")
            Result.failure(e)
        }
    }

    suspend fun setConversationMuted(businessId: String, conversationId: String, muted: Boolean): Result<Unit> {
        return try {
            val uid = requireUid()
            require(businessId.isNotBlank() && conversationId.isNotBlank()) { "A business and conversation are required." }
            val preferenceKey = "$businessId|$conversationId"
            val preferenceId = "mute_${CommerceIdentityEngine.sha256Hex(preferenceKey)}"
            db.collection("users").document(uid)
                .collection("conversation_preferences").document(preferenceId)
                .set(
                    mapOf(
                        "userId" to uid,
                        "businessId" to businessId,
                        "conversationId" to conversationId,
                        "isMuted" to muted,
                        "updatedAt" to FieldValue.serverTimestamp()
                    ),
                    SetOptions.merge()
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/conversation_preferences")
            Result.failure(e)
        }
    }

    suspend fun toggleMessageReactionOrPin(
        businessId: String,
        message: TeamMessage,
        newReaction: String? = null,
        togglePin: Boolean = false
    ): Result<Unit> {
        return try {
            requireUid()
            val updates = mutableMapOf<String, Any>()
            if (newReaction != null) {
                updates["reactionsSummary"] = newReaction.take(60)
            }
            if (togglePin) {
                updates["isPinned"] = !message.isPinned
            }
            if (updates.isNotEmpty()) {
                db.collection("businesses").document(businessId)
                    .collection("team_messages").document(message.id)
                    .update(updates).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun setConversationMuted(businessId: String, conversationId: String, muted: Boolean): Result<Unit> {
        return try {
            val uid = requireUid()
            require(businessId.isNotBlank() && conversationId.isNotBlank()) {
                "A business and conversation are required."
            }
            val preferenceId = "mute_${CommerceIdentityEngine.sha256Hex("$businessId|$conversationId")}"
            db.collection("users").document(uid)
                .collection("conversation_preferences").document(preferenceId)
                .set(
                    mapOf(
                        "userId" to uid,
                        "businessId" to businessId,
                        "conversationId" to conversationId,
                        "isMuted" to muted,
                        "updatedAt" to FieldValue.serverTimestamp()
                    ),
                    SetOptions.merge()
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/conversation_preferences")
            Result.failure(e)
        }
    }

    suspend fun markTeamMessagesRead(businessId: String, messageIds: List<String>): Result<Int> {
        return try {
            val uid = requireUid()
            val validIds = messageIds.filter { it.isNotBlank() }.distinct()
            var updatedCount = 0
            for (chunk in validIds.chunked(450)) {
                val batch = db.batch()
                chunk.forEach { messageId ->
                    batch.update(
                        db.collection("businesses").document(businessId)
                            .collection("team_messages").document(messageId),
                        "readByUids",
                        FieldValue.arrayUnion(uid)
                    )
                }
                batch.commit().await()
                updatedCount += chunk.size
            }
            Result.success(updatedCount)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "businesses/$businessId/team_messages")
            Result.failure(e)
        }
    }

    // -------------------------------------------------------------------------
    // Engine 09: Save Business Health Snapshot
    // -------------------------------------------------------------------------
    suspend fun saveHealthSnapshot(business: Business, eval: BusinessHealthEvaluation): Result<String> {
        return try {
            val uid = requireUid()
            val snapId = newDocId("hlth")
            val summaryDims = eval.dimensions.joinToString("; ") { "${it.key}=${it.score ?: -1}" }
            db.collection("businesses").document(business.id)
                .collection("health_snapshots").document(snapId)
                .set(
                    mapOf(
                        "businessId" to business.id,
                        "ownerId" to business.ownerId,
                        "memberUids" to business.memberUids,
                        "overallScore" to (eval.overallScore ?: 0).toLong(),
                        "confidencePct" to eval.confidencePct.toLong(),
                        "gradeLabel" to eval.gradeLabel.take(80),
                        "summary" to eval.disclaimer,
                        "dimensionScoresSummary" to summaryDims.take(360),
                        "createdByUid" to uid,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(snapId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "businesses/${business.id}/health_snapshots")
            Result.failure(e)
        }
    }

    // -------------------------------------------------------------------------
    // Engine 10: Marketplace Integration Connections
    // -------------------------------------------------------------------------
    suspend fun saveIntegrationConnection(
        business: Business,
        spec: MarketplaceAppSpec,
        webhookUrl: String,
        maskedApiKey: String,
        status: String,
        lastTestResult: String
    ): Result<String> {
        return try {
            val uid = requireUid()
            val docId = sanitizeId("int_${spec.appKey}")
            val ref = db.collection("businesses").document(business.id)
                .collection("integration_connections").document(docId)
            val exists = ref.get().await().exists()
            if (exists) {
                ref.update(
                    mapOf(
                        "status" to status,
                        "webhookUrl" to webhookUrl.take(240),
                        "maskedApiKey" to maskedApiKey.take(64),
                        "lastTestResult" to lastTestResult.take(240),
                        "scopesSummary" to spec.requiredScopes.joinToString(", "),
                        "updatedByUid" to uid,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                ref.set(
                    mapOf(
                        "businessId" to business.id,
                        "ownerId" to business.ownerId,
                        "memberUids" to business.memberUids,
                        "appKey" to spec.appKey,
                        "appName" to spec.name,
                        "category" to spec.category,
                        "status" to status,
                        "webhookUrl" to webhookUrl.take(240),
                        "maskedApiKey" to maskedApiKey.take(64),
                        "lastTestResult" to lastTestResult.take(240),
                        "scopesSummary" to spec.requiredScopes.joinToString(", "),
                        "updatedByUid" to uid,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(docId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "businesses/${business.id}/integration_connections")
            Result.failure(e)
        }
    }
}
