# Incidente del 30 de noviembre de 2026 — Consulta de transferencias empresariales

## Resumen

El 30 de noviembre, día de pago de nómina, la consulta de transferencias de la banca empresarial dejó de responder durante unos 45 minutos (13:05 a 13:50 UTC). En ese lapso también fallaron transferencias de personas.

**Causa raíz:** el servicio de consultas `GET /v1/transferencias?cuenta=` (versión 3.4) devuelve **todo el histórico de la cuenta sin paginar** y lo **acumula completo en memoria** (`collectList`) antes de responder. Para las cuentas de nómina empresarial esto significa unas 400.000 filas y respuestas de 141 MB por solicitud. La memoria del servicio se agotó (`OutOfMemoryError`) y el pod se reinició varias veces.

**Por qué cayeron también las transferencias:** consultas y transferencias comparten el mismo servicio y el mismo pool de conexiones, así que las consultas lentas lo agotaron.

**Capa:** servidor (API). El problema está en el contrato y la implementación del endpoint de consulta, no en la base de datos. El cliente web (que ordena y filtra en el navegador) y sus reintentos agravaron el efecto, pero no lo originaron.

## Cronología línea por línea

Horas en UTC (Colombia = UTC−5).

| Línea | Hora | Evento | Qué significa |
|---|---|---|---|
| 01 | 13:04:12 | GET cuenta 4570033307 → 200 en 41 ms | Una cuenta de persona responde normal: la base y la API funcionan. |
| 02 | 13:04:15 | GET cuenta 4570057486 → 200 en 37 ms | Igual que la anterior. Línea base sana. |
| 03 | 13:05:01 | GET cuenta 8800004417 inicio | Una empresa (E-9001) consulta su cuenta de nómina: el día 30 concentra el 40 % de estas consultas. |
| 04 | 13:05:06 | Consulta lenta 4954 ms: `SELECT * FROM transferencia WHERE cuenta_origen=$1 ORDER BY creada_en DESC` | La consulta no tiene `LIMIT`: trae todas las transferencias de la cuenta y todas sus columnas. |
| 05 | 13:05:06 | Plan: `Index Scan using ix_transferencia_cuenta_fecha (rows=383114)` | Sí usa el índice, pero devuelve 383.114 filas. El problema es la cantidad de datos, no la falta de índice. |
| 06 | 13:05:09 | GET 8800004417 → 200 en 7280 ms, tamaño 141 MB | La API arma una respuesta de 141 MB para una sola consulta. |
| 07 | 13:05:11 | GET cuenta 8800009263 inicio | Otra empresa (E-9002) hace la misma consulta pesada. |
| 08 | 13:05:12 | JVM: heap usado 91 %, pausa de GC 1240 ms | El servidor mantiene en memoria listas completas de cientos de miles de transferencias. |
| 09 | 13:05:14 | RUM E-9001: tarea larga de 12930 ms, memoria JS 1380 MB | El navegador también sufre: recibe 141 MB y ordena y filtra todo en el cliente. Es un síntoma, no la causa. |
| 10 | 13:05:15 | GET cuenta 4570018821 → 200 en 2210 ms | Una cuenta de persona que antes tardaba unos 40 ms ahora tarda 2,2 s: el servicio está degradado para todos. |
| 11 | 13:05:17 | Consulta lenta 5310 ms, misma sentencia | Segunda consulta pesada en paralelo. |
| 12 | 13:05:17 | Plan: Index Scan (rows=401557) | 401.557 filas para la otra cuenta de nómina. |
| 13 | 13:05:18 | JVM: heap 97 %, pausa de GC 2870 ms | La memoria está al límite; las pausas de GC frenan todas las solicitudes. |
| 14 | 13:05:19 | Pool r2dbc: timeout al obtener conexión tras 3000 ms (activas 10/10, en espera 46) | Las 10 conexiones están ocupadas por consultas lentas; 46 solicitudes esperan. |
| 15 | 13:05:19 | GET cuenta 4570041952 → 503 en 3004 ms | Una consulta de persona falla por falta de conexión. |
| 16 | 13:05:20 | **POST /v1/transferencias C-2002 → 503** en 3002 ms | **Una transferencia de persona falla**: comparte el pool con las consultas. |
| 17 | 13:05:21 | RUM C-2002: 503, reintento 1 | El cliente reintenta la transferencia: más carga y, sin idempotencia, riesgo de duplicado. |
| 18 | 13:05:22 | Pool: timeout (activas 10/10, en espera 71) | La cola de espera crece: 46 → 71. |
| 19 | 13:05:24 | `OutOfMemoryError: Java heap space at FluxBufferWhen / collectList` | **Causa raíz visible:** `collectList` acumula todo el flujo en una lista en memoria hasta agotar el heap. |
| 20 | 13:05:24 | Pod consulta-api reiniciado (OOMKilled), reinicios=1 | Kubernetes reinicia el pod: todas las solicitudes en curso se pierden. |
| 21 | 13:05:41 | RUM E-9001: acción recargar | El usuario empresarial recarga la pantalla... |
| 22 | 13:05:41 | GET cuenta 8800004417 inicio | ...y vuelve a lanzar la misma consulta pesada. |
| 23 | 13:05:44 | RUM C-3003: timeout 8000 ms, reintento 2 | Otra persona no logra transferir; segundo reintento. |
| 24 | 13:05:47 | Consulta lenta 5102 ms | El ciclo se repite. |
| 25 | 13:05:48 | Pool: timeout (activas 10/10, en espera 93) | La cola sigue creciendo: 93 solicitudes esperando. |
| 26 | 13:05:52 | Pod reiniciado (OOMKilled), reinicios=2 | Segundo reinicio por falta de memoria. |
| 27 | 13:06:10 | Cambio de emergencia: pool r2dbc max=30, memoria del pod 4 GB | Se tratan los síntomas: más conexiones y más memoria. |
| 28 | 13:12:31 | `OutOfMemoryError ... collectList` | **El cambio no resolvió:** con más memoria el OOM solo tarda más en llegar. |
| 29 | 13:12:32 | Pod reiniciado (OOMKilled), reinicios=3 | Tercer reinicio. |
| 30 | 13:50:02 | Mitigado: consulta deshabilitada para cuentas 8800*; servicio estable | Al quitar las consultas de nómina, todo se estabiliza. Esto confirma que la causa son esas consultas. |

