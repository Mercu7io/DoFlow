package com.redpandaium.doflow.domain.markdown

sealed interface MarkdownBlock {
    data class Heading(val level: Int, val text: String) : MarkdownBlock
    data class Checklist(val checked: Boolean, val text: String) : MarkdownBlock
    data class Bullet(val text: String) : MarkdownBlock
    data class Quote(val text: String) : MarkdownBlock
    data class CodeLine(val text: String) : MarkdownBlock
    data class Paragraph(val text: String) : MarkdownBlock
    data object Blank : MarkdownBlock
}

sealed interface MarkdownSpan {
    data class Plain(val text: String) : MarkdownSpan
    data class Bold(val text: String) : MarkdownSpan
    data class Italic(val text: String) : MarkdownSpan
    data class Code(val text: String) : MarkdownSpan
    data class Link(val label: String, val url: String) : MarkdownSpan
}

object MarkdownLineParser {

    fun parseBlocks(markdown: String): List<MarkdownBlock> {
        if (markdown.isEmpty()) return emptyList()
        val lines = markdown.replace("\r\n", "\n").split('\n')
        val out = ArrayList<MarkdownBlock>(lines.size)
        var inCodeFence = false
        for (rawLine in lines) {
            val trimmed = rawLine.trim()
            if (trimmed.startsWith("```")) {
                inCodeFence = !inCodeFence
                continue
            }
            if (inCodeFence) {
                out += MarkdownBlock.CodeLine(rawLine)
                continue
            }
            if (trimmed.isEmpty()) {
                out += MarkdownBlock.Blank
                continue
            }
            val block = when {
                trimmed.startsWith("### ") -> MarkdownBlock.Heading(3, trimmed.removePrefix("### ").trim())
                trimmed.startsWith("## ") -> MarkdownBlock.Heading(2, trimmed.removePrefix("## ").trim())
                trimmed.startsWith("# ") -> MarkdownBlock.Heading(1, trimmed.removePrefix("# ").trim())
                trimmed.startsWith("- [x] ", ignoreCase = true) || trimmed.startsWith("* [x] ", ignoreCase = true) ->
                    MarkdownBlock.Checklist(true, trimmed.substring(6).trim())
                trimmed.startsWith("- [ ] ") || trimmed.startsWith("* [ ] ") ->
                    MarkdownBlock.Checklist(false, trimmed.substring(6).trim())
                trimmed.startsWith("- ") || trimmed.startsWith("* ") ->
                    MarkdownBlock.Bullet(trimmed.substring(2).trim())
                trimmed.startsWith("> ") -> MarkdownBlock.Quote(trimmed.removePrefix("> ").trim())
                else -> MarkdownBlock.Paragraph(rawLine)
            }
            out += block
        }
        return out
    }

    fun parseInlineSpans(text: String): List<MarkdownSpan> {
        if (text.isEmpty()) return emptyList()
        val spans = mutableListOf<MarkdownSpan>()
        var i = 0
        val plain = StringBuilder()

        fun flushPlain() {
            if (plain.isNotEmpty()) {
                spans += MarkdownSpan.Plain(plain.toString())
                plain.clear()
            }
        }

        while (i < text.length) {
            when {
                text.startsWith("**", i) -> {
                    val end = text.indexOf("**", i + 2)
                    if (end > i + 2) {
                        flushPlain()
                        spans += MarkdownSpan.Bold(text.substring(i + 2, end))
                        i = end + 2
                    } else {
                        plain.append(text[i++])
                    }
                }
                text[i] == '`' -> {
                    val end = text.indexOf('`', i + 1)
                    if (end > i + 1) {
                        flushPlain()
                        spans += MarkdownSpan.Code(text.substring(i + 1, end))
                        i = end + 1
                    } else {
                        plain.append(text[i++])
                    }
                }
                text[i] == '[' -> {
                    val closeBracket = text.indexOf(']', i + 1)
                    val openParen = if (closeBracket > i + 1 && closeBracket + 1 < text.length && text[closeBracket + 1] == '(') closeBracket + 1 else -1
                    val closeParen = if (openParen > 0) text.indexOf(')', openParen + 1) else -1
                    if (openParen > 0 && closeParen > openParen + 1) {
                        val label = text.substring(i + 1, closeBracket)
                        val url = text.substring(openParen + 1, closeParen).trim()
                        if (url.startsWith("http://", ignoreCase = true) || url.startsWith("https://", ignoreCase = true)) {
                            flushPlain()
                            spans += MarkdownSpan.Link(label, url)
                            i = closeParen + 1
                        } else {
                            plain.append(text[i++])
                        }
                    } else {
                        plain.append(text[i++])
                    }
                }
                text[i] == '*' -> {
                    val end = text.indexOf('*', i + 1)
                    if (end > i + 1) {
                        flushPlain()
                        spans += MarkdownSpan.Italic(text.substring(i + 1, end))
                        i = end + 1
                    } else {
                        plain.append(text[i++])
                    }
                }
                else -> plain.append(text[i++])
            }
        }
        flushPlain()
        return spans
    }
}
