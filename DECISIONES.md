# Registro de decisiones — DS-FS-20261203-ahxh
Inicio: 2026-12-04 21:37 (UTC−5) · Fin de la Parte 1: 2026-12-04 23:16 (UTC−5) · Fin: 2026-12-04 23:52 (UTC−5)

## Supuestos
| # | Supuesto | Por qué lo asumí | Qué cambiaría si es falso |
|---|---|---|---|
| S-01 | Todo el código va en inglés, incluidos los nombres de los campos JSON (`sourceAccount`, `amount`, `code`, `fields`, `nextCursor`...) y de los query params (`sourceAccount`, `limit`). Se conservan del enunciado la ruta `/v1/transferencias`, los encabezados `X-Cliente-Id` e `Idempotency-Key` y los valores de códigos y estados (`SALDO_INSUFICIENTE`, `APLICADA`...). | Un solo idioma en todo lo técnico evita mezclar español e inglés entre el código, los DTO y el JSON, y hace que un campo se llame igual en Java, en la respuesta y en los errores de validación. La ruta, los encabezados y los valores de códigos y estados se conservan porque son lo que el cliente y la pantalla usan para tomar decisiones. | Un cliente construido con los nombres JSON del enunciado (`cuentaOrigen`...) recibiría 400; habría que volver a mapearlos con `@JsonProperty`. |
| S-02 | Puertos locales: PostgreSQL 5434, API 8081, web 4201. | Los puertos por defecto (5432, 8080, 4200) suelen estar ocupados en un equipo de desarrollo. | Se cambian en `docker-compose.yml`, `application.yml` y `environment.ts`. |
| S-03 | Las transferencias históricas de 4.1 se cargan tal cual, sin revalidarlas. | En hora de Colombia, C-1001 aplicó 5,1M el 1 de diciembre (T-0003 es 2026-12-02T01:30Z, o sea 20:30 del 1 de diciembre en Colombia), más que el límite de 5M; en UTC ese día suma 4,3M, así que el sistema anterior probablemente calculaba el día en UTC. El histórico es un hecho y la regla aplica a transferencias nuevas. | T-0003 se marcaría para revisión; la regla no cambia. |
| S-04 | Los saldos de 4.1 son los saldos actuales y no se recalculan desde el histórico. | La tabla los entrega como el estado de las cuentas. | Un proceso de conciliación recalcularía los saldos. |
| S-05 | Las 400.000 transferencias sintéticas son del cliente E-9001, aplicadas, repartidas entre las demás cuentas activas, terminan antes del día actual y no modifican saldos. | Son histórico para medir rendimiento; tocar saldos o el límite de hoy alteraría las pruebas funcionales. | Se ajusta `generate-transfers.sql`. |
| S-06 | Una cuenta de origen propia pero bloqueada responde 422 `CUENTA_ORIGEN_NO_DISPONIBLE`. | El enunciado exige que ambas cuentas estén disponibles, pero el contrato solo trae el código para el destino. | Se cambia el código en `ErrorResponse.rejectionCode`. |
| S-07 | Sin `X-Cliente-Id` se responde 401 `NO_AUTENTICADO`. | El contrato no define el caso y sin cliente no se puede autorizar nada. | Con autenticación real lo resolvería el filtro de seguridad. |
| S-08 | Repetir una intención que fue rechazada devuelve el mismo 422. | El contrato pide "la misma respuesta original" y la original fue un 422. | Se respondería 200 con la transferencia rechazada. |
| S-09 | Las transferencias entre cuentas propias cuentan para el límite diario. | El glosario suma "las transferencias aplicadas desde todas sus cuentas", sin excepciones. | Se excluirían en `sumAppliedAmount`. |
| S-10 | El GET devuelve solo las transferencias enviadas desde la cuenta (`sourceAccount`), incluidas las rechazadas con su motivo. | El parámetro es la cuenta de origen y el histórico de la semilla incluye una rechazada. | Se agregaría un parámetro para incluir las recibidas. |
| S-11 | Un cursor que no existe devuelve una página vacía. | El cursor solo lo genera la API; un valor inventado no debe revelar nada. | Se respondería 400. |
| S-12 | El cliente web también reintenta cuando la conexión se corta sin respuesta (estado 0), además del timeout de 8 s y del 503. | En un celular con red inestable, un corte de conexión es el caso más común de "no recibir respuesta"; reintentar es seguro porque se reenvía la misma `Idempotency-Key`. | Se quita el estado 0 de `isRetryable`. |
| S-13 | La pantalla muestra sus propios textos en español según el `code` del error; el `message` de la API (en inglés) es para quien integra. | Los textos para el cliente final pertenecen a la interfaz, no al contrato técnico. | Se usaría el `message` de la API directamente. |

## Decisiones

### D-01 Java 17, Spring Boot 3.5 y Gradle
- **Tema:** stack
- **Contexto:** El enunciado exige Java 17+, Spring Boot 3 y WebFlux. Spring Initializr ya solo ofrece Spring Boot 4.
- **Alternativas consideradas:** (a) Spring Boot 4: más reciente, pero incumple el requisito. (b) Maven: igual de válido, pero más verboso para declarar el build. (c) Spring Boot 3.5.16 con Gradle Groovy y wrapper.
- **Decisión:** (c).
- **Por qué:** Cumple el stack exigido y cualquiera compila con `./gradlew` sin instalar Gradle.
- **Consecuencias y trade-offs:** Migrar a Spring Boot 4 queda como trabajo futuro.
- **Dónde se ve:** `IasAltamarBack/build.gradle`.

