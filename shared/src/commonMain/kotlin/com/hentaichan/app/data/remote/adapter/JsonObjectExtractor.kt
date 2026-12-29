package com.hentaichan.app.data.remote.adapter

internal object JsonObjectExtractor {

    fun extractAssignedObject(source: String, variableName: String): String? {
        val pattern = Regex("""\b(?:const|let|var)\s+${Regex.escape(variableName)}\s*=\s*""")
        for (match in pattern.findAll(source)) {
            val openIndex = source.indexOf('{', match.range.last + 1)
            if (openIndex < 0) continue
            val between = source.substring(match.range.last + 1, openIndex)
            if (between.isNotBlank()) continue
            val extracted = extractBalancedBraces(source, openIndex)
            if (extracted != null) return extracted
        }
        return null
    }

    fun extractBalancedBraces(source: String, openBraceIndex: Int): String? {
        if (openBraceIndex < 0 || openBraceIndex >= source.length || source[openBraceIndex] != '{') {
            return null
        }
        var depth = 0
        var quoteChar: Char? = null
        var escaped = false

        for (i in openBraceIndex until source.length) {
            val ch = source[i]
            if (quoteChar != null) {
                if (escaped) {
                    escaped = false
                } else if (ch == '\\') {
                    escaped = true
                } else if (ch == quoteChar) {
                    quoteChar = null
                }
                continue
            }
            when (ch) {
                '"', '\'' -> quoteChar = ch
                '{' -> depth++
                '}' -> {
                    depth--
                    if (depth == 0) {
                        return source.substring(openBraceIndex, i + 1)
                    }
                }
            }
        }
        return null
    }

    fun normalizeJsObjectToJson(jsObject: String): String {
        val result = StringBuilder(jsObject.length + 32)
        var i = 0
        val length = jsObject.length

        while (i < length) {
            val ch = jsObject[i]
            if (ch == '"' || ch == '\'') {
                i = copyStringAsDoubleQuotedJson(jsObject, i, result)
                continue
            }
            if (isJsIdentifierStart(ch)) {
                val start = i
                var end = i + 1
                while (end < length && isJsIdentifierPart(jsObject[end])) {
                    end++
                }
                var lookahead = end
                while (lookahead < length && jsObject[lookahead].isWhitespace()) {
                    lookahead++
                }
                if (lookahead < length && jsObject[lookahead] == ':') {
                    val prevNonWhitespace = findPreviousNonWhitespace(result)
                    if (prevNonWhitespace == '{' || prevNonWhitespace == ',') {
                        result.append('"').append(jsObject, start, end).append('"')
                        i = end
                        continue
                    }
                }
                result.append(jsObject, start, end)
                i = end
                continue
            }
            if (ch == ',') {
                var lookahead = i + 1
                while (lookahead < length && jsObject[lookahead].isWhitespace()) {
                    lookahead++
                }
                if (lookahead < length && (jsObject[lookahead] == '}' || jsObject[lookahead] == ']')) {
                    i++
                    continue
                }
            }
            result.append(ch)
            i++
        }
        return result.toString()
    }

    private fun copyStringAsDoubleQuotedJson(
        source: String,
        startIndex: Int,
        out: StringBuilder,
    ): Int {
        val quote = source[startIndex]
        out.append('"')
        var i = startIndex + 1
        var escaped = false
        while (i < source.length) {
            val ch = source[i]
            if (escaped) {
                if (quote == '\'' && ch == '\'') {
                    out.append('\'')
                } else {
                    out.append('\\').append(ch)
                }
                escaped = false
                i++
                continue
            }
            if (ch == '\\') {
                escaped = true
                i++
                continue
            }
            if (ch == quote) {
                out.append('"')
                return i + 1
            }
            if (quote == '\'' && ch == '"') {
                out.append("\\\"")
            } else {
                out.append(ch)
            }
            i++
        }
        out.append('"')
        return source.length
    }

    private fun isJsIdentifierStart(ch: Char): Boolean {
        return ch == '_' || ch == '$' || ch in 'a'..'z' || ch in 'A'..'Z'
    }

    private fun isJsIdentifierPart(ch: Char): Boolean {
        return isJsIdentifierStart(ch) || ch in '0'..'9'
    }

    private fun findPreviousNonWhitespace(builder: StringBuilder): Char? {
        for (i in builder.length - 1 downTo 0) {
            val ch = builder[i]
            if (!ch.isWhitespace()) return ch
        }
        return null
    }
}
