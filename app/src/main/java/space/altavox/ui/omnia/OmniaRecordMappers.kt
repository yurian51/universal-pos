package space.altavox.ui.omnia

import space.altavox.data.local.OfflineExpenseQueueEntity
import space.altavox.data.local.OfflineSaleQueueEntity
import space.altavox.data.local.ServiceOrderEntity
import space.altavox.domain.finance.MoneyFormatter
import space.altavox.domain.model.Branch
import space.altavox.domain.model.BusinessMember
import space.altavox.domain.model.Customer
import space.altavox.domain.model.Expense
import space.altavox.domain.model.PartyPayment
import space.altavox.domain.model.PaymentRecord
import space.altavox.domain.model.Product
import space.altavox.domain.model.PurchaseOrder
import space.altavox.domain.model.RegisteredDevice
import space.altavox.domain.model.Sale
import space.altavox.domain.model.SaleDocument
import space.altavox.domain.model.StockMovement
import space.altavox.domain.model.StockTransferRequest
import space.altavox.domain.model.StoreOrder
import space.altavox.domain.model.Supplier
import space.altavox.domain.model.Warehouse
import space.altavox.domain.omnia.OmniaEntityType
import space.altavox.domain.omnia.OmniaRecordRef

fun Product.toOmniaRef(currency: String = "TZS"): OmniaRecordRef = OmniaRecordRef(
    entityType = if (isService) OmniaEntityType.SERVICE else OmniaEntityType.PRODUCT,
    entityId = id,
    title = name.ifBlank { sku.ifBlank { id } },
    subtitle = listOfNotNull(
        sku.takeIf { it.isNotBlank() }?.let { "SKU: $it" },
        category.takeIf { it.isNotBlank() },
        MoneyFormatter.format(sellingPriceMinor, currency)
    ).joinToString(" • "),
    status = if (!isActive) "ARCHIVED" else if (isQuarantined) "QUARANTINED" else if (stockQty <= 0L && !isService) "OUT_OF_STOCK" else "ACTIVE",
    referenceCode = sku.ifBlank { barcode.ifBlank { id } },
    branchId = branchId,
    ownerUid = ownerId,
    amountMinor = sellingPriceMinor,
    createdEpochMs = createdAt?.toDate()?.time ?: 0L,
    updatedEpochMs = updatedAt?.toDate()?.time ?: 0L,
    isFinalized = false,
    isActive = isActive,
    fields = linkedMapOf(
        "name" to name,
        "sku" to sku,
        "barcode" to barcode,
        "category" to category,
        "itemType" to itemType,
        "unit" to unit,
        "sellingPriceMinor" to sellingPriceMinor.toString(),
        "purchasePriceMinor" to purchasePriceMinor.toString(),
        "wholesalePriceMinor" to wholesalePriceMinor.toString(),
        "sellingPrice" to MoneyFormatter.format(sellingPriceMinor, currency),
        "stockQty" to stockQty.toString(),
        "minStockLevel" to minStockLevel.toString(),
        "isActive" to isActive.toString(),
        "branchId" to branchId,
        "warehouseId" to warehouseId
    ),
    numericHints = mapOf(
        "stockQty" to stockQty,
        "minStockLevel" to minStockLevel,
        "sellingPriceMinor" to sellingPriceMinor,
        "purchasePriceMinor" to purchasePriceMinor
    )
)

fun Sale.toOmniaRef(currency: String = "TZS"): OmniaRecordRef {
    val due = dueAmountMinor.takeIf { it > 0L } ?: balanceDueMinor
    return OmniaRecordRef(
        entityType = OmniaEntityType.SALE,
        entityId = id,
        title = receiptNumber.ifBlank { id },
        subtitle = listOfNotNull(
            customerName.takeIf { it.isNotBlank() } ?: "Walk-in",
            MoneyFormatter.format(totalMinor, currency),
            paymentStatus
        ).joinToString(" • "),
        status = status,
        referenceCode = receiptNumber.ifBlank { id },
        branchId = branchId,
        ownerUid = cashierUid,
        amountMinor = totalMinor,
        primaryPhone = customerPhone,
        createdEpochMs = createdAt?.toDate()?.time ?: 0L,
        updatedEpochMs = updatedAt?.toDate()?.time ?: 0L,
        isFinalized = status.uppercase() !in setOf("DRAFT", "QUOTATION", "PARKED"),
        isActive = status.uppercase() != "VOIDED",
        fields = linkedMapOf(
            "receiptNumber" to receiptNumber,
            "customerName" to customerName,
            "customerPhone" to customerPhone,
            "status" to status,
            "paymentStatus" to paymentStatus,
            "total" to MoneyFormatter.format(totalMinor, currency),
            "paid" to MoneyFormatter.format(paidMinor, currency),
            "balanceDue" to MoneyFormatter.format(due, currency),
            "cashier" to cashierName,
            "paymentSummary" to paymentSummary,
            "itemCount" to items.size.toString(),
            "syncStatus" to syncStatus
        ),
        numericHints = mapOf(
            "totalMinor" to totalMinor,
            "paidMinor" to paidMinor,
            "balanceDueMinor" to due
        )
    )
}

