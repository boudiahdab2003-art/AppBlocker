package com.appblocker.data

import com.appblocker.service.GrokBan
import com.appblocker.service.InstagramBan

/**
 * **The apps "check every app" leaves out** (invariant 87) — his choice of 10 Oct 2026: "we don't
 * need to check for words in YouTube and Claude and WhatsApp", asked for battery. Reading an app's
 * screen for blocked words is the heaviest thing the watcher does, and in those apps it was doing
 * it for nothing he wanted.
 *
 * What the list never reaches:
 *  - **Browsers.** The site layer, the adult list and the blocked apps' websites all live in the
 *    browser scan; skipping a browser would switch off far more than words. The picker does not
 *    offer them, and this answers no for them anyway in case one is on the list from before it was
 *    a browser.
 *  - **The danger hour.** Its whole point is that every app is read while browsers are shut;
 *    an hour that skipped the apps he named would be watching less exactly when it should watch more.
 *  - **YouTube Shorts.** That is a different scan (`scheduleShortsScan`), not a word scan, so
 *    skipping YouTube for words leaves Shorts blocked.
 *
 * Plain values in, decision out: the watcher keeps the live list.
 */
object WordSkip {

    /**
     * **Apps never read for words, list or no list, Strict or not** (invariant 94). His choice on
     * 25 Oct 2026: a psychology podcast about fetishes on Spotify kept being covered, and a Strict
     * session refused Spotify on his own list. He chose "only Spotify, always" over loosening
     * Strict for every app, so this is a named exception rather than a hole in the Strict rule:
     * [allowed] still refuses additions mid-session.
     *
     * **Claude joined it the same day** (invariant 96), his ask: "make claude an exception for
     * blocked words as its hard to program the app otherwise" — building this app means typing
     * the very words it blocks into a chat about them.
     *
     * ⚠️ **The danger hour still reads them**, like everything else — that hour exists to read every
     * app, and he did not ask to change it. Browsers are never in here, and [skips] says no for a
     * browser anyway.
     */
    val ALWAYS: Set<String> = setOf("com.spotify.music", "com.spotify.lite", "com.anthropic.claude")

    /**
     * **Apps that are always read for words, whatever the list says** (invariant 129).
     *
     * 12 Dec 2026, his words: "in the skip these apps part there are apps that could get me relapsed
     * reddit x grok and other social media how did you forget all of this". The picker offered every
     * app that was not a browser, so the places a relapse can start — feeds full of strangers' posts,
     * dating apps, AI chat companions — could be ticked off the word check for battery, and nothing
     * would have said so. These never can: the picker does not show them, the write drops them, and
     * [skips] answers no for them even if one is stored from before.
     *
     * Instagram and Grok are covered by their bans ([neverSkipped]) — blocked outright, so the word
     * check is moot there, but the list still must not hold them.
     *
     * **AI apps: only Claude may be skipped** — his words the same day, "The ai apps shouldnt be
     * able to skip just claude because i use it for the app". Claude stays in [ALWAYS]; every other
     * assistant is listed here.
     *
     * ⚠️ **YouTube and WhatsApp are NOT here** — he named both himself on 10 Oct (invariant 87), and
     * YouTube Shorts stay blocked by their own scan. Do not add them without his word.
     */
    val NEVER: Set<String> by lazy { SOCIAL_FEEDS + AI_APPS }

    /**
     * The social half of [NEVER]: feeds, dating apps and the group chats that work like feeds
     * (Telegram channels, Discord). Also what the one-tap "I'm struggling" lock takes
     * ([PanicLock], invariant 132), which is why it is its own set.
     */
    val SOCIAL_FEEDS: Set<String> = setOf(
        // Reddit, and the third-party Reddit apps
        "com.reddit.frontpage", "com.laurencedawson.reddit_sync", "com.rubenmayayo.reddit",
        "free.reddit.news", "com.andrewshu.android.reddit", "org.quantumbadger.redreader",
        "ml.docilealligator.infinityforreddit", "com.onelouder.baconreader",
        // X
        "com.twitter.android", "com.twitter.android.lite",
        // TikTok
        "com.zhiliaoapp.musically", "com.ss.android.ugc.trill", "com.zhiliaoapp.musically.go",
        // Other feeds
        "com.snapchat.android", "com.facebook.katana", "com.facebook.lite", "com.pinterest",
        "com.tumblr", "xyz.blueskyweb.app", "org.joinmastodon.android", "com.linkedin.android",
        "com.bereal.ft", "com.bereal.bereal", "com.vkontakte.android", "tv.twitch.android.app",
        // Telegram (public channels and bots), Discord (public servers), Kik
        "org.telegram.messenger", "org.telegram.messenger.web", "org.telegram.plus",
        "org.thunderdog.challegram", "com.discord", "kik.android",
        // Dating
        "com.tinder", "com.bumble.app", "co.hinge.app", "com.grindrapp.android", "com.badoo.mobile",
        "com.okcupid.okcupid",
    )

