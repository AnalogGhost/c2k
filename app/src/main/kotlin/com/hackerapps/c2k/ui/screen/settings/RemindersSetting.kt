package com.hackerapps.c2k.ui.screen.settings

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.text.format.DateFormat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.hackerapps.c2k.R
import java.time.DayOfWeek
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.time.temporal.WeekFields
import java.util.Locale

/** The seven days in the order the locale's calendar shows them, starting on its first day. */
internal fun orderedWeek(locale: Locale): List<DayOfWeek> {
    val first = WeekFields.of(locale).firstDayOfWeek
    return (0L until 7L).map { first.plus(it) }
}

private fun notificationsAllowed(context: Context): Boolean =
    NotificationManagerCompat.from(context).areNotificationsEnabled() &&
        (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun RemindersSetting(
    enabled: Boolean,
    days: Set<DayOfWeek>,
    minuteOfDay: Int,
    onEnabledChange: (Boolean) -> Unit,
    onToggleDay: (DayOfWeek) -> Unit,
    onTimeChange: (Int) -> Unit
) {
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    // Checked on every recomposition, so it's current after a trip to the system settings; the
    // permission answer triggers one.
    var permissionAnswered by remember { mutableStateOf(0) }
    val allowed = permissionAnswered.let { notificationsAllowed(context) }
    val requestPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { permissionAnswered++ }
    var pickingTime by remember { mutableStateOf(false) }

    ListItem(
        headlineContent = { Text(stringResource(R.string.settings_reminders)) },
        supportingContent = { Text(stringResource(R.string.settings_reminders_subtitle)) },
        trailingContent = {
            Switch(
                checked = enabled,
                onCheckedChange = { on ->
                    onEnabledChange(on)
                    if (on && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !allowed) {
                        requestPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                },
                modifier = Modifier.testTag("toggle_reminders")
            )
        }
    )
    if (!enabled) return

    FlowRow(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        for (day in orderedWeek(locale)) {
            FilterChip(
                selected = day in days,
                onClick = { onToggleDay(day) },
                label = { Text(day.getDisplayName(TextStyle.SHORT, locale)) },
                modifier = Modifier.testTag("reminder_day_${day.name}")
            )
        }
    }
    val time = LocalTime.of(minuteOfDay / 60, minuteOfDay % 60)
    ListItem(
        headlineContent = { Text(stringResource(R.string.settings_reminder_time)) },
        trailingContent = {
            Text(
                DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale).format(time),
                style = MaterialTheme.typography.bodyLarge
            )
        },
        modifier = Modifier.clickable { pickingTime = true }.testTag("reminder_time")
    )
    if (days.isEmpty()) {
        HintText(stringResource(R.string.settings_reminders_no_days))
    }
    if (!allowed) {
        HintText(stringResource(R.string.settings_reminders_notifications_off))
    }

    if (pickingTime) {
        val state = rememberTimePickerState(
            initialHour = time.hour,
            initialMinute = time.minute,
            is24Hour = DateFormat.is24HourFormat(context)
        )
        AlertDialog(
            onDismissRequest = { pickingTime = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        onTimeChange(state.hour * 60 + state.minute)
                        pickingTime = false
                    },
                    modifier = Modifier.testTag("reminder_time_confirm")
                ) { Text(stringResource(android.R.string.ok)) }
            },
            dismissButton = {
                TextButton(onClick = { pickingTime = false }) { Text(stringResource(android.R.string.cancel)) }
            },
            text = { Column { TimePicker(state = state) } }
        )
    }
}

@Composable
private fun HintText(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.error,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
    )
}
