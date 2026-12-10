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

## USB OTG printing

USB printers are reached through Android's USB host API, not through a driver.

1. The device must expose an interface with class 7 (printer). Devices without one are not
   listed, so a USB stick or a keyboard never appears as a printer.
2. BOARDIFIED asks for USB permission and, once granted, sends the printer-class
   `GET_DEVICE_ID` request (control transfer `0xA1 / 0x00`). The reply is the IEEE-1284
   device ID, for example `MFG:HP;MDL:LaserJet P2015;CMD:PCL5c,PJL;CLS:PRINTER;`.
3. The `CMD:` list decides what is sent:

| Command set | Path | Notes |
| --- | --- | --- |
| `PCL5c`, `PCL5e`, `PCLXL` | PCL 5 raster | 1-bit rows, PackBits (mode 2), 300 dpi, `ESC&l#A/O/X/S`, `ESC*r#S/T`, `ESC*b#W` |
| `PDF` | PDF passthrough | The prepared PDF is streamed unchanged |
| `ZJS`, `GDI`, `CAPT`, `ESC/P-R`, `BJ` and similar | Not sent | Host-based language; needs the vendor print service or a print server |

After the transfer, `GET_PORT_STATUS` (`0xA1 / 0x01`) is read. Bit 3 is paper-empty, bit 4
is selected, bit 5 is "not error". A job is marked complete only when every byte was
written and the status has no error or paper-empty bit.

The same printers are published to the Android print framework by `UsbPrintService`, so
other apps can print to them from the system dialog. The system path requires USB access to
have been granted in BOARDIFIED already, because a background print service cannot show a
permission dialog.

### Models that cannot be driven over raw USB

The HP LaserJet 1005, 1018 and 1020 (and many other entry-level lasers) are host-based:
the printer has no page description language at all, and the vendor driver does the
rendering. They report a vendor command set such as `ZJS`, or none. BOARDIFIED detects
this, says so explicitly and routes the job through the Android print framework, where the
HP Print Service Plugin or a print server can handle it. It never writes arbitrary bytes to
a printer in the hope that something comes out.
