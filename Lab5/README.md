# Лабораторна робота №5: Двосторонній інтероп Java 25 LTS та Kotlin

Двошаровий мультимовний модуль «Оптимізатор динамічного каталогу та цінових стратегій». Нижній шар написаний на Java 25: незмінні моделі `record` і репозиторій цін з імітацією I/O, розмічені контрактом null-safety JSpecify. Верхній шар написаний на Kotlin: сервіс паралельно читає ціни корутинами на диспатчері поверх віртуальних потоків і надає Java-клієнтам фасад `CompletableFuture`. Клієнт `HybridApp` на Java викликає Kotlin-код так, ніби той написаний на Java.

## Варіант

- Номер залікової книжки: N = 17
- Варіант: V = 17 mod 3 = **2**, тобто оптимізатор динамічного каталогу та цінових стратегій (`ProductBatchQuery` → `JavaProductRepository` → `ProductCatalogOptimizer` → `PricingSummary`)

## Середовище

- JDK 25 (LTS). Gradle вибирає його через toolchain у `build.gradle.kts`.
- Kotlin 2.4.21, kotlinx-coroutines 1.11.0, JSpecify 1.0.1, JUnit 5.14.
- Gradle wrapper (`./gradlew`) у папці проєкту, усі версії в `gradle/libs.versions.toml`.

## Запуск

Усі команди виконувати з папки `Lab5/`.

Тести (30 тестів на Java та Kotlin):

```bash
./gradlew test
```

Повторний запуск тестів без кешу:

```bash
./gradlew cleanTest test
```

Звіт про тести: `build/reports/tests/test/index.html`.

Повна збірка (компіляція Kotlin і Java, тести, jar):

```bash
./gradlew build
```

Запуск Java-клієнта `ua.kpi.comsys.java.HybridApp`:

```bash
./gradlew run
```

Приклад виводу:

```
=== Java 25 - Kotlin Polyglot Interop Application ===
Extension Result: << STORE: KPI-COMSYS-MAIN >>
Processed result; PricingSummary[processedCount=6, totalCatalogValue=4907.39, categories=[ALL]]
Parallel lookup of 6 products took 257 ms (sequential would take >= 900 ms)
Custom arguments result; PricingSummary[processedCount=3, totalCatalogValue=3799.99, categories=[ELECTRONICS]]
Rejected invalid request: Default price must not be negative: -1
```

Шість запитів по 150–250 мс кожен завершуються приблизно за час одного запиту, бо виконуються паралельно. Товар `999` відсутній у каталозі, тому для нього взято ціну за замовчуванням `BigDecimal.TEN`.

## Структура

```
src/main/java/ua/kpi/comsys/polyglot/java/
    package-info.java           @NullMarked для всього пакету
    ProductBatchQuery.java      record із компактним конструктором валідації
    PricingSummary.java         record із компактним конструктором валідації
    JavaProductRepository.java  @Nullable findBasePrice, затримка 150–250 мс
src/main/kotlin/ua/kpi/comsys/polyglot/kotlin/
    ProductRepositoryExtensions.kt  extension storeHeader() → клас ProductRepositoryExtensionsKt
    ProductCatalogOptimizer.kt      корутини на LoomDispatcher, фасад CompletableFuture
src/main/java/ua/kpi/comsys/java/
    HybridApp.java              Java-клієнт, точка входу application
```

## 1. Моделі даних і контракт null-safety (Java)

- `ProductBatchQuery` і `PricingSummary` є незмінними `record`. Компактні конструктори перевіряють `null` (`Objects.requireNonNull`), додатні ID товарів, непорожній фільтр категорії, невід'ємні кількість і суму, а також роблять захисні копії списків через `List.copyOf` (ця ж копія відкидає `null`-елементи).
- Пакет `ua.kpi.comsys.polyglot.java` позначено `@NullMarked` у `package-info.java`: усі типи в ньому ненульові за замовчуванням.
- `JavaProductRepository.findBasePrice(long)` повертає `@Nullable BigDecimal`: ціну для відомого товару або `null`, якщо товару немає в каталозі. Перед відповіддю метод блокує потік на випадковий час 150–250 мс (`Thread.sleep`), імітуючи I/O.
- `getStoreLocation()` явно позначено `@NonNull` (у `@NullMarked`-пакеті це і так за замовчуванням, анотація документує контракт для читача).
- Kotlin бачить ці анотації як справжні типи: `findBasePrice` має тип `BigDecimal?`, а `productIds()` має тип `List<Long>`. У `build.gradle.kts` додано `-Xjspecify-annotations=strict`, тож порушення контракту є помилкою компіляції, а не попередженням.

