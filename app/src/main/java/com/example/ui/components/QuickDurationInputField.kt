package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.util.DateUtils
import com.example.util.FormatUtils

/**
 * Fast 3-box validity/expiry duration input in the exact requested order:
 * Weeks (أسابيع) -> Months (أشهر) -> Days (أيام).
 * Converts Arabic/Persian digits and calculates exact target expiry epochDay from [baseEpochDay].
 */
@Composable
fun QuickDurationInputField(
    label: String,
    epochDay: Long?,
    onEpochDayChanged: (Long?) -> Unit,
    testTagPrefix: String,
    baseEpochDay: Long = DateUtils.todayEpochDay(),
    modifier: Modifier = Modifier
) {
    var weeksText by remember { mutableStateOf("") }
    var monthsText by remember { mutableStateOf("") }
    var daysText by remember { mutableStateOf("") }
    var lastEmittedEpochDay by remember { mutableStateOf<Long?>(null) }

    val weeksFocus = remember { FocusRequester() }
    val monthsFocus = remember { FocusRequester() }
    val daysFocus = remember { FocusRequester() }

    LaunchedEffect(epochDay, baseEpochDay) {
        if (epochDay != lastEmittedEpochDay) {
            lastEmittedEpochDay = epochDay
            if (epochDay == null) {
                weeksText = ""
                monthsText = ""
                daysText = ""
            } else {
                val parts = DateUtils.epochDayToDurationParts(epochDay, baseEpochDay)
                if (parts != null) {
                    weeksText = if (parts.weeks > 0) parts.weeks.toString() else ""
                    monthsText = if (parts.months > 0) parts.months.toString() else ""
                    daysText = if (parts.days > 0) parts.days.toString() else ""
                } else {
                    weeksText = ""
                    monthsText = ""
                    daysText = ""
                }
            }
        }
    }

    fun emitFromInputs(newWeeks: String, newMonths: String, newDays: String) {
        val w = newWeeks.toIntOrNull()?.coerceIn(0, 520) ?: 0
        val m = newMonths.toIntOrNull()?.coerceIn(0, 120) ?: 0
        val d = newDays.toIntOrNull()?.coerceIn(0, 3650) ?: 0
        val anyFilled = newWeeks.isNotEmpty() || newMonths.isNotEmpty() || newDays.isNotEmpty()
        val computed = if (!anyFilled || (w == 0 && m == 0 && d == 0)) {
            null
        } else {
            DateUtils.addDurationFromEpochDay(
                baseEpochDay = baseEpochDay,
                weeks = w,
                months = m,
                days = d
            )
        }
        lastEmittedEpochDay = computed
        onEpochDayChanged(computed)
    }

    val anyFilled = weeksText.isNotEmpty() || monthsText.isNotEmpty() || daysText.isNotEmpty()
    val wVal = weeksText.toIntOrNull() ?: 0
    val mVal = monthsText.toIntOrNull() ?: 0
    val dVal = daysText.toIntOrNull() ?: 0
    val hasPositiveDuration = wVal > 0 || mVal > 0 || dVal > 0

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
            if (anyFilled || epochDay != null) {
                IconButton(
                    onClick = {
                        weeksText = ""
                        monthsText = ""
                        daysText = ""
                        lastEmittedEpochDay = null
                        onEpochDayChanged(null)
                    },
                    modifier = Modifier.testTag("${testTagPrefix}_duration_clear_btn")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Clear,
                        contentDescription = "مسح المدة",
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        // Exact requested order: أسابيع (Weeks) -> أشهر (Months) -> أيام (Days)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = weeksText,
                onValueChange = { raw ->
                    val cleaned = DateUtils.normalizeDigitsOnly(raw).take(3)
                    weeksText = cleaned
                    emitFromInputs(cleaned, monthsText, daysText)
                },
                label = { Text("أسابيع") },
                placeholder = { Text("0") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                textStyle = MaterialTheme.typography.bodyLarge.copy(
                    textAlign = TextAlign.Center,
                    fontWeight = FontWeight.SemiBold
                ),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Number,
                    imeAction = ImeAction.Next
                ),
                keyboardActions = KeyboardActions(onNext = { monthsFocus.requestFocus() }),
                modifier = Modifier
                    .weight(1f)
                    .focusRequester(weeksFocus)
                    .testTag("${testTagPrefix}_weeks_input")
            )

            OutlinedTextField(
                value = monthsText,
                onValueChange = { raw ->
                    val cleaned = DateUtils.normalizeDigitsOnly(raw).take(3)
                    monthsText = cleaned
                    emitFromInputs(weeksText, cleaned, daysText)
                },
                label = { Text("أشهر") },
                placeholder = { Text("0") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                textStyle = MaterialTheme.typography.bodyLarge.copy(
                    textAlign = TextAlign.Center,
                    fontWeight = FontWeight.SemiBold
                ),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Number,
                    imeAction = ImeAction.Next
                ),
                keyboardActions = KeyboardActions(onNext = { daysFocus.requestFocus() }),
                modifier = Modifier
                    .weight(1f)
                    .focusRequester(monthsFocus)
                    .testTag("${testTagPrefix}_months_input")
            )

            OutlinedTextField(
                value = daysText,
                onValueChange = { raw ->
                    val cleaned = DateUtils.normalizeDigitsOnly(raw).take(3)
                    daysText = cleaned
                    emitFromInputs(weeksText, monthsText, cleaned)
                },
                label = { Text("أيام") },
                placeholder = { Text("0") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                textStyle = MaterialTheme.typography.bodyLarge.copy(
                    textAlign = TextAlign.Center,
                    fontWeight = FontWeight.SemiBold
                ),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Number,
                    imeAction = ImeAction.Done
                ),
                modifier = Modifier
                    .weight(1f)
                    .focusRequester(daysFocus)
                    .testTag("${testTagPrefix}_days_input")
            )
        }

        if (hasPositiveDuration && epochDay != null) {
            val summary = DateUtils.formatDurationPartsArabic(
                DateUtils.DurationParts(months = mVal, weeks = wVal, days = dVal)
            )
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.CheckCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "صالحة لمدة $summary • تاريخ الانتهاء: ${FormatUtils.ltr(DateUtils.formatFullDate(epochDay))}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        } else {
            Text(
                text = "تُحسب المدة بدءًا من اليوم بالترتيب: أسابيع ثم أشهر ثم أيام.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
