# Plan de refactorización de `retorch-profiling`

Alcance: el código Java de `retorch-profiling` (`giis.retorch.profiling.*`, unas 4.200 líneas de main y 2.700 de tests).
Quedan fuera el front-end (`src/main/resources/usageprofile/js`, que tiene su propio plan en `.claude/plans/`) y los
módulos `retorch-orchestration` y `retorch-annotations`.

Referencias de estilo: `tdrules` (`C:\Users\augus\Desktop\tdrules`) y `selema` (`C:\Users\augus\Desktop\selema`), ambos
del GIIS, Java 8 y Maven, como RETORCH.

---

## 1. Qué no puede cambiar (contratos)

Ninguna fase puede romper esto. Si hubiera que tocar algo, se hace en un cambio aparte, junto con su spec y con el otro
módulo afectado.

| Contrato | Dónde se fija | Quién depende |
|---|---|---|
| Argumentos de la CLI (`planName usageCsv outputHtml azureRegions awsRegions priceCacheFile [executionPlanJson]`) y código de salida 1 si su número es incorrecto | `UsageProfileMain` | `base-generateusageprofile.sh` (orchestration) |
| Propiedades de sistema `usageprofile-browser-resources`, `usageprofile-app-icon`, `usageprofile-regions-<id>` | `UsageProfileRequest`, `UsageProfileMain`, `PriceSource` | Jenkinsfile generado y usuarios |
| Las 12 columnas del CSV de uso | `UsageCsvReader.COLUMNS` + `contract/usage.csv` | `resourcemonitor.sh export` |
| Formato de `executionplan.json` | `ExecutionPlanReader.NODE_FIELDS` + `contract/executionplan.json` | `ExecutionPlanWriter` (orchestration) |
| JSON de la página: nombres de campo y valores (`VM`, `compute`, `tjob-testexec`, ...) | DTOs (`dto.*`) | scripts de `resources/usageprofile/js` |
| Formato de la caché de precios (`schemaVersion` 3, `regionsKey` `azure=a;aws=b`) | `PriceCatalog`, `PriceProviderRegistry.regionsKey` | cachés ya escritas en los agentes Jenkins |
| Un único HTML autocontenido | `UsageProfileGenerator` | usuarios finales |

---

## 2. Patrones de tdrules y selema, y qué se adopta

| Patrón | Dónde aparece | En profiling hoy | Decisión |
|---|---|---|---|
| **Excepción no comprobada propia del módulo**, con constructores `(msg)`, `(msg, cause)` y `(cause)` | `LoaderException`, `ModelException`, `TransformException`, `DbException` (tdrules); `SelemaException` (selema) | Se mezclan `IOException`, `IllegalStateException` e `IllegalArgumentException`; la CLI acaba con una traza de pila | **Se adopta**: `ProfilingException` |
| **Paquete `shared` con clases `XxxUtil`** (constructor privado que lanza `IllegalStateException("Utility class")`) | `model.shared.ModelUtil`, `store.loader.shared.LoaderUtil`, `client.oa.shared.OaUtil` | Ayudas repetidas en 6 a 8 clases (ver §3.1); un paquete `utils` que solo tiene dos constantes | **Se adopta**: `giis.retorch.profiling.shared` |
| **Interfaces con prefijo `I`** y sus implementaciones aparte (`services` / `services/impl`) | `IAttrGen`, `IUidGen`, `IDataAdapter` (tdrules); `IBrowserService`, `ICiService`, `IScreenshotService` (selema) | `PriceProvider`, `HttpGet`, `AlternativeCost` | **Se adopta**: `IPriceProvider`, `IHttpClient`, `IAlternativeCost`; los proveedores concretos pasan a `pricing.providers` |
| **Factoría con nombre `XxxFactory`** que concentra el `new` de las implementaciones | `CiServiceFactory`, `SeleniumDriverFactory` (selema); `ConstraintFactory` (tdrules) | `PriceProviderRegistry.standard(http)` mezcla el registro con la creación | **Se adopta**: `PriceProviderFactory` en `pricing.providers` |
| **Fachada fluida** (`new XxxApi(...).setA(..).setB(..).getResult()`), con `setX` que devuelven `this` | `OaSchemaApi`, `DbSchemaApi`, `TdRulesApi` (tdrules); `SeleManager`, `SelemaConfig` (selema) | `UsageProfilerToolBox` + `UsageProfileRequest` + su `Builder` (tres clases y la lista de campos escrita dos veces) | **Se adopta**: `UsageProfileApi`. `PriceSource` deja el `Builder` y pasa a `setX` |
| **Configuración leída en un solo sitio** | `Parameters` / `PropertiesFactory` (selema, tdrules); `CiServiceFactory` es lo único que lee variables de entorno | Las propiedades de sistema se leen en `UsageProfileRequest.Builder` (en el constructor), `UsageProfileMain` y `PriceSource.Builder`; las variables de entorno en `SutInfoDTO` y `AppIcon` | **Se adopta**: solo `main` lee `System.getProperty`/`getenv`, y lo pasa a la fachada |
| **Clase `Base` de tests** con ayudas y comparación con ficheros esperados (`inp/`, `bmk/`, salida en `target/`) | `test4giis.*.Base` + `assertModelFile` (tdrules) | `TestFixtures` estático; los datos de test están en `src/test/java/.../testdata`, y por eso hace falta un `exclude` en surefire | **Se adopta**: `Base` + `src/test/resources/usageprofile/{inp,bmk}` |
| Getters `getX()` en lugar de campos públicos | modelos de tdrules y selema | DTOs y valores con `public final` | **No se adopta**: los DTOs son el contrato JSON e inmutables, y pasar a getters toca 30 clases sin ganar nada. Se deja la regla escrita en la spec de `dto` |
| Tests en el paquete `test4giis.*` con el nombre `TestXxx` | tdrules, selema | Mismo paquete, `XxxTests` | **No se adopta**: los tests usan miembros package-private (`parse*`, `icons`, `appScripts`) y `retorch-orchestration` sigue la convención `XxxTests` |
| Generación de código para .NET (JavaToCSharp) | tdrules, selema | — | No aplica |

