package de.girocrab.wallet.platform

import androidx.compose.runtime.Composable
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.backhandler.BackHandler

/** Android back button or gesture, and the swipe from the left edge on iOS. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun SystemBackHandler(enabled: Boolean = true, onBack: () -> Unit) = BackHandler(enabled, onBack)
