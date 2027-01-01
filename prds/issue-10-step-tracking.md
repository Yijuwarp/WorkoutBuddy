# Issue #10: step tracking – build plan

Status: steps 2 to 6 are merged to master (2027-01-01). The release work (step 7) is prepared as version 3.0, and the phone test screen is removed. Left: a real timed walk on a phone, and the steps in Play Console (`play_store_assets/PLAY_STORE_CHECKLIST.md`). Written against master `2b17ff2` (app database version 23).
Mock: https://claude.ai/artifact/19mQa6DWzcvD6b5ynvxJF1

## What we're building

The app shows your steps for the day against a goal that follows your own average. Reaching the goal helps your stamina score. Timed walks and runs count real steps. It's optional: without it, the app works as it does today.

## Decisions

Agreed 2027-01-01.

| Question | Answer |
|---|---|
| Source | Health Connect, Android's shared health store. The phone's own counter is the fallback |
| Workout tab, picking | Card with a small ring under the three workouts |
| Workout tab, Done for today | Large card: ring, steps to go, last 7 days |
| Daily goal | Based on your own average. Changes on Mondays. Can't be typed in |
| Correcting a day | Add or take away steps |
| Stamina | Reaching the goal adds 0.3 and restarts the 5 days before the score starts to drop |
| Steps screen | Ring, last 7 days, daily goal. No source or stamina score |

## Rules

### Daily goal
- **Every Monday:** 10% above your typical day (the median) over the last 14 days, rounded to 100. Always between 4,000 and 10,000.
- **Moves by at most 500 a week**, up or down. The first goal worked out from your own steps can move further.
- **Starts at 6,000** until there are 7 days of steps. Health Connect lets an app read up to 30 days from before you said yes, so many people get their own goal straight away.
- **Days without data are skipped**, not counted as zero. Today is never included.
- **Each day keeps the goal it had.** If the app wasn't opened for weeks, the missed Mondays are worked out in order.

### A day's total
`steps from the source + your correction + steps a timed walk has that the source missed`

- The third part is worked out from the walk's start and end time. If you walked with the phone in your pocket, the source already has those steps and nothing is added. If the phone sat on the treadmill and you typed 2,000, the missing ones are added.
- It's recalculated on each read, so steps arriving late from a watch don't count twice.
- Walks logged without the timer add nothing, because we can't tell whether the phone already counted them.
- The last 7 days are read again each time and can be corrected. Older days are fixed.
- Corrections stay in Workout Buddy. Nothing is written to Health Connect.

### Stamina
- **Once per day.** A day that reaches its goal earns 0.3, and keeps it if the total drops later.
- **Nothing extra** if a finished workout with cardio or a hold came first that day. Cardio after the goal still earns its usual points.
- **Catching up:** days you didn't open the app are settled in date order, with the score drop worked out between them. Steps are read **before** the score drop is applied, otherwise a goal day would be counted too late.
- **Late changes:** a corrected day, or late watch data, can still earn its 0.3 within 7 days. Points that had already dropped aren't given back.
- **Only from the day you turn it on.** Older steps set the goal but earn nothing.
- **Never during a workout.** The award waits until it's finished. Otherwise it would count towards that workout's 3-point limit, and deleting the workout would take it away.
- Steps don't affect recovery, the countdown, the plan's workouts or calories.

### Timed walks and runs
- **Walking and Running only.** Elliptical keeps its estimate; everything else stays as it is.
- **While it runs:** time, steps and estimated distance.
- **When it ends:** a "Check the numbers" screen with time, steps and distance, each with plus and minus. Nothing is logged until you press Log it. Today the set is logged as soon as the timer ends.
- **Distance:** walking is steps × 0.414 × your height. Running uses today's 1,250 steps per km, scaled to your height from 178 cm. Running is rougher because stride depends on speed. Changing the distance yourself stops the estimate.
- **The workout's step total** uses the real count where there is one, and today's estimate otherwise.

## Flows

### Turning it on
| Who | Where |
|---|---|
| New users | A "Steps" row on the onboarding permissions page, last in "Grant all permissions". Skipping it is fine |
| Current users | One card on the Workout tab: "Count your steps too?" with Turn on and Not now. Not now removes it for good |
| Anyone, later | Profile → Count steps |

1. Press **Turn on**.
2. The app works out which source this phone can use (next table) and opens that permission screen.
3. **Allowed:** reads up to 30 days, sets the goal, and shows today's steps.
4. **Not allowed:** the app says steps are off and can be turned on in Profile. It doesn't ask again by itself.

### Which source

| Phone | Source | Asks for |
|---|---|---|
| Android 14 or later, up to date | Health Connect, which also counts the phone's own steps | Steps, then physical activity for live steps (from 3.1). Steps stay on without it |
| Android 14 or later, not updated for step counting | Health Connect and the phone counter | Steps, then physical activity |
| Android 9–13 with Health Connect | Health Connect and the phone counter | Steps, then physical activity |
| Android 9–13 without Health Connect | Phone counter. Profile offers "Use a watch? Get Health Connect" | Physical activity |
| Android 7–8 | Phone counter | Physical activity; Android doesn't ask for it on these versions |
| No step sensor, or no Google Play services, and no Health Connect | None. The card, onboarding row and Profile setting aren't shown | Nothing |

