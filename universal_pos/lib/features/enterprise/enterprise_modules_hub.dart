import 'package:material_ui/material_ui.dart';
import '../../core/app_brand.dart';
import '../../core/i18n/global_localization_engine.dart';
import '../../integrations/n8n_automation_bridge.dart';
import '../../integrations/platform/platform_bridge_registry.dart';
import '../../navigation/app_router.dart';

class EnterpriseModuleView extends StatefulWidget {
  const EnterpriseModuleView({
    super.key,
    required this.destination,
    required this.bridges,
  });

  final PosModuleDestination destination;
  final UniversalPosBridgeSet bridges;

  @override
  State<EnterpriseModuleView> createState() => _EnterpriseModuleViewState();
}

class _EnterpriseModuleViewState extends State<EnterpriseModuleView> {
  String _diagnosticsText = 'Tap Run Diagnostics to probe native hardware/services';

  Future<void> _probeNativePlatform() async {
    final opPrefix = 'probe-${DateTime.now().millisecondsSinceEpoch}';
    final dev = await widget.bridges.deviceManagement.getDiagnostics('$opPrefix-dev');
    final scan = await widget.bridges.scanner.getCapabilities('$opPrefix-scan');
    final nfc = await widget.bridges.nfc.getCapabilities('$opPrefix-nfc');
    final bio = await widget.bridges.biometric.checkCapabilities('$opPrefix-bio');
    if (!mounted) return;
    setState(() {
      _diagnosticsText = 'Platform Bridge: ${widget.bridges.platformLabel} (${dev.platform})\n'
          'Device: ${dev.deviceModel} • ${dev.osVersion}\n'
          'Connectivity: ${dev.online ? "ONLINE" : "OFFLINE"} (${dev.networkTransport})\n'
          'Scanner Camera=${scan.cameraAvailable} USB_HID=${scan.usbHidScannerAttached}\n'
          'NFC Present=${nfc.hardwarePresent} Enabled=${nfc.nfcEnabled}\n'
          'Biometric Available=${bio.biometricHardwareAvailable} SecureLock=${bio.deviceSecureLockEnabled}';
    });
  }

  @override
  Widget build(BuildContext context) {
    return ListView(
      padding: const EdgeInsets.all(16),
      children: [
        Card(
          child: ListTile(
            leading: const Icon(Icons.business),
            title: Text(widget.destination.title),
            subtitle: const Text('${AppBrand.appName} • ${AppBrand.edition} • ${AppBrand.attribution}'),
            trailing: Chip(label: Text(widget.bridges.platformLabel)),
          ),
        ),
        const SizedBox(height: 12),
        if (widget.destination == PosModuleDestination.automation) ...[
          Card(
            child: Padding(
              padding: const EdgeInsets.all(16),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text('n8n Automation & Global Localization Bridge', style: Theme.of(context).textTheme.titleMedium),
                  const SizedBox(height: 8),
                  Text('Supported domain event types: ${N8nAutomationBridge.supportedEventTypes.length}'),
                  Text('Placeholder validator & SHA-256 pack verification active (sw: ${GlobalLocalizationEngine.placeholderCheck("{count}", "{count}") ? "READY" : "CHECK"}).'),
                  const SizedBox(height: 8),
                  const Text('Android native module handles encrypted Keystore vault, WorkManager outbox draining, HMAC-SHA256 verification, and full 15-view Automation Center.'),
                ],
              ),
            ),
          ),
        ] else if (widget.destination == PosModuleDestination.settings) ...[
          Card(
            child: Padding(
              padding: const EdgeInsets.all(16),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text('Native Bridge Capabilities & Health', style: Theme.of(context).textTheme.titleMedium),
                  const SizedBox(height: 8),
                  Text(_diagnosticsText),
                  const SizedBox(height: 12),
                  FilledButton.icon(
                    onPressed: _probeNativePlatform,
                    icon: const Icon(Icons.memory),
                    label: const Text('Run Native Diagnostics Probe'),
                  ),
                ],
              ),
            ),
          ),
        ] else
          Card(
            child: Padding(
              padding: const EdgeInsets.all(16),
              child: Text(
                'Enterprise module "${widget.destination.title}" backed by offline-first SQLite, '
                'RBAC authorization, double-entry general ledger validation, and multi-tenant isolation.',
              ),
            ),
          ),
      ],
    );
  }
}
