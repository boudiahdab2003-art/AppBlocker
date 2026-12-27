# Changelog

All notable changes to AppBlocker, newest first. Versions map to `versionName` in
`app/build.gradle.kts` and the `vX.Y` git tags / GitHub releases the in-app updater reads.

## v1.218
- WhatsApp, Uber Eats and Google Wallet open on a low battery.
- At 5% battery or less they open next to calls and messages. Everything else still waits for the charger.
- If you blocked one of them yourself, it stays blocked.

## v1.217
- imo is no longer checked for blocked words.
- imo is always skipped, also during Strict Mode. There is nothing to switch on.
- If a blocked word had locked imo, this update opens it again.
- Only a danger hour still checks it.

## v1.216
- Arabic words are read properly.
- Arabic words are found when "and", "with" or "the" is written onto them, on websites, in apps and in searches.
- More Arabic searches are blocked, and the Danger zone reads Arabic properly.
- Asking an AI for an adult story "without a filter" is caught as well.
- Fewer wrong blocks in Arabic: the trunk of a car, a six pack, Rainbow Six and questions about a nationality stay open.
- Your own Arabic words are found in every spelling.

## v1.215
- Adult stories are recognised better.
- Adult stories are caught without a single hard word, on websites and in apps.
- The same when an AI is asked for one, or writes one. English, German and Arabic.
- The block screen names nothing when it was a story.
- You can still ask an AI for help to stop.

## v1.214
- A tidier Profile page and far less text.
- Profile has a new look: coloured icons, clear groups, short lines.
- Much less text on every page, in English and Arabic.
- A new update popup. You will see it when the next update comes.
- What's new is short now: a few plain lines for each version.
- Time check-ins moved from the Blocking tab to Profile ▸ Appearance.

## v1.213
- Every time is shown the way your phone shows it, 12- or 24-hour, and dates are in the language of the app. The AI Coach has an off switch (Profile ▸ Protection): while it is off, nothing is sent to Google, and a new phone is asked before anything is sent at all. A website the app learned by mistake can be taken off at the bottom of Blocked words, with the typed paragraph and a seven-day wait. A schedule you swipe away stays under your finger, and in Arabic the bars on Insights stand over the right hours and days.

## v1.212
- The whole app was checked and about 40 things are fixed. Websites you added as a full address are really blocked now, the switch for the adult website list has its typed paragraph and seven-day wait, and a restart with a wrong clock no longer deletes Strict Mode or your locks. During Strict Mode a template or a suggested limit can no longer loosen a schedule, phone calls are left alone, and the app can no longer learn the wrong website. Several texts that were no longer true are corrected.

## v1.211
- Claude is now checked for blocked words, and requests for adult stories are caught in every AI app.

## v1.210
- About 140,000 adult and paid-sex websites are now blocked by name, German, Austrian and Swiss ones included (it was about 100 before). Searching for them is blocked too, in German, English and Arabic. News, health and help pages and everyday chats stay open. The list is stored scrambled, so it can recognise a site but never show a name.

## v1.209
- A calmer, clearer look for Strict Mode, Locks, Your counter, the Journal, the schedule editor, first-time setup, notifications and the block screen. The block screen has three refined styles, Sanctuary (which replaces Focus), Monolith and Editorial, and Profile > Block screen now really moves pieces up and down, with each style keeping its own order. Locks > Make longer only offers lengths that end later than the lock you have, schedules say what is true, and text is bigger and easier to read in Light Mode.

## v1.208
- New: time check-ins. After 15 minutes of social media or YouTube in one go, a small card slides in at the top to tell you how long you've been there, then again every 10 minutes. It never stops you, and you can change the minutes or turn it off on the Blocking tab. The block screen's fade-in is now easy to see every time: it waits until the screen has appeared, takes a little longer, and the logo grows into place.

## v1.207
- The shade is gone. The block screen's background fades in quickly again, and what's on it (the logo, the Blocked line, your minutes and the quote, then Got it) now fades in one piece after another, in the order you arranged them. The background still covers the blocked app straight away, and if an animation ever stalls everything appears by itself.

## v1.206
- The block screen now slides down from the top like a shade and rolls back up when you tap Got it. It covers as fast as before, and if the animation ever stalls it drops fully into place by itself. Your look, colours and breathing rings stay the same.

## v1.205
- Your apps now show up straight away: the list is saved on your phone, so there is no more "Loading apps…" every time you open AppBlocker. Only new, updated or removed apps are checked, in the background. Bug hunt: the "I'm struggling" button now says when a lock couldn't be saved instead of claiming there was nothing to lock. Spotify in Skip these apps now says it is always skipped.

## v1.204
- New: the red "I'm struggling" button at the top of the Blocking tab. One tap locks every social media app except WhatsApp, plus YouTube, until 6:00 the next morning, and it can't be undone. Mi Browser is now blocked for good, like Instagram and Grok; your other browsers keep working.

## v1.203
- Grok is now blocked for good, like Instagram. Browsers the app can't read are always blocked, with no switch. Social media, dating apps and every AI app except Claude are always checked for blocked words. Fixed: uninstalling another app was blocked as if it were AppBlocker. Bug hunt: a blocked app is covered again when the phone wakes before it has locked, and apps locked by the coach are hidden in Recents.

## v1.202
- A blocked app is covered again the moment you unlock, and on Xiaomi Recents no longer shows what a block screen was hiding (invariants 125-126). Tip: also switch on Blur app previews, in both spaces.

## v1.201
- Blocking Status first, Insights in words, Profile grouped (no PIN/detox/12 steps), coach note for the psychologist, Tide for new installs (invariants 119-124)

## v1.200
- Tide block screen with breathing rings (his pick); cover reaches the top edge (invariant 118)

## v1.199
- Suggestions card always shows: turn Quick Block back on, Strict, protected line (invariant 117); switch-off report titles fixed (invariant 116)

## v1.198
- Suggestions that actually understand you

## v1.197
- A much better AI Coach

## v1.196
- Smart suggestions, fixed and improved

## v1.195
- Smart suggestions for the apps you use most

## v1.194
- Instagram is blocked, for good

## v1.193
- Much harder paragraph and much longer waits

## v1.192
- Uninstalling AppBlocker now takes a two-day wait, and the home screen's uninstall popup is covered

## v1.191
- 1.191: a standing warning that floats every hour while Notification access or Autostart is off (invariant 109)

## v1.190
- The block screen no longer flashes: it fades in and out and stays a moment when it closes the news feed or the control panel editor. Quotes are new, never repeat, and fit at any font size. A warning shows while Notification access is off, the switch that brings AppBlocker back after your phone shuts it down. Safe tools like translators are no longer blocked when newly installed. Blocked words that were names or everyday slang no longer block on an ordinary day.

## v1.189
- Low battery locks the phone until you charge

## v1.188
- You are told when AppBlocker was off for a long time

## v1.187
- Control panel editing is locked so the Ultra battery saver tile stays out.

## v1.186
- Ultra battery saver is blocked: its control-panel tile is removed and the Current mode list closes, because switching it on shuts AppBlocker down.

## v1.185
- Google's news feed (Discover, one swipe right of the home screen) is blocked, always. Also in this update: your Gemini instructions page is locked (1.184).

## v1.184
- Your instructions for Gemini are locked: the Personal context page (Gemini app and gemini.google.com) is covered, always.

## v1.183
- New: a Black & white screen switch in Profile > Appearance that turns the whole phone grey. It is not locked by Strict Mode. New: an "I relapsed" button on the Strict Mode screen that adds one day of Strict Mode (or starts a one-day session if none is running).

## v1.182
- Gemini's temporary chat is now blocked, always. Nothing to switch on, and it stays blocked when Quick Block is paused. The rest of Gemini keeps working.

## v1.181
- Mi Video is now blocked like a browser: it opens web pages inside it but never said it was one, so its pages went unchecked.

