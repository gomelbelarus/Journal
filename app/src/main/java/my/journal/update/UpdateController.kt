package my.journal.update

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import my.journal.BuildConfig
import org.json.JSONArray
import java.io.File
import java.io.InterruptedIOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import java.security.MessageDigest
import javax.net.ssl.SSLException

/** Данные о доступном релизе из GitHub Releases. */
data class ReleaseInfo(
    val version: String,
    val apkUrl: String,
    val sizeBytes: Long,
    /** SHA-256 файла из GitHub API (asset.digest), если указан. */
    val sha256: String?,
    /** Объединённые пункты изменений всех пропущенных версий. */
    val notes: List<String>,
)

/** Запись журнала обновлений для просмотра истории в настройках. */
data class ChangelogEntry(
    val version: String,
    val title: String,
    val date: String,
    val notes: List<String>,
)

/** Состояние обновления — общее для всего приложения. */
sealed interface UpdateState {
    data object Idle : UpdateState
    data class Checking(val manual: Boolean) : UpdateState
    data object UpToDate : UpdateState
    data class CheckError(val detail: String? = null) : UpdateState
    data class Available(val info: ReleaseInfo) : UpdateState
    data class Downloading(
        val info: ReleaseInfo,
        val read: Long,
        val total: Long,
        val speedBps: Long,
        val etaSec: Long,
    ) : UpdateState
    data class Ready(val info: ReleaseInfo) : UpdateState
    data class DownloadError(val info: ReleaseInfo) : UpdateState
}

/**
 * Контроллер обновлений из GitHub Releases (по образцу A-Browser / Kucha / GomelBus):
 * - автопроверка при каждом запуске приложения через 2 секунды (не чаще раза в 20 с, чтобы поворот экрана не перезапускал её);
 * - ручная проверка в «Настройках» (показывает даже проигнорированную версию);
 * - объединение журнала изменений всех пропущенных релизов;
 * - фоновая загрузка со скоростью и ETA, блокировка закрытия до завершения или отмены;
 * - строгая проверка URL, размера, SHA-256, имени пакета и сертификата подписи;
 * - установка только по нажатию кнопки «УСТАНОВИТЬ».
 */
object UpdateController {
    private const val AUTO_CHECK_DELAY_MS = 2_000L
    private const val AUTO_CHECK_COOLDOWN_MS = 20_000L
    private const val USER_AGENT = "Journal-Android"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = _state.asStateFlow()

    private val _changelog = MutableStateFlow<List<ChangelogEntry>>(emptyList())
    val changelog: StateFlow<List<ChangelogEntry>> = _changelog.asStateFlow()

    private val _changelogLoading = MutableStateFlow(false)
    val changelogLoading: StateFlow<Boolean> = _changelogLoading.asStateFlow()

    private var checkJob: Job? = null
    private var downloadJob: Job? = null
    @Volatile private var connection: HttpURLConnection? = null
    @Volatile private var generation = 0
    private var lastAutoCheck = 0L
    private val lock = Any()

    val installedVersion: String get() = BuildConfig.VERSION_NAME

