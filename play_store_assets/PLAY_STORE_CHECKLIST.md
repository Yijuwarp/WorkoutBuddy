# Play Store checklist: version 3.0 (code 13)

The first update since 2.1 (code 12). Steps marked **you** need Play Console.

## Before uploading

1. **You: time a real walk** of 10 minutes or more in the test app, with the screen off.
2. **You: back up `keystore/`** somewhere outside this PC, if it isn't already. Nothing else has a copy.
3. **Push `master`.** This puts the new privacy policy online at https://yijuwarp.github.io/WorkoutBuddy/privacy-policy.html. Do it before sending the release for review, because Google checks that page.
4. Build: `./gradlew bundleRelease`. The file is `app/build/outputs/bundle/release/app-release.aab`.

## In Play Console (you)

Names of pages may differ slightly.

1. **App content > Privacy policy:** check that the link is the address above.
2. **App content > Health apps:** choose **Activity and fitness**. Until now this was probably "no health features", which is no longer true.
3. **Permission reasons**, if asked. Google reviews each one:
   - *Read steps (`READ_STEPS`):* "Shows the user's daily steps against a goal, fills in the steps and distance of walks and runs they time in the app, and raises their stamina score, which sets their cardio targets, when they reach the goal. Optional and off by default. Read only; stays on the device."
   - *Read health data in the background (`READ_HEALTH_DATA_IN_BACKGROUND`), new with the widgets:* "Keeps the optional home screen steps widget up to date while the app is closed. Only asked for when the user adds that widget. Only step counts are read; they stay on the device."
   - *Physical activity (`ACTIVITY_RECOGNITION`):* "Counts steps with the phone's own step counter during timed walks and runs, and for daily steps where Health Connect is missing or doesn't count by itself. Optional. Stays on the device."
4. **App content > Data safety:** keep **no data collected, no data shared**. Google defines collecting as sending data off the device from the app, and this app has no internet permission. Google's page doesn't mention Android's own backup, so the privacy policy explains it instead.
5. **Store listing:** paste the texts from `store_listing.md`. Replace the feature graphic and screenshots with the ones in this folder. Replace the icon with `icon_512.png` if the old one is still there.
6. **Testing > Internal testing:** upload the `.aab`, paste the release notes, and install it from the Play Store over the current version. Check that your history is still there.
7. **Production:** promote the same release. Start with part of the users (for example 20%) if you want to be careful. An update can't be undone, only followed by a newer one.

## Every later release

- Raise `versionCode` and `versionName` in `app/build.gradle.kts`.
- If a permission is added or removed, update the privacy policy, the in-app steps privacy screen and the Play Console answers together.