Health Connect **doesn't count steps itself on Android 13 or older**; it only holds what other apps put there. That's why those phones need the counter too.

With two sources, each day uses **the higher one, never the sum**. The same goes for a walk's time window.

### Live steps during a walk
Live counting needs the physical activity permission. Setup asks for it from 3.1 on, because Health Connect alone runs a minute or more behind. Anyone who turned steps on in 3.0 can allow it in Profile → Count steps, or is asked when they first start a walk or run timer, with one line saying why.
- **Allowed:** live steps and distance.
- **Refused:** the timer runs as it does today. At the end, the steps are looked up from the source for that time and can be corrected. It doesn't ask again at each walk.
- **Steps off:** the timer and logging work exactly as now.

## Permissions

| Permission | For | When |
|---|---|---|
| `health.READ_STEPS` | Daily totals | Turning steps on |
| `ACTIVITY_RECOGNITION` | Phone counter and live steps | Turning steps on, or the first timed walk. Android 10 and later |

**Not asked for:** reading in the background, history over 30 days, writing steps, or location. Steps are read when the app opens, every minute while a steps card is on screen, and after a workout or timed walk. A permanent notification isn't needed either.

Health Connect also requires:
- A **privacy screen in the app**, opened from its permission page. There are two manifest entries: one for Android 13 and older, one for Android 14 and later.
- A manifest entry so the app can see whether Health Connect is installed.

## When something goes wrong

| What happens | What you see |
|---|---|
| Permission refused once | Steps off. Turn on asks again |
| Refused twice | Android stops showing the question. Turn on opens Health Connect's settings (or the app's settings for physical activity), with a line saying what to allow |
| Permission taken away later | Card says "Step counting is paused" with Fix. Past days stay. Missed days are blank, not zero |
| One of two permissions missing | Carries on with the other one |
| Health Connect needs an update | Card offers Update, which opens the Play Store. The phone counter is used meanwhile, if allowed |
| Health Connect removed (Android 13 and older) | Changes to the phone counter, asking first if needed |
| Reading fails or takes over 3 seconds | Last saved number stays. Tries again in a minute. Opening the app never waits longer than that |
| No steps yet today | "0 steps". If there has been nothing for 3 days, the Steps screen says nothing is coming in and links to settings |
| App not opened for over 10 days | The phone counter keeps about 10 days, Health Connect more. Older days are blank |
| Phone restarts during a walk | Steps come from the source for that time |
| Timer ends while the screen is off | Counts only up to the timer's end, not up to when you open the app |
| Clock or time zone changes | Days follow the phone's local date. Saved days aren't moved |
| New phone or reinstall | Saved days return if Android backup was on. Steps show as paused until allowed again |
| Turned off in Profile | Asks whether to keep or delete past steps. Scores don't change. The phone counter is stopped |

## Build order

Each step ends with the app working, and its own tests.

**Step 1. Try it on your phone first.** A small debug-only screen in the test app showing Health Connect's total, the phone counter and live steps side by side. It answers what the documentation doesn't:
- How late do steps arrive?
- Is a watch or Samsung Health counted twice?
- Does the live count survive a walk with the screen off?

This is where the plan could change. If steps are doubled, we choose which app to trust before building screens.

**Step 2. Rules and data, no screens.** Goal, day total, catching up and stamina as plain functions, plus the database change.

**Step 3. Sources.** Health Connect, phone counter and live sensor behind one interface, with a fake one for tests. Picks the source and handles every row in the table above.

**Step 4. Turning it on.** Onboarding row, card, Profile setting, permission rows, privacy screen, and the paused and refused states.

**Step 5. Steps on screen.** Small card, large card, Steps screen, correcting a day.

**Step 6. Timed walks.** Live timer, Check the numbers, step totals in the summary and Log.

**Step 7. Ready for release.** Privacy policy, Play Store answers, architecture notes, and removing the debug screen.

## Data changes (database 23 → 24)

| Table | Holds |
|---|---|
| `step_days` (new) | local date, steps from the source (empty if unknown), your correction, that day's goal, when the goal was reached, and stamina given |
| `workout_sets` (changed) | adds steps, and the start and end time of a timed walk. Empty for everything else |

Existing workouts and scores don't change. On/off, "Not now" and the date it was turned on go in `AppSettings`.

## Where it goes in the code

