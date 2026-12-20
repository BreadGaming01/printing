package com.boardified.printing.ui.screens

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.content.ContextWrapper
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.boardified.printing.R
import com.boardified.printing.domain.ColorMode
import com.boardified.printing.domain.DocumentInfo
import com.boardified.printing.domain.DuplexMode
import com.boardified.printing.domain.Orientation
import com.boardified.printing.domain.PageSelection
import com.boardified.printing.domain.PagesPerSheet
import com.boardified.printing.domain.PaperSize
import com.boardified.printing.domain.PrintQuality
import com.boardified.printing.domain.PrintSettings
import com.boardified.printing.domain.PrinterInfo
import com.boardified.printing.ui.AppViewModel
import com.boardified.printing.ui.SessionState
import com.boardified.printing.ui.components.BoardifiedScaffold
import com.boardified.printing.ui.components.ExpandableSection
import com.boardified.printing.ui.components.OptionChips
import com.boardified.printing.ui.components.SettingRow
import com.boardified.printing.ui.components.SettingSwitch
import com.boardified.printing.ui.components.SliderRow
import com.boardified.printing.ui.components.Stepper
import com.boardified.printing.ui.theme.BrandGradientColors
import com.boardified.printing.util.Format

fun Context.findActivity(): android.app.Activity? {
    var context = this
    while (context is ContextWrapper) {
        if (context is android.app.Activity) return context
        context = context.baseContext
    }
    return null
}

