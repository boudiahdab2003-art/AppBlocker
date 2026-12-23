# Play Console "Data safety" form — answers (for the play flavor)

Derived from the privacy policy (docs/privacy-policy.md). The play flavor has no updater and no
location permissions; the only network traffic is the AI Coach, which goes through our relay to
Google's Gemini. Checked against the code on 23 Dec 2026: the coach needs no key and has no switch.

## Does your app collect or share any of the required user data types?
**Yes** (only because of the AI Coach: it is used when the Insights or Blocking tab opens and in its chat).

## Data types

**App activity → App interactions (usage minutes per app, app names) and Installed apps (names)**
- Collected: Yes (sent to Google Gemini when the user uses the AI Coach; the names of all installed
  apps once, to sort them into groups)
- Shared: No (transmitted to a service provider — Google — at the user's request; not "shared" in Play's sense of third-party advertising/analytics)
- Processed ephemerally: Yes (used to generate the reply; our relay passes it on and stores nothing)
- Required or optional: **Required** as the app stands today, because there is no switch for the coach
- Purpose: App functionality (personalized coaching)

**Personal info → Name; Other info (goals, mood check-ins with notes, the clean counter, facts the user tells the coach)**
- Collected: Yes (sent with the coach's requests)
- Shared: No
- Optional: Yes (the user can leave the name, the moods and the counter empty)
- Purpose: App functionality

**Messages → Other in-app messages (the user's chat messages to the coach)**
- Collected: Yes (sent to Gemini to generate the reply)
- Shared: No
- Optional: Yes
- Purpose: App functionality

## NOT collected (answer No everywhere else)
Location (play build has no location permissions) · Web browsing history (screen text is checked
on-device and never stored/sent) · Contacts · Photos · Files · Audio · Financial info · Health ·
Identifiers (no accounts, no device IDs sent anywhere).

## Security practices
- Data encrypted in transit: **Yes** (HTTPS to our relay and to the Gemini API)
- Users can request data deletion: **Yes** — all data is on-device; deleting the app (or "Forget
  everything" in the coach) removes it. Contact: boudiahdab2003@gmail.com
- Nothing is kept by us: the relay stores nothing, and there are no analytics and no ads SDKs.

## Account creation
None.
