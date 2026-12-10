package space.altavox.domain.erp

import space.altavox.domain.finance.AccountingEngine
import space.altavox.domain.finance.BuiltJournalPayload
import space.altavox.domain.finance.JournalLineInput
import space.altavox.domain.finance.MoneyFormatter
import kotlin.math.roundToLong

data class PayslipComputation(
    val employeeId: String,
    val employeeName: String,
    val grossPayMinor: Long,
    val nssfEmployeeMinor: Long,
    val nssfEmployerMinor: Long,
    val taxablePayMinor: Long,
    val payeMinor: Long,
    val sdlMinor: Long,
    val wcfMinor: Long,
    val netPayMinor: Long,
    val totalEmployerCostMinor: Long
)

data class PayrollRunSummary(
    val periodLabel: String,
    val currency: String,
    val employeeCount: Int,
    val payslips: List<PayslipComputation>,
    val totalGrossMinor: Long,
    val totalPayeMinor: Long,
    val totalNssfEmployeeMinor: Long,
    val totalNssfEmployerMinor: Long,
    val totalSdlMinor: Long,
    val totalWcfMinor: Long,
    val totalNetPayMinor: Long,
    val totalEmployerCostMinor: Long
)

/**
 * Pure statutory Tanzania Payroll Engine (TRA Monthly PAYE brackets, NSSF 10%/10%, SDL 3.5%, WCF 0.5%).
 * Uses MoneyFormatter.minorUnitScale(currency) so both zero-decimal TZS/KES and two-decimal USD/EUR work accurately.
 */
object TanzaniaPayrollEngine {

    private fun multiplyBasisPoints(value: Long, basisPoints: Long): Long {
        require(value >= 0L && basisPoints >= 0L) { "Payroll values cannot be negative." }
        return try {
            val product = Math.multiplyExact(value, basisPoints)
            val numerator = product + 5_000L
            Math.floorDiv(numerator, 10_000L)
        } catch (_: ArithmeticException) {
            throw IllegalArgumentException("Payroll percentage calculation exceeds the supported 64-bit range.")
        }
    }

    private fun safeSubtract(a: Long, b: Long): Long = try {
        Math.subtractExact(a, b)
    } catch (_: ArithmeticException) {
        throw IllegalArgumentException("Payroll amount exceeds the supported 64-bit range.")
    }

    private fun safeAdd(a: Long, b: Long): Long = try {
        Math.addExact(a, b)
    } catch (_: ArithmeticException) {
        throw IllegalArgumentException("Payroll total exceeds the supported 64-bit range.")
    }

    /**
     * Tanzania TRA Mainland Monthly PAYE tax bands (major currency units):
     * - 0 .. 270,000: 0%
     * - 270,001 .. 520,000: 8% of excess over 270,000
     * - 520,001 .. 760,000: 20,000 + 20% of excess over 520,000
     * - 760,001 .. 1,000,000: 68,000 + 25% of excess over 760,000
     * - > 1,000,000: 128,000 + 30% of excess over 1,000,000
     */
    fun computeMonthlyPayeMinor(taxablePayMinor: Long, currency: String = "TZS"): Long {
        if (taxablePayMinor <= 0L) return 0L
        val scale = MoneyFormatter.minorUnitScale(currency).coerceAtLeast(1L)
        val band1 = 270_000L * scale
        val band2 = 520_000L * scale
        val band3 = 760_000L * scale
        val band4 = 1_000_000L * scale

        val tax = when {
            taxablePayMinor <= band1 -> 0L
            taxablePayMinor <= band2 -> multiplyBasisPoints(safeSubtract(taxablePayMinor, band1), 800L)
            taxablePayMinor <= band3 -> safeAdd(20_000L * scale, multiplyBasisPoints(safeSubtract(taxablePayMinor, band2), 2_000L))
            taxablePayMinor <= band4 -> safeAdd(68_000L * scale, multiplyBasisPoints(safeSubtract(taxablePayMinor, band3), 2_500L))
            else -> safeAdd(128_000L * scale, multiplyBasisPoints(safeSubtract(taxablePayMinor, band4), 3_000L))
        }
        return tax.coerceAtLeast(0L)
    }

