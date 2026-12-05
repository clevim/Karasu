package karasu.reader

/**
 * How long a screen of text stays up. [paceSeconds] is the reader's pace choice; [DEFAULT_PACE]
 * leaves the estimate as it is. A page with no text found gets the plain pace: it may be art, or
 * the OCR language may be wrong.
 *
 * [language] is the BCP-47 tag of the text on screen. Per character:
 * - Latin, 65 ms, set for Portuguese: Brazilian adults read 1100 characters a minute aloud
 *   (Messias et al. 2008) and silent reading is faster (Brysbaert 2019); the difference is slack
 *   for reading in bed.
 * - Chinese, 150 ms: 260 words a minute at 1.5 characters a word (Brysbaert 2019).
 * - Korean, 90 ms: 226 words a minute (same), assuming 3 syllables a word.
 * - Japanese, 150 ms: no figure found, taken as Chinese.
 *
 * ponytail: the per-balloon and base costs are guesses.
 */
fun pageDelayMillis(chars: Int, balloons: Int, language: String, paceSeconds: Int): Long {
    if (balloons == 0) return paceSeconds * 1000L
    val perChar = when (language.substringBefore('-')) {
        "zh", "ja" -> 150L
        "ko" -> 90L
        else -> 65L
    }
    val reading = 3_000L + chars * perChar + balloons * 500L
    return (reading * paceSeconds / DEFAULT_PACE).coerceIn(4_000L, 45_000L)
}

/**
 * The factor over the estimate, corrected by what the reader does: a page turned early means
 * [tooSlow]; going back means the opposite, and weighs more.
 */
fun learnedPace(factor: Float, tooSlow: Boolean): Float =
    (factor * if (tooSlow) 0.95f else 1.1f).coerceIn(0.6f, 1.8f)

const val DEFAULT_PACE = 12
