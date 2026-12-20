package com.boardified.printing.ui.screens

import android.content.BroadcastReceiver
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbManager
import android.provider.Settings
import android.net.Uri
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Cable
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.Usb
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.boardified.printing.R
import com.boardified.printing.domain.PrinterInfo
import com.boardified.printing.domain.PrinterState
import com.boardified.printing.ui.AppViewModel
import com.boardified.printing.ui.components.BoardifiedScaffold
import com.boardified.printing.ui.components.EmptyState
import com.boardified.printing.ui.components.SectionHeader
import com.boardified.printing.ui.components.StatusPill
import com.boardified.printing.ui.theme.BrandGradientColors
import com.boardified.printing.print.PrintLanguage
import com.boardified.printing.ui.theme.SuccessGreen
import com.boardified.printing.ui.theme.WarningAmber

@Composable
fun PrintersScreen(
    vm: AppViewModel,
    onOpenDiagnostics: (String) -> Unit
) {
    val context = LocalContext.current
    val saved by vm.printers.collectAsStateWithLifecycle()
    val discovered by vm.discoveredPrinters.collectAsStateWithLifecycle()
    val scanning by vm.scanning.collectAsStateWithLifecycle()
    val printServices by vm.printServices.collectAsStateWithLifecycle()
    val usbPrinters by vm.usbPrinters.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    var addDialog by remember { mutableStateOf(false) }
    var host by remember { mutableStateOf("") }
    var port by remember { mutableStateOf("") }
    var addBusy by remember { mutableStateOf(false) }
    var deleteTarget by remember { mutableStateOf<PrinterInfo?>(null) }

    LaunchedEffect(Unit) {
        vm.refreshCatalogues()
        vm.startDiscovery()
        vm.refreshAllPrinters()
    }

    DisposableEffect(Unit) {
        val filter = IntentFilter().apply {
            addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED)
            addAction(UsbManager.ACTION_USB_DEVICE_DETACHED)
        }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(receiverContext: android.content.Context?, intent: Intent?) {
                vm.refreshUsb()
            }
        }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        onDispose { runCatching { context.unregisterReceiver(receiver) } }
    }

    BoardifiedScaffold(
        title = stringResource(R.string.printers_title),
        subtitle = if (saved.isEmpty()) null else "${saved.size} saved",
        actions = {
            IconButton(onClick = {
                vm.refreshCatalogues()
                vm.startDiscovery()
                vm.refreshAllPrinters()
            }) {
                Icon(Icons.Outlined.Refresh, contentDescription = stringResource(R.string.rescan))
            }
            IconButton(onClick = { addDialog = true }) {
                Icon(Icons.Outlined.Add, contentDescription = stringResource(R.string.add_printer_manually))
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 100.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (scanning) {
                item {
                    ScanningCard()
                }
            }

            item { SectionHeader(stringResource(R.string.saved_printers)) }
            if (saved.isEmpty()) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        shape = MaterialTheme.shapes.large
                    ) {
                        EmptyState(
                            icon = Icons.Outlined.Print,
                            title = stringResource(R.string.no_printers_found),
                            body = stringResource(R.string.no_printers_hint),
                            actionLabel = stringResource(R.string.add_printer_manually),
                            onAction = { addDialog = true }
                        )
                    }
                }
            } else {
                items(saved, key = { it.id }) { printer ->
                    PrinterCard(
                        printer = printer,
                        isSaved = true,
                        onDefault = { vm.setDefaultPrinter(printer.id) },
                        onDiagnostics = { onOpenDiagnostics(printer.id) },
                        onDelete = { deleteTarget = printer },
                        onRefresh = { vm.refreshPrinter(printer) }
                    )
                }
            }

            if (discovered.isNotEmpty()) {
                item { SectionHeader(stringResource(R.string.available_printers)) }
                items(discovered.filter { d -> saved.none { it.id == d.id } }, key = { it.id }) { printer ->
                    PrinterCard(
                        printer = printer,
                        isSaved = false,
                        onDefault = {
                            vm.saveDiscoveredPrinter(printer)
                            vm.setDefaultPrinter(printer.id)
                        },
                        onDiagnostics = { onOpenDiagnostics(printer.id) },
                        onDelete = null,
                        onRefresh = { vm.refreshPrinter(printer) },
                        onSave = { vm.saveDiscoveredPrinter(printer) }
                    )
                }
            }

            item { SectionHeader(stringResource(R.string.print_services)) }
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Text(
                            stringResource(R.string.print_services_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(10.dp))
                        if (printServices.isEmpty()) {
                            Text(
                                stringResource(R.string.no_print_services),
                                style = MaterialTheme.typography.bodyMedium
                            )
                        } else {
                            printServices.forEach { service ->
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        Icons.Outlined.Print,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(service.name, style = MaterialTheme.typography.bodyMedium)
                                        Text(
                                            service.packageName ?: service.id,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    StatusPill(
                                        text = if (service.enabled) "Enabled" else "Disabled",
                                        color = if (service.enabled) SuccessGreen else WarningAmber
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilledTonalButton(onClick = {
                                runCatching { context.startActivity(Intent(Settings.ACTION_PRINT_SETTINGS)) }
                            }) {
                                Icon(Icons.Outlined.Settings, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.open_print_settings))
                            }
                            FilledTonalButton(onClick = {
                                runCatching {
                                    context.startActivity(
                                        Intent(
                                            Intent.ACTION_VIEW,
                                            Uri.parse("https://play.google.com/store/apps/details?id=com.hp.android.printservice")
                                        )
                                    )
                                }
                            }) {
                                Text(stringResource(R.string.install_print_service))
                            }
                        }
                    }
                }
            }

            item { SectionHeader(stringResource(R.string.usb_printers)) }
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Text(
                            stringResource(R.string.usb_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(8.dp))
                        if (usbPrinters.isEmpty()) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Outlined.Usb,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(stringResource(R.string.usb_none), style = MaterialTheme.typography.bodyMedium)
                            }
                        } else {
                            usbPrinters.forEach { usb ->
                                val savedUsb = saved.firstOrNull {
                                    it.usbVendorId == usb.vendorId && it.usbProductId == usb.productId
                                }
                                Column(
                                    Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 8.dp)
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            Icons.Outlined.Cable,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(Modifier.width(10.dp))
                                        Column(Modifier.weight(1f)) {
                                            Text(usb.displayName, style = MaterialTheme.typography.titleSmall)
                                            Text(
                                                "${stringResource(R.string.usb_otg)} · ${usb.languageSummary}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Text(
                                                "VID ${usb.vendorId} · PID ${usb.productId}" +
                                                    (usb.statusText?.let { " · $it" } ?: ""),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        when {
                                            !usb.hasPermission -> TextButton(onClick = {
                                                vm.connectUsbPrinter(usb.deviceId.toInt()) { granted ->
                                                    if (!granted) {
                                                        vm.message(context.getString(R.string.permission_usb_denied))
                                                    }
                                                }
                                            }) { Text(stringResource(R.string.usb_grant)) }

                                            savedUsb != null ->
                                                StatusPill(text = stringResource(R.string.usb_saved), color = SuccessGreen)

                                            usb.supportsDirectPrint -> FilledTonalButton(onClick = {
                                                vm.connectUsbPrinter(usb.deviceId.toInt()) { added ->
                                                    if (!added) vm.message(context.getString(R.string.usb_add_failed))
                                                }
                                            }) { Text(stringResource(R.string.usb_add)) }

                                            else ->
                                                StatusPill(text = stringResource(R.string.usb_needs_service), color = WarningAmber)
                                        }
                                    }
                                    if (usb.hasPermission && !usb.supportsDirectPrint) {
                                        Text(
                                            when (val language = usb.language) {
                                                is PrintLanguage.HostBased ->
                                                    "${language.host.label} · host-based. This model has no PCL or " +
                                                        "PDF interpreter, so raw USB printing cannot work. Use the " +
                                                        "Android print service or a print host running " +
                                                        "${language.host.desktopDriver}."
                                                else ->
                                                    stringResource(
                                                        R.string.usb_needs_service_hint,
                                                        usb.commandSets.joinToString(", ").ifBlank { "no PCL or PDF" }
                                                    )
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(start = 28.dp, top = 4.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item {
                Row(verticalAlignment = Alignment.Top) {
                    Icon(
                        Icons.Outlined.Info,
                        contentDescription = null,
                        modifier = Modifier
                            .padding(top = 2.dp)
                            .size(16.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        stringResource(R.string.hp_1005_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }

    if (addDialog) {
        AlertDialog(
            onDismissRequest = { addDialog = false },
            title = { Text(stringResource(R.string.add_printer_manually)) },
            text = {
                Column {
                    OutlinedTextField(
                        value = host,
                        onValueChange = { host = it },
                        label = { Text(stringResource(R.string.printer_ip)) },
                        placeholder = { Text("192.168.1.50") },
                        singleLine = true
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = port,
                        onValueChange = { port = it.filter { ch -> ch.isDigit() } },
                        label = { Text(stringResource(R.string.printer_port)) },
                        placeholder = { Text("631") },
                        singleLine = true
                    )
                    if (addBusy) {
                        Spacer(Modifier.height(10.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.checking), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = host.isNotBlank() && !addBusy,
                    onClick = {
                        addBusy = true
                        vm.addPrinterByAddress(host.trim(), port.toIntOrNull()) { reachable ->
                            addBusy = false
                            if (reachable) {
                                addDialog = false
                                host = ""
                                port = ""
                            }
                        }
                    }
                ) { Text(stringResource(R.string.add_printer)) }
            },
            dismissButton = {
                TextButton(onClick = { addDialog = false }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }

    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Remove printer?") },
            text = { Text("“${target.name}” will be removed from saved printers.") },
            confirmButton = {
                TextButton(onClick = {
                    vm.deletePrinter(target.id)
                    deleteTarget = null
                }) { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }
}

@Composable
private fun ScanningCard() {
    val transition = rememberInfiniteTransition(label = "scan")
    val alpha by transition.animateFloat(
        initialValue = 0.45f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(900), repeatMode = androidx.compose.animation.core.RepeatMode.Reverse),
        label = "scanAlpha"
    )
    Row(
        Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
        Spacer(Modifier.width(12.dp))
        Text(
            stringResource(R.string.searching_printers),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.alpha(alpha)
        )
    }
}

@Composable
fun PrinterCard(
    printer: PrinterInfo,
    isSaved: Boolean,
    onDefault: () -> Unit,
    onDiagnostics: () -> Unit,
    onDelete: (() -> Unit)?,
    onRefresh: () -> Unit,
    onSave: (() -> Unit)? = null
) {
    val online = printer.reachable
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = MaterialTheme.shapes.large,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onDiagnostics)
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            if (online) Brush.linearGradient(BrandGradientColors)
                            else Brush.linearGradient(
                                listOf(
                                    MaterialTheme.colorScheme.surfaceVariant,
                                    MaterialTheme.colorScheme.surfaceVariant
                                )
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        when (printer.kind) {
                            com.boardified.printing.domain.PrinterKind.USB -> Icons.Outlined.Usb
                            com.boardified.printing.domain.PrinterKind.NETWORK_RAW -> Icons.Outlined.Wifi
                            else -> Icons.Outlined.Print
                        },
                        contentDescription = null,
                        tint = if (online) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            printer.name,
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (printer.isDefault) {
                            Spacer(Modifier.width(6.dp))
                            Icon(
                                Icons.Outlined.Star,
                                contentDescription = "Default",
                                modifier = Modifier.size(14.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    Text(
                        listOfNotNull(printer.model, printer.address).joinToString(" · ").ifBlank { printer.kind.name },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                StatusPill(
                    text = when {
                        !online -> stringResource(R.string.offline)
                        printer.state == PrinterState.PROCESSING -> "Printing"
                        printer.state == PrinterState.IDLE -> "Idle"
                        else -> "Online"
                    },
                    color = when {
                        !online -> MaterialTheme.colorScheme.error
                        printer.state == PrinterState.PROCESSING -> WarningAmber
                        else -> SuccessGreen
                    }
                )
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (isSaved) {
                    if (!printer.isDefault) {
                        AssistChip(
                            onClick = onDefault,
                            label = { Text(stringResource(R.string.set_default)) },
                            leadingIcon = { Icon(Icons.Outlined.Star, null, modifier = Modifier.size(15.dp)) }
                        )
                    }
                    AssistChip(
                        onClick = onRefresh,
                        label = { Text(stringResource(R.string.retry_connection)) },
                        leadingIcon = { Icon(Icons.Outlined.Refresh, null, modifier = Modifier.size(15.dp)) }
                    )
                    AssistChip(
                        onClick = onDiagnostics,
                        label = { Text(stringResource(R.string.diagnostics)) },
                        leadingIcon = { Icon(Icons.Outlined.Info, null, modifier = Modifier.size(15.dp)) }
                    )
                } else {
                    AssistChip(
                        onClick = { onSave?.invoke() },
                        label = { Text(stringResource(R.string.save)) },
                        leadingIcon = { Icon(Icons.Outlined.CheckCircle, null, modifier = Modifier.size(15.dp)) }
                    )
                    AssistChip(
                        onClick = onDefault,
                        label = { Text(stringResource(R.string.set_default)) },
                        leadingIcon = { Icon(Icons.Outlined.Star, null, modifier = Modifier.size(15.dp)) }
                    )
                }
                if (onDelete != null) {
                    IconButton(onClick = onDelete, modifier = Modifier.size(32.dp)) {
                        Icon(
                            Icons.Outlined.Delete,
                            contentDescription = stringResource(R.string.delete),
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}