## v1.180
- Strict Mode no longer locks your Allowlist or Usage limits: start and stop a study session any time, while every app on your blocklist and its website stays blocked. The Claude and Spotify word-check exceptions now also work when your phone counts the app as a browser.

## v1.179
- Claude is no longer checked for blocked words, so you can work on the app in it. New: Locks - lock one blocked app or website for days, like Strict Mode for that one thing only.

## v1.178
- Spotify is no longer checked for blocked words, even during Strict Mode, so podcasts are not covered. Browsers, blocked websites and the adult-site check are unchanged, and the danger hour still checks every app, Spotify too.

## v1.177
- Blocking no longer pauses after an update, and a pause left by an older version lifts itself. If blocking stops and the silent repair cannot bring it back, a report is sent while it is still down. Reports now say which space they came from, the real date, and how many minutes were spent in blocked apps, and they are sent straight away instead of waiting for the app to be opened.

## v1.176
- Your browsers stay open when you use a VPN: AppBlocker no longer closes them when the family DNS filter is off. All other blocking is unchanged.

## v1.175
- Fewer reports: short stoppages that AppBlocker fixes by itself in under 10 minutes are no longer sent one by one. They are still counted and listed in the weekly report.

## v1.174
- Other porn blockers and protection apps are no longer covered by the blocked-word check, and the Arabic word نيك no longer blocks pages on its own (it is how Arabic spells the name Nick).

## v1.173
- AppBlocker's own App info page (Force stop) is now guarded every day while Guard the off-switch is on, not only during Strict.

## v1.172
- Less battery. The blocker no longer re-reads the app you are in when only the status bar, a notification or the keyboard changed. New on Blocked words: Skip these apps, to leave apps like YouTube, Claude and WhatsApp out of the word check (browsers, Shorts and the danger hour stay protected). And the check-in is once a minute again instead of every 5 seconds, as you asked: if your phone kills the blocker, it now comes back in 2-4 minutes instead of seconds.

## v1.171
- When your phone kills the blocker while you are using it, AppBlocker now notices within about ten seconds instead of two to four minutes, as you chose: while the screen is on it checks in every five seconds, and the silent repair switches it off and on straight away. With the screen off nothing changes. On an Android 16 test phone killed the same way, blocking was back in 13 seconds; the last version took 2 minutes 38.

## v1.170
- When AppBlocker finds its own switch in Accessibility turned off - after a restart, by your phone, or by hand - it now switches itself back on, silently, as you chose. The one exception is your emergency exit: if you wait out the 2 hours and turn it off in the 15 minutes after, it stays off. New installs now ask before sending any reports; your own phones and tablet already count as yes. And coming back from Second Space no longer counts as blocking stopping.

## v1.169
- The reinstalling and the 'AppBlocker is reopening' screen are gone, as you asked - neither ever brought blocking back on your phone. In their place: when your phone kills the blocker, AppBlocker switches itself off and on in Accessibility, silently, the way you do by hand. Tested on your phone tonight, the blocker came back within a second. It now notices a kill within about three or four minutes instead of up to twenty. It needs a one-time permission given from a computer over USB. And AppBlocker is lighter: its screens let go of their memory ten minutes after you leave them.

## v1.168
- The reinstalling is switched off, as you chose. You would rather AppBlocker got lighter, so your phone stops shutting it down in the first place, than have it reinstall itself every time with the scan notifications every install brings. When your phone shuts the blocker down you now get the alert and the reopening, exactly as before, and switching AppBlocker off and on in Accessibility is still the quickest way back. Next: your reports now say how much memory AppBlocker was using when it was killed - if it was big, making it lighter is the fix.

## v1.167
- When your phone kills the blocker, AppBlocker now brings it back by itself. Android starts an app's blocker again whenever the app is installed - on Tuesday your blocker came back the very minute you installed an update. So when AppBlocker finds its blocker dead, it now reinstalls itself (the same version, every block and setting left as it was) and Android switches the blocker back on. If your phone allows it, this needs no tap at all; if your phone insists on asking, you get one notification, 'Tap to bring blocking back'. It judges itself: if three tries in a row do not help it stops for a day, it never runs while AppBlocker is open or during the pause after an update, and your reports show how often it worked.

## v1.166
- Your visits to Second Space no longer count as blocking breaking. Your phone only runs the blocker of the space you are in, so while you are in the other space the copy there takes over; AppBlocker in the space you left no longer files a stoppage, sends an alert or tries to reopen itself. Those failed reopenings had made it give up for a day, so it did not even try when blocking really did stop. Reports now say which signal your phone used to kill AppBlocker and how much memory it held at that moment - the two clues that can tell a phone clearing memory apart from something aimed at AppBlocker. A stoppage that an update ends is written down as the update, not as your phone recovering, and the app no longer claims that reopening itself brings blocking back. And everything the blocker hands to its own thread now runs inside its safety net, so one error there can no longer crash it.

## v1.165
- A way back after your phone shuts AppBlocker down. With Notification access on, Android starts AppBlocker again after a force stop, and it checks blocking straight away instead of waiting for the next scheduled check. The minutes-of-use number is more honest: it stops counting when the screen turns off, the phone locks or shuts down, matches each stop to the right screen of an app, and now counts the app you were already using when a count began. Reports no longer mix up a restart with a comeback after a force stop. And the Quick Block card now changes the moment you pause or restart it from the quick-settings tile.

## v1.164
- When blocking stops while you are using your phone, AppBlocker now opens itself for a few seconds to bring it back - and it checks whether that actually worked, stopping by itself if it does not help. Every stoppage in a report now says what shut the app down, in the words Android itself uses. And the weekend report that put two numbers side by side from different stretches of time now says which stretch each one covers.

## v1.163
- When the accessibility switch itself is off, the app now times it and notes what was on screen when it went off, so a report can tell whether it was switched off by hand or by the phone. And the red cross saying the blocker went quiet after Got it is gone - it described a bug that v1.153 already fixed.

## v1.162
- The speed number the last release was about was being cut in half before it left your phone, and a report titled 'profile OK' was leading with a red cross inside. Plus nine more words in the built-in adult list.

## v1.161
- Blocking was never getting slower - I was timing my own waiting. The speed figure counted the app's own deliberate pause before reading a page, so it measured how you used your phone rather than how fast blocking is. Split in two and honest now. Website blocks stop reading a page they throw away; the address bar can finally read an Arabic search; a site your phone learned to block is now blocked on both routes. Plus eight bugs found by hunting rather than by you hitting them - including a report your phone was building and discarding on every single app open.

## v1.160
- A second pair of eyes that costs nothing when your phone is fine, and eight fixes to what the app was telling us.

## v1.159
- A stoppage stops counting the hours your phone was off, and the blocker can repair its own background checks.

## v1.158
- A second way to block that does not need the watcher, and a stoppage now records what it actually cost you.

## v1.157
- The saved copy of your rules stops going stale, the unprotected total says which half of it is a measurement, and two bugs found before you hit them.

## v1.156
- A report is never thrown away again. There is a limit of twelve reports a day, and reports made after it was spent were being deleted rather than held - the opposite of what the 1.151 notes promised and of what the sending code's own comment says. It cost today's measurement: two updates and a backlog spent the twelve, and the first report from the version built to answer the open question was refused at the door. The limit now decides only what goes out, never what gets kept: the phone holds the newest twenty and sends what it can each day.

## v1.155
- The reports stop crying wolf. Every manual update used to file a report that led with a red line saying an update pause was stuck and blocking could switch itself off - and nothing was wrong; the app raises that flag when it starts and clears it a moment later, and the report was written in the gap. A healthy phone was also being handed a list of repairs it did not need, printed under its own table saying those exact things were fine. Whether a row counts as a problem was decided in three separate places and only one was ever checked; now there is one, and the build fails if the title and the table can ever disagree. Nothing about blocking itself changed.

