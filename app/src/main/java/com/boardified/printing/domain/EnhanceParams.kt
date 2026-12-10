package com.boardified.printing.domain

/**
 * Non-destructive enhancement parameters. Every value is a normalised control that the
 * enhancement engine translates into image operations. Nothing is applied to the source
 * document; parameters are re-applied on demand.
 */
data class EnhanceParams(
    /** Master darkness: -100 (lighter) .. 100 (maximum black). */
    val darkness: Float = 0f,
    val brightness: Float = 0f,
    val contrast: Float = 0f,
    val blackPoint: Float = 0f,
    val whitePoint: Float = 100f,
    val gamma: Float = 1f,
    val exposure: Float = 0f,
    /** Global threshold level 0..100, used when [blackAndWhite] is on. */
    val threshold: Float = 55f,
    /** Adaptive (local mean) threshold strength 0..100. 0 disables it. */
    val adaptiveThreshold: Float = 0f,
    val localContrast: Float = 0f,
    val grayscale: Boolean = true,
    val blackAndWhite: Boolean = false,
    val backgroundRemoval: Float = 0f,
    val paperWhitening: Float = 0f,
    val textDarkening: Float = 0f,
    val edgeSharpening: Float = 0f,
    val noiseReduction: Float = 0f,
    /** Minimum dark-speck size in pixels to keep (0 disables the filter). */
    val speckleRemoval: Int = 0,
    val shadowRemoval: Float = 0f,
    val deskew: Boolean = false,
    val borderRemoval: Boolean = false,
    val faintTextRecovery: Float = 0f,
    val thinLinePreservation: Float = 0f,
    val fineDetailPreservation: Float = 0f
) {
    val isNeutral: Boolean
        get() = darkness == 0f && brightness == 0f && contrast == 0f && blackPoint == 0f &&
            whitePoint == 100f && gamma == 1f && exposure == 0f && adaptiveThreshold == 0f &&
            localContrast == 0f && !blackAndWhite && backgroundRemoval == 0f && paperWhitening == 0f &&
            textDarkening == 0f && edgeSharpening == 0f && noiseReduction == 0f && speckleRemoval == 0 &&
            shadowRemoval == 0f && !deskew && !borderRemoval && faintTextRecovery == 0f

    fun describe(): String = buildString {
        if (isNeutral) {
            append("No enhancement")
        } else {
            append("Darkness ${darkness.toInt()}")
            if (blackAndWhite) append(" · B&W")
            if (backgroundRemoval > 0f) append(" · BG ${backgroundRemoval.toInt()}%")
            if (textDarkening > 0f) append(" · Text ${textDarkening.toInt()}%")
            if (adaptiveThreshold > 0f) append(" · Adaptive ${adaptiveThreshold.toInt()}%")
            if (deskew) append(" · Deskew")
            if (borderRemoval) append(" · Crop")
        }
    }

    companion object {
        val NEUTRAL = EnhanceParams()

        fun forPreset(preset: DarknessPreset, current: EnhanceParams = NEUTRAL): EnhanceParams = when (preset) {
            DarknessPreset.ORIGINAL -> NEUTRAL.copy(grayscale = current.grayscale)
            DarknessPreset.SLIGHTLY_DARKER -> NEUTRAL.copy(
                darkness = 15f, contrast = 10f, textDarkening = 15f,
                backgroundRemoval = 20f, paperWhitening = 20f
            )
            DarknessPreset.DARKER -> NEUTRAL.copy(
                darkness = 30f, contrast = 20f, blackPoint = 5f, textDarkening = 30f,
                backgroundRemoval = 40f, paperWhitening = 40f, faintTextRecovery = 15f
            )
            DarknessPreset.STRONG_DARK -> NEUTRAL.copy(
                darkness = 45f, contrast = 30f, blackPoint = 10f, gamma = 0.85f,
                textDarkening = 45f, backgroundRemoval = 60f, paperWhitening = 60f,
                faintTextRecovery = 30f, localContrast = 15f
            )
            DarknessPreset.EXTRA_DARK -> NEUTRAL.copy(
                darkness = 60f, contrast = 40f, blackPoint = 14f, gamma = 0.75f,
                textDarkening = 60f, backgroundRemoval = 70f, paperWhitening = 70f,
                faintTextRecovery = 50f, localContrast = 25f, thinLinePreservation = 50f
            )
            DarknessPreset.MAX_READABILITY -> NEUTRAL.copy(
                darkness = 70f, contrast = 45f, blackPoint = 18f, gamma = 0.7f,
                textDarkening = 70f, backgroundRemoval = 80f, paperWhitening = 85f,
                faintTextRecovery = 65f, localContrast = 30f, adaptiveThreshold = 25f,
                thinLinePreservation = 60f, edgeSharpening = 15f
            )
            DarknessPreset.FAINT_PRINTER -> NEUTRAL.copy(
                darkness = 55f, contrast = 35f, blackPoint = 12f, gamma = 0.8f,
                faintTextRecovery = 60f, textDarkening = 55f, backgroundRemoval = 60f,
                paperWhitening = 70f, localContrast = 25f, thinLinePreservation = 70f,
                noiseReduction = 10f
            )
            DarknessPreset.PHOTOCOPY -> NEUTRAL.copy(
                grayscale = true, contrast = 40f, backgroundRemoval = 75f, paperWhitening = 80f,
                shadowRemoval = 50f, noiseReduction = 20f, speckleRemoval = 4,
                deskew = true, borderRemoval = true, localContrast = 20f
            )
            DarknessPreset.TEXT_ONLY_BLACK -> NEUTRAL.copy(
                grayscale = true, blackAndWhite = true, threshold = 62f, textDarkening = 60f,
                backgroundRemoval = 70f, paperWhitening = 100f, speckleRemoval = 6,
                thinLinePreservation = 50f, noiseReduction = 15f, borderRemoval = true
            )
            DarknessPreset.CUSTOM -> current
        }

        fun forMode(mode: EnhancementMode): EnhanceParams = when (mode) {
            EnhancementMode.TEXT -> NEUTRAL.copy(
                darkness = 20f, contrast = 20f, textDarkening = 35f, backgroundRemoval = 45f,
                paperWhitening = 55f, edgeSharpening = 10f, thinLinePreservation = 40f,
                faintTextRecovery = 25f
            )
            EnhancementMode.NOTES -> NEUTRAL.copy(
                darkness = 30f, contrast = 25f, faintTextRecovery = 55f, localContrast = 35f,
                shadowRemoval = 45f, thinLinePreservation = 70f, noiseReduction = 15f,
                backgroundRemoval = 40f, paperWhitening = 45f, fineDetailPreservation = 50f
            )
            EnhancementMode.SCHOOL -> NEUTRAL.copy(
                darkness = 35f, contrast = 30f, textDarkening = 45f, localContrast = 25f,
                backgroundRemoval = 50f, paperWhitening = 60f, thinLinePreservation = 55f,
                fineDetailPreservation = 40f, edgeSharpening = 15f
            )
            EnhancementMode.PHOTOCOPY -> NEUTRAL.copy(
                grayscale = true, contrast = 40f, backgroundRemoval = 75f, paperWhitening = 80f,
                shadowRemoval = 50f, noiseReduction = 20f, speckleRemoval = 4,
                deskew = true, borderRemoval = true, localContrast = 20f
            )
            EnhancementMode.MAX_BLACK -> NEUTRAL.copy(
                darkness = 65f, contrast = 45f, blackPoint = 18f, textDarkening = 70f,
                backgroundRemoval = 85f, paperWhitening = 90f, faintTextRecovery = 60f,
                adaptiveThreshold = 20f, thinLinePreservation = 50f
            )
            EnhancementMode.LOW_TONER -> NEUTRAL.copy(
                darkness = 40f, contrast = 25f, gamma = 0.9f, textDarkening = 40f,
                backgroundRemoval = 55f, paperWhitening = 65f, faintTextRecovery = 45f,
                noiseReduction = 15f, thinLinePreservation = 65f, edgeSharpening = 5f
            )
        }
    }
}