### D-02 Arquitectura hexagonal
- **Tema:** arquitectura
- **Contexto:** El corte lo revisarán arquitectura y seguridad, y lo extenderá un desarrollador junior.
- **Alternativas consideradas:** (a) Capas controller/service/repository: menos archivos, pero la lógica de negocio queda mezclada con Spring y SQL. (b) Hexagonal: el núcleo (dominio y casos de uso) no depende del framework y se prueba sin base de datos.
- **Decisión:** (b), con la estructura `core/domain`, `core/ports/input|output`, `core/usecase`, `adapters/entrypoint`, `adapters/repository` y `config`.
- **Por qué:** Separa las reglas del negocio de la infraestructura, cada capa tiene una sola responsabilidad y extender el corte significa agregar un puerto y su adaptador sin tocar el núcleo.
- **Consecuencias y trade-offs:** Hay más archivos por funcionalidad (puerto, adaptador, entidad).
- **Dónde se ve:** `IasAltamarBack/src/main/java/com/iasaltamar`.

### D-03 PostgreSQL con R2DBC
- **Tema:** datos
- **Contexto:** El servidor es reactivo, las transferencias concurrentes no pueden violar saldo ni límite diario y la consulta debe soportar 400.000 transferencias de una cuenta.
- **Alternativas consideradas:** (a) H2 en modo R2DBC: no requiere instalación, pero sus bloqueos y su SQL difieren de un motor de producción, así que las pruebas de concurrencia no serían confiables. (b) PostgreSQL con R2DBC: bloqueo de filas con `SELECT ... FOR UPDATE`, índices compuestos y el mismo motor del incidente.
- **Decisión:** (b), PostgreSQL 16 con `r2dbc-postgresql`.
- **Por qué:** Lo que hay que demostrar (concurrencia y rendimiento con volumen) depende del motor real.
- **Consecuencias y trade-offs:** Se necesita Docker para ejecutar la aplicación y las pruebas de integración (Testcontainers).
- **Dónde se ve:** `docker-compose.yml`, `application.yml`.

### D-04 Docker Compose para todo el corte
- **Tema:** operación
- **Contexto:** La base de datos debe levantarse localmente con un solo comando.
- **Alternativas consideradas:** (a) Compose solo con la base de datos. (b) Compose con base de datos, API y web.
- **Decisión:** (b): `docker compose up --build -d`.
- **Por qué:** Quien revise la prueba levanta el corte completo con un comando, sin instalar nada más que Docker.
- **Consecuencias y trade-offs:** El primer build tarda unos minutos porque descarga dependencias.
- **Dónde se ve:** `docker-compose.yml`, `IasAltamarBack/Dockerfile`, `IasAltamarFront/Dockerfile`.

### D-05 Angular 21 con componentes standalone
- **Tema:** stack
- **Contexto:** Se exige Angular 17+ para una pantalla que consume la API.
- **Alternativas consideradas:** (a) NgModules: enfoque anterior de Angular. (b) Componentes standalone, `environments` con `apiUrl` y nginx como proxy en el contenedor.
- **Decisión:** (b), Angular 21 con SCSS y Vitest.
- **Por qué:** Es el enfoque recomendado por Angular desde la versión 17: menos configuración y cada componente declara lo que usa.
- **Consecuencias y trade-offs:** En desarrollo el navegador llama a la API en otro puerto, por eso la API habilita CORS solo para `http://localhost:4201`; en el contenedor nginx sirve web y API en el mismo origen.
- **Dónde se ve:** `IasAltamarFront`, `CorsConfig`, `nginx.conf`.

### D-06 Modelo de dominio separado de la entidad de persistencia
- **Tema:** diseño
- **Contexto:** El enunciado pide dos entidades, Cuenta y Transferencia, y el núcleo no debe depender de Spring.
- **Alternativas consideradas:** (a) Una sola clase anotada con `@Table` usada en todas las capas: menos código, pero el dominio queda atado a Spring Data. (b) Modelo de dominio (`Account`, `Transfer`) y entidad de persistencia (`AccountEntity`, `TransferEntity`) con `fromDomain` y `toDomain`.
- **Decisión:** (b).
- **Por qué:** El dominio se prueba sin base de datos y la persistencia puede cambiar sin tocar las reglas.
- **Consecuencias y trade-offs:** Un mapeo por entidad.
- **Dónde se ve:** `core/domain/model`, `adapters/repository/account`, `adapters/repository/transfer`.

### D-07 Dinero como entero en pesos y fechas en UTC
- **Tema:** datos
- **Contexto:** El contrato define `monto` como entero en pesos y exige fechas ISO-8601 en UTC.
- **Alternativas consideradas:** (a) `BigDecimal` / `NUMERIC`: admite centavos que el contrato no usa. (b) `long` / `BIGINT` para dinero e `Instant` / `TIMESTAMPTZ` para fechas.
- **Decisión:** (b).
- **Por qué:** Enteros exactos sin redondeo, y un instante en UTC que se serializa como `2026-12-03T15:04:05Z`.
- **Consecuencias y trade-offs:** Admitir centavos en el futuro requeriría migrar las columnas de dinero.
- **Dónde se ve:** `schema.sql`, `Account`, `Transfer`.

