package com.otherwurld.g9

import android.hardware.usb.*
import com.otherwurld.g9.protocol.Transport

/** What kind of device the controller is posing as; it changes with its mode. */
enum class PadMode { ANDROID, XBOX, DS5 }

const val GAMESIR = 0x3537
val g9Products = mapOf(0x1136 to "Legion G9 (2026)", 0x1134 to "Legion G9 (2025)", 0x1161 to "Legion G9 Wuji")

fun modeOf(vendor: Int, product: Int, name: String?, maker: String?): PadMode? = when {
    vendor == GAMESIR && product in g9Products -> PadMode.ANDROID
    vendor == 0x054C && product == 0x0CE6 && name.orEmpty().contains("Legion") -> PadMode.DS5
    vendor == 0x045E && product == 0x028E && maker.orEmpty().trim() == "2.4G" -> PadMode.XBOX
    else -> null
}

fun UsbDevice.padMode() = modeOf(vendorId, productId, productName, manufacturerName)

/** The configuration channel: the second HID interface, separate from the one games read. */
class UsbTransport private constructor(
    private val conn: UsbDeviceConnection, private val iface: UsbInterface,
    private val input: UsbEndpoint, private val output: UsbEndpoint,
) : Transport, AutoCloseable {
    private val buf = ByteArray(64)

    override fun send(frame: ByteArray) = conn.bulkTransfer(output, frame, frame.size, 400) == frame.size
    override fun receive(timeoutMs: Int): ByteArray? {
        val n = conn.bulkTransfer(input, buf, buf.size, timeoutMs.coerceAtLeast(1))
        return if (n > 0) buf.copyOf(n) else null
    }
    override fun close() { conn.releaseInterface(iface); conn.close() }

    companion object {
        fun open(usb: UsbManager, dev: UsbDevice): UsbTransport? {
            fun UsbInterface.end(dir: Int) = (0 until endpointCount).map { getEndpoint(it) }.firstOrNull { it.direction == dir }
            // With headphones plugged in, audio interfaces come first, so go by class and not by number.
            val iface = (0 until dev.interfaceCount).map { dev.getInterface(it) }
                .filter { it.interfaceClass == UsbConstants.USB_CLASS_HID && it.end(UsbConstants.USB_DIR_IN) != null && it.end(UsbConstants.USB_DIR_OUT) != null }
                .takeIf { it.size >= 2 }?.last() ?: return null
            // Android throws, and doesn't return null, if the controller left or its permission ended a moment ago.
            val conn = try { usb.openDevice(dev) } catch (_: IllegalArgumentException) { null } catch (_: SecurityException) { null } ?: return null
            if (!conn.claimInterface(iface, true)) { conn.close(); return null }
            return UsbTransport(conn, iface, iface.end(UsbConstants.USB_DIR_IN)!!, iface.end(UsbConstants.USB_DIR_OUT)!!)
        }
    }
}