fun OfflineSaleQueueEntity.toOmniaRef(currency: String = "TZS"): OmniaRecordRef = OmniaRecordRef(
    entityType = OmniaEntityType.OFFLINE_SALE,
    entityId = localId,
    title = receiptNumber.ifBlank { localId },
    subtitle = listOfNotNull(
        customerName.takeIf { it.isNotBlank() } ?: "Walk-in",
        MoneyFormatter.format(totalMinor, currency),
        syncStatus
    ).joinToString(" • "),
    status = syncStatus,
    referenceCode = receiptNumber.ifBlank { localId },
    branchId = branchId,
    ownerUid = cashierUid,
    amountMinor = totalMinor,
    primaryPhone = customerPhone,
    createdEpochMs = createdEpochMs,
    isFinalized = true,
    isOfflineQueued = true,
    fields = linkedMapOf(
        "localId" to localId,
        "receiptNumber" to receiptNumber,
        "syncStatus" to syncStatus,
        "retryCount" to retryCount.toString(),
        "lastError" to lastError,
        "total" to MoneyFormatter.format(totalMinor, currency),
        "cashier" to cashierName
    )
)

fun Expense.toOmniaRef(currency: String = "TZS"): OmniaRecordRef = OmniaRecordRef(
    entityType = OmniaEntityType.EXPENSE,
    entityId = id,
    title = title.ifBlank { expenseNumber.ifBlank { id } },
    subtitle = listOfNotNull(
        category,
        MoneyFormatter.format(amountMinor, currency),
        paymentMethod
    ).joinToString(" • "),
    status = "RECORDED",
    referenceCode = expenseNumber.ifBlank { id },
    branchId = branchId,
    ownerUid = recordedByUid,
    amountMinor = amountMinor,
    createdEpochMs = createdAt?.toDate()?.time ?: 0L,
    isFinalized = true,
    fields = linkedMapOf(
        "expenseNumber" to expenseNumber,
        "title" to title,
        "category" to category,
        "amount" to MoneyFormatter.format(amountMinor, currency),
        "paymentMethod" to paymentMethod,
        "date" to expenseDateIso,
        "firmName" to firmName,
        "notes" to notes
    )
)

fun OfflineExpenseQueueEntity.toOmniaRef(currency: String = "TZS"): OmniaRecordRef = OmniaRecordRef(
    entityType = OmniaEntityType.OFFLINE_EXPENSE,
    entityId = localId,
    title = title.ifBlank { expenseNumber.ifBlank { localId } },
    subtitle = "$category • ${MoneyFormatter.format(amountMinor, currency)} • $syncStatus",
    status = syncStatus,
    referenceCode = expenseNumber.ifBlank { localId },
    branchId = branchId,
    ownerUid = recordedByUid,
    amountMinor = amountMinor,
    createdEpochMs = createdEpochMs,
    isFinalized = true,
    isOfflineQueued = true,
    fields = linkedMapOf(
        "localId" to localId,
        "title" to title,
        "category" to category,
        "amount" to MoneyFormatter.format(amountMinor, currency),
        "syncStatus" to syncStatus,
        "lastError" to lastError
    )
)

