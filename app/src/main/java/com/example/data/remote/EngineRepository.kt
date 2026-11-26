package com.example.data.remote

import com.example.data.local.PosDatabase
import com.example.data.local.SimulationScenarioEntity
import com.example.domain.engines.BusinessDnaEngine
import com.example.domain.engines.CommerceIdentityEngine
import com.example.domain.model.Business
import com.example.domain.model.BusinessHealthEvaluation
import com.example.domain.model.BusinessHealthSnapshot
import com.example.domain.model.ConversationChannel
import com.example.domain.model.IntegrationConnection
import com.example.domain.model.MarketplaceAppSpec
import com.example.domain.model.PosRole
import com.example.domain.model.Product
import com.example.domain.model.ProductionBom
import com.example.domain.model.ProductionOrder
import com.example.domain.model.RiskAlert
import com.example.domain.model.RolePermissionMatrix
import com.example.domain.model.SimulationComparisonResult
import com.example.domain.model.SimulationInput
import com.example.domain.model.SimulationScenarioRecord
import com.example.domain.model.TeamMessage
import com.example.domain.model.WarrantyRecord
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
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
    private val auth: FirebaseAuth
) {
    private fun requireUid(): String =
        auth.currentUser?.uid ?: throw IllegalStateException("Authentication required.")

    private val platformAdminAllowed: Boolean
        get() = auth.isVerifiedPlatformAdmin()

    private fun newDocId(prefix: String): String =
        "${prefix}_${UUID.randomUUID().toString().replace("-", "").take(16)}"

    private fun sanitizeId(raw: String): String =
        raw.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(120).ifBlank { UUID.randomUUID().toString() }

    private fun <T> safeFlow(path: String, block: () -> Flow<List<T>>): Flow<List<T>> = flow {
        val uid = requireUid()
        emitAll(
            block().catch { error ->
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
        val uid = requireUid()
        val path = "businesses/$businessId/risk_alerts"
        return safeFlow(path) {
            db.collection("businesses").document(businessId).collection("risk_alerts")
                .memberScopedQuery(uid, platformAdminAllowed)
                .snapshots()
                .map { it.toObjects(RiskAlert::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
        }
    }

    fun observeSimulations(businessId: String): Flow<List<SimulationScenarioRecord>> {
        val uid = requireUid()
        val path = "businesses/$businessId/simulations"
        return safeFlow(path) {
            db.collection("businesses").document(businessId).collection("simulations")
                .memberScopedQuery(uid, platformAdminAllowed)
                .snapshots()
                .map { it.toObjects(SimulationScenarioRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
        }
    }

    fun observeBoms(businessId: String): Flow<List<ProductionBom>> {
        val uid = requireUid()
        val path = "businesses/$businessId/boms"
        return safeFlow(path) {
            db.collection("businesses").document(businessId).collection("boms")
                .memberScopedQuery(uid, platformAdminAllowed)
                .snapshots()
                .map { it.toObjects(ProductionBom::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
        }
    }

    fun observeProductionOrders(businessId: String): Flow<List<ProductionOrder>> {
        val uid = requireUid()
        val path = "businesses/$businessId/production_orders"
        return safeFlow(path) {
            db.collection("businesses").document(businessId).collection("production_orders")
                .memberScopedQuery(uid, platformAdminAllowed)
                .snapshots()
                .map { it.toObjects(ProductionOrder::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
        }
    }

    fun observeWarranties(businessId: String): Flow<List<WarrantyRecord>> {
        val uid = requireUid()
        val path = "businesses/$businessId/warranty_records"
        return safeFlow(path) {
            db.collection("businesses").document(businessId).collection("warranty_records")
                .memberScopedQuery(uid, platformAdminAllowed)
                .snapshots()
                .map { it.toObjects(WarrantyRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
        }
    }

    fun observeConversations(businessId: String): Flow<List<ConversationChannel>> {
        val uid = requireUid()
        val path = "businesses/$businessId/conversations"
        return safeFlow(path) {
            db.collection("businesses").document(businessId).collection("conversations")
                .memberScopedQuery(uid, platformAdminAllowed)
                .snapshots()
                .map { it.toObjects(ConversationChannel::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
        }
    }

    fun observeTeamMessages(businessId: String): Flow<List<TeamMessage>> {
        val uid = requireUid()
        val path = "businesses/$businessId/team_messages"
        return safeFlow(path) {
            db.collection("businesses").document(businessId).collection("team_messages")
                .memberScopedQuery(uid, platformAdminAllowed)
                .snapshots()
                .map { snap ->
                    snap.toObjects(TeamMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.createdAt?.toDate()?.time ?: 0L }
                }
        }
    }

    fun observeHealthSnapshots(businessId: String): Flow<List<BusinessHealthSnapshot>> {
        val uid = requireUid()
        val path = "businesses/$businessId/health_snapshots"
        return safeFlow(path) {
            db.collection("businesses").document(businessId).collection("health_snapshots")
                .memberScopedQuery(uid, platformAdminAllowed)
                .snapshots()
                .map { it.toObjects(BusinessHealthSnapshot::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
        }
    }

    fun observeIntegrationConnections(businessId: String): Flow<List<IntegrationConnection>> {
        val uid = requireUid()
        val path = "businesses/$businessId/integration_connections"
        return safeFlow(path) {
            db.collection("businesses").document(businessId).collection("integration_connections")
                .memberScopedQuery(uid, platformAdminAllowed)
                .snapshots()
                .map { it.toObjects(IntegrationConnection::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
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
            requireUid()
            val col = db.collection("businesses").document(business.id).collection("risk_alerts")
            val existingIds = col.memberScopedQuery(auth.currentUser?.uid.orEmpty(), platformAdminAllowed)
                .get().await().documents.map { it.id }.toSet()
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
            val existing = col.memberScopedQuery(auth.currentUser?.uid.orEmpty(), platformAdminAllowed).get().await()
            if (!existing.isEmpty) return Result.success(Unit)
            val defaults = listOf(
                Triple("ch_general", "General Operations", "GROUP"),
                Triple("ch_alerts", "Operational Alerts & Audits", "ALERTS"),
                Triple("ch_branch", "Branch Floor Dispatch", "BRANCH")
            )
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

    suspend fun createChannel(business: Business, name: String, channelType: String, branchId: String, topic: String): Result<String> {
        return try {
            requireUid()
            val chId = newDocId("ch")
            db.collection("businesses").document(business.id)
                .collection("conversations").document(chId)
                .set(
                    mapOf(
                        "businessId" to business.id,
                        "ownerId" to business.ownerId,
                        "memberUids" to business.memberUids,
                        "name" to name.take(100),
                        "channelType" to channelType,
                        "branchId" to branchId,
                        "topic" to topic.take(180),
                        "pinnedMessagePreview" to "",
                        "lastMessagePreview" to "",
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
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
        isBotResponse: Boolean = false
    ): Result<String> {
        return try {
            val uid = requireUid()
            val msgId = newDocId("msg")
            val bizRef = db.collection("businesses").document(business.id)
            val batch = db.batch()
            batch.set(
                bizRef.collection("team_messages").document(msgId),
                mapOf(
                    "businessId" to business.id,
                    "ownerId" to business.ownerId,
                    "memberUids" to business.memberUids,
                    "conversationId" to conversationId,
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