    /** Встроенный журнал текущей сборки (резерв, если GitHub недоступен или релизы ещё не опубликованы). */
    val builtInChangelog: List<ChangelogEntry> = listOf(
        ChangelogEntry(
            version = "1.36",
            title = "1.36 (39)",
            date = "2026-12-24",
            notes = listOf(
                "для ночной смены (19:30–07:30) дата пишется в формате 24/25.12.2026 (в отчёте PNG, архиве и просмотре)",
            ),
        ),
        ChangelogEntry(
            version = "1.35",
            title = "1.35 (38)",
            date = "2026-12-24",
            notes = listOf(
                "анимация на главном экране вынесена прямо на фон (убрана внешняя карточка и рамка)",
            ),
        ),
        ChangelogEntry(
            version = "1.34",
            title = "1.34 (37)",
            date = "2026-12-24",
            notes = listOf(
                "в настройках добавлено резервное копирование журналов (кнопки «СОЗДАТЬ» и «ВОССТАНОВИТЬ» в локальный JSON-файл)",
                "проверка обновлений теперь выполняется только автоматически",
            ),
        ),
        ChangelogEntry(
            version = "1.33",
            title = "1.33 (36)",
            date = "2026-12-24",
            notes = listOf(
                "чёткие видимые границы у карточки даты/смены и карточки анимации в тёмной и светлой теме (вровень с кнопками)",
            ),
        ),
        ChangelogEntry(
            version = "1.32",
            title = "1.32 (35)",
            date = "2026-12-24",
            notes = listOf(
                "исправлено подрезание строки времени смены в карточке даты и смены на главном экране",
                "строгая симметрия краёв: «ЖУРНАЛ», подзаголовок, карточки и кнопки выровнены вровень с единым скруглением 20 dp",
            ),
        ),
        ChangelogEntry(
            version = "1.31",
            title = "1.31 (34)",
            date = "2026-12-24",
            notes = listOf(
                "«СКЛАД ХЛОРИСТОГО КАЛИЯ» без приписки «(РАСЧЁТ)» в журнале и PNG-отчёте",
                "убрана строка «РАСЧЁТ СКЛАДА · ОСТ: … т» в сформированном журнале — только подробности",
                "поправлено скругление верхней полосы и подзаголовок без обрезки в просмотре архива",
            ),
        ),
        ChangelogEntry(
            version = "1.30",
            title = "1.30 (33)",
            date = "2026-12-24",
            notes = listOf(
                "пустые разделы без записей скрываются в просмотре журнала и в генерируемом PNG-файле",
            ),
        ),
        ChangelogEntry(
            version = "1.29",
            title = "1.29 (32)",
            date = "2026-12-24",
            notes = listOf(
                "просмотр журнала в архиве оформлен как лист отчёта (аналогично PNG): шапка, 5 разделов, карточки записей и подвал",
                "старые снимки смен в архиве автоматически очищаются от отдельных строк KCL (остаётся только расчёт)",
            ),
        ),
        ChangelogEntry(
            version = "1.28",
            title = "1.28 (31)",
            date = "2026-12-24",
            notes = listOf(
                "в архиве хранятся только журналы смен — отдельные строки по калию и другим разделам полностью убраны",
                "существующие отдельные строки в архиве автоматически очищаются при запуске",
                "в журнале архива по хлористому калию включается только запись расчёта / замеса",
            ),
        ),
        ChangelogEntry(
            version = "1.27",
            title = "1.27 (30)",
            date = "2026-12-24",
            notes = listOf(
                "симметрия левого и правого блоков: верх «ЖУРНАЛ» вровень с «ОТГРУЗКА НА ЭКСПОРТ», низ анимации — с нижними кнопками",
                "удалён мусор из APK (метаданные, DebugProbes, лишние локали и x86-библиотеки)",
                "усилена обфускация R8 и очистка кода",
            ),
        ),
        ChangelogEntry(
            version = "1.26",
            title = "1.26 (29)",
            date = "2026-12-24",
            notes = listOf(
                "убраны иконки из кнопок «НАСТРОЙКИ» и «ПОДЕЛИТЬСЯ» (на главном экране и в архиве) — чистый текст по центру",
            ),
        ),
        ChangelogEntry(
            version = "1.25",
            title = "1.25 (28)",
            date = "2026-12-24",
            notes = listOf(
                "повторное нажатие «ДОБАВИТЬ В АРХИВ» заменяет запись текущей смены (без дублей)",
                "увеличена ширина подписи на кнопках «СМОТРЕТЬ АРХИВ» и «ДОБАВИТЬ В АРХИВ» (прописными крупнее)",
            ),
        ),
        ChangelogEntry(
            version = "1.24",
            title = "1.24 (27)",
            date = "2026-12-24",
            notes = listOf(
                "кнопки главного экрана стали крупнее и полностью помещаются на экран без скролла",
                "на всех кнопках иконка слева, текст строго по центру и прописными буквами («ДОБАВИТЬ В АРХИВ» и др.)",
                "улучшена масштабируемость текста в кнопках, карточках и диалогах под разные экраны",
            ),
        ),
        ChangelogEntry(
            version = "1.23",
            title = "1.23 (26)",
            date = "2026-12-24",
            notes = listOf(
                "убрана надпись «Лист A4» из генерируемого PNG-отчёта",
            ),
        ),
        ChangelogEntry(
            version = "1.22",
            title = "1.22 (25)",
            date = "2026-12-24",
            notes = listOf(
                "полные формы «МЕЖДУ ПОДРАЗДЕЛЕНИЯМИ» и «ПЕРЕТАРКА» в «ПРОЧИЕ ПЕРЕМЕЩЕНИЯ»",
                "«ПОДЕЛИТЬСЯ» генерирует портретный PNG-отчёт формата A4 по всем разделам (KCL — только расчёт)",
                "в архиве добавлена кнопка «Поделиться» для каждой записи (A4 PNG)",
                "убрана просвечивающая иконка корзины за карточкой расчёта хлористого калия",
            ),
        ),
        ChangelogEntry(
            version = "1.21",
            title = "1.21 (24)",
            date = "2026-12-24",
            notes = listOf(
                "карточка «ЗАМЕС…» сделана крупнее остальных карточек с акцентным оформлением",
                "«АРХИВ ЖУРНАЛОВ» разделена на «СМОТРЕТЬ АРХИВ» и «ДОБАВИТЬ В АРХИВ» (сохранение текущей смены)",
                "в архиве каждая запись имеет дату и название смены, снизу кнопка «ОЧИСТИТЬ»",
                "в «ПРОЧИЕ ПЕРЕМЕЩЕНИЯ» добавлены кнопки «МЕЖДУ ПОДРАЗДЕЛЕНИЯМИ» и «ПЕРЕТАРКА»",
            ),
        ),
        ChangelogEntry(
            version = "1.20",
            title = "1.20 (23)",
            date = "2026-12-24",
            notes = listOf(
                "автоматическая конвертация старых карточек расчёта в ПРОПИСНЫЕ буквы без сокращений",
                "в тёмном режиме грузовики в верхней анимации ездят с включёнными фарами и габаритами",
                "плавные анимации добавлены во все оставшиеся диалоги разделов",
            ),
        ),
        ChangelogEntry(
            version = "1.19",
            title = "1.19 (22)",
            date = "2026-12-24",
            notes = listOf(
                "вторая строка карточки расчёта переведена в ПРОПИСНЫЕ буквы без сокращений (+ автообновление старых карточек)",
                "плавный волнистый прогресс-бар скачивания обновлений без рывков",
                "плавная анимация появления и исчезновения всех окон и диалогов",
                "в тёмном режиме грузовики в верхней анимации ездят с включёнными фарами",
            ),
        ),
        ChangelogEntry(
            version = "1.18",
            title = "1.18 (21)",
            date = "2026-12-24",
            notes = listOf(
                "нижняя строка карточки расчёта теперь пишется маленькими буквами без сокращений в одну строку",
            ),
        ),
        ChangelogEntry(
            version = "1.17",
            title = "1.17 (20)",
            date = "2026-12-24",
            notes = listOf(
                "добавлена форма записи для «СКЛАД ХЛОРИСТОГО КАЛИЯ» (наименование, приход/расход, количество, т)",
                "добавлена кнопка «РАССЧИТАТЬ» над «ДОБАВИТЬ ЗАПИСЬ» с кнопками ЗАМЕШАТЬ, ОТМЕНА, СОХРАНИТЬ",
                "добавлен расчёт замеса KCL белый к KCL красный (1/2…1/10) и карточка остатков в тоннах",
            ),
        ),
        ChangelogEntry(
            version = "1.16",
            title = "1.16 (19)",
            date = "2026-12-24",
            notes = listOf(
                "добавлена форма новой записи и редактирования для «ФАСОВКА НА ПЛОЩАДКИ»",
                "поля: марка продукта, цвет, место складирования (без «процесс»), тара, количество, т",
                "единый формат карточек с русским склонением и фиксированной высотой",
            ),
        ),
        ChangelogEntry(
            version = "1.15",
            title = "1.15 (18)",
            date = "2026-12-24",
            notes = listOf(
                "«ОТГРУЗКА ПО РБ» теперь работает полностью так же, как «ОТГРУЗКА НА ЭКСПОРТ»",
            ),
        ),
        ChangelogEntry(
            version = "1.14",
            title = "1.14 (17)",
            date = "2026-12-24",
            notes = listOf(
                "все карточки записей теперь одинаковой высоты (1 строка с автоподгонкой шрифта)",
                "для «полувагон» автоматически рассчитывается «количество, т» = единиц × 69 т",
                "значение по-прежнему можно свободно изменить вручную",
            ),
        ),
        ChangelogEntry(
            version = "1.13",
            title = "1.13 (16)",
            date = "2026-12-24",
            notes = listOf(
                "новый формат карточки: «7-16-32, 1 полувагон, (69 тонн), процесс» и «КРАСНЫЙ, 1 ТРАФ»",
                "добавлены постоянные подписи над каждой из 7 кнопок в окне записи",
                "правильное склонение транспорта и тоннажа + поддержка старых записей",
            ),
        ),
        ChangelogEntry(
            version = "1.12",
            title = "1.12 (15)",
            date = "2026-12-24",
            notes = listOf(
                "добавлено поле «единиц транспорта» перед «количество, т»",
                "все 7 кнопок размещены в 2 строки (3 + 4)",
                "единицы транспорта выводятся в верхней жирной строке карточки",
            ),
        ),
        ChangelogEntry(
            version = "1.11",
            title = "1.11 (14)",
            date = "2026-12-24",
            notes = listOf(
                "в верхней жирной строке «ОТГРУЗКА НА ЭКСПОРТ» теперь также указаны транспорт и место отгрузки",
                "нажатие на карточку записи открывает её редактирование",
                "с карточек убрана нижняя строка со временем",
            ),
        ),
        ChangelogEntry(
            version = "1.10",
            title = "1.10 (13)",
            date = "2026-12-23",
            notes = listOf(
                "исправлена раскладка окна записи «ОТГРУЗКА НА ЭКСПОРТ»: 2 строки по 3 низкие кнопки (38 dp) в 1 строку текста",
            ),
        ),
        ChangelogEntry(
            version = "1.9",
            title = "1.9 (12)",
            date = "2026-12-23",
            notes = listOf(
                "в окне записи «ОТГРУЗКА НА ЭКСПОРТ» 6 кнопок размещены в 2 строки по 3 и сделаны ниже",
            ),
        ),
        ChangelogEntry(
            version = "1.8",
            title = "1.8 (11)",
            date = "2026-12-23",
            notes = listOf(
                "добавлены кнопки «ФАСОВКА НА ПЛОЩАДКИ» (под «ОТГРУЗКА ПО РБ») и «АРХИВ ЖУРНАЛОВ» (под «ПРОЧИЕ ПЕРЕМЕЩЕНИЯ»)",
                "новое окно записи для «ОТГРУЗКА НА ЭКСПОРТ»: 6 кнопок в один ряд — марка продукта, цвет, место отгрузки, тара, транспорт и количество, т",
                "автоматическое сохранение очищенных и завершённых через 12 ч записей в «АРХИВ ЖУРНАЛОВ»",
            ),
        ),
        ChangelogEntry(
            version = "1.7",
            title = "1.7 (10)",
            date = "2026-12-23",
            notes = listOf(
                "компактный экран «Настройки»: все пункты помещаются без прокрутки",
                "адаптивное масштабирование интерфейса и шрифтов на всех вкладках и в диалогах",
                "автоматическая подгонка размера текста на всех кнопках",
            ),
        ),
        ChangelogEntry(
            version = "1.6",
            title = "1.6 (9)",
            date = "2026-12-23",
            notes = listOf(
                "заголовок главного экрана: «ЖУРНАЛ» крупными заглавными, подзаголовок «учета сырья и отгрузки готовой продукции» маленькими строчными",
                "единый цвет Material Design 3 (primary/primaryContainer) для вагонов и машин",
                "полувагоны стали заметно крупнее грузовых машин",
            ),
        ),
        ChangelogEntry(
            version = "1.5",
            title = "1.5 (8)",
            date = "2026-12-23",
            notes = listOf(
                "удалена кнопка «ПОДДЕРЖАТЬ ПРОЕКТ» из окна «О ПРИЛОЖЕНИИ»",
            ),
        ),
        ChangelogEntry(
            version = "1.4",
            title = "1.4 (7)",
            date = "2026-12-23",
            notes = listOf(
                "новые минималистичные изображения транспорта (вид сверху) в цветах Material Design 3 / Material You: полувагоны в primary/primaryContainer, грузовики в tertiary/tertiaryContainer",
                "биг-бэги (МКР) во всём транспорте: в полувагонах по 3 в ширину (3 × 12 = 36), в бортовой фуре 2 × 7 (14), в самосвале 2 × 4 (8)",
                "сохранено спокойное замедленное движение (полувагоны 11.5 с, грузовики 22 с)",
            ),
        ),
        ChangelogEntry(
            version = "1.3",
            title = "1.3 (6)",
            date = "2026-12-23",
            notes = listOf(
                "монохромные минималистичные силуэты полувагонов 12-132, фуры и 3-осного самосвала (вид сверху, адаптация к теме и палитре material you)",
                "замедлено движение: грузовики в ~2.6× и полувагоны в ~2.1× медленнее для спокойной анимации",
                "усилена проверка обновлений: добавлен чистый xml-декодер без html.fromhtml, резервный источник через редирект releases/latest и краткий код причины при ошибке",
                "переход на нумерацию релизов 1.3, 1.4, 1.5 и далее",
            ),
        ),
        ChangelogEntry(
            version = "1.2.1",
            title = "1.2.1 (5)",
            date = "2026-12-23",
            notes = listOf(
                "исправлена проверка обновлений при лимите github api (http 403): добавлено чтение ленты релизов releases.atom и expanded_assets без ограничений api",
            ),
        ),
        ChangelogEntry(
            version = "1.2.0",
            title = "1.2.0 (4)",
            date = "2026-12-23",
            notes = listOf(
                "заголовки и названия карточек выровнены по левому краю карточек",
                "удалена тема amoled — оставлены системная, светлая и тёмная",
                "добавлены текущая дата и название смены между заголовком и анимацией",
                "окно «о приложении» полностью скопировано из grafik",
            ),
        ),
        ChangelogEntry(
            version = "1.1.0",
            title = "1.1.0 (3)",
            date = "2026-12-23",
            notes = listOf(
                "выравнена строгая симметрия на всех экранах и вкладках",
                "добавлена тема amoled (чистый чёрный фон)",
                "режим для правши включён постоянно",
                "в обновлениях оставлена только кнопка «проверить обновления»",
                "добавлены записи в разделах: добавить, очистить всё, свайп влево/вправо для удаления, автоочистка через 12 часов",
                "добавлен тактильный отклик и возврат в предыдущее окно по свайпу назад",
            ),
        ),
        ChangelogEntry(
            version = "1.0.1",
            title = "1.0.1 (2)",
            date = "2026-12-23",
            notes = listOf(
                "заменена верхняя анимация на вид сверху во встречных полосах: сверху состав с полувагонами, снизу грузовые машины (фура и самосвал)",
                "анимация адаптируется к светлой и тёмной теме material you и слегка ускоряется по нажатию",
                "обновлено название переключателя анимации в настройках",
            ),
        ),
        ChangelogEntry(
            version = "1.0.0",
            title = "1.0.0 (1)",
            date = "2026-12-23",
            notes = listOf(
                "первый каркас приложения «Журнал» (my.journal) для Android 12+",
                "material design 3 с динамическими цветами обоев material you",
                "адаптивная иконка «строки реестра» с монохромным слоем для android 13+",
                "иконка быстрого запуска в шторке android (quick settings tile)",
                "поддержка landscape и планшетов с эргономикой для правши",
                "верхняя анимация двух стрелок, встречающихся в центре",
                "проверка обновлений из github releases: вручную в настройках и автоматически через 2 секунды после запуска",
                "окно обновления, загрузка с проверкой sha-256, подписи и журнал изменений как в a-browser",
            ),
        ),
    )

