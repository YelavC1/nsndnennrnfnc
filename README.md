# Opexgram 13.4.6-beta11 — APK reverse-engineering workspace

Единственный источник — пользовательский APK. Неофициальные исходники и фанатские форки не используются как основа.

## Входной APK

- Package: `com.opexgram.messenger`
- Version: `13.4.6-beta11` / versionCode `74219`
- minSdk / targetSdk / compileSdk: `23 / 36 / 36`
- SHA-256: `41ecc6080d263efcf3ec9e8f202280767e4bdc2fec879ff2b5f3dcbde4b23451`
- Размер: `103,896,481 bytes`

## Восстановлено и проверено

- Все **7,565** APK entries извлечены в отдельную реконструкцию.
- 5 DEX: **27,892** class definitions, **245,973** method IDs, **200,591** encoded methods, **140,658** encoded fields.
- Для **194,350** методов с кодом проиндексированы code_item headers; ошибок разбора — 0.
- Все 5 DEX прошли проверки file_size, SHA-1 signature и Adler-32 checksum.
- Все 896 binary XML (895 resource XML + AndroidManifest.xml) декодированы в читаемый XML и проходят XML parser.
- Из resources.arsc проиндексированы 3,952 resource IDs и 7,281 global strings; 1,205 ссылок в XML сопоставлены с именами, 214 оставлены как raw references.
- Сохранены 264 assets и 16 native ELF libraries для arm64-v8a, armeabi-v7a, x86 и x86_64.
- Android `apksigner` успешно проверил подпись: v1=true, v2=true; v3/v3.1/v4 отсутствуют. Обнаружены предупреждения о незакреплённых подписью ресурсах внутри META-INF; полный отчёт находится в Actions artifact.

## Java-like source и decoded APK

GitHub Actions run **50135335355** завершился успешно. Артефакт содержит:
- **13,851 Java-файл** от JADX 1.5.7;
- Apktool 3.0.3 decoded resources, AndroidManifest и smali;
- inventory, версии инструментов, SHA-256, apksigner report;
- подробный JADX log с перечислением проблемных методов.

JADX завершил обработку с кодом **3**: 222 метода/узла не удалось корректно декомпилировать. Остальные Java-файлы сохранены, но это приближённая реконструкция, а не оригинальные исходники и не гарантия компилируемого проекта. Крупные проблемы в логе: Type inference update limit, Types fix/NullPointerException, RegionMaker overflow, UnsupportedOperationException и ошибки обработки exception handlers. Повторный запуск с подробным журналированием подтвердил, что это ограничения восстановления отдельных методов, а не повреждение APK.

**Скачать результат:** [GitHub Actions artifact](https://github.com/YelavC1/nsndnennrnfnc/actions/runs/50135335355/artifacts/17152783438) (около 264 MiB; хранится до 31 декабря 2026 года). SHA-256 ZIP: `710b1cdd7cbc837142987016e7f921da9edb9cdeeef171df0b9d922a40d8f586`.

Локальный исходный пакет раннего этапа: `Opexgram-13.4.6-beta11-decompilation.tar.zst` (203,934,212 bytes; SHA-256 `472ef0c10435f7daf68fbe686500b3fbf7a24f3473283e753a6463c4d5f37d9f`).

Сводка и ограничения: [RECONSTRUCTION.md](RECONSTRUCTION.md).

## Что ещё не сделано

- Оригинальные Java/Kotlin source files, Gradle scripts, dependency declarations и R8/ProGuard mapping не находятся в APK.
- Baseline Gradle build не восстановлен и не запускался.
- Новый APK не собран, не установлен и не проверен на устройстве.
- Plugin UI, runtime, catalog, pre-install scanner, permission enforcement и audit log ещё не интегрированы.

## Плагинная система

Распознаваемая плагинная система по DEX-индексам не обнаружена, но обфускация не позволяет считать это абсолютным доказательством отсутствия. Для следующего этапа нужно разобрать восстановленные исходники, определить минимальные точки интеграции в Telegram runtime и только затем создавать plugin framework. За основу нельзя выдавать точную копию чужого проприетарного кода; переносить нужно совместимые архитектурные идеи и реализации с соблюдением лицензий.


## Existing sandbox analysis

В APK обнаружен существующий изолированный WidgetSandbox, который может стать основой ограниченного JS plugin runtime. Архитектурный разбор и рекомендуемый порядок интеграции: [PLUGIN_SYSTEM_RESEARCH.md](PLUGIN_SYSTEM_RESEARCH.md).
