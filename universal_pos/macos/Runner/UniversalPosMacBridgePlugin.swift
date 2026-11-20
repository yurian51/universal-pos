import Cocoa
import FlutterMacOS
import LocalAuthentication
import Network

public class UniversalPosMacBridgePlugin: NSObject, FlutterPlugin {
    public static func register(with registrar: FlutterPluginRegistrar) {
        let channel = FlutterMethodChannel(
            name: "dev.flutter.pigeon.universal_pos.host",
            binaryMessenger: registrar.messenger
        )
        let instance = UniversalPosMacBridgePlugin()
        registrar.addMethodCallDelegate(instance, channel: channel)
    }

    public func handle(_ call: FlutterMethodCall, result: @escaping FlutterResult) {
        let args = call.arguments as? [String: Any] ?? [:]
        let opId = args["operationId"] as? String ?? ""

        switch call.method {
        case "dev.flutter.pigeon.universal_pos.DeviceManagementBridge.getDiagnostics":
            let ver = ProcessInfo.processInfo.operatingSystemVersionString
            result([
                "operationId": opId,
                "platform": "macos",
                "deviceModel": Host.current().localizedName ?? "Mac POS",
                "osVersion": "macOS \(ver)",
                "online": true,
                "transport": "ETHERNET_OR_WIFI"
            ])
        case "dev.flutter.pigeon.universal_pos.BiometricBridge.checkCapabilities":
            let ctx = LAContext()
            let canBio = ctx.canEvaluatePolicy(.deviceOwnerAuthenticationWithBiometrics, error: nil)
            result([
                "operationId": opId,
                "biometricHardwareAvailable": canBio,
                "deviceSecureLockEnabled": ctx.canEvaluatePolicy(.deviceOwnerAuthentication, error: nil),
                "permissionGranted": canBio
            ])
        default:
            result(["operationId": opId, "platform": "macos", "routed": call.method])
        }
    }
}
