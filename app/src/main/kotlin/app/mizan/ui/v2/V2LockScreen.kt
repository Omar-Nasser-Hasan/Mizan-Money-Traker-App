// Copyright (c) 2026 Mizan contributors
@file:Suppress("ktlint:standard:function-naming")

package app.mizan.ui.v2

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.mizan.R
import app.mizan.ui.v2.theme.Mizan
import app.mizan.ui.v2.theme.MizanType

@Composable
fun V2LockScreen(
    timeoutSeconds: Int,
    onUnlock: () -> Unit,
    onDevicePin: () -> Unit,
    message: String? = null,
    prompting: Boolean = false,
) {
    Box(Modifier.fillMaxSize().background(Mizan.colors.bg).safeDrawingPadding()) {
        Column(
            Modifier.align(Alignment.Center).fillMaxWidth().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Image(
                painterResource(R.drawable.ic_mizan_mark),
                contentDescription = stringResource(R.string.app_name),
                modifier = Modifier.size(72.dp),
            )
            Spacer(Modifier.height(20.dp))
            Text(
                stringResource(R.string.lock_title),
                style = MizanType.screenTitle,
                color = Mizan.colors.text,
                textAlign = TextAlign.Center,
            )
            Text(stringResource(R.string.lock_hidden), style = MizanType.body, color = Mizan.colors.dim)
            Spacer(Modifier.height(24.dp))
            MizanButton(
                stringResource(R.string.lock_unlock),
                onUnlock,
                Modifier.fillMaxWidth(),
                MizanButtonKind.Secondary,
                enabled = !prompting,
            )
            MizanButton(
                stringResource(R.string.lock_device_pin),
                onDevicePin,
                Modifier.fillMaxWidth(),
                MizanButtonKind.Ghost,
                enabled = !prompting,
            )
            message?.let { Text(it, style = MizanType.bodySmall, color = Mizan.colors.warning, textAlign = TextAlign.Center) }
        }
        Text(
            if (timeoutSeconds == 0) stringResource(R.string.lock_immediate) else stringResource(R.string.lock_timeout, timeoutSeconds),
            Modifier.align(Alignment.BottomCenter).padding(24.dp),
            style = MizanType.bodySmall,
            color = Mizan.colors.dim,
            textAlign = TextAlign.Center,
        )
    }
}

/** The protected branch is absent from the composition until authentication succeeds. */
@Composable
fun V2PrivacyGate(
    blocked: Boolean,
    timeoutSeconds: Int,
    onUnlock: () -> Unit,
    onDevicePin: () -> Unit,
    message: String? = null,
    prompting: Boolean = false,
    content: @Composable () -> Unit,
) {
    if (blocked) V2LockScreen(timeoutSeconds, onUnlock, onDevicePin, message, prompting) else content()
}