fun Customer.toOmniaRef(
    currency: String = "TZS",
    asDebtor: Boolean = false,
    authoritativeBalanceMinor: Long = outstandingBalanceMinor
): OmniaRecordRef = OmniaRecordRef(
    entityType = if (asDebtor) OmniaEntityType.DEBTOR else OmniaEntityType.CUSTOMER,
    entityId = id,
    title = name.ifBlank { phone.ifBlank { id } },
    subtitle = listOfNotNull(
        phone.takeIf { it.isNotBlank() },
        category.takeIf { it.isNotBlank() },
        if (authoritativeBalanceMinor > 0L) "Due ${MoneyFormatter.format(authoritativeBalanceMinor, currency)}" else null
    ).joinToString(" • "),
    status = status,
    referenceCode = phone.ifBlank { id },
    ownerUid = ownerId,
    amountMinor = authoritativeBalanceMinor,
    primaryPhone = phone,
    secondaryPhone = secondaryPhone,
    createdEpochMs = createdAt?.toDate()?.time ?: 0L,
    updatedEpochMs = updatedAt?.toDate()?.time ?: 0L,
    fields = linkedMapOf(
        "name" to name,
        "phone" to phone,
        "secondaryPhone" to secondaryPhone,
        "email" to email,
        "category" to category,
        "priceTier" to priceTier,
        "status" to status,
        "recoveryStage" to recoveryStage,
        "creditLimitMinor" to creditLimitMinor.toString(),
        "outstandingBalance" to MoneyFormatter.format(authoritativeBalanceMinor, currency),
        "totalSpent" to MoneyFormatter.format(totalSpentMinor, currency),
        "notes" to notes
    )
)

fun Supplier.toOmniaRef(currency: String = "TZS"): OmniaRecordRef = OmniaRecordRef(
    entityType = OmniaEntityType.SUPPLIER,
    entityId = id,
    title = name.ifBlank { id },
    subtitle = listOfNotNull(
        phone.takeIf { it.isNotBlank() },
        contactPerson.takeIf { it.isNotBlank() },
        if (outstandingBalanceMinor > 0L) "Payable ${MoneyFormatter.format(outstandingBalanceMinor, currency)}" else null
    ).joinToString(" • "),
    status = "ACTIVE",
    referenceCode = phone.ifBlank { id },
    ownerUid = ownerId,
    amountMinor = outstandingBalanceMinor,
    primaryPhone = phone,
    secondaryPhone = secondaryPhone,
    createdEpochMs = createdAt?.toDate()?.time ?: 0L,
    fields = linkedMapOf(
        "name" to name,
        "contactPerson" to contactPerson,
        "phone" to phone,
        "email" to email,
        "address" to address,
        "outstandingBalance" to MoneyFormatter.format(outstandingBalanceMinor, currency),
        "totalPurchased" to MoneyFormatter.format(totalPurchasedMinor, currency)
    )
)

fun PurchaseOrder.toOmniaRef(currency: String = "TZS"): OmniaRecordRef = OmniaRecordRef(
    entityType = OmniaEntityType.PURCHASE_ORDER,
    entityId = id,
    title = poNumber.ifBlank { id },
    subtitle = "${supplierName.ifBlank { "Supplier" }} • ${MoneyFormatter.format(totalCostMinor, currency)} • $status",
    status = status,
    referenceCode = poNumber.ifBlank { id },
    branchId = branchId,
    ownerUid = ownerId,
    amountMinor = totalCostMinor,
    createdEpochMs = createdAt?.toDate()?.time ?: 0L,
    fields = linkedMapOf(
        "poNumber" to poNumber,
        "supplierName" to supplierName,
        "status" to status,
        "totalCost" to MoneyFormatter.format(totalCostMinor, currency),
        "balance" to MoneyFormatter.format(balanceMinor, currency),
        "dueDate" to dueDateIso,
        "approvedBy" to approvedByName,
        "itemCount" to items.size.toString()
    )
)

fun PaymentRecord.toOmniaRef(currency: String = "TZS"): OmniaRecordRef = OmniaRecordRef(
    entityType = OmniaEntityType.PAYMENT,
    entityId = id,
    title = receiptNumber.ifBlank { providerRef.ifBlank { id } },
    subtitle = "$method • ${MoneyFormatter.format(amountMinor, currency)} • $status",
    status = status,
    referenceCode = providerTxId.ifBlank { providerRef.ifBlank { receiptNumber.ifBlank { id } } },
    branchId = branchId,
    ownerUid = cashierUid,
    amountMinor = amountMinor,
    createdEpochMs = createdAt?.toDate()?.time ?: 0L,
    isFinalized = true,
    fields = linkedMapOf(
        "receiptNumber" to receiptNumber,
        "method" to method,
        "amount" to MoneyFormatter.format(amountMinor, currency),
        "status" to status,
        "providerRef" to providerRef,
        "providerTxId" to providerTxId,
        "gatewayConfigured" to gatewayConfigured.toString()
    )
)

