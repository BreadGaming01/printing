# BOARDIFIED test report

## Environment used for this build

- Linux container, OpenJDK 21, Gradle 8.11.1, Android SDK 35, build-tools 35.0.0
- No `/dev/kvm`, so no Android emulator could run
- No physical printer, no USB OTG hardware

## Automated checks (passed)

| Check | Command | Result |
| --- | --- | --- |
| Debug build | `./gradlew assembleDebug` | ✅ `app-debug.apk` (28.6 MB) |
| Release build | `./gradlew assembleRelease` | ✅ `app-release.apk` (21.4 MB, signed) |
| Unit tests | `./gradlew testDebugUnitTest` | ✅ 15 tests, 0 failures |
| APK signature | `apksigner verify --print-certs` | ✅ v1/v2/v3 signatures, CN=BOARDIFIED |
| Manifest/launcher | `aapt2 dump badging` | ✅ `com.boardified.printing`, minSdk 26, target 35 |

Unit test coverage:

- `PresetCodecTest` — full round-trip of every enhancement field, corrupt payload returns
  null, unknown enum labels fall back safely.
- `EnhanceParamsTest` — neutral defaults, monotonic darkness presets, every mode produces a
  non-neutral pipeline, faint-printer preset keeps thin lines, reset-to-original, summary
  text.
- `ModelsTest` — paper dimensions, label lookup, settings summary, terminal job states,
  byte and relative-time formatting.

## Manual checklist (not run — requires a device)

These are the checks from the brief. They are listed with the expected result so they can be
executed on real hardware. **Nothing below should be considered verified yet.**

| # | Test | How | Expected |
| --- | --- | --- | --- |
| 1 | Install and launch | `adb install app-release.apk` | Splash → onboarding (first run) → dashboard |
| 2 | File picker | Dashboard → Select document | SAF picker opens, PDF imported |
| 3 | PDF import | Import a 20-page PDF | Thumbnail, page count, editor opens |
| 4 | Image import | Import JPG/PNG/WEBP | Opens as one page, EXIF rotation applied |
| 5 | Share to BOARDIFIED | Share a PDF from Files/Chrome → BOARDIFIED | Editor opens on the received document |
| 6 | Discovery | Printers → Scan | Real printers on the LAN appear, with status |
| 7 | Connection | Tap a printer | Diagnostics shows reachability, ports, capabilities |
| 8 | Print service | Printers → Open print settings | Android print settings opens; services listed |
| 9 | Print preview | Editor → Print | Settings screen with printer-aware options |
| 10 | Darkness slider | Enhance → drag | Preview updates, numeric value changes |
| 11 | Maximum dark | Preset "Maximum readability" | Text becomes black, background white |
| 12 | Background removal | Slider to 80% | Grey paper cast disappears |
| 13 | Grayscale | Toggle grayscale | Preview loses colour |
| 14 | PDF export | Enhance → Export enhanced PDF | File written to chosen folder, opens in a PDF viewer |
| 15 | Queue | Print → observe queue | Status moves pending → printing → sent/completed |
| 16 | History | History tab | Job recorded with printer, pages, preset, status |
| 17 | Presets | Create, rename, duplicate, delete | Persisted across restarts |
| 18 | Error recovery | Turn the printer off mid-job | Job fails with a real error, retry available |
| 19 | Offline | Airplane mode, import and enhance | Works; printing reports the printer unreachable |
| 20 | Screen sizes | Phone, small phone, tablet, landscape | Layouts adapt, rotation does not lose state |

## Physical printing

Not tested. The HP LaserJet 1005 MFP was not available in this environment. Before
claiming compatibility:

1. Connect the printer to the same network (directly if it has a network module, otherwise
   through a print server).
2. Install the HP Print Service Plugin and enable it in Android print settings.
3. In BOARDIFIED: Printers → Add printer manually → enter the IP → Run diagnostics.
4. Print a page with the "HP LaserJet 1005 MFP — Faint Print" preset and compare with the
   same page printed from a desktop.
5. Record the actual result in this file.

## Known limitations

- USB printing requires a print service that understands the printer; BOARDIFIED prepares
  PDF, not PCL/PostScript.
- The Android print framework does not expose job progress; those jobs are marked *sent*.
- Direct IPP printing requires the printer to advertise PDF support.
- Enhancement cannot recover toner that was never transferred.
- Booklet imposition is a simple 2-up saddle-stitch ordering; it does not add crop marks.

## USB OTG checklist

1. Connect a printer with an OTG adapter. Printers → USB printers should list it within a
   second, with manufacturer, model, VID:PID and the languages from its device ID.
2. Tap **Grant USB access** and accept the system dialog. The row should change to
   **Add printer** (or **Needs driver** for a host-based model).
3. Tap **Add printer**. It appears under *Saved printers* with the USB icon and becomes
   selectable in print settings.
4. Open a document → Print → choose the USB printer → Print. The queue shows
   *Sending page n of N over USB*, then *Transferred over USB (PCL)*.
5. Unplug the cable mid-job: the job must fail with "printer stopped accepting data", not
   report success.
6. Remove paper: the job must fail with "out of paper" after the port-status check.
7. From another app (Files, Chrome), print → **BOARDIFIED USB** → the printer should be
   listed. Without prior USB permission the job fails with the instruction to grant it.
8. Plug the printer in while BOARDIFIED is closed: Android should offer BOARDIFIED for the
   USB device (device filter), and opening it reports "USB printer attached".

Record the printer model, its device-ID string and the result in this file.

## HP LaserJet M1005 MFP workflow

This printer reports `CMD:ACL`, a host-based language. BOARDIFIED must identify it and
refuse direct USB transmission. Verify that, then verify a working route.

1. Connect the printer with an OTG adapter.
2. Printers → USB printers: the row should read **HP LaserJet M1005** (or the model from the
   device ID) with **HP ACL · host-based** and the pill **Needs driver**.
3. Open the printer → diagnostics. Expect:
   - Device ID containing `CMD:ACL`
   - Classified as `HP ACL · host-based`
   - Architecture `HOST BASED`, profile `hp-laserjet-m1005`, desktop driver `foo2xqx`
4. Print settings: the card **Compatible driver required** must appear, naming ACL and
   foo2xqx. Pressing Print must not write to the printer; the job fails with
   `DRIVER_MISSING` and the queue/history shows the reason.
5. Route 1: install HP Print Service Plugin, enable it, reopen the printer. The decision must
   switch to **Print through the Android print service**. Print and check whether the plugin
   lists the M1005. If it does, paper must come out; if it does not, record that and use
   route 2.
6. Route 2: set up CUPS with `printer-driver-foo2zjs` on a host, add the printer there,
   then add the host in BOARDIFIED by IP:631. Print a one-page text PDF, a multi-page PDF and
   a maximum-dark scan. Paper must come out.
7. Record below: device ID string, plugin version, host OS/CUPS version, documents tested,
   and the actual result. Do not mark this printer as supported until paper has come out.

### Result log

| Date | Route | Plugin/CUPS version | Documents | Result |
| --- | --- | --- | --- | --- |
| _pending_ | | | | |
