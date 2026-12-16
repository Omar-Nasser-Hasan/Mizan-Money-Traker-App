// Copyright (c) 2026 Mizan contributors
@file:Suppress("ktlint:standard:function-naming")

package app.mizan.ui.v2

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.ui.unit.dp
import app.mizan.R
import app.mizan.ui.v2.theme.Mizan
import app.mizan.ui.v2.theme.MizanType

@Composable
fun V2WelcomeScreen(
    onStart: () -> Unit,
    onRestore: () -> Unit,
) {
    Column(
        Modifier
            .fillMaxSize()
            .background(Mizan.colors.bg)
            .safeDrawingPadding()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Image(
            painterResource(R.drawable.ic_mizan_mark),
            contentDescription = stringResource(R.string.app_name),
            modifier = Modifier.size(88.dp),
        )
        Spacer(Modifier.height(20.dp))
        Text(stringResource(R.string.app_name), style = MizanType.onboardingTitle, color = Mizan.colors.text)
        Spacer(Modifier.height(8.dp))
        Text(stringResource(R.string.setup_tagline), style = MizanType.section, color = Mizan.colors.dim)
        Spacer(Modifier.height(64.dp))
        MizanButton(stringResource(R.string.setup_start), onStart, Modifier.fillMaxWidth())
        Spacer(Modifier.height(12.dp))
        MizanButton(stringResource(R.string.setup_restore), onRestore, Modifier.fillMaxWidth(), MizanButtonKind.Secondary)
    }
}
