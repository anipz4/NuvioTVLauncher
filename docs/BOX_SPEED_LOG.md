# Box speed log

The plan is `docs/BOX_SPEED_PLAN.md`. Everything here is measured on the TiVo (`com.nuvio.tv.shared2`, Test profile),
on builds made with `second-tools/build.sh`.

## Where I am

Areas 1 to 4, the second round and the checks before merging are done (see "Checks before merging"). Nothing is pushed or merged. Two
numbers sit just outside their goal: scrolling the guide, 6% slow frames [5-7] (goal: under 5), and Settings, 95th 103 ms (goal:
under 100).

## How the numbers are made

- After every install the app is compiled the way a TV that has been left alone overnight has it
  (`cmd package compile -m speed -f`). James's own TVs do that by themselves.
- "Press to picture" runs from the app receiving the key to the picture being handed to the screen, plus one refresh.
  Android itself holds every Down press about 90 ms (its Back + Down shortcut); that isn't ours and isn't counted.
- Five runs each: the middle one, with the lowest and highest in brackets.
- Tools: `second-tools/suite.py`, `redo.py`, `fr.py`, `hold.py` (outside this repo). Traces: `build/box-speed/`.
- The guide uses a made-up playlist, served from the PC: 2,000 channels in 40 groups, 173,363 shows over three days
  (list 0.4 MB, guide 50.7 MB). It was on the Test profile only, and is removed.

## Goals

| Area | Goal | Before | After |
|---|---|---|---|
| Home, press to picture | 95 of 100 under 100 ms | middle 81 ms [80-84], 95th 103 [98-116], 89% under 100 | middle 68 [64-69], 95th 80 [75-86], 100% |
| Settings, press to picture | same | middle 97 [89-114], 95th 156 [136-258], 58% under 100 | middle 70 [68-75], 95th 103 [85-153], 90%; the build before 99 [78-103], 95% |
| Guide, press to picture | same | middle 97 [94-99], 95th 147 [136-158], 72% under 100 | middle 77 [74-78], 95th 100 [96-102], 91% |
| Guide, Down held | <5% slow frames | a new picture every 150 ms [117-150] | every 17 ms; 6% slow frames [5-7] |
| Guide opened from Home | under 1 s | 639 ms [608-725] | 356 ms [347-366] |
| Home, arrow held | <5% slow frames | 4% [3-6], longest page frame 127 ms [80-198] | 2 to 3%, longest 21 [19-158] / 51 [27-133] |
| Cold start to "Who's watching?" laid out | under 5 s | 2.8 s [2.7-3.0] | 2.6 s [2.4-3.5] |
| Cold start to a full Home, the pick included | under 5 s | not measured | about 4.4 s: 2.6 s, then 1.8 s after OK |
| Longest freeze while opening pages from the side menu | under 300 ms | nuTube 408 and 592 ms, guide 299 to 315 | 186 ms (nuTube); guide 179 |
| Home key with the app alive, to its first picture | under 0.5 s | not measured | 0.09 s [0.09-0.21] |

### The final build, measured again on 2026-12-31 (five runs each)

- Home: middle 62 ms [59-69], 95th 82 [69-101]; 1% slow frames; arrow held 5% [2-6].
- Settings: middle 68 [63-72], 95th 82 [74-138].
- Guide: middle 88 [87-92], 95th 102 [98-107], 86% under 100 ms; Down held 6% slow frames [6-8]; opened from Home and filled in
  409 ms [366-1061]. Slower than in the table, but not from a change: the build from before S-08 (r4), put back on the same morning,
  gave 91 [89-94] and 104 [102-105], where it gave 77 and 100 the evening before. So the box itself moves these by about 10 ms from
  one session to the next, and the guide is at its goal, not safely under it. The unchanged code wasn't measured again that morning.

## Causes

### S-01 The guide builds a cell for every show of the day
- Status: fixed
- Target it affects: guide, press to picture and Down held
- Steps to see it: open the guide, hold Down
- Evidence: 20 repeats took 1,439 ms, of which 902 ms was measuring and 646 ms building new rows (`base-guidehold-1`)
- Cause: `livetv/mui/MuiGuide.kt`, the row's `for (p in inWindow)`: a focusable cell for each show of the whole time
  window; the ones off screen only skipped their text