## v1.154
- The stoppages were shorter than I told you. Nothing in the app was watching for the moment blocking came back - it waited for a background check that your phone throttles heavily, so the time you were shown was the real stoppage plus however long it took something to look. The blocker now stops its own clock the instant it is reconnected, or the instant it is spoken to again. Also: five measurements added over the last two releases were being dropped at the last step before sending, including whether the app's own self-repair does anything at all.

## v1.153
- The blocker comes back on its own

## v1.152
- The rest of the restart gap

## v1.151
- Newest reports first

## v1.150
- Four bugs the first real reports uncovered

## v1.149
- The reports move to their new home

## v1.148
- The app can now tell you when it cannot reach its own server. The six days of missing reports were AppBlocker's own DNS filter blocking AppBlocker's own address - nothing was wrong with your phone. Profile, What the blocker sees now says which of three things happened: never tried, was refused, or could not find the server.

## v1.147
- Rebuilt so the app and the reporting server share the same password again, reopening the report route that has been down since 26 August.

## v1.146
- Reports that explain themselves. You can now send a report without writing anything at all - the Send button works with the box empty, and three optional buttons let you say what went wrong in one tap. Every report now opens by naming what is wrong in plain sentences, carries the whole history of stoppages with the hour each began, and says how many earlier reports are still stuck waiting to be delivered. Once a week the app sends a short health note even when nothing is wrong, so a missing week becomes a signal rather than a silence. Fixes: the app could only ever report ONE stoppage ever, and a second blank report would have been silently discarded.

## v1.145
- The Short that followed you home, a lot less talking, and a blocker that checks on itself instead of only waiting

## v1.144
- Five ways blocking could stop on its own: the pause that came back after Reactivate, schedules not firing on an app already open after a restart or space switch, the mid-use check dying on one error, plus two blind spots that were corrupting the outage log itself

## v1.143
- Finding out what actually stops the blocker: every outage is now timed and reported, the Second Space explanation is gone, and the volume-key shortcut sits right under the fix steps

## v1.142
- A family filter your phone cannot kill: blocking moves one layer below the screen, to the DNS lookup every app has to make. Already set on your devices, so there is nothing to switch on — and if it ever stops, the browsers close until it is back.

## v1.141
- Arabic, and three ways the block list was letting things through: a word that was in no list at all, two-word entries that could never match a search, and the site list widened from 40 to 109.

## v1.140
- Blocks land sooner, and the danger hour's word list is six times bigger. The Xiaomi browser's address bar no longer costs thousands of lookups every time the page moves, the block screen goes up before the counting and logging rather than after, the eight-second pause after Got it is gone for websites, and the Locked screen now appears as soon as that pause ends instead of up to half a minute later. The app also times itself now - Profile, What the blocker sees, How fast it blocks. Plus the danger list at 288 words, the five-violations 24-hour tier, and the fix for the word porn being blocked as page text.

## v1.139
- It wasn't slow, it was switched off — and now there's a danger zone. Three fixes where the blocker had genuinely stopped watching (the 8 seconds after every Got it, every website block, and switching spaces), the danger zone that shuts every browser for an hour after three different words in half an hour, a wider word list while it runs, sites learned from two different browsers, other blockers no longer auto-blocked, and a bug report that finally carries enough to answer a question.

## v1.138
- Profile has a new Recovery section. **Your counter** shows how long it has been since your last relapse — days, hours, minutes and seconds, ticking — and it lives on that screen and nowhere else. Recording a slip asks first, can be dated to when it actually happened rather than when you admitted it, and can be undone for 24 hours afterwards. On the day of a reset it does not show your record: that day should not come with a scoreboard. **Journal** gives you one page for every calendar day — open any date, including ones you missed, and write whatever is there, with four optional headings if you want somewhere to start. Neither the count nor a single word you write ever leaves your phone: not to the AI Coach, not in a bug report, and if you have a PIN it is already behind it.

## v1.137
- Setting up now shows you real pictures of the screens you're about to see, with the exact row circled — Samsung owners get pictures taken on a Samsung. If you come back from Settings without it working, the app notices and says so instead of showing you the same screen. And the steps come with you: they wait in your notifications while you're in Settings, then clear themselves.

## v1.136
- The app has now been on a real Samsung for the first time - most of what it believed about Samsung was right, one thing was wrong, and the blocking-has-stopped alert proved itself on real hardware. Also: your phone now tells the app what it is, once, in Profile > What the blocker sees.

## v1.135
- Two things you asked for. Getting blocked on a website no longer throws you out of the browser — "Got it" steps you back a page instead of sending you home and straight back onto the same blocked page. And the "blocking has stopped" alert now actually gets your attention: it pops up over whatever you're doing and comes back every five minutes until it's fixed, on its own notification channel. One thing you have to do yourself — switch on "Floating notifications" for AppBlocker in your phone's settings; there's a button for it on the repair page.

## v1.134
- Three blocks that shouldn't have happened. Chrome finishes the address for you as you type — out of your own history — and the app was reading that finished word as a site you'd gone to. Updating the app made its own anti-uninstall guard mistake the "installed" screen for someone removing it, because installing the update wiped the note saying "we asked for this". And the guard could read a chat that merely mentions AppBlocker and bounce you out of it — which is why Claude kept getting blocked.

## v1.133
- Chrome's start page no longer counts as a page you opened — opening Chrome or tapping the address bar stops raising adult blocks, while anything you type is still checked. Plus the header countdown now reads 24d 15h instead of 35507:29.

## v1.132
- When your phone shuts the blocker down - switching between spaces is the usual cause - the app now notices within seconds instead of hours, tells you with a notification that won't go away, and opens a page that takes you straight to the switch and turns green when blocking is running again. Plus: Strict Mode now lets you delete a blocked word when a blocked app already covers that website.

## v1.131
- Blocked words and websites now hold as steady as a blocked app - the block screen no longer flashes on and off in a browser.

## v1.130
- Blocked sites now work in browsers whose address bar is a label rather than a box to type in - which is why instagram.com was opening freely in Mi Browser. The Extra options in Quick Block can now be switched ON during a Strict session (off still refuses). The diagnostics screen now separates browsers it has actually read from ones it merely assumed it could read, which is how that hole stayed hidden. And every block screen now records which rule raised it, so a report saying "it blocked X and I don't know why" answers itself.

## v1.129
- The app can now tell you what it found on your phone. Profile > What the blocker sees has a new "This phone" section: which phone it detected, whether it recognises your phone's uninstall screen (if not, Strict Mode can't stop an uninstall - and it now says so), and whether the Auto-start button has a real page to open. It also fixes that button, which had probably never opened the page it names on any phone: Android hides other apps unless you declare them by name, and we never did.

## v1.128
- Works properly on phones that aren't yours. Setup advice now matches the phone it's running on (Samsung, Xiaomi, Huawei, Oppo/OnePlus, Vivo), the uninstall guard recognises those phones' screens, and Huawei/Oppo/Vivo phones stop having their own browser blocked outright. Strict Mode can no longer be used to turn the off-switch guard off, and the app now explains Android 13's greyed-out Accessibility switch.

## v1.127
- The app no longer throws you out for turning it on.

You reported this from your tablet: it kicked you out of the accessibility page right after you switched the app on. The guard protects the page that can switch blocking off, and it never asked whether blocking was currently on — so the moment you enabled it, the app started up, saw itself sitting on its own off-switch page, and sent you to the home screen for doing the right thing.

This was worse for new people than for you. The setup walkthrough sends every first-time user to that exact page, and then ejected them. Nobody would report that; they would just decide the app was broken.

Now, for about eight seconds after you switch it on, that one page stops bouncing. Everything else the guard protects — uninstalling, device admin, force-stopping during Strict — keeps bouncing from the first instant.

## v1.126
- WPS Office, Coinbase and SHAREit stop being treated as browsers.

