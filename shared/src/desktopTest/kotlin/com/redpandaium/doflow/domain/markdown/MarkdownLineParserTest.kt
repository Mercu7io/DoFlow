package com.redpandaium.doflow.domain.markdown

import kotlin.test.Test
import kotlin.test.assertEquals

class MarkdownLineParserTest {

    @Test
    fun parseBlocks_parsesHeadingsChecklistsBulletsQuotesAndCodeFences() {
        val md = """
            # Release Notes
            - [ ] Verify APK signing
            - [x] Run migration test
            * Bullet item
            > Reminder quote
            ```
            val x = 1
            ```
        """.trimIndent()

        val blocks = MarkdownLineParser.parseBlocks(md)
        assertEquals(
            listOf(
                MarkdownBlock.Heading(1, "Release Notes"),
                MarkdownBlock.Checklist(false, "Verify APK signing"),
                MarkdownBlock.Checklist(true, "Run migration test"),
                MarkdownBlock.Bullet("Bullet item"),
                MarkdownBlock.Quote("Reminder quote"),
                MarkdownBlock.CodeLine("val x = 1")
            ),
            blocks
        )
    }

    @Test
    fun parseInlineSpans_parsesFormattingAndRejectsUnsafeSchemes() {
        val spans = MarkdownLineParser.parseInlineSpans(
            "Check **bold**, *italic*, `code`, [Docs](https://open-todo.app) and [bad](javascript:alert(1))"
        )
        assertEquals(
            listOf(
                MarkdownSpan.Plain("Check "),
                MarkdownSpan.Bold("bold"),
                MarkdownSpan.Plain(", "),
                MarkdownSpan.Italic("italic"),
                MarkdownSpan.Plain(", "),
                MarkdownSpan.Code("code"),
                MarkdownSpan.Plain(", "),
                MarkdownSpan.Link("Docs", "https://open-todo.app"),
                MarkdownSpan.Plain(" and [bad](javascript:alert(1))")
            ),
            spans
        )
    }
}