---

## 3. Diagnóstico

### 3.1 Duplicación
- **Comprobación de texto en blanco** (`x == null || x.trim().isEmpty()`): `UsageProfileMain.appIconOverride`,
  `UsageProfileRequest.Builder.browserResourcePattern`, `PriceSource.regionsFromSystemProperties`,
  `UsageProfilerToolBox.existingPlanFile`, `SutInfoDTO.first`, `UsageProfileGenerator.icons`, `ProviderRegions.split`.
- **Copia inmutable de listas** (`Collections.unmodifiableList(new ArrayList<>(x))`): `PriceCatalog.immutable`,
  `AlternativeDTO` (2 veces), `CostReportDTO` (2), `TimelineSeriesDTO` (4), `GraphNodeDTO`, `Slice`, `Timeline`. En cambio,
  `ExecutionGraphDTO.nodes` y las listas de `GraphNodeDTO` **no** se copian (inconsistente con su spec, que dice "inmutable").
- **`ObjectMapper`**: se crean 6 instancias independientes (`AbstractPriceProvider`, `AwsReservations`, `ExecutionPlanReader`,
  `UsageProfileGenerator`, `PriceCatalog.load` y `PriceCatalog.save`).
- **Limpieza de SVG** hecha dos veces de forma distinta: `AppIcon.clean` (bucle con patrones) y
  `UsageProfileGenerator.inlineSvg` (dos `replaceAll`).
- **Redondeo y formato numérico**: `CostContext.fmt` y `UsageProfileGenerator.round`.
- **Lectura de recursos del classpath** con un bucle de bytes escrito a mano (`UsageProfileGenerator.resource`), y lectura de
  líneas de fichero en `SutInfoDTO.readLines`.
- **Constantes reexportadas** que repiten otras: `CostCalculator.COMPUTE/STORAGE/BROWSER/COI/IDLE/OVERSUBSCRIPTION` (copias de
  `CostItemDTO` y `VmCost`), `ExecutionMeasurements.COI_SETUP/COI_TEARDOWN/COI_TJOB` (copias de `Phase` y `UsageCsvReader`) y
  `VmCost.OVERSUBSCRIPTION`. Solo las usan los tests.

### 3.2 Tipos débiles: cadenas y arrays posicionales
- **Las fases viajan como `String`** dentro del dominio (`Load.phase`, `Slice.coiPhase`, `Window.phaseAt`, comparaciones como
  `TEST_EXECUTION.equals(l.phase)`), aunque ya existe el enum `Phase`. Además `Phase.fromLabel`, `Phase.order()` y
  `Phase.isCoi()` **no se usan en ningún sitio**.
- **`kind` y `object` son `String`** con constantes (`AlternativeDTO.KIND_*`, `CostItemDTO.OBJECT_*`), y `MetaDTO` vuelve a
  listarlos a mano.
- **`Timeline.peak(String resource)`**: si se escribe mal `"cpu"`, el `default` devuelve la memoria sin avisar.
- **Arrays posicionales**: `Window.bounds` (`double[4]`), `TJobMetrics(double[] bounds)`, `TJobMetrics.toArray()` → `Double[6]`
  → `GraphNodeDTO(Double[] measured)`, `ContainerUsageDTO(double[] cpuMem)`, `TimelineBuilder.timeRange()` (`double[2]`), los
  picos `double[2]` de `TJobMetricsCalculator`, `stats double[4]` en `usageOf`, `families double[2]` en
  `OracleCloudPrices` y `AzurePrices.VM_SIZES` (`Object[][]` con casts `(Integer)`).
- **Claves concatenadas** que luego se vuelven a partir: `provider + "|" + region` en `VmCost` (y `split("\\|")`),
  `tjob + "|" + container` (cursores de `TimelineBuilder`), `object|tjob|phase` en `CostAccumulator`.
