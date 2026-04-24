# FileTransfer — Kotlin Multiplatform File Transfer Application

**Кроссплатформенное приложение для передачи файлов по локальной Wi-Fi сети между Android и Windows Desktop.**

---

## 📋 Описание проекта

FileTransfer — это Kotlin Multiplatform (KMP) приложение, построенное на Compose Multiplatform, предназначенное для быстрой и надёжной передачи файлов между устройствами в одной локальной сети без использования интернета, облачных сервисов или сложной настройки.

### Ключевые возможности

- ✅ **Передача больших файлов** — поддержка файлов до 2 ГБ с chunked transfer protocol
- ✅ **Двунаправленная передача** — каждое устройство может быть сервером или клиентом
- ✅ **Android Foreground Service** — передача продолжается в фоне при сворачивании приложения
- ✅ **Resume capability** — возобновление прерванных передач (Android)
- ✅ **Real-time progress** — отображение прогресса передачи с throttling (250ms)
- ✅ **История передач** — сохранение метаданных всех переданных файлов
- ✅ **Проверка целостности** — валидация размера файла после передачи
- ✅ **Управление соединением** — heartbeat для отслеживания доступности сервера
- ✅ **Русский интерфейс** — полная локализация UI

---

## 🏗️ Архитектура

### Технологический стек

| Компонент | Технология | Версия |
|-----------|-----------|--------|
| **Язык** | Kotlin | 2.0.21 |
| **UI Framework** | Compose Multiplatform | 1.7.3 |
| **Networking** | Ktor Client/Server | 2.3.13 |
| **Serialization** | kotlinx.serialization | 1.7.3 |
| **DI** | Koin | 4.0.4 |
| **Coroutines** | kotlinx.coroutines | 1.9.0 |
| **Persistence** | DataStore (Android), JSON (Desktop) | 1.1.1 |
| **Build System** | Gradle 8.5 + AGP 8.5.2 | — |

### Архитектурные паттерны

- **Clean Architecture** — разделение на слои presentation, domain, data, platform
- **MVI (Model-View-Intent)** — однонаправленный data flow для UI
- **Repository Pattern** — абстракция доступа к данным
- **Dependency Injection** — Koin для управления зависимостями
- **Expect/Actual** — platform-specific реализации через KMP механизм

### Структура модулей

