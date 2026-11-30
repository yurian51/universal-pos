package space.altavox.domain.settings

import org.junit.Assert.assertEquals
import org.junit.Test

class IntegrationSettingsPolicyTest {
    private fun connectedIntegration() = IntegrationConnection(
        id = "integration-1",
        businessId = "business-1",
        providerCode = "MPESA_DARAJA",
        credentialReference = "vault://payments/mpesa/main",
        status = IntegrationStatus.CONNECTED,
        lastVerifiedAtEpochMs = 1_735_689_600_000L,
        verificationReference = "provider-check-123",
        isActive = true
    )

    @Test
    fun unchangedConfigurationPreservesVerifiedStatus() {
        assertEquals(
            IntegrationStatus.CONNECTED,
            resolveIntegrationStatusAfterEdit(
                connectedIntegration(),
                "MPESA_DARAJA",
                "vault://payments/mpesa/main",
                true
            )
        )
    }

    @Test
    fun providerChangeRequiresFreshServerVerification() {
        assertEquals(
            IntegrationStatus.UNVERIFIED,
            resolveIntegrationStatusAfterEdit(
                connectedIntegration(),
                "AIRTEL_MONEY",
                "vault://payments/mpesa/main",
                true
            )
        )
    }

    @Test
    fun credentialReferenceChangeRequiresFreshServerVerification() {
        assertEquals(
            IntegrationStatus.UNVERIFIED,
            resolveIntegrationStatusAfterEdit(
                connectedIntegration(),
                "MPESA_DARAJA",
                "vault://payments/mpesa/secondary",
                true
            )
        )
    }

    @Test
    fun reactivatingDisabledIntegrationRequiresFreshVerification() {
        assertEquals(
            IntegrationStatus.UNVERIFIED,
            resolveIntegrationStatusAfterEdit(
                connectedIntegration().copy(status = IntegrationStatus.DISABLED, isActive = false),
                "MPESA_DARAJA",
                "vault://payments/mpesa/main",
                true
            )
        )
    }

    @Test
    fun blankCredentialReferenceNeedsConfiguration() {
        assertEquals(
            IntegrationStatus.NEEDS_CONFIGURATION,
            resolveIntegrationStatusAfterEdit(
                connectedIntegration(),
                "MPESA_DARAJA",
                "",
                true
            )
        )
    }

    @Test
    fun inactiveIntegrationIsDisabled() {
        assertEquals(
            IntegrationStatus.DISABLED,
            resolveIntegrationStatusAfterEdit(
                connectedIntegration(),
                "MPESA_DARAJA",
                "vault://payments/mpesa/main",
                false
            )
        )
    }

    @Test
    fun newConfiguredIntegrationStartsUnverified() {
        assertEquals(
            IntegrationStatus.UNVERIFIED,
            resolveIntegrationStatusAfterEdit(
                null,
                "MIXX_BY_YAS",
                "vault://payments/mixx/main",
                true
            )
        )
    }
}
