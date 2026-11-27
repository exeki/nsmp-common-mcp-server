# nsmp-common-mcp

Удалённый MCP-сервер на Kotlin/JVM для `basic_api_connector:1.9.6`.
HTTP обслуживает **Ktor CIO 3.5.2**, MCP — **официальный Kotlin MCP SDK 0.16.0**.
Транспорт: **Streamable HTTP**, единый endpoint `/mcp` (POST, GET/SSE, DELETE).
Stdio не используется. Kotlin 2.4.21, JDK 21.

## Сборка

```powershell
.\gradlew.bat test installDist
```

Gradle использует JDK toolchain 21. Для получения connector из GitHub Packages
нужны `GITHUB_USERNAME` и `GITHUB_TOKEN` с доступом к пакету, если его нет в кеше.
Дистрибутив: `build/install/nsmp-common-mcp-server`, архив: `./gradlew distZip`.

## Запуск на сервере

Конфигурационный файл connector должен находиться на машине сервера.
Для тестовой инсталляции `EXEKI1` используется существующий
`%USERPROFILE%\.nsmp_sdk\conf\connector_params.json`. Ключ не копируется в проект.

Настройки приложения находятся в `src/main/resources/application.conf` (HOCON). Ktor загружает их через `EngineMain`. В файле настроены адрес и порт сервера, MCP-сессии и тестовая инсталляция `EXEKI1`; секреты берутся из окружения.

Пример запуска на Windows-сервере:

```powershell
$env:MCP_AUTH_TOKEN = '<случайный-секрет-минимум-32-символа>'
$env:MCP_PORT = '8080'
.\build\install\nsmp-common-mcp-server\bin\nsmp-common-mcp-server.bat
```

На Linux запускайте `bin/nsmp-common-mcp-server` с теми же переменными окружения.
Для другого расположения файла задайте абсолютный `NSMP_CONFIG_PATH`.

Сервер слушает `0.0.0.0:8080`. Агенты с машин разработчиков подключаются напрямую к `http://mcp.example.org:8080/mcp`. При необходимости публикации через HTTPS можно использовать пример `deploy/nginx.conf.example`.

### Dev-конфигурация

`src/main/resources/application-dev.conf` наследует `application.conf` и задаёт dev-настройки:
инсталляцию `EXEKI1` и время жизни неактивной сессии 60 минут. Остальные настройки,
включая порт 8080, наследуются. Переменные окружения продолжают работать.

```powershell
$env:MCP_AUTH_TOKEN = '<случайный-секрет-минимум-32-символа>'
.\gradlew.bat runDev
```

Для запуска из IDE укажите main class `ru.kazantsev.nsmp.common_mcp_server.Application`
и program arguments `-config=src/main/resources/application-dev.conf`.
Рабочий каталог — корень проекта; `MCP_AUTH_TOKEN` задаётся в окружении запуска.

Обычная задача `run` использует основной `application.conf`.

### Внешняя конфигурация

Для изменения настроек без пересборки передайте полный конфигурационный файл:

```powershell
.\build\install\nsmp-common-mcp-server\bin\nsmp-common-mcp-server.bat -config=C:/config/application.conf
```

Через Gradle:

```powershell
.\gradlew.bat run --args="-config=C:/config/application.conf"
```

Можно скопировать штатный `application.conf` и изменить нужные значения либо включить его
внешним файлом с переопределениями:

```hocon
include classpath("application.conf")
ktor.deployment.port = 9090
mcp.maxSessions = 100
nsmp.installationId = "EXEKI1"
```

В штатном файле `${?ENV}` означает необязательное переопределение из окружения,
а `${MCP_AUTH_TOKEN}` требует передать токен. Токен и ключ NSMP в репозиторий не записываются.

### Параметры HTTP

| Переменная | Значение |
| --- | --- |
| `MCP_AUTH_TOKEN` | Обязательный общий Bearer-токен, минимум 32 символа без пробелов |
| `MCP_BIND_HOST` | `0.0.0.0` по умолчанию |
| `MCP_PORT` | `8080` по умолчанию |
| `MCP_SESSION_IDLE_MINUTES` | Время жизни неактивной сессии; по умолчанию 30 минут |
| `MCP_MAX_SESSIONS` | Лимит одновременных сессий; по умолчанию 1000 |