- **Centinela `NaN`** para "no hay COI" en `UsageData` (`coiSetupStart` ... `hasCoi()`).

### 3.3 Responsabilidades mal repartidas
- **`SutInfoDTO`** (un DTO, y la spec dice que los DTO no tienen lógica) lee variables de entorno y ficheros `.git`, y
  normaliza URLs: unas 150 líneas de lógica. `AppIcon` depende de él para saber cuál es el workspace.
- **`UsageProfileGenerator`** hace cuatro cosas: muestrear el timeline, construir el DTO raíz, cargar recursos e iconos y
  montar el HTML. Además tiene 3 sobrecargas de `generate` con 6 a 8 parámetros.
- **`AbstractPriceProvider`** (270 líneas) mezcla el Template Method con HTTP y JSON, la lectura en streaming de los ficheros
  de AWS, el parseo de números, las ayudas de reservas y las factorías de entradas. `AwsReservations` y `DeviceFarmPrices`
  llaman a sus estáticos.
- **`AzurePrices.parseReservations`** lee y reescribe el builder (`out.vms()` + `replaceVms`). Esos dos métodos existen solo
  para esto y hacen mutable lo que la spec presenta como "colección de ofertas".
- **`PriceCatalog`** es un valor y además se persiste a sí mismo (`load`/`save`), aunque ya existe `PriceCache`.
- **Configuración repartida en tres capas para cargar precios**: `PriceSource` (con `Builder` y un constructor heredado) crea
  un `PricingFetcher` en cada `load()`, y `PricingFetcher` crea un `PriceCache`. El caso "registro nulo" se trata en dos
  sitios. `systemPropertyRegions()` construye el registro estándar **con HTTP real** solo para listar los proveedores
  opcionales.
- **`UsageProfilerToolBox.browserTjobs`** es lógica del plan y está en `main`. Los `null` de "no hay plan" se comprueban en
  dos sitios (`planFile == null ? ... : ...`).
- **`UsageProfileMain`** llama a `System.exit(1)` dentro de `main` (no se puede probar) y usa `java.lang.System`
  calificado, resto de una antigua clase `System` del módulo. Lo mismo ocurre en `AppIcon` y `SutInfoDTO`.

### 3.4 Sobrecargas y API heredada que solo usan los tests
`CostCalculator.calculate(timeline, catalog)`, `ExecutionGraphBuilder.build(plan, metrics)`, `GraphNodeDTO(…, measured)`,
`UsageProfileDTO(…, graph)`, `UsageProfileGenerator.generate` (×3), `UsageProfileGenerator.icons(providers, kinds)`,
`AwsPrices.parseEc2(offer, region, out)`, `PricingFetcher()` / `PricingFetcher(HttpGet)` / `fetchOrLoad(azure, aws, …)` /
`PricingFetcher.split`, `PriceSource(azure, aws, cache, hours)`, `ProviderRegions.of(azure, aws)`,
`AbstractPriceProvider.readOffer(in, filter)` y `PriceCatalog.VmOffer` sin reservas.

### 3.5 Otros detalles
- `UsageCsvReader.addRecord` trata como `sample` cualquier `kind` desconocido, sin avisar.
- `ExecutionPlanReader.PlanNode` tiene campos públicos mutables.
- `IbmCloudPrices` usa `IOException` para el control de flujo de cada perfil (aceptable: se deja).
- `AzurePrices.items` convierte una `List` en `JsonNode[]` sin motivo.

---

## 4. Diseño objetivo

```
giis.retorch.profiling
├── main                       UsageProfileMain (CLI: único que lee System.getProperty/getenv)
│                              UsageProfileApi  (fachada fluida; sustituye a UsageProfilerToolBox + UsageProfileRequest)
├── shared                     ProfilingException, ProfilingUtil, JsonUtil, ResourceUtil   (sustituye a utils)
└── usageprofile
    ├── measurement            ExecutionMeasurements (fachada), Timeline, Slice, Load, TJobMetrics
    │                          + package-private: UsageCsvReader, UsageData (Window, CoiWindow, Sample, ContainerInfo),
    │                            TimelineBuilder, TJobMetricsCalculator
    ├── plan                   ExecutionPlan (valor + Null Object + browserTjobs), ExecutionPlanReader, ExecutionGraphBuilder
    ├── cost                   CostCalculator + package-private: IAlternativeCost, VmCost, ContainerCost,
    │                            BrowserServiceCost, CostContext, CostAccumulator
    ├── pricing                IPriceProvider, IHttpClient, AbstractPriceProvider (solo HTTP/JSON + factorías),
    │                          PriceCatalog, PriceCache, PricingFetcher, PriceSource, PriceProviderRegistry, ProviderRegions
    ├── pricing.providers      PriceProviderFactory, AzurePrices, AwsPrices, DeviceFarmPrices, OracleCloudPrices,
    │                          IbmCloudPrices + package-private: AwsOfferReader, AwsReservations, Reservations
    ├── report                 UsageProfileGenerator (solo monta el HTML), AppIcon, SutDetector
    │                          + package-private: TimelineSampler, PageResources (recursos, scripts, i18n, iconos), SvgText
    └── dto.{cost,measurement,plan,report}   DTOs sin lógica; enums AlternativeKind y CostObject con @JsonValue
```

