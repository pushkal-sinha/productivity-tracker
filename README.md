# My Day — Android

A native Android productivity planner built with Kotlin and Jetpack Compose. The interface follows the supplied **My Day** prototype: warm paper surfaces, deep forest-green header/navigation, lime actions, rounded task cards, a daily progress ring, and a five-destination bottom bar.

## Included
- Home dashboard with daily completion, next-up task, date strip and task list
- Month calendar with task indicators
- Focus timer screen
- Insights overview and category breakdown
- Plan screen and light/dark theme toggle
- Create, edit, complete and delete tasks
- Local task persistence on device
- Basic workbook import/export from the Plan screen (CSV format, openable in Excel and Google Sheets)
- Save the exported sheet to Google Drive using the Android file picker, then import the edited sheet later
- Stable task IDs in the sheet so imported rows update matching tasks instead of duplicating them

## Build
Open this repository in Android Studio (Hedgehog or newer), allow Gradle sync, then run the **app** configuration on an Android device or emulator.

- Minimum Android: 8.0 (API 26)
- Target SDK: 35
- Kotlin + Jetpack Compose + Material 3

This is an initial native Android implementation. Workbook sync currently uses a simple single-sheet CSV file through Android's document picker; choose Google Drive as the destination/source to store and retrieve it there. It is a manual export/import flow, not automatic background sync or a direct Google Drive API connection. The workbook columns are ID, Date, Task, Start, End, Category, Priority, Notes and Completed. The workbook layout can be expanded once the final design is supplied. Notifications, repeat schedules, holiday feeds and birthdays/anniversaries are not yet wired into this Android build.
