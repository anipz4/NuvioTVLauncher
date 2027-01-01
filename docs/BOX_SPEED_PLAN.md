# Speed on small boxes (trimmed for the TiVo, local only)

Make the app feel quicker on James's **TiVo Stream 4K** without losing a feature. The longer first version of this plan is in git at `cb936a80e4`.

## 1. Rules

- **Nothing goes to GitHub.** No push of any branch, no pull request, no workflow run. All work is commits on the local branch `box-speed`. `git fetch` is fine.
- **Keep every feature, setting, default and the quality of playback.** A lighter version is only for Performance Mode, and the user's own switch still wins (`PerformanceMode.kept`).
- **Measure before and after**, same box, build type and data. Keep a change only if the gain is larger than the noise and nothing else got worse; undo the rest and write down that it didn't help.
- One cause per commit, with the numbers in the message. No clean-ups, renames, upgrades or redesigns.
- Never give a number you didn't measure. Never loosen a test or raise a baseline.
- **Tests:** only those of the packages you changed, plus the quick script checks. The full suite runs once, at the very end.
- **Decide for yourself** (James, 2026-12-30: "let it make decisions without me"). Don't stop to ask. A choice a person would notice (a new setting, a changed default, a lighter effect, a smaller playback buffer) gets a commit of its own, so James can leave it out, and a line under "Decisions" in the log: what, why, the numbers, how to undo it. Choose what changes least for people when the numbers are close. The other rules here still hold.
- Only a sign-in or something else you can't do yourself needs James. Note it, and go on with other work.
- Keep passwords, playlist addresses, account details and what was watched out of commits, notes and chat. Traces and pictures stay in `build/box-speed/`.

## 2. The box, the app and the tools

**The TiVo is yours for this job:** `192.168.68.15:5555`. Android 12 (API 31), 32-bit only (`armeabi-v7a`), 1.9 GB of RAM, 384 MB allowed per app (so `isLowRamTier` and `smallBox` are both true), 943 MB of storage free. Touch no other device.

- Test app: `com.nuvio.tv.shared2`, already signed in. Only ever `install -r` over it: never clear or uninstall it, or the sign-ins are gone. Leave `com.nuvio.tv.launcher`, the real app, alone.
- In the app use only the **Test** profile. On "Who's watching?" look at a picture before every key, and never hold OK. In nuTube play only videos from **History**.
- If storage is short for an install: `settings put global sys_storage_threshold_max_bytes 52428800`, install with `-r`, then `settings delete global sys_storage_threshold_max_bytes`. Never clear or uninstall an app that is signed in.
- Write down any system setting you change and put it back.
- `python C:/Users/James/StudioProjects/second-tools/tv.py tivo ...` takes pictures and presses keys: `start`, `shot NAME` (picture in `second-tools/small/NAME.jpg`), `key 19 20 21 22 23 4`, `sleep N`, joined with `';'`. `ui` comes back empty on this box, so use pictures.
- adb: `C:/Users/James/AppData/Local/Android/Sdk/platform-tools/adb.exe`; in Git Bash set `MSYS_NO_PATHCONV=1`.

**Live TV has no playlist on this box yet.** For the guide, make one up: a script in `second-tools` that writes a large M3U (about 2,000 channels in 40 groups) and a matching XMLTV guide for three days, served from this PC to the TiVo over the home network, with a stream or two that really play from local files. Add it in the Test profile and leave it there. Record its size. Don't ask James for theirs. Their account may sync the Test profile's playlists to their other devices: check first, and if it does, note it in the log.