Dependencias permitidas (sin ciclos): `main → report, cost, plan, measurement, pricing, pricing.providers`;
`pricing.providers → pricing`; `report, cost, plan, measurement → dto`; todos `→ shared`. `pricing` no conoce
`pricing.providers`: el registro estándar lo monta `main` con `PriceProviderFactory`.

Uso esperado:

```java
new UsageProfileApi("plan", usageCsv)
        .setPrices(new PriceSource(PriceProviderFactory.standard(IHttpClient.standard()))
                .setRegions("azure", azureRegions).setRegions("aws", awsRegions)
                .setCacheFile(cache).setMaxAgeHours(24))
        .setExecutionPlan(planJson)              // opcional; null o fichero inexistente = sin grafo
        .setBrowserResourcePattern("browser")    // opcional
        .setAppIcon(svgPath)                     // opcional
        .generate(outputHtml);                   // lanza ProfilingException
```

---

## 5. Fases

Reglas para todas las fases:
- Cada fase es un commit (o PR) que compila y pasa `mvn test -pl retorch-profiling -am` **y** la comparación con los ficheros
  de referencia de la fase 0.
- Cada fase actualiza en el mismo cambio las specs de los paquetes que toca (regla de `CLAUDE.md`), y añade o quita filas de
  `.claude/specs/README.md` cuando aparece o desaparece un paquete.
- Todo fichero Java nuevo lleva la cabecera GIIS. Solo Java 8: nada de `var`, `List.of` ni records.
- Sin cambios de comportamiento salvo los que se indican como tales.

### Fase 0: red de seguridad y specs al día (HECHA)
1. **Ficheros de referencia** (patrón `bmk` de tdrules): un test genera, a partir de los fixtures actuales (`usage.csv`,
   `usage-containers.csv`, `usage-browsers.csv`, `real-run.csv` + `executionplan.json` + un catálogo fijo), el JSON embebido
   (`UsageProfileDTO`) y el `PriceCatalog` resultante de las respuestas enlatadas (Azure, AWS, Oracle, IBM). Los guarda en
   `src/test/resources/usageprofile/bmk/*.json`. A partir de aquí, cualquier diferencia hace fallar el test (se escribe la
   salida real en `target/` para poder compararla).
2. **Mover los datos de test** de `src/test/java/giis/retorch/profiling/testdata/usageprofile` a
   `src/test/resources/usageprofile/inp`, y quitar el `<exclude>**/testdata/**</exclude>` de surefire (`pom.xml`).
3. **Poner las specs al día con el código actual** (ver §7) antes de refactorizar nada.

Specs: `measurement.md`, `report.md`, `main.md`, `cost.md`, `plan.md` (rutas de los fixtures).

### Fase 1: paquete `shared` (HECHA)
- `ProfilingException extends RuntimeException`: constructores `(String)`, `(String, Throwable)` y `(Throwable)`, como
  `LoaderException`.
- `ProfilingUtil` (constructor privado que lanza `IllegalStateException("Utility class")`): `isBlank`, `firstNonBlank(String...)`,
  `trimToNull`, `lower(String)` (con `Locale.ROOT`), `immutableCopy(List)`, `round(double, decimals)`, `fmt(double)` (el actual
  `CostContext.fmt`), `splitCsv(String)` (el actual `ProviderRegions.split`) y `workspace(Map env)`.
- `JsonUtil`: un único `ObjectMapper` compartido, más `read(Path/InputStream, Class)`, `tree(...)`, `toJson(Object)` y
  `writePretty(File, Object)`.
- `ResourceUtil.read(String classpathName)`: el actual `UsageProfileGenerator.resource`. Lanza `ProfilingException` si no existe.
- Borrar `utils.CsvConstants`: `tjobname` y `;` pasan a ser constantes privadas de `UsageCsvReader`, junto a `COLUMNS`, que
  ya es el contrato.
- Sustituir todas las repeticiones de §3.1 y quitar el `java.lang.` de `java.lang.System`.

Notas: `ProfilingException` aún no se usa en los lectores ni en los precios (siguen con `IOException`); se adopta en la fase 7, con la
fachada. `AppIcon` y `SutInfoDTO` aún leen el entorno (fase 7). `ProviderRegions.split` y `PricingFetcher.split` se mantienen
delegando en `splitCsv` hasta la fase 5.

Specs: `utils.md` se convierte en `shared.md` (y se cambia la fila del README); `measurement.md` (constantes del CSV).