## Hipótesis descartadas

| Hipótesis | Por qué se descarta | Línea que lo demuestra |
|---|---|---|
| Falta un índice en la base de datos | El plan usa `ix_transferencia_cuenta_fecha`. La consulta es lenta porque devuelve 383.114 y 401.557 filas, no porque recorra la tabla sin índice. | 05, 12 |
| La base de datos está caída o saturada en general | Antes del incidente, cuentas de personas responden en 37–41 ms, y durante el incidente una cuenta de persona sigue respondiendo (lento, pero responde). | 01, 02, 10 |
| El pool de conexiones es demasiado pequeño | Se subió de 10 a 30 conexiones y el servicio volvió a caer. El pool agotado es consecuencia de consultas que tardan 5 s cada una. | 27, 28 |
| Falta memoria en el pod | Se subió a 4 GB y el `OutOfMemoryError` se repitió a los 6 minutos: ninguna memoria alcanza si se carga todo el histórico. | 27, 28, 29 |
| Es un problema del navegador o de la red móvil | El navegador sí sufre (1380 MB de memoria JS), pero el fallo ocurre en el servidor: devuelve 503 a otros clientes, incluso a transferencias, y el pod se reinicia por OOM. Los timeouts y reintentos de los clientes son consecuencia. | 09, 15, 16, 19, 20 |

## Causa raíz y capa

**Capa: servidor (API de consultas), versión 3.4.**

1. **Contrato sin paginación.** `GET /v1/transferencias?cuenta=` devuelve un arreglo con todas las transferencias de la cuenta, y la pantalla ordena y filtra en el navegador. Para cuentas de personas (mediana de 46 transferencias) no se nota; para nómina empresarial (hasta 412.000) es inviable.
2. **Materialización completa en memoria.** El servicio reactivo hace `collectList` del flujo completo antes de serializar, así que pierde la ventaja de procesar por partes y retiene en el heap cientos de miles de objetos por solicitud (línea 19).
3. **Recursos compartidos.** Consultas y transferencias usan el mismo servicio y el mismo pool (sección 4.2). Una consulta que ocupa una conexión 5 s y la memoria del pod tumba también las transferencias (línea 16).