Авторизация обязательна для всех MCP-запросов, включая OPTIONS. Сервер предназначен для прямых HTTP-подключений агентов; CORS не используется. Ограничения по заголовкам Host и Origin отключены. SDK ведёт жизненный цикл сессий.

Все клиенты с этим токеном получают полный доступ к инструментам одной настроенной
инсталляции. Это общий токен доступа, без OAuth discovery и разделения прав по пользователям.
Для подключения нужен клиент с поддержкой Streamable HTTP и пользовательского Authorization header.

### Настройка доступа к NSMP

| Переменная | Значение |
| --- | --- |
| `NSMP_INSTALLATION_ID` | Переопределение `nsmp.installationId`; в application.conf указана `EXEKI1` |
| `NSMP_CONFIG_PATH` | Путь к файлу connector; по умолчанию используется путь из `ConnectorParams` |
| `NSMP_HOST` | Альтернатива файлу: хост NSMP без схемы и пути |
| `NSMP_ACCESS_KEY` | Обязателен при `NSMP_HOST` |
| `NSMP_SCHEME` | `https` по умолчанию, либо `http` |
| `NSMP_IGNORE_SSL` | `false` по умолчанию; `true` отключает проверку TLS к NSMP |

Поля в `application.conf` поддерживают переопределения из окружения. При наличии `nsmp.host` (или `NSMP_HOST`) используются прямые настройки подключения, иначе — запись из файла connector.
Пример структуры конфигурации:

```json
{
  "installations": [
    {"id":"EXEKI1","scheme":"https","host":"nsmp.example.org","accessKey":"<access-key>","ignoreSSL":false}
  ]
}
```

Конфигурация читается при запуске. Каждая MCP-сессия получает собственный connector,
который создаётся при первом вызове и закрывается при завершении сессии.
Сессии хранятся в памяти процесса: при перезапуске клиентам нужно инициализироваться
заново; для нескольких реплик нужна маршрутизация сессии на одну реплику.

## Подключение удалённого клиента

Укажите в клиенте:

- транспорт: `Streamable HTTP`;
- URL: `http://mcp.example.org:8080/mcp`;
- заголовок: `Authorization: Bearer <MCP_AUTH_TOKEN>`.

Ключ NSMP клиенту не нужен. Инициализацию и дальнейшие `Mcp-Session-Id` /
`Mcp-Protocol-Version` заголовки обрабатывает MCP-клиент.

## Инструменты

Зарегистрированы 43 публичные операции/перегрузки `Connector`, включая `getHost`.
`setObjectMapper` остаётся внутренней Java-настройкой сериализации.
Имена и параметры зафиксированы в `src/main/resources/connector-methods.json`;
тест сравнивает покрытие с реальным классом зависимости.
При обновлении connector обновляйте каталог.

Методы без перегрузок сохраняют имя. Перегруженные используют суффикс Java-типов:
`get__String`, `get__String_List`, `exec__String_Long`,
`addFile__String_byteArray_String`, `metainfo__noArgs`.
`tools/list` возвращает точные имена, описания и схемы.

Пример `tools/call` после инициализации:

```json
{"jsonrpc":"2.0","id":2,"method":"tools/call","params":{"name":"find__String_Map_List_Long_Long","arguments":{"metaClassCode":"serviceCall","searchAttrs":{"title":"Пример"},"returnAttrs":["UUID","title"],"offset":0,"limit":10}}}
```

Все параметры выбранной перегрузки обязательны. Числовые параметры допускают `null`,
например `readTimeout: null` для стандартного таймаута connector.

| Java-параметр | Представление в JSON |
| --- | --- |
| `File`, `List<File>` | Путь или массив путей **на машине MCP-сервера** |
| `byte[]` | Строка Base64; используйте для передачи файлов с удалённого клиента |
| `Date` | Строка `yyyy-MM-dd HH:mm:ss`, часовой пояс процесса |
| `Map`, `List` | JSON-объект или массив соответствующих элементов |
| `HttpEntity` | `{"body":"...","contentType":"application/json"}` |
| `Function<ClassicHttpResponse,T>` | `responseMapper`: `text`, `json` или `base64` |

