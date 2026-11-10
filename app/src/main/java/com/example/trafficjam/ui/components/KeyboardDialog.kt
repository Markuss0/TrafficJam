package com.example.trafficjam.ui.components

import androidx.compose.foundation.layout.imePadding
import androidx.compose.ui.Modifier
import androidx.compose.ui.window.DialogProperties

/**
 * For dialogs with a text field: the dialog gets the keyboard insets itself and moves up above
 * the keyboard, so its buttons stay visible. Use with [keyboardAwareDialog] and a scrollable text.
 */
val KeyboardDialogProperties = DialogProperties(decorFitsSystemWindows = false)

fun Modifier.keyboardAwareDialog(): Modifier = imePadding()
