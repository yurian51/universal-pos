package space.altavox.pos

/**
 * Real-time connectivity state for Point of Sale receipt printers (Bluetooth and USB).
 */
enum class PrinterConnectionStatus(val label: String) {
    CONNECTED("Connected"),
    DISCONNECTED("Disconnected"),
    BUSY("Busy")
}
