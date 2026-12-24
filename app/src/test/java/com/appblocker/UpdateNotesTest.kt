package com.appblocker

import com.appblocker.ui.UpdateNote
import com.appblocker.ui.parseBold
import com.appblocker.ui.updateNotes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** What the update popup makes of the note a release went out with: plain lines, no marks from GitHub. */
class UpdateNotesTest {

    @Test
    fun `a first line and its points`() {
        assertEquals(
            listOf(
                UpdateNote("A tidier app.", point = false),
                UpdateNote("**New popup.** This one.", point = true),
                UpdateNote("Star and dot work too", point = true),
                UpdateNote("so does this", point = true),
            ),
            updateNotes("A tidier app.\n\n- **New popup.** This one.\r\n  * Star and dot work too\n• so does this\n"),
        )
    }

    /** Every release up to 1.213 went out as one paragraph. */
    @Test
    fun `one paragraph stays one paragraph`() {
        val old = "Every time is shown the way your phone shows it, 12- or 24-hour."
        assertEquals(listOf(UpdateNote(old, point = false)), updateNotes(old))
    }

    @Test
    fun `headings and rules lose their marks and empty lines go`() {
        assertEquals(
            listOf(UpdateNote("What is new", point = false), UpdateNote("A line", point = false)),
            updateNotes("## What is new\n---\n   \n***\nA line"),
        )
        assertEquals(emptyList<UpdateNote>(), updateNotes(""))
        assertEquals(emptyList<UpdateNote>(), updateNotes("\n - \n"))
    }

    /** The notes of all versions so far, as the popup would show them: nothing of the marks is left. */
    @Test
    fun `no released note shows a mark`() {
        val file = listOf(File("../CHANGELOG.md"), File("CHANGELOG.md")).first { it.isFile }
        val sections = file.readText().split(Regex("^## v", RegexOption.MULTILINE)).drop(1)
        assertTrue("read only ${sections.size} versions", sections.size > 150)
        val shown = sections.flatMap { section ->
            updateNotes(section.substringAfter('\n')).map { section.substringBefore('\n') to parseBold(it.text).text }
        }
        val marked = shown.filter { (_, line) -> "**" in line || line.startsWith("- ") || line.startsWith("#") }
        assertEquals(emptyList<Pair<String, String>>(), marked)
    }
}
