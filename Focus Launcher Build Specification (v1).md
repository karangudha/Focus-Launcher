# Focus Launcher: Build Specification (v1)

*For a coding agent (Claude Code, Codex, Antigravity). Structure and behavior only, no code. Version 1.0.*

## 0. How to use this document

You are building an Android app from this specification. Follow these rules:

1. Build only what is in **Section 2 (v1 scope)**. Do not add features from the "Out of scope" list.
2. Build in the **milestone order in Section 11**. Finish and test one milestone before starting the next.
3. Keep the **limiter logic pure** (no Android classes inside it), exactly as described in Section 8.
4. Do not add a library that is not listed in Section 4 without a one-line justification in the README.
5. Where this document says "assumption", implement it as stated and put the value in one named constant so it is easy to change.
6. Where Android behavior is uncertain (permissions, background limits), check the current Android documentation instead of guessing.

## 1. Product summary

Focus Launcher is an Android app that replaces the phone's home screen. Instead of a grid of icons, the home screen shows one suggested task to do now, the next tasks of the day, and a few chosen apps. Every other app is reachable through search. For apps the user marks as restricted (for example Instagram), the launcher gives a free daily allowance, then asks how long the user wants to use the app (5 or 15 minutes) and enforces a growing cooldown between sessions using a pop-over drawn on top of the app.

**Main goal:** reduce unplanned phone use and keep the user pointed at what they planned to do, without removing access to any app.

## 2. Scope

### In scope for v1

1. Custom launcher (the app can be set as the default home screen).
2. Home screen: clock, one "Do this now" card, a "Later today" list, and up to 4 chosen apps.
3. Task list: the user adds, edits, completes and deletes tasks by hand.
4. Rule-based "Do this now" suggestion (simple rules, Section 7).
5. App search and an all-apps list.
6. Restricted apps: the user chooses which apps are restricted and sets a free daily allowance for each (the settings screen added in this version).
7. App limiter: duration picker (5 or 15 minutes), session timer, growing cooldown, pop-over.
8. Shared session counter per restricted app, reset at local midnight.
9. First-run setup that explains and requests the needed permissions.
10. All data stored locally on the device.

### Out of scope for v1 (do not build)

- Energy-level modeling or prediction.
- Zone or content curation (study mode, success stories, recommendations of media).
- Any machine-learning or language model, on-device or remote.
- Usage history analysis and charts.
- Accounts, login, cloud sync, backend server, analytics, ads.
- Calendar, notification or other integrations.
- Widgets, icon packs, themes, wallpapers, gestures.
- iOS or any non-Android platform.
- A "for the day" duration option (it was removed on purpose).

## 3. Target platform

- Android only. Minimum supported version: Android 10 (API 29). Target the latest stable API level.
- Reference device for performance: 8 GB RAM, 64 GB storage. The app is lightweight and should use very little memory.
- Portrait orientation only.

## 4. Technology (recommended)

- **Language:** Kotlin.
- **UI:** Jetpack Compose with Material 3, dark theme first.
- **Architecture:** single module, MVVM, unidirectional data flow (screens observe state, send events).
- **Local database:** Room (SQLite).
- **Simple settings:** DataStore (preferences).
- **Background work:** accessibility service for foreground package detection, limiter lifecycle, and overlay management. No secondary foreground service and no speculative usage-access polling.
- **Dependency injection:** keep it manual or use Hilt. Choose one and use it consistently.
- **Tests:** JUnit for pure logic, Compose UI tests for the main screens.

A native Android stack is required because a launcher, an accessibility service and a draw-over-apps overlay cannot be built in cross-platform frameworks without native modules.

## 5. Screens

Seven screens. Names are fixed so the code and the test list use the same words.

### 5.1 Setup (first run only)

Purpose: get the app ready and request permissions with a clear reason for each.

Steps shown in order, each with a one-sentence reason and a button that opens the right system screen:

1. Set as default home app.
2. Allow "display over other apps" (needed for the pop-over).
3. Enable the accessibility service (needed to know which app is open).
4. Allow ignoring battery optimization (needed to keep the service alive).

