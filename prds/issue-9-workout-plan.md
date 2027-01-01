# Issue #9: workout plan – build plan

Status: all six steps built on branch `workout-plan`, with the six defaults below. Not merged or released. Written 2027-01-01 against master `0238b1d` (app database version 22).
Mock: https://claude.ai/artifact/FNtyFTp4GhqzQKofRHEPpG

## What we're building

A plan is a fixed number of workouts built around a goal. They wait in a queue. The app offers the next three different ones with how recovered their muscles are, counts down to when you're ready, and shows what improved at the end.

## Defaults used

Approved 2027-01-01.

| # | Question | Default |
|---|---|---|
| 1 | **Recovery numbers need retuning.** Today two normal sets leave a muscle 100% tired, and it then takes 4 days to get back to 80%. The countdown would say "4 days" after nearly every workout. | Retune so a typical session leaves a muscle about 60% tired, which is 2 days to 80%. The Body tab's recovery numbers change too. |
| 2 | **4 days a week.** Upper and lower alone can't give three different choices. | Push, lower, pull, full body, as in the mock. |
| 3 | **Daily reminder.** It fires every day, even on a rest day. | Only remind when a workout is ready. |
| 4 | **Deleting a plan workout from the Log.** | It goes back in the queue, next in line. |
| 5 | **Cardio at the end.** Today every workout of 45 minutes or more ends with cardio. | Keep it for Lose fat, at every length. For Build strength and muscle, use that time for another lift. |
| 6 | **Cardio targets.** They go up 5% every session, even if you fell short. | Go up only after you hit the last target. |

## Rules

### Plans
- **Goals:** Build strength and muscle, Lose fat, Fitness and stamina.
- **Length:** 8 weeks' worth by default (days × 8 workouts). 6 or 12 can be chosen during set up.
- **Everyone has a plan.** New users set it up in onboarding. Current users get the questions once after updating, and keep their history and weights. If a workout is in progress, the questions wait until it's finished.

| Days | Order of workouts |
|---|---|
| 2 or 3 | Full body: legs focus, push focus, pull focus |
| 4 | Push, lower, pull, full body |
| 5 | Push, pull, lower, upper, lower |
| 6 | Push, pull, lower |
| Fitness and stamina, any days | The three full body workouts with cardio in between |
| "Push, pull, lower" chosen in set up | Push, pull, lower, at any number of days |

Changing the plan partway keeps your history, closes the current plan and starts a new one.

### Picking a workout
- Show the first three **different** kinds in the queue, at equal size. Near the end there may be fewer.
- The ones you pass stay at the front of the queue.
- Opening one shows its exercises. Starting commits to it. Finishing with at least one set done counts it; finishing with none puts it back, as today.
- A workout's exercises are saved when first opened, so going back and forth doesn't reshuffle them. Shuffle changes the extras and keeps the main lifts.

### Countdown
A workout is ready at the **later** of:
1. Its focus muscles are all at least 80% recovered.
2. Enough time since your last planned workout: a week divided by your days, less 12 hours, and never under 20 hours. The 12 hours let you train at the same time of day: at 3 a week that's 44 hours, so Monday evening is ready by Wednesday evening.

The big countdown runs to the first of the three to be ready. You can always start early. The mock uses a simpler version of the second rule.

### One-off extras
- Push, pull, lower or cardio, listed freshest first.
- They don't use up a planned workout or restart the spacing clock. They do tire muscles, which can push the countdown back.
- They **count in the plan's results**: lifts, both scores, and "24 workouts + 2 extras".

### Exercises
- **Main lifts** are chosen once and kept for the whole plan: squat, hinge, bench-type press, overhead press, row, pull-up or pulldown. Each has an ordered list of fallbacks, ending in a bodyweight version where there is one, filtered by your equipment, difficulty and "Never" choices.
- **Extras** change each time, using today's selection rules and your "how often" settings. Anything set to "Always" still shows up in every workout it fits.
- Replacing a main lift changes only that workout. Setting it to "Never" replaces it for the plan.
- Short workouts keep main lifts first and drop extras.

### Weights
Main lifts aim for 6–8 reps, extras 8–12.

| Last time, at the same weight | Next time |
|---|---|
| Top of the range on every set, two sessions in a row | Up 5 kg for big leg lifts, 2.5 kg for the rest, back to the bottom of the range |
| Top of the range for the first time | Same weight |
| In the range | Same weight, aim for the top on every set |
| Below the range two sessions in a row | Down 2.5 kg |
| Time off has lowered your score | Scaled down, as today |

Bodyweight lifts go up one rep instead. A skipped planned set means the target wasn't met. The reason shows when you tap the exercise.

### End of a plan
Main lifts then and now, strength score, stamina score, workouts and extras. Then a suggested next plan: same goal, same main lifts from your new weights, new extras. You can change the goal instead.

## Build order

Each step ends with the app working, and its own tests.

