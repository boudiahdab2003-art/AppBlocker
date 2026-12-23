package com.appblocker.data

import android.content.Context

/**
 * The websites this phone worked out for itself: how one gets on the list ([DangerZone.learns], his idea)
 * and how a wrong one comes off again (invariant 149).
 *
 * **Both are written here, from the stored list and one after the other.** The watcher used to add to its own
 * copy, read when it started, and store that whole copy: a site taken off on a screen would have stayed
 * blocked until the next restart, and come back for good with the next site it learned. It keeps a copy to
 * judge addresses by, and takes a new one whenever [SettingsStore.KEY_LEARNED_DOMAINS] changes.
 */
internal object LearnedSites {

    /** What two browsers have made of their hits so far. */
    data class Book(val learned: Set<String>, val evidence: Map<String, Set<String>>)

    /** An adult hit on [site], as [DangerZone.siteFor] names it, in [browser]. */
    @Synchronized
    fun caught(context: Context, site: String, browser: String) {
        val book = Book(SettingsStore.learnedDomains(context), SettingsStore.siteEvidence(context))
        val next = after(book, SettingsStore.freedSites(context), site, browser)
        if (next.learned != book.learned) SettingsStore.setLearnedDomains(context, next.learned)
        if (next.evidence != book.evidence) SettingsStore.setSiteEvidence(context, next.evidence)
    }

    /**
     * Takes [site] off for good. Called by [AdultOff.set] and nothing else: that is where the paragraph, the
     * week and Strict Mode are. The words on its pages still count, only the site itself is let go.
     */
    @Synchronized
    fun takeOff(context: Context, site: String) {
        SettingsStore.setLearnedDomains(context, SettingsStore.learnedDomains(context) - site)
        SettingsStore.setFreedSites(context, SettingsStore.freedSites(context) + site)
        SettingsStore.setSiteEvidence(context, SettingsStore.siteEvidence(context).filterKeys { !isIn(it, setOf(site)) })
    }

    /**
     * [book] after an adult hit on [site] in [browser]: the second browser makes it learned, and its evidence
     * has done its job. A site he took off ([freed]) is his word against the phone's and is not learned again,
     * nor is any part of it. A part of a site that is learned already adds nothing: its own hits came from
     * being blocked, and it used to end up on the list a second time, under its own name.
     */
    fun after(book: Book, freed: Set<String>, site: String, browser: String): Book {
        if (isIn(site, book.learned) || isIn(site, freed)) return book
        val browsers = book.evidence[site].orEmpty() + browser
        return if (DangerZone.learns(browsers)) {
            Book(book.learned + site, book.evidence - site)
        } else {
            book.copy(evidence = book.evidence + (site to browsers))
        }
    }

    /** Whether [site] is one of [sites], or a part of one. */
    private fun isIn(site: String, sites: Set<String>): Boolean = sites.any { site == it || site.endsWith(".$it") }
}
