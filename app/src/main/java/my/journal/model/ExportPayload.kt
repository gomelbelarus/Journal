package my.journal.model

import org.json.JSONObject

/**
 * Служебное поле записи отгрузки (payloadJson): направление и фото документа.
 *
 * Формат: `{"direction":"РФ","doc":"doc_1751234567890_4321.jpg"}` — можно хранить
 * только направление, только документ или всё вместе. Старые записи читаются как раньше.
 */
object ExportPayload {

    private const val KEY_DIRECTION = "direction"
    private const val KEY_DOCUMENT = "doc"

    fun build(direction: String?, document: String?): String {
        val directionValue = ExportDirections.find(direction)?.short
        val documentValue = document?.trim().orEmpty().takeIf { it.isNotEmpty() }
        if (directionValue == null && documentValue == null) return ""
        return runCatching {
            JSONObject().apply {
                directionValue?.let { put(KEY_DIRECTION, it) }
                documentValue?.let { put(KEY_DOCUMENT, it) }
            }.toString()
        }.getOrDefault("")
    }

    fun direction(payloadJson: String?): ExportDirection? = ExportDirections.fromPayload(payloadJson)

    /** Имя файла фотографии документа (внутри filesDir/documents). */
    fun document(payloadJson: String?): String? {
        if (payloadJson.isNullOrBlank()) return null
        val name = runCatching {
            JSONObject(payloadJson).optString(KEY_DOCUMENT, "")
        }.getOrDefault("")
        return name.takeIf { it.isNotBlank() }
    }
}