They were in the browser list because the app asked "who can open a web link?", and any app that opens its own links says yes. With "Block unsupported browsers" on, that meant all of them were blocked outright. The previous attempt at fixing this did not work on your phone, so the app now stops trying to infer the answer: it uses the label an app sets to say "I am a browser", your chosen default browser, and a list of browsers by name. Three things an app states about itself instead of a guess.

It also keeps two separate lists now, because the two jobs want opposite mistakes: being generous is right for reading pages, and wrong for blocking a browser outright.

No change to Brave, which was already fixed in v1.124.

## v1.125
- Two over-blocks, both found from your screenshot of the new diagnostics page.

WPS Office, Coinbase, SHAREit and Bing were being counted as browsers, because the app asked "who can open a web link?" and any app that opens its own links says yes. With "Block unsupported browsers" on, all four were blocked outright. It now asks whether an app accepts ANY web address, which is the real difference between a browser and an app with a deep link.

And Brave was blocked for being Brave: the list of browsers the app believed it could read had one name on it, Chrome, so every other browser was permanently "unfilterable" and therefore banned. That is now measured instead of guessed - the Chromium, Samsung Internet and Firefox toolbars are known up front, and any other browser joins the list once its address bar is genuinely read on your phone. A browser that really cannot be read is treated exactly as before.

The diagnostics page now shows, per browser, whether its address bar can be read.

## v1.124
- The real Brave fix, and a page that shows you why something isn't blocked.

Brave's address bar slides away when you scroll. With it off screen there was nothing to read, and the app treated "I can't see an address" as "you're not on a blocked site" — so scrolling down a blocked site switched the site block off. It now remembers the last address it read while the bar is hidden, and forgets it when you switch apps.

New: Profile > "What the blocker sees" — every browser it has found, what it last looked at, whether the address bar could be read, and whether blocking is on at all. Four different faults used to look identical from the outside; now they don't.

Browser detection also asks four ways instead of one, so a browser can't be silently exempt from filtering.

## v1.123
- Websites of blocked apps are now caught in browsers other than Chrome. Blocking a site (instagram.com because Instagram is blocked) is matched against the address bar, and the app could only read Chrome's — so in Brave, Edge, Samsung Internet or Firefox that whole layer was silently doing nothing. It now finds the address bar three ways, ending with any address-shaped box you can type into, which works regardless of the browser. Also: the app is centred properly on a tablet, on every tab.

## v1.122
- The templates have been redesigned. One card per row now, each with its own emoji so you can tell them apart at a glance, the name large and centred, and the schedule in plain words — "Mon–Fri, 9:00 AM – 5:00 PM". An applied template finally looks applied: it takes a coloured border and a glow instead of a tiny badge. Also: the bare word "onlyfans" no longer blocks every page that merely mentions it — a news article, a review, a thread about quitting. The site itself is still blocked.

## v1.121
- You can now add time to a running Strict session — +15m, +30m, +1h or any amount you choose. It only goes one way: time can be added, never taken away. Plus a proper screen explaining what AppBlocker can see before you're asked to allow it, closing a button that used to send you straight to Android's settings with no explanation at all. And AppBlocker is no longer one person's app — it asks your name during setup, and there's a new Your profile page.

## v1.120
- Force stop is no longer a way out of Strict Mode

## v1.119
- The blocked site stops paying you to come back

## v1.118
- A block screen you could not close - and the check that found it

## v1.117
- You can finally see what you're typing when you turn off Prevent uninstall. The typing page now covers the whole screen, so the box you type into and the button sit above the keyboard instead of falling off the bottom. The gate itself is unchanged - same forty words, same three-minute clock, still no pasting. Also fixed: if you left the app while typing and came back, turning the protection off worked but the row still said On.

## v1.116
- "Keep it on" is gone — the back arrow and your phone's back gesture already did the same job, and it was sitting in the middle of the empty space. The paragraph now grows into that space instead of leaving it blank: it works out how much room there actually is and takes it, bigger with the keyboard down, smaller with it up, and never below a floor it can't drop under.

## v1.115
- Opening the keyboard no longer makes the paragraph disappear. It was the only thing on that screen without a size of its own — it took whatever was left over, and the keyboard left nothing. It now has a fixed panel that can't shrink, the title and countdown stay pinned at the top, and everything below scrolls like the app you showed me. The typing box says "Type the paragraph above" so it's clear where to look.

## v1.114
- Fixes the typing screen from 1.113, where the paragraph was squeezed down to a single half-cut line. The explanation has moved behind a small info button next to the back arrow, and the typing box is one line instead of three — between them that's about a third of the screen handed back to the paragraph. The paragraph also has more space between its lines so the highlighted word is easier to spot, and the button at the bottom is faded until you've actually typed it.

## v1.113
- The screen where you type the paragraph has been rebuilt so you can actually type on it: a clock bar you can read at a glance, one line of explanation instead of six, and the paragraph now follows you word by word and turns red the moment you mistype. Schedules can be switched on and off from their own page, and you delete one by swiping it left. The adult filter no longer blocks the general words for porn, which is why you were getting stopped on YouTube and in other blocker apps. Plus four fixes in the new auto-update code, found by auditing it.

## v1.112
- The guard no longer blocks your own updates, and the app now updates itself. New versions download on Wi-Fi and install on their own, with no screen and no tap. Blocking keeps running straight through an update that installs itself, instead of switching off and waiting for a tap you never knew was needed. The first one may still ask you once, and you get a notification when it does.

## v1.111
- Your screen time was wrong — it was counting time from before midnight as today's, so it could show more hours than the day had had so far. It's now worked out the same way as the hour-by-hour chart, so the bars add up to the number above them. That figure also decided whether you'd blown a screen-time goal, what the coach was told about your day, and whether daily limits had been reached, so all of those were wrong too. The coach now tells you WHY it can't answer instead of one grey line for every cause, and it no longer loses a long reply or gets stuck on the weaker model for a week. Bug reports finally carry the settings and the block log they were built to send — the queue had been dropping both. Plus: schedules that could never run are now refused with the reason, newly installed apps get a safety net if Android's message is missed, your PIN is asked again after the app has been away a couple of minutes instead of once ever, the block screen remembers which word it caught after a restart, and the block-screen appearance controls no longer break words in half.

## v1.110
- The AI coach answers again — it was giving up when your first-choice model ran out of daily quota instead of trying the next one. Bug reports now actually carry the settings and the recent-block log they were built to send; one small failure used to empty the whole report silently. Strict Mode no longer blocks the whole Settings app — both modes now guard only the three screens that actually end protection, so your battery settings and other accessibility apps stay reachable. Turning off Prevent uninstall now costs a typed paragraph, and that paragraph is a race: 40 words in 3 minutes, a fresh one if the clock beats you, and pasting is properly blocked. Plus six bugs found by auditing rather than by you hitting them — including a block screen that could flash over apps that aren't blocked, a Got it that could drop the cover without getting you out, adult protection that could be switched off after its window closed, and daily limits that could quietly stop counting.

## v1.109
- The guard stops blocking pages you actually need. It was blocking your battery settings — that page has an "Uninstall" button at the bottom, so it matched the words the guard watches for. Blocking it is self-defeating too, because this app tells you to set battery to "No restrictions" so blocking survives in the background.

The real mistake was bigger than that one page. I'd been guarding the whole App info screen, which is the hub for battery, permissions, storage, notifications and uninstall. Guarding it to protect one button costs you everything else on it — which is why this kept coming back.

The guard now covers exactly three screens, and they're the only three that actually end your protection: AppBlocker's own accessibility page, the "uninstall this app?" confirmation, and the screen for turning off device admin. Battery, permissions and app details are yours again.

One thing given up on purpose: Force stop is no longer blocked. It shares the page with the battery settings, and force-stopping only pauses blocking until the service restarts by itself — whereas the settings beside it are ones the app asks you to change. Uninstalling is still guarded, at the confirmation where it actually happens.

Strict Mode is unchanged and still blocks all of those pages.

