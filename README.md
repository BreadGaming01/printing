<p align="center">
  <img src="branding/boardified-logo.png" alt="BOARDIFIED" width="220" />
</p>

<h1 align="center">BOARDIFIED</h1>
<p align="center"><em>Print smarter. Darker. Cleaner.</em></p>

BOARDIFIED is a native Android printing control centre with a document-enhancement
engine built for old laser printers that produce faint output. Discover printers on your
Wi-Fi network, darken pale pages until they are readable, print PDFs and photos, or save a
clean PDF without any printer at all.

It is 100% ad-free, has no trackers, no account and no subscriptions, and every document
stays on the device.

---

## Download

| Build | File | Notes |
| --- | --- | --- |
| Release (signed) | [`BOARDIFIED-1.0.0-release.apk`](../../releases/latest) | Recommended. Signed with the BOARDIFIED release key. |
| Debug | [`BOARDIFIED-1.0.0-debug.apk`](../../releases/latest) | Debuggable, installed alongside the release build (`com.boardified.printing.debug`). |

APKs are attached to the latest GitHub release. If no release is published yet, run
`./gradlew assembleDebug` and install `app/build/outputs/apk/debug/app-debug.apk`.

Requirements: Android 8.0 (API 26) or newer, a device on the same Wi-Fi network as the
printer, and — for most printers — an installed Android print service.

---

## What it does

### Printer discovery and connection
- DNS-SD (mDNS) discovery of `_ipp`, `_ipps`, `_pdl-datastream` and `_printer` services.
- Every discovered printer is verified with a real IPP `Get-Printer-Attributes` request.
  A printer is only shown as online after it answers; nothing is simulated.
- Manual addition by IP address or hostname, with port probing (631, 9100, 515, 80).
- Saved printers, default printer, re-probe/retry, and a diagnostics screen with open
  ports, reported state, capabilities and a compatibility assessment.
- Enumerates installed Android print services (HP Print Service Plugin, Mopria, vendor
  services) and links to Android print settings. Drivers are never downloaded silently.
- USB OTG printers (printer-class interface) with runtime USB permission, IEEE-1284
  device-ID probing and direct printing over the cable - see below.
- BOARDIFIED also registers an Android print service, so its USB printers appear in the
  system print dialog of every app.


### Printer compatibility decisions

Every print request goes through one decision point (`BackendSelector`). It combines the
printer's reported language, the model profile and the installed print services, and returns
exactly one backend: direct PCL, direct PDF, the Android print framework, a print host, or
nothing. Host-based printers (ACL, XQX, ZjStream, CAPT, ...) never receive raw page data,
because their language is produced by a driver that renders and compresses the page. The app
names that driver and offers the two routes that work.

### USB OTG printing

Plug a printer into the phone with an OTG adapter. BOARDIFIED lists it under
*Printers → USB printers* with the manufacturer and model reported by the device,
its VID:PID, its port status and the page description languages from its IEEE-1284
device ID (`GET_DEVICE_ID`). Tap *Grant USB access*, then *Add printer*.

Printing over USB is real and uses the language the printer reports:

| Reported language | What BOARDIFIED sends |
| --- | --- |
| PCL 5 (`PCL5c`, `PCL5e`, `PCLXL`) | Monochrome PCL 5 raster, 300 dpi, PackBits-compressed, with paper size, orientation, copies and simplex/duplex |
| PDF | The prepared PDF, streamed unchanged |
| Neither (host-based models such as the LaserJet 1005/1018/1020, ZJS/GDI printers) | Nothing is sent. The app explains that the model needs a vendor print service and points to the Android print settings |

Details that matter:

- Pages are enhanced (darkness, background removal, thresholding) **before** rasterising,
  so faint originals still print darker.
- The printer's own port status (`GET_PORT_STATUS`) is checked after the transfer. A job
  is only marked complete when the data was written and the printer reported no error;
  paper-empty and error bits mark the job failed with the reason.
- Progress in the queue reflects bytes or pages actually written.
- Unplugging the cable, a missing permission or a printer that stops accepting data all
  produce a specific error instead of a fake success.
- The same printers are exposed to other apps through *Android print dialog →
  BOARDIFIED USB*. The system dialog path can only run if USB access was granted in
  BOARDIFIED first; otherwise the job fails with that instruction.

### Darkness and document enhancement
A pre-print preprocessing pipeline, because many older printers expose no darkness
control in their Android driver:

- **Darkness** from −100 to +100 with fine ±2 steps and ten presets: Original, Slightly
  darker, Darker, Strong dark, Extra dark, Maximum readability, Faint printer
  compensation, Photocopy enhancement, Text-only black, Custom.
- **Six profiles**: Text document, Scanned notes, School notes, Photocopy, Maximum black,
  Low-toner compensation.
