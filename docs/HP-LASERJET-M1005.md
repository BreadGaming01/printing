# HP LaserJet M1005 MFP: why USB printing needs a driver, and how to print

## What the printer reports

The M1005 MFP advertises this in its IEEE-1284 device ID:

```
MFG:HP;MDL:HP LaserJet M1005;CMD:ACL;CLS:PRINTER;
```

`ACL` is HP's name for the compressed raster stream that its own host driver produces.
It is not PCL, not PostScript and not PDF. The printer contains no page description
language interpreter for any of those; the driver on the computer does the rendering and
compression, and the printer only decompresses and marks paper.

BOARDIFIED used to classify that string as "no PCL or PDF" and then refuse the job with a
generic message. That classification was correct in substance but useless in practice: it
did not say what ACL is, which driver can produce it, or what to do instead.

## What BOARDIFIED does now

1. `PrinterLanguages` classifies the command sets: `PCL`, `PDF`, `HostBased(ACL/XQX/ZJS/CAPT/...)`
   or `Unknown`. ACL is recognised as a known host-based language, with the desktop driver
   that implements it (`foo2xqx`, from the foo2zjs project).
2. `PrinterCompatibility` holds a profile per model family. The M1005 MFP profile matches
   `M1005` in the model string and is deliberately distinct from the LaserJet 1005 (a
   ZjStream device) and from the modern "HP Laser NS MFP 1005" (which is not matched at all).
3. `BackendSelector` turns that into one decision:

| Situation | Backend | Result |
| --- | --- | --- |
| Printer reports PCL | `DIRECT_PCL` | Enhanced pages are sent as PCL 5 raster over USB |
| Printer reports PDF | `DIRECT_PDF` | The prepared PDF is streamed over USB |
| Host-based, HP Print Service Plugin installed and enabled | `SYSTEM_SERVICE` | Job is handed to the Android print framework |
| Host-based, a network print host is configured | `PRINT_HOST` | Enhanced PDF is sent over IPP to the host |
| Host-based, neither available | `NONE` | Nothing is transmitted; the app shows the cause, the driver name and the two routes |

4. `PrintCoordinator.submitUsb` re-checks the language at print time and throws a
   `PrintFailure` with a code (`DRIVER_MISSING`, `UNSUPPORTED_LANGUAGE`, ...) instead of
   writing bytes. No PCL or PDF is ever sent to an ACL printer.

## Route 1: HP Print Service Plugin

1. Install **HP Print Service Plugin** from Google Play.
2. Android Settings → Connected devices → Connection preferences → Printing → enable it.
3. In BOARDIFIED: Printers → your M1005 → the row should now say the job will go through
   the Android print service.
4. Print, and choose the printer in the Android dialog.

BOARDIFIED detects the plugin by package (`com.hp.android.printservice`) and only offers this
route when it is installed and enabled. Whether the plugin itself supports a USB-attached
M1005 depends on HP; if the model does not appear in the dialog, use route 2. BOARDIFIED
does not claim success until the print framework accepts the job.

## Route 2: print host (CUPS + foo2xqx)

This is the route that is known to work for this printer, because it uses the same driver
as Linux desktops.

On a Raspberry Pi, an old laptop or any always-on Linux box with the printer attached by USB:

```bash
sudo apt install cups printer-driver-foo2zjs
sudo usermod -aG lpadmin "$USER"
# CUPS web UI: http://<host>:631 → Administration → Add Printer
#   Device: HP LaserJet M1005 MFP (USB)
#   Make: HP, Model: HP LaserJet M1005 FPD (foo2xqx)
sudo cupsctl --share-printers --remote-any
```

Then in BOARDIFIED: Printers → **Add printer manually** → enter the host IP and port `631`.
BOARDIFIED verifies IPP with `Get-Printer-Attributes` before saving, so a wrong address is
rejected instead of silently queued. Printing then uses the enhanced PDF over IPP; the host
renders it with foo2xqx and sends ACL to the printer.

A hardware USB-to-Ethernet print server that speaks IPP or LPR works the same way.

## What is not implemented, and why

A direct USB ACL backend would need:

- the ACL/XQX chunk framing (`XQX_START_DOC`, `XQX_START_PAGE`, `XQX_JBIG`, ...), and
- a **JBIG (ITU-T T.82) encoder** for every page, including the arithmetic coder and
  context templates.

The reference implementation is `foo2xqx` plus `jbigkit` (GPL-2, several thousand lines of
C). Porting it without a printer to test against would risk sending malformed raster data,
which can waste paper or hang the printer. BOARDIFIED therefore documents the dependency
and routes the job instead of guessing. If you want this implemented, the honest next step
is a port of `foo2xqx`/`jbigkit` validated against a real M1005, with the printer's
`GET_PORT_STATUS` used as the acceptance signal.

## Verification status

- Classification, model matching and backend selection are covered by unit tests
  (`PrinterCompatibilityTest`, `BackendSelectorTest`).
- No physical M1005 was available in the build environment, so no print was produced here.
  The CUPS + foo2xqx route is the one to validate first; record the result in
  `docs/TESTING.md`.