**Step 1. Recovery.** Work it out from your recent completed sets instead of adding to a running total. That also fixes two bugs: unticking and re-ticking a set tires the muscle twice, and deleting a workout leaves its tiredness behind.
- About 10% for each set on the main muscle, adjusted for how hard it was against its own target, and 5% for helpers (bench also tires triceps and shoulders, which it doesn't today). One workout never leaves a muscle more than 75% tired, so the longest wait is under 3 days.
- Count the limit of two exercises by muscle, not body part label. "Chest", "Upper Chest" and "Lower Chest" count separately today.
- Give running, walking and cycling leg muscles, so cardio cards have something to show.

**Step 2. Plan engine, no screens.** Plan tables, the order of workouts, picking three, countdown, main lift choice, full body and upper body workouts.
- Today's full body day draws from a small set of moves like burpees, so full body needs its own selection from push, pull and lower exercises.

**Step 3. Weights.** The table above, replacing "add a rep every time".

**Step 4. Set up.** Goal, days and suggestion screens in onboarding, and the one-time version for current users.

**Step 5. Workout tab.** The three-way picker, workout preview, Done for today, and extras. This also covers most of #12. The workout type menu goes away; one-off extras replace it.

**Step 6. Progress and finish.** Progress screen, results, next plan, upper body colour in the Log and charts, reminder change, and architecture notes.

Release it all together: steps 1 and 3 alone would change people's numbers with no explanation.

### Decided while building steps 1–3
- **Beginners and main lifts.** New beginners start on Easy, and there is no easy press, row or pulldown. Main lifts stay within the difficulty setting where possible; otherwise the easiest version is used.
- **Bodyweight lifts** go up a rep after one workout where every set met the target. If not, the next target is the best set from last time.
- **Cardio at the end** is capped at 10 minutes, at your usual pace.
- **Lose fat at 15 or 30 minutes** keeps all its lifts, so the cardio adds about 10 minutes.
- **A new plan** keeps the previous plan's main lifts.
- **Full body days** with little equipment borrow other lifts before using moves like jumping jacks.

### Decided while building steps 4–6
- **Onboarding** ends with the plan questions, and its last button starts the plan.
- **Current users** get the questions on the Workout tab, so the other tabs still work. No workouts are offered until the plan is set up.
- **Done for today** shows until midnight, also after an extra.
- **Once a plan is finished** there are no reminders and no extras until the next one starts.
- **An exercise you create** during a full or upper body workout is filed under push, pull or lower body by its muscle.
- **No separate `PlanViewModel`.** Picking and doing a workout share the same draft, so the little state this needed stayed in `WorkoutViewModel`.

## Data changes (database 22 → 23)

| Table | Holds |
|---|---|
| `plans` (new) | goal, days, split, total workouts, status, start and finish times, strength and stamina scores at the start |
| `plan_workouts` (new) | plan, place in the queue, kind, saved exercises, and the workout that completed it |
| `plan_main_lifts` (new) | plan, lift type, exercise, and best set at the start |
| `workouts` (changed) | adds which plan it belongs to, and which planned workout it completes. Empty for an extra |

The old `muscle_group_recovery` table goes, because recovery is now worked out from your logged sets. Workout history isn't changed. Old workouts simply belong to no plan. `UPPER_BODY` becomes a new workout category.

## Where it goes in the code

- **New:** `plan/PlanSchedule.kt` (order, picking, countdown), `plan/MainLifts.kt`, `plan/Recovery.kt`. Plain functions with no Android code, so they're quick to test. Plus `PlanViewModel.kt`, because `WorkoutViewModel.kt` is already over 2,300 lines.
- **Changed in `WorkoutViewModel.kt`:** `loadOrGenerateActiveWorkout` and `generateExercisesForWorkout` take a planned workout instead of a category, `determineNextCategory` goes, `completeWorkout` and `deleteCompletedWorkout` update the plan, `applyFatigue` goes.
- **Changed in `WorkoutProgressionHelper.kt`:** `progressLift`, `progressCardio` and `recommendSet`, which needs the last two sessions instead of one.

## Checks

- **Unit tests:** every goal, day count and split from first workout to last, as I did for the mock: no repeats in the picker and every plan finishes. Countdown at each day count. Every row of the weights table. Main lifts with no equipment, dumbbells only and a full gym.
- **Recovery:** typical 15 to 90 minute sessions are back to 80% within 3 days.
- **Upgrade:** 22 → 23 with real history, with an unstarted draft, and with a workout in progress.
- **Existing tests** still pass, updated where a rule changed on purpose.
- **Emulator, phone and tablet:** fresh onboarding, upgrade, a short plan to the end, extras, rotation, light and dark.

## Risks

- **Equipment tags.** Some exercises are tagged with the wrong equipment, so a main lift could be one you can't do. The DB Check session has found these but not fixed them. Fix them before step 2's main lift lists are final.
- **First session feels different.** Moving main lifts from 8–12 to 6–8 reps changes targets straight away. Weights carry over and never jump more than one step.
- **Recovery is an estimate.** 20% a day and 10% a set are reasonable guesses from general guidance, not measurements. Starting early is always allowed for that reason.

## Not included

Fixed weekdays, easy weeks, calendar sync, nutrition, more than one plan at a time.
