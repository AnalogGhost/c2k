package com.hackerapps.c2k.ui.screen.workout

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.hackerapps.c2k.R
import kotlinx.coroutines.launch

/** How long the lock button has to be held, to lock or to unlock. */
const val LOCK_HOLD_MILLIS = 3_000

/**
 * The workout screen's lock. Held for three seconds, with a ring filling round it as it's held,
 * it locks the screen's controls, or unlocks them again; let go early and nothing changes, but
 * [onTooShort] is told so the screen can say to hold it. A screen reader activates it directly:
 * the hold guards against stray touches, which a screen reader's double tap isn't.
 */
@Composable
fun HoldToLockButton(
    locked: Boolean,
    onLockedChange: (Boolean) -> Unit,
    onTooShort: () -> Unit,
    modifier: Modifier = Modifier
) {
    val progress = remember { Animatable(0f) }
    val currentLocked by rememberUpdatedState(locked)
    val currentOnLockedChange by rememberUpdatedState(onLockedChange)
    val currentOnTooShort by rememberUpdatedState(onTooShort)
    val scope = rememberCoroutineScope()
    val description = stringResource(if (locked) R.string.workout_unlock else R.string.workout_lock)
    val state = stringResource(if (locked) R.string.workout_locked else R.string.workout_unlocked)

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(56.dp)
            .testTag("workout_lock_button")
            .semantics(mergeDescendants = true) {
                role = Role.Button
                contentDescription = description
                stateDescription = state
                onClick(label = description) { onLockedChange(!locked); true }
            }
            .pointerInput(Unit) {
                detectTapGestures(onPress = {
                    var done = false
                    // Changes the moment the ring is full, while the finger is still down.
                    val fill = scope.launch {
                        progress.snapTo(0f)
                        progress.animateTo(1f, tween(LOCK_HOLD_MILLIS, easing = LinearEasing))
                        done = true
                        currentOnLockedChange(!currentLocked)
                        progress.snapTo(0f)
                    }
                    val released = tryAwaitRelease()
                    if (!done) {
                        fill.cancel()
                        scope.launch { progress.snapTo(0f) }
                        if (released) currentOnTooShort()
                    }
                })
            }
    ) {
        CircularProgressIndicator(
            progress = { progress.value },
            modifier = Modifier.size(52.dp),
            strokeWidth = 3.dp,
            trackColor = MaterialTheme.colorScheme.outlineVariant
        )
        Icon(
            if (locked) Icons.Default.Lock else Icons.Default.LockOpen,
            contentDescription = null,
            tint = if (locked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
