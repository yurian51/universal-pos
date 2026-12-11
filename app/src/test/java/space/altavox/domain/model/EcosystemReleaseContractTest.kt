package space.altavox.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EcosystemReleaseContractTest {

    @Test
    fun appBrandDefinesCanonicalAltavoxUrls() {
        assertEquals("https://altavox.space", AppBrand.OFFICIAL_WEBSITE)
        assertEquals("https://altavox.space/products/universal-pos", AppBrand.PRODUCT_URL)
        assertEquals("https://altavox.space/products/universal-pos/download", AppBrand.DOWNLOADS_URL)
        assertEquals("https://altavox.space/account", AppBrand.PORTAL_URL)
    }

    @Test
    fun appReleaseInfoValidatesSha256AndHttpsFallbacks() {
        val validDigest = "A1B2C3D4".repeat(8)
        val release = AppReleaseInfo(
            latestVersionCode = 12L,
            latestVersionName = "1.1.12",
            downloadUrl = "http://insecure.example.com/release.apk",
            playStoreUrl = "",
            altavoxDownloadUrl = AppBrand.DOWNLOADS_URL,
            portalUrl = AppBrand.PORTAL_URL,
            sha256Checksum = validDigest,
            signatureVerified = true
        )

        assertTrue(release.hasVerifiedSha256())
        assertEquals("a1b2c3d4a1b2", release.shortSha256())
        assertEquals(AppBrand.DOWNLOADS_URL, release.resolveUpdateUrl())

        val badChecksum = release.copy(sha256Checksum = "not-valid-hex")
        assertFalse(badChecksum.hasVerifiedSha256())
    }
}
