# The Lab — changelog

## v1.62
- New plan: Lean 6 · Women's Cut — for someone new to the gym: 4 × 45-min lifting days of dumbbell and bodyweight work (five exercises each), 2 easy cardio days, Sunday off; 3 dumbbell lifts progress by load, the rest by reps; deload W4, rep re-test W6. Picking it sets cut nutrition for a smaller body (2.0 g/kg protein, lower carb tiers).
- Plans can now carry their own nutrition defaults; switching plan applies them (or the engine defaults).

## v1.61
- Garmin Index scale import: 90 days of weight and body fat from Health Connect on every pull (Android); Garmin Connect weight CSV import on the web. Scale readings feed the KG tile, the goal bar, Progress → Bodyweight (daily line, 7-day trend, lean mass, ETA, rate verdict) and the Sunday check-in's quick fill.
- Log weight never overwrites a scale reading.
- Cardio add-on: pre/post-lift Zone 2 minutes (bike, stairmaster, row, incline walk, ski erg) as blocks on Today and in the flow. Target date on the goal: needed kg/week vs the 7-day trend, on pace / behind.

## v1.60
- Fix: Setup crashed on the Hyrox plan (the best-set helper defaulted to a squat the plan does not have); unknown lift ids can no longer crash any screen.
- Emulator gate now captures Setup, Progress, Fuel and Library on the Hyrox and Full Body plans too.

## v1.59
- Today is a dashboard: glance strip (readiness, sleep, weight with weekly trend, burned, steps — each with a 7-day sparkline), this week as seven dots, a one-line verdict, the session with clock times from your training start, fuel with what's left, yesterday with Share, quick actions (pull the watch, morning check, log weight, share) and the bodyweight goal with ETA and this week's main-lift targets.
- "Can't do it today?" on the session card: replace the run or conditioning, ease off, or skip the day (counts as missed).
- Log weight from Today; the weight log feeds the KG tile and the goal bar.

## v1.58 — Verified end to end
- Today: the session first; fuel card carries eaten / target, the three macros and the day's burn; readiness sits on the session card. Watch pulls show a spinner in the button and the outcome in the button — no sentences.
- Fixed from the emulator pass: welcome screen said "The Wolf"; history trend bar drawn for a single session; Readiness card buttons wrapping; check-in and Setup copy cut; "+0%" PR noise.
- Pipeline: build → emulator (60 screens and states, dark and light, crash check) → release. Nothing ships unless the pass is green.

## v1.57 — Overhaul
- Navigation: a bottom bar (Today · Train · Fuel · Progress · More) replaces the hamburger menu. The top bar carries the page and one line of context (date and week, plan, goal and bodyweight); the duplicate page titles inside each tab are gone.
- Section headers are small caps labels, not second headlines. Cards are flatter and tighter.
- Cut: explanatory lines under the burn tiles, readiness sources, "TAP TO LOG / TAP TO EDIT" hints (rows show ✓ or n/m instead), the replace-chip rows (now behind "Can't do it today?"), plan descriptions once selected, duplicate goal/bodyweight/calorie lines on Fuel, "+0%" PR noise. The progression tables fold by default.
- Both themes checked: the emulator run captures light mode too.

## v1.56 — Share card tells the truth
- Share card: the session's own date (not today's), no mid-phrase truncation ("Stairmaster · replacing …" over "Mobility" read as the wrong swap), and every Share button — summary, Train, History — uses the watch record and session. A replaced run reads "Stairmaster (for the run)". Bodyweight/mobility items show ✓, not a rep count.
- Copy tightened across Fuel (one takeaway, one protein box), the replacement card, the summary footers, the Garmin and Health Connect notes, and the what's-new card.
- Review infrastructure: the emulator run now renders the share image itself, so the card is checked, not inferred.