## v1.108
- You can turn on uninstall protection again. The guard was blocking Android's "Activate device admin app?" screen — the one you have to pass through to switch that protection ON — so it could never be enabled, while the app still reported itself as guarded. That's the worst kind of bug this app can have, and it was mine, from 1.107.

It fired because that screen says "device admin" and has an "Uninstall app" button on it, so it matched every word the guard watches for. Reading the wording can't separate "activate" from "deactivate" — one word literally contains the other, and it's translated on other phones.

So the app no longer tries to read it. When you tap Prevent uninstall, the app knows it just opened that screen and stands aside for a minute. That works in any language. The deactivation screen, which the app never opens, is still guarded.

After installing: Profile ▸ Prevent uninstall. If it says AppBlocker can be uninstalled right now, turn it on — that switch is what actually makes Android refuse the uninstall.

## v1.107
- Uninstalling is guarded again. You could just switch the protection off and uninstall the app — and that was my fault, from a few hours earlier.

Fixing the accessibility-list problem in 1.106, I removed a check that reads the screen's text, because that check was what kept bouncing the list. What I missed is that the same check was the only thing catching the uninstall and device-admin screens on your phone. Xiaomi routes those through generic screens whose names match nothing, so with the text check gone, nothing was watching them.

It's back, with its own separate word list — uninstall, force stop, deactivate, device admin — none of which can appear on the accessibility list. So the uninstall route is guarded again without re-breaking what 1.106 fixed.

The Prevent uninstall row in Profile now says plainly when it's off: "AppBlocker can be uninstalled right now." Those are two separate protections — the guard makes the page hard to reach, device admin is what actually refuses the uninstall — and it was possible for the app to look locked down while that one was switched off. You want both on.

## v1.106
- The accessibility list really does open now. Fourth attempt, and the first three were the same mistake in different clothes — sorry for the runaround.

Every earlier version tried to recognise AppBlocker's own accessibility page by reading text that ANDROID puts on screen: a screen name, then the app's name, then other services' names. All of that changes with the phone brand, the Android version and the language, so each fix was a guess.

This version matches text the app itself wrote. Android shows AppBlocker's own description on AppBlocker's own accessibility page — "AppBlocker uses this to detect when a blocked app opens…" — and shows it nowhere else. Not on the list of downloaded services, not on another app's page. It's our sentence, so it doesn't change with your phone or your language.

Two real bugs in 1.105: it compared against apps' names while the list actually shows the service name, so it matched nothing; and with no other third-party accessibility service installed, its test was true of every page and blocked the list every time. The broken check is deleted rather than left beside the new one.

## v1.105
- Other accessibility apps are reachable again. The guard was blocking the whole Accessibility section rather than just AppBlocker's entry, so every other service — TalkBack included — sat behind a two-hour wait. It asked "does this page mention AppBlocker?", and Android's list names every installed service. It now asks "does this page name AppBlocker and nobody else?", so the list opens normally and only our own entry bounces.

Size buttons actually resize things now. They only ever changed text, never the app icon — so on the Focus screen, which is mostly a big icon, pressing Larger moved the label and left the picture alone. It looked broken because it half was. There are also five steps now instead of three: Tiny, Small, Normal, Large, Huge.

Better quotes. Several of the old ones were generic, and a few were about starting things, which has nothing to say to someone trying to stop. The list now leans on self-mastery over desire, plus new lines written for the moment you actually read that screen.

And a new Twelve Steps screen in Profile — the programme in plain English, with a note under each step on what it actually asks of you. The wording is the app's own summary, not SAA's official text, which they don't permit to be reprinted; there's a link to the real thing at the top.

## v1.104
- Fixes the block screen flashing where it shouldn't — at least one cause of it. When you open a Settings page, the app checks whether it's AppBlocker's own page before covering it, and I'd made that check guess "treat it as ours" whenever it couldn't read the screen. That ignored when the check runs: at the instant a page is opening, which is exactly when the screen usually can't be read yet. So any app's App info page could flash a cover depending on timing. It now waits instead of guessing.

That can't explain covers over unblocked apps or inside AppBlocker itself, so there's a second cause still unfound — and this release is how the app tells me about it. Bug reports now include why it blocked the last few times: which part of the app raised each block screen, whether AppBlocker's own screens were in front, and whether the app being blocked was really the one on screen. None of what was blocked is recorded — no app, no word, no website.

Reports also now carry your current settings: which block screen you use, whether blocking was actually running, permissions, and how many blocks today. All switches and numbers, never content.

Next time it flashes, tap Report a problem and say "flashed here" — the last fifteen blocks come with it.

## v1.103
- Bugs can now report themselves. The app already recorded every error it survived, but there was nowhere to send them — so the only way a problem reached me was you noticing and mentioning it. Errors and crashes now send themselves to a private tracker, and there's a Report a problem button in Profile for the ones you spot.

Never sent: your blocked words, the sites you visit, the apps you block, your name, your location. Error messages are dropped entirely rather than cleaned up, because that's exactly where a blocked word would get quoted back.

The Focus block screen can now show a quote — small and centred rather than the big hero line, since Focus has no room to spare. The quote's Side setting gained an Auto option, now the default, meaning "however this layout draws it".

And the off-switch guard from 1.102 no longer overreaches: it was blocking every app's App info page and the whole Accessibility section, so force-stopping a frozen app cost the full wait. It now only guards AppBlocker's own pages. Strict Mode still guards all of them.

## v1.102
- Blocking now guards its own off-switch. Before this, turning AppBlocker's accessibility service off in Settings took about five seconds and switched off every block in the app — apps, blocked words and websites all at once. Strict Mode guarded that page, but only while a session was running; the rest of the time nothing did. It is now covered whenever the guard is on, which it is by default.

You can still turn it off, but not quickly: Profile ▸ Guard the off-switch, type the paragraph, wait 2 hours with the guard still standing, then you have 15 minutes to do it. Cancel any time. Turning it back on is instant. Changing the phone's clock doesn't shorten the wait.

Also fixed: the backup detection for those Settings pages only ever worked in English, so on an Arabic phone it silently did nothing. It now understands Arabic too.

And the block screen quote can sit on the left, in the centre or on the right — Profile ▸ Block screen ▸ Pieces ▸ Quote.

## v1.101
- You can now arrange the block screen yourself. Show, hide, resize and reorder its pieces — the minutes counter, the quote, the "Blocked" label, the app — on top of the four looks from 1.100, with a live preview that is the real block screen rather than a picture of one. The four looks are untouched; they are starting points now. Editing is locked while Strict Mode is running.

Underneath, the first proper audit of the updater. It never checked that a finished download was actually an app — only its size, and only when the server stated one — so a café or hotel Wi-Fi login page could have been handed to the installer as if it were AppBlocker. Updating on a phone that had not yet been told to allow it used to dead-end silently; it now carries on by itself when you come back. The download popup has a Cancel button, the installer file is deleted once it is used, and a crash that would have hit any Android 7 phone is gone.

And a hole worth knowing about: Strict Mode locks every protective setting in the app except the update button, and installing an update used to end a running Strict session. So whenever a newer version existed, Strict was two taps from over. A session now survives the update and keeps blocking — and because it does, there is nothing to reactivate afterwards.

## v1.100
- The AI coach is much smarter. It uses the best model available, thinks properly before answering (replies take 10-30 seconds now), writes like a person instead of a form letter, remembers far more of your conversation, and remembers its own advice so it can actually follow it up. You can also design your own block screen: four layouts crossed with four colours, in Profile > Block screen. Underneath, seven rounds of bug hunting. The important one: setting your phone's clock backwards used to switch off the guard protecting the Accessibility page during Strict Mode - the page where AppBlocker can be turned off entirely. Also fixed: blocking could stop reacting to your rules permanently after a single error; the adult filter and browser detection could silently fail open; a daily-limit schedule could never block without usage access and never said so; in-app purchase screens could be missed entirely; and location schedules trusted your phone's position forever.

