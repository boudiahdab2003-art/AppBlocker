# AppBlocker — project memory

Personal Android app blocker (Kotlin, Jetpack Compose, accessibility-service
enforcement). Owner is non-technical; explain things in plain language.

## Workflow (established)

- **Local builds in cloud sessions depend on the environment's network.** On 23 Dec 2026 it was open and
  they worked: SDK command-line tools from `dl.google.com`, `platforms;android-35`, `build-tools;34.0.0`,
  Gradle 8.9 from `services.gradle.org`, all in the scratch folder (never in the repo). If Maven Central
  answers 429, put its Google mirror first in an init script. The whole unit suite then takes seconds.
  There is still no emulator there, but **screens can be looked at**: in a scratch copy with Robolectric 4.14.1
  (`isIncludeAndroidResources`, native graphics, `view.draw(Canvas(bitmap))`; `captureToImage` hangs) most rendering
  tests run in seconds and any page can be saved as a picture, in Arabic too. That is how the Arabic
  bugs of 1.213 were found, which no test knew of. Look at a new page before a release. A pass in that copy is not a
  pass on a phone: a swipe that worked there failed on the simulated phones, for a real reason (invariant 147). When Google's Maven is blocked, compile-verify by pushing: the
  **"Build check"** GitHub Actions workflow runs the unit tests, builds the debug app and compiles the
  rendering tests on every push.
- On the owner's PC local builds DO work: `JAVA_HOME=C:\Program Files\Android\Android Studio\jbr`
  with the bundled Gradle (`_tools\gradle\gradle-8.9\bin\gradle.bat -p . :app:assembleGithubDebug
  :app:testGithubDebugUnitTest`) — there is no gradle wrapper, and the `github`/`play` flavors
  make bare `assembleDebug` ambiguous. Test on the `appblocker_test` emulator.
- **Rendering tests** live in `app/src/androidTest` and run on a device:
  `gradle -p . :app:connectedGithubDebugAndroidTest` (needs the `appblocker_test` emulator
  running). They exist for the bugs a JVM test structurally cannot have — a button under
  the keyboard, a label clipped at a large system font, a block screen whose "Got it" has
  been pushed off the bottom. Those only appear once something has been *measured*.
  **Add one whenever a fix is a layout fix**; the five releases it took to make the typed
  gate usable are what this layer is for. In CI they run on `master`, on demand, and as
  the gate in front of every release: split over four simulated phones, without Gradle
  (`screens.yml`, `.github/scripts/run_screens.py`).
- **Database migrations are tested now**, not reasoned about: `MigrationTest` (androidTest) takes a
  real v10 database with a blocked app and a blocked word in it up to v11 and validates the result
  against the exported schema. Room validates the **parsed** schema, not the SQL text — columns,
  types, nullability, primary-key columns — so an equivalent spelling passes and a missing column
  fails; both were run to find that out rather than assumed. Getting a migration wrong does not
  crash into a report: Room refuses to open the database, and the app that will not open is the one
  holding every block plus a journal with no copy anywhere else.
- **Profile ▸ Recovery** is the one part of the app that is about the person rather than the phone:
  a clean counter (`data/CleanStreak.kt`, prefs) and a per-day journal (`journal_entries`, Room).
  Two rules live on it. **The journal never leaves the phone** — not to the coach, not in a bug report,
  not in the profile report. The coach alone is told the count (days clean, longest run, relapse times),
  by his own pick (invariant 114). And **the day of a reset must not read as a scoreboard**
  (`CleanCounterTest.theDayOfAResetDoesNotShowTheRecord` pins that). Neither is locked by Strict
  Mode: an honest record is not a weakening.