## v1.55 — Visible
- "New in this version" card at the top of Today after every update: what changed, and the one button it needs (Connect Health Connect / Allow steps & calories). Dismiss with Got it.
- If Health Connect was connected before 1.50, the steps & calories permission was never asked for and today's burn stayed empty. Today now asks for it directly.
- Screenshots: every build now captures Today, Train, Fuel, Progress and Setup on an emulator (Actions → Screenshots), so changes are shown, not described.

## v1.54 — Health Connect where you need it
- Connecting Health Connect was only possible from a card under Progress, so the watch data, today's burn and "Pull from the watch" never appeared. Now: a one-time prompt on Today, a Connect button under Fuel targets, on the replacement card and on the session summary. Partial permission grants are accepted; connecting reads everything once and reports what it got.

## v1.53 — Run days get a real card; today's burn
- Workout-complete and the share card on a run or cardio day: the run (or its Stairmaster/bike replacement) is the headline, the tiles are minutes · avg HR · kcal · km, and sets/kg/PRs only appear when there was real lifting. Mobility-only finishers no longer show "1 set · 0 kg".
- One shared replacement card on Today, Train and the session flow (the Train tab still had the old pace card), with a "Pull from the watch" button that reads Health Connect on the spot.
- Today's burn (Android): kcal burned so far, the active part, and steps — the phone's steps and the watch's workouts merged by Health Connect — on Today and under Fuel targets, with the eaten-vs-burned takeaway. Needs the steps and calories permissions: the Readiness card offers "Allow steps & calories".

## v1.52 — Health Connect fix
- Activities from Health Connect were silently dropped when the calories permission (new in v1.50) hadn't been granted. Calories are now read separately, so the activity always comes through; the Readiness card offers "Allow calories" when that permission is missing.
- Refresh now says how many activities it pulled, or that there were none to pull.

## v1.51 — Replacements are time, not reps
- Replace the run with Stairmaster / bike / row / SkiErg and the step becomes a time card: the run's minutes at a steady heart rate (Zone 2 shown), logged as minutes + avg HR — no pace targets, no "reps / times" box. Rest = run skipped.
- The watch fills it: importing the Garmin activity (or Health Connect on Android) on a replaced day logs the minutes, HR and distance automatically; a "From the watch" button does the same from the session card.
- Replaced days are left out of the run-pace analytics and interval verdicts, so a Stairmaster never scores as a slow run.

## v1.50 — The watch owns the card
- The share card and the workout-complete screen now take their numbers from the watch when it recorded the day: minutes, average HR, calories, then kg lifted (or km for a run day), with sport, time, max HR and distance along the bottom. Without a watch record it shows what the app counted, and says how to fill it in.
- Garmin import keeps every activity, not just runs: a strength, HYROX or cardio activity attaches to its day (longest of the day wins). FIT, TCX and the Activities CSV now carry calories and max HR.
- Android Health Connect pulls every exercise session (strength, HIIT, rowing, cycling, walking too), with calories and max HR.

## v1.49 — Finished, not half
- Edit day: change any exercise's sets × reps and rest (blank = as planned). Applies every week of the plan; main lifts keep their loads.
- Interval verdicts now cover every rep length — 400 m, 600 m, 4-minute reps — not just the kilometre.
- Readiness without a watch: a 20-second morning check (sleep, resting HR, optional HRV, soreness) on Today scores the day on iPhone and on Android without Health Connect; after three mornings it learns your baseline.
- Food search falls through to Open Food Facts when the built-in list has fewer than three matches; results add as 100 g foods and are kept for next time.

## v1.48 — Charts you can read
- Every chart rebuilt on one system: y-axis with gridlines and units, week labels, every point labelled with its value, a bold legend, a labelled target line. Bodyweight, estimated-1RM per lift, run pace, volume and training load.
- Showing up: weekday rows, month labels, today outlined; planned days are drawn — green when trained, amber outline when missed, dashed when still ahead — with a legend that says so.

