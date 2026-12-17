# APK-only reconstruction — технический статус

## Идентичность APK

| Параметр | Значение |
|---|---|
| Package | com.opexgram.messenger |
| Version / code | 13.4.6-beta11 / 74219 |
| minSdk / targetSdk / compileSdk | 23 / 36 / 36 |
| Android Gradle Plugin metadata | 9.5.2 |
| SHA-256 | 41ecc6080d263efcf3ec9e8f202280767e4bdc2fec879ff2b5f3dcbde4b23451 |
| ZIP entries / uncompressed bytes | 7,565 / 232,338,753 |

## Восстановленные части

- Оригинальный APK сохранён в архиве reconstruction.
- Декодированный src/main/AndroidManifest.xml.
- 7,146 named file resources из resources.arsc; пропущенных файлов — 0.
- 895 бинарных XML декодированы; оригинальные бинарные XML сохранены.
- 944 XML в reconstructed src/main прошли XML parser.
- 264 assets и 16 native .so для arm64-v8a, armeabi-v7a, x86, x86_64.
- Все пять исходных DEX, resources.arsc, 65 META-INF entries и 67 прочих APK entries.
- DEX/resource indexes и скрипты проверки.

## Итоги контрольного прогона

recovery/verification-report.json в полном архиве:

- 24 проверки пройдены, 0 failed.
- SHA-256 и ZIP CRC исходного APK проверены.
- Все 7,565 APK file entries присутствуют и совпадают по байтам.
- 7,146 mapped resources, missing = 0, binary mismatch = 0.
- 944 XML в reconstructed src/main разобраны, XML errors = 0.
- 895 original binary XML, 264 assets, 16 native libraries и 5 DEX сохранены.
- DEX inventory: 27,892 class_defs, 245,973 method IDs, 200,591 encoded methods, 194,350 methods with code.
- 1,216 references to Android resources resolved; 227 unresolved: 220 framework IDs, 4 app-resource IDs, 3 null/unknown. Сведения в recovery/resource-reference-resolution.json.

Проверки подтверждают корректность извлечения/сопоставления артефактов, но не подтверждают buildability.

## Анализ плагинной системы в APK

По class descriptors и method owner/name не найдено распознаваемых plugin runtime/catalog/security классов или методов. Найдены четыре общие строки с подстрокой plugin, но они не являются свидетельством движка. Явно распознаны только отдельные Opexgram-классы: com.opexgram.core.ChatExportService, com.opexgram.core.OpexgramSecrets, org.telegram.ui.Components.OpexgramStatusDrawable. Смотрите recovery/plugin-runtime-baseline.json.

Из-за обфускации это не доказывает абсолютное отсутствие скрытой реализации. Однако готовый распознаваемый plugin manager/catalog/runtime/permission system в DEX-индексах не обнаружен.

## Чего в APK нет

- Оригинальных Java/Kotlin source files.
- settings.gradle/build.gradle, Gradle wrapper, точных dependency declarations и original module structure.
- R8/ProGuard mapping для возврата исходных имён.
- Исходных C/C++ файлов для .so библиотек.
- Полностью эквивалентных исходных values XML для всех сложных styles/attrs/arrays.

DEX сохранены и индексированы, но пока не декомпилированы в Java или Smali: в доступной среде отсутствуют JADX/apktool/baksmali/smali/Android SDK/aapt2, загрузить их из сети не удалось. Значит получено проверенное именованное дерево APK payload, а не оригинальный исходный Gradle project.

## Сборка и плагинная интеграция

Gradle/aapt2 build не запускался. Пересобранный APK не создан, не установлен и не проверен на устройстве. Плагинный runtime, UI/catalog, static pre-install analysis, permission enforcement и audit log ещё не интегрированы. Следующий инженерный этап: декомпиляция DEX, восстановление build scripts и baseline build; затем порт движка и тестирование разрешений на реальных execution paths.