# Opexgram APK reconstruction

Исходный источник — только предоставленный пользователем APK Opexgram 13.4.6-beta11.

- Package: `com.opexgram.messenger`
- Version code: `74219`
- Min/target/compile SDK: `23 / 36 / 36`
- SHA-256 исходного APK: `41ecc6080d263efcf3ec9e8f202280767e4bdc2fec879ff2b5f3dcbde4b23451`

## Состояние восстановления

Вне Git-репозитория сформирован полный локальный архив `Opexgram-13.4.6-beta11-reconstruction.tar.zst`. Он включает оригинальный APK, декодированный Manifest и XML-ресурсы, восстановленное дерево Android-resources, все assets и native libraries, 5 оригинальных DEX, 27 892 class-level DEX listings, индексы и скрипты извлечения.

**Это APK-only reconstruction, а не восстановленный оригинальный Android Studio/Gradle project.** APK не содержит исходные Java/Kotlin, Gradle build files или R8/ProGuard mapping. DEX listings — не Java и не проверенный Smali; сборка этого дерева как APK пока не подтверждена.

Фактические счётчики и ограничения находятся в [RECONSTRUCTION.md](RECONSTRUCTION.md) и [reconstruction-summary.json](reconstruction/reconstruction-summary.json).

## Плагины

В исходном APK не обнаружен runtime exteraGram/exteraless. Плагинная система ещё не интегрирована. Следующий этап — восстановить точки входа Opexgram и внедрить движок с реальным enforcement разрешений, анализом перед установкой и журналом действий. UI без рабочего runtime не считается готовой интеграцией.
