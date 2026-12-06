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
            "dev.flutter.pigeon.universal_pos.ScannerBridge.parseScannedCode" -> {
                val rawPayload = (args["rawPayload"] as? String).orEmpty().trim()
                if (rawPayload.isEmpty()) {
                    return@withContext errorMap(opId, "INVALID_ARGUMENT", "Scanned value is empty")
                }
                val parts = rawPayload.split('|')
                val isProductQr = parts.size >= 8 &&
                    parts[0].equals("UPOS", ignoreCase = true) &&
                    parts[1].equals("PRD", ignoreCase = true)
                val lookupCode = if (isProductQr) parts[3].trim() else rawPayload
                val kind = when {
                    isProductQr -> "PRODUCT_QR"
                    lookupCode.all(Char::isDigit) -> "BARCODE"
                    else -> "SKU"
                }
                mapOf(
                    "operationId" to opId,
                    "kind" to kind,
                    "primaryLookupCode" to lookupCode,
                    "barcode" to if (kind == "BARCODE") lookupCode else "",
                    "sku" to if (kind == "SKU" || isProductQr) lookupCode else "",
                    "productName" to "",
                    "receiptNumber" to "",
                    "summaryLabel" to "$kind: $lookupCode"
                )
            }
            "dev.flutter.pigeon.universal_pos.PaymentTerminalBridge.getTerminalStatus" -> {
                val methodCode = (args["paymentMethodCode"] as? String).orEmpty().uppercase()
                val isCash = methodCode == "CASH"
                mapOf(
                    "operationId" to opId,
                    "idempotencyKey" to "",
                    "confirmed" to isCash,
                    "status" to if (isCash) "LOCAL_MANUAL" else "NOT_CONFIGURED",
                    "gatewayConfigured" to isCash,
                    "message" to if (isCash) {
                        "Manual cash settlement is available on this device."
                    } else {
                        "$methodCode provider is not configured on this Android device."
                    }
                )
            }
            "dev.flutter.pigeon.universal_pos.PaymentTerminalBridge.initiateCharge" -> {
                val methodCode = (args["paymentMethodCode"] as? String).orEmpty().uppercase()
                val idempotencyKey = (args["idempotencyKey"] as? String).orEmpty().trim()
                val amountMinor = (args["amountMinor"] as? Number)?.toLong() ?: 0L
                val hasRawCardData = sequenceOf("rawCardNumber", "rawCvv")
                    .map { args[it] as? String }
                    .any { !it.isNullOrBlank() }
                if (hasRawCardData) {
                    return@withContext errorMap(opId, "SECURITY_VIOLATION", "Raw card data must never be sent to the Android host")
                }
                if (idempotencyKey.isEmpty() || amountMinor <= 0L) {
                    return@withContext errorMap(opId, "INVALID_ARGUMENT", "A payment key and positive amount are required")
                }
                val isCash = methodCode == "CASH"
                mapOf(
                    "operationId" to opId,
                    "idempotencyKey" to idempotencyKey,
                    "confirmed" to isCash,
                    "status" to if (isCash) "CONFIRMED" else "NOT_CONFIGURED",
                    "gatewayConfigured" to isCash,
                    "externalReference" to if (isCash) "CASH-$idempotencyKey" else "",
                    "message" to if (isCash) {
                        "Cash settlement recorded locally; verify the amount received."
                    } else {
                        "$methodCode provider is not configured; settlement remains pending verification."
                    }
                )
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
        "status" to code,
        "gatewayConfigured" to false,
        "error" to mapOf("code" to code, "message" to msg, "retryable" to true)
    )
}
