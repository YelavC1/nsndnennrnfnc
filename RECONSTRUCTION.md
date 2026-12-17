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

## Сборка и plugin integration

Gradle/aapt2 baseline build не запускался. Новый APK не создан, не установлен и не проверен на устройстве. Plugin UI, runtime, catalog, static pre-install analysis, permission enforcement и audit log ещё не интегрированы.

Необходимо не смешивать три статуса:
1. APK extraction/resource/smali decode — выполнено.
2. Java-like JADX source — частично выполнено (13,851 файлов; 222 проблемных метода/узла).
3. Reconstructed Gradle project, APK rebuild и plugin system — пока не выполнены.

Следующий этап — исследовать восстановленные package boundaries и Gradle/module layout, восстановить минимальный baseline build, изолированно проверить, какие из 222 методов действительно требуют fallback/smali, и лишь затем подключать plugin runtime. Автоматический повтор полного JADX не планируется без новой конкретной гипотезы.
