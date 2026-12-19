# Hybrid Six Android app: build plan for Fable

Dec 19, 2026 · @AW

## Summary

Fable builds a native Android app (Kotlin, Jetpack Compose) that runs the 6-week ATHX hybrid programme and the Macros v2 nutrition model, with every target recalculated from a setup screen. The APK is built by GitHub Actions and installed directly on your phone, with no Play Store listing.

The app is built from three files:

| Source | What it provides |
| --- | --- |
| 6\_Week\_Hybrid\_ATHX\_Program\_1.xlsx | The training plan: 7 day sessions, sets × reps, conditioning, 3 weekly runs, run progression by week pair |
| Macros\_v2\_for\_Plan\_v5.xlsx | All nutrition: g/kg targets by day type, meal-by-meal split, 18-food list, supplements, weekly check-in rules, 13 references |
| Six\_Week\_Hybrid\_Log.html | The UX template: 5 tabs (Train, Run, Fuel, Progress, Setup), set logging, progression hints, estimated 1RM, xlsx export, visual style |

What you end up with: an app on your phone that shows today’s session and today’s macros, logs every set and run offline, adjusts calories from your Sunday weigh-in, and exports your log to Excel. Nutrition uses the Macros v2 method, re-tuned for a steady cut from 95 kg to a target of 87 kg on the ATHX week.

## Nutrition settings: cut from 95 kg to 87 kg

