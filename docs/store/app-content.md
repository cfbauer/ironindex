# Google Play App content answers

The answers for Play Console › *App content* for release 1 (T312). The owner filled in the forms in Play Console, and
each answer was checked on 2026-12-31 against the [manifest](../../androidApp/src/main/AndroidManifest.xml), the release
build's permissions and the [privacy policy](../privacy-policy.md). When an update changes what the app does with data,
its permissions or its services, check these again before uploading it.

| Form | Answer | Matches the app? |
|---|---|---|
| Privacy policy | `https://github.com/cfbauer/liftmatrix/blob/main/docs/privacy-policy.md` | Yes. The page opens while signed out. |
| Ads | No ads | Yes. The app has no ad library and no internet access. |
| App access | Nothing is restricted | Yes. There is no account or login. |
| Data safety | No data collected or shared | Yes. The owner corrected it from "Shares some data" on 2026-12-31. See [Data safety](#data-safety). |
| Target audience | 16–17, and 18 and over | Yes. No children's age group, so the Families policy doesn't apply. |
| Content rating | Everyone / PEGI 3 | Yes. Nothing in the app calls for a higher rating. |
| Health apps | Activity and Fitness | Yes. Google's description covers recording exercise routines and workouts. |
| Advertising ID | No | Yes. The release build doesn't ask for the advertising ID permission. |
| News, government, financial features | No to all | Yes |
| Foreground service | Not asked yet | Expected once the bundle is uploaded. See [Foreground service](#foreground-service). |

## Data safety

**Does your app collect or share any of the required user data types? No.** Google still needs the form sent in, with
the privacy policy's address.

- **Collected** means sent off the phone by the app. The app has no internet access, so it can't send anything.
- **Shared** means passed to someone else. The app passes data on only when the user makes a backup or an export, or
  shares a workout, and picks where it goes. Google doesn't count a transfer the user starts and expects.
- **Android's own backup** is run by Android, into the user's own Google account, and the developer never receives it.
  Google's page doesn't mention this case, so this one is our reading.

Declaring shared data would put it on the store listing, where it would contradict the privacy policy.

A later release that adds Google Drive backup needs these answers looked at again.

## Foreground service

For `FOREGROUND_SERVICE_SPECIAL_USE`. The wording agrees with the manifest's `PROPERTY_SPECIAL_USE_FGS_SUBTYPE`, which
Google reads too.

**What the service does**

```text
Workout rest timer. The user starts a countdown between sets, up to 60 minutes long. A notification shows the time left, with a Cancel action, while the user is in another app or the phone is locked. If the user has turned on sound or vibration, it alerts them when the rest is over. The service runs only during a countdown and stops by itself at zero. No other foreground service type covers a countdown timer.
```

**If the system delays it**

```text
The countdown would start late, so the user would rest longer than they chose. It has to start as soon as the user taps Start.
```

**If the system interrupts it**

```text
The countdown would disappear and the alert at the end would be late or missing. The user is usually resting with the phone locked, so they would not know their rest was over.
```

**Use case:** if none of the choices is a timer, choose the one for entering your own, and enter "Workout rest timer".

**Video:** [rest-timer-demo.mp4](rest-timer-demo.mp4), 51 seconds, no sound. It opens the app, sets a 40 second rest,
starts it, and shows the countdown in the notification and with the phone locked, until it stops by itself. The form
needs a link, so upload it to YouTube as *Unlisted* and paste the address.

## Sources

Read 2026-12-31: [prepare your app for review](https://support.google.com/googleplay/android-developer/answer/9859455),
[data safety](https://support.google.com/googleplay/android-developer/answer/10787469),
[health apps](https://support.google.com/googleplay/android-developer/answer/14738291),
[foreground services](https://support.google.com/googleplay/android-developer/answer/13392821).