### Обробка `null` у Kotlin

```kotlin
val prices: List<BigDecimal> = query.productIds()
    .map { id ->
        async(loomDispatcher) {
            runInterruptible { repository.findBasePrice(id) } ?: defaultPrice
        }
    }
    .awaitAll()
```

Оператор Елвіса `?:` підставляє `defaultPrice`, коли репозиторій повертає `null`. Тип `List<BigDecimal>` вказано явно: метод JDK `BigDecimal.add` не анотований, тому без явного типу `fold` прийняв би й `null` як платформний тип.

### Перевірка: без обробки `null` проєкт не компілюється

Якщо прибрати `?: defaultPrice`, `./gradlew build` падає на етапі `compileKotlin`:

```
> Task :compileKotlin FAILED
e: .../ProductCatalogOptimizer.kt:34:38 Initializer type mismatch: expected 'List<BigDecimal>', actual 'List<BigDecimal?>'.
```

## 2. Паралельні корутини на віртуальних потоках (Kotlin)

```kotlin
private val loomDispatcher: ExecutorCoroutineDispatcher =
    Executors.newVirtualThreadPerTaskExecutor().asCoroutineDispatcher()
```

- `calculateBatchValue` відкриває `coroutineScope` і запускає окремий `async(loomDispatcher)` на кожен ID, потім збирає результати через `awaitAll()` і сумує їх через `fold(BigDecimal.ZERO, BigDecimal::add)`.
- Кожна підзадача виконується на власному віртуальному потоці, тому блокуючий `Thread.sleep` у Java-репозиторії не займає потоки ОС.
- Блокуючий виклик обгорнуто в `runInterruptible`: якщо корутину скасовано, віртуальний потік отримує interrupt і припиняє очікування. Репозиторій перетворює `InterruptedException` на `CancellationException`, тож скасування не виглядає як помилка.
- `coroutineScope` дає структурну конкурентність: якщо один запит падає, решта скасовуються, а помилка доходить до викликача.
- `ProductCatalogOptimizer` реалізує `AutoCloseable`: `close()` скасовує фасадний scope і закриває executor віртуальних потоків.

Тести це підтверджують: усі запити виконуються на потоках з `Thread.isVirtual() == true`; 50 запитів одночасно проходять спільний `CountDownLatch` (що неможливо при послідовному виконанні); 20 запитів по 200 мс завершуються значно швидше за 4 с; `future.cancel(true)` перериває заблокований запит.

## 3. Java-friendly ABI

```kotlin
@JvmOverloads
@Throws(IllegalArgumentException::class)
fun calculateBatchValueAsync(
    productIds: List<Long>,
    defaultPrice: BigDecimal = BigDecimal.TEN,
    categoryFilter: String = ALL_CATEGORIES,
): CompletableFuture<PricingSummary>

companion object {
    const val ALL_CATEGORIES: String = "ALL"

    @JvmStatic
    fun create(repository: JavaProductRepository): ProductCatalogOptimizer
}
```

