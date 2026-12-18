package space.altavox.domain.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CloudReadinessDiagnosticsTest {

    @Test
    fun `missing firebase keeps offline room ready and marks cloud steps action required`() {
        val report = CloudReadinessDiagnostics.evaluate(
            firebaseConfigured = false,
            localDatabaseReady = true,
            localDatabaseFileExists = true,
            smsBackendUrl = "",
            smsConnected = false,
            smsSendingPaused = false,
            smsUsePlatformManagedKey = false,
            smsDefaultSenderId = "",
            queuedSalesCount = 4,
            queuedSmsCount = 2,
            hasInternet = true
        )

        assertFalse(report.firebaseConfigured)
        assertTrue(report.localDatabaseReady)
        assertFalse(report.isCloudFullyOperational)
        assertEquals(6, report.totalQueuedOfflineItems)

        val fbStep = report.firebaseChecklist.first { it.id == "fb_config" }
        val roomStep = report.firebaseChecklist.first { it.id == "offline_room" }
        val syncStep = report.firebaseChecklist.first { it.id == "cloud_sync" }

        assertEquals(SetupStepState.ACTION_REQUIRED, fbStep.state)
        assertEquals(SetupStepState.COMPLETED, roomStep.state)
        assertTrue(roomStep.detailEn.contains("4 sales"))
        assertTrue(roomStep.detailEn.contains("2 SMS"))
        assertEquals(SetupStepState.ACTION_REQUIRED, syncStep.state)

        assertTrue(report.cloudRunSmsChecklist.all { it.state == SetupStepState.ACTION_REQUIRED })
    }

    @Test
    fun `connected firebase and cloud run gateway with sender marks all steps completed`() {
        val report = CloudReadinessDiagnostics.evaluate(
            firebaseConfigured = true,
            localDatabaseReady = true,
            localDatabaseFileExists = true,
            smsBackendUrl = "https://upesi-gateway-xyz.a.run.app",
            smsConnected = true,
            smsSendingPaused = false,
            smsUsePlatformManagedKey = true,
            smsDefaultSenderId = "UPOS",
            queuedSalesCount = 0,
            queuedSmsCount = 0,
            hasInternet = true
        )

        assertTrue(report.isCloudFullyOperational)
        assertTrue(report.firebaseChecklist.all { it.state == SetupStepState.COMPLETED })
        assertTrue(report.cloudRunSmsChecklist.all { it.state == SetupStepState.COMPLETED })
        val authStep = report.cloudRunSmsChecklist.first { it.id == "sms_auth" }
        assertTrue(authStep.detailEn.contains("Secret Manager"))
    }

    @Test
    fun `paused gateway or offline device maps checklist steps to offline paused cleanly`() {
        val report = CloudReadinessDiagnostics.evaluate(
            firebaseConfigured = true,
            localDatabaseReady = true,
            localDatabaseFileExists = true,
            smsBackendUrl = "https://upesi-gateway-xyz.a.run.app",
            smsConnected = true,
            smsSendingPaused = true,
            smsUsePlatformManagedKey = false,
            smsDefaultSenderId = "SHOP1",
            queuedSalesCount = 1,
            queuedSmsCount = 3,
            hasInternet = false
        )

        assertFalse(report.isCloudFullyOperational)
        val syncStep = report.firebaseChecklist.first { it.id == "cloud_sync" }
        val senderStep = report.cloudRunSmsChecklist.first { it.id == "sms_sender" }

        assertEquals(SetupStepState.OFFLINE_PAUSED, syncStep.state)
        assertEquals(SetupStepState.OFFLINE_PAUSED, senderStep.state)
        assertTrue(senderStep.detailEn.contains("3 waiting"))
    }
}