## v1.99
- Six problems found by going looking for them, none of them reported. The biggest: after every update blocking was completely off until you tapped Reactivate, and nothing else told you — Profile still said "Protection active" and no notification arrived. Also fixed: blocking could stop reacting to your rules permanently after a single error; two protections were skippable by winding the phone's clock forward (the adult pack's 24-hour wait and the 30-minute lockout after a blocked word); errors the app swallowed were recorded and never shown to anyone; a Wi-Fi schedule naming a specific network could never match without location access; and your history could be wiped around New Year.

## v1.98
- Pulling down your notification shade over a block screen used to take the block screen away - and closing it again counted the app as a brand-new attempt, adding another 3 minutes. A volume key press or a notification pop-up did the same, in both Blocking modes. The shade, volume dialog, notification pop-ups and your keyboard all become 'the thing in front' as far as Android is concerned, and the blocker read that as you having left the app. They don't replace the app though, they sit on top of it - so they're now recognised for what they are and the block screen stays put underneath. Plus three more, found by going looking rather than waiting: a blocked YouTube could have its block screen removed entirely, locking your phone while Shorts was covered skipped all the tidying up (so unlocking could show a leftover block screen), and the safety net that clears a stray block screen off your home screen could refuse to run. All three came from the app keeping its own note of whether Shorts was covered instead of just checking the screen - it now checks, so it can't go out of date.

## v1.97
- Fixes the last of the Allowlist flashing: turning Allowlist mode on could still put a block screen over AppBlocker's own screens, and you could still catch a flash in an app you'd allowed like WhatsApp. One cause behind both. Android tells the blocker 'this app's window changed', but apps send that in the background too - when a message arrives, or something reloads behind what you're actually looking at - and the blocker took every one of those as 'this is the app in front of you now'. In Allowlist mode everything is blockable, so a background app could get you a block screen over whatever you were really doing, and a background app you'd ALLOWED could make a legitimate block screen vanish, which the real app then brought straight back. The blocker now checks what's genuinely in front before acting. If it can't tell, it still blocks - an app can't dodge it by hiding - and if a real app switch just arrived a fraction early it re-checks a moment later, so blocking still happens immediately.

## v1.96
- Fixes the block screen flashing on your home screen and over AppBlocker's own screens after turning on Allowlist mode. This was our fault in 1.95: the new 'keep the block screen up until you've really left the app' behaviour had no way to tell you'd already reached your home screen, because the swipe-up Home gesture tells apps nothing and the block screen itself can look like the app in front. Not knowing was treated as 'still in the app', so the screen was held for a couple of seconds over your home screen every time you tapped 'Got it' - and in Allowlist mode you tap it constantly. It's now only held on when the app can actually be seen to still be in front. Also: AppBlocker's own screens can no longer be covered, your home screen and phone app can no longer be blocked in Allowlist mode, and the apps that must always keep working there are now protected against every kind of block, including a blocked-word lockout.

## v1.95
- Fixes being blocked twice for one open. Tapping 'Got it' now keeps the block screen up until your phone has really left the app, instead of taking it away and hoping the trip Home lands - so you never get a second block screen for a single open, and one open is counted once (your 'minutes reclaimed' moves by 3, not 6). Also fixes YouTube Shorts staying uncovered after you tapped 'Got it', a blocked word counting as two attempts, and a late message from an app you had just left throwing the block screen over your home screen.

## v1.94
- Fixes how the guide cards look: the thinker's name and the headline beside it no longer leave a big empty gap when the headline is too long for one line, and the big number on numbered rules now sits next to the rule's title instead of floating in the middle.

## v1.93
- Overnight schedules now follow the day you picked, timers and Strict sessions stay correct after a restart, and a Strict session started right after an update is no longer cancelled. Blocking is also harder to knock over: an unexpected error can't take it down any more, and if your phone kills it in the background the app now notices and tells you.

## v1.92
- Fixed the block screen flickering. When you open a blocked app, the block screen now stays put instead of flashing away and coming back. It sits solidly over the app and sends you to your home screen when you tap Got it.

## v1.91
- Quick Block now has an Allowlist mode: instead of choosing what to block, choose the few apps you want to keep — everything else is blocked while a Quick Block, Timer or Pomodoro is running, and your home screen, phone, keyboard and Settings always stay usable. The Quick Block editor got an AppBlock-style redesign, with a full-screen Blocking-mode chooser and a tidy summary that opens Apps (and Websites & words) on their own screens. The AI Coach now works for everyone with nothing to set up — no more pasting a Gemini API key. And the block screen no longer shows twice on tablets after you tap Got it.

## v1.90
- New Scenarios section in your Profile: short guides for the hard moments — relapse, can't focus, feeling lazy, can't sleep, the urge to scroll, and feeling overwhelmed — each opening with real quotes from thinkers like Marcus Aurelius, Seneca, Viktor Frankl and Sartre. The Dopamine detox guide stays where it was. You can also add a Quick Block button to your phone's pull-down Quick Settings panel to turn blocking on and off without opening the app.

## v1.89
- When you block a social app (Facebook, Instagram, TikTok, YouTube, and so on), the browser now blocks that app's actual website — but no longer blocks pages that just mention its name, and no longer locks your whole browser for 30 minutes over it.

## v1.88
- The block screen no longer flashes over your home screen after unlocking. When a word is blocked, the screen now shows you which word it was. And the plain word "porn" no longer blocks non-sexual apps (the fuller phrases still do).

## v1.87
- The Dopamine Detox guide's header is now compact — the tall empty blue box at the top is fixed.

## v1.86
- The Dopamine Detox guide is now a full rulebook: three truths from Buddhism, 25 clear rules for beating the scrolling and porn cravings, a craving SOS, and a fresh, cleaner design.

## v1.85
- New: a full Dopamine Detox guide on the Profile page — what scrolling does to your brain and a 7-day reset plan. Fixes: templates no longer add app-name words (like "youtube") to your blocked words, and the ones added before are cleaned up once; the turn-off typing challenge now works properly with the keyboard open; and the challenge uses longer words.

## v1.84
- Three fixes: the typing challenge for turning off the adult content pack now works properly (full-screen, keyboard can't hide it, capitals and extra spaces don't matter). Turning the pack off is also much harder now — after the typing challenge the pack keeps protecting you for 24 more hours before the switch actually works. And the block screen no longer flashes over your home screen or right after pressing "Got it".

## v1.83
- Word blocking is much stronger now: pressing "Got it" no longer lets you go back and keep reading — the app where the blocked word appeared locks completely for 30 minutes. Scanning is also much faster and now catches words while you scroll. After updating, turn the AppBlocker accessibility service off and on once in your phone's settings.

## v1.82
- Schedules can now be deleted right from the list (trash icon with a confirm - hidden during Strict Mode), and two labels no longer break mid-word on larger font sizes (the Active badge on templates and the Location schedule tile).

## v1.81
- The timer picker's Save button now keeps a guaranteed fixed distance from the bottom of the screen - no more depending on the phone reporting its gesture-bar height (some phones report zero, which defeated every measured fix).

## v1.80
- The timer picker's Save button now reads the navigation-bar height directly from Android's root window - the deepest possible source, immune to the popup-window and layout-accounting issues that defeated the earlier fixes.

## v1.79
- Fixed for real: the Save button in the timer picker (Strict Mode and Quick Block) now measures the navigation bar from the app's main window - the popup was reporting it as zero, which is why earlier fixes didn't stick. Also: Instructions topic pages got a cleaner layout with titled point cards instead of plain text.

## v1.78
- Smoother settings: Instructions topics now open as their own full page (easier to read than the old expanding cards), and the app-icon chooser is a clean full-page grid instead of the cramped popup.

