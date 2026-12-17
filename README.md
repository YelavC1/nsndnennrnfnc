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

**JADX ещё не запускался:** текущая среда не содержит JADX/apktool/aapt2 и не может скачать бинарные релизы из-за отсутствия сетевого доступа. DEX не выдаются за Java-исходники. В `decompiler/` добавлен скрипт, который на машине с сетью скачивает официальный JADX 1.5.7, проверяет SHA-256 архива и запускает декомпиляцию всех DEX.

Decompilation output будет приближённым Java-кодом. Точные исходные имена, комментарии, Gradle scripts и R8/ProGuard mapping не находятся в APK.

## Плагинная система

Распознаваемая плагинная система по DEX-индексам не обнаружена, но обфускация не позволяет считать это абсолютным доказательством отсутствия. Движок, каталог, статический анализ перед установкой, enforcement разрешений и аудит действий пока не интегрированы.

Следующий проверяемый этап: выполнить JADX, разобрать отчёт ошибок, восстановить baseline Gradle build и только затем интегрировать runtime/permission gates.