Each step shows its status (done or not done). The user can continue to Home even if steps are missing, but Home shows a small banner "Limiter is off: finish setup" until steps 2 and 3 are done.

### 5.2 Home

Top to bottom:

- Clock and a greeting word for the time of day (morning, afternoon, evening, night).
- **Do this now card:** title of the suggested task, its duration, and a one-line reason (for example "Planned for now" or "Next on your list"). Buttons: **Start** and **Swap**. If there are no tasks: a message "Add a task to get a suggestion" with an **Add task** button.
- **Later today:** the next 3 tasks by planned time, each with its time and duration. Tapping the section opens the Task list.
- **Chosen apps:** up to 4 apps in a row. Fast-path loading: resolve and render only these 4 apps immediately (< 5ms) on Home launch, decoupled from the background preloading of the full app catalog. Long-press on the row opens the "Home apps" picker.
- **Search field** at the bottom. Tapping it opens App search.

Behavior:

- **Start** marks the task as in progress and shows a simple elapsed-time view on the card. A **Done** button completes it.
- **Swap** replaces the suggestion with the next best task by the rules in Section 7. If none exists, it shows a message.
- Back button on Home does nothing (it is the home screen).

### 5.3 Tasks

- List of today's tasks with checkboxes, sorted by planned time, with an **Add task** button.
- Add/edit form fields: title (required), planned start time (optional), duration in minutes (required, default 25).
- Swipe or a menu action to delete. Completed tasks stay visible until midnight, then are cleared from the "today" list but kept in the database.

### 5.4 App search

- Opens with the keyboard visible and a list of all launchable apps below, alphabetical.
- Typing filters the list by app name (case-insensitive, matches anywhere in the name).
- Tapping an app launches it, going through the limiter check (Section 8) if the app is restricted.
- Long-press on an app offers: **Add to home apps**, **Restrict this app** (opens 5.5 for that app).

### 5.5 Restricted apps (the screen where the user sets the time)

This is the settings screen for the limiter. It has two parts.

**List view**

- Title "Restricted apps".
- One row per restricted app: app icon, app name, and its free daily allowance (for example "30 min free per day"). Tapping a row opens the editor.
- **Add app** button: opens a searchable list of installed apps; picking one opens the editor.
- Empty state: "No restricted apps yet. Add one to start."

**Editor (for one app)**

- Shows the app name and icon.
- **Free daily allowance:** choose from presets (0, 15, 30, 45, 60 minutes) or enter a custom number from 0 to 180. Default 30. A value of 0 means the app always asks for a duration.
- Shows today's usage so far for this app (for example "Used today: 12 of 30 min").
- **Save** and **Remove restriction** buttons.
- **Immediate effect rule:** all changes (raising/lowering allowance or removing the restriction) take effect immediately upon saving.

Access: from Home via a small "Restricted apps" entry in an overflow menu, and from App search (long-press).

### 5.6 Duration picker (overlay)

Shown on top of the restricted app when its free allowance for today is used up and no cooldown is active.

- Text: the app name and "Your free time for today is used."
- Two buttons: **5 minutes** and **15 minutes**. Under each, a small line with the wait that will follow (for example "Then a 2 min wait").
- A third button: **Never mind, go back**, which returns to Home.
- The picker cannot be dismissed by tapping outside it. The system Back button behaves like **Never mind**.

### 5.7 Cooldown pop-over (overlay)

Shown on top of the restricted app whenever the user opens it during a cooldown, and also when a session ends while the app is open.

- Heading "\[App name\] is resting".
- A large countdown (minutes:seconds) to the end of the cooldown.
- Text: "Come back later."
- A small card with the current "Do this now" suggestion, so the user has something else to do.
- A line "Session N today" and a button **Back to home**.
- The user cannot use the app underneath while this is shown. The only action is **Back to home**.

### 5.8 Home apps picker (small)

A list of all apps with checkboxes. The user picks up to 4. Selected apps appear on Home. This can be a simple dialog or screen.

