package my.journal.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import java.math.BigDecimal
import java.math.RoundingMode
import my.journal.R
import my.journal.data.DraftStore
import my.journal.data.JournalRecord
import my.journal.model.Numbers
import my.journal.model.PotashFill
import my.journal.model.PotashOptions
import my.journal.ui.theme.LocalUiScale

private const val CALC_PREFIX = "РАСЧЁТ"
private const val MIX_PREFIX = "ЗАМЕС "
private val CALC_MIX_REGEX = Regex("""^ЗАМЕС\s+(\d{1,2}/\d{1,2})\s*\((\d+(?:[.,]\d+)?)\s*\+""")

data class PotashRecordFields(
    val name: String? = null,
    val operation: String? = null,
    val quantity: String = "",
    /** Транспорт прихода: «хоппер» или «белаз» (только для операции «приход»). */
    val incomingTransport: String? = null,
    /** Количество, шт. (только для операции «приход»). */
    val incomingUnits: String = "",
)

data class PotashCalcFields(
    val whiteMixRaw: String = "",
    val ratio: String = "5/1",
    val mixExpanded: Boolean = false,
)

data class PotashBalanceRow(
    val name: String,
    val opening: Double = 0.0,
    val incoming: Double = 0.0,
    val outgoing: Double = 0.0,
) {
    val closing: Double get() = opening + incoming - outgoing
}

data class PotashSummary(
    val rows: List<PotashBalanceRow>,
    val total: PotashBalanceRow,
    val whiteMix: Double,
    val redMix: Double,
    val totalMix: Double,
    val ratio: String?,
    val baseWhiteClosing: Double,
    val baseRedClosing: Double,
) {
    val insufficientWhite: Boolean get() = whiteMix > 0.0 && whiteMix > baseWhiteClosing + 1e-6
    val insufficientRed: Boolean get() = redMix > 0.0 && redMix > baseRedClosing + 1e-6
}

/** Определяет, является ли карточка сохранённой карточкой расчёта/замеса. */
fun isPotashCalcCard(record: JournalRecord): Boolean {
    return record.title.startsWith(CALC_PREFIX) || record.title.startsWith(MIX_PREFIX)
}

/** Разбирает параметры замеса из сохранённой карточки расчёта. */
fun parsePotashCalcCard(record: JournalRecord): PotashCalcFields {
    val match = CALC_MIX_REGEX.find(record.title) ?: return PotashCalcFields()
    return PotashCalcFields(
        whiteMixRaw = match.groupValues[2],
        ratio = match.groupValues[1],
        mixExpanded = true,
    )
}

/**
 * Форматирует тонны **без округления** (50.0 -> "50", 12.50 -> "12,5", 2270.4375 -> "2 270,4375").
 * Округление остатков запрещено: из-за него конечный остаток не сходился с суммой по наименованиям.
 */
internal fun formatTonnes(value: Double): String = Numbers.exact(value)

/**
 * Разбирает пропорцию «белый/красный»: "5/1" -> 5 частей белого к 1 части красного.
 * Старые карточки формата "1/5" читаются корректно (1 часть белого к 5 красного).
 */
private fun ratioParts(ratio: String): Pair<Int, Int> {
    val white = ratio.substringBefore('/').toIntOrNull()?.coerceIn(1, 10) ?: 5
    val red = ratio.substringAfter('/', "1").toIntOrNull()?.coerceIn(1, 10) ?: 1
    return white to red
}

/** Масса KCL красный для замеса: white * красный / белый. */
private fun redMixFor(whiteMix: Double, ratio: String): Double {
    val (white, red) = ratioParts(ratio)
    return whiteMix * red.toDouble() / white.toDouble()
}

/** Разбирает обычную запись движения склада хлористого калия для редактирования. */
/** Убирает единицу измерения в конце фрагмента: «ПРИХОД ТОНН» → «ПРИХОД». */
private val UNIT_SUFFIX_REGEX = Regex("""\s+(?:тонн(?:а|ы)?|т)$""", RegexOption.IGNORE_CASE)

/** Количество штук в примечании: «5 ШТ» → «5». */
private val UNITS_COUNT_REGEX = Regex("""^(\d+)\s*шт\.?$""", RegexOption.IGNORE_CASE)

