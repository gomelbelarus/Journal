package my.journal.model

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import my.journal.R

sealed interface AppScreen {
    data object Home : AppScreen
    data object Export : AppScreen
    data object LocalRb : AppScreen
    data object PotashWarehouse : AppScreen
    data object OtherTransfers : AppScreen
    data object Settings : AppScreen
}

data class SectionMeta(
    val screen: AppScreen,
    @StringRes val titleRes: Int,
    @DrawableRes val iconRes: Int,
    val description: String,
    val plannedFeatures: List<String>,
)

val MainSections: List<SectionMeta> = listOf(
    SectionMeta(
        screen = AppScreen.Export,
        titleRes = R.string.btn_export,
        iconRes = R.drawable.ic_export,
        description = "Раздел подготовлен для учёта экспортных отгрузок. Здесь появятся формы ввода, список партий и экспорт сводок.",
        plannedFeatures = listOf(
            "Регистрация партий и вагонов/транспорта",
            "Учёт даты, номера документа и массы",
            "Поиск, фильтрация и история отгрузок",
            "Выгрузка отчётов и отправка",
        ),
    ),
    SectionMeta(
        screen = AppScreen.LocalRb,
        titleRes = R.string.btn_local_rb,
        iconRes = R.drawable.ic_local_rb,
        description = "Раздел подготовлен для учёта внутренних отгрузок по Республике Беларусь.",
        plannedFeatures = listOf(
            "Карточки отгрузки и получатели по РБ",
            "Журнал смен и контроль объёмов",
            "Быстрое редактирование записей",
            "Формирование итоговых сводок",
        ),
    ),
    SectionMeta(
        screen = AppScreen.PotashWarehouse,
        titleRes = R.string.btn_potash_warehouse,
        iconRes = R.drawable.ic_warehouse,
        description = "Раздел подготовлен для ведения остатков и движения на складе хлористого калия.",
        plannedFeatures = listOf(
            "Текущие остатки и приход/расход",
            "Учёт партий и марок продукции",
            "История операций по сменам",
            "Экспорт остатков в удобном формате",
        ),
    ),
    SectionMeta(
        screen = AppScreen.OtherTransfers,
        titleRes = R.string.btn_other_transfers,
        iconRes = R.drawable.ic_transfer,
        description = "Раздел подготовлен для фиксации прочих внутренних и межскладских перемещений.",
        plannedFeatures = listOf(
            "Фиксация источника, назначения и объёма",
            "Комментарии и статусы перемещения",
            "Быстрый просмотр последних записей",
            "Интеграция с общими отчётами журнала",
        ),
    ),
)

fun sectionMetaFor(screen: AppScreen): SectionMeta? =
    MainSections.firstOrNull { it.screen == screen }