- **Releases are cloud-published**, in two steps since 23 Dec 2026, so that nothing slow is left for the
  moment he asks (it was 11–17 minutes, on a commit that had already been tested):
  1. **When the work is finished, before asking him:** start the **"Publish release"** workflow
     (`publish.yml`) on the **session branch**. On any branch but `master` that is a *rehearsal*, about six
     minutes: the rendering tests on four simulated phones, and beside them the unit tests and the signed APK
     (key in repo secrets), which it keeps for 30 days. It cannot publish: tag, release and version bump are
     locked to `master`. Every push to the branch is a new commit, so rehearse last.
  2. **When he says "publish":** fast-forward `master` to that **same commit** (`git push origin
     HEAD:master`; a merge commit is a new commit and goes through everything again) and start the same
     workflow on `master` with a plain-language release note. It takes over what the rehearsal proved
     (`.github/scripts/already_done.py`), checks the key's fingerprint and the version once more, updates
     CHANGELOG.md, tags, and publishes the GitHub release the in-app updater reads: about a minute. If the
     rehearsal is still running, let it finish first. There is no need to wait for master's own Build check.
  Without a rehearsal the release does all of it itself, about six minutes. Either way nothing goes out unless
  every phone and the unit tests passed on that exact commit. **Only publish when the owner says "publish".**
  **The fast lane, when he says "fast"** (his choice, 26 Dec 2026): no rehearsal, `master` straight away, and the
  workflow started with `fast` = `true`. `fast_lane.py` then leaves out the simulated phones, if nothing they measure has
  changed since they last passed; that saves about two minutes of six. It decides, not you: a screen, a text in `res`, a
  word list or anything it does not know gets the phones as always. Unit tests and the release key are never left out.
  The Build check on `master` still puts the commit on the phones: look at it afterwards, and tell him if one says no.
  `test_release_gate.py` pins all this on every push (what counts as proof, the locks, the order of the
  steps); change it on purpose, never to get green.
- CHANGELOG.md entries are written by the publish workflow — don't hand-edit
  version sections. **`data/Changelog.kt` is different**: it is the in-app "What's new" list,
  hand-written, and `ChangelogTest` fails the publish if the version being released has no
  entry, or if an entry is long: five points, 90 words. **Only what somebody using the app notices, in plain
  words**; causes and history go into the invariants. The release note is short for the same reason: the update
  popup shows it (one sentence, then lines starting with "- "). Write it for the *next* version — and if a
  release goes out mid-session, the entry you were editing is now history: start a new one rather than editing a
  shipped version's text.
- Develop on the session branch, merge to `master` after the Build check is green.
- **This repository is public, and `docs/` is also a website.** `docs/_config.yml` publishes the privacy policy
  (the app and the store link to it) and nothing else; keep it that way. The files themselves can still be read in
  the repository, so **write nothing personal about the owner** in notes, comments, tests, commits or release texts:
  no dates or details from his life, no quotes, no full name. Say what the code must do and why.
- **Direct `curl` to `api.github.com` does not work in cloud sessions** — the proxy returns a
  "GitHub access is not enabled" JSON body with HTTP 200-ish framing, which a shell watcher
  happily reads as "not finished yet" and waits forever. Use the GitHub MCP tools
  (`actions_list`, `actions_get`, `list_issues`, …) for every GitHub read. Their run listings are
  large; save the tool result and parse it with `python3 -c` rather than reading it whole.

## "Check my report" — the owner reports bugs from inside the app

In-app bug reports become **GitHub issues in the private `boudiahdab2003-art/appblocker-reports`
repo** — *not* this one. It is not attached to a session by default: call `add_repo` for it (no
clone needed; the reports are issues, not code), then `list_issues`. `docs/SERVER.md` still
describes the VM side as "pending"; it is not — reports have been arriving since #1.

Read a report with `BlockLog`'s format in front of you (`data/BlockLog.kt`). Each line says which
layer raised a cover (`why=`), what was really on screen (`window=match/other/blind/n-a`), whether
it covered our own UI, and whether it counted. The entries *after* the complaint are usually the
owner going to Settings to investigate — read the log backwards and find the block he means.

Three shapes of issue arrive there now, answering different questions. A **fault** is a crash or a
swallowed error. A **profile** (`profile OK` / `PROFILE: something is wrong here`) is this phone
confirming or denying what the app assumed about its brand. An **outage** (`STOPPED for N min`) is
blocking having stopped and come back, filed automatically when it *ends* — because that failure
cannot produce a fault: nothing throws when Android stops delivering events. Read one against
`data/OutageLog.kt`. **`outageDeaf` is the field to read first** — `false` means the process was
killed and never rebound, `true` means it was alive the whole time and stopped being delivered to;
different causes, different fixes. `outagePreceded` tests the standing hypothesis that the owner's
own frequent self-updates are what kill it. ⚠️ **Second Space visits are NOT the cause** — he ruled
that out on 28 Aug 2026 (invariant 31), and since v1.166 a visit is not filed at all (invariant 79).

