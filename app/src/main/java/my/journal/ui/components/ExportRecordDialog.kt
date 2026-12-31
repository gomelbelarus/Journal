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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import android.widget.Toast
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import my.journal.R
import my.journal.data.DocumentStore
import my.journal.data.DraftStore
import my.journal.model.ExportDirections
import my.journal.model.RecordDisplay
import my.journal.model.ExportOptions
import my.journal.ui.theme.LocalUiScale

internal val RU_LOCALE = Locale("ru", "RU")
private const val GONDOLA_PREFIX = "полувагон"
private const val GONDOLA_TONNES_PER_UNIT = 69

/**
 * Оба вида полувагонов — «полувагон ВИП» и «полувагон СОБ» — считаются
 * по 69 т на единицу (авторасчёт тоннажа в диалоге).
 */
internal fun isGondolaTransport(transport: String?): Boolean =
    transport != null && transport.trim().startsWith(GONDOLA_PREFIX, ignoreCase = true)

data class ExportRecordFields(
    val product: String? = null,
    val color: String? = null,
    val place: String? = null,
    val packaging: String? = null,
    val transport: String? = null,
    val transportUnits: String = "",
    val quantity: String = "",
)

private val UNITS_SUFFIX_REGEX = Regex("""^(.+?)\s*\((\d+)\s*ед\.\)$""", RegexOption.IGNORE_CASE)
private val LEADING_COUNT_TRANSPORT_REGEX = Regex("""^(\d+)\s+(.+)$""")
internal val QUANTITY_TONNES_REGEX = Regex("""^\(?(\d+(?:[.,]\d+)?)\s*(?:тонна|тонны|тонн|т)\)?$""", RegexOption.IGNORE_CASE)

/** Склоняет название транспорта по количеству единиц (например: 1 полувагон, 2 полувагона, 5 полувагонов). */
private fun declineTransport(transport: String, count: Int): String {
    val mod100 = count % 100
    val mod10 = count % 10
    val isOne = mod10 == 1 && mod100 != 11
    val isFew = mod10 in 2..4 && mod100 !in 12..14
    if (isGondolaTransport(transport)) {
        val word = when {
            isOne -> "полувагон"
            isFew -> "полувагона"
            else -> "полувагонов"
        }
        val trimmed = transport.trim()
        val suffix = if (trimmed.length > GONDOLA_PREFIX.length) {
            trimmed.substring(GONDOLA_PREFIX.length).trim()
        } else {
            ""
        }
        return if (suffix.isEmpty()) word else "$word $suffix"
    }
    return when (transport) {
        "крытый" -> if (isOne) "крытый" else "крытых"
        "хоппер" -> when {
            isOne -> "хоппер"
            isFew -> "хоппера"
            else -> "хопперов"
        }
        "автотранспорт" -> if (isOne) "автотранспорт" else "автотранспорта"
        "танк" -> when {
            isOne -> "танк"
            isFew -> "танка"
            else -> "танков"
        }
        else -> transport
    }
}

/** Склоняет слово «тонна» по значению количества (поддерживает целые и дробные числа). */
internal fun declineTonnes(qtyRaw: String): String {
    val normalized = qtyRaw.trim().trimEnd(',', '.')
    if (normalized.contains(',') || normalized.contains('.')) return "тонны"
    val value = normalized.toIntOrNull() ?: return "тонн"
    val mod100 = value % 100
    val mod10 = value % 10
    return when {
        mod10 == 1 && mod100 != 11 -> "тонна"
        mod10 in 2..4 && mod100 !in 12..14 -> "тонны"
        else -> "тонн"
    }
}

