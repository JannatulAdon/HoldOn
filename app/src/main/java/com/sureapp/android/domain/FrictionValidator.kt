package com.sureapp.android.domain

import kotlin.random.Random

data class ReasonValidationResult(
    val isValid: Boolean,
    val normalizedText: String,
    val errorMessage: String? = null,
)

/**
 * Pure validation and challenge generation for friction gates.
 */
object FrictionValidator {
    // Exclude ambiguous glyphs: 0, O, 1, I, L
    private const val GIBBERISH_ALPHABET = "ABCDEFGHJKMNPQRSTUVWXYZ23456789"

    fun generateGibberish(length: Int, random: Random = Random.Default): String {
        if (length <= 0) return ""
        val raw = buildString(length) {
            repeat(length) {
                append(GIBBERISH_ALPHABET[random.nextInt(GIBBERISH_ALPHABET.length)])
            }
        }
        return formatGrouped(raw)
    }

    fun isGibberishMatch(expected: String, input: String): Boolean {
        val normExpected = normalizeGibberish(expected)
        val normInput = normalizeGibberish(input)
        return normExpected.isNotEmpty() && normExpected == normInput
    }

    fun validateReason(input: String, minChars: Int): ReasonValidationResult {
        val normalized = input.trim().replace(Regex("\\s+"), " ")
        if (minChars <= 0) {
            return ReasonValidationResult(isValid = true, normalizedText = normalized)
        }
        if (normalized.length < minChars) {
            return ReasonValidationResult(
                isValid = false,
                normalizedText = normalized,
                errorMessage = "Write at least $minChars characters (${normalized.length}/$minChars)",
            )
        }

        val compact = normalized.replace(" ", "").lowercase()
        val minUnique = minOf(5, compact.length)
        if (compact.toSet().size < minUnique) {
            return ReasonValidationResult(
                isValid = false,
                normalizedText = normalized,
                errorMessage = "Please write a real reason, not repeated characters",
            )
        }

        val maxCharCount = compact.groupingBy { it }.eachCount().values.maxOrNull() ?: 0
        if (compact.length >= 6 && maxCharCount.toDouble() / compact.length > 0.45) {
            return ReasonValidationResult(
                isValid = false,
                normalizedText = normalized,
                errorMessage = "Please write a genuine reason",
            )
        }

        if (compact.length >= 8 && hasShortPeriodicFiller(compact)) {
            return ReasonValidationResult(
                isValid = false,
                normalizedText = normalized,
                errorMessage = "Please avoid repeating filler patterns",
            )
        }

        val words = normalized.split(' ').filter { it.isNotBlank() }
        if (minChars >= 12 && words.size < 2) {
            return ReasonValidationResult(
                isValid = false,
                normalizedText = normalized,
                errorMessage = "Use at least 2 words explaining your purpose",
            )
        }

        return ReasonValidationResult(isValid = true, normalizedText = normalized)
    }

    private fun normalizeGibberish(value: String): String =
        value.replace("-", "").replace(" ", "").trim().uppercase()

    private fun formatGrouped(raw: String): String {
        if (raw.length <= 4) return raw
        if (raw.length % 4 == 0) {
            return raw.chunked(4).joinToString("-")
        }
        val chunks = raw.chunked(3).toMutableList()
        if (chunks.size >= 2 && chunks.last().length == 1) {
            val last = chunks.removeAt(chunks.lastIndex)
            chunks[chunks.lastIndex] = chunks.last() + last
        }
        return chunks.joinToString("-")
    }

    private fun hasShortPeriodicFiller(compact: String): Boolean {
        for (period in 1..4) {
            if (period >= compact.length) continue
            var periodic = true
            for (i in compact.indices) {
                if (compact[i] != compact[i % period]) {
                    periodic = false
                    break
                }
            }
            if (periodic) return true
        }
        return false
    }
}