### Fase 2: tipos del dominio (HECHA)
- **`Phase` dentro del dominio**: `Load.phase`, `Slice.coiPhase` y `Window.phaseAt` devuelven `Phase`. Solo se pasa a texto al
  crear `CostItemDTO`, o bien `Phase` lleva `@JsonValue label()` y `CostItemDTO.phase` pasa a ser `Phase`; el JSON queda igual
  y la fase 0 lo comprueba. Se borran `fromLabel`, `order()` e `isCoi()` (no se usan).
- **Enums `AlternativeKind {VM, CONTAINER, BROWSER_SERVICE}` y `CostObject {COMPUTE("compute"), …}`** con `@JsonValue`.
  `MetaDTO` se construye con `values()` y desaparecen `KIND_*` y `OBJECT_*`.
- **`Timeline`**: `peakCpu()`, `peakMemGb()` y `peakDiskGb()` sustituyen a `peak(String)`.
- **Fuera los arrays posicionales**: `Window` con `setupStart`, `execStart`, `teardownStart` y `teardownEnd`; `UsageData.CoiWindow`
  (o `null`) en lugar de los 4 `NaN`; `TJobMetrics` con constructor de campos con nombre y sin `toArray()`; `ContainerUsageDTO`
  con parámetros con nombre; `AzurePrices.VM_SIZES` como lista de una clase `VmSize(name, vcpu, memGb)`; Oracle con una clase
  `FamilyPrice(ocpu, gb)`.
- **Claves**: `TimelineBuilder` guarda los cursores en `Map<String, Map<String, int[]>>` (o un cursor por cada `List<Sample>`);
  `VmCost` agrupa las ofertas con `LinkedHashMap<String, Map<String, List<VmOffer>>>` en lugar de concatenar y partir;
  `CostAccumulator` usa una clave de tres niveles o una clase `ItemKey` con `equals`/`hashCode`.
- Quitar las constantes reexportadas de §3.1 (los tests pasan a usar los enums).
- **Cambio de comportamiento (hecho, con test):** `UsageCsvReader` rechaza un `kind` desconocido con `IOException` en lugar de
  tratarlo como `sample` (pasa a `ProfilingException` en la fase 1).
- `TJobMetrics.toArray()` se eliminó en la fase 3.

Specs: `dto-measurement.md`, `dto-cost.md`, `dto-report.md` (`MetaDTO`), `measurement.md`, `cost.md`.

### Fase 3: plan y grafo (HECHA)
- `ExecutionPlan` (valor inmutable): `nodes()`, `isPresent()`, `browserTjobs(pattern)` (traído desde `UsageProfilerToolBox`),
  y `ExecutionPlan.none()` como Null Object. Con eso desaparecen los dos `planFile == null ? …`.
  `ExecutionPlanReader.read(Path)` devuelve `ExecutionPlan`, y un `Path` nulo o inexistente da `none()`.
- `PlanNode` inmutable (`@JsonCreator`, listas no modificables).
- `ExecutionGraphBuilder.build(ExecutionPlan, metrics, containers)`: una sola firma.
- `GraphNodeDTO`: un único constructor con parámetros con nombre (`startSec`, `setupSec`, `execSec`, `teardownSec`,
  `peakCpu`, `peakMemGb` como `Double`, sin el `Double[] measured`). `ExecutionGraphBuilder` lo rellena desde `TJobMetrics`, o
  con `null` si no hay medidas. Así el DTO no depende de `measurement`. Las listas se copian como no modificables, y
  `ExecutionGraphDTO.nodes` también.

Specs: `plan.md`, `dto-plan.md`, `main.md` (`browserTjobs` sale de `main`).

### Fase 4: coste (HECHA)
- `AlternativeCost` pasa a llamarse `IAlternativeCost`. `CostCalculator` guarda `List<IAlternativeCost>` en orden (VM, contenedor,
  navegador) y ejecuta un único bucle: `alternatives.addAll(s.calculate(ctx, sorted(alternatives)))`, con la ordenación final.
  Es equivalente a lo actual porque la ordenación es estable y las dos primeras estrategias no miran `existing`.
- Una sola firma: `calculate(Timeline, PriceCatalog, Set<String> browserTjobs)`; `null` no se acepta (los tests pasan `TestFixtures.NO_BROWSERS`).
- `CostContext.fmt` se sustituye por `ProfilingUtil.fmt` en la fase 1 (aún no hecha, por eso sigue en `CostContext`). `COI` e `IDLE` quedan como constantes de `VmCost`; los tests usan
  esas o el enum.

Specs: `cost.md`.

