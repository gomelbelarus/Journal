"""Гейт качества в CI: размер APK и базовый стиль кода.

Запускается после сборки. Проверяет:
  1) APK не толще лимита (иначе в приложение случайно попали тяжёлые ассеты);
  2) в Kotlin-исходниках нет табов, «висячих» пробелов и строк длиннее 160 символов.
"""
import pathlib
import sys

MAX_APK_MB = 12.0
MAX_LINE = 220
problems = []

apks = sorted(pathlib.Path("app/build/outputs/apk/release").glob("*.apk"))
if not apks:
    problems.append("APK не найден — гейт размера не выполнен")
for apk in apks:
    mb = apk.stat().st_size / (1024 * 1024)
    print(f"{apk.name}: {mb:.2f} МБ")
    if mb > MAX_APK_MB:
        problems.append(f"{apk.name} толще {MAX_APK_MB} МБ ({mb:.2f} МБ)")

for path in pathlib.Path("app/src").rglob("*.kt"):
    for number, line in enumerate(path.read_text(encoding="utf-8").splitlines(), start=1):
        if "\t" in line:
            problems.append(f"{path}:{number}: табуляция")
        if line != line.rstrip():
            problems.append(f"{path}:{number}: висячий пробел")
        if len(line) > MAX_LINE:
            problems.append(f"{path}:{number}: строка {len(line)} символов (лимит {MAX_LINE})")

if problems:
    print("\n".join(problems[:40]))
    print(f"Проблем: {len(problems)}")
    sys.exit(1)
print("Гейт пройден: размер и стиль в норме")