### D-08 Id numérico en base de datos, formato `T-0001` en la API
- **Tema:** datos
- **Contexto:** Los ids del enunciado tienen formato `T-0001` y habrá más de 400.000 transferencias.
- **Alternativas consideradas:** (a) Guardar el texto `T-0001` generado con `LPAD`: `LPAD(n, 4)` trunca los números de más de 4 dígitos y generaría ids repetidos. (b) UUID: rompe el formato del contrato. (c) Columna `BIGINT` autoincremental y formato `T-%04d` al responder.
- **Decisión:** (c).
- **Por qué:** La base genera el id de forma segura y el formato es solo presentación; `%04d` nunca trunca.
- **Consecuencias y trade-offs:** La API convierte el id en ambos sentidos.
- **Dónde se ve:** `schema.sql`, `data.sql`.

### D-09 La clave de idempotencia se guarda en la transferencia
- **Tema:** patrón
- **Contexto:** A 37 clientes se les aplicó una transferencia dos veces tras un corte de red; el cliente reintenta con la misma `Idempotency-Key`.
- **Alternativas consideradas:** (a) Una tabla aparte de idempotencia: una tabla y una escritura más por transferencia. (b) Caché con expiración (Redis): no es transaccional con el movimiento de dinero. (c) Columna `idempotency_key` en `transfers` con restricción `UNIQUE (client_id, idempotency_key)`.
- **Decisión:** (c). Las transferencias rechazadas también se guardan, con su motivo, para responder igual ante un reintento.
- **Por qué:** La clave y el movimiento de dinero se guardan en la misma transacción, y la base de datos impide un duplicado aunque falle el código.
- **Consecuencias y trade-offs:** La clave se conserva mientras exista la transferencia (más de las 24 h exigidas).
- **Dónde se ve:** `schema.sql`.

### D-10 Esquema y datos semilla con `schema.sql` y `data.sql`
- **Tema:** datos
- **Contexto:** Los datos de 4.1 deben quedar cargados al iniciar la aplicación.
- **Alternativas consideradas:** (a) Flyway: migraciones versionadas, pero agrega JDBC y más configuración a un servicio reactivo. (b) `ConnectionFactoryInitializer` con `schema.sql` y `data.sql`.
- **Decisión:** (b), con scripts idempotentes (`CREATE TABLE IF NOT EXISTS`, `ON CONFLICT DO NOTHING`).
- **Por qué:** Es lo más simple para este corte y reiniciar la aplicación no duplica ni borra datos.
- **Consecuencias y trade-offs:** En producción se migraría a Flyway para versionar cambios de esquema.
- **Dónde se ve:** `DatabaseConfig`, `schema.sql`, `data.sql`.

### D-11 Índices para el histórico y el límite diario
- **Tema:** rendimiento
- **Contexto:** El incidente del 30 de noviembre leyó 383.114 filas en una sola consulta.
- **Alternativas consideradas:** (a) Índice solo por cuenta de origen: igual ordena todas las filas de la cuenta. (b) `(source_account, created_at DESC, id DESC)` para leer el histórico por páginas y `(client_id, status, created_at)` para sumar lo aplicado en el día.
- **Decisión:** (b).
- **Por qué:** Con 400.000 transferencias, la primera página de 8800004417 se resuelve con `Index Only Scan` en 0,2 ms.
- **Consecuencias y trade-offs:** Inserciones un poco más lentas.
- **Dónde se ve:** `schema.sql`.

### D-12 Volumen sintético con un script SQL
- **Tema:** rendimiento
- **Contexto:** Se necesitan 400.000 transferencias de 8800004417 en 13 meses para medir rendimiento.
- **Alternativas consideradas:** (a) Llamar la API 400.000 veces: lento y bloqueado por el límite diario. (b) Un programa en Java: más código que mantener. (c) Un `INSERT ... SELECT` con `generate_series`.
- **Decisión:** (c): una transferencia cada 85 segundos durante unos 13 meses, con valores calculados a partir del número de fila.
- **Por qué:** Carga los datos en ~8 s, siempre produce los mismos datos y se puede ejecutar varias veces (borra antes las filas sintéticas).
- **Consecuencias y trade-offs:** No pasa por las reglas de negocio, lo cual es intencional para datos históricos.
- **Dónde se ve:** `IasAltamarBack/scripts/generate-transfers.sql`.

### D-13 Validación de entrada con `@Valid` en el DTO
- **Tema:** diseño
- **Contexto:** El 400 `DATOS_INVALIDOS` debe listar los campos inválidos con los nombres del contrato.
- **Alternativas consideradas:** (a) Validar a mano en el controller: más código y fácil de olvidar. (b) Bean Validation (`@NotNull`, `@Pattern`, `@Min`, `@Max`, `@Size`) en el DTO.
- **Decisión:** (b). El cuerpo del POST (`TransferDTO.CreateTransferRequest`) y los parámetros del GET (`TransferDTO.TransferHistoryFilter`) son DTO con sus validaciones; el controller solo recibe el DTO validado y llama al caso de uso. Los nombres Java y JSON son los mismos, así cada error de validación sale con el nombre del campo sin traducciones. Jackson no acepta decimales ni textos en `amount` (`accept-float-as-int` y `allow-coercion-of-scalars` en `false`).
- **Por qué:** Las reglas de formato quedan declaradas en un solo lugar y Spring las ejecuta antes de llegar al caso de uso.
- **Consecuencias y trade-offs:** Los errores de encabezados (`Idempotency-Key`) y los del cuerpo se reportan por separado.
- **Dónde se ve:** `TransferDTO`, `GlobalExceptionHandler`, `application.yml`.