    fun computeEmployeePayslip(employee: EmployeeRecord, currency: String = "TZS"): PayslipComputation {
        val gross = employee.grossPayMinor.coerceAtLeast(0L)
        val nssfEmp = multiplyBasisPoints(gross, 1_000L)
        val nssfEmployer = multiplyBasisPoints(gross, 1_000L)
        val taxable = safeSubtract(gross, nssfEmp).coerceAtLeast(0L)
        val paye = computeMonthlyPayeMinor(taxable, currency)
        val sdl = multiplyBasisPoints(gross, 350L)
        val wcf = multiplyBasisPoints(gross, 50L)
        val net = safeSubtract(safeSubtract(gross, nssfEmp), paye).coerceAtLeast(0L)
        val totalEmployerCost = safeAdd(safeAdd(safeAdd(gross, nssfEmployer), sdl), wcf)

        return PayslipComputation(
            employeeId = employee.id,
            employeeName = employee.fullName,
            grossPayMinor = gross,
            nssfEmployeeMinor = nssfEmp,
            nssfEmployerMinor = nssfEmployer,
            taxablePayMinor = taxable,
            payeMinor = paye,
            sdlMinor = sdl,
            wcfMinor = wcf,
            netPayMinor = net,
            totalEmployerCostMinor = totalEmployerCost
        )
    }

    fun computePayrollRun(
        periodLabel: String,
        employees: List<EmployeeRecord>,
        currency: String = "TZS"
    ): PayrollRunSummary {
        val activeEmployees = employees.filter { it.isActive && it.grossPayMinor > 0L }
        val slips = activeEmployees.map { computeEmployeePayslip(it, currency) }
        fun safeSlipSum(selector: (PayslipComputation) -> Long): Long {
            var total = 0L
            for (slip in slips) {
                total = try {
                    Math.addExact(total, selector(slip))
                } catch (_: ArithmeticException) {
                    throw IllegalArgumentException("Payroll total exceeds the supported 64-bit range.")
                }
            }
            return total
        }
        return PayrollRunSummary(
            periodLabel = periodLabel,
            currency = currency,
            employeeCount = slips.size,
            payslips = slips,
            totalGrossMinor = safeSlipSum { it.grossPayMinor },
            totalPayeMinor = safeSlipSum { it.payeMinor },
            totalNssfEmployeeMinor = safeSlipSum { it.nssfEmployeeMinor },
            totalNssfEmployerMinor = safeSlipSum { it.nssfEmployerMinor },
            totalSdlMinor = safeSlipSum { it.sdlMinor },
            totalWcfMinor = safeSlipSum { it.wcfMinor },
            totalNetPayMinor = safeSlipSum { it.netPayMinor },
            totalEmployerCostMinor = safeSlipSum { it.totalEmployerCostMinor }
        )
    }

    fun buildPayrollJournal(runId: String, summary: PayrollRunSummary): BuiltJournalPayload {
        val employerContrib = summary.totalNssfEmployerMinor + summary.totalSdlMinor + summary.totalWcfMinor
        val statutoryNssfPayable = summary.totalNssfEmployeeMinor + employerContrib
        return AccountingEngine.buildValidatedJournal(
            entryNumber = "PAY-${runId.takeLast(8).uppercase()}",
            sourceType = "ADJUSTMENT",
            sourceId = runId,
            description = "Payroll ${summary.periodLabel} (${summary.employeeCount} staff)",
            rawLines = listOf(
                JournalLineInput("6100", "Salaries & Wages Expense", debitMinor = summary.totalGrossMinor),
                JournalLineInput("6110", "Employer Statutory Expense (NSSF/SDL/WCF)", debitMinor = employerContrib),
                JournalLineInput("2210", "TRA PAYE Tax Payable", creditMinor = summary.totalPayeMinor),
                JournalLineInput("2220", "Statutory NSSF/SDL/WCF Payable", creditMinor = statutoryNssfPayable),
                JournalLineInput("1020", "Bank & Mobile Money Clearing", creditMinor = summary.totalNetPayMinor)
            )
        )
    }
}