- Change: only the drawn hours get cells, plus the show you are on and the one you are headed for
- Test: `GuideRowCellsTest`
- Numbers (with S-02): Down held, a new picture every 17 ms instead of 150 [117-150]; press to picture, 95th 103 ms [99-109]
  instead of 147 [136-158]. The keys no longer pile up
- Checked on the box: Right far ahead, Down and Up there, fast-forward, page down, rewind, Back to now, the groups list

### S-02 The Glass theme works its gradients out again for every frame
- Status: fixed
- Target it affects: every page and panel in Glass: Settings, guide, menus
- Steps to see it: Settings, move down the list on the left
- Evidence, each layer switched off or changed on its own (two runs each, graphics chip per frame, middle):
  as it is 45 ms; page painted once 32; panels painted once 26; both 14-15. Guide: 24 to 12 ms with both
- Cause: `ui/components/SkinSurfaces.kt`, `skinPanel` and `pageBackground`: up to six gradients over the whole screen, per frame
- Change: `PaintedOnce.kt`: painted once per size into a small picture, which is then only drawn
- Numbers: Settings, graphics chip per frame 18 ms instead of 45; late pictures 3% instead of 78%
- Other effects: compared with the old look, no pixel is more than 3 of 255 steps different

### S-03 Live TV's network client is made while the app starts, on the main thread
- Status: fixed
- Target it affects: starting
- Evidence: simpleperf of a cold start: 11.5% of the main thread's samples in `OkHttpClient$Builder.sslSocketFactory`,
  nearly all reading the TV's certificates
- Cause: `livetv/data/LiveTvRepository.kt`, `playlistClient` (its forgiving TLS makes OkHttp read every certificate)
- Change: made on first use, which is a download, off the main thread
- Numbers (with S-04): "Who's watching?" laid out at 2.6 s instead of 2.8 (five starts each)
- Tests: `XtreamArchiveTest` and `XtreamCategoryFallbackTest` put their pretend network in the new field

### S-04 The glow behind "Who's watching?" is painted by the processor at half size
- Status: fixed
- Target it affects: starting, Home's Apps row glow
- Evidence: 12% of the main thread's samples in a cold start, inside one frame of about 490 ms
- Cause: `ui/components/ThemeGlow.kt`, `dimGlow`
- Change: an eighth of the size each way; the glow is soft, so it is stretched back
- Numbers: with S-03

### S-05 Appearance and Sidebar in Settings are built in one go
- Status: fixed
- Target it affects: Settings, press to picture
- Steps to see it: Settings, move down the list on the left past Appearance or Sidebar
- Evidence: opening either held the page's thread for 280 to 350 ms; every other section takes 60 to 160
- Cause: `ThemeSettingsScreen.kt` (six cards in one scrolling column) and `SideMenuSettingsContent.kt` (all rows are one list item)
- Change: `SettingsPartsBuilt.kt`: what the screen shows is built first, the rest a part every two frames. All at once when
  the page opens further down, on a searched setting, or gives the highlight back to a picked style
- Test: `SettingsPartsBuiltTest`
- Numbers: press to picture, 95th 99 ms [78-103] with S-02 in, 120 [105-285] with only S-02, 156 [136-258] before
- Checked on the box: both pages to the bottom, a pop-up and back, Back to the list

### S-06 Up and Down in the guide wait a frame before they start
- Status: tried, no gain (undone)
- Cause: `GuideRowSteps.move` waits for a frame, so that held keys lay out one row per frame at most
- Tried: a row already wholly on screen got the highlight straight away
- Before / after: press to picture, 95th 103 ms [99-109] / 105 [100-108]; Down held got worse, a picture every 33 ms instead of 17