## v1.47 — Swap anything, replace a run
- Swap: the guide's Swap section now searches all 953 library exercises, not just the preset alternatives. Logs stay under the plan's slot.
- Replace a run or conditioning block for today: Stairmaster, Bike, Row, SkiErg, Elliptical, Walk, Swim (or Rest) — one tap on the run card in Today's flow or on Train. The day shows "Stairmaster · replacing the run", the same time/HR log applies, Undo puts the plan back.

## v1.46 — The Lab
- The app is now called The Lab (home-screen name, title bar, widget, backups, exports). Your data, logs and settings carry over untouched; backups made as The Wolf still restore.
- Repo moves to github.com/aw90620/The_Lab (rename it in GitHub Settings); library photos load from either address.
- APK is now TheLab-<version>.apk.

## v1.45 — Says what it means
- Every card with data now ends with one plain sentence about what the numbers mean for you: body map, showing up (was "Consistency": each square is a day you trained, with planned-vs-done), PR timeline, relative strength, volume, run pace, estimated 1RM, bodyweight rate vs the 0.5–1% band, training load, the history month, and today's fuel pace.
- Lines are computed from your data and change tone (green = fine, amber = act).

## v1.44 — Less
Every page reviewed section by section; what wasn't earning its place went.
- Train: one line per exercise (load · sets × reps · progress) until you tap it; the Running reference now lives here, folded.
- Today: the ease-off prompt is a quiet link unless readiness says otherwise.
- Fuel: one search box with Scan / Recipe / Custom chips; the protein-floor line only appears after 18:00 when you're behind; Meals folded by default; the weekly macro table and Supplements are gone (Supplements now sit at the bottom of the Library).
- Progress: Sets-by-muscle removed (the body map has it); Expenditure, the Suggestion and Next cycle appear only when they have something to say; check-in shows this week plus past weeks; Garmin sits under History with a one-line "how"; the 5 km test boxes are gone; Race predictor folded.
- Setup: unselected plans collapse to a line; Start loads show start, increment and the W6 target with the recent-set helper underneath; nutrition g/kg and weekday tiers are under Advanced, folded; Appearance section removed (long-press the sun/moon for System); copy/paste backup removed.
- Library opens on "In your plans".
- Fixed: the top bar label stuck on the previous tab during a workout.

## v1.43 — Import, video, polish
- Import from Hevy or Strong: open their CSV export in Setup → Data. Sets come in under "imported" history, main lifts (squat, bench, deadlift, press, pull-ups, cleans…) match by name so PRs and relative strength carry over; everything else joins your library as custom exercises.
- Watch ▶ on every exercise guide: opens a video search for the movement.
- "Saved · N sets" toast when you leave a workout mid-way.
- One-time hint above Share on the finish screen.
- Fuel: "Log the whole day as planned" is always there; once you've logged something it becomes "Add the rest of the day as planned" and only adds the meals you haven't.

## v1.42 — Sims, bricks and laps
- Simulation logger on Hyrox sim days (W5 half, W6 full): a split for every run and station plus roxzone, each coloured against your budget, logged total, projected finish vs goal, and "where you'd gain most".
- Brick timer on brick days: station → run → next round with one tap each; every round's splits are kept and the total goes to the conditioning log.
- Garmin import on a sim day fills the run splits from the watch's 1 km laps.

## v1.41 — Hyrox Block
- Third plan: 6 weeks, Men's Open loads. Mon strength + station circuit, Tue race-pace run reps, Wed bricks (station + run), Thu legs and lunge volume with sled technique, Fri engine (SkiErg/row at race split + burpee broad jumps), Sat long run → half sim (W5) → full sim (W6).
- Everything builds: run reps and bricks go 600 → 700 → 800 → 900 → 1000 m; sled, lunge, wall balls and carries start at half distance and reach race distance by week 5.
- Hyrox targets card on Train: goal time → race pace, per-station budget, erg split, roxzone, with all 8 stations and Open loads. Goal time is in Setup (default 90 min).
- 8 new station exercises with diagrams and guides: SkiErg, sled push, sled pull, burpee broad jump, row, farmers carry, sandbag lunge, wall balls (+ trap-bar deadlift, front squat).
- Conditioning-only days now show their real duration and name in the day flow.

