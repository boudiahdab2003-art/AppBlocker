# AppBlocker Privacy Policy

**Last updated: December 23, 2026**

AppBlocker is a screen-time and app-blocking app. It is built around one principle: **your data belongs on your device.**

## What AppBlocker stores — and where

Everything AppBlocker needs to work is stored **only on your phone**:

- Your blocked apps, schedules, keywords and settings (local database and app preferences)
- Your screen-time statistics (read from Android's built-in usage-stats system)
- The display name you choose (optional — the app asks once during setup and you can skip it or clear it later; it is used to greet you, in the app and by the AI Coach)
- Your goals, your mood check-ins, your coach chat history and the personal facts the coach remembers
- Your PIN (stored as a one-way hash, never as plain text)
- Your recovery counter and your journal entries — see the section below

AppBlocker has **no accounts, no sign-up, no sign-in, no analytics, no ads, and no tracking**. There is no user account of any kind. Two things can leave your phone:

- what the **AI Coach** is told, while it is switched on. Our relay server passes it on to Google and stores nothing. See [The AI Coach](#the-ai-coach) below.
- in the direct-download build, **short reports** about how the blocker is running, **only if you say yes**. See [Reports to the developer](#reports-to-the-developer-direct-download-build-only) below.

Uninstalling the app permanently deletes all of this data from your phone. Reports you agreed to send are kept on the developer's private issue tracker; to have them removed, write to the address at the end of this policy.

## Your counter and your journal

AppBlocker can count how long it has been since your last relapse, and it holds a journal with one entry per calendar day.

This is the most personal information the app will ever contain, and it is treated accordingly:

- Both are stored **only on this phone**, in the app's own database and preferences.
- **The AI Coach never sees your journal.** Since version 1.197 — at the owner's request — the coach is told your counter: how many days clean, your longest streak, and the dates and times you recorded a relapse, so it can celebrate a streak and notice patterns. Nothing you write in the journal is ever sent.
- **They are never included in a bug report.** A report can only carry a fixed list of named settings values; there is no field in it that could hold your writing or your count.
- They are not in any report the direct-download build sends.
- Journal entries are **kept until you delete them**. Emptying an entry removes that day; uninstalling the app removes all of it. There is no copy anywhere else, and no way to recover one.
- If you set a PIN, both are behind it, because the PIN covers the whole app.

## Which version of AppBlocker you have

AppBlocker ships in two builds, and two sections below apply to only one of them:

- The **Google Play** build: updates arrive through the Play Store, and location-based schedules are not included.
- The **direct-download** build (from the project's GitHub releases): can update itself, and supports location-based schedules.

## The Accessibility service

To block apps, AppBlocker uses Android's Accessibility service to detect which app is on screen, and to check the text and the web address on screen against your blocked words and websites and the built-in adult filter. It does this in browsers **and in other apps**; phone calls and Android's own settings are left out of the word check. **All of this checking happens entirely on your device.** The text on your screen is never stored or sent anywhere, and it is never used for anything but blocking — no advertising, no analytics, no profiling.

Of what is on screen only this is kept, and only on your phone: the name of the last website AppBlocker looked at (Profile ▸ What the blocker sees shows it), the names of websites it caught an adult word on, so that it can learn to block them, and for a short while a scrambled code of each blocked word it caught, so that it can count them.

Before AppBlocker ever sends you to Android's Accessibility settings, it shows a full-screen explanation of exactly this and asks you to agree. You can decline and keep using the rest of the app; blocking simply will not run. Turning the service off in Android's settings stops all screen reading immediately.

## The AI Coach

**The coach is your choice.** When you set the app up, it tells you what the coach is told and asks whether you want it; nothing is sent to Google before you answer. You can switch it off or on at any time under Profile ▸ Protection. While it is off, the app sends nothing to Google: no tips, no chat, no suggestions, and no app names to be sorted. When you switch it off, you can have the chat and everything the coach remembers about you deleted from the phone at the same time.

While it is on, the AI Coach only sends anything when it is used — when you open the Insights tab, where its tips are, the Blocking tab, where it picks your suggestions (at most every couple of hours), or write to it — and once for each app on your phone, by name, so the app can be sorted into a group such as social media or games. Requests go through the developer's relay server, which adds the Gemini key and passes them to Google; the relay stores nothing. When the coach is used:

- The app sends **aggregate statistics** (screen-time totals, app names with usage minutes, blocked-attempt and unlock counts), your **blocking setup** (which protections are on, some of the apps on your list, and your schedules with their names and Wi-Fi networks; of your blocked words only how many there are), your **name** if you gave one, your **goals**, your **mood check-ins** with the notes you added, the **personal facts you've shared with the coach**, your **counter** (days clean, longest streak, relapse dates and times, and when you pressed "I have an urge"), and your **chat messages** to Google's Gemini API to generate tips and replies. Your journal is never sent.
- When you open the coach from a block screen, it is told what was blocked only as an app's name or a plain category ("a website") — never a blocked word or a web address.
- This data is processed by Google under the [Google API Terms of Service](https://developers.google.com/terms) and the [Gemini API terms](https://ai.google.dev/gemini-api/terms).
- The coach never receives your screen content, browsing pages, PIN, or precise location.
- You can see everything the coach remembers about you (person icon in the chat) and erase it at any time ("Forget everything"). Suggestions only ever cover apps for social media, video, games and browsing.
- The coach's buttons (lock an app, a daily limit, Strict Mode) only change blocking on your phone when you tap them, and only ever make it stronger.

## Update check (direct-download build only)

On launch, the direct-download build contacts GitHub to check whether a newer version exists. This request contains no personal data. **The Google Play build does not do this** — Play delivers its own updates.

## Reports to the developer (direct-download build only)

The direct-download build can send short reports that help fix problems: when blocking stops and comes back, a summary once a week, when something inside the app goes wrong, and a description of the phone and the app's setup once per version. **A new install asks first — "Send reports to the developer?" — and sends nothing until you say yes.** You can change the answer at any time in Profile ▸ Automatic reports. A report you write yourself in Profile ▸ Report a problem is sent when you press Send.

A report carries the app and Android versions, the phone model, your settings, and what the blocker knows about itself: whether it is running, when it last saw anything, how fast blocks appear, and every time blocking stopped and came back. **It never carries** your blocked words, the sites you visit, which apps are on your lists, anything on your screen, your location, or anything from Recovery. It does say which kind of rule put up a block screen, and for the few apps AppBlocker always blocks, such as Instagram, that is the app's name. Reports go to a private issue tracker that only the developer can read. **The Google Play build does not send reports.**

## Location (direct-download build only)

If you create a Location-based blocking schedule, the app uses your device's location **on-device** to decide when to block. Location is never transmitted anywhere. **The Google Play build does not include location schedules and does not request location permission.**

## Children

AppBlocker is not directed at children under 13.

## Changes

If this policy changes, the update will be published at this address and noted in the app's changelog.

## Contact

Questions or requests: **boudiahdab2003@gmail.com**