fun parsePotashRecord(title: String, note: String): PotashRecordFields {
    val allParts = (title.split(", ") + note.split(", ", " · "))
        .map { it.trim() }
        .filter { it.isNotEmpty() }

    val name = allParts.firstNotNullOfOrNull { p ->
        PotashOptions.names.firstOrNull { it.equals(p, ignoreCase = true) }
    }
    val operation = allParts.firstNotNullOfOrNull { p ->
        PotashOptions.operations.firstOrNull { it.equals(p, ignoreCase = true) }
            ?: PotashOptions.operations.firstOrNull {
                it.equals(UNIT_SUFFIX_REGEX.replace(p, ""), ignoreCase = true)
            }
    }
    val qty = allParts.firstNotNullOfOrNull { part ->
        QUANTITY_TONNES_REGEX.matchEntire(part)?.groupValues?.get(1)
    }.orEmpty()
    val transport = allParts.firstNotNullOfOrNull { p ->
        PotashOptions.incomingTransports.firstOrNull { it.equals(p, ignoreCase = true) }
    }
    val units = allParts.firstNotNullOfOrNull { p ->
        UNITS_COUNT_REGEX.matchEntire(p)?.groupValues?.get(1)
    }.orEmpty()

    return PotashRecordFields(
        name = name,
        operation = operation,
        quantity = qty,
        incomingTransport = transport,
        incomingUnits = units,
    )
}

/** Вычисляет остатки склада по всем записям (исключая ранее сохранённые карточки расчёта). */
fun computePotashSummary(
    records: List<JournalRecord>,
    whiteMix: Double = 0.0,
    ratio: String? = null,
): PotashSummary {
    val openings = mutableMapOf<String, Double>()
    val incomings = mutableMapOf<String, Double>()
    val outgoings = mutableMapOf<String, Double>()

    for (rec in records) {
        if (isPotashCalcCard(rec)) continue
        val parsed = parsePotashRecord(rec.title, rec.note)
        val n = parsed.name ?: continue
        val op = parsed.operation ?: continue
        val q = parsed.quantity.replace(',', '.').toDoubleOrNull() ?: continue
        if (q <= 0.0) continue
        when (op) {
            PotashOptions.OP_OPENING -> openings[n] = (openings[n] ?: 0.0) + q
            PotashOptions.OP_INCOMING -> incomings[n] = (incomings[n] ?: 0.0) + q
            PotashOptions.OP_OUTGOING -> outgoings[n] = (outgoings[n] ?: 0.0) + q
        }
    }

    val baseWhiteClosing = (openings[PotashOptions.WHITE] ?: 0.0) +
        (incomings[PotashOptions.WHITE] ?: 0.0) -
        (outgoings[PotashOptions.WHITE] ?: 0.0)
    val baseRedClosing = (openings[PotashOptions.RED] ?: 0.0) +
        (incomings[PotashOptions.RED] ?: 0.0) -
        (outgoings[PotashOptions.RED] ?: 0.0)

    val activeMix = whiteMix > 0.0 && ratio != null
    val redMix = if (activeMix) redMixFor(whiteMix, ratio!!) else 0.0
    val totalMix = if (activeMix) whiteMix + redMix else 0.0

    if (activeMix) {
        outgoings[PotashOptions.WHITE] = (outgoings[PotashOptions.WHITE] ?: 0.0) + whiteMix
        outgoings[PotashOptions.RED] = (outgoings[PotashOptions.RED] ?: 0.0) + redMix
        incomings[PotashOptions.MIX] = (incomings[PotashOptions.MIX] ?: 0.0) + totalMix
    }

    val rows = PotashOptions.names.mapNotNull { name ->
        val o = openings[name] ?: 0.0
        val i = incomings[name] ?: 0.0
        val out = outgoings[name] ?: 0.0
        val forceShow = activeMix && (name == PotashOptions.WHITE || name == PotashOptions.RED || name == PotashOptions.MIX)
        if (o == 0.0 && i == 0.0 && out == 0.0 && !forceShow) null
        else PotashBalanceRow(name = name, opening = o, incoming = i, outgoing = out)
    }

    val total = PotashBalanceRow(
        name = "ИТОГО",
        opening = openings.values.sum(),
        incoming = incomings.values.sum(),
        outgoing = outgoings.values.sum(),
    )

    return PotashSummary(
        rows = rows,
        total = total,
        whiteMix = if (activeMix) whiteMix else 0.0,
        redMix = redMix,
        totalMix = totalMix,
        ratio = if (activeMix) ratio else null,
        baseWhiteClosing = baseWhiteClosing,
        baseRedClosing = baseRedClosing,
    )
}

