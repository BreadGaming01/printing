# BOARDIFIED architecture

## Layers

```
Compose UI (ui/screens, ui/components)
        │  collects StateFlow, calls intents
ViewModels (AppViewModel, EditorViewModel)
        │  coroutines, no Android UI dependencies
Repositories (data/repo)         Settings (data/prefs)
        │                          │
Room (data/db)                DataStore
        │
Engines: enhance/, pdf/, print/
```

`AppContainer` wires everything manually; there is no reflection-based DI. `BoardifiedApp`
creates one container, initialises PDFBox resources and schedules the maintenance worker.

## Data model

| Entity | Purpose |
| --- | --- |
| `DocumentEntity` | Imported file copied into `filesDir/documents`, page count, timestamps |
| `PrinterEntity` | Saved printer: address, IPP path, capabilities, default flag |
| `JobEntity` | Every print submission with settings summary, status, progress, error |
| `PresetEntity` | Name + JSON payload of enhancement and print settings |

`PresetCodec` serialises `PrintPreset` to JSON. Unknown enum labels fall back to safe
defaults, so an older payload never crashes the app.

## Print pipeline

```
DocumentInfo + PrintSettings
        │
PrintPreparer.prepare()               (Dispatchers.Default)
  for each selected page:
    PdfRenderer / BitmapFactory  →  Bitmap
    EnhancementEngine.enhance()  →  Bitmap
    compose sheet (1/2/4/6/9-up, booklet)
    JPEG encode → PdfWriter.JpegSheet   (bitmap recycled)
  PdfWriter.writeJpeg()  →  cache/print/*.pdf   (streamed, constant memory)
        │
PrintCoordinator
  ├── SYSTEM_PRINT: PrintDocumentAdapter writes the PDF into the Android print framework
  └── DIRECT_IPP:   IppClient.printJob() then Get-Job-Attributes polling
        │
JobEntity status updates (Room) → Queue / History UI
```

Only one page bitmap plus the current sheet bitmap are alive at a time. JPEG bytes for
finished pages are retained until the PDF is written, which is a few hundred kilobytes per
page instead of tens of megabytes.

## Enhancement engine

`ImageOps` contains the pixel primitives: luma conversion, 3×3 smoothing, unsharp mask,
local mean (integral image), Otsu threshold, adaptive threshold, speckle removal, skew
estimation, border detection.

`EnhancementEngine.enhance` applies, in order:

1. optional downscale to `PRINT_MAX_DIMENSION` (2400 px)
2. deskew (sampled skew estimate, rotate, crop)
3. border removal
4. luma conversion
5. noise reduction (blend with 3×3 smoothing)
6. illumination correction (background removal / shadow removal, local mean)
7. paper whitening + background lift
8. black/white point, gamma, exposure, brightness, contrast
9. local contrast (unsharp with large radius)
10. faint text recovery (gamma on dark pixels)
11. text darkening / thin-line preservation
12. edge sharpening (small-radius unsharp)
13. adaptive threshold (local mean) or global threshold
14. black-and-white quantisation
15. optional colourisation back to ARGB

Every step is parameterised and skipped when neutral, so the pipeline cost scales with the
requested work. `preview()` runs the same code at 1000 px for the editor.

## Printer discovery

`PrinterDiscovery` registers four DNS-SD service types, resolves each service, then probes
IPP paths (`rp` attribute, `/ipp/print`, `/`, `/ipp`, `/printers`) with
`Get-Printer-Attributes`. Capabilities are parsed from `media-supported`,
`color-supported`, `sides-supported`, `document-format-supported`, `printer-state` and
`printer-state-reasons`. If IPP fails, a TCP probe decides whether the printer is merely
reachable (port 9100/515) and it is labelled accordingly.

Print services are enumerated through `PackageManager.queryIntentServices` for
`android.printservice.PrintService`, because `PrintManager.getPrintServices` returns a
hidden type.

USB printers are found through `UsbManager.deviceList`, filtered by the printer interface
class (7). Permission is requested with a mutable `PendingIntent` and a non-exported
receiver.

## IPP client

`IppClient` implements a small IPP/1.1 encoder and parser over raw TCP (TLS for `ipps`):

- operations: `Print-Job`, `Get-Printer-Attributes`, `Get-Job-Attributes`
- value tags: integer, boolean, enum, keyword, uri, charset, natural language, name,
  text, resolution
- job attributes: copies, sides, media, print-color-mode
- job polling: job-state 3/4 pending, 5 processing, 6 stopped, 7 cancelled, 8 aborted,
  9 completed

No progress is invented: if the printer does not return `job-impressions-completed`, the UI
shows an indeterminate bar and says so.

## Navigation

Single-activity Compose app. Routes: home, documents, printers, history, settings, queue,
presets, savepdf, about, editor/{docId}, enhance/{docId}, print/{docId}, printer/{printerId}.
`SessionState` keeps enhancement and print settings per document across those screens, so
going back and forth never loses adjustments.

## Motion and theming

`BoardifiedTheme` exposes `LocalMotion`, derived from the user preference and the system
`ANIMATOR_DURATION_SCALE`. Every animation duration goes through `motion.millis(base)`, so
the system "remove animations" setting is respected and a reduced-motion option is
available. `LocalHaptics` gates all haptic feedback.

## USB printing components

| File | Responsibility |
| --- | --- |
| `print/UsbDeviceId.kt` | Parses IEEE-1284 device IDs (`MFG`, `MDL`, `CMD`, `DES`) into languages and a display name |
| `print/UsbPrinterConnection.kt` | Claims the printer interface, reads device ID and port status, streams bytes over bulk OUT in 16 KB transfers |
| `print/UsbPrinterManager.kt` | Enumerates printer-class devices, caches identities, handles runtime permission, opens connections |
| `print/PclRasterEncoder.kt` | PCL 5 raster: job header, per-page raster setup, 1-bit row packing, PackBits compression |
| `print/UsbPrintService.kt` | Android `PrintService` that publishes USB printers to the system print dialog and prints queued PDF jobs |
| `print/PrintCoordinator.kt` | `submitUsb` prepares the enhanced PDF, renders pages, streams PCL or PDF, records the job |

The in-app path and the system-dialog path share the same connection, encoder and status
checks, so behaviour and error messages stay consistent.
