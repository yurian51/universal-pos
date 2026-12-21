package space.altavox.domain.sms

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import java.util.concurrent.ConcurrentLinkedQueue
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import space.altavox.data.local.AppDatabase
import space.altavox.data.security.PosPreferencesStore
import space.altavox.data.sms.GatewayResult
import space.altavox.data.sms.SmsRepository
import space.altavox.data.sms.UpesiSmsGatewayClient
import space.altavox.domain.model.Business
import space.altavox.domain.model.BusinessMember
import space.altavox.domain.model.PosPermission
import space.altavox.domain.model.PosRole
import space.altavox.domain.model.RolePermissionMatrix
import space.altavox.ui.PosUiState

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SmsDomainAndOfflineQueueTest {

    private data class QueuedResponse(val code: Int, val body: String)

    private lateinit var db: AppDatabase
    private lateinit var prefsStore: PosPreferencesStore
    private lateinit var httpServer: HttpServer
    private lateinit var baseUrl: String
    private val responseQueue = ConcurrentLinkedQueue<QueuedResponse>()
    private lateinit var gatewayClient: UpesiSmsGatewayClient
    private lateinit var repository: SmsRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        prefsStore = PosPreferencesStore(context)
        httpServer = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
            createContext("/") { exchange ->
                exchange.requestBody.use { it.readBytes() }
                val next = responseQueue.poll()
                    ?: QueuedResponse(500, """{"success":false,"error":{"code":"no_stub","message":"Missing stub response"}}""")
                val bytes = next.body.toByteArray(Charsets.UTF_8)
                exchange.responseHeaders.add("Content-Type", "application/json; charset=utf-8")
                exchange.sendResponseHeaders(next.code, bytes.size.toLong())
                exchange.responseBody.use { it.write(bytes) }
            }
            start()
        }
        baseUrl = "http://127.0.0.1:${httpServer.address.port}"
        gatewayClient = UpesiSmsGatewayClient.createStandalone(
            okHttpClient = OkHttpClient(),
            firebaseAuth = null,
            allowInsecureLocalhost = true,
            testBearerTokenProvider = { "test-firebase-id-token" }
        )
        repository = SmsRepository(
            smsDao = db.smsDao(),
            gatewayClient = gatewayClient,
            prefsStore = prefsStore
        )
    }

    @After
    fun tearDown() {
        runCatching { httpServer.stop(0) }
        runCatching { db.close() }
    }

    @Test
    fun normalizesTanzaniaPhonesAndRejectsInvalidOnes() {
        assertEquals("255712345678", SmsPartsCalculator.normalizeTanzaniaPhone("0712345678"))
        assertEquals("255655123456", SmsPartsCalculator.normalizeTanzaniaPhone("+255 655-123 456"))
        assertEquals("255754000111", SmsPartsCalculator.normalizeTanzaniaPhone("255754000111"))
        assertNull(SmsPartsCalculator.normalizeTanzaniaPhone("254712345678"))
        assertNull(SmsPartsCalculator.normalizeTanzaniaPhone("07123"))
        assertNull(SmsPartsCalculator.normalizeTanzaniaPhone("07123abc78"))
        assertNull(SmsPartsCalculator.normalizeTanzaniaPhone(""))
    }

    @Test
    fun retryPolicyAllowsAtMostThreeTotalProviderAttempts() {
        assertTrue(SmsRetryPolicy.canRetryAfterFailedAttempt(1, 5))
        assertTrue(SmsRetryPolicy.canRetryAfterFailedAttempt(2, 5))
        assertFalse(SmsRetryPolicy.canRetryAfterFailedAttempt(3, 5))
        assertFalse(SmsRetryPolicy.canRetryAfterFailedAttempt(1, 1))
        assertFalse(SmsRetryPolicy.canRetryAfterFailedAttempt(0, 3))
    }

    @Test
    fun messageLanguageResolutionIsIndependentAndUsesSwahiliFallback() {
        assertEquals(SmsMessageLanguage.SWAHILI, SmsMessageLanguageResolver.resolve())
        assertEquals(SmsMessageLanguage.ENGLISH, SmsMessageLanguageResolver.resolve(customerPreference = "en"))
        assertEquals(SmsMessageLanguage.SWAHILI, SmsMessageLanguageResolver.resolve(customerPreference = "sw"))
        assertEquals(
            SmsMessageLanguage.ENGLISH,
            SmsMessageLanguageResolver.resolve(manualOverride = "en", customerPreference = "sw")
        )
        assertEquals(SmsMessageLanguage.SWAHILI, SmsMessageLanguageResolver.resolve(manualOverride = "auto"))
    }

    @Test
    fun formatsFullDueDatesInSwahiliAndEnglishWithoutInventingDates() {
        assertEquals("25 Desemba 2026", SmsTemplateEngine.formatFullDate("2026-12-25", SmsMessageLanguage.SWAHILI))
        assertEquals("25 December 2026", SmsTemplateEngine.formatFullDate("2026-12-25", SmsMessageLanguage.ENGLISH))
        assertEquals("25 Desemba 2026", SmsTemplateEngine.formatFullDate("25/12/2026", SmsMessageLanguage.SWAHILI))
        assertEquals("", SmsTemplateEngine.formatFullDate("", SmsMessageLanguage.SWAHILI))
        assertEquals("", SmsTemplateEngine.formatFullDate("not-a-date", SmsMessageLanguage.SWAHILI))
        assertFalse(SmsTemplateEngine.isValidDateInput("not-a-date"))
        assertTrue(SmsTemplateEngine.isValidDateInput("2026-12-25"))
    }

    @Test
    fun everyDefaultTemplatePlaceholderIsRegistered() {
        val usedVariables = SmsTemplateEngine.DEFAULT_TEMPLATES.flatMap { template ->
            Regex("""\{([A-Za-z0-9_]+)""").findAll(template.bodySw + " " + template.bodyEn)
                .map { it.groupValues[1] }
                .toList()
        }.toSet()
        assertTrue((usedVariables - SmsTemplateEngine.AVAILABLE_VARIABLES.toSet()).isEmpty())
    }

    @Test
    fun everyDefaultTemplateHasCompleteSwahiliAndEnglishPreviewData() {
        SmsTemplateEngine.DEFAULT_TEMPLATES.forEach { template ->
            val swahiliPreview = SmsTemplateEngine.samplePreview(template.bodySw, isSwahili = true)
            val englishPreview = SmsTemplateEngine.samplePreview(template.bodyEn, isSwahili = false)
            assertTrue("${template.code} Swahili preview unresolved", SmsTemplateEngine.extractUnresolvedPlaceholders(swahiliPreview).isEmpty())
            assertTrue("${template.code} English preview unresolved", SmsTemplateEngine.extractUnresolvedPlaceholders(englishPreview).isEmpty())
        }
    }

    @Test
    fun supportFooterIsLocalizedMandatoryAndIdempotent() {
        val swahili = SmsMessageFooter.appendIfRequired(
            message = "Habari Asha",
            category = SmsCategory.DEBT_REMINDER,
            businessSupportPhone = "0712345678",
            language = SmsMessageLanguage.SWAHILI
        )
        assertEquals("Habari Asha\nKwa msaada zaidi: +255712345678", swahili)

        val alreadyIncluded = SmsMessageFooter.appendIfRequired(
            message = "Hello Asha\nFor assistance: +255 712 345 678",
            category = SmsCategory.DEBT_REMINDER,
            businessSupportPhone = "0712345678",
            language = SmsMessageLanguage.ENGLISH
        )
        assertEquals("Hello Asha\nFor assistance: +255 712 345 678", alreadyIncluded)

        assertEquals(
            "OTP 123456",
            SmsMessageFooter.appendIfRequired(
                message = "OTP 123456",
                category = SmsCategory.OTP,
                businessSupportPhone = "",
                language = SmsMessageLanguage.SWAHILI
            )
        )
        assertEquals(
            "Backup completed",
            SmsMessageFooter.appendIfRequired(
                message = "Backup completed",
                category = SmsCategory.INTERNAL_ALERT,
                businessSupportPhone = "",
                language = SmsMessageLanguage.SWAHILI
            )
        )
        assertEquals(
            null,
            SmsMessageFooter.appendIfRequired(
                message = "Habari Asha",
                category = SmsCategory.DEBT_REMINDER,
                businessSupportPhone = "",
                language = SmsMessageLanguage.SWAHILI
            )
        )
    }

    @Test
    fun customerFacingDefaultTemplatesIncludeTenantSupportContactInBothLanguages() {
        val customerFacingCodes = setOf(
            "WELCOME",
            "DEBT_REMINDER",
            "PAYMENT_CONFIRMATION",
            "PARTIAL_PAYMENT",
            "PAYMENT_FAILED",
            "REFUND_CONFIRMATION",
            "ORDER_CONFIRMATION",
            "INVOICE_NOTIFICATION",
            "INVOICE_OVERDUE",
            "DEBT_SUMMARY",
            "SALES_RECEIPT",
            "FEEDBACK_REQUEST",
            "ACCOUNT_VERIFICATION",
            "DEBT_CLEARED",
            "DEBT_STATEMENT",
            "PAYMENT_PENDING",
            "PAYMENT_REVERSAL",
            "PURCHASE_ORDER_SENT",
            "SUPPLIER_PAYMENT",
            "LOYALTY_REWARD"
        )
        val templates = SmsTemplateEngine.DEFAULT_TEMPLATES.filter { it.code in customerFacingCodes }
        assertEquals(customerFacingCodes.size, templates.size)
        templates.forEach { template ->
            assertTrue("${template.code} Swahili support footer", template.bodySw.contains("{support_contact}"))
            assertTrue("${template.code} English support footer", template.bodyEn.contains("{support_contact}"))
        }
    }

    @Test
    fun combinedDebtSummaryTemplateIncludesSwahiliAndEnglishVariants() {
        val template = SmsTemplateEngine.DEFAULT_TEMPLATES.first { it.code == "DEBT_SUMMARY" }
        assertTrue(template.bodySw.contains("Jumla ya salio"))
        assertTrue(template.bodyEn.contains("Total outstanding"))
        assertTrue(template.bodySw.contains("{overdue_debt_count}"))
        assertTrue(template.bodySw.contains("{support_contact}"))
    }

    @Test
    fun calculatesGsm7AndUnicode5PartLimitsAccurately() {
        val gsmSingle = SmsPartsCalculator.calculate("A".repeat(160))
        assertEquals(SmsEncodingType.GSM7, gsmSingle.encoding)
        assertEquals(1, gsmSingle.partsCount)
        assertTrue(gsmSingle.isValid)

        val gsmTwo = SmsPartsCalculator.calculate("A".repeat(161))
        assertEquals(2, gsmTwo.partsCount)
        assertTrue(gsmTwo.isValid)

        val gsmMax = SmsPartsCalculator.calculate("A".repeat(765))
        assertEquals(5, gsmMax.partsCount)
        assertTrue(gsmMax.isValid)

        val gsmTooLong = SmsPartsCalculator.calculate("A".repeat(766))
        assertFalse(gsmTooLong.isValid)

        val extended = SmsPartsCalculator.calculate("€".repeat(81))
        assertEquals(SmsEncodingType.GSM7, extended.encoding)
        assertEquals(162, extended.septetCount)
        assertEquals(2, extended.partsCount)

        val unicodeMax = SmsPartsCalculator.calculate("✓".repeat(335))
        assertEquals(SmsEncodingType.UNICODE, unicodeMax.encoding)
        assertEquals(5, unicodeMax.partsCount)
        assertTrue(unicodeMax.isValid)

        val unicodeTooLong = SmsPartsCalculator.calculate("✓".repeat(336))
        assertEquals(SmsEncodingType.UNICODE, unicodeTooLong.encoding)
        assertFalse(unicodeTooLong.isValid)
    }

    @Test
    fun templateEngineRendersAndDetectsUnresolvedPlaceholders() {
        val spec = SmsTemplateEngine.DEFAULT_TEMPLATES.first { it.code == "DEBT_REMINDER" }
        val rendered = SmsTemplateEngine.render(
            spec.bodyEn,
            mapOf(
                "customer_name" to "Asha",
                "currency" to "TZS",
                "amount" to "45,000",
                "business_name" to "Altavox Books",
                "due_date" to "2026-12-30",
                "reference" to "INV-009"
            )
        )
        assertTrue(rendered.contains("Asha"))
        assertTrue(rendered.contains("TZS 45,000"))
        assertTrue(SmsTemplateEngine.extractUnresolvedPlaceholders(rendered).isEmpty())

        val incomplete = SmsTemplateEngine.render(spec.bodyEn, mapOf("customer_name" to "Asha"))
        assertTrue("amount" in SmsTemplateEngine.extractUnresolvedPlaceholders(incomplete))

        // Bi-directional snake_case <-> camelCase alias resolution
        val aliasRendered = SmsTemplateEngine.render(
            "Hello {customerName} from {businessName}, ref {invoiceRef}, due {dueDate}, left {remainingQty}.",
            mapOf(
                "customer_name" to "Neema",
                "business_name" to "Altavox Books",
                "invoice_number" to "INV-88",
                "due_date" to "2026-12-31",
                "qty" to "4"
            )
        )
        assertEquals(
            "Hello Neema from Altavox Books, ref INV-88, due 2026-12-31, left 4.",
            aliasRendered
        )
        assertTrue(SmsTemplateEngine.extractUnresolvedPlaceholders(aliasRendered).isEmpty())

        // Live sample preview produces fully populated text with zero unresolved placeholders
        val previewSw = SmsTemplateEngine.samplePreview(
            templateBody = spec.bodySw,
            businessName = "Duka Langu",
            currency = "TZS",
            isSwahili = true
        )
        assertTrue(previewSw.contains("Duka Langu"))
        assertTrue(SmsTemplateEngine.extractUnresolvedPlaceholders(previewSw).isEmpty())

        // Double-brace, fallback values, first-name extraction & sensitive-variable blocking
        val doubleBrace = SmsTemplateEngine.render(
            "Hello {{customer_first_name|Friend}}, order {{order_number}} paid {{currency}} {{payment_amount}}. Leak={{secret_key}}",
            mapOf(
                "customer_name" to "Asha Mwita",
                "order_number" to "ORD-12",
                "currency" to "TZS",
                "amount" to "35,000",
                "secret_key" to "sk_live_hidden"
            )
        )
        assertEquals(
            "Hello Asha, order ORD-12 paid TZS 35,000. Leak=[REDACTED]",
            doubleBrace
        )
        assertEquals(
            "Hi Valued Customer!",
            SmsTemplateEngine.render("Hi {{customer_first_name|Valued Customer}}!", emptyMap())
        )
        val blockedVal = SmsTemplateEngine.validateTemplate("Your pin is {{password}}")
        assertFalse(blockedVal.isValid)
        assertTrue("password" in blockedVal.blockedSensitiveVariables)
        val unbalancedVal = SmsTemplateEngine.validateTemplate("Hello {{customer_name}")
        assertFalse(unbalancedVal.isValid)
    }

    @Test
    fun bulkRecipientParserNormalizesDeduplicatesAndReportsInvalidRows() {
        val raw = """
            Name,Phone
            Asha, 0712345678
            Asha Dup, +255 712 345 678
            0655112233, Baraka
            0754998877, 0754998877
            bad-number-123
        """.trimIndent()
        val parsed = SmsRecipientParser.parseAndDeduplicate(raw)
        assertEquals(3, parsed.validRecipients.size)
        assertEquals(2, parsed.duplicateCount)
        assertEquals(listOf("bad-number-123"), parsed.invalidEntries)
        assertEquals("255712345678", parsed.validRecipients[0].phoneNormalized)
        assertEquals("Asha", parsed.validRecipients[0].displayName)
        assertEquals("Baraka", parsed.validRecipients[1].displayName)
    }

    @Test
    fun smsPermissionsEnforceLeastPrivilegeAndIsolateResellerAdmin() {
        val cashier = BusinessMember(role = PosRole.CASHIER.name)
        assertTrue(RolePermissionMatrix.hasPermission(cashier, PosPermission.SMS_VIEW))
        assertTrue(RolePermissionMatrix.hasPermission(cashier, PosPermission.SMS_SEND))
        assertFalse(RolePermissionMatrix.hasPermission(cashier, PosPermission.SMS_SEND_BULK))
        assertFalse(RolePermissionMatrix.hasPermission(cashier, PosPermission.SMS_MANAGE_SETTINGS))
        assertFalse(RolePermissionMatrix.hasPermission(cashier, PosPermission.SMS_MANAGE_RESELLER))

        val ownerUiState = PosUiState(
            activeBusiness = Business(id = "biz_1", ownerId = "owner_1"),
            activeMember = BusinessMember(userId = "owner_1", role = PosRole.BUSINESS_OWNER.name),
            isPlatformAdmin = false
        )
        assertTrue(ownerUiState.hasPermission(PosPermission.SMS_MANAGE_SETTINGS))
        assertFalse(ownerUiState.hasPermission(PosPermission.SMS_MANAGE_RESELLER))

        val platformUiState = PosUiState(isPlatformAdmin = true)
        assertTrue(platformUiState.hasPermission(PosPermission.SMS_MANAGE_RESELLER))
    }

    @Test
    fun offlineQueueEnforcesReferenceIdempotencyAndRetryPreservesReference() = runBlocking {
        val first = repository.enqueueAndAttemptSend(
            businessId = "biz_1",
            branchId = "br_1",
            rawPhone = "0712345678",
            message = "Receipt #1001 paid.",
            category = SmsCategory.SALES_RECEIPT,
            businessSupportPhone = "0712345678",
            reference = "sale-idem-1001"
        ).getOrThrow()

        assertFalse(first.sentImmediately)
        assertFalse(first.duplicatePrevented)
        assertEquals("LOCALLY_QUEUED", first.record.status)
        assertEquals("255712345678", first.record.recipientPhone)

        val duplicate = repository.enqueueAndAttemptSend(
            businessId = "biz_1",
            branchId = "br_1",
            rawPhone = "0712345678",
            message = "Receipt #1001 paid.",
            category = SmsCategory.SALES_RECEIPT,
            businessSupportPhone = "0712345678",
            reference = "sale-idem-1001"
        ).getOrThrow()

        assertTrue(duplicate.duplicatePrevented)
        assertEquals(first.record.localId, duplicate.record.localId)
        assertEquals("sale-idem-1001", duplicate.record.reference)
    }

    @Test
    fun connectAndSendHandles503SendingPausedAndPreservesRetryVsResendReferences() = runBlocking {
        responseQueue.add(
            QueuedResponse(
                200,
                """{"success":true,"data":{"settings":{"businessId":"biz_1","isConnected":true,"keySource":"TENANT_ENCRYPTED","maskedKeyPreview":"usms_liv...cdef","usePlatformFallbackKey":false,"platformFallbackAvailable":false,"providerAccountName":"Altavox Demo","defaultSenderId":"ALTAVOX","approvedSenderIds":["ALTAVOX"],"environment":"live"}}}"""
            )
        )
        val connectRes = repository.connectBusiness(
            businessId = "biz_1",
            backendBaseUrl = baseUrl,
            apiKeyInput = "usms_live_super_secret_abcdef",
            usePlatformManagedKey = false,
            defaultSenderId = "ALTAVOX"
        )
        assertTrue(connectRes is GatewayResult.Success)
        val savedCfg = db.smsDao().getConfig("biz_1")
        assertNotNull(savedCfg)
        assertEquals("usms_liv...cdef", savedCfg?.maskedApiKey)
        assertFalse(savedCfg.toString().contains("super_secret"))

        // 1) Sending paused (503) moves record to AWAITING_RETRY with 5-min backoff & flags config
        responseQueue.add(
            QueuedResponse(
                503,
                """{"success":false,"error":{"code":"sending_paused","message":"UPESI sending paused"}}"""
            )
        )
        val pausedOutcome = repository.enqueueAndAttemptSend(
            businessId = "biz_1",
            branchId = "br_1",
            rawPhone = "0712345678",
            message = "Test paused behavior",
            category = SmsCategory.CUSTOM,
            businessSupportPhone = "0712345678",
            reference = "ref-paused-1"
        ).getOrThrow()

        assertEquals("AWAITING_RETRY", pausedOutcome.record.status)
        assertEquals("sending_paused", pausedOutcome.record.errorCode)
        assertTrue(pausedOutcome.record.nextAttemptEpochMs > System.currentTimeMillis())
        assertTrue(db.smsDao().getConfig("biz_1")?.sendingPaused == true)

        // 2) Retry preserves exact same idempotency reference
        responseQueue.add(
            QueuedResponse(
                200,
                """{"success":true,"data":{"record":{"id":"rec_99","providerMessageId":"upesi_msg_99","reference":"ref-paused-1","status":"QUEUED","partsCount":1,"creditsUsed":1,"senderId":"ALTAVOX"}}}"""
            )
        )
        val retried = repository.retryRecordPreservingReference(pausedOutcome.record.localId).getOrThrow()
        assertEquals("ref-paused-1", retried.reference)
        assertEquals("QUEUED", retried.status)
        assertEquals("upesi_msg_99", retried.providerMessageId)

        // 3) 402 insufficient credits marks FAILED, and Resend uses a new reference
        responseQueue.add(
            QueuedResponse(
                402,
                """{"success":false,"error":{"code":"INSUFFICIENT_CREDITS","message":"Top up credits"}}"""
            )
        )
        val failedOutcome = repository.enqueueAndAttemptSend(
            businessId = "biz_1",
            branchId = "br_1",
            rawPhone = "0712345678",
            message = "Low credit test",
            category = SmsCategory.CUSTOM,
            businessSupportPhone = "0712345678",
            reference = "ref-credit-1"
        ).getOrThrow()
        assertEquals("FAILED", failedOutcome.record.status)

        responseQueue.add(
            QueuedResponse(
                200,
                """{"success":true,"data":{"record":{"id":"rec_100","providerMessageId":"upesi_msg_100","reference":"new-ref","status":"SENT","partsCount":1,"creditsUsed":1,"senderId":"ALTAVOX"},"balanceAfter":98.0}}"""
            )
        )
        val resent = repository.resendWithNewReference(failedOutcome.record.localId, "u1", "Alice").getOrThrow()
        assertNotEquals(failedOutcome.record.reference, resent.record.reference)
        assertEquals("SENT", resent.record.status)
    }

    @Test
    fun retryRefusesUnknownStatusAndResendRefusesOtpToPreventDuplicateCharge() = runBlocking {
        val otpOutcome = repository.enqueueAndAttemptSend(
            businessId = "biz_1",
            branchId = "br_1",
            rawPhone = "0712345678",
            message = "Your code is 123456",
            category = SmsCategory.OTP,
            reference = "otp-ref-1"
        ).getOrThrow()

        val otpResend = repository.resendWithNewReference(otpOutcome.record.localId, "u1", "Alice")
        assertTrue(otpResend.isFailure)

        val unknownRecord = otpOutcome.record.copy(
            localId = "unknown-rec-1",
            reference = "unknown-ref-1",
            status = SmsDeliveryStatus.UNKNOWN.code
        )
        db.smsDao().upsertRecord(unknownRecord)
        val unknownRetry = repository.retryRecordPreservingReference(unknownRecord.localId)
        assertTrue(unknownRetry.isFailure)
    }
}
