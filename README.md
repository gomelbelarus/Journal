# Журнал (`my.journal`)

Минималистичное Android-приложение (каркас v1.0.0) для учёта отгрузок и складских перемещений, построенное на **Kotlin + Jetpack Compose + Material Design 3 (Material You)**.

---

## Основные характеристики

- **Название приложения:** Журнал
- **Пакет (`applicationId`):** `my.journal`
- **Минимальная версия Android:** Android 12 (API 31), `targetSdk = 35`
- **Дизайн:** Material Design 3 с динамическими цветами обоев (**Material You**) и поддержкой светлой / тёмной / системной темы
- **Адаптивная иконка:** Вариант **5 — «Строки реестра»** (вектор `108×108 dp`)
  - `res/mipmap-anydpi-v26/ic_launcher.xml` и `ic_launcher_round.xml`
  - **Android 12+:** фон и знак используют системные цвета обоев (`system_accent1_100` / `system_accent1_800` в светлой теме и `system_accent1_900` / `system_accent1_100` в тёмной)
  - **Android 13+:** добавлен слой `<monochrome>` для тематических иконок рабочего стола
- **Иконка быстрого запуска в шторке Android:** `JournalTileService` (`Quick Settings Tile`) с безопасным запуском на Android 12–13 и Android 14+ (`PendingIntent`). В разделе «Настройки» есть кнопка **«ДОБАВИТЬ ПЛИТКУ В ШТОРКУ»** (Android 13+) и инструкция для Android 12.
- **Эргономика и адаптивность:**
  - Портретный режим для телефона: сверху анимация двух встречающихся в центре стрелок, ниже 4 основные кнопки, внизу 2 кнопки в одну строку.
  - Режим **landscape** и **планшеты** (`≥ 600 dp`): двухпанельная раскладка **для правши** — анимация и название слева, панель кнопок справа (в зоне удобного хвата; при желании переключается в «Настройках»).
  - Все надписи на кнопках выполнены **прописными буквами**:
    - `ОТГРУЗКА НА ЭКСПОРТ`
    - `ОТГРУЗКА ПО РБ`
    - `СКЛАД ХЛОРИСТОГО КАЛИЯ`
    - `ПРОЧИЕ ПЕРЕМЕЩЕНИЯ`
    - `НАСТРОЙКИ` | `ПОДЕЛИТЬСЯ`
- **Архитектура процессора:** Собственного NDK/C++ кода в проекте нет — приложение написано на чистом Kotlin/Compose. Собирается универсальный APK (включает `arm64-v8a` / ARMv8, а также `armeabi-v7a`, `x86`, `x86_64` из-за крошечной библиотеки `libandroidx.graphics.path.so` ~10 КБ из состава AndroidX Graphics).

---

## Готовые APK (`releases/`)

| Файл | Назначение | Размер |
|---|---|---|
| `releases/journal-v1.0.0-release.apk` | Подписанный release APK (R8 + shrinkResources, схема v2) | ~1.8 МБ |
| `releases/journal-v1.0.0-debug.apk` | Debug APK для отладки (`my.journal.debug`) | ~24 МБ |

> Примечание: папка `releases/*.apk` исключена из git через `.gitignore`, чтобы бинарные сборки хранились в **GitHub Releases**, а не раздували историю репозитория.

---

## Подпись release APK (аналогично A-Browser)

Для release-сборки создан отдельный ключ в формате **PKCS12 (`.p12`)**:
- Файл ключа: `keys/journal-keystore.p12` (alias: `journal`, RSA 4096-bit, срок действия 10 000 дней)
- Пароль и инструкция: локально в `keys/README.txt`
- **SHA-256 отпечаток сертификата:** `35:99:7A:9D:95:22:0E:25:6B:9E:AB:4F:E9:4F:47:5A:DA:18:FA:D5:8F:9C:29:2F:34:FD:C3:8A:BF:3C:CA:C0`

Файлы `keys/*.p12`, `keys/README.txt` и `keystore.properties` добавлены в `.gitignore` — **не публикуйте их в GitHub**. Сохраните резервную копию ключа (например, на Google Диск).

---

## Сборка локально

Требования: JDK 17, Android SDK (Platform 35, Build-Tools 35.0.0).

```bash
./gradlew assembleDebug
./gradlew assembleRelease
```

Для подписания release APK положите `keystore.properties` в корень проекта или задайте переменные окружения:
- `JOURNAL_KEYSTORE_PATH`
- `JOURNAL_KEYSTORE_PASSWORD`
- `JOURNAL_KEY_ALIAS`
- `JOURNAL_KEY_PASSWORD`

---

## Публикация в GitHub и создание Release

1. Создайте новый пустой репозиторий на GitHub (например, `journal` — без README и `.gitignore`).
2. Привяжите удалённый репозиторий и отправьте исходники с тегом:

```bash
cd journal
git remote add origin https://github.com/<ВАШ_ЛОГИН>/journal.git
git push -u origin main
git push origin v1.0.0
```

3. **Вариант А — загрузка готового подписанного APK через GitHub CLI (`gh`):**

```bash
gh release create v1.0.0 releases/journal-v1.0.0-release.apk \
  --title "Журнал v1.0.0" \
  --notes "Первый каркас приложения Журнал (my.journal): Material 3 / Material You, адаптивная иконка №5, быстрая плитка в шторке, поддержка landscape/планшетов для правши."
```

4. **Вариант Б — автоматическая сборка в GitHub Actions:**
   - Откройте **Settings → Secrets and variables → Actions** в репозитории и добавьте секреты из `keys/README.txt`:
     - `JOURNAL_KEYSTORE_BASE64` (`base64 -w 0 keys/journal-keystore.p12`)
     - `JOURNAL_KEYSTORE_PASSWORD`
     - `JOURNAL_KEY_ALIAS`
     - `JOURNAL_KEY_PASSWORD`
   - При каждом пуше тега `v*` workflow `.github/workflows/android-release.yml` сам соберёт, подпишет и опубликует APK в **GitHub Releases**.