### Fase 5: precios (HECHA)
> Desviaciones: `PriceSource` gana `regions()` (solo lectura, lo usan los tests); `PricingTests` se parte: los tests de proveedores van a `pricing.providers` y los de caché y `PriceSource` a `PriceCacheTests` (pricing); `TestFixtures` gana `azureAws(azure, aws)` y `smallCatalogBuilder(vm)`; `CatalogBenchmarkTests` escribe con `JsonUtil.writePretty` (mismo JSON que el antiguo `save`). `AzurePrices.parseReservations` ahora devuelve el mapa por SKU y `parseVms` lo recibe. Los ficheros `bmk/` no se regeneraron.
1. **Adelgazar `AbstractPriceProvider`** (composición en vez de herencia):
   - `AwsOfferReader` (package-private, en `pricing.providers`): `readOffer`, `readProducts`, `readOnDemandPrices`,
     `firstUsdPrice`, `attr` y `USAGE_TYPE`. Lo usan `AwsPrices`, `DeviceFarmPrices` y `AwsReservations`.
   - `Reservations` (package-private): `termYears`, `addCheapest` y `sortByTerm`.
   - `number(text, fallback)` va a `ProfilingUtil.parseNumber`.
   - En la base quedan solo `id/name/describe`, el `fetch` final con `collect` abstracto, `open/readJson/pages` y las factorías
     `vm/container/storage/browser` (todos `protected`).
2. **Azure sin `replaceVms`**: se piden primero las reservas, se guardan en un `Map<sku, List<ReservationOptionDTO>>` y se
   añaden las VMs ya con sus reservas. Se borran `PriceCatalog.Builder.vms()` y `replaceVms()`.
3. **Persistencia en `PriceCache`**: `PriceCatalog.load/save` pasan a `PriceCache` (con `JsonUtil`). `PriceCatalog` queda como
   valor puro.
4. **`PriceSource` fluido**: `new PriceSource(registry).setRegions(id, csv).setCacheFile(path).setMaxAgeHours(h)` y
   `setRegionsFromSystemProperties(Properties)`, que recibe las propiedades y no lee `System`. El registro es obligatorio, así
   que desaparecen las ramas `registry == null`. `load()` usa `PricingFetcher`.
5. **Quitar la API heredada** de §3.4 (`PriceSource(azure, aws, …)`, `fetchOrLoad(azure, aws, …)`, `PricingFetcher.split`, los
   constructores de `PricingFetcher` sin registro y `ProviderRegions.of`). Sus tests usan la forma genérica.
6. **Interfaces y paquetes**: `PriceProvider` pasa a `IPriceProvider` y `HttpGet` a `IHttpClient` (`IHttpClient.standard()`).
   Los proveedores concretos, `AwsOfferReader`, `AwsReservations` y `Reservations` pasan a `pricing.providers`.
   `PriceProviderFactory.standard(IHttpClient)` sustituye a `PriceProviderRegistry.standard`. El registro solo registra y
   calcula `regionsKey`, y su salida no cambia (la fase 0 compara la clave).
7. `AzurePrices.items` devuelve `List<JsonNode>`.

Specs: `pricing.md` (se reescriben las secciones de diseño, la receta para añadir un proveedor y la API pública); nuevo
`pricing-providers.md` + fila en el README; `main.md`.

### Fase 6: informe (HECHA)
- **`SutInfoDTO` queda como DTO puro** (`name`, `url`, `branch`, `none()`). La detección y la normalización van a
  `report.SutDetector` (`detect(Map env, Path workspace)`). `AppIcon.detect` usa `ProfilingUtil.workspace(env)`.
- **Repartir `UsageProfileGenerator`**:
  - `TimelineSampler` (package-private): el actual `sample(...)`, con un máximo de 600 puntos.
  - `PageResources` (package-private): `appScripts()`, `translations()`, `iconFiles(list)`, `icons(providers, kinds, appSvg)` y
    `favicon()`.
  - `SvgText`: una sola limpieza (`clean` + `oneLine`) que usan `AppIcon` y los iconos.
  - `UsageProfileGenerator.generate(UsageProfileDTO data, String appIconSvg, Path output)`: una única firma que solo rellena
    los marcadores (el orden actual se mantiene: `/*DATA*/` el último). Quien construye el `UsageProfileDTO` es la fachada de
    `main`, o un método estático `UsageProfileGenerator.data(...)` si conviene dejarlo en `report`.
- `UsageProfileDTO`: un solo constructor (`sut` obligatorio, `SutInfoDTO.none()` si no se conoce).

Specs: `report.md` (API pública: `UsageProfileGenerator`, `AppIcon`, `SutDetector`), `dto-report.md`.

Notas de la fase 6 (desviaciones): se eligió `UsageProfileGenerator.data(...)` estático (no la fachada) para construir el DTO; `PageResources` incluye además `appScript()` e `inlineScript`; `PageResources.icons` solo tiene la firma de 3 argumentos; `SvgText.clean` quita BOM, prólogo, DOCTYPE y comentarios iniciales y deja una línea, y `AppIcon.clean` solo añade la comprobación de raíz `svg`; los tests de `SutInfoDTO` pasaron a `report.SutDetectorTests` y se añadió `TimelineSamplerTests` (124 tests); los JSON de referencia no cambiaron.

