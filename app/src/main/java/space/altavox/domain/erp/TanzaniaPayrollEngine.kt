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
            taxablePayMinor <= band1 -> 0.0
            taxablePayMinor <= band2 -> (taxablePayMinor - band1) * 0.08
            taxablePayMinor <= band3 -> (20_000L * scale) + (taxablePayMinor - band2) * 0.20
            taxablePayMinor <= band4 -> (68_000L * scale) + (taxablePayMinor - band3) * 0.25
            else -> (128_000L * scale) + (taxablePayMinor - band4) * 0.30
        }
        return tax.roundToLong().coerceAtLeast(0L)
    }

    fun computeEmployeePayslip(employee: EmployeeRecord, currency: String = "TZS"): PayslipComputation {
        val gross = employee.grossPayMinor
        val nssfEmp = (gross * 0.10).roundToLong().coerceAtLeast(0L)
        val nssfEmployer = (gross * 0.10).roundToLong().coerceAtLeast(0L)
        val taxable = (gross - nssfEmp).coerceAtLeast(0L)
        val paye = computeMonthlyPayeMinor(taxable, currency)
        val sdl = (gross * 0.035).roundToLong().coerceAtLeast(0L)
        val wcf = (gross * 0.005).roundToLong().coerceAtLeast(0L)
        val net = (gross - nssfEmp - paye).coerceAtLeast(0L)
        val totalEmployerCost = gross + nssfEmployer + sdl + wcf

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
        return PayrollRunSummary(
            periodLabel = periodLabel,
            currency = currency,
            employeeCount = slips.size,
            payslips = slips,
            totalGrossMinor = slips.sumOf { it.grossPayMinor },
            totalPayeMinor = slips.sumOf { it.payeMinor },
            totalNssfEmployeeMinor = slips.sumOf { it.nssfEmployeeMinor },
            totalNssfEmployerMinor = slips.sumOf { it.nssfEmployerMinor },
            totalSdlMinor = slips.sumOf { it.sdlMinor },
            totalWcfMinor = slips.sumOf { it.wcfMinor },
            totalNetPayMinor = slips.sumOf { it.netPayMinor },
            totalEmployerCostMinor = slips.sumOf { it.totalEmployerCostMinor }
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
