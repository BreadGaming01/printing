package com.boardified.printing.print

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import com.boardified.printing.domain.PrinterCapabilities
import com.boardified.printing.domain.PrinterInfo
import com.boardified.printing.domain.PrinterKind
import com.boardified.printing.domain.PrinterState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.InetSocketAddress
import java.net.Socket

/**
 * Discovers printers through DNS-SD (mDNS), probes them over IPP for real capabilities and
 * enumerates Android print services. A printer is only surfaced as reachable after a
 * successful network response.
 */
class PrinterDiscovery(private val context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val nsdManager: NsdManager? = context.getSystemService(NsdManager::class.java)

    private val found = MutableStateFlow<Map<String, PrinterInfo>>(emptyMap())
    val printers: StateFlow<Map<String, PrinterInfo>> = found.asStateFlow()

    private val scanningState = MutableStateFlow(false)
    val scanning: StateFlow<Boolean> = scanningState.asStateFlow()

    private val logState = MutableStateFlow<List<String>>(emptyList())
    val diagnosticsLog: StateFlow<List<String>> = logState.asStateFlow()

    private val listeners = mutableListOf<NsdManager.DiscoveryListener>()
    private var scanJob: Job? = null

    private val serviceTypes = listOf(
        "_ipp._tcp.",
        "_ipps._tcp.",
        "_pdl-datastream._tcp.",
        "_printer._tcp."
    )

    fun startScan() {
        if (scanningState.value) return
        scanningState.value = true
        log("Starting DNS-SD discovery")
        scanJob = scope.launch {
            val manager = nsdManager ?: run {
                log("DNS-SD is not available on this device")
                scanningState.value = false
                return@launch
            }
            for (type in serviceTypes) {
                val listener = object : NsdManager.DiscoveryListener {
                    override fun onDiscoveryStarted(serviceType: String) = log("Scanning $serviceType")
                    override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                        log("Cannot scan $serviceType (error $errorCode)")
                    }

                    override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) = Unit
                    override fun onDiscoveryStopped(serviceType: String) = Unit
                    override fun onServiceLost(serviceInfo: NsdServiceInfo) {
                        val key = serviceInfo.serviceName
                        found.value = found.value.filterValues { it.serviceName != key }
                        log("Lost ${serviceInfo.serviceName}")
                    }

                    override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                        resolve(serviceInfo, type)
                    }
                }
                listeners.add(listener)
                runCatching { manager.discoverServices(type, NsdManager.PROTOCOL_DNS_SD, listener) }
                    .onFailure { log("Discovery failed for $type: ${it.message}") }
            }
            delay(5000)
            stopListeners()
            scanningState.value = false
            log("Discovery finished: ${found.value.size} printer(s)")
        }
    }

    fun stopScan() {
        scanJob?.cancel()
        stopListeners()
        scanningState.value = false
    }

    private fun stopListeners() {
        val manager = nsdManager ?: return
        for (listener in listeners) {
            runCatching { manager.stopServiceDiscovery(listener) }
        }
        listeners.clear()
    }

    @Suppress("DEPRECATION")
    private fun resolve(serviceInfo: NsdServiceInfo, type: String) {
        val manager = nsdManager ?: return
        runCatching {
            manager.resolveService(serviceInfo, object : NsdManager.ResolveListener {
                override fun onResolveFailed(info: NsdServiceInfo, errorCode: Int) {
                    log("Cannot resolve ${info.serviceName} (error $errorCode)")
                }

                override fun onServiceResolved(info: NsdServiceInfo) {
                    val host = info.host?.hostAddress ?: return
                    val attributes = info.attributes.orEmpty().mapValues { String(it.value, Charsets.UTF_8) }
                    scope.launch {
                        val path = attributes["rp"]?.let { if (it.startsWith("/")) it else "/$it" }
                        val printer = buildPrinter(host, info.port, path, info.serviceName, type, attributes)
                        found.value = found.value + (printer.id to printer)
                        log("Found ${printer.name} at $host:${printer.port}")
                    }
                }
            })
        }.onFailure { log("Resolve error: ${it.message}") }
    }

    private suspend fun buildPrinter(
        host: String,
        port: Int,
        path: String?,
        serviceName: String,
        type: String,
        attributes: Map<String, String>
    ): PrinterInfo {
        val candidates = buildList {
            path?.let { add(it) }
            add("/ipp/print")
            add("/")
            add("/ipp")
            add("/printers")
        }.distinct()
        for (candidate in candidates) {
            val probe = IppClient.probe(host, 631, candidate, secure = false)
            if (probe.isSuccess) {
                val result = probe.getOrThrow()
                val model = attributes["ty"] ?: attributes["usb_MDL"] ?: result.capabilities.makeAndModel
                return PrinterInfo(
                    id = "ipp://$host:631$candidate",
                    name = result.printerName ?: attributes["ty"] ?: serviceName,
                    model = model,
                    host = host,
                    port = 631,
                    kind = PrinterKind.NETWORK_IPP,
                    serviceName = serviceName,
                    capabilities = result.capabilities,
                    reachable = true,
                    state = result.state,
                    statusText = result.statusMessage,
                    ippPath = candidate,
                    lastSeen = System.currentTimeMillis()
                )
            }
        }
        if (type.startsWith("_ipps")) {
            val probe = IppClient.probe(host, 631, path ?: "/ipp/print", secure = true)
            if (probe.isSuccess) {
                val result = probe.getOrThrow()
                return PrinterInfo(
                    id = "ipps://$host:631${path ?: "/ipp/print"}",
                    name = result.printerName ?: serviceName,
                    model = attributes["ty"],
                    host = host,
                    port = 631,
                    kind = PrinterKind.NETWORK_IPP,
                    serviceName = serviceName,
                    capabilities = result.capabilities,
                    reachable = true,
                    state = result.state,
                    secure = true,
                    ippPath = path ?: "/ipp/print"
                )
            }
        }
        val rawOpen = tcpProbe(host, if (port > 0) port else 9100)
        return PrinterInfo(
            id = "raw://$host:${if (port > 0) port else 9100}",
            name = serviceName,
            model = attributes["ty"] ?: attributes["usb_MDL"],
            host = host,
            port = if (port > 0) port else 9100,
            kind = PrinterKind.NETWORK_RAW,
            serviceName = serviceName,
            capabilities = PrinterCapabilities(makeAndModel = attributes["ty"]),
            reachable = rawOpen,
            state = if (rawOpen) PrinterState.UNKNOWN else PrinterState.OFFLINE,
            statusText = if (rawOpen) "Port open — IPP not available" else "No response",
            lastSeen = System.currentTimeMillis()
        )
    }

    /** Adds a printer by IP address or hostname. Returns null when nothing answers. */
    suspend fun addManual(hostInput: String, portInput: Int? = null): PrinterInfo? = withContext(Dispatchers.IO) {
        val host = hostInput.trim().removePrefix("ipp://").removePrefix("ipps://")
            .substringBefore("/").substringBefore(":")
        if (host.isBlank()) return@withContext null
        val ports = listOfNotNull(portInput, 631, 80).distinct()
        val paths = listOf("/ipp/print", "/", "/ipp", "/printers")
        for (port in ports) {
            for (path in paths) {
                val probe = IppClient.probe(host, port, path, secure = false)
                if (probe.isSuccess) {
                    val result = probe.getOrThrow()
                    val printer = PrinterInfo(
                        id = "ipp://$host:$port$path",
                        name = result.printerName ?: "Printer $host",
                        model = result.capabilities.makeAndModel,
                        host = host,
                        port = port,
                        kind = PrinterKind.NETWORK_IPP,
                        capabilities = result.capabilities,
                        reachable = true,
                        state = result.state,
                        statusText = result.statusMessage,
                        ippPath = path
                    )
                    found.value = found.value + (printer.id to printer)
                    log("Added ${printer.name} ($host:$port)")
                    return@withContext printer
                }
            }
        }
        // Fall back to a saved, unverified entry so the user can retry later.
        val rawPort = portInput ?: 9100
        val open = tcpProbe(host, rawPort)
        val printer = PrinterInfo(
            id = "raw://$host:$rawPort",
            name = "Printer $host",
            host = host,
            port = rawPort,
            kind = PrinterKind.NETWORK_RAW,
            reachable = open,
            state = if (open) PrinterState.UNKNOWN else PrinterState.OFFLINE,
            statusText = if (open) "Port $rawPort open — IPP did not respond" else "No response"
        )
        found.value = found.value + (printer.id to printer)
        printer
    }

    /** Re-probes a saved printer. */
    suspend fun refresh(printer: PrinterInfo): PrinterInfo = withContext(Dispatchers.IO) {
        val host = printer.host ?: return@withContext printer.copy(reachable = false, state = PrinterState.OFFLINE)
        val path = printer.ippPath.ifBlank { "/ipp/print" }
        val probe = IppClient.probe(host, printer.port, path, printer.secure)
        if (probe.isSuccess) {
            val result = probe.getOrThrow()
            printer.copy(
                name = result.printerName ?: printer.name,
                capabilities = result.capabilities,
                reachable = true,
                state = result.state,
                statusText = result.statusMessage,
                lastSeen = System.currentTimeMillis()
            )
        } else {
            val open = tcpProbe(host, printer.port)
            printer.copy(
                reachable = open,
                state = if (open) PrinterState.UNKNOWN else PrinterState.OFFLINE,
                statusText = if (open) "Port open — IPP did not respond" else "No response",
                lastSeen = System.currentTimeMillis()
            )
        }
    }

    suspend fun tcpProbe(host: String, port: Int, timeoutMs: Int = 1200): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(host, port), timeoutMs)
                true
            }
        }.getOrDefault(false)
    }

    /**
     * Enumerates installed Android print services. The public API exposes them through
     * PackageManager rather than PrintManager.getPrintServices, whose return type is hidden.
     */
    @Suppress("DEPRECATION")
    fun printServices(): List<AndroidPrintService> {
        val pm = context.packageManager
        return try {
            pm.queryIntentServices(android.content.Intent(PRINT_SERVICE_ACTION), 0).mapNotNull { info ->
                val service = info.serviceInfo ?: return@mapNotNull null
                val app = service.applicationInfo
                AndroidPrintService(
                    id = "${service.packageName}/${service.name}",
                    name = info.loadLabel(pm).toString(),
                    packageName = service.packageName,
                    enabled = service.enabled && (app?.enabled ?: true)
                )
            }
        } catch (t: Throwable) {
            emptyList()
        }
    }

    private companion object {
        const val PRINT_SERVICE_ACTION = "android.printservice.PrintService"
    }

    private fun log(message: String) {
        logState.value = (logState.value + message).takeLast(60)
    }

    data class AndroidPrintService(
        val id: String,
        val name: String,
        val packageName: String?,
        val enabled: Boolean
    )
}