```
FileUploadApp/
├── composeApp/                          # Единый KMP модуль
│   ├── src/
│   │   ├── commonMain/                  # Общий код для всех платформ
│   │   │   └── kotlin/com/arny/filetransfer/
│   │   │       ├── core/                # Константы, модели, утилиты
│   │   │       │   ├── constants/       # NetworkConstants, AppConstants
│   │   │       │   ├── model/           # Data classes (Transfer, FileInfo, Result, etc.)
│   │   │       │   └── util/            # Helpers (Ids.kt)
│   │   │       ├── data/                # Data layer
│   │   │       │   └── network/
│   │   │       │       ├── client/      # TransferClient (expect)
│   │   │       │       ├── protocol/    # Protocol models (PingResponse, TransferMetadata)
│   │   │       │       └── server/      # TransferServer (expect)
│   │   │       ├── domain/              # Business logic
│   │   │       │   ├── model/           # Domain models (FileToTransfer)
│   │   │       │   ├── repository/      # Repository interfaces
│   │   │       │   └── usecase/         # Use cases (SendFileUseCase, StartServerUseCase, etc.)
│   │   │       ├── network/             # HttpClientFactory (expect)
│   │   │       ├── platform/            # Platform abstractions (expect)
│   │   │       │   ├── FileContentReader.kt
│   │   │       │   ├── HistoryFileChecker.kt
│   │   │       │   ├── HistoryFileDeleter.kt
│   │   │       │   └── NetworkInfoProvider.kt
│   │   │       ├── presentation/        # UI layer
│   │   │       │   ├── mvi/             # MVI contract (State, Intent, Effect)
│   │   │       │   ├── ui/
│   │   │       │   │   ├── components/  # Reusable UI components
│   │   │       │   │   ├── screens/     # MainScreen
│   │   │       │   │   └── theme/       # Material3 theme
│   │   │       │   └── viewmodel/       # MainViewModel
│   │   │       └── App.kt               # Root Composable
│   │   │
│   │   ├── androidMain/                 # Android-specific код
│   │   │   └── kotlin/com/arny/filetransfer/
│   │   │       ├── data/
│   │   │       │   ├── network/
│   │   │       │   │   ├── client/      # AndroidTransferRepository (Ktor OkHttp)
│   │   │       │   │   └── server/      # AndroidTransferServer (raw Socket)
│   │   │       │   └── repository/      # AndroidSettingsRepository (DataStore)
│   │   │       ├── di/                  # AppModule (Koin)
│   │   │       ├── network/             # HttpClientFactory.android.kt
│   │   │       ├── platform/            # Android implementations
│   │   │       │   ├── AndroidFileContentReader.kt (ContentResolver)
│   │   │       │   ├── AndroidFileManager.kt
│   │   │       │   ├── AndroidHistoryFileChecker.kt
│   │   │       │   ├── AndroidHistoryFileDeleter.kt
│   │   │       │   └── AndroidNetworkInfo.kt (WifiManager)
│   │   │       ├── service/             # Foreground Service
│   │   │       │   ├── TransferForegroundService.kt
│   │   │       │   └── TransferServiceConnection.kt
│   │   │       ├── transfer/            # Chunked transfer management
│   │   │       │   ├── ChunkedTransferManager.kt
│   │   │       │   └── TransferStateRepository.kt (DataStore persistence)
│   │   │       ├── FileTransferApp.kt   # Application class
│   │   │       ├── MainActivity.kt      # Entry point
│   │   │       └── Platform.kt
│   │   │
│   │   ├── desktopMain/                 # Desktop-specific код
│   │   │   └── kotlin/com/arny/filetransfer/
│   │   │       ├── data/
│   │   │       │   ├── network/
│   │   │       │   │   └── server/      # DesktopTransferServer (Ktor Netty)
│   │   │       │   └── repository/      # DesktopSettingsRepository (JSON file)
│   │   │       ├── di/                  # AppModule (Koin)
│   │   │       ├── network/             # HttpClientFactory.desktop.kt
│   │   │       ├── platform/            # Desktop implementations
│   │   │       │   ├── DesktopFileContentReader.kt (java.io.File)
│   │   │       │   ├── DesktopFileManager.kt
│   │   │       │   ├── DesktopHistoryFileChecker.kt
│   │   │       │   ├── DesktopHistoryFileDeleter.kt
│   │   │       │   └── DesktopNetworkInfo.kt (NetworkInterface)
│   │   │       ├── Main.kt              # Entry point
│   │   │       └── Platform.kt
│   │   │
│   │   ├── commonTest/                  # Общие тесты
│   │   ├── androidTest/                 # Android instrumented tests
│   │   └── desktopTest/                 # Desktop JVM tests
│   │
│   └── build.gradle.kts                 # Build configuration
│
├── gradle/
│   ├── wrapper/
│   └── libs.versions.toml               # Version catalog
├── build.gradle.kts                     # Root build script
├── settings.gradle.kts
├── Tech.md                              # Техническая спецификация (ТЗ)
└── README.md                            # Этот файл
```

---

## 🔌 Сетевой протокол

### HTTP-based Chunked Transfer Protocol

Приложение использует HTTP для передачи файлов с поддержкой chunked transfer для больших файлов.

#### Endpoints

| Endpoint | Method | Описание |
|----------|--------|----------|
| `/ping` | GET | Проверка доступности сервера |
| `/disconnect` | POST | Уведомление о разрыве соединения |
| `/upload/init` | POST | Инициализация chunked transfer |
| `/upload/chunk/{transferId}` | POST | Отправка chunk данных |
| `/upload/finalize/{transferId}` | POST | Финализация transfer с проверкой целостности |
| `/upload/cancel/{transferId}` | POST | Отмена transfer |
| `/upload/meta` | POST | Legacy: отправка метаданных (для совместимости) |
| `/upload/data` | POST | Legacy: отправка файла целиком |

#### Chunked Transfer Flow

```
Client                                    Server
  │                                         │
  ├─── POST /upload/init ──────────────────>│
  │    {transferId, fileName, fileSize}     │
  │<──── 200 OK {success, resumeFromChunk}──┤
  │                                         │
  ├─── POST /upload/chunk/{id} ────────────>│
  │    Headers: X-Chunk-Index, X-Total-Chunks
  │    Body: [512KB binary]                 │
  │<──── 200 OK {success, bytesReceived}────┤
  │                                         │
  │    ... (repeat for all chunks) ...      │
  │                                         │
  ├─── POST /upload/finalize/{id} ─────────>│
  │    {totalChunks, expectedSize}          │
  │<──── 200 OK {success, finalSize}────────┤
  │                                         │
```

#### Chunk Size Strategy

- **Default**: 512 KB — баланс между network overhead и memory usage
- **Min**: 64 KB
- **Max**: 2 MB
- **Throttling**: Progress updates каждые 250ms для снижения UI overhead

---

## 🤖 Android-специфичные особенности

### Foreground Service для Background Transfers

**Проблема**: Android может убить процесс приложения при переходе в background, что приведёт к потере передачи.

**Решение**: `TransferForegroundService` с `START_STICKY` и `PARTIAL_WAKE_LOCK`.

#### Компоненты

