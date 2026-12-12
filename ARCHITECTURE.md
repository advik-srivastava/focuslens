# Architecture

One Android app, one Gradle module. Kotlin, Jetpack Compose, Room, DataStore, WorkManager and coroutines. Dependencies are wired by hand in `App.kt`, because there are only a few.

## How data flows

```
Android usage events ──> Collector ──> Room: raw events ──> SessionEngine ──> Room: sessions
Shorts service (opt-in) ─────────────> Room: Shorts visits                         │
                                                                                   v
                        Compose screens <── Model (ViewModel) <── Repo: Day objects
```

Screens never read Android directly. They draw `Day` objects that `Repo` builds from the database.

## Packages

All in `app/src/main/kotlin`.

| Folder | Holds | Android needed? |
|---|---|---|
| `domain` | `SessionEngine`, day and total calculations, `ShortsCounter` | No. Plain Kotlin, fully unit tested |
| `data` | Database, settings, `Collector`, `Repo`, reports, export and import | Yes |
| `system` | PIN, permissions, uninstall protection, Shorts service, updates | Yes |
| `ui` | Theme, shared parts, charts and screens | Yes |

`App.kt` holds the long-lived objects and the two background jobs. `MainActivity.kt` holds navigation.

## Background jobs

| Job | When | Does |
|---|---|---|
| `CollectWorker` | About hourly | Reads new events. A late run loses nothing while Android still holds the events |
| `UpdateWorker` | About daily, if online and allowed | Asks GitHub for the latest version |

Records are also read whenever the app is opened.

## Storage

Room database `focuslens.db`. The schema is exported to `app/schemas`. Changing a table needs a new version number and a migration; the app never deletes records to get past a schema change.

| Table | Content | Kept for |
|---|---|---|
| `events` | Raw events | About 10 days |
| `sessions`, `screen`, `daily_totals`, `shorts`, `shorts_cover`, `gaps` | Usage records | The period chosen in Settings (365 days by default) |
| `apps` | Names and categories | Until removed |
| `health`, `imports`, `watched` | Interruptions, imports, optional YouTube history file | See Settings |

Settings and the hashed PIN are in DataStore. Both are excluded from Android's cloud backup and device transfer.

## Security choices

- **PIN and recovery code:** PBKDF2 (60,000 rounds, random salt), then HMAC with a key held in Android Keystore. Five wrong tries start a five-minute wait that a clock change or restart cannot shorten.
- **Updates:** the file must come from this repository, match the published SHA-256, have the same package name, a higher version and the same signing certificate. Android then asks for confirmation.
- **Shorts service:** exists only in the `shorts` edition (`app/src/shorts`), limited to the YouTube package in its configuration and again in code.
