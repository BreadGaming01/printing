package com.boardified.printing.util

import com.boardified.printing.domain.ColorMode
import com.boardified.printing.domain.DarknessPreset
import com.boardified.printing.domain.DuplexMode
import com.boardified.printing.domain.EnhanceParams
import com.boardified.printing.domain.EnhancementMode
import com.boardified.printing.domain.Orientation
import com.boardified.printing.domain.PaperSize
import com.boardified.printing.domain.PrintPreset
import org.json.JSONObject

/** Compact JSON codec for preset payloads stored in Room. */
object PresetCodec {

    fun encode(preset: PrintPreset): String {
        val p = preset.enhanceParams
        val params = JSONObject()
            .put("darkness", p.darkness.toDouble())
            .put("brightness", p.brightness.toDouble())
            .put("contrast", p.contrast.toDouble())
            .put("blackPoint", p.blackPoint.toDouble())
            .put("whitePoint", p.whitePoint.toDouble())
            .put("gamma", p.gamma.toDouble())
            .put("exposure", p.exposure.toDouble())
            .put("threshold", p.threshold.toDouble())
            .put("adaptiveThreshold", p.adaptiveThreshold.toDouble())
            .put("localContrast", p.localContrast.toDouble())
            .put("grayscale", p.grayscale)
            .put("blackAndWhite", p.blackAndWhite)
            .put("backgroundRemoval", p.backgroundRemoval.toDouble())
            .put("paperWhitening", p.paperWhitening.toDouble())
            .put("textDarkening", p.textDarkening.toDouble())
            .put("edgeSharpening", p.edgeSharpening.toDouble())
            .put("noiseReduction", p.noiseReduction.toDouble())
            .put("speckleRemoval", p.speckleRemoval)
            .put("shadowRemoval", p.shadowRemoval.toDouble())
            .put("deskew", p.deskew)
            .put("borderRemoval", p.borderRemoval)
            .put("faintTextRecovery", p.faintTextRecovery.toDouble())
            .put("thinLinePreservation", p.thinLinePreservation.toDouble())
            .put("fineDetailPreservation", p.fineDetailPreservation.toDouble())
        return JSONObject()
            .put("params", params)
            .put("mode", preset.mode.name)
            .put("darknessPreset", preset.darknessPreset.name)
            .put("paper", preset.paperSize.label)
            .put("orientation", preset.orientation.name)
            .put("colorMode", preset.colorMode.name)
            .put("duplex", preset.duplex.name)
            .put("fitToPage", preset.fitToPage)
            .toString()
    }

    fun decode(json: String, id: Long, name: String, builtIn: Boolean, createdAt: Long): PrintPreset? = try {
        val root = JSONObject(json)
        val p = root.optJSONObject("params") ?: JSONObject()
        val params = EnhanceParams(
            darkness = p.optDouble("darkness", 0.0).toFloat(),
            brightness = p.optDouble("brightness", 0.0).toFloat(),
            contrast = p.optDouble("contrast", 0.0).toFloat(),
            blackPoint = p.optDouble("blackPoint", 0.0).toFloat(),
            whitePoint = p.optDouble("whitePoint", 100.0).toFloat(),
            gamma = p.optDouble("gamma", 1.0).toFloat(),
            exposure = p.optDouble("exposure", 0.0).toFloat(),
            threshold = p.optDouble("threshold", 55.0).toFloat(),
            adaptiveThreshold = p.optDouble("adaptiveThreshold", 0.0).toFloat(),
            localContrast = p.optDouble("localContrast", 0.0).toFloat(),
            grayscale = p.optBoolean("grayscale", true),
            blackAndWhite = p.optBoolean("blackAndWhite", false),
            backgroundRemoval = p.optDouble("backgroundRemoval", 0.0).toFloat(),
            paperWhitening = p.optDouble("paperWhitening", 0.0).toFloat(),
            textDarkening = p.optDouble("textDarkening", 0.0).toFloat(),
            edgeSharpening = p.optDouble("edgeSharpening", 0.0).toFloat(),
            noiseReduction = p.optDouble("noiseReduction", 0.0).toFloat(),
            speckleRemoval = p.optInt("speckleRemoval", 0),
            shadowRemoval = p.optDouble("shadowRemoval", 0.0).toFloat(),
            deskew = p.optBoolean("deskew", false),
            borderRemoval = p.optBoolean("borderRemoval", false),
            faintTextRecovery = p.optDouble("faintTextRecovery", 0.0).toFloat(),
            thinLinePreservation = p.optDouble("thinLinePreservation", 0.0).toFloat(),
            fineDetailPreservation = p.optDouble("fineDetailPreservation", 0.0).toFloat()
        )
        PrintPreset(
            id = id,
            name = name,
            builtIn = builtIn,
            enhanceParams = params,
            mode = EnhancementMode.fromLabel(root.optString("mode")),
            darknessPreset = DarknessPreset.fromLabel(root.optString("darknessPreset")),
            paperSize = PaperSize.fromLabel(root.optString("paper")),
            orientation = Orientation.fromLabel(root.optString("orientation")),
            colorMode = ColorMode.fromLabel(root.optString("colorMode")),
            duplex = DuplexMode.fromLabel(root.optString("duplex")),
            fitToPage = root.optBoolean("fitToPage", true),
            createdAt = createdAt
        )
    } catch (t: Throwable) {
        null
    }
}
