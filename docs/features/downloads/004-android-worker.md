---
id: 004.5
title: Android background downloads - WorkManager foreground worker with a progress notification
wave: 004
depends_on: [003.1]
---

## Goal
Grill §8: on Android, downloads run in a WorkManager foreground worker with a progress notification, so they continue with the app in the background and resume after the process dies.

## Scope
In: `DownloadWorker.kt`, scheduling it from `AndroidDownloads.kt` when the manager gets busy, manifest entries (data-sync foreground service, notifications), the notification permission request, Android strings.
Not in: the manager's queue logic (003.1), any shared UI. Desktop keeps its in-process queue.

## Files
- `android/src/main/kotlin/download/DownloadWorker.kt`
- `android/src/main/kotlin/download/AndroidDownloads.kt`
- `android/src/main/AndroidManifest.xml`
- `android/src/main/kotlin/MainActivity.kt`
- `android/src/main/res/values/strings.xml`

## Steps
Context (merged before this wave): `android/src/main/kotlin/download/AndroidDownloads.kt` (`AndroidDownloads.library(context)`, `AndroidDownloads.get(context)`: creates, `start()`s and returns the process's `DownloadManager`); `DownloadManager.busy: StateFlow<Boolean>` and `downloads()` (`core/src/commonMain/kotlin/download/Manager.kt`); `DownloadEntry.status/downloadedBytes/totalBytes/title`. `:android` depends on `androidx.work:work-runtime:2.12.0` (`CoroutineWorker`, `ForegroundInfo`, `WorkManager`, `OneTimeWorkRequestBuilder`). Read `AndroidDownloads.kt`, `MainActivity.kt`, `AndroidManifest.xml` and `android/src/main/kotlin/player/PlaybackService.kt` (notification style) first. Package `io.gitlab.marcosfariasdev.tyba.download`. Run gradle as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...`; after the last run, `./gradlew --stop; pkill -f '[K]otlinCompileDaemon'`. Commit per step.

1. `strings.xml` (Android res): `download_channel` = `Downloads`, `download_notification_title` = `Downloading %1$d item(s)`, `download_notification_one` = `Downloading %1$s`.
2. `DownloadWorker.kt`: `class DownloadWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params)`.
   - `doWork()`: `val m = AndroidDownloads.get(applicationContext)` (after a process death this recreates the manager, whose `start()` resumes queued rows); `setForeground(info(...))`; wait up to 10 s for `m.busy` to become true (`withTimeoutOrNull(10_000) { m.busy.first { it } }`), then collect `m.downloads()` until `m.busy` is false, updating the notification at most once per second (title from the running rows, determinate progress from the sum of `downloadedBytes`/`totalBytes` when all totals are known, else indeterminate). Return `Result.success()`.
   - `getForegroundInfo()` returns the same `info(...)` (WorkManager may call it).
   - `info()`: create the `NotificationChannel("downloads", getString(R.string.download_channel), IMPORTANCE_LOW)` once; `NotificationCompat.Builder(ctx, "downloads").setSmallIcon(android.R.drawable.stat_sys_download).setContentTitle(...).setOngoing(true).setOnlyAlertOnce(true).setProgress(...)`; content intent opens `MainActivity`. `ForegroundInfo(NOTIFICATION_ID, notification, if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0)`.
3. `AndroidDownloads.kt` `get()`: after `it.start()`, launch on `MainScope()` (or the library scope) `it.busy.collect { busy -> if (busy) WorkManager.getInstance(appContext).enqueueUniqueWork("downloads", ExistingWorkPolicy.KEEP, OneTimeWorkRequestBuilder<DownloadWorker>().build()) }`. Keep the rest of the file as is.
4. `AndroidManifest.xml`: add `xmlns:tools="http://schemas.android.com/tools"` on `<manifest>`; permissions `android.permission.FOREGROUND_SERVICE_DATA_SYNC` and `android.permission.POST_NOTIFICATIONS`; inside `<application>`:
   ```xml
   <!-- why: WorkManager's foreground service needs a type on Android 14+ -->
   <service
       android:name="androidx.work.impl.foreground.SystemForegroundService"
       android:foregroundServiceType="dataSync"
       tools:node="merge" />
   ```
5. `MainActivity.kt`: on API 33+, ask for `POST_NOTIFICATIONS` the first time downloads get busy while the activity is open: a `registerForActivityResult(ActivityResultContracts.RequestPermission()) {}` field, and in `onCreate` `lifecycleScope.launch { downloads.busy.first { it }; if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(POST_NOTIFICATIONS) != GRANTED) launcher.launch(POST_NOTIFICATIONS) }` (downloads = `AndroidDownloads.get(applicationContext)`). Without the permission downloads still run; only the notification is hidden.

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :android:assembleDebug
grep -q 'FOREGROUND_SERVICE_DATA_SYNC' android/src/main/AndroidManifest.xml
grep -q 'SystemForegroundService' android/src/main/AndroidManifest.xml
grep -q 'CoroutineWorker' android/src/main/kotlin/download/DownloadWorker.kt
grep -q 'enqueueUniqueWork' android/src/main/kotlin/download/AndroidDownloads.kt
```

## Risks
- Android 15 limits `dataSync` foreground services to about 6 h per day; a longer queue pauses until the next day or until the app is opened (the in-process runner keeps going while the app is in front).
- The worker and the activity must share one `Library`/`DownloadManager`: always go through `AndroidDownloads`, never `openLibrary` directly.
- No device test here; the manual checklist (004.6) covers background downloads and the notification.