1. **TransferForegroundService**
   - Foreground notification с progress bar
   - Action buttons: Pause, Resume, Cancel
   - WakeLock для CPU при screen off
   - Auto-cleanup после завершения всех transfers

2. **ChunkedTransferManager**
   - Orchestration chunked uploads
   - Pause/Resume/Cancel управление
   - Progress throttling (250ms)
   - Broadcast receiver для cancellation events

3. **TransferStateRepository**
   - DataStore persistence для transfer state
   - Survives process death
   - Resume capability после app restart

#### Lifecycle

```
App Start
  └─> ChunkedTransferManager.init()
       └─> Load pending transfers from DataStore
            └─> Resume incomplete transfers
                 └─> TransferForegroundService.startService()
                      └─> Show notification
                           └─> Execute chunked upload
                                └─> Update state on each chunk
                                     └─> On completion: cleanup state
```

### Permissions

```xml
<!-- Network -->
<uses-permission android:name="android.permission.INTERNET" />
<uses-permission android:name="android.permission.ACCESS_NETWORK_STATE" />
<uses-permission android:name="android.permission.ACCESS_WIFI_STATE" />

<!-- Foreground Service -->
<uses-permission android:name="android.permission.POST_NOTIFICATIONS" />
<uses-permission android:name="android.permission.FOREGROUND_SERVICE" />
<uses-permission android:name="android.permission.FOREGROUND_SERVICE_DATA_SYNC" />
<uses-permission android:name="android.permission.WAKE_LOCK" />

<!-- Storage (legacy) -->
<uses-permission android:name="android.permission.READ_EXTERNAL_STORAGE" 
    android:maxSdkVersion="32" />
```

### File Access

- **Android 10+**: Scoped Storage через `ContentResolver` и `Uri`
- **Downloads**: Сохранение в `Environment.DIRECTORY_DOWNLOADS` через MediaStore
- **File Picker**: `ActivityResultContracts.OpenMultipleDocuments`

---

## 🖥️ Desktop-специфичные особенности

### Server Implementation

Desktop использует **Ktor Netty** для HTTP server:

- Embedded server на выбранном порту
- CORS support для cross-origin requests
- Content negotiation (JSON)
- Chunked transfer endpoints

### File Access

- Прямой доступ к файловой системе через `java.io.File`
- Сохранение в `System.getProperty("user.home")/Downloads`
- Unique file naming при конфликтах

### Network Info

- Получение локального IP через `NetworkInterface.getNetworkInterfaces()`
- Фильтрация loopback и down interfaces

---

## 🚀 Сборка и запуск

### Требования

- **JDK 17+**
- **Android SDK** (для Android-сборок)
- **Windows** (для сборки Windows `.exe`/`.msi`)
- **Gradle Wrapper** (включён в репозиторий)

### Desktop

#### Debug-запуск

```powershell
.\gradlew.bat :composeApp:run
```

#### Portable distribution

```powershell
.\gradlew.bat :composeApp:createDistributable --rerun-tasks
```

Результат: `composeApp\build\compose\binaries\main\app\FileTransfer\FileTransfer.exe`

#### Windows Installer

```powershell
.\gradlew.bat :composeApp:packageDistributionForCurrentOS --rerun-tasks
```

Результат:
- `composeApp\build\compose\binaries\main\exe\FileTransfer-1.0.0.exe`
- `composeApp\build\compose\binaries\main\msi\FileTransfer-1.0.0.msi`

### Android

#### Debug APK

```powershell
.\gradlew.bat :composeApp:assembleDebug
```

Результат: `composeApp\build\outputs\apk\debug\composeApp-debug.apk`

#### Release APK

```powershell
.\gradlew.bat :composeApp:assembleRelease
```

#### Установка на устройство

```powershell
.\gradlew.bat :composeApp:installDebug
```

### Тесты

```powershell
# Desktop tests
.\gradlew.bat :composeApp:desktopTest

# Android unit tests
.\gradlew.bat :composeApp:testDebugUnitTest

# Android instrumented tests (требуется подключенное устройство)
.\gradlew.bat :composeApp:connectedDebugAndroidTest
```

---

## 📱 Использование

### Сценарий 1: Отправка файла с Android на Desktop

1. **Desktop**: Запустить приложение → Выбрать роль "Сервер" → Нажать "Запустить сервер"
2. **Desktop**: Скопировать отображаемый адрес (например, `192.168.1.100:8080`)
3. **Android**: Запустить приложение → Выбрать роль "Клиент"
4. **Android**: Ввести адрес Desktop → Нажать "Подключиться"
5. **Android**: Выбрать файл(ы) → Нажать "Отправить"
6. **Desktop**: Файл появится в папке `Downloads` и в истории передач

### Сценарий 2: Отправка файла с Desktop на Android

