package com.example.ui.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.window.Dialog
import com.example.R
import com.example.data.DateHelpers

private val LEAD_PRESETS = listOf(0, 5, 10, 15, 30, 60)

@Composable
fun LeadTimeSelector(
    minutesBefore: Int,
    onSelectMinutes: (Int) -> Unit,
    label: String = "Notify before",
    modifier: Modifier = Modifier
) {
    var showCustomDialog by remember { mutableStateOf(false) }
    val isCustom = minutesBefore !in LEAD_PRESETS

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(text = label, style = MaterialTheme.typography.labelLarge)
            Text(
                text = DateHelpers.formatLeadTime(minutesBefore),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.secondary
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            LEAD_PRESETS.forEach { preset ->
                val chipText = when (preset) {
                    0 -> "At time"
                    60 -> "1h"
                    else -> "${preset}m"
                }
                FilterChip(
                    selected = minutesBefore == preset,
                    onClick = { onSelectMinutes(preset) },
                    label = { Text(chipText) },
                    shape = RoundedCornerShape(50),
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer
                    ),
                    modifier = Modifier.testTag("lead_time_chip_$preset")
                )
            }
            FilterChip(
                selected = isCustom,
                onClick = { showCustomDialog = true },
                label = {
                    Text(if (isCustom) DateHelpers.formatLeadTime(minutesBefore, compact = true).removePrefix("-") else "Custom")
                },
                shape = RoundedCornerShape(50),
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                    selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer
                ),
                modifier = Modifier.testTag("lead_time_chip_custom")
            )
        }
    }

    if (showCustomDialog) {
        var text by remember { mutableStateOf(minutesBefore.coerceIn(0, 1440).toString()) }
        val parsed = text.toIntOrNull()
        val isValid = parsed != null && parsed in 0..1440

        Dialog(onDismissRequest = { showCustomDialog = false }) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("Custom notification timing", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Enter how many minutes before the scheduled time to notify (0–1440).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = text,
                        onValueChange = { if (it.length <= 4 && it.all(Char::isDigit)) text = it },
                        label = { Text("Minutes before") },
                        singleLine = true,
                        isError = text.isNotEmpty() && !isValid,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("custom_lead_minutes_input")
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(onClick = { showCustomDialog = false }) {
                            Text(stringResource(R.string.action_cancel))
                        }
                        TextButton(
                            onClick = {
                                if (parsed != null && isValid) {
                                    onSelectMinutes(parsed)
                                    showCustomDialog = false
                                }
                            },
                            enabled = isValid
                        ) {
                            Text("Apply")
                        }
                    }
                }
            }
        }
    }
}
