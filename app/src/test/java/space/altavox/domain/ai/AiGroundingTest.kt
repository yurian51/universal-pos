package space.altavox.domain.ai

import com.google.firebase.ai.type.Schema
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AiGroundingTest {
    @Test
    fun `knowledge retrieval returns relevant POS and ERP grounding`() {
        val posContext = UniversalKnowledgeEngine.retrieve("POS VAT discount refund stock accounting")
        val payrollContext = UniversalKnowledgeEngine.retrieve("Tanzania payroll PAYE NSSF SDL")

        assertTrue(posContext.contains("[pos-accounting]"))
        assertTrue(payrollContext.contains("[erp-payroll]"))
        assertTrue(posContext.length <= 12_000)
    }

    @Test
    fun `BI response filters citations that are absent from grounded data`() = runBlocking {
        var capturedPrompt = ""
        val adapter = object : AiModelAdapter {
            override suspend fun generateStructuredJson(prompt: String, schema: Schema): String {
                capturedPrompt = prompt
                return """
                    {
                      "answer": "Revenue is TZS 500,000.",
                      "calculationNote": "Persisted sales total.",
                      "citedMetrics": ["totalRevenueMinor", "inventedMarginMetric"]
                    }
                """.trimIndent()
            }

            override suspend fun generateText(prompt: String): String = ""
        }

        val result = AiOrchestrator(adapter).answerBiQuestion(
            question = "What is revenue?",
            groundedDataContext = "totalRevenueMinor=500000",
            language = "en"
        ).getOrThrow()

        assertTrue(capturedPrompt.contains("GROUNDED_TENANT_DATA"))
        assertTrue(result.sourceRefs.contains("totalRevenueMinor"))
        assertFalse(result.sourceRefs.contains("inventedMarginMetric"))
    }

    @Test
    fun `BI response rejects numbers absent from grounded evidence`() = runBlocking {
        val adapter = object : AiModelAdapter {
            override suspend fun generateStructuredJson(prompt: String, schema: Schema): String = """
                {
                  "answer": "Revenue is TZS 999,999.",
                  "calculationNote": "Unsupported tenant estimate.",
                  "citedMetrics": ["totalRevenueMinor"]
                }
            """.trimIndent()

            override suspend fun generateText(prompt: String): String = ""
        }

        val result = AiOrchestrator(adapter).answerBiQuestion(
            question = "What is revenue?",
            groundedDataContext = "totalRevenueMinor=500000",
            language = "en"
        )

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()?.message.orEmpty().contains("unsupported numeric claims"))
    }

    @Test
    fun `prompt sanitization bounds long questions`() = runBlocking {
        var capturedPrompt = ""
        val adapter = object : AiModelAdapter {
            override suspend fun generateStructuredJson(prompt: String, schema: Schema): String {
                capturedPrompt = prompt
                return """{"answer":"Insufficient persisted data","calculationNote":"No formula","citedMetrics":[]}"""
            }

            override suspend fun generateText(prompt: String): String = ""
        }

        val longQuestion = "How is revenue?".repeat(2_000)
        AiOrchestrator(adapter).answerBiQuestion(
            question = longQuestion,
            groundedDataContext = "Revenue: TZS 500",
            language = "en"
        ).getOrThrow()

        assertTrue(capturedPrompt.length < 100_000)
        assertFalse(capturedPrompt.contains(longQuestion))
    }
}
