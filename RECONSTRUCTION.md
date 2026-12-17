# APK-only reconstruction — технический статус

## Идентичность APK

| Параметр | Значение |
|---|---|
| Package | `com.opexgram.messenger` |
| Version / code | `13.4.6-beta11 / 74219` |
| minSdk / targetSdk / compileSdk | `23 / 36 / 36` |
| SHA-256 | `41ecc6080d263efcf3ec9e8f202280767e4bdc2fec879ff2b5f3dcbde4b23451` |
| ZIP entries / uncompressed bytes | `7,565 / 232,338,753` |

## Проверенные результаты восстановления

- Сохранены все 7,565 original APK entries.
- 5 DEX: 27,892 class_defs, 245,973 method IDs, 200,591 encoded methods, 140,658 encoded fields.
- 194,350 methods with code имеют разобранные code_item headers; 0 parse errors.
- Все 5 DEX header checks прошли: declared file size, SHA-1 signature и Adler-32.
- 895 resource binary XML + AndroidManifest.xml = 896 decoded XML; 896/896 успешно разбираются XML parser.
- resources.arsc: 3,952 unique resource IDs, 8,559 resource variants/index entries, 7,281 global strings.
- XML reference mapper сопоставил 1,205 references (1,067 ordinary + 138 attrs); 214 typed references остались unresolved.
- 264 assets, 16 native ELF libraries, 4 ABIs.
- JAR/v1 signature: `jarsigner -verify` reports `jar verified`; signer certificate self-signed, PKIX chain не строится к общедоверенному CA. Android v2/v3 signature отдельным apksigner ещё не проверялась.

Полный локальный пакет передан в чате: `Opexgram-13.4.6-beta11-decompilation.tar.zst`. В нём оригинальный APK, полное дерево APK payload, decoded resources, DEX symbol catalog, method/code-item tables, resource map и scripts.

## DEX и native surface

DEX-индекс содержит 27,892 классов и 200,591 encoded methods. 10,117 class descriptors находятся в коротком обфусцированном default package. Распознаваемые Opexgram классы включают `com.opexgram.core.ChatExportService` и `com.opexgram.core.OpexgramSecrets`; основные Telegram-пакеты сохранены в DEX и перечислены в `classes.csv`.

Native ELF-файлы сохранены и проверены по architecture headers: arm64-v8a (ELF64/AArch64), armeabi-v7a (ELF32/ARM), x86 (ELF32/Intel 80386), x86_64 (ELF64/AMD x86-64).

## Java/Kotlin source decompilation

JADX ещё не запускался. Скрипт `decompiler/download-jadx.sh` был исправлен: прежняя версия экранировала `${VERSION}` внутри shell-строк, из-за чего URL не подставлял номер релиза. Исправленный скрипт использует официальный JADX 1.5.7 и проверяет SHA-256 архива `1755e4242ade71a077438723689f404079592ec7764a3a0572f98fef94ebcbf3`.

Подготовлен GitHub Actions workflow `.github/workflows/android-reverse-engineering.yml`:
- Java 17;
- Android SDK 36 и build-tools 36.0.0;
- Apktool 3.0.3 с проверкой SHA-256;
- JADX 1.5.7 с проверкой SHA-256;
- SHA-256-проверка оригинального APK;
- Apktool decode/smali и JADX Java-like source;
- отчёты и логи в Actions artifact (retention 14 дней).

**Статус workflow: создан в main, не запущен.** Исходный APK (103,896,481 bytes) не находится в репозитории. GitHub connector, доступный в этой сессии, не имеет операции загрузки бинарного Release asset. Поэтому для старта нужно создать Release с тегом `opexgram-apk`, прикрепить исходный файл под именем `Opexgram-13.4.6-beta11.apk` и опубликовать Release. Workflow автоматически стартует по событию `release: published`. Ручной вариант описан в [decompiler/GITHUB_ACTIONS.md](decompiler/GITHUB_ACTIONS.md).

Декомпиляция DEX не восстановит оригинальные комментарии, точные имена после obfuscation или исходные Kotlin-конструкции 1:1.

## Чего в APK нет

- Оригинальных Java/Kotlin source files.
- settings.gradle/build.gradle, Gradle wrapper, original dependency declarations/module structure.
- R8/ProGuard mapping для возврата исходных имён.
- C/C++ source для native .so.
- Original source resources в исходном каталоге проекта.

## Сборка и plugin integration

Gradle/aapt2 baseline build не запускался. Новый APK не создан, не установлен и не проверен на устройстве. Plugin UI, runtime, catalog, static pre-install analysis, permission enforcement и audit log ещё не интегрированы.

Дальнейшие ворота качества:
1. Запустить JADX и проверить decompilation warnings/errors.
2. Восстановить Gradle project и выполнить baseline build без изменений.
3. Установить baseline APK и проверить запуск/ключевые потоки.
4. После этого портировать plugin engine и security permission gates с тестовыми безопасными и подозрительными плагинами.
