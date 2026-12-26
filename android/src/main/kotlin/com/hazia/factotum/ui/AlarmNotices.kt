package com.hazia.factotum.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.hazia.factotum.alarm.Notice

/**
 * SPEC:R13, R61, R207, R208: what the app says about its data and its alarms, inside the app; [onClose] takes away one
 * that stays until closed. A placeholder strip under the header until track B draws it.
 */
@Composable
fun AlarmNotices(notices: Set<Notice>, modifier: Modifier = Modifier, onClose: (Notice) -> Unit = {}) {
    if (notices.isEmpty()) return
    Column(modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).testTag("alarm-notices")) {
        notices.sortedBy { it.ordinal }.forEach {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(it.text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f).testTag("notice:${it.name}"))
                if (it.closes) TextButton({ onClose(it) }, Modifier.heightIn(min = 48.dp).testTag("notice-close:${it.name}")) { Text("Close") }
            }
        }
    }
}

/**
 * SPEC:R208: asks for notifications on Android 13 and later the first time the app has something to
 * notify ([hasReminders]: a reminder set on this device, or one a sync brought), not at first open.
 * It asks once: not again when the screen is made anew, and not after the person said no, which
 * Android would turn into a silent refusal; the "notifications off" notice (SPEC:R207) says it then.
 */
@Composable
fun AskForNotificationsWhenNeeded(hasReminders: Boolean, onAnswer: () -> Unit) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
    val context = LocalContext.current
    var asked by rememberSaveable { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { onAnswer() }
    LaunchedEffect(hasReminders) {
        val permission = Manifest.permission.POST_NOTIFICATIONS
        val granted = ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
        val saidNo = context.activity()?.let { ActivityCompat.shouldShowRequestPermissionRationale(it, permission) } == true
        if (hasReminders && !granted && !asked && !saidNo) {
            asked = true
            launcher.launch(permission)
        }
    }
}

/** The activity [this] context belongs to, through any wrappers around it. */
private tailrec fun Context.activity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.activity()
    else -> null
}
