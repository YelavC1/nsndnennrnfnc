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

На момент фиксации этого документа код полноценного Python runtime, SDK, method-hook engine, analyzer и installed-plugin manager в Opexless ещё не интегрирован. Не создавался плагин-совместимый APK. Не утверждалось, что любой ExteraGram-плагин запускается без адаптации. Следующий реальный этап после карты — проверить доступность/совместимость зависимостей и сделать минимальный runtime bootstrap, который можно собрать и протестировать отдельно.