### S-07 Compose sorts the whole hidden accessibility tree after every change
- Status: fixed
- Target it affects: every page, whenever any accessibility service is on. Nuvio's own Home-button service counts, so
  that is every box where Nuvio is the launcher (on the TiVo it is Projectivy's)
- Evidence: 23% of the page thread's samples while moving in the guide were in `checkForSemanticsChanges`, 4 to 5 ms two or
  three times per press
- Cause: `AccessibilityTreeGate.kt` hides the tree with `clearAndSetSemantics`, but Compose's `SemanticsSort` reads
  `SemanticsNode.children`, which includes what is hidden; it runs as soon as the list of services isn't empty
- Change: while only harmless services run, Compose's own list of services is emptied, so it does none of this. TalkBack or any
  other service gets everything back at once
- Numbers: that work went from about 0.3 s of the page's thread per 14 s run to nothing (guide and Home); guide, overrunning
  frames 16% [15-19] instead of 28% [26-35]; press to picture, 95th: guide 100 ms instead of 103, Home 80 instead of 84
- Test: `AccessibilityTreeGateTest` (fails if a Compose update renames the field; the app then only loses the speed-up)

### S-08 Live TV makes its video player while the page opens
- Status: fixed
- Target it affects: opening the guide, the longest freeze
- Evidence: 9% of the page thread's samples in the 1.6 s around opening Live TV for the first time; one frame of 299 to 315 ms
- Cause: `MuiLiveTv.kt`, `vm.playback.attach()` calls `buildPlayer` before anything plays
- Change: `attachLater` (`LiveTvPlaybackEngine.kt`): made a second after the page is up, or by the first channel played
- Before / after: longest frame on the first open 299 to 315 ms / 145 to 179 (three starts each); guide opened again, 385 ms
  [375-430] / 356 [347-366] until its rows are filled
- Test: `PlayerAfterPageTest`. On the box a channel plays when it is picked at once and when it is picked later

### S-09 nuTube starts Android's web engine just as its first cards would come
- Status: fixed
- Target it affects: the longest freeze, nuTube's first cards
- Evidence: `WebViewChromium.init` holds the page's thread for 408 and 592 ms, 0.6 to 2.4 s after OK
- Cause: `YouTubeViewModelBrowse.kt`, `ensureLoaded` warms the TV client up at once; its token needs a WebView, which only the main
  thread can make
- Change: after the feed is on screen, one more second, and (Performance Mode) 5 s without a key. A video picked before then
  starts without it, as it already did when the warm-up wasn't done
- Before / after: longest frame while nuTube opens 408 and 592 ms / 130, 170 and 186

### S-10 Play reads every source's name with patterns, on the page's thread
- Status: fixed
- Target it affects: the longest freeze, starting a film
- Steps to see it: a title page, Play, with the sources already looked up
- Evidence: the page's thread ran 508 of the 570 ms after the sources were known; 47% of its samples in the 2 s around Play were in
  `DirectDebridStreamFilter.factsFor`, called by `StreamQualityRank.order`
- Cause: `core/debrid/DirectDebridStreamFilter.kt`, `hasToken` and the language and resolution patterns: about a hundred regular
  expressions per source
- Change: a plain search for the word with nothing against it. Ranking and lists stay the same
- Before / after: sources known to source picked 0.54 s [0.51-0.72] / 0.20 [0.19-0.25], the same source each time. The film itself
  starts no sooner: video decoder at 2.06 s [1.96-2.55] / 2.08 [2.00-2.75]; the rest is the network and the player
- Test: `StreamTokenTest` (20,000 made-up names against the old patterns)

### Second round: looked at, nothing to fix
- Title pages: texts 0.3 s after OK (0.5 the first time), longest frame 114 ms, a press shows in about 65 to 80 ms.
- nuTube: press to picture 95th 73 ms, 2% slow frames. First video after a fresh start, on a card not looked up ahead, picked within
  6.6 s of opening the page: decoder after 3.0, 3.9, 4.0 and 4.3 s before S-09, 2.0, 2.1, 2.4 and 3.0 after. Picked later (7.5 to 9 s):
  2.6 to 2.9 s; not measured before S-09. The card already looked up: about 1 s. Once, with S-09, a lookup took over 13 s; it didn't
  come back in the 14 timed starts after it. Explained and fixed since: see "Checks before merging".
- Music: 95th 84 ms, 6% slow frames; one frame of 264 to 274 ms when it opens.
- Idle: Home 13% of one core (the big picture changes by itself), the guide with a channel playing 10%, in the background 3%.
- Storage: pictures and web answers can take 300 MB at most, in the cache folder that Android empties itself when space is short.
- Memory: an hour of walking through nine pages: 284 to 366 MB after each round, no climb; one activity, 145 to 166 threads.
- Live channels: the running decoder is used again, 0.35 s after OK (one switch, playlist on the PC).

### Not a problem
- After picking a profile Home holds the page's thread for about 0.45 s. The launch animation plays over it on its own thread and
  surface, so nothing is seen to stop. Home is full 1.8 s after the pick.
- The first time a page is shown after an app update, the graphics driver compiles its programs (Sports: one frame of 0.3 s). Android
  keeps them: on the next start Sports had no frame over 0.14 s.
- While a guide update runs: guide 95th 114 ms, Down held 17 ms per picture; Home 95th 78 ms, 2% slow frames.
- Home's full-screen layers (three backgrounds, the shade, the top bar's shade): with all of them off, 13 ms per frame
  became 11, and the press times didn't change. Left as they are.