## v1.77
- New: Profile > Instructions - a built-in guide explaining every feature in detail, in thirteen expandable topics: protection setup, Quick Block, templates, all five schedule types, Strict Mode, blocked words and websites, the block screen, YouTube Shorts, the full Insights tab, goals/mood/AI Coach, PIN lock, updates, and personalization.

## v1.76
- The block screen now shows the app icon you actually picked in the icon switcher (it used to show the default logo), and its quotes got a quality pass - cliches cut, misattributions fixed, and stronger lines from William James, Mary Oliver, Seneca, Pascal and James Clear added.

## v1.75
- Fixed: one blocked attempt was being counted (and re-shown) many times - a single block now records exactly one entry, the quote stays put while the block screen is up, and tapping Got it no longer re-triggers the same block on the way home.

## v1.74
- Smarter, more precise blocking: no more false blocks on the home screen; the block screen now explains WHY (schedule name, daily limit, Quick Block, Strict Mode, or the matched word); blocked words match the site you're on in Chrome instead of any page that mentions them; blocked apps get covered faster; and blocking YouTube or a social app now covers its website and short links too (youtube.com, youtu.be, t.co, redd.it, fb.watch...).

## v1.73
- Fixed: the Save button in the Strict Mode timer picker (and the schedule, template and Quick Block editors) sat too low, inside the gesture-navigation area - it now sits clearly above it.

## v1.72
- Polish for Android 15 phones: the AI Coach chat, What's new page and PIN lock screen no longer draw behind the status bar, and the PIN screen's Unlock button stays above the keyboard.

## v1.71
- Fixed: on phones with larger text or display size, the setup wizard could hide its Continue button below the screen with no way forward - steps now scroll and the button is always visible, and the wizard no longer draws behind the status bar on Android 15.

## v1.70
- Fewer false adult-word blocks: only real porn vocabulary blocks now - everyday words (adult content, queen of spades, cream pie...) no longer trigger it. And the AI Coach now knows the time of day, so no more 'goal hit!' at 9am or praising your night's sleep as phone-free time.

## v1.69
- This update ends your running Strict Mode session - the 1.67 to 1.68 hop could not (1.67 was too old to leave the note 1.68 needed), this one can. Ending the session is also retried until it truly lands, so Android cutting the first attempt short can never leave Strict stuck again.

## v1.68
- Calm updates: after every update, blocking pauses until you tap Reactivate - and updating now ends a running Strict Mode session (a new version is a clean slate). Fixed a sneaky bug where a finished Strict session could switch itself back ON after a phone restart with a briefly-wrong clock. Insights reordered: AI Coach up top, Focus/Distractions/Mood at the bottom.

## v1.67
- App lists are now organized into 12 categories with one-tap whole-category blocking, and Gemini automatically categorizes every app on YOUR phone. The AI Coach got a big upgrade: a newer faster Gemini model, much richer knowledge of your day (busiest hour, temptations, phone-free stretches, mood check-ins), and tips that refresh every hour.

## v1.66
- The app icon's shield is now smaller so it fits beautifully in the round icon shape, and you can pick your favourite icon in Profile > Appearance > App icon - six AI-designed choices: Halo glow, Violet night, Pure black, Daylight, Bold silhouette, and Shield & lock.

## v1.65
- A beautiful new block screen - giant motivational quotes, a minutes-reclaimed-today counter, calmer poster design. Brand-new AI-designed app icon (glowing hourglass shield). Adult content pack now has a much harder off-switch.

## v1.64
- Adult content pack: hundreds of English + Arabic pornographic/fetish words blocked out of the box - whole-word matching, Arabic normalization + glued-form coverage, toggle on Blocked words screen, Strict-locked

## v1.63
- Light mode + a much richer Insights (Balance, Peak time, Focus, Distractions, Mood check-in, Trend rankings), nicer dark background, and a Strict-Mode fix

## v1.62
- Blocked words now work in every app + a tougher Strict Mode (blocks the accessibility/uninstall escape hatches)

## v1.61
- Beautiful redesigned protection alert: a bold branded banner (shield + 'PROTECTION OFF') instead of a wall of text.

## v1.60
- The protection alert now shows every time you open the app while accessibility is off (no longer silenced for hours), plus a new 'Send a test alert' button in Setup & permissions so you can check notifications reach your phone.

## v1.59
- Protection-off alert now fires no matter which screen you open the app to (was only checking on some tabs), and the reminder cooldown no longer gets used up if notifications are turned off.

## v1.58
- Notifies you if the blocking service gets silently turned off, with a one-tap fix to turn it back on.

## v1.57
- Editing a template now opens the same clean full-screen editor as Quick Block, with the app list hidden by default (tap Apps to expand, with search) and the extra options as proper labelled switches.

## v1.56
- Templates now switch on Quick Block's extra options too (block in-app purchases, unsupported browsers, and more) - each template has smart defaults, and the pencil lets you choose exactly which options it turns on. Applying a template only ever turns options on, never off.

## v1.55
- Blocked words now have their own screen (on the Blocking tab and in Profile) - add and remove words instantly. And you can now block words inside apps you choose, like YouTube or TikTok, not just browsers. Apps are opt-in, so Messages and Notes are never affected.

## v1.54
- Fixed the New schedule tiles (Usage limit, Launch count) cutting off their labels on phones with a larger font size - they now grow to fit the text.

## v1.53
- New: the welcome tour now introduces your AI Coach right up front. Cleaner app icon (just the shield). Under the hood: a clear consent screen before enabling Accessibility, a public privacy policy, fewer permissions requested, and Android 15 support - groundwork for a Play Store release.

## v1.52
- AI Coach upgrade: the coach now remembers you (personal facts saved on device, visible via the person icon in chat), asks natural get-to-know-you questions, leads with your wins in a more motivating voice with emojis, renders step-by-step plans as numbered lists, and daily tips refresh every 3 hours instead of once a day.

## v1.51
- Fewer numbers, more meaning: the Focus Score, XP levels and achievements are retired - they added noise, not motivation. Goals stay front and center: live progress bars against your real usage, 7-day hit/miss dots, per-goal streaks, one-tap enforcement, and your coach tracking every target with you.

## v1.50
- Goals that actually mean something: measurable daily targets the app tracks itself (screen time, one app, or unlocks), with live progress bars, 7-day hit/miss dots and per-goal streaks on a new Goals card in Insights. Hitting a goal pays XP and unlocks achievements, one tap turns a goal into a real Usage-limit schedule, and the coach sets and follows structured goals with your live numbers. Your old text goal converts automatically.

## v1.49
- Focus Score: your discipline, gamified. A live 0-100 score at the top of Insights measured against your own habits, XP banked from every finished day, 7 levels from Starter to Legend, streaks for good days, and 17 achievements with rewards - from your first block to a 30-day streak. Your coach celebrates every milestone with you.

## v1.48
- The coach's answers got a face-lift: section headings in bold, lists with the app's gradient bullet dots, and key numbers and app names highlighted - weekly reports finally look like real reports instead of a wall of text.

## v1.47
- The coach levels up: ask for a proper weekly report (day-by-day breakdown of your week), have him set a specific weekly goal with a detailed plan he tracks, and tap suggestion chips above the message box to chat without typing - starters when you open, his own follow-ups after every reply.

## v1.46
- Chat with your AI Coach: a full conversation screen in Insights - he knows your data, the app's features and your setup, and you can set long-term goals together that he tracks in daily tips. Plus: the 'Update available' popup now shows only once per app open, and Profile has a new 'What's new' page with the full detailed history of every version.

## v1.45
- NEW: AI Coach in Insights - Gemini writes you 2-3 daily tips from your real usage data (paste your free Gemini API key once in the app); plus brighter, easier-to-read row titles across Insights

## v1.44
- Insights page redesigned: gradient hero with key stats, comparison bars on every app list, colored week-over-week trends, glowing cards with section icons, animated charts

## v1.43
- Blocks now apply mid-use (limits/schedules catch you inside the app), disabled location schedules stop draining battery, tablet-friendly New-schedule tiles, more professional Profile page