## 6. Data model

Store everything in Room unless noted. Times are stored as epoch milliseconds in UTC; "day" values are stored as a local date string in the form YYYY-MM-DD.

- **Task:** id, title, plannedStartMinutes (minutes after midnight, optional), durationMinutes, status (Pending, InProgress, Done), startedAt (optional), completedAt (optional), createdDay.
- **RestrictedApp:** packageName (primary key), allowanceMinutes, createdAt.
- **LimiterState** (one row per restricted app): packageName, day (local date of the counters), usedSecondsToday, sessionCount, phase (Free, InSession, Cooldown), sessionEndsAt (optional), sessionMinutes (5 or 15, optional), cooldownEndsAt (optional).
- **HomeApp:** packageName, position (0 to 3).
- **Settings (DataStore):** setupCompleted, maximum cooldown minutes (default 30).

Day rollover rule: LimiterState separates daily usage budget from active session lifecycle. Whenever LimiterState is read and its `day` is not today's local date, reset `usedSecondsToday` to 0 and `sessionCount` to 0. If an active session (`sessionEndsAt`) or cooldown (`cooldownEndsAt`) is in flight across midnight, allow it to run to natural UTC completion rather than abruptly resetting phase or clearing active timers. Do not use a scheduled job at midnight.

## 7. Suggestion rules ("Do this now")

No machine learning. Use deterministic rules in order:

1. Only consider tasks with status Pending, for today.
2. If any task has a planned start time within 15 minutes before to 30 minutes after now, pick the closest one ("Planned for now").
3. Otherwise, pick the next uncompleted task in the user's manual task list order ("Next on your list").
4. **Swap** cycles to the next pending task in the queue. If at the end of the list, wrap around to the first task.
5. The one-line reason is generated from the rule used ("Planned for now" or "Next on your list").

## 8. Limiter specification

### 8.1 Terms

- **Free allowance:** minutes per day an app can be used with no limiter, set per app.
- **Session:** one period of use chosen as 5 or 15 minutes, after the allowance is used up.
- **Cooldown:** the wait after a session during which the app cannot be used.
- **Session counter (N):** number of sessions the user has started today for that app. Shared by the 5- and 15-minute options. Per app, not global (assumption).

### 8.2 Cooldown rules (Equation-based)

Wait time is calculated using the shifted power-law simulator formula:
$$W(n) = W_{\min} + a \cdot \left[(n + c)^p - c^p\right]$$

- **Parameters:**
  - $W_{\min} = 1.0\text{ min}$ (minimum waiting time)
  - $a = 1.00$ (growth coefficient)
  - $c = 2.5$ (starting offset)
  - $p \in [1.20, 1.50]$: a random growth exponent picked uniformly after each session calculation.
- **Session Duration Scaling:**
  - **5-minute session**: Wait time is exactly $W(n)$ (in fractional minutes, evaluated to exact seconds).
  - **15-minute session**: Wait time is $2 \times W(n)$ (in fractional minutes, evaluated to exact seconds).
- **Exact Button Display (Option A)**:
  The duration picker buttons display the exact calculated wait times formatted as minutes and seconds:
  - `"5 minutes · then 2m 30s wait"`
  - `"15 minutes · then 5m 00s wait"`
- **Shared Counter**: $n$ counts all sessions of either type today ($1, 2, 3\dots$).
- **No Maximum Cap**: The previous 30-minute cap has been removed; cooldown grows continuously with repeated opens to provide effective friction.

### 8.3 Phases and transitions (per restricted app)

- **Free:** the app is used with no limit while `usedSecondsToday` is below the allowance. Foreground time of the app adds to `usedSecondsToday`.
  - When `usedSecondsToday` reaches the allowance while the app is in front: show the Duration picker (the app is in front, so this happens immediately).
  - If the app is opened and the allowance is already used up: show the Duration picker.