### Fase 7: fachada y CLI (HECHA)
- `UsageProfileApi` (fluida, al estilo de `OaSchemaApi` y `SeleManager`) sustituye a `UsageProfilerToolBox` y
  `UsageProfileRequest`: constructor `(planName, usageCsv)`, los métodos `setPrices(PriceSource)`, `setPrices(PriceCatalog)`,
  `setExecutionPlan`, `setBrowserResourcePattern` (texto en blanco = `browser`) y `setAppIcon`, y por último `generate(outputHtml)`.
  Valida con `ProfilingException` (por ejemplo, si no hay precios) y envuelve las `IOException`.
- `UsageProfileMain`:
  - `static int run(String[] args, Properties sysProps, Map<String, String> env)`, que se puede probar; `main` solo hace
    `System.exit(run(...))` cuando el resultado es distinto de 0.
  - Es el **único** sitio que lee `usageprofile-browser-resources`, `usageprofile-app-icon` y `usageprofile-regions-<id>`, y las
    variables de entorno, y se lo pasa a la fachada.
  - Captura `ProfilingException`: registra el error y devuelve 1. La salida para el script de Jenkins no cambia (sigue siendo
    distinta de 0), pero el log queda más limpio.
- **Cambio de comportamiento para quien use la librería** (la CLI no cambia): la propiedad `usageprofile-browser-resources` ya no
  se lee al crear la petición, sino en `UsageProfileMain`. La spec lo dejará escrito.

Specs: `main.md` (se reescribe), `report.md` y `cost.md` (referencias a `UsageProfilerToolBox`).

Notas de la fase 7 (desviaciones): las constantes `BROWSER_RESOURCES_PROPERTY`, `DEFAULT_BROWSER_RESOURCES` y `APP_ICON_PROPERTY` viven en `UsageProfileApi`; `AppIcon.detectAndRead()` y `SutDetector.detect()` (sin argumentos) se eliminaron y `SutDetector.detect(env)` es la nueva sobrecarga; el entorno por defecto de la fachada es un mapa vacío (el workspace es entonces el directorio actual); `UsageProfileMainTests` usa una caché de precios recién escrita con `JsonUtil.writePretty` (sin red) y `UsageProfileApiTests` sustituye a `UsageProfileRequestTests`; los tests de `AppIconTests` y `UsageProfileGeneratorTests` pasaron a la API fluida (131 tests); los ficheros `bmk` no cambiaron.

### Fase 8: tests (HECHA)
- `Base` (en `giis.retorch.profiling`) sustituye a `TestFixtures`: rutas `INP`, `BMK` y `OUT = target`, `assertBenchmark(name,
  actual)` (escribe en `target/` y compara sin `\r`), `timeline()`, `smallCatalog()`, `embeddedJson(html)`… Los tests heredan de
  ella.
- Borrar los tests que solo cubrían sobrecargas eliminadas y pasar las comprobaciones de propiedades de sistema de
  `UsageProfileRequestTests` a `UsageProfileMainTests` (usando `run(args, props, env)`, sin tocar `System`).
- Tests nuevos: `ProfilingUtilTests`, `SutDetectorTests` (el actual `SutInfoTests`), `TimelineSamplerTests`,
  `ExecutionPlanTests.browserTjobs`, y `UsageCsvReader` con `kind` desconocido si se adopta el cambio de la fase 2.
- Pasar el perfil `-Pjs-tests` (smoke de la página) al final, para confirmar que el HTML sigue funcionando.

> Desviaciones: `TestFixtures` se absorbió en `Base` (sus ayudas y `DATA` -> `TEST_PATH_INPUT`, todo `public static`); los tests la importan de forma estática en vez de heredar (viven en paquetes distintos y algunos ya usan reglas propias). Se quitó el `ObjectMapper` duplicado de tres tests (usan `Base.MAPPER`) y dos imports sin uso. Los tests nuevos de la lista ya existían (`ProfilingUtilTests`, `SutDetectorTests`, `TimelineSamplerTests`, `ExecutionPlanTests.browserTjobs`, `kind` desconocido en `ExecutionMeasurementsTests`). Total 131 tests; `-Pjs-tests` pasa; los `bmk/` no se regeneraron.

Specs: la sección *Tests* de cada spec tocada.

### Fase 9: cierre (HECHA)
- Revisar todas las specs de `profiling/` frente al código (API pública, paquetes, tests y fixtures) y el índice del README.
- Javadoc: quitar referencias antiguas y dejar comentarios breves al estilo de tdrules y selema.
- `mvn test` desde la raíz (comprobar también que los tests de contrato de orchestration siguen en verde).
- Medir: líneas de main antes y después, clases públicas e instancias de `ObjectMapper` (objetivo: 1).

---

## 6. Riesgos y cómo se controlan

| Riesgo | Control |
|---|---|
| Cambiar sin querer el JSON de la página (enums, orden, `null` del grafo) | Ficheros de referencia de la fase 0 en cada fase, más `-Pjs-tests` |
| Invalidar las cachés de precios de los agentes | `regionsKey` y el JSON del catálogo están en las referencias; `SCHEMA_VERSION` no se toca |
| Romper la API Java para quien use `retorch-profiling` como librería | Es un cambio incompatible (ver §8, decisión 1); la CLI no cambia |
| Ciclos de paquetes al separar `pricing.providers` | La regla de dependencias de §4; el registro estándar se monta en `main` |
| Spec y código desfasados | Cada fase incluye su lista de specs; la fase 9 lo revisa todo |