**What the stoppages are, proven on his phone on 22 Sep 2026 (invariant 82):** HyperOS kills the
bound watcher (`low-memory`, `signaled sig-9`, `OneKeyClean` — read `killedBy=` and the `EXITED`
lines) and **never restarts it**; switching the Accessibility entry off and on brings it back within a
second. From v1.169 `SelfToggle` does that itself, silently, noticed by the `WatcherDeadMan` alarm
(two minutes, pushed once a minute by the heartbeat: v1.171's seconds-while-the-screen-is-on,
invariant 85, was taken back out for battery at his request — invariant 88) —
but only with `WRITE_SECURE_SETTINGS`, granted over adb once per space (`adb shell pm grant
com.appblocker android.permission.WRITE_SECURE_SETTINGS`, and again with `--user 10`). Reports carry
`toggleGranted` and `selfToggle` (attempts/helped/noRebind/failed): **`toggleGranted false` means
the grant is missing** (an uninstall loses it) and every kill waits for his hand again. The reinstall
and reopen repairs are gone at his request and must not come back without his word.
From v1.175 a stoppage the repair ended in under 10 min is **not filed as its own issue** (invariant
90, his choice). It is still in the log, the totals and every weekly report's stoppage list, so read
the weekly for the routine ones. Close reports once read.

**Read `notifAccess` next to every long `SWITCHED-OFF`** (invariant 105, 9 Nov 2026): the notification
listener is the only thing Android restarts after a force stop, and every gap of hours on his phones
happened with it `false`. It is a per-space switch he has to turn on by hand; from v1.190 the app
warns while it is off. A long gap with `notifAccess true` would be new and worth a USB look.

**`autostart` (on/off/unknown) sits beside it** (invariant 109, 10 Nov 2026): Xiaomi's Autostart
app-op, the other half of the restart path. From v1.191 either switch off puts up a standing
notification that floats every hour. `unknown` on a Xiaomi means HyperOS refused the read — then the
Autostart half of the warning is silent; say so rather than trusting it.

On the owner's PC `gh` works directly: `gh issue list -R boudiahdab2003-art/appblocker-reports`.

From v1.177 a **`STILL STOPPED for N min`** issue arrives **while** a stoppage lasts (the repair has
not ended it, 30 min + 10 min of use — invariant 91), not only after. **The after-update pause is
gone** from v1.177 (invariant 92, his choice): updates no longer switch blocking off until
Reactivate, and a pause left by an older build lifts itself on start. So a **`STILL PAUSED`** issue
or a **`PAUSED`** line (`data/PauseLog.kt`) should not appear on 1.177+ (one line at the first start, closing a pause an older build left, is the lift working); if more do, a flag
survived the lift — that is a bug, not his forgetting to tap. Do not bring the pause back without
his word.

From v1.177 (invariant 93) titles say **`· main space` / `· Second Space`**, bodies open with when the
phone *wrote* the report (the issue date is when it arrived), stoppage lines read `Thu 15 Oct 18:41`,
and outage/ongoing reports carry **`…BlockedMin`** — minutes in apps on his block list during the gap,
the real cost. Reports now go out from the background checks, not only on app open.

From v1.163 the stoppage list also carries **`SWITCHED-OFF` lines** (`data/SwitchOffLog.kt`,
invariant 70): the switch itself read OFF, which the app used to file as his choice and time not
at all. They are never in the outage totals. Read `how=` first — `settings-open` looks like his
hand; `screen-off`, `elsewhere` and `not-running` (off across a restart) are not the toggle — and
`guard=true` means the accessibility page was being bounced at the time.

**`recents` and `unlockCovers`** (v1.202, invariants 125-126): `recents` = `N seen N hid N odd` — Recents visits
recognised on HyperOS, visits in which a card's picture was covered, visits in which a blocked app's name had no card
shape around it (that picture showed). **`none yet` after days of use means the marker
(`com.miui.home:id/clearAnimView`) is wrong on his phone** and the Recents cover has never run; `odd` that keeps
growing on 1.212+ means `RecentsScreen` does not fit his launcher, and `recentsShape` beside it says how (older totals
include cards cut off by the edge of the screen, covered since). Ask whether Xiaomi's **Blur app previews** is on
(Settings ▸ Home screen ▸ Arrange items in Recents) before reading much into either — it is the primary fix, ours is
the backstop. `unlockCovers` counts blocks the look right after an unlock put back (a blocked app still open when the
screen went off). The gap after a **return from Second Space** is Android binding the watcher late; no field closes
it, don't promise one.

