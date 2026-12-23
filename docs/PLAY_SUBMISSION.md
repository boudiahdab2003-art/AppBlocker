# Play Console paperwork — drafts to review

> **What this is.** The Google Play Console asks a series of written questions before it
> will list an app. None of it is code, all of it is drafted here so it is ready the day
> the developer account exists.
>
> **Read it before you paste it.** Every answer below is a claim *you* are making to
> Google about your own app. They are all true of the current build as far as I can
> verify from the source, and each one says where I checked — but you are the one who
> signs them, so read them as statements you'd be comfortable defending.
>
> **Nothing here can be submitted yet.** It needs the Play developer account from
> Phase 4.1 of `PLAY_VERSION_PLAN.md` ($25, one-off, plus ID verification).
>
> Related: `docs/privacy-policy.md` (the hosted document these answers point at) and
> `docs/PLAY_VERSION_PLAN.md` (the whole plan).

---

## 1. Accessibility permissions declaration

This is the make-or-break one. Google restricts `AccessibilityService` because it was
built for users with disabilities, and they ask every app that uses it to justify
itself. Blockers live in a grey zone: some are on Play, some get rejected.

**Console question: "What is your app's core functionality?"**

> AppBlocker is a self-control and digital-wellbeing tool. Its core function is to help
> a person stop themselves opening apps and websites they have chosen to block —
> app blocking, scheduled blocking, screen-time limits and keyword/site filtering,
> with optional self-imposed restrictions (a PIN, a strict-mode timer) that make it
> deliberately hard to undo a decision in a weak moment.

**Console question: "Which permissions does your app use, and why is each necessary?"**

> AppBlocker uses `AccessibilityService` because it is the only API Android offers that
> can tell an app which app is currently in the foreground, and read the text on screen
> and a browser's address bar, at the moment they change. Both are required for the app's
> core function and neither can be achieved another way:
>
> 1. **Foreground app detection.** To cover a blocked app with a blocking screen, the app
>    must know the instant that app comes to the foreground. `UsageStatsManager` reports
>    usage after the fact and at coarse granularity, which is too late to block anything.
>    We use `TYPE_WINDOW_STATE_CHANGED` to react immediately.
> 2. **Site and keyword blocking.** To block a website or a word the user has chosen, the
>    app reads a browser's URL bar and the visible text, in browsers and in other apps, and
>    compares them against the user's own blocklist and the built-in adult filter. The user
>    can limit the word check to browsers, or leave single apps out of it; the phone app,
>    the home screen and Android's Settings are always left out. Android provides no other
>    way for a third-party app to see what a screen is displaying.
>
> The service reads content only for these comparisons. Screen content is never stored,
> never written to disk, never logged, and never transmitted. What is kept, on the device
> only, is the name of a website (the last one checked, and those an adult word was found
> on) and for a short while a hash of each blocked word that was caught. There is no
> account and no analytics in the app. Nothing read from the screen leaves the device.

**Console question: "Is the accessibility use disclosed to users?"**

> Yes. Before the app sends a user to Android's Accessibility settings, it shows a
> full-screen disclosure ("How blocking works") that must be explicitly accepted. It is
> shown at every point in the app that can lead to the Accessibility settings page. The
> user can decline; the rest of the app continues to work and blocking simply does not
> run. The same explanation is also in the service's own `android:description`, which
> Android displays on the system Accessibility page, and in the privacy policy.
>
> *(Source: `ui/AccessibilityDisclosureScreen.kt`, which names all four entry points;
> `gatedFix` in `ui/Permissions.kt`; `res/values/strings.xml`'s
> `accessibility_description`.)*

**Exact in-app disclosure wording**, so the Console answer and the app agree — copy it
from `ui/AccessibilityDisclosureScreen.kt` if it is ever edited:

> **What AppBlocker can see.** Blocking only works if the app can tell what's on your
> screen. Here is exactly what that means, before you're asked to allow it.
>
> *What it reads:* Which app is in front — so the moment you open something you've
> blocked, the block screen can cover it. The text on the screen, and the address in a
> browser — so a blocked word or website can be caught in other apps too, not only in a
> browser.
>
> *What never happens:* It never leaves your phone — every check happens on this device,
> the text on your screen is never stored and never sent anywhere. There's no account. The
> AI Coach never sees your screen. It's only used for blocking — no ads, no analytics, no
> tracking.

**Also needed:** the app must declare `isAccessibilityTool="true"` in
`res/xml/accessibility_service_config.xml` **only if** it genuinely serves users with
disabilities. **It does not**, so that flag must stay off and the justification above is
what carries the submission. Claiming otherwise would be the single fastest way to get
the account in trouble.

---

## 2. Data Safety form

