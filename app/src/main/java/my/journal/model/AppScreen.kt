package my.journal.model

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import my.journal.R

sealed interface AppScreen {
    data object Home : AppScreen
    data object Export : AppScreen
    data object LocalRb : AppScreen
    data object PackingSites : AppScreen
    data object PotashWarehouse : AppScreen
    data object OtherTransfers : AppScreen
    data object Tare : AppScreen
    data object Archive : AppScreen
    data object Analytics : AppScreen
    data object Settings : AppScreen
    /** Проверка журнала: ошибки учёта, дубли, отгрузки без документа. */
    data object Audit : AppScreen
    /** Мастер закрытия смены: проверка → PNG-отчёт → архив. */
    data object ShiftClose : AppScreen
}

data class SectionMeta(
    val screen: AppScreen,
    val key: String,
    @StringRes val titleRes: Int,
    @DrawableRes val iconRes: Int,
    val hintText: String,
)

/**
 * Порядок кнопок на главном экране и в листе «Новая запись»:
 * 1. Отгрузка на экспорт
 * 2. Отгрузка по РБ
 * 3. Фасовка на площадки (сразу после «Отгрузки по РБ»)
 * 4. Тара (сразу после фасовки)
 * 5. Склад хлористого калия
 * 6. Прочие перемещения (одна кнопка, перед архивами)
 * 7. Архив журналов (последним)
 */
val MainSections: List<SectionMeta> = listOf(
    SectionMeta(
        screen = AppScreen.Export,
        key = "export",
        titleRes = R.string.btn_export,
        iconRes = R.drawable.ic_export,
        hintText = "Выберите марку, цвет, место, тару, транспорт и количество",
    ),
    SectionMeta(
        screen = AppScreen.LocalRb,
        key = "local_rb",
        titleRes = R.string.btn_local_rb,
        iconRes = R.drawable.ic_local_rb,
        hintText = "Например: рейс МАЗ, получатель / маршрут",
    ),
    SectionMeta(
        screen = AppScreen.PackingSites,
        key = "packing_sites",
        titleRes = R.string.btn_packing_sites,
        iconRes = R.drawable.ic_packing,
        hintText = "Например: площадка 2, партия биг-бэгов",
    ),
    SectionMeta(
        screen = AppScreen.Tare,
        key = "tare",
        titleRes = R.string.btn_tare,
        iconRes = R.drawable.ic_tare,
        hintText = "Биг-бэги и мешки: объём, маркировка и остатки в штуках",
    ),
    SectionMeta(
        screen = AppScreen.PotashWarehouse,
        key = "potash_warehouse",
        titleRes = R.string.btn_potash_warehouse,
        iconRes = R.drawable.ic_warehouse,
        hintText = "Например: склад 3, гранулированный KCl",
    ),
    SectionMeta(
        screen = AppScreen.OtherTransfers,
        key = "other_transfers",
        titleRes = R.string.btn_other_transfers,
        iconRes = R.drawable.ic_transfer,
        hintText = "Например: перемещение между площадками",
    ),
    SectionMeta(
        screen = AppScreen.Archive,
        key = "archive",
        titleRes = R.string.btn_archive,
        iconRes = R.drawable.ic_archive,
        hintText = "",
    ),
)

fun sectionMetaFor(screen: AppScreen): SectionMeta? =
    MainSections.firstOrNull { it.screen == screen && screen != AppScreen.Archive }

@StringRes
fun sectionTitleForKey(key: String): Int? =
    MainSections.firstOrNull { it.key == key }?.titleRes