**`adultPack` and `adultList`** (the second from v1.212, invariant 146) are two switches, per space: the word
pack, and the site list with its 140,000 names. `adultList false` means those sites are open in that space.

**Then send him to Profile ▸ "What the blocker sees"** (`ui/DiagnosticsScreen.kt`). It is the first
tool for any "it blocked X" / "it didn't block Y" report: it names this phone's brand, the uninstall
screen, whether the keep-alive deep link resolves, which apps count as browsers, and — separately —
which of those have *actually been read* versus merely *assumed* readable. One screenshot of it
answers most of what would otherwise be a guess.

## Phones nobody here owns — the device probe and the profile report

The app claims to support Samsung, Huawei, Oppo/OnePlus and Vivo, and **every one of those claims
was reasoned rather than measured** (`PhoneReport.kt` says so itself). Two things now answer that
without owning the hardware, and they share one implementation in **`data/DeviceProfile.kt`** —
the diagnostics screen, the probe and the reporter must never be able to disagree about a phone.

- **`DeviceProbeTest`** (androidTest) — point it at any device and the guesses that are wrong *for
  that device* fail with the one-line fix in the message. Three can fail: an uninstall screen
  `GuardPackages.INSTALLERS` does not watch, a keep-alive deep link that resolves nowhere, and an
  OEM package installed but invisible to our `<queries>`. That last one compares the **shell's**
  package list against the **app's**, which is the only way to tell "not installed" from "filtered
  out" — a JVM test structurally cannot. Most of it skips on the release-gate emulator by design.
- **`BugReportSender.reportDeviceProfile`** — called from `MainActivity.onResume`, sent **once per
  phone per build, and sent even when every answer is right.** A phone we got wrong does not crash;
  it quietly stops protecting. Filing the healthy ones too is what makes silence meaningful, and
  the issue title says `profile OK` or `PROFILE: something is wrong here` so the list stays
  scannable. Deduped by the queue's own key — no extra bookkeeping.
- The profile context keys have their **own longer cap** (`PROFILE_CONTEXT_KEYS`, 240 chars): the
  general 24-char cap exists to catch values long *because something unintended got in*, and it
  would shred `com.sec.android.app.sbrowser`. Safe only because every profile value is built from
  our own constants. Do not fold them back into `ALLOWED_CONTEXT_KEYS`.
- **`docs/REMOTE_TEST_LAB.md`** is the run sheet for actually getting onto that hardware, and
  **`tools/lab_apk.sh`** (builds a Samsung-installable APK) and **`tools/rtl.sh`** (drives the
  session; `prove <browser>` is the whole address-bar measurement) are its hands —
  Samsung Remote Test Lab, a ~20-minute clock on a device that is wiped afterwards. It holds
  the three traps that silently disarm blocking on a freshly flashed phone (the after-update
  pause, `pm clear` pruning the accessibility setting, and `am force-stop` rebinding the
  service so it reopens the database before a seed is written over it), and what actually
  proves a block — `BlockLog`, never `mCurrentFocus`.
- Results accumulate in **`docs/DEVICE_MATRIX.md`**. Keep it updated; a "claim unproven" row is
  not a passing row.

## "Play version" — selling this on Google Play

When the owner says **"play version"**, he means the whole effort of turning this
personal, single-user app into a paid product on the Google Play Store. The full
step-by-step plan (non-technical, phase by phase) lives in
**docs/PLAY_VERSION_PLAN.md** — read it first before doing any play-version work,
and keep its "Where we are right now" section updated as we progress. The `play`
build flavor already exists (no self-update, no location schedules) as the
Play-safe starting point.

## "Bug hunt" — go looking for blocking bugs

When the owner says **"bug hunt"** (or asks to look for bugs/errors), he means: audit the
blocking watcher for bugs *before* he hits them, rather than fixing only what he reports.
Read **docs/BLOCKING_INVARIANTS.md** first — it holds the invariants the code depends on, the
two mistake-shapes every past bug reduced to, the grep-by-kind audit method that works, which
areas have already been swept, and which are still untouched. Keep its "Swept so far" /
"Not yet swept" sections updated.