    private fun prefs(context: Context) = context.getSharedPreferences("journal_update", Context.MODE_PRIVATE)

    /** Автоматическая проверка через 2 секунды после запуска приложения. */
    fun autoCheck(context: Context) {
        val now = SystemClock.elapsedRealtime()
        if (lastAutoCheck != 0L && now - lastAutoCheck < AUTO_CHECK_COOLDOWN_MS) return
        val s = _state.value
        if (s is UpdateState.Available || s is UpdateState.Downloading || s is UpdateState.Ready || s is UpdateState.DownloadError) {
            return
        }
        lastAutoCheck = now
        check(context.applicationContext, manual = false, startDelayMs = AUTO_CHECK_DELAY_MS)
    }

    /** Ручная или автоматическая проверка обновлений строго из GitHub Releases. */
    fun check(context: Context, manual: Boolean, startDelayMs: Long = 0L) {
        val app = context.applicationContext
        val busy = _state.value
        if (busy is UpdateState.Checking || busy is UpdateState.Downloading || busy is UpdateState.Ready) return
        checkJob?.cancel()
        checkJob = scope.launch {
            if (startDelayMs > 0L) delay(startDelayMs)
            _state.value = UpdateState.Checking(manual)
            val started = SystemClock.elapsedRealtime()
            val result = runCatching { fetchReleases() }
            // «Червяк» должен успеть плавно пробежать
            val minMs = if (manual) 1100L else 1200L
            val elapsed = SystemClock.elapsedRealtime() - started
            if (elapsed < minMs) delay(minMs - elapsed)

            val parsed = result.getOrElse { err ->
                _state.value = if (manual) UpdateState.CheckError(shortErrorReason(err)) else UpdateState.Idle
                return@launch
            }
            if (parsed.changelog.isNotEmpty()) {
                _changelog.value = parsed.changelog
            }
            val info = parsed.latestUpdate
            val ignored = prefs(app).getString("ignored_version", null)
            _state.value = when {
                info == null -> if (manual) UpdateState.UpToDate else UpdateState.Idle
                !manual && ignored != null && !Updater.isNewer(info.version, ignored) -> UpdateState.Idle
                else -> UpdateState.Available(info)
            }
        }
    }

