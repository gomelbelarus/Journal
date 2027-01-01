package my.journal.ui.theme

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import my.journal.R

/**
 * Встроенный в приложение шрифт San Francisco (файл лежит в res/font, интернет не нужен).
 *
 * Один начертательный файл, поэтому «полужирный» и «жирный» Android рисует сам —
 * вес подписи при этом всё равно различается, а буквы и цифры остаются одного рисунка.
 */
val JournalFont = FontFamily(Font(R.font.san_francisco))

/** Тот же стиль, но с фирменным шрифтом приложения. */
fun TextStyle.withJournalFont(): TextStyle =
    if (fontFamily == JournalFont) this else copy(fontFamily = JournalFont)