**Some of the invariants now check themselves.** `app/src/test/java/com/appblocker/CodeShapeTest.kt`
reads the shipped `.kt` sources and fails the build when a known bug *shape* comes back — a runnable
re-posting itself inside its own guard, an update-pause flag written on its own, wall-clock
subtraction in `ServiceHealth`, a raw `realBrowserPackages` read. It exists because the 29 Aug 2026
sweep found four bugs whose rule was already written down and had simply never been grepped for.
**Do not widen a failing check to make it pass** — allow-list the genuinely correct case with the
reason, the way the existing entries do. And when a hunt finds a shape rather than a one-off, ask
whether it belongs here instead of in another paragraph.

Two things that make this worth doing: the watcher has **no test coverage** and can't have any
as written, and **under-blocking is invisible to the owner** — he notices a block screen that
shouldn't be there, never one that failed to appear. Assume his bug reports under-represent
the real count. Batch what you find into **one** release.

## Spare server

A free-tier GCP VM (e2-micro, Debian 12, us-east1-b) is available for future
server-side features — details, standing instructions (wipe the old Hermes
Telegram bot on first use) and ranked use-case plans live in **docs/SERVER.md**.

## Device quirks worth remembering

- Main test phone: HyperOS (Xiaomi 25080RABDG), Android 16 (SDK 36) as its Oct 2026 reports show,
  gesture navigation, with Second Space (user 10). Also a 24091RPADG (Android 16) and an older
  M2007J3SG (Android 12) — see `docs/DEVICE_MATRIX.md`.
- **The app is no longer written for that phone alone.** Per-brand setup advice (Samsung, Xiaomi,
  Huawei, Oppo/OnePlus, Vivo, plus a generic fallback) lives in `data/DeviceVendor.kt`; the
  guard's OEM package lists live in `service/GuardPackages.kt`. Both are unit-tested. Before
  hardcoding anything about a phone, check whether it belongs in one of those two files — and
  read invariant 15 in `docs/BLOCKING_INVARIANTS.md` first.
- **Locks** (v1.179, invariant 95, `data/ItemLocks.kt`): one blocked app or word locked for N days,
  Strict for that item only — kept on every write, blocked through any Quick Block pause or Allowlist
  mode, lengthened never shortened. A new writer of blocked words/apps must run `ItemLocks.keepLocked`.
- **Instagram, Grok and Mi Browser are blocked for good, no switch** (invariants 112, 128 and 131,
  `service/InstagramBan.kt`, `service/GrokBan.kt`, `service/MiBrowserBan.kt`): asked first in `decideBlock`
  (Instagram and Grok in `checkUrl` too; Mi Browser is the app only). A new layer that lists or suggests
  apps must leave all three out. The Grok tab inside the X app is X's screen and is not covered.
- **The big site list cannot be read, on purpose** (invariant 136, `service/AdultHostList.kt`,
  `tools/build_adult_hosts.py`): about 140,000 sex and prostitution sites as hashes, because this repo is
  public and nobody is to be handed the names. Add, check and remove through the script; never list names in a
  file, a commit or a reply. German and other words that are news or insults on a page go in
  `adult_search_words.txt`, which reads searches only.
- **Before an Arabic word goes into the word pack** (invariant 152): look up what else it means, in everyday speech too. The
  forms with "and", "with" or "the" written onto them are entries of their own, never a rule in the code. A line with `!` in
  front is a pair that is ordinary together. The browser extension reads the same file.
- **"I'm struggling" — the one-tap lock** (invariant 132, `data/PanicLock.kt`, `ui/PanicButton.kt`): top of
  the Blocking tab; locks every social app except WhatsApp (and the other messengers), plus YouTube, until
  06:00 (≥ 3 h) through `ItemLocks`, so nothing lifts it early. No confirmation and no app-list load, by his
  request. Not the AI apps or browsers — his pick. Do not add a confirm step without his word.
- **Time check-ins** (invariant 134, `data/SocialNudge.kt`, `service/SocialNudgeBanner.kt`): after 15 min in
  one go on the "I'm struggling" apps, an untouchable card slides in at the top, then every 10 min. Warns,
  never blocks, so it is outside Strict (like black & white). It must come down before every cover (it stacks above it).
