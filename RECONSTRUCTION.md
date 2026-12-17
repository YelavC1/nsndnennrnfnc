# APK-only reconstruction — технический статус

## Идентичность APK

| Параметр | Значение |
|---|---|
| Package | `com.opexgram.messenger` |
| Version / code | `13.4.6-beta11 / 74219` |
| minSdk / targetSdk / compileSdk | `23 / 36 / 36` |
| SHA-256 | `41ecc6080d263efcf3ec9e8f202280767e4bdc2fec879ff2b5f3dcbde4b23451` |
| APK size | `103,896,481 bytes` |
| ZIP entries / uncompressed bytes | `7,565 / 232,338,753` |

## Проверенные результаты исходного анализа

- Сохранены все 7,565 original APK entries.
- 5 DEX: 27,892 class_defs, 245,973 method IDs, 200,591 encoded methods, 140,658 encoded fields.
- 194,350 methods with code имеют разобранные code_item headers; 0 parse errors.
- Все 5 DEX header checks прошли: declared file size, SHA-1 signature и Adler-32.
- 895 resource binary XML + AndroidManifest.xml = 896 decoded XML; 896/896 успешно разбираются XML parser.
- resources.arsc: 3,952 unique resource IDs, 8,559 resource variants/index entries, 7,281 global strings.
- XML reference mapper сопоставил 1,205 references (1,067 ordinary + 138 attrs); 214 typed references остались unresolved.
- 264 assets, 16 native ELF libraries, 4 ABIs.

## Подпись оригинального APK

Android `apksigner verify --verbose --print-certs` успешно завершился:
- v1 (JAR signing): true;
- v2: true;
- v3/v3.1/v4: false (эти схемы не присутствуют);
- один RSA signer, ключ 4096 бит.

В отчёте `apksigner.txt` присутствуют предупреждения, что некоторые META-INF entries не защищены APK signing. Это не отменяет успешную проверку целостности активных signature schemes, но эти предупреждения сохранены в артефакте.

## Java/Kotlin-like decompilation

JADX 1.5.7 был запущен через GitHub Actions на всех пяти DEX.

**Фактический результат:**
- 13,851 Java-файл создано;
- JADX exit code: 3;
- 222 методов/узлов отмечены JADX как failed decompilation nodes;
- подробный лог перечисляет затронутые классы и методы;
- частичные Java sources сохранены вместе с исходным APK decode/smali.

Главные классы ошибок:
- type inference упирается в лимит обновлений типов;
- Types fix с JadxRuntimeException / NullPointerException;
- JadxOverflowException в RegionMakerVisitor (глубина/число регионов);
- UnsupportedOperationException в отдельных visitor passes;
- ошибки обработки exception handlers и генерации кода.

Среди затронутых методов есть крупные Telegram runtime/UI методы, включая методы `MessagesStorage`, `MessagesController`, `SendMessagesHelper`, `LaunchActivity`, `ChatMessageCell` и другие. Поэтому Java output полезен как исследовательская база, но нельзя считать его полным или гарантированно компилируемым исходным деревом.

## GitHub Actions pipeline и artifact

Workflow: `.github/workflows/android-reverse-engineering.yml`.

Run **50135335355** — финальный диагностический запуск, заключение GitHub Actions: **success**. Внутренний JADX exit code 3 сохранён как warning при наличии Java output и подробного error report.

Инструменты:
- Temurin OpenJDK 17.0.21;
- Android SDK 36 / build-tools 36.0.0;
- Apktool 3.0.3 (архив проверен SHA-256);
- JADX 1.5.7 (архив проверен SHA-256).

Входной asset в Release назывался `base.apk`; workflow автоматически выбрал единственный APK, нормализовал имя и проверил содержимое:
- SHA-256: `41ecc6080d263efcf3ec9e8f202280767e4bdc2fec879ff2b5f3dcbde4b23451`;
- размер: `103896481` bytes.

