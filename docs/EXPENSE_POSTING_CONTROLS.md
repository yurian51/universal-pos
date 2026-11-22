# Expense Posting Controls

## Runtime behavior

Expense entry now passes through ExpenseValidationEngine before any persistence or accounting journal is created. It trims and normalizes title/category whitespace, uppercases the payment method, and validates the same field limits enforced by Firestore rules:

- Title: 2–140 characters
- Category: 2–80 characters
- Amount: positive integer minor units
- Payment method: 2–40 characters
- Notes: up to 300 characters

The repository uses the normalized values consistently for both the expense record and its double-entry journal. This avoids storing one spelling in the expense register and another in the journal description.

## Atomic accounting and audit

The expense record, its generated journal entry and a RECORD_EXPENSE audit event are written in one Firestore transaction. The audit event captures actor identity/role, branch, expense ID, category, title, amount and payment method. If any write fails, the transaction does not partially post the expense.

The ViewModel passes the active member's display name and role. The repository retains safe defaults for non-UI callers, while the authenticated UID remains sourced from Firebase Authentication.

## Security and tests

Expenses remain immutable after posting under Firestore rules. An emulator rules test now verifies that an authorized owner can append the expense audit event and that the event cannot be updated or deleted.

ExpenseValidationEngineTest covers whitespace normalization, minimum lengths, zero/negative amounts, missing payment method, oversized notes and maximum supported field lengths.

## Boundaries

This change does not add recurring expense scheduling, expense approval workflows or attachments. It hardens the existing immediate expense-posting path only. Gradle and Firebase emulator execution must still be confirmed by a functioning CI run.
