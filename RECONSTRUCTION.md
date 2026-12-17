# Результат APK-only восстановления

## Подтверждённые характеристики

| Поле | Значение |
|---|---|
| Package | `com.opexgram.messenger` |
| Version name | `13.4.6-beta11` |
| Version code | `74219` |
| minSdk / targetSdk / compileSdk | `23 / 36 / 36` |
| APK ZIP entries | 7 565 |
| Распакованный размер APK | 232 338 753 байта |
| SHA-256 | `41ecc6080d263efcf3ec9e8f202280767e4bdc2fec879ff2b5f3dcbde4b23451` |

## Состав восстановленного архива

- `src/main/AndroidManifest.xml` — декодированный binary manifest.
- `src/main/res/` — восстановлено 7 125 файловых ресурсных записей по `resources.arsc`, с вариантами density/orientation/API; внутренние ссылки ресурсов сверены.
- `src/main/assets/` — исходные assets по относительным путям APK.
- `src/main/jniLibs/<abi>/` — 16 native библиотек для arm64-v8a, armeabi-v7a, x86 и x86_64.
- `recovery/compiled-res/` — исходные файлы плоского APK `res/` для точной сверки.
- `recovery/decoded-xml-res/` — XML-ресурсы, декодированные из binary XML.
- `recovery/resources.arsc` и `recovery/indexes/` — исходная таблица ресурсов, ID/name/configuration mappings и отчёты.
- `recovery/dex/` — все 5 исходных DEX.
- `recovery/dexasm/classes/` — 27 892 class listings; 200 591 объявленный метод, 194 350 методов содержат код.
- `recovery/META-INF/` — сведения о подписи и метаданные зависимостей.
- `tools/` — скрипты анализа/извлечения.

## Проверки

- Все 7 565 ZIP entries перечислены.
- Все 5 DEX сохранены и проиндексированы.
- В восстановленном `src/main/res`: 7 125 файловых записей, пропусков в сопоставленных resource table entries — 0.
- 893 XML в восстановленном res проходят XML parser, ошибок — 0.
- Проверены 1 375 ссылок на 854 уникальных Android resources; неразрешённых app-resource ссылок — 0.
- Дубликатов имён в сгенерированных values XML не обнаружено.
- `jarsigner -verify` проверил структуру APK, но сертификат самоподписан и цепочка доверия локальной JVM не установлена.

XML parsing и resource-reference validation не заменяют aapt2/Gradle build. Сборка не объявляется успешной.

## Ограничения

APK не содержит исходные `.java`/`.kt`, Gradle project, R8/ProGuard `mapping.txt` и оригинальную source-структуру ресурсов. При обфускации короткие имена классов утрачены; в DEX есть 27 892 класса и значительная часть имён не восстанавливается по одному APK. Файл `.dexasm` — аналитический DEX code-unit listing, не Java source и не проверенный Smali.

Поэтому нельзя честно заявить, что получен оригинальный buildable Android project. Результат — структурированная база для дальнейшей декомпиляции и reverse engineering.

## Plugin system

Пакеты/классы движка exteraGram/exteraless в APK не найдены. Плагинный runtime, каталог, permissions enforcement и pre-install threat analysis ещё не добавлены. Это отдельный следующий этап, который требует патчить и проверять кодовые точки входа, а не только добавлять UI.