- **Picking:** the Duration picker is on screen. Choosing 5 or 15 starts a session. Choosing **Never mind** returns to Home and the app stays in Free with no allowance left.
- **InSession:** on start, increase `sessionCount` by 1 and set `sessionEndsAt` = now + chosen minutes. The session runs on the wall clock: leaving the app does not pause it. While the app is open, no overlay is shown.
  - When `sessionEndsAt` is reached: compute the cooldown from Section 8.2, set `cooldownEndsAt`, move to Cooldown. If the app is in front, show the Cooldown pop-over.
- **Cooldown:** while now is before `cooldownEndsAt`, any time the app comes to the front, show the Cooldown pop-over.
  - When `cooldownEndsAt` passes: move to Free (with the allowance still used up), so the next opening shows the Duration picker.
- **Midnight:** handled by the day rollover rule in Section 6.

### 8.4 Pure engine interface

Implement the rules as one pure component with no Android dependencies:

- **Input:** the current LimiterState, the app's allowance, the settings (maximum cooldown), the current time (injected through a Clock abstraction), and an event: AppCameToFront, AppLeftFront, AllowanceDepleted, SessionEnded, CooldownEnded, DurationChosen(5 or 15), NeverMind.
- **Output:** the new LimiterState and one action: None, ShowDurationPicker, ShowCooldown(endsAt), or CloseOverlay.

The Android services only translate system events and deadline triggers into engine events, save the new state, and perform the action. All rules live in the engine.

### 8.5 Required test cases for the engine

Write table-driven unit tests for at least these:

1. Opening an app with allowance remaining: action None, usage accumulates via time delta.
2. Allowance reaches zero while in front: ShowDurationPicker.
3. 5-minute session N=1 ends: cooldown 1 minute. N=2: 2 minutes. N=3: 3 minutes.
4. 15-minute session N=1 ends: cooldown 3 minutes. N=2: 5 minutes. N=3: 7 minutes.
5. Mixed sequence: 5, 15, 5 gives cooldowns 1, 5, 3.
6. Cooldown cap: a computed value above the maximum is reduced to the maximum.
7. Opening the app during a cooldown: ShowCooldown with the correct end time.
8. Leaving the app mid-session does not pause the session timer.
9. Day rollover resets counters while allowing active session/cooldown to complete.
10. Choosing Never mind: state stays Free, no session counted.
11. Allowance 0: every first opening shows the Duration picker.
12. Allowance changes take effect immediately on next engine interaction.

## 9. Android integration

The agent must verify details against the current Android documentation.

1. **Launcher role:** declare the app's main activity with the HOME and DEFAULT categories so it can be chosen as the home app. Exactly one launcher activity.
2. **App list and launching:** query launchable apps (the system may require a package-visibility declaration; launchers are a supported use case) and launch them with their main intent. Support fast-path resolution for the 4 home apps, and background caching for the full list with package change broadcast invalidation (`ACTION_PACKAGE_ADDED`, `ACTION_PACKAGE_REMOVED`, `ACTION_PACKAGE_CHANGED`).
3. **Foreground detection:** an accessibility service that listens for window-state changes and reports the package name of the app in front. Transient packages (soft keyboards/IMEs, `com.android.systemui`, permission dialogs) must be filtered so they do not interrupt tracking or trigger false departures. Register BroadcastReceivers for `ACTION_SCREEN_OFF` (pauses tracking without leaking background time) and `ACTION_SCREEN_ON` (resumes tracking). No speculative usage-access polling fallback.
4. **Foreground time accounting:** event-driven delta and deadline model rather than an active 1Hz polling loop. When a restricted app comes to front, record `enteredAt = now()` and compute the remaining allowance deadline (`deadline = enteredAt + (allowance - usedToday)`). Schedule a one-shot delay/alarm for `deadline` to trigger the Duration picker. On `AppLeftFront` or screen off, calculate delta (`usedToday += now() - enteredAt`) and persist to Room.
5. **Pop-over:** a window drawn over other apps (the "display over other apps" permission), hosting the Duration picker and the Cooldown pop-over as Compose views. It must block touches to the app beneath and must be removed immediately when the state allows use.
6. **Keeping alive:** the accessibility service maintains active tracking as a bonded system service. Restart on boot and after the app is updated.
7. **Permissions to expect:** display over other apps, accessibility service, ignore battery optimization, boot completed. Request nothing else.
8. **Failure handling:** if the accessibility service or overlay permission is revoked, the limiter is off. Home shows the "Limiter is off" banner. Never crash.