    /** Загрузка журнала изменений для окна «ЖУРНАЛ ОБНОВЛЕНИЙ» в настройках. */
    fun loadChangelog() {
        if (_changelogLoading.value) return
        _changelogLoading.value = true
        scope.launch {
            val result = runCatching { fetchReleases().changelog }
                .getOrElse { emptyList() }
            _changelog.value = result.ifEmpty { builtInChangelog }
            _changelogLoading.value = false
        }
    }

    fun clearNotice() {
        val s = _state.value
        if (s is UpdateState.UpToDate || s is UpdateState.CheckError) _state.value = UpdateState.Idle
    }

    /** «ПОЗЖЕ»: скрыть окно без запоминания версии. */
    fun dismiss() {
        if (_state.value is UpdateState.Downloading) return
        _state.value = UpdateState.Idle
    }

    /** «ИГНОРИРОВАТЬ»: автопроверка больше не предложит эту и более старые версии. */
    fun ignore(context: Context) {
        val s = _state.value
        if (s is UpdateState.Available) {
            prefs(context).edit().putString("ignored_version", s.info.version).apply()
        }
        _state.value = UpdateState.Idle
    }

    fun cancelDownload() {
        val s = _state.value as? UpdateState.Downloading ?: return
        synchronized(lock) { generation++ }
        downloadJob?.cancel()
        runCatching { connection?.disconnect() }
        _state.value = UpdateState.Available(s.info)
    }

