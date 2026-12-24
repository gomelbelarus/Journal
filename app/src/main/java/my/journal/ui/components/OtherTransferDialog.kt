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
import androidx.compose.foundation.text.KeyboardActions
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import my.journal.R
import my.journal.ui.theme.LocalUiScale

private val OTHER_TRANSFER_TYPES = listOf(
    "МЕЖДУ ПОДРАЗДЕЛЕНИЯМИ",
    "ПЕРЕТАРКА",
)

/**
 * Окно добавления / редактирования записи раздела «ПРОЧИЕ ПЕРЕМЕЩЕНИЯ»:
 * две основные кнопки выбора («МЕЖДУ ПОДРАЗДЕЛЕНИЯМИ» и «ПЕРЕТАРКА»)
 * и необязательное поле примечания.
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

    var selectedType by remember {
        mutableStateOf(
            OTHER_TRANSFER_TYPES.firstOrNull { it.equals(initialTitle.trim(), ignoreCase = true) },
        )
    }
    var note by remember { mutableStateOf(initialNote) }
    val canSubmit = selectedType != null

    fun submit() {
        val chosen = selectedType ?: run {
            haptics.reject()
            return
        }
        onConfirm(chosen, note.trim())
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
                .padding(horizontal = s.dp(14f))
                .widthIn(max = 560.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = s.dp(18f), vertical = s.dp(18f)),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(s.dp(12f)),
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(s.dp(42f)),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            painter = painterResource(if (isEdit) R.drawable.ic_check else R.drawable.ic_transfer),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(s.dp(21f)),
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
                    horizontalArrangement = Arrangement.spacedBy(s.dp(8f)),
                ) {
                    OTHER_TRANSFER_TYPES.forEach { option ->
                        val isSelected = option == selectedType
                        val bg = if (isSelected) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerLowest
                        }
                        val border = if (isSelected) {
                            BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                        } else {
                            BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        }
                        val fg = if (isSelected) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        }
                        Surface(
                            shape = RoundedCornerShape(s.dp(16f)),
                            color = bg,
                            border = border,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = s.dp(54f))
                                .clip(RoundedCornerShape(s.dp(16f)))
                                .clickable {
                                    haptics.confirm()
                                    selectedType = option
                                },
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = s.dp(8f), vertical = s.dp(10f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                AutoScaledText(
                                    text = option,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    color = fg,
                                    textAlign = TextAlign.Center,
                                    maxLines = 2,
                                )
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Примечание (необязательно)") },
                    placeholder = { Text("Например: со склада 1 на склад 2, 20 т") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Sentences,
                        imeAction = ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(onDone = { if (canSubmit) submit() }),
                    shape = RoundedCornerShape(s.dp(16f)),
                    modifier = Modifier.fillMaxWidth(),
                )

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
                        onClick = { submit() },
                        enabled = canSubmit,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = s.dp(46f)),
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
