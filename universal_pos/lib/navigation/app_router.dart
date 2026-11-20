enum PosModuleDestination {
  posCheckout('POS Terminal', 'pos'),
  inventory('Inventory & Stock', 'inventory'),
  purchasing('Purchasing & Suppliers', 'purchasing'),
  crm('Customers & CRM', 'crm'),
  accounting('Accounting & Finance', 'accounting'),
  employees('Employees & Shifts', 'employees'),
  branches('Multi-Branch', 'branches'),
  reports('Reports & Analytics', 'reports'),
  businessIntelligence('Business Intelligence', 'bi'),
  aiAssistant('AI Copilot', 'ai'),
  automation('n8n Automation', 'automation'),
  settings('Settings & Hardware', 'settings');

  const PosModuleDestination(this.title, this.routeSegment);
  final String title;
  final String routeSegment;
}
