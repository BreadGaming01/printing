package com.boardified.printing.ui.screens

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.boardified.printing.R
import com.boardified.printing.domain.PrinterInfo
import com.boardified.printing.ui.AppViewModel
import com.boardified.printing.ui.components.BoardifiedScaffold
import com.boardified.printing.ui.components.Divider
import com.boardified.printing.print.PrintLanguage
import com.boardified.printing.print.PrinterCompatibility
import com.boardified.printing.print.PrinterLanguages
import com.boardified.printing.ui.components.SectionHeader
import com.boardified.printing.ui.components.StatusPill
import com.boardified.printing.ui.theme.SuccessGreen
import com.boardified.printing.ui.theme.WarningAmber
import kotlinx.coroutines.launch

@Composable
fun DiagnosticsScreen(
    vm: AppViewModel,
    printerId: String,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val saved by vm.printers.collectAsStateWithLifecycle()
    val discovered by vm.discoveredPrinters.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val printer: PrinterInfo? = saved.firstOrNull { it.id == printerId } ?: discovered.firstOrNull { it.id == printerId }
    var diagnostics by remember { mutableStateOf<AppViewModel.Diagnostics?>(null) }
    var running by remember { mutableStateOf(false) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()

    LaunchedEffect(printer?.id) {
        val target = printer ?: return@LaunchedEffect
        running = true
        diagnostics = vm.diagnose(target)
        running = false
    }
    LaunchedEffect(Unit) { vm.messages.collect { snackbar.showSnackbar(it) } }

    BoardifiedScaffold(
        title = stringResource(R.string.diagnostics_title),
        subtitle = printer?.name,
        onBack = onBack,
        snackbarHostState = snackbar,
        actions = {
            androidx.compose.material3.IconButton(onClick = {
                val target = printer ?: return@IconButton
                running = true
                scope.launch {
                    diagnostics = vm.diagnose(target)
                    running = false
                }
            }) {
                Icon(Icons.Outlined.Refresh, contentDescription = stringResource(R.string.run_diagnostics))
            }
        }
    ) { padding ->
        if (printer == null) {
            Column(
                Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(24.dp)
            ) {
                Text("This printer is no longer available.")
            }
            return@BoardifiedScaffold
        }
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 60.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                CardSection {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(printer.name, style = MaterialTheme.typography.titleMedium)
                            Text(
                                printer.displayModel,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (running) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        } else {
                            StatusPill(
                                text = if (diagnostics?.reachable == true) "Reachable" else "Unreachable",
                                color = if (diagnostics?.reachable == true) SuccessGreen else MaterialTheme.colorScheme.error
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Divider()
                    InfoRow(stringResource(R.string.ip_address), printer.host ?: "—")
                    InfoRow("Port", printer.port.toString())
                    InfoRow(stringResource(R.string.connection_type), printer.kind.name.replace('_', ' '))
                    InfoRow(stringResource(R.string.protocols), if (printer.secure) "IPPS" else "IPP")
                }
            }

            item { SectionHeader(stringResource(R.string.availability)) }
            item {
                CardSection {
                    diagnostics?.let { d ->
                        InfoRow("IPP responded", if (d.ippResponded) "Yes" else "No")
                        d.openPorts.forEach { (port, open) ->
                            InfoRow("TCP $port", if (open) "open" else "closed")
                        }
                        InfoRow("Printer state", d.state.name.lowercase().replaceFirstChar { it.uppercase() })
                        if (d.reasons.isNotEmpty()) {
                            InfoRow(stringResource(R.string.reported_errors), d.reasons.joinToString(", "))
                        }
                    } ?: Text(stringResource(R.string.checking), style = MaterialTheme.typography.bodySmall)
                }
            }

            if (printer.isUsb) {
                item { SectionHeader("USB connection") }
                item {
                    CardSection {
                        val d = diagnostics
                        InfoRow("Device attached", if (d?.reachable == true) "Yes" else "No")
                        InfoRow("Device ID", d?.raw?.get("Device ID") ?: stringResource(R.string.not_available))
                        InfoRow("VID:PID", d?.raw?.get("VID:PID") ?: stringResource(R.string.not_available))
                        InfoRow("Port status", d?.raw?.get("Port status") ?: "Not reported")
                        val languages = d?.capabilities?.documentFormats.orEmpty()
                        val language = PrinterLanguages.classify(languages)
                        val profile = PrinterCompatibility.resolve(
                            model = printer.model,
                            manufacturer = null,
                            vendorId = printer.usbVendorId,
                            productId = printer.usbProductId,
                            language = language
                        )
                        InfoRow("Reported languages", languages.joinToString(", ").ifBlank { "None reported" })
                        InfoRow("Classified as", language.label)
                        InfoRow("Architecture", profile?.architecture?.name?.replace('_', ' ') ?: "Unknown")
                        InfoRow("Model profile", profile?.id ?: "No specific profile")
                        InfoRow("Desktop driver", profile?.desktopDriver ?: "Not applicable")
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "BOARDIFIED sends PCL 5 raster at 300 dpi, or the PDF itself when the printer " +
                                "reports PDF support. A printer that reports neither needs a vendor print service.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            item { SectionHeader(stringResource(R.string.capabilities)) }
            item {
                CardSection {
                    val caps = diagnostics?.capabilities ?: printer.capabilities
                    InfoRow(
                        stringResource(R.string.paper_size),
                        caps.mediaSizes.take(8).joinToString(", ").ifBlank { stringResource(R.string.not_available) }
                    )
                    InfoRow(
                        stringResource(R.string.colour),
                        when (caps.colorSupported) {
                            true -> "Supported"
                            false -> "Monochrome only"
                            null -> stringResource(R.string.not_available)
                        }
                    )
                    InfoRow(
                        stringResource(R.string.duplex),
                        when (caps.duplexSupported) {
                            true -> "Supported"
                            false -> "Not reported"
                            null -> stringResource(R.string.not_available)
                        }
                    )
                    InfoRow(
                        "Document formats",
                        caps.documentFormats.joinToString(", ").ifBlank { stringResource(R.string.not_available) }
                    )
                    InfoRow(
                        stringResource(R.string.toner_status),
                        caps.tonerLevel?.let { "$it%" } ?: "Not reported"
                    )
                }
            }

            item { SectionHeader(stringResource(R.string.driver_status)) }
            item {
                CardSection {
                    val d = diagnostics
                    InfoRow("Installed print services", (d?.printServiceCount ?: 0).toString())
                    InfoRow("HP Print Service Plugin", if (d?.hpPluginInstalled == true) "Installed" else "Not installed")
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(onClick = {
                            runCatching { context.startActivity(Intent(Settings.ACTION_PRINT_SETTINGS)) }
                        }) {
                            Icon(Icons.Outlined.Settings, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.open_print_settings))
                        }
                    }
                }
            }

            item { SectionHeader(stringResource(R.string.compatibility_assessment)) }
            item {
                CardSection {
                    val assessment = buildAssessment(printer, diagnostics)
                    Row(verticalAlignment = Alignment.Top) {
                        Icon(
                            if (diagnostics?.reachable == true) Icons.Outlined.CheckCircle else Icons.Outlined.ErrorOutline,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = if (diagnostics?.reachable == true) SuccessGreen else WarningAmber
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(assessment, style = MaterialTheme.typography.bodyMedium)
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        stringResource(R.string.hp_1005_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (!diagnostics?.log.isNullOrEmpty()) {
                item { SectionHeader("Discovery log") }
                item {
                    CardSection {
                        diagnostics!!.log.takeLast(12).forEach { line ->
                            Text(
                                line,
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = {
                            vm.saveDiscoveredPrinter(printer)
                        },
                        modifier = Modifier.weight(1f)
                    ) { Text(stringResource(R.string.save)) }
                    FilledTonalButton(
                        onClick = { vm.setDefaultPrinter(printer.id) },
                        modifier = Modifier.weight(1f)
                    ) { Text(stringResource(R.string.set_default)) }
                }
            }
        }
    }
}

@Composable
private fun CardSection(content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .background(MaterialTheme.colorScheme.surface)
            .padding(16.dp),
        content = content
    )
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.Top
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
        Text(
            value,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.weight(1.2f)
        )
    }
}

private fun buildAssessment(printer: PrinterInfo, diagnostics: AppViewModel.Diagnostics?): String {
    val d = diagnostics ?: return "Run diagnostics to verify this printer."
    val model = (printer.model ?: "") + " " + (d.capabilities.makeAndModel ?: "")
    val hostBased = model.contains("1005", true) || model.contains("1018", true) || model.contains("1020", true)
    if (printer.isUsb) {
        val languages = d.capabilities.documentFormats
        return when {
            !d.reachable ->
                "The USB printer is not attached or USB access has not been granted. Plug it in with an OTG adapter, then grant access on the Printers screen."
            languages.any { it.contains("pcl", true) } ->
                "Attached over USB and reporting PCL support. BOARDIFIED sends enhanced 300 dpi PCL 5 raster pages directly over the cable."
            languages.any { it.contains("pdf", true) } ->
                "Attached over USB and reporting PDF support. BOARDIFIED sends the prepared PDF directly over the cable."
            else -> {
                val language = PrinterLanguages.classify(languages)
                val profile = PrinterCompatibility.resolve(
                    model = printer.model,
                    manufacturer = null,
                    vendorId = printer.usbVendorId,
                    productId = printer.usbProductId,
                    language = language
                )
                when {
                    language is PrintLanguage.HostBased ->
                        "${profile?.id?.replace('-', ' ') ?: "This printer"} reports ${language.host.token}, a " +
                            "host-based language. The printer has no PCL or PDF interpreter, so BOARDIFIED will not " +
                            "send it page data. Print through the Android print service, or through a print host " +
                            "running ${profile?.desktopDriver ?: language.host.desktopDriver}."
                    hostBased ->
                        "This printer is host-based and reports no PCL or PDF language, so it cannot be driven over raw USB."
                    else ->
                        "The printer is attached but reports no page description language BOARDIFIED can send. Use a vendor print service."
                }
            }
        }
    }
    return when {
        d.ippResponded && d.capabilities.supportsPdf ->
            "IPP is reachable and the printer accepts PDF documents. BOARDIFIED can print directly and verify job progress."
        d.ippResponded && hostBased ->
            "The printer answers IPP but reports no PDF support. The HP LaserJet 1005 family is host-based, so it needs the HP Print Service Plugin (or a print server). BOARDIFIED will hand the job to the Android print framework, which is the supported path."
        d.ippResponded ->
            "IPP is reachable. BOARDIFIED will enhance the pages and hand the job to the Android print framework so the installed print service can render it."
        d.reachable ->
            "A TCP port answers but IPP did not. The printer may only accept raw/PCL jobs. Use the Android print dialog with a manufacturer print service."
        else ->
            "No response on the network. Check that the printer is powered on and on the same Wi-Fi network, then retry. USB-only connections need an OTG adapter and a compatible print service."
    }
}