- **Social media, dating and AI apps are never skippable** (invariant 129,
  `WordSkip.NEVER`/`mustBeChecked`): they are always read for words, whatever "Skip these apps" says,
  Claude included since 23 Dec 2026 (invariant 137; never ban Claude outright, this app is developed in
  it). Any new "leave this app out" list must start from that rule, not from "every app except browsers".
  WhatsApp and YouTube stay skippable — his own picks. Spotify and imo are never read (`WordSkip.ALWAYS`, invariants 94, 153).
- **Unsupported browsers are always blocked, no switch** (invariant 130, 12 Dec 2026): the setting is
  gone, not forced on. A browser the app has never read is blocked outright and stays blocked (a blocked
  browser is never read), so a browser he really uses must be in `KNOWN_READABLE_BROWSERS` or learned.
  `CodeShapeTest` fails if a setting, input or template option for it comes back.
- **The Allowlist and Usage limit schedules are outside Strict** (v1.180, invariant 97, his choice):
  switchable, editable and stoppable mid-session. What Strict guarantees is its **blocklist** — those
  apps and their websites stay blocked in both modes. Keep that check ahead of the Allowlist branch.
- **Black & white screen** (v1.183, `service/Grayscale.kt`, Profile ▸ Appearance): Android's own
  Color correction ▸ Grayscale, written with the same `WRITE_SECURE_SETTINGS` grant as `SelfToggle`.
  **Outside Strict Mode in both directions, his choice** — a comfort setting, not a protection; do
  not lock, guard or re-apply it without his word. Per Android user, so each space has its own.
- **Strict Mode locks *weakening* only.** Every control that makes blocking stronger stays usable
  during a session — arming the off-switch guard, ticking an app on, adding a word, switching on
  any Quick Block extra option. The pattern in the UI is `enabled = ed || !value` (`ed =
  !strictActive`), so a toggle can go on and then locks itself. This has now been got wrong three
  times (v1.127's guard ejecting people for switching protection *on*, the guard row lowerable
  mid-session, the extra options frozen both ways); see invariant 16. Refusing to let someone arm
  a protection is never the safe direction.
  **And "weakening" means what actually gets weaker.** A blocked word whose site is already blocked
  by its app (`SOCIAL_DOMAINS`) can be removed mid-session, because nothing it blocked stops being
  blocked — `StrictEdits.coveredBy`, invariant 19. That exception is only trustworthy because the
  Strict rules now live on the **writes** (`WebFilterViewModel.editKeywords`, `ScheduleViewModel`,
  `AppListViewModel.commitQuickBlock`) rather than on the buttons: the editors stage their lists,
  so a disabled bin never saw a Save that deleted a word added elsewhere. Put a new rule where the
  data changes, not where the user taps.
- **The coach's switch** (v1.213, invariant 148, `SettingsStore.coachOn`, Profile ▸ Protection, per space): off,
  nothing goes to Google. Outside Strict, because it unblocks nothing. A new install sends nothing until the set-up
  has asked. Every request passes `AiCoach.post`; a screen that offers the coach asks `coachOn()` first. Reports
  carry `coach` on/off.
- **Learned websites** (invariant 149, `data/LearnedSites.kt`): a wrong one comes off at the bottom of Blocked words,
  by the adult switches' paragraph and seven days (`AdultOff.Site`; the wait was Claude's pick, he was told), and is
  not learned again. Reports carry only `learnedCount`, never a name.
- **A time of day is written by `data/PhoneClock.kt` and nowhere else** (invariant 147): the phone's own 12/24-hour
  setting, asked in the phone's language. Reports and the coach's data keep their fixed form.
- **Every text in the app has a length limit** (invariant 150, `GuidanceLengthTest`): when it fails, the text gets
  shorter, never the limit higher. What is read, stored or sent, and how long a wait is, stays complete.
- **Dialog windows report zero insets while drawing edge-to-edge** on this device —
  never rely on inset modifiers inside a `Dialog`; capture
  `WindowInsets.safeDrawing` in the activity window's scope and pass it in
  (see `DurationPickerDialog` in `ui/WheelPicker.kt`).
