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
- First-run setup lets users create a new workbook in a chosen folder or import an existing `.xlsx` file
- Local task persistence on device
- Two-way XLSX workbook sync from the Plan screen, using a folder selected through Android's Storage Access Framework
- Automatic sync when a folder is first connected and after task edits, plus a manual Sync now action
- Stable task IDs so repeated syncs update existing rows instead of duplicating tasks
- Works with local storage or a cloud document provider such as Google Drive

## Build
Open this repository in Android Studio (Hedgehog or newer), allow Gradle sync, then run the **app** configuration on an Android device or emulator.

- Minimum Android: 8.0 (API 26)
- Target SDK: 35
- Kotlin + Jetpack Compose + Material 3

This is an initial native Android implementation. Workbook sync uses a basic single-sheet Excel file named `Productivity Tracker.xlsx`, with columns ID, Date, Task, Start, End, Category, Priority, Notes and Completed. On first launch, choose to create a new workbook in a selected folder or import an existing `.xlsx` file from a document provider such as Google Drive. The app imports workbook edits on sync and writes local task changes back. This is a lightweight first version of the two-way folder-based workflow used in the TrackPense app. The sheet layout can be expanded once the final workbook design is supplied. Notifications, repeat schedules, holiday feeds and birthdays/anniversaries are not yet wired into this Android build.