    fun startDownload(context: Context) {
        val app = context.applicationContext
        val info = when (val s = _state.value) {
            is UpdateState.Available -> s.info
            is UpdateState.DownloadError -> s.info
            else -> return
        }
        val mine = synchronized(lock) { ++generation }
        _state.value = UpdateState.Downloading(info, 0L, info.sizeBytes, 0L, -1L)
        downloadJob = scope.launch {
            val dir = File(app.cacheDir, "updates").apply { mkdirs() }
            val part = File(dir, "update-$mine.part")
            try {
                download(info, part, mine)
                verifyPackage(app, part)
                val target = File(dir, Updater.APK_FILE_NAME)
                synchronized(lock) {
                    check(mine == generation) { "Отменено" }
                    target.delete()
                    check(part.renameTo(target)) { "Не удалось сохранить файл" }
                    _state.value = UpdateState.Ready(info)
                }
            } catch (_: Throwable) {
                synchronized(lock) {
                    if (mine == generation && isActive) _state.value = UpdateState.DownloadError(info)
                }
            } finally {
                part.delete()
                connection = null
            }
        }
    }

    /** Установка — строго по кнопке пользователя «УСТАНОВИТЬ». */
    fun install(context: Context) {
        val s = _state.value as? UpdateState.Ready ?: return
        if (!Updater.canInstall(context)) {
            Updater.openInstallPermissionSettings(context)
            return
        }
        val apk = Updater.downloadedApk(context)
        if (!apk.exists()) {
            _state.value = UpdateState.DownloadError(s.info)
            return
        }
        scope.launch {
            runCatching { Updater.install(context.applicationContext, apk) }
                .onFailure { _state.value = UpdateState.DownloadError(s.info) }
        }
    }

    // ---------------------------------------------------------------------------------------------

    private data class ParsedReleases(
        val latestUpdate: ReleaseInfo?,
        val changelog: List<ChangelogEntry>,
    )

    private suspend fun fetchReleases(): ParsedReleases = withContext(Dispatchers.IO) {
        val repo = Updater.repo
        check(repo.contains('/')) { "Репозиторий обновлений не настроен" }
        // 1) releases.atom + expanded_assets (полный журнал изменений, нет лимита 60 req/hr REST API).
        // 2) Редирект releases/latest -> expanded_assets (работает, даже если лента Atom временно недоступна).
        // 3) GitHub REST API как последний резерв.
        val webResult = runCatching { fetchReleasesFromWeb(repo) }
        if (webResult.isSuccess) return@withContext webResult.getOrThrow()

        val redirectResult = runCatching { fetchLatestFromRedirect(repo) }
        if (redirectResult.isSuccess) return@withContext redirectResult.getOrThrow()

        val apiResult = runCatching { fetchReleasesFromApi(repo) }
        if (apiResult.isSuccess) return@withContext apiResult.getOrThrow()

        throw (webResult.exceptionOrNull() ?: redirectResult.exceptionOrNull() ?: apiResult.exceptionOrNull()!!)
    }