/**
 * Окно добавления / редактирования записи раздела «СКЛАД ХЛОРИСТОГО КАЛИЯ»:
 * 3 компактные кнопки в 1 строку с постоянными подписями сверху:
 *  наименование | приход/расход | количество, т
 */
@Composable
fun PotashRecordDialog(
    onDismiss: () -> Unit,
    onConfirm: (title: String, note: String) -> Unit,
    initial: PotashRecordFields? = null,
    isEdit: Boolean = false,
) {
    val haptics = rememberHaptics()
    val s = LocalUiScale.current

    var name by remember { mutableStateOf(initial?.name) }
    var operation by remember { mutableStateOf(initial?.operation) }
    var quantityRaw by remember { mutableStateOf(initial?.quantity.orEmpty()) }
    var incomingTransport by remember { mutableStateOf(initial?.incomingTransport) }
    var incomingUnitsRaw by remember { mutableStateOf(initial?.incomingUnits.orEmpty()) }

    // Черновик незаконченной карточки склада
    val context = LocalContext.current
    val draftKey = if (initial == null && !isEdit) "potash" else null
    var draftRestored by remember { mutableStateOf(false) }
    LaunchedEffect(draftKey) {
        if (draftKey != null && !draftRestored) {
            val d = DraftStore.load(context, draftKey)
            if (d.isNotEmpty()) {
                if (name == null) name = d["name"]
                if (operation == null) operation = d["operation"]
                if (quantityRaw.isBlank()) quantityRaw = d["quantity"].orEmpty()
                if (incomingTransport == null) incomingTransport = d["transport"]
                if (incomingUnitsRaw.isBlank()) incomingUnitsRaw = d["units"].orEmpty()
            }
            draftRestored = true
        }
    }
    LaunchedEffect(draftKey, name, operation, quantityRaw, incomingTransport, incomingUnitsRaw) {
        if (draftKey == null) return@LaunchedEffect
        DraftStore.save(
            context,
            draftKey,
            mapOf(
                "name" to name.orEmpty(),
                "operation" to operation.orEmpty(),
                "quantity" to quantityRaw,
                "transport" to incomingTransport.orEmpty(),
                "units" to incomingUnitsRaw,
            ),
        )
    }

    val isIncoming = operation == PotashOptions.OP_INCOMING
    val parsedQty = quantityRaw.replace(',', '.').toDoubleOrNull()
    val isQtyValid = parsedQty != null && parsedQty > 0.0
    val isUnitsValid = incomingUnitsRaw.toIntOrNull()?.let { it > 0 } == true
    // Для «прихода» дополнительно обязательны транспорт и количество в штуках
    val canSubmit = name != null && operation != null && isQtyValid &&
        (!isIncoming || (incomingTransport != null && isUnitsValid))

    fun buildNote(): String {
        val base = operation!!.uppercase(RU_LOCALE)
        if (!isIncoming) return base
        return buildString {
            append(base)
            incomingTransport?.let { append(" · ${it.uppercase(RU_LOCALE)}") }
            if (incomingUnitsRaw.isNotBlank()) append(" · ${incomingUnitsRaw.trim()} ШТ")
        }
    }

    fun submit() {
        if (!canSubmit) {
            haptics.reject()
            return
        }
        val qtyDisplay = quantityRaw.trim().trimEnd(',', '.')
        val title = "${name!!}, ($qtyDisplay ${declineTonnes(qtyDisplay)})"
        DraftStore.clear(context, "potash")
        onConfirm(title, buildNote())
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

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(s.dp(6f)),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    LabeledDropdownButton(
                        label = "наименование",
                        selected = name,
                        options = PotashOptions.names,
                        onSelect = { name = it },
                        modifier = Modifier.weight(1.0f),
                    )
                    LabeledDropdownButton(
                        label = "приход/расход",
                        selected = operation,
                        options = PotashOptions.operations,
                        onSelect = { operation = it },
                        modifier = Modifier.weight(1.22f),
                    )
                    LabeledNumericField(
                        label = "количество, т",
                        value = quantityRaw,
                        onValueChange = { raw ->
                            val filtered = sanitizeDecimalInput(raw)
                            if (filtered != null) quantityRaw = filtered
                        },
                        keyboardType = KeyboardType.Decimal,
                        imeAction = if (isIncoming) ImeAction.Next else ImeAction.Done,
                        onImeAction = { submit() },
                        modifier = Modifier.weight(0.78f),
                    )
                }

                // Дополнительные поля только для операции «приход»
                AnimatedVisibility(
                    visible = isIncoming,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically(),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(s.dp(6f)),
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        LabeledDropdownButton(
                            label = "транспорт",
                            selected = incomingTransport,
                            options = PotashOptions.incomingTransports,
                            onSelect = { incomingTransport = it },
                            modifier = Modifier.weight(1f),
                        )
                        LabeledNumericField(
                            label = "количество шт",
                            value = incomingUnitsRaw,
                            onValueChange = { raw ->
                                val digits = raw.filter { it.isDigit() }.take(6)
                                incomingUnitsRaw = digits
                            },
                            keyboardType = KeyboardType.Number,
                            imeAction = ImeAction.Done,
                            onImeAction = { submit() },
                            modifier = Modifier.weight(1f),
                        )
                    }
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
                        if (name == null && operation == null && !isQtyValid) {
                            Text(
                                text = "Выберите наименование, операцию и введите количество в тоннах",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
                        } else {
                            val top = buildList {
                                name?.let { add(it) }
                                if (isQtyValid) {
                                    val qd = quantityRaw.trim().trimEnd(',', '.')
                                    add("($qd ${declineTonnes(qd)})")
                                }
                            }.joinToString(", ")
                            if (top.isNotEmpty()) {
                                AutoScaledText(
                                    text = top,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                    minFontSize = 8.5.sp,
                                    maxSteps = 9,
                                )
                            }
                            if (operation != null) {
                                AutoScaledText(
                                    text = buildNote(),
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

/**
 * Баннер-диалог расчёта остатков и замеса хлористого калия:
 * кнопки ЗАМЕШАТЬ, ОТМЕНА, СОХРАНИТЬ — крупными заглавными буквами.
 * При нажатии ЗАМЕШАТЬ открывается ввод KCL белый (в тоннах) и выбор пропорции 2/1..10/1
 * (частей белого к 1 части красного).
 */
@Composable
fun PotashCalculatorDialog(
    records: List<JournalRecord>,
    onDismiss: () -> Unit,
    onSave: (title: String, note: String) -> Unit,
    initialCalc: PotashCalcFields = PotashCalcFields(),
    isEdit: Boolean = false,
) {
    val haptics = rememberHaptics()
    val s = LocalUiScale.current

    var showMixInputs by remember { mutableStateOf(initialCalc.mixExpanded) }
    var whiteMixRaw by remember { mutableStateOf(initialCalc.whiteMixRaw) }
    var ratio by remember { mutableStateOf(initialCalc.ratio) }

    val whiteMixVal = if (showMixInputs) (whiteMixRaw.replace(',', '.').toDoubleOrNull() ?: 0.0) else 0.0
    val summary = remember(records, whiteMixVal, ratio, showMixInputs) {
        computePotashSummary(
            records = records,
            whiteMix = whiteMixVal.coerceAtLeast(0.0),
            ratio = if (showMixInputs && whiteMixVal > 0.0) ratio else null,
        )
    }

    // Валидация на вводе: что именно не так с текущими числами
    val fillPercent = PotashFill.percentFor(summary.total.closing)
    val negativeNames = remember(summary) { summary.rows.filter { it.closing < 0.0 }.map { it.name } }
    val warning: String? = when {
        summary.total.closing < 0.0 ->
            "Расход больше остатка: итог ${Numbers.tonnes(summary.total.closing)}"
        negativeNames.isNotEmpty() ->
            "Отрицательный остаток: ${negativeNames.joinToString(", ")}"
        fillPercent > 100.0 ->
            "Переполнение чаши: ${PotashFill.percentLabel(summary.total.closing)} " +
                "(${Numbers.tonnes(summary.total.closing)}). Проверьте количество."
        else -> null
    }

    fun saveSummary() {
        haptics.confirm()
        val t = summary.total
        val title = if (summary.whiteMix > 0.0 && summary.ratio != null) {
            "ЗАМЕС ${summary.ratio} (${formatTonnes(summary.whiteMix)}+${formatTonnes(summary.redMix)}=${formatTonnes(summary.totalMix)} т) · ОСТ: ${formatTonnes(t.closing)} т"
        } else {
            "РАСЧЁТ СКЛАДА · ОСТ: ${formatTonnes(t.closing)} т"
        }
        val note = "ПЕРВИЧНЫЙ ОСТАТОК: ${formatTonnes(t.opening)} Т, ПРИХОД: ${formatTonnes(t.incoming)} Т, РАСХОД: ${formatTonnes(t.outgoing)} Т, КОНЕЧНЫЙ ОСТАТОК: ${formatTonnes(t.closing)} Т"
        onSave(title, note)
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
                            painter = painterResource(R.drawable.ic_calculate),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(s.dp(20f)),
                        )
                    }
                }

                AutoScaledText(
                    text = "РАСЧЁТ СКЛАДА",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                )

                // Окно ввода параметров замеса (появляется по нажатию «ЗАМЕШАТЬ»)
                AnimatedVisibility(
                    visible = showMixInputs,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut(),
                ) {
                    Surface(
                        shape = RoundedCornerShape(s.dp(16f)),
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = s.dp(12f), vertical = s.dp(10f)),
                            verticalArrangement = Arrangement.spacedBy(s.dp(6f)),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(s.dp(8f)),
                                verticalAlignment = Alignment.Bottom,
                            ) {
                                LabeledNumericField(
                                    label = "KCL белый, т",
                                    value = whiteMixRaw,
                                    onValueChange = { raw ->
                                        val filtered = sanitizeDecimalInput(raw)
                                        if (filtered != null) whiteMixRaw = filtered
                                    },
                                    keyboardType = KeyboardType.Decimal,
                                    imeAction = ImeAction.Done,
                                    onImeAction = {},
                                    modifier = Modifier.weight(1.25f),
                                )
                                LabeledDropdownButton(
                                    label = "пропорция (бел./красн.)",
                                    selected = ratio,
                                    options = PotashOptions.mixRatios,
                                    onSelect = { ratio = it },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            if (summary.whiteMix > 0.0 && summary.ratio != null) {
                                val (whiteParts, redParts) = ratioParts(summary.ratio!!)
                                AutoScaledText(
                                    text = "$whiteParts ч. KCL белый (${formatTonnes(summary.whiteMix)} т) : $redParts ч. KCL красный (${formatTonnes(summary.redMix)} т) → KCL смесь ${formatTonnes(summary.totalMix)} т",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary,
                                    textAlign = TextAlign.Center,
                                    maxLines = 2,
                                    minFontSize = 8.sp,
                                    maxSteps = 8,
                                )
                            } else {
                                Text(
                                    text = "Введите массу KCL белый в тоннах для расчёта замеса",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                )
                            }
                            if (summary.insufficientWhite || summary.insufficientRed) {
                                val warn = buildList {
                                    if (summary.insufficientWhite) add("KCL белый (ост. ${formatTonnes(summary.baseWhiteClosing)} т)")
                                    if (summary.insufficientRed) add("KCL красный (ост. ${formatTonnes(summary.baseRedClosing)} т)")
                                }.joinToString(", ")
                                AutoScaledText(
                                    text = "Внимание: недостаточно на остатке — $warn",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.error,
                                    textAlign = TextAlign.Center,
                                    maxLines = 2,
                                    minFontSize = 8.sp,
                                    maxSteps = 6,
                                )
                            }
                        }
                    }
                }

                // Карточка с расчётами (в тоннах: первичный остаток, приход, расход, конечный остаток)
                Surface(
                    shape = RoundedCornerShape(s.dp(16f)),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = s.dp(12f), vertical = s.dp(10f)),
                        verticalArrangement = Arrangement.spacedBy(s.dp(6f)),
                    ) {
                        // Основные 4 показателя итогового расчёта в тоннах: все плитки одного размера
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(IntrinsicSize.Min),
                            horizontalArrangement = Arrangement.spacedBy(s.dp(6f)),
                        ) {
                            CalcMetricTile("первичный остаток", "${formatTonnes(summary.total.opening)} т", Modifier.weight(1f).fillMaxHeight())
                            CalcMetricTile("приход", "${formatTonnes(summary.total.incoming)} т", Modifier.weight(1f).fillMaxHeight())
                            CalcMetricTile("расход", "${formatTonnes(summary.total.outgoing)} т", Modifier.weight(1f).fillMaxHeight())
                            CalcMetricTile(
                                label = "конечный остаток",
                                value = "${formatTonnes(summary.total.closing)} т",
                                modifier = Modifier.weight(1f).fillMaxHeight(),
                                highlight = true,
                            )
                        }

                        if (summary.rows.isNotEmpty()) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                            Row(modifier = Modifier.fillMaxWidth()) {
                                HeaderCell("позиция", Modifier.weight(1.45f), TextAlign.Start)
                                HeaderCell("нач., т", Modifier.weight(0.7f))
                                HeaderCell("прих., т", Modifier.weight(0.75f))
                                HeaderCell("расх., т", Modifier.weight(0.75f))
                                HeaderCell("кон., т", Modifier.weight(0.75f))
                            }
                            summary.rows.forEach { row ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    ValueCell(row.name, Modifier.weight(1.45f), TextAlign.Start, bold = true)
                                    ValueCell(formatTonnes(row.opening), Modifier.weight(0.7f))
                                    ValueCell(formatTonnes(row.incoming), Modifier.weight(0.75f))
                                    ValueCell(formatTonnes(row.outgoing), Modifier.weight(0.75f))
                                    ValueCell(formatTonnes(row.closing), Modifier.weight(0.75f), bold = true)
                                }
                            }
                        } else {
                            Text(
                                text = "Пока нет записей движения — добавьте первичный остаток, приход или расход",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = s.dp(4f)),
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(s.dp(2f)))

                // 3 кнопки большими заглавными буквами: ЗАМЕШАТЬ | ОТМЕНА | СОХРАНИТЬ
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(s.dp(8f)),
                ) {
                    FilledTonalButton(
                        onClick = {
                            haptics.tap()
                            showMixInputs = !showMixInputs
                        },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = s.dp(48f)),
                        contentPadding = PaddingValues(horizontal = s.dp(6f), vertical = s.dp(8f)),
                        shape = RoundedCornerShape(s.dp(16f)),
                    ) {
                        AutoScaledText(
                            text = "ЗАМЕШАТЬ",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                        )
                    }
                    if (warning != null) {
                        Surface(
                            shape = RoundedCornerShape(s.dp(12f)),
                            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.75f),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = warning,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(horizontal = s.dp(10f), vertical = s.dp(8f)),
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            haptics.tap()
                            dismiss()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = s.dp(48f)),
                        contentPadding = PaddingValues(horizontal = s.dp(6f), vertical = s.dp(8f)),
                        shape = RoundedCornerShape(s.dp(16f)),
                    ) {
                        AutoScaledText(
                            text = "ОТМЕНА",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                        )
                    }
                    Button(
                        onClick = { saveSummary() },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = s.dp(48f)),
                        contentPadding = PaddingValues(horizontal = s.dp(6f), vertical = s.dp(8f)),
                        shape = RoundedCornerShape(s.dp(16f)),
                    ) {
                        AutoScaledText(
                            text = if (isEdit) "СОХРАНИТЬ" else "СОХРАНИТЬ",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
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
private fun CalcMetricTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    highlight: Boolean = false,
) {
    val s = LocalUiScale.current
    Surface(
        shape = RoundedCornerShape(s.dp(12f)),
        color = if (highlight) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier,
    ) {
        // Подпись всегда занимает две строки, значение прижато к низу:
        // «первичный остаток» и «приход» выглядят одинаково и плитки не разъезжаются по высоте
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight()
                .padding(horizontal = s.dp(4f), vertical = s.dp(6f)),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            AutoScaledText(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, lineHeight = 10.sp),
                color = if (highlight) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                else MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 2,
                minFontSize = 6.5.sp,
                maxSteps = 6,
            )
            AutoScaledText(
                text = value,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = if (highlight) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                maxLines = 1,
                minFontSize = 8.5.sp,
                maxSteps = 8,
            )
        }
    }
}

@Composable
private fun HeaderCell(
    text: String,
    modifier: Modifier,
    align: TextAlign = TextAlign.End,
) {
    AutoScaledText(
        text = text,
        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = align,
        maxLines = 1,
        minFontSize = 7.sp,
        maxSteps = 6,
        modifier = modifier.padding(horizontal = 2.dp),
    )
}

@Composable
private fun ValueCell(
    text: String,
    modifier: Modifier,
    align: TextAlign = TextAlign.End,
    bold: Boolean = false,
) {
    AutoScaledText(
        text = text,
        style = MaterialTheme.typography.labelMedium.copy(fontSize = 11.sp),
        fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
        color = MaterialTheme.colorScheme.onSurface,
        textAlign = align,
        maxLines = 1,
        minFontSize = 7.5.sp,
        maxSteps = 8,
        modifier = modifier.padding(horizontal = 2.dp, vertical = 1.dp),
    )
}
