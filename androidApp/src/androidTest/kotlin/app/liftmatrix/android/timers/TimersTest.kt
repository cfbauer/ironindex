package app.liftmatrix.android.timers

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.content.ComponentName
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.text.TextLayoutResult
import androidx.lifecycle.Lifecycle
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.liftmatrix.android.R
import app.liftmatrix.android.a11y.setAccessibleContent
import app.liftmatrix.android.service.AndroidTimerHost
import app.liftmatrix.android.service.RestTimerService
import app.liftmatrix.android.service.TimerNotifications
import app.liftmatrix.android.testing.FreshInstall
import app.liftmatrix.android.ui.AppNavHost
import app.liftmatrix.android.ui.CurrentDay
import app.liftmatrix.android.ui.format.minutesSecondsText
import app.liftmatrix.android.ui.training.RunningPill
import app.liftmatrix.core.data.ExerciseRepository
import app.liftmatrix.core.data.TrainingLogRepository
import app.liftmatrix.core.data.WorkoutTimeRepository
import app.liftmatrix.core.domain.timers.RestTimer
import app.liftmatrix.core.domain.timers.RestTimerStart
import app.liftmatrix.core.domain.timers.RestTimerState
import app.liftmatrix.core.domain.timers.StartedBy
import app.liftmatrix.core.domain.timers.WorkoutTimer
import app.liftmatrix.core.model.SetValues
import app.liftmatrix.core.prefs.AppTheme
import app.liftmatrix.core.prefs.PrefKeys
import app.liftmatrix.core.prefs.PreferenceStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.GlobalContext

/**
 * User Story 7 acceptance scenarios 1–3 through the real app (Detail §4.5, §4.6), with the rest timer's foreground
 * service and notifications as they run on the device, plus the rest counting down and alerting with the app in the
 * background. Notifications are allowed first, so starting a timer never raises the permission prompt. Each test
 * resets the debug app's data to a fresh install and leaves no timer running.
 */
