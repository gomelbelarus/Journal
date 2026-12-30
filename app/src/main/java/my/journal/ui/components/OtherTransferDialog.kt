package my.journal.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import my.journal.R
import my.journal.model.ExportOptions
import my.journal.ui.theme.LocalUiScale

private const val TYPE_BETWEEN = "МЕЖДУ ПОДРАЗДЕЛЕНИЯМИ"
private const val TYPE_REPACK = "ПЕРЕТАРКА"

private val TRANSFER_PACKAGING_OPTIONS = listOf(
    "1т чист",
    "1т траф",
    "0.5т чист",
    "0.5т траф",
    "мешки 50кг",
    "мешки 25кг",
    "навал",
)

private val TRANSFER_COLOR_OPTIONS = listOf(
    "белый",
    "красный",
    "розовый",
    "крашенный",
)

private data class ParsedOtherTransfer(
    val type: String? = null,
    val fromPlace: String = "",
    val toPlace: String = "",
    val packaging: String? = null,
    val color: String? = null,
    val quantity: String = "",
    val product: String? = null,
    val oldPackaging: String? = null,
    val newPackaging: String? = null,
    val repackColor: String? = null,
    val site: String = "",
)

private fun parseOtherTransfer(title: String, note: String): ParsedOtherTransfer {
    val t = title.trim()
    val n = note.trim()
    if (t.startsWith(TYPE_BETWEEN, ignoreCase = true)) {
        val parts = t.split(" · ").map { it.trim() }
        val route = parts.getOrNull(1).orEmpty()
        val arrow = route.split(" → ")
        val from = arrow.getOrNull(0).orEmpty().trim()
        val to = arrow.getOrNull(1).orEmpty().trim()
        val qty = parts.firstNotNullOfOrNull { p ->
            QUANTITY_TONNES_REGEX.matchEntire(p)?.groupValues?.get(1)
        }.orEmpty()
        val nParts = n.split(", ").map { it.trim() }
        val col = nParts.firstNotNullOfOrNull { p ->
            TRANSFER_COLOR_OPTIONS.firstOrNull { it.equals(p, ignoreCase = true) }
        }
        val pkg = nParts.firstNotNullOfOrNull { p ->
            TRANSFER_PACKAGING_OPTIONS.firstOrNull { it.equals(p, ignoreCase = true) }
        }
        return ParsedOtherTransfer(
            type = TYPE_BETWEEN,
            fromPlace = from,
            toPlace = to,
            packaging = pkg,
            color = col,
            quantity = qty,
        )
    }
    if (t.startsWith(TYPE_REPACK, ignoreCase = true)) {
        val parts = t.split(" · ").map { it.trim() }
        val prod = parts.firstNotNullOfOrNull { p ->
            ExportOptions.products.firstOrNull { it.equals(p, ignoreCase = true) }
        }
        val arrowPart = parts.firstOrNull { " → " in it }.orEmpty()
        val arrow = arrowPart.split(" → ").map { it.trim() }
        val oldPkg = TRANSFER_PACKAGING_OPTIONS.firstOrNull { it.equals(arrow.getOrNull(0), ignoreCase = true) }
        val newPkg = TRANSFER_PACKAGING_OPTIONS.firstOrNull { it.equals(arrow.getOrNull(1), ignoreCase = true) }
        val nParts = n.split(", ").map { it.trim() }
        val col = nParts.firstNotNullOfOrNull { p ->
            ExportOptions.colors.firstOrNull { it.equals(p, ignoreCase = true) }
        }
        val siteRaw = nParts.firstOrNull { it.startsWith("ПЛОЩАДКА:", ignoreCase = true) }
            ?.substringAfter(":")?.trim().orEmpty()
        return ParsedOtherTransfer(
            type = TYPE_REPACK,
            product = prod,
            oldPackaging = oldPkg,
            newPackaging = newPkg,
            repackColor = col,
            site = siteRaw,
        )
    }
    return ParsedOtherTransfer()
}

/**
 * true, если запись создана структурированным диалогом («МЕЖДУ ПОДРАЗДЕЛЕНИЯМИ» / «ПЕРЕТАРКА»).
 * false — свободная текстовая запись (кнопка «ТЕКСТОВАЯ ЗАПИСЬ»).
 */
fun isStructuredOtherTransfer(title: String, note: String): Boolean =
    parseOtherTransfer(title, note).type != null