fun PartyPayment.toOmniaRef(currency: String = "TZS"): OmniaRecordRef = OmniaRecordRef(
    entityType = OmniaEntityType.PARTY_PAYMENT,
    entityId = id,
    title = receiptNumber.ifBlank { partyName.ifBlank { id } },
    subtitle = "$direction • $method • ${MoneyFormatter.format(amountMinor, currency)}",
    status = status,
    referenceCode = referenceNo.ifBlank { receiptNumber.ifBlank { id } },
    branchId = branchId,
    ownerUid = recordedByUid,
    amountMinor = amountMinor,
    createdEpochMs = createdAt?.toDate()?.time ?: 0L,
    isFinalized = true,
    fields = linkedMapOf(
        "direction" to direction,
        "partyType" to partyType,
        "partyName" to partyName,
        "method" to method,
        "amount" to MoneyFormatter.format(amountMinor, currency),
        "referenceNo" to referenceNo,
        "status" to status,
        "notes" to notes
    )
)

fun StockMovement.toOmniaRef(): OmniaRecordRef = OmniaRecordRef(
    entityType = OmniaEntityType.STOCK_MOVEMENT,
    entityId = id,
    title = productName.ifBlank { productId },
    subtitle = "$type • ${if (quantityDelta >= 0) "+$quantityDelta" else "$quantityDelta"} ($previousQty → $newQty)",
    status = type,
    referenceCode = referenceId.ifBlank { id },
    branchId = branchId,
    ownerUid = performedByUid,
    createdEpochMs = createdAt?.toDate()?.time ?: 0L,
    isFinalized = true,
    fields = linkedMapOf(
        "productName" to productName,
        "type" to type,
        "delta" to quantityDelta.toString(),
        "previousQty" to previousQty.toString(),
        "newQty" to newQty.toString(),
        "reason" to reason,
        "performedBy" to performedByName
    )
)

fun StockTransferRequest.toOmniaRef(): OmniaRecordRef = OmniaRecordRef(
    entityType = OmniaEntityType.STOCK_TRANSFER,
    entityId = id,
    title = transferNumber.ifBlank { id },
    subtitle = "$sourceBranchName → $targetBranchName • $totalRequestedQty qty • $status",
    status = status,
    referenceCode = transferNumber.ifBlank { id },
    branchId = sourceBranchId,
    ownerUid = requestedByUid,
    createdEpochMs = requestedEpochMs,
    fields = linkedMapOf(
        "transferNumber" to transferNumber,
        "sourceBranch" to sourceBranchName,
        "targetBranch" to targetBranchName,
        "status" to status,
        "requestedQty" to totalRequestedQty.toString(),
        "dispatchedQty" to totalDispatchedQty.toString(),
        "receivedQty" to totalReceivedQty.toString(),
        "reason" to reason,
        "requestedBy" to requestedByName
    )
)

fun SaleDocument.toOmniaRef(currency: String = "TZS"): OmniaRecordRef = OmniaRecordRef(
    entityType = OmniaEntityType.SALE_DOCUMENT,
    entityId = id,
    title = docNumber.ifBlank { id },
    subtitle = "$docType • $customerName • ${MoneyFormatter.format(totalMinor, currency)}",
    status = status,
    referenceCode = docNumber.ifBlank { id },
    branchId = branchId,
    ownerUid = createdByUid,
    amountMinor = totalMinor,
    primaryPhone = customerPhone,
    createdEpochMs = createdAt?.toDate()?.time ?: 0L,
    fields = linkedMapOf(
        "docNumber" to docNumber,
        "docType" to docType,
        "customerName" to customerName,
        "status" to status,
        "total" to MoneyFormatter.format(totalMinor, currency),
        "dueDate" to dueDateIso,
        "notes" to notes
    )
)