The app runs a moderate cut of about 500 kcal a day below estimated maintenance, aiming to lose 0.5–1.0% of bodyweight a week. That is the rate reviews of resistance-trained athletes recommend for keeping muscle while losing fat ([Helms et al. 2014](https://pmc.ncbi.nlm.nih.gov/articles/PMC4033492)).

It keeps the Macros v2 method, with protein fixed and carbs following each day’s training load. Most of the cut comes off the Moderate and Rest days, so the hardest sessions stay fuelled.

| Tier | Carbs (g/kg) | Fat (g/kg) | ATHX days | Why |
| --- | --- | --- | --- | --- |
| Very high | 5.5 | 0.8 | Tue | Push, VO2 max run and circuit: the hardest double session |
| High | 4.0 | 0.8 | Mon, Thu, Fri, Sat | Heavy lifting plus a run, conditioning block or ATHX |
| Moderate | 3.25 | 0.85 | Wed | Legs with only an 8 min easy bike |
| Rest | 2.5 | 0.9 | Sun | Recovery day |

- **Protein: 2.2 g/kg every day (209 g at 95 kg).** This is raised from the maintenance value because protein matters more in a deficit. It sits inside the 1.8–2.7 g/kg range advised for athletes cutting ([review of protein for weight loss in athletes](https://pubmed.ncbi.nlm.nih.gov/25014731/)).
- **Protein floor: 1.8 g/kg (171 g).** This is raised from 1.6 g/kg for the cut.
- **Maintenance estimate: 3534 kcal a day.** This comes from the ATHX programme’s own Nutrition sheet; the cut averages 3019 kcal.
- **Bodyweight: 95 kg now, 87 kg target.** Macros recalculate from each Sunday check-in average, so targets shrink as you lose weight.
- **Training time: 18:00, fixed.** **Deload: none,** as in the ATHX programme, with an optional deload-week switch in Setup.

### Timeline

At 0.5–1.0% a week, 8 kg takes about 9–18 weeks, roughly 12 at the midpoint. One 6-week cycle should take you to about 90–92 kg, so the app supports running the cycle again. A “Start next cycle” button carries your last completed loads forward as new start loads.

### When you reach 87 kg

Once a Sunday check-in average is 87 kg or below, the app offers to switch to maintenance. Then:

- Carbs go to 6.5 / 5.5 / 4.5 / 3.5 g/kg and fat to 0.9 / 0.9 / 0.95 / 1.0 g/kg (Very high / High / Moderate / Rest).
- Protein goes to 2.0 g/kg.
- The check-in switches to holding weight within ±0.5% over two weeks.

## Tech approach and getting it on your phone

Build it native, offline-first, with the APK compiled by GitHub Actions so neither you nor Fable needs Android Studio installed.

| Layer | Choice | Reason |
| --- | --- | --- |
| Language and UI | Kotlin, Jetpack Compose, Material 3 | Current standard for Android; Fable can write and test it end to end |
| Local data | Room (SQLite) for logs, DataStore for settings | Works with no signal in the gym; survives app updates |
| Background | WorkManager + notifications | Sunday check-in reminder, rest timer between sets |
| Calculations | One pure Kotlin module (`engine`) with unit tests | Every number in this plan is tested before any screen uses it |
| Build | Gradle, GitHub Actions workflow | Each push builds an APK; a tagged release attaches it to GitHub Releases |
| Signing | One fixed keystore stored as GitHub secrets | Updates install over the old version and keep your data. A new key each build would force an uninstall and wipe logs |
| Min Android | API 26 (Android 8.0) | Covers any phone from the last 8 years |

Installing: open the GitHub Releases page on your phone, download the APK, and allow your browser to install unknown apps when Android asks. Updates work the same way.

Sideloading rules are changing. Google now requires apps on certified devices to be registered by verified developers, starting in Brazil, Indonesia, Singapore and Thailand in September 2026 and rolling out globally through 2027 ([Google](https://support.google.com/android-developer-console/answer/16561738)). Three routes stay open for a personal app: a free limited-distribution developer account for a small number of devices, a one-time “advanced flow” on the phone that allows unverified installs, and installing over USB with ADB ([Android Developers Blog](https://android-developers.googleblog.com/2026/03/android-developer-verification.html)). The UK isn’t in the first wave, so a direct install should work today; Phase 5 covers the fallback.

Fallback if you’d rather not run a native build: wrap the existing HTML log in Capacitor. It’s faster but keeps the WebView limits (weaker notifications, storage that the system can clear).

## Setup: inputs and what they drive

First launch runs a short onboarding (about 2 minutes) that asks for the inputs below. Everything is editable later in the Setup tab, and every screen recalculates immediately.

| Input | Default | Drives |
| --- | --- | --- |
| Bodyweight (kg) | 95 | Protein, carbs and fat for every day type and meal; protein floor; weekly loss band; caffeine dose; pull-up 1RM |
| Target weight (kg) | 87 | Goal tracker, projected date, switch to maintenance when reached |
| Goal mode | Cut (switches to Maintain at target) | Which tier values and check-in rule apply |
| Bodyweight source | Latest Sunday check-in average | Once a check-in exists, macros use it instead of the setup value |
| Age | blank | Estimates max HR (208 − 0.7 × age) only if max HR is left blank |
| Max HR (bpm) | 190 | Zone 2 band (68.5–79% of max = 130–150 at 190, matching the programme) and hard-rep band (90–95%) |
| Current 5 km (m:ss) | 28:00 | Week 1 suggested interval pace |
| 5 km goal (m:ss) | 25:00 | Week 6 suggested interval pace |
| Plan start date (a Monday) | next Monday | Which week and day the app opens on |
| Protein (g/kg) | 2.2 cut, 2.0 maintain | Daily protein |
| Protein floor (g/kg) | 1.8 cut, 1.6 maintain | “Never finish below” warning on the Fuel tab |
| Carbs and fat g/kg per tier | Cut: 5.5/0.8, 4.0/0.8, 3.25/0.85, 2.5/0.9. Maintain: 6.5/0.9, 5.5/0.9, 4.5/0.95, 3.5/1.0 | Daily carbs and fat by tier |
| Tier per weekday | Mon H, Tue VH, Wed M, Thu H, Fri H, Sat H, Sun Rest | Which macro targets show on each day |
| Start load + weekly increment, per main lift | From the HTML log (e.g. squat 80 + 2.5, deadlift 100 + 2.5) | All weekly kg targets |
| Optional: a recent best set per main lift | blank | Suggests start loads: 75% of Epley estimated 1RM, rounded to 2.5 kg (1.25 kg for press and pull-up) |
| ATHX loads (treadmill km/h, DB snatch kg, KB swing kg) | blank | Shown in Saturday’s ATHX card |
| Deload week | Off | If set to a week, lift targets drop to 90% for that week and calories stay the same |
| Caffeine and supplement reminders | Off | Optional notifications |

Training time is fixed at 18:00 and is not a setting.

Main lifts with weekly targets: back squat, bench press, deadlift, weighted pull-up (added kg), standing overhead press, front squat, Romanian deadlift, power clean, push press.

## Calculation rules

Every number in the app comes from the rules below, all in one tested engine module. The worked examples use 95 kg and double as Fable’s unit tests.

### Daily macros

```latex
\begin{aligned}
\text{Protein (g)} &= \text{round}(BW \times 2.2) \\
\text{Carbs (g)} &= \text{round}(BW \times \text{tier carbs g/kg}) + \text{carb adjustment} \\
\text{Fat (g)} &= \text{round}(BW \times \text{tier fat g/kg}) \\
\text{kcal} &= 4 \times (\text{Protein} + \text{Carbs}) + 9 \times \text{Fat}
\end{aligned}
```

The formulas show cut values; maintain mode swaps in its own g/kg values. The protein floor is round(BW × 1.8), 171 g at 95 kg. The Fuel tab also shows the weekly average and fat as a share of calories, with a warning outside 20–35% on the weekly average.

| Tier (cut, 95 kg) | Protein (g) | Carbs (g) | Fat (g) | kcal |
| --- | --- | --- | --- | --- |
| Very high | 209 | 523 | 76 | 3612 |
| High | 209 | 380 | 76 | 3040 |
| Moderate | 209 | 309 | 81 | 2801 |
| Rest | 209 | 238 | 86 | 2562 |

With the default weekday mapping the week averages 3019 kcal, 209 g protein, 370 g carbs and 78 g fat (23% of calories). That is about 515 kcal a day under the 3534 kcal maintenance estimate.

### Meal-by-meal split

Each meal gets a fixed share of the day’s macros, from the Meal Timing sheet, on the fixed 18:00 training schedule. Rest days use the rest carb column. All rounding is half up, as Excel’s ROUND does. The app rounds each meal and puts any rounding difference on dinner, so meals always add up to the daily total.

| Meal | Time | Protein | Carbs (training day) | Carbs (rest day) | Fat |
| --- | --- | --- | --- | --- | --- |
| Breakfast | 07:00 | 18% | 20% | 20% | 25% |
| Lunch | 12:30 | 20% | 22% | 25% | 25% |
| Pre-training | 15:30 | 10% | 20% | 10% | 5% |
| Training | 18:00 | 0 | 0 | 0 | 0 |
| Straight after: shake + banana | \~19:15 | 14% | 13% | 0 | 0 |
| Dinner | 20:00 | 20% | 20% | 40% | 30% |
| Pre-bed | 22:00 | 18% | 5% | 5% | 15% |

The pre-training card shows carbs in g/kg against the 1–1.5 g/kg target. A Very high day on the cut at 95 kg gives 105 g, or 1.1 g/kg. On rest days the 15:30 and 19:15 slots show as snacks.

### Foods and supplements

- **Food list.** The 18 foods from the Food List sheet ship as built-in foods with their serving, protein, carbs, fat and “best for” note; kcal = 4 × (P + C) + 9 × F. You can add your own foods.
- **Tips.** The protein rescue (200 g Skyr + 1 scoop whey, about 45 g protein) and the +50 g carb add-ons show when you are behind target after 18:00.
- **Supplements.** Creatine 3–5 g daily; whey 1–2 scoops; caffeine round(BW × 3) mg about 60 minutes before hard-run days (285 mg at 95 kg; default Tue and Thu), with the sheet’s sleep caveat; vitamin D 10 µg daily, shown October to March only.

### Lift targets

- Weekly target = start load + (week − 1) × increment, for weeks 1–6.
- Back squat and bench: 5×5 in weeks 1–3, 5×3 in weeks 4–6. Deadlift: 4×5 then 5×3. Pull-up 5×5; overhead press, front squat and push press 4×6; RDL 4×8; power clean 6×3.
- Thursday speed bench: 8×3 at 62.5% of that week’s bench target, rounded to 2.5 kg. Thursday pull-up: 4×6 at Monday’s pull-up target.
- Accessories show the programme’s sets × reps with no kg target; box and broad jumps log reps only.
- Missed-rep hint: if any completed set last week fell short of its target reps, the card says “Repeat that load this week”.
- Ticking a set with empty boxes fills in the target kg and reps.
- Estimated 1RM = best completed set of the week, load × (1 + reps ÷ 30). For pull-ups, bodyweight is added to the load.

### Running

- Zone 2 = 68.5–79% of max HR, rounded (130–150 bpm at 190). Hard reps = 90–95% of max HR.
- Suggested hard-rep pace moves in equal steps from current 5 km pace in Week 1 to goal pace in Week 6. At 28:00 → 25:00 that is 5:36/km down to 5:00/km.
- Workouts by week pair, from Run\_Progression: Zone 2 45–60, 50–60, 60 min; VO2 max 6×3 min / 2 min jog, 7×3 min / 90 s, 5×4 min / 2 min; intervals 10×400 m / 90 s, 12×400 m / 75 s, 8×800 m / 2 min.

### Sunday check-in and adjustments

- You enter the week’s average morning weight (3–4 weigh-ins), average sleep, energy 1–5, soreness 1–5 and best performance. Average protein is filled in from the food log.
- The app compares this week’s average with the average two weeks earlier, because single weeks swing with water and glycogen. Week 1 usually drops faster from water and glycogen, so the first suggestion compares Week 3 with Week 1.
- **Cut band:** lose 0.5–1.0% of bodyweight a week. Over two weeks that is 1–2%: 0.95–1.9 kg at 95 kg, recalculated from current weight.
- If average protein is below the floor, the first message is “Fix protein first”.
- Losing slower than the band: suggest −200 kcal as −50 g carbs on Moderate and Rest days. Losing faster than the band: suggest +200 kcal as +50 g carbs on Very high and High days. Inside the band: keep it.
- **Maintain band** (after reaching 87 kg): ±0.5% of bodyweight over two weeks. Up by more: −50 g carbs on Moderate and Rest days. Down by more: +50 g carbs on Very high and High days.
- You tap Apply to accept a suggestion; it is never automatic.
- Fatigue rule (from the HTML log): energy 2 or lower, or soreness 4 or higher, two weeks running → suggest dropping one conditioning session and checking sleep and calories. If weight is also falling faster than the band, the +200 kcal suggestion comes first.
- The Progress tab shows bodyweight against the target line and a projected date for 87 kg from the last four weeks’ trend.

## Screens and features

The app keeps the HTML log’s five bottom tabs and its look, and rebuilds the Fuel tab around the macros model. The app opens on today’s week and day.

| Tab | Kept from the HTML log | New or changed |
| --- | --- | --- |
| Train | Week chips W1–W6 and day chips; session header with load pill; one card per exercise with big kg target, sets × reps, set rows (kg, reps, tick); missed-rep hint; conditioning and PM run cards with result fields; “Mark session done”; Sunday recovery checklist | Rest timer after each ticked set (default 2:00 for main lifts, 1:00 for accessories, with a notification); today’s macro tier shown in the header |
| Run | HR bands, current pace, progression table by week pair, suggested pace steps, Week 1 vs Week 6 5 km test | Zone 2 band calculated from max HR instead of fixed |
| Fuel | (replaced) | Today’s targets from the day’s tier: kcal, protein, carbs, fat, with progress bars from the food log; protein floor warning; meal timeline with per-meal grams on the 18:00 schedule; quick-add from the food list by servings; protein rescue and carb add-on tips; supplements card; week view of all 7 days with the weekly average |
| Progress | Sessions done per week; estimated 1RM table and % change for squat, bench, deadlift, pull-up, OHP; weekly check-in cards; suggestion card | Check-in uses the cut and maintain rules; Apply button for calorie changes; bodyweight chart against the 87 kg target line with projected date; “Start next cycle” button |
| Setup | Start loads and increments table with W1–W6 targets; you; ATHX loads; data export, backup, restore, erase | All the inputs in the Setup section above; tier per weekday; g/kg values; deload week; reminders |

Visual style: keep the template’s design. That is the concrete-grey page, one plate-red accent (#C3301D) for lifts, blue (#1D5C88) for running, Big Shoulders Display for headings and loads, IBM Plex Sans and Mono for text. It also has a dark theme that follows the phone setting. Large tap targets (at least 44 dp) for use mid-set with chalky hands.

## Data, backup and export

All data lives on the phone; there is no account or server. The plan content (sessions, exercises, foods) ships as bundled JSON so a future programme can be swapped in without code changes.

| Table | Key fields |
| --- | --- |
| Settings (DataStore) | All Setup inputs, tier per weekday, g/kg values, carb adjustments, start date |
| SetLog | week, day, exerciseId, setIndex, kg, reps, done, timestamp |
| SessionLog | week, day, done, conditioning result fields, run duration/distance/rep times/avg HR/notes |
| RecoveryTick | week, item (stretching, walking, mobility, sauna, sleep), done |
| FoodEntry | date, foodId, servings (custom foods have their own macros) |
| Food | name, serving, protein, carbs, fat, note, builtIn |
| CheckIn | week, avg weight, avg sleep, energy, soreness, best performance, suggestion applied |
| TimeTrial | week 1 and week 6 5 km times |

- **Excel export.** Same sheets as the HTML log’s export (one per training day, Sunday, run progression, targets, check-in, estimated 1RM), plus a Nutrition sheet of daily intake vs target. It is saved through Android’s share sheet or to Downloads.
- **Backup.** A JSON backup file can be saved and restored. The app also reminds you to back up at the end of each week, since uninstalling wipes local data.
- **Import from the HTML log.** The app reads the HTML log’s backup format (storage key `hybrid-athx-v1`), so any sets already logged there carry over.

## Build phases and acceptance tests

Fable builds the full product in six phases and stops after each one for you to install the APK and check the tests below. Each phase ends with a tagged GitHub release you can install.

1. **Phase 0 — Skeleton and pipeline.** GitHub repo, Gradle project, GitHub Actions workflow, fixed signing key in secrets, a placeholder screen.
   - [ ] The APK downloads from GitHub Releases and installs on your phone
   - [ ] A second release installs over the first without uninstalling
2. **Phase 1 — Plan data and engine.** Programme, foods and meal split as bundled JSON; the engine module covering every rule in this plan; unit tests that run in CI.
   - [ ] Cut at 95 kg: tiers give 3612, 3040, 2801 and 2562 kcal; protein 209 g; floor 171 g; weekly average 3019 kcal
   - [ ] A Very high cut day’s meals at 95 kg give breakfast 38/105/19, lunch 42/115/19, pre-training 21/105/4, post 29/68/0, dinner 41/104/23, pre-bed 38/26/11 (protein/carbs/fat, g)
   - [ ] Maintain at 87 kg: protein 174 g; Very high day 566 g carbs, 78 g fat, 3662 kcal
   - [ ] Lift targets for weeks 1–6 match the HTML log’s Setup table for the same start loads; speed bench rounds to 2.5 kg; a deload week gives 90% of that week’s targets
   - [ ] Paces run 5:36/km to 5:00/km for 28:00 → 25:00; Zone 2 is 130–150 at max HR 190
   - [ ] Cut check-in at 95 kg: a two-week loss of 0.6 kg suggests −50 g carbs on Moderate and Rest days; 2.4 kg suggests +50 g carbs on Very high and High days; 1.4 kg suggests no change
   - [ ] A check-in average of 86.9 kg offers the switch to maintain
   - [ ] Estimated 1RM: 100 kg × 5 gives 116.7 kg; a pull-up of +20 kg × 5 at 95 kg bodyweight gives 134.2 kg
3. **Phase 2 — Onboarding, Setup and Train.** All Setup inputs including the best-set helper and deload switch; Train tab with logging, ticks, hints, run and conditioning cards, session done, Sunday checklist, rest timer with notification.
   - [ ] Changing bodyweight or a start load updates every target without restarting
   - [ ] Logged sets survive closing the app and restarting the phone
   - [ ] The rest timer notifies when it ends with the screen off
4. **Phase 3 — Fuel.** Daily targets by tier, meal timeline, food log with quick-add and progress bars, custom foods, tips, supplements, week view.
   - [ ] Sunday shows Rest tier targets (2562 kcal on the cut at 95 kg) and the rest-day meal split
   - [ ] Adding 200 g Skyr updates protein by 22 g
   - [ ] The week’s average protein carries into the Sunday check-in
5. **Phase 4 — Run and Progress.** Run tab with progression table and 5 km test; Progress tab with sessions grid, estimated 1RM table, check-in with Apply, bodyweight chart with target line and projected date, Start next cycle.
   - [ ] Applying a suggestion changes the next day’s carbs on the right days only
   - [ ] Start next cycle sets each lift’s start load to its last completed Week 6 load and moves the start date on 6 weeks, keeping all old logs
6. **Phase 5 — Export, backup and release.** Excel export, JSON backup and restore, import of the HTML log’s backup, Sunday check-in and supplement reminders, dark theme check, install notes, v1.0 release.
   - [ ] The exported .xlsx opens in Excel and Google Sheets with no repair prompt
   - [ ] A backup restored on a fresh install brings back every log
   - [ ] A backup from the HTML log imports with every set in place
   - [ ] A full simulated week (log every session, food and the Sunday check-in) runs with no crash and every screen matches the engine’s numbers
   - [ ] The README covers installing over USB with ADB, in case direct installs get blocked

## Handing it to Fable

Run Fable in Claude Code connected to a new, empty GitHub repo, and give it four files: this plan exported as Markdown, plus the three source files.

What you need first:

- A GitHub account and an empty repo (for example `hybrid-six-android`)
- Your Android phone, with the browser allowed to install apps
- About 10 minutes in Phase 0 to add the signing key to the repo’s secrets yourself; Fable generates the key and tells you which secrets to create

Kickoff prompt:

```markdown
Build the full Android app described in BUILD_PLAN.md, end to end, in this repo.

Sources (in /docs): BUILD_PLAN.md, 6_Week_Hybrid_ATHX_Program_1.xlsx,
Macros_v2_for_Plan_v5.xlsx, Six_Week_Hybrid_Log.html.

Rules:
- BUILD_PLAN.md is the spec. Build every feature it describes. The training
  numbers come from the programme spreadsheet. The nutrition numbers come
  from BUILD_PLAN.md (cut to 87 kg). The macros spreadsheet supplies the
  method, the meal split, the food list and the supplements. The HTML file
  is the UX and visual reference.
- Kotlin + Jetpack Compose + Room, min SDK 26. Offline only, no accounts.
- Put every calculation in a pure Kotlin `engine` module with unit tests.
  The worked examples in the plan are required tests.
- APK built by GitHub Actions, signed with one fixed key from repo secrets,
  attached to a GitHub Release per phase.
- Work through Phases 0-5 in the plan. Stop after each phase, list what to
  test on the phone, and wait for my go-ahead.
- If the plan and a spreadsheet disagree, stop and ask me. Do not guess.

Start with Phase 0.
```

## Risks and out of scope

| Risk | Fallback |
| --- | --- |
| Lifts stall on the cut. Adding 2.5 kg every week with no deload is ambitious in a deficit | The missed-rep hint repeats the load; the deload-week switch is available; protein stays at 2.2 g/kg |
| Hard sessions feel flat on lower carbs | The fatigue rule and the +50 g carbs suggestion on hard days; the Very high day keeps 5.5 g/kg |
| Android blocks unverified installs before the build is done | Install over USB with ADB, or turn on the phone’s one-time advanced flow, or register a free limited-distribution developer account |
| Signing key lost | The app can’t update in place. Restore from a JSON backup after reinstalling; keep a copy of the key outside GitHub |
| Data loss from uninstalling or a new phone | Weekly backup reminder; restore from the JSON file |
| Macro mapping feels wrong in practice | Change the weekday tiers or g/kg values in Setup; no rebuild needed |
| Food values differ from your packs | The built-in list is approximate UK values, as the sheet says; edit a food or add your own |

Out of scope for this build: Play Store release, cloud sync, barcode scanning or a food database, wearable or Health Connect import, and programmes other than the ATHX cycle (which can be repeated). Health Connect, to pull runs, heart rate and smart-scale weights, is the natural next addition.

The nutrition and training numbers come from your spreadsheets and their cited references. They are general guidance, not medical advice.

## Sources

- [Understanding Android developer verification](https://support.google.com/android-developer-console/answer/16561738) (Google)
- [Android developer verification: balancing openness and choice with safety](https://android-developers.googleblog.com/2026/03/android-developer-verification.html) (Android Developers Blog, 19 March 2026)
- 6\_Week\_Hybrid\_ATHX\_Program\_1.xlsx, Macros\_v2\_for\_Plan\_v5.xlsx, Six\_Week\_Hybrid\_Log.html (your files)
- [Evidence-based recommendations for natural bodybuilding contest preparation: nutrition and supplementation](https://pmc.ncbi.nlm.nih.gov/articles/PMC4033492) (Helms et al. 2014)
- [Considerations for protein intake in managing weight loss in athletes](https://pubmed.ncbi.nlm.nih.gov/25014731/) (PubMed)