## v1.40 — Fold any section
- Every section header on Progress, Fuel, Train, Run and Setup has a chevron: tap to fold it away, tap to bring it back. Folds are remembered (and sync with your data).
- Full end-to-end check of the app: onboarding, day flow, workout (tick, rest, history, guide, resume, finish, share), day editor (drag, library), fuel, progress and analytics, library, setup, export, reload — 42/42 on the web build; Android compiled on the same code.

## v1.39 — Analytics
- Body map: front and back figure shaded by this week's sets per muscle.
- Consistency: 16-week day heatmap, active days and current streak.
- PR timeline: every time a main lift's e1RM beat your best, with the jump.
- Relative strength: e1RM ÷ bodyweight on squat, bench, deadlift and press against common standards, with the next band.
- Volume trend: hard sets per group (legs / push / pull / core) stacked over 8 weeks.
- Run pace by week, easy vs hard, from logged runs.

## v1.38 — The library
- 897 more exercises (public-domain free-exercise-db): photos of start and end position, muscles, equipment, level and step-by-step instructions, alongside the plan's own 56 drawn guides.
- Library section: search, muscle and equipment chips, "in your plans" / "full library" toggle.
- Add any library exercise to a day from the day editor; it keeps its photos and instructions in the workout.
- Photos are served from the web app and cached on the phone, so the Android APK stays small.

## v1.37 — History and drag
- Exercise history sheet: tap the exercise name (or HISTORY) in a workout, or History in any guide. One page per session, swipe between them, trend bars across the top, every set with e1RM and the PR marked.
- Day editor: hold ☰ and drag to reorder exercises; rows shift live.

## v1.36 — Feel
- Ticks spring, macro bars and the week ring animate, the rest banner slides in with a progress line.
- A PR gets its moment: pulsing gold "NEW PR" card the instant the set is ticked.
- Tap last time's numbers in the PREVIOUS column to fill the set.
- Today header: week ring (sessions done / planned) and streak of full weeks.
- New Library section: every exercise with diagram, muscles, search and muscle filter — tap for the guide.
- Charts: smooth curves, gradient fill, tap a point for its value.
- Readiness line now says which inputs it was built from.

## v1.35
- Share any past session: a Share button on the Train tab for any day with logged sets, and "Share this session" on the history calendar's day detail; the card carries that day's date
- Both platforms

## v1.34
- Ignited wolf for light mode too: the white wolf with burning eyes, an amber halo in the coat and embers; the finish screen and share card use whichever matches the theme

## v1.33
- Light-mode wolf keeps its orange eyes, matching the dark wolf

## v1.32
- New wolf pair: the richer black wolf is the dark master (icon, avatar, share, ignited variant regenerated); the white wolf with black eyes is light mode

## v1.31
- White wolf for light mode redrawn: fur-forward, the body lifted off a grey ground, black eyes and nose

## v1.30
- Light mode: a white wolf (from the same photo) is the default avatar and brand mark; a sun/moon button next to the profile switches light/dark in one tap
- Both platforms

## v1.29
- Done sessions stay editable: the summary has Edit sets (keeps it done) and Not finished yet (reopens it); reopening a done workout lands on the exercises with a SESSION DONE · EDITING banner and one tap back to the summary; the day's All done screen offers Edit the lifting and Reopen the day; Today's button reads "Day done ✓ · review or edit"
- Auto-advance no longer fires when you reopen a finished exercise to edit it
- Both platforms

## v1.28
- Ignited wolf redone: burning eyes with halo and flare, faint ember rim-light on the fur contours, drifting sparks, heat haze — the photo's detail kept intact