Полный результат: [скачать GitHub Actions artifact](https://github.com/YelavC1/nsndnennrnfnc/actions/runs/50135335355/artifacts/17152783438). Архив — около 264 MiB, SHA-256 `710b1cdd7cbc837142987016e7f921da9edb9cdeeef171df0b9d922a40d8f586`, срок хранения до 2026-12-31. В ZIP 56,958 файлов и 974,585,773 bytes несжатого содержимого.

## Чего в APK нет

- Оригинальных Java/Kotlin source files.
- settings.gradle/build.gradle, Gradle wrapper, original dependency declarations/module structure.
- R8/ProGuard mapping для возврата исходных имён.
- C/C++ source для native .so.
- Original source resources в исходном каталоге проекта.

Декомпиляция DEX не восстановит оригинальные комментарии, точные имена после obfuscation или исходные Kotlin-конструкции 1:1.

## Apktool no-op round-trip (2026-12-17)

GitHub Actions workflow: `.github/workflows/android-roundtrip-validation.yml`.

Run **50143764590** — completed successfully. Artifact **17158796924**: [download round-trip artifact](https://github.com/YelavC1/nsndnennrnfnc/actions/runs/50143764590/artifacts/17158796924), retained until **2026-12-24**. The ZIP includes the rebuilt APK, signature verification output, Apktool logs and strict comparison report. Artifact SHA-256: `3bc8f7b00d6de4b7b13b449bf521a594bd62e5c406ccdccebfa9debc38e01c40`.

- Apktool 3.0.3 successfully decoded and rebuilt the original APK without intentional source edits.
- The rebuilt APK was zipaligned and signed with a disposable CI-only key. `apksigner verify` passed.
- `aapt dump badging` confirms package `com.opexgram.messenger`, versionCode `74219`, versionName `13.4.6-beta11`.
- All five DEX paths (`classes.dex` through `classes5.dex`) are present. Reassembly changes DEX bytes: total DEX size is 37,579,316 bytes originally and 45,305,904 bytes in the repack (about +20.56%). Thus the DEX inventory is preserved, not the original DEX byte streams.
- All 16 native libraries were compared using SHA-256 against the decoded original APK: paths and hashes match exactly.
- All 264 assets were compared by path and SHA-256: exact match.
- Resource entries: 7,146 in both APKs. ZIP entry count: 7,565 in both APKs.
- The new signature is not the original developer certificate. Because the package ID is unchanged, do not install this test APK over the production copy; Android will reject the signature mismatch. No device launch test has been performed.

## Временное изменение package ID

The APK uses `com.opexgram.messenger`. A separate identity such as `com.opexgram.messenger.dev` can be used for a parallel test install, provided all app-specific identifiers are changed consistently. The decoded APK contains the old ID in manifest permissions, six provider authorities, task affinities, contacts MIME types, account/sync XML and Smali constants, including `ApplicationLoaderImpl.onGetApplicationId()`. A manifest-only rename is insufficient. The string was not found in the 16 native `.so` libraries.

The implementation classes stay under `org.telegram.*`; they do not need to be renamed. Google Maps, Firebase/FCM and Play Billing may be affected by app-ID/signing-certificate restrictions. The `.dev` variant is not yet built or device-tested.

## Сборка и plugin integration

- APK decode/resource/smali extraction — выполнено.
- JADX Java-like source — частично выполнено (13,851 файлов; 222 проблемных метода/узла).
- Apktool no-op round-trip — выполнен и проверен.
- Reconstructed Gradle project — не восстановлен.
- Package-renamed installable test variant — ещё не создан.
- Plugin UI/runtime/catalog, static pre-install analysis, permission enforcement and audit log — ещё не интегрированы.

Следующий шаг — собрать отдельный `.dev` APK, проверить установку рядом с оригиналом и запуск на устройстве. После этого продолжить картирование WidgetSandbox и интеграцию per-plugin manifest/permission broker. Автоматический повтор полного JADX не планируется без новой конкретной гипотезы.


## Permanent rebrand: opexless (2026-12-17)

The repository and installable app identity are now:

- Project / Android launcher label: `opexless`.
- Permanent Android application ID: `com.opexless.dev`.
- Output filename: `opexless.apk`.
- Source version retained: `13.4.6-beta11`, versionCode `74219`.
- Launcher artwork: the user-supplied icon, resized (without redesign) into five density resources: 48, 72, 96, 144 and 192 px.

GitHub Actions build run **50152512842** completed successfully. Artifact **17161758355**: [download APK and build reports](https://github.com/YelavC1/nsndnennrnfnc/actions/runs/50152512842/artifacts/17161758355), retained until **2026-12-24**.

Verified output:
- APK size: **106,162,704 bytes**.
- APK SHA-256: `252f59530b91da06b84d2b814d60a8f4423be1fc25f80d60dca99b315a785099`.
- Package: `com.opexless.dev`.
- Launcher label: `opexless`.
- Version / code: `13.4.6-beta11 / 74219`.
- Five DEX files present.
- All 16 native library SHA-256 hashes match the source APK.
- All five branded launcher icon density assets are present.
- The package-rebrand scanner processed 29,269 text files, replaced 32 old package-ID occurrences, and found zero residual occurrences in the scanned text files.
- APK signature verification passed (v1, v2 and v3).

The build uses a temporary CI signing key. The permanent package ID does not change, but a future build signed with a different temporary key cannot update this installed copy in place; uninstall the test build before installing a subsequent CI build. The new APK has not yet been installed or launch-tested on a physical phone.
