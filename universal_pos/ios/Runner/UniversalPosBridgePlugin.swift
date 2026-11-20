import Foundation
import Flutter
import LocalAuthentication
import CoreNFC
import Network
import UIKit

public class UniversalPosBridgePlugin: NSObject, FlutterPlugin {
    public static func register(with registrar: FlutterPluginRegistrar) {
        let channel = FlutterMethodChannel(
            name: "dev.flutter.pigeon.universal_pos.host",
            binaryMessenger: registrar.messenger()
        )
        let instance = UniversalPosBridgePlugin()
        registrar.addMethodCallDelegate(instance, channel: channel)
    }

    public func handle(_ call: FlutterMethodCall, result: @escaping FlutterResult) {
        let args = call.arguments as? [String: Any] ?? [:]
        let opId = args["operationId"] as? String ?? ""

        switch call.method {
        case "dev.flutter.pigeon.universal_pos.DeviceManagementBridge.getDiagnostics":
            result([
                "operationId": opId,
                "platform": "ios",
                "deviceModel": UIDevice.current.model,
                "osVersion": "iOS \(UIDevice.current.systemVersion)",
                "appId": Bundle.main.bundleIdentifier ?? "space.altavox.universalpos",
                "online": true,
                "transport": "WIFI_OR_CELLULAR",
                "batteryPercent": Int(max(0, UIDevice.current.batteryLevel * 100))
            ])
        case "dev.flutter.pigeon.universal_pos.BiometricBridge.checkCapabilities":
            let context = LAContext()
            var authError: NSError?
            let canBio = context.canEvaluatePolicy(.deviceOwnerAuthenticationWithBiometrics, error: &authError)
            let canPass = context.canEvaluatePolicy(.deviceOwnerAuthentication, error: nil)
            result([
                "operationId": opId,
                "biometricHardwareAvailable": canBio,
                "deviceSecureLockEnabled": canPass,
                "permissionGranted": canBio
            ])
        case "dev.flutter.pigeon.universal_pos.NFCBridge.getCapabilities":
            let available = NFCNDEFReaderSession.readingAvailable
            result([
                "operationId": opId,
                "hardwarePresent": available,
                "nfcEnabled": available,
                "permissionDeclared": available
            ])
        case "dev.flutter.pigeon.universal_pos.PrinterBridge.printEscPos":
            guard let host = args["networkHost"] as? String, !host.isEmpty,
                  let portVal = args["networkPort"] as? UInt16 else {
                result([
                    "operationId": opId,
                    "confirmed": false,
                    "error": ["code": "NOT_CONFIGURED", "message": "Configure AirPrint or ESC/POS TCP printer host"]
                ])
                return
            }
            guard let port = NWEndpoint.Port(rawValue: portVal),
                  let typedData = args["escPosPayload"] as? FlutterStandardTypedData else {
                result(["operationId": opId, "confirmed": false])
                return
            }
            let conn = NWConnection(host: NWEndpoint.Host(host), port: port, using: .tcp)
            conn.stateUpdateHandler = { state in
                if case .ready = state {
                    conn.send(content: typedData.data, completion: .contentProcessed { err in
                        conn.cancel()
                        if let err = err {
                            result(["operationId": opId, "confirmed": false, "error": ["code": "DISCONNECTED", "message": err.localizedDescription]])
                        } else {
                            result(["operationId": opId, "confirmed": true, "bytesTransferred": typedData.data.count])
                        }
                    })
                } else if case .failed(let err) = state {
                    conn.cancel()
                    result(["operationId": opId, "confirmed": false, "error": ["code": "DISCONNECTED", "message": err.localizedDescription]])
                }
            }
            conn.start(queue: .global())
        default:
            result(["operationId": opId, "platform": "ios", "unsupportedOnChannel": call.method])
        }
    }
}
