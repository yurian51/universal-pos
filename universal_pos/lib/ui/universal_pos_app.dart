import 'package:material_ui/material_ui.dart';
import 'core/app_brand.dart';
import 'core/security/rbac_guard.dart';
import 'domain/models/pos_models.dart';
import 'features/enterprise/enterprise_modules_hub.dart';
import 'features/pos/pos_checkout_screen.dart';
import 'integrations/platform/platform_bridge_registry.dart';
import 'navigation/app_router.dart';

class UniversalPosApp extends StatefulWidget {
  const UniversalPosApp({super.key, this.bridgeOverride});

  final UniversalPosBridgeSet? bridgeOverride;

  @override
  State<UniversalPosApp> createState() => _UniversalPosAppState();
}

class _UniversalPosAppState extends State<UniversalPosApp> {
  late final UniversalPosBridgeSet _bridges = widget.bridgeOverride ?? PlatformBridgeRegistry.create();
  PosModuleDestination _selected = PosModuleDestination.posCheckout;

  final CashShiftModel _defaultShift = const CashShiftModel(
    id: 'shift-hq-01',
    businessId: 'tenant-altavox-tz',
    branchId: 'branch-dar-01',
    cashierId: 'cashier-01',
    openingFloatMinor: 50000,
    status: 'OPEN',
  );

  final List<ProductModel> _sampleOperationalCatalog = const [
    ProductModel(
      id: 'prd-101',
      businessId: 'tenant-altavox-tz',
      branchId: 'branch-dar-01',
      sku: 'SKU-AZAM-1L',
      barcode: '6201002003001',
      name: 'Azam Cooking Oil 1L',
      costMinor: 4200,
      priceMinor: 5500,
      stockQty: 40,
    ),
    ProductModel(
      id: 'prd-102',
      businessId: 'tenant-altavox-tz',
      branchId: 'branch-dar-01',
      sku: 'SKU-KILIMANJARO-500',
      barcode: '6201002003002',
      name: 'Kilimanjaro Water 500ml',
      costMinor: 400,
      priceMinor: 800,
      stockQty: 120,
    ),
  ];

  @override
  Widget build(BuildContext context) {
    return MaterialApp(
      title: AppBrand.appName,
      theme: ThemeData(
        colorSchemeSeed: const Color(0xFF155EEF),
        useMaterial3: true,
        visualDensity: VisualDensity.adaptivePlatformDensity,
      ),
      home: LayoutBuilder(
        builder: (context, constraints) {
          final wide = constraints.maxWidth >= 840;
          final mobile = constraints.maxWidth < 600;
          final primaryDestinations = PosModuleDestination.values.take(5).toList();
          final primaryIndex = primaryDestinations.indexOf(_selected);
          final body = _selected == PosModuleDestination.posCheckout
              ? PosCheckoutScreen(
                  bridges: _bridges,
                  activeRole: PosRole.owner,
                  activeShift: _defaultShift,
                  catalog: _sampleOperationalCatalog,
                )
              : EnterpriseModuleView(destination: _selected, bridges: _bridges);

          return Scaffold(
            appBar: AppBar(
              title: Text('${AppBrand.appName} • ${_selected.title}'),
              actions: [
                Padding(
                  padding: const EdgeInsets.symmetric(horizontal: 8),
                  child: Center(
                    child: Chip(
                      visualDensity: VisualDensity.compact,
                      label: Text(
                        _bridges.platformLabel,
                        style: const TextStyle(fontSize: 11),
                      ),
                    ),
                  ),
                ),
              ],
            ),
            drawer: wide
                ? null
                : Drawer(
                    child: SafeArea(
                      child: ListView(
                        children: [
                          const DrawerHeader(
                            child: Column(
                              crossAxisAlignment: CrossAxisAlignment.start,
                              mainAxisAlignment: MainAxisAlignment.end,
                              children: [
                                Text(
                                  AppBrand.appName,
                                  style: TextStyle(
                                    fontSize: 20,
                                    fontWeight: FontWeight.bold,
                                  ),
                                ),
                                Text(AppBrand.attribution),
                              ],
                            ),
                          ),
                          ...PosModuleDestination.values.map(
                            (dest) => ListTile(
                              selected: dest == _selected,
                              leading: Icon(
                                dest == PosModuleDestination.posCheckout
                                    ? Icons.point_of_sale
                                    : Icons.apps,
                              ),
                              title: Text(dest.title),
                              onTap: () {
                                setState(() => _selected = dest);
                                Navigator.pop(context);
                              },
                            ),
                          ),
                        ],
                      ),
                    ),
                  ),
            body: Row(
              children: [
                if (wide && !mobile)
                  NavigationRail(
                    selectedIndex: PosModuleDestination.values.indexOf(_selected),
                    onDestinationSelected: (idx) => setState(() => _selected = PosModuleDestination.values[idx]),
                    labelType: NavigationRailLabelType.all,
                    destinations: PosModuleDestination.values
                        .take(5)
                        .map((d) => NavigationRailDestination(
                              icon: const Icon(Icons.dashboard_customize_outlined),
                              label: Text(d.title.split(' ').first),
                            ))
                        .toList(),
                  ),
                Expanded(child: body),
              ],
            ),
            bottomNavigationBar: mobile
                ? NavigationBar(
                    selectedIndex: primaryIndex < 0 ? 0 : primaryIndex,
                    onDestinationSelected: (idx) {
                      setState(() => _selected = primaryDestinations[idx]);
                    },
                    destinations: primaryDestinations
                        .map(
                          (dest) => NavigationDestination(
                            icon: Icon(
                              dest == PosModuleDestination.posCheckout
                                  ? Icons.point_of_sale_outlined
                                  : dest == PosModuleDestination.inventory
                                      ? Icons.inventory_2_outlined
                                      : dest == PosModuleDestination.purchasing
                                          ? Icons.local_shipping_outlined
                                          : dest == PosModuleDestination.crm
                                              ? Icons.people_outline
                                              : Icons.account_balance_outlined,
                            ),
                            selectedIcon: Icon(
                              dest == PosModuleDestination.posCheckout
                                  ? Icons.point_of_sale
                                  : dest == PosModuleDestination.inventory
                                      ? Icons.inventory_2
                                      : dest == PosModuleDestination.purchasing
                                          ? Icons.local_shipping
                                          : dest == PosModuleDestination.crm
                                              ? Icons.people
                                              : Icons.account_balance,
                            ),
                            label: dest.title.split(' ').first,
                          ),
                        )
                        .toList(),
                  )
                : null,
          );
        },
      ),
    );
  }
}
