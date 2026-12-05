# Guía de extensión: filtro por rango de fechas

Esta guía explica cómo agregar al corte un filtro por rango de fechas en la consulta de transferencias (API) y en la pantalla «Transferir». Está pensada para hacerse de arriba hacia abajo, con las pruebas de cada paso antes de pasar al siguiente.

## Antes de empezar

Lee el flujo actual del GET, en este orden. Son pocos archivos y la extensión sigue exactamente el mismo camino:

```
TransferController.getTransfers              (adapters/entrypoint/http/transfer)
  → TransferDTO.TransferHistoryFilter          parámetros y validaciones
  → TransferUseCase.getTransfers               (core/ports/input)
  → TransferUseCaseImpl.getTransfers           autoriza la cuenta y arma la página
  → TransferGateway.findBySourceAccount        (core/ports/output)
  → TransferRepositoryAdapter                  elige la consulta según el cursor
  → TransferRepository.findFirstPage / findPageAfter   SQL
```

Para levantar el entorno y correr las pruebas, consulta el README.

## El contrato que vas a construir

```
GET /v1/transferencias?sourceAccount=4570018821&fromDate=2026-12-01&toDate=2026-12-02
```

| Parámetro | Obligatorio | Regla |
|---|---|---|
| `fromDate` | No | Fecha `AAAA-MM-DD`. Incluye el día completo. |
| `toDate` | No | Fecha `AAAA-MM-DD`. Incluye el día completo. No puede ser anterior a `fromDate`. |

Reglas de negocio que debes respetar:

- **Las fechas son días calendario de Colombia (UTC−5)**, igual que el límite diario. `fromDate=2026-12-01` empieza en `2026-12-01T05:00:00Z`.
- **El rango es cerrado en ambos días:** `toDate=2026-12-02` incluye todo el 2 de diciembre. Internamente se consulta `created_at >= inicio de fromDate` y `created_at < inicio del día siguiente a toDate`.
- **Ambos parámetros son opcionales.** Sin ellos, la consulta funciona como hoy.
- **La paginación con cursor no cambia.** El cursor y el rango se combinan: la página siguiente sigue dentro del mismo rango.
- Un rango inválido responde **400 `DATOS_INVALIDOS`** con el campo en `fields`.

Ejemplo para validar tu trabajo con los datos del enunciado: la cuenta `4570018821` del cliente `C-1001`, con `fromDate=2026-12-01&toDate=2026-12-01`, debe devolver T-0004, T-0003 y T-0001. Las tres son del 1 de diciembre en hora de Colombia, aunque T-0003 y T-0004 sean del 2 de diciembre en UTC.

## Parte 1: API

### Paso 1. Representar el rango en el dominio

Crea `core/domain/dto/DateRange.java`. Aquí vive la regla de negocio «un día es un día de Colombia», junto a la constante que ya usa el límite diario.

```java
package com.iasaltamar.core.domain.dto;

import com.iasaltamar.core.domain.constants.TransferConstants;

import java.time.Instant;
import java.time.LocalDate;

public record DateRange(Instant from, Instant to) {

    private static final Instant MIN = Instant.parse("1970-01-01T00:00:00Z");
    private static final Instant MAX = Instant.parse("9999-12-31T00:00:00Z");

    public static DateRange ofColombianDays(LocalDate fromDate, LocalDate toDate) {
        Instant from = fromDate == null ? MIN : startOfDay(fromDate);
        Instant to = toDate == null ? MAX : startOfDay(toDate.plusDays(1));
        return new DateRange(from, to);
    }

    private static Instant startOfDay(LocalDate date) {
        return date.atStartOfDay().toInstant(TransferConstants.COLOMBIA_OFFSET);
    }
}
```

> Por qué valores mínimo y máximo en lugar de `null`: así la consulta SQL es siempre la misma y PostgreSQL usa el índice. Con condiciones del tipo `(:from IS NULL OR ...)` el planificador puede dejar de usarlo.