- Settings already waits until the highlight rests (250 ms) before it builds a section's page.

## Checks before merging (2026-12-31)

### Does a video still start as fast?

**Corrected on 2026-12-31, afternoon.** This table first gave "OK to first picture". That was wrong for nuTube and films: the script took
the first thing drawn on the video's surface, which often is a blank from before the video decoder exists (in all 21 film starts). The
rows below are now from OK to the moment the video decoder is made, taken from the same runs; the first real picture follows it. The
channel rows were counted from the decoder's reset all along and are to the first picture. The script is fixed for the runs with
Performance Mode off.

Unchanged code against this branch, on the same day and in turns, both compiled the same way, Performance Mode on (Automatic).
Seconds: the middle one, with the lowest and highest in brackets. nuTube videos from History, the same three for both; "after 3, 8,
15 s" is a card not looked up ahead, that long after the page opened.

| Start | Starts each | Unchanged | This branch |
|---|---|---|---|
| nuTube, fresh start, first card at once | 8 | 3.02 [2.19-4.10] | 1.06 [0.87-1.42] |
| after 3 s | 8 | 3.63 [2.52-3.76], one never came | 2.01 [1.96-2.22] |
| after 8 s | 8 | 3.91 [3.03-4.13] | 2.71 [2.04-3.06] |
| after 15 s | 8 | 3.85 [3.01-4.07] | 2.91 [2.62-3.01] |
| 3 s on the card, then OK | 8 | 1.11 [0.86-1.19] | 0.80 [0.76-0.85] |
| the next video right after the first | 8 | 1.56 [0.84-2.15] | 1.32 [0.78-2.12] |
| a resumed video | 8 | 0.82 [0.71-1.12] | 0.77 [0.72-0.85] |
| 5.1 preferred: first card at once | 8 | 2.75 [2.28-5.30] | 2.46 [1.98-4.33] |
| 5.1: after 3 / 8 / 15 s | 8 | 3.04 / 2.81 / 2.64 | 2.60 / 2.62 / 2.31 |
| film, Play on its title page | 6 | 3.12 [2.82-3.41] | 2.16 [1.92-2.65] |
| another channel, 1 s after the guide opened | 8 / 10 | 0.55 [0.51-0.62], 2 gave no time | 0.54 [0.49-0.60] |
| another channel, 6 s after | 8 / 10 | 0.64 [0.57-0.94] | 0.54 [0.50-0.61] |

- Over 5 s or never: 2 of the unchanged code's starts (one never came, one had its decoder at 5.30 s), 1 of this branch's (decoder at
  1.06 s, but no picture before 5.43 s, see "Still open").
- Another channel after 1 s: 2 of the 8 unchanged starts gave no time, so its numbers are of 6. Neither was a slow channel: the test
  server saw only the channel already starting asked for. The guide had opened with the highlight on its first channel instead of the
  one playing, or OK came before Down had moved it: see 1bbaea7585 under "Decisions". The script now waits 0.6 s between the two.