Play's questionnaire about what the app collects and shares. Checked against the code on
23 Dec 2026: **the AI Coach is part of both builds** (it runs through our relay, no key needed).
From 1.213 the set-up asks before it sends anything and Profile switches it off again, so all of it
is optional, but the answer to the first question is still Yes, not No.

| Question | Answer | Why |
| --- | --- | --- |
| Does your app collect or share any of the required user data types? | **Yes** | Only because of the AI Coach, below. The blocking itself transmits nothing. |
| Is all user data encrypted in transit? | **Yes** | The relay and Gemini are both reached over HTTPS. |
| Do you provide a way for users to request data deletion? | **Yes** | Uninstalling removes everything on the phone, "Forget everything" erases the coach's memory, and switching the coach off offers to delete the chat too. The relay stores nothing. Stated in the privacy policy. |
| Location | Not collected | Location schedules are **excluded from the Play build** (`Dist.LOCATION_SCHEDULES = false`) and location is never transmitted in any build. |
| Personal info (name) | **Collected, optional** | The display name, if one was given, is sent with the coach's requests so it can greet the user. |
| App activity / screen content | Not collected | Read transiently for blocking comparisons, never stored or sent. |
| Financial info, contacts, messages, photos, files, calendar | Not collected | The app does not access them. |
| Health | **Decide before submitting** | The coach is told the mood check-ins with their notes and the recovery counter. Read Play's definition of health data against that. |
| Crash logs / diagnostics | **See note** | The in-app "Report a problem" sends a report only when the user writes one and presses Send. |

**Two things to declare honestly rather than round down to "nothing":**

1. **Bug reports.** When a user chooses to send one, the app transmits the report text
   they typed plus app version, Android version, phone model and a summary of their
   settings. It is built from a named allow-list and deliberately never includes blocked
   words, sites or app names (`data/BugReport.kt`, and `BugReportTest.kt` asserts it).
   Declare as: *Diagnostics — collected, not shared, optional, user-initiated.*
   **Decide before submitting** whether the Play build ships with reporting enabled at
   all; it is off unless `REPORT_URL` is set at build time.
2. **The AI Coach.** Optional: the set-up says what it is told and asks, nothing is sent before
   that answer, and Profile ▸ Protection switches it off or on at any time (from 1.213). While it
   is on it is used when the Insights or Blocking tab opens and when the user writes to it. It sends the user's name, screen-time
   totals, app names with usage minutes, the blocking setup, goals, mood check-ins, the
   clean counter, remembered personal facts and chat messages through our relay to Google's
   Gemini API, and once the names of all installed apps, to sort them into groups. It never receives screen content, browsing pages, the blocked words, the
   journal, the PIN or location. Declare as: *App activity (installed apps included), personal info and
   user-generated content — collected, optional, processed by a service provider (Google).*
   **Decide before submitting** whether the Play build includes the coach at all.

---

## 3. Content rating questionnaire

Answer honestly; the app is a tool that *blocks* adult content and never displays any.

| Topic | Answer |
| --- | --- |
| Violence, sexual content, nudity, profanity | **No** — the app displays none. |
| Does the app contain references to drugs, alcohol or tobacco? | **No.** |
| Gambling | **No.** |
| Does the app share the user's location with other users? | **No.** |
| Does the app allow users to interact or communicate? | **No** — there is no social feature and no user-to-user contact. |
| Does the app contain user-generated content? | **No** in the shared sense; the user's own blocklist and coach chat are private to their device. |
| Does the app let users purchase digital goods? | **Not yet** — answer changes if/when Play Billing is added (Phase 3). |
| Adult themes | The app's *description* references blocking pornography, and the built-in word pack contains explicit terms **that are never displayed to the user** — they are matched against, not shown. Mention this in the free-text box rather than hiding it; a reviewer who finds it unmentioned will assume the worst. |

Expected outcome: a low rating (Everyone / PEGI 3–7), possibly Teen depending on how the
adult-content-blocking description is read.

---

## 4. Before any of this is submitted

- [ ] Developer account created and ID-verified (`PLAY_VERSION_PLAN.md` Phase 4.1).
- [x] **The privacy policy is reachable** at
      <https://boudiahdab2003-art.github.io/AppBlocker/privacy-policy> (opened on
      23 Dec 2026). The README and the in-app link both point there. It is published from
      `master`, folder `/docs`, so an edit is public as soon as it is merged. Google will
      not accept a listing whose policy link 404s: open it once more before submitting.
- [ ] Decide whether the Play build keeps **device-admin "Prevent uninstall"**. Google
      restricts device-admin heavily and it is a plausible rejection cause;
      `PLAY_VERSION_PLAN.md` 2.3 leans towards removing it from the Play build, where
      the PIN and Strict Mode still provide real protection.
- [ ] Decide the two "decide before submitting" questions above (bug reporting, AI Coach).
- [ ] Build an **App Bundle** rather than an APK (Play's required upload format).
