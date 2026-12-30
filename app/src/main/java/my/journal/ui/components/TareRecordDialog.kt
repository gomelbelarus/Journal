package my.journal.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import my.journal.R
import my.journal.model.TareFields
import my.journal.model.TareOptions
import my.journal.ui.theme.LocalUiScale

/**
 * Окно добавления / редактирования записи раздела «ТАРА» (биг-бэги и мешки):
 *  строка 1: объём | маркировка;
 *  строка 2: первичный остаток шт | приход шт | расход шт | брак шт;
 *  итог: конечный остаток = первичный остаток + приход − расход − брак.
 */
@Composable
fun TareRecordDialog(
    onDismiss: () -> Unit,
    onConfirm: (title: String, note: String) -> Unit,
    initial: TareFields? = null,
    isEdit: Boolean = false,
) {
    val haptics = rememberHaptics()
    val s = LocalUiScale.current

    var volume by remember { mutableStateOf(initial?.volume) }
    var marking by remember { mutableStateOf(initial?.marking) }
    var openingRaw by remember { mutableStateOf(initial?.opening.orEmpty()) }
    var incomingRaw by remember { mutableStateOf(initial?.incoming.orEmpty()) }
    var outgoingRaw by remember { mutableStateOf(initial?.outgoing.orEmpty()) }
    var defectRaw by remember { mutableStateOf(initial?.defect.orEmpty()) }

    fun digits(raw: String): String = raw.filter { it.isDigit() }.take(7)

    val closing = (openingRaw.toIntOrNull() ?: 0) +
        (incomingRaw.toIntOrNull() ?: 0) -
        (outgoingRaw.toIntOrNull() ?: 0) -
        (defectRaw.toIntOrNull() ?: 0)
    val canSubmit = volume != null && marking != null && openingRaw.isNotBlank()

    fun submit() {
        if (!canSubmit) {
            haptics.reject()
            return
        }
        val fields = TareFields(
            volume = volume,
            marking = marking,
            opening = openingRaw,
            incoming = incomingRaw,
            outgoing = outgoingRaw,
            defect = defectRaw,
        )
        onConfirm(fields.storedTitle(), fields.storedNote())
    }

    AnimatedDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) { dismiss ->
        Surface(
            shape = RoundedCornerShape(s.dp(24f)),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = s.dp(10f))
                .padding(vertical = s.dp(6f))
                .widthIn(max = 780.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = s.dp(14f), vertical = s.dp(16f)),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(s.dp(10f)),
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(s.dp(40f)),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            painter = painterResource(if (isEdit) R.drawable.ic_check else R.drawable.ic_tare),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(s.dp(20f)),
                        )
                    }
                }

                AutoScaledText(
                    text = if (isEdit) "РЕДАКТИРОВАТЬ ЗАПИСЬ" else "НОВАЯ ЗАПИСЬ",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(s.dp(6f)),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    LabeledDropdownButton(
                        label = "объем",
                        selected = volume,
                        options = TareOptions.volumes,
                        onSelect = { volume = it },
                        modifier = Modifier.weight(1f),
                    )
                    LabeledDropdownButton(
                        label = "маркировка",
                        selected = marking,
                        options = TareOptions.markings,
                        onSelect = { marking = it },
                        modifier = Modifier.weight(1.35f),
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(s.dp(6f)),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    LabeledNumericField(
                        label = "первичный остаток шт",
                        value = openingRaw,
                        onValueChange = { openingRaw = digits(it) },
                        keyboardType = KeyboardType.Number,
                        imeAction = ImeAction.Next,
                        onImeAction = {},
                        modifier = Modifier.weight(1.25f),
                    )
                    LabeledNumericField(
                        label = "приход шт",
                        value = incomingRaw,
                        onValueChange = { incomingRaw = digits(it) },
                        keyboardType = KeyboardType.Number,
                        imeAction = ImeAction.Next,
                        onImeAction = {},
                        modifier = Modifier.weight(0.95f),
                    )
                    LabeledNumericField(
                        label = "расход шт",
                        value = outgoingRaw,
                        onValueChange = { outgoingRaw = digits(it) },
                        keyboardType = KeyboardType.Number,
                        imeAction = ImeAction.Next,
                        onImeAction = {},
                        modifier = Modifier.weight(0.95f),
                    )
                    LabeledNumericField(
                        label = "брак шт",
                        value = defectRaw,
                        onValueChange = { defectRaw = digits(it) },
                        keyboardType = KeyboardType.Number,
                        imeAction = ImeAction.Done,
                        onImeAction = { submit() },
                        modifier = Modifier.weight(0.85f),
                    )
                }

                // Расчёт по алгоритму: первичный остаток + приход − расход − брак
                Surface(
                    shape = RoundedCornerShape(s.dp(14f)),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = s.dp(12f), vertical = s.dp(9f)),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        AutoScaledText(
                            text = "КОНЕЧНЫЙ ОСТАТОК: $closing ШТ",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            minFontSize = 8.5.sp,
                            maxSteps = 10,
                        )
                        Text(
                            text = buildString {
                                append(openingRaw.toIntOrNull() ?: 0)
                                append(" + ")
                                append(incomingRaw.toIntOrNull() ?: 0)
                                append(" − ")
                                append(outgoingRaw.toIntOrNull() ?: 0)
                                append(" − ")
                                append(defectRaw.toIntOrNull() ?: 0)
                                append(" = ")
                                append(closing)
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(s.dp(2f)))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(s.dp(10f)),
                ) {
                    OutlinedButton(
                        onClick = {
                            haptics.tap()
                            dismiss()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = s.dp(44f)),
                        contentPadding = PaddingValues(horizontal = s.dp(12f), vertical = s.dp(8f)),
                        shape = RoundedCornerShape(s.dp(16f)),
                    ) {
                        AutoScaledText(
                            text = "ОТМЕНА",
                            style = MaterialTheme.typography.labelLarge,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                        )
                    }
                    Button(
                        onClick = { submit() },
                        enabled = canSubmit,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = s.dp(44f)),
                        contentPadding = PaddingValues(horizontal = s.dp(12f), vertical = s.dp(8f)),
                        shape = RoundedCornerShape(s.dp(16f)),
                    ) {
                        AutoScaledText(
                            text = if (isEdit) "СОХРАНИТЬ" else "ДОБАВИТЬ",
                            style = MaterialTheme.typography.labelLarge,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}