### D-14 Reglas de negocio en el modelo y rechazo como `BusinessRuleException`
- **Tema:** diseño
- **Contexto:** Las reglas (cuentas distintas, ambas activas, saldo y límite diario) deciden el código 422, y una transferencia rechazada se guarda sin mover dinero.
- **Alternativas consideradas:** (a) Todas las validaciones en el caso de uso: el caso de uso crece y las reglas no se prueban aisladas. (b) Cada regla en la entidad dueña del dato (`Account.withdraw`, `Transfer.validateDifferentAccounts`, `Transfer.validateDailyLimit`), lanzando `BusinessRuleException` con su `RejectionReason`.
- **Decisión:** (b). El caso de uso valida en orden (misma cuenta, origen activo, destino activo, límite diario, saldo) y, si alguna regla falla, guarda la transferencia como rechazada con `onErrorResume`.
- **Por qué:** Cada regla vive con sus datos y se prueba sola; el caso de uso solo orquesta.
- **Consecuencias y trade-offs:** El orden de validación define qué código recibe el cliente cuando fallan varias reglas a la vez.
- **Dónde se ve:** `Account`, `Transfer`, `TransferUseCaseImpl`.

### D-15 Bloqueo pesimista con `SELECT ... FOR UPDATE`
- **Tema:** rendimiento
- **Contexto:** Un cliente puede transferir al mismo tiempo desde la app y el portal, incluso desde cuentas distintas; el saldo y el límite diario (que suma todas sus cuentas) nunca pueden violarse.
- **Alternativas consideradas:** (a) Bloqueo optimista con versión: con concurrencia obliga a reintentar y no protege el límite entre cuentas distintas. (b) `UPDATE ... WHERE balance >= monto`: protege el saldo pero no el límite diario. (c) Aislamiento `SERIALIZABLE`: correcto, pero hay que reintentar los fallos de serialización. (d) Bloquear con `FOR UPDATE` todas las cuentas del cliente más la de destino, ordenadas por número, dentro de una transacción `READ COMMITTED`.
- **Decisión:** (d).
- **Por qué:** Las transferencias del mismo cliente se procesan de a una, así la suma del día y el saldo siempre están actualizados; el orden fijo evita deadlocks. Probado con 16 transferencias simultáneas desde las dos cuentas de C-1001: se aplicaron exactamente 5M.
- **Consecuencias y trade-offs:** Las transferencias de un mismo cliente esperan su turno (milisegundos).
- **Dónde se ve:** `AccountRepository.lockForTransfer`, `TransactionAdapter`.

### D-16 Idempotencia: consulta de la clave después del bloqueo
- **Tema:** patrón
- **Contexto:** El reintento de una misma intención no puede aplicar la transferencia dos veces.
- **Alternativas consideradas:** (a) Buscar la clave antes de bloquear: dos reintentos simultáneos no la encontrarían y uno fallaría contra la restricción única. (b) Buscarla después de bloquear las cuentas.
- **Decisión:** (b). Misma clave y mismos datos (`isSameRequestAs`): se devuelve el resultado original (200, o el mismo 422). Misma clave con otros datos: 409 `IDEMPOTENCIA_CONFLICTO`.
- **Por qué:** El bloqueo hace que el reintento espere al original y encuentre su clave ya guardada. Probado con 10 reintentos simultáneos: un 201, nueve 200 y una sola transferencia.
- **Consecuencias y trade-offs:** Un 400 o 403 no se guarda, así que su reintento vuelve a evaluarse.
- **Dónde se ve:** `TransferUseCaseImpl.findOriginal`.

### D-17 Enmascaramiento y sin enumeración de cuentas
- **Tema:** seguridad
- **Contexto:** El número completo de una cuenta de tercero no puede salir del servidor, y las respuestas no deben revelar qué cuentas existen.
- **Alternativas consideradas:** (a) Enmascarar todas las cuentas: oculta también las propias, que el cliente ya conoce. (b) Enmascarar solo las de terceros (`XXXXXX3307`), según el glosario.
- **Decisión:** (b), en el caso de uso, antes de que el resultado llegue al controller. Un destino inexistente responde igual que uno bloqueado (`CUENTA_DESTINO_NO_DISPONIBLE`) y un origen ajeno o inexistente responde 403.
- **Por qué:** El controller nunca recibe el número completo de un tercero, y no se puede averiguar si una cuenta existe.
- **Consecuencias y trade-offs:** Un error de digitación en el destino recibe un mensaje genérico.
- **Dónde se ve:** `Transfer.maskDestination`, `TransferUseCaseImpl`.

### D-18 Formato de errores con `GlobalExceptionHandler`
- **Tema:** diseño
- **Contexto:** Todos los errores deben responder con el mismo formato: `{"code","message","fields"}`.
- **Alternativas consideradas:** (a) Armar el error en cada controller. (b) Un `@RestControllerAdvice` y un `ErrorResponse` con los códigos del contrato.
- **Decisión:** (b). Los rechazos de negocio se traducen a 422 con `ErrorResponse.fromRejection(motivo)`.
- **Por qué:** Un solo lugar define cómo se ve cada error.
- **Consecuencias y trade-offs:** `fields` siempre viene, vacío cuando no aplica.
- **Dónde se ve:** `GlobalExceptionHandler`, `ErrorResponse`.