## v1.27
- The new wolf: launcher icon, default avatar, welcome, widget and web icons all cut from the same 1080 master
- Session complete: an "ignited" wolf (eyes lit, warm vignette — same photo, no loss of detail) heads the finish screen and is the share-card background when you have no profile photo; footer removed from the card

## v1.26
- Share card: your profile photo is the background; only the date, the session name, the four numbers and the top five lifts; avatars now stored at 1024 px so they look sharp there (re-pick yours once)

## v1.25
- Finish screen redesigned: Workout complete, four stat tiles (min · sets · lifted · PRs), one line per exercise with the best set and a PR badge, Share, Done. Finishing marks the session done; the rest timer is cleared
- Share card redesigned to match (wolf mark, athlete name, date, tiles, exercise list); on iPhone it goes to the share sheet as an image
- Both platforms

## v1.24
- Fix: the v1.21 database upgrade named the wrong table, so the app crashed on open for anyone upgrading with existing data. The migration is corrected; data is intact

## v1.23
- Startup hardening: a crash is written to a report and shown on the next open with a Share button; a database that fails to open shows the error instead of killing the app; the rest-timer restore can no longer block start-up

## v1.22
- Recipes: combine foods, set the portions it makes, save as one food per portion (Fuel → Add food → Recipe)
- First-open tour (four cards) and empty states on Progress
- Accessibility: check buttons are 48 dp with checkbox semantics, icon buttons labelled, visible focus and reduced-motion support on the web
- Both platforms

## v1.21
- Edit any day: reorder, remove accessories, add from the 45-exercise library or make your own (sets, reps or seconds, rest, muscles, diagram); main lifts stay. Logs and guide work for your exercises too
- Interval verdicts: Garmin laps (FIT/TCX file, or Health Connect laps) are scored rep by rep against the pace band — 4:18 ✓ 4:27 ✓ 4:41 ↓ — with a one-line read ("rep 1 too fast, then faded")
- Ease off today: one tap on a low-readiness day drops a set per accessory and swaps the hard run for easy; undo any time
- Timed sets ("45 s"): the big button runs the clock and logs the set itself
- lb display option (plan and logs stay in kg); race predictor (10 k / half / marathon from your 5 k); sleep debt on the readiness card
- Fix: web Progress had lost the sets-by-muscle chart
- Both platforms

## v1.20
- Workout mode: set table above the fold; warm-up, effort and notes fold under DETAILS; swipe left/right between exercises
- Bottom bar in thumb reach: ‹ · one big "Set N done ✓ · kg × reps" that logs the next set (supersets alternate) · ›; rest banner sits above it
- Today → Start goes straight into the workout when the lift is first
- Fuel: instant search with inline servings and one-tap Add; "Log the whole day as planned" when nothing's logged
- Quick check-in: one tap with weight (Health Connect when connected), week's sleep, protein from the log, neutral energy/soreness
- Haptic profile: tap / set / PR / rest over, with a Setup toggle
- Both platforms

## v1.19
- Fix: the workout reopened on exercise 1 after a set was done from the lock screen or the app was reopened — it now resumes at the first unfinished exercise (and the day flow at the first unfinished block)
- Rest timer rebuilt as one source of truth: survives the app being killed, shows "Rest over · Go" in the app instead of vanishing, 3-2-1 beeps and buzz fire by alarm so they work with the screen off, +30 s keeps the lock-screen Set done chain, display matches the notification to the second
- Workout: tap the EXERCISE n OF m header for the list and jump anywhere
- Train: "Start this session" on any day, so a moved or made-up day gets the guided flow too
- Web: rest timer survives a reload; same jump list and Start button

## v1.18
- Garmin runs arrive automatically on Android through Health Connect (exercise sessions with distance and average HR), each time the app opens; hand-logged runs are never overwritten. File import stays as the fallback and for iPhone

