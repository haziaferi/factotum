package com.hazia.factotum.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.hazia.factotum.alarm.Notice

/**
 * SPEC:R61, R207, R208: what the app says about its alarms, inside the app. A placeholder strip under
 * the header until track B draws it.
 */
@Composable
fun AlarmNotices(notices: Set<Notice>, modifier: Modifier = Modifier) {
    if (notices.isEmpty()) return
    Column(modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).testTag("alarm-notices")) {
        notices.sortedBy { it.ordinal }.forEach { Text(it.text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("notice:${it.name}")) }
    }
}

/**
 * SPEC:R208: asks for notifications on Android 13 and later the first time the app has something to
 * notify ([hasReminders]: a reminder set on this device, or one a sync brought), not at first open.
 */
@Composable
fun AskForNotificationsWhenNeeded(hasReminders: Boolean, onAnswer: () -> Unit) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
    val context = LocalContext.current
    var asked by remember { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { onAnswer() }
    LaunchedEffect(hasReminders) {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        if (hasReminders && !granted && !asked) {
            asked = true
            launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}
