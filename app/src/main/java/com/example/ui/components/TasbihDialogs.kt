package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.DhikrEntity

@Composable
fun TargetGoalDialog(
    currentTarget: Int,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit,
) {
    val presets = listOf(33, 100, 1000)
    var inputText by remember { mutableStateOf(currentTarget.toString()) }
    var isError by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(R.string.action_set_goal),
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    presets.forEach { preset ->
                        FilterChip(
                            selected = inputText == preset.toString(),
                            onClick = {
                                inputText = preset.toString()
                                isError = false
                            },
                            label = { Text(preset.toString()) },
                            modifier = Modifier.testTag("goal_preset_$preset"),
                        )
                    }
                }
                OutlinedTextField(
                    value = inputText,
                    onValueChange = {
                        inputText = it.filter { ch -> ch.isDigit() }
                        isError = false
                    },
                    label = { Text(stringResource(R.string.field_dhikr_goal)) },
                    singleLine = true,
                    isError = isError,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    supportingText = if (isError) {
                        { Text(stringResource(R.string.validation_goal_invalid)) }
                    } else null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("goal_custom_input"),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val value = inputText.toIntOrNull()
                    if (value == null || value <= 0) {
                        isError = true
                    } else {
                        onConfirm(value.coerceAtMost(100_000))
                    }
                },
                modifier = Modifier.testTag("goal_save_button"),
            ) {
                Text(stringResource(R.string.action_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}

@Composable
fun CustomDhikrDialog(
    editingItem: DhikrEntity? = null,
    onDismiss: () -> Unit,
    onSave: (title: String, synonymsCsv: String, target: Int) -> Unit,
) {
    var title by remember { mutableStateOf(editingItem?.title.orEmpty()) }
    var synonyms by remember { mutableStateOf(editingItem?.synonymsCsv.orEmpty()) }
    var goalText by remember { mutableStateOf((editingItem?.targetCount ?: 100).toString()) }
    var titleError by remember { mutableStateOf(false) }
    var goalError by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (editingItem == null) stringResource(R.string.action_add_custom)
                else stringResource(R.string.action_edit_custom),
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = {
                        title = it
                        titleError = false
                    },
                    label = { Text(stringResource(R.string.field_dhikr_title)) },
                    placeholder = { Text("مثال: ربي اغفر لي ولوالدي") },
                    isError = titleError,
                    supportingText = if (titleError) {
                        { Text(stringResource(R.string.validation_title_required)) }
                    } else null,
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("custom_dhikr_title_input"),
                )
                OutlinedTextField(
                    value = synonyms,
                    onValueChange = { synonyms = it },
                    label = { Text(stringResource(R.string.field_dhikr_synonyms)) },
                    placeholder = { Text("رب اغفر لي، ربي اغفرلي") },
                    minLines = 2,
                    maxLines = 3,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("custom_dhikr_synonyms_input"),
                )
                Spacer(modifier = Modifier.height(2.dp))
                OutlinedTextField(
                    value = goalText,
                    onValueChange = {
                        goalText = it.filter { ch -> ch.isDigit() }
                        goalError = false
                    },
                    label = { Text(stringResource(R.string.field_dhikr_goal)) },
                    isError = goalError,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    supportingText = if (goalError) {
                        { Text(stringResource(R.string.validation_goal_invalid)) }
                    } else null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("custom_dhikr_goal_input"),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmedTitle = title.trim()
                    val parsedGoal = goalText.toIntOrNull()
                    titleError = trimmedTitle.isEmpty()
                    goalError = parsedGoal == null || parsedGoal <= 0
                    if (!titleError && !goalError && parsedGoal != null) {
                        onSave(trimmedTitle, synonyms.trim(), parsedGoal.coerceAtMost(100_000))
                    }
                },
                modifier = Modifier.testTag("custom_dhikr_save_button"),
            ) {
                Text(stringResource(R.string.action_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}

@Composable
fun ResetConfirmDialog(
    dhikrTitle: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.reset_dialog_title)) },
        text = {
            Text("${stringResource(R.string.reset_dialog_message)}\n\n($dhikrTitle)")
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                modifier = Modifier.testTag("reset_confirm_button"),
            ) {
                Text(stringResource(R.string.action_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}

@Composable
fun ClearHistoryDialog(
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.setting_clear_history)) },
        text = { Text(stringResource(R.string.setting_clear_history_confirm)) },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                modifier = Modifier.testTag("clear_history_confirm_button"),
            ) {
                Text(stringResource(R.string.action_delete))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}
