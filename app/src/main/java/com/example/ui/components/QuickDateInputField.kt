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
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
 * Fast, smooth 3-box date entry: Day (اليوم) / Month (الشهر) / Year (السنة).
 * Supports single-digit day/month (e.g. 1 / 4 / 2027), Arabic-Indic digits,
 * auto-advance on 2 digits or Next key, live strict calendar validation,
 * and an optional trailing Calendar icon button for visual picking.
 */
@Composable
fun QuickDateInputField(
    label: String,
    epochDay: Long?,
    onEpochDayChanged: (Long?) -> Unit,
    onOpenCalendarPicker: () -> Unit,
    testTagPrefix: String,
    modifier: Modifier = Modifier
) {
    var dayText by remember { mutableStateOf("") }
    var monthText by remember { mutableStateOf("") }
    var yearText by remember { mutableStateOf("") }
    var lastEmittedEpochDay by remember { mutableStateOf<Long?>(null) }

    val dayFocus = remember { FocusRequester() }
    val monthFocus = remember { FocusRequester() }
    val yearFocus = remember { FocusRequester() }

    // Synchronize boxes whenever epochDay changes externally (e.g., edit mode load or Calendar picker)
    LaunchedEffect(epochDay) {
        if (epochDay != lastEmittedEpochDay) {
            lastEmittedEpochDay = epochDay
            if (epochDay == null) {
                dayText = ""
                monthText = ""
                yearText = ""
            } else {
                val parts = DateUtils.epochDayToParts(epochDay)
                dayText = parts.day.toString()
                monthText = parts.monthOneBased.toString()
                yearText = parts.year.toString()
            }
        }
    }

    val anyFilled = dayText.isNotEmpty() || monthText.isNotEmpty() || yearText.isNotEmpty()
    val allComplete = dayText.isNotEmpty() && monthText.isNotEmpty() && yearText.length == 4
    val parsedEpoch = remember(dayText, monthText, yearText) {
        DateUtils.tryParseEpochDay(dayText, monthText, yearText)
    }
    val hasInvalidError = allComplete && parsedEpoch == null

    fun emitIfChanged(newDay: String, newMonth: String, newYear: String) {
        val parsed = DateUtils.tryParseEpochDay(newDay, newMonth, newYear)
        if (parsed != null) {
            lastEmittedEpochDay = parsed
            onEpochDayChanged(parsed)
        } else if (newDay.isEmpty() && newMonth.isEmpty() && newYear.isEmpty()) {
            lastEmittedEpochDay = null
            onEpochDayChanged(null)
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (epochDay != null && !hasInvalidError) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.CheckCircle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = FormatUtils.ltr(DateUtils.formatFullDate(epochDay)),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onOpenCalendarPicker,
                    modifier = Modifier.testTag("${testTagPrefix}_calendar_btn")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.CalendarMonth,
                        contentDescription = "فتح التقويم لاختيار التاريخ",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                if (anyFilled || epochDay != null) {
                    IconButton(
                        onClick = {
                            dayText = ""
                            monthText = ""
                            yearText = ""
                            lastEmittedEpochDay = null
                            onEpochDayChanged(null)
                        },
                        modifier = Modifier.testTag("${testTagPrefix}_clear_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Clear,
                            contentDescription = "مسح التاريخ",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Day box (اليوم)
            OutlinedTextField(
                value = dayText,
                onValueChange = { raw ->
                    val cleaned = DateUtils.normalizeDigitsOnly(raw).take(2)
                    dayText = cleaned
                    emitIfChanged(cleaned, monthText, yearText)
                    if (cleaned.length == 2) {
                        monthFocus.requestFocus()
                    }
                },
                label = { Text("اليوم", maxLines = 1) },
                placeholder = {
                    Text(
                        text = "1",
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                },
                textStyle = MaterialTheme.typography.bodyLarge.copy(
                    textAlign = TextAlign.Center,
                    fontWeight = FontWeight.SemiBold
                ),
                isError = hasInvalidError,
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Number,
                    imeAction = ImeAction.Next
                ),
                keyboardActions = KeyboardActions(onNext = { monthFocus.requestFocus() }),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .weight(1f)
                    .focusRequester(dayFocus)
                    .testTag("${testTagPrefix}_day_input")
            )

            // Month box (الشهر)
            OutlinedTextField(
                value = monthText,
                onValueChange = { raw ->
                    val cleaned = DateUtils.normalizeDigitsOnly(raw).take(2)
                    monthText = cleaned
                    emitIfChanged(dayText, cleaned, yearText)
                    if (cleaned.length == 2) {
                        yearFocus.requestFocus()
                    }
                },
                label = { Text("الشهر", maxLines = 1) },
                placeholder = {
                    Text(
                        text = "4",
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                },
                textStyle = MaterialTheme.typography.bodyLarge.copy(
                    textAlign = TextAlign.Center,
                    fontWeight = FontWeight.SemiBold
                ),
                isError = hasInvalidError,
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Number,
                    imeAction = ImeAction.Next
                ),
                keyboardActions = KeyboardActions(onNext = { yearFocus.requestFocus() }),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .weight(1f)
                    .focusRequester(monthFocus)
                    .testTag("${testTagPrefix}_month_input")
            )

            // Year box (السنة)
            OutlinedTextField(
                value = yearText,
                onValueChange = { raw ->
                    val cleaned = DateUtils.normalizeDigitsOnly(raw).take(4)
                    yearText = cleaned
                    emitIfChanged(dayText, monthText, cleaned)
                },
                label = { Text("السنة", maxLines = 1) },
                placeholder = {
                    Text(
                        text = "2027",
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                },
                textStyle = MaterialTheme.typography.bodyLarge.copy(
                    textAlign = TextAlign.Center,
                    fontWeight = FontWeight.SemiBold
                ),
                isError = hasInvalidError,
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Number,
                    imeAction = ImeAction.Done
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .weight(1.35f)
                    .focusRequester(yearFocus)
                    .testTag("${testTagPrefix}_year_input")
            )
        }

        if (hasInvalidError) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.padding(top = 2.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.ErrorOutline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = "تاريخ غير صالح — أدخل يومًا وشهرًا وسنة صحيحة (مثال: 1 / 4 / 2027)",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}
