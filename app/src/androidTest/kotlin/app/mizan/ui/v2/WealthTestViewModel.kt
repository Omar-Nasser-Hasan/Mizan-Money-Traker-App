// Copyright (c) 2026 Mizan contributors
package app.mizan.ui.v2

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.lifecycle.viewmodel.CreationExtras
import app.mizan.data.repository.MizanRepository

/** A Wealth view model for tests that compose the screen without an activity; one per composition. */
@Composable
internal fun rememberWealthViewModel(repository: MizanRepository): V2WealthViewModel =
    remember(repository) { V2WealthViewModel.factory(repository, null).create(V2WealthViewModel::class.java, CreationExtras.Empty) }