    private fun fetchLatestFromRedirect(repo: String): ParsedReleases {
        val conn = (URL("https://github.com/$repo/releases/latest").openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            instanceFollowRedirects = false
            connectTimeout = 10_000
            readTimeout = 10_000
            setRequestProperty("User-Agent", USER_AGENT)
        }
        val tag = try {
            val code = conn.responseCode
            if (code == 404) return ParsedReleases(null, builtInChangelog)
            val loc = conn.getHeaderField("Location").orEmpty()
            check(code in 300..399 && loc.contains("/releases/tag/")) { "HTTP $code" }
            loc.substringAfter("/releases/tag/").substringBefore('?').substringBefore('#').trim()
        } finally {
            conn.disconnect()
        }
        val version = tag.removePrefix("v").removePrefix("V")
        if (!Updater.isNewer(version, installedVersion)) {
            return ParsedReleases(null, builtInChangelog)
        }
        val asset = fetchExpandedAsset(repo, tag)
        val notes = builtInChangelog.firstOrNull { it.version == version }?.notes.orEmpty()
        return ParsedReleases(
            latestUpdate = ReleaseInfo(
                version = version,
                apkUrl = asset.url,
                sizeBytes = asset.sizeBytes,
                sha256 = asset.sha256,
                notes = notes,
            ),
            changelog = builtInChangelog,
        )
    }

    private data class ExpandedAsset(
        val url: String,
        val sizeBytes: Long,
        val sha256: String?,
    )

    private fun fetchExpandedAsset(repo: String, tag: String): ExpandedAsset {
        val assetsConn = (URL("https://github.com/$repo/releases/expanded_assets/$tag").openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000
            readTimeout = 10_000
            setRequestProperty("User-Agent", USER_AGENT)
        }
        val assetsHtml = try {
            check(assetsConn.responseCode in 200..299) { "HTTP ${assetsConn.responseCode}" }
            assetsConn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            assetsConn.disconnect()
        }

        val apkPath = Regex("href=\"(/[^\"]+/releases/download/[^\"]+\\.apk)\"", RegexOption.IGNORE_CASE)
            .find(assetsHtml)?.groupValues?.get(1)
            ?: error("В релизе $tag не найден APK")
        val url = "https://github.com$apkPath"
        check(url.startsWith("https://github.com/$repo/releases/download/")) { "Недопустимый адрес APK" }
        val shaMatch = Regex("sha256:([0-9a-fA-F]{64})").find(assetsHtml)?.groupValues?.get(1)
        val sizeBytes = fetchContentLength(url)
        return ExpandedAsset(url = url, sizeBytes = sizeBytes, sha256 = shaMatch)
    }

    private fun shortErrorReason(err: Throwable): String? = when (err) {
        is UnknownHostException -> "НЕТ СЕТИ"
        is SocketTimeoutException, is InterruptedIOException -> "ТАЙМАУТ"
        is SSLException -> "ОШИБКА SSL"
        else -> {
            val msg = err.message.orEmpty()
            val http = Regex("HTTP\\s+(\\d{3})").find(msg)?.groupValues?.get(1)
            when {
                http != null -> "HTTP $http"
                msg.contains("не найден APK", ignoreCase = true) -> "НЕТ APK"
                msg.contains("Пустая лента", ignoreCase = true) -> "ПУСТАЯ ЛЕНТА"
                else -> null
            }
        }
    }

