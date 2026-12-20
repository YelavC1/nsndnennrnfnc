# Перенос плагинной архитектуры ExteraGram в Opexless

Дата фиксации исследования: 17.12.2026.

## 1. Цель и обязательные решения

Цель — не придумать отдельную упрощённую плагинную систему, а перенести функциональную архитектуру ExteraGram с адаптацией к восстановленному клиенту Opexless. Основной источник архитектуры и API-контрактов — открытый репозиторий [exteraSquad/exteraGram](https://github.com/exteraSquad/exteraGram), зафиксированный для этого исследования на commit b4d852f48f2734a0bee1a74a0939be621612262a.

Обязательные решения проекта:

- Название приложения: **opexless**.
- Android application ID: **com.opexless.dev**.
- Внешний каталог, магазин или публичный список репозиториев плагинов не реализовывать в текущем объёме.
- Главный экран плагинов — список **уже установленных** плагинов: карточка, состояние, включение/выключение, настройки, закрепление, передача/открытие файла и удаление.
- Поддерживать обе модели ExteraGram: обычные Python-плагины с расширением .plugin и отдельный формат/движок Elyx для .elyx.
- Оставить существующий Opexgram WidgetSandbox на месте. Он не является заменой ExteraGram Python runtime и не должен выдаваться за совместимый движок.
- Ключ подписи APK сознательно отложен до финального этапа. На текущем этапе использовать существующий CI-подход для тестовых APK.

## 2. Что действительно реализовано в ExteraGram

Исследование сделано по исходникам, а не только по README. Ключевые файлы:

| Подсистема | Основные исходники |
|---|---|
| Реестр и жизненный цикл | PluginsController.kt, Plugin.kt, PluginsConstants.kt |
| Движок Python | PythonPluginsEngine.kt |
| SDK плагинов | plugins-pysdk/src/base_plugin.py, plugin_settings.py, hook_utils.py, client_utils.py |
| Движок Elyx | plugins-pysdk/src/elyxcore/_plugin_engine.py, _plugin.py, _install.py |
| Хуки приложения | plugins/hooks/*, plugins/xposed/PyMethodHook.kt, PyMethodReplacement.kt |
| Список установленных плагинов | plugins/ui/PluginsActivity.kt, plugins/ui/components/PluginCell.kt |
| Настройки отдельного плагина | plugins/ui/PluginSettingsActivity.kt, plugins/models/* |
| Установка и проверка файла | plugins/ui/components/InstallPluginBottomSheet.kt, plugins/analyzer/PluginAnalyzer.kt |
| Ошибки и зависания | plugins/utils/PluginsWatchdog.kt, SafeModeBottomSheet.kt |
| Адаптеры Java/Python | plugins/utils/ClassProxy.java, plugins/xposed/* |

### 2.1. Контроллер и контракт движка

PluginsController — центральный реестр. Он хранит плагины, настройки, зарегистрированные хуки и пункты меню, управляет последовательной очередью задач, инициализацией, остановкой, восстановлением после ошибок и уведомлениями UI.

У контроллера есть абстракция PluginsEngine. Это важная граница: движок отвечает за загрузку, включение/выключение, удаление, путь, настройки и вызовы событий. Реестр не должен быть жёстко привязан к одному формату исполняемого файла.

Модель Plugin хранит ID, название, движок, требуемые версии приложения и SDK, версию плагина, описание, автора, иконку, зависимости/requirements, состояние включения, ошибку и флаг неотвечающего плагина.

### 2.2. Два типа плагинов

**Обычный Python-плагин.** ExteraGram использует Python 3.11, встроенный runtime Chaquopy и SDK-модули. Python engine обнаруживает Python-файлы в приватном каталоге плагинов, создаёт экземпляры класса-наследника BasePlugin, читает метаданные и управляет жизненным циклом.

В исходном SDK метаданные задаются полями вроде __id__, __name__, __description__, __author__, __version__, __icon__, __app_version__, __sdk_version__. Расширение .plugin используется в пользовательском сценарии передачи/установки файла; Python engine также работает с установленным .py-файлом.

**Elyx.** Это отдельный движок для структурированных плагинов: директория или архив с метаданными, картой файлов и основным кодом. В SDK он реализован через elyxcore, в частности _plugin.py, _plugin_engine.py, _install.py. Elyx имеет свой разбор структуры, проверку метаданных, локализацию, требования и зависимости.

Для Opexless оба пути входят в целевую совместимость. Не подменять Elyx простым переименованием ZIP в .plugin.

### 2.3. API и точки расширения

В BasePlugin есть жизненный цикл и события приложения:

- on_plugin_load, on_plugin_unload;
- create_settings;
- on_app_event;
- pre_request_hook, post_request_hook;
- on_update_hook, on_updates_hook;
- on_send_message_hook.

SDK также раскрывает:

- хуки методов до и после вызова, замены методов, фильтры аргументов/результатов;
- хуки методов и конструкторов по одному или всем совпадениям;
- call-site хуки, чтение/запись полей, строковые константы и возвращаемые значения через отдельный partial-hook механизм;
- хуки отправки сообщений, сетевых запросов, ответов, обновлений и контейнеров обновлений;
- пункты меню, файловые/intent hooks, доступ к аккаунтам и собственный logger;
- API настроек и создание собственной страницы параметров плагина.

Именно этот набор является ориентиром функциональной совместимости. Не следует считать простой запуск Python-скрипта завершением переноса.

### 2.4. Экран установленных плагинов

В ExteraGram PluginsActivity строит UI из реестра установленных плагинов. PluginCell содержит иконку, название, описание/метаданные, переключатель состояния и действия карточки. В PluginCellDelegate предусмотрены:

- включение/выключение;
- открытие пользовательских настроек;
- закрепление;
- передача файла;
- открытие файла во внешнем приложении;
- удаление с подтверждением.

Есть поиск, компактное отображение, глобальный переключатель plugin engine и пустое состояние. Для Opexless переносится именно эта модель установленного списка. Кнопку каталога и экраны Plugin Repositories в текущий объём не включать.

### 2.5. Проверка установки, ошибки и восстановление

Перед установкой ExteraGram использует install bottom sheet и отдельный анализатор файла. В UI показывается результат анализа; установка выполняется после подтверждения. Есть поток для неизвестных/недоверенных источников. Отдельно присутствуют watchdog для зависших вызовов, сохранение информации о проблемном плагине, автоматическое отключение плагина или запуск Safe Mode и очистка его хуков при unload/delete.

Это не эквивалент ОС-песочнице: Python-плагины и Xposed-подобные хуки выполняются в привилегированном процессе самого клиента. Пользовательское подтверждение и статический анализ не делают произвольный код безопасным. В Opexless необходимо показывать понятный риск и не называть такой runtime изолированным.

## 3. Сравнение с тем, что уже есть в Opexless

### 3.1. Восстановленная база

Opexless сейчас получен из APK Opexgram 13.4.6-beta11. Доступны:

- AndroidManifest, XML-ресурсы и Smali;
- пять DEX-файлов;
- 13 851 Java-представление от JADX, при этом 222 метода/узла декомпилированы некорректно;
- 16 оригинальных нативных библиотек для четырёх ABI;
- извлечённые assets.

Оригинального Gradle-проекта, оригинальных Java/Kotlin-файлов, R8/ProGuard mapping и исходников C/C++ в APK нет. Smali остаётся источником истины для реального поведения, а Java-представление — инструментом анализа.

### 3.2. WidgetSandbox

В APK уже есть org.telegram.utils.twidget и нативный libtwidget.so. Сервис объявлен как isolated process, общается с приложением через Binder, использует seccomp и файловый брокер с read-only allowlist. JS bundle блокирует прямые сетевые API и использует ограниченный bridge.

Это самостоятельная среда для Telegram widgets. Она не содержит ExteraGram-совместимого Python SDK, Chaquopy, Xposed API, Elyx engine или метода установки хуков в методы приложения. Поиск по извлечённым именам файлов не обнаружил пакетов/артефактов с chaquo, xposed, mvel, dexmaker, lsplant, shadowhook или python.

Вывод: WidgetSandbox сохранить как отдельный ограниченный renderer/runtime. Полноценный ExteraGram-compatible plugin engine реализовать отдельным host-side компонентом, который получает реальные точки интеграции в Telegram-клиент. Не выполнять код хуков внутри WidgetSandbox и не ослаблять его изоляцию ради иллюзии совместимости.

### 3.3. Подтверждённые точки host integration в Opexless

Сопоставлены исходные Smali Opexless и соответствующие upstream-вставки ExteraGram. Три основных host entrypoints совпадают по имени и дескриптору:

| Назначение | Opexless class / method | Подтверждённый Smali-дескриптор |
|---|---|---|
| Request pipeline | org.telegram.tgnet.ConnectionsManager.sendRequestInternal | (TLObject; RequestDelegate; RequestDelegateTimestamp; QuickAckDelegate; WriteToSocketDelegate; int; int; int; boolean; int) -> void |
| Отдельное обновление | org.telegram.messenger.MessagesController.processUpdateArray | (ArrayList; ArrayList; ArrayList; boolean; int) -> boolean |
| Контейнер updates | org.telegram.messenger.MessagesController.processUpdates | (TLRPC.Updates; boolean) -> void |
| Отправка сообщения | org.telegram.messenger.SendMessagesHelper.sendMessage(SendMessageParams) | (SendMessagesHelper.SendMessageParams) -> void |

Это точные имена типов из Smali, не упрощённые Java signatures. В частности, Opexless уже содержит SendMessageParams overload, который использует и ExteraGram.

Upstream ExteraGram вставляет базовые вызовы в host code в следующих местах:

1. Перед сериализацией TLObject в ConnectionsManager.sendRequestInternal вызывается pre-request hook. Возврат null отменяет запрос; completion callback получает null/null на штатной stage queue. Если request изменён, сериализуется уже изменённый объект.
2. Перед выдачей response/error вызывается post-request hook. Callback вызывающей стороны получает преобразованный response/error, а обычная очередь выполнения и освобождение ресурсов сохраняются.
3. В MessagesController.processUpdates вызывается hook для всего TLRPC.Updates; возврат null отменяет обработку контейнера.
4. В цикле MessagesController.processUpdateArray вызывается hook для каждого TLRPC.Update; возврат null пропускает конкретное обновление.
5. В начале SendMessagesHelper.sendMessage(SendMessageParams) вызывается hook отправки. Возврат null отменяет отправку; иначе штатная обработка продолжает работать с изменённым SendMessageParams.

Следствие: базовые hooks запросов, ответов, updates и отправки следует интегрировать непосредственно в указанные host методы по образцу ExteraGram. Для этого не нужно пытаться имитировать каждое событие через Xposed. LSPlant/Xposed-совместимый runtime нужен отдельно для пользовательских произвольных method hooks из SDK.

Дополнительные классы для будущих событий: org.telegram.messenger.NotificationCenter и MessagesStorage. Их не подключать автоматически: сначала определить точные SDK-контракты и соответствующие upstream hook semantics.

Перед внесением Smali-патчей нужно ещё раз проверить полный control flow соответствующего метода, включая try/catch, очередь, account ID, null path, resource ownership и callbacks. Совпадение дескриптора само по себе не доказывает, что вставку можно сделать в произвольной инструкции безопасно.

## 4. Зависимости, необходимые для совместимого движка

В исследованной ревизии ExteraGram зафиксированы следующие компоненты:

| Компонент | Версия в исследованном исходнике | Назначение |
|---|---:|---|
| Chaquopy Gradle plugin | 17.0.2 | Python/JVM interop и встроенный Python |
| Python | 3.11 | Совместимость с SDK bytecode |
| Extera hook-core | 1.0.0 | Java method-hook API |
| LSPlant | 6.4-extera.8 | Нативная установка хуков |
| ShadowHook | 2.0.1 | Native hook support/runtime dependency |
| HiddenApiBypass | 6.1 | Доступ к части Android hidden APIs |
| DexMaker | 2.28.6 | Генерация proxy/subclass bytecode |
| MVEL | 2.5.4.Final | Исполнение Java-side proxy expressions |

Указанные версии — зафиксированный ориентир исходника, а не автоматическое разрешение просто добавить их к текущему APK. В Opexless нет Gradle source tree и нет этих зависимостей внутри исходного APK. Нужно получить проверенные upstream artifacts, сверить ABI/SDK/manifest требования и отдельно проверить совместимость с существующим Telegram runtime. Также нужно проверить лицензию каждого транзитивного компонента.

## 5. План переноса — текущая последовательность

### Шаг 1. Карта двух архитектур — выполнено на уровне исходной разведки

- Зафиксировать WidgetSandbox и его настоящую границу безопасности.
- Сопоставить ExteraGram controller, engine, SDK, hook API, install flow и installed-plugin UI.
- Сверить реальные Opexless host classes и сохранить список кандидатов без преждевременной фиксации hook signatures.

### Шаг 2. Совместимый runtime и формат плагинов

- Спроектировать собственный namespace Opexless, не использовать com.exteragram.messenger как package приложения.
- Восстановить ExteraGram-подобный контракт PluginsController / PluginsEngine и модель Plugin.
- Добавить Python 3.11/Chaquopy runtime и обязательные SDK-модули.
- Реализовать установленные Python .plugin и Elyx .elyx через отдельные engine implementations.
- Совместимость проверять по публичному plugin API, а не по сходству названий классов.

### Шаг 3. Lifecycle, hooks, settings, безопасность

- Перенести lifecycle и serial plugin queue.
- Реализовать hook registry, регистрацию/удаление хуков и очистку всех ресурсов при unload/delete.
- Сначала подключить безопасные app events и per-plugin settings; затем request/update/send-message hooks по одному, после проверки Smali.
- Добавить trust/install confirmation, анализ файла до установки, безопасную обработку зависимостей, watchdog, safe mode и восстановление после crash.
- Не обещать sandboxing для полноценных Python/Xposed-плагинов: это код с правами приложения.

### Шаг 4. UI установленных плагинов — без каталога

- Страница списка установленных плагинов.
- Карточка с иконкой, названием, версией, автором, описанием и состоянием.
- Включение/выключение, настройки, закрепление, поделиться/открыть файл и удалить.
- Поиск, компактный режим, пустое состояние, глобальное включение plugin engine и Safe Mode.
- Не добавлять публичный каталог, каталог репозиториев или каталог-поиск плагинов в этой задаче.

### Шаг 5. Адаптация host hooks под Opexless

- По одному закрепить Smali-дескрипторы для запросов, ответов, обновлений и отправки сообщений.
- Выделить интерфейс plugin hooks и адаптеры к Telegram-классам.
- Сохранить штатную передачу результата/ошибки, multi-account семантику и потоковые ограничения.
- Добавить тестовые плагины на каждую группу API и тесты отключения/удаления hooks.

### Шаг 6. Сборка и тестирование

- Держать исходный APK неизменным и использовать воспроизводимый rebrand/build pipeline.
- Собирать промежуточный APK после каждого завершённого слоя.
- Проверять package ID, подпись, DEX inventory, ABI libraries, assets/resources, manifest и install/launch.
- На устройстве проверять: запуск без плагинов, список, install flow, включение/выключение, settings, hooks, crash/safe mode и удаление.
- Постоянный ключ подписи — только на финальном этапе, как отдельно согласовано.

## 6. Лицензия и атрибуция

Исходники ExteraGram в исследованной ревизии заявляют GPL-3.0-or-later с дополнительными условиями в ADDITIONAL_TERMS.md. Условия распространяются на код в com.exteragram.messenger, каталог plugins-pysdk и изменения, внесённые авторами в другие файлы. Условия отдельно исключают исходники Telegram, от которых форк основан, и сторонний материал.

Дополнительные условия требуют для UI-модификации, использующей covered material, показывать заметное сообщение о том, что работа основана на ExteraGram, со ссылкой на https://github.com/exteraSquad/exteraGram в месте отображения собственного имени/версии/правовых уведомлений (например, About). Copyright/author notices в перенесённых source files необходимо сохранять. Производную версию нельзя представлять как оригинальный exteraGram или как одобренную его авторами; нельзя использовать его имя/логотип как бренд Opexless.

Оригинальный APK Opexgram также основан на Telegram-коде, но исходный полный набор лицензий и обязательств для всех извлечённых компонентов нужно проверить отдельно перед распространением Opexless. Этот документ не является юридическим заключением.

## 7. Что ещё не выполнено

На момент текущего обновления Python runtime и SDK ещё не подключены к основному Opexless APK. Проверяется отдельный Android probe, который не меняет установленный клиент. Method-hook engine не интегрирован с Telegram host methods; Python SDK не подключён к Opexless host API; installed-plugin manager, analyzer UI, watchdog, safe mode и полноценный install/unload flow ещё не портированы. Нельзя считать, что произвольный ExteraGram-плагин уже запускается в Opexless.

## 8. Stage 2 progress — runtime, SDK and plugin formats (2026-12-18)

### 8.1. Pinned upstream SDK snapshot

The full `plugins-pysdk/` subtree from ExteraGram commit `b4d852f48f2734a0bee1a74a0939be621612262a` has been copied without source edits to:

`third_party/exteragram/plugins-pysdk/`

Snapshot details:
- 42 source, test, example and SDK build/signing files.
- 565,299 source bytes.
- SDK version recorded by the pinned source: `1.4.6.5`.
- Includes `base_plugin.py`, `elyxcore`, hook utilities, plugin settings, lifecycle, intent/file helpers, metadata parser, tests and SDK archive builder.
- Original ExteraGram headers are preserved. Attribution and additional terms remain in `licenses/exteragram/` and `THIRD_PARTY_NOTICES.md`.
- Snapshot provenance and exact upstream revision: `third_party/exteragram/UPSTREAM_REVISION.md`.

This is a source snapshot, not yet an adapted Opexless runtime. The Python SDK imports host-side Java APIs under `com.exteragram.messenger.*`; Opexless still needs matching host compatibility classes and controller contracts before SDK plugins can load.

### 8.2. Dependency probe

The standalone Android probe uses the pinned ExteraGram dependency versions:
- Chaquopy 17.0.2 with embedded Python 3.11.
- `com.exteragram.hook:hook-core:1.0.0`.
- `com.bytedance.android:shadowhook:2.0.1`.
- DexMaker 2.28.6.
- MVEL 2.5.4.Final.

Probe run **50216764518** completed the Android Gradle build successfully. Its emulator install/launch step was still running when this note was written. It is not yet a runtime pass until the emulator reports the success marker.

The pinned ShadowHook AAR declares a compile SDK floor of 37, while the available CI SDK package mirror did not expose `platforms;android-37`. The current diagnostic probe therefore compiles against API 36 with the AGP experimental `android.experimental.disableCompileSdkChecks` flag. This is a build-only compatibility diagnostic, not yet an approved production configuration. The main Opexless APK's targetSdk is unchanged.

### 8.3. Format-level validation being added

The next probe revision builds the pinned SDK bytecode archive using Python 3.11 and runs the SDK's own Python unit tests. It then imports `extera_utils.metadata_parser` from the generated archive and parses a real `.plugin` fixture. A companion `.elyx` fixture checks the archive's `refmap.json`, `metainfo.json` and main-module layout.

This verifies SDK packaging and metadata/archive compatibility only. Loading a `.plugin` class or running an `.elyx` plugin still requires the Opexless Java host API, engine lifecycle, hooks and settings bridge.

### 8.4. Compatibility constraints to preserve

- The app identity remains `com.opexless.dev`; plugin-facing API compatibility may retain the upstream `com.exteragram.messenger.*` package namespace as a compatibility surface. This does not change the Android applicationId.
- Upstream ExteraGram's pinned app has minSdk 24; the extracted Opexgram APK has minSdk 23. The probe currently uses 24. Any minSdk uplift in the main app is deferred until the runtime requirements are confirmed and the compatibility cost is documented.
- WidgetSandbox remains separate and isolated. It is not a replacement for Python/Chaquopy plus the ExteraGram hook engine.
- Plugin catalog/repository browsing remains excluded. The intended UI scope is the installed-plugin manager only.


## 9. Stage 2 host compatibility contract (updated 2026-12-18)

This section identifies the Java/Kotlin surface the pinned Python SDK expects from its host. The Android package ID remains `com.opexless.dev`; the `com.exteragram.messenger.*` package is a plugin-facing compatibility namespace only. It must not be used as the installed application's identity or brand.

### 9.1. Host classes imported by the Python SDK

| Host package | Classes / contracts | Required role |
|---|---|---|
| `com.exteragram.messenger.plugins` | `Plugin`, `PluginsController`, `PluginsController.PluginsEngine`, `HookResult`, `PluginValidationResult`, `PluginsConstants` | Plugin identity, installed registry, engine interface, lifecycle and hook result model |
| `com.exteragram.messenger.plugins.hooks` | `PluginsHooks`, `HookFilter`, `HookRecord`, event/partial/Xposed hook records | Typed hook filters, ownership and cleanup |
| `com.exteragram.messenger.plugins.models` | `SettingItem`, `SwitchSetting`, `InputSetting`, `SelectorSetting`, `EditTextSetting`, `HeaderSetting`, `DividerSetting`, `TextSetting`, `CustomSetting` | Settings declared by plugin code and surfaced by the client |
| `com.exteragram.messenger.plugins.xposed` | `PyMethodHook`, `PyMethodReplacement` | Python callback adapters for method hooks and replacements |
| `com.exteragram.messenger.plugins.pip` | `PipController`, `InstallerDelegate` | Per-plugin Python dependency install/removal |
| `com.exteragram.messenger.plugins.ui` | `PluginsActivity`, `PluginSettingsActivity`, `PluginsInfoActivity` | Installed-plugin manager and settings navigation |
| `com.exteragram.messenger.plugins.ui.components` | `InstallPluginBottomSheet.PluginInstallParams`, `PluginCellDelegate`, `PluginFileViewer`, `PluginRequirementsView` | Install, installed-list actions, file and requirements UI |

The SDK also imports AndroidX, Chaquopy, Xposed-compatible, Java platform, and existing Telegram classes. The `org.telegram.*` runtime types must resolve to the original Opexless DEX classes; they must not be reimplemented as competing copies.

### 9.2. PluginsController contract

The upstream engine interface contains these responsibilities:
- File recognition and metadata parsing.
- Engine availability, start, shutdown and dev-server control.
- Enable/disable, install, delete, share and external open.
- Plugin path lookup and per-plugin settings read/write/reset.
- Application lifecycle events.
- Pre-request, post-request, single-update, updates-container and send-message hooks.
- Install confirmation and settings navigation.

The controller owns the installed-plugin registry, plugin queue, hook ownership, menu contributions, pinned IDs, settings invalidation, crash/safe-mode state and cleanup. An Opexless implementation must preserve the observable API signatures and lifecycle semantics while routing UI actions to Opexless screens and Telegram work to the real client classes.

### 9.3. Runtime bootstrap sequence to reproduce

1. Start Chaquopy with the application context and pinned Python 3.11 runtime.
2. Select the stable or beta SDK asset for the current ABI; validate the embedded version marker.
3. Extract the SDK into app-private storage with entry-count, expanded-size, per-file-size and compression-ratio limits. Extract to a temporary directory, validate required modules, then replace the previous SDK directory atomically.
4. Append the SDK and plugin directories to Python `sys.path`.
5. Import `plugin_settings` and initialize its migration against the host preference store.
6. Import `base_plugin.BasePlugin`; only then expose the Python engine as ready.
7. Scan installed plugin files, validate each plugin, load enabled plugins on a serial plugin queue, register settings and hooks, and notify the installed-list UI.
8. On disable/unload/delete, cancel lifecycle tasks and remove every hook, menu contribution, local dependency root and plugin-owned resource before reporting completion.

The current probe validates steps 1–3 partially and verifies that the SDK archive is importable for metadata parsing. It does not yet validate the complete sequence above, nor does it call `BasePlugin` lifecycle methods or install method hooks.

### 9.4. Minimum compatibility acceptance tests

- The real SDK archive imports `base_plugin.BasePlugin` under Chaquopy.
- A `.plugin` sample is parsed by the upstream metadata parser; required fields, versions and requirements are preserved.
- A `.elyx` archive is recognized through its refmap/metainfo and main module; bundled assets, strings and wheels resolve only inside their declared roots.
- A minimal plugin can load, enable, receive app-start, save/read a setting, add/remove an event hook, and unload cleanly.
- A method hook can be installed and removed; request/update/send-message host hooks preserve their native callback semantics.
- A malformed plugin cannot leave partial registration behind; analyzer rejection, timeout/crash and safe-mode recovery do not prevent the client from starting.
- The installed-plugin manager reflects enabled/error/not-responding state and can disable or delete the plugin.

### 9.5. Scope boundary

The Java files currently under `plugin-runtime-spike/app/src/main/java/com/exteragram/...` are test-only class-presence stubs. They are used solely to smoke-test Python SDK imports and are not the Opexless host implementation. Do not copy these stubs into the production APK or describe them as the completed compatibility layer. The production implementation must be ported against Opexless's exact Telegram classes, method descriptors and UI.


## 10. Stage 2 CI result — SDK package validation (2026-12-18)

GitHub Actions run **50218886130** completed successfully. Artifact **17192156971** contains the SDK archives, SHA-256 manifest and test logs:
https://github.com/YelavC1/nsndnennrnfnc/actions/runs/50218886130/artifacts/17192156971

Verified by that run:
- 15 upstream pure unit tests passed (peer credential policy, Elyx wheel management and metadata parser).
- Three `ServerTest` socket lifecycle tests are deliberately excluded from the Linux host run and remain assigned to the Android/ADB probe.
- Python 3.11 build produced stable and beta SDK archives.
- All four ABI-labelled archives for a given channel are byte-identical.
- Stable archive: **333,180 bytes**, SHA-256 `9c84c2eb2c4246922bd9ad64e847445ece62ac27e52cedebb8a97f91b8028f71`.
- Beta archive: **333,181 bytes**, SHA-256 `de6d6312026a38c968ae7775bb50f06fd0f6f02399dec5aabaab4101a2fc9952`.
- Every archive passed ZIP integrity checks and includes `base_plugin.pyc`, `extera_utils/metadata_parser.pyc`, `elyxcore/_plugin.pyc`, `elyxcore/_plugin_engine.pyc` and the embedded `v.txt` channel marker.

The separate Android probe run **50218772210** has completed host SDK packaging and Gradle dependency resolution/build, and reached the emulator install/launch step. That emulator step has not yet returned a verified result. The current probe imports the upstream `base_plugin.BasePlugin` module using test-only host API stubs; even a successful import will validate Python/SDK class loading only, not the production Opexless host API or method-hook behavior.


## 11. Android host reference snapshot (2026-12-18)

A reference-only subset of the ExteraGram Android plugin host was added under
`third_party/exteragram/android-plugin-host/` from the same pinned upstream revision
`b4d852f48f2734a0bee1a74a0939be621612262a`.

- 43 files, approximately 404,784 source bytes.
- Includes the controller, Python engine, plugin model/constants, hook records and filters,
  settings models, Python hook adapters, pip/dependency controller, analyzer, signature/update
  helpers, watchdog and utility classes.
- The public catalog/repository browser is excluded.
- Original ExteraGram copyright/license headers have been kept.

These files are reference sources only. They are not yet adapted to Opexless, not a build-ready
module, and not included in the installed APK. The production host layer must be checked against
the extracted Opexless Telegram DEX types and method descriptors before any of these classes are
compiled into a release/test client. The test-only Java stubs under
`plugin-runtime-spike/app/src/main/java/com/exteragram/` are separate and must never be shipped.


A Git-tree comparison against the exact upstream commit was also performed:
- All 42 SDK source files match their upstream Git blob SHA exactly; the additional local file is the Opexless validation note.
- All 43 imported Android host source files match upstream Git blob SHA exactly; the two additional files are local README/provenance notes.
- No imported source file was altered during snapshotting.


## 12. Stage 2 controller/API map (2026-12-18)

The pinned upstream `PluginsController.kt` exposes the plugin host API that the Python SDK calls. The following method groups must remain behaviorally compatible in the Opexless adapter:

| API group | Upstream controller surface | Opexless adaptation |
|---|---|---|
| Engine lifecycle | `getPluginEngine`, `init`, `shutdown`, `restart`, `runOnPluginsQueue` | Own a serial queue and engine state; integrate with Opexless application lifecycle |
| Plugin registry | `plugins`, `getPluginPath`, `setPluginEnabled`, `deletePlugin`, `loadPluginFromFile` | Store installed plugin files/state under app-private storage; no external catalog |
| Settings | `loadPluginSettings`, `getPluginSetting`, `setPluginSetting`, `clearPluginSettings`, `getAllPluginSettings` | Per-plugin persistent namespace; keep SDK setting schema and on-change callbacks |
| Event hooks | `addEventHook`, `removeEventHook`, `removeHooksByPluginId`, `executeOnAppEvent` | Retain subscription ownership by plugin ID and clear on disable/unload |
| Xposed/method hooks | `addXposedHook(s)`, `removeXposedHook`, `hasXposedHook`, `addPartialHook`, `removePartialHook` | Delegate to exteraHook/LSPlant; do not treat UI events as a substitute |
| Telegram pipeline | `executePreRequestHook`, `executePostRequestHook`, `executeUpdateHook`, `executeUpdatesHook`, `executeSendMessageHook` | Adapt to the exact Opexless Smali methods and preserve callback/null semantics |
| Menu integration | `addMenuItem`, `removeMenuItem`, `removeMenuItemsByPluginId`, `getMenuItemsForLocation` | Map menu locations/actions to the existing Opexless Telegram UI |
| Pinning/UI state | `isPluginPinned`, `setPluginPinned`, `notifyPluginsChanged` | Back the installed-plugin list, pin state and live refresh |

The upstream nested `PluginsEngine` interface is also the boundary used by the controller. It provides file recognition/metadata parsing, engine availability/init/shutdown, enable/delete/path lookup, share/open, settings operations, app events, Telegram request/update/send hooks, install confirmation, plugin loading from a file and settings navigation.

The production adapter must preserve the plugin-visible JVM method names and argument/result types wherever SDK code invokes these methods. It may translate implementation details behind those methods to Opexless-specific storage, preferences, fragments and Telegram classes. Replacing these APIs with a differently named internal facade without an ABI-compatible bridge would break existing plugins.


## 13. Python SDK's non-plugin host imports (Stage 2 detail)

Importing `base_plugin.BasePlugin` loads several helper modules immediately. A probe which only finds `BasePlugin` in the archive is insufficient. The pinned SDK imports or references these additional host surfaces:

| SDK module | Host imports | Porting requirement |
|---|---|---|
| `android_utils.py` | `org.telegram.messenger.AndroidUtilities`, `com.exteragram.messenger.utils.AppUtils`, `com.exteragram.messenger.plugins.utils.ClassProxy`, Android View / Java reflection | Reuse Telegram Android utility classes where descriptors match; implement the ExteraGram utility bridge in Opexless |
| `file_utils.py` | `org.telegram.messenger.FileLoader`, `MessageObject`, `AndroidUtilities`; `org.telegram.ui.Cells.ChatMessageCell`; `MediaActionDrawable`; `Theme`, `BaseFragment`; `PluginsController` | Adapt file/share helpers and verify every Telegram type exists in the source DEX |
| `intents.py` | Android `Intent` / `Uri`; `com.exteragram.messenger.utils.IntentsController` | Add an Opexless Intent bridge while keeping SDK-visible signatures |
| `log_utils.py` | Android `Log`; Java reflection; `com.exteragram.messenger.ExteraConfig` | Map plugin logging and developer-mode flags to Opexless settings |
| `extera_utils/classes.py` | `com.exteragram.messenger.plugins.utils.ClassProxy`; `org.telegram.messenger.Utilities`; Chaquopy Python peer internals | Port the Java proxy support and validate its behavior with the exact installed Chaquopy version |
| `client_utils.py` | Telegram `UserConfig`, `MessagesController`, `MessageObject`, account and network objects | Bind to Opexless multi-account/client objects; do not mock these in production |
| `elyxcore/_plugin.py` / `_plugin_engine.py` | plugin controller, PipController, settings models, plugin UI delegates, Xposed and MVEL | Port engine contracts and UI delegates; catalog UI remains excluded |

The `org.telegram.*` classes are expected to be reused from the Opexless DEX only after the relevant class names and JVM descriptors have been checked. The `com.exteragram.messenger.*` helpers are not part of Opexless today and require real adapters or implementations.

The current Android probe's `com.exteragram.*` classes are intentionally test-only. They can prove that Chaquopy can import the SDK against a supplied API surface; they do not prove that the production Opexless bridges are complete. Before the main APK can claim ExteraGram plugin compatibility, the next acceptance test must execute a minimal plugin using the production host classes, not the probe stubs.


## 14. Android runtime probe pass and Opexless bootstrap skeleton (2026-12-18)

### 14.1. Confirmed Android probe result

GitHub Actions run [50287227984](https://github.com/YelavC1/nsndnennrnfnc/actions/runs/50287227984) completed with **success**. The emulator installed and launched the disposable probe APK, and Logcat emitted `RESULT=PASS`.

Observed on the emulator:
- Chaquopy started Python `3.11.17`.
- SDK archive `1.4.6.5` was extracted into the app-private `chaquopy/plugins-sdk` directory by the probe's bounded, path-checked extractor, including staging and atomic activation.
- The pinned `extera_utils.metadata_parser` and `base_plugin.BasePlugin` imported successfully.
- The upstream parser read the `.plugin` fixture and preserved ID, display name, author, version, requirements and app-version constraint.
- The `.elyx` fixture passed ZIP integrity and refmap/metainfo/main-entry validation.
- Xposed API, DexMaker and MVEL classes were present in the disposable APK.

Artifact [17223295965](https://github.com/YelavC1/nsndnennrnfnc/actions/runs/50287227984/artifacts/17223295965) contains the APK, checksums and emulator logs.

**Do not overstate this result:** this probe explicitly populated only the SDK import-guard state with immutable Opexgram build `74219`. It did not call upstream `_sdk_version.__start__()`, execute plugin lifecycle callbacks, install method hooks, initialize `plugin_settings` against production preferences, or start the production Elyx engine. The real `__start__()` performs those host integrations and must be exercised after the actual host compatibility layer exists. The Elyx fixture was validated structurally only.

### 14.2. Opexless source skeleton

A new source-only module has been added under `plugin-runtime/src/main/java/com/opexless/plugins/runtime/`:
- `PythonPluginsEngine` — stateful Chaquopy/SDK bootstrap, SDK start gate, BasePlugin import, settings initialization and `.plugin` metadata validation.
- `SdkArchiveInstaller` — ABI selection, SDK version verification, bounded ZIP extraction, required-module checks, staging and atomic activation.
- `PluginHostBootstrap` — explicit seam for the real Opexless controller, Telegram classes, hook adapters and legacy preferences.
- `PluginMetadata` and `PluginRuntimeState` — normalized SDK metadata and lifecycle state.

The disposable probe's Gradle source set now includes this directory so the production skeleton is compiled against the same Android/Chaquopy dependency stack. This compile-and-emulator pass completed successfully on run [50288429021](https://github.com/YelavC1/nsndnennrnfnc/actions/runs/50288429021): `BUILD SUCCESSFUL`, APK install/launch succeeded and the existing Python SDK probe still emitted `RESULT=PASS`. Artifact [17222247680](https://github.com/YelavC1/nsndnennrnfnc/actions/runs/50288429021/artifacts/17222247680) contains that compiled disposable APK and logs.

The module is not yet merged into the primary APK. The current Apktool-only rebrand pipeline does not compile Java sources or merge a new DEX, so no attempt has been made to force these classes into the immutable original APK.

### 14.3. Remaining work before production readiness

1. **Completed:** the emulator probe now calls the production `SdkArchiveInstaller`. Run [50289001308](https://github.com/YelavC1/nsndnennrnfnc/actions/runs/50289001308) verified ABI selection (`x86_64`), SDK version `1.4.6.5`, bounded extraction, required-module checks, staging and activation on Android. Artifact [17221569038](https://github.com/YelavC1/nsndnennrnfnc/actions/runs/50289001308/artifacts/17221569038), SHA-256 `e7dd03e00745031a06985662b48e7f00810fb57d98864df507cc282cd7b20906`.
2. Implement the real `PluginHostBootstrap` and ABI-compatible `com.exteragram.messenger.*` bridge backed by the existing Opexless Telegram DEX types. Do not copy probe stubs.
3. Run the real SDK `_sdk_version.__start__()` with the production host API; confirm Xposed hook registration and Elyx engine setup on build `74219`.
4. Add a minimal real Python plugin load/enable/disable/unload cycle and settings persistence test. Add actual Elyx load/enable/unload tests separately from the archive-shape check.
5. **Completed:** a fail-closed host bootstrap test now exercises `PythonPluginsEngine` with an intentionally incomplete `PluginHostBootstrap.HostReport`. Run [50289824276](https://github.com/YelavC1/nsndnennrnfnc/actions/runs/50289824276) emitted both `HOST_GATE=PASS` and `RESULT=PASS`: the engine rejects the incomplete host before invoking SDK startup, skips `onSdkReady`, invokes cleanup, and transitions `FAILED` → `STOPPED`. Artifact [17222554991](https://github.com/YelavC1/nsndnennrnfnc/actions/runs/50289824276/artifacts/17222554991), SHA-256 `05c0fe3b93ba160b8a3aead01d016fd7115c501fe5ea9a8deea6ece6f44666e1`.
6. Establish a reproducible DEX merge or source-rebuild path before integrating the new classes into the primary `com.opexless.dev` APK. Keep the original APK and its DEX inventory immutable until that path is independently validated.

The currently compiled skeleton is a bootstrap boundary, not a finished plugin manager or a claim of full ExteraGram compatibility.


## 15. Canonical release roadmap (2026-12-20)

The end-to-end implementation and release sequence is now maintained in [PLUGIN_RUNTIME_ROADMAP.md](./PLUGIN_RUNTIME_ROADMAP.md). Use that file as the source of truth for milestone status, acceptance criteria, release gates and completion estimates. This document remains the detailed upstream/host porting reference; older status text above is historical and must not override the canonical roadmap.