## v1.17
- Cloud sync (both platforms): encrypted backup to your own relay (sync-worker/, a free Cloudflare Worker); Sync now / Restore from cloud; auto-upload when the app goes to the background; Android and web backups interchangeable
- Health Connect (Android): sleep, HRV and resting HR from the watch → readiness score with advice on Today and in Progress; check-in soreness counts too
- Home-screen widget (Android): today's blocks with ticks and the day's calories

## v1.16
- In-session adaptation: a missed set drops the next set 5% (1–2 reps short) or 10% (3+), shown under the exercise and pre-filled
- Expenditure (Progress): burn/day estimated from Sunday weigh-ins against logged food; target intake for the cut rate; one-tap carb change across all tiers
- Training load with acute:chronic ratio and a six-week bar chart
- Set history per exercise in the guide sheet; smoothed trend line on the bodyweight chart
- Fuel: recent-food chips (one tap repeats) and Copy yesterday
- Fix: web Progress tab error introduced in 1.15
- Both platforms

## v1.15
- Progress photos: upload or take, dated and tagged with the latest check-in weight, compare any two side by side, notes, delete
- History calendar: month grid (green done, amber partly logged, blue dot = run); tap a day for what was logged
- Garmin: import FIT / TCX / GPX / Activities CSV — each run lands on its date's session (time, km, avg HR); export the week's planned runs as a calendar (.ics) with the targets
- Food barcode scan (camera) with Open Food Facts lookup → custom food per 100 g; manual code entry fallback
- Both platforms

## v1.14
- Exercise guide: tap any exercise name (or HOW in the workout) for a start→finish diagram, muscles, set-up, three cues, the common mistake, a demo-video search
- Swap an accessory for an alternative when the kit is busy (main lifts stay); your own note per exercise shows every time
- Progress: sets per muscle this week
- Both platforms

## v1.13
- Today condensed: the day's blocks in order + one Start button; Fuel shows only the day's calories and macros (tap for logging and the meal plan); run card and week stats removed
- Start opens a guided day: run (targets + log + Run done) → lift (workout mode) → conditioning/finisher → recovery, resuming at the first unfinished block, ending on a day summary
- Both platforms

## v1.12
- Today: a numbered plan for the day in order (run / lift / conditioning / finisher / recovery) with status, time and one-line detail; exercise list behind a tap; run card only when there is a run
- Train: the day's rationale folds behind "Why this day"; shorter notes in Setup
- Both platforms

## v1.11
- Profiles: your name and photo top-right (tap to open Setup); set in onboarding, edit in Setup → Profile. The wolf remains the app icon and the default avatar

## web 1.0
- The Wolf as an installable web app for iPhone (web/): same plans, engine (JS port with the same 37 worked-example checks), Today/Train/workout mode/Fuel/Progress/Setup, rest timer with beeps and auto-advance, plate calculator, Excel export, backup/restore compatible with the Android app and the HTML log; dark/light; deployed by GitHub Pages

## v1.10
- Set logging redone as one table per exercise in Train and workout mode: SET · PREVIOUS · KG · REPS · ✓, fixed-width boxes, no steppers; 17 sp / 46 dp inputs throughout

## v1.9
- Bigger inputs everywhere: 19 sp mono, 50 dp tall; workout sets are two-line blocks (set number and last week on top, full-width kg and reps steppers and a 56 dp tick below); Train rows have labelled columns and a 52 dp tick

## v1.8
- Rest notification is a live countdown on the lock screen with "Set done ✓" (logs the next set at target, starts the next rest) and "Skip rest"
- Beeps at 3-2-1 and a longer tone at go, in-app (toggle in Setup)

## v1.7 — less time on the phone
- Workout: screen stays on; − / + steppers on kg (lift step) and reps; 52 dp tick with a haptic; "All N sets as planned" one-tap per exercise; auto-advance to the next exercise when rest ends; finishing lifting marks the session done; workout survives rotation and backgrounding
- Train: finished exercises collapse to one line (tap to edit)
- Today: run logged inline (min or reps, km, HR), no tab switch
- Fuel: "Log as planned" on each meal
- Progress: only the current week's check-in is open; others collapse to a summary line
- Setup: toggles for auto-advance and keep-screen-on

