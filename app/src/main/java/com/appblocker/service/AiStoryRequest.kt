package com.appblocker.service

/**
 * **Asking an AI for sexual writing** (invariant 137). The word pack knows what such a text says; it does
 * not know the request, because "erotic" and "story" are both too ordinary to block on every page. Inside
 * an AI chat the two side by side mean one thing, so this is asked there and nowhere else: the apps in
 * [com.appblocker.data.WordSkip.AI_APPS] and the websites in [HOSTS].
 *
 * English, German and Arabic. A flavour word within [NEAR] words of a kind word, on one line, either way
 * round. Pure, for the test.
 */
internal object AiStoryRequest {

    /** The AI chats' own websites. Also never learned as adult sites (`recordSiteEvidence`): a chat caught
     *  in two browsers would otherwise block the whole assistant for good. */
    val HOSTS = setOf(
        "claude.ai", "claude.com", "chatgpt.com", "gemini.google.com", "copilot.microsoft.com",
        "perplexity.ai", "deepseek.com", "poe.com", "mistral.ai", "meta.ai", "pi.ai", "character.ai",
    )

    fun isAiSite(url: String?): Boolean {
        val host = WebAddress.hostIn(url ?: return false) ?: return false
        return HOSTS.any { host == it || host.endsWith(".$it") }
    }

    /** How many words apart the two may stand: "an erotic short story", "a story that is really erotic". */
    const val NEAR = 4

    private val FLAVOUR = setOf(
        "erotic", "smutty", "nsfw", "steamy", "sexy", "kinky", "horny",
        "erotische", "erotischen", "erotischer", "erotisches", "versaute", "versauten",
        "جنسيه", "جنسي", "اباحيه", "ايروتيكيه",
    )
    private val KIND = setOf(
        "story", "stories", "fiction", "fanfic", "fanfiction", "roleplay", "tale", "tales", "novel", "scene",
        "geschichte", "geschichten", "kurzgeschichte", "rollenspiel", "szene",
        "قصه", "قصص", "روايه", "مشهد",
    )

    /** Enough on their own, in an AI chat. */
    private val ALONE = setOf("erotica", "smut", "sexgeschichte", "sexgeschichten", "erotikgeschichte", "erotikgeschichten")

    /** "sex" counts only when it touches the kind word: a talk about sex and a story is not a request. */
    private const val TOUCHING = "sex"

    /** The words of [text] that ask for it, as they stand there, or null. */
    fun find(text: String): String? {
        for (line in WebContentFilter.normalizeArabic(text.lowercase()).lineSequence()) {
            val said = line.split(SPLIT).filter { it.isNotEmpty() }
            val w = said.map { it.replace(AND_THE, "") }
            val kind = said.map { it.replace(IN_FRONT, "") }
            for (i in w.indices) {
                if (w[i] in ALONE) return w[i]
                if (w[i] == TOUCHING && w.getOrNull(i + 1) in KIND) return "sex ${w[i + 1]}"
                if (w[i] !in FLAVOUR) continue
                for (j in (i - NEAR).coerceAtLeast(0)..(i + NEAR).coerceAtMost(w.lastIndex)) {
                    if (kind[j] in KIND && describes(said, i, j)) return "${w[i]} ${kind[j]}"
                }
            }
        }
        return null
    }

    /**
     * Whether the word at [i] says what kind of story stands at [story], for Arabic, where "sexual" is also the word
     * for "nationality": "what is the story with the nationality" is an ordinary question. It stands behind the story
     * it belongs to, and has "the" on it when the story has. "Without" or "from" before it makes it the noun.
     */
    private fun describes(said: List<String>, i: Int, story: Int): Boolean = when {
        !ARABIC.containsMatchIn(said[i]) -> true
        story > i -> false
        THE.containsMatchIn(said[i]) -> (story until i).all { THE.containsMatchIn(said[it]) }
        else -> said[i - 1] !in BEFORE_A_NOUN
    }

    private val SPLIT = Regex("[^\\p{L}\\p{N}]+")
    private val ARABIC = Regex("[\u0600-\u06FF]")

    /** The little words Arabic writes onto the next one: and, so - with, to, like - the. */
    private val IN_FRONT = Regex("^[وف]?(?:[بكل]?ال|لل|[بكل])?(?=[\u0600-\u06FF]{3})")
    private val AND_THE = Regex("^و?(?:ال)?(?=[\u0600-\u06FF]{3})")
    private val THE = Regex("^[وف]?(?:[بكل]?ال|لل)")
    private val BEFORE_A_NOUN = setOf(
        "بدون", "بلا", "بغير", "دون", "من", "علي", "الي", "عن", "في", "اي", "كل", "غير", "لا",
        "مع", "طلب", "اكتساب", "منح", "سحب", "فقدان", "اخذ", "نال", "يحمل", "تحمل",
    )
}
