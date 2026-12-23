package my.journal.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import my.journal.R
import my.journal.model.ExportOptions
import my.journal.ui.theme.LocalUiScale

data class ExportRecordFields(
    val product: String? = null,
    val color: String? = null,
    val place: String? = null,
    val packaging: String? = null,
    val transport: String? = null,
    val transportUnits: String = "",
    val quantity: String = "",
)

private val UNITS_SUFFIX_REGEX = Regex("""^(.+?)\s*\((\d+)\s*ед\.\)$""")
private val QUANTITY_TOKEN_REGEX = Regex("""^(\d+(?:[.,]\d+)?)\s*т$""")

/**
 * Разбирает существующую запись раздела «ОТГРУЗКА НА ЭКСПОРТ» для редактирования.
 * Поддерживает все форматы:
 *  - v1.12+: title = "марка · количество т · транспорт (N ед.) · место", note = "цвет · тара"
 *  - v1.11:  title = "марка · количество т · транспорт · место", note = "цвет · тара"
 *  - v1.8–v1.10: title = "марка · количество т", note = "цвет · место · тара · транспорт"
 */
fun parseExportRecord(title: String, note: String): ExportRecordFields {
    val allParts = (title.split(" · ") + note.split(" · "))
        .map { it.trim() }
        .filter { it.isNotEmpty() }

    val product = allParts.firstOrNull { it in ExportOptions.products }
    val color = allParts.firstOrNull { it in ExportOptions.colors }
    val place = allParts.firstOrNull { it in ExportOptions.places }
    val packaging = allParts.firstOrNull { it in ExportOptions.packaging }

    var transport: String? = null
    var transportUnits = ""
    for (part in allParts) {
        if (part in ExportOptions.transports) {
            transport = part
            break
        }
        val match = UNITS_SUFFIX_REGEX.matchEntire(part)
        if (match != null) {
            val baseTransport = match.groupValues[1].trim()
            if (baseTransport in ExportOptions.transports) {
                transport = baseTransport
                transportUnits = match.groupValues[2]
                break
            }
        }
    }

    val qty = allParts.firstNotNullOfOrNull { part ->
        QUANTITY_TOKEN_REGEX.matchEntire(part)?.groupValues?.get(1)
    }.orEmpty()

    return ExportRecordFields(
        product = product,
        color = color,
        place = place,
        packaging = packaging,
        transport = transport,
        transportUnits = transportUnits,
        quantity = qty,
    )
}

/**
 * Окно добавления / редактирования записи для раздела «ОТГРУЗКА НА ЭКСПОРТ»:
 * 7 компактных кнопок в 2 строки (невысокие кнопки, текст в 1 строку):
 *  строка 1 (3): марка продукта | цвет | место отгрузки
 *  строка 2 (4): тара | транспорт | единиц транспорта | количество, т
 *
 * Формат карточки:
 *  - верхняя жирная строка: "<марка> · <количество> т · <транспорт> (<N> ед.) · <место>"
 *  - нижняя строка: "<цвет> · <тара>"
 */