- **New `steps/` package:** `StepGoal.kt`, `StepDays.kt` (day total, catching up) and `StepStamina.kt` with no Android code; `StepSource.kt`, `HealthConnectSteps.kt`, `PhoneCounterSteps.kt`, `LiveSteps.kt`, and `StepManager.kt`, which ties them together as `PlanManager` does for plans.
- **New screens:** `StepsScreen.kt`, `StepCards.kt`, `WalkTimerScreen.kt`, `HealthPrivacyActivity.kt`.
- **`WorkoutViewModel.kt`:** `evaluateScoreDecay` reads steps first. `onCountdownComplete` and `completeCountdownEarly` open Check the numbers for walks and runs. `completeWorkout` uses real steps and settles any waiting award.
- **`PlanScreens.kt`:** `PickWorkout` makes its three cards shorter to fit the new one, and `DoneForToday` gets the large card.
- **`PermissionsScreen.kt`, `OnboardingScreen.kt`, `ProfileScreen.kt`, `AndroidManifest.xml`:** the new rows, setting and entries.
- **Libraries:** `androidx.health.connect:connect-client:1.1.0` and `com.google.android.gms:play-services-fitness:21.2.0`.
- **Android 7 still works.** The Health Connect library needs Android 8, and the app supports Android 7. The build is told to allow it, and that code only runs on Android 9 or later.
- **Live steps without a background service.** Android doesn't send sensor updates to apps in the background. The sensor gives a running total, so the app takes the difference when you return, and checks it against the source.

## Before a Play Store release

1. **Update the privacy policy.** `docs/privacy-policy.html` is the public page and goes live when pushed to `master`. It must cover reading steps, why, where they're kept and how to delete them, and match the privacy screen in the app.
2. **Correct what it says about backup.** It says data is never sent anywhere, but the app allows Android's own backup, which can copy the database to the user's Google account. Steps would be included. Default: keep backup and say so.
3. **Keep "no internet permission" true.** Check that the new libraries don't add it to the release build.
4. **Fill in the Health apps declaration** in Play Console for steps. Google's pages don't say clearly whether physical activity must be listed too; developers report that it must, so list both.
5. **Data safety answers** checked against the above.

## Checks

- **Unit tests:** goal limits, Mondays, blank days and first goal; day totals with one source, two sources, late data and treadmill walks; stamina once per day, cardio first, catching up across a score drop, no award during a workout; clock changes and month ends.
- **Screens:** every source row and every problem row, using the fake source.
- **Upgrade:** 23 → 24 with real history and with a workout in progress.
- **Existing tests** still pass. With steps off, scores and logging are identical to today.
- **Emulators:** Android 7, 13 and a current version; phone and tablet, light and dark, large text, rotation.
- **Your phone:** a normal day, a 10-minute walk with the screen off, a watch if you have one, permission removed and given back.

## Phone test, 2027-01-01

On a Galaxy A37 with Android 17, using the debug-only Step test screen. One short walk, about 2.5 minutes.

- **No double counting.** Two sources held the same day (Sweatcoin 6,909, the phone itself 6,911). Health Connect's total was 6,991.
- **Delay.** The newest steps in Health Connect were 12 to 73 seconds old during the walk.
- **Screen off.** The live counter got updates with the screen off but lagged: 80 when the screen came back on, 189 about 13 seconds later. Step 6 should let the count settle before saving a walk, not trust the number shown the moment the screen turns on.
- **Not tested:** a walk of 10 minutes or more, Android closing the app during a walk, a watch.

Database 24 only has `step_days`. Timed walks came as version 25, because version 24 was already on the test phone: `workout_sets` has steps, start and end, and `step_days` has the steps the source missed (`fromWalks`).

A finished walk isn't lost by going back: it stays as "Walking not logged" until it's logged or dropped, and the workout can't be completed before that. A walk being timed is saved, so it continues if Android closes the app; its steps are then looked up from the source.

## Risks

- **Double counting.** Health Connect removes duplicates between apps, but some Samsung Health users report doubled steps. Step 1 checks this on your phone.
- **Delays.** The phone's own steps are saved about once a minute at most. Watches can take longer. The card may be behind your watch.
- **Goal near your average.** More than half your normal days will fall short, because it sits 10% above your typical day. That makes it a small push, and means goal days are not every day. If you do less for weeks the goal drops, by up to 500 a week.
- **Small stamina effect.** Seven goal days add about 2 points, compared with up to 4 from one hard cardio workout.
- **Play review** can take longer for apps that read health data.
- **Other work in progress.** The `exercise-art` branch has exercise drawings and wording. The only file both change is `docs/ARCHITECTURE.md`, so either can merge first.

## Not included
- Step notifications, streaks and widgets
- Routes, GPS and calories from daily steps
- Writing steps or workouts to Health Connect
- Reading heart rate, distance or anything else
- Learning your step length from corrected walks

## Sources
- Health Connect: [steps](https://developer.android.com/health-and-fitness/health-connect/features/steps), [30-day limit](https://developer.android.com/health-and-fitness/health-connect/read-data), [duplicates](https://developer.android.com/health-and-fitness/health-connect/aggregate-data), [set-up](https://developer.android.com/health-and-fitness/health-connect/get-started), [refused permissions](https://developer.android.com/health-and-fitness/health-connect/ui/permissions)
- Phone counter: [Recording API](https://developer.android.com/health-and-fitness/recording-api), [step sensor](https://developer.android.com/develop/sensors-and-location/sensors/sensors_motion), [sensors in the background](https://developer.android.com/develop/sensors-and-location/sensors/sensors_overview)
- Play Store: [health permissions](https://support.google.com/googleplay/android-developer/answer/12991134), [declaration](https://support.google.com/googleplay/android-developer/answer/14738291)
