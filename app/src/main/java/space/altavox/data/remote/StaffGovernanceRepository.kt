package space.altavox.data.remote

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import space.altavox.domain.model.Business
import space.altavox.domain.model.BusinessInvitation
import space.altavox.domain.model.CustomRoleTemplate
import space.altavox.domain.model.PosPermission
import space.altavox.domain.model.PosRole
import space.altavox.domain.model.RegisteredDevice
import java.security.MessageDigest
import java.util.UUID

/**
 * Staff email invitations, custom RBAC role templates, and terminal device governance.
 */
class StaffGovernanceRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth,
    private val onAdminRulesFallback: () -> Unit = {}
) {
    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

    private val platformAdminAllowed: Boolean
        get() = PlatformAdminSession.isPlatformAdminFor(auth.currentUser?.uid)

    private fun sanitizeId(raw: String): String =
        raw.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(120).ifBlank { UUID.randomUUID().toString() }

    private fun newDocId(prefix: String): String =
        "${prefix}_${UUID.randomUUID().toString().replace("-", "").take(12)}"

    private fun sha256Hex(raw: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(raw.toByteArray(Charsets.UTF_8))
            .joinToString("") { b -> "%02x".format(b.toInt() and 0xff) }

    private fun allowedStaffRoleName(role: PosRole): String {
        require(
            role != PosRole.BUSINESS_OWNER &&
                role != PosRole.ORGANIZATION_OWNER &&
                role != PosRole.PLATFORM_SUPER_ADMIN
        ) {
            "Role ${role.label} cannot be assigned via template or invitation."
        }
        return role.name
    }

    private fun auditMap(
        business: Business,
        actorUid: String,
        actorName: String,
        actorRole: String,
        action: String,
        entityType: String,
        entityId: String,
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
        "entityType" to entityType.take(60),
        "entityId" to entityId.take(128),
        "details" to details.take(500),
        "branchId" to branchId.take(128),
        "createdAt" to FieldValue.serverTimestamp()
    )

    fun observeBusinessInvitations(businessId: String): Flow<List<BusinessInvitation>> = flow {
        val uid = requireUserId()
        db.collection("businesses").document(businessId).collection("invitations")
            .resilientAdminSnapshotsFlow(uid, platformAdminAllowed, onPermissionFallback = onAdminRulesFallback) { snap ->
                snap.toObjects(BusinessInvitation::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.updatedAt?.seconds ?: it.createdAt?.seconds ?: 0L }
            }
            .catch { error ->
                if (error is CancellationException) throw error
                if (error.isFirestorePermissionDenied()) emit(emptyList()) else throw error
            }
            .collect { emit(it) }
    }

    fun observeIncomingInvitations(userEmail: String): Flow<List<BusinessInvitation>> {
        val normalized = userEmail.trim().lowercase()
        if (normalized.isBlank() || !normalized.contains("@")) return flowOf(emptyList())
        val emailHash = sha256Hex(normalized)
        return db.collection("user_invitations").document(emailHash).collection("items")
            .whereEqualTo("inviteeEmail", normalized)
            .snapshots()
            .map { snap ->
                snap.toObjects(BusinessInvitation::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.updatedAt?.seconds ?: it.createdAt?.seconds ?: 0L }
            }
            .catch { error ->
                if (error is CancellationException) throw error
                if (error.isFirestorePermissionDenied()) emit(emptyList()) else throw error
            }
    }

    suspend fun sendStaffInvitation(
        business: Business,
        inviteeEmail: String,
        inviteeName: String,
        role: PosRole,
        branchId: String,
        permissions: List<String>,
        inviterName: String
    ): Result<String> {
        return try {
            val uid = requireUserId()
            val cleanEmail = inviteeEmail.trim().lowercase()
            require(cleanEmail.length in 3..160 && cleanEmail.contains("@")) {
                "Enter a valid staff email address."
            }
            val roleName = allowedStaffRoleName(role)
            val cleanPermissions = permissions.distinct().take(30)
            val isOwner = business.ownerId == uid
            if (!isOwner) {
                require(role != PosRole.ADMIN) {
                    "Only the workspace owner can invite Admins."
                }
                require(
                    PosPermission.MANAGE_EMPLOYEES.name !in cleanPermissions &&
                        PosPermission.MANAGE_SETTINGS.name !in cleanPermissions
                ) {
                    "Only the workspace owner can grant Employee or Settings management permissions."
                }
            }

            val emailHash = sha256Hex(cleanEmail)
            val inviteId = "inv_${emailHash.take(24)}"
            val bizRef = db.collection("businesses").document(business.id)
            val bizInvRef = bizRef.collection("invitations").document(inviteId)
            val inboxInvRef = db.collection("user_invitations").document(emailHash)
                .collection("items").document(inviteId)

            val existingSnap = runCatching { bizInvRef.get().await() }.getOrNull()
            if (existingSnap != null && existingSnap.exists()) {
                val existingStatus = existingSnap.getString("status").orEmpty()
                if (existingStatus == "PENDING") {
                    return Result.failure(IllegalStateException("A pending invitation already exists for $cleanEmail."))
                }
            }

            val cleanInviteeName = inviteeName.trim().take(100)
            val cleanInviterName = inviterName.trim().ifBlank { "Workspace Admin" }.take(100)
            val batch = db.batch()
            if (existingSnap != null && existingSnap.exists()) {
                val updateFields = mapOf(
                    "businessName" to business.name.take(120),
                    "inviteeName" to cleanInviteeName,
                    "role" to roleName,
                    "branchId" to branchId.take(128),
                    "permissions" to cleanPermissions,
                    "status" to "PENDING",
                    "invitedByUid" to uid,
                    "invitedByName" to cleanInviterName,
                    "acceptedByUid" to "",
                    "memberUids" to business.memberUids,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                batch.update(bizInvRef, updateFields)
                batch.update(
                    inboxInvRef,
                    mapOf(
                        "businessName" to business.name.take(120),
                        "inviteeName" to cleanInviteeName,
                        "role" to roleName,
                        "branchId" to branchId.take(128),
                        "permissions" to cleanPermissions,
                        "status" to "PENDING",
                        "invitedByUid" to uid,
                        "invitedByName" to cleanInviterName,
                        "acceptedByUid" to "",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                val payload = mapOf(
                    "businessId" to business.id,
                    "businessName" to business.name.take(120),
                    "ownerId" to business.ownerId,
                    "memberUids" to business.memberUids,
                    "inviteeEmail" to cleanEmail,
                    "inviteeEmailHash" to emailHash,
                    "inviteeName" to cleanInviteeName,
                    "role" to roleName,
                    "branchId" to branchId.take(128),
                    "permissions" to cleanPermissions,
                    "status" to "PENDING",
                    "invitedByUid" to uid,
                    "invitedByName" to cleanInviterName,
                    "acceptedByUid" to "",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                batch.set(bizInvRef, payload)
                batch.set(inboxInvRef, payload)
            }

            val actorRole = if (isOwner) PosRole.BUSINESS_OWNER.name else PosRole.ADMIN.name
            batch.set(
                bizRef.collection("audit_logs").document(newDocId("aud")),
                auditMap(
                    business = business,
                    actorUid = uid,
                    actorName = cleanInviterName,
                    actorRole = actorRole,
                    action = "SEND_STAFF_INVITE",
                    entityType = "INVITATION",
                    entityId = inviteId,
                    details = "Invited $cleanEmail as ${role.label}",
                    branchId = branchId
                )
            )
            batch.commit().await()
            Result.success(inviteId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "businesses/${business.id}/invitations")
            Result.failure(e)
        }
    }

    suspend fun revokeInvitation(business: Business, invite: BusinessInvitation): Result<Unit> {
        return try {
            val uid = requireUserId()
            val cleanId = sanitizeId(invite.id)
            val emailHash = invite.inviteeEmailHash.ifBlank { sha256Hex(invite.inviteeEmail.trim().lowercase()) }
            val bizRef = db.collection("businesses").document(business.id)
            val batch = db.batch()
            batch.update(
                bizRef.collection("invitations").document(cleanId),
                mapOf("status" to "REVOKED", "updatedAt" to FieldValue.serverTimestamp())
            )
            batch.update(
                db.collection("user_invitations").document(emailHash).collection("items").document(cleanId),
                mapOf("status" to "REVOKED", "updatedAt" to FieldValue.serverTimestamp())
            )
            val actorRole = if (business.ownerId == uid) PosRole.BUSINESS_OWNER.name else PosRole.ADMIN.name
            batch.set(
                bizRef.collection("audit_logs").document(newDocId("aud")),
                auditMap(
                    business = business,
                    actorUid = uid,
                    actorName = auth.currentUser?.displayName ?: "Admin",
                    actorRole = actorRole,
                    action = "REVOKE_STAFF_INVITE",
                    entityType = "INVITATION",
                    entityId = cleanId,
                    details = "Revoked invitation for ${invite.inviteeEmail}",
                    branchId = invite.branchId
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "businesses/${business.id}/invitations/${invite.id}")
            Result.failure(e)
        }
    }

    suspend fun declineInvitation(invite: BusinessInvitation): Result<Unit> {
        return try {
            requireUserId()
            val cleanId = sanitizeId(invite.id)
            val emailHash = invite.inviteeEmailHash.ifBlank { sha256Hex(invite.inviteeEmail.trim().lowercase()) }
            val batch = db.batch()
            batch.update(
                db.collection("businesses").document(invite.businessId).collection("invitations").document(cleanId),
                mapOf("status" to "DECLINED", "updatedAt" to FieldValue.serverTimestamp())
            )
            batch.update(
                db.collection("user_invitations").document(emailHash).collection("items").document(cleanId),
                mapOf("status" to "DECLINED", "updatedAt" to FieldValue.serverTimestamp())
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "user_invitations/${invite.id}")
            Result.failure(e)
        }
    }

    suspend fun acceptInvitation(
        invite: BusinessInvitation,
        displayName: String,
        userEmail: String
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            val cleanEmail = userEmail.trim().lowercase()
            require(cleanEmail == invite.inviteeEmail.trim().lowercase()) {
                "Signed-in email does not match invitation recipient."
            }
            val cleanId = sanitizeId(invite.id)
            val cleanMemberId = sanitizeId(uid)
            val emailHash = invite.inviteeEmailHash.ifBlank { sha256Hex(cleanEmail) }
            val bizRef = db.collection("businesses").document(invite.businessId)
            val memberUidsForDoc = (invite.memberUids + invite.ownerId + uid).filter { it.isNotBlank() }.distinct()
            val cleanDisplayName = displayName.trim()
                .ifBlank { invite.inviteeName.trim() }
                .ifBlank { cleanEmail.substringBefore("@") }
                .take(100)

            val batch = db.batch()
            batch.update(
                bizRef.collection("invitations").document(cleanId),
                mapOf(
                    "status" to "ACCEPTED",
                    "acceptedByUid" to uid,
                    "memberUids" to FieldValue.arrayUnion(uid),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                db.collection("user_invitations").document(emailHash).collection("items").document(cleanId),
                mapOf(
                    "status" to "ACCEPTED",
                    "acceptedByUid" to uid,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                bizRef,
                mapOf(
                    "memberUids" to FieldValue.arrayUnion(uid),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                bizRef.collection("members").document(cleanMemberId),
                mapOf(
                    "businessId" to invite.businessId,
                    "ownerId" to invite.ownerId,
                    "memberUids" to memberUidsForDoc,
                    "userId" to uid,
                    "displayName" to cleanDisplayName,
                    "email" to cleanEmail.take(150),
                    "role" to invite.role,
                    "branchId" to invite.branchId,
                    "permissions" to invite.permissions,
                    "acceptedInviteId" to cleanId,
                    "isActive" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                db.collection("users").document(uid).collection("business_discovery").document(invite.businessId),
                mapOf("businessId" to invite.businessId)
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "businesses/${invite.businessId}/invitations/${invite.id}")
            Result.failure(e)
        }
    }

    fun observeRoleTemplates(businessId: String): Flow<List<CustomRoleTemplate>> = flow {
        val uid = requireUserId()
        db.collection("businesses").document(businessId).collection("role_templates")
            .resilientAdminSnapshotsFlow(uid, platformAdminAllowed, onPermissionFallback = onAdminRulesFallback) { snap ->
                snap.toObjects(CustomRoleTemplate::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedBy { it.name.lowercase() }
            }
            .catch { error ->
                if (error is CancellationException) throw error
                if (error.isFirestorePermissionDenied()) emit(emptyList()) else throw error
            }
            .collect { emit(it) }
    }

    suspend fun saveRoleTemplate(
        business: Business,
        templateId: String,
        name: String,
        description: String,
        baseRole: PosRole,
        permissions: List<String>
    ): Result<String> {
        return try {
            val uid = requireUserId()
            val cleanName = name.trim().take(80)
            require(cleanName.length >= 2) { "Template name must be at least 2 characters." }
            val roleName = allowedStaffRoleName(baseRole)
            val cleanPerms = permissions.distinct().take(30)
            val isOwner = business.ownerId == uid
            if (!isOwner) {
                require(baseRole != PosRole.ADMIN) {
                    "Only the workspace owner can create Admin templates."
                }
                require(
                    PosPermission.MANAGE_EMPLOYEES.name !in cleanPerms &&
                        PosPermission.MANAGE_SETTINGS.name !in cleanPerms
                ) {
                    "Only the workspace owner can include Employee or Settings permissions in a template."
                }
            }

            val cleanDesc = description.trim().take(240)
            val bizRef = db.collection("businesses").document(business.id)
            val isCreate = templateId.isBlank()
            val cleanId = if (isCreate) newDocId("tpl") else sanitizeId(templateId)
            val tplRef = bizRef.collection("role_templates").document(cleanId)
            val batch = db.batch()
            if (isCreate) {
                batch.set(
                    tplRef,
                    mapOf(
                        "businessId" to business.id,
                        "ownerId" to business.ownerId,
                        "memberUids" to business.memberUids,
                        "name" to cleanName,
                        "description" to cleanDesc,
                        "baseRole" to roleName,
                        "permissions" to cleanPerms,
                        "createdByUid" to uid,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                batch.update(
                    tplRef,
                    mapOf(
                        "name" to cleanName,
                        "description" to cleanDesc,
                        "baseRole" to roleName,
                        "permissions" to cleanPerms,
                        "memberUids" to business.memberUids,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            val actorRole = if (isOwner) PosRole.BUSINESS_OWNER.name else PosRole.ADMIN.name
            batch.set(
                bizRef.collection("audit_logs").document(newDocId("aud")),
                auditMap(
                    business = business,
                    actorUid = uid,
                    actorName = auth.currentUser?.displayName ?: "Admin",
                    actorRole = actorRole,
                    action = "SAVE_ROLE_TEMPLATE",
                    entityType = "ROLE_TEMPLATE",
                    entityId = cleanId,
                    details = "Saved role template '$cleanName' (${baseRole.label}, ${cleanPerms.size} permissions)",
                    branchId = ""
                )
            )
            batch.commit().await()
            Result.success(cleanId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "businesses/${business.id}/role_templates")
            Result.failure(e)
        }
    }

    suspend fun deleteRoleTemplate(business: Business, templateId: String): Result<Unit> {
        return try {
            val uid = requireUserId()
            val cleanId = sanitizeId(templateId)
            val bizRef = db.collection("businesses").document(business.id)
            val batch = db.batch()
            batch.delete(bizRef.collection("role_templates").document(cleanId))
            val actorRole = if (business.ownerId == uid) PosRole.BUSINESS_OWNER.name else PosRole.ADMIN.name
            batch.set(
                bizRef.collection("audit_logs").document(newDocId("aud")),
                auditMap(
                    business = business,
                    actorUid = uid,
                    actorName = auth.currentUser?.displayName ?: "Admin",
                    actorRole = actorRole,
                    action = "DELETE_ROLE_TEMPLATE",
                    entityType = "ROLE_TEMPLATE",
                    entityId = cleanId,
                    details = "Deleted custom role template $cleanId",
                    branchId = ""
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "businesses/${business.id}/role_templates/$templateId")
            Result.failure(e)
        }
    }

    fun observeRegisteredDevices(businessId: String): Flow<List<RegisteredDevice>> = flow {
        val uid = requireUserId()
        db.collection("businesses").document(businessId).collection("devices")
            .resilientAdminSnapshotsFlow(uid, platformAdminAllowed, onPermissionFallback = onAdminRulesFallback) { snap ->
                snap.toObjects(RegisteredDevice::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.lastActiveEpochMs }
            }
            .catch { error ->
                if (error is CancellationException) throw error
                if (error.isFirestorePermissionDenied()) emit(emptyList()) else throw error
            }
            .collect { emit(it) }
    }

    suspend fun registerOrHeartbeatDevice(
        business: Business,
        deviceId: String,
        deviceName: String,
        osVersion: String,
        appVersion: String,
        userName: String,
        branchId: String
    ): Result<Unit> {
        if (deviceId.isBlank()) return Result.success(Unit)
        return try {
            val uid = requireUserId()
            val cleanDevId = sanitizeId(deviceId)
            val devRef = db.collection("businesses").document(business.id).collection("devices").document(cleanDevId)
            val existing = runCatching { devRef.get().await() }.getOrNull()
            val cleanDeviceName = deviceName.trim().ifBlank { "Android POS Terminal" }.take(120)
            val cleanOs = osVersion.trim().take(80)
            val cleanAppVer = appVersion.trim().take(40)
            val cleanUserName = userName.trim().take(100)
            val cleanBranch = branchId.take(128)
            val nowMs = System.currentTimeMillis()

            if (existing == null || !existing.exists()) {
                devRef.set(
                    mapOf(
                        "businessId" to business.id,
                        "ownerId" to business.ownerId,
                        "memberUids" to business.memberUids,
                        "deviceId" to cleanDevId,
                        "deviceName" to cleanDeviceName,
                        "osVersion" to cleanOs,
                        "appVersion" to cleanAppVer,
                        "userId" to uid,
                        "userName" to cleanUserName,
                        "branchId" to cleanBranch,
                        "status" to "ACTIVE",
                        "isRevoked" to false,
                        "revokedByUid" to "",
                        "revokedReason" to "",
                        "lastActiveEpochMs" to nowMs,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                val revoked = existing.getBoolean("isRevoked") == true || existing.getString("status") == "REVOKED"
                val ownerUid = existing.getString("userId").orEmpty()
                if (!revoked && ownerUid == uid) {
                    devRef.update(
                        mapOf(
                            "deviceName" to cleanDeviceName,
                            "osVersion" to cleanOs,
                            "appVersion" to cleanAppVer,
                            "userName" to cleanUserName,
                            "branchId" to cleanBranch,
                            "lastActiveEpochMs" to nowMs,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!e.isFirestorePermissionDenied()) {
                handleFirestoreError(e, OperationType.WRITE, "businesses/${business.id}/devices/$deviceId")
            }
            Result.failure(e)
        }
    }

    suspend fun setDeviceRevocation(
        business: Business,
        deviceId: String,
        revoke: Boolean,
        reason: String
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            val cleanDevId = sanitizeId(deviceId)
            val bizRef = db.collection("businesses").document(business.id)
            val cleanReason = if (revoke) reason.trim().ifBlank { "Revoked by administrator" }.take(240) else ""
            val batch = db.batch()
            batch.update(
                bizRef.collection("devices").document(cleanDevId),
                mapOf(
                    "status" to if (revoke) "REVOKED" else "ACTIVE",
                    "isRevoked" to revoke,
                    "revokedByUid" to if (revoke) uid else "",
                    "revokedReason" to cleanReason,
                    "memberUids" to business.memberUids,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            val actorRole = if (business.ownerId == uid) PosRole.BUSINESS_OWNER.name else PosRole.ADMIN.name
            batch.set(
                bizRef.collection("audit_logs").document(newDocId("aud")),
                auditMap(
                    business = business,
                    actorUid = uid,
                    actorName = auth.currentUser?.displayName ?: "Admin",
                    actorRole = actorRole,
                    action = if (revoke) "REVOKE_DEVICE" else "RESTORE_DEVICE",
                    entityType = "DEVICE",
                    entityId = cleanDevId,
                    details = if (revoke) "Revoked device $cleanDevId: $cleanReason" else "Restored device $cleanDevId",
                    branchId = ""
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "businesses/${business.id}/devices/$deviceId")
            Result.failure(e)
        }
    }
}
