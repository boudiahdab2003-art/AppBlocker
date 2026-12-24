package com.appblocker

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteractionsProvider
import androidx.compose.ui.text.TextLayoutResult

/**
 * Every text that does not fit where it stands: lines missing, three dots at the end, wider than its place,
 * or a word broken in the middle. The whole page has to be composed (a `Column` that scrolls, not a
 * `LazyColumn`), or only what is on screen is asked.
 *
 * Not `hasVisualOverflow`: asked through semantics, it compares a text's width with the room it *could* have
 * had, and says yes to every short word.
 */
internal fun SemanticsNodeInteractionsProvider.cutOffTexts(): List<String> {
    val texts = onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult), useUnmergedTree = true)
        .fetchSemanticsNodes()
        .mapNotNull { node ->
            val found = mutableListOf<TextLayoutResult>()
            node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(found)
            found.firstOrNull()
        }
    check(texts.size > 10) { "only ${texts.size} texts on the page, so the check is empty" }
    return texts.filter { it.isCutOff() }.map { it.layoutInput.text.text }
}

private fun TextLayoutResult.isCutOff(): Boolean {
    val text = layoutInput.text.text
    return didOverflowHeight || (0 until lineCount).any { line ->
        val end = getLineEnd(line)
        isLineEllipsized(line) || getLineRight(line) - getLineLeft(line) > size.width + 1 ||
            (end in 1 until text.length && text[end - 1].isLetterOrDigit() && text[end].isLetterOrDigit())
    }
}
