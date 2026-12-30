# Native Compose migration contract

## Non-negotiable preservation rule
The existing `app/src/main/assets/My Day.html` is the baseline reference and remains unchanged while the native rebuild is incomplete. No existing screen, control, popup, interaction, theme, animation or workflow may be removed simply because its Compose replacement is not ready. Keep the proven launcher implementation until feature parity and data migration are verified.

## UI and feature inventory to preserve
- **My Day / Home:** date strip and date navigation, daily progress, task focus/main card, task list, category icons, animated task artwork, dynamic holiday and marked-holiday scenes, weather/precipitation scene, horizontally navigable holiday details, task actions and completion states.
- **Tasks:** create/edit/delete, date/time, category, priority, notes, recurring schedules, reminders, completion, holiday inclusion checkbox, task move controls, multi-day task indicators and automatic completion rules.
- **Calendar:** month navigation, task/holiday markers, date selection, single-day and range holiday marking, category selection for marked dates.
- **Downtime:** create/edit/delete; category-specific color/icon/animation; sleep, travel, nature, social, hobby, wellness, food, movie, book, relax, lazy and other.
- **Events:** birthdays and anniversaries, event CRUD, next-occurrence ordering, notification toggle, reminder time and separate Home/Calendar event cards.
- **Notifications:** task/event reminders, settings, themed confirmation dialogs, individual deletion and delete-all.
- **Insights:** day/week/month/year filters, completion progress, metrics, trend chart, activity map, category breakdown and insight summary.
- **Habits and automatic task logging:** schedules/history and rules that automatically complete/log configured tasks.
- **Library:** Movies and Books lists, add/edit/delete, genre and notes; status is driven by tasks, not manual rating/status editors.
- **Settings:** system/light/dark appearance, all existing theme choices, region/holiday preferences, reminder time, app lock, Excel workbook link/import/export/sync, reset and existing preferences.
- **Global UI:** five-item bottom dock with central add action, horizontal swipe navigation, centered modal dialogs and pickers, themed destructive confirmations, dropdown behaviour, reduced-motion support and accessibility labels.
- **Android integrations:** notification scheduling, app lock, system-bar appearance, Excel workbook sync and reset.

## Native data strategy
Room is the native source of truth. Structured columns support common queries; each migrated record retains its original JSON payload so fields not yet promoted to columns are not lost. Import existing WebView LocalStorage before retiring the legacy screen. Migration must be idempotent and tested against representative snapshots.

## Native theme set
Seven named palettes have light and dark tokens: Forest, Ocean, Lavender, Sunset, Rose, Midnight and Monochrome. Appearance mode supports System, Light and Dark. Screens and reusable components must use the shared Material 3 color scheme rather than hard-coded screen colors.


## Demo data

`DemoDataSeeder` provides a one-time sample dataset for a fresh Room database: tasks, downtime, an event, a marked sample holiday, task and downtime categories, habits, library items, appearance settings, a notification rule, and a focus session. It checks that the database is completely empty and records a seed marker in the same transaction, so it will not merge examples into existing user data or seed twice. Tests cover population, repeat calls, and the existing-data guard. The seeder is intentionally not invoked by the current WebView launcher: the current screens still read their existing LocalStorage data. It must be invoked when the native Compose repository becomes the active data source, after the legacy LocalStorage migration is in place.