**Build with `bash C:/Users/James/StudioProjects/second-tools/build.sh`** (in the background; the first took 20 minutes. If nothing is written for 10 minutes, look at it: one build crawled for an hour when Java's code cache filled up, which the script now allows for). It makes the released kind of build, 32-bit, that installs over the test app: `second-tools/speed.apk`. It prints the ID, version and signature.

- `second-tools/baseline.apk` is that build of the **unchanged** code and is on the TiVo: the "before" of every fix. Keep the file, so you can go back to it. Compare only builds made by this script: GitHub's have keys this PC lacks (the sync server, the sports service).
- Wait for the first Claude's builds, if any are running (see the ground rules in the shared memory).

### What is there already: don't build it again

| What | Where |
|---|---|
| Performance Mode: automatic on boxes with 2 GB or less, or when Home keeps stuttering | `tv/core/performance/PerformanceMode.kt`; what it changes: `docs/PERFORMANCE.md` |
| Memory sizes for buffers, pictures and the guide | `tv/ui/screens/settings/MemoryBudget.kt` |
| Background jobs one at a time; work that waits for movies and the remote | `tv/core/runtime/BackgroundJobs.kt`, `tv/livetv/data/BackgroundWork.kt` |
| Pictures decoded one at a time while scrolling | `tv/core/image/ScrollAwareDecodeLock.kt` |
| Letting go of memory, and a fresh start in standby | `tv/livetv/data/MemoryPressure.kt`, `tv/core/launcher/StandbyRestart.kt` |
| Code compiled at install, and fully at standby after setup or an update | the profiles in `app/src/main/`, `tv/core/launcher/LauncherIdleCompile.kt` |
| Held arrow keys slowed down | `tv/ui/util/DpadThrottleModifier.kt`, `DpadFastScrollModifier.kt` |

### What can already measure

| What | How |
|---|---|
| Frames and cold start in six journeys: Home scroll, fast scroll, title pages, player, Settings and Library, Sports | `scripts/perf_baseline.sh metrics` |
| Share of slow frames per page | the Start-Up Report's "Smoothness" lines (`tv/livetv/model/LiveSmoothness.kt`), after 300 frames on a page |
| Milliseconds from process start to the main points of starting up | `files/startup-timing.txt` in the app's external folder (`tv/core/launcher/StartupTiming.kt`) |
| Channel change to first picture | logcat tag `NuvioLiveTune`, `first-frame ms=` (`tv/livetv/player/FastTuneReport.kt`) |
| How long guide and Sports updates took | the Start-Up Report (`LiveTvLoadReport`) |
| Disk and network use on the main thread | logcat tag `StrictMode`, only in builds with `IS_DEBUG_BUILD` (debug and benchmark) |

### Traps

- **A benchmark run can wipe the app.** With Benchmark 1.4.1, below Android 14 and without root, `CompilationMode.None` and `Partial` uninstall and reinstall the app under test: sign-in,
  playlists and settings are gone. For runs with real data, compile once by hand and use `CompilationMode.Ignore()`.
- **`frameOverrunMs` needs Android 12.** Below that, compare `frameDurationCpuMs` and `dumpsys gfxinfo`.
- **Making a baseline profile needs Android 13 or root.** Measure on the TiVo, generate on an emulator.
- **The benchmark is its own app** (its ID ends in `.debug`), with its own data. Check with `adb shell pm list packages com.nuvio`.
- **The journeys look for English labels** and can't switch the language on older Android. Set the TiVo to English.
- **Debug builds are far slower.** Never report their speed. They are fine for finding a cause.
- **Performance Mode is on by itself here,** so what it already turns off isn't the cause of a stutter.
- **An app just installed or updated is slow** until it is compiled. Always record the compile state with a number.
- **Heat and other apps move the numbers.** Same room, same state, five runs, the middle value and the spread.

## 3. Leads

Read from the code, never measured. Expect some to be wrong. S-01 (two meanings of "small box") is closed for the TiVo: both answers already say small. It may still matter on boxes that allow 512 MB.

| # | Lead | Where | How to check |
|---|---|---|---|
| S-02 | Start-up work on the main thread before the first frame | `NuvioApplication.onCreate`; `startActivityServices` in `MainActivity.kt` | `startup-timing.txt`, a trace, `StrictMode` lines |
| S-03 | The Home key from another app: a process that was closed starts cold | `tv/core/launcher/LauncherHost.kt`, `LauncherAccessibilityService.kt` | time it with the app alive and with it closed by Android |
| S-04 | The guide redraws or reads too much per key press, most of all when an arrow is held | `tv/livetv/ui/LiveTvGuideScreen.kt`, `tv/livetv/mui/MuiGuide.kt`, `MuiLiveTv.kt` | a trace of a held arrow; count recompositions |
| S-05 | Pages whose own code never asks Performance Mode: title pages, and the backgrounds coloured from the artwork (Home and title pages, off by default) | `tv/ui/screens/detail/`, `tv/ui/components/artwork/` | frames with each Background Mode |
| S-06 | nuTube and Music have few lighter paths (nuTube's previews; Music's picture size and lyrics) and no journey | `tv/youtube/`, `music-tv/kotlin/com/nuvio/tv/music/` | the new journeys |
| S-07 | Memory grows over days, or Android closes the app while another one is open | `dumpsys meminfo` every hour | the 24-hour run |
| S-08 | Storage: pictures keep up to 200 MB and web answers 2 x 50 MB, whatever is free, next to the guide's database | `NuvioApplication.newImageLoader`, `tv/core/di/NetworkModule.kt`, `EpgDatabase.kt` | folder sizes after a week; behaviour with under 300 MB free |
| S-09 | Updates (guide, Sports, sync) land while someone is browsing | `BackgroundWork.kt`, `BackgroundJobs.kt`, `LiveTvRepositoryRefresh.kt` | frames on Home during a guide update, compared with none |
| S-10 | Timers and loops that run with nothing to do | `delay(` loops outside `BackgroundWork.awaitIdle()` | `top -H` with Home still for five minutes |

## 4. The work: one area at a time

Measure an area, find the cause, fix it, measure again, then go to the next. Don't measure everything first.

| Order | Area | Goal on the TiVo |
|---|---|---|
| 1 | **Remote:** press to highlight moved, on Home, the guide and Settings; held arrows | under 100 ms, 95 of 100 presses |
| 2 | **Guide:** opened with rows filled; scrolling it | under 1 s; under 5% slow frames |
| 3 | **Starting:** cold start, and the Home key, to a Home that takes presses | under 5 s; under 0.5 s |
| 4 | **Scrolling Home**, and the longest freeze while browsing | under 5% slow frames; under 300 ms |

For each area:

1. Measure five times: the middle value and the spread. Say which build and compile state. Two runs of the same build must agree within 10%, or fix the measuring first. For the guide and Home, once more while a guide update runs.
2. Take a trace of the worst case and name the cause with a file and line. "The page is heavy" is not a cause.
3. Make the smallest change that removes it. In this order: don't do the work; do it once; do it later; do it off the main thread; do it cheaper; and only then show less while Performance Mode is on.
4. Add a unit test when the fix is logic. Build once for several small fixes if each can still be measured by itself.
5. Measure again, and check on the box that the page still does everything it did, highlight and Back included.
6. Commit, update the log, and tell James in two or three plain lines.

Useful commands:
```
adb -s S shell dumpsys gfxinfo PKG reset          # then do the steps, then:
adb -s S shell dumpsys gfxinfo PKG
adb -s S shell am start -W -n PKG/com.nuvio.tv.MainActivity
adb -s S shell dumpsys meminfo PKG
adb -s S shell top -b -n 1 -H -m 20
adb -s S shell dumpsys package dexopt             # compile state
adb -s S logcat -s NuvioLiveTune StartupTiming MemoryBudget StrictMode
adb -s S shell cat /sdcard/Android/data/PKG/files/startup-timing.txt
```
Never use a benchmark run that reinstalls the app on real data (see Traps); `dumpsys gfxinfo`, traces and the app's own logs are enough to start with.

**After area 4, send James a short report and go on** with the second round, in this order: title pages, nuTube, Music, idle work and storage, memory over hours, playback start. Stop when what is left gains less than the noise, or needs James.

## 5. One log

`docs/BOX_SPEED_LOG.md`, kept current so a new session can carry on: where you are and the next step; the goals with before and after; one entry per cause; decisions made, and anything that needs James.

```
### S-0x Short title
- Status: open | fixed (commit) | tried, no gain (undone) | owner decision | not a problem (why)
- Target it affects:
- Steps to see it:
- Evidence: number, and the trace slice or stack that shows the cause
- Cause: file:line
- Change:
- Before / after (middle of 5, spread):
- Other effects: features, other pages, a faster box:
- Test:
```

## 6. The end

Run the quick checks and the full unit suite once, install the final build, go through Home, the guide, a title page, Sports, nuTube, Music and Settings on the TiVo, then give James a short summary: before and after, what mattered most, what didn't help, which decisions you made, what wasn't tested. Leave everything on the local branch.
