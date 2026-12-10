package com.boardified.printing.print

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbInterface
import android.hardware.usb.UsbManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.boardified.printing.domain.UsbPrinter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume

/**
 * USB OTG printer support through the Android USB host API. Only devices exposing a
 * printer-class interface are listed. Direct USB printing requires printer-ready data
 * (PCL/PostScript/PDF); host-based printers such as the HP LaserJet 1005 need a vendor
 * print service instead, which the diagnostics screen explains.
 */
class UsbPrinterManager(private val context: Context) {

    private val usbManager: UsbManager? = context.getSystemService(UsbManager::class.java)

    companion object {
        const val ACTION_USB_PERMISSION = "com.boardified.printing.USB_PERMISSION"
    }

    fun isSupported(): Boolean = usbManager != null

    fun printers(): List<UsbPrinter> {
        val manager = usbManager ?: return emptyList()
        return manager.deviceList.values.mapNotNull { device ->
            val printerInterface = findPrinterInterface(device) ?: return@mapNotNull null
            UsbPrinter(
                deviceId = device.deviceId.toString(),
                deviceName = device.productName ?: device.deviceName,
                vendorId = device.vendorId,
                productId = device.productId,
                manufacturer = device.manufacturerName,
                hasPermission = manager.hasPermission(device),
                interfaceCount = device.interfaceCount
            )
        }
    }

    fun findDevice(deviceId: Int): UsbDevice? = usbManager?.deviceList?.values?.firstOrNull { it.deviceId == deviceId }

    private fun findPrinterInterface(device: UsbDevice): UsbInterface? {
        for (i in 0 until device.interfaceCount) {
            val intf = device.getInterface(i)
            if (intf.interfaceClass == UsbConstants.USB_CLASS_PRINTER) return intf
        }
        return null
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
}
