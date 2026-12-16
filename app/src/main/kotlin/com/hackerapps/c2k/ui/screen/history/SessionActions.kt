package com.hackerapps.c2k.ui.screen.history

import android.content.Intent
import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.hackerapps.c2k.R
import com.hackerapps.c2k.data.db.entity.WorkoutSessionEntity
import com.hackerapps.c2k.ui.share.ShareCardDialog
import com.hackerapps.c2k.ui.share.ShareCardStats

/** What can be done with one past run, from History or the home screen's recent runs (issue #56). */
class SessionActions internal constructor(
    val share: (WorkoutSessionEntity) -> Unit,
    val exportGpx: (WorkoutSessionEntity) -> Unit,
    /** Asks first, then deletes. */
    val delete: (WorkoutSessionEntity) -> Unit
)

/** Session actions backed by [vm], with the share and delete dialogs they open. */
@Composable
fun rememberSessionActions(vm: HistoryViewModel): SessionActions {
    val context = LocalContext.current
    var shareTarget by remember { mutableStateOf<WorkoutSessionEntity?>(null) }
    var deleteTarget by remember { mutableStateOf<WorkoutSessionEntity?>(null) }

    shareTarget?.let { session ->
        ShareCardDialog(
            stats = ShareCardStats.of(session),
            loadRoute = { vm.routeOutline(session.id) },
            message = null,
            onDismiss = { shareTarget = null }
        )
    }

    deleteTarget?.let { session ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text(stringResource(R.string.history_delete_title)) },
            text = { Text(stringResource(R.string.history_delete_message)) },
            confirmButton = {
                TextButton(onClick = { vm.deleteSession(session); deleteTarget = null }) {
                    Text(stringResource(R.string.history_delete_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) {
                    Text(stringResource(R.string.history_delete_cancel))
                }
            }
        )
    }

    return remember(vm, context) {
        SessionActions(
            share = { shareTarget = it },
            exportGpx = { session ->
                if (session.distanceMeters > 0f) {
                    vm.exportGpxFile(session) { file ->
                        val intent = GpxExport.shareIntent(
                            context, file, "Starting Line route W${session.week}D${session.day}"
                        )
                        context.startActivity(
                            Intent.createChooser(intent, context.getString(R.string.history_export_gpx_chooser))
                        )
                    }
                }
            },
            delete = { deleteTarget = it }
        )
    }
}

/** A ⋮ button that opens [SessionMenu]. */
@Composable
fun SessionMenuButton(session: WorkoutSessionEntity, actions: SessionActions, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        IconButton(onClick = { open = true }, modifier = Modifier.testTag("session_menu")) {
            Icon(Icons.Default.MoreVert, contentDescription = stringResource(R.string.cd_more_options))
        }
        SessionMenu(session, actions, expanded = open, onDismiss = { open = false })
    }
}

/** Share, export the GPX route (when there is one) and delete. */
@Composable
fun SessionMenu(
    session: WorkoutSessionEntity,
    actions: SessionActions,
    expanded: Boolean,
    onDismiss: () -> Unit
) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        DropdownMenuItem(
            text = { Text(stringResource(R.string.share_card_title)) },
            leadingIcon = { Icon(Icons.Default.Share, contentDescription = null) },
            onClick = { onDismiss(); actions.share(session) },
            modifier = Modifier.testTag("session_share")
        )
        if (session.distanceMeters > 0f) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.history_export_gpx)) },
                leadingIcon = { Icon(Icons.Default.Route, contentDescription = null) },
                onClick = { onDismiss(); actions.exportGpx(session) },
                modifier = Modifier.testTag("session_export_gpx")
            )
        }
        DropdownMenuItem(
            text = { Text(stringResource(R.string.history_delete_confirm), color = MaterialTheme.colorScheme.error) },
            leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
            onClick = { onDismiss(); actions.delete(session) },
            modifier = Modifier.testTag("session_delete")
        )
    }
}
