# My Day — Android

A native Android productivity planner built with Kotlin and Jetpack Compose. The interface follows the supplied **My Day** prototype: warm paper surfaces, deep forest-green header/navigation, lime actions, rounded task cards, a daily progress ring, and a five-destination bottom bar.

## Included
- Home dashboard with daily completion, next-up task, date strip and task list
- Month calendar with task indicators
- Focus timer screen
- Insights overview and category breakdown
- Plan screen and light/dark theme toggle
- Create, edit, complete and delete tasks
- Optional 4–8 digit app PIN lock with salted PBKDF2-HMAC-SHA256 hashing
- First-run setup offers creating a new workbook or importing an existing `.xlsx` file
- Local task persistence on device
- Two-way XLSX sync to the selected workbook through Android's Storage Access Framework (local storage or Google Drive)
- A single, editable `Tasks` sheet with columns `ID | Date | Task | Start | End | Category | Priority | Notes | Completed`
- Stable task IDs and a three-way merge against the last sync baseline, so Excel edits and deletions are imported without blindly overwriting app-only changes
- A hidden metadata column preserves recurrence, reminders and other task fields that are not part of the basic visible sheet
- The workbook is linked after setup; use **Sync with spreadsheet** to reconcile changes and **Import from spreadsheet** to explicitly load the workbook

## Build
Open this repository in Android Studio (Hedgehog or newer), allow Gradle sync, then run the **app** configuration on an Android device or emulator.

- Minimum Android: 8.0 (API 26)
- Target SDK: 35
- Kotlin + Jetpack Compose + Material 3

Workbook sync uses a basic single-sheet Excel file named `Productivity Tracker.xlsx`. The nine visible columns are ID, Date, Task, Start, End, Category, Priority, Notes and Completed. A hidden metadata column preserves app-only task fields such as recurrence and reminders. On first launch, choose to create a new workbook or import an existing `.xlsx` file from a document provider such as Google Drive. The selected workbook remains linked for later syncs. Sync uses the last synced task list as a baseline: Excel-only changes and deletions are imported, app-only changes and deletions are retained, independent field edits are merged, and conflicting edits to the same field prefer the app version. This is the initial TrackPense-inspired workflow; the visible sheet can be expanded when the final workbook design is supplied. Notifications, repeat schedules, holiday feeds and birthdays/anniversaries are not yet wired into this Android build.