/**
 * Окно добавления / редактирования записи раздела «ПРОЧИЕ ПЕРЕМЕЩЕНИЯ»:
 *  - «МЕЖДУ ПОДРАЗДЕЛЕНИЯМИ»: откуда, куда, тара, цвет, количество т;
 *  - «ПЕРЕТАРКА»: марка, старая тара, новая тара, цвет, площадка.
 */
@Composable
fun OtherTransferDialog(
    onDismiss: () -> Unit,
    onConfirm: (title: String, note: String) -> Unit,
    initialTitle: String = "",
    initialNote: String = "",
    isEdit: Boolean = false,
) {
    val haptics = rememberHaptics()
    val s = LocalUiScale.current
    val parsed = remember(initialTitle, initialNote) { parseOtherTransfer(initialTitle, initialNote) }

    var selectedType by remember { mutableStateOf(parsed.type ?: TYPE_BETWEEN) }

    // Поля «МЕЖДУ ПОДРАЗДЕЛЕНИЯМИ»
    var fromPlace by remember { mutableStateOf(parsed.fromPlace) }
    var toPlace by remember { mutableStateOf(parsed.toPlace) }
    var packaging by remember { mutableStateOf(parsed.packaging) }
    var color by remember { mutableStateOf(parsed.color) }
    var quantityRaw by remember { mutableStateOf(parsed.quantity) }

    // Поля «ПЕРЕТАРКА»
    var product by remember { mutableStateOf(parsed.product) }
    var oldPackaging by remember { mutableStateOf(parsed.oldPackaging) }
    var newPackaging by remember { mutableStateOf(parsed.newPackaging) }
    var repackColor by remember { mutableStateOf(parsed.repackColor) }
    var site by remember { mutableStateOf(parsed.site) }

    val parsedQty = quantityRaw.replace(',', '.').toDoubleOrNull()
    val isQtyValid = parsedQty != null && parsedQty > 0.0

    val canSubmit = if (selectedType == TYPE_BETWEEN) {
        fromPlace.isNotBlank() && toPlace.isNotBlank() &&
            packaging != null && color != null && isQtyValid
    } else {
        product != null && oldPackaging != null && newPackaging != null &&
            repackColor != null && site.isNotBlank()
    }

    fun buildResult(): Pair<String, String> {
        return if (selectedType == TYPE_BETWEEN) {
            val qtyDisplay = quantityRaw.trim().trimEnd(',', '.')
            val title = "$TYPE_BETWEEN · ${fromPlace.trim()} → ${toPlace.trim()} · ($qtyDisplay ${declineTonnes(qtyDisplay)})"
            val note = "${color!!}, ${packaging!!}".uppercase(RU_LOCALE)
            title to note
        } else {
            val title = "$TYPE_REPACK · ${product!!} · ${oldPackaging!!} → ${newPackaging!!}"
            val note = "${repackColor!!}, площадка: ${site.trim()}".uppercase(RU_LOCALE)
            title to note
        }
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
                .widthIn(max = 760.dp),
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
                            painter = painterResource(if (isEdit) R.drawable.ic_check else R.drawable.ic_transfer),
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

                // Переключатель режима: МЕЖДУ ПОДРАЗДЕЛЕНИЯМИ | ПЕРЕТАРКА
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(s.dp(8f)),
                ) {
                    listOf(TYPE_BETWEEN, TYPE_REPACK).forEach { option ->
                        val isSelected = option == selectedType
                        Surface(
                            shape = RoundedCornerShape(s.dp(14f)),
                            color = if (isSelected) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceContainerLowest,
                            border = BorderStroke(
                                if (isSelected) 1.5.dp else 1.dp,
                                if (isSelected) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.outlineVariant,
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = s.dp(44f))
                                .clip(RoundedCornerShape(s.dp(14f)))
                                .clickable {
                                    haptics.confirm()
                                    selectedType = option
                                },
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = s.dp(8f), vertical = s.dp(8f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                AutoScaledText(
                                    text = option,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer
                                    else MaterialTheme.colorScheme.onSurface,
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                    minFontSize = 6.0.sp,
                                )
                            }
                        }
                    }
                }

                // Поля выбранного режима с плавным переключением
                AnimatedContent(
                    targetState = selectedType,
                    transitionSpec = {
                        fadeIn(tween(220, easing = FastOutSlowInEasing)) togetherWith
                            fadeOut(tween(160, easing = FastOutSlowInEasing))
                    },
                    label = "other_transfer_mode",
                ) { mode ->
                    if (mode == TYPE_BETWEEN) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(s.dp(8f)),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(s.dp(8f)),
                            ) {
                                OutlinedTextField(
                                    value = fromPlace,
                                    onValueChange = { fromPlace = it },
                                    label = { AutoScaledText("откуда", maxLines = 1, minFontSize = 6.5.sp) },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(
                                        capitalization = KeyboardCapitalization.Sentences,
                                        imeAction = ImeAction.Next,
                                    ),
                                    shape = RoundedCornerShape(s.dp(14f)),
                                    modifier = Modifier.weight(1f),
                                )
                                OutlinedTextField(
                                    value = toPlace,
                                    onValueChange = { toPlace = it },
                                    label = { AutoScaledText("куда", maxLines = 1, minFontSize = 6.5.sp) },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(
                                        capitalization = KeyboardCapitalization.Sentences,
                                        imeAction = ImeAction.Done,
                                    ),
                                    shape = RoundedCornerShape(s.dp(14f)),
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(s.dp(6f)),
                                verticalAlignment = Alignment.Bottom,
                            ) {
                                LabeledDropdownButton(
                                    label = "тара",
                                    selected = packaging,
                                    options = TRANSFER_PACKAGING_OPTIONS,
                                    onSelect = { packaging = it },
                                    modifier = Modifier.weight(1.1f),
                                )
                                LabeledDropdownButton(
                                    label = "цвет",
                                    selected = color,
                                    options = TRANSFER_COLOR_OPTIONS,
                                    onSelect = { color = it },
                                    modifier = Modifier.weight(1f),
                                )
                                LabeledNumericField(
                                    label = "количество, т",
                                    value = quantityRaw,
                                    onValueChange = { raw ->
                                        val filtered = sanitizeDecimalInput(raw)
                                        if (filtered != null) quantityRaw = filtered
                                    },
                                    keyboardType = KeyboardType.Decimal,
                                    imeAction = ImeAction.Done,
                                    onImeAction = {
                                        if (canSubmit) {
                                            val (t, n) = buildResult()
                                            onConfirm(t, n)
                                        }
                                    },
                                    modifier = Modifier.weight(0.95f),
                                )
                            }
                        }
                    } else {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(s.dp(8f)),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(s.dp(6f)),
                                verticalAlignment = Alignment.Bottom,
                            ) {
                                LabeledDropdownButton(
                                    label = "марка",
                                    selected = product,
                                    options = ExportOptions.products,
                                    onSelect = { product = it },
                                    modifier = Modifier.weight(1.15f),
                                )
                                LabeledDropdownButton(
                                    label = "старая тара",
                                    selected = oldPackaging,
                                    options = TRANSFER_PACKAGING_OPTIONS,
                                    onSelect = { oldPackaging = it },
                                    modifier = Modifier.weight(1f),
                                )
                                LabeledDropdownButton(
                                    label = "новая тара",
                                    selected = newPackaging,
                                    options = TRANSFER_PACKAGING_OPTIONS,
                                    onSelect = { newPackaging = it },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(s.dp(8f)),
                                verticalAlignment = Alignment.Bottom,
                            ) {
                                LabeledDropdownButton(
                                    label = "цвет",
                                    selected = repackColor,
                                    options = ExportOptions.colors,
                                    onSelect = { repackColor = it },
                                    modifier = Modifier.weight(0.9f),
                                )
                                OutlinedTextField(
                                    value = site,
                                    onValueChange = { site = it },
                                    label = { AutoScaledText("площадка", maxLines = 1, minFontSize = 6.5.sp) },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(
                                        capitalization = KeyboardCapitalization.Sentences,
                                        imeAction = ImeAction.Done,
                                    ),
                                    shape = RoundedCornerShape(s.dp(14f)),
                                    modifier = Modifier.weight(1.3f),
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
                            dismiss()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = s.dp(46f)),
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
                        onClick = {
                            if (!canSubmit) {
                                haptics.reject()
                                return@Button
                            }
                            val (t, n) = buildResult()
                            onConfirm(t, n)
                        },
                        enabled = canSubmit,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = s.dp(46f)),
                        contentPadding = PaddingValues(horizontal = s.dp(12f), vertical = s.dp(8f)),
                        shape = RoundedCornerShape(s.dp(16f)),
                    ) {
                        AutoScaledText(
                            text = "СОХРАНИТЬ",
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
