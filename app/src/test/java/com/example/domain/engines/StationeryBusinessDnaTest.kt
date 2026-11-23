package com.example.domain.engines

import com.example.domain.model.Business
import com.example.domain.model.IndustryProfile
import org.junit.Assert.assertTrue
import org.junit.Test

class StationeryBusinessDnaTest {
    @Test fun stationeryBusinessTypeResolvesDedicatedProfile() {
        val business = Business(
            id = "biz-stationery",
            name = "Stationery House",
            businessType = "Stationery & Business Services"
        )
        val profiles = BusinessDnaEngine.activeProfiles(business)
        assertTrue(profiles.contains(IndustryProfile.STATIONERY_SERVICES))
        assertTrue(BusinessDnaEngine.supportsStationeryServices(profiles))
    }

    @Test fun profileCanBeEnabledAlongsideGeneralRetail() {
        val business = Business(
            id = "biz-mixed",
            name = "Mixed Shop",
            industryProfiles = listOf("RETAIL", "STATIONERY_SERVICES")
        )
        val profiles = BusinessDnaEngine.activeProfiles(business)
        assertTrue(profiles.contains(IndustryProfile.RETAIL))
        assertTrue(profiles.contains(IndustryProfile.STATIONERY_SERVICES))
    }
}