    private fun fetchReleasesFromWeb(repo: String): ParsedReleases {
        val atomConn = (URL("https://github.com/$repo/releases.atom").openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000
            readTimeout = 10_000
            setRequestProperty("User-Agent", USER_AGENT)
        }
        val atom = try {
            if (atomConn.responseCode == 404) return ParsedReleases(null, builtInChangelog)
            check(atomConn.responseCode in 200..299) { "HTTP ${atomConn.responseCode}" }
            atomConn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            atomConn.disconnect()
        }

        val entryRegex = Regex("<entry>(.*?)</entry>", setOf(RegexOption.DOT_MATCHES_ALL))
        val tagRegex = Regex("""/releases/tag/([^"&<]+)""")
        val titleRegex = Regex("<title>(.*?)</title>", setOf(RegexOption.DOT_MATCHES_ALL))
        val updatedRegex = Regex("<updated>(.*?)</updated>")
        val contentRegex = Regex("<content[^>]*>(.*?)</content>", setOf(RegexOption.DOT_MATCHES_ALL))
        val liRegex = Regex("<li[^>]*>(.*?)</li>", setOf(RegexOption.DOT_MATCHES_ALL))

        data class AtomRel(
            val tag: String,
            val version: String,
            val title: String,
            val date: String,
            val notes: List<String>,
        )

        val entries = entryRegex.findAll(atom).mapNotNull { m ->
            val block = m.groupValues[1]
            val tag = tagRegex.find(block)?.groupValues?.get(1)?.trim() ?: return@mapNotNull null
            val version = tag.removePrefix("v").removePrefix("V")
            val rawTitle = titleRegex.find(block)?.groupValues?.get(1)?.let { decodeHtml(it).trim() }.orEmpty()
            val title = rawTitle.ifBlank { version }
            val date = updatedRegex.find(block)?.groupValues?.get(1)?.take(10).orEmpty()
            val rawContent = contentRegex.find(block)?.groupValues?.get(1)?.let { decodeHtml(it) }.orEmpty()
            val liNotes = liRegex.findAll(rawContent)
                .map { decodeHtml(it.groupValues[1]).replace(Regex("<[^>]+>"), "").trim() }
                .filter { it.isNotEmpty() }
                .toList()
            val notes = liNotes.ifEmpty {
                Updater.parseChanges(decodeHtml(rawContent.replace(Regex("<[^>]+>"), "\n")))
            }
            AtomRel(tag, version, title, date, notes)
        }.toList()

        check(entries.isNotEmpty()) { "Пустая лента релизов" }

        val changelogEntries = entries
            .sortedWith { a, b ->
                when {
                    Updater.isNewer(a.version, b.version) -> -1
                    a.version == b.version -> 0
                    else -> 1
                }
            }
            .map { ChangelogEntry(it.version, it.title, it.date, it.notes) }

        val newest = entries.maxWithOrNull { a, b ->
            when {
                Updater.isNewer(a.version, b.version) -> 1
                a.version == b.version -> 0
                else -> -1
            }
        } ?: return ParsedReleases(null, changelogEntries.ifEmpty { builtInChangelog })

        if (!Updater.isNewer(newest.version, installedVersion)) {
            return ParsedReleases(null, changelogEntries.ifEmpty { builtInChangelog })
        }

        // Получаем прямую ссылку на APK и контрольную сумму SHA-256 со страницы вложений релиза
        val asset = fetchExpandedAsset(repo, newest.tag)

        val notes = entries
            .filter { Updater.isNewer(it.version, installedVersion) && !Updater.isNewer(it.version, newest.version) }
            .sortedWith { a, b -> if (Updater.isNewer(a.version, b.version)) -1 else 1 }
            .flatMap { it.notes }
            .distinctBy { it.lowercase().trimEnd('.', ';', ' ') }

        return ParsedReleases(
            latestUpdate = ReleaseInfo(
                version = newest.version,
                apkUrl = asset.url,
                sizeBytes = asset.sizeBytes,
                sha256 = asset.sha256,
                notes = notes,
            ),
            changelog = changelogEntries.ifEmpty { builtInChangelog },
        )
    }

    /** Чистый Kotlin-декодер XML/HTML-сущностей (без особенностей TagSoup / android.text.Html). */
    private fun decodeHtml(raw: String): String {
        val numeric = Regex("&#(x?[0-9a-fA-F]+);").replace(raw) { m ->
            val v = m.groupValues[1]
            val code = if (v.startsWith("x", ignoreCase = true)) {
                v.substring(1).toIntOrNull(16)
            } else {
                v.toIntOrNull(10)
            }
            if (code != null && code in 1..0x10FFFF) String(Character.toChars(code)) else m.value
        }
        return numeric
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&apos;", "'")
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
    }

