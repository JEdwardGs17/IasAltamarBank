# IasAltamarBank

Corte vertical del módulo «Transferir a cuentas Altamar» de Banco Altamar.

| Carpeta | Contenido |
|---|---|
| `IasAltamarBack` | API: Java 17, Spring Boot 3.5, WebFlux, R2DBC, PostgreSQL, Gradle |
| `IasAltamarFront` | Web: Angular 21 |

## Requisitos

- Docker con Docker Compose
- Para desarrollo local: JDK 17+ y Node.js 20.19+

## Levantar todo con un solo comando

```bash
docker compose up --build -d
```

| Servicio | URL |
|---|---|
| Web | http://localhost:4201 |
| API | http://localhost:8081/v1 |
| PostgreSQL | `localhost:5434` (base `ias_altamar`, usuario y contraseña `altamar`) |

Al iniciar, la API crea las tablas y carga los datos del enunciado (`schema.sql` y `data.sql`).

Para detener: `docker compose down` (con `-v` también borra los datos).

## Volumen sintético

Carga 400.000 transferencias de la cuenta `8800004417` repartidas en 13 meses (requiere la API iniciada al menos una vez):

```bash
docker compose exec -T postgres psql -U altamar -d ias_altamar < IasAltamarBack/scripts/generate-transfers.sql
```

## Pruebas

```bash
cd IasAltamarBack && ./gradlew test   # API: unitarias e integración con PostgreSQL real (requiere Docker)
cd IasAltamarFront && npm test        # Web: componentes, interceptores y accesibilidad con axe-core
```

## Medición de rendimiento

Con el corte levantado y el volumen sintético cargado, `k6` envía 50 usuarios concurrentes al GET (cuenta 8800004417, 400.000 transferencias, primera y segunda página) y luego 50 al POST (repartidos entre 4 clientes). La prueba falla si el p95 supera 200 ms en el GET o 300 ms en el POST.

```bash
docker compose up --build -d
docker compose exec -T postgres psql -U altamar -d ias_altamar < IasAltamarBack/scripts/generate-transfers.sql
k6 run IasAltamarBack/perf/transfers-load.js
```

Resultado en un equipo de desarrollo (99.077 solicitudes, 0 errores):

| Endpoint | p95 | Límite |
|---|---|---|
| GET `/v1/transferencias` | 45,78 ms | 200 ms |
| POST `/v1/transferencias` | 145,56 ms | 300 ms |

## API

Todas las llamadas requieren el encabezado `X-Cliente-Id`. Formato de error:
`{"code":"...","message":"...","fields":[{"field":"...","message":"..."}]}`.

### `POST /v1/transferencias`

Encabezados: `X-Cliente-Id` e `Idempotency-Key` (UUID, uno por intención de transferencia).

```json
{"sourceAccount":"4570018821","destinationAccount":"4570033307","amount":250000,"description":"Arriendo diciembre"}
```

| Estado | Código | Cuándo |
|---|---|---|
| 201 | — | Transferencia aplicada; la cuenta de destino de un tercero viene enmascarada |
| 200 | — | La clave ya se procesó con los mismos datos: respuesta original |
| 400 | `DATOS_INVALIDOS` | Datos con formato inválido |
| 401 | `NO_AUTENTICADO` | Falta `X-Cliente-Id` |
| 403 | `CUENTA_NO_AUTORIZADA` | La cuenta de origen no es del cliente |
| 409 | `IDEMPOTENCIA_CONFLICTO` | La clave ya se usó con otros datos |
| 422 | `MISMA_CUENTA`, `CUENTA_ORIGEN_NO_DISPONIBLE`, `CUENTA_DESTINO_NO_DISPONIBLE`, `SALDO_INSUFICIENTE`, `LIMITE_DIARIO_EXCEDIDO` | Regla de negocio incumplida; la transferencia queda rechazada sin mover saldos |

### `GET /v1/transferencias`

Transferencias enviadas desde una cuenta del cliente, de la más reciente a la más antigua (por `createdAt`), paginadas con cursor.

Encabezado: `X-Cliente-Id`.

| Parámetro | Obligatorio | Descripción |
|---|---|---|
| `sourceAccount` | Sí | Cuenta del cliente, 10 dígitos |
| `limit` | No | Transferencias por página, de 1 a 100 (por defecto 20) |
| `cursor` | No | Valor de `nextCursor` de la página anterior; sin él se obtiene la primera página |

```json
{
  "items": [
    {"id":"T-0004","status":"RECHAZADA","rejectionReason":"CUENTA_DESTINO_NO_DISPONIBLE","sourceAccount":"4570018821",
     "destinationAccount":"XXXXXX1952","amount":300000,"description":null,"createdAt":"2026-12-02T02:10:00Z"},
    {"id":"T-0003","status":"APLICADA","rejectionReason":null,"sourceAccount":"4570018821",
     "destinationAccount":"4570026134","amount":800000,"description":null,"createdAt":"2026-12-02T01:30:00Z"}
  ],
  "nextCursor": "T-0003"
}
```

`nextCursor` es `null` en la última página. Las cuentas de destino de terceros vienen enmascaradas.

| Estado | Código | Cuándo |
|---|---|---|
| 200 | — | Página de transferencias |
| 400 | `DATOS_INVALIDOS` | `sourceAccount`, `limit` o `cursor` inválidos |
| 401 | `NO_AUTENTICADO` | Falta `X-Cliente-Id` |
| 403 | `CUENTA_NO_AUTORIZADA` | La cuenta no es del cliente (o no existe) |

## Pantalla «Transferir»

http://localhost:4201 trabaja con la sesión simulada del cliente `C-1001` y sus cuentas 4570018821 (Nómina) y 4570026134 (Gastos).

- Arriba, el formulario: cuenta de origen, cuenta de destino (otra cuenta propia u otra cuenta de Banco Altamar), monto y descripción, validados con las mismas reglas del servidor.
- Al confirmar se muestra el comprobante; los errores aparecen junto a su campo o como mensaje general.
- Abajo, las transferencias de la cuenta de origen seleccionada, con «Cargar más».
- Si no hay respuesta en 8 segundos o la API responde 503, la pantalla reintenta hasta 2 veces con la misma `Idempotency-Key`.
- Tema claro y oscuro: inicia con la preferencia del sistema y se cambia desde el menú lateral.

## Desarrollo local

```bash
docker compose up -d postgres

cd IasAltamarBack && ./gradlew bootRun
cd IasAltamarFront && npm install && npm start
```
