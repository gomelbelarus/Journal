# Журнал (`my.journal`)

Android-приложение для учёта отгрузок и складских перемещений. Material Design 3, динамические цвета Material You, адаптация под landscape и планшеты (для правши).

**Требования:** Android 12 или новее (API 31+).

[Скачать актуальный публичный релиз](https://github.com/gomelbelarus/Journal/releases/latest)

---

## Возможности

- верхняя анимация двух стрелок, встречающихся в центре (по нажатию перезапускается)
- разделы: `ОТГРУЗКА НА ЭКСПОРТ`, `ОТГРУЗКА ПО РБ`, `СКЛАД ХЛОРИСТОГО КАЛИЯ`, `ПРОЧИЕ ПЕРЕМЕЩЕНИЯ`
- нижняя строка кнопок: `НАСТРОЙКИ` и `ПОДЕЛИТЬСЯ` (все подписи прописными буквами)
- адаптивная иконка **№5 «Строки реестра»** с палитрой обоев Material You (Android 12+) и слоем `<monochrome>` (Android 13+)
- иконка быстрого запуска в шторке Android (`Quick Settings Tile`) с кнопкой добавления из настроек
- двухпанельный интерфейс в landscape и на планшетах с кнопками справа (удобно для правши, переключается в «Настройках»)
- **самообновление строго из GitHub Releases:**
  - автоматическая проверка при каждом запуске через **2 секунды**
  - ручная проверка и просмотр **журнала обновлений** в «Настройках»
  - окно обновления в стиле A-Browser (всегда раскрыто в landscape и на планшетах, включая после поворота экрана), объединение изменений всех пропущенных версий, фон/скорость/ETA, проверка размера, **SHA-256**, имени пакета и сертификата подписи

---

## Обновления и релизы

Обновления публикуются **строго** в [Releases](https://github.com/gomelbelarus/Journal/releases) репозитория `gomelbelarus/Journal` (значение `journal.updateRepo` в `gradle.properties`).

Workflow `.github/workflows/android-release.yml` при пуше тега `v*` автоматически:
1. собирает подписанный `Journal-<версия>.apk` (если заданы секреты подписи);
2. извлекает описание релиза из `CHANGELOG.md`;
3. публикует релиз в GitHub Releases.

### Секреты GitHub Actions (для подписи релизов)

Ключ подписи (PKCS12 `.p12`, как в `A-Browser`) хранится **локально** в `keys/journal-keystore.p12` (не коммитится в git; параметры — в локальном `keys/README.txt`).

В репозитории **Settings → Secrets and variables → Actions** добавьте:
- `JOURNAL_KEYSTORE_BASE64` — `base64 -w 0 keys/journal-keystore.p12`
- `JOURNAL_KEYSTORE_PASSWORD` — пароль хранилища
- `JOURNAL_KEY_ALIAS` — `journal`
- `JOURNAL_KEY_PASSWORD` — пароль ключа

**SHA-256 отпечаток сертификата:** `35:99:7A:9D:95:22:0E:25:6B:9E:AB:4F:E9:4F:47:5A:DA:18:FA:D5:8F:9C:29:2F:34:FD:C3:8A:BF:3C:CA:C0`

### Публикация репозитория и первого релиза

```bash
cd journal
gh repo create gomelbelarus/Journal --public --source=. --remote=origin --push
git push origin v1.0.0
```

После настройки секретов выше GitHub Actions сам соберёт и опубликует `Journal-1.0.0.apk` в GitHub Releases.
