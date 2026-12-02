# Universal POS: Free, Pro & Enterprise Package Strategy

**Status:** Commercial proposal for review. Prices and quotas in this document are recommendations, not live checkout prices or final contractual terms.

## Positioning

Universal POS should compete on reliable offline-first operation, practical accounting, inventory accuracy, and clear growth paths. The Free plan must be useful enough to build trust; paid plans should charge for team scale, financial depth, multi-location control, automation and enterprise governance—not for access to a business's own records.

## Recommended comparison

| Capability / limit | Free | Pro | Enterprise |
| --- | --- | --- | --- |
| Recommended customer | Sole trader / micro shop | Growing SME | Multi-branch company / group |
| Monthly price proposal | TZS 0 | TZS 25,000 | From TZS 75,000; quote for complex deployments |
| Businesses | 1 | 1 | Up to 10, configurable |
| Branches | 1 | Up to 3 | Up to 20, configurable |
| Users | 1 | Up to 5 | Up to 50, configurable |
| Activated devices | 1 | Up to 3 | Up to 20, configurable |
| Product catalogue | 500 products | 5,000 products | No fixed cap subject to fair-use policy |
| POS sales & receipts | Included | Included | Included |
| Basic purchases & expenses | Included | Included | Included |
| Customers & suppliers | Included | Included | Included |
| Basic inventory & stock view | Included | Included | Included |
| Offline sales workflow | Included | Included | Included |
| Basic reports | Included | Included | Included |
| Advanced accounting & financial reports | — | Included | Included |
| Batch / expiry management | — | Included | Included |
| Barcode tools & stocktaking | Basic | Advanced | Advanced |
| Multiple branches | — | Included | Included |
| Staff roles & permissions | Owner only | Standard roles | Custom roles / governance |
| Backup export & restore tools | Manual local export | Scheduled + export | Central policy and managed retention |
| Invoice templates / branding | Standard templates | Custom templates | Custom branding |
| Bank / mobile-money reconciliation | Manual records | Assisted reconciliation | Advanced integrations |
| Consolidated multi-business reporting | — | — | Included |
| Audit exports | Basic activity view | Extended logs | Advanced audit exports |
| API / custom integrations | — | — | Included |
| Support | Community / help centre | Priority business support | Priority + onboarding / SLA options |

## Price recommendation

Use **Free TZS 0, Pro TZS 25,000/month, Enterprise from TZS 75,000/month** as a first pricing hypothesis, not a final price list. Local public POS pricing currently spans roughly TZS 15,000–30,000 for entry plans, TZS 30,000–75,000 for business/professional plans, and TZS 55,000–150,000+ for enterprise tiers, depending on users, branches and included services. This suggests the proposed Pro price is accessible while Enterprise should be priced by deployment size and support commitments.

Suggested annual billing:
- Pro: TZS 250,000/year (equivalent to about TZS 20,833/month).
- Enterprise: annual quote after sizing users, branches, data migration, support and integration requirements.

Do not promise a permanent discount until payment fees, cloud costs, support workload, taxes and partner commissions are measured.

## Important product rules

1. **Never block access to business data when a subscription expires.** Move the account to read-only for paid-only actions if necessary; retain export, backup, invoice history and access to records.
2. Do not block core safety operations such as viewing records, exporting data, or resolving pending offline sync because a plan expired.
3. Do not cap the number of recorded sales in a way that risks losing a customer's transaction history. If quotas are needed, prefer limits on active catalogue size, users, branches, devices or premium automation.
4. Offer a 14-day Pro trial without requiring payment details, subject to abuse controls.
5. Give clear renewal reminders at 7 days, 3 days and on expiry; provide a 7-day grace period for payment delays. During grace, preserve data and core operations.
6. Make upgrades immediate after verified settlement. Downgrades should take effect at the next billing date, with a clear explanation of any records exceeding the new quota.
7. Support monthly and annual billing first. Add quarterly / six-month cycles only if customers request them.
8. Show all prices in TZS and clearly state tax treatment, billing period, renewal date and cancellation policy before payment.

## Backend implementation status

The licensing backend currently defines the plan feature catalogue and suggested capacity limits. It can issue a key through a verified platform administrator, bind activation to a Firebase UID, enforce device count and return the current entitlement.

The following are not yet implemented:
- Automatic payment initiation and verified webhooks for M-Pesa, Airtel Money, Mixx by Yas and other providers.
- Automatic recurring renewal, failed-payment retry, reminders and refunds.
- Enforcement of business, branch, user and product quotas in all Android / Flutter write paths.
- A grace-period and read-only downgrade policy.
- Complete Android / Flutter feature gates and offline entitlement cache.
- Customer self-service plan change and cancellation.

Therefore, do not publish the proposed prices or sell these packages as fully automated subscriptions until the above flows are implemented and tested.

## Market references reviewed

- B2B POS Tanzania: Starter TZS 30,000/month, Business TZS 75,000/month, Enterprise TZS 150,000/month.
- ninoPOS: Starter TZS 15,000/month, Business TZS 30,000/month, Advanced TZS 55,000/month, Enterprise TZS 99,000/month.
- NewHope POS: Starter TZS 15,000/month, Professional TZS 35,000/month, Enterprise TZS 75,000/month.
- SmartBiashara: public plan examples range from TZS 15,000/month Starter to TZS 55,000/month Enterprise, with higher unlimited options.

These are public competitor list prices, not an independent audit of product quality, actual negotiated prices or total cost of ownership.
