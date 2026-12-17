# Opexgram 13.4.6-beta11 — APK reverse-engineering workspace

Единственный источник — пользовательский APK. Неофициальные исходники и фанатские форки не используются как основа.

## Входной APK

- Package: `com.opexgram.messenger`
- Version: `13.4.6-beta11` / versionCode `74219`
- minSdk / targetSdk / compileSdk: `23 / 36 / 36`
- SHA-256: `41ecc6080d263efcf3ec9e8f202280767e4bdc2fec879ff2b5f3dcbde4b23451`

## Восстановлено и проверено

- Все **7,565** APK entries извлечены в отдельную реконструкцию.
- 5 DEX: **27,892** class definitions, **245,973** method IDs, **200,591** encoded methods, **140,658** encoded fields.
- Для **194,350** методов с кодом проиндексированы code_item headers; ошибок разбора — 0.
- Все 5 DEX прошли проверки file_size, SHA-1 signature и Adler-32 checksum.
- Все 896 binary XML (895 resource XML + AndroidManifest.xml) декодированы в читаемый XML и проходят XML parser.
- Из resources.arsc проиндексированы 3,952 resource IDs и 7,281 global strings; 1,205 ссылок в XML сопоставлены с именами, 214 оставлены как raw references.
- Сохранены 264 assets и 16 native ELF libraries для arm64-v8a, armeabi-v7a, x86 и x86_64.
- APK JAR/v1 signature проверена jarsigner; сертификат самоподписан и не привязан к общедоверенному CA.

## Полный локальный пакет восстановления

В чате передан архив `Opexgram-13.4.6-beta11-decompilation.tar.zst` (203,934,212 bytes; SHA-256 `472ef0c10435f7daf68fbe686500b3fbf7a24f3473283e753a6463c4d5f37d9f`) с оригинальным APK, всеми извлечёнными файлами, декодированными XML, таблицами классов/методов/полей, индексом code items, ресурсной картой и инструментами воспроизведения.

Сводка и ограничения: [RECONSTRUCTION.md](RECONSTRUCTION.md).

## Java/Kotlin decompilation status

**JADX ещё не запускался.** Скрипт загрузки JADX был исправлен: ранее в нём переменные версии экранировались и формировали неверный URL. Исправленная версия использует официальный JADX 1.5.7 и проверяет SHA-256 ZIP перед распаковкой.

В репозитории подготовлен GitHub Actions workflow `.github/workflows/android-reverse-engineering.yml`. Он ставит Java 17, Android SDK 36, Apktool 3.0.3 и JADX 1.5.7, проверяет SHA-256 входного APK, создаёт apktool/smali и JADX/Java output и публикует логи как Actions artifact.

**Workflow ещё не запускался:** оригинальный APK размером 103,896,481 bytes не хранится в Git-репозитории, а подключённый GitHub-инструмент не предоставляет загрузку бинарных Release assets. Для запуска нужно создать Release с тегом `opexgram-apk`, прикрепить оригинальный `Opexgram-13.4.6-beta11.apk` и опубликовать Release. После публикации workflow стартует автоматически. Точная инструкция: [decompiler/GITHUB_ACTIONS.md](decompiler/GITHUB_ACTIONS.md).

Decompilation output будет приближённым Java-кодом. Точные исходные имена, комментарии, Gradle scripts и R8/ProGuard mapping не находятся в APK.

## Плагинная система

Распознаваемая плагинная система по DEX-индексам не обнаружена, но обфускация не позволяет считать это абсолютным доказательством отсутствия. Движок, каталог, статический анализ перед установкой, enforcement разрешений и аудит действий пока не интегрированы.

Следующий проверяемый этап: завершить JADX/apktool декомпиляцию, разобрать отчёт ошибок, восстановить baseline Gradle build и только затем интегрировать runtime/permission gates.