    private fun fetchContentLength(url: String): Long = runCatching {
        var conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "HEAD"
            instanceFollowRedirects = true
            connectTimeout = 8_000
            readTimeout = 8_000
            setRequestProperty("User-Agent", USER_AGENT)
        }
        try {
            var redirects = 0
            while (conn.responseCode in 300..399 && redirects < 5) {
                val loc = conn.getHeaderField("Location") ?: break
                conn.disconnect()
                conn = (URL(loc).openConnection() as HttpURLConnection).apply {
                    requestMethod = "HEAD"
                    instanceFollowRedirects = true
                    connectTimeout = 8_000
                    readTimeout = 8_000
                    setRequestProperty("User-Agent", USER_AGENT)
                }
                redirects++
            }
            conn.contentLengthLong.coerceAtLeast(0L)
        } finally {
            conn.disconnect()
        }
    }.getOrDefault(0L)

    private fun fetchReleasesFromApi(repo: String): ParsedReleases {
        val conn = (URL("https://api.github.com/repos/$repo/releases?per_page=50").openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000
            readTimeout = 10_000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", USER_AGENT)
        }
        try {
            if (conn.responseCode == 404) {
                return ParsedReleases(null, builtInChangelog)
            }
            check(conn.responseCode in 200..299) { "HTTP ${conn.responseCode}" }
            val arr = JSONArray(conn.inputStream.bufferedReader().use { it.readText() })

            data class Rel(
                val version: String,
                val title: String,
                val date: String,
                val body: String,
                val apk: org.json.JSONObject?,
            )

            val releases = (0 until arr.length()).map { arr.getJSONObject(it) }
                .filter { !it.optBoolean("draft") && !it.optBoolean("prerelease") }
                .map { r ->
                    val assets = r.optJSONArray("assets")
                    val apk = assets?.let { a ->
                        (0 until a.length()).map { a.getJSONObject(it) }
                            .firstOrNull { it.optString("name").endsWith(".apk", ignoreCase = true) }
                    }
                    val ver = r.optString("tag_name").removePrefix("v").removePrefix("V")
                    val title = r.optString("name").takeIf { it.isNotBlank() } ?: ver
                    val date = r.optString("published_at").take(10)
                    Rel(ver, title, date, r.optString("body"), apk)
                }

            val changelogEntries = releases
                .sortedWith { a, b ->
                    when {
                        Updater.isNewer(a.version, b.version) -> -1
                        a.version == b.version -> 0
                        else -> 1
                    }
                }
                .map { r ->
                    ChangelogEntry(
                        version = r.version,
                        title = r.title,
                        date = r.date,
                        notes = Updater.parseChanges(r.body),
                    )
                }

            val newest = releases.filter { it.apk != null }
                .maxWithOrNull { a, b ->
                    when {
                        Updater.isNewer(a.version, b.version) -> 1
                        a.version == b.version -> 0
                        else -> -1
                    }
                }

            if (newest == null || !Updater.isNewer(newest.version, installedVersion)) {
                return ParsedReleases(null, changelogEntries.ifEmpty { builtInChangelog })
            }

            val apk = newest.apk!!
            val url = apk.optString("browser_download_url")
            check(url.startsWith("https://github.com/$repo/releases/download/")) { "Недопустимый адрес APK" }

            // Объединяем изменения всех версий после установленной до новой включительно, без дубликатов
            val notes = releases
                .filter { Updater.isNewer(it.version, installedVersion) && !Updater.isNewer(it.version, newest.version) }
                .sortedWith { a, b -> if (Updater.isNewer(a.version, b.version)) -1 else 1 }
                .flatMap { Updater.parseChanges(it.body) }
                .distinctBy { it.lowercase().trimEnd('.', ';', ' ') }

            val sha256 = apk.optString("digest")
                .takeIf { it.startsWith("sha256:") }
                ?.removePrefix("sha256:")

            return ParsedReleases(
                latestUpdate = ReleaseInfo(
                    version = newest.version,
                    apkUrl = url,
                    sizeBytes = apk.optLong("size"),
                    sha256 = sha256,
                    notes = notes,
                ),
                changelog = changelogEntries.ifEmpty { builtInChangelog },
            )
        } finally {
            conn.disconnect()
        }
    }

    private fun download(info: ReleaseInfo, out: File, mine: Int) {
        var conn = open(info.apkUrl)
        var redirects = 0
        while (conn.responseCode in 300..399 && redirects < 5) {
            val loc = conn.getHeaderField("Location")
            conn.disconnect()
            conn = open(loc)
            redirects++
        }
        connection = conn
        check(conn.responseCode in 200..299) { "HTTP ${conn.responseCode}" }
        val total = conn.contentLengthLong.takeIf { it > 0 } ?: info.sizeBytes
        val hash = MessageDigest.getInstance("SHA-256")
        var read = 0L
        var speed = 0L
        var sampleAt = SystemClock.elapsedRealtime()
        var sampleBytes = 0L
        var publishedAt = 0L

        conn.inputStream.use { input ->
            out.outputStream().use { output ->
                val buf = ByteArray(64 * 1024)
                while (true) {
                    if (mine != generation) error("Отменено")
                    val n = input.read(buf)
                    if (n < 0) break
                    output.write(buf, 0, n)
                    hash.update(buf, 0, n)
                    read += n
                    if (total > 0) check(read <= total) { "Файл больше ожидаемого" }
                    val now = SystemClock.elapsedRealtime()
                    if (now - sampleAt >= 500) {
                        val instant = (read - sampleBytes) * 1000 / (now - sampleAt)
                        speed = if (speed == 0L) instant else (speed * 7 + instant * 3) / 10
                        sampleAt = now
                        sampleBytes = read
                    }
                    if (now - publishedAt >= 150) {
                        publishedAt = now
                        val eta = if (speed > 0 && total > 0) (total - read + speed - 1) / speed else -1L
                        synchronized(lock) {
                            if (mine == generation) {
                                _state.value = UpdateState.Downloading(info, read, total, speed, eta)
                            }
                        }
                    }
                }
            }
        }
        conn.disconnect()
        check(read > 0L) { "Пустой файл" }
        if (total > 0) check(read == total) { "Файл загружен не полностью" }
        val digest = hash.digest().joinToString("") { "%02x".format(it) }
        info.sha256?.let { check(digest.equals(it, ignoreCase = true)) { "Контрольная сумма SHA-256 не совпала" } }
    }

    private fun open(url: String) = (URL(url).openConnection() as HttpURLConnection).apply {
        instanceFollowRedirects = true
        connectTimeout = 15_000
        readTimeout = 20_000
        setRequestProperty("User-Agent", USER_AGENT)
    }

    /** Тот же пакет и тот же сертификат подписи, что у установленного приложения. */
    @Suppress("DEPRECATION")
    private fun verifyPackage(context: Context, apk: File) {
        val pm = context.packageManager
        val flags = PackageManager.GET_SIGNING_CERTIFICATES
        val candidate = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageArchiveInfo(apk.path, PackageManager.PackageInfoFlags.of(flags.toLong()))
        } else {
            pm.getPackageArchiveInfo(apk.path, flags)
        }
        checkNotNull(candidate) { "Файл не является APK" }
        check(candidate.packageName == context.packageName) { "Несоответствие пакета" }

        val installed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(flags.toLong()))
        } else {
            pm.getPackageInfo(context.packageName, flags)
        }
        val old = installed.signingInfo?.apkContentsSigners.orEmpty().map { it.toCharsString() }.toSet()
        val new = candidate.signingInfo?.apkContentsSigners.orEmpty().map { it.toCharsString() }.toSet()
        check(old.isNotEmpty() && old == new) { "Несовпадающая подпись" }
    }
}