1. **Android**: Запустить приложение → Выбрать роль "Сервер" → Нажать "Запустить сервер"
2. **Android**: Скопировать отображаемый адрес (например, `192.168.1.50:8080`)
3. **Desktop**: Запустить приложение → Выбрать роль "Клиент"
4. **Desktop**: Ввести адрес Android → Нажать "Подключиться"
5. **Desktop**: Выбрать файл(ы) → Нажать "Отправить"
6. **Android**: Файл появится в папке `Downloads` и в уведомлении

### Сценарий 3: Background Transfer на Android

1. Начать передачу большого файла (например, 500 МБ)
2. Свернуть приложение (Home button)
3. Передача продолжается в фоне
4. Notification показывает прогресс
5. Можно приостановить/возобновить/отменить через notification actions

---

## 🔧 Конфигурация

### Константы

**NetworkConstants.kt**:
```kotlin
const val DEFAULT_PORT = 8080
const val PROTOCOL_VERSION = "1.0"
const val HEARTBEAT_INTERVAL_MS = 5000L
const val CLIENT_TIMEOUT_MS = 15000L
```

**AppConstants.kt**:
```kotlin
const val MAX_FILE_SIZE_BYTES = 2L * 1024 * 1024 * 1024  // 2GB
```

**ChunkedTransferState.kt**:
```kotlin
const val DEFAULT_CHUNK_SIZE = 512 * 1024  // 512KB
```

### Настройки приложения

Сохраняются локально:
- **Android**: DataStore (`datastore/settings.preferences_pb`)
- **Desktop**: JSON file (`~/.filetransfer/settings.json`)

Хранимые данные:
- Последняя роль (Server/Client)
- Сохранённый адрес сервера
- Последний использованный порт

---

## 🧪 Тестирование

### Unit Tests

- `AppSettingsTest.kt` — валидация настроек
- `ChunkedTransferStateTest.kt` — логика chunked transfer
- `NetworkAddressTest.kt` — парсинг IP:PORT
- `ResultTest.kt` — Result wrapper
- `TransferStatusTest.kt` — статусы передачи

### Instrumented Tests (Android)

- `TransferForegroundServiceTest.kt` — тестирование Foreground Service
- `ChunkedTransferManagerTest.kt` — orchestration logic
- `TransferStateRepositoryTest.kt` — DataStore persistence

### Integration Tests (Desktop)

- `TransferIntegrationTest.kt` — end-to-end тестирование client-server взаимодействия

---

## ⚠️ Известные ограничения

### MVP Constraints

1. **Нет шифрования** — передача в открытом виде (локальная сеть)
2. **Нет аутентификации** — любой клиент может подключиться к серверу
3. **Нет resume после network failure** — только после manual pause или app restart
4. **Нет поддержки папок** — только отдельные файлы
5. **Нет multicast discovery** — ручной ввод IP:PORT
6. **Checksum только для файлов < 100MB** — MD5 для больших файлов отключён

### Platform-Specific

**Android**:
- Foreground Service требует notification permission (Android 13+)
- WakeLock ограничен 1 часом (можно продлить)
- Scoped Storage ограничения на Android 10+

**Desktop**:
- Нет daemon mode — сервер работает только пока приложение запущено
- Windows Firewall может блокировать входящие соединения

---

## 🔮 Roadmap (v2.0+)

### Планируемые улучшения

- [ ] **Multicast discovery** — автоматическое обнаружение устройств в сети
- [ ] **TLS encryption** — шифрование передачи
- [ ] **Authentication** — PIN-код или QR-код для pairing
- [ ] **Resume after network failure** — автоматическое возобновление при восстановлении сети
- [ ] **Folder support** — передача папок с сохранением структуры
- [ ] **Compression** — опциональное сжатие файлов
- [ ] **Speed limit** — ограничение скорости передачи
- [ ] **Multiple simultaneous transfers** — параллельная передача нескольких файлов
- [ ] **iOS support** — расширение на iOS через KMP
- [ ] **macOS/Linux native builds** — нативные сборки для других ОС

---

## 📄 Лицензия

Проект разработан как MVP для демонстрации возможностей Kotlin Multiplatform и Compose Multiplatform.

---

## 🤝 Контрибьюция

При разработке следовать:
- **Clean Architecture** принципам
- **MVI pattern** для UI
- **Expect/Actual** для platform-specific кода
- **Koin** для DI
- **Coroutines + Flow** для асинхронности

---

## 📚 Дополнительная документация

- **Tech.md** — полная техническая спецификация и архитектурные решения
- **Javadoc/KDoc** — inline документация в коде
- **Mermaid diagrams** — в Tech.md для визуализации архитектуры

---

**Версия**: 1.0.0  
**Дата обновления**: 2026-04-24  
**Kotlin**: 2.0.21 | **Compose**: 1.7.3 | **Ktor**: 2.3.13
