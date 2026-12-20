package com.hackerapps.c2k.ui.screen.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.hackerapps.c2k.R

/**
 * "Save runs to Health Connect". Switching it on asks for write permission first and only turns
 * on once it's granted; with the permission later withdrawn, a hint offers to ask again.
 */
@Composable
internal fun HealthConnectSetting(
    enabled: Boolean,
    permitted: Boolean,
    permissions: Set<String>,
    permissionRequest: ActivityResultContract<Set<String>, Set<String>>,
    onEnabledChange: (Boolean) -> Unit,
    onPermissionResult: (granted: Boolean) -> Unit
) {
    val request = rememberLauncherForActivityResult(permissionRequest) { granted ->
        onPermissionResult(granted.containsAll(permissions))
    }
    ListItem(
        headlineContent = { Text(stringResource(R.string.settings_health_connect)) },
        supportingContent = { Text(stringResource(R.string.settings_health_connect_subtitle)) },
        trailingContent = {
            Switch(
                checked = enabled && permitted,
                onCheckedChange = { on ->
                    when {
                        !on -> onEnabledChange(false)
                        permitted -> onEnabledChange(true)
                        else -> request.launch(permissions)
                    }
                },
                modifier = Modifier.testTag("toggle_health_connect")
            )
        }
    )
    if (enabled && !permitted) {
        Text(
            stringResource(R.string.settings_health_connect_no_permission),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
        )
        OutlinedButton(
            onClick = { request.launch(permissions) },
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp).testTag("button_health_connect_grant")
        ) {
            Text(stringResource(R.string.settings_health_connect_grant))
        }
    }
}

/** Why Starting Line asks for Health Connect access, and what it does with it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HealthPrivacyScreen(onBack: () -> Unit) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.health_privacy_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.nav_back))
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(stringResource(R.string.health_privacy_writes), style = MaterialTheme.typography.bodyLarge)
            Text(stringResource(R.string.health_privacy_no_reads), style = MaterialTheme.typography.bodyLarge)
            Text(stringResource(R.string.health_privacy_on_device), style = MaterialTheme.typography.bodyLarge)
        }
    }
}