- These are for the build of 811a33c95c. The guide fix came after it; on the final build one start each gave 0.92, 1.65 and 2.36 s
  (measured the old way, so to a blank or a picture).
- **The lookup of over 13 s, explained.** Each lookup waited for YouTube's player script, and a version the app hasn't seen takes the
  box 10 to 16 s to work through. It is chance: YouTube changes the version. The unchanged code has it too (the start that never came
  is one). Three starts of the builds before the fix had it (decoder at 12.79 s, one never came; with 5.1, decoder at 11.22 s on the build in between).
  Fixed in 6aa43d26e2 for a start without 5.1, which doesn't need the script: none in the 42 starts at once or after 3, 8 and 15 s
  since. With 5.1 or Dolby preferred the script is needed, so it can still happen there, as before.
- S-09 made a 5.1 start wait for the first cards for nothing (decoder at 3.10 s [2.82-5.64], four starts): undone for 5.1 in 811a33c95c.
- S-08 and S-09 stay.
- "Opens the guide and waits for its own channel" gave no usable times: the test closes the app while a channel starts, and the app
  then rightly doesn't start that channel by itself.

### With Performance Mode off, and series

Same day, TiVo, both compiled the same way, in turns. Seconds from OK to the first real picture: the middle one, lowest and highest in
brackets. "Before the fix" is the build of a526c4c19d, "now" the one of 39d7556832 (six starts, not in turns with the others).

| Start, Performance Mode off | Starts each | Unchanged | Before the fix | Now |
|---|---|---|---|---|
| nuTube, fresh start, first card at once | 8 | 7.59 [6.69-none] | 8.23 [4.90-10.12] | 4.05 [1.20-19.60] |
| after 3 s | 8 | 4.66 [4.06-none] | 6.25 [3.51-7.40] | 3.64 [2.73-5.71] |
| after 8 s | 8 | 3.70 [3.18-none] | 3.58 [3.35-3.88] | |
| after 15 s | 8 | 4.29 [3.20-4.62] | 3.34 [3.13-4.85] | |
| 3 s on the card, then OK | 8 | 1.24 [0.90-1.50] | 1.00 [0.93-1.33] | |
| the next video right after the first | 8 | 1.80 [1.04-2.74] | 1.71 [0.98-3.48] | |
| a resumed video | 8 | 1.48 [1.14-2.01] | 1.10 [0.95-1.23] | |
| film, Play on its title page | 6 | 4.00 [3.28-5.39] | 3.60 [2.53-5.09] | |
| series, Play on its title page | 6 | 4.07 [3.77-4.35] | 2.88 [2.74-3.02] | |
| another channel, 1 s / 6 s after the guide opened | 6 | 0.47 / 0.46 | 0.46 / 0.45 | |

- "none": four unchanged starts had no picture when the script stopped looking, after about 12 s. The app was still waiting before its
  question to YouTube; why isn't known.
- **After 3 s was slower, through 59167bba40, and is fixed (39d7556832).** The token wasn't ready yet, so a video resumed past its first
  minute started on links YouTube refuses: 5 of 8 starts, none of the unchanged code's. Such a video now waits for the token. None of
  the 26 starts timed since was refused.
- Two of the "now" starts took 18.7 and 19.6 s: YouTube's player script was a version the box hadn't seen (see above). The second
  question after a refusal needs that script as well.
- **Next Episode:** nine unchanged 6.45 [6.08-8.14], eleven of this branch 7.05 [6.13-7.98], both settings together. The player is made
  after about 4.5 s in both; what differs is how fast the stream's server answers, quick or slow on either build.
- **The same two starts with Performance Mode on.** The token waited until the remote had been still for 5 s, so that fix alone gave 6.58
  [1.38-6.90] at once and 4.58 [2.06-6.30] after 3 s (three each). Now it is made as soon as the highlight rests on a video that will
  need it: 4.08 [1.42-7.34] and 3.68 [3.11-5.09] (four each). Unchanged code, earlier that day: at once, playing for good after 5.2 to
  7.8 s (four); after 3 s, decoder made at 3.63 (eight), against 3.39 now.