### D-19 Reloj inyectable y día calendario de Colombia
- **Tema:** diseño
- **Contexto:** El límite diario se cuenta por día calendario de Colombia (UTC−5) aunque el servidor opera en UTC, y debe probarse.
- **Alternativas consideradas:** (a) `Instant.now()` directo: no se puede probar una hora concreta. (b) Un `Clock` inyectado.
- **Decisión:** (b). El caso de uso calcula el inicio del día con `TransferConstants.COLOMBIA_OFFSET` y `creadaEn` se guarda en segundos.
- **Por qué:** Las pruebas fijan la hora exacta y la respuesta coincide con el formato del contrato.
- **Consecuencias y trade-offs:** Ninguna relevante.
- **Dónde se ve:** `UseCaseConfig`, `TransferUseCaseImpl`.

### D-20 Pruebas del POST
- **Tema:** pruebas
- **Contexto:** Hay que demostrar reglas, idempotencia y concurrencia, que dependen de la base de datos.
- **Alternativas consideradas:** (a) Solo pruebas con mocks: no prueban los bloqueos. (b) Unitarias del modelo y del caso de uso, más integración HTTP con PostgreSQL real (Testcontainers).
- **Decisión:** (b): 34 pruebas, incluidas 10 solicitudes simultáneas con la misma clave y 16 simultáneas desde las dos cuentas de un cliente.
- **Por qué:** Cada regla del contrato tiene una prueba que la demuestra contra el motor real.
- **Consecuencias y trade-offs:** Las pruebas de integración requieren Docker.
- **Dónde se ve:** `IasAltamarBack/src/test`.

### D-21 Paginación con cursor (keyset) en lugar de offset
- **Tema:** rendimiento
- **Contexto:** La cuenta 8800004417 tiene 400.000 transferencias y el incidente del 30 de noviembre lo causó una consulta que traía todo el histórico.
- **Alternativas consideradas:** (a) `page` y `size` con `OFFSET` y un `COUNT(*)`: simple, pero cada página profunda recorre todas las filas anteriores y el conteo recorre la cuenta completa en cada consulta. (b) Cursor: la siguiente página empieza después de la última transferencia recibida, comparando `(created_at, id)`.
- **Decisión:** (b). El cursor es el id de la última transferencia de la página (`T-0003`) y se piden `limite + 1` filas para saber si hay otra página, sin contar el total.
- **Por qué:** El costo de cada página es el mismo sin importar la profundidad. Medido con 400.000 transferencias: la primera página responde en 20 ms y la página en la posición 390.000 en 31 ms (0,24 ms en la base de datos).
- **Consecuencias y trade-offs:** No se puede saltar a una página arbitraria ni mostrar el total de páginas; para un histórico que se recorre hacia atrás no hace falta.
- **Dónde se ve:** `TransferRepository.findFirstPage` y `findPageAfter`, `TransferPage`.

### D-22 Orden por fecha de creación y desempate por id
- **Tema:** datos
- **Contexto:** En los datos del enunciado el orden de los ids no coincide con el de las fechas (T-0006 se creó antes que T-0005).
- **Alternativas consideradas:** (a) Ordenar por id: más simple, pero muestra mal el histórico. (b) Ordenar por `created_at DESC, id DESC`.
- **Decisión:** (b). El id solo desempata transferencias creadas en el mismo segundo.
- **Por qué:** El contrato pide de la más reciente a la más antigua. Hay una prueba que lo demuestra.
- **Consecuencias y trade-offs:** El índice debe incluir ambas columnas en ese orden (D-11).
- **Dónde se ve:** `TransferRepository`, `idx_transfers_history`.

### D-23 Autorización y enmascaramiento del GET con las cuentas del cliente
- **Tema:** seguridad
- **Contexto:** Solo se consultan cuentas del cliente, y los destinos de terceros deben ir enmascarados.
- **Alternativas consideradas:** (a) Una consulta para autorizar y otra por cada transferencia para saber si el destino es propio. (b) Una consulta con las cuentas del cliente que sirve para las dos cosas.
- **Decisión:** (b). Si `sourceAccount` no está entre las cuentas del cliente se responde 403 (igual si no existe); los destinos que no están en ese conjunto se enmascaran.
- **Por qué:** Dos consultas por página en total, sin importar cuántas transferencias tenga.
- **Consecuencias y trade-offs:** Ninguna relevante: un cliente tiene pocas cuentas.
- **Dónde se ve:** `TransferUseCaseImpl.getTransfers`.

