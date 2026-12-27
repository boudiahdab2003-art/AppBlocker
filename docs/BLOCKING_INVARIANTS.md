# Blocking invariants, and how to hunt for bugs in them

The blocking watcher (`service/BlockerAccessibilityService.kt`) is where essentially every
real bug in this app has lived. On 25 Jul 2026 nine were fixed across v1.95–v1.98; six were
reported by the owner hitting them, three were found by auditing. This file exists so a future
session starts from what was learned instead of re-deriving it.

## Why bugs concentrate here

- The watcher has **no test coverage and currently can't have any**. Every test in
  `app/src/test/` covers pure logic (`BlockDecision`, `CoverGate`, `SessionClock`, `TimeWindow`,
  `WebContentFilter`, …). The service's ~1500-line state machine has none, and
  `unitTests.isReturnDefaultValues = true` means Android calls return dummies, so it cannot be
  tested as written.
- **Cloud sessions can't run the app.** The owner's phone is the only real oracle. That is why
  the audit method below matters: it is the only way to find bugs *before* he hits them.
- **Under-blocking is invisible.** The owner notices over-blocking instantly (a block screen
  where it shouldn't be). He will *not* notice a block screen that failed to appear. All three
  audit findings were under-blocking. Assume the reported-bug list is biased and incomplete.

## The recurring bug shape

Every one of the nine reduced to one of two mistakes:

1. **Two sources of truth that drift.** A flag tracking something the system already knows.
   - `shortsCovering` duplicated what the overlay knew → 3 bugs (v1.98).
   - `BlockOverlay.isAppBlock` not cleared on `remove()` → stale (v1.96).
2. **Assuming you know what is on screen when you don't.** Acting on a package without
   confirming, or conflating two things that look alike.
   - window-state events trusted as proof of foreground → flashing (v1.97).
   - our own *cover* vs our own *UI* — same package, opposite meanings (v1.96, `OwnUi`).
   - "can't tell" treated as "still there" → covers parked on the home screen (v1.96).
   - a transient surface (shade/IME) treated as a real app switch (v1.98).

When auditing, look for these two shapes rather than for symptoms.

## Invariants the code now depends on

Break one of these and blocking misbehaves. They are not all enforced by tests.

1. Never raise a cover for a package the window tree positively contradicts. Unreadable tree
   counts as "yes, block" — an app must not escape by hiding its tree (`stillOnScreen`).
2. Our own cover and our own activity are the same package but opposite meanings. Only `OwnUi`
   distinguishes them.
3. A transient surface — System UI, system dialogs, the current keyboard — appears *over* an
   app; it is not a foreground change (`isTransientSurface`). Settings and the dialer are real
   destinations and must still take a cover down.
4. "Can't tell whether the user left" ≠ "the user is still there" (`ExitView.BLIND`).
5. One open = one recorded attempt, however many times the cover is redrawn (`CoverGate`).
   Do **not** lengthen `COUNT_COOLDOWN_MS` to hide a re-raise — that hides a cause.
6. In Allowlist mode the essentials (launcher, keyboard, dialer, System UI, Settings,
   ourselves) are never blocked by *any* layer, including a keyword lockout.
7. Home/the launcher is always honoured — the user must never be trapped under a cover.
8. Derive state from the overlay where possible; don't mirror it in a flag.
9. **Elapsed time is measured monotonically.** Anything of the form "has N passed since X" uses
   `SystemClock.elapsedRealtime()` — in the service, via `stopwatchNow()`. The wall clock is only
   for genuine calendar facts (schedule windows, day stamps, notification throttles), and a
   deadline that must survive a reboot goes through `GuardedDeadline`/`SessionClock`. The user can
   move the wall clock; a negative interval reads as "no time has passed", which silently freezes
   whatever the timer was guarding. This has now been the cause of three separate sweeps' findings.
10. **A Strict deadline may only move later — and a finished one may never move at all.**
    `focus_state` has four writers: `FocusViewModel.start`, the two that zero the row when a
    session expires (`FocusViewModel`'s ticker and the watcher's `focusClearRunnable`), and
    `FocusDao.extend`. That last one exists so "add more time" is possible, and it is written as a
    single `UPDATE … SET end = end + :delta … WHERE :delta > 0 AND (end > 0 OR realtimeEnd > 0)`
    rather than a read-modify-write in Kotlin. The reason is the race with the two clear paths, and
    it is asymmetric: losing it one way drops an extension the user asked for; losing it the other
    way **resurrects a session that has already ended and unlocked their blocks**. Doing the
    arithmetic inside SQLite closes the window instead of narrowing it, and `+ :delta` (never
    `= :newEnd`) makes shortening inexpressible rather than merely absent. Both end columns move
    together or neither does — `SessionClock` reads the monotonic one within a boot and the
    wall-clock one after a reboot. The start anchors are never touched: the post-reboot path caps
    remaining at `end - start`, so raising the end raises the cap by the same amount, while
    re-anchoring the start would shrink it and thereby *shorten* a session. Proven by
    `FocusExtendTest` (the write) and `SessionClockTest` (the choice of fields).
11. **An empty or failed answer is not data.** Every package/asset query in this app swallows its
    errors into an empty collection, and "no browsers", "no launcher", "no adult words" is never
    true. Adopting one silently fails *open*. Adopt a result only when it is non-empty, keep the
    previous value, and record the failure (`refreshPackageSets`, `WebContentFilter.get`).

    **Update, 26 Aug 2026: it applies to an answer that has not ARRIVED yet, and that was the one
    place it had never been applied — the rules themselves.** `rules` is filled by a Room Flow
    collected in `onServiceConnected`, so between binding and the first emission it is an empty
    map. `decideBlock` read that as "nothing is blocked" and `handleAppBlock` took the "take the
    cover down" branch: every app open, every cover removed, for as long as the database took.
    Every rebind hits it — boot, update, revive — and **Xiaomi's Second Space rebinds the service
    on every switch**, which is how it showed up: blocking seemed slow after changing spaces. It
    was not slow. There was no blocking. `RuleSnapshot` keeps a plain set of blocked package
    names, written on every emission and read synchronously on connect, and `rulesLoaded` stops
    any cover coming down before Room has spoken. The shape to grep for: **a field whose empty
    value is indistinguishable from its not-yet-populated value, read by something that treats
    empty as an answer.** An asynchronous source has that shape by construction.
12. **A protection may not hang on recognising one vendor's spelling.** Invariant 11's sibling,
    and the same failure with a narrower cause: not an empty *answer*, but a lookup that only
    knows one name for the thing it is looking for. Website blocking read the address bar as the
    single literal `"$pkg:id/url_bar"` — Chrome's — so in Brave, Edge, Samsung Internet or
    Firefox it found nothing, and "no address" reads as "no site to block". A whole layer, off,
    in every browser but one, for the app's entire life (13 Aug 2026). Where a vendor string is
    unavoidable, match a *family* (`isOmniboxId`, suffix-matched) and put a vendor-agnostic tier
    behind it (an editable, host-shaped node). Same rule as 4, applied to a lookup instead of a
    window read: a failed identification is a failed measurement, never a confident "no".

    **Update, 14 Aug 2026: the vendor-agnostic tier was itself vendor-shaped.** "Any *editable*
    host-shaped node" assumes the address bar is a field you can type into — true of Chrome, and
    false of Mi Browser, whose address is a **label** in a bottom bar that opens a separate editor
    when tapped. So all three tiers missed it and every site block was silently off there, found
    only because a blocked website was seen open in it. The lesson is not "add another id": it is
    that **each fallback tier inherits an assumption from the browser it was written against**, and
    the assumption gets less visible as the tier gets more general. Tier 4 drops editability and
    replaces its safety argument with two structural rules — the node must not be inside a
    `WebView` (that is the page, not the chrome) and the candidates must agree on exactly one host
    (a toolbar shows one address; a suggestion list shows several). When writing tier 5, ask what
    tier 4 quietly assumed.

    **Tier 4 is verified, which almost nothing in this area is.** After v1.130 the owner's phone
    reported Mi Browser as *read here* rather than *assumed* on the diagnostics screen — the same
    screen that had been hiding the hole by merging the two. So the mechanism works on at least one
    real label-style toolbar, and `com.miui.browser`'s seed entry is now backed by a measurement
    instead of a family resemblance. The OEM browsers added beside it (Huawei, Oppo/OnePlus, Vivo)
    are **not** verified and remain exactly the kind of claim this file keeps warning about.

13. **One set, two consumers, opposite failure costs — make it two sets.** `browserPackages` fed
    both the web scan and the "block unsupported browsers" switch, and those want opposite
    mistakes: scanning must over-include (a browser left out is silently unfiltered, invisible),
    blanket-blocking must under-include (an app wrongly included is *blocked outright*, which made
    Coinbase, WPS Office and SHAREit unusable). One list cannot be tuned for both, and three
    attempts at tuning it produced an under-block and then an over-block. Split it:
    `findBrowserPackages` stays generous, `findRealBrowserPackages` is strict. **And decide the
    strict one by self-declaration, not inference** — `CATEGORY_APP_BROWSER`, the default-browser
    role, a known package. Both inference attempts ("handles an https link", "handles one with no
    host restriction") were defeated by ordinary apps on the owner's phone, and which of the two
    reasons applied was not decidable off-device.

14. **A guard on a page must know which direction the user is moving.** `handleSettingsGuard`
    bounced AppBlocker's own accessibility page whenever the guard was armed, and never asked
    whether the service was currently *off* — so switching it **on** started the watcher, which
    immediately saw its own off-switch page and fired `GLOBAL_ACTION_HOME` at somebody who had
    just turned protection on. It could only ever fire in those seconds (before that the service
    is not running to see anything), which is why it survived so long: the owner's phone was set
    up before he armed the guard, and it took a fresh install on his tablet to surface it.
    **The blast radius was every new user** — the accessibility disclosure sends all of them to
    that page — and nobody would report it; they would conclude the app was broken. Fixed with
    `OffSwitchGuard.justEnabled`, scoped to that one screen: uninstall, device-admin removal and
    the App-info page during Strict are not part of enabling the service and keep bouncing
    throughout. The general shape to watch for: **a protection that fires on a location rather
    than on an action will eventually fire on the user doing the right thing.**

15. **A protection gated on a package list protects only the phones on the list.** Invariant 12
    again, one level up: not a lookup that knows one spelling, but a *guard* that never runs.
    `handleSettingsGuard` returns early for any package outside `GUARD_PACKAGES`, and
    `uninstallConfirmation` does the same for `INSTALLER_PACKAGES` — and both lists held exactly
    three names: AOSP's, Google's and MIUI's. So on a Samsung, Oppo, Vivo or Huawei, Strict Mode's
    uninstall guard saw a package it did not recognise, answered "not a threat", and the uninstall
    went through mid-session. Nothing on screen said the guard had been skipped, and the owner's
    own phone is the one brand that was covered, so no report could ever have surfaced it (14 Aug
    2026). Both lists now live in `service/GuardPackages.kt` with the OEM installers added and
    `GuardPackagesTest` pinning them — including the subset rule the extraction exposed: an
    installer missing from `GUARD` is unreachable, so it is dead code that looks like protection.
    **The direction that stayed narrow matters as much.** The OEM battery/security centres
    (Samsung Device Care, ColorOS safecenter, Huawei systemmanager) were deliberately *not* added:
    none of them hosts our accessibility page, our App-info page or a device-admin screen, so they
    buy nothing — while exposing `deviceAdminRemoval`'s "deactivate" text fallback to pages that
    are nothing but app names and toggles. Widening *what is read* is cheap; widening *what counts
    as dangerous* is what made Strict "block the whole Settings" for seven releases.

16. **Strict Mode must lock every *weakening* control — including one whose effect only lands
    after the session ends.** Profile's "Guard the off-switch" row was left usable during Strict on
    the reasoning that "the guard can only be turned *on* or have a wait started, and Strict guards
    these pages by itself regardless of this row". Both halves are true and the conclusion is still
    wrong: a request served before the session, or during it, could be *completed* mid-session, and
    lowering the guard then leaves it disarmed the instant Strict expires. Nothing looks wrong while
    the session runs — `handleSettingsGuard` short-circuits on `strict` and keeps bouncing the pages
    — so the session silently doubles as the two-hour wait and the off-switch is simply open when it
    ends. The escape was *pre-arranged* rather than prevented, which is worse than one you have to
    sit through. Now decided by `OffSwitchGuard.tap`, which refuses both weakening directions during
    Strict and still allows `TURN_ON`, because refusing to let someone *arm* a protection is the
    v1.127 mistake (invariant 14) in a new place. **The shape to grep for: a control judged safe by
    what it does while a session runs, rather than by what it leaves behind when the session ends.**

17. **A diagnostic flag must mean exactly one thing.** `BlockLog`'s `rootOk` was documented as
    "the cover was raised from a stale cache" — a bug — and computed as
    `rootInActiveWindow?.packageName == packageName`, which is equally false when the tree cannot
    be read at all. But an unreadable tree is a *deliberate* reason to block (invariant 1) and
    happens routinely mid-transition. So the one flag meant both "this cover landed on the wrong
    app" and "this cover was correct", and report #5 — a cover nobody could explain — arrived
    with two `rootOk=false` entries that could have been either. **An instrument that cannot
    distinguish the bug from the intended behaviour is not evidence**, and worse than none, because
    it invites a fix aimed at whichever meaning the reader assumed. Now three values
    (`match`/`other`/`blind`), and every cover also records a `BlockWhy` code saying which layer
    raised it — the second thing that report needed and could not say. The shape to watch for: a
    boolean whose `false` branch is reached by two paths with opposite meanings.

18. **A cover belongs to the layer that raised it, and only that layer may take it down.** Three
    different layers raise covers — the app-block path (*is this whole app blocked?*), the page
    scans (*is this page blocked?*), the guard and the purchase check — and until 18 Aug 2026 only
    the first one's covers had an owner. `overlay.isAppBlock` was the whole of it, so a page or word
    cover was nobody's property and three separate places felt free to remove it:
    `handleAppBlock` on `reason == null` (the browser is not a blocked *app*, so that fires on every
    window event it emits), the stray-window guard in `onForegroundChanged` (which only protected
    app covers, so a background package's event adopted the foreground and the cover went with it),
    and — the invisible half — the web scan's `lastWebText` dedup, which **outlived the cover it was
    taken for**: once a wrongly-removed page read as "already handled", it was never covered again.

    The reported symptom was Shorts opened in a *browser*: that cover was keyed
    `CoverGate.SHORTS_KEY`, which is the YouTube-player scan's ownership marker (`shortsCovering` is
    derived from it alone), so `scheduleShortsScan` removed it as a stray on every content event
    while the web scan re-raised it — flashing several times a second with the page usable in
    between. Two owners, one key: the invariant-8 mistake wearing the recurring "two sources of
    truth" shape. Fixed by giving every cover an owner (`BlockOverlay.ownerPkg`), by making the two
    removal rules pure and tested (`CoverGate.ownedByScan`, `CoverGate.strayWindowEvent`), and by
    keying the browser Shorts cover as the page block it is.

    **The general shape: `isAppBlock` was doing double duty as "is this cover important".** Ask of
    any protection whether the thing that can undo it is answering the same question that raised
    it — and note which direction the asymmetry runs. A blocked *word* survived all three of these
    because it also arms a 30-minute lockout, so the app-block path starts agreeing; a blocked
    *site* arms nothing, which is exactly why the fragile layer was the one nobody could see
    failing.

19. **A lock belongs on the write, not on the button — and "weakening" means what actually gets
    weaker.** Two halves of one change (20 Aug 2026), and the second is only safe because of the
    first.

    *The owner's request:* let a blocked word be removed mid-Strict **when it is a website that is
    already blocked** — `instagram` while the Instagram app is on the block list, whose
    `SOCIAL_DOMAINS` entry blocks `instagram.com` regardless. Invariant 16 says lock every
    weakening control; the question is whether this one weakens anything. It does not, and the
    reason has to be checked in invariant 16's own terms — *what does it leave behind when the
    session ends?* The coverage cannot be retracted during the session (an app can't be un-blocked
    mid-Strict, the Blocklist/Allowlist chip is frozen, `enforcing` short-circuits on Strict so no
    pause reaches it), and after the session the removal is a single tap anyway — so unlike the
    off-switch guard, nothing is *pre-arranged*. `StrictEdits.coveredBy` decides it, and the
    direction of the test is the whole rule: the **site** word must match whole-word inside the
    **user** word, which is what proves the site block is the broader one. `instagram` covers
    `instagram.com`; it does not cover `insta`, which matches addresses `instagram` never would.
    Sound *and* complete — if the site word does not sit inside the user word, then the user word
    is itself an address the removal would unblock — and pinned against `checkUrl` in
    `StrictEditsTest`, so the rule and the matcher cannot drift.

    *What made it safe:* until this change the **only** thing stopping a mid-Strict removal was a
    disabled button, and both editors already walked around it. `BlockEditorScreen` stages its
    lists and diffs them on Save, so a word added on the other screen after that editor was
    opened-and-edited read as a deletion; `AppListViewModel.commitQuickBlock` diffs the staged
    selection against live rules, so an app blocked by `NewAppWatcher` after the editor opened read
    as an un-tick — and **an upsert that clears `isBlocked` removes protection exactly as
    effectively as a delete**. Both guards now live in the writers (`editKeywords`,
    `commitQuickBlock`), which read the Strict row fresh and refuse the weakening direction
    whatever set they are handed. That is what makes a *conditional* exception trustworthy at all:
    a guard a caller can bypass cannot express "except when".

    **The shape to grep for: a rule enforced where the user taps rather than where the data
    changes.** Every staged editor in this app is a place where those are not the same moment.

    This corrects the twentieth sweep below, which enumerated the deletes and concluded the UI gate
    held. It missed both staged-write paths, and `purgeTemplateWordsOnce` — a third ungated
    `dao.delete` caller. That one is one-shot, flag-guarded and has already run, so it is left
    alone; but "every caller is gated" was not true when it was written.

20. **An address list may only be matched against an address — and "no address" is two different
    answers.** Reported 20 Aug 2026: *opening Chrome*, before a single letter was typed, raised
    "That search or page looks like adult content" and locked the browser for thirty minutes.

    *The first half.* `adult_domains.txt` is a list of hostnames and `adult_keywords.txt` says in
    its own header that it matches "a URL or search text" — it is deliberately a plain substring so
    glued forms like `freeporntube` hit. Both answer **which site is this?**, and `check` was
    running them over the whole page text, which answers a different question: **what does this
    screen mention?** A browser start page is built out of the user's own history — most-visited
    tiles, the suggestion list, recently closed tabs, the Discover feed, and (measured) Google's
    *trending searches*, which are not even the user's. One word anywhere in that lot read as a
    visit. This is v1.105's "mentions us was never the right signal" in a third place, and the word
    pack had already learnt it from the other side when it dropped "pornography"/"porno" as the
    vocabulary of *talking about* porn. The pack keeps the page-text job, because it is curated and
    whole-word matched for exactly that; the two address lists now match the address.

    *The second half, which is the deeper one.* `check`'s `url: String?` had `null` meaning both
    *"the toolbar is hidden, I could not read it"* (fullscreen video — must fall back to page text
    or scrolling becomes a bypass) and *"the bar is right there and empty"* (a start page — there
    is no page at all). Only the first meaning existed. This file listed that exact parameter under
    "Not yet swept" — *where else does a null answer mean "no" instead of "don't know"?* — so it
    was a predicted bug that arrived before anyone went looking. `BrowserAddress` is the third
    answer: `At` / `Blank` / `Unreadable`, where **`Blank` is a successful measurement and
    `Unreadable` is a failed one**, and only the failed one may fall back.

    **Two things here were only findable by driving a real browser, and both would have shipped a
    fix that changed nothing.** First, on Chrome's new tab page the toolbar can carry *no*
    `url_bar` node at all — the address moves into the page as a fakebox (`isStartPageId`), which
    reads as "no bar", i.e. the old behaviour. Second, and worse: when the bar *is* there and
    empty, Chrome hands its placeholder out as the node's own `text` **and** `hintText`
    ("Search or type web address"), and tier 1 accepted it before anything asked whether the bar
    was empty. So the app had been treating the placeholder as the site the user was on — it was
    sitting in `diag_host` on the diagnostics screen the whole time, which is the second time that
    screen has been the thing that could have said so. Emptiness is now decided **before** the text
    is accepted. The general shape: *ask whether the field is empty before asking what it says* —
    a placeholder is text, and every "is there a value here" test that reads the value first will
    eventually accept one.

    Same tier discipline as invariant 12 governs who may answer `Blank`: only the id-matched tiers,
    because tiers 3 and 4 identify the bar *by its text* and to them an empty bar and no bar are
    the same observation. And the memory is bound by it too — `rememberedBrowserAddress` forgets on
    `Blank` instead of answering from the last page, which is what used to make a new tab inherit
    the site just left for ten minutes.

    **Found again 21 Aug 2026, from the other end of the same node — a cover while typing a
    search in Chrome, with no blocked link opened.** The fix above took the tiles, the suggestion
    list and the feed away from the matcher. It left the address bar itself trusted whole, and
    Chrome does **inline autocomplete**: type `yo` and the node's text is already `youtube.com`,
    with `utube.com` selected. The completion comes out of the browser's own history — it is
    the same "where you have already been" the start-page fix was about, moved inside the one
    node that fix still believed. Read whole, the site layer answered *"which site is this?"*
    with a site nobody had opened, and the cover came up mid-search.

    So, two rules, and they are the same rule pointing in two directions:

    - **A field being edited reports the phone's guess as well as the user's input — match the
      part the user typed.** `typedPortion` slices at the selection, and only on the shape a
      completion actually has: a selection that *starts after something typed*. A selection
      starting at 0 is a select-all (what Chrome does when you tap the bar on a loaded page) and
      is the real address. No selection, a collapsed cursor, indices that don't parse, a browser
      that reports none of it — all keep the full text, because that is the blocking direction.
      The general shape, next to invariant 20's own: *ask whether the field is empty before
      asking what it says* — and then ask **how much of what it says is the user's**.
    - **A tier that can name the address bar outranks one that only recognises it by shape — in
      both directions.** The rule above settled who may *answer* `Blank`; nothing stopped tiers 3
      and 4 from **overriding** one. The walk carried on after `blankBarSeen` was set, and
      `extractBrowserAddress` tests `read.text` first, so a single host-shaped label in the chrome
      — a bookmark row, a "recently closed" entry, a most-visited tile — put the start page back
      in front of the site layer through a different door. `looseAddress` is where that is now
      decided, and deciding it *there* rather than in `extractBrowserAddress` is what carries it
      into the undebounced path: `extractSettledBrowserUrl` reads only the text and had never
      learnt about `Blank` at all.

    A fix landing in one half of a two-path design is the third thing to take from this. `check`
    got `BrowserAddress` and `scanBrowserUrl` did not, because the fast path takes a `String?` —
    the same parameter, with the same two meanings crushed into it, one call away from the file
    that had just been corrected.

21. **State that must outlive the process may not live in the process.** Report #6 (21 Aug 2026)
    was a block screen right after an update — one `why=guard` line, 26 seconds before the
    report was written, with `protection: PAUSED` proving v1.133 had just landed.

    The off-switch guard reads an installer screen naming AppBlocker as *"do you want to uninstall
    this app?"*, matched by **package** rather than wording so it holds in any language. Installing
    an update opens the same installer and shows the same name, so `InstallPrompt` stands the guard
    down while we know we asked for it — five minutes, chosen (its KDoc says so) to cover the *"app
    installed / Open"* screen that follows the install.

    It never reached that screen. The stamp was a `@Volatile private var`, and **installing our own
    APK is Android killing our process.** The service came back with the field at 0, read the
    post-install screen as a removal, covered it and fired HOME. The exemption for an install was
    destroyed by that install: the one event it was written to survive.

    The shape to grep for is *knowledge with a lifetime shorter than the thing it describes*. Two
    places in this app already carry the lesson and say so — `SettingsStore.setAutoInstalled` uses
    `commit()` rather than `apply()` because "the process is about to be killed", and `UpdatePause`
    writes its "durable intent, written BEFORE anything is attempted" for the same reason. This was
    the same situation with neither. It is now prefs + `DeviceBoot.count`, read through the
    `SessionClock` rule (monotonic within a boot; a boot change means expired), with the decision
    split into a pure `openAt` so it can be tested at all.

    **And the asymmetry is deliberate: `AdminPrompt` stays in memory.** Activating device admin does
    not replace our APK, so the process that stamped the request is still the one being asked.
    These two read as twins, so that difference is written at the join or it gets tidied away.

    *The second half, which is invariant 4 wearing different clothes.* Even with the stamp gone, one
    more thing had to fail: `uninstallConfirmation` separates install from uninstall by the
    **activity's** class name, and `AccessibilityEvent.getClassName()` means two different things —
    a window-state event carries the activity, a content or scroll event carries the *view* that
    changed. Three of the guard's four call sites are the latter, so the class it was handed read
    `android.widget.FrameLayout`, the install test found nothing saying "install", and the decision
    fell through to "an installer screen naming us" — which a post-install screen satisfies exactly
    as well as a removal dialog. **A reading that says nothing was resolved in the bouncing
    direction.** `namesAnActivity` names that difference and the watcher now remembers the last
    activity class per package, which is what `pendingClassName` had already been doing one path
    over — *"the re-read can confirm the package but can never recover the class"* — for the purchase
    check and nothing else.

22. **The gate and the evidence must describe the same window.** Report #7 (21 Aug 2026) was a
    cover nobody could explain: `26s ago guard why=guard`, raised over a **chat app** that had
    this app's own `strings.xml` on screen.

    `handleSettingsGuard` builds one decision out of two different windows. The gate — `if (pkg !in
    GUARD_PACKAGES) return false` — is the **event's** package. Everything after it is read from
    `guardScreenText()`, which is `rootInActiveWindow`: **whatever is really on screen**. Nothing
    tied them together, and the stray-event call sites said so as though it were a safety
    property: *"it reads the real screen rather than trusting this event's package."* It does both.
    The real screen supplies the evidence; the event still supplies the gate.

    So a background Settings window announcing itself (it lives in Recents, and MIUI is generous
    with these) opened the gate, and the text came from the app actually in front. The
    accessibility-page test is `text.contains("appblocker uses this to detect")`, chosen because
    Android renders our own service description *"there and nowhere else"* — true of Settings, and
    not true of a chat window in which that sentence is being quoted. **This is v1.105's "mentions
    us was never the right signal" a fourth time**, and the first time it has bitten the guard.

    The fix is invariant 1, which every other cover path already honours and this one never did: a
    window tree that positively names a *different* package is a contradiction, so decline.
    Unreadable stays "can't tell" and changes nothing — `guardScreenText` already answers `""`
    there, and the content-event re-check follows with a populated tree.

    Report #5, an unexplained cover over the same chat app, is very probably this,
    from before the log could name the rule. It was filed as unexplained and stayed that way.

    *And the log could not say which screen.* `why=guard` was one code for four: our accessibility
    page (v1.127's shape), an uninstall confirmation (report #6), a device-admin removal (v1.107's),
    and App-info during Strict (force-stop protection). Four failure modes, four opposite fixes, one
    label — so report #7 could not point at any of them. That is the ambiguity `BlockWhy` was
    invented to remove for report #5, applied one level too shallow, and it is invariant 17 again.
    Now `guard-service` / `guard-uninstall` / `guard-admin` / `guard-appinfo`, with `guard` kept for
    entries written before the split. **`BlockLog` truncates `why` to 16 characters**, which is a
    quiet way to rebuild the same ambiguity, so the vocabulary is length-checked in a test.

23. **The way out of a cover must match the scope of what it covered.** Asked as a how-do-I,
    which is usually how a design fault arrives: after a blocked website in Chrome, how does
    one reach a different page when every return to the browser is covered again?

    A page cover covers **one page** inside an app that is not blocked. `scanWebContent` says so
    where it decides the lockout — *"A blocked WEBSITE is gentler: cover the page so the site stays
    blocked every visit, but don't lock the whole browser"* — and a site hit adds no lockout, so
    the browser really is not locked. Then "Got it" fired `GLOBAL_ACTION_HOME` and threw him out of
    it anyway, onto a home screen from which the only way back was the tab still showing the
    blocked site. The loop is the app's, not his.

    So the enforcement was scoped and the exit was not, and the exit is what the user actually
    experiences. It gave away at dismissal exactly the distinction v1.132 split `word` from `site`
    to preserve. `CoverGate.exitFor` decides it now: a page cover goes BACK, an app cover goes
    HOME, and a Shorts cover goes BACK **and then** HOME.

    ⚠️ **That third answer was an unexplained exception for a year, and the exception was a bug.**
    This entry used to end "and the Shorts cover keeps its own path" without ever saying what
    scope that path matched — and the path was `overlay.remove(); GLOBAL_ACTION_HOME`. A Shorts
    cover covers a *surface inside* an app that is not blocked, so HOME is the wrong scope for the
    same reason it was wrong for a page. Worse, it was actively harmful: HOME fires
    `onUserLeaveHint()`, which is precisely the signal that hands a playing video to a
    picture-in-picture window, so "Got it" on a Short *created* a floating Short over the launcher
    — reported 30 Aug 2026: the Short went on playing over the home screen. HOME also only
    backgrounds YouTube, leaving the reel on its back stack, so re-opening resumed onto the same
    Short. One wrong action, both halves of the complaint.

    The dismissal is now a `when` over the `Exit` enum, which the compiler requires to be
    exhaustive — so a fourth kind of cover cannot inherit HOME by falling through an `else`, which
    is exactly how this one did. **The general form: an exception in a rule that never states what
    it is an exception *to* is not an exception, it is an unexamined case.**

    Two things worth keeping straight for whoever edits this next:

    - **The old "no BACK" note is about a different moment.** `scanWebContent` records that BACK
      *"races with the just-launched activity and dismisses it"*. True at **block** time, against an
      activity still opening. The exit fires on a deliberate tap seconds later with nothing
      launching. Both comments now say which moment they mean.
    - **Failure is detected, not predicted.** Android will not report whether BACK went anywhere,
      and a page opened straight into a fresh tab has no history. So a second "Got it" in the same
      app within `BACK_RETRY_MS` leaves instead — one extra tap in the worst case, against a loop
      with no exit at all.

    Not a bypass in either direction: the scan re-runs on whatever page BACK lands on, and another
    blocked page covers again.

24. **An alert whose whole job is to be noticed may not inherit the habits of routine ones.** Asked
    for: a warning that stays and floats while the accessibility switch is on and nothing is
    running — the STALLED state, the worst failure this app has, and one that had really happened
    (`foundDead: 1` in report #7).

    v1.132 built the alert. Three things then stopped him seeing it, and every one was a sensible
    default borrowed from a message that means something far less serious:

    - `setOnlyAlertOnce(ongoing)` — for this alert that is `true`, i.e. *never sound or peek for
      this id again*. Right for a routine ongoing notification, and it capped this one at **one
      float, ever**.
    - `stalledPosted`, an in-memory *have I posted this* boolean, which stopped it re-posting at
      all within a process. The question that matters is *when did he last see it*.
    - `force`, passed by `AppRoot` on every app open precisely to defeat throttling, was declared
      `@Suppress("UNUSED_PARAMETER")` and read by nothing.

    Two platform facts belong with it. **A channel cannot be made louder once it exists** —
    `createNotificationChannel` ignores an importance raise — so sharing one channel across all
    three protection alerts meant a single downgrade, by him or an OEM, would silence this one
    permanently with nothing on screen to say so; a new id is the only repair. And **re-posting an
    id that is already showing updates it silently**, so floating again means cancel-then-post.

    The shape to carry forward: *when an alert's purpose is different in kind, not degree, it needs
    its own channel, its own throttle and its own alert-once rule.* Sharing them is how the loud
    one inherits the quiet one's manners.

    **And one thing the app cannot do, which is stated in the app rather than worked around.** MIUI
    keeps "Floating notifications" as a separate per-app permission, off by default. While it is
    off, none of the above floats. `DeviceVendor`'s Xiaomi advice says so and `RepairScreen` links
    to the page — the same honesty as *"Android doesn't let an app switch its own blocking back
    on"*, which is already on that screen.

20. **A grace released by one kind of event will meet a user who never generates it.** The
    post-"Got it" dismiss grace suppresses a re-cover so the departing app's straggler events
    cannot re-block during the transition. It was released by exactly one thing: a *different
    package* coming to the foreground. That is sound reasoning about the case it was written
    against — HOME lands, another app is in front, nothing is left to absorb — and it is silent
    for the case that really happens: **HOME is swallowed on HyperOS, the user never leaves
    the app and simply opens the next screen of it.** Same package throughout, so the
    release never fired and `DISMISS_GRACE_STUCK_MS` ran its full eight seconds with the
    page it was meant to cover in plain view.

    **And a fix elsewhere quietly turned the rare case into the normal one.** v1.135 made a page
    cover's "Got it" step BACK rather than HOME, deliberately keeping the user *in* the browser
    (it was a fix for being thrown out of the browser and straight back onto the blocked page).
    From that release on, "still in the same app" was the expected outcome of every website
    block — so a window written for a swallowed HOME started applying to every page block, and
    both web scanners sat out eight seconds inside the browser where the block had just happened.
    Nobody would report that: it is an under-block, and the whole point of this file is that he
    cannot see those.

    The rule is now released by *movement*, not by a package change alone: `graceSpentBy` also
    takes where the user was and where they are now — the window class for an app cover, the host
    for a page cover — and `currentDest()` picks the matching unit so a class name is never
    compared against a host. Null on either side never releases, so "we could not tell" cannot
    degrade into releasing on every event, and the genuinely stuck case still holds the full
    window. `scanBrowserUrl` reads the address *before* consulting the grace, because on a page
    cover the new host is the only evidence available and it used to sit behind the very check it
    had to answer.

    **The general shape, and it is invariant 14's twin:** invariant 14 is a protection that fires
    on a *location* rather than an action, so it eventually fires on someone doing the right
    thing. This is a protection *released* by one specific event, so it eventually fails to
    release for someone doing the wrong thing. Both come from naming the trigger after the
    scenario in front of you. Ask of any timed suppression: **what ends it, and what is the user
    doing if that never happens?**

25. **A cost paid per node is paid four hundred times, and a wait that protects one exit is
    charged to every exit.** Two shapes, one lesson: on this app's hot path, the unit a cost is
    charged in matters more than its size.

    `insidePage` asked "page content or the browser's own furniture?" by walking *up* to thirteen
    parents, each a binder round trip into the browser — reasonable-looking code, and correct.
    But it ran per candidate node inside a four-hundred-node walk, on every content and scroll
    event, and only in the tier no browser but Mi Browser reaches. The walk already descends from
    the window root, so the answer was known before the question was asked; carrying one boolean
    down the queue replaced up to ~5,200 IPCs per window with a field read. **The bug was not the
    climb. It was climbing inside a loop that already knew the answer** — and it stayed invisible
    because it is not wrong, only expensive, and nothing here measured expense.

    Retiring the thirteen-hop cap also closed a silent under-block: running out of hops answered
    "inside the page", the refusing direction, so a toolbar label nested deeper than thirteen
    levels was discarded and its browser read as unreadable. A bound chosen for cost had become a
    correctness rule nobody had reasoned about. `PageScope` is pure and tested; `soleHost` still
    does the actual guarding.

    The second shape is `DISMISS_GRACE_STUCK_MS` again, from the other side. Eight seconds is the
    right price for a swallowed HOME. It was charged to BACK too — which never makes that trip —
    so the exit that keeps the user in the app deliberately paid the window built for the exit
    that fails to leave it. Note what the fix is *not*: the constant did not move. What changed is
    that the grace now knows which move was actually made, `viaBack` recorded from the branch that
    fired rather than inferred from the counter key, because a page cover falls back to HOME once
    BACK has failed and then needs the long window like anything else.

    Ask of any per-event cost: **what is the unit — once per block, or once per node?** And of any
    wait: **which exit was this priced for, and who else is being charged it?**

    > **Numbering note, for whoever sweeps next.** This list has *two* invariants numbered 20 —
    > the address-list one above and the dismiss-grace one that opened this section — and 21-24
    > sit between them. Not fixed here: "invariant 20" is referenced from five source files and
    > three places in this document, meaning different ones, so renumbering is its own careful
    > change and does not belong inside a performance pass. These two were added as 25 and 26 to
    > avoid making it worse.

26. **An instrument that thresholds an interval has thrown the interval away.** `SilenceLog` is
    handed the exact milliseconds since a dismissal and keeps one boolean: was it late. That was
    the right call for the question it asks, and it meant that when blocking was reported as too
    slow — twice, months apart — **there was no number anywhere on the phone that could agree or
    disagree.** Every instrument here recorded whether something happened; none recorded how long
    it took. This file has said "the before/after measurement is still owed" since 26 Aug 2026 and
    had no way to pay it.

    `BlockLatency` is the dial: buckets, not an average, because an average is exactly what hides
    a tail, and the tail is what he feels. Counts only, same rule as `BlockLog`. The stopwatch
    needed no new bookkeeping — `webScanQueuedAt` already recorded when a burst began, for the
    debounce cap; it simply had never been *used* as a start time.

    The companion to the `SilenceLog` question. That one asks: *if this quietly stopped working,
    what number would move?* This one asks: **if this quietly got slower, what number would move?**
    Both had the same answer, and the answer was none.

27. **A protection that punishes may only act on an answer it has, about a thing it has watched
    working.** Every rule before this one decides whether to cover a *screen*. `NetworkFilter` is
    the first that decides whether to shut **every browser on the phone**, off a reading of a
    system setting that can be absent, stale, or mid-change — so the cost of being wrong stops
    being a false-positive cover and becomes a phone that cannot reach the internet and cannot be
    told why.

    Invariant 4 says a failed measurement is not permission. Its mirror had never needed stating,
    because nothing until now could *charge* for one: **a failed measurement is not a punishment
    either.** `CANT_TELL` is a distinct state from `OFF` for exactly this, and the "off since"
    anchor is cleared whenever the reading is unavailable, so a flight or a dead spot can never
    quietly pay down the wait that ends in a consequence.

    Three more refusals, each a way this could have left him stuck rather than protected:

    - **An unvalidated network is never judged.** A captive portal resolves nothing until you log
      in and breaks a private-DNS filter by design; shutting the browsers there leaves him unable
      to reach the login page *and* unable to fix the filter. The screen-reading layers still
      cover that network — only this one stands down.
    - **A reading must hold still.** The state churns on every handover, and a protection that
      misfires daily is one that gets switched off.
    - **Armed, not assumed.** The guard defends only a filter it has observed working on this
      phone. Without that, the update shipping the feature reads an honest `OFF` on every phone
      that never set one up and takes the browsers away from someone who was never told why —
      with the screen that explains it reachable only through the hole it just made.

    **The shape to grep for: a new layer whose failure mode is not "it didn't block" but "the
    phone stopped working", judged by the same standards as a layer that only raises a cover.**

    ⚠️ **The DNS-filter browser shutdown that taught invariants 27–29 was removed on 22 Oct 2026**,
    at the owner's request: a VPN he needs carries its own DNS, and the phone therefore reads as
    "filter off" for every hour it is connected. `NetworkFilter` still *reads* the filter for the
    setup screen, diagnostics and reports; nothing is shut over it. The invariants stand as lessons
    for the next layer that can cost him the phone.

28. **A switch that reads "on" is not a protection; the thing it points at is.** Android's Private
    DNS can be on and filtering nothing — "automatic" mode, or any of the popular resolvers that
    encrypt lookups without blocking a single site. Reading the switch would have called that
    protected and defended it, which is worse than not having the feature: it puts a green light on
    an open door. So `FilterState` distinguishes `FILTERING` from `ON_BUT_UNKNOWN`, membership of
    `KNOWN_FAMILY_RESOLVERS` is the whole protection, and the bar for that list is *"this operator
    publishes it as an adult filter"* — never *"this is a good resolver"*. `security.cloudflare-dns.com`
    and `dns.adguard-dns.com` are deliberately absent for that reason.

    Same family as the accessibility toggle that says "on" over a watcher the phone killed
    (`ProtectionState.STALLED`) and the `soleHost` rule that refuses when candidates disagree:
    **the app must read the thing, not the claim about the thing.**

29. **A value cached behind a conditional tick is not refreshed — it is frozen.** `netFilterDown`
    (removed 22 Oct 2026 with the shutdown itself, see the note under 27)
    was recomputed inside `recheckRunnable`, which looked like a 30-second poll and is not one:
    that runnable only re-arms while `recheckMatters` holds — a rule, a lockout, a schedule or a
    cover on the current app. On a plain browser with no rule on it, it never runs. So switching
    Private DNS off in Settings and opening a browser would have cost nothing at all, which is the
    single case the whole feature exists for. The code read as a poll, the tests were green, and
    the feature was inert.

    Found by the owner asking the right question (how does the app know the filter is off when it
    is not switched off inside the app?) rather than by anything in the suite, and the suite
    could not have found it: every pure function was correct, and what was wrong was **where they
    were called from**. Same family as invariant 20's silent windows and the deaf-watcher
    problem: the defect is not a wrong answer, it is an answer that stopped being asked for.

    Now a `registerDefaultNetworkCallback` — changing Private DNS *is* a link-properties change, so
    it arrives as an event within moments and costs nothing while nothing changes — plus a
    throttled read on the `blockReason` path so a **missed** callback costs a minute rather than a
    reboot. OEM connectivity stacks drop callbacks, and this layer's failure is silent by nature:
    nothing looks wrong, the browsers simply stop being defended.

    **The shape to grep for: a field described as "refreshed periodically" whose refresh sits
    inside a callback that is itself conditional.**

30. **A grace measured from an event the check itself causes will forgive every time.**
    `protectionState` refuses to call an unbound watcher dead until `SERVICE_BIND_GRACE_MS` (20s)
    has passed since **our process started** — a sound rule against crying wolf in the moment
    Android takes to bind us. What it missed is who starts that process. The 15-minute worker, the
    boot receiver and the quick-settings tile all run in a process **WorkManager had to start in
    order to run them**, so `msSinceProcessStart` is one or two seconds and the grace swallows the
    answer. The one check written to catch a watcher that never came back was, in precisely the
    case it was written for, certain to forgive it and wait another fifteen minutes.

    It was also about to corrupt a measurement. `OK` is not a passive verdict in that branch: it
    **clears the alert, cancels the stalled repeat and closes the open `OutageLog` episode**. A
    cold-started check landing during a real outage would have ended the episode while blocking
    was still down — a recovery that never happened, recorded as fact.

    Fixed with `bindPending`, a separate predicate rather than a fifth `ProtectionState`, so every
    screen reading the four states is untouched: it answers "what should the watchdog do next",
    not "what is true". While it holds, the watchdog does nothing at all and re-checks in 45s.

    Same family as invariant 11 (an answer that has not arrived is not an answer) and invariant 29
    (an answer that stopped being asked for), pointed at time rather than data. **The shape to
    grep for: a threshold measured against a clock that the act of measuring resets.**

31. **Instrument the interval, not the crossing — a second time.** `ServiceHealth.foundDeadCount`
    counts outages and keeps nothing else: no start, no duration, no what-preceded-it. So when
    blocking was reported to stop often (28 Aug 2026), there was no value anywhere on the phone
    that could confirm it, contradict it, or say whether a fix had changed anything. That is
    **invariant 26 repeating itself on a different dial** — `SilenceLog` kept a boolean where it
    had been handed an interval; this kept a count.

    Recorded as a recurrence rather than folded into 26, because the repeat says something 26 did
    not: this mistake is neither rare nor obvious at the time. Both instruments looked complete
    when they were written, and both answered the question being asked that week.

    ⚠️ **The Second Space explanation is retired.** `RepairScreen`, `DeviceVendor.spacesWarning`
    and the device-quirk entry below all named a space switch as *the* cause. The owner ruled it
    out on 28 Aug 2026 — blocking still stops without one — while confirming the
    symptom exactly (the switch still reads ON; only an off/on toggle revives it) and confirming
    that Auto-start, "No restrictions" and a Recents lock are all already set. **Naming the wrong
    cause confidently is worse than naming none**: it sends someone to fix a setting that was
    never the problem, and it stops anyone looking further. Cause currently UNKNOWN. `OutageLog`
    exists to find it, and `Episode.aliveButDeaf` is the discriminator that splits the candidates:
    the process was killed and never rebound, or it was alive the whole time and stopped being
    delivered to.

32. **An instruction must not outlive the decision it asked for.** Invariant 21 said state that
    must outlive the process may not live in the process. This is its mirror, and it cost the
    same feature twice.

    `UpdatePause` writes a durable *intent* (`updatePausePending`) and later turns it into a
    *decision* (`updatePaused`). Those were two `apply()` calls with a Room database open between
    them — `strictSessionRunning` reads the focus row — running from a broadcast receiver, whose
    process Android may kill the moment `onReceive` returns. Surviving half-applied left the
    intent armed after the decision had landed.

    On its own that is harmless. What made it a bug is that **the Reactivate tap cleared only the
    decision**, and `checkVersionChange` re-reads the intent on *every* `onServiceConnected` — so
    the next boot, update, space switch or revive re-armed the pause. Blocking switched itself off
    again, minutes or days after the owner had switched it back on, with the accessibility switch
    still reading ON and nothing on screen having changed. It is the best match in the codebase
    for "it stops working, just like that".

    Both flags now move in one `commit()` ([SettingsStore.writeUpdatePause]) and the tap goes
    through `UpdatePause.reactivate`, which clears the pair. **The shape to grep for: a persisted
    intent with more than one writer, where one of the writers only knows about half of it.**

33. **The end of a window has to be wired to something.** A rebind — boot, update, Second Space,
    revive — spends a moment with no rules, and invariant 11's update made that window survivable
    for HARD blocks via `RuleSnapshot`. **Nothing was wired to the moment it closed.** The rule
    flow's first emission set `rules`, `schedules` and `rulesLoaded` and stopped; no re-check tick
    could be waiting either, because `recheckMatters` decides by reading the very state that had
    not arrived. So a schedule or a daily limit on an app opened inside the window did not fire
    until the user left the app and came back — which for a scheduled app is the whole block.

    Same family as 29 (an answer that stopped being asked for) and 30 (a grace measured against a
    clock the measuring resets): not a wrong answer, a question nobody asked a second time. Closed
    by `redecideAfterRulesArrived`, with `pkgToRedecide` pure and tested.

    **Grep for: a flag that flips from "not ready" to "ready" with no handler on the transition.**

34. **A rule that fails safe for one caller may fail open for the next one.** `refreshPackageSets`
    let `realBrowserPackages` be empty deliberately, and said why: an empty set "costs only the
    blunt block, never filtering". True when it was written. Since v1.139 and v1.142 that same set
    gates the **danger-zone hour** and the **DNS-filter browser shutdown** (the latter removed
    22 Oct 2026) — `BlockDecision`'s two
    top layers, both requiring `isRealBrowser`. One swallowed PackageManager failure at connect
    therefore switched off two whole protections for the life of the service, silently.

    The set may still legitimately be empty. It may no longer be *assumed* empty on the strength
    of one reading: `isRealBrowserPkg` re-detects, throttled, the way `isLauncherPkg` has since
    v1.96. **Grep for: a comment justifying a permissive default by naming its cost, where the
    list of callers has grown since.**

35. **A loop that re-arms itself from inside its own error handler is one throw from gone.**
    `recheckRunnable` re-posted itself as the last line inside `guarded("recheck")`;
    `heartbeatRunnable`, forty lines away, re-posts *outside* its guard. One swallowed throw and
    the 30-second mid-use loop ended for good, taking limit crossings, schedule starts, Pomodoro
    flips and stale-cover releases with it — until the next foreground change happened to re-arm
    it. The re-post now lives outside the guard, and a swallowed error re-arms rather than stops:
    a repeating error costs a wake every 30 seconds and is reported on the way past, where the
    alternative was mid-use blocking silently ending.

    **Grep for: `postDelayed(this` inside a `guarded {` or `runCatching {` block.**

36. **A job outlives the moment it was started for, so every one of them is cancelled on
    screen-off.** `shortsScanJob` was the one thing `onScreenOff` never stopped, so locking the
    phone mid-Shorts let a scan finish *after* the whole cleanup had run and raise a cover with
    nothing left to take it down — stranded over whatever was on screen at the next unlock (v1.98).
    The Shorts *exit* added 30 Aug 2026 is the same shape with a sharper edge: left running, it
    would go on pressing BACK into a phone that had just been locked.

    `onDestroy` needs no equivalent list — every job is launched on `scope`, and it calls
    `scope.cancel()`. Screen-off is the case that has to name them one by one, because the service
    keeps running and nothing structural catches an omission. **`CodeShapeTest` now enforces it:
    every `@Volatile private var …Job: Job?` in the watcher must appear with `?.cancel()` inside
    `onScreenOff`.** Adding a job and not listing it there is precisely the mistake it catches, so
    a new job belongs in `onScreenOff` — never in the test's exceptions.

37. **Waiting to be told is not the only way to know.** Every liveness signal this app had was a
    *push*: an event arrived, or it did not. An absence is weak evidence — an idle phone produces
    exactly the same silence as a dead watcher — so the "bound but deaf" detector needed two hours
    **plus** fifteen measured minutes of use **plus** usage-stats permission before it dared speak.
    `ProtectionState`'s own comment called those *"hours during which the app cheerfully reported
    Protection active and blocked nothing."*

    The watcher can simply **ask**: on a lit, unlocked screen, `rootInActiveWindow` is a question
    only a service the framework is still talking to can answer. Five failures in a row is about a
    quarter of an hour, needs no permission, and is direct evidence rather than an inference from
    nothing happening.

    Three rules make it safe, and each is an older invariant applied here:
    - **Every "can't tell" passes** — screen off, keyguard up, no `PowerManager`. Invariant 4.
    - **It costs nothing when healthy.** The probe runs only inside the heartbeat branch that has
      already seen several minutes of silence, so a working phone makes no extra binder call at
      all. The rule that a repair may not cost battery is met by construction, not by argument.
    - ⚠️ **A successful nudge must never clear the streak.** The nudge fires on the same
      three-minute schedule as the probe watching it, so letting it reset the count would mean the
      count could never reach two. That is invariant 30 exactly — *a threshold measured against a
      clock the act of measuring resets* — and it is the second time that shape has appeared in
      this file's own repair machinery.

    **The standing question this comes from, worth asking of any check: is it waiting to be told
    something it could go and ask?**


44. **The thing that knows a fault is over must be what ends it.** `OutageLog.end` had exactly one
    caller, `ProtectionWatchdog.checkAndNotify`, and that had six of its own — boot, the worker,
    the alarm, the notification listener, the tile, the app's resume. **Not one of them was the
    watcher.** So an episode stayed open until an *outside* observer happened to run, and all of
    those but the 25-minute alarm are WorkManager jobs — including `scheduleStalledRepeat`, the
    five-minute re-check — on a phone reporting `workerSilent: 140` and climbing.

    `outageMin` was therefore not how long blocking was down. It was **how long until something
    noticed it was back**, and the difference went into the total the owner is shown: three
    episodes on 4 Sep 2026 ran 15, 36 and 55 minutes against detection times of 2, 7 and 10.

    `onServiceConnected` firing *is* blocking coming back, known instantly and for free, and the
    heartbeat hearing an event again *is* the end of a deaf spell. Both now close the episode
    themselves (`ProtectionWatchdog.noteWatcherAlive`, `EndedBy.REBOUND` / `HEARTBEAT`).

    ⚠️ **It must not re-read the state to confirm what it already knows.** `checkAndNotify` would
    land on the `bindPending` grace — the process is seconds old at exactly that moment — and
    defer to a `scheduleRecheckSoon` WorkManager job, which is the throttled path the change
    exists to stop depending on. Same family as invariant 11: *do not ask an async source for a
    fact you are already holding.*

    **The standing question: when this ends, what is the first thing that knows — and is that what
    stops the clock?** An instrument whose resolution is coarser than the thing it measures
    reports its own latency as the phenomenon, and it looks like data the whole time.

    Two shapes to grep for: **a duration whose end is decided by a poller**, and **a measurement
    taken by everything except the component that owns the fact.**

45. **A fallback may not be written only by the component it is a fallback for.** Four snapshots
    (`RuleSnapshot`, `StrictSnapshot`, the keyword set, `ScheduleSnapshot`) defend the window
    between a bind and Room’s first emission, and every one of them was written from a single
    place: the accessibility service’s own `combine` collector. The watcher on the owner’s phone
    dies around thirty times a day, so anything he changed while it was dead — a newly blocked
    app, a Strict session, a word — reached Room and nothing else, and the next bind enforced the
    previous state through the exact window the snapshot exists to cover. `NewAppWatcher` and
    `PackageInstallReceiver` write rules from outside the service entirely.

    Fixed by `Snapshots`, registered from `BlockerDatabase.get` and driven by Room’s
    `InvalidationTracker`: the snapshot is now a consequence of **writing**, not of watching, so
    a future writer cannot forget it — there is nothing to remember. `CodeShapeTest` compares the
    watched-table list against the tables the refresh actually reads, so a fifth snapshot cannot
    be added quietly to the old shape.

    **The standing question: if the component that writes this value is the one that fails, what
    is left holding it?** Same family as invariant 11 and the report-sanitiser check — a value
    built correctly in one place and silently absent one step later.

    A second half of the same day’s finding, worth its own line: **a count of entering a
    defended window is not a fault.** `unreadyDecisions` was reported `good = false` while the
    Diagnostics screen, in a different file, called the same number "moments survived, not
    moments lost" — the correct sibling forty lines away, again. The counter is now split:
    `UNREADY_BLIND` (the window entered with an empty snapshot) is the fault; the plain count is
    a number.

46. **A summary of a measurement inherits the measurement’s caveats.** Invariant 44 split outage
    durations into ones the watcher timed itself and ones a poller closed, put the distinction on
    every line of the episode list — and left the one-sentence total ("unprotected for 19 h 34 min")
    as a flat figure with no note on it. That sentence is the one the owner reads and the one that
    got quoted back at him. `EndedBy.SELF_TIMED` and `OutageLog.Totals.timedMs/timedCount` now name
    the share that is a measurement; the fact says "treat it as a maximum" while none of it is.

    **The standing question: when a number is qualified, what else prints it?** Grep for the value,
    not the caveat — the caveat is exactly what the second copy is missing.

    Also here: **`reboundWake`**, the instrument that decides whether the ~15-20 min recovery is
    fixable. Warm = our process was already awake when Android rebound the watcher, so something
    woke it and the reconnection followed (a lever the app can pull itself); cold = the bind
    created the process and Android acted alone. Recorded only on a `REBOUND` that closed a real
    episode — on every bind it would be dominated by boots and updates, which are not recoveries.
    Same rule as `recordReviveOutcome` behind `canObserveEvents()`: a state where the answer is
    not knowable is not evidence.

47. **A null system service is not an answer about the thing it reports.** `canObserveEvents` and
    `probeScreen` each worked out "is this screen state judgeable" for themselves, four lines
    apart, and both got the same half wrong: a null `PowerManager` correctly meant *cannot tell*,
    while `km?.isKeyguardLocked != true` read a null `KeyguardManager` as **not locked** and went
    on to judge. The KDoc directly above already said *"every can't-tell passes"*. One rule, two
    copies, the wrong one in the same expression as the right one — `CoverGate` and
    `profileRowIsBad` were both extracted for this exact shape.

    It gates `recordReviveOutcome`, so it decides `revivesHelped` — the number that showed the
    self-repair is real. Scoring `futile` because a service was missing is the failure that
    KDoc exists to prevent, arriving through the door beside the one it was watching.

    `screenIsJudgeable(interactive, keyguardLocked)` is now the only copy, both nulls reach it
    **unflattened** (flattening at the call site was the bug), and `CodeShapeTest` fails the
    build if anything in the watcher reads those two properties outside the accessors that pass
    them straight through.

    **The standing question: for every `?:` and `?.x != y` on a system service, is the fallback
    an answer or an admission?** Enumerate the nulls in one expression together — the sibling is
    where the inconsistency lives.

    Found in the same pass, in code an hour old: `timedCount` counted a self-timed episode whose
    duration was unknowable (`-1` across a reboot) as a measurement, so the report could have
    said "36 min over 3 of them" with only two ever measured. `OutageLog.countsAsTimed` is the
    rule, and it had **no guard at all** until reintroducing the bug showed nothing went red.

48. **The size of a fault is not its cost, and only one of the two is worth alarming anyone with.**
    `OutageLog` measured stoppages in wall-clock minutes from the first version, and every
    conclusion for a week — including three releases and a plan — was aimed by that number. On
    6 Sep 2026 the owner asked why every change was measurement rather than a fix, and checking
    that answered it: **every stoppage on record happened on a phone nobody was touching.** 61
    minutes, 191, 1181, all `usedMinutes 0`; the 351-minute one was caught by the detector that
    needs fifteen measured minutes of use, and took nearly six hours to accumulate them. Android
    sleeps the process with the phone and rebinds on wake. A blocker that is off while nobody is
    using the phone has not failed.

    `Episode.usedDuringMin` is the cost, taken by `OutageLog.end`'s caller **at the close**,
    where both ends of the window are known — the report-time reading spanned the wrong range
    entirely (`usedMinutes 0` measured across the one minute since the phone woke). `UNKNOWN_USE`
    is -1, never 0, because zero here reads as "this one was harmless"; `usedCount` exists so
    "nothing measured yet" cannot render as "nothing lost".

    **The standing question: for every number this app reports, is it the size of the problem or
    the harm it did?** Grep for totals that sum a duration and ask what was happening during it.

    Also here: `BootAudit`, because `boots` looked like evidence our start-up had run and is
    Android's own `Settings.Global.BOOT_COUNT` read on demand — it says nothing about us. And
    `HealthFacts.lastSendSucceeded`, after `queueFact` read "an attempt happened" as "the attempt
    failed" and printed *could not be delivered* in red under *the last report was delivered*.
    Invariant 47's sibling shape, for the second release running.

49. **Enforcement had exactly one source of truth about what is on screen, and it is one Android
    can stop feeding.** Every cover in this app is raised in reaction to an accessibility event.
    When the framework stops delivering them — `aliveButDeaf`, four of six stoppages on 2 Sep
    2026 — the process is alive, the overlay works, the rules are loaded, and nothing blocks.
    From the inside every instrument reads healthy, because from the inside it *is*. That is the
    failure the owner has been reporting since the beginning and the one nothing here could see.

    `UsageTracker.currentForegroundPackage` is a second channel — the system's own record, not
    our binding — and `coverBlindly` runs it through the ordinary `handleAppBlock`. **It decides
    WHAT is in front and never WHETHER to block it**: a second verdict would be a second copy of
    every rule in the app, which is the shape that produced a finding in every release this week.

    Gated on a silence spell AND `canObserveEvents()`, so on a healthy phone it never runs —
    costing no extra battery is a hard constraint, and a binder query per minute for an answer
    the event path already gave would break it. `CodeShapeTest` pins both gates and the single
    call site.

    **The standing question: what does each defence depend on, and what happens to it when that
    thing stops?** A layer whose only input can be switched off by someone else is not a layer.

50. **A fault judged on a lifetime counter can never clear, and one that cannot clear is not a
    fault.** `deafSpells` is a lifetime total. The cause was closed in v1.153 — a declined cover
    now books its own return — and the single spell recorded before that kept *"Times it went
    quiet after a block was dismissed: 1"* red at the top of **worst first** in every report
    since, displacing things that were actually wrong. It is judged on today's count now, with
    the lifetime figure kept as context.

    Third instance in two days of one shape: a warning that outlives its cause. The others were
    the restart window (defended since the snapshots, still printed as a fault) and *"could not
    be delivered"* (printed about a channel whose last send succeeded).

    **The standing question: for every `good = false`, what has to happen for it to go away —
    and can that thing actually happen?** If the answer is "the counter would have to decrease",
    it is history rather than a finding. Checked in the same pass and left alone: `bindDeferrals`
    resets when the watcher binds, `shortsBlind` is already `null`, and `quickSharePercent` is a
    cumulative quality average where a lifetime verdict is the honest one — `blockSpeedToday` now
    reports beside it so a slide is visible without making the verdict flip on a handful of
    covers.

51. **A duration anchored to the monotonic clock must refuse to start before the clock did.**
    `OutageLog.begin` computed `startedRt = nowRt - (now - startedAt)` and clamped the *gap*,
    not the result. `startedAt` is the last event in wall clock and after a restart it routinely
    predates the boot, so the anchor landed below zero and `end()` measured from before the
    phone was running — **reporting the hours it spent switched off as hours he was
    unprotected.** Neither existing guard sees it: `rebooted` compares the boot count at open
    with the one at close, so it catches a reboot DURING an episode and not one before its
    start; `blame` only says BOOT within `BLAME_WINDOW_MS` of the boot, which an overnight
    shutdown is not. `bootedAt` was already computed in that function, for `blame`, and unread.

    Clamped, and the clamp is *reported* (`fromBoot`, rendered `down=348min+fromBoot`): "at
    least this long, and it began before the phone did" is a different claim from a measurement.

    **The standing question: for every stored `elapsedRealtime`, what makes it meaningless, and
    does the reader check for that or only for the obvious half?** Checked clean in the same
    pass and recorded so nobody re-hunts them: `QuickSession` (bootCount + wall fallback via
    `SessionClock`), `ProtectionPulse` (`last_run_boot`), `GuardedDeadline`, `UpdatePause`.

    Found beside it: **`onServiceConnected` re-armed the alarm alone**, so the periodic check and
    the update check were repairable only by `BootReceiver` or by the app being opened — the two
    rarest events — while a rebind, the commonest by far, could not touch them, on a phone whose
    reports say `workerSilent: 185`. `ProtectionAlarmReceiver`'s KDoc had listed the three entry
    points as equivalent for two releases. Now `ensureScheduled`, pinned by `CodeShapeTest`.

    ⚠️ **Not a bug, and the wrong conclusion is one report away:** `ACTION_BOOT_COMPLETED` is
    delivered only after the FIRST UNLOCK on a file-based-encryption device, so nothing of ours
    runs between a restart and that unlock. That is harmless — a locked phone cannot be used, so
    there is nothing to block — but a large `bootHeard` lag is going to look exactly like a
    fault. Read it against `outageUsedMin`, never on its own.

52. **An instrument must be visible in the case it was built to explain, and must not judge
    before the thing it is judging could have happened.** Both halves broken in `BootAudit`, one
    day old, found the first time a restart actually went well.

    **Invisible:** `bootHeard` reached the report as a context field only, and a *profile* report
    — the one filed on every app open — carries `PROFILE_CONTEXT_KEYS` and nothing else. A
    restart that WORKS produces no stoppage report, so the number built to answer "did our
    start-up run after a reboot" could only ever be seen when it had not. The plan for it said to
    add a health fact; half the plan shipped. Health facts ride on every report shape, which is
    why they are where a standing question belongs.

    **Premature:** `noteRun` judged on first sight. Android binds an enabled accessibility
    service early, so `onServiceConnected` reaches it before `BOOT_COMPLETED` is delivered — and
    on a file-based-encryption phone that broadcast waits for the first unlock, hours later.
    `bootsMissed` would have climbed on **every restart** and reported the exact opposite of the
    truth. `judge()` now returns `WAIT` until the receiver has had two minutes, and `WAIT` has to
    stay reachable: a verdict taken before the event could have happened is a guess with a number
    attached. Same rule as `recordReviveOutcome` abstaining on a dark screen.

    **The standing question for any new instrument: in the case you most want it to describe,
    which report carries it — and could it have answered before the answer existed?**

    **The same finding one level up, found by asking it of every instrument rather than one:**
    a *profile* report is filed on every app open — including on a phone where nothing has
    gone wrong, which is exactly the phone whose counters say whether the last fix worked —
    and it carried `PROFILE_CONTEXT_KEYS` alone. So `blindLooks`, `revivesHelped`,
    `graceRecovers`, `bootHeard` and the outage totals were all visible only beside a
    stoppage. `appContext(takeReading = false)` fixes it: everything in that map except four
    fields is a prefs read costing nothing, and the whole map had been gated behind the one
    expensive call it contains.

53. **A remedy may not count its own attempts as its results.** `blindLooks` counted the blind
    fallback *running* — which it does once a minute for as long as a silence spell lasts,
    whether or not there was anything to block. So it climbs on a phone the net has never once
    helped, and it had already been written down, in a message to the owner, as **the acceptance
    test for the whole fix**: "if it climbs, it is catching moments that used to be unprotected".
    It would not have been.

    That is `revives` for the second time — 67 successes out of 67 while the fault it treated
    carried on for weeks — committed inside the counter built to judge the *replacement* for
    `revives`, by the same person who had just written that lesson down twice. Knowing the shape
    is not the same as checking for it.

    `BLIND_COVERS` is the outcome: a cover that was not up before the blind decision and was
    after it. Read as a pair with `blindLooks`, never alone.

    **The standing question for every counter: does this measure what the code DID, or what it
    ACHIEVED — and which one did I promise somebody it meant?**

54. **Two halves of the app may not answer the same question with different numbers.**
    `ProtectionAlarmReceiver` treated 25 minutes of scheduler silence as the worker having
    stopped — counting a spell and running a full check. `HealthFacts` used an hour of its own.
    So on 6 Sep 2026 a report read **"✅ The background scheduler last ran 51 min ago"** on a
    phone whose silent-spell count was **185 and climbing**: the app calling a state healthy that
    it had already recorded as a failure, about the number that decides how fast a stoppage is
    noticed.

    `ProtectionPulse.SILENT_AFTER_MS` is the one definition, living with the thing that measures
    the silence; `WORKER_SILENT_MS` is now an alias. The test asserts the boundary **against the
    constant, not against a number retyped in the test** — a test with its own copy of the
    threshold is a third opinion, which is the same bug wearing a lab coat.

    Fifth occurrence of one shape this week (`profileRowIsBad`, `lastSendSucceeded`,
    `screenIsJudgeable`, `SILENT_AFTER_MS`, and the `blindLooks` pair). **The standing question:
    for every threshold, who else decides the same thing — and does a test compare them, or does
    it just repeat one of them?**

55. **A comment asserting two things agree is not agreement, and one asserting they agree while
    they do not is worse than no comment.** `HealthFacts.QUIET_WITH_USE_MIN` said it "matches
    `ProtectionState`'s own stale window rather than inventing a second opinion — if the
    watchdog would not call this stalled, a report must not call it broken". Two separate things
    were wrong with that.

    The **use** half really was meant to match and did — as two literal `15`s in two packages
    with nothing comparing them. Invariant 54 is what that becomes when one of them moves.
    `HealthFactsTest` compares the constants now; a test carrying its own copy of the number
    would be a third opinion.

    The **window** half was simply false. The watchdog needs `STALE_AFTER_MS` — two hours —
    before quiet means anything; the report spoke at fifteen minutes. So it could call blocking
    broken in a state the watchdog calls OK, at one eighth of the threshold, under a comment
    saying that must never happen.

    **The divergence is KEPT**, and that is the interesting half. Describing is not concluding:
    the two hours is the bar for *acting*, set high because a false alarm there is expensive,
    while quiet paired with real use is the one signal that separated a stoppage from a phone on
    a table — the finding this whole month turned on. Suppressing it for two hours to satisfy a
    comment would have hidden it. `QUIET_ONLY_DESCRIBES` marks the difference as intended so a
    future reader cannot quietly "fix" either number.

    **The standing question: when two thresholds differ, is that drift or design — and which one
    does the code say?** Both need a test; only one of them needs the numbers to be equal.

56. **A fallback that cannot tell a fault from an ordinary quiet screen must not charge for one
    every minute.** `coverBlindly` was armed by three minutes of silence with the screen on, and
    re-ran every heartbeat tick for as long as the silence lasted — including the whole time the
    owner reads something static, which is not a fault at all. Nothing in the app can distinguish
    "the framework stopped talking to us" from "nothing on screen has changed"; that is inherent,
    and it means the cost has to be justified for the innocent case, not the guilty one.

    The repeat bought nothing even in the guilty case: **a page cannot change without an
    accessibility event, and a silence spell is the absence of those**, so a second scan of the
    same screen can only find what the first found — at the price of a full node walk. The
    foreground package changing IS new information, and it is precisely what a deaf watcher
    misses, so the scans follow the package (`lastBlindScanPkg`) rather than the clock. The
    usage-stats read stays per tick, because that is how the change is seen at all.

    ⚠️ Added by me two days earlier, against a **locked** constraint ("keep the battery as it
    is"), without measuring. The gating that made it safe on a healthy phone — a silence spell
    and a lit screen — was reasoned about only for the phone that is broken.

    **The standing question for anything periodic: what does this cost on the phone where
    nothing is wrong, and how often is that phone in the state that triggers it?**

57. **Two counters read as a pair must count the same kind of thing.** Invariant 56 moved the
    blind fallback's scans behind "the foreground app changed" and left `BLIND_LOOKS` on the
    clock. So `blindLooks` counted minutes of quiet while `blindCovers` counted screens, and the
    pair built as the acceptance test for the whole fallback would have read **"looked 500
    times, covered twice"** on a phone where it looked at five screens and covered two of them —
    the net dismissed as useless on the strength of a number measuring how long the owner read an
    article. Invariant 53 again, one hour later, in the other half of the same pair.

    ⚠️ **And the check written to guard it could not fail.** It asked whether `firstLookHere`
    appeared anywhere before the record — and the flag is *declared* before it either way, so it
    passed against the bug. Same class of hole as the check satisfied by a commented-out call
    (invariant 45). It is structural now: the gate must open before the record and not close in
    between. **Third check this week that needed the bug put back before anyone knew it was
    ornamental** — that step is not a formality, it is the only thing separating a guard from a
    comment that compiles.

    **The standing question: when a fix changes what one counter counts, what is it compared
    against — and does that still count the same thing?**

58. **A latency that contains a deliberate wait is not a latency, and a percentage taken over
    several pipelines is not a speed.** `BlockLatency`'s stopwatch starts at the accessibility
    event and stops when the cover is up. The debounced page scan then does *nothing at all* for
    250ms — up to ~950ms across a burst — so that the page has stopped changing before it is read.
    That wait is inside every number that path records: **a settled cover cannot reach the fastest
    two buckets however quick the code is**, and the fastest is unreachable by construction.

    The arithmetic was already written down, in this object's own KDoc: *"the page scan's own
    debounce caps at 700ms, so a block under a quarter of a second came from the undebounced
    address-bar path."* The conclusion was never drawn. One blended percentage over three paths
    does not measure how fast blocking is, it measures **which paths the owner happened to use** —
    a day with more browsing lowers it with nothing in the app having changed. That is what the
    82% → 77% "slide" was, and it was quoted to him as blocking getting slower.

    ⚠️ **Invariant 50 examined this number a day earlier and deliberately kept the lifetime
    verdict**, on reasoning that was sound for what it knew: a cumulative quality average should
    not flip on a handful of covers. What it did not know was that the population was a mixture in
    which one path can never score. **A judgement that is right about the statistic can still be
    wrong about the population** — when a metric is defended, check what is actually inside it.

    Now: `BlockLatency.Path` (INSTANT / SETTLED) with its own counters, the verdict taken from
    INSTANT alone, the settled share reported beside it so the wait is named rather than hidden,
    and `MIN_FOR_VERDICT` so a share over a handful of covers is reported and not judged — at
    n=18 one cover is five and a half points, which is the entire difference that was quoted.
    `BlockLatency.Start` pairs the instant with its path in one value **so a duration cannot be
    recorded without saying which pipeline it came down**; a `path` argument with a default would
    have been smaller, and would have been forgotten by the next caller with nothing failing.

    **The shape to grep for: a threshold applied to a number whose population is not one thing.**

59. **A section may not contradict the section printed directly above it.** A profile report
    opened with `### What looks wrong here` and two ❌ lines, then said *"Nothing is wrong here"*
    four lines below. Both halves were individually right — the crosses are `HealthFacts`, the
    all-clear is `profileIsClean`, and they answer different questions — but the reader gets one
    document, and that sentence was written when nothing could precede it. Profiles started
    carrying health facts in v1.160; the prose did not move with them.

    ⚠️ **The fix is scope, never a second verdict.** `profileIsClean` and `profileRowIsBad` are
    the v1.155 one-rule extraction and stay untouched; "does this report carry any ❌" is asked by
    calling `HealthFacts.problemLines`, which this file already calls in three places. **A fourth
    call is not a fourth copy of the rule** — that distinction is the whole of invariants 54-55.

    ⚠️ **The reason it shipped is a test gap, and the gap is the finding.**
    `DeviceProfileReportTest`'s own `profile()` helper never passed `healthFacts`, so every test in
    the class rendered an empty list and the contradiction was *structurally unreachable* from the
    suite that owns this shape. **When a report shape gains a section, the tests that render that
    shape have to be given one** — a helper's default is a decision about what can be tested.

60. **A periodic job that did not run while nobody was using the phone has cost nothing.** The
    scheduler verdict was `good = false` on any silence past `ProtectionPulse.SILENT_AFTER_MS`.
    That reading is taken when the report is filed, which is when the owner opens the app —
    normally straight out of Doze, which is exactly when a periodic job has not run. So the row was
    red on essentially every report from his phone, and a fault that is always present is one the
    reader learns to skip past. It is judged against real use now, exactly as `quietFact` already
    judges silence: *quiet is only evidence when something was happening.*

    ⚠️ **The window has to be the right one.** `Reading.usedMinutes` is measured over
    `[lastEventAt, now]`, and on a report filed at app-open that spans seconds — reading it against
    a scheduler silent for three quarters of an hour would pair two counters that count different
    things (invariant 57) and turn a real fault permanently grey. Same reader
    (`UsageTracker.totalMinutesInRange`), different range, its own field.

    ⚠️ **Unknown use is not idle.** `totalMinutesInRange` answers 0 when it cannot read the stream
    at all, so the permission is checked before the call and the fact renders as a plain `•` when
    use cannot be measured — never ✅, and never dropped. Invariant 47 in a new place.

61. **A dedupe that happens inside `enqueue` does not make *building* the report free.** The
    profile report is filed from `MainActivity.onResume`, and four comments — three in
    `reportDeviceProfile`, one at the call site — said the repeat cost "one lookup after the first
    send" because the queue dedupes on the key. But `enqueue` can only refuse a report that
    already exists, and constructing one evaluates `healthLines`, which calls `HealthReader.read`,
    which takes its own `ProtectionWatchdog.read` when handed none — **the usage-event walk, the
    most expensive read in the app, on every single app open since v1.148**, thrown away
    immediately afterwards. Against a locked "keep the battery as it is".

    ⚠️ **`watch = null` means "I have no reading", not "do not take one".** That is the whole
    defect in one line, and the comment beside it asserted the second reading.

    ⚠️ **And the shape check made it invisible.** `a profile report … takes no reading` pinned
    `takeReading = false`, which stops *one* of the two walks. It verified the flag while the thing
    it was named for happened by another route on the next line. **A check that names a property
    and tests a proxy for it is worse than no check** — it is the reason nobody looked for six
    days. It now asserts that `BugReportQueue.alreadyHave` is called *before* `fromProfile`.

    **The standing question: for anything skipped by a dedupe, a cap or a throttle — what has
    already been paid for by the time the skip happens?**

62. **A round-trip fixture that leaves a field at its default cannot see that field.**
    `anEpisodeSurvivesTheRoundTrip` compared the whole data class, which is the right shape, but
    built its `Episode` with four of eleven fields defaulted — so `encode` could drop `detectedBy`,
    `endedBy`, `usedDuringMin` or `fromBoot`, `decode` would restore the identical default, and the
    test would pass. `usedDuringMin` is the field answering what a stoppage actually cost.

    This is invariant-by-restatement: `ReportRoundTripTest` had exactly this hole, it was found on
    31 Aug 2026 and fixed *there*, and the sibling serializer one file away was never looked at.
    Both now assert reflectively that no field is left at a default before comparing.

63. **A rule written for one constant set must be grepped for its siblings.** `decode` validates
    `precededBy`, `detectedBy` and `endedBy` against three `ALL` sets in the same way — and only
    `EndedBy.ALL` carried the ⚠️ comment and only `everyEndingIsDecodable` tested it. Adding a
    constant and forgetting its set is not a compile error and not a crash.

    ⚠️ **`Preceded` is the one that lies in the dangerous direction.** A missing `DetectedBy`
    decodes to `UNKNOWN`, which admits it does not know; a missing `Preceded` decodes to
    `NOTHING`, which *asserts nothing had just happened* — and `after=update` is the whole
    evidence for the update hypothesis, the thing that showed installing v1.160 cost a 33-minute
    stoppage. `BlockLog.Window.ALL` is the same shape, checked and left: a wrong value there
    renders as `na` in a diagnostic line and decides nothing.

    This is the doc's own opening diagnosis turned on itself for the sixth time — *"the rule had
    been written down as a fact about one screen and never grepped for."*

64. **Two lists that answer the same question are one list.** `KEYWORD_SCAN_EXCLUDED` names the
    screens that must never be keyword-scanned, because Settings → Apps lists every app installed
    and a blocked word that is also an app name would cover the screen the owner manages his phone
    from. It held AOSP's two, `com.android.systemui` and `com.android.settings`. Twenty lines below
    it in the same companion object, `GUARD_PACKAGES = GuardPackages.GUARD` already knew that
    **Xiaomi routes app management through `com.miui.securitycenter`** — and said exactly that in
    its own KDoc, because the uninstall guard had already been through this.

    So on the owner's own phone, MIUI's app-management screen and all eight package installers were
    keyword-scanned. Sharper during an armed danger hour: `danger_words.txt` is 353 deliberately
    ordinary words matched against **every** app for an hour, and a list of every app on the phone
    is the likeliest place for one of them to appear — the block screen landing on the screen he
    would need to fix it.

    ⚠️ **This is the doc's opening diagnosis, verbatim, for the seventh time**: *the rule had been
    written down as a fact about one screen and never grepped for*, with the correct sibling
    implementation a few lines away in the same file. Derived from the guard's set now, with a
    `CodeShapeTest` that fails on a second list of package literals.

65. **One guard per independent side effect.** `Snapshots.refresh` recomputes the four fallbacks
    that are *the only enforcement* between the watcher binding and Room's first emission — and it
    wrote all four inside a single `runCatching`. A throw reading the first (a DAO query, a corrupt
    row, a disk error) silently skipped the other three and logged one line that did not say which.
    Three snapshots going stale because the first read failed is the exact bug `Snapshots` was
    built to end, arriving through a different door.

    ⚠️ **The lesson was already written down, two files away, in the code that learned it.**
    `BugReportSender.appContext`: *"Each field is read on its own. This used to be one runCatching
    around the whole map, which meant ONE throw among ten calls produced an empty map with nothing
    to say why — and that is exactly what happened."* Never grepped for. Eighth occurrence.

    **Enumerated rather than fixed in one place**, per the method above: every `runCatching` in
    `data/` and `service/` holding more than one independent commit. Three candidates, and the
    other two are correct — `BootAudit.noteRun`'s three `.apply()` calls are mutually exclusive
    arms of a `when` over an enum, and `BugReportQueue.migrate`'s two are one migration whose
    partial completion is harmless and documented. **A second finding did come out of the sweep:**
    `buildWeekly` promised in a comment that the week marker is written "whether or not the enqueue
    took it", which was true for an enqueue returning false and false for a throw — so one failed
    reading made the whole expensive weekly build run again on every app open for the rest of the
    week, refused by the dedupe each time. Invariant 61 with a throw in place of the dedupe.

    ⚠️ **And the check written for this one fired on the correct code.** Its first version matched
    "the whole body wrapped in one `runCatching`" with a regex that also described the one
    legitimate guard around `BlockerDatabase.get`. Counting guards against writes is the honest
    version of the same question. It failed loudly rather than passing for the wrong reason, which
    is the only reason it was caught — **fourth ornamental-or-wrong check this week**.

    **The shape to grep for: a `runCatching` whose body contains two things that would still be
    worth doing if the other one failed.**

66. **A fast path may skip work; it may not also lower the standard of evidence.** The site fast
    path added the same day (invariant 58's release) reads the address first and blocks from the
    host alone, never touching the page — that is the saving. But `rememberedBrowserAddress`
    answers from memory when the toolbar is hidden, and that memory is valid for `URL_MEMORY_MS`,
    ten minutes. So the new order let a **recalled** address raise a cover **with no page text
    beside it**, which the old order made unreachable by accident: a blank page returned before the
    filter ever ran.

    Two failed measurements at once — a toolbar that could not be read and a page that could not be
    read — producing a positive verdict. Invariant 4 forbids exactly that, and the reorder walked
    straight past it while the diff looked like a pure optimisation.

    ⚠️ **Found by auditing my own change from the same day**, which is where this project's bugs
    keep coming from: the reorder was reviewed for what it *removed* (a discarded page walk) and
    not for what it *newly allowed*. `rememberedBrowserAddress` returns an `AddressRead` now, and
    only `live = true` may answer alone; a recalled address still reaches the full `check` with the
    page text beside it, exactly as before the fast path existed.

    **The standing question for any fast path: what did the slow path require that this one does
    not — and was that requirement load-bearing?**

67. **The address layer was blind to every non-Latin search, and the matchers it rests on had no
    tests.** A typed search reaches the address bar percent-encoded in UTF-8, so an Arabic term
    arrives as `%D8%B3%D9%83…`. `spacedUrl` restored `+` and `%20` — the spaces multi-word entries
    need — and handled nothing else, so every other escape passed through as raw bytes that no
    pack word matches and that `normalizeArabic` cannot fold, because there are no Arabic
    characters left in it to fold. **The app ships in Arabic.**

    The cost is not that such a search is unblocked — the page-text walk still catches it once the
    results render — it is that the *address* layer, which exists to answer sooner and to answer at
    all when a page cannot be read, could only ever answer for Latin text. `spacedUrl` decodes now,
    with `+` replaced **before** decoding because `+` means space while `%2B` means a literal plus.
    The decoder is total: a stray or truncated escape is left as it stands, invalid UTF-8 becomes
    the replacement character, and it cannot throw on the blocking path.

    ⚠️ **`spacedUrl`, `containsWord` and `normalizeArabic` had no direct tests anywhere** — only
    incidental coverage through `check`. They are the lowest-level rules in the whole blocking
    decision, and **`containsWord` is shared with the watcher's off-switch guard**, whose own KDoc
    is the reason it is `internal` ("Files" must not fire inside "Profiles"). Two subsystems
    resting on one untested primitive. Pinned now, including the case the loop could have got
    wrong: a rejected glued match must not stop the search before a later clean one.

    **The shape to grep for: a transformation applied to one alphabet's worth of input.**

68. **A string the app reads back must not change with the phone's language.** `"%d".format(...)`
    is Kotlin's shorthand for `String.format` and takes the **default locale** every time. The
    weekly report's label is built that way — and it is not prose, it is the report's **dedupe
    key**, its `weekOf` field, and the input to `weeksBetween`, which parses it back with
    `toInt()`. Under a locale with Arabic-Indic digits it renders `٢٠٢٦-W٣٦`: the key changes shape
    under the queue's feet, and the parse throws, so the skipped-weeks count silently reads 0.
    **Proved, not assumed** — `LocaleSafetyTest` asserts the premise first, and `%d` really does
    render `٢٠٢٦` under `ar-EG-u-nu-arab`.

    Arabic shipped in v1.141 and the owner has never switched to it, so nothing in this app has
    ever run under such a locale. The lesson was written down during that release — *`%d` rendering
    ٠١٢٣* — as a fact about layout strings, and never grepped for. Ninth occurrence.

    ⚠️ **The split that matters is what the string is FOR**, not where it lives. Every `%d` in
    `ui/` — the clocks, the durations, the counter — is deliberately left on the default locale,
    because a localised digit is the *correct* answer for something a person reads. `Locale.ROOT`
    belongs only where the app reads it back.

    ⚠️ **`PinStore.hash` uses the same `"%02x".format(byte)` and was deliberately NOT changed.** If
    `%x` localised, the stored hash would depend on the phone's language and a language change
    would lock the owner out of his own PIN — and "fixing" it afterwards would lock him out again,
    because the stored value is already whatever it is. It does not localise: `java.util.Formatter`
    applies localised digits to decimal conversions only. **That is now a test rather than a
    memory of the JDK source**, pinning the property `PinStore` rests on without touching a stored
    format. Reading a value out is the safe way to settle this; rewriting it is not.

    **The shape to grep for: a machine-readable string built with a human-readable formatter.**

69. **Two paths to the same verdict must be given the same evidence.** `checkUrlAdult` has always
    taken `learnedDomains` — the hosts this phone established for itself, from two different
    browsers — and the undebounced address check has always passed them. `check`, the full
    debounced scan, **never had the parameter at all.** So a learned host was blocked while the
    toolbar could be read and *not* blocked when it could not, which is precisely the case the
    debounced scan exists to cover. An under-block, in the one feature built to catch what the
    shipped lists miss.

    ⚠️ **The boundary is the point of the fix, not an afterthought.** They are forwarded to the
    **host branch only**. Learned hosts match as a plain substring, so running them over page text
    would cover any page that merely names the site — the over-block this file has already been
    trimmed three times to remove, and the reason the no-address fallback deliberately gets the
    shipped domain list and not this one. Both halves are pinned: the two paths agree on an
    address, and a page that only mentions a learned host is still not covered.

    ⚠️ **This was seen and deferred twice in the same session** — recorded under invariant 65's
    sweep as "older than this change and left alone rather than quietly widened". That was right
    while it was a side effect of a different change and wrong once it was the subject: *do not
    widen blocking in passing, but do not let "not now" become "not ever" either.* The deferral
    only worked because it was written down.

70. **A state read as a choice still has to be timed.** `checkAndNotify` answered OFF with a
    notification and nothing else, on the reasoning that a switch the user turned off is the user's
    business. That holds for exactly the cases where the user turned it off. On 10 Sep 2026 (report
    #118) the switch was found OFF after fourteen hours with no sign of the watcher and six restarts
    in a day — and the stoppage history, the one record built to find the cause of his outages, had
    not a line of it. If the phone is what turns it off, that was the largest gap of the week, and
    it was invisible because it had been filed as a decision before anyone asked who made it.

    `SwitchOffLog` now times every observed OFF period, **apart from `OutageLog`**: those totals
    judge the app's self-repair, and averaging a switch into them would make both meaningless. The
    lines are merged into one time-ordered list (`StoppageHistory`) because the question the list
    answers is about time. `onDestroy` records what was in front at the unbind — Settings with the
    screen on, a dark screen, another app — which is the only moment that is knowable, and
    `how=not-running` is the case that started this: no unbind belongs to the period, so it went off
    while nothing was running. A restart mid-period is a floor from the boot, not an unknown: a
    watcher that had come back in between would have closed the period itself. `begin`/`end` hold
    the same lock as the outage log, and `CodeShapeTest`'s invariant-37 check covers both files.

    ⚠️ **It sees only what a check sees.** A period opens when something runs the watchdog while
    the switch reads OFF, so the few-second repair toggle usually leaves no line — correctly.

    ⚠️ **15 Sep 2026: the unbind turned "don't know what was in front" into "not Settings".** The
    watcher passed `settingsInFront = lastForegroundPkg?.let { … } ?: false`, and that cache is empty
    after the screen goes off and after a bind whose first look found only the launcher. So a switch
    that went off in that state, with the screen on, filed `how=elsewhere` — which this file reads as
    "not the toggle" — about a moment nobody saw. It is null now, which `classify` already reads as
    `unknown`. `CodeShapeTest` fails the build on a default in that argument, and `SwitchOffLogTest`
    pins "screen on, front app unknown" as unknown.

    Same family as invariants 26 and 31 (instrument the interval, not the crossing), one step
    earlier: before an interval can be measured it has to stop being classified as not-a-fault.
    **The shape to grep for: a branch that answers a state with a notification or a log line and
    no record of when the state began.**

71. **A counter has to be re-judged when the fault it counted gains a remedy.** `deafSpells` counts
    declines past the short grace — the blocked app still in front after "Got it". It was red
    because the watcher used to stop watching after one. v1.153 made every decline book its own
    return (`bookGraceRecheck`), and the re-check re-covers apps (`handleAppBlock`) and pages
    (`scheduleWebScan`) alike, so the event still happens and the failure it stood for does not.
    Invariant 50 then narrowed the verdict to *today's* count — which kept the row red on every day
    the ordinary event happened. Report #122 led with it, above the stoppage it was filed about.

    It is `good = null` now and says what happens: how often the app stayed up, and how often the
    return had to put the cover back (`graceRecovers`, today and total). The diagnostics row says
    the same thing in the same words.

    Invariant 50 asked "can this warning ever clear?" This is the prior question: **does the thing
    it counts still mean what it meant when it was made red?** A remedy that works leaves the
    counter climbing; only the verdict should change.

72. **Ask the platform before theorising about it.** By 14 Sep 2026 the stoppage history held 48
    stoppages and 60 deaths, and not one line could say what killed the watcher: `deaf=false` says
    the process died and `after=` what happened just before. Every theory — our own updates, a
    battery manager, a cleaner — was argued from those two fields, while Android had written the
    answer down for every death since API 30 (`ApplicationExitInfo`: reason, subreason, importance
    at death, a description), readable by the app itself with no permission. Nothing ever asked.
    Report #127 made it urgent: across Friday to Sunday nothing of ours ran for about two days, the
    switch ended OFF, and the owner had done none of the things that do that.

    `ProcessExits` reads it. `killedBy=` on every stoppage line is **the first death after the last
    sign of life**, and reports list the phone's own records as `EXITED` lines in the same time
    order. ⚠️ **Read when the episode OPENS**: Android keeps about sixteen records and every
    worker- or alarm-started process that dies during a long outage adds one, so the death that
    began it can rotate out before the close — a list that is full inside the window says
    `+earlier?`. ⚠️ The subreason exists only in `toString()`. ⚠️ The description can name another
    app, so every dotted name that is not the platform's is replaced. `CodeShapeTest` fails if a
    `begin` call stops passing `killedBy`.

    **The shape to grep for: an investigation reasoning about a cause the platform already records.**

73. **Two figures side by side must be measured over the same window, or say they are not.** Report
    #123 carried `off=890min+fromBoot  used=772min`, and its fact said "Off for 14 h 50 min … treat
    it as a maximum … 772 minute(s) of it were while you were using the phone". The length ran from
    a restart early on Sunday and was a *minimum*; the use ran from Friday 16:58, the last sign of
    life, about 49 hours. "Of it" made the second a share of the first, and it was very nearly
    quoted to the owner as 772 of 890 minutes. The outage fact's "Of that" had the same flaw for any
    episode clamped to a boot or broken by one.

    Lines carry `usedWindow=` wherever the length covers less than the use window, and both facts
    name the window the use was counted over instead of calling it a share. Same family as invariant
    46 (two quantities under one sentence) and 57 (two counters over different ranges).

    **The shape to grep for: "of it" or "of that" joining two figures computed by different calls.**

74. **A repair with no verdict is decoration — and so is an ending that cannot tell who helped.** On
    14 Sep 2026 the watcher's process died at 10:45, the stalled alert went up at about 11:02 and
    was seen, and blocking stayed down until the owner opened the app at 16:58, when it came back
    within a second; a worker-started process twenty minutes earlier had not brought it back.
    (Proved, not assumed: `buildWeekly` files on the first resume of an ISO week, and #128 was built
    at 16:58 with the process 0 s old and the watcher unbound.) He chose that the app reopen itself.

    `SelfRestore` does, only for UNBOUND on a lit and unlocked phone, at most every ten minutes, with
    a visible overlay banner first — the background-launch exemption for "display over other apps"
    counts only while one of the app's overlay windows is showing. `SelfRestoreLog` judges every
    attempt: HELPED only when Android rebinds within 20 s, NO_REBIND or NOT_LAUNCHED otherwise, and
    three futile in a row stop it for a day. The same day also exposed the log: that rebind was
    filed `rebound`, the ending read as "Android recovered alone", and `reboundWake` would have
    scored it `cold`. A rebind within 15 s of our own screen resuming is `rebound-after-open` now —
    timed, but never unassisted. `CodeShapeTest` pins both witnesses and both screens' stamps.

    **The shape to grep for: an ending or a success counter that cannot tell "it recovered" from "we
    did something, and then it recovered".**

    ⚠️ **The reopen itself was removed on 22 Sep 2026, at his request** (it took over the screen, even
    during a call; 0 of 14 tries helped) — see invariant 82. The attribution rule stays: his own open
    is still a witness.

75. **A stretch of use ends when use does, not when its app remembers to pause.** The usage walk
    opened a stretch on a resume, closed it on a pause, and counted anything still open to the end of
    the window. So one missing pause — an activity destroyed without one, a phone that went dark or
    shut down — was hours of "use" on a long window. That walk is what the stoppage log calls an
    outage's cost (report #127's `used=323` over 373 minutes could not be cross-checked), what the
    stalled detector waits for, and what screen time and daily limits add up.

    `UsageTracker.StretchWalker` now also closes a stretch on `ACTIVITY_STOPPED` for that app, and
    every open stretch on `SCREEN_NON_INTERACTIVE`, `KEYGUARD_SHOWN` or `DEVICE_SHUTDOWN`. A pause
    arriving afterwards adds nothing, and the app in front at the moment of reading still counts to
    the end. Tested on synthetic event runs (`UsageWalkTest`), including an ordinary run that must
    count exactly as before; `CodeShapeTest` keeps `walkForeground` on the one walker.

    ⚠️ **Corrected 15 Sep, before it shipped: "for that app" was a bug.** Android writes a screen's
    stop AFTER the next screen's resume — pause, resume, stop — so matched by package, every move
    between two screens of one app ended the new screen's stretch within a second. Recorded on the
    API 35 emulator: 23 seconds in Settings (home, Display, back, App info twice) counted as 8. The
    second App info was a second copy of the same `SpaActivity`, whose first copy stopped while it
    was in front, so "is it the same screen class?" alone would still have been wrong. A stop now
    ends a stretch only when it comes from the screen that opened it and that screen never paused; a
    stop that follows its own pause changes nothing. `walkForeground` passes each event's
    `className` for this, and `CodeShapeTest` fails the build if it stops. The recorded run is a test
    in `UsageWalkTest`, beside one case per rule. None of the earlier tests could name a screen,
    which is why all of them passed.

    ⚠️ **Also 15 Sep, also before it shipped: the walk began reading at the window's start.** An app
    already in front when a window opens was resumed before it, so it counted nothing until it was
    left and opened again — the app he was in when a stoppage began, a film still playing at
    midnight. `walkForeground` now reads `LEAD_IN_MS` (two hours) before the window. The walker clips
    every stretch to the window and drops one that ended before it, rather than leaving an empty
    stretch at the edge that `sessionStatsToday` would read as a use. `CodeShapeTest` pins the
    lead-in and its size; `UsageWalkTest` pins the clipping, on the recorded run too. A stretch that
    had already run longer than the lead-in is still missed.

    **The shape to grep for: an interval opened by one event and closed only by its partner, with
    "still open" counted as running.**

76. **The part of the app Android restarts by itself must repair the parts it does not.** With
    Notification access granted, Android restarted a force-stopped AppBlocker one second later
    (`Start proc … for service {…NotificationCountListener}`, API 35 emulator, 14 Sep 2026); with the
    access off, nothing ran for as long as anyone waited. A force stop is the owner's 11–13 Sep
    shape — the switch OFF and two days of silence — because it also cancels every alarm and job.
    But the listener's only health check lived in `onNotificationPosted`, and nothing re-armed the
    scheduler, so the restart Android offered was spent counting notifications.

    `onListenerConnected` now re-arms `ProtectionScheduler.ensureScheduled` and posts its own check
    past `SERVICE_BIND_GRACE_MS`, on the process's own clock rather than a throttled job. Reports
    carry `notifAccess`, and a health fact names the access when it is off. ⚠️ Measured on stock
    Android only — whether HyperOS rebinds a force-stopped app's listener the same way is unproven.

    ⚠️ **Corrected 15 Sep, on the Android 16 emulator.** After a force stop, the first start also
    delivers `BOOT_COMPLETED` on Android 15+ (invariant 77), and `BootReceiver` already re-armed and
    checked on it: the switch-off was noticed 1 s after `am force-stop`, well before this check was
    due. So "the restart was spent counting notifications" was true of the listener, not of the app.
    What only the connect check covers is a restart that carries no broadcast — a kill or a crash.
    After a crash left the watcher unbound, it found the stall 25 s after the listener came back and
    the app reopened itself (`BAL_ALLOW_NON_APP_VISIBLE_WINDOW`).

    **The shape to grep for: a component the system keeps alive whose callbacks only do their own
    small job.**

77. **A `BOOT_COMPLETED` is not always a boot.** Since Android 15 a force-stopped app is sent
    `BOOT_COMPLETED` when it next starts, with no restart at all. On the Android 16 emulator it
    arrived 0.2 s after `am force-stop`, at exactly the three cold starts `dumpsys activity
    start-info` marked `wasForceStopped=true`, and at none of the starts marked false.
    `BootReceiver` stamped every one as the boot, so `bootHeard` — how long after the restart our
    start-up ran — could be written hours into a boot. That is the likeliest source of report
    `bootHeard 58531s`, printed under a ✅ saying a long wait is normal. And the check it ran was
    filed `backBy=boot`.

    `BootAudit.isBoot` now asks Android's own start record for this process (API 35+, matched by time
    within 5 s, because the records outlive a reboot and a service's cold start carries pid 0). A
    start after a force stop more than ten minutes into a boot is not stamped, and its check is filed
    as a background one. Inside those ten minutes it is still the boot, since a listener bound as the
    phone comes up would take the app out of the stopped state. "Can't tell" still reads as a boot,
    as before. A stamp already written wrongly stays until the phone next restarts.

    ⚠️ **15 Sep, later: the first stamp of a boot now stands.** A comeback after a force stop inside
    those ten minutes is still read as the boot, so `heard` could overwrite a 40-second stamp with a
    later one. `BootAudit.keepsEarlierStamp` keeps a stamp from the same boot (a readable counter,
    equal on both sides, and a stored time no later than now); an unreadable counter still stamps
    every time, as before.

    **The shape to grep for: a system broadcast trusted to mean the one thing its name says.**

78. **An install that lands during a stoppage is not a recovery.** Report #131 (15 Sep 2026): the
    watcher was killed at 11:21 (`killedBy=signaled@fg-service`) and came back at 12:28, the minute
    v1.165 was installed. Installing replaces the process, and the new version's first
    `onServiceConnected` closed the stoppage through `noteWatcherAlive(REBOUND)` — so it was filed
    `backBy=rebound`, `reboundWake` scored it `cold` (11/5 → 11/6: Android acting alone), and the
    report said "Blocking stopped and has now come back" while the update pause had just switched
    blocking off: the same table reads `protection PAUSED`. Proved from the report rather than
    assumed: `reportOutage` builds at the close with `BuildConfig.VERSION_NAME`, and #131 says 1.165
    and lists the install's own exit record (`package-updated … installPackageLI`).

    A rebind now ends `rebound-after-update` when the stoppage was opened by an older version, or an
    update was noticed more than `BLAME_WINDOW_MS` after it began. Inside the window the install is
    the one that began it — `blame` already files that as `after=update` — so its rebind is left as
    it was. The install outranks `rebound-after-open`. Timed, never unassisted, never in
    `reboundWake`. And every close by the watcher reports `paused` rather than `recovered` while the
    update pause is in force or about to be: `watcherBackState` asks `UpdatePause.resolve` with both
    flags and the Strict snapshot, because the pause is decided off the main thread a moment after the
    connect. `onServiceConnected` must check the version before it closes anything. `CodeShapeTest`
    holds that order, the witnesses and the state; `OutageLogTest` holds the rule and the precedence.
    Reproduced on the API 35 emulator, before and after: with the watcher held under
    `Crashed services` and a stoppage open, installing a newer build cleared the crash mark and bound
    the watcher within seconds. The unmodified code filed that close `rebound` and scored a cold
    `reboundWake`; the fixed build filed the same close `rebound-after-update` and left `reboundWake`
    alone. Both times `update_paused` was already true at the close.

    Also from #131: `signaled` carries no subreason and no description, so its signal number now rides
    as `sub=sig-N` (`ApplicationExitInfo.getStatus`).

    **The shape to grep for: a "blocking is back" signal that our own action produced, read as the
    fault ending by itself.**

79. **Another space in front is not a stoppage.** Reports #132–#166 (16–18 Sep 2026). Android binds
    accessibility services only for the user on screen, so while the owner is in Xiaomi's Second
    Space (user 10, its own copy of AppBlocker) the main space's watcher is unbound on purpose, and
    it is bound again when he returns. Every check read that as the blocker failing. The main install
    filed a stoppage per visit, always `used=0`: `deaf=true, killedBy=none` when the process outlived
    the unbind, `other@cached` when HyperOS then reclaimed it, and a HyperOS force stop "due to The
    system loading is…" (`was=cached`) at almost every switch. Proved from timing, not assumed: the
    Second Space copy's reports went out inside main-space stoppages, and its own stoppage began the
    minute the main one ended. The Second Space copy filed the mirror image — 68 stoppages and 270 h
    "unprotected", which were simply the hours the main space was in front. And the reopen repair
    fired from the space behind, where no screen can open: those tries were counted `notLaunched`,
    fed the futile streak, and had stood the repair down for a day when a real kill cost 35
    minutes of use.

    `checkAndNotify` now asks `OwnSpace.inFront` (`UserManager.isUserForeground`, public from API 31,
    no permission for the calling user) before it reads anything. Behind: it judges nothing — opens,
    closes, alerts and reopens nothing — and counts the check in `awayChecks`, because a guard that
    silences alerts must itself be visible. An episode already open stays open; the next check with
    the space in front, or the rebind on return, closes it. **Fails open**: below API 31, with no
    service, or on a throw the answer is "in front", so a doubt can only let a check run as before.
    `CodeShapeTest` holds the order and the count; `OwnSpaceTest` holds fail-open.

    Also from the same reports: a space switch binds every accessibility service afresh, so two of
    the week's `rebound` endings were a return from Second Space, and one ended the minute the
    switch was seen off and on again (most likely a toggle by hand; nothing recorded a death then).
    `rebound` says when, not who; the report legend and `reboundWake`'s comment no longer read cold
    as "Android acted alone".

    **The shape to grep for: a state the platform produces on purpose, read as the fault.**

80. **Everything the watcher posts to its own thread runs inside the guard.** Found on the Android 16
    emulator while proving 79, not in his reports (his phone has never recorded a `crash` exit):
    after a reinstall left Android serving the watcher under the app's old uid, the first rule
    emission after connect posted `redecideAfterRulesArrived` bare, its `getRootInActiveWindow`
    threw `SecurityException … not allowed to perform ACCESS_ACCESSIBILITY`, and the watcher died
    and sat under "Crashed services" — the one state HyperOS does not repair by itself. That post
    runs on every rebind and can raise a cover through `handleAppBlock`, which the event path only
    ever calls inside `guarded("event")`. Five more posted lambdas were bare (network change, both
    location hops, the overlay warm-up, the cover safety net); every named runnable already guarded
    itself. All six now open with `guarded(...)`, and `CodeShapeTest` fails on any posted lambda or
    named runnable in the watcher that does not.

    **The shape to grep for: work handed to a Handler, which leaves the guard of the code that
    posted it.**

81. **A killed watcher is answered by reinstalling AppBlocker's own copy.** From 16 to 18 Sep 2026
    his phone killed the watcher six times during use (`signaled@fg-service`) and it is not known to
    have come back by itself once; stock Android restarts a killed accessibility service in seconds.
    Android 16's `AccessibilityManagerService` leaves a killed service marked crashed until the system
    restarts it, the user toggles it, the user switches spaces, or the package is replaced
    (`onPackageUpdateFinished` clears the mark and binds it again) — and only the last is something an
    app can cause. It had already worked on his phone: #131's stoppage (killed 11:21) ended at 12:28,
    the minute v1.165 was installed. So `SelfReinstall.maybeRepair` runs first in the watchdog's
    STALLED branch (the reopen only when it declines): the installed base and splits are streamed into
    a `PackageInstaller` session with `USER_ACTION_NOT_REQUIRED` — Android lets an app update itself
    without a tap (`isSelfUpdate`) given `UPDATE_PACKAGES_WITHOUT_USER_ACTION` and install permission.
    Same version, so `UpdatePause` arms nothing; ⚠️ and so it must never set the auto-install marker,
    which only a version change consumes. A phone that insists on a tap gets the system's confirmation
    as a "Tap to bring blocking back" notification. Judged like the reopen (`SelfReinstallLog`: helped
    only on a rebind within 3 min, 10 when a tap was asked; three futile → a day off), declined for
    the Play build, below API 31, without install permission, when bound, while our own screen is up,
    during the update pause, inside a 15-min cooldown. The comeback is filed `rebound-after-repair`
    by whichever observer sees it first — the watcher's connect or the new process's own first check.
    `CodeShapeTest` holds the order, the marker, the claims and the `commit()`; `SelfReinstallLogTest`
    and `OutageLogTest` the rules.

    ⚠️ **Switched OFF the same evening, by his choice (v1.168).** Told the cost (an install each time,
    with Xiaomi's scan notifications), he preferred a lighter blocker that the phone has less reason
    to kill, and had this switched off. `SelfReinstall.SWITCHED_ON = false`; `CodeShapeTest` pins it,
    so turning it on needs his word. The code stays: it is the one repair proven to revive a killed
    watcher.

    ⚠️ **Removed entirely on 22 Sep 2026, at his request** — see invariant 82, which replaced it with a
    repair that is silent and was proven on his phone.

    **The shape to grep for: a repair that depends on a platform restart the platform does not do.
    Find what the platform DOES do for a reason we can cause.**

82. **A killed watcher is revived by switching its own entry off and on — silently.** Reports
    #163–#188 (15–21 Sep 2026), read on 22 Sep with his phone on the owner's PC over adb. Since v1.166
    the main space had one real stoppage and Second Space four (19–20 Sep: 226, 71, 45 and 102
    minutes of use unprotected), every one a watcher killed while it was the bound blocker —
    `low-memory@fg-service`, `signaled sig-9@fg-service`, and once `other … note=OneKeyClean`,
    Xiaomi's clean button. Detection was never the long part (`noticedAfter` 3–21 min); recovery was.
    **Proven on his phone (HyperOS OS3.0.302.0.WPPEUXM, Android 16), not reasoned:** `am crash` on the
    main-space watcher left it under `dumpsys accessibility` "Crashed services" for 50 s+ with no
    restart attempt in logcat — stock Android logs `Scheduling restart of crashed service … in
    1000ms`, HyperOS logs nothing — and writing `enabled_accessibility_services` without it and then
    with it again, even 0.3 s apart, cleared the mark and bound it within a second. That is exactly
    his own manual repair. Android 16 clears a crashed service's mark only when it is removed from the
    enabled list (`removeDisabledServicesFromTemporaryStatesLocked`), the package is replaced, the
    user switches, or the system restarts it — and the first is the one an app can do.

    `SelfToggle` does it from the watchdog's STALLED branch, only for UNBOUND, only with the switch
    reading on, and only with `WRITE_SECURE_SETTINGS` — declared in the github manifest alone
    (`Dist.SELF_TOGGLE`), granted once per space from a computer: `adb shell pm grant com.appblocker
    android.permission.WRITE_SECURE_SETTINGS` and again with `--user 10`. Xiaomi needs Developer
    options ▸ "USB debugging (Security settings)" for `pm grant`. The alert is held while a toggle is
    under way; the five-minute repeat alerts if it did not help. `SelfToggleLog` judges it like the
    repairs before it (HELPED on a rebind within 30 s; three futile → an hour off, not a day — it is
    invisible) and the comeback is filed `rebound-after-repair`.

    ⚠️ **The off write is the dangerous half, and it may never outlive the process.** The attempt and
    an in-flight marker are committed before it; the on write sits in a `finally` with retries and
    re-reads the list, so another service's entry changed in the gap survives; every check first calls
    `SelfToggle.finishInterrupted`, which stands aside for 15 s while a toggle is live and afterwards
    puts back an entry a dead process left off. ⚠️ **And the marker must never read his own switch-off
    as ours:** only a recent marker from this boot with the entry reading off is finished; anything
    else is cleared on sight (`SelfToggleLog.markerState`, pinned in `SelfToggleLogTest`). The list is
    shared by every accessibility service on the phone — his holds Twilight and Xiaomi's MiLink — so
    the rewrite removes and re-adds our entry only (`AccessibilityUtil.listWithout` / `listWith`).
    Rewriting it makes Android re-evaluate every enabled service; on his phone that also bound
    MiLink's, which was enabled and unbound. Harmless, and worth knowing.

    **Noticing sooner: the dead-man alarm** (`WatcherDeadMan`). The watcher pushes one
    `ELAPSED_REALTIME` alarm two minutes away on connect and every heartbeat (since invariant 85: nine
    seconds away, every five, while the screen is on), and cancels it in
    `onDestroy`; only a process that vanished without a word leaves it to go off. Non-wakeup: it never
    wakes a sleeping phone and is delivered when the phone next wakes, and the receiver answers a
    false one from the live watcher in this process with no check. A real one waits the bind grace
    out in-process (`goAsync`) and runs the check. On the Android 16 emulator: due time held 80–90 s
    ahead while healthy; after a kill it started a process for the check 22 s later; and two checks
    with the watcher crashed and not restarted each toggled it back within two seconds
    (`self_toggle.xml`: attempts 2, helped 2).

    **Removed at his request, same day:** the reinstall (invariant 81: 0 of 2 helped, and it was in
    the way) and the reopen (invariant 74: 0 of 14 across both spaces, and it interrupted calls).
    `CodeShapeTest` fails if either comes back. A repair that takes over the screen or installs
    anything needs his word first.

    **Lighter, measured the same evening** (`dumpsys meminfo` on his phone): the bound watcher holds
    PSS ~11 MB (RSS ~120 MB, ~100 MB of it shared framework every app counts); a copy whose screens
    had been opened and left held PSS 58 MB + 45 MB swapped, RSS 164 MB. `MainActivity` now finishes
    ten minutes after he leaves it (never with another app's screen on top of ours in our task — a
    flow we started), and `InstalledAppsRepository.release` drops the app list and its icons with it;
    `invalidate` no longer decodes every icon into a process with no screen open.

    **The shape to grep for: a repair that waits for the platform to restart what the platform on
    this phone never restarts — and, for the next one, any repair that shows itself.**

83. **Coming back from the other space is not a stoppage either.** Report #196 (23 Sep 2026), the
    first stoppage 1.169's silent repair answered by itself on his phone: nine minutes, `deaf=true
    killedBy=none used=0`, `by=unbound`, `backBy=rebound-after-repair`, `selfToggle 3/3/0/0`. Not a
    kill: the process lived through it (`processAgeMin 518`), `unbindSeen` rose by one, an ORDERLY
    `onDestroy` (the only place `connected` goes false, and the repair only runs once it is false,
    so the unbind came first), and `awayChecks` did not move. The Second Space copy was watching two
    minutes later, and AppBlocker's own screen had been opened the minute it began. Invariant 79 stood
    checks down while the other space is in front; nothing covered the way back. Android binds the
    watcher of a space that has come back only some seconds after it is in front, and a check inside
    that gap finds the switch on, the watcher gone and a process hours old — every sign of a kill.
    AppBlocker's own screen resuming as he comes back is exactly such a check. The best fit for #196
    (not proven on his phone: nothing recorded which check ran) is that one did: it filed a stoppage,
    ran the silent repair, and the rebind Android was about to make anyway was credited to the repair
    — in the one number that decides whether the repair works (the other two of the three were our own
    test kills). **Reproduced on the Android 16 emulator on 24 Sep** (real user 10, v1.169's code,
    AppBlocker on top when switching away): screen resumed +7 s after the switch back, stoppage filed
    +10 s, repair +13 s, bound +28 s, filed `deaf=true … unbound … rebound-after-repair … none`,
    `helped 1`. Android alone took 33 s there, longer than the 20 s a process start is given.

    So a return is treated like a start. `onDestroy` records whether `OwnSpace.inFront` said another
    space was in front (`SpaceReturn.noteUnbind`); that leaves a return AWAITED in this boot. The
    first `checkAndNotify` that sees its space in front again — after the invariant-79 guard, never
    before it — starts the wait (`noteInFront`, counted once per return in the report's
    `returnWaits`), and `read()` hands its age to the verdict and to the deferral through one
    predicate, `bindGraceHolds`, so they cannot disagree. For `SPACE_RETURN_GRACE_MS` (60 s, twice
    the emulator's) an unbound watcher is a pending bind; the deferral also lights the dead-man
    alarm's short fuse, because the WorkManager re-check is what his phone keeps not running. The
    watcher's connect ends the wait (`noteBound`). Past it, a watcher still missing is judged as
    before and repaired. **Fails open**: a doubt at the unbind, an unreadable boot count, a restart
    or an unbind with the space in front awaits nothing. On the emulator with the fix: the same
    round trip filed nothing, tried no repair, `waits 1`, and Android bound the watcher at +33 s;
    then a real crash in his phone's state (`service_crash_max_retry=1`) was filed `crash@fg-service`
    and repaired in 2 s, so nothing left over from a return forgives a real kill. NOT verified on
    HyperOS: how long his phone takes to rebind after a return. `CodeShapeTest` holds the four parts'
    shape; `ProtectionStateTest` and `SpaceReturnTest` the rules; 13 mutations, all red.

    Also from the same reports: `processAgeMin` printed `0` whenever a report took no reading —
    #191, #197 and #199, all profile reports, with `protection`, `usedMinutes` and `bindPending`
    beside it reading `?`. `0` is the one value that key exists to single out, a process that has
    just started; #191's was eight hours old. It prints `?` now, and `CodeShapeTest` fails on any
    field that reads the watchdog's reading and falls back to a number.

    **The shape to grep for: a guard for a state the platform makes on purpose that covers the state
    but not the way out of it.**

84. **A switch found OFF is written back on — his choice, with one exit left open.** Report #201 (26
    Sep 2026): the switch was OFF, the phone had restarted 24 minutes earlier, and nothing recorded
    what switched it off — the third switch-off on record. The owner's choice: **always turn it back
    on**, silently, even when he switched it off himself; the pause inside the app is how blocking
    stops. Until then an OFF switch was his choice by definition (`SelfToggleLog.decide` still refuses
    to touch one — the off-and-on is for an entry that is on and dead).

    `SelfToggle.maybeSwitchOn`, from the OFF branch of `checkAndNotify` only, after `SwitchOffLog.begin`
    (so the period's guard reading exists), writes the entry and the master switch back on — one write,
    no dangerous half — and holds the "switched off" alert while it takes effect. `SelfEnableLog.decide`
    refuses: **an install whose watcher has never run** (no alive or event stamp — Accessibility is his
    to grant; a PC emulator holding the permission, #202, had never been switched on); **a switch-off
    with the off-switch guard down**, now (`OffSwitchGuard.armed`) or at the unbind that turned it off
    (`SwitchOffLog.openGuardArmed == false`) — the served two-hour way out promises "the switch works",
    and a switch-off made in that window stays off after it closes; no permission; a write pending; the
    one-minute cooldown; three futile writes (an hour off). Needs `WRITE_SECURE_SETTINGS` like 82;
    `Dist.SELF_TOGGLE` keeps it out of Play.

    Three parts beside the write. **`onDestroy` arms the dead-man alarm's short fuse when the switch
    reads off** instead of cancelling it — otherwise the switch-on waited for the quarter-hour worker
    his phone throttles (a space switch, switch still on, cancels as before; an unreadable switch counts
    as on). **The wait after our own write is a pending bind** (`SWITCH_ON_GRACE_MS`, through
    `bindGraceHolds` into the verdict AND the deferral, with the short fuse), or a check in the gap files
    a stoppage over our own write and runs the silent repair on it. **The write is judged on its own
    window**, `SelfEnableLog.JUDGE_WINDOW_MS` = 120 s (stale at 150 s), not the repair's 30 s: after a
    restart the emulator's watcher connected 40–50 s after the write, and the first run filed our own
    write `no_rebind` and the period `backBy=rebound` — Android recovering alone, the one thing it was
    not. A switch that reads OFF has nothing else waiting to bind it, so the longer window credits
    nothing that is not ours. The period ends `switched-back-on` (not in `SELF_TIMED`: it never ends an
    outage); report key `selfEnable` = attempts/helped/noRebind/failed; a health fact once it has run.

    **On the Android 16 emulator, 28 Sep:** a never-switched-on install was left off (a period opened,
    no write); switched off by hand with the guard up → back on and bound in 55 s (the fuse is an inexact
    30 s alarm: 52 s), `helped 1`, `backBy=switched-back-on`; guard down → stayed off (91 s watched,
    `open_guard_armed=false`, no write); restart with the switch off → back on once Android delivered
    `BOOT_COMPLETED` (6–11 min on that overloaded AVD), credited after the window fix. ⚠️ **NOT verified
    on HyperOS.** After a restart nothing acts before our process runs, and on his phone nothing may
    start it: #203 shows boot 86 with `bootHeard 109915s` — BootReceiver first ran 30.5 h in, when the
    switch came back on — and `bootsMissed 0` (no check of ours ran before it either), on a phone that
    was in use in between. So with the switch off, a restart can leave AppBlocker not running at all
    until he opens it; the in-app text tells him to open it once after a restart. (1.170's text first
    blamed the lock screen; corrected on master.) 18 mutations over this and the consent change below,
    all red (scratchpad `prove_v1170b.py`).

    **Same day, same report stream: new installs ask before reporting** (`ReportConsent`). #202 was a
    stranger's PC emulator (Android 7 "Samsung"; the repo is public), and it sent its profile the
    moment it opened while the disclosure promised "no server". His answer: ask first on NEW installs.
    Every automatic shape (`report`, `reportDeviceProfile`, `reportOutage`, `reportWeekly`) asks
    `automatic(context)`; `flush` sends only `sentByOwner` reports until a yes, so a queue an older build
    filled never drains unasked; a no drops that queue. His four installs are `OWNER_INSTALLS` and never
    see the question. The note he sends himself needs no yes. Emulator: 12 checks green.

    **The shape to grep for: a repair that fixes the state it was built for and misfiles its own
    success — judged on another repair's clock, or read by a check that lands before it lands.**

85. **A watcher killed in use is noticed in seconds — while the screen is on.** ⚠️ **The screen-on
    pushes were taken back out on 10 Oct 2026 — see invariant 88.** The shorter bind wait below stays. Reports #203, #204,
    #208 and #209 (27–28 Sep 2026) are the first real kills the silent repair answered by itself: main
    space `signaled:sig-9@fg-service` and `unknown@fg-service`; Second Space `other@fg-service
    note=OneKeyClean` and `low-memory@fg-service`. All four `backBy=rebound-after-repair`, four
    attempts, four helped, each down 2–4 min. The repair takes about a second; nearly all the rest was
    the dead-man alarm: two minutes of lead, up to 90 s more of inexact-alarm window, then the 20 s
    bind grace. The owner's choice: notice it faster, for a bit more battery.

    **Screen on: pushed every 5 s to 9 s away** (`FAST_PUSH_MS`, `FAST_DELAY_MS`). `deadManRunnable`
    in the watcher arms for the screen it read and comes back only while it is on; connect, the new
    `ACTION_SCREEN_ON` in the unlock receiver, and the heartbeat (the backstop) start it; `onScreenOff`
    stops it and puts `DELAY_MS` back synchronously, while the broadcast still holds the phone awake;
    `onDestroy` stops it BEFORE the cancel, or the next push would put back the alarm a space switch
    has just taken down. ⚠️ **Nine seconds, not ten:** `AlarmManagerService.maxTriggerTime` gives an
    inexact alarm a window of 75% of its lead unless the lead is under `MIN_FUZZABLE_INTERVAL` (10 s),
    and on the Android 16 emulator a 30 s alarm went off at 52 s. `dumpsys alarm` there: screen on
    `window=0`, screen off `window=+1m29s999ms`. No exact-alarm permission. **Screen off: unchanged**
    — `DELAY_MS`, fed by the heartbeat. A nine-second non-wakeup alarm would be delivered on nearly
    every wake of a sleeping phone, and nothing can be opened on a dark screen anyway.

    **The wait in the alarm's own process: 5 s, not 20** (`KILLED_BIND_WAIT_MS`, chosen by
    `WatcherDeadMan.bindWaitMs`) — only when the silent repair is permitted and nothing was installed in
    the last 3 minutes (`PackageInfo.lastUpdateTime`). An install kills our process and Android binds
    the watcher only once it has finished, while a nine-second alarm pushed just before the kill comes
    due during it. Without the permission the check can only alert, and a faster alert is not worth a
    false one: the full grace. Stock Android brings a crashed watcher up with the first process of ours
    that starts (`attachApplicationLocked`), about a second; HyperOS never does. The receiver hands the
    grace it waited to `checkAndNotify(startGraceMs = …)`, and `read()` hands it to the verdict AND to
    `bindPending`, through `bindGraceHolds` — the young-process term only. A return (83) and our own
    switch-on (84) are waited out in full whoever asks.

    **Cost:** twelve AlarmManager calls a minute with the screen on, instead of one; none of them wakes
    anything. Screen off unchanged. The block-speed lock ("keep the battery as it is": debounce, node
    budgets, scans) is untouched.

    **On the Android 16 emulator, 28 Sep, in his phone's state** (`service_crash_max_retry=1` + `am
    crash`, nothing kicked by hand, the dead-man alarm alone): **1.170** — alarm process 137 s after the
    kill, repair 157 s, bound 158 s. **This change** — process 6.0 s, repair 12.4 s, bound 13.3 s; again
    with scrolling up to the kill, 9.8 / 15.4 / 16.2 s, filed `crash@fg-service … rebound-after-repair`,
    17 s. Killed 30 s after an install: process 6.8 s, repair 27.5 s — the full grace, as meant. A switch
    to user 10 and back: no alarm pending while away, pushes back at the return. ⚠️ **NOT verified on
    HyperOS**, which may align alarms: 22 Sep's test kill was noticed ~4 min after it. His reports will
    say — kills in use should read `noticedAfter`/`down` 0–1 min (`down=` starts at the last event
    stamp, which is written at most once a minute). `WatcherDeadManTest`, `ProtectionStateTest`, two
    `CodeShapeTest` checks; 29 mutations, each red in the test named for it (scratchpad `prove_v1171.py`).

    **The shape to grep for: a repair that works in a second, waiting minutes on the thing that calls
    it — measure which part of the gap dominates before choosing what to shorten.**

86. **Only the app in front's own content events re-read it.** 10 Oct 2026, after a complaint about
    battery drain. The reports rule out the obvious suspects: `scheduleCount 0` (location updates
    never start), the liveness write is throttled to a minute, and the background checks are a
    15-minute worker and a 20-minute alarm. They also show `scanEverywhere true`, which makes every
    app's text scannable — so the cost of each content event matters more on his phone than on any
    default install.

    The content branch of `handleEvent` treated every event the same way. For an event whose package was
    not `lastForegroundPkg` it made a `rootInActiveWindow` call (cross-process, with the framework's
    node prefetch from the app in front) to ask whether that package had come to the front. When the
    answer was no, it re-armed `scheduleUrlScan`, `scheduleWebScan` and `scheduleShortsScan` for the
    app in front. That covers the status-bar clock and network meter, notifications, the keyboard
    redrawing its suggestions, widgets and picture-in-picture: none of them changes the app in front.
    For a transient surface (`isTransientSurface`), the lookup's "yes" answer was thrown away on
    `onForegroundChanged`'s first line. The rescan read a screen that had not changed. A screen cannot
    change without an event from its own package (the premise of invariant 56's blind scans), so that
    read could only find what the last one found: up to 400 nodes, after almost every tick, while he
    read anything static.

    Now `ContentEvents.route` decides: **the front app's own events (or a null package) →
    `RESCAN_FRONT`**, exactly as before. **A transient surface → `ELSEWHERE`**, with no lookup.
    **Any other package → `CONFIRM_SWITCH`**: the window is still asked, so the fast path that covers a
    new app before its window event arrives is untouched; a "no" lands in `ELSEWHERE`. `ELSEWHERE`
    (`contentChangedElsewhere`) keeps two things: the settings guard, which reads the real screen, and
    `scheduleShortsScan`, whose other half takes a Shorts cover down when YouTube leaves or Quick Block
    ends, which must not wait for YouTube's own next event.

    **What this gives up, and why it is nothing.** First, a stale `lastForegroundPkg` (missed window
    event) whose new app's tree is unreadable at the first content event: the old rescan read the
    active window under the stale label. The next content event from that app asks the window again,
    and a confirmed switch arms all three scans. Second, a page changing without an event from its own
    package: no browser or WebView host does this, because events are attributed to the window's
    owner. `ContentEventsTest` (7 cases) and one `CodeShapeTest` check. ⚠️ **Not measured on a device**:
    no event-rate or battery figure was taken. Android's own battery screen on his phone is the reading
    that counts.

    **The shape to grep for: work triggered by "something changed" that never asks *what* changed —
    an event from anywhere arming a read of one particular thing.**

87. **"Check every app" can leave apps out — his list, with three things it never reaches.** 10 Oct
    2026, with 86, for battery: a word scan of an app's screen is the heaviest thing the watcher does,
    and in some apps it buys nothing. This is not the old opt-in list (`keyword_scan_apps`, replaced by
    "every app" so that nobody had to pick the apps to protect one by one). "Every app" stays the
    default, and the list names exceptions.

    `SettingsStore.wordSkipApps` (`KEY_WORD_SKIP_APPS`), decided by `WordSkip.skips` inside
    `shouldScanPkg`, the one gate the event scans and the blind scans (`coverBlindly`) share. The
    watcher reads the list on all three paths a listener-fed setting needs (invariant 29): connect,
    the prefs listener, and the once-a-minute backstop. **Never reached:** browsers (the site layer,
    adult list and blocked apps' sites live in that scan; the picker does not offer them and `skips`
    answers no anyway), the danger hour (it reads every app on purpose), and Shorts (a different
    scan, `scheduleShortsScan`). A keyword lockout on a skipped app still covers it through
    `blockReason` on a foreground change; only the scan's extra cover path stops.

    **Strict:** skipping is a weakening, so during a session nothing can be added and anything can be
    taken off (invariant 16). The rule is on the write (`WebFilterViewModel.setWordSkipApps` →
    `WordSkip.allowed`), with the picker's `enabled = ed || checked` as its mirror rather than its
    guard. Reports carry `scanSkips`, a count only. A key named for words would trip
    `BugReportTest`'s content tripwire, and the names would say which apps he uses.
    `WordSkipTest` (9 cases) and one `CodeShapeTest` check. ⚠️ **No rendering test** for the picker,
    and no device run. It is a plain list in the activity window, the shape the friction gate already
    proved, not a layout fix.

    **The shape to grep for: a setting cached in the watcher that only some of its refresh paths
    update.**

88. **The dead-man alarm is pushed once a minute, by the heartbeat, screen on or off.** 10 Oct 2026,
    with 86 and 87, the owner's choice for battery: a kill is noticed in 2–4 min instead of ~15 s.
    This reverses invariant 85's screen-on half only: `deadManRunnable`, `restartDeadManPush`, the
    `ACTION_SCREEN_ON` registration and the `onScreenOff`/`onDestroy` stops are gone, and with them
    `FAST_PUSH_MS`, `FAST_DELAY_MS`, `delayMs` and `screenOn`. `arm()` sets `DELAY_MS`
    unconditionally, pushed at connect and by the heartbeat, which is v1.170's behaviour. **Kept:**
    `KILLED_BIND_WAIT_MS` and its hand-off to the verdict (85's second half). It runs only after a
    kill, so it costs nothing on a healthy phone.

    **Cost and benefit, honestly.** The pushes were twelve AlarmManager binder calls a minute with the
    screen on, none of them a wakeup: small next to an accessibility service's event traffic. He chose
    the battery over the faster notice, and that is his trade to make. Expect kills in use to read
    `noticedAfter`/`down` 2–4 min again, as #203–#209 did.

    `CodeShapeTest` now pins the absence of the pusher, plus connect and heartbeat still arming. An
    alarm nobody pushes would go off every two minutes on a healthy phone. `WatcherDeadManTest` drops
    its three screen-on cases and keeps the bind-wait ones.

    **The shape to grep for: a choice made for one cost that he later reverses. Take out the whole
    mechanism, not just its constant, and pin the absence.**

89. **Our App-info page is bounced whenever the guard stands, not only during Strict.** 16 Oct 2026,
    the owner's choice. Read off a phone over USB: home → our App info (`InstalledAppDetailsTop`
    handing over to HyperOS's
    `com.miui.securitycenter/com.miui.appmanager.ApplicationsDetailsActivity`) → exit-info `USER
    REQUESTED / FORCE STOP`, `description=stop com.appblocker due to from process:
    com.miui.securitycenter`, importance 125, about four seconds after the page opened. No session
    was running, so the page was open by design. The force stop removed the switch, and nothing of
    ours ran in that space until the app was opened by hand the next day. Three earlier
    `SWITCHED-OFF` episodes (`selfEnable 3/3/0/0`, noticed after 8–13 h) are the same shape; their
    own records had already rolled out.

    `handleSettingsGuard`: `ourOwnAppInfoPage(cn, text) -> GUARD_APPINFO` without `strict &&`. It runs
    only when Strict is on or `OffSwitchGuard.armed`, so the guard's 2-hour unlock opens it with the
    others and a guard switched off leaves it alone; the battery setting stays reachable that way.
    `AppInfoScreen.CLASS_HINTS` gains `applicationsdetails`, the HyperOS class measured that day, as a
    language-proof second signal beside the printed version; its app list
    (`AppManagerMainActivity`) does not match. `aboutUs` still has to read "appblocker", so every other
    app's page stays open. The app's own buttons that fall back to App info (location, the keep-alive
    and notification fallbacks, the schedule editor) bounce while the guard stands, as they already
    did during Strict: no pass, on purpose, because a pass would be a Force stop path.

    `CodeShapeTest` pins the arm ungated; `AppInfoScreenTest` gains the HyperOS class and its list.
    ⚠️ **The positive case exists only on HyperOS**: AOSP's App info is `SpaActivity` with no
    version, which fails open on the emulators.

    **The shape to grep for: a guard scoped to "when he chose to be strict" while the moment it
    exists for arrives on an ordinary day.**

90. **A short stoppage the silent repair ended is not filed as an issue of its own.** 19 Oct 2026,
    his choice: the reports repo held 262 open issues, none ever closed, 157 of them `STOPPED` —
    since v1.172 nearly all `down=2-3min … backBy=rebound-after-repair`, the repair working
    (`selfToggle 33/31/2/0`). All 262 were closed that day (closed, not deleted).

    `OutageLog.filesOwnReport` is the whole rule: `endedBy == AFTER_REPAIR` and a known length under
    `OWN_REPORT_AFTER_MS` (10 min) does not file; everything else does: a longer one, one whose
    length a reboot made unknown (-1 is not short), and every other ending however short.
    `BugReportSender.reportOutage` checks it before building anything. ⚠️ **Only the issue goes.**
    `OutageLog.end` still writes the episode and its totals, and the stoppage list in every weekly
    and profile report still has the line, so the count and the trend are still there.
    `OutageLogTest` pins all four cases.

    **The shape to grep for: a report that files the expected outcome as news. When a fix works,
    its success belongs in the summary, not the inbox.**

91. **Unprotected time must be able to report itself while it lasts.** 25 Oct 2026: blocking had been
    off for hours, and the phone had filed nothing since the v1.176 install two days earlier. Two
    paths produced that silence by construction:

    - **The after-update pause was handled by a notification and nothing else.** `checkAndNotify`'s
      `PAUSED` branch was one `notifyPaused` call (four-hour throttle, in the shade of the space that
      owns it): no episode, no stoppage line, no total, no report, and `HealthFacts` printed it as a
      neutral dot however long it stood. Each space pauses on its own, so a Reactivate tapped in one
      leaves the other paused. And the profile report filed at the update read `updatePaused=false`,
      because it runs in the same launch before `resolvePendingPause` lands.
    - **Every stoppage report was filed by `OutageLog.end`**, i.e. when blocking came back. One the
      silent repair could not end (`selfToggle …/2` noRebind on his phone) said nothing while it lasted.
    - And queued reports are only flushed on app open, so a filed report waits for the very act the
      failure makes unlikely.

    Now `PauseLog` times the pause (begin in the `PAUSED` state, closed by the first check in any
    other state; start from `SettingsStore.updatePausedAt`, written inside `writeUpdatePause`, else
    the version change), its lines merge into `StoppageHistory`, and its totals go in every report.
    `OngoingReport.due` files one `STILL STOPPED` / `STILL PAUSED` issue per episode (keyed
    `ongoing:<kind>:<start>`) once a stoppage has lasted 30 min with 10 min of use, or a pause 15 min
    with 15 min of use, and `reportOngoing` flushes at once. `CodeShapeTest` holds the `PAUSED`
    branch to both. Also from the same reading: `quietFact` no longer calls a quiet spell a failure
    when `ServiceHealth.lastAwayAt` shows this space was behind another during it (invariant 79).

    **The shape to grep for: a state where blocking is off that only a person looking at the phone
    can see. If the app can tell it is not protecting him, the inbox must hear while it is true.**

    ⚠️ The pause half went inert the same day: invariant 92 removed the pause. `PauseLog` and
    `STILL PAUSED` stay as the alarm for a flag that survives the lift; the stoppage half is live.

92. **Blocking does not pause after an update.** 25 Oct 2026, his choice, following invariant 91.
    Every version change used to arm `UpdatePause`: all blocking off except the adult layer until
    Reactivate, per space, skipped only for a silent auto-install and during Strict. Its purpose was
    a person confirming a fresh install works; its effect was blocking off by design with the switch
    ON — two test phones were sitting in it (`updatePaused true`) that day. An update
    that does break the watcher is what the watchdog and the silent repair are for.

    `checkVersionChange` no longer raises `pending`; on every start it **lifts** a standing pause
    (`UpdatePause.lifted`, one `writeUpdatePause`, invariant 32), so phones paused by an older build
    come back by themselves in both spaces. `resolve` and its Strict read are gone, and
    `watcherBackState` counts only a pause actually standing. The readers — the banner,
    `ProtectionState.PAUSED`, `PauseLog`, `STILL PAUSED` — are kept on purpose: inert while the
    flags are down, and the alarm if one survives. `CodeShapeTest` fails if anything arms it again.
    Strict Mode has no say: removing a way for blocking to be off only makes it stronger.

93. **A report must say what it cost, where, and when — and go out without waiting to be opened.**
    25 Oct 2026, from what reading reports
    #272–#281 had needed: (a) `used=` counts any phone use, not use of what he blocked — so
    `outageBlockedMin` / `ongoingBlockedMin` (`UsageTracker.minutesInAppsInRange` over
    `blockedSnapshot`, `?` without usage access, a count only, never a package); (b) both spaces
    report as one handset and were mixed up — the title now carries `· main space` / `· Second Space`
    from the `space` field; (c) `at=Thu 18:41` was read as the wrong Thursday — `StoppageHistory.label`
    is `Thu 15 Oct 18:41`, and `localDate` with `localTime` opens every body as "written on the
    phone"; (d) the queue flushed only on app open, and a Second Space report arrived six days late —
    `reportOutage` flushes, and `checkAndNotify` calls `flushIfPending` before the away guard
    (sending is not judging), so every background check sends what is waiting, under the same cap.

94. **Spotify is never read for words — a named exception, not a hole in Strict.** 25 Oct 2026, his
    choice: harmless titles in it kept being covered, and a Strict session refuses new entries on the
    skip list (invariant 87). Of waiting for the session, allowing skips during Strict behind the typed
    gate, and excepting only Spotify for good, he chose the last. `WordSkip.ALWAYS` (`com.spotify.music`,
    `com.spotify.lite`, and from the same day `com.anthropic.claude`, invariant 96) is honoured by
    `skips()` with no list entry, so `allowed()`'s Strict rule is untouched for every other app. The
    danger hour still reads it (that hour reads everything); a browser can never be in it. The picker
    shows it ticked and locked. Adding another package to `ALWAYS` is a weakening that outlives every
    session — only on his word. ⚠️ **The locked row must say why** (15 Dec 2026). A grey tick that cannot
    be tapped read as "can't be skipped", when it is the one app skipped no matter what. The row now
    carries `words_skip_always_row` ("Always skipped, as you chose. Only a danger hour checks it.").
    Leaving it out of the danger hour too would weaken the one hour that reads everything: his word
    first, never assumed.

95. **A lock on one item is Strict Mode for that item alone.** 25 Oct 2026, his ask: one website or app
    strictly blocked for a set number of days, while everything else stays as flexible as before.
    `data/ItemLocks.kt` holds one lock per blocked app (package) or blocked word, with a `SessionClock`
    deadline (the same clock rules as Strict, and the same known post-restart gap). Three rules, each
    where the data changes: **the writes keep a locked item** — `WebFilterViewModel.editKeywords` and
    `AppListViewModel.commitQuickBlock` run `ItemLocks.keepLocked` after the Strict rule, Strict or not;
    **a locked app blocks whatever Quick Block is doing** — `decideBlock` checks `itemLocked` after the
    essentials and the lockout, before Allowlist and `quickEnforcing` (a lock a pause could lift is a
    pause with extra steps); **a lock lengthens, never shortens** (`withLock` keeps the later deadline).
    The Locks screen only ever adds or lengthens, so nothing on it is disabled during Strict. The rows
    elsewhere show "Locked" and refuse removal so a staged untick cannot seem to work and then come
    back. **The shape to grep for: a new write path for blocked words or blocked apps that does not run
    `ItemLocks.keepLocked`.**

96. **Claude is never read for words either — the second named exception.** 25 Oct 2026, his ask:
    this app is developed in it, and the word scan kept covering the work. `com.anthropic.claude`
    joined `WordSkip.ALWAYS` on the same terms as Spotify (invariant 94): no list entry needed,
    Strict rule untouched for every other app, the danger hour still reads it, and a browser can
    never be in it — so claude.ai in a browser is still read. Blocked apps, Shorts and the site
    layer are unaffected; only the word scan of the Claude app stops.

97. **The Allowlist and Usage limits are outside Strict; Strict's blocklist is the guarantee.**
    25 Oct 2026, his choice: an allowlist session can be started mid-Strict and stopped at will.
    Strict used to lock the mode switch, refuse new allowed apps, disable Stop and force
    `quickEnforcing` — so an allowlist started in Strict could not end before it. Now: `decideBlock`
    takes `allowlistEnforcing` (Quick Block's own on/off, without Strict) for the Allowlist branch,
    and **before** that branch blocks `strict && rule.isBlocked` in either mode — the line that
    keeps the mode switch from being an exit; `allowedSelections` keeps the blocklist in both modes
    and commits the allowed list as staged; `liveSiteWords` keeps blocked apps' websites in
    Allowlist mode during Strict (and a locked app's always). The editor's mode switch, allowlist
    rows and Stop are open during Strict; `USAGE_LIMIT` schedules can be switched off, edited and
    deleted. Time and launch-count schedules stay Strict-locked. **The shape to grep for: a branch
    in `decideBlock` that can return before the `strict && isBlocked` check without blocking.**

98. **Mi Video is a browser, and one that is never readable.** 30 Oct 2026, his choice: blocked by
    default. Xiaomi's Mi Video (`com.miui.videoplayer`, China `com.miui.video`) opens web pages from
    inside, but declares no `CATEGORY_APP_BROWSER`, is not the default browser and was in no list, so
    every web layer passed it by. It is now in `KNOWN_BROWSERS` (a real browser: scanned, danger hour,
    DNS-off shutdown) and in `NEVER_READABLE_BROWSERS`, which `isUnsupportedBrowser` checks **before**
    the readable seed and the learned `readableBrowsers` — so with "block unsupported browsers" on
    (his phone, both spaces) it is blocked outright and one address read inside it cannot promote it
    out. Pinned by `WebContentFilterTest.miVideoIsBlockedOutrightEvenAfterAnAddressIsRead`.

99. **Gemini's temporary chat is blocked at its start screen, and only there.** 31 Oct 2026, his choice: only the
    temporary chat, not the whole app. Measured on a phone over USB: the Gemini app (`com.google.android.apps.bard`)
    is a shell, the chat runs in the Google app (`googlequicksearchbox`, robin `MainActivity`); **the "New temporary
    chat" button is in every ordinary chat** (content description), so matching "temporary chat" anywhere would block
    all of Gemini; the temporary chat opens on a start screen whose body reads "Temporary chats don't appear in recent
    chats …" inside the zero-state container; and **once a message is sent nothing on screen says "temporary"**
    (toolbar "New chat" / "More options", menu Help / Feedback). So `readGeminiTempChat` matches that sentence as node
    TEXT inside a `zero_state` view id and nowhere else, and the block is at the entrance. Back from the start screen:
    keyboard, then an ordinary chat — so "Got it" is `Exit.BACK_OUT_OF_MODE` (`GeminiTempChat.next`: BACK while it
    reads OPEN, up to 3, then HOME; an unreadable reading presses nothing). HOME would leave the mode open and lock
    him out of all of Gemini on the next open. The cover key is exempt from dismiss suppression (its walk takes it
    down first, like Shorts). gemini.google.com in a browser: the same sentence, as a page cover, beside the browser
    Shorts branch. **Always on — no switch, not paused with Quick Block** (his choice; a first build
    with an editor switch was cancelled before release). Pinned by `GeminiTempChatTest`, including
    `itIsBlockedAlways`, which reads the watcher. ⚠️ A temporary chat started while the watcher was down cannot be
    recognised afterwards — a limit of Gemini's screen, not a bug.

100. **Gemini's instructions page is covered, always.** 2 Nov 2026, his choice: what was written
    there on a good day must not be rewritten in a weak moment, so the page is closed always, not
    only in Strict or while Quick Block is on. Measured on a phone over USB: the Gemini app has no
    native screen for it — Profile ▸ Personal context opens `gemini.google.com/saved-info` in a
    **Chrome Custom Tab** (`CustomTabActivity`, toolbar = page title + bare host). So it is the
    browser branch of the page scan, right after the temporary-chat branch: `GeminiInstructions`
    matches the `/saved-info` path when the address is readable, or the text "Your instructions for
    Gemini" together with "Personal context" (or the older "Saved info") — the heading alone could be
    typed into a chat. Page cover (`CoverGate.WEB_KEY`), why `gemini-instr`; "Got it" = BACK, which
    closes the Custom Tab. The whole page is covered, the Memory switch included (one page; the
    instructions' own switch sits on it). **No switch, not paused with Quick Block** — pinned by
    `GeminiInstructionsTest.itIsBlockedAlways`, which reads the watcher.

101. **Google's news feed (Discover) is bounced HOME, always.** 2 Nov 2026, his choice: the feed one
    swipe right of the home screen, always. Measured over USB: the feed is a launcher-hosted window
    (`GoogleDiscoverWindow`, owner `com.miui.home`) whose nodes are the Google app's, list id
    `googleapp_discover_recycler_view`; opening it sends a window-state event from
    `googlequicksearchbox` (class `FrameLayout`); **HOME from it lands on the home screen**; and the
    home screen itself carries only the search widget's ids, never the list. So
    `scheduleDiscoverScan(eventPkg)` runs on the Google app's events (front or not — the launcher
    hosts it) and `scanDiscoverFeed` acts only on a list that `isVisibleToUser`: cover (`discover`),
    HOME at once, the settings guard's safety net, one bounce per 1.5 s
    (`DiscoverFeed.shouldBounce`). The Google app's own home feed is the same list and is covered
    too; search, Lens and Gemini do not draw it. No switch, no Quick Block condition — pinned by
    `DiscoverFeedTest.itIsBlockedAlwaysAndOnlyWhenSeen`.

⚠️ **Invariants 39-43 are not transcribed here.** They live as KDoc on their own checks in
`CodeShapeTest` / `SilenceLogTest` and are enforced there; this list stopped being updated at 37
during the 2 Sep sweep. Read the test file for those numbers before assuming a gap means an unused
number.
102. **Xiaomi's Ultra battery saver: its ways in are closed, always.** 7 Nov 2026: Ultra battery
    saving and the hibernation mode both switch blocking off, so they are a way round it; the owner's
    choice is to close them always. Measured on a phone over USB: switching Ultra on runs
    `SuperPowerClean.cleanAllMemory`, which force-stops AppBlocker ~1.5 s after the tap
    (`LockScreenClean`) **even with AppBlocker on Ultra's app list**; the force stop drops the
    Accessibility switch and nothing restarts a force-stopped app (seen: off for two days). So only
    the way IN can be closed. (a) The control-panel tile goes straight into Ultra with one tap: it is
    removed from `sysui_qs_tiles` (WRITE_SECURE_SETTINGS) at bind and by a `ContentObserver` on every
    change (`power_supersave_tile_enabled=0` did not hide it — measured). (b) Battery ▸ Current mode
    is a popup in `com.miui.securitycenter` whose Ultra row (`android:id/title` "Ultra battery saver")
    switches Ultra on with no confirm: a visible row → HOME + cover + safety net, 60 ms debounce. No
    switch, not Quick-Block gated (`UltraSaverTest.itIsBlockedAlwaysAndOnlyWhenSeen`). ⚠️ Automatic
    low-battery hibernation cannot be stopped or survived; the Private DNS filter (a phone setting) is
    what filters then. ⚠️ **1.187 correction:** 1.186's tile-list rewrite did NOT work on his phone
    (the tile put back stayed): from Android 12 apps cannot read hidden settings like
    `sysui_qs_tiles`. The tile was removed by hand over USB; 1.187 locks the control panel's **Edit
    screen** instead (his choice): a visible `…:id/mark` with description Add/Remove in SystemUI →
    dismiss shade + HOME + cover.


103. **A long gap in blocking is told to him on the phone the moment it ends.** 8 Nov 2026, after a
    whole day without blocking; his choice: a report and a notification, no outside messenger. Measured
    over USB: battery 1 %, `LockScreenClean` force stop, phone off; after charging AppBlocker stayed
    off for 27 h — a force-stopped app runs nothing and the force stop removes its Accessibility entry,
    so the app cannot prevent this. What it does instead (`OffNotice`): when a switch-off
    (`SwitchOffLog.end`) or a stoppage that ends with blocking back (`OutageLog.end`, state OK) lasted
    30 min or more by its wall-clock span, `ProtectionNotifier.notifyWasOff` posts "AppBlocker was off
    for …" once, and a switch-off files `BugReportSender.reportSwitchOff` NOW (key `off<start>`) —
    until then only the weekly summary carried its line, and the tracker read 0. Shorter gaps stay
    silent (the silent repair's 2–3 min kills are invisible by his choice). Strict Mode's countdown is
    NOT given the lost time back: his choice. `OffNoticeTest` (6 tests; dropping
    `reportSwitchOff` from `endSwitchOff` turns it red).

104. **At 5 % battery or less and not charging, only calls, messages, WhatsApp, Uber Eats and Google Wallet open — always,
    no switch.**
    8 Nov 2026, his choice, against the hibernation mode. Read from the phone's own
    `com.miui.securitycenter` APK (jadx via REA): hibernation = Xiaomi's "Extreme endurance mode"
    (`f7.u.f0`): battery 2 %→1 % while discharging starts a 30-second countdown (`T0`) whose dialog
    (`M0`) has NO cancel — only charging or a higher level stops it (`extreme_cancel`); it then
    force-stops apps (`LockScreenClean`) and our Accessibility entry. Its switch
    `preference_key_extreme_mode_button` is hidden on his phone (`t.z()`), its pref
    `pc_extreme_state_value` private (shell denied). After charging, Xiaomi quits it at 2 % and
    nothing restarts us. So `LowBatteryLock`: `handleAppBlock` asks `lowBatteryReason` BEFORE any
    rule; allowed = essentials (home, system UI, settings, keyboard, dialer, us) + `CALL_SURFACES` +
    the default SMS app; own cover key `low-battery` (never an attempt on the app); a runtime
    `ACTION_BATTERY_CHANGED` receiver covers the app in front the moment the level crosses in and
    re-decides it when the charger goes in; `recheckMatters` stays true while locked. Unknown level
    never locks. `LowBatteryLockTest`.
    **WhatsApp (Business too), Uber Eats and Google Wallet since 27 Dec 2026, the owner's word**
    (`LowBatteryLock.KEPT_OPEN`). Google Play services (`com.google.android.gms`) is on the list for Wallet: the
    tap-to-pay screen and the Google Pay sheet are drawn by it.
    They pass this lock only: `lowBatteryReason(pkg) ?: blockReason(pkg)` still asks every rule after it, so one
    he blocked stays blocked. Do not move them into `findEssentialPackages`, which would lift those rules. ⚠️ An
    app that stays open can still drain the phone to 1 %, and there the hibernation takes the watcher with it: a
    long gap in a report after a low battery is this first. ⚠️ What they open OUTSIDE themselves (a bank or PayPal
    app, a browser page, the photo picker) is another app and stays covered. Both this and the
    Play services half are reasoned, not seen on a phone.

105. **Notification access is part of protection, not an option.** 9 Nov 2026, from reading reports
    #282–#305. Every long `SWITCHED-OFF` on his phones (35 h 18 min, 27 h, 15 h 43 min) is a force
    stop (`LockScreenClean`, App info) after which nothing of ours ran until the app was opened by
    hand, and the reports read for this (#297, #300–#303) all say `notifAccess false`; no report from
    the earlier days themselves was checked (main space reads `true` from #305). The listener is the
    one component Android binds again after a force stop (invariant 76), and its reconnect re-arms
    the scheduler and runs the check that lets `SelfEnable` write the switch back. ⚠️ Inferred, not
    measured: on 8 Nov, with it on, five force stops read `off=0–5min backBy=switched-back-on`, but
    nothing recorded what started the process — the first `LockScreenClean` with the access on is the
    proof. Until this day the setup screen said "Optional. Lets AppBlocker count your daily
    notifications for Insights" and `HealthFacts` filed it as a neutral dot, "a choice, not a fault".
    Now: the fact is `good = false`; the Blocking tab shows `NotifAccessBanner` once setup's
    essentials are done; the description says what it is for. It is **not** `essential = true`
    (onboarding does not demand it) and the guard does not protect its page — switching it off stops
    nothing by itself. `HealthFactsTest` pins the fault.

    **The shape to grep for: a recovery path the app depends on, described to the user as optional.**

    Same day, an instrument: `bindDeferrals` is the CURRENT run of "too early to tell" answers, and
    `HealthFacts` printed any value above 0 as a fault — so every profile report written in the
    first second after an update (#282, #283, #291, #294, #300, #303, #305) was headed "still
    missing: 1 times". A fault now only from 2.

106. **A notice cover gets its moment, and no cover is cut.** 9 Nov 2026: a correct cover (the news
    feed, the panel's Edit screen) flashed up and was gone before it could be read. Not a decision
    bug — the six earlier guesses at "flashing" were, and this one is not a seventh: the guard, the
    news feed and the Ultra saver all show a cover, press HOME, and the launcher's window event
    (`handleAppBlock` → `overlay.remove()`) took it down a fraction of a second later, with no
    animation on the window either way. Two changes, both inside `BlockOverlay`, neither touching
    when a cover is raised:
    - **`CoverHold`**: those three pass `minVisibleMs = CoverHold.NOTICE_MS` (900 ms). `remove()`
      inside the hold books the removal for its end; `remove(now = true)` skips it and is what
      "Got it", screen-off and `onDestroy` call. `isShowing`, `counterKey` and `ownerPkg` stay set
      until the real removal, so there is still one source of truth. The longest a notice can
      stand is unchanged: each already had a 1.5 s safety net, which lands after the hold.
      A new `show()` cancels a booked removal — it belonged to the cover being replaced.
    - **The window fades** (`R.style.BlockCoverWindow`: 120 ms in, 220 ms out) and the content
      column rises in. The backdrop is not delayed and the window takes touches from its first
      frame, so nothing is reachable for longer than before.
    `CoverHoldTest` pins the rule, the three call sites, and that "Got it" never waits.
    ⚠️ Not measured on a phone: whether HyperOS honours `windowAnimations` on an overlay window.
    If it does not, the hold still removes the flash's shortness, only not its hard edges.
    v1.206 replaced the fade with a shade for one release; **v1.207 put the window fade back** (his
    word, 16 Dec 2026) and fades the pieces on the cover in one by one on the view (invariant 133).

    **The shape to grep for: a new cover-then-HOME notice that does not pass `minVisibleMs`.**

107. **The safe list for new apps is code, and only code.** 9 Nov 2026, his ask: plainly harmless
    tools should not be blocked on arrival. `SafeApps` is a fixed set of package names
    (translators, dictionaries, sign-in code apps, document editors, a calculator, DB Navigator,
    DHL) that `NewAppRules.shouldAutoBlock` skips — after the browser check, so a browser is never
    safe. Only the automatic path: blocking one by hand works, and Allowlist mode ignores the list.
    ⚠️ **Never make it editable on the phone**: an editable safe list is an unblock button (add the
    app, then install it). `NewAppRulesTest` fails if anything outside `SafeApps.kt` touches
    `PACKAGES`. Adding a package is a weakening that outlives every session — on his word, and only
    for an app with no open content (no feed, no web search, no built-in browser, no strangers).
    Package names were written from memory, not read off a device; a wrong one matches nothing.

    Same day: the quote fits itself (`BlockScreenRenderer.shrinkQuoteOnce`, driven by a pre-draw
    listener `BlockOverlay` adds on every attach, 24 steps at most, floor 15 sp) and breaks into
    balanced lines. `BlockScreenMatrixTest.anOversizedQuoteShrinksUntilThePiecesFit`.

108. **A name, an insult or a meme is not a pack word** — the pack's third rule. 9 Nov 2026: Arabic words
    that are also names, Arabic swear words, English slang and memes are everywhere and prove nothing.
    `الكس` is how Arabic writes Alex. Dropped: `الكس`, `البزاز`/`بزاز`, `زبر` (Quran 18:96), bare
    `beeg`/`motherless`/`joi` (now addresses or phrases). **Moved to `danger_words.txt`, not deleted**:
    bare `كس`, `زب`, `زبي`, `fap`, `fapping`, `gooning`, `jizz`, `dildo(s)`, `gangbang(s)`, `big dick`,
    `rimming` — silent on an ordinary day, blocking in the danger hour. Their explicit phrases stay in the
    pack and `adult_keywords.txt` still catches them typed into an address bar. The one family the pack
    keeps complete on purpose (see its header) is untouched.
    `WebContentFilterTest.namesInsultsAndMemesAreNotPackWords`. ⚠️ Not changed, though the same argument
    reaches it: `سكسي`/`سكسية` ("sexy").

109. **Notification access and Autostart off = a standing warning that floats every hour.** 10 Nov 2026,
    his ask: a stronger warning while either is off. Proven on a phone: these two are the only things
    that start a force-stopped AppBlocker again. His picks: it stays and floats every hour, and it only
    warns (no cover on either settings page — both list every app). `service/KeepAliveSwitches.kt` reads
    both: Notification access from the enabled listeners, Autostart from Xiaomi's app-op `10008` via the
    hidden `AppOpsManager.checkOpNoThrow(int,int,String)` for `Process.myUid()` (per space). Mode 0 =
    ON; 1/2/3 = OFF; no answer or not Xiaomi = UNKNOWN, and **UNKNOWN never warns**. Checked from the
    watchdog's OK verdict only (never beside a "blocking has stopped" alert), the watcher's minute
    heartbeat every 2 min (Autostart has no broadcast), and the listener's own connect/disconnect 3 s
    later (seconds after he flips Notification access). `ProtectionNotifier.notifyKeepAliveOff`: own
    HIGH channel `keepalive_off`, id 1005, ongoing, alertEveryTime, cancel-then-post,
    `KEEPALIVE_REFLOAT_MS` = 1 h or at once when the set of switches off changes; makes its channel
    itself (otherwise only `MainActivity` does). Tap → `MainActivity.EXTRA_FIX_SWITCH` opens that
    switch's page over the permissions screen. Blocking tab card names whichever is off; the Autostart
    permission row reads ON when the app-op does. Report key `autostart` on/off/unknown + fact
    "Autostart is off". Emulator `appblocker_a16`: posted by the first heartbeat; access on → gone in 2
    s; off → back in 3 s. ⚠️ The Autostart read is NOT yet seen on HyperOS: his first report must say
    `autostart on` (not `unknown`) in both spaces. `KeepAliveSwitchesTest` + `HealthFactsTest`; 9
    mutations red.

110. **Uninstalling AppBlocker takes a two-day wait, and every uninstall screen is guarded.** 26 Nov
    2026: removing the app was the quickest way out of everything. Profile ▸ Prevent uninstall →
    typed paragraph → `disableDeviceAdmin` ON THE SPOT → long-press the home-screen icon ▸
    Uninstall. Every other off-switch needed a served wait; this one needed only typing. And
    HyperOS's launcher asks in its own popup (`com.miui.home`), a package the guard never read. His
    picks: a wait longer than 24 hours (48 h + a 30-min window), and the screens always covered
    (not only in Strict).
    - `data/UninstallUnlock.kt`: the gate now STARTS a `GuardedDeadline` request
      (`SettingsStore.uninstallUnlockRequest`, its own record); the Profile row runs
      `OffSwitchGuard.phase`/`.tap` on it (one state machine, reused) and calls `disableDeviceAdmin`
      only in `Tap.LOWER` — the single caller in the app. Strict refuses the weakening taps.
    - `handleSettingsGuard` has **two clocks**: the accessibility page and our App-info page answer to
      the 2-h `OffSwitchGuard`; the uninstall confirmation, device-admin removal, a security-centre
      uninstall popup and the launcher popup answer to `UninstallUnlock` ONLY (no switch lowers
      them). Sharing the 2-h clock made two hours the real price of an uninstall: open the guard,
      deactivate admin in Settings, uninstall.
    - `service/LauncherUninstall.kt` (pure): a POPUP (dialog/popup class name seen ≤ 5 s ago, or a
      window < 85 % of the screen high) that names `appblocker` and an uninstall word. Never the
      home grid — it names us and shows an "Uninstall" drop target while any icon is dragged. Blank
      = can't tell. Launcher windows are read at most every 300 ms, plus two delayed looks (400 ms)
      at a popup whose text was not built yet. Code `guard-launcher`.
    - "Prevent uninstall" off rides invariant 109's standing hourly warning (`KeepAliveSwitches.admin`,
      tap → `FIX_ADMIN` = Android's activation screen); report keys `admin`, `uninstallUnlock`; fact
      "Prevent uninstall is off". Before this, no report had ever carried the admin state.
    - ⚠️ The HyperOS popup's real shape is NOT measured — verify on his phone (Second Space, before
      switching admin on: long-press ▸ Uninstall ⇒ cover).

111. **Harder paragraph, "Very strong" waits.** 26 Nov 2026, his ask: paragraphs much harder to write,
    and every wait much longer. His picks: 80 words, exact (`TypedChallenge`: 80 words / 360 s, ~35 %
    capitalised, ~15 % comma, ~15 % full stop, last word ends with "."; `matches`/`progress` are case-
    and punctuation-exact, only whitespace forgiven; the gate's keyboard has auto-capitals OFF so a
    lowercase word after "." survives) and the longest waits offered: off-switch guard 48 h, adult
    filter off 7 days, uninstall 14 days, keyword lockout 6 h, every window 30 min (the adult
    pack's was 24 h). Pinned by `GuardWaitsTest` + `TypedChallengeTest`. A request already running
    keeps its stored deadline; only new requests get the new length. "Adult filter" meant the word
    pack alone until invariant 146 gave the site list the same seven days.

112. **Instagram is blocked completely, with no switch.** 26 Nov 2026, the owner's choice: blocked
    completely (messages too), and never lifted from the phone. `service/InstagramBan.kt` (pure):
    every `com.instagram.*` package (Instagram, Lite, Threads `barcelona`, Edits, Layout, Boomerang)
    and a whole-domain list (instagram.com, instagr.am, ig.me, cdninstagram.com, threads.net/.com + a
    viewer/mirror list — never print those names in a reply). Asked FIRST in `decideBlock` (before
    the danger zone, update pause, essentials, Allowlist) as `BlockWhy.INSTAGRAM`, and FIRST in
    `WebContentFilter.checkUrl` (every address path) as a site hit; `recheckMatters` includes it. No
    setting, no Context — `InstagramBanTest` fails if SettingsStore ever mentions Instagram. Emulator
    a16: instagram.com in Chrome → "Instagram is blocked" cover.

113. **Smart suggestions: strengthen-only, no undo.** 26 Nov 2026, his ask: one-tap buttons for the apps
    used most. His picks: a smart mix of actions, no undo, at the top of the Blocking tab.
    `data/SmartSuggestions.kt` (pure): ranks today x2 + 7-day average; late night (22-5) and 15+ min today
    → 🌙 lock until 06:00; 7-day average 45+ min and no limit yet → ⏱ USAGE_LIMIT schedule of half the
    average (15-60, quarter hours); else 15+ min today → 🔒 lock 1 h; max 3. `ui/SuggestionsCard.kt`
    excludes essentials, IME, launchers, AppBlocker, blocked/locked apps and Instagram; locks go through
    `ItemLocks.lockFor` (lengthen-never-shorten), a limit already there is only ever lowered. No confirm,
    no Undo, nothing on the card removes anything; `SmartSuggestionsTest` reads the card's code for it.
    Emulator a16: card renders with logos; tapping 🔒 1 h on Clock stored a 60-min APP lock.
    - 1.196 review (same day): "this week" read `lastWeekAppMinutes` (7-13 days ago) → new
      `UsageTracker.pastWeekAppMinutes` (1-7 days ago); the default SMS app was not excluded; the tap
      rode `rememberCoroutineScope` (cancelled if the tab closed → ✅ with no lock) → `applyScope`,
      ✅ removed on failure; apps whose limit is used up today are skipped (`limits` map); "✅ Done for
      today" when the new limit is already passed; refresh every 5 min while STARTED.

114. **The AI Coach: strengthen-only buttons, an urge button, the streak (never the journal).** 26 Nov 2026.
    His picks: action buttons, 🆘 urge button, recovery = streak + dates only, Deep thinking, "Talk to coach"
    on the block screen.
    - **Bugs the review found (probed through the relay):** `gemini-3.5-flash` HUNG to a Cloudflare
      524 and a timeout ended the model walk → `tryNextModel` now walks on timeouts and every 5xx; models that
      misbehave rest `BAD_MODEL_COOLDOWN_MS` (6 h) at the back (`modelOrder`, pure); 60 s per model;
      `gemini-3-flash-preview` (200 in 1-8 s) now precedes 3.5-flash. Thinking tokens count against
      `maxOutputTokens` (512 cap → 492 thought, 6 answered) → `CHAT_MAX_OUTPUT_TOKENS` 16384. `post` read
      `parts[0]` only → `extractText` joins non-thought parts and names a refusal (`CoachError.BLOCKED`).
      `applyGoalUpdate` dropped unparsable entries from a REPLACE-all update → `goalUpdate` returns null and
      nothing changes. `Goals.newId()` was the millisecond alone → duplicate ids in one reply → counter added.
      The feature catalog was months stale → rewritten; setup snapshot now has Strict, locks (words counted,
      never listed), Instagram, guard/admin, danger hour, family filter, grayscale.
    - **Buttons:** `data/CoachActions.kt` parses `actions` = lock_app / lock_until_morning / daily_limit /
      strict ONLY (no weakening type exists), resolves app labels, refuses essentials/SMS/IME/launchers/
      AppBlocker/Instagram, clamps minutes (lock 15-720, limit 5-240, strict 15-1440), max 3; applied via
      `data/QuickActions.kt` (shared with the suggestions) and `data/StrictSessions.kt` (shared with the
      Strict screen); tapped keys = message time + action, kept ✅, no undo.
    - **Urge:** `CoachChatViewModel.urge()` = user msg + an instant offline card (`coach_urge_card`, Strict
      1 h button) + a URGE MODE request (short, no numbers, 10-minute plan); presses recorded as times.
    - **Recovery:** `recoveryPromptText` = days clean, best streak, relapse times, urge presses; never the
      journal (`CoachUpgradeTest` greps AiCoach for journal access). Privacy policy updated.
    - **Talk to coach:** `overlay_coach` in all four cover layouts → `onCoverCoach()` = `onCoverDismissed()`
      then, 350 ms later, remove the cover and start MainActivity with `EXTRA_OPEN_COACH` + `CoverCoach.label`
      (app name or a category; never a word or site).
    - Reports carry `coachModel` (the model that last answered).

115. **Suggestions v2: the coach picks them, only distracting apps.** 27 Nov 2026, because v1 fell short: it suggested
    apps that are needed, always 1 h, never social media, and nothing varied. His picks: the coach picks them, and
    only distracting apps.
    - `data/AiSuggestions.kt`: candidates = distracting apps only (`SmartSuggestions.distracting`: SOCIAL /
      ENTERTAINMENT / GAMES or a real browser, minus `MESSENGERS` — WhatsApp, Telegram, Signal, Messenger,
      Messages, Gmail…), with today's minutes, the 7-day average, the trend vs the week before and today's opens;
      plus the recovery lines, the coach profile and the setup snapshot. The coach returns 1-3
      {emoji, title, reason, action}; each action is a `CoachActions` action (strengthen-only), re-checked against
      the candidates, and filtered by `suitableNow` (no browser lock / lock until morning before 20:00 — measured:
      the model offered Chrome until 06:00 at 14:10) and `worthIt` (a limit needs a 30+ min/day average and must cut
      it — measured: "15 min/day" for an app averaging 0). Cached 2 h; at most one request per 30 min.
    - The rules stay as the stand-in (offline, first open, quota): distracting only, browsers only at night, lock
      length `lockMinutesFor` = 1/2/3 h by today's use.
    - Card: "Picked by your coach" under the title; the button sits under the reason (the reason was cut at three
      lines beside it). Emulator: two coach picks shown with full reasons; the senseless limit filtered out.

116. **A switch-off report is titled and filled by its own episode.** 29 Nov 2026, found reading his reports:
    #320-#322 were three switch-offs (27 Nov 31 min after a restart, 28 Nov 74 min after a restart, 29 Nov
    244 min after a `LockScreenClean` force stop; 0 min of use each, all switched back on by AppBlocker) and
    all three were titled "STOPPED for 120 min - after nothing, still running": the 15 Nov outage, read back
    from the last-outage keys every report carries, while `reportSwitchOff`'s own `off*` keys were dropped by
    `sanitizeContext` (never on `ALLOWED_CONTEXT_KEYS`). Since invariant 103 (8 Nov). Blocking was never
    affected and the tracker reads the stoppage lines, not titles, so its counts were right.
    Fix: `BugReport.isSwitchOff` (`outageAt` starts `off`) gets its own title ("SWITCHED OFF for N min -
    <how>, switched itself back on, N min in blocked apps") and body (`switchOffBody`); `offMin` / `offHow` /
    `offKilledBy` / `offEnded` / `offBlockedMin` allowed (`offKilledBy` measured at 120, it is our own
    literals); `reportSwitchOff` drops `LAST_OUTAGE_EPISODE_KEYS`. `BugReportTest` (5 new; 5 mutations red,
    scratchpad `prove_v1199.py`).

117. **The suggestions card always shows; with no app left it offers the moves that need none.** 29 Nov 2026:
    the card had never been seen. `SuggestionsCard` ended in `if (rows.isEmpty()) return`, and where every
    distracting app is on the block list already it never once drew. The same read found Quick Block PAUSED
    (`quickPaused true` in #318-#322), i.e. its apps blocked only during Strict. His picks: **stronger
    moves** and, asked whether Quick Block's Stop / tile should get a wait, **Stop stays as it is** (never
    re-offer that).
    - `SmartSuggestions.fallback` (pure): ▶️ turn Quick Block back on (paused AND set up, as
      `QuickBlockTileService.readState`), 🛡 Strict 60 min by day / 120 from 20:00 (only with apps on the
      block list - Strict locks exactly those - and not while one runs), a browser until morning from 20:00
      only (`isEvening`, now the one evening rule; `AiSuggestions.EVENING_HOUR` is an alias). The card's own
      rows are the app rules topped up with these, at most three.
    - New strengthen-only `CoachActions.Type.RESUME_QUICK_BLOCK` → `QuickActions.resumeQuickBlock` = only
      `setQuickBlockPaused(ctx, false)`, what its Start button does. The coach is asked even with no
      candidates while something is offerable (`AiSuggestions.Moves`): told that Quick Block is paused and how
      many apps are open, and the Strict state; `availableNow` drops resume unless paused and Strict unless
      there are apps to lock and none is running (a cached answer can be two hours old; on the emulator the
      coach offered "8-Hour Strict ... until 21:40", which mid-session would add 8 h and name a wrong time).
    - Nothing left: the card says "✅ You are protected right now" (Strict running, or Quick Block on with a
      list), else "Nothing to suggest yet". A failed read is `Gathered(failed = true)`, no longer
      indistinguishable from an empty phone.
    - Report key `suggest` = `<rows>/<candidates> <source>` (`coach`/`rules`/`fallback`/`none`/`error`), or
      `never` when the card has not drawn since install.
    `SmartSuggestionsTest` (7 new), `CoachUpgradeTest` (1 new; the wire set now has five), `BugReportTest` (1);
    11 mutations red (scratchpad `prove_v1199b.py`).

118. **"Tide": a block screen that breathes, and a cover that reaches the top edge.** 29 Nov 2026, his ask: a
    new style for the cover (not the Blocking tab). Three looks were drawn side by side next to the Ink + Focus
    screen: Ink refined / Tide / First light. His pick: **Tide**. (A streak on the cover was ruled out before
    drawing: the counter lives only inside the counter screen, see the recovery notes.)
    - `BlockThemes` "tide": deep-water backdrop `overlay_bg_tide.xml` (one teal glow where the rings sit),
      teal kicker/author, pale-teal "Got it", `breathColor` (rings) and `iconSaturation` 0.35 (an app's colour
      is part of its pull). Every other theme: no breath, saturation 1 (`BlockScreenTideTest` pins that).
    - `ui/BreathingRingsView` in Sanctuary (`focus`) and Monolith (`monolith`) (`overlay_breath`, GONE by default; the icon sits in a frame that
      wraps it cleanly when the rings are gone): 10 s breath, 4 in / 6 out, eased (`breathAt`, pure, tested
      for no jumps); the cue line sits centred under the rings ("Breathe in…" / "Breathe out… it passes."); runs only while
      visible in an attached window; animations off → a still frame and "Breathe slowly. The urge passes."
    - Edge to edge: `layoutInDisplayCutoutMode` ALWAYS (API 30+, SHORT_EDGES on 28-29, `CoverWindow`). Seen on
      the Android 16 AVD: with the default mode the cover started below the camera strip and YouTube's logo
      showed above it. All layouts keep 56dp+ top padding (tested).
    - The icon's circle clip moved into `BlockScreenRenderer.prepareIcon`, used by the cover AND the picker's
      preview (the preview drew our mark as a dark square on Tide's rings).
    - Emulator a16: Tide cover with rings + cue (three phases captured with animations on), Ink unchanged and
      now full height, picker lists Tide and previews it. The picker stays locked during Strict (unchanged).

119. **A new install starts on Tide + Focus; an updated one keeps its look.** 29 Nov 2026, his choice, layout
    included (the rings exist only in Focus). `SettingsStore.blockTheme`/`blockLayout` no longer carry a
    fixed default: with nothing stored they call `BlockLookDefaults.settle`, which decides ONCE per install
    and writes it down — new (`firstInstallTime == lastUpdateTime`) → tide/focus; updated, or unknown → the
    old midnight/editorial, so nobody who already had the app finds a look they never picked after an update.
    A stored value, chosen or settled, is never overwritten. `BlockLookDefaultsTest` (4).

120. **The Blocking tab says first, in words, whether he is protected ("Status first").** 29 Nov 2026; three
    directions drawn side by side in light and dark next to the real tab (Status first / Tide / Clean &
    clear). His pick: A.
    - `ui/StatusHero.kt` replaces the Quick Block card (whose biggest button was Stop, described by unlabelled
      icons). `heroStateOf` (pure): Strict first, then a Timer/Pomodoro session, then Setup / Paused /
      Protected. Protected (accent gradient): "You're protected", "Quick Block is on" + "N apps · N words · 18+
      filter"; big button Strict 1 h (2 h from 20:00, `heroStrictMinutes`), Timer + Pomodoro, "Pause Quick
      Block" as small text (`HeroLink`). Paused (amber→rose): how many apps are open, big button "Turn it back
      on". Strict (indigo): "Strict until HH:MM", "Add 1 h"; pause only for an allowlist (invariant 97).
      Strict taps run in `heroScope`, never the screen's scope. Tap anywhere else = the Quick Block editor.
    - `ui/BlockingTiles.kt` "Your blocking": apps blocked/allowed, blocked words, locks running (apps + words),
      schedules on — big number + word; replaces the Blocked words and Locks cards. Schedules scrolls to "New
      schedule" (`NEW_SCHEDULE_INDEX`).
    - Suggestions became their own section under the card (title, "Picked by your coach" under it, one card or
      a swipeable row of 284dp cards). Nothing twice on one page: `heroOffers` drops the fallback's resume
      always and its Strict unless Quick Block is paused; coach `resume_quick_block` picks dropped
      (`HERO_TYPES`); the coach's own Strict picks stay. Invariant 117's "always shows" now reads: the card
      above always holds the strong moves, and an empty suggestions section offers the coach ("Want an idea
      for right now?" → Talk to coach); the "protected / nothing yet" lines and their strings are gone.
      `stateKey` (Strict on/off, Quick Block pause) re-reads the suggestions at once — on the emulator the
      coach's "Strict 15 h" stayed under a running Strict until the next 5-min look.
    - Emulator a16: protected light + dark, paused (pause link → orange card → "Turn it back on" → on again),
      Strict (from the big button: "Strict until …", timer pill, coach Strict row gone). `BlockingHeroTest`
      (6), 7 mutations red (scratchpad `prove_v1201.py`).

121. **Insights says how the day went in words ("Your day in words").** 29 Nov 2026; three directions per page
    drawn side by side next to the real pages. His pick for Insights: A.
    - `ui/InsightsStory.kt` `StoryHero` replaces the hero that led with "632% vs your 7-day average": a kicker
      (today so far / this week / last 30 days), the big number, and sentences — "N more/less than your usual
      day" (`usualDayMinutes`: the days before today with any use; within `SAME_DAY_MIN` = "about the same"),
      "Your busiest hour was …"; the Week tab compares with last week (`SAME_WEEK_MIN`).
    - `TodaysWins`: opens blocked, time won back, minutes in Strict. "Won back" = `data/Reclaimed`
      (3 min per blocked open) — now the ONE formula, also used by the block screen's masthead (it had its
      own private copy).
    - Order: story, wins, chart, most used apps, coach, goals (Trend's podiums stay visible); everything else
      (balance, peak, usage split, patterns, trending, summary, most opened, blocked opens, focus and
      distraction tiles, mood) folds under "More details" (`MoreDetailsToggle`, `rememberSaveable`). Nothing
      was removed.

122. **Profile, "Grouped and short".** His pick of the drawn options: A. Redrawn in 1.214 (his ask: a better look),
    with every setting kept; only look, order and wording changed.
    - The hero is the name, whether blocking works (tap to fix) and the pencil. No numbers: the Blocking tab has
      them. Under it four tiles (`ui/ProfileShortcuts.kt`): Counter, Journal, Help, What's new; two by two once the
      system font is above 1.2. The counter tile is a way IN only, never its number.
    - Four groups, each row with its own coloured icon: **Protection** (uninstall, off-switch guard, family filter,
      the coach, setup & permissions, an old PIN), **Appearance** (language, theme, black & white, time check-ins,
      app icon, block screen), **Help & guides** (`guidesY`: the Help tile scrolls to it; what the blocker sees and
      both report rows are here too), **About** (update, privacy, share, support last and quietest). A row says what
      is set at its right edge and explains itself in a few words or not at all.
    - On/Off is drawn as a switch (`SwitchLook`, with a state description); the tap still goes to each row's
      own handler, so Prevent uninstall and the guard keep their gates and waits.
    - `InsightsProfileRedesignTest`, `ProfileTrimTest`, and `ProfilePageTest` (androidTest: every row is there,
      large letters on a narrow phone cut nothing off).

123. **Profile trimmed: no PIN to set, no Dopamine detox guide, no Twelve Steps.** 29 Nov 2026, his choice. The
    detox guide's opening "Three truths to hold" is gone with it. `DopamineDetoxScreen.kt` and
    `TwelveStepsScreen.kt` deleted, their overlays and Profile rows removed; Scenarios (the hard-moment guides)
    were not named and stay. No row sets or changes a PIN any more; a PIN set before keeps its "Remove PIN" row
    (inside `if (pinSet)`) and the lock screen keeps asking for it until removed — nobody is left behind a lock
    with no way out. The coach's feature list and the Instructions no longer mention the removed screens or the
    PIN. `ProfileTrimTest` (2).

124. **"What to tell my psychologist" in the AI Coach.** 29 Nov 2026, his ask: a short note about the week, ready
    for a therapy session. A button under the urge button (`PsychButton`) sends `coach_psych_message` in
    `ChatMode.PSYCHOLOGIST` (`ChatMsg.KIND_PSYCH`; a retry keeps the mode). `AiCoach.PSYCHOLOGIST_MODE`: a
    first-person note from the data the coach already gets (the week, the counter's relapse dates and urge times,
    goals, what he told it) — never invented events, never the journal, no explicit content, no shame; headings
    ending in a colon ("This week in short:", "What went well:", "What was hard:", "What I noticed:", "What I'd
    like to work on:"), under 220 words, ending with a question for the psychologist; suggestions "Write it in
    German" / "Make it shorter". Goals, profile and advice are applied only in NORMAL mode now (an urge reply and
    a note change nothing). The note gets Copy and Share chips (`plainNote` strips the bold markers). Emulator
    a16: note generated through the proxy in about 8 s, headings bold after the colon rule, Copy and Share shown.
    `CoachPsychologistTest` (4); 6 mutations red for 123-124 (scratchpad `prove_v1201c.py`).

125. **The unlock is an event: what is in front is looked at straight away.** 4 Dec 2026: a blocked app
    stayed usable for some seconds after an unlock or a change of space, and its picture stayed visible in
    Recents. Two gaps; this is the first. `onScreenOff` takes every cover down and empties
    `lastForegroundPkg` (on purpose: an unlock must never flash a stale cover over Home), and
    `ACTION_USER_PRESENT` only counted the unlock. So a blocked app left open under its cover was uncovered
    from the unlock until it sent an event — and Instagram showing one tapped picture sends none until it is
    touched. The 15 Sep sweep had written exactly this down as "an empty cache waits for one event; it does
    not miss one" (Not yet swept, below): the wait was the hole.
    - `onUnlocked` → `unlockLookRunnable`: a look at 150 ms, then every 400 ms, four at most (`UnlockLook`,
      pure). A readable, non-transient app that is not the cache → `onForegroundChanged(app, null)`, exactly
      what its own window event would have done, with `eventArrivedAt = 0` so `BlockLatency` records nothing
      for an interval nobody started. Keyguard, shade or an unreadable tree → look again. Our own window, or
      an app an event already decided (the cache only refills from an event after the unlock) → stop. The
      re-post is outside the guard (invariant 35); removed in `onScreenOff` and `onDestroy`.
    - The web, Shorts and other scans are scheduled by that same call, so a blocked *page* left open in a
      browser is read again at the unlock too, not at its next repaint.
    - Counted by outcome, never by attempt (the `revives` lesson): `SilenceLog.UNLOCK_COVERS`, report
      `unlockCovers` — a cover the look raised that was not up before it.
    - **Not closed, and not closable from inside the app: the return from Second Space.** Android binds the
      watcher only some seconds after the return (invariants 79, 83), and until then nothing of ours runs at
      all. The owner knows, and that only removing the blocked app from both spaces closes it — offered
      once, not pressed.
    - **A wake with no keyguard to pass is the same event** (12 Dec 2026 bug hunt). "User present" is sent
      when the keyguard is *dismissed*; a screen woken inside the lock delay (Samsung's "Lock automatically
      after…", Pixel's "Lock after screen timeout") never showed one, so no broadcast came and the looks
      never started — while screen-off had still taken the cover down. `ACTION_SCREEN_ON` now starts them
      too unless `isKeyguardLocked` says a keyguard is up (`UnlockLook.lookOnScreenOn`; unknown looks). A
      look that lands on the keyguard only looks past it, so the cost of looking for nothing is four reads.
      Only `onUnlocked` counts a pickup. ⚠️ **This is not invariant 85's screen-on pusher coming back**
      (invariant 88, his battery choice): one bounded run of looks per wake, no timer, no alarm.
      `CodeShapeTest`'s dead-man check allows `ACTION_SCREEN_ON` in exactly that branch and nowhere else.
    `UnlockLookTest` (10).

126. **Recents does not show what a cover hid.** The second gap of invariant 125, in Recents
    (`com.miui.home`). Android's picture of a task for Recents is taken from the app's own window, **without
    our overlay**, so the card of every app that left the screen covered is a picture of exactly what was
    blocked — and it stays until the app leaves the screen again uncovered. A cover protects the moment;
    Recents kept the picture.
    - **The primary answer is Xiaomi's, not ours:** Blur app previews (Settings ▸ Home screen ▸ Arrange items
      in Recents ▸ Blur app previews, a switch per app and per space; Xiaomi's support pages give that path).
      It works inside the launcher with no gap and nothing for us to get wrong.
    - **The backstop, `RecentsShield`.** While Recents is on screen (`com.miui.home` in front with
      `com.miui.home:id/clearAnimView` visible, or `com.miui.home.recents.RecentsActivity` as the window class
      — both named by outside sources, **not read on his phone**), an opaque panel over the picture of every
      card whose name (`RecentsScreen.key`/`names`) belongs to an app blocked right now for what it shows
      (`blockReason` + `hidesFor`: never for the Allowlist, which would hide Recents itself, nor the 5 % lock)
      or left with a cover over it (`RecentsTaint`). The card is found by shape (`cardFor`: 20-95 % of the
      screen wide, 1.3× taller than wide, holding the name or starting just under it, smallest wins); the name
      stays visible (`patchFor`), so he sees which card is hidden.
    - `RecentsTaint` is noted at every real foreground change and at screen-off, **before** the cover comes
      down, from the cover's own state (`BlockOverlay.ownerPkg`, `counterKey`, `isAppBlock`, and the new
      `BlockOverlay.why`): a whole-app block, a page/word, a Short, the feed or a Gemini temporary chat
      taints; the guard, a purchase sheet, the battery-saver menu, the Allowlist and the 5 % lock do not
      (`coverTaints`). Leaving the app uncovered clears it — Android has just taken a new picture of
      something we let him see. Package names in our own prefs, never in a report; 14 days, 30 apps.
    - ⚠️ **`TYPE_ACCESSIBILITY_OVERLAY` + `FLAG_NOT_TOUCHABLE`, deliberately.** Android 12+ drops a touch that
      passes through an opaque *application* overlay (untrusted-touch occlusion), which would freeze the card
      under the panel; an accessibility service's overlay is trusted, so the card can still be swiped away
      (which really deletes the picture) or opened (and covered there). Laid out in screen pixels: no inset
      fitting, cut-out mode from `CoverWindow`.
    - Read off the main thread (`recentsScanJob`, cancelled in `onScreenOff`). Throttled, not debounced: 100 ms
      during a visit or after the launcher's window changes, 300 ms for its other events (a home-screen widget
      talks all day), a 600 ms tick while panels are up; a sooner booking replaces a later one. **Any event at
      all while a panel is up books a read**, so a panel never outlives Recents by more than one tick. The
      hidden names are worked out on the main thread (they ask `blockReason`), only once the clear-all
      button has said Recents is open, and at most every 3 s — the home screen's chatter costs one look.
    - **Fails open, and measured:** `SilenceLog.RECENTS_SEEN` / `RECENTS_HID` / `RECENTS_ODD`, report `recents`
      ("12 seen 5 hid 0 odd"), and a row on "What the blocker sees". `none yet` after days of use on his phone
      means the marker is wrong and nothing has ever run; `odd` means a blocked name was found with no card
      shape around it and that picture showed. ⚠️ **His phone reported 26 odd in 177 visits** (Dec 2026). The
      likely cause, reasoned and not measured: a card half off the screen is reported cut to its visible part,
      too short for a card, and was left showing. Since 1.212 a cut card counts and is covered
      (`isCutCard`/`cutCardFor`). The totals never reset, so read what `odd` **grows** by, and
      `recentsShape`: the boxes of the last odd one in percent of the screen, no name and no app. **Not covered by design:** the animation into Recents, before
      its tree can be read. The OS blur covers that.
    `RecentsScreenTest` (13), `RecentsTaintTest` (9); `SilenceLogTest` 9 → 13 counters.

127. **An uninstall popup is about us only if the POPUP names us — not an icon behind it.** 12 Dec 2026:
    uninstalling any other app was blocked as if it were ours. Report #342 (1.202) carried seven
    `guard-launcher` covers. Invariant 110's rule read the whole active window as one string — "a popup
    that names `appblocker` and an uninstall word" — and on HyperOS the long-press menu is drawn **in the
    home screen's own window**, so the icon row's "AppBlocker" label sat in the same string as another
    app's "Uninstall". Any app's menu, on a page that showed our icon (or in the drawer, which lists every
    app), bounced him home.
    - `LauncherUninstall.mightMatch(text, popup)` is the old whole-window test, kept as a cheap filter;
      `matches(pieces, popup)` decides, on the window **node by node** (`guardScreenPieces`): one line that
      names us AND says uninstall (`Uninstall "AppBlocker"?`), or a line naming us that is **not** on an
      icon or a list row (a dialog title), with an uninstall word anywhere. An icon is anything
      long-pressable; a row is a node with `collectionItemInfo`; both mark everything under them. The
      window root is never asked (a launcher may make its whole surface long-pressable for edit mode).
    - The security-centre popup arm (`settingsUninstallPopup`) asks the same two looks — Settings' app list
      names every app too.
    - A popup that only "maybe" named us (our icon behind a menu) still gets the two delayed re-looks: the
      real dialog may be on its way.
    - ⚠️ Still **not measured on his phone**: the guess is that HyperOS icons are long-clickable nodes. If
      they are not, the rule degrades to exactly the old one (never weaker). Device admin ("Prevent
      uninstall", `admin on` in #342) is the first line regardless — Android refuses the uninstall.
    `UninstallGuardTest` pins that case: home icons + "app info" + "uninstall" ⇒ no cover.

128. **Grok is blocked completely, with no switch.** 12 Dec 2026, his choice. Built exactly like invariant 112.
    `service/GrokBan.kt` (pure): every `ai.x.*` package (xAI's reverse domain; the Grok app is
    `ai.x.grok`) and the addresses `grok.com`, `x.ai` (grok.x.ai, accounts.x.ai), `x.com/i/grok` and
    `twitter.com/i/grok` (listed twice: the `r` in "twitter" is not a word boundary). Asked SECOND in
    `decideBlock`, right after Instagram and before the danger zone, update pause, essentials and
    Allowlist, as `BlockWhy.GROK`; after Instagram in `WebContentFilter.checkUrl`; in `recheckMatters`,
    the Recents candidates, `CoverCoach` ("Grok"), the suggestions filter and the coach's action filter
    and prompt. No setting — `GrokBanTest` fails if SettingsStore ever says "grok".
    - ⚠️ **The Grok tab inside the X app is not covered**: it is X's own screen in X's package. Blocking X
      closes it; that is his decision, not this file's.

129. **Social media, dating and AI chat apps are never left out of the word check.** 12 Dec 2026, the
    owner's rule: where trouble can start, words are always read. Invariant 87's picker offered every app
    except browsers.
    - `WordSkip.NEVER` (Reddit + its third-party apps, X, TikTok, Snapchat, Facebook, Pinterest, Tumblr,
      Bluesky, Mastodon, LinkedIn, BeReal, VK, Twitch, Telegram ×4, Discord, Kik, six dating apps,
      Character.AI, Chai, Replika, and every other AI assistant — ChatGPT, Gemini, Copilot, Perplexity,
      DeepSeek, Poe, Le Chat, Pi, Meta AI — the owner's choice the same day) plus the Instagram and Grok bans =
      `neverSkipped`: `skips` answers no for them even if stored, and `allowed` drops them on every write, Strict or
      not (a strengthening).
    - `mustBeChecked(pkg, category)` adds **any app the picker resolves as `SOCIAL` that is not in
      `MESSENGERS`** — so a feed nobody listed is still caught. The picker does not offer these; the Blocked
      words screen takes them off the stored list as soon as the app list has loaded.
    - **His own picks stand:** WhatsApp (a messenger) and YouTube (Entertainment; Shorts have their own
      scan) stay skippable, Spotify and Claude stay `ALWAYS` — **Claude is the only AI app that is.** Do not add them to `NEVER` without his word.
    `WordSkipTest` (+6).

130. **A browser the app cannot read is always blocked outright — no switch.** 12 Dec 2026, his
    choice. The 1.202 report said `blockUnsupported false`: the switch had been off, so every browser
    outside the readable lists was a way round every site block, Instagram's and Grok's included.
    - **The setting is gone, not forced.** `SettingsStore` has no getter or setter (the old
      `block_unsupported_browsers` pref is inert), `BlockInputs` lost `unsupportedBrowserBlockingActive`,
      and `decideBlock`'s last branch is `if (i.isUnsupportedBrowser)` alone. Templates lost
      `QuickOption.UNSUPPORTED` (a saved template naming it still loads: `fromKey` drops it). The editor
      shows the row on and greyed out; Diagnostics says "always on"; the report field `blockUnsupported`
      is gone (it would read `true` every time).
    - **The old "only while something is filtered" condition went too, on purpose.** It made the switch
      do nothing with no words and both adult filters off. Since invariants 112 and 128 there is always
      something an unreadable browser gets round — instagram.com and grok.com are read from the address
      bar — and so is every blocked app's site.
    - **What it costs:** a browser in neither `KNOWN_READABLE_BROWSERS` nor this phone's learned list is
      blocked for good, because a blocked browser is never read and so never learns. That was the known
      price of the switch and is now the price of the rule; it is why the readable seed matters, and why
      `isUnsupportedBrowser` asks `isRealBrowserPkg` (the strict set, invariant 13) — an ordinary app that
      opens links must never land here. Profile ▸ "What the blocker sees" lists which browsers are blocked
      outright. Mi Video stays blocked whatever is learned (invariant 98).
    - `CodeShapeTest` "unsupported browsers have no switch" fails if a setting, an input or a template
      option for it comes back; `BlockDecisionTest` asserts it holds with Quick Block paused and in
      Allowlist mode with the browser allowed.

131. **Mi Browser is blocked completely, with no switch.** 12 Dec 2026, his choice.
    `service/MiBrowserBan.kt` (pure): `com.mi.globalbrowser` (global MIUI/HyperOS — his phones),
    `com.mi.globalbrowser.mini`, `com.miui.browser` and `com.android.browser` (the China-ROM name; on
    another brand that name is the old AOSP browser, and blocking it too is accepted for a personal ban).
    Asked THIRD in `decideBlock`, after Instagram and Grok, as `BlockWhy.MI_BROWSER` — **by package, not
    through the browser sets**, so it holds even if Mi Browser is never recognised as a browser, and
    whatever `KNOWN_READABLE_BROWSERS` says (its Mi Browser entries stay: what they record about the
    toolbar is still true, and they are inert while the ban stands). Also in `recheckMatters`, the
    Recents candidates, `CoverCoach` ("Mi Browser"), the suggestions filter, the coach's action filter
    and prompt, and Diagnostics' browser list. **The app only** — no sites; blocked sites stay filtered
    in his other browsers. ⚠️ If Mi Browser is still the default browser, every link from another app
    lands on its cover: the fix is his default-app setting, per space, not an exception here.
    `MiBrowserBanTest` (7) fails if SettingsStore ever names it.

132. **One tap locks every social media app except WhatsApp, plus YouTube, until 6:00.** 14 Dec 2026, his
    ask: in a hard moment one tap must be enough, without opening Quick Block and waiting for its list.
    His picks: **until 6:00**, and **nothing else** (no AI apps, no browsers). `data/PanicLock.kt` +
    `ui/PanicButton.kt`, first card on the Blocking tab after the banners that mean blocking is not
    running.
    - **A lock, not a rule.** `ItemLocks.lockAllFor` (one write for every app, `commit()`; a failed write
      locks none and says so) — so it inherits invariant 95: blocked through a paused Quick Block and
      Allowlist mode, kept on every block-list write, lengthened never shortened, shown in Profile ▸ Locks.
      No new enforcement path: `decideBlock` already asks `itemLocked`.
    - **No loading:** the tap reads `getInstalledApplications(0)` and the cached AI categories, never the
      icon-decoding picker list (`InstalledAppsRepository`), which is the wait to avoid. No confirmation —
      that is the point.
    - **Which apps:** `WordSkip.SOCIAL_FEEDS` (the social half of `NEVER`, split out for this), anything
      else categorised SOCIAL, and `PanicLock.YOUTUBE` (YouTube, ReVanced, Vanced, NewPipe, LibreTube).
      **Spared:** WhatsApp by name, every `WordSkip.MESSENGERS` app (texts, Signal, Messenger, Teams, Zoom),
      `ALWAYS` and `AI_APPS`, the three bans (already blocked), and the essentials the low-battery lock
      keeps open (phone, texts, keyboard, home) — **a lock is asked before the essentials check in
      Blocklist mode**, so one landing on the dialer would block it.
    - **Time:** until the next 06:00 (`SmartSuggestions.msUntilMorning`), **never under 3 hours** — a tap
      at 05:50 would otherwise lock for ten minutes. That floor is our choice, not his; tell him.
    - Known gap: a social app installed *after* the tap is not locked until he taps again (the card says
      so). `PanicLockTest` (9).

133. **The block screen's pieces fade in one after another; the backdrop never does, and the fade
    always finishes.** 16 Dec 2026. v1.206 brought the whole cover down like a shade (his pick of three
    drawn options); the same day, after seeing it, he preferred the pieces on the cover fading in.
    v1.207:
    - **The shade is gone.** The window's 120 ms fade in and 220 ms fade out (`block_cover_in`/`_out`)
      are back exactly as they were before v1.206.
    - **`BlockOverlay.playEntrance`** fades each piece in and lifts it `ENTRANCE_RISE_DP` (8 dp): the
      content stack's children in the order they stand on screen (`BlockArrangement` reorders them in
      place, so his arrangement decides the order — which is why it runs at the END of `show()`, after
      `applyArrangement`), then Got it, then Talk to coach. First at 60 ms, 70 ms apart, 300 ms each:
      about 0.7 s for six pieces. A hidden piece takes no turn; a divider or spacer (no id) comes in
      with the piece after it. Every theme and layout; the picker's preview is a still, untouched.
    - **The backdrop (the root) is never animated by it.** What is covered is covered from the first
      frame; only what is drawn on it arrives in turn. The window takes touches from its first frame,
      and a piece still fading is still touchable — an early tap on Got it closes, its one job.
    - **It runs only when the cover is attached** (`entering`). A redraw of a cover already up — the
      same block, or a new one over it — does not fade in again; that would read as a second block.
    - **It always finishes.** `entranceDone` puts every piece in place `ENTRANCE_BACKSTOP_MS` after the
      last should have landed; `settle()` does the same on every removal, so a reused cover never
      starts blank. A fade stuck at nothing is a block screen with no words and no visible way out.
    - `CodeShapeTest` ("the block screen's fade-in always finishes and never fades the backdrop") fails
      on a missing backstop, a backstop that does nothing, a `finishEntrance` that leaves a piece
      faded, a `settle()` that skips it, an entrance that animates the root, or one that runs on every
      redraw. All six were broken on purpose and watched fail.
    - Not measured on his phone (invariant 106's window-fade question is still open; the pieces'
      fade is on the view and runs regardless). The backup Compose screen (`BlockScreenActivity`)
      keeps Android's default transition.
    - **v1.208: the fade was sometimes hard to see.** Two causes, both fixed.
      (1) *Sometimes:* v1.207 started the animations at attach, and the quote fit's pre-draw listener
      skips frames while it shrinks a long quote (up to 24), as does a slow first layout — the
      animators kept time while nothing was drawn, so on those blocks most of the entrance was over
      before the screen appeared. Now `playEntrance` only hides the pieces (`entrancePending`) and
      `startEntrance` runs from the pre-draw listener on the first frame that will really be drawn.
      A no-frame backstop (`ENTRANCE_NO_FRAME_MS`, 1.5 s) still finishes them if no frame comes.
      (2) *Hard to see:* 300 ms with a steep ease-out was 89 % opaque at 150 ms, with an 8 dp lift.
      Now 520 ms on a slow-in/slow-out curve (`PathInterpolator(0.4, 0, 0.2, 1)`), a 20 dp rise, 100 ms
      apart, the first 120 ms after the first frame (once the backdrop's own fade is done), and the
      icon pops from 0.8 with a slight overshoot. About 1.2 s for six pieces. **A notice** (a cover with
      a `CoverHold`, under a second on screen) gets the quick set (0 / 40 / 260 ms) so its title can be
      read before it goes. `CodeShapeTest` now also fails if the start moves back to attach, if the
      started entrance loses its backstop, or if it touches the backdrop (each broken on purpose).

134. **Time check-ins: a card that never takes a touch, never sits on a cover, and counts only the
    "I'm struggling" apps.** 16 Dec 2026, his ask: something that warns after too much social media.
    His picks of four drawn options: **a small banner that slides in and goes again** (not a pause
    screen, not black & white, not a notification), **after 15 minutes in one go, then every 10**, on
    **the same apps as "I'm struggling"** (`PanicLock.isTarget`: social media plus YouTube, never
    WhatsApp or messengers).
    - **The clock is `data/SocialSitting`** (pure, `SocialSittingTest`): a sitting runs across every
      counting app (TikTok then Reddit is one go); a trip out shorter than `BREAK_MS` (2 min) pauses it
      and is taken out of the minutes; 2 min away — any other app, home, screen off — ends it. A card
      that comes late books the next one ahead, never a burst to catch up. Monotonic time only.
    - **Event-driven, no polling.** `noteSocialSitting` runs on every confirmed `onForegroundChanged`
      (after the stray-window and stillOnScreen rejections, and not only on a package change, so a
      missed "back again" event is found by the next one) and books ONE handler callback at the due
      time. Outside a social app nothing is booked at all. The tick re-reads the real active window
      before drawing: a non-counting app ends the sitting (the leave event was missed), our own UI
      pauses it, and a cover, the shade or an unreadable tree means "look again in a minute". The
      next look is booked outside `guarded` (invariant 35), a throw waits `RETRY_MS`, and no delay is
      ever under `MIN_DELAY_MS` — a due time in the past can never become a loop.
    - ⚠️ **The card is a `TYPE_ACCESSIBILITY_OVERLAY` with `FLAG_NOT_TOUCHABLE`** (`SocialNudgeBanner`),
      for the reason `RecentsShield` found: Android 12+ drops touches passing through another app's
      opaque ordinary overlay, so the strip under the card would go dead for five seconds. And an
      accessibility overlay stacks ABOVE the block cover — so the watcher removes the card right
      before every `overlay.show`, on screen off and on destroy, and the tick never draws over a cover.
      `removeNow` takes the window down even if the exit animation never ends.
    - **Outside Strict Mode, both ways** — a reminder, not a protection, the same reading as the black
      & white screen (Profile ▸ Appearance). On by default (he asked for it); per Android user, so each
      space has its own setting. Since 1.214 its settings are a page of their own in Profile ▸ Appearance
      (`ui/SocialNudgeScreen.kt`, with a still of the card in its own colours), no longer a card on the
      Blocking tab: he found it not important enough for the main page. Nothing about it leaves the phone;
      no report field.
    - `CodeShapeTest` ("the check-in card stays out of the way") fails on an ordinary overlay, a
      touchable card, a missing removal backstop, a cover raised without removing the card first, a
      screen off that leaves it up, or a tick that does not ask about the cover. All six broken on
      purpose and watched fail.
    - **Found on the way:** the Blocking tab's `NEW_SCHEDULE_INDEX` was still 4 after v1.204 put
      "I'm struggling" above it, so the Schedules tile scrolled to the tiles. Now 5, and
      `CodeShapeTest` counts the list items instead of trusting the number.
    - Not measured on his phone: whether HyperOS shows an accessibility overlay's shadow, and how the
      card reads over a full-screen video. The design is a deep-navy card, so it reads over both.

135. **The block screen's piece editor says only what is true.** 19 Dec 2026, from checking the 1.209 redesign
    (all measured on the API 34 emulator):
    - **"He moved something" is stored, not guessed, and belongs to one layout.** `Arrangement.orders` (the sixth
      field) holds his order per layout id. `order == default` used to mean "untouched", and Sanctuary's only
      possible swap (quote above app) spells exactly the enum's order, so Move up / Move down did nothing there.
      One list for all looks also meant a swap on Sanctuary put the minutes on top of Monolith's card. Ask
      `orderFor(layoutId)`; the old single `order` (1.208 and older) still counts where he has not moved since.
    - **Default / Auto puts the layout's own side back** (`base_gravity` tag). The cover's view is reused, so
      "leave it untouched" kept the last choice until the service restarted.
    - **A choice that changes nothing is not offered** (`BlockLayout.canAlign`: Sanctuary and Quote have only
      full-width pieces).
    - **Nothing is cut in half.** `HeaderBarLayout` gives the minutes a second line when they and the title do
      not both fit whole; `shrinkNumberOnce` makes a number smaller rather than "12 / 6". Both run in the same
      budgeted pre-draw fit as the quote.
    - **A hairline stands between two pieces** (`tidyDividers`): never above the first or below the last, and
      never two in one place when a piece is switched off.
    - **Monolith's pieces fade one by one on its card** (invariant 133), the card's surface with the first.
    - `BlockScreenDesignTest` walks every order the editor can reach; `BlockScreenMatrixTest` measures the
      title, the number, a move, and the way back to Default on every layout.
    - Same check, Locks: "Make longer" offers only lengths that end later than the lock it already has
      (`ItemLocks.longerChoices`). It used to open on 30 days and print that date for a 50-day lock.

136. **A list nobody can read, and words that count only in a search.** 21 Dec 2026, his ask: block sex and
    prostitution sites, German ones included. Measured first: the readable lists held about a hundred sites,
    no German one and no escort, brothel or sex-ad site in any language, and the word pack had no German at
    all. A family DNS filter does know these sites, but it is a phone setting that can be off, so the lists
    have to stand on their own.
    - **`adult_hosts.bin` (`AdultHostList`)**: about 140,000 sites as five bytes of SHA-256 each, sorted.
      Matched on the whole host and its parents, by the address only. ⚠️ **Never write the names down**, not in
      the asset, a test, a commit or a reply: this repository is public, and nobody is to be handed them. ⚠️
      An entry locks the browser for hours, so what goes in must be proven: `tools/build_adult_hosts.py` says
      how, and the first build without those rules held a pizzeria, a sclerotherapy clinic, two sites that
      fight pornography, a film database and the address browsers use to ask whether a DNS filter is on. A
      wrong entry: `remove HOST`, which also keeps it out of later builds.
    - **`adult_search_words.txt` (`AdultSearchWords`)**: "Bordell" on a page is news and "Nutte" in a chat is an
      insult, so these are matched against the text behind `q=` and nothing else, not even the rest of the
      address (a newspaper puts its headline there). Ordinary words ("escort", "puff") are marked `+` and need a
      place beside them, or to be the whole search. ⚠️ **Half-typed text is not a search**: the bar hands over
      every letter, and "escort" on the way to "escort vehicle" would lock the browser.
    - Both follow the "Porn sites blocking" switch. (This line used to add "and its wait", as the notes of
      1.210 did. It had none until invariant 146.) `WebContentFilter.get` keeps a filter only when
      all six files loaded, and a site list that is cut short counts as a failed read, not as "not listed".
    - `AdultHostListTest` holds the everyday and help sites that must never be listed, the searches that must
      block, and the ones that must not.
    - Not covered: sites opened inside another app's own browser, where no address is read. The readable
      lists and the word pack still read the page there.

137. **Every AI chat is read for words, Claude included, and the request counts there.** 23 Dec 2026, his
    choice. **Ends invariant 96** (and the Claude half of 94 and 129): `com.anthropic.claude` moved from
    `WordSkip.ALWAYS` to `WordSkip.AI_APPS`; `ALWAYS` is Spotify alone (and imo since invariant 153).
    - **The pack alone would have missed it**: it knows explicit words, not a request for them.
      `service/AiStoryRequest.kt` (pure; English, German, Arabic) matches a flavour word near a kind word on one line,
      in the AI apps and on their websites only, through `WebContentFilter.checkAiChat`. Follows the adult pack's
      switch. A hit is an ordinary word hit: cover, 6 h lock, a danger strike.
    - ⚠️ **An AI site is never learned** (`DangerZone.siteFor`, invariant 142). Two browsers catching a word on claude.ai would otherwise have
      learned it as an adult site and blocked it for good. Claude is never banned outright: a full ban was built and
    undone the same day, because the app is needed. `AiStoryRequestTest`, `WordSkipTest`.

138. **The mid-use check is armed through one door, and a booked look is only ever brought forward.** 23 Dec
    2026, bug hunt. A declined cover books a look for the moment its grace ends (`bookGraceRecheck`). Five
    places removed `recheckRunnable` and posted their own 30-second tick, the most common one a few lines
    after that booking was made, while `graceRecheckAt` went on saying a look was booked, so nothing booked
    another. A blocked app whose screen stood still sat uncovered for up to 30 seconds after a Home that did
    not land. `armRecheck` / `cancelRecheck` are the only two that touch the runnable now, and
    `CoverGate.nextLookMs` (pure) decides: the booked look outranks the tick, holds for an app with no rule
    of its own, and is due now when overdue. `CoverGateTest`, `CodeShapeTest`.

139. **A one-tap shortcut can only add to a schedule.** Same hunt. A template's Apply and the coach's daily
    limit looked a schedule up by **name** and wrote their own over whatever they found: a schedule he had
    widened went back to the template's hours, also during Strict, and a limit lost every app added to it
    since, or was raised. `data/ScheduleShortcuts.kt` decides both now: during Strict a schedule that is
    on is never rewritten (the template goes in beside it), a limit keeps its apps and is only lowered, and a
    schedule of another kind that shares the name is not theirs. `ScheduleShortcutsTest`.

140. **An editor saves its change, not its list.** Same hunt. Quick Block's Save handed over the whole
    staged selection, and the difference to the live list was read as his wish. Everything the editor had
    never shown was "un-ticked": an app `NewAppWatcher` blocked meanwhile, and every app the list had not
    finished loading. `ListEdit(from, to)` is what he saw and what he left; `on(current)` applies only that.
    Both writers take one (`commitQuickBlock`, `editKeywords`), and their Strict and lock rules run after it.
    The shape to grep for: a staged copy written back whole. `StrictEditsTest`.

141. **Nothing reads or covers a call.** Same hunt. The word check read the phone app like any other, so a
    blocked word in a contact's name or the call log locked calling, emergency calls included, for six
    hours. `findEssentialPackages` holds every call surface (`LowBatteryLock.CALL_SURFACES`, the default
    dialer, whatever answers `ACTION_DIAL`), and `shouldScanPkg` answers no to all of them.
    ⚠️ The SMS app is still read: messages are content. He was told; it can go on "Skip these apps".
    `LowBatteryLockTest`.

142. **What the phone learns for good comes only from the address the hit was found at.** Same hunt. Two
    browsers and a site is blocked for good (his idea), but the evidence was written against the last site
    *read*: a word typed in a new tab counted against the page he had left, and a search counted against the
    search engine. The match was `contains` on the whole address, so a learned `x.com` was also netflix.com.
    `DangerZone.siteFor` says which hosts may be remembered at all (never a search engine, an AI assistant or
    typed text), a hit from the 24-hour wide list teaches nothing (`Hit.wide`), an address naming two sites
    teaches nothing (`WebAddress.onlyHostIn`), and a learned site matches as a whole name. Entries that break
    these rules, from older versions too, are neither enforced nor shown. `DangerZoneTest`, `CodeShapeTest`.
    What takes a wrong one off again is invariant 149.

143. **A web address is taken apart in one place: `service/WebAddress.kt`.** Same hunt.
    - *His own entries.* The box says "add a word **or site**", and the easy way to add a site is to paste its
      address. Measured: `https://www.site.com/`, `https://site.com`, `www.site.com` and `site.com/` all
      matched nothing, because a browser shows `site.com`. `WebAddress.entry` cuts an address down to what
      every spelling shares and leaves a word or a phrase alone. Asked by both matchers and by
      `StrictEdits.coveringSiteWord`, so an entry saved before works too, and by both boxes, so the list
      shows what is blocked.
    - *An address inside an address.* Seven places cut the host out with `substringAfter("://")`, which finds
      the first `://` **anywhere**: `listed.com/?from=https://google.com` was read as google.com. A scheme
      stands at the front (`withoutScheme`); `hostIn` is the site he is on, `hostsIn` also what the address
      carries (an archived copy, a proxy). ⚠️ Look a site up in all of them, learn from none: `onlyHostIn`.
    - *Translated pages.* `www-some--site-com.translate.goog` is `www.some-site.com`; Google offers that link
      under every foreign result, and no list knew the name. Reasoned from how those hosts are
      spelled, not measured on his phone.
    - "What the blocker sees" recorded what was typed into the bar word for word; now only that it was a search.
    `WebAddressTest` fails when another file cuts at `://` itself.

144. **"Not known yet" is not "off", and "can't tell" is not "over".** Same hunt; invariants 4 and 11, found
    in three more places.
    - *The screens started from "no Strict session".* `FocusViewModel` gave 0 until the database answered, and
      every switch Strict locks goes by it. It starts from `StrictSnapshot`, as the watcher does.
    - *An impossible clock erased what it could not judge.* After a restart only the wall clock is left, and
      one standing before the session began reads 0, on purpose: it must not **revive** an old session. But the
      Strict row and every lock were also **deleted** on that 0, so an empty battery, or a date set back by
      hand, ended a week or a 30-day lock for good. `SessionClock.isOverAt` is the question to ask before
      forgetting one. ⚠️ This is not the forward jump (see "Post-reboot the wall clock is the only
      information there is"); that one still stands.
    - *Schedules had their Strict rule on the buttons only.* An open delete question went through. The rule is
      `StrictEdits.mayWeaken`, asked by all three writes in `ScheduleViewModel` and shown by both screens.
    `NotKnownYetTest`, `SessionClockTest`, `ItemLocksTest`, `StrictEditsTest`.

145. **What a screen says is held to what the code does.** Same hunt. Texts had stayed behind when rules changed:
    the counter page promised that the coach is never told the count (it is, by his choice, invariant 114), a
    covered word "locks for half an hour" (six hours since 111), Instructions described the after-update
    pause (gone since 92), Insights counted social media as neutral because it compared labels that had been
    renamed. So the waits, the counted things (`data/BlockedThing.kt`), the usage buckets
    (`AppCategory.bucket`) and the end times (`ui/MomentText.kt`) each have one source, and `ShownTruthTest`,
    `BlockedThingTest` and `GuardWaitsTest` compare the words with it, in both languages.

146. **Both adult switches go off the same slow way, and only through `AdultOff.set`.** Same hunt. "Adult
    content pack" (the words, Blocked words screen) had its paragraph and seven days since invariant 111.
    "Porn sites blocking" (Quick Block editor ▸ Extra options) is the switch the 140,000 sites and the search
    words of invariant 136 hang on, and it went off with one tap and Save, while the notes of 1.210 and this
    file said it had the same wait. He had been told so, so it was repaired, not asked.
    - **How it happened:** the wait was written inside `KeywordsScreen`. `data/AdultOff.kt` holds it now
      (7 days, then 30 minutes, one request per switch) and `ui/AdultSwitch.kt` draws it for both screens. The
      rule is checked again at the write, because the editor saves long after the tap.
    - Nothing else may switch either one off: `GuardWaitsTest` reads the sources for it. On is always instant,
      Strict refuses the off, and saving something else on the page leaves a running wait alone.
    - Reports carry `adultList` next to `adultPack` from 1.212. Before that, a space with the site list off
      looked like any other.
    - ⚠️ **"It follows the same switch" is a claim about code.** Before writing that a new thing shares a wait,
      open the switch and look.

147. **A time of day is written the way the phone writes it, in one place: `data/PhoneClock.kt`.** 23 Dec 2026,
    "add all three improvements" (147-149 are the three). Three screens asked for the phone's 24-hour switch,
    the rest said 6:00 PM or 18:00 for everyone, and two sentences had a time typed into them.
    - The switch is read fresh each time, **in the phone's own language and not the app's**: until somebody
      touches it, Android answers by language, and English chosen for the app on a German phone said 6:00 PM.
    - Times in schedules are minutes since midnight and are written in UTC. A real day has a night without 02:30.
    - Reports, logs and the coach's data keep one fixed form. The coach is told which kind to answer in
      (`AiCoach.clockRule`).
    - `PhoneClockTest` fails on a time written in any other file, on a time picker of the wrong kind, and on a
      time typed into a sentence, in both languages. `PhoneClockDeviceTest` turns the real switch.
    - **One kind of digits on a page, 1, 2, 3, and dates in the page's language.** `%d` in a text and
      `"%d".format(…)` write ٥ in Arabic while Kotlin's `toString()` writes 5, and both stood on one page. So a
      number goes into a text as `%s`, `Locale.ROOT` formats it, and a date takes `PhoneClock.textLocale`.
      `LocaleSafetyTest` fails on the rest. An older note left the on-screen clocks in the phone's digits;
      this replaces it.
    - ⚠️ **Compose turns a page round for Arabic, but not what a `Canvas` draws and not a finger's x.** The
      hours and days under the bars on Insights turned, the bars did not, so almost every bar stood over
      another one's label. A swiped schedule went against the finger. No test knew; it was seen on the drawn
      page. `RightToLeftTest` (androidTest), and `CodeShapeTest` wants `LocalLayoutDirection` where an x is read.
    - ⚠️ **A finger is measured on something that stands still: `pointerInput` before `offset`.** The swipe on a
      schedule was measured on the card, which moves with it. Compose passes on no event in which the finger's
      place on the element is unchanged, so of whole-pixel steps every second one was lost: 540 px of finger
      moved the card 303, short of the third that asks, and it slid back. `RightToLeftTest` found it on its first
      run on a real Android. Here it had passed, on a screen 1078 px wide where the steps were 53.9. `CodeShapeTest`.

148. **The coach has a switch, and `AiCoach.post` is the one gate behind it.** Profile ▸ Protection, per Android
    space (`SettingsStore.coachOn`). Off, nothing goes to Google: every request passes `post`, which asks before
    it connects and again before it uses the answer. The four callers ask too, so nothing waits for a reply
    that cannot come. `CoachOffTest`, `CoachSwitchTest` (androidTest).
    - **No answer yet means "as the set-up was".** An app that is already set up keeps its coach; a new one sends
      nothing until its page in the set-up is answered. Before this, a first start sent the names of all
      installed apps to be sorted before a single page had explained anything.
    - **A page of the set-up takes no taps for its first half second** (`rested` in `OnboardingScreen`). The next
      button is where the last one was, so the second tap of a double tap skipped the name and answered this
      question unread. The first fix guarded the page that was leaving, which is not the one that gets the tap:
      `CoachSwitchTest.aDoubleTapInTheSetUpGoesOnePageOn` taps the place, as a finger does.
    - **Outside Strict Mode, both ways:** no block hangs on the coach. The categories it gave stay, new apps are
      sorted by the phone alone.
    - Its button on the block screen goes `INVISIBLE`, never `GONE`: with its room gone, "Got it" moves down
      onto the phone's own buttons (`BlockScreenMatrixTest.withoutTheCoachGotItStaysWhereItWas`).
    - Deleting the chat and what it remembers is offered and never ticked. An old personal key is left alone.
    - Reports carry `coach` on/off. A screen that names the coach asks `coachOn()`; the privacy texts have a
      second wording for a phone without one.

149. **A site the phone learned comes off by the adult switches' own road.** There was no way: a wrong one
    waited for an update. Now it is at the bottom of Blocked words: the bin, the paragraph, seven days, the bin
    again within half an hour, never during Strict (`AdultOff.Site`, `ui/LearnedSiteList.kt`). The wait was my
    pick, the same as the switches of 146, and he was told so.
    - **Each site waits for itself.** One served wait may not open the rest of the list.
    - **It is not learned again** (`SettingsStore.freedSites`), nor any part of it. Its pages are still read for
      words, so without this it would have been back the same day.
    - **One writer: `data/LearnedSites.kt`.** The watcher used to add to its own copy, read at connect, and store
      that: the shape of 139. It only reads now, and follows `KEY_LEARNED_DOMAINS`.
    - The list is folded. Nobody should meet the names of adult sites on the way to adding a word.
    - `LearnedSitesTest`, `GuardWaitsTest`, `LearnedSiteListTest` (androidTest).

150. **A page says what a setting does, how long a wait is and what gets locked, and then stops.** 1.214, his ask:
    less talk everywhere. What's new went from about 61,000 words to 5,500, the long texts on the pages to about half.
    - **The ceilings are tests** (`GuidanceLengthTest`: 28 words a text and a total per guide, with the few that
      may be longer named; `ChangelogTest.entriesStayShort`). A text that is too long gets shorter; the number
      stays. The why and the history belong in this file.
    - **What was not cut:** what is read, stored or sent before somebody agrees to it, every wait, and the reason
      on a block screen. "What the blocker sees" folds its explanations and opens the ones that need a hand.
    - **A new text goes into `strings.xml` with its Arabic.** On the way, the coach's greeting and all its error
      messages turned out to be English on an Arabic phone, and so did the name card of "Your profile".
    - **The update popup** (`ui/UpdatePopup.kt`) is one card for the offer, the download and a download that did
      not come. A layer over the window, not a Dialog (see the quirk below). Only its buttons are pinned, so they
      stay on screen however long the notes and however large the letters. It shows the release note as it was
      written, so that has to be short too: one plain sentence, then points starting with "- ".
    - A tap beside it means Later, but never stops a download. **After Cancel nothing may bring it back:** a
      stalled transfer gives up with an error of its own half a minute later, so `UpdateViewModel` asks the job
      whether it was cancelled, never the exception.
    - It is drawn by the version that is *installed*. A change to it is first seen one update later.
    - `UpdateNotesTest`, `UpdatePopupTest` (androidTest).

151. **An adult story is known by its phrases, and one phrase alone is never one.** 24 Dec 2026. A story can be told,
    and asked of an AI, without a single word the pack knows. `service/SoftWords.kt` (pure) knows whole phrases in
    English, German and Arabic, and counts the *different ways of telling it*: three on one screen of any page or app,
    two in an AI chat (also when they go by within ten minutes), and one when it is asked for, that is within 14 words
    of a word for writing or telling. Typed into a search, one of a smaller set is enough.
    - **The list is hashes** (`assets/soft_words.bin`), like the site list and for the same reason (136): the repository is
      public, and such a list is nobody's reading. It is built outside it, by the browser extension's
      `tools/phone-soft-words.js`; its phrases stay out of comments, commits and tests here. `SoftWordsTest` makes its own
      list about boats and checks the real one only where its samples are at hand (`SOFT_WORDS_SAMPLES`).
    - ⚠️ **The watcher hands over the screen as one long line**, so there are no sentences to go by, only distance. The
      numbers were measured: on 607 screens of real chats with an AI nothing was found at 14 and 16 words, two at 40. A
      false find locks the assistant for six hours, and this app is built in one: measure again before widening.
    - **Asking for help stays possible.** Somebody who wants to stop tells it with the same phrases. Words for getting
      out of it, and for blocking it, excuse a request they stand near. Beside words for getting out of it a screen takes five
      different ways instead of three, or of two in a chat. "stop" alone is not such a word: it stands in the stories too.
    - **The cover names nothing** (`Hit.word` is null, so the locked screen says "a blocked word"), but it is still one find for the
      danger zone (`Hit.strike`).
    - `SoftWordsTest`, `AiStoryRequestTest`.

152. **Arabic's little words are entries in the pack, and a word with an ordinary meaning is not.** 24 Dec 2026. Arabic
    writes "and", "with", "to", "on", "the" and "this" onto the word that follows. The pack is matched whole-word, so a
    listed word behind one of them was never seen, on a page or in a search. Those forms are in the list now.
    - **They are entries, never a rule in the code.** Glued to a listed word the same letters often make an ordinary one:
      Wessex, couscous, "where are you", Alexei, a punch. `ArabicFormsTest` names the forms that must not come in. None
      starts with "like" or "so".
    - **Every form was looked up before it came in, and so was every old single word:** film subtitles (170 million
      words), the Quran and six books of hadith, news, 36,000 pieces of everyday Arabic and the encyclopedia. Do the same
      before adding one: a find shuts a browser or a chat for six hours.
    - **That took six old words out.** One is the trunk of a car in half the Levant, so a message about the shopping shut the
      chat. The others are "six", "was clad", bare rock and two surnames. Their explicit phrases stay in the pack. Alone they
      count as the whole search (`=` in `adult_search_words.txt`) and in the armed hour, all but the rarer surname.
    - **"!" in front of a line of the pack** means ordinary together although one of the words is listed: "Rainbow Six"
      and "six pack" in Arabic letters. Whole words, with a space between them or what an address has in its place. It is
      read only after a word was found, and the text around it still counts. For fixed names; a word with many ordinary
      meanings comes out of the pack instead.
    - **Both sides of an Arabic comparison are folded** (`normalizeArabic`). The armed hour's list was and the page was not,
      so a dozen of its words had never matched. The words somebody adds were not folded at all.
    - **In an AI chat the same word is "sexual" and "nationality"** (`AiStoryRequest.describes`). "What is the story with the
      nationality" locked the assistant. It stands behind the story it belongs to, and has "the" on it when that has.
    - **"No filter" is no talk about a filter** (`SoftWords.isWithout`): it excused the request it stood in.
    - The browser extension and the PC guard read the same file and have to understand the same lines.
    - `ArabicFormsTest`, `AiStoryRequestTest`.

153. **imo is never read for words either.** 26 Dec 2026, the owner's word. All four of its packages (imo, Lite, beta, HD)
    are in `WordSkip.ALWAYS`, on Spotify's terms (invariant 94): no list entry, Strict or not, and the danger hour still
    reads it. ⚠️ imo also has public parts (stories, group rooms), and those are not read now. If they turn out to be a way
    round, that is a question for the owner, not a line to change quietly. A word lock on
    imo from before the update is ended by it, on the owner's word: `SettingsStore.liftOldImoLock`, once per space and never
    again, so a lock from a later danger hour survives a restart like any other. Not a pattern for lifting other locks.

## Device quirks these invariants exist for

- Gesture-nav Home on HyperOS often emits **no accessibility event at all**, so the foreground
  cache silently goes stale. Most of the nine trace back to this.
- `rootInActiveWindow` can report **our own non-focusable cover** as the active window.
- The notification shade, volume dialog and heads-up notifications genuinely become the active
  window while the user has not left the app.
- Android's **Recents picture of an app is taken without our cover over it** (invariant 126), and
  HyperOS's Recents is drawn by the launcher (`com.miui.home`), not by System UI.

### Quirks of phones that are *not* the owner's (14 Aug 2026)

The engine is brand-neutral — foreground detection is standard accessibility events, the cover is a
standard overlay window, and the launcher/dialer/keyboard/browser lookups all ask the system rather
than naming packages. What was not brand-neutral was everything written *around* it:

- **Samsung sleeps background apps by default** ("Put unused apps to sleep"), which switches
  blocking off silently. Every other big OEM has an equivalent under a different name and in a
  different place. The advice and the deep link now come from `data/DeviceVendor.kt`, keyed on
  `Build.MANUFACTURER`, with a generic fallback that deep-links nowhere. Guessing wrong there costs
  a paragraph, never a blocking decision — which is why matching a vendor string is acceptable in
  that file and not in this one.
- **Android 13+ blocks Accessibility for sideloaded apps** until the user picks "Allow restricted
  settings" from the App-info ⋮ menu. Android greys the toggle out and explains nothing, and the
  onboarding wizard walks every new user of the `github` build straight into it. Explained in
  `RestrictedSettingsNote`, shown only while it can be true (sideloaded build, SDK ≥ 33,
  accessibility still off).
- **The phone's own browser was blanket-blocked on three brands.** On Huawei, Oppo/OnePlus and Vivo
  the built-in browser is usually the default, which puts it in `findRealBrowserPackages` with no
  list's help — and it was in neither readable list, so "block unsupported browsers" blocked it
  outright *permanently*: a blocked browser sits under our own cover, its address bar is never read,
  and `addReadableBrowser` never fires, so it can never earn its way out. Seeded in
  `KNOWN_READABLE_BROWSERS` now, along with `com.miui.browser`, which had the same gap on the
  owner's own phone while its global sibling did not.
- **Samsung's floating panels** (Edge panel, Game Booster, capture toolbar) are drawn over an app
  like the shade is, and were not in `TRANSIENT_SURFACES`. Added; see the note there.
- **Split screen and DeX are not handled, deliberately.** The cover is full-screen, so blocking one
  app in a split covers both halves (over-block), and a blocked app in the *unfocused* half may
  never be identified at all (under-block). Fixing it means changing both how the cover is sized and
  how the foreground app is decided — the two hottest pieces of the watcher — and it cannot be
  measured without a device that does it. Recorded rather than patched blind (14 Aug 2026).
- **`handlePurchaseBlock` requires `com.android.vending`,** so "block in-app purchases" does nothing
  on a Huawei with AppGallery. Adding `com.huawei.appmarket` would change nothing without knowing
  its purchase activity names — `PURCHASE_HINTS` are Google's class names — so the package name
  alone would only *look* like coverage.
- **Package visibility filters an explicit component, not just a query.** `startActivity` on
  `com.miui.securitycenter/…AutoStartManagementActivity` throws on Android 11+ unless that package
  is declared in `<queries>`, so `openAutostart` fell through to the app-details page and the button
  never went where its label said — for this app's whole life, on the owner's own phone. The
  manifest already documented the identical trap beside its `ACTION_DIAL` entry; nobody connected
  the two. Declared now, and `DeviceVendorTest` pins the Kotlin half. **A JVM test cannot read the
  manifest, so adding a brand means editing two files** — the manifest is the one that gets
  forgotten, and forgetting it fails silently.
- **The phone can be asked.** Profile ▸ *What the blocker sees* ▸ "This phone" resolves
  `ACTION_DELETE` to name the installer this phone actually uses and checks it against
  `GuardPackages.INSTALLERS`, so an OEM we guessed wrong is *stated* rather than silently
  unguarded. That is the cheap substitute for owning five phones, and the first place to look when
  someone reports blocking not working on a brand nobody here has.
- ⚠️ **SUPERSEDED as an explanation (28 Aug 2026) — see invariant 31.** The symptom below is
  exactly right and still happens; the *cause* named here is not the owner's. Blocking still
  stops without a visit to Second Space, with every keep-alive setting already granted. Read
  what follows as one way the watcher dies, not the way. `OutageLog` is what will name the real
  one.
- **A space switch kills the watcher, and Android's toggle keeps saying "on" (20 Aug 2026).**
  Reported by the owner: after switching to Xiaomi's Second Space and back, blocking does nothing
  while Settings ▸ Accessibility still shows AppBlocker enabled, and only toggling it off and on
  revives it. The switch is not lying about itself — `ENABLED_ACCESSIBILITY_SERVICES` records the
  user's **choice**, not whether the service is bound — but `AccessibilityUtil.isEnabled` reading
  it as "protection is on" was. Switching space stops every app in the space you left; HyperOS
  does not reliably rebind the service on the way back.
  **The app now asks a second question.** `BlockerAccessibilityService.isConnected()` is a static
  set in `onServiceConnected` and cleared in `onDestroy`, and it is conclusive because there is no
  `android:process` in the manifest — watcher, activity, tile and worker are one process, so any
  of them can read it. `protectionState` reports STALLED on `enabled && !connected` once the
  process has been up past `SERVICE_BIND_GRACE_MS`, which is the only false-positive window (the
  moment before Android binds us on a cold start).
  Before this, the *only* detector was "no events for two hours **and** fifteen measured minutes
  of use **and** usage-stats granted" — so the app reported "Protection active" for hours after
  every occurrence. **Under-blocking that reports as healthy is the failure this document exists
  for**, and it had been sitting in the one place nobody thought to distrust: the permission
  check.
  **It cannot be repaired from inside the app.** Writing that setting needs `WRITE_SECURE_SETTINGS`
  (adb/system only) — the rule that stops a malicious app enabling its own accessibility service.
  Self-*disabling* to force an honest toggle was considered and rejected by the owner: a false
  positive would switch off his own protection and would hand Strict Mode an exit. So the response
  is an ongoing notification and `ui/RepairScreen.kt`, which deep-links to our own accessibility
  page and confirms on resume that the toggle took.
- **Cloned apps cannot be blocked, on any brand.** Samsung Secure Folder / Dual Messenger, Xiaomi
  Second Space / Dual Apps, App Clone elsewhere: the clone runs as a **different Android user**, and
  an accessibility service receives no events from another user. This is not fixable from inside the
  app, so Setup names the feature and says so — an unblocked app the user believes is blocked is
  the invisible under-block in its purest form.

## Rules that check themselves — `CodeShapeTest`

⚠️ **Read this before adding another invariant to the list below.**

The 29 Aug 2026 sweep found four bugs whose rule was *already in this file*, and two of them had a
correct sibling implementation forty lines away in the same source file. That is this document's own
diagnosis turned on itself: *"the rule had been written down as a fact about one screen and never
grepped for."* Writing invariant 36 changes nothing if invariants 9 and 29 did not stop 32-35.

So the four shapes from that sweep are enforced by `app/src/test/java/com/appblocker/CodeShapeTest.kt`,
which reads the shipped `.kt` files and fails the build when a shape returns:

- a `Runnable` re-posting itself **inside** its own `guarded {}` / `runCatching {}` (invariant 35),
- either update-pause flag written outside `SettingsStore.writeUpdatePause` (invariant 32),
- wall-clock **subtraction** anywhere in `ServiceHealth` (invariant 9 — storing an instant is fine,
  measuring an interval with one is not),
- `in realBrowserPackages` read raw instead of through `isRealBrowserPkg` (invariant 34).

Each was proved by putting the bug back and watching the check go red. **The first version of the
runnable check did not fire** — the regex anchored to the end of the opener instead of scanning back
to the brace — which is the same lesson as the block-screen matrix test that first ran against empty
layouts: *a check that cannot fail is worse than none, and the only way to know is to break the code
on purpose.*

**When one of these fails, do not widen it.** Same rule as `BugReportTest`'s key tripwire: the check
exists because the mistake looks reasonable while you are making it. If a genuinely correct new case
does not fit, add it to that check's allow-list with the reason written next to it.

**The standing question for every future invariant: can this be a check instead of a paragraph?**
Not all of them can — most of this file is judgement, and judgement does not compile. But the ones
with a greppable shape should be, and each entry below that ends with "the shape to grep for" is a
candidate somebody has already done the hard half of.

## The audit method (this is what "bug hunt" means)

Do not read the file narratively. Enumerate call sites by *kind*, then check each against the
invariants above. What worked:

```
grep -n "showBlockScreen("      # every cover RAISE
grep -n "overlay.remove()"      # every cover REMOVAL
grep -n "lastForegroundPkg = "  # every foreground ADOPTION
grep -n "recordOpen"            # open counting
grep -n "AttemptCounter.record" # attempt counting
```

For each site ask: *what does this assume about what's on screen, and who owns the thing it is
changing?* The removals are where the bugs were — a raise that is wrong is visible, a removal
that is wrong is not.

Outside the watcher the same method transfers: enumerate the *primitives the feature is built
from*, not the feature. For the updater (sweep 12) that was every `openConnection`, every write to
a fixed path, every version comparison, and every platform call with a minSdk floor — four greps,
six findings.

### Swept in the "cover ownership" pass (18 Aug 2026) — every cover removal, again

The first hunt swept cover *removals* and found three bugs with one cause. This pass asked a
different question of the same sites — **not "is this removal correct?" but "whose cover is it?"**
— and found the first sweep had implicitly answered it for app covers only.

- browser Shorts borrowing `CoverGate.SHORTS_KEY` — **the owner's report**: raise/remove ping-pong
  between the web scan and `scheduleShortsScan`, i.e. a cover flashing several times a second while
  blocking nothing. Now keyed `"web"` (with `why="shorts"` still in the log).
- `handleAppBlock`'s unconditional `overlay.remove()` on `reason == null` — took down page, word,
  purchase and guard covers raised over the app that was still in front. The rule already existed
  in this function for the Shorts cover alone, spelled out by name, which is what a general rule
  looks like when it is noticed for one caller.
- the stray-window guard stopping at `overlay.isAppBlock` — the one kind of cover with no rule of
  its own to re-raise it was the one kind left unguarded.
- `lastWebText` outliving the cover — a dedup that turns any spurious removal into a permanent
  under-block. **This is the one that mattered**: the flash is what the owner reports, the silence
  afterwards is what he cannot.
- Not found, deliberately left: the purchase and guard covers now also survive until their owner
  leaves the foreground. The guard keeps its own 1.5s safety-net removal, so nothing is stranded.

### Swept so far (25 Jul 2026)

- cover raises (6 sites) — clean
- cover removals (12 sites) — **3 bugs**, all one cause, fixed in v1.98
- foreground-cache writes (3 sites) — clean
- open counting, attempt counting — clean

### Swept in the first "bug hunt" (25 Jul 2026, merged as `a9282c9`, not yet released)

- keyword-lockout state — **1 bug**: a bare wall-clock deadline, so winding the device clock
  forward lifted the lockout. Now anchored via `SessionClock` in `data/GuardedDeadline.kt` (named
  `KeywordLockout.kt` until the fourth sweep found the second instance), which also folds the
  triggering word in (one less parallel map).
- session / timer bookkeeping — clean. One suspected `SessionClock.elapsed` weakness was a
  **misdiagnosis**: capping the post-reboot wall path changes nothing (`elapsed >= total` fires
  either way) and `remaining` is equally exposed, since a forward jump zeroes `wallEnd - nowWall`.
  Post-reboot the wall clock is the only information there is. **Do not "fix" this again.**
- the counting stores — **1 bug, wider than it looked**: day-stamps (`yyyy*1000 + dayOfYear`) were
  being *subtracted* in five stores. Fine for equality, meaningless across a year boundary, so
  pruning wiped everything through January and `MoodStore` read history from stamps that never
  existed. `dayGap`/`stampDaysAgo` added. Blocking unaffected — daily open limits use equality.
- service lifecycle / rule flow — **1 bug, the worst found so far**: the
  `combine(rules, focus, keywords, schedules).launchIn(scope)` flow had no retry. One throw ended
  it permanently; the safety net logged it and blocking carried on with stale rules forever, while
  the watchdog reported healthy because it only checks that events arrive. Now `retryWhen` with
  backoff.

### Swept in the second "bug hunt" (25 Jul 2026)

- `ProtectionWatchdog` / `ServiceHealth` — **2 bugs.**
  - The swallowed errors were **written and never read by anything**. `recordError`'s own comment
    promised "a recurring bug is visible rather than invisible", and no screen showed it — the
    quiet failure it warned about. This is precisely the gap that let the rule-flow bug hide.
    The Profile screen now shows a row whenever the count is above zero, with the last message and
    a tap to clear, so a problem becomes reportable ("it says 12 errors").
  - `checkAndNotify` was **unguarded**, and runs from the app's own resume effect as well as the
    boot receiver and worker — so a throw from posting a notification (OEM notification managers
    do) would crash the app on open. The thing that warns you blocking has stopped must not be
    able to take the app down. Now `guarded`, and the usage-stats read inside `state()` treats
    failure as "can't tell", which already means never a false STALLED.
- schedule evaluation — **1 bug.** A Wi-Fi schedule naming a specific network can *never* match
  without location access: Android returns `<unknown ssid>` instead of the name, which silently
  compares unequal. The editor said so only in grey small print and never checked whether the
  permission was actually granted; it now warns properly and offers the grant. Enforcement
  recognises the placeholder explicitly — there is nothing better to do there, since blocking on
  an unreadable name would block on *every* Wi-Fi.
- `timeWindowContains` / `scheduleWindowContains` — clean, including the v1.93 overnight
  previous-day fix and zero-length windows. `USAGE_LIMIT` / `LAUNCH_COUNT` thresholds — clean.
  `ProtectionState` thresholds and `ProtectionScheduler` — clean.

### Swept in the third "bug hunt" (25 Jul 2026)

- `UpdatePause` and the protection-status reporting — **1 bug, and the worst-consequence one
  found.** Every update switches *all* blocking off until the user taps Reactivate (deliberate —
  see `UpdatePause`), and the only thing that said so was a banner on the Blocking tab. The
  watchdog reported OK, the Profile hero pill said "Protection active", and no notification
  fired. So after every release the app blocked nothing **and actively insisted it was healthy**,
  until the owner happened to open one particular tab — a state reached four times on the day it
  was found. `ProtectionState` gained `PAUSED` (ranked below `OFF`, above `STALLED`), the watchdog
  notifies via `ProtectionNotifier.notifyPaused`, and the pill carries the real state.
  - Same shape as the second sweep's two findings, found by the same question. It is not that the
    pause was wrong; it is that **the pause was invisible to every mechanism meant to report it.**
  - A bug this change would otherwise have *introduced*, worth remembering: every notification
    built its `PendingIntent` with `requestCode = 0`, and **PendingIntent matching ignores
    extras** — so with `FLAG_UPDATE_CURRENT` the new alert would have silently rewritten where the
    other alerts' taps went. Each now passes its own notification id.

### Swept in the fourth "bug hunt" (25 Jul 2026)

- the adult-word pack's 24-hour off delay — **1 bug, the same one as the first sweep's, in the
  app's most deliberately hardened protection.** `adultPackOffRequestedAt` was a bare epoch-millis
  stamp compared against `System.currentTimeMillis()`, so winding the clock forward a day skipped
  the whole cooling-off the v1.84 changelog promises ("the pack keeps protecting you for another
  24 hours"). The strongest protection was the cheapest to switch off.
- **Because the same mistake had now been made twice, the fix generalised rather than
  duplicated** — the standing guidance below, applied. `KeywordLockout` became
  `data/GuardedDeadline.kt`: `word` → `note`, plus a `starting(durationMs, boot, note)` factory
  and an `extraMs` parameter, so the gate derives both of its moments ("the 24h wait is over" and
  "the follow-up window has lapsed too") from one record instead of two comparisons. Anything else
  needing a deadline the user shouldn't be able to skip belongs there, not in a third copy.
- Why it was missed twice: both instances were **local re-implementations of an idea that already
  had a hardened home** (`SessionClock`). Neither was near the code that got fixed, and neither
  used its vocabulary — so grepping for the concept found nothing. The generalisable move is to
  grep for the *primitive* (`System.currentTimeMillis()` compared against a stored value) rather
  than for the feature.

### Swept in the fifth "bug hunt" (25 Jul 2026)

Two targets: the web/keyword scan, and the previous sweep's own prescription — **grep for the
primitive, not the feature.** The grep is what paid, and it found the clock bug a *third* time.

- every in-memory timer in the watcher — **1 bug, 6 sites, and a working bypass of Strict Mode.**
  `lastGuardBounceAt`, `lastBlockAt`, `webScanQueuedAt`, `dismissedAt`, `lastCountedAt` and
  `exitStartedAt` were all wall-clock stopwatches. A backward clock change makes each interval
  negative, which reads as "no time has passed", so each froze in the state that does nothing:
  no cover raised, no scan on a busy page, no re-block, no re-count, and the exit watcher holding
  its cover forever (invariant 7). A forward change lapsed them all at once — the v1.95
  double-block returning.
  - **The bypass:** `strictRemaining()` is clock-proof, so a Strict session can't be shortened —
    but `handleStrictSettingsGuard` *returns `true`, claiming it bounced, without bouncing* while
    its throttle is live. Get bounced once, set the clock back (Date & time is not a guarded page),
    and the Accessibility toggle is reachable. Nothing else defends that toggle.
    *(No longer true as of 26 Jul 2026 — see "The off-switch guard" below. This line sat here as a
    known gap for a day and a half before it was really used.)*
  - Fixed via `stopwatchNow()`, whose KDoc is the extraction: it names what each timer guards and
    states the boundary between the three clocks. Note the *newer* throttles (`isLauncherPkg`,
    `imePackage`, `refreshCurrentLocation`) already had this right — only the older cover
    machinery was wrong, which is why a feature-shaped search never found it.
- the Shorts check — **1 bug.** `isShortsOnScreen()` returned a plain `Boolean`, and `scanShorts`
  *removes* the cover on false. Both routine ways of failing to read the screen — a null root, and
  our own cover reporting as the active window — answered false, so the cover came off while the
  user was still on a Short and the next scan put it back: a flicker with a watchable gap each
  cycle. Now `Boolean?`, null changing nothing. Invariants 1 and 4, in the one scan never swept.
  - Exhausting `MAX_NODES` deliberately still answers **false**, not null: the screen *was*
    readable, the walk is breadth-first and the reel markers sit high in the tree, whereas null
    there would risk stranding a Shorts cover over ordinary YouTube — visible over-blocking, and
    harder to escape. Decided, not defaulted.
- `UsageTracker.addInterval` — **1 bug, a dated hang.** A local day is 25 hours on the DST
  fall-back day, so an interval can sit past `dayStart + 24h`; the hour index was coerced into
  0..23 while `hourEnd` came from the *coerced* hour, putting that end behind the cursor. The step
  went negative (corrupting a bucket), then exactly zero, and the loop never terminated — Insights
  and the coach hanging on a pegged core, once a year, in late October. Now clamped, with a
  "never take a non-positive step" guard. Made `internal` and **tested** (`UsageTrackerTest`, four
  cases with `timeout` asserting termination) — the only finding of this sweep that is testable.
- `WebContentFilter.check` layering, the `lastWebText` dedup, `shouldScanPkg` and the scan's
  suppression gates — clean.

**Considered and deliberately left** (so the next sweep doesn't re-litigate them):

- `extractVisibleText` adds `rootInActiveWindow` on top of the `windows` roots, so when `windows`
  is populated the active tree can be walked twice, burning half the 400-node budget. Harmless on
  this device (`windows` is empty without `flagRetrieveInteractiveWindows`, which is deliberately
  not set) and not worth changing scan coverage for.
- `adultDomains`/`adultKeywords` match page text with plain `contains`, not whole-word, so a page
  merely mentioning a listed domain can be blocked. That is *over*-blocking, which the owner sees
  and can report — his call, not a silent defect.
- `MAX_NODES`/`MAX_TEXT` cap how deep any scan reads, so text far down a large page is never
  examined. A real limit, but the intended battery trade-off rather than a bug.

### Swept in the sixth "bug hunt" (25 Jul 2026)

Primitive grepped this time: **a failure or empty result treated as authoritative data** —
`runCatching { … }.getOrDefault(emptySet()/emptyList())` and friends. Chosen because it had
already caused two findings (the launcher set in sweep 3, the Wi-Fi SSID in sweep 2) without
anyone enumerating the rest. Both findings below **fail open**, which is the invisible direction.

- `WebContentFilter.get` — **1 bug.** Every list is read through `runCatching`, so a failed asset
  read produced an *empty* list, which matches nothing while the adult switches still say ON. That
  empty filter was then cached in `INSTANCE` **and** pinned by the service's `by lazy`, so one
  transient failure disabled the adult layers for the rest of the process's life. No crash, no
  warning, and the one protection with a 24-hour cooling-off doing nothing.
  - Not hypothetical here specifically: the in-app updater installs a new APK over a service that
    keeps running, and an asset path replaced under a live process is exactly when reads fail —
    which is also when `UpdatePause` switches every other layer off, leaving this one alone.
  - `readLines` now returns `null` on failure (distinct from a legitimately empty file), `get`
    refuses to cache a partial load, the service resolves `filter` per use instead of holding a
    `lazy`, and the first failure is recorded in `ServiceHealth` — visible on Profile since sweep 2.
- `browserPackages` / `launcherPackages` direct assignment — **1 bug.** `isLauncherPkg` already
  refuses to trust an empty answer (sweep 3's fix), but the two sites that assign the sets outright
  — `onServiceConnected` and the package-change receiver — did not. An empty browser set makes
  every browser an ordinary app: no adult site list, no blocked-app websites, no
  unsupported-browser block, and during the after-update pause no scanning at all. Nothing else
  re-detects browsers, so it stays wrong until the next install or removal. Now both sets go
  through `refreshPackageSets()`, which adopts a result only when it is non-empty.
  - **This is the "enumerate every instance" guidance failing in real time:** sweep 3 fixed the
    rule in one function and left the sibling assignments alone, three sweeps ago.

**Considered and deliberately left:**

- `currentImePackage` returns null on failure — but it is read live on every use and self-heals on
  the next read, and its failure direction is *over*-blocking (the keyboard not rescued in
  Allowlist mode), which the owner can see and report.
- `AppVersion.code` returns `-1`, but `UpdatePause.checkVersionChange` already early-returns on a
  negative, so a failed read cannot spuriously arm the pause. Correct as written.
- `findEssentialPackages` starts from a hardcoded set, so a failed dialer resolve can never empty
  it. Correct as written.
- The UI's `remember { }`-without-`resumeTick` caches in `BlockEditorScreen`/`BlockingScreen`/
  `KeywordsScreen`: checked, and `strictActive` reaches all of them as a live flow from
  `AppRoot`, so Strict starting mid-edit does lock the controls. The remaining staleness is
  cosmetic (a toggle read on entry), not a blocking hole.

### Swept in the seventh "bug hunt" (25 Jul 2026)

Primitive grepped: **data with an age, trusted without checking that age.** Every other cached
reading in the app has a TTL (`usedTodayCache` 15s, `cachedImePkg` 10s, the tips cache, the
watchdog's own `lastEventAt`). Exactly one did not.

- the location condition — **1 bug, both directions.** `lastLocation` was set once and trusted
  forever. `considerLocation`'s guard only stops an *older* fix overwriting a newer one; it does
  nothing when **no** new fix arrives, which is the normal state of a stationary phone. So a fix
  taken at the blocked place kept blocking everywhere the user went afterwards (visible: still
  blocked at the next place), and a fix taken away from the place meant returning to it never
  started blocking (invisible, therefore never reported).
  - The rule moved into `locationFixUsable` in `BlockDecision.kt` — pure, unit-tested
    (`LocationFreshnessTest`), and measured in `elapsedRealtime` nanos per invariant 9, because a
    location's age must not be measurable with a clock the user can move. A fix dated in the future
    is unusable rather than infinitely fresh.
  - **The ceiling needed a second change to be safe.** `requestLocationUpdates` used a 25 m
    displacement filter on *both* providers, so a stationary phone received nothing and the fix
    only stayed current via `refreshCurrentLocation` — which is API 30+ only, and minSdk is 24. On
    an older phone the ceiling alone would have converted "stale but probably right" into "no
    blocking at all". NETWORK now updates on time alone (`minDistance = 0f`; cell/Wi-Fi derived, so
    cheap), giving a heartbeat on every API level. GPS keeps its filter — that radio is the
    expensive one.
  - `stopLocationUpdates` now also clears the position: having stopped tracking, keeping one meant
    a schedule re-enabled later decided from where the phone was before it was switched off.
- the updater — **clean, and now pinned.** `isNewer` is correctly numeric per component, so
  `1.100 > 1.99`. Worth stating because the version numbering crossed exactly that boundary in this
  release and *every* fix reaches the phone through this one function: a string comparison would
  have silenced the updater permanently. Four boundary cases added to `UpdaterTest`.
- the Location schedule editor — clean. It already warns when background location is missing, and
  is in fact what the Wi-Fi warning was modelled on (sweep 2). The sibling-instance lesson had
  already been applied here.

**Considered and deliberately left:**

- When the ceiling trips, `inLocation` answers false (not blocked) — the same as no fix. Blocking on
  an unknown position would block the app *everywhere*, which is the wrong failure for a
  place-scoped rule. But note this is a **silent** stop: a Location schedule whose fixes have dried
  up simply does nothing, and nothing says so. The permission case is warned about in the editor;
  the "permission granted but no fixes arriving" case is not. That is the next thing worth building
  here, and it needs UI, not a bug fix.

### Swept in the eighth "bug hunt" (25 Jul 2026)

Primitive grepped: **work that outlives the state it was started for.** Enumerate every
`postDelayed` and every `scope.launch` against every cancellation site, then ask what each one does
if it completes *after* the thing it was about to act on is gone.

Visibility is genuinely sound — everything shared between the main thread and the background scan
is `@Volatile`, including `BlockOverlay`'s fields. The bug was lifecycle, not memory model.

- the Shorts scan's lifetime — **1 bug, two symptoms, and the sibling asymmetry again.**
  `webScanJob` is cancelled in three places; `shortsScanJob` was cancelled in **none** (only
  self-superseded), and `scanShorts` raised its cover with **no main-thread re-confirmation** — the
  guard `scanWebContent` has always had.
  - Swipe Home while a scan is in flight → the cover lands **on the home screen**, and an attempt is
    counted. Visible, and matches symptoms reported repeatedly.
  - Lock the phone while a scan is in flight → `onScreenOff` does its whole cleanup, then the
    resumed coroutine raises a cover with nothing left to take it down: a stranded cover on unlock.
    **That is the v1.98 bug arriving by a different route** — fixed then for the flag path, still
    open on the coroutine path.
  - Fixed with both halves, because cancellation alone is racy (a coroutine past its last suspension
    point still completes): re-confirm `lastForegroundPkg == YOUTUBE_PKG && stillOnScreen(...)`
    inside the Main block, *and* cancel the job where the web scan cancels its own — on screen-off
    and on leaving YouTube. `onScreenOff` also now cancels `shortsScanRunnable`, the one queued
    callback it was missing.
  - Note which half catches which symptom: `onScreenOff` nulls `lastForegroundPkg`, so the cache
    check catches the lock case; `stillOnScreen` asks the window tree, so it catches an app switch
    whose window event never arrived — the HyperOS quirk this whole file exists for.

**Considered and deliberately left:**

- `handler.postDelayed({ … }, 1500)` in `handleStrictSettingsGuard` is an anonymous lambda, so it
  can never be cancelled and is the only scheduled callback not wrapped in `guarded`. Harmless as
  written — `overlay.remove()` wraps `removeView` in `runCatching`, and its post-teardown effect
  (taking down a non-app-block cover) is what you'd want anyway. Worth naming it if it ever grows a
  side effect; an uncancellable callback is a liability even when today's body is safe.
- `onDestroy` calls `scope.cancel()`, so every background scan dies with the service. Only the
  *screen-off* path needed per-job cancellation.

### Swept in the ninth "bug hunt" (25 Jul 2026)

Method: **diff the three block entry points against each other.** `handleAppBlock` has been audited in
six sweeps; `handlePurchaseBlock` and `handleStrictSettingsGuard` in none. Sibling asymmetry has been
the highest-yield shape in this file, and both siblings were unexamined.

- the deferred-confirmation path loses the event's class name — **1 bug.**
  `confirmForegroundRunnable` called `onForegroundChanged(actual, null)`. Trusting the window tree
  over the event is correct about the *package*; discarding the **class name** was accidental, and
  the tree cannot supply one. Consequence, ranked by how the three checks cope:
  - `handlePurchaseBlock` is className-**only** (`className?.lowercase() ?: return false`), so an
    in-app purchase sheet that lost the race with the window tree was **never covered** — and
    nothing re-checks purchases afterwards (`recheckRunnable` only re-runs `handleAppBlock`), so it
    stayed uncovered for as long as the sheet was open. Invisible, and `blockPurchases` is opt-in so
    it would never have been noticed.
  - `handleStrictSettingsGuard` survived the identical race, for two reasons worth copying: it is
    deliberately still called *inside* the gate with the real className, **and** it has an
    on-screen-text fallback (`guardScreenIsDangerous`) beside its className fast path — added
    because "OEMs name these activities unpredictably".
  - Fixed by carrying the className through the deferral, keyed to the package it described so one
    app's class can never be applied to whatever else turned out to be in front.

**Considered and deliberately left:**

- **Purchase detection is still className-only, with no second chance.** The right fix is the Strict
  guard's shape — a text fallback scoped to `com.android.vending` — but that needs Play's actual
  sheet strings, which cannot be verified from a cloud session, and a wrong marker would cover the
  Play Store's ordinary app pages. Over-blocking the Play Store is the visible, annoying failure, so
  guessing here is worse than the gap. Needs a look at the real sheet on the device.
  `PURCHASE_HINTS` ("acquire", "purchase", "billing") does match Play's real billing activity
  (`…finsky.billing.acquire.SheetActivity`), so the common path works.
- The content-changed fast path passes `event.className`, which for a content event is the *view's*
  class, not the activity's — harmless (it simply never matches a purchase hint) but worth knowing
  before trusting className on that path.

### Swept in the tenth "bug hunt" (25 Jul 2026)

Different method: **audit the day's own changes.** Sweeps 5–9 plus the coach upgrade all shipped
unreviewed in one session, and new code is where bug density is highest. This is also the only sweep
whose findings are self-inflicted, which is the point — the method has to work on the person using it.

- **1 bug, mine, from the coach upgrade.** Raising the read ceiling to 120s while both call sites
  still did `repeat(2)` unconditionally tripled the worst-case wait: ~4.5 minutes of "Thinking…"
  before the user saw anything, up from ~90s. The retry's purpose is transient blips (a 5xx, a
  truncated response); a **timeout** is the one failure where retrying is both slowest and least
  likely to help, since the far end already had the full window. Now `retryWorthwhile` skips the
  retry only for timeouts, and the ceiling is 90s (still 3× the expected reply time).
- Two slips caught *while writing that fix*, both worth recording because they are the shape of
  thing that ships silently:
  - `return@repeat` **continues** the loop rather than abandoning it, so the first version of the
    fix was a no-op. Replaced with an explicit `while` + `break`.
  - The first `retryWorthwhile` read `t != null && …`, which would have stopped retrying the case
    the retry exists for: `runCatching` treats a blank reply or an unparsable tips array as
    *success holding null*, so the exception is null there. The null case must answer **true**.
- Verified clean in my own work: `lastLocation` has exactly one decision reader (`freshLocation`),
  so sweep 7's ceiling has no bypass; nothing in the service compares a `stopwatchNow()` field
  against the wall clock; `pendingClassName` cannot be applied to the wrong package.

**Considered and deliberately left:**

- `CoachChatViewModel.coachModel()` reads prefs synchronously during composition and won't recompose
  if the model changes mid-session. It is a diagnostic line in a dialog opened after a reply, so it
  is always fresh enough in practice; making it reactive would cost more than it is worth.
- The advice ledger is a `StringSet`, which is unordered and deduplicates. Sorting by day stamp
  recovers the ordering that matters, and two identical pieces of advice on one day collapsing into
  one is the desirable outcome anyway.

### Swept in the eleventh "bug hunt" (25 Jul 2026)

Method: diff the **five counting stores** against each other, then the **five schedule types**
against each other. Sibling sets, which is where nearly everything has been found.

- **Usage-limit schedules silently never block without usage access — 1 bug, and the third
  instance of a class already fixed twice.** `usedMinutesToday` returns **0** when
  `todaySnapshot` is null (no `PACKAGE_USAGE_STATS`), so every app looks like zero minutes, the
  limit is never reached, and the schedule does nothing. The editor never checked. Worse, that
  permission is presented as *optional* elsewhere in the app (`Permissions.kt` marks it
  `essential = false`, because it otherwise only powers Insights) — so a user has every reason to
  skip it, and no way to learn it silently disabled a schedule they set.
  - The Wi-Fi type got this warning in sweep 2; the Location type already had one. This was the
    third sibling and had nothing. Fixed with the same component shape and a deep link to
    `ACTION_USAGE_ACCESS_SETTINGS`.
  - Note `LAUNCH_COUNT` genuinely does **not** need it — `LaunchCounter` counts accessibility
    events, not usage stats. So of the five schedule types, three depend on a permission and now
    all three say so.

**Verified clean, so a later sweep can skip them:**

- The counting stores diff clean. `AttemptCounter` is the one that doesn't prune, and that is
  correct: its `total_` counts are lifetime by design, and growth is bounded by the number of
  distinct targets ever blocked.
- `LaunchCounter` inflation via the notification shade — **checked and already fixed.**
  `onForegroundChanged` early-returns on a transient surface at the very top (before the cache
  update *and* `recordOpen`), and its comment names the open limit explicitly. v1.98's claim that
  the shade "no longer adds a phantom open" is accurate.
- `usedMinutesToday`'s 15s cache is keyed on `elapsedRealtime` and self-heals across midnight
  within the TTL, since `todaySnapshot` re-queries from the new `startOfToday()`.

### Swept in the twelfth "bug hunt" (26 Jul 2026) — the updater

First sweep of the updater. Method: enumerate the primitives an updater is made of rather than
reading it narratively — every `openConnection`, every write to a fixed path, every version
comparison, every API call with a minSdk floor. Six findings, none of them ever reported, which
is exactly the profile of this area: **a broken updater looks like "nothing happened"**, and
"nothing happened" is not something the owner reports as a bug.

- **A complete download is not an APK — 1 real bug.** `Updater.download` checked the byte count
  only, and only when the server declared one (`Content-Length` is optional), and never checked
  the HTTP status at all. A captive portal — hotel/café Wi-Fi — answers *every* request with a
  complete, correctly-sized 200 login page, which was written to `update.apk` and handed to the
  installer. Fixed by requiring `HTTP_OK` and checking the file begins with the ZIP local-file
  header. The magic-byte check is the only integrity check that *always* runs.
  - `Updater.looksLikeApk(ByteArray)` is `internal` **so it can be tested** — the same reason
    `addInterval` was made internal in sweep 5. It is the only testable part of this path.
- **Granting install permission dead-ended — 1 real bug.** `downloadAndInstall` returned silently
  after opening the permission screen. Coming back: the once-per-launch prompt was gone (already
  dismissed, `checkedOnce` set), the state still read `Available`, so the tap had visibly done
  nothing. The release is now held and resumed from `onResumed()`, wired to the existing
  `resumeTick` in `AppRoot`. **This one only bites on a phone that has never installed an update**,
  which is why it survived a year of the owner updating successfully.
- **The after-update pause could be lost — same shape as ever.** `checkVersionChange` wrote the
  new version code *before* arming the pause; a process death between the two prefs writes left
  the version recorded and the pause unarmed, permanently (the next start sees
  `last == current`). The Strict-clear two lines below **already** used "write the durable intent
  first" and said so in its comment. Sibling asymmetry, in adjacent lines of the same function.
- **`canRequestPackageInstalls()` is API 26; minSdk is 24** — a `NoSuchMethodError`, not a
  `false`. Latent (the owner is on 15) but it is a real crash on any 7.x device, and `lint` does
  not run in the Build check so nothing would have caught it. Guarded.
- Two smaller ones: the modal download dialog had **no Cancel** (nothing to tap on a stalled
  transfer — the fix needs `ensureActive()` in the copy loop, or Cancel would hide a transfer
  that kept running), and the downloaded APK was **never deleted**.

**Considered and left:** `latest()` reports "couldn't reach the update server" when the release
simply has no `.apk` attached, so a half-failed publish is indistinguishable from a network
failure; and its two retries have no delay between them, so a transient blip is unlikely to be
ridden out. Both cosmetic beside the above.

**Verified clean:** the FileProvider hand-off. `app/src/github/res/xml/file_paths.xml` really does
declare both `external-files-path` and `files-path`, so `download`'s fallback to internal storage
when external is unmounted can genuinely be served — the comment claiming this is accurate. The
provider is correctly confined to the `github` flavour along with `REQUEST_INSTALL_PACKAGES`.

**Still open — a question for the owner, not a code fix.** The update row in Profile and the
launch prompt are **not** locked during Strict Mode (`enabled` there ignores `locked`, unlike
every other protective row), and installing an update deliberately **ends** a running Strict
session (`UpdatePause`). So whenever an unreleased version exists, a Strict session can be ended
in two taps from inside the app. `UpdatePause`'s KDoc argues it is not an escape hatch because
"reinstalling the same APK" won't do it — true, and it does not address the case where a genuinely
newer release *is* available, which for this repo is often.

### The off-switch guard (26 Jul 2026) — not a sweep, a reported hole

Not found by auditing: the accessibility service could simply be turned off in Settings, and from
then on nothing was blocked. Worth recording as its own entry because **the hole was already
written down in this file and read as a note rather than a bug** — sweep 5 above ends with
*"Nothing else defends that toggle."*

- **What was actually wrong:** `handleStrictSettingsGuard` opened with `if (!strict) return false`.
  Outside a Strict session nothing guarded the Accessibility page, and disabling that service
  disables *every* block in the app — apps, keywords and websites alike, since all of them are
  enforced from the watcher. Strict Mode was a lock on a door standing in an open field.
- **Fixed** by `OffSwitchGuard`: the guard now also runs whenever the owner has it on (default on),
  with the escape modelled on the adult pack's cooling-off — a typed gate, then a two-hour
  clock-proof wait, then a 15-minute window. `strict ||` still comes first, so Strict cannot become
  weaker than it was.
- **Second bug found while fixing it, never hit by anyone:** `GUARD_TEXT_MARKERS` was English-only
  and the fallback *fails silently* when it doesn't match — on a phone whose Settings are not in
  English the whole text path was dead, leaving only the className fast-path on HyperOS, the build
  whose class names the code itself calls unpredictable. Arabic markers added, and the guard text
  now folds through `WebContentFilter.normalizeArabic` so one spelling matches the variants. This is
  the "under-blocking is invisible" rule with a new edge: **a defence keyed on English UI text is
  invisible-by-default on a translated device**, and no amount of using the app would reveal it.
- **The generalisable question**, and the one sweep 5 should have asked: for each defence, *what
  turns it off, and what defends that?* Strict guarded the toggle; nothing guarded Strict's absence.
  The equivalent question is still open for the VPN layer if it ships.
- **Third finding, from the owner asking what it actually blocked (v1.103).** The widened guard
  inherited Strict's rule that the *kind* of page is enough — `STRICT_GUARD_HINTS` matches a class
  name with no check that the page concerns AppBlocker. Bounded and opt-in under Strict; but
  always-on by default it meant **every app's App-info page and the whole Accessibility section**
  were bounced, so force-stopping a frozen app cost a 2-hour wait. Nobody asked for that, and it
  went unnoticed because the release was described in terms of what it *defended*, not what it
  *cost*. Narrowed via `aboutUs()`; **Strict deliberately keeps the broad rule**, being a bounded
  lock the owner sets on purpose.
  - Worth naming as a shape: **widening a defence's trigger also widens its collateral**, and the
    collateral is the part you don't think to describe. When a Strict-only rule is promoted to
    always-on, re-ask what it forbids on an ordinary day, not what it protects on a bad one.
  - `aboutUs()` originally **failed closed** (an unreadable screen answered "ours"), reasoning that
    a wrong yes is visible and waitable while a wrong no is invisible and total. **That was wrong,
    and the owner hit it the same day** — see below.

### The fail-closed that pointed the wrong way (v1.104)

Reported as "the block screen was flashing in wrong places". `aboutUs()` runs on the
**window-state** event — the instant the window is being built, when `rootInActiveWindow` is most
often null. "Unreadable" is therefore not a rare failure at that moment, it is the *common case*,
so answering "ours" meant **any** app's App-info page could raise a cover and bounce, depending on
a race. Intermittent over-blocking, which is what flashing is.

The lesson is not "fail open instead". It is that **fail-closed reasoning has to name the moment
the check runs.** "A wrong yes is cheap" was true in the abstract and false here, because the
check fires precisely when the information is missing. Nothing was lost by waiting: the page had
just opened, no toggle could have been reached, and the content-event re-check runs milliseconds
later with a populated tree and catches a real off-switch page through the text path.

`aboutUs()` now returns `Boolean?`, null changing nothing — the **third** appearance of that
primitive after `isShortsOnScreen()` (sweep 5) and `protectionState`'s `usedMinutes` (sweep 2).
Worth generalising: when a screen-reading check can't read, the answer is null, not a guess. Grep
for `rootInActiveWindow` and ask of each caller what it does when the tree is empty.
  - **Two under-blocking risks this created, both still live and worth a future sweep.** Android
    only builds nodes for *rendered* rows, so our row is genuinely absent from a long scrollable
    list until scrolled to — caught, in theory, only by the content-event re-check falling through
    to the text path. And the text walk is budget-capped; it was raised to 800 nodes / 8000 chars
    because a settings list can be long, but a cap is still a cap. Neither is covered by a test,
    because the watcher has none.

### "Mentions us" was never the right signal (v1.105)

Reported as "I use other accessibility apps too" — the guard bounced the **whole** Accessibility
section, not just AppBlocker's entry, behind a two-hour wait. TalkBack is in that section.

The 1.103 narrowing asked *does this page mention appblocker?*, which fixed App-info pages (they
name one app) but could never fix this one: **Android's Accessibility list names every installed
service**, so the list satisfies the same test our own entry does. The signal was not weak, it
was wrong — present on both pages by construction.

`aboutUs()` now asks *does it name us and no other service?*, matching against the labels of the
installed accessibility services (`findOtherAccessibilityLabels`, cached beside the launcher and
browser sets and refreshed on the same package events). Same empty-answer rule as those two: an
empty lookup keeps the previous set, because an empty one makes the list unrecognisable and
silently restores the bug.

Two things worth carrying forward:
- **Ask what a signal is true of, not just what it is true for.** Three attempts at this guard
  each failed on that: class-name-only matched every app's pages, "mentions us" matched the list,
  and the fail-closed read matched every unreadable moment.
- **Accepted weakening, chosen twice by the owner:** if an OEM build puts the on/off switch
  directly in the list, the service can now be turned off without the guard firing. Tapping into
  our entry still bounces, so the common route is defended.

### Swept in the twentieth "bug hunt" (11 Aug 2026) — every mutating write, and hours-old code

Two greps. One finding, and one sweep that came back clean and is worth recording *as* clean,
because it is the sweep somebody will otherwise keep re-running.

**`grep "@Delete\|@Insert\|@Upsert\|DELETE FROM\|UPDATE "` over the DAOs — every mutating
write in the app, eleven of them.** The question asked of each: *can this be reached with a value
that weakens protection while Strict Mode is running?* Only three can remove protection at all —
`AppRuleDao.delete`, `BlockedKeywordDao.delete`, `ScheduleDao.delete` — and every caller is
gated:

- `ScheduleCard` (`BlockingSchedules.kt`) — `canDelete = onDelete != null && !strictActive`, and
  `toggleEnabled = !strictActive || !schedule.enabled`, so a schedule can be turned **on** during
  Strict but not off, and the swipe-to-delete gesture is off entirely.
- `ScheduleEditorScreen` — the bin only renders when `existing != null && editable`, where
  `editable = existing == null || !strictActive`.
- `KeywordsScreen` — the remove button is `enabled = ed` where `ed = !strictActive`.
- `BlockEditorScreen` — keyword removal `enabled = ed`; app deselection refuses the *weakening*
  direction specifically (`if (strictActive && (if (allowlist) on else !on)) return`), which is
  the correct asymmetry and not the blunt "no edits" it would be easy to write.
- `commitQuickBlock` uses `upsertAll` and never deletes, so `save()` cannot remove a rule the UI
  refused to let the user remove.

This is the shape v1.110's "a fix that reached one call site" was, so it is now enumerated rather
than assumed. **Clean — do not re-derive it; extend the list instead if a new writer appears.**

One inconsistency noted and deliberately left: `BlockEditorScreen`'s adult-pack, auto-block-new-apps,
purchases and unsupported-browser switches are gated on `ed` outright, so during Strict they cannot
be turned **on** either. Everywhere else strengthening is allowed mid-session. It errs toward more
blocking, so it is not a bug — but it is a UX inconsistency and the reason is recorded here rather
than rediscovered.

**The extend feature, hours old (sweep nineteen's precedent: audit your own newest code).**
`FocusViewModel.extend` recorded the added minutes to `StatsStore` *before* and independently of
the SQL — and `FocusDao.extend` is deliberately a no-op for an expired row. A session can expire
between the button being drawn and the tap landing, or while the duration picker sits open, so
Insights could report Strict minutes that never happened. Two sources of truth drifting, the
shape this file opens with. `extend` now returns the row count and the statistic is recorded only
when it is above zero; `FocusExtendTest` pins the count.

Also checked and sound: the watcher re-arms `focusClearRunnable` from the same Room flow on any
write, so an extension pushes the auto-clear out with it and does **not** leave enforcement ending
at the old time; and the runnable re-checks `strictRemaining()` at fire time, so even a stale post
cannot end a live session.

### Reported, not swept (13 Aug 2026) — reading one vendor's view id

Why did a blocked website open in Brave? Because website blocking could only read **Chrome's**
address bar, and had never been able to read any other.

The trace: blocking a site (`instagram.com` because the Instagram *app* is blocked) is matched
against the address bar **only**, never the page text — deliberately, so an article that merely
mentions Instagram doesn't cover the screen (`WebContentFilter.check`: *"Site keywords are
deliberately skipped with no URL"*). Reading the address bar was one literal lookup,
`"$pkg:id/url_bar"`, written and verified against Chrome. Any browser spelling its toolbar
differently returned nothing, and the site layer then did nothing at all.

**The invariant this adds (#12): a layer that depends on recognising one vendor's spelling must
degrade to a safe default, never to silence.** It is the can't-tell-is-not-a-no mistake (#4)
pointed the other way — there, an unreadable screen answered "not on Shorts" and a cover came
off; here, an unreadable address answered "no site to block" and no cover ever went up. Both are
a failed *measurement* reported as a confident negative.

Two things make it the file's own worst case. It is a **pure under-block**, so the owner could
only ever find it by trying a specific site in a specific browser — he had it for the app's whole
life. And the app **knew**: `SUPPORTED_BROWSERS = setOf("com.android.chrome")`, and
`BlockDecision`'s comment names Brave as the example. The knowledge existed as a mitigation
(the "Block unsupported browsers" switch, default **off**) instead of as a fix, so the default
configuration was the unprotected one.

`ScreenText.omniboxText` now tries three tiers — the exact id, then any `isOmniboxId` view id
(suffix-matched, so a fork keeping Chromium's layout under its own package is read the same way),
then any **editable** node whose text is host-shaped. Editability is what makes the last tier safe:
a link on the page reading "instagram.com" is not editable, so the page-mention over-block the
URL-only rule exists to prevent still cannot happen. `isOmniboxId` is pure and pinned in
`WebContentFilterTest`; the node walk needs a device and is verified by hand.

`SUPPORTED_BROWSERS` was deliberately **left alone**. Moving Brave into it would remove the blanket
block for anyone who has the switch on, trading a guaranteed block for one that depends on a lookup
that a future Brave release could break. The two are independent; the safety net stays up until the
tiers are confirmed working on a real device.

### The Brave report, finished (13 Aug 2026) — a hidden toolbar is not an absent site

The 13 Aug entry above fixed the wrong half first, and it is worth recording *why*, because the
method failed here in a way it usually doesn't. The address-bar lookup really was Chrome-only and
really was a hole — but it was not what the owner had hit, and shipping it as the answer cost a
release to disprove. **Reasoning from the source identified a defect; it did not identify the
defect being reported.** The two are not the same thing and were treated as if they were.

What it actually was, and the owner is the one who found it: Brave's address bar is not always on
screen. Browsers slide the toolbar away as you scroll. With it off screen `extractBrowserUrl`
returns null, and `WebContentFilter.check` reads a null URL as **skip the site layer entirely** —
so scrolling down a blocked site switched the site block off. Chrome escapes it only by accident
of timing: its toolbar is up when a page loads, so the block lands before there is anything to
scroll.

**This is invariant 4 in a new place** — a hidden toolbar is a failed measurement, not evidence
the user has left the site — and it is the third distinct bug from the same root as the stranded
Shorts cover and the Chrome-only lookup. Fixed by remembering the last address read
(`rememberedUrl`), bounded three ways so it can never become a phantom block: cleared on every
foreground change, replaced the instant a different address is read, and expired by
`URL_MEMORY_MS`.

**The lasting fix is neither of those two, it is `DiagnosticsScreen`.** Four different faults —
not a browser, unreadable toolbar, no live site words, blocking paused — all present as *nothing
happening*, and there was no way to tell them apart on the phone. Every guess-and-ship round in
this entry existed because the app could not be asked. It can now.

### Reported, not swept (26 Aug 2026) — "too slow", and two of the three causes were silence

The report was that blocking was too slow, with three specifics: the Xiaomi browser, switching
spaces, and a blocked app going straight to another of its own pages. Latency was the wrong
frame for two of the three.

- **Instagram → Instagram, and every website block**: the dismiss grace released only on a package
  change. Invariant 20 — the eight seconds, and why v1.135 turned its rare case into the common
  one.
- **Switching spaces**: `rules` empty until Room's first emission, read as "nothing is blocked".
  Invariant 11's update — a rebind is a window with no enforcement in it, and Second Space rebinds
  every switch.
- **UPDATE, 26 Aug 2026 (later the same day): the tier-4 cost below was removed, but still not
  measured.** `insidePage`'s ancestor climb is gone (invariant 25) — the reading of the code that
  the bullet below refuses to act on turned out to be right about *where* the cost was, and the
  fix took ~5,200 binder round trips per window out of every scan in that tier. That is a
  measurement of the code, not of the phone. **Whether it is the delay that was reported is still
  unproven**, and Mi Browser still cannot be installed on a stock emulator. What has changed is
  that the phone can now answer: `BlockLatency` records how long each block took, so the next
  report carries a number instead of a feeling. Ask for one before assuming this is closed.

- **The Xiaomi browser: NOT INVESTIGATED, and deliberately not guessed at.** Mi Browser is read
  only by `omniboxRead`'s tier 4 (400-node walk per root, plus an ancestor walk per candidate),
  which no other browser pays, and every content and scroll event schedules it. That is a reading
  of the code, not a measurement, and Mi Browser cannot be installed on a stock emulator image.
  Nothing was changed there. The working theory is that most of the delay reported in that
  browser was the eight-second hole above — **which is a theory, and this file's own standing
  rule is that a theory is unproven until an experiment settles it.**

Also in the same pass, from a plan rather than a defect: **auto-blocking newly installed apps
was about to shoot down other blockers installed as backup layers.** Protection apps are now
recognised structurally — an accessibility service, a device-admin receiver or a VPN service,
the only three ways to enforce anything about other apps — and are excluded from the
*automatic* path only (`NewAppRules`, `isProtectiveApp`). A newly installed browser is still
auto-blocked; that one really is the escape hatch.

**What is verified and what is not.** The three rules are pure functions with 17 new unit tests,
each watched failing before the fix. The *wiring* is not covered — the watcher has no test
coverage and cannot have any as written — and an end-to-end timing run on the emulator did not
complete: Chrome ANR'd repeatedly on a freshly cleared profile, and an `am force-stop` of our own
app cleared `enabled_accessibility_services` outright. What that session did establish is that the
service binds, receives events, recognises Chrome as a browser with the new `<queries>` entries in
place, and raised a real cover. The before/after measurement is still owed.

### Swept (26 Aug 2026, later) — the latency pass, under a battery budget

The same day, the part v1.139 did not answer: the time between a blocked word being found and the
app being locked. **All three** gaps were to get shorter — content to cover, cover to app locked,
"Got it" to next block — under the constraint that shaped everything: **no extra battery.**

That rules out the obvious lever. Cutting `WEB_SCAN_DEBOUNCE_MS`/`WEB_SCAN_MAX_WAIT_MS` means
reading the screen more often, which is precisely what was ruled out. So the pass looked for two
other things only: **work done twice**, and **waiting that buys nothing**. Everything shipped makes
the app do *less* per event than before, not more.

Ruled out first, and worth recording: `notificationTimeout="0"` in
`res/xml/accessibility_service_config.xml`, so Android imposes no per-event delay. Every
millisecond in the path is ours.

- **The tier-4 ancestor climb** — invariant 25. The largest single item, and it lands on one
  browser only.
- **The draw path did its paperwork first.** `AttemptCounter.record`, `BlockLog.record` (a prefs
  read, a sixty-entry split and a rebuild), a `rootInActiveWindow` lookup for the log alone, a full
  repaint of theme and arrangement, and a synchronous PNG decode of the mark all sat between
  `decideBlock` returning and `addView`. None changes a pixel. The log now goes on the next
  message; the repaint is skipped when nothing changed; the mark is skipped when it is already the
  thing on screen. **`OwnUi.visible` and the window classification must still be read before the
  show** — our own non-focusable cover can report as the active window, so reading them afterwards
  would describe the cover rather than what it covered.
- **`DISMISS_GRACE_STUCK_MS` charged to the BACK exit** — invariant 25's second half.
- **The lockout had no cover.** `addKeywordLockout` records the deadline; nothing raised the
  "Locked" screen. It waited for a foreground change or `RECHECK_MS`, and after a BACK exit onto a
  static page neither arrives. Now re-decided when the grace ends. Raising it *immediately* would
  be wrong — the page cover is up at that instant, and a second package-keyed cover through it
  double-counts one word and flashes twice.
- **The single-flight URL scan dropped events.** An address arriving mid-read was never re-queued.
  One bounded repeat now, not a loop: unbounded retry is the spin the single-flight exists to stop.
- **`WebContentFilter.get()` re-parsed four assets per scan while a load was failing.** The retry
  is right, its frequency was not.

**Not done, deliberately: fusing the two tree walks.** `scanWebContent` walks for text and then
`omniboxRead` walks again. Merging them would save one four-hundred-node walk on non-tier-1
browsers — but the two differ in root selection and in how the node budget is shared (400 total vs
400 *per root*), so on an OEM build that populates `windows` a merged walk would read a different
four hundred nodes. That is the exact class of change whose failure mode is a silent under-block.
After invariant 25 removed ~5,200 IPCs from that same path there was not enough left in it to
justify restructuring the most delicate function in the app. **Revisit with `BlockLatency` numbers,
not with a reading.**

**What is verified and what is not.** 18 new unit tests, each watched failing first — the depth
case proven by restoring the hop cap, the grace cases by removing the BACK branch, the buckets by
rounding them the flattering way. 609 pass. The *wiring* is uncovered as always. **No before/after
measurement on a device yet** — that is what `BlockLatency` (invariant 26) exists to produce, and
the honest next step is to ask him for a report and read `blockSpeed` rather than to claim this
worked.

### Reported, not swept (21 Aug 2026) — two reports, one shape

Both were *knowledge that did not survive the moment it was needed*, and both were already written
down as the intent somewhere in the file that failed.

- **The browser one** (invariant 20's continuation): Chrome inline-autocompletes the omnibox out of
  the user's own history, and the site layer read the completed address as a page he was on. The
  v1.133 fix had taken the tiles, the suggestion list and the feed away from the matcher and left
  the address bar itself trusted whole — the same history, one node further in.
- **The guard, on his tablet** (invariant 21): the exemption saying "we opened this installer" was
  erased by the install it was written to cover.
- **The guard, on his phone** (invariant 22): the package came from the event and the text from the
  screen, so a background Settings window let the guard read a Claude conversation and bounce it for
  quoting our own service description. Almost certainly report #5 as well, a week earlier.

Three of the four are the same sentence: *the thing that knew was not the thing that was asked.*

Neither came out of a sweep. Both were predicted in spirit by entries already in this file, which is
the argument for working the list below rather than admiring it.

### Swept (29 Aug 2026) — the liveness layer, asked for by name

The owner's question was specific: which bugs could make the app stop by itself — after the phone
was off, after a change of space, or for no visible reason? It came minutes after v1.143 was
published. The area had never been swept: ~1,368 lines of it were three days old, and this file's
own "Not yet swept" list did not mention it.

**Method.** Two enumerations rather than a read-through: every mechanism that keeps the watcher
alive or notices it has died, and every piece of state that can hold blocking in a "do not block"
position. Then the standing move — grep the primitive, not the feature — over `elapsedRealtime`,
`@Volatile` process-lifetime state, `apply()` vs `commit()`, and every `register*` with no
re-registration path.

- **Blocking switching itself back off after Reactivate** — invariant 32. The one that best matches
  what he actually reports.
- **Schedules not firing on an app already open after a rebind** — invariant 33. The other half of
  the Second Space fix that v1.139 only closed for HARD blocks.
- **The mid-use re-check loop dying on one swallowed throw** — invariant 35.
- **PAUSED outranking "switched on and not running"** — so the window right after an install, which
  is Android killing our process and the leading hypothesis for his outages, was the one case
  `OutageLog` structurally could not record. Reordered; `bindPending` now covers the paused case so
  the reorder cannot cry wolf during a legitimate rebind.
- **An outage episode only ever closed on the way to OK** — STALLED → OFF (him doing the repair the
  alert asks for) and STALLED → PAUSED (an update mid-outage) left it open and `foundDeadPending`
  stuck true, so the next outage was never counted and the one eventually closed spanned hours that
  were not an outage. Reports now carry `outageEnded`.
- **`ServiceHealth`'s two stamps were the last wall-clock timers in the app** — a backward clock
  froze `health_last_event_at` and the staleness arm answered OK until the clock caught up. The
  throttle is monotonic now and a future stamp self-heals.
- Plus `DeviceBoot` caching a failed read forever, `realBrowserPackages` (invariant 34), the four
  listener-fed settings gaining the backstop the DNS filter already had, and the revive nudge and
  `onInterrupt` finally being counted — the inside view of `aliveButDeaf`.

**What this did NOT establish.** The cause of his outages. Nothing here is proof; `outageDeaf` in
the first real report still is. Two of the five, though, were corrupting that very instrument, so
they were worth fixing before the data starts arriving rather than after.

**Also confirmed, and worth not re-deriving:** there is no `disableSelf`, no `stopSelf`, no
`System.exit` and no `killProcess` anywhere in the app. It never switches itself off deliberately.
The boot path is sound — `BootReceiver` is not direct-boot-aware and takes only `BOOT_COMPLETED`,
so nothing runs before credential storage is available, and WorkManager re-arms the watchdog two
ways. The rule flow cannot die permanently: `SupervisorJob` plus `retryWhen` close that.

### Swept (5 Sep 2026) — "where does a null mean no instead of don't know", finally enumerated

The candidate this list has named as the best one since it was written, and the only one that had
already produced a real report before anyone swept it (invariant 20). Method: grep the primitive —
`getOrDefault(false)`, `getOrNull()`, `?: false`, `?: return`, `?: 0L` — across the watcher, the
decision code, the web filter and the screen readers, then ask of each whether the fallback is an
answer or an admission.

- **`canObserveEvents` / `probeScreen` — 1 bug** (invariant 47 above). The only one in the
  enumeration that was wrong, and it was wrong in the sibling-null shape.
- `isProtectiveApp` fails toward auto-blocking and says so; `stillOnScreen` returns true on an
  unreadable root, which is the blocking direction; `WebContentFilter.check` distinguishes
  `Blank` (a measurement) from `Unreadable` (a failure) and only the failure falls back;
  `ProtectionWatchdog.read` returns null usage minutes so a failed read can never say STALLED;
  `OutageLog.shape` reports `-1` rather than guessing a duration. **All clean, all documented at
  the site.** A clean enumeration is a result: this file may stop listing the question as open.
- Still permissive by choice, and recorded rather than fixed: a Wi-Fi schedule whose SSID cannot
  be read does not match, and `handlePurchaseBlock` is className-only. Both were judged in
  earlier sweeps; neither applies to the owner, who runs no schedules (`scheduleCount: 0`).
- `BugReportQueue`: **the daily cap is spent only by `markSent`**, so a run of failed sends can
  never burn the budget — checked because a silent day looked exactly like that. One stale
  comment in `flush` still claimed the cap was also checked at enqueue, which stopped being true
  in v1.156; corrected. Third stale comment in two days, all three in code that had just been
  changed correctly.

**Yield: 2 bugs, one of them an hour old, from an enumeration of ~40 sites.** That is thin, and
the thinness is the finding — this area has been swept out. The next hunt should take the second
named candidate (*where else does a lookup have exactly one spelling?*) or the ~8,300 lines of
reporting and recovery code written since 30 Aug, which no sweep has touched.

### Swept (6 Sep 2026, evening) — the reporting layer's sentinels and serializers

**The area:** the ~5,400 lines of `OutageLog` / `BootAudit` / `ProtectionPulse` / `BlockLatency` /
`SilenceLog` / `HealthFacts` / `BugReport` / `BugReportQueue` / `HealthReader` / `BugReportSender`
that the 5 Sep sweep named as never having been swept.

**The primitive, not the feature.** The 5 Sep sweep asked where `null` means "no" instead of "don't
know". This layer does not run on nulls, it runs on **sentinels** — `-1`, `NEVER` (-2), `MISSED`,
`UNKNOWN`, `UNKNOWN_USE`. So: enumerate every sentinel constant, then every read of a value that
can carry one, and ask whether each reader distinguishes the sentinel from a real number. Then the
same question of every zero-on-failure reader (`UsageTracker.totalMinutesInRange` answers `0` when
it cannot read the stream at all). Three findings — **invariants 61, 62, 63**.

**Clean, and worth keeping as clean:**

- **Every sentinel read in the protection path is guarded.** `ProtectionAlarmReceiver` excludes
  `UNKNOWN` explicitly before comparing; `agoText`/`minutesText` answer "never"/"an unknown time"
  for negatives; `BlockLog.render` prints `ms=?`; `HealthFacts` splits `>= 0` / `MISSED` / `NEVER`
  into three branches; `OutageLog.Totals` sums `coerceAtLeast(0)` **and** carries a separate count
  of how many were real, so "12 minutes lost" can never silently include unmeasured stoppages.
- ⭐ **Every `totalMinutesInRange` caller in this layer checks `hasUsageAccess` first**, which is
  what stops a phone without the permission recording an outage as costing zero minutes — the one
  place where a zero would read as "harmless". (`AiCoach`'s "by this time yesterday" comparison
  does not, and is left alone: a different feature, and a wrong comparison there is a worse
  sentence, not weaker blocking.)
- **`DayStamp`** — one `todayStamp()` for the whole app, `dayGap`/`stampDaysAgo` going through an
  absolute ordinal so the year boundary cannot be subtracted across, and every "today" counter
  reading the same function.
- **The other three report shapes do not have invariant 59's contradiction.** `outageBody` opens
  with a statement about the stoppage that agrees with the crosses above it; `weeklyBody` opens
  with a heading; `faultBody` opens with the owner's own words. Only the profile asserted health.
- **`BlockLog.Window.ALL`** has invariant 63's shape and was deliberately left: a value missing
  from it renders as `na` in a diagnostic line and decides nothing.

**Not fixed, recorded:** `WebContentFilter.check` calls `checkUrlAdult` **without**
`learnedDomains` while the undebounced `scanBrowserUrl` passes them, so a host this phone learned
for itself is caught by the fast path and not by the page scan. Older than this sweep, and widening
blocking under cover of a different change is how a sweep produces a bug.

### Swept (15 Sep 2026) — the recovery and reporting code shipped since the last hunt

**The area:** every line of app code changed between v1.161 (the last hunt) and the unpublished
v1.165 — `SwitchOffLog`, `ProcessExits`, `SelfRestore` / `SelfRestoreLog` / `RestoreActivity`,
`OwnUi`, `StoppageHistory`, the `OutageLog` and `ProtectionWatchdog` changes, `BootAudit.isBoot` and
`BootReceiver`, `NotificationCountListener.onListenerConnected`, the usage walk (`StretchWalker`), and
the `HealthFacts` / `HealthReader` / `BugReportSender` additions. About 1,900 lines, read as diffs,
plus one usage-event stream recorded on the API 35 emulator.

**Two findings:**

- ⭐ **Invariant 75, before it shipped: a stop was matched to the app, not to the screen.** Every
  move inside an app ended the new screen's stretch, and a recorded Settings run counted 8 of 23
  seconds. The walk feeds the stall detector, `used=`, screen time and daily limits.
- **Invariant 70: an unknown front app at an unbind was recorded as "not Settings"**, so a
  switched-off period could read `how=elsewhere` about a moment nobody saw.

**Clean, and worth keeping as clean:**

- `RestoreActivity` runs in its own task (`taskAffinity=""`, `excludeFromRecents`, `noHistory`), so
  closing it returns to the app that was in front, never to AppBlocker's home screen.
- `SelfRestoreLog` settles an attempt exactly once, under its lock. A rebind later than 20 s is not
  credited, and a reboot lifts the day-long give-up because its clock is monotonic and cannot be
  compared across a boot (invariant 9).
- `ProcessExits.killedBy` is taken when an episode opens, picks the first death after the last sign
  of life, and says `+earlier?` when Android's list was already full.
- `StoppageHistory` keeps `EXITED` lines out of the 30-line cap, and `recordReboundWake` fires only
  for a plain `rebound`, never for `rebound-after-open`.
- `SwitchOffLog`: the start estimate never falls before an outage the same check just closed, a
  restart makes the length a floor rather than an unknown, and the 11- and 13-field rows already on
  his phone both decode.
- `BootAudit.isBoot` matches Android's start record by time within 5 s, and "can't tell" still reads
  as a boot.

**Recorded here as not fixed, then fixed the same day.** v1.165 was still unpublished, so `used=`
changes in one release instead of two:

- A stretch already open when a usage window starts was missed until its app resumed again. The walk
  now reads `LEAD_IN_MS` before the window (invariant 75).
- `BootAudit.heard` overwrote a stamp already written for the same boot. The first stamp of a boot
  now stands (invariant 77).

**Yield: 2 from about 1,900 lines**, one of them in code a day old. Both in instruments, neither in
enforcement.

### Swept (12 Dec 2026) — the blocking code shipped since 15 Sep, asked for by name

Asked for as "bug hunt" in the middle of four requests that changed the same code (Grok, the skip list,
the uninstall guard, the browser switch), so today's own code was swept with the rest.

- **Found: an app locked on its own was not a Recents candidate.** `recentsHiddenNames` asked Instagram's,
  Grok's, every ruled app, word-locked apps, browsers and tainted apps — but the coach's "lock until
  morning" (`QuickActions.lockApp`) can lock an app with no rule at all, so its card was never asked
  about. `ItemLocks.locked(APP)` added. `recheckMatters` was checked for the same gap and judged not to
  need it: a lock starts from our own screens, never under an app in front, and a lock that ends under a
  cover is caught by `overlay.isShowing`.
- **Found: invariant 125's look only started on "user present".** A wake inside the lock delay sends none.
  See the bullet under 125.
- **Clean:** `ItemLocks` (SessionClock, no wall-clock subtraction), every writer of blocked words and apps
  (`keepLocked` where needed; `NewAppWatcher`, `PackageInstallReceiver` and `QuickActions` only
  strengthen), `LowBatteryLock` (an unreadable level never locks, on purpose — invariant 7; leaving the
  lock re-decides the app in front), `UnlockLook`'s own rule, the Recents shield's add/move/remove and
  its screen-off teardown, the decision order after invariants 112, 128 and 130.
- **Judged and left:** a Recents read that throws (caught by the scope's handler) skips the watch timer
  that re-posts from `applyRecents`, so a panel can outlive Recents until the next event of any app —
  every event re-books the read while a panel is up, and a panel is visible, untouchable-through and
  reportable. Not worth a second timer.
- **Re-reviewed, today's own code:** `guardScreenPieces` marks icons and rows from the second node down;
  the real "Uninstall AppBlocker?" dialog names us on one line, so the AppBlocker case still bounces
  while another app's menu over our icon does not (invariant 127, still unmeasured on his phone).

### Swept (15 Dec 2026) — the code shipped since 12 Dec, asked for by name

The one-tap "I'm struggling" lock (invariant 132), the Mi Browser ban (invariant 131), and that morning's
saved app list (v1.205, `AppListSnapshot`).

- **Found: an unreadable app list was announced as nothing to lock.** `PanicLock.installedTargets`
  turned a failed `getInstalledApplications` into an empty list, and `engage` answered an empty list
  with `stored = true` — the toast "There was nothing to lock" at the one moment the button is for, with
  nothing locked and no reason to tap again. Invariant 10's shape, in a feature written two days ago. A
  failed or empty read is now `null`, and `engage` says the lock could not be saved.
- **Found (his report, not a bug in the logic): Spotify's locked row in "Skip these apps" said nothing.**
  See the note under invariant 94.
- **Clean:** Mi Browser is asked at every site Instagram and Grok are (`decideBlock`, `recheckMatters`,
  the Recents candidates, `CoverCoach`, the suggestions filter, the coach's action filter, PanicLock,
  Diagnostics) — except `WordSkip.neverSkipped`, where it does not matter: a banned app is covered whole,
  so nothing reads its words. `blockReason` has no early return ahead of `decideBlock`.
  `ItemLocks.lockAllFor` (one `commit()`, cache only on success, lengthen-never-shorten through
  `withLock`). PanicLock's targets: messengers, `ALWAYS`, the AI apps and the essentials are all spared,
  and every launchable app is visible through `<queries>` (MAIN/LAUNCHER). The other installed-app reads
  (`neverActOn`, `launcherPackages`, `NewAppWatcher`, `PackageSets`) fail toward blocking more, or
  already treat empty as failed. The saved app list: an empty read changes nothing, an empty list is
  never written, the copy is written atomically, and `release()` still lets the icons go.
- **Judged and left:** `msUntilMorning` counts clock hours, so on the night the clocks go back the lock
  ends at 05:00, not 06:00 — one hour, once a year, at the end of a lock. The coach's "until 06:00" can
  be as short as an hour (it is only offered before 05:00) and does exactly what its label says.
- **Open, needs one look on his phone — see "Not yet swept":** a blocked YouTube in a floating
  (picture-in-picture) window.

### Swept (23 Dec 2026) — the whole app, asked for by name

Every file of `service/`, `data/` and `ui/`, the manifest, both string tables, the build and publish scripts,
the report relay, and the 300 newest reports. No crash among those reports. About fifty findings; the ones
that hold a rule are invariants 138-145, the rest are in the three "Bug hunt" commits of that day.

- **What paid off: asking of every write "whose copy is this, and how old is it?"** Four of the worst
  (139, 140, the schedule writes and the ended-session clear, `FocusDao.clearEnded`) were a value read
  earlier and written back over something newer.
- **And: following one real entry all the way through.** The pasted address (143) had been reachable since
  the first version. Every test typed `reddit`, the way a programmer would, and passed.
- **Each fix was proved by putting its bug back** and watching the named test fail: 71 in all.
- **The emulator tests caught one of this hunt's own mistakes.** The corrected privacy sentence on the counter
  page named "your longest run", and that page may not mention the record on the day of a reset. The rule is
  about every text on the page, not only the line that draws the record. `ShownTruthTest` now says it too, in
  seconds instead of after ten minutes on an emulator.
- **The help page was read against the code sentence by sentence,** after one of the sentences this hunt had
  written turned out wrong. Four more did not hold. The one to remember: **a website he typed in is a word**
  (`Hit.site` is false, so the browser locks for six hours); only the website of an app he blocked is gentle.
- **Then the whole diff was read again, as if somebody else had written it.** The code held; one more of its
  sentences did not. "What the blocker sees" said his apps are never sent anywhere, and the coach is told their
  names. A report carries nothing from his lists; the coach hears app names, and only a count of the words.
  **Before writing "never", ask both senders:** `BugReportSender` and `AiCoach`.
- **Asked of every privacy text, that rule found six more.** The first-start page said text is read "in web
  browsers only" (words are looked for in every app, from the first start), that nobody can see what he
  blocks, and that the coach gets "your screen-time numbers and your settings"; the account and name pages said
  "on this phone only". And no text at all said that **`AiCategorizer` sends the name of every installed app**
  to Gemini, once each, to sort them. Both languages, the policy, the readme and the Play drafts say it now.
  The behaviour is unchanged. `ShownTruthTest.every way out of the phone is told` holds the list of files that
  may open a connection or ask Gemini: a new one fails there until the texts name it.
- **Clean:** the manifest and its receivers, the two string tables (same names, placeholders and plural
  forms), the migrations, the updater, `report-worker`, the pack and list files, the block-screen themes.
- **Corrected in this file:** "`NetworkFilterScreen` recomputes its DNS state on every recomposition" (below)
  was true and did not help: coming back from Settings does not recompose a screen whose inputs did not
  change, so the page went on saying the filter was off. It re-reads every two seconds while it is open.
- **Judged and left:** a locked schedule's category boxes look tappable and do nothing; the text of a
  half-written report is lost when the phone is turned; "less than last week" compares a week that is not
  over with a full one; the Timer ends on an impossible clock (it is hours long and ends by itself). Unused
  code, seen and not touched: `TimerPomoRow` and its pills in `QuickBlockCard.kt`, `HeroStat` and
  `StatusPill` in `ProfileScreen.kt`.
- **The `play` flavour is built by nobody**: the Build check compiles `github` alone, so a break there would
  wait until the day it is needed. Compiled and tested by hand on this day, all 1,587 tests green.

### Not yet swept

- **Three things from 23 Dec 2026 that only his phone can answer:** whether cards cut off in Recents are the
  whole of `odd` (read `recentsShape` and what `odd` grows by), whether a translated page shows its
  `translate.goog` address in the bar, and which site the main space learned in September (Profile ▸ "What the
  blocker sees" names it; an entry that breaks invariant 142 is gone after the update).
- **A blocked app playing in a floating window (picture-in-picture).** Found 15 Dec 2026 by reasoning,
  **not measured.** An app cover leaves by HOME (`CoverGate.Exit.HOME`), and HOME is the signal that hands
  a playing video to a floating window — the Shorts cover's own bug (30 Aug 2026), fixed for Shorts by
  leaving through BACK first. Since invariant 132, YouTube is locked as an *app*, so it takes the HOME
  exit. Worse, the "I'm struggling" tap usually comes *after* he has left YouTube, and a video that was
  playing then is already floating. The watcher cannot see that window at all: the config has no
  `flagRetrieveInteractiveWindows`, and a repainting floating window is deliberately not adopted as the
  app in front (`ContentEvents`). **Do not fix it blind** — the obvious fixes (watching every window,
  BACK before HOME for every app cover) change what the watcher does on every screen. The device fact
  to get first: *"with YouTube locked, start a video, press Home so it floats — does it keep playing
  uncovered? And does Got it on the YouTube block screen make it float?"*

- ~~**Where else does a null answer mean "no" instead of "don't know"?**~~ **Enumerated 15 Sep 2026
  — CLEAN in the blocking path.** Every `?: return`, `?: false`, `== true` / `!= true` and `?.let {`
  in the watcher (about 45 sites) and in `ScreenText`, `ScreenJudge`, `WebContentFilter`,
  `BlockDecision`, `ProtectionState`, `PackageSets` and `BlockOverlay` (about 30). Where a null
  reaches a decision it takes the blocking or abstaining side on purpose: `stillOnScreen` answers
  yes to an unreadable tree, an allowlist app with no rule is blocked, `screenIsJudgeable` abstains,
  a root with no package is still scanned. The permissive ones are the ones already recorded here
  as choices (purchases by class name, an unreadable SSID, an unusable location fix, an unreadable
  guard page that re-checks on its content event).
  - ⚠️ **The one that looked like a hole and is not:** `onScreenOff` empties `lastForegroundPkg`,
    and the URL scan, the page scan and the re-check loop all `?: return` on it. But the
    content-event branch of `handleEvent` adopts any package that differs from the cache once the
    active window confirms it, so the first repaint, scroll or keystroke after an unlock refills the
    cache through `onForegroundChanged`. An empty cache waits for one event; it does not miss one.
    ⚠️ **Revisited 4 Dec 2026 — it was a hole, in time rather than in logic.** "Waits for one event"
    is seconds of an uncovered blocked app when the app on screen is showing one still picture, which
    sends nothing until it is touched. It was really hit. The unlock is now the event
    (invariant 125).
  - **The one real finding was an instrument, not a decision:** the unbind record's `?: false`
    (invariant 70, same day).

  The original entry: **Where else does a null answer mean "no" instead of "don't know"?** Four bugs now share this
  root and the enumeration has never been done. The shape to grep for is a nullable read feeding a
  decision where `null` takes the permissive branch — `?: return`, `if (x != null)`, `?.let` around
  a block that blocks. ~~`WebContentFilter.check`'s URL is one~~ — **that one landed** (20 Aug 2026,
  invariant 20): it was written here as a prediction and arrived as a report before anybody swept
  it, which is the best argument this list has for being worked through rather than admired. The
  remaining ones have still never been enumerated.
- ~~**Where else does a lookup have exactly one spelling?**~~ **Partly swept, 6 Sep 2026 (late).**
  Enumerated every hardcoded package/class/view-id literal in `service/` and `data/`. One finding
  — `KEYWORD_SCAN_EXCLUDED` was AOSP's two while `GuardPackages.GUARD` in the same companion object
  already knew Xiaomi's, invariant 64. **Checked and clean:** browser detection is *structural*
  (`CATEGORY_BROWSABLE` and `CATEGORY_APP_BROWSER` intent queries, plus the default browser, with
  `KNOWN_BROWSERS` only as a supplement), so an unknown browser is still found; `GuardPackages`
  covers six OEM installers with the reasoning for each; the omnibox tiers are three deep by
  design and tier 2 catches what tier 1's single `url_bar` spelling misses.
  ⚠️ **`isTransientSurface` — examined 7 Sep 2026 and DELIBERATELY NOT CHANGED. Do not "fix" it.**
  It is `pkg in TRANSIENT_SURFACES || pkg == imePackage()`, with no structural fallback, and the
  set holds System UI, `android` and **three Samsung packages — nothing for Xiaomi, which is the
  owner's phone.** That looks like an obvious gap and the obvious fixes are all wrong:

  **Every one of its four call sites uses it to decide "do NOT adopt this package as the
  foreground".** So the two errors are not symmetric. A wrong *yes* (a real destination judged a
  panel) means the app is never adopted and therefore **never blocked** — a silent under-block,
  the failure this whole document exists for. A wrong *no* (a real panel not recognised) costs a
  phantom open against a daily limit and a cover torn down for a moment: annoying, **visible, and
  reportable**. The short hardcoded list is conservative on purpose and the code says so.

  A structural test — "no launcher entry means not a destination" — widens exactly the dangerous
  side, and gating it on `blockReason(pkg) != null` does not rescue it: during the pre-Room window
  that gate answers from a snapshot, and an unready answer would make an unknown package look
  transient in the one window with the least protection. **The bug here is unconfirmed and its
  cost is visible; the fix's cost would be invisible.** Trading a visible failure for an invisible
  one is a bad trade however tidy the code looks afterwards.

  **If it is ever picked up again it needs a device fact, not a guess:** *"with a blocked app
  covered, swipe out MIUI's side panel / Game Turbo — does the cover come down?"* Take the package
  from a report; never invent one.

- ~~The rest of `BlockOverlay`.~~ **Swept in the eighteenth hunt** — all eleven readers traced, the
  set-before-`addView` window confirmed unreachable, one latent trap (`onClose`) recorded. See that
  entry. It is no longer the best candidate.
- ~~The AI coach's persistence and the report queue's disk format.~~ **Swept in the nineteenth
  hunt** — `BugReportQueue`'s cap was found counting the wrong side of the queue; `CoachProfile`'s
  write-back-on-failed-read and the unordered sent-key trim were both judged and left, with the
  reasons recorded there. `MoodStore` and the advice ledger are clean. No longer a candidate.
- ~~**The new best candidate: state that escapes its composition.**~~ **Asked, 7 Sep 2026, and it
  came back CLEAN — record it as a gate rather than re-hunting it.** Enumerated every callback in
  `ui/` that outlives its composition: the eleven `BackHandler` / `onDispose` / lifecycle-observer
  sites. Every one either captures a `MutableState` (so the write lands on the state object, not on
  a stale copy) or creates the object it later removes inside the same `DisposableEffect` body.
  `JournalScreen`'s save-on-dispose already uses `rememberUpdatedState` for exactly this reason and
  says so. The nineteenth hunt's shape did not recur.

- ~~**An early return that skips the re-arm at the bottom of the same function.**~~ **Enumerated
  7 Sep 2026 — CLEAN.** This is the v1.153 deaf-spell shape, fixed in `showBlockScreen` and never
  swept for. Ten functions in the watcher both re-arm at their end and return early; all ten book
  their return. The two in `onForegroundChanged` post `confirmForegroundRunnable`, which re-enters
  `onForegroundChanged` and therefore reaches the three `schedule*Scan()` calls; the transient-
  surface return is correct to arm nothing, because the app underneath never changed and its scans
  were armed when it came to the front.

- **Also clean, 7 Sep 2026:** `isLauncherPkg`'s negative cache only records a NO that was actually
  established and clears every earlier guess on a fresh answer; `isRealBrowserPkg` re-reads only
  from empty and says why. Both were swept before and have stayed correct.

- ~~**The DNS filter.**~~ **Its enforcement was removed on 22 Oct 2026** (a VPN he needs reads as
  "filter off"; see the note under invariant 27). Only `classify`/`read` remain, for the setup screen
  and reports. The sweep below is history. **Swept 7 Sep 2026 — CLEAN end to end.** The subsystem most
  able to make the phone unusable, and it holds up:
  - `shouldShutBrowsers` is pure and its four refusals are all present and all tested — CANT_TELL
    costs nothing, an unvalidated network (captive portal) is not judged, the reading must hold
    still for `SETTLE_MS`, and `armed` means the filter has been *watched working* on this phone.
  - `classify` never reads the switch, only *which resolver* — the distinction the whole design
    turns on — and `isFamilyResolver` is a whole-name match, so a hostname that merely contains a
    known one cannot pass. Both pinned.
  - The off-since anchor is cleared whenever the filter is protecting **or** unreadable **or** the
    network is unvalidated, so the settle time can only accumulate while it is genuinely off on a
    working network. The `?:` fallback when the anchor cannot be read yields `offForMs = 0`, which
    is the refusing direction.
  - ⚠️ **The wall-clock fallback across a reboot was examined and is correct, not a bug.** A
    `GuardedDeadline` older than one boot answers from the wall clock, so a stale anchor reads as
    expired and the browsers shut without a fresh settle. That is the design: the filter really has
    been off for longer than a minute, and post-boot the network is not yet validated anyway, which
    clears the anchor before it can be used.
  - Both backstops are actually wired — `refreshNetFilterIfStale` and `refreshCachedSettingsIfStale`
    sit at the top of `blockReason`, the path every decision takes, not only on the recheck tick
    (which does not run for an app with no rule, the exact case they exist for).
- ~~The Insights-side of `UsageTracker`'s bucket queries.~~ **Not cosmetic — the owner hit it the
  same day it was written down here.** See the sweep-fourteen entry below: dismissing it as "off by
  part of a day at the edges" understated it, because for *today* the edge is the whole of
  yesterday. The lesson is about the note, not the code: an imprecision worth writing down is worth
  bounding, and "cosmetic" was a guess about size that nobody had measured.
- **Partly swept, 15 Sep 2026, measured rather than reasoned:** the Blocking tab re-read Quick Block's
  pause, its mode and the update pause only on resume, while the Quick Settings tile changes the pause
  from the pulled-down shade, and the shade does not pause the activity. On the API 35 emulator the tile
  set `quick_block_paused` with AppBlocker still the top resumed activity, and the card went on saying
  Stop and Active. Those reads now also follow `settingsTick`, and `CodeShapeTest` fails the build on a
  `LaunchedEffect(perms)` there that re-reads a setting without it. The rest of this item still stands:
- ~~The rest of the UI's live state.~~ **Swept 15 Sep 2026 — clean.** Every `SettingsStore` read in
  `ui/` was set against every writer outside `ui/`. The only outside writers that can move a setting
  while a screen is showing are the Quick Settings tile (`quick_block_paused`, which the Blocking tab
  now follows) and the watcher (danger zone, learned sites, readable browsers), whose values appear
  only on `DiagnosticsScreen` — a one-read-per-open snapshot with a refresh button, deliberately, as
  its own comment says. The one notification action opens an activity and writes nothing.
  `BlockEditorScreen` stages its settings on purpose, and nothing outside the UI writes them.
- ~~Every `remember` that survives backgrounding.~~ **Swept 15 Sep 2026 — clean.** The one
  `remember` of phone state outside a resume key is Profile's device-admin badge, which a
  `LaunchedEffect(resumeTick)` re-reads. `NetworkFilterScreen` recomputes its DNS state on every
  recomposition on purpose (⚠️ not enough on its own, see 23 Dec 2026), and its off-request phase is computed from the clock rather than left to
  the ticker, so a ticker that stopped in the background cannot leave a lapsed request looking open.

### Swallowed errors now leave the device (v1.103)

`guarded` still records to `ServiceHealth`, and now also queues a redacted report that
`BugReportSender` posts to a private issue tracker. This partly answers the standing question
below — *"if this itself broke, would anyone ever know?"* — for the one case where the answer was
reliably **no**: an error the watcher swallowed on a phone whose owner cannot see under-blocking.

Three things a future sweep should check rather than assume:
- **The reporter must never be load-bearing.** A failure inside `BugReportSender` is swallowed and
  deliberately **not** reported, or a dead endpoint becomes an infinite loop. If someone later
  wraps the sender in `guarded`, that loop is exactly what they will create.
- **The redaction is an allow-list and must stay one.** `BugReport` never reads
  `Throwable.message`; `BugReportTest` fails if it does. The temptation to "just include the
  message, it's usually fine" is the whole risk, on an app whose keyword list is adult words.
- **Dedup keys off a stack frame**, so a bug reporting from a *changing* line would slip past it.
  The per-day cap is the backstop; it has no test because the queue needs a `Context`.

### Swept in the thirteenth "bug hunt" (29 Jul 2026) — transient surfaces, and one stale phase

Two greps, three findings, all of one shape: **something that is on screen being read as evidence
about something else.**

`grep -n "rootInActiveWindow"` — eleven reads in the watcher. Nine were already guarded. Two were
not, and both had the same hole: a *transient surface* (the shade, the volume dialog, a heads-up
notification, the keyboard) is a readable window that says nothing about what is underneath it.

1. **The re-check tick raised covers on the strength of a transient window.** `recheckRunnable`
   refuses to *reconcile* the cache to a transient surface — correct, and commented as such — and
   then two lines later used `actual != null && actual != packageName` as proof that the cached app
   was still in front. After a missed gesture-nav Home event (the documented HyperOS quirk that
   most of the original nine trace back to), pulling down the shade on the home screen, or opening
   a keyboard in another app, covered the **stale** package until the next event tore it down.
   Milliseconds, over an app that is not blocked. This is a strong candidate for the second cause
   of the flashing the owner has reported twice and that no amount of reading had explained.

2. **The exit watcher read one as "they left".** `exitView` returned `LEFT` for any readable
   non-ours window, so a notification arriving in the ~2.5 s after "Got it" ended the watch and
   dropped the cover while the blocked app sat behind the shade. Now falls through to `BLIND`,
   which is the answer that case has always deserved. Self-healing either way (the app's next
   window-state event re-blocks), which is exactly why it was invisible.

`grep -n "remember {"` across `ui/` — the "not yet swept" candidate this file has been pointing at.

3. **`KeywordsScreen` re-derived the unlock phase and got it wrong.** `offReady` was
   `offRequest != null && untilUnlock <= 0L` — it never asked whether the window had since
   **closed**, so a request whose 24 hours were served days ago still read as "you may switch the
   adult pack off now". A 30-second ticker cleared lapsed requests, which mostly hid it; but
   recomposition stops while the app is backgrounded, so coming back to that screen after a missed
   window handed back a live switch for up to 30 seconds more. `OffSwitchGuard.phase` is the same
   state machine, complete and unit-tested (`a lapsed window is not an open door`), and the screen
   now calls it. Two copies of one state machine, one of them incomplete — bug shape #1, in a
   protection whose whole design is that it is expensive to switch off.

**Second pass, same day — the readings the app treats as facts about itself.** Two more, from
`grep -n "getOrDefault(\|?: 0\|?: emptyList()"` across `service/` (invariant 10: an empty or failed
answer is not data):

4. **`usedMinutesToday` answered 0 for "couldn't read it".** That number is what a daily limit is
   compared against, so an empty `queryUsageStats` — access revoked mid-day, the stats database
   rotating around midnight, an OEM throttling the call — read as "you have used nothing today"
   and the limit silently stopped existing, cached for 15 seconds at a time. Fixed by leaning on a
   property of the quantity: **minutes used today only ever go up**, so a lower reading is a failed
   read wearing a number and the previous figure stands. Day-stamped, because without that
   yesterday's total would stick and block the app all day — the opposite mistake, and a worse one.

5. **`AccessibilityUtil.isEnabled` compared spellings, not identities.** Android's enabled-services
   setting holds either `pkg/pkg.Class` or `pkg/.Class` depending on what wrote it; the check
   string-matched `flattenToString()`, which is always the long form. On a build that stored the
   short one, a perfectly healthy watcher reads as **off**: the checklist keeps asking for a
   permission already granted, the watchdog keeps announcing that blocking has stopped, and every
   bug report carries `serviceOn=false` about a service that is demonstrably running. No evidence
   this is happening on the owner's phone — it is fixed because it is the first fact I would reason
   from in a report, and a lying diagnostic is the theme this release already had to fix twice.

**Third pass — auditing the same day's own changes**, which is where the sixth finding was:

6. **A gate written for a door that does not exist.** Adding the typed gate to Prevent uninstall, I
   gated the Setup-checklist row too, on the reasoning that it was "a second, free door". It is
   not: both call sites (`PermissionsScreen.PermCard`, `OnboardingScreen.EssentialStep`) draw the
   Grant button under `if (!perm.granted)`, so that screen can only switch device admin **on**. The
   branch was unreachable — and had it ever been reached, a full-screen `FrictionGate` emitted from
   inside a card in a scrolling column would not have drawn as a screen at all. Removed, with the
   reason written where the next person will look. The real improvement from that change survives:
   `toggleDeviceAdmin` is split into `enableDeviceAdmin`/`disableDeviceAdmin`, so the checklist can
   no longer turn the protection **off** by passing a state it never checked.

   The lesson is about the audit, not the feature: *a claim about a second call site is a claim to
   verify, not to assume from a grep hit.* The grep found `toggleDeviceAdmin` in two files; only
   reading the surrounding `if` showed what the second one could actually do.

**Fourth pass — swept and clean, recorded so they are not re-derived:** `UsageTracker`'s history
caches (`cachedPastDays`, `lastWeekAppMinutes`) already refuse to memoise an all-zero or empty
result, which is invariant 10 applied by someone who had learnt it; `dailyMinutes`' only callers
pass a literal 30, so its `days - 1` arithmetic has no reachable edge; `CoverGate`'s suppression and
counting rules, `OwnUi`'s activity lifecycle, `AttemptCounter`/`LaunchCounter`'s day rollovers, and
every remaining day-stamp arithmetic site (all going through `dayGap`, itself a past bug) held up.
The rule flow's `retryWhen` and the per-entry `mapNotNull` in `SettingsStore.keywordLockouts` are
both the "one bad row must not lose the rest" shape, already correct.

**A known limit, deliberately not fixed:** daily limits and daily open counts are *calendar-day*
facts (`todayStamp()`, `startOfToday()`), so winding the device clock back a day resets both. Every
*duration* in the app is clock-proofed through `GuardedDeadline`/`SessionClock`, but "today" cannot
be — a monotonic notion of a day would punish someone whose clock was genuinely wrong and then
corrected. Worth knowing it is a hole; not worth the cure.

Not a finding, but worth writing down: `shouldScanPkg` starts `if (pkg == packageName) return false`,
so the keyword scanner can never read our own screens. The Blocked-words screen lists the owner's
own blocked words, and had that line been missing, opening it would have blocked the app with its
own list — a tidy explanation for "flashing inside the app itself" that turns out **not** to be the
cause. Ruled out, so nobody re-derives it.

### A layout rule, learnt three times in one day (v1.113–v1.115)

Not a sweep — three separate reports about one screen, `ui/FrictionGate.kt`, each the same defect
wearing a different disguise. Recorded here because the rule generalises and the cost of relearning
it was three releases.

**The element a screen exists for must never be the flexible one.**

The gate laid itself out as a `Column` where every child had a fixed height except the paragraph
card, which carried `Modifier.weight(1f)`. A weight is not a size, it is *whatever is left over* —
so every pressure on that screen was paid for by the one thing the screen is about:

1. **v1.113**: five lines of explanation at the owner's system font scale left nothing over. The
   paragraph rendered as a single clipped line.
2. **v1.114**: fixed by *removing content* — explanation into a dialog, input from three lines to
   one. That bought room with the keyboard closed and none with it open.
3. **v1.115**: with the keyboard up, `safeDrawingPadding()` correctly shrinks the Column and the
   weight child went to **zero**; the fixed children then overflowed and the last button was sliced
   in half.

Rounds 1 and 2 treated the symptom. The defect was the contract: **a weighted child is a promise
the layout is allowed to break, and it breaks silently — at exactly the font scale and keyboard
state the developer did not test.** Both of the states that broke it are ones a cloud session
cannot see.

The fix is structural, and came from an app the owner pointed at: nothing on its confirmation
dialog has a flexible height, so there is nothing for the keyboard to squeeze. The gate now pins
the title and the countdown, puts everything else in **one scroll container**, and gives the
paragraph a **stated height**. A weight on a *scroll container* is safe in the way it is not on
content — squeezing it scrolls rather than starving what is inside.

Generalises beyond Compose: whenever a layout has one flexible element and many rigid ones, the
flexible one absorbs every future addition. Ask which element the screen exists for, and make sure
it is not that one.

**This rule now has a test (31 Jul 2026).** The sentence above ended "both of the states that broke
it are ones a cloud session cannot see", and that was true of every kind of test the project had:
the defect only exists once something has been *measured*, so no JVM test could ever hold it. There
is now a rendering layer in **`app/src/androidTest`**, run on a device:

- `FrictionGateTest` — the gate at several viewports and at a large system font. The paragraph must
  keep its stated floor and the field and button must stay reachable. **Restore `weight(1f)` on the
  phrase card and it fails**, which is the whole point: the rule is enforced rather than remembered.
- `FontScaleTest` — the schedule tiles must actually grow with the system font. v1.54 shipped them
  clipped, found from a photo of the owner's phone, because every screenshot taken in development
  was of a font size he does not use.
- `BlockScreenMatrixTest` — every layout × theme × arrangement, measured on a tall screen and a
  short one, asserting the one thing that must never fail: **"Got it" is on screen.** This is the
  fear `BlockLayouts` already wrote down about the Focus layout, now checked instead of hoped.

They run in CI on `master`, on demand, and — the part that matters — as a **gate in front of every
release** (`publish.yml` publishes nothing until they pass). That cost ~10 minutes per publish, which was
cheap given v1.104→v1.110 and v1.113→v1.117. Since 23 Dec 2026 the owner no longer waits for it: they run
in a rehearsal before he says "publish", and the release takes that result over **for that exact commit
only** (`already_done.py`; `test_release_gate.py` pins what counts as proof). Since 26 Dec 2026 there is one way past
them, the **fast lane** (`fast_lane.py`, the owner's choice): asked for by name, and only when nothing the phones measure
has changed since they last passed. The word lists do need them: Android reads patterns its own way, and a list that does
not load there switches the whole filter off without a word.

**So: when a fix is a layout fix, add a case here.** The failure mode this file keeps recording is
a lesson learnt and then relearnt; a test is the only form of a lesson that cannot be forgotten.

### The same rule, found in the block screens (31 Jul 2026) — by the test, on its first run

`BlockScreenMatrixTest` was written to check one thing — *is the way out on screen?* — and failed
immediately, on **five** combinations across three of the four layouts:

| Layout | Screen | "Got it" ended |
|---|---|---|
| editorial | short 1080×1600 | 341px below the bottom |
| focus | **tall 1080×2340** | 12px below |
| focus | short 1080×1600 | 52px below |
| scoreboard | **tall 1080×2340** | 185px below |
| scoreboard | short 1080×1600 | 386px below |

Two of those are on a **tall** screen — the owner's phone is 1080×2400, so Scoreboard at "Huge"
put the only button on the block screen about 125px off the bottom of his own device. Nothing in
the editor prevents that combination.

**It is the layout rule above, in a different file.** Each layout was one `LinearLayout` ending in
the button, with a weight above it: on `el_quote` in Editorial and Quote, on a spacer in Focus and
Scoreboard. Grow the fixed pieces past the screen — the size steps reach 1.8×, Scoreboard's number
is 150sp before that multiplier, a long quote wraps — and the weight goes to zero, the fixed
children overflow, and the button is pushed out of the screen. Identical shape to the friction
gate: *one flexible element among rigid ones, which collapses silently at exactly the configuration
nobody tested.*

Fixed the same way it was fixed there: the pieces went into a `ScrollView` carrying the weight, and
the button became a **sibling** of the scroller rather than a child, so nothing above it can move
it. `fillViewport="true"` stretches the inner column to the viewport whenever the content fits, so
every existing weight still divides the same space and the hand-tuned look is unchanged — asserted,
not assumed, by `theDefaultLookIsUnchangedByTheScroller`, which requires the content to be *exactly*
the viewport height at the default arrangement. Applied to all four layouts, including Quote, which
did not fail but has the largest quote in the app (42sp) and was one longer line from the same bug.

Two lessons worth keeping:

- **The rule generalises further than it was written.** It was recorded as a fact about
  `FrictionGate.kt`. It was actually a fact about every screen in the app that ends in a button,
  and nobody looked. When a rule like this is written down, grep for its *primitive* — here,
  `layout_weight` above a fixed control — exactly as the standing guidance says.
- **A test that cannot fail is worse than no test.** The first version of `BlockScreenMatrixTest`
  inflated the layouts without filling in any text, so it was measuring empty views; it still caught
  Editorial, but it would have passed Focus and Scoreboard — the two that reach the owner's own
  screen. It now fills in real content, including `Quotes.longest()`. This file's warning about
  diagnostics that fail silently applies to the tests as much as to the app.

### Swept in the nineteenth "bug hunt" (30 Jul 2026) — this morning's own change, and the report queue

Two targets: sweep 10's method (**audit the day's own changes**) pointed at the typed gate's move,
made hours earlier; and this file's own standing candidate, the coach's persistence and
`BugReportQueue`. Both findings are of the same family — **a safety mechanism whose two halves
disagree** — and neither is on the blocking path, which is worth saying plainly rather than
dressing up.

1. **A confirm action that outlived the state it writes — 1 bug, mine, from this morning.** Moving
   the typed gate out of `ProfileScreen` and into `AppRoot` (so it gets the whole window; see the
   layout rule above) meant the gate's confirm action became a lambda stored in AppRoot's state.
   Every other thing that writes `adminOn` is a lambda built during composition, so it always holds
   the current state object. This one does not — and `adminOn` was `remember(resumeTick)`, which
   builds a **new** `MutableState` on every resume.
   - So: open the gate, leave the app and come back while typing — three minutes is long enough to
     take a call — and the confirm lambda is holding the pre-resume state. `disableDeviceAdmin`
     still runs, the protection really is off, and the row goes on saying *"On. AppBlocker can't be
     uninstalled until you turn this off"*. It self-heals on the next resume, so it is the quiet
     kind: **a protection reporting itself as on while doing nothing**, which is the shape sweeps 2,
     3, 13 and 15 each found somewhere else.
   - `guardRequest` is the same, one row down: the two-hour wait would start on disk and not appear
     on the row, so the countdown looks like it never began.
   - Fixed by keeping **one** state for the life of the screen and refreshing its *value* on resume
     (`remember { }` + `LaunchedEffect(resumeTick)`) instead of rebuilding the state itself. Same
     freshness, stable target.
   - **The generalisable rule, and it is new to this file:** `remember(key)` is not just a cache
     hint, it is an *object identity* that changes when the key does. The moment anything outside
     the composition holds a reference to that state — a callback handed upwards, a lambda parked in
     someone else's `remember` — the key becomes a way to silently strand the writer. Grep for
     state written by a lambda that escapes its composition; there are exactly two in this app and
     both were created this morning.

2. **The daily report cap counted the wrong side of the queue — 1 bug.** `MAX_PER_DAY = 12` is
   described in its own KDoc as "a hard stop on issues opened per day, whatever goes wrong… the
   backstop that cannot be reasoned around". `enqueue` checks it; only `markSent` increments it —
   and nothing is sent until the next app open. A bad day therefore queues report after report
   against a counter still reading **zero spent**, and the next `flush` posts the lot in one pass.
   The real ceiling was `MAX_PENDING` (20), not 12.
   - Fixed in `BugReportSender.flush`, which now re-checks `remainingToday` before each post and
     stops when it is spent; what does not go out stays queued for tomorrow, which is the cost the
     KDoc already describes. No test — the queue needs a `Context`, the same reason its per-day cap
     has never had one.
   - Worth naming as a shape: **a limit is only as good as the event it counts.** This one counted
     sends while being enforced at queue time, and those two moments are decoupled *precisely* when
     it matters, because trouble correlates with being offline — which is the queue's whole reason
     for existing.

**Considered and deliberately left** (so the next sweep doesn't re-litigate them):

- `BugReportQueue.markSent` trims the sent-key memory with `keys.toList().takeLast(200)`, but the
  keys come from a `getStringSet` — a `HashSet`, with no ordering and no timestamp in the entries —
  so "the most recent 200" is arbitrary rather than recent. The newly added key does survive (it is
  appended last), so the immediate guarantee holds; what can be evicted is an *old but still
  recurring* bug's key, costing one duplicate issue. Reaching 200 distinct keys needs months at 12
  a day with dedup working. Giving it a real ordering means stamping the entries, i.e. a stored
  format change, for a memory whose worst failure is one extra issue in a private tracker. Not
  worth it — but note the sibling got this right: the advice ledger is also a `StringSet` and
  recovers its order by sorting on the day stamp it stores (sweep 10).
- `CoachProfile.merge` is a read-modify-write over a read that returns `emptyMap()` on failure, so a
  parse failure would not merely fail open — it would **persist** the empty map and erase everything
  the coach has learned. Invariant 10's write-back variant, and the nastier one. Left because it is
  not reachable in practice: the file is written only from a `Map<String, String>` and
  SharedPreferences replaces its XML atomically with a backup file, so there is no partial-write
  path to corrupt it. Worth revisiting the day anything else writes that key.

**Verified clean, so a later sweep can skip them:**

- Profile's off-switch-guard block is the sibling of the `KeywordsScreen` phase bug (sweep 13,
  finding 3) and already has the right shape: `guardPhase` is derived on every recomposition from
  `OffSwitchGuard.phase`, the tested state machine, and the one-second ticker only drives the
  countdown's redraw. No phase decision depends on the ticker having run, so backgrounding cannot
  strand it.
- `ProfileScreen.onRequestGate` defaults to a no-op, so a wiring mistake in `MainScaffold` would
  make the row silently do nothing rather than turn the protection off — the safe direction, and
  checked rather than assumed (the wiring is present).
- `MoodStore`, the advice ledger and `BugReportQueue.encode`/`decode` all round-trip their fields;
  the day-stamp arithmetic goes through `dayGap`/`stampDaysAgo` per the sweep-1 lesson.

### Swept in the eighteenth "bug hunt" (29 Jul 2026) — the auto-updater, hours old

Method: sweep 10's — **audit the day's own changes** — pointed at the silent self-updater, written
today and never run on a phone. It is the highest-risk new code in the app: it replaces the
running APK without anyone watching, and every one of its failure modes is invisible by
construction. Four findings, all mine, all from this morning.

The primitive that produced two of them: **a write that has to outlive the process that makes it.**

1. **`apply()` on the one flag written to survive a process kill — the worst of the four.**
   `SilentInstaller` sets `autoInstalled = true` immediately before committing the install, with a
   comment explaining that anything written *after* the commit would never be written at all,
   because the process is killed the moment the replacement lands. It then wrote the flag with
   `SharedPreferences.apply()` — which returns immediately and flushes to disk on a background
   thread. A kill is not an orderly exit, so the flush is simply dropped. The new version then
   reads "nobody marked this as automatic", arms the after-update pause, and switches **all
   blocking off** — silently, on a phone whose owner never asked for an update and has no reason
   to open the app and find out. The comment named the hazard correctly and the code did not
   defend against it. Now `commit()`.
   - Generalises: **"written before the kill" is a claim about durability, and `apply()` does not
     provide it.** Every other prefs write in this app is fine as `apply()` — including
     `UpdatePause`'s, whose ordering argument survives losing *both* writes because the work is
     re-runnable. This one is the single write whose loss flips the outcome.

2. **A race that clears the same flag before it is read.** `InstallResultReceiver` cleared
   `autoInstalled` on *every* status, including `STATUS_SUCCESS`. But success is delivered to the
   **new** process, and `ACTION_MY_PACKAGE_REPLACED` — which is what makes `UpdatePause` read the
   flag — arrives around the same moment with no ordering between them. Lose the race and the flag
   is cleared before it is read: same outcome as finding 1, by a different route. Success now
   returns without touching it; `UpdatePause` consumes it, being the only place that knows the
   read happened.
   - Two independent paths to one silent failure, in ~120 lines written in one sitting. That is
     the profile of the area, not bad luck: the correct behaviour here is *nothing visible
     happening*, so both bugs look exactly like success.

3. **`PackageInstaller` sessions leaked on the failure path.** `createSession` succeeded and a
   later step (staging space, an unreadable APK) threw; nothing abandoned the session. Sessions
   persist and an app may hold only so many, so a persistent failure would fill the cap over
   successive releases until `createSession` itself threw — auto-update stopping for good, with
   nothing to see. Now abandoned in the catch.

4. **Two downloaders, one fixed path.** `Updater.download` has always written `update.apk`, which
   was safe while the only caller was the owner tapping Update. `AutoUpdateWorker` made it two:
   the six-hourly check can be streaming into that file at the moment he taps Update, and the two
   writers interleave into a file that is neither release. Sweep 12's magic-byte check does not
   catch it — the first four bytes are still a ZIP header — so the corruption would reach the
   installer. A `Mutex` around the download serialises them; the second caller rewrites from the
   start, which is right for both.
   - Worth naming: **adding a second caller to a single-caller resource is a change to that
     resource**, even when its own code is untouched. Sweep 12 enumerated "every write to a fixed
     path" and found this one correct — it was, until today.

**`BlockOverlay` — swept, and the standing candidate is confirmed harmless.** This file has listed
"the rest of `BlockOverlay`" as the best remaining candidate since sweep 13. `show()` does set
`counterKey` and `isAppBlock` before the `addView` that can throw, so a failed show leaves both set
with nothing on screen. All eleven readers were traced: nine pair the flag with `isShowing`, and
the two that do not (the Strict guard's 1500 ms safety net, and the `isAppBlock && !shouldBlock`
teardown) both end in `overlay.remove()`, which is a no-op when no view is attached. It is still
two sources of truth with a window between them; it is not reachable as a bug today, and it is no
longer the best candidate. **One latent trap found instead, not a bug:** `onClose` is a `show()`
parameter but is only ever wired at *inflation*, and the view outlives many blocks — so a caller
passing a per-block closure would silently keep the first one forever. Both call sites pass
`::onCoverDismissed`, so nothing is wrong now; the parameter simply promises more than it delivers.

### Swept in the seventeenth "bug hunt" (29 Jul 2026) — every hand-written serializer

Prompted by the bug found the same day in `BugReportQueue`, whose encoder listed eight fields
while the report had ten, so `context` and `recentBlocks` were dropped on the way to disk and
**every report ever sent arrived without them**. That suggested a kind to enumerate:

```
grep -rln "fun encode|private fun decode|joinToString(\"|\")|split('|')" data/
```

Four serializers, checked field-by-field against their data classes. One more miss:

- **`GuardedDeadline` has six fields and `encode` wrote five** — `note` (the *word that caused a
  keyword lockout*) was dropped, so it survived only in memory and every restore — every reboot,
  app update and OEM kill-and-revive — turned "“casino” was found here" into the generic "A blocked
  word was found here".

  **This one was deliberate, and the tests said so.** `the word is deliberately not persisted`
  asserted the omission, with the reason: a user keyword can contain the format's `'|'` separator,
  and a note in the middle of a pipe-delimited record corrupts every field after it — including the
  numbers the lockout itself is read from. I changed it before reading them, and the build caught
  me. The change stands because the *reason* is now answered rather than ignored: the note goes
  **last** and decode rejoins everything past the sixth field, so a separator inside it lands
  harmlessly in the note's own text. The two tests were rewritten to assert that, rather than
  deleted.

  **Lesson, and it is the second time today**: a test that asserts an absence is documenting a
  decision. Read the tests for the thing you are about to "fix" — earlier the same day I claimed a
  second door to the uninstall switch existed without reading the `if` around it. Both were
  assertions about the codebase made without checking, and both cost a round trip.
- `BlockArrangement` (5 fields), `Goals` (6), `BlockLog` — all complete, and `BlockArrangement`
  notably handles fields added later with `getOrElse` rather than positional indexing.

**The shape to remember: a field added to a data class and not to its serializer.** It cannot be
seen in memory — the object is complete right up until it is stored — and it produces a silent
partial loss rather than a crash. Both instances found today were fields added *after* the
serializer was written, by someone (me) who did not think of it as a schema. Every one of these
pairs now has a round-trip test, which is the only thing that catches it.

### Swept in the sixteenth "bug hunt" (29 Jul 2026) — the PIN, boot recovery

**The PIN was asked once per task and never again.** `LockGate` held `unlocked` in a
`rememberSaveable`, which survives backgrounding *and* process-death restore — so on a phone where
AppBlocker sits in recents, the lock opened once and stayed open for days. Its own description says
"lock your settings so blocks can't be removed on a whim", and the whim arrives hours later, by
which point the gate was already open. Now re-locks after `PinStore.RELOCK_AFTER_MS` away.

The interesting part is the tension, which is why the rule is a tested function rather than a
constant: **this app sends the user out to system screens constantly** — accessibility, device
admin, battery, app-info — and re-locking on every return would make setup miserable and teach him
to switch the PIN off. Two minutes covers a trip to Settings; it does not cover picking the phone
up again in the evening. `ON_START`, not `ON_RESUME`, so a permission dialog over the app doesn't
count as leaving. A negative elapsed (restore across a reboot, monotonic clock restarted) re-locks:
asking for a PIN that wasn't needed costs seconds, skipping one that was costs what it protects.

Swept and found sound: `BootReceiver` handles BOOT_COMPLETED and MY_PACKAGE_REPLACED and re-arms
both the watchdog schedule and an immediate check; `ProtectionScheduler.ensureScheduled` is called
from `MainActivity.onCreate` as well as boot, so the periodic check is re-armed on every app open
and `KEEP` leaves a running cycle alone.

Not fixed, deliberately, and worth a decision rather than a patch: **the Quick Settings tile is a
PIN-free, guard-free pause.** `QuickBlockTileService.onClick` flips `quickBlockPaused` in one tap
from the shade, refusing only during a Strict session — no PIN (it never opens the app), no
off-switch guard, no wait. Functionally it is the same door as the off-switch that started this
whole line of work, and cheaper: one tap instead of a walk through Settings. It only matters if
the tile has actually been added to the shade, which is a manual step, so the owner was asked
before anything is changed — the fix is either to gate it or to drop the tile, and that is his
call.

### Swept in the fifteenth "bug hunt" (29 Jul 2026) — schedules, and new-app auto-blocking

Both areas were on the "never swept" list; the owner picked them. Four findings, and the two that
matter are the same shape: **a protection that reports itself as on while doing nothing.**

1. **A TIME schedule can be saved in a state where it can never fire.** The day chips are free
   toggles, so `daysMask` reaches 0; and the window is half-open, so `start == end` contains no
   minute. Either one saves without complaint and sits in the list looking enabled. Save now
   refuses both, and the editor says which. `timeScheduleCanFire` is pure and tested. Deliberately
   does *not* reinterpret `09:00–09:00` as "all day" — guessing intent is a different way to be
   wrong, and the editor suggests `00:00–23:59` instead.

2. **New-app auto-blocking rides on one broadcast with no retry.** `PACKAGE_ADDED` is not
   delivered to an app in the **stopped** state — what a force stop produces, and v1.109
   deliberately stopped guarding Force stop. Also lost if the DB write fails or the process can't
   start. `NewAppWatcher.catchUp` reconciles installed apps against a stored baseline on every
   service start; the receiver stays the fast path.

   **The interesting part is the failure direction.** A wrong baseline blocks every app on the
   phone at once — far worse than the hole. So `newlyInstalled(baseline, current)` returns nothing
   when the baseline is **null** (never looked): first run teaches, second enforces. And the
   baseline is refreshed even while the setting is OFF, or switching it on after a year would treat
   a year of installs as new. Both properties have tests, and the null case is the first one.

3. An exception in the receiver's coroutine had no handler above it — a bare `CoroutineScope`, so
   a database hiccup crashed the process in the background, minutes after an install, with nothing
   connecting the two. Every other background path in this app is wrapped; this one was missed.

4. The receiver upserted a **fresh** `AppRule`, so reinstalling an app silently reset the mode and
   daily limit the owner had chosen. `AppRuleDao` gains a single-row `get` so both paths keep an
   existing rule.

Worth noting for the next sweep: findings 1 and 2 were both reachable from the *editor and the
manifest*, not from the watcher — the file that has absorbed almost every sweep so far. The
watcher is well-trodden ground now; the untested edges are increasingly elsewhere.

### Swept in the fourteenth "bug hunt" (29 Jul 2026) — two sources for one number

Reported, not audited: **more screen time than the day so far could hold**, while the hour-by-hour
chart beside it looked right. That pairing is the whole diagnosis, and it is the recurring shape in
a new place — **two sources of truth for one quantity**:

| Figure | Built from |
|---|---|
| Day chart (correct) | `queryEvents(dayStart, now)` — the event stream, scoped to today |
| Headline total (inflated) | `queryUsageStats(INTERVAL_DAILY, …)` — Android's pre-aggregated buckets |

`queryUsageStats` returns whole buckets that merely **overlap** the requested range, each carrying
its full period's total, so "midnight → now" can include time from before midnight. It cannot
express a partial day. This file's own `totalMinutesInRange` KDoc already said as much — written
for the coach's yesterday comparison, while the headline number stayed on buckets.

The reach is the part worth remembering: the same figure decided whether a **screen-time goal** was
blown, was the "screen time so far today" line the **coach** reasoned from, and — through the range
variant — fed `ProtectionWatchdog`'s STALLED threshold, where inflation raises a false "blocking has
stopped" alert. A wrong number on a stats screen is cosmetic; the same number wired into four
decisions is not.

Second defect found alongside: three separate copies of the same event walk had drifted — two
summed overlapping app intervals while `sessionStatsToday` merged them. So an hour of the chart
could hold more than sixty minutes. There is now one walk (`walkForeground`) and one merge
(`mergeIntervals`, lifted out of the copy that was right), and the merge is unit-tested — the first
test coverage this file has had beyond `addInterval`.

**The follow-on sweep, which is the part worth copying.** Having moved the *headline* onto events,
the first question asked was "what else reads the broken source?" — and the answer was every
per-app figure on the same screen, including `usedMinutesToday`, **which is what a daily limit is
compared against**. On buckets, yesterday's time could sit in today's per-app figure, so an app
could be blocked in the morning against a limit the owner had not spent. Over-blocking, on the
blocking path, reached by fixing something else. (And the monotonic guard added earlier that day —
"a lower reading is a failed read" — would then have pinned the inflated figure for the rest of the
day: a safeguard is only as good as the number it protects.)

Generalises to: **fixing one consumer of a bad source is half a fix.** The half-done state is worse
than the original, because the corrected number and the uncorrected one sit next to each other and
neither is obviously the liar. Finish by grepping the source, not the symptom.

Recorded so nobody "fixes" it: per-app minutes can now sum to MORE than screen time. Two apps
overlapping for a minute is one minute of phone use and a minute for each app — different
questions. There is a test saying so.

Left alone deliberately: the 30-day history and week-over-week trends still come from bucket
queries. Events do not reach back that far, and a bucket covering a *whole* day is roughly what the
bucket holds anyway — the error is in partial days, which means today, and today now comes from
events even inside that chart.

### Strict Mode's broad rule is gone, and a fix that reached one call site (v1.110)

**The broad rule.** `handleSettingsGuard` ran two rules: the narrow three-screen one v1.109
settled on, and — during Strict — `byClass || guardScreenIsDangerous()`, where the *kind* of page
was enough. Between `STRICT_GUARD_HINTS` (`accessibilit`, `installedappdetails`,
`appinfodashboard`) and `GUARD_TEXT_MARKERS` (which held `accessibilit`, `uninstall`, `force stop`
alongside the device-admin words), that bounced the entire Accessibility section and every app's
App-info page. It was reported as Strict blocking the whole of Settings.

The comment defending it said over-blocking is affordable in Strict because a session is opt-in and
ends by itself. That is wrong in the way this file keeps finding: **Strict is the mode someone runs
when they most need the phone to still work**, so it is the worst place to be careless, not the
safest. Both modes now run the same three-screen rule. What Strict keeps is *unconditionality* — it
bounces regardless of `OffSwitchGuard.armed`, so neither the guard switch being off nor an open
unlock window stands it down — not a wider net.

Both constants are **deleted**, per the v1.106 lesson. The one case they genuinely covered that the
narrow rule did not is a device-admin screen with a generic MIUI class name; that is now
`AdminScreens.MARKERS` — device-admin wording only, out in `data/` where it can be tested, and its
test asserts what it must **not** match (the accessibility list, an App-info page), because that is
the property that was lost rather than the one that was missing.

`guardScreenText()` is now read once per decision and threaded through the three checks, which used
to walk the node tree up to three times for one event, at a budget of 800 nodes.

**The fix that reached one call site.** `StrictModeScreen.ensureDeviceAdmin` was its own copy of the
ADD_DEVICE_ADMIN launch and never learnt what `toggleDeviceAdmin` learnt in v1.108: to stamp
`AdminPrompt.requested()`. So starting a Strict session could not switch uninstall protection on —
the v1.107 bug, alive on a second path for two releases, invisible because the first path worked.
It now delegates, and `toggleDeviceAdmin` is split into `enableDeviceAdmin` / `disableDeviceAdmin`
so no caller can reach the dangerous direction by passing a state it didn't check.

Worth generalising: **a duplicated call site is a place a fix does not reach.** When a bug is fixed
by teaching one function something, grep for other launchers of the same intent/screen before
closing it — the copy will not fail loudly, it will just still be broken.

### The reporter answered the standing question with "no" (v1.110)

The first real bug report the owner sent arrived carrying version, SDK and device — and **nothing
else**. No settings context, no block log. The two things built specifically to diagnose the
flashing were both absent, and the report looked exactly like a healthy quiet one.

`BugReportSender.appContext` was a single `runCatching` around a ten-call `mapOf(...)`, defaulting
to `emptyMap()`. **One throw among ten reads emptied all ten, silently.** That is the pattern
three sections down — *"if this itself broke, would anyone ever know?"* — reproduced inside the
tool built to answer it, which is the funniest and worst possible place for it.

Fixed by reading each field under its own `runCatching` and emitting `fieldErrors=n` when any
failed, and by making `BugReport.body()` always print the Recent-blocks section with an explicit
`(none recorded …)` marker. **A missing section and an empty section render identically in a
GitHub issue and mean opposite things** — "no cover appeared" versus "the log is broken" — and
that ambiguity cost a whole round trip while the flashing went undiagnosed.

Generalises to: *any* aggregate built from N independent reads on an error path should degrade to
N−1 fields, never to zero, and should say how many it lost. And a diagnostic that can render
"nothing" must distinguish the two nothings.

Still open after this: **the flashing itself.** Six guesses at the guard each broke something the
owner needed; no seventh guess is in v1.110 on purpose. The block log is the instrument, and this
release is what makes it arrive. Note the owner changed phones — Xiaomi 25080RABDG on **SDK 36**,
where the earlier reports were 2312DRA50G on SDK 35 — so a new OEM build is itself a live
candidate and the log lines should be read against that.

### A pattern worth generalising from the second sweep

Both watchdog bugs were the same shape: **a safety mechanism that can fail silently, or take down
what it protects.** When auditing, ask of anything defensive — the watchdog, `guarded`,
`ServiceHealth`, the update pause — *"if this itself broke, would anyone ever know?"* That question
found more than reading the blocking logic did.

### Lesson from the first sweep

`GuardedDeadline.remaining()` (then named `KeywordLockout`) read the clocks internally, so CI failed
on a test that *could not*
pass: unit tests run with `isReturnDefaultValues = true`, so `SystemClock.elapsedRealtime()`
returns 0 while `System.currentTimeMillis()` is real — every lockout looks post-reboot and the
monotonic branch is unreachable. `SessionClock` has a `...At(now)` seam for exactly this. **Any
new time-dependent logic needs that seam or it cannot be tested here.**

## Standing guidance

- **Batch findings into one release.** Five releases in one day (v1.94→v1.98) was too many, and
  came from shipping each fix the moment it was ready. Audit, collect, then release once.
- **Extract before fixing, when logic has broken twice.** `CoverGate` came out of the
  double-block work and made its rules testable; `GuardedDeadline` came out of the same clock
  bypass appearing twice. Do the same for the next repeat offender — the natural candidate is
  "given an event and what's on screen, should the cover change?", which is decidable from plain
  values and would lock in invariants 1–4.
- **Grep for the primitive, not the feature.** All three clock findings were local
  re-implementations of something `SessionClock` already did safely, so no search for the *concept*
  found them. A search for the raw ingredient (`System.currentTimeMillis()` against a stored
  number) found the third one immediately — **this is the highest-yield move in the file so far.**
  Generalise it: pick a primitive the code gets wrong somewhere, and grep every use of it.
- **When one instance is found, enumerate all of them before fixing.** Sweep 1 fixed the keyword
  lockout alone; sweep 4 then found the adult gate, and sweep 5 found six more. Three releases for
  one mistake. Had the first sweep grepped the primitive, all eight would have gone out together.
- The owner is non-technical: don't ask him which code to change. Ask only about behaviour
  he can judge (e.g. "should two opens ten seconds apart count once or twice?").
