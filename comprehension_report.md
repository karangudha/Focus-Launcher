# Stage 6: Comprehension Test Report

**Target Document:** [Focus Launcher Build Specification (v1).md](file:///Users/karan/projects/Focus%20Launcher/Focus%20Launcher%20Build%20Specification%20(v1).md)  
**Auditor:** Naive Reader (`egm-comprehension`)  
**Context:** None (self-containment audit with zero external assumptions)

---

# Paraphrase: Feature Specification

Focus Launcher is a native Android (API 29+, portrait-only) home screen replacement designed to reduce unplanned smartphone use without blocking access entirely. Instead of standard app grids, the interface presents a clock/greeting, a single rule-based task suggestion card ("Do this now"), a 3-item "Later today" queue, up to 4 user-selected quick-launch apps, and an app search directory. The app incorporates a manual task manager where tasks can be tracked, completed, or swapped deterministically based on planned start times. For designated restricted apps, the launcher provides a configurable daily free-time allowance; once depleted, users must select between 5- or 15-minute usage sessions, each followed by an escalating cooldown penalty enforced via a system overlay that blocks interaction until the timer expires. Background tracking relies on an accessibility service monitoring foreground packages and calculating time deltas/deadline triggers, keeping all data strictly local in SQLite (Room) and preferences (DataStore) with midnight counter rollovers.

# Paraphrase: Implementation Plan

The implementation plan is structured into 10 sequential milestones that build the system incrementally from foundational layers to end-to-end integration: project skeleton and architecture setup, core launcher activity and package query capabilities, task entity persistence and suggestion UI, home app selection, the pure (Android-free) limiter state engine with table-driven tests, restricted app configuration screens, accessibility service foreground detection and delta time accounting, pop-over overlay presentation, first-run permission onboarding and error states, and system hardening (reboot/process survival, time zone changes, and accessibility standards). The build is bounded by 9 explicit acceptance criteria, operational assumptions (such as wall-clock session tracking, immediate allowance application, and a 30-minute maximum cooldown ceiling), and an explicit deferral of machine learning, content curation, and cross-platform ports to future iterations.

# Comprehension Findings

### 1. Severity: Major
- **Affected Scope**: Section 5.2 (Lines 90-98), Section 6 (Line 163), and Section 7 (Lines 173-180)
- **Discrepancy Description & Rationale**: Missing persistence for manual task ordering and ambiguous handling of `InProgress` tasks in suggestions.
  - Section 7 Rule 3 directs the suggestion engine to "pick the next uncompleted task in the user's manual task list order ('Next on your list')." However, Section 6 defines the `Task` data model with only `(id, title, plannedStartMinutes, durationMinutes, status, startedAt, completedAt, createdDay)`. There is no position, rank, or display-order index to store or recover "manual task list order."
  - Section 7 Rule 1 dictates: "Only consider tasks with status Pending, for today." Yet Section 5.2 states: "Start marks the task as in progress and shows a simple elapsed-time view on the card." When a user clicks "Start", the task status transitions from `Pending` to `InProgress`. Under Section 7 Rule 1, this immediately disqualifies the active task from being suggested. The specification does not clarify whether the "Do this now" card pins the `InProgress` task regardless of Section 7 rules, or if "Swap" is disabled while a task is running.

### 2. Severity: Major
- **Affected Scope**: Section 6 (Line 165) vs. Section 8.3 (Lines 198-208)
- **Discrepancy Description & Rationale**: Inconsistent phase enumeration between the Room schema and the limiter lifecycle.
  - Section 8.3 explicitly specifies four lifecycle phases for restricted apps: `Free`, `Picking`, `InSession`, and `Cooldown`.
  - Section 6 defines the database entity `LimiterState` as having `phase (Free, InSession, Cooldown)`. The `Picking` state is omitted. The reader cannot determine whether `Picking` is a persistent database state or an ephemeral UI state. If a user quits or the process restarts while the duration picker is open, the stored phase behavior is unspecified.

### 3. Severity: Major
- **Affected Scope**: Section 5.3 (Lines 103-106) and Section 6 (Lines 161-163)
- **Discrepancy Description & Rationale**: Ambiguous date model for scheduling tasks across days.
  - Section 5.3 refers to "List of today's tasks" and clearing completed tasks from the "today" list at midnight, while Section 7 filters for tasks "for today."
  - Section 6 defines `Task` with only `createdDay` and `plannedStartMinutes` (minutes after midnight), with no `scheduledDay` or `dueDate`. If a task is created on Monday for Tuesday, or if an uncompleted `Pending` task rolls over across midnight, it is unclear whether `createdDay` keeps it pinned to Monday (rendering it invisible in the "today" list) or if rollover updates `createdDay`. The document does not define how tasks are associated with "today."

### 4. Severity: Major
- **Affected Scope**: Section 9.4 (Lines 242-244)
- **Discrepancy Description & Rationale**: Missing deadline alarm cancellation on app departure.
  - Section 9.4 states: "When a restricted app comes to front, record enteredAt = now() and compute the remaining allowance deadline... Schedule a one-shot delay/alarm for deadline to trigger the Duration picker."
  - The specification details calculating elapsed deltas on `AppLeftFront` or screen off, but omits the requirement to cancel or disarm the scheduled one-shot deadline alarm. If a user leaves the restricted app before the allowance expires, an uncanceled deadline alarm will fire asynchronously, triggering the Duration picker overlay while the user is on the home screen or inside an unrestricted app.

### 5. Severity: Nit
- **Affected Scope**: Section 5.2 (Line 89)
- **Discrepancy Description & Rationale**: Undefined hour boundaries for time-of-day greeting.
  - Section 5.2 mandates a "greeting word for the time of day (morning, afternoon, evening, night)" without providing the corresponding hourly thresholds (e.g., when "evening" transitions to "night").

### 6. Severity: Nit
- **Affected Scope**: Section 5 (Lines 68-158), Section 6 (Line 167), and Section 13 (Line 289)
- **Discrepancy Description & Rationale**: Non-configurable DataStore setting with no user interface.
  - Section 6 specifies storing `maximum cooldown minutes (default 30)` in DataStore preferences. However, Section 5 provides no settings screen or configuration UI where a user can view or alter this preference. It is functionally a constant masquerading as a dynamic setting.

### 7. Severity: Nit
- **Affected Scope**: Section 5.6 (Line 140) and Section 8.3 (Line 203)
- **Discrepancy Description & Rationale**: Unstated session index calculation for duration picker wait previews.
  - Section 5.6 specifies that each duration button shows the subsequent wait (e.g., "Then a 2 min wait"). Per Section 8.3, `sessionCount` is only incremented when the session starts (`InSession`). The specification does not explicitly state that the preview line must evaluate cooldown formulas using `sessionCount + 1`, leaving room for off-by-one preview calculations.

### 8. Severity: Nit
- **Affected Scope**: Section 9.3 (Line 241)
- **Discrepancy Description & Rationale**: Undefined technical acronym `IME`.
  - The document mentions filtering "soft keyboards/IMEs" without spelling out Input Method Editor or explaining the platform concept for an unfamiliar reader.

### 9. Severity: Nit
- **Affected Scope**: Section 10 (Line 255)
- **Discrepancy Description & Rationale**: Reference to missing external asset ("design canvas").
  - Section 10 instructs: "Follow the reference screens in the design canvas (Home, duration picker, cooldown pop-over, flow)." No design canvas file path, URL, or embedded diagram is provided in the document.