### D-24 Medición de rendimiento con k6
- **Tema:** pruebas
- **Contexto:** El enunciado exige p95 de hasta 300 ms en el POST y 200 ms en el GET, con 50 solicitudes concurrentes y los volúmenes de 4.1.
- **Alternativas consideradas:** (a) Gatling: potente, pero requiere un proyecto Scala/Java aparte. (b) JMeter: pesado de versionar (XML). (c) k6: un script JavaScript corto, con umbrales que hacen fallar la prueba si no se cumple el p95.
- **Decisión:** (c). Un escenario de 50 usuarios sobre el GET de 8800004417 (400.000 transferencias, primera y segunda página) y otro de 50 usuarios sobre el POST, repartido entre 4 clientes con claves de idempotencia distintas.
- **Por qué:** El resultado queda verificable con un comando. Medido: GET p95 45,78 ms y POST p95 145,56 ms, 99.077 solicitudes sin errores.
- **Consecuencias y trade-offs:** La medición se hizo en un equipo de desarrollo con todo en Docker; en producción se repetiría con datos y red reales. Los POST de un mismo cliente esperan su turno por el bloqueo (D-15), por eso el POST es más lento que el GET.
- **Dónde se ve:** `IasAltamarBack/perf/transfers-load.js`.

### D-25 Sesión simulada en el cliente
- **Tema:** diseño
- **Contexto:** La pantalla trabaja con el cliente C-1001 y sus cuentas propias; el enunciado no pide endpoints adicionales.
- **Alternativas consideradas:** (a) Un endpoint de sesión o de cuentas: es un endpoint más que el enunciado no pide. (b) Un `SessionService` con el cliente y sus dos cuentas, del que leen el interceptor, el formulario y el enmascaramiento.
- **Decisión:** (b).
- **Por qué:** Un solo lugar define la sesión; cambiarla por una autenticación real solo afecta ese servicio.
- **Consecuencias y trade-offs:** Los saldos no se muestran porque no hay endpoint que los entregue.
- **Dónde se ve:** `core/services/session.service.ts`.

### D-26 Interceptores HTTP para el cliente autenticado y los reintentos
- **Tema:** patrón
- **Contexto:** Todas las llamadas llevan `X-Cliente-Id`, y el cliente debe reintentar hasta 2 veces si no recibe respuesta en 8 s o recibe 503.
- **Alternativas consideradas:** (a) Agregar el encabezado y el reintento en cada método del servicio: se repite y es fácil de olvidar. (b) Dos interceptores funcionales: uno agrega `X-Cliente-Id` y otro aplica `timeout(8000)` y `retry` con 2 intentos y espera creciente (1 s y 2 s).
- **Decisión:** (b). El reintento reenvía la misma petición, así que la `Idempotency-Key` no cambia; los errores de negocio (4xx) no se reintentan.
- **Por qué:** Cada interceptor tiene una sola responsabilidad y aplica a todas las llamadas sin tocar el servicio.
- **Consecuencias y trade-offs:** En el peor caso el cliente espera unos 27 s antes de ver el error (3 intentos de 8 s más las esperas).
- **Dónde se ve:** `core/interceptors/client-id.interceptor.ts`, `core/interceptors/retry.interceptor.ts`.

### D-27 Una clave de idempotencia por intención de transferencia
- **Tema:** patrón
- **Contexto:** Si después de los reintentos no hay respuesta, el cliente puede volver a confirmar; esa segunda confirmación no puede aplicar la transferencia dos veces.
- **Alternativas consideradas:** (a) Una clave nueva en cada clic: un reenvío tras un corte duplicaría la transferencia. (b) Generar la clave (`crypto.randomUUID()`) al confirmar y conservarla en memoria mientras la intención siga sin respuesta y los datos no cambien.
- **Decisión:** (b). Se descarta la clave cuando llega cualquier respuesta del servidor o cuando el cliente cambia los datos.
- **Por qué:** Reenviar la misma intención devuelve el resultado original (200) en lugar de crear otra transferencia.
- **Consecuencias y trade-offs:** La clave no sobrevive a recargar la página, porque no se usa almacenamiento del navegador.
- **Dónde se ve:** `TransferPageComponent.idempotencyKeyFor`.

### D-28 Validación del cliente coherente con el servidor
- **Tema:** diseño
- **Contexto:** Las mismas reglas deben aplicarse en ambas capas.
- **Alternativas consideradas:** (a) Validar solo en el servidor: el cliente se entera tarde de errores evidentes. (b) Las mismas reglas en el formulario reactivo: cuenta de destino de 10 dígitos, monto entero de 1.000 a 3.000.000, descripción de máximo 60 caracteres sin caracteres de control y cuentas distintas.
- **Decisión:** (b). Si el servidor igual rechaza un campo, su error se muestra junto a ese campo; los demás errores (403, 409, 422) se muestran como mensaje general.
- **Por qué:** El cliente corrige antes de enviar, y el servidor sigue siendo la fuente de verdad.
- **Consecuencias y trade-offs:** Un cambio de regla debe hacerse en las dos capas; las constantes del cliente están juntas en `transfer.validators.ts`.
- **Dónde se ve:** `transfer.validators.ts`, `TransferFormComponent`.

### D-29 Protección de datos sensibles en la interfaz
- **Tema:** seguridad
- **Contexto:** El número completo de una cuenta de tercero no puede mostrarse y ningún dato de transferencias puede quedar en el navegador.
- **Alternativas consideradas:** (a) Confiar solo en el enmascaramiento del servidor. (b) Además, un pipe `maskedAccount` que muestra completas solo las cuentas de la sesión, y no usar `localStorage` ni `sessionStorage`.
- **Decisión:** (b). El campo de destino usa `autocomplete="off"` y se limpia después de una transferencia exitosa; el estado vive en signals en memoria.
- **Por qué:** Defensa en profundidad: si la API cambiara, la pantalla seguiría sin mostrar números de terceros.
- **Consecuencias y trade-offs:** Al recargar la página se pierde el comprobante, lo cual es aceptable porque queda en el historial.
- **Dónde se ve:** `shared/pipes/masked-account.pipe.ts`.