`responseMapper` определяет чтение ответа `execGet`/`execPost`.
Результаты сериализуются в JSON внутри MCP text content.
В `FileDto.bytes` байты возвращаются в Base64; методы `void` возвращают текст `null`.
`getScripts` сохраняет строковый результат исходного connector.
Ошибки аргументов и выполнения возвращаются как tool result с `isError: true`.
Сообщения исключений connector не раскрываются: они могут содержать ключ доступа.
`getAccessKey` по назначению возвращает новый ключ вызывающему клиенту.

## Тесты

```powershell
.\gradlew.bat test
.\gradlew.bat integrationTest
```

`test` проверяет покрытие методов, преобразование JSON/файлов/Base64,
реальный HTTP-транспорт с официальным SDK-клиентом, две параллельные сессии,
закрытие ресурсов, Bearer-авторизацию, подключение без ограничений Host/Origin и завершение сессий.
Эти проверки используют временные тестовые HTTP-серверы.

`integrationTest` проходит через HTTP и SDK-клиент до реальной `EXEKI1`, получает
список инструментов и вызывает только `version`. Данные инсталляции не изменяются.
Для другой записи задайте `NSMP_TEST_INSTALLATION_ID`; для другого файла —
`NSMP_CONFIG_PATH`. Задача всегда выполняет проверку заново.

Основа транспорта: [официальный Kotlin MCP SDK](https://github.com/modelcontextprotocol/kotlin-sdk/tree/0.16.0).

## Логирование

Логи выводятся в stderr (в IDEA — в консоль запуска). Настройки SLF4J Simple:
`src/main/resources/simplelogger.properties`.

При запуске выводятся сообщения о старте, выбранной инсталляции, настройке MCP
и готовности сервера принимать запросы. При остановке — число активных сессий.

Для HTTP-запросов логируются начало и завершение, метод, путь без query string,
статус и длительность в миллисекундах. Сервер генерирует `requestId`, возвращает
его в заголовке `X-Request-Id` и записывает в обе строки лога.
При вызове MCP-инструмента записывается только его имя: `MCP method called: version`. Аргументы, результаты, длительность и отдельные события завершения инструмента не логируются. Каждый класс или файл использует собственный логгер.

Параметры инструментов, заголовки авторизации, ключи доступа, query string и тела
ответов в прикладные логи не записываются. Информационные сообщения SDK приглушены
до WARN; наши сообщения и события Ktor остаются на INFO.

## Request handler и tool executors

Все вызовы инструментов проходят через `ToolRequestHandler`: выбор executor по имени,
логирование только имени инструмента, выполнение в `Dispatchers.IO` и единая обработка ошибок.
Отмена coroutine сохраняется; аргументы и сообщения исключений connector не раскрываются.

`ToolExecutor` описывает имя, описание и схему аргументов инструмента. Его стандартный
метод `register(server, requestHandler)` самостоятельно регистрирует обработчик через
`Server.addTool()`. `ToolRequestHandler.register(server)` вызывает этот метод у всех executors.
Повторяющиеся имена executors запрещены.

`TypedToolExecutor<A>` декодирует JSON в типизированные аргументы через kotlinx.serialization,
проверяет их и сериализует результат в прежний формат MCP text content. Неизвестные поля,
неверные типы и отсутствие обязательных аргументов дают `isError: true` до вызова connector.

Реализованы два отдельных executor:

- `VersionToolExecutor`: инструмент `version`, прямой вызов `Connector.version()`;
- `GetToolExecutor`: инструмент `get__String`, аргумент `objectUuid`, прямой вызов `Connector.get(objectUuid)`.

Пример запроса второго инструмента после MCP-инициализации:

```json
{"jsonrpc":"2.0","id":2,"method":"tools/call","params":{"name":"get__String","arguments":{"objectUuid":"serviceCall$123"}}}
```

Остальные 41 инструмент пока зарегистрированы через `LegacyToolExecutor`, который использует
существующий `ConnectorTools`. Все 43 имени сохранены. Новые executors добавляются в список
`explicitExecutors` в `createMcpServer()`; соответствующее имя автоматически исключается
из legacy-регистрации. После переноса всех инструментов reflection-адаптер можно удалить.

Тесты проверяют отдельную регистрацию новых executors без legacy-каталога, работу через HTTP,
передачу UUID, валидацию, скрытие данных исключений и совместную регистрацию всех 43 инструментов.
