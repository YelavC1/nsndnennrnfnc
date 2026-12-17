# Opexgram 13.4.6-beta11 — APK-only reconstruction

Источник проекта — только пользовательский APK. Неофициальные исходники и фанатские форки не использовались как основа.

## Входной APK

- Package: com.opexgram.messenger
- Version: 13.4.6-beta11 / versionCode 74219
- minSdk / targetSdk / compileSdk: 23 / 36 / 36
- Android Gradle Plugin metadata: 9.5.2
- SHA-256: 41ecc6080d263efcf3ec9e8f202280767e4bdc2fec879ff2b5f3dcbde4b23451

## Восстановлено

- Читаемый AndroidManifest.xml.
- 7,146 файловых ресурсов с именами и конфигурациями из resources.arsc.
- 895 бинарных XML декодированы в читаемый XML; оригинальные бинарные копии сохранены.
- 264 assets, 16 native libraries для четырёх ABI.
- Все пять оригинальных DEX, resources.arsc, META-INF и дополнительные APK entries.
- Индексы DEX классов/методов/строк, resource index и скрипты воспроизведения проверки.

Полное дерево и исходный APK находятся в отдельном проверенном архиве Opexgram-13.4.6-beta11-reconstructed.tar.zst, переданном в чате. Архив около 211 MiB; распакованное дерево около 417 MiB.

## Проверка

Последний контрольный прогон: 24 проверки пройдены, 0 ошибок. Включены SHA-256 APK, ZIP CRC, совпадение всех 7,565 APK entries, все ресурсы, XML, assets, native libraries и DEX. Отчёт recovery/verification-report.json находится в архиве реконструкции.

DEX inventory: 27,892 класса, 245,973 глобальных method IDs, 200,591 методов из class_data, 194,350 методов с кодом.

## Ограничения

Это APK-only reconstruction, не готовый Android Studio/Gradle source project. APK не содержит оригинальные Java/Kotlin, Gradle scripts, dependency declarations или R8/ProGuard mapping. DEX сохранены и проиндексированы, но здесь ещё не декомпилированы в Java/Smali. Native .so — скомпилированные бинарные файлы. Некоторые сложные styles/attrs/arrays сохранены в resource index, но не пересозданы полностью как исходные values XML. Gradle/aapt2 сборка и установка реконструированного APK не выполнялись.

## Плагины

Распознаваемая система плагинов не обнаружена в class/method index APK; из-за обфускации это не абсолютное доказательство её отсутствия. Движок, каталог, статический анализ перед установкой, enforcement разрешений и аудит действий ещё не интегрированы. UI без рабочего runtime не будет считаться завершённой интеграцией.

См. RECONSTRUCTION.md и reconstruction/reconstruction-summary.json.

## Проверка архива реконструкции

SHA-256 файла Opexgram-13.4.6-beta11-reconstructed.tar.zst (передан отдельно в чате):

`63ac73385fada656fe5823040e663f9dd028e909f9909ede241754b1af044c71`

Дополнительная карта потенциальных точек интеграции: [plugin-integration-candidates.md](reconstruction/plugin-integration-candidates.md). Это только кандидаты по индексам сигнатур, не подтверждённые места патча.
