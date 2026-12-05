package io.github.lecheeel.tortoise.core.answer

/**
 * Best-effort conversion for common LaTeX fragments that models tend to emit.
 */
internal object LatexUnicodeConverter {

    private val commandReplacements = listOf(
        "\\times" to "×",
        "\\cdot" to "·",
        "\\div" to "÷",
        "\\sqrt" to "√",
        "\\leq" to "≤",
        "\\le" to "≤",
        "\\geq" to "≥",
        "\\ge" to "≥",
        "\\neq" to "≠",
        "\\ne" to "≠",
        "\\approx" to "≈",
        "\\pm" to "±",
        "\\mp" to "∓",
        "\\infty" to "∞",
        "\\angle" to "∠",
        "\\degree" to "°",
        "\\pi" to "π",
        "\\theta" to "θ",
        "\\alpha" to "α",
        "\\beta" to "β",
        "\\gamma" to "γ",
        "\\delta" to "δ",
        "\\Delta" to "Δ",
        "\\lambda" to "λ",
        "\\mu" to "μ",
        "\\sum" to "Σ"
    )

    private val superscriptDigits = mapOf(
        '0' to '⁰',
        '1' to '¹',
        '2' to '²',
        '3' to '³',
        '4' to '⁴',
        '5' to '⁵',
        '6' to '⁶',
        '7' to '⁷',
        '8' to '⁸',
        '9' to '⁹',
        '+' to '⁺',
        '-' to '⁻',
        '=' to '⁼',
        '(' to '⁽',
        ')' to '⁾'
    )

    private val subscriptDigits = mapOf(
        '0' to '₀',
        '1' to '₁',
        '2' to '₂',
        '3' to '₃',
        '4' to '₄',
        '5' to '₅',
        '6' to '₆',
        '7' to '₇',
        '8' to '₈',
        '9' to '₉',
        '+' to '₊',
        '-' to '₋',
        '=' to '₌',
        '(' to '₍',
        ')' to '₎'
    )

    fun convert(input: String): String {
        var output = input
        commandReplacements.forEach { (latex, unicode) ->
            output = output.replace(latex, unicode)
        }

        output = output
            .replace(Regex("""\\frac\s*\{([^{}]+)\}\s*\{([^{}]+)\}"""), "$1/$2")
            .replace(Regex("""\\sqrt\s*\{([^{}]+)\}"""), "√($1)")
            .replace(Regex("""\^\{([^{}]+)\}""")) { match ->
                toScript(match.groupValues[1], superscriptDigits, '^')
            }
            .replace(Regex("""_\{([^{}]+)\}""")) { match ->
                toScript(match.groupValues[1], subscriptDigits, '_')
            }
            .replace(Regex("""\^([0-9+\-=()])""")) { match ->
                superscriptDigits[match.groupValues[1].first()]?.toString() ?: match.value
            }
            .replace(Regex("""_([0-9+\-=()])""")) { match ->
                subscriptDigits[match.groupValues[1].first()]?.toString() ?: match.value
            }

        return output
    }

    private fun toScript(value: String, replacements: Map<Char, Char>, prefix: Char): String {
        val converted = value.map { replacements[it] ?: return "$prefix{$value}" }.joinToString("")
        return converted
    }
}
