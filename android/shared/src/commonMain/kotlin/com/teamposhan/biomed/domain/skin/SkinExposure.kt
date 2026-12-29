package com.teamposhan.biomed.domain.skin

/**
 * Decides when the camera's brightness is right for the arm and the card, and is then held still.
 *
 * It used to be frozen a second and a half after the camera opened, wherever the phone pointed
 * then. Opened over a dark floor, everything that came later was washed out: glare is cut off at
 * full white, and what is cut off cannot be corrected afterwards.
 *
 * The grey card says what is right. A photographer's grey card gives back 18 % of the light,
 * which is 118 of 255 in a picture, and skin of every tone then lies well inside the range. The
 * same child also reads the same in a dim room and beside a window, because the lightness that
 * the skin angle is worked out from no longer depends on what the phone thinks looks nice.
 */
class SkinExposure {
    enum class Order { WAIT, DARKER, BRIGHTER, HOLD, RELEASE }
    enum class Light { SETTLING, GOOD, TOO_BRIGHT, TOO_DARK }

    /** The brightness is frozen; only pictures taken now may be measured. */
    var held = false
        private set
    var light = Light.SETTLING
        private set

    private var rest = REST
    private var steady = 0
    private var off = 0

    /**
     * @param card brightness of the grey card, 0 to 255, or null while it is not seen
     * @param skin whether bare skin fills its box
     * @param glare the share of the pixels in both boxes that are cut off at full white
     * @param canDarker whether the camera has a step left in that direction; likewise [canBrighter]
     */
    fun next(card: Int?, skin: Boolean, glare: Float, canDarker: Boolean, canBrighter: Boolean): Order {
        if (held) {
            val wrong = glare > GLARE || card != null && card !in CARD_HELD
            off = if (wrong) off + 1 else 0
            if (off < PATIENCE) return Order.WAIT
            held = false; off = 0; steady = 0; rest = REST; light = Light.SETTLING
            return Order.RELEASE
        }
        // A change shows only some pictures later; judged too soon it would swing back and forth.
        if (rest > 0) { rest--; return Order.WAIT }
        val bright = glare > GLARE || card != null && card > CARD.last
        val dark = !bright && card != null && card < CARD.first
        if (bright && canDarker) { steady = 0; rest = REST; light = Light.SETTLING; return Order.DARKER }
        if (dark && canBrighter) { steady = 0; rest = REST; light = Light.SETTLING; return Order.BRIGHTER }
        // The camera can do no more. A little off still gives a reading, glare and darkness do not.
        if (glare > GLARE) { steady = 0; light = Light.TOO_BRIGHT; return Order.WAIT }
        if (card != null && card < DARK) { steady = 0; light = Light.TOO_DARK; return Order.WAIT }
        light = Light.SETTLING
        steady = if (card != null && skin) steady + 1 else 0
        if (steady < STEADY) return Order.WAIT
        held = true; light = Light.GOOD
        return Order.HOLD
    }

    companion object {
        /** Around 118, by a third of a stop to either side. */
        val CARD = 102..136

        /** Once held it may wander further before everything is begun anew. */
        val CARD_HELD = 78..168
        const val GLARE = 0.02f
        const val DARK = 45
        private const val REST = 5
        private const val STEADY = 4
        private const val PATIENCE = 10

        /** The share of the pixels where a colour has reached full white. */
        fun glare(vararg patches: IntArray): Float {
            val all = patches.sumOf { it.size }
            if (all == 0) return 0f
            return patches.sumOf { patch -> patch.count { p -> (p shr 16 and 255) >= 251 || (p shr 8 and 255) >= 251 || (p and 255) >= 251 } } / all.toFloat()
        }
    }
}
