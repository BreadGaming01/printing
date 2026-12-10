# BOARDIFIED printer compatibility

## How a printer is considered "connected"

BOARDIFIED never enables printing because a printer *looks* supported. A printer is shown as
online only after one of these succeeds:

1. **IPP** — a real `Get-Printer-Attributes` request answered on port 631 (or the
   advertised port) with a valid IPP response.
2. **TCP reachability** — a socket connects to the advertised port. The printer is then
   labelled *reachable*, not *online*, and direct IPP printing stays disabled.
3. **Android print service** — the system print framework resolves a service for the
   printer. BOARDIFIED hands the job over and records it as *sent*, not *completed*.

If none of these succeed, the printer is listed as offline and the diagnostics screen says
so.

## Supported paths

| Printer capability | What BOARDIFIED does |
| --- | --- |
| IPP + `application/pdf` in `document-format-supported` | Offers direct IPP printing with copies, sides, media and colour mode, then polls job state. |
| IPP without PDF | Prepares an enhanced PDF and opens the Android print dialog; the installed print service rasterises it. |
| Vendor/Mopria print service installed | Android print dialog. Settings unsupported by the printer are disabled or labelled. |
| Raw 9100 / LPD only | Detected and explained. BOARDIFIED does not fabricate a PCL/PostScript driver. |
| USB printer-class device | Detected, USB permission requested. Printing requires a print service that supports USB, because the app produces PDF, not PCL. |

## HP LaserJet 1005 MFP

The LaserJet 1005 is a **host-based (GDI) printer**. It does not understand PDF, PCL or
PostScript; the host computer performs rasterisation. On Android this means:

- The printer can answer IPP only if it is behind a print server (a router with a USB print
  server, a Raspberry Pi running CUPS/AirPrint, or a NAS).
- Connected directly by USB to a phone, it needs an app or print service that implements
  the HP host-based protocol. The **HP Print Service Plugin** covers many HP models, but
  support for this specific model varies by plugin version and Android release. Mopria
  may work through a compatible print server.
- BOARDIFIED therefore:
  - verifies reachability and reports the real IPP/port state,
  - shows a compatibility assessment that names the host-based limitation,
  - offers **Open print settings** and a link to the HP Print Service Plugin,
  - always provides the enhancement pipeline so that, whichever path eventually prints,
    the page is darker and cleaner.

There is no honest way to promise universal driver installation. BOARDIFIED does not
download APKs, does not install services silently and does not claim a connection that was
not verified.

## Diagnostics checklist

The diagnostics screen reports:

- reachability and whether IPP answered
- open TCP ports (631, 9100, 515, 80)
- printer state and `printer-state-reasons`
- media sizes, colour support, duplex support, document formats, toner level when reported
- installed print services and whether the HP plugin is present
- the discovery log
- a plain-language compatibility assessment