## 10. Non-functional requirements

- **Privacy:** no network access at all in v1 (do not request the INTERNET permission). All data stays on the device. No analytics.
- **Performance:** Home appears within 1 second of pressing the home button. The service uses negligible battery when no restricted app is in front.
- **Reliability:** after a process kill or a reboot, cooldowns continue correctly because the end times are stored, not kept in memory.
- **Accessibility:** touch targets at least 48 dp, text contrast at least 4.5:1, labels on icon-only buttons, support for system font scaling.
- **Time:** use the device's local time zone for "today" and "midnight". If the clock or time zone changes, re-evaluate the day on the next read.
- **Design:** dark theme, calm and minimal, one accent color, no decorative animation. Follow the reference screens in the design canvas (Home, duration picker, cooldown pop-over, flow).

## 11. Milestones

Each milestone ends with a working build and passing tests. Do not skip ahead.

1. **Project skeleton:** Kotlin, Compose, Room, DataStore, navigation, dark theme. App starts and shows an empty Home.
2. **Launcher basics:** HOME category, all-apps list, launching apps, App search. The app can be set as the default home.
3. **Tasks and Home:** Task entity, Tasks screen, Home with the Do this now card and Later today list, rule-based suggestion and Swap (Section 7), with unit tests.
4. **Home apps:** Home apps picker and the chosen-apps row.
5. **Limiter engine:** the pure engine, the Clock abstraction and all test cases from Section 8.5. No Android code yet.
6. **Restricted apps screen:** list and editor (Section 5.5), including immediate allowance updates and the day rollover rule.
7. **Foreground detection and accounting:** accessibility service with transient/IME filtering, screen on/off handling, delta usage accumulation, persistence. Verify with a debug screen showing the current foreground package and used time.
8. **Pop-over:** overlay hosting the Duration picker and Cooldown pop-over, wired to the engine. Test with a restricted app on a real device.
9. **Setup screen and failure handling:** the first-run steps, status checks, the "Limiter is off" banner, and restart on boot.
10. **Hardening:** process-kill and reboot tests, clock and time-zone changes, battery checks, accessibility checks, README with setup steps.

## 12. Acceptance criteria for v1

- The app can be set as the default home, and the home button returns to it.
- A user can add tasks and see a sensible "Do this now" suggestion that changes by time of day, and Swap works.
- A user can mark an app as restricted, set its free daily allowance in the Restricted apps screen, and see today's usage.
- After the allowance is used up, opening the app shows the Duration picker over it, and the app cannot be used until a choice is made.
- Sessions end on time, and cooldown lengths follow Section 8.2 exactly, including the shared counter and the cap.
- During a cooldown, opening the app always shows the countdown pop-over.
- Counters reset at local midnight and cooldowns survive a reboot.
- With the permissions missing, the app shows the "Limiter is off" banner and does not crash.
- No network permission is requested.

## 13. Assumptions made in this document

These were chosen to make the specification complete. Change them if you disagree.

- The session counter is per restricted app (not global).
- Maximum cooldown is 30 minutes.
- Sessions run on the wall clock and are not paused when the user leaves the app.
- Allowance changes (raising, lowering, or removing restrictions) take effect immediately.
- Allowance expiration is detected via event deltas and deadline alarms, avoiding continuous 1Hz background wakeups.
- Minimum Android version is 10 (API 29).
- Foreground detection uses an accessibility service that reads only the package name.

## 14. Future ideas (not part of v1)

Energy-level learning from usage history, zone curation of content, a small on-device model for suggestions, and an iOS companion. These return only after v1 works well on a real phone for at least two weeks.