fun ServiceOrderEntity.toOmniaRef(currency: String = "TZS"): OmniaRecordRef = OmniaRecordRef(
    entityType = OmniaEntityType.SERVICE_ORDER,
    entityId = id,
    title = orderNumber.ifBlank { serviceName },
    subtitle = "$customerName • $serviceName • $status",
    status = status,
    referenceCode = orderNumber.ifBlank { id },
    branchId = branchId,
    amountMinor = balanceAmountMinor,
    primaryPhone = customerPhone,
    createdEpochMs = createdEpochMs,
    updatedEpochMs = updatedEpochMs,
    fields = linkedMapOf(
        "orderNumber" to orderNumber,
        "serviceName" to serviceName,
        "customerName" to customerName,
        "customerPhone" to customerPhone,
        "status" to status,
        "quantity" to "$quantity $unit",
        "quoted" to MoneyFormatter.format(quotedAmountMinor, currency),
        "deposit" to MoneyFormatter.format(depositAmountMinor, currency),
        "balance" to MoneyFormatter.format(balanceAmountMinor, currency),
        "dueDate" to dueDateIso
    ),
    numericHints = mapOf(
        "balanceAmountMinor" to balanceAmountMinor,
        "quotedAmountMinor" to quotedAmountMinor
    )
)

fun BusinessMember.toOmniaRef(): OmniaRecordRef = OmniaRecordRef(
    entityType = OmniaEntityType.EMPLOYEE,
    entityId = userId.ifBlank { id },
    title = displayName.ifBlank { email.ifBlank { userId } },
    subtitle = "$role • ${email.ifBlank { userId }}",
    status = if (isActive) "ACTIVE" else "DISABLED",
    referenceCode = email.ifBlank { userId },
    branchId = branchId,
    ownerUid = userId,
    isActive = isActive,
    fields = linkedMapOf(
        "displayName" to displayName,
        "email" to email,
        "role" to role,
        "branchId" to branchId,
        "isActive" to isActive.toString(),
        "userId" to userId
    )
)

fun Warehouse.toOmniaRef(): OmniaRecordRef = OmniaRecordRef(
    entityType = OmniaEntityType.WAREHOUSE,
    entityId = id,
    title = name.ifBlank { id },
    subtitle = listOfNotNull(location.takeIf { it.isNotBlank() }, if (isDefault) "Default" else null).joinToString(" • "),
    status = if (isDefault) "DEFAULT" else "ACTIVE",
    referenceCode = id,
    branchId = branchId,
    ownerUid = ownerId,
    fields = linkedMapOf(
        "name" to name,
        "location" to location,
        "branchId" to branchId,
        "isDefault" to isDefault.toString()
    )
)

fun Branch.toOmniaRef(): OmniaRecordRef = OmniaRecordRef(
    entityType = OmniaEntityType.BRANCH,
    entityId = id,
    title = name.ifBlank { code.ifBlank { id } },
    subtitle = listOfNotNull(code.takeIf { it.isNotBlank() }, phone.takeIf { it.isNotBlank() }, if (isMain) "HQ" else null).joinToString(" • "),
    status = if (isActive) "ACTIVE" else "INACTIVE",
    referenceCode = code.ifBlank { id },
    branchId = id,
    ownerUid = ownerId,
    primaryPhone = phone,
    isActive = isActive,
    fields = linkedMapOf(
        "name" to name,
        "code" to code,
        "address" to address,
        "phone" to phone,
        "managerName" to managerName,
        "isMain" to isMain.toString()
    )
)

fun StoreOrder.toOmniaRef(currency: String = "TZS"): OmniaRecordRef = OmniaRecordRef(
    entityType = OmniaEntityType.STORE_ORDER,
    entityId = id,
    title = orderNumber.ifBlank { id },
    subtitle = "$customerName • ${MoneyFormatter.format(totalMinor, currency)} • $status",
    status = status,
    referenceCode = orderNumber.ifBlank { id },
    branchId = branchId,
    amountMinor = totalMinor,
    primaryPhone = customerPhone,
    createdEpochMs = createdAt?.toDate()?.time ?: 0L,
    fields = linkedMapOf(
        "orderNumber" to orderNumber,
        "customerName" to customerName,
        "customerPhone" to customerPhone,
        "fulfilmentType" to fulfilmentType,
        "status" to status,
        "total" to MoneyFormatter.format(totalMinor, currency)
    )
)

fun RegisteredDevice.toOmniaRef(): OmniaRecordRef = OmniaRecordRef(
    entityType = OmniaEntityType.DEVICE,
    entityId = id,
    title = deviceName.ifBlank { deviceId.ifBlank { id } },
    subtitle = "$userName • $status",
    status = status,
    referenceCode = deviceId.ifBlank { id },
    branchId = branchId,
    ownerUid = userId,
    isActive = !isRevoked,
    fields = linkedMapOf(
        "deviceName" to deviceName,
        "deviceId" to deviceId,
        "userName" to userName,
        "status" to status,
        "osVersion" to osVersion,
        "appVersion" to appVersion
    )
)
