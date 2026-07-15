# AppStore — Android клиент

Kotlin, современный Gradle/AGP, `minSdk 21` (Android 5.0+). Полностью рабочий:
список приложений, поиск, карточка со всеми версиями, скачивание через
`DownloadManager` + установка через `FileProvider`.

## Почему не minSdk 4 в этой же сборке

Актуальный Android Gradle Plugin (8.x) физически не даёт собрать APK с
`minSdk` ниже примерно 16, а всё, что действительно нужно для 1.6 (API 4) —
AndroidX, Material Components, OkHttp, корутины — само по себе тянет
`minSdk 21+` в своих манифестах. Собрать один APK на 1.6 и актуальный
Android невозможно в принципе, это ограничение не по нашему коду, а по
экосистеме тулчейнов.

## Как закрыть реальный диапазон 1.6+

Два отдельных клиента, один backend:

1. **Эта сборка (API 21+)** — для более-менее живых устройств, 90%+ трафика
   вероятно отсюда.
2. **Legacy-сборка (API 4-15, т.е. Android 1.6–4.0.x)** — отдельный, гораздо
   более простой проект:
   - Eclipse ADT или очень старый `com.android.tools.build:gradle:1.0.0` +
     Android SDK Build-Tools 17-19 (нужно поднимать отдельно на своей
     машине/VM, современный `sdkmanager` их уже не раздаёт "из коробки" —
     ищи офлайн-архивы build-tools/platform).
   - Никаких AndroidX/Support Library — чистые `Activity`, `ListView` +
     `ArrayAdapter` или самописный `BaseAdapter`.
   - Сеть: `HttpURLConnection` вместо OkHttp (OkHttp начиная с 4.x требует
     API 21). Парсинг JSON — `org.json`, он встроен с API 1.
   - Скачивание: `DownloadManager` появился только в API 9 (Android 2.3).
     Для настоящего 1.6 (API 4) нужен ручной стрим:
     `HttpURLConnection` → `FileOutputStream` на SD-карту, прогресс через
     `Handler`/`AsyncTask`.
   - Установка: `Intent.ACTION_VIEW` с `file://` (никакого `FileProvider` —
     он появился в Support Library и на 1.6 не нужен, там `file://` и так
     работал без ограничений).
   - Внешний вид: только системные виджеты, никакого Material — на 1.6
     рендерится как обычный Android UI той эпохи.

Я могу собрать этот legacy-клиент отдельным проектом в том же стиле —
скажи, и сделаю: `LegacyMainActivity.java`, ручной JSON-парсинг,
ручное скачивание. Он будет бить в тот же самый Flask API, так что backend
менять не придётся.

## Настройка

В `ApiClient.kt` поменяй:
```kotlin
var baseUrl: String = "http://appstore.olegmmg.online"
```
на свой домен/IP. HTTP оставлен намеренно — см. обсуждение совместимости.

## Сборка

Открой папку в Android Studio (Giraffe+), Gradle sync подтянет всё сам.
Или из консоли: `./gradlew assembleDebug`.