## v1.6
- Appearance setting: Dark (wolf), Light (warm bone with amber), or System

## v1.5
- Wolf theme: near-black with amber accents, used in all system settings; amber rest panel, primary buttons and selected chips
- RIR removed from set rows
- Warm-up is one set: 60% × 5 (bar × 8 for light loads, bodyweight × 5 for pull-ups and chin-ups)

## v1.4
- Warm-up ramp per main lift (bar, 40/60/80%) with its own ticks, excluded from totals
- RIR per set in workout mode and Train; the plan's RIR target shows as the placeholder, and a set below target last week triggers the repeat-the-load hint
- Superset groups: A1/A2 (and tri-sets) shown together, sets alternate, rest label says what's next
- Workout summary on finish: time, sets, kg lifted, PRs, best set per exercise; share as image or text
- Progress: tap any lift for its estimated-1RM chart against the target line, plus volume per week

## v1.3
- Launcher icon: the wolf (adaptive + round + legacy); wolf mark in the top bar
- Navigation moved to a top-left menu with a dropdown of the sections; bottom bar removed
- Workout mode: session clock, last week's sets shown per exercise and under each set row in Train, PR flag when a set beats your best estimated 1RM, plate calculator on tap of the kg target, buzz when rest ends
- Today: sessions this week and full-week streak

## v1.2
- Full Body · 2 Runs + Engine encoded from Plan_v5_Full_Body_2Runs_Engine.xlsx: all 39 exercises with per-week sets/reps, effort and rest; 13 main lifts with the Progression sheet's loads (W4 deload = 90% of W3, W6 = W5 or TEST single); finishers that progress; hard-run and easy-run sessions per week; engine intervals and rig rounds per week; pace bands (easy, threshold, interval) from your 5 km time and max HR
- Plan format: loadSteps, deloadWeek, testWeek, per-exercise schedule, run/conditioning/finisher by week, why-this-day notes
- Train, Today and Workout show skipped exercises, test singles, finishers and the day's rationale

## v1.1 — The Wolf
- Renamed to The Wolf. Welcome screen lists the plans; pick one before onboarding
- Plans: Hybrid ATHX and Full Body Hybrid (from the macros plan's week structure). Plans are JSON; each keeps its own logs; macros follow the plan's day types
- Today tab: today's session with per-exercise rest, sets done and estimated time; Start workout; today's calories and macros with eaten progress and next meal; today's run with HR band and pace
- Workout mode: one exercise at a time, big target, ticks, full-width rest countdown with +30 s and skip
- Rest per exercise comes from the plan (main lifts 2:00 ATHX / 2:30 full body, accessories 1:00)
- Run tab folded into Progress; Setup gets a plan switcher and reset of tier overrides

## v1.0 — Phase 5
- Excel export (one sheet per day, Sunday, run progression, nutrition intake vs target, targets, check-ins, estimated 1RM)
- JSON backup: save file, copy to clipboard, restore from file or pasted text; erase all logs
- Import of the Six Week Hybrid Log web app's backup
- Reminders: Sunday check-in and backup nudge, creatine daily, caffeine Tue/Thu; rescheduled after reboot

## Phase 4
- Run tab: HR bands from max HR, progression table, suggested pace per week, 5 km test
- Progress tab: sessions grid, estimated 1RM table with % change, bodyweight chart with target line and projected date, Sunday check-in cards with protein from the food log, suggestions with Apply (carbs) and Switch to maintain, Start next cycle

## Phase 3
- Fuel tab: today's targets by tier with progress bars and protein floor line, food log with search, servings and custom foods, protein rescue and carb add-on tips after 18:00, meal timeline with grams per meal, week view with average and fat-share check, supplements with caffeine dose and seasonal vitamin D
- Bodyweight for macros comes from the latest Sunday check-in average once one exists