---

## 7. Desajustes entre spec y código encontrados (se corrigen en la fase 0)

1. **Logo de la aplicación (`AppIcon`)**: falta en las specs. No aparecen `report.AppIcon` ni `SvgText`,
   `UsageProfileRequest.appIcon`, la propiedad `usageprofile-app-icon` (que solo menciona el javadoc de `UsageProfileMain`), la
   sobrecarga `generate(..., appIconSvg, output)`, la clave `"app"` del JSON de iconos ni `AppIconTests`. Además, `report.md`
   dice que `UsageProfileGenerator` es "la única clase pública" del paquete, y `AppIcon` también lo es.
2. **Disco global**: `measurement.md` no describe `Slice.globalDiskGb` (cada imagen distinta se cuenta una sola vez entre
   todos los TJobs). Tampoco dice que `peak("disk")` y la serie `diskGb` del timeline usan ese disco global, ni menciona
   `GlobalDiskTests`.
3. **`UsageProfilerToolBox`**: su javadoc habla de las sobrecargas `generateUsageProfile` "deprecated", y `main.md` dice que se
   eliminaron (cosa que sí ocurrió).
4. **`cost.md`** dice que `browserTjobs` son ids "(upper case)", pero el código no distingue mayúsculas y minúsculas: los pasa
   a minúsculas.
5. **`plan.md` y `measurement.md`** dan las rutas de los fixtures en `src/test/java/.../testdata`. Cambiarán en la fase 0.

---

## 8. Decisiones del usuario

Resueltas: se rompe la API Java pública (`UsageProfilerToolBox` pasó a `UsageProfileApi`), se usa el prefijo `I` en las
interfaces (`IPriceProvider`, `IHttpClient`, `IAlternativeCost`, ya aplicado) y se rechazan los `kind` desconocidos del CSV.
Los nombres de las secciones anteriores sin `I` son los antiguos.

Original:

1. **¿Se puede romper la API Java pública?** El único consumidor conocido es la CLI (el Jenkinsfile descarga
   `retorch-profiling-cli.jar`). El plan da por hecho que sí, igual que se hizo con `generateUsageProfile`. Si no, las fases 5 y
   7 dejan las clases antiguas como adaptadores `@Deprecated` durante una versión.
2. **Rechazar `kind` desconocidos en el CSV** (fase 2): hoy se tratan como muestras sin avisar.
3. **Prefijo `I` en las interfaces** (fases 4 y 5): es la convención de tdrules y selema, pero `retorch-orchestration` no la
   usa. Si se prefiere la coherencia dentro de RETORCH, se mantienen los nombres actuales y se aplica el resto de la fase.

---

## 9. Lista de comprobación por fase

- [ ] Compila con Java 8 y `mvn test -pl retorch-profiling -am` en verde
- [ ] Ficheros de referencia (JSON de la página y catálogo) idénticos
- [ ] Specs de los paquetes tocados actualizadas, y el README si cambian los paquetes
- [ ] Cabecera GIIS en los ficheros nuevos
- [ ] Contratos de §1 sin cambios (CLI, propiedades, CSV, plan, JSON y caché)
- [ ] Ni código muerto ni sobrecargas que solo usen los tests

---

## 10. Resultado

Medido contra `38e85ae` (el commit anterior a la fase 0) y el árbol actual.

| Medida | Antes | Ahora |
|---|---|---|
| Líneas de Java en `src/main/java` | 4253 (52 ficheros) | 4507 (64 ficheros) |
| Tipos públicos (`public class/interface/enum`) en main | 39 | 47 |
| `new ObjectMapper()` en main | 6 | 1 (`shared.JsonUtil`) |
| Clases de test (ficheros en `src/test/java`, con `Base`) | 17 | 23 (22 `*Tests` más `Base`) |
| Métodos `@Test` en Java | 100 | 131 |
| Total de Maven (`mvn test`, retorch-profiling) | no medido al empezar (100 métodos `@Test`) | 131, 0 fallos |
| Líneas de Java en `src/test/java` | 2682 | 3453 |

Verificación de la fase 9: `mvn -o test` desde la raíz en verde (annotations, orchestration 84 tests, profiling 131) y
`mvn -o test -pl retorch-profiling -am -Pjs-tests` en verde (smoke test con axe: 0 violaciones). Los benchmarks pasan sin
`-Dbmk.update`. Las specs de `profiling/` y las filas del README coinciden con los paquetes existentes. El código principal
crece porque se separaron paquetes y se añadieron tipos (DTO, estrategias, `shared`), a cambio de quitar la duplicación y
las instancias sueltas de `ObjectMapper`.