Pruébalo en `src/test/.../core/domain/dto/DateRangeTest.java`:
- `2026-12-01` → `from = 2026-12-01T05:00:00Z`.
- `toDate = 2026-12-01` → `to = 2026-12-02T05:00:00Z`.
- Sin fechas → rango abierto.

### Paso 2. Recibir y validar los parámetros

En `TransferDTO.TransferHistoryFilter` agrega los dos campos, la validación del rango y el método que construye el `DateRange`:

```java
@DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
LocalDate fromDate,

@DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
LocalDate toDate
```

```java
@AssertTrue(message = "toDate must not be before fromDate")
public boolean isDateRangeValid() {
    return fromDate == null || toDate == null || !toDate.isBefore(fromDate);
}

public DateRange dateRange() {
    return DateRange.ofColombianDays(fromDate, toDate);
}
```

Con esto:
- Una fecha mal escrita (`fromDate=2026-13-40`) responde 400 sin escribir más código: lo resuelve el `GlobalExceptionHandler` existente.
- Un rango invertido responde 400 con el campo `dateRangeValid`.

### Paso 3. Llevar el rango por los puertos

Agrega el parámetro `DateRange range` en este orden, de afuera hacia adentro. El compilador te irá marcando lo que falta:

1. `TransferUseCase.getTransfers(String clientId, String sourceAccount, DateRange range, Long cursor, int limit)`
2. `TransferUseCaseImpl.getTransfers`: pásalo tal cual a `transferGateway.findBySourceAccount`. La autorización y el enmascaramiento no cambian.
3. `TransferGateway.findBySourceAccount(String sourceAccount, DateRange range, Long cursor, int limit)`
4. `TransferController.getTransfers`: pasa `filter.dateRange()`.

### Paso 4. Filtrar en SQL

En `TransferRepository`, agrega las mismas dos condiciones a `findFirstPage` y `findPageAfter`, después de `source_account`:

```sql
WHERE source_account = :sourceAccount
  AND created_at >= :from
  AND created_at < :to
```

Y agrega los parámetros `Instant from, Instant to` a ambos métodos. En `TransferRepositoryAdapter.findBySourceAccount` pásalos con `range.from()` y `range.to()`.

No hace falta un índice nuevo. `idx_transfers_history (source_account, created_at DESC, id DESC)` ya resuelve la igualdad por cuenta y el rango por fecha. Compruébalo con la cuenta de 400.000 transferencias (script de volumen del README):

```sql
EXPLAIN ANALYZE
SELECT id FROM transfers
WHERE source_account = '8800004417'
  AND created_at >= '2026-06-01T05:00:00Z' AND created_at < '2026-07-01T05:00:00Z'
ORDER BY created_at DESC, id DESC
LIMIT 21;
```

El plan debe decir `Index Scan` o `Index Only Scan using idx_transfers_history` y tardar milisegundos.

### Paso 5. Pruebas de la API

En `TransferIntegrationTest`, dentro de `Queries`, agrega:

- **Rango de un día:** `fromDate=2026-12-01&toDate=2026-12-01` sobre `4570018821` devuelve `T-0004, T-0003, T-0001`. Esta prueba demuestra que se usa el día de Colombia y no el de UTC.
- **Solo `fromDate`:** `fromDate=2026-12-02` sobre `4570026134` devuelve `T-0006` y no `T-0002`.
- **Rango con paginación:** con `limit=1`, el `nextCursor` lleva a la siguiente transferencia dentro del rango.
- **Rango invertido:** `fromDate=2026-12-02&toDate=2026-12-01` responde 400 con `DATOS_INVALIDOS`.

Actualiza también `TransferUseCaseImplTest`, porque cambió la firma del gateway. Corre `./gradlew test`.

## Parte 2: pantalla

### Paso 6. Enviar el rango desde el servicio