**Factores que agravaron:**
- El día de pago de nómina concentra el 40 % de las consultas empresariales.
- El navegador recibe 141 MB y los procesa en el hilo principal (línea 09).
- Las recargas y reintentos de los clientes repiten la consulta pesada (líneas 17, 21–23).

## Corrección inmediata

Aplicable el mismo día, sin cambiar el contrato con los clientes:

1. **Mantener deshabilitada la consulta para cuentas 8800*** hasta desplegar la corrección (ya aplicado en la línea 30).
2. **Limitar la consulta en el servidor:** agregar `LIMIT` (por ejemplo, las 500 más recientes) y responder con un aviso de que el histórico está recortado. Así se reduce la memoria por solicitud a un valor fijo.
3. **Separar el tráfico:** desplegar las consultas en instancias distintas a las de transferencias, para que un problema en consultas no detenga los pagos.
4. **Revertir el aumento del pool a 30 conexiones:** no resolvió el problema y aumenta la presión sobre la base de datos.

## Corrección permanente

| Problema | Corrección |
|---|---|
| Histórico completo en una sola respuesta | Paginación por cursor (keyset) con límite máximo de 100 por página; el cliente pide más páginas a demanda. |
| `collectList` sobre todo el histórico | Leer solo `limite + 1` filas por página. El costo de cada solicitud queda acotado sin importar cuántas transferencias tenga la cuenta. |
| `SELECT *` | Seleccionar solo las columnas que el contrato devuelve. |
| Orden y filtro en el navegador | Ordenar en la base de datos con el índice `(cuenta_origen, creada_en DESC, id DESC)` y agregar filtros (por ejemplo, rango de fechas) como parámetros del API. |
| Consultas y transferencias comparten recursos | Pool de conexiones separado para consultas o una réplica de lectura, y `statement_timeout` en las consultas. |
| Reintentos que amplifican la carga | Máximo 2 reintentos con espera creciente, solo ante falta de respuesta o 503, y siempre con la misma `Idempotency-Key` en los POST. |

## Cómo este corte evita que se repita

| Causa del incidente | Qué hace este corte | Evidencia |
|---|---|---|
| Sin paginación | `GET /v1/transferencias` exige `sourceAccount`, devuelve máximo 100 por página (20 por defecto) y entrega `nextCursor` para la siguiente. | `TransferDTO.TransferHistoryFilter`, `PaginationConstants` |
| `collectList` de todo el histórico | Solo se acumulan `limit + 1` filas (como máximo 101) para saber si hay otra página. | `TransferUseCaseImpl.getTransfers`, `TransferPage.of` |
| Costo que crece con el histórico | Consulta keyset sobre `idx_transfers_history`: con 400.000 transferencias, una página en la posición 390.000 lee 21 filas en 0,24 ms en la base. | `EXPLAIN ANALYZE` (D-21) |
| `SELECT *` | Columnas explícitas en las consultas. | `TransferRepository` |
| Orden y filtro en el navegador | El servidor ordena por fecha; la pantalla muestra 10 por página con «Cargar más» y no procesa el histórico completo. | `TransferHistoryComponent` |
| Carga del día de nómina | Medido con 50 usuarios concurrentes consultando la cuenta de 400.000 transferencias: GET p95 de 45,78 ms (límite 200 ms) y, en paralelo, POST p95 de 145,56 ms. | `IasAltamarBack/perf/transfers-load.js` (D-24) |
| Reintentos que duplican transferencias | Cada intención tiene una `Idempotency-Key`; los reintentos reenvían la misma clave y la API devuelve el resultado original sin aplicar dos veces. | D-16, D-26, D-27 |

**Pendiente:** este corte todavía comparte un único pool entre consultas y transferencias. Con la paginación, una consulta ocupa la conexión menos de 1 ms, así que el riesgo baja mucho, pero en producción se debe separar el pool (o usar una réplica de lectura) y configurar `statement_timeout`. Está registrado en RIESGOS.md (R-01).
