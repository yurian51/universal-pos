package space.altavox.universal_pos

import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.nfc.NfcAdapter
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.InetSocketAddress
import java.net.Socket

object AndroidHostBridgeRouter {
    suspend fun dispatch(
        context: Context,
        method: String,
        args: Map<String, Any?>
    ): Map<String, Any?> = withContext(Dispatchers.IO) {
        val opId = (args["operationId"] as? String).orEmpty()
        when (method) {
            "dev.flutter.pigeon.universal_pos.DeviceManagementBridge.getDiagnostics" -> {
                val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                val caps = cm?.activeNetwork?.let { cm.getNetworkCapabilities(it) }
                val online = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
                val transport = when {
                    caps == null -> "NONE"
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "WIFI"
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "CELLULAR"
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "ETHERNET"
                    else -> "OTHER"
                }
                mapOf(
                    "operationId" to opId,
                    "platform" to "android",
                    "deviceModel" to "${Build.MANUFACTURER} ${Build.MODEL}".trim(),
                    "osVersion" to "Android ${Build.VERSION.RELEASE}",
                    "appId" to context.packageName,
                    "online" to online,
                    "transport" to transport
                )
            }
            "dev.flutter.pigeon.universal_pos.PrinterBridge.printEscPos" -> {
                val transport = (args["transport"] as? String).orEmpty()
                val payload = args["escPosPayload"] as? ByteArray ?: ByteArray(0)
                if (payload.isEmpty()) {
                    return@withContext errorMap(opId, "INVALID_ARGUMENT", "Payload is empty")
                }
                if (transport.equals("networkTcp", ignoreCase = true) || transport.equals("NETWORK_TCP", ignoreCase = true)) {
                    val host = (args["networkHost"] as? String).orEmpty()
                    val port = (args["networkPort"] as? Number)?.toInt() ?: 9100
                    runCatching {
                        Socket().use { socket ->
                            socket.connect(InetSocketAddress(host, port), 3000)
                            socket.getOutputStream().write(payload)
                            socket.getOutputStream().flush()
                        }
                        mapOf(
                            "operationId" to opId,
                            "confirmed" to true,
                            "bytesTransferred" to payload.size,
                            "confirmationMessage" to "Flushed ${payload.size} bytes to $host:$port"
                        )
                    }.getOrElse { ex ->
                        errorMap(opId, "DISCONNECTED", ex.localizedMessage ?: "TCP print failed")
                    }
                } else {
                    errorMap(opId, "NOT_CONFIGURED", "Bind paired USB/Bluetooth printer in Kotlin engine")
                }
            }
            "dev.flutter.pigeon.universal_pos.NFCBridge.getCapabilities" -> {
                val adapter = NfcAdapter.getDefaultAdapter(context)
                mapOf(
                    "operationId" to opId,
                    "hardwarePresent" to (adapter != null),
                    "nfcEnabled" to (adapter?.isEnabled == true),
                    "permissionDeclared" to context.packageManager.hasSystemFeature(PackageManager.FEATURE_NFC)
                )
            }
            else -> mapOf("operationId" to opId, "routedChannel" to method)
        }
    }

    private fun errorMap(opId: String, code: String, msg: String): Map<String, Any?> = mapOf(
        "operationId" to opId,
        "confirmed" to false,
        "error" to mapOf("code" to code, "message" to msg, "retryable" to true)
    )
}