    /** The AI half of [NEVER]: companions and assistants. Claude is in [ALWAYS], never here. */
    val AI_APPS: Set<String> = setOf(
        // AI chat companions
        "ai.character.app", "com.Beauchamp.Messenger.external", "ai.replika.app",
        // Every other AI assistant (12 Dec 2026, his words: "The ai apps shouldnt be able to skip
        // just claude because i use it for the app"). Claude is in ALWAYS, the one exception.
        // Gemini's screens run inside the Google app (`GeminiTempChat.PACKAGES`), so skipping
        // the Google app would skip Gemini — and it is where Google searches happen too.
        "com.google.android.googlequicksearchbox",
        "com.openai.chatgpt", "com.google.android.apps.bard", "com.microsoft.copilot",
        "ai.perplexity.app.android", "com.deepseek.chat", "com.poe.android", "ai.mistral.chat",
        "ai.inflection.pi", "com.facebook.stella",
    )

    /**
     * **Messengers: the one kind of social app the list may still skip** — chats with people he
     * knows, not a feed. Only consulted for an app the phone calls social media
     * ([AppCategory.SOCIAL]); every other social app is not offered ([mustBeChecked]), which is what
     * catches a feed nobody listed in [NEVER]. WhatsApp is the one he skipped himself.
     */
    val MESSENGERS: Set<String> = setOf(
        "com.whatsapp", "com.whatsapp.w4b", "org.thoughtcrime.securesms", "com.viber.voip",
        "com.tencent.mm", "jp.naver.line.android", "com.kakao.talk", "com.imo.android.imoim",
        "im.thebot.messenger", "com.facebook.orca", "ch.threema.app",
        "com.google.android.apps.messaging", "com.samsung.android.messaging", "com.android.mms",
        "com.skype.raider", "com.microsoft.teams", "com.Slack", "us.zoom.videomeetings",
        "im.vector.app",
    )

    /** Never left out of the word check, by name: [NEVER], Instagram's apps and Grok's. */
    fun neverSkipped(pkg: String): Boolean =
        pkg in NEVER || InstagramBan.isBannedApp(pkg) || GrokBan.isBannedApp(pkg)

    /**
     * Whether [pkg] must stay checked — not offered by the picker, and dropped from the list where
     * it is stored. [neverSkipped] by name, or any social-media app that is not a messenger, so a
     * feed missing from [NEVER] is still caught by what the phone says it is. [ALWAYS] (Spotify,
     * Claude) is his own named exception and answers no.
     *
     * @param category what the app picker resolved it as, or null when it is not installed.
     */
    fun mustBeChecked(pkg: String, category: AppCategory?): Boolean =
        pkg !in ALWAYS &&
            (neverSkipped(pkg) || (category == AppCategory.SOCIAL && pkg !in MESSENGERS))

    fun skips(pkg: String, skipList: Set<String>, isBrowser: Boolean, dangerZoneOn: Boolean): Boolean =
        !isBrowser && !dangerZoneOn && !neverSkipped(pkg) && (pkg in skipList || pkg in ALWAYS)

    /**
     * What may actually be stored. Skipping an app is a weakening, so during a Strict session no app
     * can be added; taking one off the list makes blocking stronger and always goes through
     * (invariant 16: refusing to let him arm a protection is never the safe direction). An app that
     * is [neverSkipped] is dropped in both modes — that is a strengthening too (invariant 129).
     */
    fun allowed(current: Set<String>, target: Set<String>, strict: Boolean): Set<String> =
        (if (strict) target intersect current else target).filterNot(::neverSkipped).toSet()
}