## v1.42
- Insights loads lighter (reuses cached app icons), less background work while using other apps, and Profile's Prevent-uninstall now switches off properly

## v1.41
- Faster Insights (stats cached per day, refreshes every time you open the tab) and snappier blocking checks

## v1.40
- Profile now shows your name with an avatar and a rename option. YouTube Shorts blocking now starts and stops with Quick Block. You can now choose which of your apps each template blocks (edit pencil on each template card).

## v1.39
- Block YouTube Shorts is now shown as a nested 'Shorts (BETA)' sub-row right under YouTube in the app list (with its own checkbox), instead of a separate Extra-options toggle.

## v1.38
- New option in Quick Block extra options: Block YouTube Shorts. Blocks only the Shorts feed/player in the YouTube app (and youtube.com/shorts in browsers) while the rest of YouTube keeps working.

## v1.37
- Redesigned the Profile page: a gradient header with the app shield, version and a live 'Protection active / Action needed' status; iconed rows with On/Off status badges (PIN, Prevent uninstall); a Share AppBlocker option; and a cleaner layout.

## v1.36
- Insights: new Trend tab with a 30-day chart, 30-day average and this-week-vs-last-week; a Patterns card (weekday vs weekend); a 'Trending this week' list showing how each app changed vs last week; and phone unlocks per day in the Summary.

## v1.35
- Insights: new Summary card with daily average (7 days), busiest day, screen time compared to yesterday (up/down %), and a Light/Moderate/Heavy usage rating for today.

## v1.34
- Insights graph is now interactive: tap or scrub a bar to read its exact value (e.g. '7 PM - 24m'), the busiest bar is highlighted as the peak by default, and the Day/Week charts have clearer time labels (Week now shows the real weekdays).

## v1.33
- Insights: tap any app to see its screen time, opens and block attempts together in a detail panel; the Most opened apps header now shows total app opens today.

## v1.32
- Insights: added a 'Most opened apps' section showing how many times you opened each app today, and the 'Most used apps' rows now show opens alongside screen time.

## v1.31
- Added 'Prevent uninstall (Device admin)' to the Setup and permissions list. Also fixed a bug where the device-admin activation screen self-closed (it was launched as a new task), so Prevent uninstall now actually activates from here, Profile and Strict Mode.

## v1.30
- Blocking a social media app now automatically blocks its website too: while Quick Block is on, a blocked social app's site (e.g. instagram.com when Instagram is blocked) is blocked in browsers. Stays in sync - pausing Quick Block relieves it too.

## v1.29
- Hypothetical apps: now social-media only (removed games, streaming, messaging) and each app shows a brand-coloured initial badge instead of a generic icon.

## v1.28
- Renamed the pre-block popular-apps section to 'Hypothetical apps' (its own list inside Quick Block, hidden/collapsed by default, separate from your installed apps).

## v1.27
- Added Grok to the 'Block before you install' popular-apps list.

## v1.26
- New 'Block before you install' list in Quick Block: pre-block popular apps (TikTok, Instagram, Snapchat, etc.) even if they aren't installed yet - they're blocked the moment you install and open them.

## v1.25
- Usage limit and Launch count are now clean editable fields instead of preset chips: Usage limit has hours + minutes steppers, Launch count has an opens stepper. Type any value or use the minus/plus buttons.

## v1.24
- Location schedules: save a captured spot under a name (e.g. 'UK') and reuse it from a Saved places list, instead of re-capturing every time. Long-press a saved place to delete it.

## v1.23
- Usage limit and Launch count now have an 'Other...' option to enter any custom number (e.g. a 45-minute daily limit or block after 7 opens), not just the presets.

## v1.22
- Fixed Location blocking: it now guides you to grant 'Allow all the time' location (required since blocking runs in the background) and reliably reads your current location, so apps are blocked inside the chosen area.

## v1.21
- Fixed schedule preset buttons (usage limit / launch count) so all options stay fully visible and wrap neatly instead of getting cut off or split across lines.

## v1.20
- The Create schedule button now stays fixed at the bottom of the screen while you scroll the app list.

## v1.19
- Schedule times now read 9:00 AM / 5:00 PM (12-hour), and limits show 30 min / 1 hr / 2 hr and '10 opens' instead of raw numbers.

## v1.18
- Faster app lists, and apps are now ordered by what's most worth blocking (most-distracting + most-used first) instead of alphabetically.

## v1.17
- App and Websites lists in the editors can now be collapsed and expanded by tapping their header.

## v1.16
- The version number now always shows in Profile > About, even after checking for updates.

## v1.15
- Automatic 'Update available' prompt on launch with one-tap Update now; easier install via a permanent download link and QR code.

## v1.14 — Internal cleanup
- Split the 740-line home screen into focused files (Quick Block, schedules, templates, banners).
  Refactor only — no user-facing change.

## v1.13 — Onboarding
- New first-run setup wizard: walks through the essential permissions (accessibility, overlay) one
  step at a time with a progress indicator, then the recommended optional ones.
- Setup is now only marked "done" once you finish or skip the wizard, so quitting mid-setup brings
  it back next launch instead of silently dropping you into a half-configured app.

## v1.12 — Housekeeping & docs
- Disabled cloud/`adb` backup (`allowBackup=false`) so the PIN hash and block rules can't be
  restored onto another device.
- Added this CHANGELOG and a documented release process in the README; refreshed the README to
  match the current feature set.

## v1.11 — Engineering health
- Enabled R8 + resource shrinking for release (APK ~15 MB → ~1.2 MB) with keep-rules for the
  accessibility service, receivers, and Room.
- Added the first unit tests: version comparison, the Strict/Timer clock logic, and the schedule
  time-window midnight wrap.
- Batched the Quick Block save into a single DB transaction.
- Hardened the updater: internal-storage fallback, partial-download cleanup, truncation check, retry.

## v1.10 — UX smoothness
- Animated bottom-nav tab switches and editor overlays; each tab now keeps its state across switches.
- Toast feedback when a Timer/Pomodoro starts; haptic tick on the duration wheel.
- Persist the Insights sub-tab; refresh Profile PIN state on resume; accessibility labels.

## v1.9 — Watcher reliability
- Fixed a location-listener leak (battery/privacy) on service shutdown.
- Refresh the browser list when apps are installed/removed so "block unsupported browsers" can't be
  bypassed by installing a new browser.
- Moved the web-content scan off the main thread to reduce jank while browsing.

## v1.8 — Strict Mode integrity
- Strict Mode / Timer / Pomodoro now anchor to the monotonic clock, so changing the device clock
  can no longer end an "un-stoppable" session early (wall-clock fallback after reboot).
- Replaced destructive DB migration with explicit migrations + schema export, so app updates no
  longer risk wiping all rules/schedules/PIN.

## v1.7 — In-app updater
- Check GitHub for the latest release, download and install it from within the app, with an
  "Update available" banner.

## v1.6 — Fixes
- Template cards no longer clip the time line at large font scales.

## v1.5 — Web filtering scope
- Website/keyword filtering only applies inside browsers; fixed a wrapping navigation label.

## v1.4 — More blocking
- Auto-block newly installed apps; block in-app purchases.

## v1.3 — Strict Mode controls
- Allow strengthening blocks during Strict Mode with a confirmation; wire up "block unsupported
  browsers".

## v1.2 — Strict Mode fixes
- Fixed a Strict Mode trap, template clipping, and the Strict timer format.

## v1.1 — Pomodoro & pickers
- AppBlock-style wheel duration picker; restyled Pomodoro.

## v1.0 — Initial release
- Block apps via an AccessibilityService with an instant block overlay.
- Strict/Focus sessions, daily time limits, launch-count/usage/Wi-Fi/location schedules.
- Website/keyword + adult-content filtering, one-tap category templates.
- PIN lock and Device Admin uninstall protection; signed release build.
