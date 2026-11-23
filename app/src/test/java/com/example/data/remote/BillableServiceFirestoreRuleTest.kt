package com.example.data.remote

import com.example.base.FirestoreEmulatorTestBase
import com.google.firebase.firestore.FieldValue
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.UUID

class BillableServiceFirestoreRuleTest : FirestoreEmulatorTestBase() {

    @Test
    fun serviceCatalogueIsTenantProtectedAndAllowsOwnerLifecycle() = runBlocking {
        val ownerEmail = "service_owner_${UUID.randomUUID().toString().take(8)}@pos.co.tz"
        val ownerUid = signInTestUser(ownerEmail)
        val repository = PosRepository(firestore, localDb = null, auth = auth)
        val profile = withTimeout(TIMEOUT_MS) {
            repository.ensureWorkspaceBootstrapped("Service Owner", ownerEmail).getOrThrow()
        }
        val businessId = profile.activeBusinessId
        val serviceId = "svc_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val serviceRef = firestore.collection("businesses")
            .document(businessId)
            .collection("billable_services")
            .document(serviceId)

        withTimeout(TIMEOUT_MS) {
            serviceRef.set(
                mapOf(
                    "businessId" to businessId,
                    "ownerId" to ownerUid,
                    "memberUids" to listOf(ownerUid),
                    "branchId" to profile.activeBranchId,
                    "name" to "Photocopy A4",
                    "category" to "PHOTOCOPY",
                    "unit" to "COPY",
                    "sellingRateMinor" to 100L,
                    "estimatedCostMinor" to 20L,
                    "active" to true,
                    "createdByUid" to ownerUid,
                    "updatedByUid" to ownerUid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }

        val saved = withTimeout(TIMEOUT_MS) { serviceRef.get().await() }
        assertTrue(saved.exists())
        assertEquals(100L, saved.getLong("sellingRateMinor"))

        withTimeout(TIMEOUT_MS) {
            serviceRef.update(
                mapOf(
                    "active" to false,
                    "updatedByUid" to ownerUid,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
        assertFalse(withTimeout(TIMEOUT_MS) { serviceRef.get().await().getBoolean("active") ?: true })

        val outsiderEmail = "service_outsider_${UUID.randomUUID().toString().take(8)}@pos.co.tz"
        signInTestUser(outsiderEmail)
        val denied = runCatching { withTimeout(TIMEOUT_MS) { serviceRef.get().await() } }
        assertTrue("A user outside the business must not read its service catalogue", denied.isFailure)
    }

    private companion object {
        const val TIMEOUT_MS = 10_000L
    }
}