@Composable
fun PrintSettingsScreen(
    vm: AppViewModel,
    documentId: String,
    onBack: () -> Unit,
    onEnhance: (String) -> Unit,
    onCreatePdf: (String) -> Unit,
    onPrinted: () -> Unit
) {
    val context = LocalContext.current
    val activity = context.findActivity()
    val snackbar = remember { SnackbarHostState() }
    val printers by vm.printers.collectAsStateWithLifecycle()
    val defaultPrinter by vm.defaultPrinter.collectAsStateWithLifecycle()
    val progress by vm.printingProgress.collectAsStateWithLifecycle()
    val activeJobs by vm.activeJobs.collectAsStateWithLifecycle()
    var document by remember { mutableStateOf<DocumentInfo?>(null) }
    var settings by remember(documentId) {
        mutableStateOf(SessionState.settings(documentId) ?: vm.buildDefaultSettings())
    }
    var useDirectIpp by remember { mutableStateOf(false) }
    var printer by remember { mutableStateOf<PrinterInfo?>(null) }
    var printing by remember { mutableStateOf(false) }

    LaunchedEffect(documentId) {
        document = vm.document(documentId)
        printer = defaultPrinter
    }
    LaunchedEffect(defaultPrinter?.id) {
        if (printer == null) printer = defaultPrinter
    }
    LaunchedEffect(Unit) { vm.messages.collect { snackbar.showSnackbar(it) } }

    fun update(next: PrintSettings) {
        settings = next
        SessionState.putSettings(documentId, next)
    }

    val printServices by vm.printServices.collectAsStateWithLifecycle()
    val decision = printer?.let { vm.backendDecision(it) }
    val capabilities = printer?.capabilities
    val supportsColour = capabilities?.colorSupported != false
    val supportsDuplex = capabilities?.duplexSupported == true
    val supportsPdfDirect = capabilities?.supportsPdf == true && printer?.reachable == true && printer?.isUsb != true

    BoardifiedScaffold(
        title = stringResource(R.string.print_settings),
        subtitle = document?.name,
        onBack = onBack,
        snackbarHostState = snackbar
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 140.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                CardSection {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                printer?.name ?: stringResource(R.string.no_printer_connected),
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                printer?.let { listOfNotNull(it.model, it.address).joinToString(" · ") }
                                    ?: "The Android print dialog will ask for a printer",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (printer?.reachable == true) {
                            Text(
                                stringResource(R.string.online),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    if (printers.isNotEmpty()) {
                        Spacer(Modifier.height(6.dp))
                        OptionChips(
                            options = printers,
                            selected = printer ?: printers.first(),
                            label = { it.name },
                            onSelect = { printer = it }
                        )
                    }
                }
            }

            item {
                CardSection {
                    Text(stringResource(R.string.paper_size), style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(6.dp))
                    OptionChips(
                        options = PaperSize.entries,
                        selected = settings.paperSize,
                        label = { it.label },
                        onSelect = { update(settings.copy(paperSize = it)) }
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(stringResource(R.string.orientation), style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(6.dp))
                    OptionChips(
                        options = Orientation.entries,
                        selected = settings.orientation,
                        label = { it.label },
                        onSelect = { update(settings.copy(orientation = it)) }
                    )
                }
            }

            item {
                CardSection {
                    Text(stringResource(R.string.page_range), style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(6.dp))
                    OptionChips(
                        options = PageSelection.entries,
                        selected = settings.pageSelection,
                        label = { it.label },
                        onSelect = { update(settings.copy(pageSelection = it)) }
                    )
                    if (settings.pageSelection == PageSelection.RANGE) {
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(
                                value = settings.rangeStart.toString(),
                                onValueChange = { text ->
                                    text.toIntOrNull()?.let { update(settings.copy(rangeStart = it)) }
                                },
                                label = { Text("From") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = settings.rangeEnd.toString(),
                                onValueChange = { text ->
                                    text.toIntOrNull()?.let { update(settings.copy(rangeEnd = it)) }
                                },
                                label = { Text("To") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    if (settings.pageSelection == PageSelection.SELECTED) {
                        Text(
                            if (settings.selectedPages.isEmpty()) "No pages selected — all pages will print"
                            else "${settings.selectedPages.size} page(s) selected in the editor",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Stepper(
                        title = stringResource(R.string.copies),
                        value = settings.copies,
                        range = 1..99,
                        onChange = { update(settings.copy(copies = it)) }
                    )
                    SettingSwitch(
                        title = stringResource(R.string.collate),
                        subtitle = "Keep multi-page sets in order",
                        checked = settings.collate,
                        onChange = { update(settings.copy(collate = it)) }
                    )
                }
            }

            item {
                CardSection {
                    Text(stringResource(R.string.print_quality), style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(6.dp))
                    OptionChips(
                        options = PrintQuality.entries,
                        selected = settings.quality,
                        label = { it.label },
                        onSelect = { update(settings.copy(quality = it)) }
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(stringResource(R.string.colour_mode), style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(6.dp))
                    OptionChips(
                        options = ColorMode.entries.filter { supportsColour || it != ColorMode.COLOUR },
                        selected = settings.colorMode,
                        label = { it.label },
                        onSelect = { update(settings.copy(colorMode = it)) }
                    )
                    if (!supportsColour) {
                        Text(
                            stringResource(R.string.unsupported_by_printer) + " — colour",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            item {
                CardSection {
                    Text(stringResource(R.string.pages_per_sheet), style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(6.dp))
                    OptionChips(
                        options = PagesPerSheet.entries,
                        selected = settings.pagesPerSheet,
                        label = { it.label },
                        onSelect = { update(settings.copy(pagesPerSheet = it)) }
                    )
                    SettingSwitch(
                        title = stringResource(R.string.booklet),
                        subtitle = "Imposes pages for folding (2 pages per side)",
                        checked = settings.booklet,
                        onChange = { update(settings.copy(booklet = it)) }
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(stringResource(R.string.duplex), style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(6.dp))
                    OptionChips(
                        options = DuplexMode.entries,
                        selected = if (supportsDuplex) settings.duplex else DuplexMode.SINGLE_SIDED,
                        label = { it.label },
                        onSelect = { update(settings.copy(duplex = it)) }
                    )
                    if (!supportsDuplex) {
                        Text(
                            "Duplex is ${stringResource(R.string.unsupported_by_printer).lowercase()}. It remains available in the Android print dialog when the printer service supports it.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            item {
                CardSection {
                    ExpandableSection(
                        title = "Layout & margins",
                        subtitle = "Margins, scaling, rotation, order"
                    ) {
                        SliderRow(
                            label = stringResource(R.string.margins),
                            value = settings.marginMm,
                            valueRange = 0f..30f,
                            valueLabel = "${settings.marginMm.toInt()} mm",
                            onChange = { update(settings.copy(marginMm = it)) }
                        )
                        SettingSwitch(
                            title = stringResource(R.string.fit_to_page),
                            subtitle = stringResource(R.string.scaling),
                            checked = settings.fitToPage,
                            onChange = { update(settings.copy(fitToPage = it)) }
                        )
                        if (!settings.fitToPage) {
                            SliderRow(
                                label = stringResource(R.string.custom_scale),
                                value = settings.scalePercent.toFloat(),
                                valueRange = 50f..200f,
                                valueLabel = "${settings.scalePercent}%",
                                onChange = { update(settings.copy(scalePercent = it.toInt())) }
                            )
                        }
                        SettingSwitch(
                            title = stringResource(R.string.centre_on_page),
                            checked = settings.centre,
                            onChange = { update(settings.copy(centre = it)) }
                        )
                        SettingSwitch(
                            title = stringResource(R.string.rotate_pages_setting),
                            subtitle = "Turn every page 180°",
                            checked = settings.rotate180,
                            onChange = { update(settings.copy(rotate180 = it)) }
                        )
                        SettingSwitch(
                            title = stringResource(R.string.reverse_order),
                            checked = settings.reverseOrder,
                            onChange = { update(settings.copy(reverseOrder = it)) }
                        )
                        SettingSwitch(
                            title = stringResource(R.string.page_border),
                            checked = settings.pageBorder,
                            onChange = { update(settings.copy(pageBorder = it)) }
                        )
                        SettingSwitch(
                            title = stringResource(R.string.print_annotations),
                            subtitle = "Handled by the print service when supported",
                            checked = settings.printAnnotations,
                            onChange = { update(settings.copy(printAnnotations = it)) }
                        )
                    }
                }
            }

            item {
                CardSection {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Outlined.AutoFixHigh,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            stringResource(R.string.software_option),
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            settings.darknessPreset.label,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        settings.enhanceParams.describe() + " · " + settings.enhancementMode.label,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(8.dp))
                    FilledTonalButton(onClick = { onEnhance(documentId) }) {
                        Icon(Icons.Outlined.AutoFixHigh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.enhance_document))
                    }
                }
            }

            if (printer?.isUsb == true) {
                item {
                    CardSection {
                        Text(
                            "USB printing",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Pages are enhanced, rendered at 300 dpi and sent as PCL 5 raster over the USB cable. " +
                                "The printer reports its own language when it is connected.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (supportsPdfDirect) {
                item {
                    CardSection {
                        SettingSwitch(
                            title = stringResource(R.string.direct_ipp_print),
                            subtitle = "Send the PDF straight to ${printer?.name}. Progress is verified with the printer.",
                            checked = useDirectIpp,
                            onChange = { useDirectIpp = it }
                        )
                    }
                }
            }

            item {
                CardSection {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Outlined.Info,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            stringResource(R.string.system_print_sheet),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (decision != null && printer?.isUsb == true &&
                decision.backend != com.boardified.printing.print.PrintBackend.DIRECT_PCL &&
                decision.backend != com.boardified.printing.print.PrintBackend.DIRECT_PDF) {
                item {
                    CardSection {
                        Text(decision.headline, style = MaterialTheme.typography.titleSmall)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            decision.detail,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        decision.action?.let {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                it,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (printServices.none { it.packageName == AppViewModel.HP_PRINT_SERVICE }) {
                                FilledTonalButton(onClick = {
                                    val market = Intent(
                                        Intent.ACTION_VIEW,
                                        Uri.parse("market://details?id=${AppViewModel.HP_PRINT_SERVICE}")
                                    )
                                    val web = Intent(
                                        Intent.ACTION_VIEW,
                                        Uri.parse("https://play.google.com/store/apps/details?id=${AppViewModel.HP_PRINT_SERVICE}")
                                    )
                                    try {
                                        context.startActivity(market)
                                    } catch (missing: ActivityNotFoundException) {
                                        context.startActivity(web)
                                    }
                                }) { Text(stringResource(R.string.install_hp_plugin)) }
                            }
                            FilledTonalButton(onClick = {
                                val doc = document ?: return@FilledTonalButton
                                val target = activity ?: return@FilledTonalButton
                                printing = true
                                vm.print(
                                    activity = target,
                                    document = doc,
                                    settings = settings,
                                    printer = printer,
                                    directIpp = false,
                                    preferSystem = true
                                ) { result ->
                                    printing = false
                                    if (result.isSuccess) onPrinted()
                                }
                            }) { Text(stringResource(R.string.use_android_dialog)) }
                        }
                    }
                }
            }

            item {
                Column {
                    Button(
                        onClick = {
                            val doc = document ?: return@Button
                            val target = activity ?: return@Button
                            printing = true
                            vm.print(
                                activity = target,
                                document = doc,
                                settings = settings,
                                printer = printer,
                                directIpp = useDirectIpp && supportsPdfDirect
                            ) { result ->
                                printing = false
                                if (result.isSuccess) onPrinted()
                            }
                        },
                        enabled = document != null && !printing,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                    ) {
                        if (printing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                            Spacer(Modifier.width(10.dp))
                        } else {
                            Icon(Icons.Outlined.Print, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                        }
                        Text(stringResource(R.string.start_print), style = MaterialTheme.typography.titleMedium)
                    }
                    Spacer(Modifier.height(8.dp))
                    FilledTonalButton(
                        onClick = {
                            onCreatePdf("${document?.name?.substringBeforeLast('.') ?: "document"}.pdf")
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Outlined.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.save_as_pdf))
                    }
                    if (activeJobs.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "${activeJobs.size} job(s) already in the queue",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }

    progress?.let { p ->
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(20.dp)
            ) {
                Text(
                    "${p.stage}: ${p.documentName}",
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(Modifier.height(8.dp))
                if (p.total > 0) {
                    LinearProgressIndicator(
                        progress = { p.done.toFloat() / p.total },
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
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