- **Full manual control**: brightness, contrast, black point, white point, gamma,
  exposure, threshold, adaptive threshold, local contrast, grayscale, black & white,
  background removal, paper whitening, text darkening, edge sharpening, noise reduction,
  speckle removal, shadow removal, deskew, border removal, faint text recovery, thin-line
  and fine-detail preservation.
- Side-by-side original/enhanced preview, undo/redo, non-destructive parameters, and
  export of the enhanced document as PDF.
- Processing is per page, background-threaded, cancellable, and streams each page as JPEG
  into the output PDF so memory stays flat on long documents.

> Enhancement improves contrast and readability. It cannot restore toner that was never
> transferred, and it cannot repair a damaged printer.

### Printing
- **Android print framework** (default): the enhanced document is prepared as a PDF and
  handed to the system print dialog with paper, orientation, margins, colour mode and
  duplex attributes. This is the supported path for host-based printers such as the
  HP LaserJet 1005 MFP.
- **Direct IPP** when the printer advertises `application/pdf` support: the job is sent
  over IPP with copies, sides, media and colour mode attributes, then polled with
  `Get-Job-Attributes` so progress and completion come from the printer itself.
- Print settings: A4/A3/A5/A6/Letter/Legal/Custom, portrait/landscape/auto, all/current/
  selected/range pages, 1/2/4/6/9-up, booklet imposition, draft/normal/high/best quality,
  colour/grayscale/B&W, copies, collation, duplex, margins, fit-to-page or custom scale,
  centring, 180° rotation, reverse order and page borders.
- Settings the selected printer does not report are disabled or labelled as unsupported.
- Software enhancement is always labelled separately from hardware settings.

### Documents, queue and history
- Storage Access Framework import of PDF, JPG, PNG, WEBP and text (converted to PDF).
  No broad storage permission is requested.
- Document library with thumbnails, rename, duplicate, share, delete, merge, split,
  extract, rotate and delete pages, and page reordering. Page operations create a new
  revision so the original is never destroyed.
- Save as PDF: combine PDFs and images, choose paper, orientation, margins, JPEG quality,
  file name and destination folder. Works without a printer.
- Print queue with real state transitions (pending → processing → printing → sent /
  completed / failed / cancelled), cancellation, retry and removal. Progress is only shown
  when the print service reports it.
- Room-backed print history with search, filters, sorting, details, reprint, delete and
  CSV export.
- Saved presets (including built-ins for the HP LaserJet 1005, school notes, photocopy and
  exam papers) with create, rename, duplicate and delete.

### Share to BOARDIFIED
`ACTION_SEND`, `ACTION_SEND_MULTIPLE` and `ACTION_VIEW` for `application/pdf`, `image/*`,
`text/plain` and Word documents. Shared content URIs are copied into app-private storage
immediately, so temporary grants are never relied upon. Sharing a PDF from any app opens
it in BOARDIFIED, ready for enhancement and printing.

### Design
Jetpack Compose + Material 3, brand gradient from magenta `#F01E82` through purple
`#872DDC` to blue `#244EDC`, custom splash screen, onboarding, animated cards and
transitions that respect the system animation scale, plus a reduced-motion setting.
Light, dark and system themes; English, Spanish and Hindi.

---

## Architecture

```
app/src/main/java/com/boardified/printing/
├── MainActivity.kt              Compose host, share/VIEW intent handling
├── BoardifiedApp.kt             Application, PDFBox init, container, maintenance
├── AppContainer.kt              Manual DI + daily WorkManager cleanup
├── domain/                      Models, print settings, enhancement parameters
├── data/db/                     Room entities, DAOs, database
├── data/prefs/                  DataStore settings
├── data/repo/                   Document, printer, job and preset repositories
├── enhance/                     ImageOps + EnhancementEngine (the darkening pipeline)
├── pdf/                         PdfTools (render/manipulate) + streaming PdfWriter
├── print/                       DNS-SD discovery, IPP client, USB, preparer, coordinator
├── ui/                          AppViewModel, EditorViewModel, screens, components, theme
└── util/                        Formatting, locale, preset codec, sharing
```

Key flows:

1. **Import** — SAF URI → copy to `filesDir/documents` → page count → Room.
2. **Enhance** — `PdfRenderer`/`BitmapFactory` → `EnhancementEngine` → preview bitmap.
3. **Print** — `PrintPreparer` renders selected pages, enhances them, lays out sheets and
   streams a PDF → `PrintCoordinator` submits via the print framework or IPP → Room job.
4. **History** — every submission writes a `JobEntity`; status updates are written as the
   printer or print service reports them.

More detail in [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md).

---

## Build

### Android Studio
1. Open the project folder.
2. Let Gradle sync (JDK 17+ required; the build targets Java 17 bytecode).
3. Run the `app` configuration on a device or emulator with Android 8.0+.