@Composable
fun ExportRecordDialog(
    onDismiss: () -> Unit,
    onConfirm: (title: String, note: String) -> Unit,
    initial: ExportRecordFields? = null,
    isEdit: Boolean = false,
) {
    val haptics = rememberHaptics()
    val s = LocalUiScale.current
    val qtyFocusRequester = remember { FocusRequester() }

    var product by remember { mutableStateOf(initial?.product) }
    var color by remember { mutableStateOf(initial?.color) }
    var place by remember { mutableStateOf(initial?.place) }
    var packaging by remember { mutableStateOf(initial?.packaging) }
    var transport by remember { mutableStateOf(initial?.transport) }
    var transportUnitsRaw by remember { mutableStateOf(initial?.transportUnits.orEmpty()) }
    var quantityRaw by remember { mutableStateOf(initial?.quantity.orEmpty()) }

    val parsedUnits = transportUnitsRaw.toIntOrNull()
    val isUnitsValid = parsedUnits != null && parsedUnits > 0
    val parsedQty = quantityRaw.replace(',', '.').toDoubleOrNull()
    val isQtyValid = parsedQty != null && parsedQty > 0.0
    val canSubmit = product != null && color != null && place != null &&
        packaging != null && transport != null && isUnitsValid && isQtyValid

    fun submit() {
        if (!canSubmit) {
            haptics.reject()
            return
        }
        val qtyDisplay = quantityRaw.trim().trimEnd(',', '.')
        val transportDisplay = "${transport!!} (${parsedUnits!!} ед.)"
        val title = "${product!!} · $qtyDisplay т · $transportDisplay · ${place!!}"
        val note = "${color!!} · ${packaging!!}"
        onConfirm(title, note)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            shape = RoundedCornerShape(s.dp(24f)),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = s.dp(10f))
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
                            painter = painterResource(if (isEdit) R.drawable.ic_check else R.drawable.ic_add),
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

                // 2 строки: 3 кнопки + 4 кнопки (с «единиц транспорта» перед «количество, т»)
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(s.dp(6f)),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(s.dp(6f)),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CompactDropdownButton(
                            placeholder = "марка продукта",
                            selected = product,
                            options = ExportOptions.products,
                            onSelect = { product = it },
                            modifier = Modifier.weight(1f),
                        )
                        CompactDropdownButton(
                            placeholder = "цвет",
                            selected = color,
                            options = ExportOptions.colors,
                            onSelect = { color = it },
                            modifier = Modifier.weight(1f),
                        )
                        CompactDropdownButton(
                            placeholder = "место отгрузки",
                            selected = place,
                            options = ExportOptions.places,
                            onSelect = { place = it },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(s.dp(5f)),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CompactDropdownButton(
                            placeholder = "тара",
                            selected = packaging,
                            options = ExportOptions.packaging,
                            onSelect = { packaging = it },
                            modifier = Modifier.weight(0.74f),
                        )
                        CompactDropdownButton(
                            placeholder = "транспорт",
                            selected = transport,
                            options = ExportOptions.transports,
                            onSelect = { transport = it },
                            modifier = Modifier.weight(0.96f),
                        )
                        CompactNumericField(
                            placeholder = "единиц транспорта",
                            value = transportUnitsRaw,
                            onValueChange = { raw ->
                                val filtered = sanitizeIntegerInput(raw)
                                if (filtered != null) transportUnitsRaw = filtered
                            },
                            keyboardType = KeyboardType.Number,
                            imeAction = ImeAction.Next,
                            onImeAction = { qtyFocusRequester.requestFocus() },
                            modifier = Modifier.weight(1.30f),
                        )
                        CompactNumericField(
                            placeholder = "количество, т",
                            value = quantityRaw,
                            onValueChange = { raw ->
                                val filtered = sanitizeDecimalInput(raw)
                                if (filtered != null) quantityRaw = filtered
                            },
                            keyboardType = KeyboardType.Decimal,
                            imeAction = ImeAction.Done,
                            onImeAction = { submit() },
                            focusRequester = qtyFocusRequester,
                            modifier = Modifier.weight(1.00f),
                        )
                    }
                }

                // Полная читаемая сводка выбранных значений под кнопками
                val topPreview = buildList {
                    product?.let { add(it) }
                    if (isQtyValid) add("${quantityRaw.trim().trimEnd(',', '.')} т")
                    if (transport != null && isUnitsValid) {
                        add("${transport!!} (${parsedUnits!!} ед.)")
                    } else {
                        transport?.let { add(it) }
                        if (isUnitsValid) add("${parsedUnits!!} ед.")
                    }
                    place?.let { add(it) }
                }
                val bottomPreview = buildList {
                    color?.let { add(it) }
                    packaging?.let { add(it) }
                }
                Surface(
                    shape = RoundedCornerShape(s.dp(14f)),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = s.dp(12f), vertical = s.dp(8f)),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        if (topPreview.isEmpty() && bottomPreview.isEmpty()) {
                            Text(
                                text = "Выберите все параметры, укажите единицы транспорта и тоннаж",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
                        } else {
                            if (topPreview.isNotEmpty()) {
                                Text(
                                    text = topPreview.joinToString(" · "),
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    textAlign = TextAlign.Center,
                                )
                            }
                            if (bottomPreview.isNotEmpty()) {
                                Text(
                                    text = bottomPreview.joinToString(" · "),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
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
                            onDismiss()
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

@Composable
private fun CompactDropdownButton(
    placeholder: String,
    selected: String?,
    options: List<String>,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = rememberHaptics()
    val s = LocalUiScale.current
    var expanded by remember { mutableStateOf(false) }
    val isFilled = selected != null

    val bg = if (isFilled) {
        MaterialTheme.colorScheme.secondaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerLowest
    }
    val borderColor = if (expanded) {
        MaterialTheme.colorScheme.primary
    } else if (isFilled) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
    } else {
        MaterialTheme.colorScheme.outlineVariant
    }
    val fg = if (isFilled) {
        MaterialTheme.colorScheme.onSecondaryContainer
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    Box(modifier = modifier) {
        Surface(
            shape = RoundedCornerShape(s.dp(12f)),
            color = bg,
            border = BorderStroke(if (expanded) 1.5.dp else 1.dp, borderColor),
            modifier = Modifier
                .fillMaxWidth()
                .height(s.dp(38f))
                .clip(RoundedCornerShape(s.dp(12f)))
                .clickable {
                    haptics.tap()
                    expanded = true
                },
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = s.dp(5f), vertical = s.dp(2f)),
                contentAlignment = Alignment.Center,
            ) {
                AutoScaledText(
                    text = selected ?: placeholder,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 11.5.sp,
                        lineHeight = 13.sp,
                        letterSpacing = 0.sp,
                        fontWeight = if (isFilled) FontWeight.SemiBold else FontWeight.Medium,
                    ),
                    color = fg,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    minFontSize = 7.0.sp,
                    maxSteps = 10,
                )
            }
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier.heightIn(max = 320.dp),
        ) {
            options.forEach { option ->
                val isCurrent = option == selected
                DropdownMenuItem(
                    text = {
                        Text(
                            text = option,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                            color = if (isCurrent) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                        )
                    },
                    onClick = {
                        haptics.confirm()
                        onSelect(option)
                        expanded = false
                    },
                )
            }
        }
    }
}

@Composable
private fun CompactNumericField(
    placeholder: String,
    value: String,
    onValueChange: (String) -> Unit,
    keyboardType: KeyboardType,
    imeAction: ImeAction,
    onImeAction: () -> Unit,
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester = remember { FocusRequester() },
) {
    val s = LocalUiScale.current
    val isFilled = value.isNotBlank()
    val bg = if (isFilled) {
        MaterialTheme.colorScheme.secondaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerLowest
    }
    val borderColor = if (isFilled) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
    } else {
        MaterialTheme.colorScheme.outlineVariant
    }

    Surface(
        shape = RoundedCornerShape(s.dp(12f)),
        color = bg,
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier
            .height(s.dp(38f))
            .clip(RoundedCornerShape(s.dp(12f)))
            .clickable { focusRequester.requestFocus() },
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = s.dp(5f), vertical = s.dp(2f)),
            contentAlignment = Alignment.Center,
        ) {
            if (value.isEmpty()) {
                AutoScaledText(
                    text = placeholder,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 11.5.sp,
                        lineHeight = 13.sp,
                        letterSpacing = 0.sp,
                        fontWeight = FontWeight.Medium,
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    minFontSize = 7.0.sp,
                    maxSteps = 10,
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = MaterialTheme.typography.labelMedium.copy(
                    fontSize = (12f * s.font).sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    textAlign = TextAlign.Center,
                ),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                keyboardOptions = KeyboardOptions(
                    keyboardType = keyboardType,
                    imeAction = imeAction,
                ),
                keyboardActions = KeyboardActions(
                    onNext = { onImeAction() },
                    onDone = { onImeAction() },
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester),
            )
        }
    }
}

/** Разрешает ввод только целых положительных чисел (количество единиц транспорта). */
private fun sanitizeIntegerInput(raw: String): String? {
    if (raw.length > 5) return null
    return if (raw.all { it.isDigit() }) raw else null
}

/** Разрешает ввод только положительных десятичных чисел (цифры и одна точка или запятая). */
private fun sanitizeDecimalInput(raw: String): String? {
    if (raw.length > 9) return null
    val out = StringBuilder()
    var hasSep = false
    for (ch in raw) {
        when {
            ch.isDigit() -> out.append(ch)
            (ch == '.' || ch == ',') && !hasSep -> {
                if (out.isEmpty()) out.append('0')
                out.append(',')
                hasSep = true
            }
            else -> return null
        }
    }
    return out.toString()
}