/** Сопоставляет склонённую форму транспорта с базовым значением из ExportOptions.transports. */
private fun matchBaseTransport(raw: String): String? {
    val lower = raw.trim().lowercase(RU_LOCALE)
    if (lower.startsWith(GONDOLA_PREFIX)) {
        // Точное совпадение с «полувагон ВИП» / «полувагон СОБ» приоритетнее
        ExportOptions.transports
            .firstOrNull { it.equals(lower, ignoreCase = true) }
            ?.let { return it }
        // Любое склонение с маркером: «2 полувагона СОБ», «5 полувагонов ВИП»
        ExportOptions.transports
            .filter { it.lowercase(RU_LOCALE).startsWith(GONDOLA_PREFIX) }
            .firstOrNull { option ->
                val marker = option.lowercase(RU_LOCALE).removePrefix(GONDOLA_PREFIX).trim()
                marker.isNotEmpty() && lower.contains(marker)
            }
            ?.let { return it }
        // Записи старых версий без маркера («1 полувагон», «2 полувагона») — «полувагон ВИП»
        return ExportOptions.transports.firstOrNull { it.lowercase(RU_LOCALE).startsWith(GONDOLA_PREFIX) }
    }
    return when {
        lower in listOf("крытый", "крытых") -> "крытый"
        lower in listOf("хоппер", "хоппера", "хопперов") -> "хоппер"
        lower in listOf("автотранспорт", "автотранспорта") -> "автотранспорт"
        lower in listOf("танк", "танка", "танков") -> "танк"
        else -> ExportOptions.transports.firstOrNull { RecordDisplay.sameOption(lower, it) }
    }
}

/**
 * Разбирает существующую запись раздела «ОТГРУЗКА НА ЭКСПОРТ» для редактирования.
 * Поддерживает все форматы:
 *  - v1.13+: title = "7-16-32, 1 полувагон, (69 тонн), процесс", note = "КРАСНЫЙ, 1 ТРАФ"
 *  - v1.12:  title = "7-16-32 · 69 т · полувагон (1 ед.) · процесс", note = "Красный · 1 траф"
 *  - v1.11:  title = "7-16-32 · 69 т · полувагон · процесс", note = "Красный · 1 траф"
 *  - v1.8–v1.10: title = "7-16-32 · 69 т", note = "Красный · процесс · 1 траф · полувагон"
 */
