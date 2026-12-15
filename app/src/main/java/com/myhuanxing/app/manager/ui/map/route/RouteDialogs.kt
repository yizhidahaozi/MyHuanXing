package com.myhuanxing.app.manager.ui.map.route

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.myhuanxing.app.R
import com.myhuanxing.app.data.ROUTE_MAX_VARIATION_PERCENT
import com.myhuanxing.app.data.model.RoadProfile
import com.myhuanxing.app.data.model.SpeedChoice
import kotlin.math.roundToInt

/** Asks for a name; offers Update / Save as new when the draft came from a saved route. */
@Composable
fun SaveRouteDialog(initialName: String, canUpdate: Boolean, onSave: (name: String, asNew: Boolean) -> Unit, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf(initialName) }
    val nameError = name.isBlank()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.route_save_title)) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text(stringResource(R.string.field_name)) },
                isError = nameError,
                supportingText = if (nameError) {
                    { Text(stringResource(R.string.validation_name_required)) }
                } else null,
                singleLine = true,
            )
        },
        confirmButton = {
            Row {
                if (canUpdate) {
                    TextButton(enabled = !nameError, onClick = { onSave(name, false) }) {
                        Text(stringResource(R.string.route_save_update))
                    }
                }
                TextButton(enabled = !nameError, onClick = { onSave(name, true) }) {
                    Text(stringResource(if (canUpdate) R.string.route_save_as_new else R.string.action_save))
                }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

@Composable
fun SetNumberDialog(count: Int, current: Int, onConfirm: (Int) -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf(current.toString()) }
    val number = text.toIntOrNull()?.takeIf { it in 1..count }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.route_set_number_title)) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text(stringResource(R.string.route_set_number_label, count)) },
                isError = number == null,
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )
        },
        confirmButton = {
            TextButton(enabled = number != null, onClick = { number?.let(onConfirm) }) {
                Text(stringResource(R.string.action_save))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

/** Route default speed and speed variation; with [followRoads], a Custom speed also gets a road profile. */
@Composable
fun DefaultSpeedDialog(
    choice: SpeedChoice,
    variationPercent: Int,
    followRoads: Boolean,
    onChange: (SpeedChoice) -> Unit,
    onVariationChange: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val step = 5
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.route_default_speed_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SpeedChoicePicker(choice = choice, allowDefault = false, onChange = { it?.let(onChange) })
                if (followRoads && choice is SpeedChoice.Custom) {
                    RoadProfilePicker(profile = choice.profile ?: RoadProfile.CAR, onChange = { onChange(choice.copy(profile = it)) })
                }
                Text(stringResource(R.string.route_default_variation_label, variationPercent))
                Text(
                    stringResource(R.string.route_default_variation_hint),
                    style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
                    color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Slider(
                    value = variationPercent.toFloat(),
                    onValueChange = {
                        val stepped = (it / step).roundToInt() * step
                        if (stepped != variationPercent) onVariationChange(stepped)
                    },
                    valueRange = 0f..ROUTE_MAX_VARIATION_PERCENT.toFloat(),
                    steps = ROUTE_MAX_VARIATION_PERCENT / step - 1,
                )
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.ok)) } },
    )
}

@Composable
fun ConfirmDialog(
    @StringRes title: Int,
    @StringRes message: Int,
    @StringRes confirmLabel: Int,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(title)) },
        text = { Text(stringResource(message)) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(stringResource(confirmLabel)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}