- `@JvmOverloads` генерує перевантаження для Java, тому значення за замовчуванням працюють і без Kotlin: `service.calculateBatchValueAsync(ids)`.
- `@Throws(IllegalArgumentException::class)` додає `throws IllegalArgumentException` у сигнатуру методу. Виняток кидається синхронно, ще до запуску корутин: для від'ємної ціни за замовчуванням (`require`) і для некоректного запиту (компактний конструктор `ProductBatchQuery`). `HybridApp` перехоплює його звичайним `try/catch`.
- `calculateBatchValueAsync` потребує репозиторію екземпляра, тому лишається методом екземпляра, а `@JvmStatic` стоїть на фабриці в `companion object`: Java викликає `ProductCatalogOptimizer.create(repo)` без `.Companion`. `const val` так само видно в Java як статичне поле `ProductCatalogOptimizer.ALL_CATEGORIES`.
- Фасад запускає `calculateBatchValue` через `facadeScope.future { ... }` (міст `kotlinx-coroutines-jdk8`/`core`) на тому ж `loomDispatcher`. `SupervisorJob` не дає помилці одного запиту зламати наступні; скасування `CompletableFuture` скасовує корутину.

Сигнатури, які бачить Java (`javap -cp build/classes/kotlin/main ua.kpi.comsys.polyglot.kotlin.ProductCatalogOptimizer`):

```
public static final java.lang.String ALL_CATEGORIES;
public final CompletableFuture<PricingSummary> calculateBatchValueAsync(List<Long>, BigDecimal, String) throws IllegalArgumentException;
public final CompletableFuture<PricingSummary> calculateBatchValueAsync(List<Long>, BigDecimal) throws IllegalArgumentException;
public final CompletableFuture<PricingSummary> calculateBatchValueAsync(List<Long>) throws IllegalArgumentException;
public static final ProductCatalogOptimizer create(JavaProductRepository);
```

## 4. Extension-функція і records через межу ABI

```kotlin
fun JavaProductRepository.storeHeader(): String = "<< STORE: ${getStoreLocation()} >>"
```

Kotlin компілює top-level функції файлу `ProductRepositoryExtensions.kt` у клас `ProductRepositoryExtensionsKt`, а extension-функцію у статичний метод, де receiver стає першим параметром:

```java
String badge = ProductRepositoryExtensionsKt.storeHeader(repo);
```

Java records `ProductBatchQuery` і `PricingSummary` передаються через межу мов без перетворень: Kotlin створює їх звичайним конструктором і читає компоненти через `query.productIds()` / `query.categoryFilter()`, а Java отримує `PricingSummary` з `CompletableFuture`.

## 5. Gradle та байткод Java 25

`build.gradle.kts` підключає плагіни `java`, `application` і Kotlin JVM (`alias(libs.plugins.kotlin.jvm)`, тобто `org.jetbrains.kotlin.jvm` з каталогу версій), налаштовує toolchain JDK 25 для Java і Kotlin (`jvmToolchain(25)`, `jvmTarget = JVM_25`), залежності `jspecify`, `kotlinx-coroutines-core`, `kotlinx-coroutines-jdk8` і `mainClass = "ua.kpi.comsys.java.HybridApp"`. Kotlin компілюється першим і бачить Java-джерела, після чого `javac` компілює Java-код (зокрема `HybridApp`) з уже зібраними Kotlin-класами в classpath.

Перевірка версії байткоду після `./gradlew build`:

```bash
javap -v build/classes/kotlin/main/ua/kpi/comsys/polyglot/kotlin/*.class | grep "major version"
```

Результат: `major version: 69` для всіх шести Kotlin-класів (69 відповідає Java 25). Java-класи в `build/classes/java/main` теж мають `major version: 69`.

## Тести

| Клас | Що перевіряє |
|------|--------------|
| `ProductBatchQueryTest`, `PricingSummaryTest` | валідацію в компактних конструкторах, захисні копії списків |
| `JavaProductRepositoryTest` | ціну або `null`, затримку ≥ 150 мс, перетворення interrupt на `CancellationException` |
| `ProductCatalogOptimizerTest` (Kotlin) | fallback для `null`, віртуальні потоки, реальну паралельність, поширення помилок, скасування, значення за замовчуванням |
| `ProductRepositoryExtensionsTest` (Kotlin) | extension `storeHeader()` |
| `JavaInteropTest` (Java) | виклик з Java: `ProductRepositoryExtensionsKt`, `create(...)` без `.Companion`, перевантаження `@JvmOverloads`, `IllegalArgumentException`, запуск `HybridApp` |
