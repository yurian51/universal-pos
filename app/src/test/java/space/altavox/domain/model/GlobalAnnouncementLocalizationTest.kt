package space.altavox.domain.model

import org.junit.Assert.assertEquals
import org.junit.Test

class GlobalAnnouncementLocalizationTest {
    @Test
    fun `English locale uses primary content`() {
        val announcement = GlobalAnnouncement(
            title = "Maintenance",
            message = "The platform will be unavailable.",
            swahiliTitle = "Matengenezo",
            swahiliMessage = "Jukwaa halitapatikana."
        )

        assertEquals("Maintenance", announcement.localizedTitle(isSwahili = false))
        assertEquals("The platform will be unavailable.", announcement.localizedMessage(isSwahili = false))
    }

    @Test
    fun `Swahili locale uses variant content`() {
        val announcement = GlobalAnnouncement(
            title = "Maintenance",
            message = "The platform will be unavailable.",
            swahiliTitle = "Matengenezo",
            swahiliMessage = "Jukwaa halitapatikana."
        )

        assertEquals("Matengenezo", announcement.localizedTitle(isSwahili = true))
        assertEquals("Jukwaa halitapatikana.", announcement.localizedMessage(isSwahili = true))
    }

    @Test
    fun `missing Swahili variant falls back to English`() {
        val announcement = GlobalAnnouncement(
            title = "Maintenance",
            message = "The platform will be unavailable."
        )

        assertEquals("Maintenance", announcement.localizedTitle(isSwahili = true))
        assertEquals("The platform will be unavailable.", announcement.localizedMessage(isSwahili = true))
    }
}