fun parseExportRecord(title: String, note: String): ExportRecordFields {
    val titleParts = if (" · " in title) title.split(" · ") else title.split(", ")
    val noteParts = if (" · " in note) note.split(" · ") else note.split(", ")
    val allParts = (titleParts + noteParts)
        .map { it.trim() }
        .filter { it.isNotEmpty() }

    val product = allParts.firstNotNullOfOrNull { p ->
        ExportOptions.products.firstOrNull { RecordDisplay.sameOption(p, it) }
    }
    val color = allParts.firstNotNullOfOrNull { p ->
        ExportOptions.colors.firstOrNull { RecordDisplay.sameOption(p, it) }
    }
    val place = allParts.firstNotNullOfOrNull { p ->
        ExportOptions.places.firstOrNull { RecordDisplay.sameOption(p, it) }
    }
    val packaging = allParts.firstNotNullOfOrNull { p ->
        ExportOptions.packaging.firstOrNull { RecordDisplay.samePackaging(p, it) }
    }

    var transport: String? = null
    var transportUnits = ""
    for (part in allParts) {
        val leadingMatch = LEADING_COUNT_TRANSPORT_REGEX.matchEntire(part)
        if (leadingMatch != null) {
            val base = matchBaseTransport(leadingMatch.groupValues[2])
            if (base != null) {
                transport = base
                transportUnits = leadingMatch.groupValues[1]
                break
            }
        }
        val suffixMatch = UNITS_SUFFIX_REGEX.matchEntire(part)
        if (suffixMatch != null) {
            val base = matchBaseTransport(suffixMatch.groupValues[1])
            if (base != null) {
                transport = base
                transportUnits = suffixMatch.groupValues[2]
                break
            }
        }
        val direct = matchBaseTransport(part)
        if (direct != null) {
            transport = direct
            break
        }
    }

    val qty = allParts.firstNotNullOfOrNull { part ->
        QUANTITY_TONNES_REGEX.matchEntire(part)?.groupValues?.get(1)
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
 * 7 компактных кнопок в 2 строки с постоянной подписью сверху каждой кнопки:
 *  строка 1 (3): марка продукта | цвет | место отгрузки
 *  строка 2 (4): тара | транспорт | единиц транспорта | количество, т
 *
 * Если выбран транспорт «полувагон», автоматически предлагается и подставляется
 * расчёт тоннажа (единиц × 69 т), но значение всегда можно ввести/изменить вручную.
 */
@Composable
fun ExportRecordDialog(
    onDismiss: () -> Unit,
    onConfirm: (title: String, note: String, direction: String?, document: String?) -> Unit,
    initial: ExportRecordFields? = null,
    isEdit: Boolean = false,
    showDirection: Boolean = false,
    initialDirection: String? = null,
    initialDocument: String? = null,
    /** Кнопка «добавить документ» — только для раздела «Отгрузка по РБ». */
    showDocument: Boolean = false,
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
    var direction by remember { mutableStateOf(initialDirection) }
    // Фото документа (ТТН и т.п.): имя файла во внутренней папке приложения
    var document by remember { mutableStateOf(initialDocument) }
    var documentViewerOpen by remember { mutableStateOf(false) }
    val context = LocalContext.current
    // Черновик: заполняется автоматически, чтобы ввод не пропал при сворачивании
    val draftKey = if (initial == null && !isEdit) "export" else null
    var draftRestored by remember { mutableStateOf(false) }
    LaunchedEffect(draftKey) {
        if (draftKey != null && !draftRestored) {
            val d = DraftStore.load(context, draftKey)
            if (d.isNotEmpty()) {
                if (product.isNullOrBlank()) product = d["product"]
                if (color.isNullOrBlank()) color = d["color"]
                if (place.isNullOrBlank()) place = d["place"]
                if (packaging.isNullOrBlank()) packaging = d["packaging"]
                if (transport.isNullOrBlank()) transport = d["transport"]
                if (transportUnitsRaw.isBlank()) transportUnitsRaw = d["units"].orEmpty()
                if (quantityRaw.isBlank()) quantityRaw = d["quantity"].orEmpty()
            }
            draftRestored = true
        }
    }
    LaunchedEffect(draftKey, product, color, place, packaging, transport, transportUnitsRaw, quantityRaw) {
        if (draftKey == null) return@LaunchedEffect
        DraftStore.save(
            context,
            draftKey,
            mapOf(
                "product" to product.orEmpty(),
                "color" to color.orEmpty(),
                "place" to place.orEmpty(),
                "packaging" to packaging.orEmpty(),
                "transport" to transport.orEmpty(),
                "units" to transportUnitsRaw,
                "quantity" to quantityRaw,
            ),
        )
    }
    val scope = rememberCoroutineScope()
    val documentPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val saved = withContext(Dispatchers.IO) { DocumentStore.saveFromUri(context, uri) }
                if (saved != null) {
                    val previous = document
                    document = saved
                    if (previous != null && previous != saved) {
                        withContext(Dispatchers.IO) { DocumentStore.delete(context, previous) }
                    }
                } else {
                    Toast.makeText(
                        context,
                        "Не удалось прочитать это фото. Попробуйте выбрать другое или сохранить его как JPEG",
                        Toast.LENGTH_LONG,
                    ).show()
                }
            }
        }
    }
    // Хранит последнее автоматически подставленное значение (единиц × 69),
    // чтобы никогда не перезаписывать введённое пользователем вручную число.
    var lastAutoQty by remember { mutableStateOf<String?>(null) }

    // Единицы транспорта можно не указывать: пустое поле = 0, запись всё равно добавляется,
    // а ноль единиц транспорта в отчёт не попадает
    val parsedUnits = transportUnitsRaw.toIntOrNull() ?: 0
    val hasUnits = parsedUnits > 0
    val parsedQty = quantityRaw.replace(',', '.').toDoubleOrNull()
    val isQtyValid = parsedQty != null && parsedQty > 0.0
    val canSubmit = product != null && color != null && place != null &&
        packaging != null && transport != null && isQtyValid

    val suggestedGondolaQty: Int? = if (isGondolaTransport(transport) && hasUnits) {
        parsedUnits * GONDOLA_TONNES_PER_UNIT
    } else {
        null
    }

    fun applyGondolaSuggestion(nextTransport: String?, nextUnitsRaw: String) {
        val nextUnits = nextUnitsRaw.toIntOrNull()
        val nextSuggested = if (isGondolaTransport(nextTransport) && nextUnits != null && nextUnits > 0) {
            (nextUnits * GONDOLA_TONNES_PER_UNIT).toString()
        } else {
            null
        }
        if (nextSuggested != null) {
            if (quantityRaw.isEmpty() || quantityRaw == lastAutoQty) {
                quantityRaw = nextSuggested
                lastAutoQty = nextSuggested
            }
        } else if (lastAutoQty != null && quantityRaw == lastAutoQty) {
            quantityRaw = ""
            lastAutoQty = null
        }
    }

    fun submit() {
        if (!canSubmit) {
            haptics.reject()
            return
        }
        val qtyDisplay = quantityRaw.trim().trimEnd(',', '.')
        // Ноль единиц транспорта в запись не пишем: остаётся только вид транспорта
        val transportDisplay = if (hasUnits) {
            "$parsedUnits ${declineTransport(transport!!, parsedUnits)}"
        } else {
            transport!!
        }
        val qtyLabel = "($qtyDisplay ${declineTonnes(qtyDisplay)})"
        val title = "${product!!}, $transportDisplay, $qtyLabel, ${place!!}"
        // Примечание: цвет заглавными (как раньше), тара — из единого списка
        val note = "${color!!.uppercase(RU_LOCALE)}, ${packaging!!}"
        DraftStore.clear(context, "export")
        onConfirm(title, note, direction, document)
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
                Box(modifier = Modifier.fillMaxWidth()) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier
                            .size(s.dp(40f))
                            .align(Alignment.Center),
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

                    // Справа от «+»: направление (экспорт) и, только в «Отгрузке по РБ», документ
                    if (showDirection || showDocument || document != null) {
                        Row(
                            modifier = Modifier.align(Alignment.CenterEnd),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(s.dp(8f)),
                        ) {
                            if (showDirection) {
                                LabeledDropdownButton(
                                    label = "направление",
                                    selected = direction,
                                    options = ExportDirections.shorts,
                                    onSelect = { direction = it },
                                    modifier = Modifier.width(s.dp(132f)),
                                )
                            }
                            // Кнопка нужна и тогда, когда у старой записи уже есть документ
                            if (showDocument || document != null) {
                                DocumentButton(
                                    hasDocument = document != null,
                                    onClick = {
                                        if (document != null) {
                                            documentViewerOpen = true
                                        } else {
                                            documentPicker.launch(
                                                PickVisualMediaRequest(
                                                    ActivityResultContracts.PickVisualMedia.ImageOnly,
                                                ),
                                            )
                                        }
                                    },
                                )
                            }
                        }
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

                // 2 строки: 3 кнопки + 4 кнопки, над каждой постоянная подпись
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
                            label = "место отгрузки",
                            selected = place,
                            options = ExportOptions.places,
                            onSelect = { place = it },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(s.dp(5f)),
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        LabeledDropdownButton(
                            label = "тара",
                            selected = packaging,
                            options = ExportOptions.packaging,
                            onSelect = { packaging = it },
                            modifier = Modifier.weight(0.74f),
                        )
                        LabeledDropdownButton(
                            label = "транспорт",
                            selected = transport,
                            options = ExportOptions.transports,
                            onSelect = { next ->
                                transport = next
                                applyGondolaSuggestion(next, transportUnitsRaw)
                            },
                            modifier = Modifier.weight(0.96f),
                        )
                        LabeledNumericField(
                            label = "единиц транспорта",
                            value = transportUnitsRaw,
                            onValueChange = { raw ->
                                val filtered = sanitizeIntegerInput(raw)
                                if (filtered != null) {
                                    transportUnitsRaw = filtered
                                    applyGondolaSuggestion(transport, filtered)
                                }
                            },
                            keyboardType = KeyboardType.Number,
                            imeAction = ImeAction.Next,
                            onImeAction = { qtyFocusRequester.requestFocus() },
                            modifier = Modifier.weight(1.30f),
                        )
                        LabeledNumericField(
                            label = "количество, т",
                            value = quantityRaw,
                            onValueChange = { raw ->
                                val filtered = sanitizeDecimalInput(raw)
                                if (filtered != null) {
                                    quantityRaw = filtered
                                    if (filtered != lastAutoQty) lastAutoQty = null
                                }
                            },
                            keyboardType = KeyboardType.Decimal,
                            imeAction = ImeAction.Done,
                            onImeAction = { submit() },
                            focusRequester = qtyFocusRequester,
                            modifier = Modifier.weight(1.00f),
                        )
                    }
                }

                // Подсказка / быстрая подстановка для полувагона (1 ед. = 69 т)
                if (isGondolaTransport(transport)) {
                    val suggestedStr = suggestedGondolaQty?.toString()
                    if (suggestedGondolaQty != null && quantityRaw != suggestedStr) {
                        Surface(
                            shape = RoundedCornerShape(s.dp(12f)),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                            modifier = Modifier
                                .clip(RoundedCornerShape(s.dp(12f)))
                                .clickable {
                                    haptics.confirm()
                                    quantityRaw = suggestedStr!!
                                    lastAutoQty = suggestedStr
                                },
                        ) {
                            AutoScaledText(
                                text = "ПОДСТАВИТЬ: $parsedUnits × 69 = $suggestedGondolaQty Т",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    letterSpacing = 0.2.sp,
                                ),
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = s.dp(12f), vertical = s.dp(5f)),
                            )
                        }
                    } else {
                        val hintText = if (suggestedGondolaQty != null) {
                            "1 полувагон = 69 т · $parsedUnits × 69 = $suggestedGondolaQty т (можно изменить вручную)"
                        } else {
                            "1 полувагон = 69 т · укажите число единиц для авторасчёта"
                        }
                        Text(
                            text = hintText,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                            textAlign = TextAlign.Center,
                        )
                    }
                }

                // Полная читаемая сводка — в точном формате карточки раздела
                val topPreview = buildList {
                    product?.let { add(it) }
                    transport?.let { current ->
                        add(if (hasUnits) "$parsedUnits ${declineTransport(current, parsedUnits)}" else current)
                    }
                    if (isQtyValid) {
                        val qtyDisplay = quantityRaw.trim().trimEnd(',', '.')
                        add("($qtyDisplay ${declineTonnes(qtyDisplay)})")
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

    // Просмотр прикреплённого документа (только внутри приложения)
    val viewerDocument = document
    if (documentViewerOpen && viewerDocument != null) {
        DocumentViewerDialog(
            documentName = viewerDocument,
            onDismiss = { documentViewerOpen = false },
        )
    }
}

@Composable
private fun FieldCaption(label: String) {
    AutoScaledText(
        text = label,
        style = MaterialTheme.typography.labelSmall.copy(
            fontSize = 9.5.sp,
            lineHeight = 11.sp,
            letterSpacing = 0.sp,
            fontWeight = FontWeight.Normal,
        ),
        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
        textAlign = TextAlign.Center,
        maxLines = 1,
        minFontSize = 6.5.sp,
        maxSteps = 8,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 2.dp),
    )
}