@RunWith(AndroidJUnit4::class)
class TimersTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val koin = GlobalContext.get()
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val log: TrainingLogRepository = koin.get()
    private val exercises: ExerciseRepository = koin.get()
    private val times: WorkoutTimeRepository = koin.get()
    private val preferences: PreferenceStore = koin.get()
    private val restTimer: RestTimer = koin.get()
    private val workoutTimer: WorkoutTimer = koin.get()
    private val host: AndroidTimerHost = koin.get()
    private val notifications = context.getSystemService(NotificationManager::class.java)
    private val today: LocalDate = koin.get<CurrentDay>().today()

    @Before
    fun reset() {
        stopTimers()
        FreshInstall.reset()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            instrumentation.uiAutomation.grantRuntimePermission(
                context.packageName,
                Manifest.permission.POST_NOTIFICATIONS,
            )
        }
    }

    @After
    fun stopTimers() {
        restTimer.cancel()
        host.stop() // For the tests that drive the host directly.
        runBlocking { workoutTimer.cancel() }
        instrumentation.waitForIdleSync()
    }

    /** Scenario 1: while a rest runs, another start (here, the automatic one after a save) is ignored. */
    @Test
    fun aSecondStartWhileARestRunsIsIgnored() {
        launch()
        openFromPicker(BENCH_NAME)
        startRestFromDialog(seconds = 120)
        rule.waitUntil(TIMEOUT) { restTimer.state.value is RestTimerState.Running }
        runBlocking {
            preferences.set(PrefKeys.REST_TIMER_AUTO_START, true)
            // The workout timer's rule runs after the rest timer's, so once it has started the rest start was tried.
            preferences.set(PrefKeys.WORKOUT_TIME_AUTO_START_ENABLED, true)
        }

        saveSet(weight = "100", reps = "5")

        rule.waitUntil(TIMEOUT) { runBlocking { workoutTimer.running.first() } != null }
        val running = restTimer.state.value as RestTimerState.Running
        assertEquals(BENCH, running.exerciseId)
        assertEquals(120, running.totalSeconds)
        assertEquals(RestTimerStart.ALREADY_RUNNING, runBlocking { restTimer.start(SQUAT, 30, StartedBy.USER) })
        assertEquals(120, (restTimer.state.value as RestTimerState.Running).totalSeconds)
        rule.onNode(hasContentDescription(runningPillPrefix(), substring = true)).assertExists()
    }

    /**
     * Scenario 2: a duration started from the dialog on an exercise with no default becomes the global default. Play
     * closes the dialog.
     */
    @Test
    fun aDurationStartedFromTheDialogBecomesTheGlobalDefault() {
        launch()
        openFromPicker(BENCH_NAME)
        openDialog()
        waitForTime(180, shown = "3:00")
        playButton(180).assertExists()

        inDialog(str(R.string.rest_timer_less)).performClick()
        waitForTime(170, shown = "2:50")
        playButton(170).performClick()

        // The start saves the duration before it sets Running: wait for both, or the cancel can come between them, do
        // nothing, and leave a 170 s rest running into the next test.
        rule.waitUntil(TIMEOUT) { restTimer.state.value is RestTimerState.Running }
        assertEquals(170L, runBlocking { preferences.get(PrefKeys.REST_TIMER_SECONDS) })
        rule.waitUntil(TIMEOUT) { !rule.onAllNodes(isDialog()).isPresent() }
        restTimer.cancel()
        rule.waitUntil(TIMEOUT) { rule.onAllNodesWithContentDescription(str(R.string.rest_timer_open)).isPresent() }
        openDialog()
        waitForTime(170, shown = "2:50")
    }

    /**
     * The dialog during a rest (Detail §4.5): pause stops the rest silently and keeps the time left, with − and + back
     * on; play carries on from it and closes the dialog. While the rest runs the time isn't a live region.
     */
    @Test
    fun pauseKeepsTheSecondsLeftAndPlayCarriesOn() {
        launch()
        openFromPicker(BENCH_NAME)
        startRestFromDialog(seconds = 120)
        rule.waitUntil(TIMEOUT) { !rule.onAllNodes(isDialog()).isPresent() }
        // A tick or two in, so the seconds kept are the seconds left, not the 120 started with.
        rule.waitUntil(TIMEOUT) { (restTimer.state.value as? RestTimerState.Running)?.remainingSeconds in 1..119 }

        rule.onNode(hasContentDescription(runningPillPrefix(), substring = true)).performClick()
        waitFor(hasContentDescription(labelPrefix(R.string.rest_timer_pause), substring = true))
        inDialog(str(R.string.rest_timer_less)).assertIsNotEnabled()
        inDialog(str(R.string.rest_timer_more)).assertIsNotEnabled()
        timeValue().assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.LiveRegion))
        assertTrue("counts down from 2:00 as M:SS: ${shownSeconds()}", shownSeconds() in 1..119)
        // The time ticks, so read it and the label until they agree, as "Pause rest timer, 1 minute 58 seconds left".
        rule.waitUntil(TIMEOUT) {
            val label = str(R.string.rest_timer_pause, spokenTime(shownSeconds()))
            rule.onAllNodes(hasContentDescription(label)).isPresent()
        }

        rule.onNode(hasContentDescription(labelPrefix(R.string.rest_timer_pause), substring = true)).performClick()
        rule.waitUntil(TIMEOUT) { restTimer.state.value is RestTimerState.Idle }
        rule.waitUntil(TIMEOUT) { activeNotification(TimerNotifications.REST_NOTIFICATION_ID) == null }
        val left = shownSeconds()
        assertTrue("paused with the time left of 120 s: $left", left in 1..119)
        timeValue().assert(hasContentDescription(spokenTime(left)))
        playButton(left).assertExists()
        inDialog(str(R.string.rest_timer_less)).assertIsEnabled()
        inDialog(str(R.string.rest_timer_more)).assertIsEnabled()

        playButton(left).performClick()
        rule.waitUntil(TIMEOUT) { restTimer.state.value is RestTimerState.Running }
        assertEquals(left, (restTimer.state.value as RestTimerState.Running).totalSeconds)
        rule.waitUntil(TIMEOUT) { !rule.onAllNodes(isDialog()).isPresent() }
    }

    /**
     * − and + keep the time within 1–3600 seconds and are off at either end; it shows as M:SS, from `0:01` to `60:00`.
     * The time can't be focused or typed into, and is a live region while no rest runs. Back closes the dialog.
     */
    @Test
    fun theStepsStayWithinRangeAndTheNumberCantBeTyped() {
        runBlocking { preferences.set(PrefKeys.REST_TIMER_SECONDS, 15L) }
        launch()
        openFromPicker(BENCH_NAME)
        openDialog()
        waitForTime(15, shown = "0:15")
        timeValue()
            .assert(SemanticsMatcher.keyNotDefined(SemanticsActions.SetText))
            .assert(SemanticsMatcher.keyNotDefined(SemanticsActions.RequestFocus))
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))

        inDialog(str(R.string.rest_timer_less)).performClick()
        waitForTime(5, shown = "0:05")
        inDialog(str(R.string.rest_timer_less)).performClick()
        waitForTime(1, shown = "0:01")
        inDialog(str(R.string.rest_timer_less)).assertIsNotEnabled()
        inDialog(str(R.string.rest_timer_more)).assertIsEnabled().performClick()
        waitForTime(11, shown = "0:11")
        playButton(11).assertExists()

        Espresso.pressBack()
        rule.waitUntil(TIMEOUT) { !rule.onAllNodes(isDialog()).isPresent() }
        assertEquals(RestTimerState.Idle, restTimer.state.value)
        runBlocking { preferences.set(PrefKeys.REST_TIMER_SECONDS, 3595L) }
        openDialog()
        waitForTime(3595, shown = "59:55")
        inDialog(str(R.string.rest_timer_more)).performClick()
        waitForTime(3600, shown = "60:00")
        playButton(3600).assertExists()
        inDialog(str(R.string.rest_timer_more)).assertIsNotEnabled()
        inDialog(str(R.string.rest_timer_less)).assertIsEnabled()
    }

    /**
     * Scenario 3: with workout-timer auto-start on and no time for today, saving the day's first set starts it. The app
     * is in its dark theme, so the notification is Volt although the emulator's system theme is light (T300).
     */
    @Test
    fun savingTheDaysFirstSetStartsTheWorkoutTimer() {
        runBlocking {
            preferences.set(PrefKeys.WORKOUT_TIME_AUTO_START_ENABLED, true)
            preferences.set(PrefKeys.APP_THEME, AppTheme.DARK.name)
        }
        launch()
        openFromPicker(BENCH_NAME)

        saveSet(weight = "100", reps = "5")

        rule.waitUntil(TIMEOUT) { runBlocking { workoutTimer.running.first() } != null }
        val started = runBlocking { workoutTimer.running.first() }!!
        assertEquals(today.toString(), started.workoutDate)
        rule.waitUntil(TIMEOUT) { activeNotification(TimerNotifications.WORKOUT_NOTIFICATION_ID) != null }
        assertLiftMatrixIcon(activeNotification(TimerNotifications.WORKOUT_NOTIFICATION_ID)!!, accent = VOLT)

        // The second set isn't the day's first, so the running timer keeps its start.
        saveSet(weight = "100", reps = "4")
        rule.waitUntil(TIMEOUT) { log.daySets(today).size == 2 }
        rule.waitForIdle()
        assertEquals(started, runBlocking { workoutTimer.running.first() })
        assertNull(times.forDate(today))
    }

    /** Independent test, second half: with auto-stop on, ticking the day's last set complete saves the duration. */
    @Test
    fun tickingTheLastSetCompleteStopsTheWorkoutTimerAndSavesTheTime() {
        log.insert(BENCH, today, SetValues(100.0, 5))
        log.insert(BENCH, today, SetValues(100.0, 4))
        runBlocking {
            preferences.set(PrefKeys.MARK_SETS_COMPLETE, true)
            preferences.set(PrefKeys.WORKOUT_TIME_AUTO_STOP_ENABLED, true)
            workoutTimer.start(today)
        }
        launch()
        rule.onNodeWithText(BENCH_NAME).performClick() // Today's workout, on Home.
        waitFor(hasContentDescription(str(R.string.set_complete)))

        rule.onAllNodesWithContentDescription(str(R.string.set_complete))[0].performClick()
        rule.waitUntil(TIMEOUT) { log.daySets(today).count { it.isComplete } == 1 }
        rule.waitForIdle()
        assertNotNull(runBlocking { workoutTimer.running.first() })

        rule.onAllNodesWithContentDescription(str(R.string.set_complete))[1].performClick()
        rule.waitUntil(TIMEOUT) { times.forDate(today) != null }
        assertNull(runBlocking { workoutTimer.running.first() })
        val saved = times.forDate(today)!!
        assertEquals(today, saved.start?.date)
        assertNotNull(saved.end)
        rule.waitUntil(TIMEOUT) { activeNotification(TimerNotifications.WORKOUT_NOTIFICATION_ID) == null }
    }

    /** Settings › Rest Timer › Auto Start: once on, a save starts a rest with the default duration. */
    @Test
    fun autoStartFromSettingsStartsARestAfterASave() {
        launch()
        rule.onNode(hasText(str(R.string.nav_settings)) and navigationItem()).performClick()
        rule.onNodeWithText(str(R.string.settings_rest_auto_start)).performScrollTo().performClick()
        rule.waitUntil(TIMEOUT) { runBlocking { preferences.get(PrefKeys.REST_TIMER_AUTO_START) } }
        rule.onNode(hasText(str(R.string.nav_today)) and navigationItem()).performClick()
        openFromPicker(BENCH_NAME)

        saveSet(weight = "100", reps = "5")

        rule.waitUntil(TIMEOUT) { restTimer.state.value is RestTimerState.Running }
        val running = restTimer.state.value as RestTimerState.Running
        assertEquals(BENCH, running.exerciseId)
        assertEquals(PrefKeys.REST_TIMER_SECONDS.default.toInt(), running.totalSeconds)
    }

    /**
     * The independent test's first half: a rest started from the dialog keeps counting in its foreground notification
     * with the app in the background, shows "Rest over" at zero while the alert runs, then the notification and the
     * service go.
     */
    @Test
    fun aRestCountsDownInTheBackgroundAndAlertsAtZero() {
        runBlocking { preferences.set(PrefKeys.REST_TIMER_VIBRATE, true) }
        launch()
        openFromPicker(BENCH_NAME)
        startRestFromDialog(seconds = 3)
        rule.waitUntil(TIMEOUT) { activeNotification(TimerNotifications.REST_NOTIFICATION_ID) != null }
        val first = activeNotification(TimerNotifications.REST_NOTIFICATION_ID)!!
        assertTrue(first.flags and Notification.FLAG_FOREGROUND_SERVICE != 0)
        assertLiftMatrixIcon(first, accent = ULTRAVIOLET) // The default Light theme.

        instrumentation.runOnMainSync { rule.activity.moveTaskToBack(true) }
        val seen = linkedSetOf<String>()
        val deadline = System.currentTimeMillis() + BACKGROUND_TIMEOUT
        while (System.currentTimeMillis() < deadline && (host.active.value || seen.isEmpty())) {
            activeNotification(TimerNotifications.REST_NOTIFICATION_ID)
                ?.extras?.getCharSequence(Notification.EXTRA_TEXT)?.toString()
                ?.let(seen::add)
            Thread.sleep(POLL_MILLIS)
        }

        var state = Lifecycle.State.RESUMED
        instrumentation.runOnMainSync { state = rule.activity.lifecycle.currentState }
        assertTrue("the activity stayed in the background, $state", !state.isAtLeast(Lifecycle.State.STARTED))
        assertTrue("counted down in the background: $seen", seen.any { it == leftText(1) || it == leftText(2) })
        assertTrue("alerted at zero: $seen", str(R.string.rest_timer_notification_over) in seen)
        assertEquals(RestTimerState.Idle, restTimer.state.value)
        assertTrue(!host.active.value)
        waitUntil { activeNotification(TimerNotifications.REST_NOTIFICATION_ID) == null }
    }

    /**
     * T310: the rest timer's service is `specialUse`, with the reason Google Play reviews, and the app no longer asks
     * for the media playback permission.
     */
    @Test
    fun theRestTimerServiceIsDeclaredAsSpecialUse() {
        val service = ComponentName(context, RestTimerService::class.java)
        val type = context.packageManager.getServiceInfo(service, 0).foregroundServiceType
        assertEquals(ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE, type)

        val permissions = context.packageManager
            .getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS)
            .requestedPermissions.orEmpty().toList()
        assertTrue(Manifest.permission.FOREGROUND_SERVICE_SPECIAL_USE in permissions)
        assertFalse(Manifest.permission.FOREGROUND_SERVICE_MEDIA_PLAYBACK in permissions)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val reason = context.packageManager
                .getProperty(PackageManager.PROPERTY_SPECIAL_USE_FGS_SUBTYPE, service).string
            assertFalse("a reason for Google Play's review", reason.isNullOrBlank())
        }
    }

    /**
     * T304: the rest timer's channel alerts at the default level, so Android shows its icon in the status bar, but has
     * no sound or vibration of its own; the old silent channel is gone. The workout timer's channel stays silent. A
     * rest's notification is on the new channel and alerts only once, so the updates every second stay quiet.
     */
    @Test
    fun theRestChannelShowsInTheStatusBarWithoutSoundOrVibration() {
        val channel = notifications.getNotificationChannel(TimerNotifications.REST_CHANNEL)
        assertNotNull("the rest channel exists", channel)
        assertEquals(NotificationManager.IMPORTANCE_DEFAULT, channel.importance)
        assertNull(channel.sound)
        assertFalse(channel.shouldVibrate())
        assertFalse(channel.canShowBadge())
        assertNull("the old silent channel is deleted", notifications.getNotificationChannel(OLD_REST_CHANNEL))
        assertEquals(
            NotificationManager.IMPORTANCE_LOW,
            notifications.getNotificationChannel(TimerNotifications.WORKOUT_CHANNEL).importance,
        )

        host.start(BENCH, 120)
        waitUntil { activeNotification(TimerNotifications.REST_NOTIFICATION_ID) != null }
        val posted = activeNotification(TimerNotifications.REST_NOTIFICATION_ID)!!
        assertEquals(TimerNotifications.REST_CHANNEL, posted.channelId)
        assertTrue("alerts only once", posted.flags and Notification.FLAG_ONLY_ALERT_ONCE != 0)
    }

    /**
     * T306: a full hour shows as 60:00 in the running pill and the notification, as in the dialog, never 1:00:00. The
     * pill is shown on its own and the host driven directly, so the first second can't pass before the check.
     */
    @Test
    fun aFullHourShowsAsSixtyMinutesInThePillAndTheNotification() {
        rule.setAccessibleContent { RunningPill(RestTimerState.Running(BENCH, 3600, 3600), onClick = {}) }
        assertEquals("60:00", pillTime())

        host.start(BENCH, 3600)
        waitUntil { notificationText() != null }
        assertEquals(str(R.string.rest_timer_notification_left, "60:00"), notificationText())
        host.update(3599)
        waitUntil { notificationText() == str(R.string.rest_timer_notification_left, "59:59") }
    }

    /** T306: the exercise notes dialog shows a one-hour default rest as 60:00 too. */
    @Test
    fun theExerciseNotesShowAOneHourDefaultRestAsSixtyMinutes() {
        exercises.updateDefaultRestTime(BENCH, 3600)
        launch()
        openFromPicker(BENCH_NAME)
        rule.onNodeWithContentDescription(str(R.string.notes_open)).performClick()
        waitFor(hasAnyAncestor(isDialog()) and hasText(str(R.string.notes_rest_time)))
        rule.onNode(hasAnyAncestor(isDialog()) and hasText("60:00")).assertExists()
    }

    /**
     * T307: the notification's bar shows the time gone, like the pill's: empty when the rest starts, growing as it
     * runs, and full once it is over.
     */
    @Test
    fun theNotificationBarFillsAsTheRestRuns() {
        host.start(BENCH, 120)
        waitUntil { activeNotification(TimerNotifications.REST_NOTIFICATION_ID) != null }
        assertEquals(120, notificationExtra(Notification.EXTRA_PROGRESS_MAX))
        assertEquals("empty at the start", 0, notificationExtra(Notification.EXTRA_PROGRESS))

        host.update(90)
        waitUntil { notificationText() == leftText(90) }
        assertEquals("30 s of 120 gone", 30, notificationExtra(Notification.EXTRA_PROGRESS))

        host.alert(sound = false, volume = 0f, vibrate = false)
        waitUntil { notificationText() == str(R.string.rest_timer_notification_over) }
        assertEquals("full once over", 120, notificationExtra(Notification.EXTRA_PROGRESS))
        host.stop()
        waitUntil { activeNotification(TimerNotifications.REST_NOTIFICATION_ID) == null }
    }

    private fun launch() {
        rule.setAccessibleContent { AppNavHost() }
        rule.waitForIdle()
    }

    private fun openFromPicker(name: String) {
        rule.onNodeWithText(str(R.string.home_start_new_workout)).performClick()
        rule.onNode(hasScrollToNodeAction() and verticalList()).performScrollToNode(hasText(name))
        rule.onNodeWithText(name).performClick()
        waitFor(hasText(saveLabel()))
    }

    /** The seconds can't be typed, so the global default is set to [seconds] first and the dialog opens on it. */
    private fun startRestFromDialog(seconds: Int) {
        assertEquals("no rest left running", RestTimerState.Idle, restTimer.state.value)
        runBlocking { preferences.set(PrefKeys.REST_TIMER_SECONDS, seconds.toLong()) }
        openDialog()
        waitForTime(seconds, shown = "%d:%02d".format(seconds / 60, seconds % 60))
        playButton(seconds).performClick()
    }

    private fun openDialog() {
        rule.onNodeWithContentDescription(str(R.string.rest_timer_open)).performClick()
    }

    /** By its full label, in the dialog: the app bar's timer button is labelled "Start rest timer" too. */
    private fun playButton(seconds: Int): SemanticsNodeInteraction =
        rule.onNode(
            hasContentDescription(str(R.string.rest_timer_play, spokenTime(seconds))) and hasAnyAncestor(isDialog()),
        )

    private fun inDialog(description: String): SemanticsNodeInteraction =
        rule.onNode(hasContentDescription(description) and hasAnyAncestor(isDialog()))

    /** Waits for the dialog's time to show [shown] (M:SS) and read as [seconds] in minutes and seconds. */
    private fun waitForTime(seconds: Int, shown: String) {
        waitFor(hasAnyAncestor(isDialog()) and hasText(shown) and hasContentDescription(spokenTime(seconds)))
    }

    /** The dialog's time: the node in the dialog that shows M:SS. */
    private fun timeValue(): SemanticsNodeInteraction = rule.onNode(
        hasAnyAncestor(isDialog()) and SemanticsMatcher("shows M:SS") { node ->
            node.config.getOrNull(SemanticsProperties.Text)?.singleOrNull()?.text?.matches(MINUTES_SECONDS) == true
        },
    )

    /** The seconds the dialog's time shows, from its M:SS. */
    private fun shownSeconds(): Int {
        val shown = timeValue().fetchSemanticsNode().config[SemanticsProperties.Text].single().text
        val (minutes, seconds) = shown.split(":").map(String::toInt)
        return minutes * 60 + seconds
    }

    /** A time as TalkBack reads it: "3 minutes", "1 minute 15 seconds", "50 seconds" (design "Set rest timer"). */
    private fun spokenTime(total: Int): String {
        val minutes = total / 60
        val seconds = total % 60
        val minutesText = plural(R.plurals.duration_minutes_spoken, minutes)
        val secondsText = plural(R.plurals.duration_seconds_spoken, seconds)
        return when {
            minutes == 0 -> secondsText
            seconds == 0 -> minutesText
            else -> str(R.string.duration_minutes_seconds_spoken, minutesText, secondsText)
        }
    }

    /** A label's text before its time, such as "Pause rest timer, ". */
    private fun labelPrefix(@StringRes id: Int): String = str(id, "\u0000").substringBefore("\u0000")

    private fun plural(@PluralsRes id: Int, count: Int): String =
        context.resources.getQuantityString(id, count, count)

    private fun saveSet(weight: String, reps: String) {
        rule.onNodeWithContentDescription("${str(R.string.field_weight)} (kg)").performTextReplacement(weight)
        rule.onNodeWithContentDescription(str(R.string.field_reps)).performTextReplacement(reps)
        // With the keyboard open the screen ends at its top, so Save may need a scroll first, as by hand (T294).
        rule.onNodeWithText(saveLabel()).performScrollTo().performClick()
    }

    /** T300: the small icon is N1 (`ic_notification`), on the colour for the app's theme. */
    private fun assertLiftMatrixIcon(notification: Notification, accent: Int) {
        assertEquals(R.drawable.ic_notification, notification.smallIcon.resId)
        assertEquals(accent, notification.color)
    }

    private fun activeNotification(id: Int): Notification? =
        notifications.activeNotifications.firstOrNull { it.id == id }?.notification

    private fun notificationText(): String? = activeNotification(TimerNotifications.REST_NOTIFICATION_ID)
        ?.extras?.getCharSequence(Notification.EXTRA_TEXT)?.toString()

    private fun notificationExtra(key: String): Int? =
        activeNotification(TimerNotifications.REST_NOTIFICATION_ID)?.extras?.getInt(key)

    /** The time the running pill shows, read through its layout action: TalkBack reads the pill's label instead. */
    private fun pillTime(): String {
        val pill = rule.onNode(hasContentDescription(runningPillPrefix(), substring = true)).fetchSemanticsNode()
        val results = mutableListOf<TextLayoutResult>()
        pill.config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
        return results.single().layoutInput.text.text
    }

    private fun waitFor(matcher: SemanticsMatcher) {
        rule.waitUntil(TIMEOUT) { rule.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }
    }

    /** Polls without the compose rule, which waits for an idle UI that a backgrounded activity never reports. */
    private fun waitUntil(condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + TIMEOUT
        while (!condition()) {
            check(System.currentTimeMillis() < deadline) { "Timed out" }
            Thread.sleep(POLL_MILLIS)
        }
    }

    private fun androidx.compose.ui.test.SemanticsNodeInteractionCollection.isPresent() =
        fetchSemanticsNodes().isNotEmpty()

    private fun verticalList(): SemanticsMatcher = SemanticsMatcher("vertical list") { node ->
        val info = node.config.getOrNull(SemanticsProperties.CollectionInfo)
        info != null && info.columnCount == 1 && info.rowCount > 1
    }

    private fun navigationItem(): SemanticsMatcher = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)

    /** "Rest timer, " — the running pill's spoken label, whatever the seconds left. */
    private fun runningPillPrefix(): String =
        context.resources.getQuantityString(R.plurals.rest_timer_running_description, 2, 2).substringBefore("2")

    private fun leftText(seconds: Long): String =
        str(R.string.rest_timer_notification_left, minutesSecondsText(seconds))

    private fun saveLabel() = str(R.string.track_save)

    private fun str(@StringRes id: Int, vararg args: Any): String = context.getString(id, *args)

    private companion object {
        const val BENCH = 37L
        const val SQUAT = 65L
        const val OLD_REST_CHANNEL = "rest_timer" // Before T304, when the rest channel was silent.
        const val BENCH_NAME = "Barbell Flat Bench Press"
        const val TIMEOUT = 5_000L
        const val BACKGROUND_TIMEOUT = 15_000L
        const val POLL_MILLIS = 100L
        const val VOLT = 0xFFC5F23A.toInt()
        const val ULTRAVIOLET = 0xFF5B3FD6.toInt()
        val MINUTES_SECONDS = Regex("\\d+:\\d{2}")
    }
}
