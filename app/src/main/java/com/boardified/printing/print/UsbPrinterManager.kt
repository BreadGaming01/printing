package com.boardified.printing.print

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.boardified.printing.domain.UsbPrinter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume

/**
 * USB OTG printer support through the Android USB host API. Devices are listed only when
 * they expose a printer-class interface, and their page description languages are read
 * from the printer's own IEEE-1284 device ID. Nothing is enabled from guesswork: printing
 * over USB requires the printer to report PCL or PDF support.
 */
class UsbPrinterManager(private val context: Context) {

    private val usbManager: UsbManager? = context.getSystemService(UsbManager::class.java)
    private val identities = HashMap<Int, UsbDeviceId?>()

    companion object {
        const val ACTION_USB_PERMISSION = "com.boardified.printing.USB_PERMISSION"
    }

    fun isSupported(): Boolean = usbManager != null

    fun printers(): List<UsbPrinter> {
        val manager = usbManager ?: return emptyList()
        return manager.deviceList.values.mapNotNull { device ->
            if (UsbPrinterConnection.findPrinterInterface(device) == null) return@mapNotNull null
            val permitted = manager.hasPermission(device)
            val identity = if (permitted) identityOf(device) else identities[device.deviceId]
            val status = if (permitted) runCatching { readStatus(device) }.getOrNull() else null
            UsbPrinter(
                deviceId = device.deviceId.toString(),
                deviceName = device.productName ?: device.deviceName,
                vendorId = device.vendorId,
                productId = device.productId,
                manufacturer = device.manufacturerName ?: identity?.manufacturer,
                hasPermission = permitted,
                interfaceCount = device.interfaceCount,
                model = identity?.model,
                serial = runCatching { device.serialNumber }.getOrNull(),
                deviceIdString = identity?.raw,
                commandSets = identity?.commandSets.orEmpty(),
                supportsPcl = identity?.supportsPcl ?: false,
                supportsPdf = identity?.supportsPdf ?: false,
                statusText = status?.describe(),
                portStatusRaw = status?.raw,
                twoWay = hasBulkIn(device)
            )
        }.sortedBy { it.displayName }
    }

    fun findDevice(deviceId: Int): UsbDevice? =
        usbManager?.deviceList?.values?.firstOrNull { it.deviceId == deviceId }

    /** Finds a device by its current id, falling back to the USB vendor/product pair. */
    fun resolveDevice(deviceId: Int?, vendorId: Int?, productId: Int?): UsbDevice? {
        val devices = usbManager?.deviceList?.values.orEmpty()
        return devices.firstOrNull { deviceId != null && it.deviceId == deviceId }
            ?: devices.firstOrNull {
                vendorId != null && productId != null && it.vendorId == vendorId && it.productId == productId
            }
    }

    fun hasPermission(device: UsbDevice): Boolean = usbManager?.hasPermission(device) == true

    /** Reads the IEEE-1284 identity, caching it per device so refresh stays cheap. */
    private fun identityOf(device: UsbDevice): UsbDeviceId? {
        if (identities.containsKey(device.deviceId)) return identities[device.deviceId]
        val identity = UsbPrinterConnection.open(context, device).mapCatching { connection ->
            connection.use {
                it.readDeviceId() ?: UsbDeviceId.fromDescriptors(device.manufacturerName, device.productName)
            }
        }.getOrNull()
        identities[device.deviceId] = identity
        return identity
    }

    private fun readStatus(device: UsbDevice): UsbPortStatus? =
        UsbPrinterConnection.open(context, device).mapCatching { connection ->
            connection.use { it.readPortStatus() }
        }.getOrNull()

    /** Opens a live connection for a saved USB printer. */
    fun open(device: UsbDevice): Result<UsbPrinterConnection> = UsbPrinterConnection.open(context, device)

    fun status(device: UsbDevice): UsbPortStatus? = readStatus(device)

    fun identity(device: UsbDevice): UsbDeviceId? = identityOf(device)

    /** Re-reads the identity, bypassing the cache, for the diagnostics screen. */
    fun identify(device: UsbDevice): UsbPrinter? {
        identities.remove(device.deviceId)
        return printers().firstOrNull { it.deviceId == device.deviceId.toString() }
    }

    private fun hasBulkIn(device: UsbDevice): Boolean {
        val intf = UsbPrinterConnection.findPrinterInterface(device) ?: return false
        for (i in 0 until intf.endpointCount) {
            val endpoint = intf.getEndpoint(i)
            if (endpoint.direction == UsbConstants.USB_DIR_IN &&
                endpoint.type == UsbConstants.USB_ENDPOINT_XFER_BULK
            ) return true
        }
        return false
    }

    suspend fun requestPermission(deviceId: Int): Boolean = withContext(Dispatchers.Main) {
        val manager = usbManager ?: return@withContext false
        val device = findDevice(deviceId) ?: return@withContext false
        if (manager.hasPermission(device)) return@withContext true
        suspendCancellableCoroutine { continuation ->
            val receiver = object : BroadcastReceiver() {
                override fun onReceive(ctx: Context, intent: Intent) {
                    if (intent.action != ACTION_USB_PERMISSION) return
                    runCatching { context.unregisterReceiver(this) }
                    val granted = intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false)
                    if (continuation.isActive) continuation.resume(granted)
                }
            }
            val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.RECEIVER_NOT_EXPORTED
            } else 0
            ContextCompat.registerReceiver(context, receiver, IntentFilter(ACTION_USB_PERMISSION), flags)
            val permissionIntent = PendingIntent.getBroadcast(
                context,
                0,
                Intent(ACTION_USB_PERMISSION).setPackage(context.packageName),
                PendingIntent.FLAG_MUTABLE
            )
            continuation.invokeOnCancellation { runCatching { context.unregisterReceiver(receiver) } }
            manager.requestPermission(device, permissionIntent)
        }
    }

    /** Clears cached identities, e.g. after a device is unplugged or re-granted. */
    fun invalidate(deviceId: Int? = null) {
        if (deviceId == null) identities.clear() else identities.remove(deviceId)
    }
}
