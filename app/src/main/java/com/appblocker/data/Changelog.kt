package com.appblocker.data

/** One released version and what it changed, in plain language. */
data class VersionLog(
    val version: String,
    val date: String,
    val title: String,
    val points: List<String>,
)

/**
 * Profile ▸ What's new: every version, newest first.
 *
 * **Short, for the person using the app.** What is new, what was fixed, and what has to be done by hand: a
 * few lines, one or two short sentences each, the main words first and bold. Nothing about how a bug came about,
 * how it was found, what was measured or who asked for it: that belongs in `docs/BLOCKING_INVARIANTS.md`.
 * `ChangelogTest` holds the length.
 */
val changelog: List<VersionLog> = listOf(
    VersionLog("1.218", "Dec 27, 2026", "WhatsApp, Uber Eats and Google Wallet open on a low battery", listOf(
        "**At 5% battery or less, WhatsApp, Uber Eats and Google Wallet open too,** next to calls and messages. Everything else still waits for the charger.",
        "**If you blocked one of them yourself,** it stays blocked.",
    )),
    VersionLog("1.217", "Dec 26, 2026", "imo is no longer checked for blocked words", listOf(
        "**imo is always left out of the word check,** except during a danger hour. There is nothing to switch on.",
        "**If a blocked word had locked imo,** this update opens it again.",
    )),
    VersionLog("1.216", "Dec 24, 2026", "Arabic words are read properly", listOf(
        "**Arabic words are found when \"and\", \"with\" or \"the\" is written onto them,** on websites, in apps and in searches.",
        "**More Arabic searches are blocked,** and the Danger zone reads Arabic properly.",
        "**Asking an AI for an adult story \"without a filter\"** is caught as well.",
        "**Fewer wrong blocks in Arabic:** the trunk of a car, a six pack, Rainbow Six and questions about a nationality stay open.",
        "**Your own Arabic words** are found in every spelling.",
    )),
    VersionLog("1.215", "Dec 24, 2026", "Adult stories are recognised better", listOf(
        "**Adult stories are caught without a single hard word,** on websites and in apps.",
        "**The same when an AI is asked for one,** or writes one. English, German and Arabic.",
        "**The block screen names nothing** when it was a story.",
        "**You can still ask an AI for help to stop.**",
    )),
    VersionLog("1.214", "Dec 24, 2026", "A tidier Profile and far less text", listOf(
        "**Profile has a new look:** coloured icons, clear groups and short lines.",
        "**Much less text** on every page, in English and Arabic.",
        "**New update popup.** A ring shows how far the download is. You will see it when the next update comes.",
        "**What's new is short now:** a few plain lines for each version.",
        "**Time check-ins moved** from the Blocking tab to Profile ▸ Appearance.",
    )),
    VersionLog("1.213", "Dec 23, 2026", "Your phone's clock style, a coach switch, learned websites", listOf(
        "**Times follow your phone's 12- or 24-hour setting** everywhere in the app.",
        "**The AI Coach has an off switch:** Profile ▸ Protection. While it is off, nothing is sent to Google.",
        "**A website the app learned by mistake can be removed** at the bottom of Blocked words. It takes the typed paragraph and seven days.",
        "**A new phone is asked about the coach first,** before anything is sent.",
        "**Fixed:** in Arabic, the Insights bars and the schedule swipe ran the wrong way.",
    )),
    VersionLog("1.212", "Dec 23, 2026", "The whole app checked, about 40 fixes", listOf(
        "**Fixed:** websites added as a full address (https://…) were not blocked.",
        "**Fixed:** \"Porn sites blocking\" could be switched off at once. It now takes the typed paragraph and seven days.",
        "**Fixed:** a blocked app could stay open for up to 30 seconds after Got it.",
        "**Strict Mode and locks survive a restart with a wrong clock,** and a template can no longer weaken a schedule.",
        "**Phone calls are left alone.** A blocked word in a contact's name no longer locks the phone app.",
    )),
    VersionLog("1.211", "Dec 23, 2026", "Claude is checked for blocked words", listOf(
        "**Claude is checked for blocked words** like every other AI app, in the app and on its website.",
        "**Asking for a sexual story is caught too,** in English, German and Arabic. The app then locks for six hours.",
    )),
    VersionLog("1.210", "Dec 21, 2026", "140,000 adult websites blocked by name", listOf(
        "**About 140,000 sex, prostitution and escort websites are blocked by name,** German ones included.",
        "**Searching for them is blocked too,** in German, English and Arabic. News, health and help pages stay open.",
        "**Nobody can read the list,** and turning it off takes the same long wait as the adult filter.",
    )),
    VersionLog("1.209", "Dec 20, 2026", "A calmer look across the older screens", listOf(
        "**New look** for Strict Mode, Locks, your counter, the Journal, the schedule editor, the first set-up and the notifications.",
        "**Three new block screen styles:** Sanctuary, Monolith and Editorial.",
        "**Bigger text, full Arabic support and better contrast** in Light Mode.",
        "**Fixed:** Move up, Move down and Alignment in Profile ▸ Block screen.",
        "**Fixed:** Locks ▸ Make longer only offers lengths that end later than the lock you have.",
    )),
    VersionLog("1.208", "Dec 16, 2026", "Time check-ins", listOf(
        "**New: time check-ins.** After 15 minutes of social media or YouTube in one go, a small card says how long you've been there, then every 10 minutes. It never blocks anything.",
        "**You choose the minutes,** or turn it off.",
        "**The block screen's fade-in** is smoother and easier to see.",
    )),
    VersionLog("1.207", "Dec 16, 2026", "The block screen fades in, piece by piece", listOf(
        "**The logo, the words and the buttons on the block screen fade in one after another.** The blocked app is still covered straight away.",
    )),
    VersionLog("1.206", "Dec 16, 2026", "The block screen comes down like a shade", listOf(
        "**The block screen slides down from the top** and rolls back up when you tap Got it. It covers as fast as before.",
    )),
    VersionLog("1.205", "Dec 15, 2026", "Your apps show up straight away", listOf(
        "**No more \"Loading apps…\":** Quick Block, Schedules, Templates, Locks and Insights show your apps at once.",
        "**Fixed:** \"I'm struggling\" could say there was nothing to lock when the lock had failed. It now asks you to tap again.",
    )),
    VersionLog("1.204", "Dec 14, 2026", "\"I'm struggling\" button, and Mi Browser blocked for good", listOf(
        "**New: the red \"I'm struggling\" button** on the Blocking tab. One tap locks every social media app except WhatsApp, plus YouTube, until 6:00 the next morning. It can't be undone.",
        "**Mi Browser is blocked for good,** with no switch. Other browsers keep working.",
        "**If links now open a block screen,** choose another default browser: Settings ▸ Apps ▸ Default apps ▸ Browser, in each space.",
    )),
    VersionLog("1.203", "Dec 12, 2026", "Grok and unreadable browsers blocked for good", listOf(
        "**Grok is blocked for good:** the app, its websites and Grok inside X's website. The Grok tab inside the X app can't be reached.",
        "**Browsers the app can't read are always blocked.** Chrome, Brave, Firefox, Edge, Opera and Samsung Internet are not affected.",
        "**Social media and AI apps are always checked for blocked words** and can no longer be skipped.",
        "**Fixed:** uninstalling another app was blocked as if it were AppBlocker.",
        "**Fixed:** a blocked app could stay uncovered after waking the phone.",
    )),
    VersionLog("1.202", "Dec 5, 2026", "No gap after unlocking, and Recents stays clean", listOf(
        "**Fixed:** a blocked app could be seen for a few seconds after unlocking.",
        "**Recents no longer shows what a block screen was hiding,** on Xiaomi phones.",
        "**Also turn on Xiaomi's own blur:** Settings ▸ Home screen ▸ Arrange items in Recents ▸ Blur app previews, in each space.",
        "**Good to know:** right after you switch back from Second Space, blocking needs a few seconds to start.",
    )),
    VersionLog("1.201", "Nov 29, 2026", "Clearer pages", listOf(
        "**The Blocking page opens with one card that says whether you're protected,** with big buttons for Strict Mode, Timer and Pomodoro.",
        "**Insights says in words how your day went.** Everything else is under \"More details\".",
        "**Profile is shorter.** The PIN, the Dopamine detox guide and the Twelve Steps are gone.",
        "**New in the coach: \"What to tell my psychologist\",** a short note about your week to copy or share.",
    )),
    VersionLog("1.200", "Nov 29, 2026", "A calmer block screen", listOf(
        "**New look: Tide,** deep blue with rings that slowly breathe. Choose it in Profile ▸ Block screen.",
        "**Fixed:** on phones with a camera hole, a strip of the blocked app stayed visible above the block screen.",
    )),
    VersionLog("1.199", "Nov 29, 2026", "Suggestions you can always see", listOf(
        "**The suggestions card is always there.** When your apps are already blocked, it offers Quick Block, Strict Mode or a browser lock for the night.",
    )),
    VersionLog("1.198", "Nov 27, 2026", "Suggestions from your coach", listOf(
        "**The coach now picks the suggestions,** from your week, your streak and your risky hours, each with a reason.",
        "**Only apps that pull you in are suggested:** social media, videos, games and browsers.",
    )),
    VersionLog("1.197", "Nov 26, 2026", "A much better AI Coach", listOf(
        "**🆘 I have an urge:** a button in the coach for a calm moment, an hour of Strict Mode and a short plan.",
        "**Advice comes with buttons** to lock an app, set a daily limit or start Strict Mode. Nothing happens until you tap.",
        "**💬 Talk to coach is on every block screen.** The coach hears which app was blocked, never the word or the address.",
        "**The coach knows your counter now,** never your journal.",
        "**Fixed:** long answers were cut off, and a goal update could delete another goal.",
    )),
    VersionLog("1.196", "Nov 26, 2026", "Smart suggestions, improved", listOf(
        "**\"This week\" means the past seven days now,** and the suggestions refresh while the app is open.",
        "**Never suggested:** your messaging app, and apps that have used up their daily limit.",
        "**Fixed:** a tap on a suggestion could, rarely, be lost.",
    )),
    VersionLog("1.195", "Nov 26, 2026", "Smart suggestions", listOf(
        "**New: ✨ Suggestions for you** on the Blocking tab. Up to three buttons for the apps you used most: lock for an hour, lock until 6:00, or a daily limit.",
        "**One tap and it's on, with no undo.** Phone, messages, keyboard and home screen are never suggested.",
    )),
    VersionLog("1.194", "Nov 26, 2026", "Instagram is blocked for good", listOf(
        "**Instagram is blocked for good,** with no switch: the app, Threads, instagram.com and the sites that show Instagram without an account.",
        "Facebook, Messenger and WhatsApp work as before.",
    )),
    VersionLog("1.193", "Nov 26, 2026", "A harder paragraph, and longer waits", listOf(
        "**The paragraph has 80 words instead of 40** and must be typed exactly, in 6 minutes.",
        "**Longer waits:** 48 hours for the off-switch guard, 7 days for the adult filter, 14 days for Prevent uninstall. After a wait, the switch works for 30 minutes.",
        "**A blocked word locks the app for 6 hours** instead of 30 minutes.",
    )),
    VersionLog("1.192", "Nov 26, 2026", "Uninstalling AppBlocker takes two days", listOf(
        "**Turning Prevent uninstall off starts a 48-hour wait.** Then the switch works for half an hour.",
        "**The home screen's own Uninstall popup is covered** when it is about AppBlocker.",
        "**A warning stays in your notifications** while Prevent uninstall is off.",
    )),
    VersionLog("1.191", "Nov 11, 2026", "A warning when AppBlocker could not come back", listOf(
        "**Notification access and Autostart bring AppBlocker back** after your phone shuts it down. If one is off, a warning stays in your notifications until it is on again.",
    )),
    VersionLog("1.190", "Nov 10, 2026", "No more flashing, and better quotes", listOf(
        "**The block screen no longer flashes.** It stays for about a second and fades in and out.",
        "**18 new quotes,** none shown twice before all have been shown, and they fit at any font size.",
        "**Fixed:** the Arabic spelling of the name Alex and other everyday words were blocked by mistake.",
        "**\"Add newly installed apps\" leaves safe tools alone,** such as translators, dictionaries and sign-in codes.",
        "**To do, once in each space:** turn Notification access on. It lets Android start AppBlocker again by itself.",
    )),
    VersionLog("1.189", "Nov 8, 2026", "Low battery locks the phone until you charge", listOf(
        "**At 5% battery or less, every app closes except calls and messages** until you plug in the charger. An empty battery would switch AppBlocker off.",
    )),
    VersionLog("1.188", "Nov 8, 2026", "You are told when AppBlocker was off", listOf(
        "**A notification says how long AppBlocker was off** as soon as it is back. Stops of a few minutes stay silent.",
    )),
    VersionLog("1.187", "Nov 7, 2026", "Control panel editing is locked", listOf(
        "**The control panel's Edit screen closes as soon as it opens,** so the Ultra battery saver tile can't be added back.",
    )),
    VersionLog("1.186", "Nov 7, 2026", "Ultra battery saver is blocked", listOf(
        "**Ultra battery saver is blocked,** because it shuts AppBlocker down. The normal Battery saver still works.",
        "**After a low-battery hibernation,** open AppBlocker once.",
    )),
    VersionLog("1.185", "Nov 2, 2026", "Google's news feed is blocked", listOf(
        "**Google's news feed (Discover) is always blocked,** on the home screen and in the Google app. Google search and Gemini keep working.",
    )),
    VersionLog("1.184", "Nov 2, 2026", "Your Gemini instructions are locked", listOf(
        "**The page with your instructions for Gemini is always covered,** in the app and in Chrome. The rest of Gemini keeps working.",
    )),
    VersionLog("1.183", "Oct 31, 2026", "Black & white screen, and an \"I relapsed\" button", listOf(
        "**New: Black & white screen** in Profile ▸ Appearance turns the whole phone grey. Strict Mode does not lock it.",
        "**New: an \"I relapsed\" button** on the Strict Mode screen adds one day of Strict Mode. It can't be undone.",
    )),
    VersionLog("1.182", "Oct 31, 2026", "Gemini's temporary chat is blocked", listOf(
        "**Gemini's temporary chat is always blocked,** in the app and in Chrome. The rest of Gemini keeps working.",
    )),
    VersionLog("1.181", "Oct 30, 2026", "Mi Video is blocked like a browser", listOf(
        "**Mi Video is blocked,** because it can open web pages that AppBlocker can't read.",
    )),
    VersionLog("1.180", "Oct 25, 2026", "Strict Mode no longer locks your study sessions", listOf(
        "**The Allowlist and Usage limits can be changed during Strict Mode,** and a study Timer or Pomodoro can be stopped.",
        "**Everything on your blocklist stays blocked** for the whole session, its websites too.",
    )),
    VersionLog("1.179", "Oct 25, 2026", "Locks for one app or one word", listOf(
        "**New: Locks.** Lock one blocked app, word or website for one day up to a year. It stays blocked until then, even when Quick Block is paused.",
        "**A lock can be made longer, never shorter.**",
        "**Claude is left out of the word check,** except during a danger hour.",
    )),
    VersionLog("1.178", "Oct 25, 2026", "Spotify is no longer checked for blocked words", listOf(
        "**Spotify is always left out of the word check,** except during a danger hour.",
    )),
    VersionLog("1.177", "Oct 25, 2026", "No more pause after an update", listOf(
        "**Blocking no longer pauses after an update.** A pause that is still on lifts itself.",
        "**A report is sent straight away** when the blocker was stopped and can't be brought back.",
        "**Reports say which space they come from** and carry the full date.",
    )),
    VersionLog("1.176", "Oct 22, 2026", "Your browsers stay open when you use a VPN", listOf(
        "**Browsers are no longer closed when the family DNS filter is off,** for example while a VPN is connected. All other blocking is unchanged.",
    )),
    VersionLog("1.175", "Oct 19, 2026", "Fewer reports", listOf(
        "**Short stops that the app repaired by itself are no longer reported one by one.** The weekly report still lists them.",
    )),
    VersionLog("1.174", "Oct 17, 2026", "Other blocker apps are no longer blocked", listOf(
        "**The word check leaves other protection apps alone.** Browsers are still checked.",
        "**Fixed:** the Arabic spelling of the name Nick was blocked.",
    )),
    VersionLog("1.173", "Oct 16, 2026", "Force stop is guarded every day", listOf(
        "**AppBlocker's own App info page, the one with Force stop, is always guarded now,** not only in Strict Mode. The 2-hour unlock in Profile opens it.",
    )),
    VersionLog("1.172", "Oct 10, 2026", "Less battery use", listOf(
        "**The blocker reads an app's screen only when that app changes.** Nothing is blocked less.",
        "**New: Skip these apps** on the Blocked words screen leaves apps out of the word check. Browsers are always checked.",
    )),
    VersionLog("1.171", "Oct 2, 2026", "AppBlocker notices in seconds when it was stopped", listOf(
        "**If your phone stops the blocker while you use it, AppBlocker notices within about ten seconds** instead of minutes.",
    )),
    VersionLog("1.170", "Sep 28, 2026", "AppBlocker switches itself back on", listOf(
        "**If AppBlocker finds its own switch off, it switches itself back on.** Only your own 2-hour unlock keeps it off.",
        "**After a restart, open AppBlocker once** so that it can check.",
        "**New installs are asked before any report is sent.**",
    )),
    VersionLog("1.169", "Sep 22, 2026", "A repair that works by itself", listOf(
        "**When your phone stops the blocker, AppBlocker switches it off and on again** within a few minutes. This replaces the reinstalling and the reopening screen.",
        "**The app uses less memory** after you leave it.",
    )),
    VersionLog("1.168", "Sep 18, 2026", "No more reinstalling", listOf(
        "**AppBlocker no longer reinstalls itself** to bring blocking back.",
    )),
    VersionLog("1.167", "Sep 18, 2026", "AppBlocker tries to bring blocking back", listOf(
        "**When your phone stops the blocker, AppBlocker reinstalls itself** to start it again. Every block and setting stays.",
    )),
    VersionLog("1.166", "Sep 18, 2026", "Switching spaces no longer counts as a failure", listOf(
        "**Fixed:** a switch to Second Space was counted as blocking having stopped.",
        "**Reports say what closed AppBlocker** and how much memory it used.",
    )),
    VersionLog("1.165", "Sep 15, 2026", "A way back after your phone shuts AppBlocker down", listOf(
        "**To do: turn on Notification access** for AppBlocker. It lets Android start the app again after a force stop.",
        "**Fixed:** the minutes of phone use were sometimes too high.",
        "**Fixed:** the Quick Block card did not follow the tile in your quick settings.",
    )),
    VersionLog("1.164", "Sep 14, 2026", "The app brings itself back", listOf(
        "**If blocking stops while you use the phone, AppBlocker opens for a moment** to bring it back.",
        "**Reports say what shut the app down.**",
    )),
    VersionLog("1.163", "Sep 13, 2026", "A switch that is off gets recorded", listOf(
        "**Reports show when AppBlocker's switch in Accessibility was off,** for how long, and what may have switched it off.",
    )),
    VersionLog("1.162", "Sep 9, 2026", "More adult words", listOf(
        "**Nine more words** on the built-in adult list.",
        "**Fixed:** the speed figure was cut off in reports.",
    )),
    VersionLog("1.161", "Sep 7, 2026", "Quicker website blocks, and a bug hunt", listOf(
        "**Website blocks are quicker.** When the address is enough, the page is no longer read.",
        "**Fixed:** Arabic searches in the address bar were not recognised.",
        "**Fixed:** a website your phone had learned was blocked only half the time.",
        "**Fixed:** on Xiaomi phones, a blocked word could cover the page that manages your apps.",
        "**Less battery use** each time the app is opened.",
    )),
    VersionLog("1.160", "Sep 6, 2026", "Restarts are recorded", listOf(
        "**Reports show whether blocking came back after a restart.**",
        "**Fixed:** a background check used battery for nothing.",
    )),
    VersionLog("1.159", "Sep 6, 2026", "Stoppages no longer count switched-off hours", listOf(
        "**Fixed:** a stoppage counted the hours your phone was switched off.",
        "**The app repairs its own background checks** if they stop running.",
    )),
    VersionLog("1.158", "Sep 6, 2026", "A second way to block", listOf(
        "**If Android stops telling the blocker what is open, it looks for itself** after about three minutes. That covers apps, websites and words.",
        "**Every stoppage shows what it really cost,** in minutes of phone use.",
    )),
    VersionLog("1.157", "Sep 5, 2026", "Rule changes are saved at once", listOf(
        "**Fixed:** for a second or two after the blocker restarted, a rule you had just changed could be missing.",
    )),
    VersionLog("1.156", "Sep 4, 2026", "Reports are never lost", listOf(
        "**Fixed:** reports made after the daily limit were deleted. Now they wait on the phone and go out later.",
    )),
    VersionLog("1.155", "Sep 4, 2026", "Fewer false alarms in reports", listOf(
        "**Reports no longer list problems that are not there.** Nothing about blocking changed.",
    )),
    VersionLog("1.154", "Sep 4, 2026", "Stoppages are timed correctly", listOf(
        "**Fixed:** stoppages were written down longer than they really were.",
        "**Reports say which space they come from.**",
    )),
    VersionLog("1.153", "Sep 3, 2026", "Blocking looks again after Got it", listOf(
        "**After Got it, the blocker looks again** as soon as its short pause is over.",
        "**The AI Coach gives better answers.** It had been using its second-best model.",
        "**Reports say what ended a stoppage.**",
    )),
    VersionLog("1.152", "Sep 2, 2026", "No gap when the app restarts", listOf(
        "**Fixed:** for a moment after the blocker restarted, Strict Mode, blocked words and schedules were not active.",
    )),
    VersionLog("1.151", "Sep 2, 2026", "Newest reports go first", listOf(
        "**When many reports are waiting, the newest ones are sent first.**",
    )),
    VersionLog("1.150", "Sep 1, 2026", "Reports are sent only once", listOf(
        "**Fixed:** some reports were sent twice, and one stoppage could be counted as two.",
    )),
    VersionLog("1.149", "Sep 1, 2026", "Reports and the AI Coach work again", listOf(
        "**Fixed:** the family filter blocked the address that reports and the AI Coach use. They have a new one. Open the app once after updating.",
    )),
    VersionLog("1.148", "Sep 1, 2026", "The app says when it can't reach its server", listOf(
        "**The app tells you when its own server can't be reached,** for example because of a DNS filter.",
        "**The family filter page warns** that these filters block whole categories, not only adult sites.",
    )),
    VersionLog("1.147", "Aug 31, 2026", "Reports are sent again", listOf(
        "**Fixed:** reports had not been sent since 26 August. The waiting ones go out by themselves.",
    )),
    VersionLog("1.146", "Aug 31, 2026", "Reports that explain themselves", listOf(
        "**You can send a report without writing anything.** It opens with what is wrong, in plain sentences.",
        "**Every report lists the past stoppages,** and once a week a short health note is sent.",
    )),
    VersionLog("1.145", "Aug 30, 2026", "Blocked Shorts really close", listOf(
        "**Fixed:** a blocked Short kept playing in a small window on the home screen.",
        "**New button for YouTube's picture-in-picture setting.** Switch it off there and a Short can never float over your screen.",
        "**The repair and set-up screens are much shorter.**",
    )),
    VersionLog("1.144", "Aug 29, 2026", "Bugs that could stop blocking", listOf(
        "**Fixed:** blocking could switch itself off again after you had turned it on.",
        "**Fixed:** a schedule did not start on an app that was already open.",
        "**Fixed:** one error could stop the check for daily limits and schedules.",
    )),
    VersionLog("1.143", "Aug 28, 2026", "Stoppages are recorded", listOf(
        "**When blocking stops, the app notes for how long.** See Profile ▸ What the blocker sees.",
        "**After an update, the app checks at once** whether blocking came back.",
        "**Tip:** Settings ▸ Accessibility ▸ AppBlocker ▸ Shortcut is the fastest way to switch it back on.",
    )),
    VersionLog("1.142", "Aug 26, 2026", "A family filter your phone can't stop", listOf(
        "**New: Profile ▸ Family filter.** It works in your phone's own network settings and keeps blocking adult sites even when AppBlocker is stopped.",
        "**If it is switched off, the browsers close.** Switching this guard off takes 24 hours.",
    )),
    VersionLog("1.141", "Aug 26, 2026", "AppBlocker in Arabic", listOf(
        "**The app speaks Arabic.** It follows your phone's language, or you choose it in Profile ▸ Appearance.",
        "**A stronger adult list:** 109 websites instead of 40, and more words.",
        "**Fixed:** adult searches with several words were often not recognised.",
    )),
    VersionLog("1.140", "Aug 26, 2026", "Faster blocking", listOf(
        "**The block screen appears sooner,** most of all on websites and in the Xiaomi browser.",
        "**More words count during the danger hour:** 288 instead of 51. After five different words, the longer list stays on for 24 hours.",
    )),
    VersionLog("1.139", "Aug 26, 2026", "The danger zone", listOf(
        "**New: the danger zone.** Three different adult words within half an hour close every browser for an hour. More words count during that hour, in every app.",
        "**The app learns websites by itself.** One that is caught in two different browsers stays blocked.",
        "**Fixed:** blocking paused for eight seconds after Got it, and stopped after a switch between spaces.",
        "**Newly installed blocker apps are left alone** by \"Add newly installed apps\".",
    )),
    VersionLog("1.138", "Aug 23, 2026", "Your counter and a journal", listOf(
        "**New: Your counter** in Profile shows the time since your last relapse, to the second. A tap by mistake can be undone for 24 hours.",
        "**New: Journal** in Profile, one page for every day. It never leaves your phone.",
    )),
    VersionLog("1.137", "Aug 23, 2026", "Setting up with pictures", listOf(
        "**The set-up shows real pictures of the settings pages,** with the row to tap circled. The steps also appear in your notifications.",
        "**If you come back and it isn't switched on yet,** the app notices and helps.",
    )),
    VersionLog("1.136", "Aug 22, 2026", "Tested on a Samsung", listOf(
        "**Tested on a real Samsung phone** (Galaxy S24 FE), and one wrong guess about it corrected.",
        "**The app reports once per version which phone it runs on.** Nothing about what you block is in it.",
    )),
    VersionLog("1.135", "Aug 21, 2026", "Got it goes back a page", listOf(
        "**After a blocked website, Got it goes back one page** instead of closing the browser.",
        "**The \"blocking has stopped\" alert pops up over other apps** and comes back every five minutes until blocking runs again.",
    )),
    VersionLog("1.134", "Aug 21, 2026", "Three wrong blocks fixed", listOf(
        "**Fixed:** an address that Chrome completed by itself counted as a visit.",
        "**Fixed:** installing an update of AppBlocker could be blocked.",
        "**Fixed:** a chat about AppBlocker could be covered as if it were its settings page.",
    )),
    VersionLog("1.133", "Aug 20, 2026", "A browser's start page is left alone", listOf(
        "**Fixed:** suggestions and tiles on a browser's start page could cause a block.",
        "**The block screen names the word it found.**",
        "**Fixed:** long countdowns did not fit on the screen. They show days and hours now.",
    )),
    VersionLog("1.132", "Aug 20, 2026", "You know within seconds when blocking stops", listOf(
        "**If your phone shuts the blocker down, a notification says so within seconds** and stays until it is fixed. A tap opens the right page.",
        "**In Strict Mode, a blocked word can be removed** if its website is already blocked through its app.",
    )),
    VersionLog("1.131", "Aug 18, 2026", "No more flashing on websites", listOf(
        "**Fixed:** the block screen flashed on YouTube Shorts in a browser.",
        "**Blocked words and websites now hold as firmly as blocked apps.**",
    )),
    VersionLog("1.130", "Aug 14, 2026", "Website blocking in Mi Browser", listOf(
        "**Fixed:** blocked websites opened in Mi Browser.",
        "**Extra options can be switched on during Strict Mode.**",
        "**Reports say which rule caused a block.**",
    )),
    VersionLog("1.129", "Aug 14, 2026", "What the app found on your phone", listOf(
        "**Profile ▸ What the blocker sees** shows which phone the app recognised, and which browsers it can read.",
        "**Fixed:** the Auto-start button opened the wrong page.",
    )),
    VersionLog("1.128", "Aug 14, 2026", "Works on phones of other brands", listOf(
        "**Set-up steps for Samsung, Huawei, Oppo, OnePlus and Vivo,** not only Xiaomi.",
        "**The uninstall guard knows their uninstall screens,** and their own browsers are no longer blocked.",
        "**Strict Mode keeps the off-switch guard on.**",
    )),
    VersionLog("1.127", "Aug 13, 2026", "No longer thrown out while switching it on", listOf(
        "**Fixed:** right after you switched AppBlocker on, it closed the accessibility page.",
    )),
    VersionLog("1.126", "Aug 13, 2026", "Ordinary apps no longer count as browsers", listOf(
        "**Fixed:** some ordinary apps were blocked as if they were unknown browsers.",
    )),
    VersionLog("1.125", "Aug 13, 2026", "Brave is filtered instead of blocked", listOf(
        "**Brave works again.** The app checks whether it can read a browser instead of blocking it by its name.",
    )),
    VersionLog("1.124", "Aug 13, 2026", "See why something isn't blocked", listOf(
        "**New: Profile ▸ What the blocker sees** lists your browsers and the last app it looked at. Nothing on it leaves your phone.",
        "**Fixed:** blocked websites opened in Brave while its address bar was hidden.",
    )),
    VersionLog("1.123", "Aug 13, 2026", "Websites are blocked in more browsers", listOf(
        "**The websites of blocked apps are now blocked in Brave, Edge, Samsung Internet and Firefox,** not only in Chrome.",
        "**Pages are centred on tablets.**",
    )),
    VersionLog("1.122", "Aug 11, 2026", "New look for the templates", listOf(
        "**The templates have a new design,** one per row, and an applied one is easy to see.",
        "**Fixed:** pages that only mention OnlyFans were blocked. The site itself still is.",
    )),
    VersionLog("1.121", "Aug 11, 2026", "Add time to a running Strict session", listOf(
        "**You can add time to a running Strict session:** 15 minutes, 30 minutes, an hour or your own choice. Time can't be taken away.",
        "**A new page explains what AppBlocker can see** before you switch it on. The privacy policy is in Profile ▸ About.",
        "**New: Profile ▸ Your profile** for your name. The first set-up asks for it, and you can skip it.",
    )),
    VersionLog("1.120", "Aug 7, 2026", "Force stop is no longer a way out of Strict Mode", listOf(
        "**During Strict Mode, AppBlocker's own App info page closes at once.** Force stop there used to end all blocking.",
    )),
    VersionLog("1.119", "Aug 7, 2026", "Blocked websites stay blocked when you come back", listOf(
        "**Fixed:** after Got it, going straight back to a blocked website showed it for a few seconds.",
        "**The block also comes sooner on the first visit.**",
    )),
    VersionLog("1.118", "Jul 31, 2026", "Got it is always on the screen", listOf(
        "**Fixed:** with some settings, the Got it button was pushed off the bottom of the block screen.",
    )),
    VersionLog("1.117", "Jul 30, 2026", "The typing page uses the whole screen", listOf(
        "**Fixed:** the keyboard covered the field while you typed the paragraph.",
    )),
    VersionLog("1.116", "Jul 29, 2026", "More room for the paragraph", listOf(
        "**The paragraph fills the free space on the typing page,** and the extra \"Keep it on\" button is gone.",
    )),
    VersionLog("1.115", "Jul 29, 2026", "The paragraph stays visible", listOf(
        "**Fixed:** the paragraph disappeared when the keyboard opened.",
    )),
    VersionLog("1.114", "Jul 29, 2026", "A clearer typing page", listOf(
        "**The paragraph gets most of the screen,** and the explanation moved behind an ⓘ button.",
    )),
    VersionLog("1.113", "Jul 29, 2026", "New typing page, and schedules you can swipe", listOf(
        "**The page for typing the paragraph is rebuilt,** with a clock bar, and it marks mistakes as you type.",
        "**Swipe a schedule left to delete it,** or switch it on and off from its own page.",
        "**The adult filter no longer blocks pages that only talk about porn,** such as news and help pages.",
    )),
    VersionLog("1.112", "Jul 29, 2026", "AppBlocker updates itself", listOf(
        "**New versions download on Wi-Fi and install by themselves.** Android may ask you the first time.",
        "**Fixed:** the uninstall guard blocked AppBlocker's own updates.",
    )),
    VersionLog("1.111", "Jul 29, 2026", "Correct screen time", listOf(
        "**Fixed:** screen time and daily limits also counted time from before midnight.",
        "**The coach says why it can't answer,** for example no internet or the daily allowance used up.",
        "**Fixed:** a schedule that could never run could be saved, and some newly installed apps were missed.",
    )),
    VersionLog("1.110", "Jul 29, 2026", "Strict Mode no longer blocks all of Settings", listOf(
        "**Strict Mode guards only the pages that can end protection,** not the whole Settings app.",
        "**Turning off Prevent uninstall takes the typed paragraph,** finished before the clock runs out. Pasting doesn't work.",
        "**Fixed:** the AI Coach did not answer once Google's daily allowance was used up.",
        "**Fixed:** the block screen could flash over apps that aren't blocked, and daily limits could stop counting.",
    )),
    VersionLog("1.109", "Jul 27, 2026", "The guard leaves normal pages alone", listOf(
        "**Fixed:** the off-switch guard closed the battery settings and other normal pages.",
    )),
    VersionLog("1.108", "Jul 27, 2026", "Uninstall protection can be turned on again", listOf(
        "**Fixed:** the guard closed the Android page that switches uninstall protection on.",
    )),
    VersionLog("1.107", "Jul 26, 2026", "Uninstalling is guarded again", listOf(
        "**Fixed:** the guard no longer covered the uninstall page.",
        "**Profile says when Prevent uninstall is off.**",
    )),
    VersionLog("1.106", "Jul 26, 2026", "The accessibility list opens again", listOf(
        "**Fixed:** the guard closed the whole Accessibility list instead of only AppBlocker's own page.",
    )),
    VersionLog("1.105", "Jul 26, 2026", "Block screen sizes, better quotes and the Twelve Steps", listOf(
        "**The size buttons on the block screen also resize the app icon,** and there are more steps.",
        "**New: Twelve Steps** in Profile, in the style of the other guides.",
        "**Many quotes were replaced by better ones.**",
        "**Fixed:** other accessibility apps could not be opened in Settings.",
    )),
    VersionLog("1.104", "Jul 26, 2026", "No more flashing in Settings", listOf(
        "**Fixed:** the block screen flashed on ordinary Settings pages.",
        "**Reports carry your settings and why something was blocked,** never what was blocked.",
    )),
    VersionLog("1.103", "Jul 26, 2026", "Reports, and a gentler guard", listOf(
        "**New: Report a problem** in Profile. Errors are reported by themselves. Your words, websites and apps are never sent.",
        "**The Focus block screen can show a quote.**",
        "**The off-switch guard closes only AppBlocker's own pages,** not other apps' pages.",
    )),
    VersionLog("1.102", "Jul 26, 2026", "Blocking guards its own off-switch", listOf(
        "**New: the off-switch guard.** The page that can switch AppBlocker off closes at once. To open it, wait two hours in Profile; then it stays open for 15 minutes.",
        "**The quote on the block screen can sit left, centre or right.**",
    )),
    VersionLog("1.101", "Jul 26, 2026", "Arrange the block screen yourself", listOf(
        "**Show, hide, resize and move the parts of the block screen** in Profile ▸ Block screen, with a live preview.",
        "**The download of an update has a Cancel button,** and the file is checked more carefully.",
        "**The block screen can't be changed during Strict Mode.**",
    )),
    VersionLog("1.100", "Jul 26, 2026", "A smarter coach and your own block screen", listOf(
        "**The AI Coach thinks longer, writes more naturally and remembers more** of your conversation.",
        "**Design your own block screen** in Profile: four layouts and four colours.",
        "**Changing the phone's clock no longer weakens blocking.**",
        "**Fixed:** location schedules used an old position, and some daily limits never blocked.",
    )),
    VersionLog("1.99", "Jul 25, 2026", "A bug hunt", listOf(
        "**After an update, a notification says that blocking is paused** until you tap Reactivate.",
        "**Fixed:** changing the phone's clock could shorten the wait for the adult word pack.",
        "**Fixed:** a Wi-Fi schedule could never start without location access, and nothing said so.",
    )),
    VersionLog("1.98", "Jul 25, 2026", "The notification shade no longer breaks a block", listOf(
        "**Fixed:** pulling down the notification shade took the block screen away.",
    )),
    VersionLog("1.97", "Jul 25, 2026", "No more flashing in Allowlist mode", listOf(
        "**Fixed:** in Allowlist mode, the block screen could still appear over AppBlocker itself.",
    )),
    VersionLog("1.96", "Jul 25, 2026", "Allowlist mode is steadier", listOf(
        "**Fixed:** in Allowlist mode, the block screen flashed on the home screen.",
        "**Your home screen and phone app can never be blocked in Allowlist mode.**",
    )),
    VersionLog("1.95", "Jul 25, 2026", "No more being blocked twice", listOf(
        "**Fixed:** the block screen could come back a few seconds after Got it, and one open was counted twice.",
        "**Fixed:** after Got it, YouTube Shorts could be opened again.",
    )),
    VersionLog("1.94", "Jul 24, 2026", "Tidier guides", listOf(
        "**The cards in the Scenarios and Dopamine Detox guides line up properly.**",
    )),
    VersionLog("1.93", "Jul 24, 2026", "Overnight schedules and restarts", listOf(
        "**A schedule that crosses midnight follows the day you picked,** and holds until the next morning.",
        "**Timers, Pomodoro and Strict sessions survive a restart.**",
    )),
    VersionLog("1.92", "Jul 23, 2026", "The block screen stops flickering", listOf(
        "**Fixed:** the block screen flashed away and came back when a blocked app was opened.",
    )),
    VersionLog("1.91", "Jul 22, 2026", "Allowlist mode", listOf(
        "**New: Allowlist mode** in Quick Block. You choose the few apps to keep, and everything else is blocked. Phone, keyboard, Settings and home screen always work.",
        "**The AI Coach works without any set-up.** No more key to paste in.",
        "**Fixed:** the block screen appeared twice on tablets.",
    )),
    VersionLog("1.90", "Jul 19, 2026", "Scenarios and a quick settings button", listOf(
        "**New: Scenarios** in Profile, short guides for hard moments.",
        "**New: a Quick Block button** for the Quick Settings panel you pull down from the top.",
    )),
    VersionLog("1.89", "Jul 19, 2026", "Smarter blocking of social websites", listOf(
        "**Blocking a social app blocks its website, but not pages that only mention it.**",
    )),
    VersionLog("1.88", "Jul 19, 2026", "A calmer block screen", listOf(
        "**The block screen says which word was found.**",
        "**Fixed:** the block screen flashed on the home screen after unlocking.",
    )),
    VersionLog("1.87", "Jul 19, 2026", "A smaller detox header", listOf(
        "**The header of the Dopamine Detox guide is compact again.**",
    )),
    VersionLog("1.86", "Jul 19, 2026", "The full Dopamine Detox guide", listOf(
        "**The Dopamine Detox guide has 25 clear rules,** help for cravings and a new design.",
    )),
    VersionLog("1.85", "Jul 18, 2026", "New Dopamine Detox guide", listOf(
        "**New: Dopamine Detox** in Profile, with a 7-day plan.",
        "**Fixed:** templates added app names to your blocked words.",
    )),
    VersionLog("1.84", "Jul 18, 2026", "Adult protection is harder to switch off", listOf(
        "**After the typing challenge, the adult pack stays on for another 24 hours.**",
        "**The typing page uses the full screen.** Capital letters and extra spaces don't matter.",
    )),
    VersionLog("1.83", "Jul 18, 2026", "Stronger word blocking", listOf(
        "**An app where a blocked word was found stays blocked for a while.** Got it no longer lets you go back and keep reading.",
        "**To do:** switch AppBlocker off and on once in Settings ▸ Accessibility.",
    )),
    VersionLog("1.82", "Jul 17, 2026", "Delete schedules from the list", listOf(
        "**Schedules can be deleted right from the list,** except during Strict Mode.",
    )),
    VersionLog("1.81", "Jul 17, 2026", "Timer Save button", listOf(
        "**Fixed:** the Save button of the timer picker sat too close to the bottom edge.",
    )),
    VersionLog("1.80", "Jul 17, 2026", "Timer Save button", listOf(
        "**Fixed:** the Save button of the timer picker was still partly behind the navigation bar.",
    )),
    VersionLog("1.79", "Jul 17, 2026", "Timer Save button, and tidier instructions", listOf(
        "**Fixed:** the Save button of the timer picker was hidden behind the navigation bar.",
        "**The instruction pages have a cleaner layout.**",
    )),
    VersionLog("1.78", "Jul 17, 2026", "Full pages for instructions and icons", listOf(
        "**Instruction topics and the icon picker open as full pages.**",
    )),
    VersionLog("1.77", "Jul 17, 2026", "A guide to every feature", listOf(
        "**New: Instructions** in Profile explains every feature in thirteen topics.",
    )),
    VersionLog("1.76", "Jul 17, 2026", "Your icon on the block screen", listOf(
        "**The block screen shows the app icon you picked,** and the quotes are better.",
    )),
    VersionLog("1.75", "Jul 17, 2026", "One block counts once", listOf(
        "**Fixed:** one blocked attempt was counted several times.",
    )),
    VersionLog("1.74", "Jul 17, 2026", "More precise blocking", listOf(
        "**The block screen says why you are blocked:** a schedule, a daily limit, Quick Block, Strict Mode or the word it found.",
        "**Blocked words match the website you are on,** not every page that mentions them.",
    )),
    VersionLog("1.73", "Jul 16, 2026", "Save buttons above the gesture bar", listOf(
        "**Fixed:** the Save buttons in the timer picker and the editors sat too low.",
    )),
    VersionLog("1.72", "Jul 14, 2026", "Ready for Android 15", listOf(
        "**Fixed:** on Android 15, some pages were drawn behind the status bar.",
    )),
    VersionLog("1.71", "Jul 14, 2026", "The set-up fits every screen", listOf(
        "**Fixed:** with large text, the Continue button of the set-up could be out of reach.",
    )),
    VersionLog("1.70", "Jul 13, 2026", "Fewer false word blocks", listOf(
        "**Everyday phrases no longer count as adult words.**",
        "**The AI Coach knows the time of day.**",
    )),
    VersionLog("1.69", "Jul 12, 2026", "An update ends a Strict session", listOf(
        "**Fixed:** a Strict session kept running after an update although it should have ended.",
    )),
    VersionLog("1.68", "Jul 12, 2026", "Updates pause blocking", listOf(
        "**After an update, blocking waits until you tap Reactivate.** The adult word pack never pauses.",
        "**Insights has a better order.**",
        "**Fixed:** an old Strict session could come back after a restart.",
    )),
    VersionLog("1.67", "Jul 11, 2026", "Apps sorted into categories", listOf(
        "**App lists are sorted into 12 categories.** One tap blocks a whole category.",
        "**The AI Coach is faster and sees more of your day,** and its tips refresh every hour.",
    )),
    VersionLog("1.66", "Jul 10, 2026", "Choose your app icon", listOf(
        "**New: six app icons** in Profile ▸ Appearance. Your home screen may need a few seconds to show the new one.",
    )),
    VersionLog("1.65", "Jul 10, 2026", "A new block screen", listOf(
        "**The block screen has a new design,** with a large quote and the minutes you won back today.",
        "**New app icon.**",
        "**Turning off the adult word pack takes a typed paragraph** and a two-minute wait.",
    )),
    VersionLog("1.64", "Jul 9, 2026", "Built-in adult word pack", listOf(
        "**New: a built-in adult word pack** in English and Arabic. It is on from the start, matches whole words only and can't be switched off during Strict Mode.",
    )),
    VersionLog("1.63", "Jul 9, 2026", "Light theme and more Insights", listOf(
        "**New: a light theme** in Profile ▸ Appearance: System default, Light or Dark.",
        "**New cards in Insights:** Balance, Peak time, Focus, Distractions, a daily mood check-in and trends.",
    )),
    VersionLog("1.62", "Jul 8, 2026", "Blocked words in every app", listOf(
        "**Blocked words are found in every app,** not only in browsers. One switch goes back to browsers only.",
        "**Strict Mode is harder to escape:** the settings pages that could end it are closed.",
    )),
    VersionLog("1.61", "Jul 6, 2026", "An alert when protection is off", listOf(
        "**A notification tells you when Android switches AppBlocker off.** You can send a test alert in Setup & permissions.",
    )),
    VersionLog("1.57", "Jul 4, 2026", "Templates open in the full editor", listOf(
        "**Editing a template opens the same full page as Quick Block.**",
    )),
    VersionLog("1.56", "Jul 4, 2026", "Smarter templates", listOf(
        "**Templates also switch on extra options,** such as blocking in-app purchases. They never switch a protection off.",
    )),
    VersionLog("1.55", "Jul 4, 2026", "A page for blocked words", listOf(
        "**New: Blocked words** has its own page. Words are saved at once.",
        "**Words can also be blocked inside the apps you pick.**",
    )),
    VersionLog("1.54", "Jul 4, 2026", "Small fixes", listOf(
        "**Fixed:** the labels of the New schedule tiles were cut off with large text.",
    )),
    VersionLog("1.53", "Jul 4, 2026", "Privacy policy and a clearer set-up", listOf(
        "**The app explains what it can read,** and asks before you switch it on. It also has a privacy policy.",
        "**The welcome tour shows the AI Coach.**",
    )),
    VersionLog("1.52", "Jul 4, 2026", "A coach that knows you", listOf(
        "**The coach remembers what you tell it.** It is saved on your phone, and you can see or erase it.",
        "**Clearer answers,** and new tips every three hours.",
    )),
    VersionLog("1.51", "Jul 3, 2026", "No more points and levels", listOf(
        "**The Focus Score, levels and achievements are gone.** Goals stay.",
    )),
    VersionLog("1.50", "Jul 3, 2026", "Goals the app tracks", listOf(
        "**New: daily goals** for total screen time, one app or unlocks, with progress and streaks.",
        "**One tap turns a goal into a schedule that blocks.**",
    )),
    VersionLog("1.49", "Jul 3, 2026", "Focus Score", listOf(
        "**New: a daily Focus Score** in Insights, with levels, streaks and achievements.",
    )),
    VersionLog("1.48", "Jul 3, 2026", "Coach answers are easier to read", listOf(
        "**The coach's answers have headings, lists and highlighted numbers.**",
    )),
    VersionLog("1.47", "Jul 3, 2026", "Weekly reports and goals", listOf(
        "**The coach writes weekly reports and sets weekly goals.** Suggested questions sit above the message field.",
    )),
    VersionLog("1.46", "Jul 3, 2026", "Chat with your coach", listOf(
        "**New: a chat with the AI Coach** in Insights. It knows your numbers and what you have set up, and it stays on your phone.",
        "**New: What's new,** this page.",
        "**The update popup appears only once each time you open the app.**",
    )),
    VersionLog("1.45", "Jul 2, 2026", "The AI Coach", listOf(
        "**New: an AI Coach in Insights** gives two or three tips a day, based on your numbers.",
    )),
    VersionLog("1.44", "Jul 2, 2026", "New look for Insights", listOf(
        "**Insights has a new design,** with comparison bars, colours for each category and weekly changes.",
    )),
    VersionLog("1.43", "Jul 2, 2026", "Blocks while you are inside an app", listOf(
        "**Limits and schedules are checked every 30 seconds while you use an app,** not only when you open it.",
        "**Less battery use** by location schedules that are switched off.",
    )),
    VersionLog("1.42", "Jul 2, 2026", "Less battery use", listOf(
        "**Websites and Shorts are only checked while a browser or YouTube is open.**",
        "**Fixed:** Prevent uninstall could not be switched off.",
    )),
    VersionLog("1.41", "Jul 2, 2026", "Insights is faster", listOf(
        "**Insights opens about four times faster** and refreshes each time you open it.",
    )),
    VersionLog("1.40", "Jul 1, 2026", "Your name, your templates, more numbers", listOf(
        "**Profile greets you by your name.**",
        "**Choose which apps a template blocks.**",
        "**Insights has a 30-day trend,** weekly comparisons and a graph you can tap.",
        "**Block TikTok, Instagram or Snapchat before they are installed.** Their websites are blocked too.",
        "**Fixed:** Prevent uninstall was never really switched on.",
    )),
    VersionLog("1.39", "Jun 29, 2026", "Shorts under YouTube", listOf(
        "**The switch for YouTube Shorts sits right under YouTube** in the app list.",
    )),
    VersionLog("1.38", "Jun 29, 2026", "Block YouTube Shorts", listOf(
        "**New: block only YouTube Shorts,** in the app and in browsers. The rest of YouTube keeps working.",
    )),
    VersionLog("1.37", "Jun 29, 2026", "A better Profile page", listOf(
        "**Profile shows the version and whether protection is active.**",
    )),
    VersionLog("1.36", "Jun 29, 2026", "Trends and patterns", listOf(
        "**New in Insights:** a 30-day chart, weekdays against weekends, changes for each app and unlocks per day.",
    )),
    VersionLog("1.35", "Jun 29, 2026", "The Summary card", listOf(
        "**New in Insights:** your daily average, your busiest day and a comparison with yesterday.",
    )),
    VersionLog("1.34", "Jun 29, 2026", "Touch the graph", listOf(
        "**Tap any bar in the graph to read its exact value.**",
    )),
    VersionLog("1.33", "Jun 29, 2026", "All numbers for one app", listOf(
        "**Tap an app in Insights** to see its screen time, opens and blocked attempts.",
    )),
    VersionLog("1.32", "Jun 29, 2026", "Counting your opens", listOf(
        "**Insights shows how often you opened each app today.**",
    )),
    VersionLog("1.31", "Jun 29, 2026", "Prevent uninstall in the set-up", listOf(
        "**Prevent uninstall is part of Setup & permissions.**",
    )),
    VersionLog("1.30", "Jun 29, 2026", "Block the app and its website", listOf(
        "**Blocking a social app also blocks its website** in browsers.",
    )),
    VersionLog("1.29", "Jun 29, 2026", "Apps you don't have yet", listOf(
        "**The list of apps to block in advance shows social media only.**",
    )),
    VersionLog("1.28", "Jun 29, 2026", "A list for future blocks", listOf(
        "**Apps you don't have yet have their own list** in Quick Block.",
    )),
    VersionLog("1.27", "Jun 29, 2026", "Grok added", listOf(
        "**Grok can be blocked before it is installed.**",
    )),
    VersionLog("1.26", "Jun 29, 2026", "Block before you install", listOf(
        "**Popular apps can be blocked before they are installed.**",
    )),
    VersionLog("1.25", "Jun 29, 2026", "Any limit you like", listOf(
        "**Usage limits and open counts can be typed** or set with plus and minus.",
    )),
    VersionLog("1.24", "Jun 29, 2026", "Saved places", listOf(
        "**Location schedules can save a place by name** and use it again.",
    )),
    VersionLog("1.23", "Jun 29, 2026", "Your own numbers", listOf(
        "**Usage limits and open counts have an \"Other…\" choice.**",
    )),
    VersionLog("1.22", "Jun 28, 2026", "Location schedules work", listOf(
        "**Location schedules ask for the permission they need** to work in the background.",
    )),
    VersionLog("1.21", "Jun 28, 2026", "Schedule buttons fit", listOf(
        "**Fixed:** the preset buttons for schedules were cut off.",
    )),
    VersionLog("1.20", "Jun 28, 2026", "Create schedule stays in reach", listOf(
        "**The Create schedule button stays at the bottom of the screen.**",
    )),
    VersionLog("1.19", "Jun 28, 2026", "Readable times", listOf(
        "**Schedule times and limits are easier to read,** for example 9:00 AM and 30 min.",
    )),
    VersionLog("1.18", "Jun 28, 2026", "Faster app lists", listOf(
        "**App lists load faster,** with the most distracting apps first.",
    )),
    VersionLog("1.17", "Jun 28, 2026", "Lists you can fold", listOf(
        "**The lists of apps and websites can be folded.**",
    )),
    VersionLog("1.16", "Jun 28, 2026", "The version is always visible", listOf(
        "**The version number is shown in Profile ▸ About.**",
    )),
    VersionLog("1.15", "Jun 28, 2026", "An update popup", listOf(
        "**The app tells you when an update is ready,** and installs it with one tap.",
    )),
    VersionLog("1.7", "Jun 23, 2026", "Updates inside the app", listOf(
        "**AppBlocker can download and install new versions by itself.**",
    )),
    VersionLog("1.6", "Jun 23, 2026", "Template cards", listOf(
        "**Fixed:** template cards cut off the time of their schedule.",
    )),
    VersionLog("1.5", "Jun 23, 2026", "Words only in browsers", listOf(
        "**Blocked words only count in browsers,** no longer in chats.",
    )),
    VersionLog("1.4", "Jun 23, 2026", "Two switches work", listOf(
        "**New apps can be blocked automatically,** and so can in-app purchases.",
    )),
    VersionLog("1.3", "Jun 23, 2026", "Add protection during Strict Mode", listOf(
        "**You can add blocks during Strict Mode.** Removing them stays locked.",
        "**Strict Mode asks before it starts** and shows how long it will last.",
        "**Browsers that can't be filtered can be blocked.**",
    )),
    VersionLog("1.2", "Jun 23, 2026", "First fixes", listOf(
        "**New schedules can be added during Strict Mode.**",
        "**The Strict countdown shows hours.**",
    )),
    VersionLog("1.1", "Jun 23, 2026", "The timer wheel", listOf(
        "**New: a wheel to set the time** for Quick Block and Strict Mode.",
    )),
    VersionLog("1.0", "Jun 22, 2026", "The first version", listOf(
        "**Blocking for apps and websites,** with schedules, Strict Mode, Pomodoro and Insights.",
    )),
)
