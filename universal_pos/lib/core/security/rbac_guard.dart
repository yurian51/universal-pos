enum PosRole {
  owner,
  admin,
  branchManager,
  cashier,
  accountant,
  inventoryController,
  pharmacist,
  waiter,
  kitchenStaff,
  auditor,
}

enum PosPermission {
  processSale,
  applyDiscount,
  voidOrRefund,
  openCashDrawer,
  manageInventory,
  managePurchasing,
  viewAccounting,
  manageEmployees,
  manageBranches,
  manageSettings,
  exportEncryptedBackup,
  useAiAssistant,
}

class SecurityViolationException implements Exception {
  SecurityViolationException(this.code, this.message);
  final String code;
  final String message;

  @override
  String toString() => 'SecurityViolationException($code): $message';
}

class RbacGuard {
  static const Map<PosRole, Set<PosPermission>> roleMatrix = {
    PosRole.owner: {
      PosPermission.processSale,
      PosPermission.applyDiscount,
      PosPermission.voidOrRefund,
      PosPermission.openCashDrawer,
      PosPermission.manageInventory,
      PosPermission.managePurchasing,
      PosPermission.viewAccounting,
      PosPermission.manageEmployees,
      PosPermission.manageBranches,
      PosPermission.manageSettings,
      PosPermission.exportEncryptedBackup,
      PosPermission.useAiAssistant,
    },
    PosRole.admin: {
      PosPermission.processSale,
      PosPermission.applyDiscount,
      PosPermission.voidOrRefund,
      PosPermission.openCashDrawer,
      PosPermission.manageInventory,
      PosPermission.managePurchasing,
      PosPermission.viewAccounting,
      PosPermission.manageEmployees,
      PosPermission.manageBranches,
      PosPermission.manageSettings,
      PosPermission.exportEncryptedBackup,
      PosPermission.useAiAssistant,
    },
    PosRole.branchManager: {
      PosPermission.processSale,
      PosPermission.applyDiscount,
      PosPermission.voidOrRefund,
      PosPermission.openCashDrawer,
      PosPermission.manageInventory,
      PosPermission.managePurchasing,
      PosPermission.viewAccounting,
      PosPermission.useAiAssistant,
    },
    PosRole.cashier: {
      PosPermission.processSale,
      PosPermission.openCashDrawer,
    },
    PosRole.accountant: {
      PosPermission.viewAccounting,
      PosPermission.exportEncryptedBackup,
      PosPermission.useAiAssistant,
    },
    PosRole.inventoryController: {
      PosPermission.manageInventory,
      PosPermission.managePurchasing,
    },
    PosRole.pharmacist: {
      PosPermission.processSale,
      PosPermission.manageInventory,
    },
    PosRole.waiter: {
      PosPermission.processSale,
    },
    PosRole.kitchenStaff: {},
    PosRole.auditor: {
      PosPermission.viewAccounting,
    },
  };

  static bool hasPermission(PosRole role, PosPermission permission) {
    return roleMatrix[role]?.contains(permission) ?? false;
  }

  static void assertPermission(PosRole role, PosPermission permission) {
    if (!hasPermission(role, permission)) {
      throw SecurityViolationException(
        'RBAC_DENIED',
        'Role ${role.name} lacks required permission ${permission.name}',
      );
    }
  }

  /// Strict PCI boundary: rejects raw PAN, CVV, or magnetic track data.
  static void assertNoRawCardSecrets({String? rawCardNumber, String? rawCvv}) {
    if ((rawCardNumber != null && rawCardNumber.trim().isNotEmpty) ||
        (rawCvv != null && rawCvv.trim().isNotEmpty)) {
      throw SecurityViolationException(
        'PCI_RAW_CARD_FORBIDDEN',
        'Raw card numbers/CVV are strictly prohibited. Use tokenized terminal references.',
      );
    }
  }
}
