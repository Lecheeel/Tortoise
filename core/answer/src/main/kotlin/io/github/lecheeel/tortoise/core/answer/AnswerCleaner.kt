package io.github.lecheeel.tortoise.core.answer

/**
 * Removes common Markdown and LaTeX wrappers before the final answer is stored.
 */
internal object AnswerCleaner {

    fun clean(input: String): String {
        var output = input.trim()

        output = output
            .replace(Regex("""(?s)```[a-zA-Z0-9_-]*\s*(.*?)\s*```"""), "$1")
            .replace(Regex("""(?s)\$\$(.*?)\$\$"""), "$1")
            .replace(Regex("""(?s)\\\[(.*?)\\\]"""), "$1")
            .replace(Regex("""(?s)\\\((.*?)\\\)"""), "$1")
            .replace(Regex("""(?s)\$(.*?)\$"""), "$1")

        output = LatexUnicodeConverter.convert(output)

        output = output
            .lineSequence()
            .map { cleanMarkdownLine(it) }
            .filterNot { it.isBlank() && output.lineSequence().count() == 1 }
            .joinToString("\n")
            .trim()

        output = output
            .replace(Regex("""\*\*(.*?)\*\*"""), "$1")
            .replace(Regex("""__(.*?)__"""), "$1")
            .replace(Regex("""(?<!\*)\*(?!\s)(.*?)(?<!\s)\*(?!\*)"""), "$1")
            .replace(Regex("""(?<!_)_(?!\s)(.*?)(?<!\s)_(?!_)"""), "$1")
            .replace(Regex("""!\[([^]]*)]\([^)]+\)"""), "$1")
            .replace(Regex("""\[([^]]+)]\([^)]+\)"""), "$1")
            .replace(Regex("""`([^`]+)`"""), "$1")

        return output.trim()
    }

    private fun cleanMarkdownLine(line: String): String {
        var cleaned = line.trimEnd()
        cleaned = cleaned.replace(Regex("""^\s{0,3}#{1,6}\s+"""), "")
        cleaned = cleaned.replace(Regex("""^\s{0,3}>\s?"""), "")
        cleaned = cleaned.replace(Regex("""^\s*[-*+]\s+"""), "")
        cleaned = cleaned.replace(Regex("""^\s*\d+[.)]\s+"""), "")
        cleaned = cleaned.replace(Regex("""^\s*\|?(?:\s*:?-{3,}:?\s*\|)+\s*$"""), "")
        if (cleaned.contains("|")) {
            cleaned = cleaned.trim('|').split('|').joinToString(" ") { it.trim() }
        }
        return cleaned
    }
}
