# Cash Drawer Reconciliation

## Implemented behavior

The Android Finance screen now presents the active drawer's opening float, cash sales, cash-in movements, cash-out movements and expected closing balance. The close dialog requires the cashier to enter a physical count and shows a live shortage, overage or balanced result before submission.

`CashDrawerReconciliationEngine` is the shared domain boundary for cash calculations:

- All amounts are integer currency minor units.
- Negative opening float, sales, cash-in, cash-out and counted cash are rejected.
- Cash-out that exceeds the available drawer balance is rejected.
- Expected-balance overflow is rejected using `BigInteger` arithmetic rather than allowing `Long` wraparound.
- Variance remains signed: negative is shortage, positive is overage, zero is balanced.
- Shortage and overage are exposed separately for clear UI reporting.

## Persistence and concurrency

Cash-in/out still executes inside a Firestore transaction and re-reads the current session document. It validates the resulting movement against the shared engine before writing. Closing also re-reads the current document, requires status `OPEN`, calculates the final variance from server-side session values and writes the closed state plus `CLOSE_CASH_SESSION` audit event in the same transaction. A stale client cannot overwrite an already closed session.

Opening a drawer commits the session and a cashier-attributed `OPEN_CASH_SESSION` audit event in one Firestore batch. Every cash-in and cash-out writes a cashier-attributed `CASH_IN` / `CASH_OUT` audit event in the same transaction as the balance update.

Opening float is now rejected if negative rather than silently clamped to zero.

## Tests

`CashDrawerReconciliationEngineTest` covers exact balance, shortage, overage, negative values, cash-out beyond available balance, expected-balance overflow and the maximum representable balanced amount.

## Boundaries

This is cash-drawer reconciliation, not bank-statement reconciliation. It does not import bank CSV statements, match bank transactions, or claim that M-Pesa/Airtel/Mixx settlement accounts are reconciled. Those require bank/mobile-money statement ingestion and matching workflows.
