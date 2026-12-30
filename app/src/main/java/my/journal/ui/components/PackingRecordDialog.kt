package my.journal.ui.components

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
import my.journal.model.ExportOptions
import my.journal.model.RecordDisplay
import my.journal.ui.theme.LocalUiScale

data class PackingRecordFields(
    val product: String? = null,
    val color: String? = null,
    val storagePlace: String? = null,
    val packaging: String? = null,
    val quantity: String = "",
)

/**
 * Разбирает существующую запись раздела «ФАСОВКА НА ПЛОЩАДКИ» для редактирования.
 * Формат: title = "7-16-32, (50 тонн), 18 путь", note = "КРАСНЫЙ, 1 ТРАФ".
 */
fun parsePackingRecord(title: String, note: String): PackingRecordFields {
    val allParts = (title.split(", ") + note.split(", "))
        .map { it.trim() }
        .filter { it.isNotEmpty() }

    val product = allParts.firstNotNullOfOrNull { p ->
        ExportOptions.products.firstOrNull { it.equals(p, ignoreCase = true) }
    }
    val color = allParts.firstNotNullOfOrNull { p ->
        ExportOptions.colors.firstOrNull { it.equals(p, ignoreCase = true) }
    }
    val storagePlace = allParts.firstNotNullOfOrNull { p ->
        ExportOptions.storagePlaces.firstOrNull { it.equals(p, ignoreCase = true) }
    }
    val packaging = allParts.firstNotNullOfOrNull { p ->
        ExportOptions.packaging.firstOrNull { RecordDisplay.samePackaging(p, it) }
    }
    val qty = allParts.firstNotNullOfOrNull { part ->
        QUANTITY_TONNES_REGEX.matchEntire(part)?.groupValues?.get(1)
    }.orEmpty()

    return PackingRecordFields(
        product = product,
        color = color,
        storagePlace = storagePlace,
        packaging = packaging,
        quantity = qty,
    )
}

/**
 * Окно добавления / редактирования записи для раздела «ФАСОВКА НА ПЛОЩАДКИ»:
 * 5 компактных кнопок в 2 строки с постоянными подписями сверху:
 *  строка 1 (3): марка продукта | цвет | место складирования (без «процесс»)
 *  строка 2 (2): тара | количество, т
 *
 * Формат карточки:
 *  - верхняя жирная строка: "7-16-32, (50 тонн), 18 путь"
 *  - нижняя строка (не жирная, ЗАГЛАВНЫЕ): "КРАСНЫЙ, 1 ТРАФ"
 */
@Composable
fun PackingRecordDialog(
    onDismiss: () -> Unit,
    onConfirm: (title: String, note: String) -> Unit,
    initial: PackingRecordFields? = null,
    isEdit: Boolean = false,
) {
    val haptics = rememberHaptics()
    val s = LocalUiScale.current

    var product by remember { mutableStateOf(initial?.product) }
    var color by remember { mutableStateOf(initial?.color) }
    var storagePlace by remember { mutableStateOf(initial?.storagePlace) }
    var packaging by remember { mutableStateOf(initial?.packaging) }
    var quantityRaw by remember { mutableStateOf(initial?.quantity.orEmpty()) }

    val parsedQty = quantityRaw.replace(',', '.').toDoubleOrNull()
    val isQtyValid = parsedQty != null && parsedQty > 0.0
    val canSubmit = product != null && color != null && storagePlace != null &&
        packaging != null && isQtyValid

    fun submit() {
        if (!canSubmit) {
            haptics.reject()
            return
        }
        val qtyDisplay = quantityRaw.trim().trimEnd(',', '.')
        val title = "${product!!}, ($qtyDisplay ${declineTonnes(qtyDisplay)}), ${storagePlace!!}"
        // Примечание: цвет заглавными (как раньше), тара — из единого списка
        val note = "${color!!.uppercase(RU_LOCALE)}, ${packaging!!}"
        onConfirm(title, note)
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

                // 2 строки: 3 кнопки + 2 кнопки, над каждой постоянная подпись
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
                            label = "марка продукта",
                            selected = product,
                            options = ExportOptions.products,
                            onSelect = { product = it },
                            modifier = Modifier.weight(1f),
                        )
                        LabeledDropdownButton(
                            label = "цвет",
                            selected = color,
                            options = ExportOptions.colors,
                            onSelect = { color = it },
                            modifier = Modifier.weight(1f),
                        )
                        LabeledDropdownButton(
                            label = "место складирования",
                            selected = storagePlace,
                            options = ExportOptions.storagePlaces,
                            onSelect = { storagePlace = it },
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
                            options = ExportOptions.packaging,
                            onSelect = { packaging = it },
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
                            onImeAction = { submit() },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                // Полная читаемая сводка — в точном формате карточки раздела
                val topPreview = buildList {
                    product?.let { add(it) }
                    if (isQtyValid) {
                        val qtyDisplay = quantityRaw.trim().trimEnd(',', '.')
                        add("($qtyDisplay ${declineTonnes(qtyDisplay)})")
                    }
                    storagePlace?.let { add(it) }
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
                                text = "Выберите все параметры и введите количество в тоннах",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
                        } else {
                            if (topPreview.isNotEmpty()) {
                                AutoScaledText(
                                    text = topPreview.joinToString(", "),
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                    minFontSize = 8.5.sp,
                                    maxSteps = 9,
                                )
                            }
                            if (bottomPreview.isNotEmpty()) {
                                AutoScaledText(
                                    text = bottomPreview.joinToString(", ").uppercase(RU_LOCALE),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Normal,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                    minFontSize = 8.sp,
                                    maxSteps = 8,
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