### D-30 Accesibilidad WCAG 2.2 AA
- **Tema:** diseño
- **Contexto:** La pantalla debe cumplir WCAG 2.2 AA en Chrome, Edge y Firefox.
- **Alternativas consideradas:** (a) Una librería de componentes: agrega peso y su propio estilo. (b) HTML semántico con estilos propios.
- **Decisión:** (b):
  - `label` en cada campo, más `aria-invalid` y `aria-describedby` con la ayuda y el error.
  - Al enviar un formulario inválido, el foco va al primer campo con error; al confirmar, el foco pasa al título del comprobante.
  - Mensajes generales en una región `role="alert"`.
  - Enlace para saltar al contenido.
  - Tabla con `caption` y encabezados `scope="col"`; los estados se indican con texto y no solo con color.
  - Contraste AA y foco siempre visible.
  - Botones y campos de al menos 44 px (criterio 2.5.8).
  - `lang="es"`.
- **Por qué:** Cubre los criterios que más afectan a un formulario de pago sin depender de terceros.
- **Consecuencias y trade-offs:** El contraste no se puede calcular en las pruebas con jsdom; por eso también se ejecutó axe-core en Chrome sobre la pantalla en modo claro y oscuro, en escritorio y en móvil, con 0 violaciones. Esa revisión llevó a oscurecer el gris secundario (4,4:1 → 5,0:1) y a permitir recorrer con teclado la tabla cuando tiene desplazamiento horizontal.
- **Dónde se ve:** `TransferFormComponent`, `TransferReceiptComponent`, `TransferHistoryComponent`, `styles.scss`.

### D-31 Componente contenedor y componentes de presentación
- **Tema:** diseño
- **Contexto:** Una sola pantalla con formulario, comprobante e historial.
- **Alternativas consideradas:** (a) Un único componente con todo: difícil de probar y de extender. (b) Una página que maneja el estado con signals y llama al servicio, y tres componentes que solo reciben datos (`input()`) y emiten eventos (`output()`).
- **Decisión:** (b).
- **Por qué:** Cada componente tiene una responsabilidad y se prueba por separado.
- **Consecuencias y trade-offs:** Unos archivos más.
- **Dónde se ve:** `features/transfers`.

### D-32 Pruebas del cliente con Vitest y axe-core
- **Tema:** pruebas
- **Contexto:** Se piden pruebas del cliente y una revisión automática de accesibilidad.
- **Alternativas consideradas:** (a) Solo pruebas de extremo a extremo: lentas y requieren todo el corte levantado. (b) Pruebas de componentes con Vitest (el ejecutor de Angular 21) y `axe-core` sobre la pantalla renderizada.
- **Decisión:** (b): 27 pruebas de interceptores, servicio, validadores, enmascaramiento, formulario y página; axe revisa la pantalla inicial, con comprobante, con rechazo y con errores por campo.
- **Por qué:** Corren en segundos con `npm test` y prueban los casos críticos: reintentos con la misma clave, errores por campo y foco.
- **Consecuencias y trade-offs:** jsdom no calcula contrastes; esa regla de axe se revisa en el navegador.
- **Dónde se ve:** archivos `*.spec.ts` de `IasAltamarFront`.

### D-33 Cuenta de destino: cuentas propias u otra cuenta del banco
- **Tema:** seguridad
- **Contexto:** Elegir el destino de una lista es más cómodo y evita errores de digitación, pero el número completo de una cuenta de tercero no puede llegar al navegador.
- **Alternativas consideradas:** (a) Un select con todas las cuentas del banco: expone números completos de terceros y requiere un endpoint que el enunciado no pide. (b) Un campo de texto siempre: más errores de digitación al transferir entre cuentas propias. (c) Un select con las otras cuentas propias del cliente y la opción «Otra cuenta de Banco Altamar», que muestra el campo para digitar los 10 dígitos.
- **Decisión:** (c). La cuenta de origen seleccionada no aparece como destino.
- **Por qué:** Cubre los dos casos sin enviar al navegador ningún número de tercero.
- **Consecuencias y trade-offs:** Una lista de beneficiarios inscritos requeriría un endpoint adicional.
- **Dónde se ve:** `TransferFormComponent`.

### D-34 Tema claro y oscuro con acento azul
- **Tema:** diseño
- **Contexto:** La pantalla debe verse bien con la preferencia del sistema del cliente y mantener el contraste AA en ambos temas.
- **Alternativas consideradas:** (a) Solo tema claro. (b) Claro y oscuro con variables CSS, eligiendo el tema inicial según `prefers-color-scheme` y un botón para cambiarlo.
- **Decisión:** (b), con acento azul: `#1d4ed8` sobre blanco en claro y `#60a5fa` sobre fondo negro con superficies gris casi negro en oscuro. La elección no se guarda en el navegador.
- **Por qué:** El azul transmite la identidad de un banco y todos los pares de color superan 4,5:1. No guardar la preferencia mantiene la regla de no usar el almacenamiento del navegador.
- **Consecuencias y trade-offs:** Al recargar, el tema vuelve al del sistema.
- **Dónde se ve:** `styles.scss`, `ThemeService`.

