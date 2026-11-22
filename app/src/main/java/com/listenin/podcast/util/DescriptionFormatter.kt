package com.listenin.podcast.util

object DescriptionFormatter {

    /**
     * Cleans and formats raw podcast and episode descriptions:
     * - Preserves paragraph boundaries (<p>, </p>, <div>, </div>)
     * - Preserves line breaks (<br>, <br/>, <br />)
     * - Formats list items (<li>) with bullet points
     * - Strips residual HTML tags
     * - Decodes named and numeric HTML entities (&amp;, &quot;, &#39;, &nbsp;, etc.)
     * - Normalizes newlines so paragraphs and lines don't merge into each other.
     */
    fun cleanAndFormat(raw: String?): String {
        if (raw.isNullOrBlank()) return ""

        var text = raw

        // Standardize carriage returns
        text = text.replace("\r\n", "\n").replace("\r", "\n")

        // Replace <br> and <br/> with line breaks
        text = text.replace("(?i)<br\\s*/?>".toRegex(), "\n")

        // Replace paragraph and block closing tags with double newlines
        text = text.replace("(?i)</p>".toRegex(), "\n\n")
        text = text.replace("(?i)</div>".toRegex(), "\n\n")
        text = text.replace("(?i)</h[1-6]>".toRegex(), "\n\n")
        text = text.replace("(?i)</tr>".toRegex(), "\n")

        // Format list items
        text = text.replace("(?i)<li[^>]*>".toRegex(), "\n• ")
        text = text.replace("(?i)</li>".toRegex(), "")
        text = text.replace("(?i)</[ou]l>".toRegex(), "\n\n")

        // Remove any remaining HTML tags
        text = text.replace("<[^>]*>".toRegex(), "")

        // Decode HTML entities
        text = decodeHtmlEntities(text)

        // Trim each line's trailing whitespace
        val trimmedLines = text.lines().map { it.trimEnd() }
        text = trimmedLines.joinToString("\n")

        // Collapse 3 or more consecutive newlines into 2
        text = text.replace("\n{3,}".toRegex(), "\n\n")

        return text.trim()
    }

    private fun decodeHtmlEntities(input: String): String {
        var str = input
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&apos;", "'")
            .replace("&#39;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&ndash;", "–")
            .replace("&mdash;", "—")
            .replace("&lsquo;", "‘")
            .replace("&rsquo;", "’")
            .replace("&ldquo;", "“")
            .replace("&rdquo;", "”")
            .replace("&bull;", "•")
            .replace("&hellip;", "…")
            .replace("&copy;", "©")
            .replace("&reg;", "®")
            .replace("&trade;", "™")

        // Decimal numeric entities (e.g. &#8217;)
        str = "&#(\\d+);".toRegex().replace(str) { match ->
            val code = match.groupValues[1].toIntOrNull()
            if (code != null && code in 1..0x10FFFF) {
                Character.toString(code)
            } else {
                match.value
            }
        }

        // Hexadecimal numeric entities (e.g. &#x2019;)
        str = "&#x([0-9a-fA-F]+);".toRegex().replace(str) { match ->
            val code = match.groupValues[1].toIntOrNull(16)
            if (code != null && code in 1..0x10FFFF) {
                Character.toString(code)
            } else {
                match.value
            }
        }

        return str
    }
}
