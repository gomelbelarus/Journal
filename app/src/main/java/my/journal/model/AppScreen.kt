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
    data object About : AppScreen
}

data class SectionMeta(
    val screen: AppScreen,
    val key: String,
    @StringRes val titleRes: Int,
    @DrawableRes val iconRes: Int,
    val hintText: String,
)

val MainSections: List<SectionMeta> = listOf(
    SectionMeta(
        screen = AppScreen.Export,
        key = "export",
        titleRes = R.string.btn_export,
        iconRes = R.drawable.ic_export,
        hintText = "Например: вагон № 12345678, партия 45",
    ),
    SectionMeta(
        screen = AppScreen.LocalRb,
        key = "local_rb",
        titleRes = R.string.btn_local_rb,
        iconRes = R.drawable.ic_local_rb,
        hintText = "Например: рейс МАЗ, получатель / маршрут",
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
)

fun sectionMetaFor(screen: AppScreen): SectionMeta? =
    MainSections.firstOrNull { it.screen == screen }