### Command line
```bash
export ANDROID_HOME=/path/to/Android/Sdk
./gradlew assembleDebug          # app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest      # JVM unit tests
./gradlew assembleRelease        # signed release (see below)
```

`local.properties` must contain `sdk.dir=/path/to/Android/Sdk` (Android Studio writes it
automatically).

### Release signing
Create a keystore and a `keystore.properties` in the project root (both are git-ignored):

```bash
keytool -genkeypair -v -keystore boardified-release.jks -alias boardified \
  -keyalg RSA -keysize 4096 -validity 10000
```

```properties
storeFile=boardified-release.jks
storePassword=…
keyAlias=boardified
keyPassword=…
```

`./gradlew assembleRelease` then produces `app/build/outputs/apk/release/app-release.apk`,
signed with that key. Without `keystore.properties` the release build is unsigned.

### GitHub Actions
`.github/workflows/android.yml` builds the debug APK, runs the unit tests and uploads the
APK as an artifact on every push to `main`. To also build a signed release in CI, add
repository secrets `KEYSTORE_BASE64` (base64 of the `.jks`), `KEYSTORE_PASSWORD`,
`KEY_ALIAS` and `KEY_PASSWORD`. The workflow never commits the keystore.

---

## Printer compatibility

| Printer type | Path | Status |
| --- | --- | --- |
| IPP/AirPrint printer advertising PDF | Direct IPP or Android print dialog | Supported |
| Printer with a vendor/Mopria print service | Android print framework | Supported |
| HP LaserJet 1005 / 1018 / 1020 (host-based) | HP Print Service Plugin or a print server, through the Android print dialog | Supported via the plugin; BOARDIFIED verifies reachability and says so |
| Raw port 9100 only (PCL/PS) | Not printable from a PDF pipeline | Detected and explained, not faked |
| USB OTG printer reporting PCL 5 | Direct USB bulk transfer, PCL 5 raster at 300 dpi | Supported |
| USB OTG printer reporting PDF | Direct USB bulk transfer, PDF passthrough | Supported |
| USB OTG host-based printer (LaserJet 1005/1018/1020, ZJS) | Reports no PCL/PDF; needs the vendor print service or a print server | Detected, explained, not faked |
| HP LaserJet M1005 MFP (`CMD:ACL`) | HP Print Service Plugin, or a CUPS host running foo2xqx over IPP | Identified by model profile; direct USB refused with the reason and both routes - see [docs/HP-LASERJET-M1005.md](docs/HP-LASERJET-M1005.md) |

BOARDIFIED never claims a printer is connected unless it answered on the network, and it
never reports a job as printed unless the printer or print service said so. See
[docs/PRINTER-COMPATIBILITY.md](docs/PRINTER-COMPATIBILITY.md).

---

## Privacy

- Documents are copied into app-private storage and processed on-device.
- No ads, analytics, crash reporting, accounts or subscriptions.
- Only `INTERNET` is declared by the app itself (plus library permissions required by
  WorkManager for the daily cleanup job). No storage permissions: SAF only.
- Temporary print files are deleted by the daily worker and by *Settings → Clear
  temporary files*. Document contents are never logged.
- History can be filtered, exported or deleted at any time.

---

## Verification status

What has actually been verified in this repository:

- `./gradlew assembleDebug`, `assembleRelease` and `testDebugUnitTest` succeed.
- 45 JVM unit tests cover preset serialisation, enhancement presets/modes, model rules,
  IEEE-1284 device-ID parsing, the PCL 5 raster encoder, language classification, the model
  compatibility database and backend selection.
- The release APK is signed and its manifest/launcher/permissions were inspected with
  `apksigner` and `aapt2`.

What has **not** been verified, because this environment has no Android device, emulator
(KVM unavailable) or physical printer:

- On-device UI behaviour, animations and rotation.
- Real printing to a physical printer, including the HP LaserJet 1005 MFP.
- USB OTG printing and the Android print-service path (no USB printer is attached here).

See [docs/TESTING.md](docs/TESTING.md) for the full checklist and how to run it on a
device. Please do not treat physical printing as verified until you have run those tests.

---

## Branding

The launcher icon, in-app badge and splash mark are generated from the BOARDIFIED logo
(feather, circuit traces, magenta → purple → blue gradient) by `tools/make_branding.py`.
To use a different artwork file:

```bash
python3 tools/set_logo.py path/to/your-logo.png
./gradlew assembleDebug
```

The script centre-crops the image, masks it to a circle, and regenerates every launcher
density, the round icon, the adaptive-icon foreground and the in-app badge.

---

## Licence

The application source in this repository is provided for the BOARDIFIED project.
Third-party libraries keep their own licences (Apache 2.0 for AndroidX/Compose/Room/
WorkManager/Coil/PDFBox-Android and the Kotlin runtime).