En `core/models/transfer.model.ts` agrega:

```ts
export interface DateRangeFilter {
  fromDate: string | null;
  toDate: string | null;
}
```

En `TransferService.getHistory` recibe el filtro y agrega los parámetros solo si tienen valor:

```ts
getHistory(sourceAccount: string, cursor: string | null, dateRange: DateRangeFilter): Observable<TransferHistoryPage> {
  let params = new HttpParams().set('sourceAccount', sourceAccount).set('limit', HISTORY_PAGE_SIZE);
  if (cursor) {
    params = params.set('cursor', cursor);
  }
  if (dateRange.fromDate) {
    params = params.set('fromDate', dateRange.fromDate);
  }
  if (dateRange.toDate) {
    params = params.set('toDate', dateRange.toDate);
  }
  return this.http.get<TransferHistoryPage>(this.baseUrl, { params });
}
```

`<input type="date">` entrega el valor como `AAAA-MM-DD`, justo el formato de la API, así que no hace falta convertir.

### Paso 7. El formulario del filtro

En `TransferHistoryComponent`, encima de la tabla:

- Dos campos con etiqueta visible: «Desde» (`id="fromDate"`) y «Hasta» (`id="toDate"`), de tipo `date`.
- Un botón «Filtrar» y otro «Limpiar».
- Un `output<DateRangeFilter>()` llamado `dateRangeChange` que se emite al filtrar o limpiar.
- La misma validación que la API: si «Hasta» es anterior a «Desde», muestra «La fecha final no puede ser anterior a la inicial.» junto al campo, con `aria-invalid="true"` y `aria-describedby` apuntando al mensaje, y no emitas el evento. Copia el patrón de `TransferFormComponent`.

Mantén la accesibilidad del resto de la pantalla:
- Etiquetas visibles, nunca solo un `placeholder`.
- Los botones con texto.
- Al aplicar el filtro, el título de la tabla debe indicar el rango (por ejemplo, «Transferencias de la cuenta 4570018821 del 01/12/2026 al 02/12/2026»).

### Paso 8. Conectar la página

En `TransferPageComponent`:

1. Agrega `readonly dateRange = signal<DateRangeFilter>({ fromDate: null, toDate: null });`.
2. En `loadHistory`, pasa `this.dateRange()` a `getHistory`.
3. Agrega `changeDateRange(range)`: guarda el rango y llama `loadHistory()` sin cursor, porque un filtro nuevo siempre empieza en la primera página.
4. En la plantilla: `(dateRangeChange)="changeDateRange($event)"`.

Al cambiar la cuenta de origen, el filtro se mantiene: la nueva cuenta se consulta con el mismo rango.

### Paso 9. Pruebas de la pantalla

- `transfer.service.spec.ts`: `fromDate` y `toDate` viajan como parámetros y no se envían cuando son `null`.
- `transfer-page.component.spec.ts`:
  - Al filtrar, se pide la primera página con el rango, sin cursor.
  - «Cargar más» conserva el rango.
  - Agrega `expectNoAccessibilityViolations()` con el filtro visible y con el error de rango invertido.

Corre `npm test`.

## Antes de abrir el pull request

- [ ] `./gradlew test` y `npm test` pasan.
- [ ] El ejemplo del 1 de diciembre devuelve T-0004, T-0003 y T-0001.
- [ ] `EXPLAIN ANALYZE` con la cuenta de 400.000 transferencias usa `idx_transfers_history`.
- [ ] La pantalla funciona con teclado: llegas a los campos de fecha y a los botones con Tab y ves el foco.
- [ ] README: agrega `fromDate` y `toDate` a la tabla de parámetros del GET y el 400 por rango invertido.
- [ ] DECISIONES.md: registra la decisión del rango cerrado en días de Colombia, con sus alternativas.
- [ ] Commits pequeños: dominio, API, pruebas de API, pantalla, pruebas de pantalla y documentación.