@Composable
internal fun LabeledDropdownButton(
    label: String,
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
        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
    }

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(s.dp(2f)),
    ) {
        FieldCaption(label)
        Box(modifier = Modifier.fillMaxWidth()) {
            Surface(
                shape = RoundedCornerShape(s.dp(12f)),
                color = bg,
                border = BorderStroke(if (expanded) 1.5.dp else 1.dp, borderColor),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(s.dp(36f))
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
                        text = selected ?: "—",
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
}

@Composable
internal fun LabeledNumericField(
    label: String,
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

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(s.dp(2f)),
    ) {
        FieldCaption(label)
        Surface(
            shape = RoundedCornerShape(s.dp(12f)),
            color = bg,
            border = BorderStroke(1.dp, borderColor),
            modifier = Modifier
                .fillMaxWidth()
                .height(s.dp(36f))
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
                    Text(
                        text = "0",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium,
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                        textAlign = TextAlign.Center,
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
}

/** Разрешает ввод только целых положительных чисел (количество единиц транспорта). */
private fun sanitizeIntegerInput(raw: String): String? {
    if (raw.length > 5) return null
    return if (raw.all { it.isDigit() }) raw else null
}

/** Разрешает ввод только положительных десятичных чисел (цифры и одна точка или запятая). */
internal fun sanitizeDecimalInput(raw: String): String? {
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
