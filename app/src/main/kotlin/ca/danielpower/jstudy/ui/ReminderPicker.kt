package ca.danielpower.jstudy.ui

import android.Manifest
import android.os.Build
import android.text.format.DateFormat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import ca.danielpower.jstudy.core.ReminderClock
import ca.danielpower.jstudy.reminder.DailyReminder
import java.time.LocalTime

/**
 * Returns a function that asks for a reminder time, then for permission to
 * post notifications if Android needs it, and passes the chosen minute of
 * the day to [onChosen]. Nothing is asked for until it's called, and
 * [onChosen] isn't called if the time picker or the permission is refused.
 * The picker is the app's own (#1837), not Android's clock face.
 */
@Composable
fun rememberReminderPicker(onChosen: (minuteOfDay: Int) -> Unit): (current: Int?) -> Unit {
    val context = LocalContext.current
    val chosen by rememberUpdatedState(onChosen)
    var pending by remember { mutableStateOf<Int?>(null) }
    // The time the picker opened on while it shows; kept through a rotation.
    var opened by rememberSaveable { mutableStateOf<Int?>(null) }
    val askPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val minute = pending
        pending = null
        if (granted && minute != null) chosen(minute)
    }
    opened?.let { start ->
        ReminderTimeDialog(
            start = start,
            h24 = phoneIs24Hour(),
            onCancel = { opened = null },
            onSet = { minuteOfDay ->
                opened = null
                if (!DailyReminder.canNotify(context) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pending = minuteOfDay
                    askPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    chosen(minuteOfDay)
                }
            },
        )
    }
    return { current ->
        // The picker opens on the current time when no reminder has been set before.
        opened = current ?: LocalTime.now().let { it.hour * 60 + it.minute }
    }
}

/** Whether the phone shows times on a 24-hour clock, its own setting, which the picker and the time it names follow. */
@Composable
fun phoneIs24Hour(): Boolean = DateFormat.is24HourFormat(LocalContext.current)

/** A minute of the day as the phone shows times, like "7:30 PM" or "19:30". */
fun reminderTime(minuteOfDay: Int, h24: Boolean): String = ReminderClock.label(minuteOfDay, h24)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReminderTimeDialog(start: Int, h24: Boolean, onCancel: () -> Unit, onSet: (Int) -> Unit) {
    // A sheet, as the app's other questions are, opened whole: half open, large text left Set below the screen's edge.
    ModalBottomSheet(
        onDismissRequest = onCancel,
        modifier = Modifier.statusBarsPadding(),
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        ReminderTimePicker(start, h24, onCancel, onSet)
    }
}

/**
 * The picker itself: the time, large; a few common times, one tap each;
 * hour and minutes steppers and AM / PM (on a 12-hour phone) for any other;
 * then Cancel and Set. The choices scroll at large text, the buttons stay.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ReminderTimePicker(start: Int, h24: Boolean, onCancel: () -> Unit, onSet: (Int) -> Unit) {
    var minute by rememberSaveable { mutableStateOf(Math.floorMod(start, ReminderClock.DAY)) }
    // A stepper says the whole time itself, so the large time is announced only after a chip, or TalkBack said it twice.
    var stepped by remember { mutableStateOf(false) }
    val pick = { to: Int -> stepped = false; minute = to }
    val step = { to: Int -> stepped = true; minute = to }
    val shown = reminderTime(minute, h24)
    val scroll = rememberScrollState()
    Column(Modifier.semantics { paneTitle = "Reminder time" }) {
        // At large text the choices scroll, never showing a half row at the foot (#1732's rule).
        FoldColumn(
            scroll,
            Modifier.weight(1f, fill = false).padding(start = 24.dp, end = 24.dp),
            Arrangement.spacedBy(14.dp),
        ) {
            Text(
                "Remind me at",
                fontFamily = Gothic,
                fontWeight = FontWeight.Bold,
                fontSize = 22.sp,
                lineHeight = 1.3.em,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                shown,
                modifier = Modifier.fillMaxWidth().semantics { if (!stepped) liveRegion = LiveRegionMode.Polite },
                textAlign = TextAlign.Center,
                fontFamily = Gothic,
                fontWeight = FontWeight.Bold,
                fontSize = 40.sp,
                lineHeight = 1.25.em,
            )
            FlowRow(
                Modifier.fillMaxWidth().selectableGroup(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ReminderClock.PRESETS.forEach { preset ->
                    Box(Modifier.wholeAtFold()) {
                        WashiChip(selected = preset == minute, onClick = { pick(preset) }, label = reminderTime(preset, h24))
                    }
                }
            }
            Box(Modifier.wholeAtFold()) {
                Stepper(
                    "Hour",
                    ReminderClock.hourShown(minute, h24).toString(),
                    "An hour earlier",
                    "An hour later",
                    said = shown,
                ) { step(ReminderClock.stepHour(minute, it)) }
            }
            Box(Modifier.wholeAtFold()) {
                Stepper(
                    "Minutes",
                    (minute % 60).toString().padStart(2, '0'),
                    "${ReminderClock.MINUTE_STEP} minutes earlier",
                    "${ReminderClock.MINUTE_STEP} minutes later",
                    said = shown,
                ) { step(ReminderClock.stepMinutes(minute, it)) }
            }
            if (!h24) {
                Row(
                    Modifier.selectableGroup().wholeAtFold(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val pm = ReminderClock.isPm(minute)
                    WashiChip(selected = !pm, onClick = { pick(ReminderClock.withPm(minute, false)) }, label = "AM")
                    WashiChip(selected = pm, onClick = { pick(ReminderClock.withPm(minute, true)) }, label = "PM")
                }
            }
        }
        MoreBelow(scroll)
        val cancel: @Composable (Modifier) -> Unit = { m ->
            SecondaryButton(onClick = onCancel, modifier = m.heightIn(min = 56.dp)) { Text("Cancel", fontSize = 18.sp) }
        }
        val set: @Composable (Modifier) -> Unit = { m ->
            PrimaryButton(onClick = { onSet(minute) }, modifier = m.heightIn(min = 56.dp)) {
                Text("Set", fontSize = 18.sp, fontWeight = FontWeight.Bold)
            }
        }
        // Side by side, "Cancel" broke inside the word at text size 2.0: there they stack, Set first.
        if (largeText()) {
            Column(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                set(Modifier.fillMaxWidth())
                cancel(Modifier.fillMaxWidth())
            }
        } else {
            Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, bottom = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                cancel(Modifier.weight(1f))
                set(Modifier.weight(1f))
            }
        }
    }
}