### D-35 Análisis del incidente desde la evidencia
- **Tema:** proceso
- **Contexto:** El extracto del 30 de noviembre muestra síntomas en varias capas a la vez: base de datos lenta, pool agotado, memoria llena, navegador bloqueado y reintentos.
- **Alternativas consideradas:** (a) Atribuirlo al síntoma más visible (pool o memoria), que es lo que intentó el cambio de emergencia. (b) Recorrer el extracto línea por línea y descartar cada hipótesis con la línea que la contradice.
- **Decisión:** (b). La causa raíz está en el servidor: un endpoint sin paginación que acumula todo el histórico con `collectList`. El pool y la memoria son consecuencias.
- **Por qué:** Las líneas 27 y 28 demuestran que subir el pool y la memoria no resolvió nada, y la 05 que el índice sí se usaba. Cada decisión de rendimiento del corte (D-11, D-21, D-24) responde a esa causa.
- **Consecuencias y trade-offs:** El corte todavía comparte el pool entre consultas y transferencias; queda como riesgo R-01.
- **Dónde se ve:** `INCIDENTE.md`, `RIESGOS.md`.

## Qué probé, qué no y por qué

**Lo que probé:**

| Qué | Cómo | Resultado |
|---|---|---|
| Reglas de negocio del dominio | Unitarias: `AccountTest`, `TransferTest` | Pasan |
| Orquestación del caso de uso | Unitarias con mocks: `TransferUseCaseImplTest` (incluye el cálculo del día de Colombia) | Pasan |
| Contrato del POST y del GET | Integración HTTP contra PostgreSQL real con Testcontainers: cada código (200, 201, 400, 401, 403, 409, 422), orden por fecha, paginación y enmascaramiento | Pasan |
| Idempotencia | Repetición, conflicto, rechazo repetido y 10 reintentos simultáneos con la misma clave | Una sola transferencia |
| Concurrencia | 16 transferencias simultáneas desde las dos cuentas de un cliente | Exactamente 5 M aplicados, sin saldos negativos |
| Rendimiento | k6 con 50 usuarios concurrentes y 400.000 transferencias | GET p95 45,78 ms, POST p95 145,56 ms |
| Cliente web | Vitest: interceptores (reintentos con tiempos simulados), servicio, validadores, enmascaramiento, formulario y página | 27 pruebas pasan |
| Accesibilidad | axe-core en las pruebas del componente (4 estados) y en Chrome real (claro, oscuro, escritorio y móvil) | 0 violaciones |
| Integración completa | Flujo en Chrome contra la API real, en Docker y en modo desarrollo (CORS), revisando las filas en la base | Funciona; el dinero total se conserva |

**Lo que no probé y por qué:**

- **Edge y Firefox.** Las pruebas en navegador se hicieron en Chrome. Edge usa el mismo motor; Firefox quedó sin probar por tiempo. La pantalla usa HTML y CSS estándar, sin APIs propias de un navegador.
- **Lectores de pantalla.** No probé con NVDA ni VoiceOver. axe cubre reglas automáticas, pero no reemplaza una prueba manual con usuarios de tecnologías de asistencia.
- **Contraste en la prueba automatizada.** jsdom no calcula colores; el contraste se verificó en Chrome con un script local que no quedó en el repositorio (R-15).
- **Prueba de carga sostenida o de estrés.** Medí 30 s por endpoint con 50 usuarios, que es lo que pide el enunciado; no busqué el punto de quiebre.
- **Fallos de infraestructura.** No simulé la caída de la base de datos a mitad de una transacción; la confianza en ese caso viene de que todo ocurre en una sola transacción que se revierte completa.

## Lo que dejé fuera y por qué

- **Autenticación real (OAuth2/OIDC).** El enunciado pide simularla con `X-Cliente-Id`; la autorización sobre las cuentas sí está implementada.
- **Endpoint de cuentas o saldos.** El enunciado no lo pide y no se deben agregar endpoints; por eso la pantalla toma las cuentas de la sesión simulada y no muestra saldos.
- **Lista de beneficiarios inscritos.** Requeriría un endpoint y una entidad adicionales; el destino se elige entre las cuentas propias o se digita (D-33).
- **Migraciones con Flyway.** Para un corte con un esquema estable, `schema.sql` es suficiente (D-10, R-10).
- **Pool de conexiones separado para consultas.** Con la paginación el riesgo baja mucho; separar el pool es la siguiente medida (R-01).
- **Despliegue en la nube y alta fidelidad visual.** Fuera del alcance indicado en el enunciado.

## Si tuviera más tiempo

1. Separar el pool de conexiones de consultas (o usar una réplica de lectura) y configurar `statement_timeout` y `lock_timeout` (R-01, R-05).
2. Traducir errores transitorios de la base a 503 con `Retry-After`, para que el cliente reintente con la misma clave (R-07).
3. Agregar espera aleatoria (*jitter*) a los reintentos del cliente y un *circuit breaker* (R-08).
4. Proteger la intención de transferencia aunque el cliente recargue la página: antes de reenviar, buscar en el historial una transferencia igual reciente (R-03).
5. Llevar al repositorio la revisión de accesibilidad en navegador real (Playwright + axe) y ejecutarla en Chrome, Edge y Firefox en el pipeline.
6. Migrar el esquema a Flyway y particionar `transfers` por fecha (R-09, R-10).
7. Implementar el filtro por rango de fechas siguiendo `GUIA-EXTENSION.md`.
