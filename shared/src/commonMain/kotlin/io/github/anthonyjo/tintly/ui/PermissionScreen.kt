package io.github.anthonyjo.tintly.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.anthonyjo.tintly.resources.Res
import io.github.anthonyjo.tintly.resources.permission_close
import io.github.anthonyjo.tintly.resources.permission_message
import io.github.anthonyjo.tintly.resources.permission_open_settings
import io.github.anthonyjo.tintly.resources.permission_title

enum class PermissionStatus { Requesting, Granted, Denied }

/** Shows [content] only with camera permission; otherwise the request or the denied screen. */
@Composable
fun PermissionGate(
    status: PermissionStatus,
    onOpenSettings: () -> Unit,
    onClose: (() -> Unit)?,
    content: @Composable () -> Unit,
) {
    when (status) {
        PermissionStatus.Granted -> content()
        PermissionStatus.Denied -> PermissionDeniedScreen(onOpenSettings, onClose)
        PermissionStatus.Requesting -> Box(Modifier.fillMaxSize().background(Color.Black))
    }
}

@Composable
fun PermissionDeniedScreen(onOpenSettings: () -> Unit, onClose: (() -> Unit)?) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .padding(32.dp)
            .testTag("permissionDenied"),
    ) {
        Text(
            text = stringResource(Res.string.permission_title),
            color = Color.White,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(12.dp))
        Text(
            text = stringResource(Res.string.permission_message),
            color = Color(0xFFCCCCCC),
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(24.dp))
        Button(onClick = onOpenSettings) { Text(stringResource(Res.string.permission_open_settings)) }
        // Null where apps do not close themselves (iOS).
        if (onClose != null) TextButton(onClick = onClose) { Text(stringResource(Res.string.permission_close), color = Color.White) }
    }
}