- **Series with Performance Mode on**, three each: Play 3.98 [3.78-4.06] / 2.88 [2.76-2.89].

| Buttons and pages, Performance Mode off | Unchanged | This branch |
|---|---|---|
| Press to picture, middle: Home / Settings / Sports / nuTube, ms | 72 / 105 / 142 / 66 | 72 / 70 / 108 / 64 |
| Press to picture, guide (two rounds), ms | 83, 96 | 91, 91 |
| Longest freeze, arrow held on Home / Down held in the guide, ms | 68 / 69 | 76 / 28 |
| Guide opened from Home (two rounds), ms | 361, 382 | 392, 345 |
| Cold start, TotalTime, ms | 1467 | 1508 |
| OK on the profile to a full Home, ms | 2153 | 1795 |

- One round of three runs each (the guide two), fewer than with Performance Mode on: James asked for a shorter run.
- Longest freeze opening a page from the side menu: nuTube's web engine 383 / 390 ms; it now comes after the first cards, not among them.
- Looks, side by side: Home, expanding posters, panels, guide and title page the same. No trailer played in the pictures of either build.

### Looks and layouts

- Glass, unchanged against this branch, full-size pictures laid over each other: Settings, its panels and Addons differ by 3 of 255
  at most; card menu, title page and guide menu show the same corners and edges. With the contrast raised five times the unchanged
  build has faint stripes in the big gradients and this one a fine grain. The Settings list can rest up to 5 pixels lower or higher;
  it does so between two runs of one build as well.
- Home in Grid, Classic and Modern, and the Classic theme: opened, moved through, card menu, title page and back. All fine; Modern and
  Glass are set again.
- Guide: far ahead, Back to now, groups, search, channel numbers, and an update that replaced the show under the highlight.
  **Found and fixed (a526c4c19d):** Back from hours ahead stopped at a later page without a highlight. The unchanged code does that too.
- Phone (the build of 6aa43d26e2): Home, Appearance and Menu Bar to the bottom, guide, a channel, title page, nuTube, Music; a paused
  video goes on with picture and sound after 30 s away. On the final build only the start, Home and Live TV without a playlist were
  opened again.
- After every install: no "failed to verify", no crash.

### Tests

- Quick checks (the ones GitHub runs, and the check scripts' own 66 tests): all pass.
- All tests on the final code: 10,450, of which 34 skipped and 1 failed: `LoopbackAdbSetupTest`. It plays a TV on this PC's port 5555
  and counts connections; the PC's own adb looks for emulators there every 1.3 s (seen with no test running). Run again at 12:49
  with only one other test class it failed the same way (expected 2, was 4). It passed in the full run an hour before, and nothing
  of this branch touches it. In that run `LiveTvMenuProfilePreferencesTest` failed instead: Windows
  had a temporary file locked; it passed in this one and alone.
- `CollectionItemPreviewTest`: two tests failed when another page's test ran before them in the same process; changes made in the
  test weren't passed on to the page. Fixed in the test (bc0b3e3350); both pass in the full run.

### Still open (in the unchanged code too, left alone)

- A nuTube video resumed past its first minute, picked first after a fresh start, stopped for 3 to 4 s in the unchanged code: fixed in
  39d7556832. On a player script the box hasn't seen it still takes up to 20 s.
- After Back from hours ahead the guide's left edge can sit an hour or more before now, with the highlight in its place.
- On the phone, "Press OK to open Live TV settings" on an empty guide does nothing when tapped.

## Decisions

- Guide: Back from hours ahead, and a new group picked from there, keep the highlight (a526c4c19d). Not a speed change, and noticeable.
- Guide: when the last channel starts by itself just after the guide opened, the highlight goes to it, unless it was moved (1bbaea7585).
  It stayed on the first channel now and then, in the unchanged code too; making the player later (170c72eb0d) may have made it more common.

## Not tested

- Discover's picks: this local build has no TMDB key (TMDB answers 401), so the page is empty on it.
- Memory over days, and Android closing the app while another one is open: only one hour was run.
- Home in the Classic and Grid layouts, and the plain Classic theme: looked at, not measured.

## Needs James

Nothing.
