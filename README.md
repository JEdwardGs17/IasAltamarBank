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
cd IasAltamarBack && ./gradlew test
```

Las pruebas de integración usan PostgreSQL real con Testcontainers (requiere Docker).

## API

Todas las llamadas requieren el encabezado `X-Cliente-Id`. Formato de error:
`{"codigo":"...","mensaje":"...","campos":[{"campo":"...","mensaje":"..."}]}`.

### `POST /v1/transferencias`

Encabezados: `X-Cliente-Id` e `Idempotency-Key` (UUID, uno por intención de transferencia).

```json
{"cuentaOrigen":"4570018821","cuentaDestino":"4570033307","monto":250000,"descripcion":"Arriendo diciembre"}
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

Transferencias enviadas desde una cuenta del cliente, de la más reciente a la más antigua (por `creadaEn`), paginadas con cursor.

Encabezado: `X-Cliente-Id`.

| Parámetro | Obligatorio | Descripción |
|---|---|---|
| `cuentaOrigen` | Sí | Cuenta del cliente, 10 dígitos |
| `limite` | No | Transferencias por página, de 1 a 100 (por defecto 20) |
| `cursor` | No | Valor de `siguienteCursor` de la página anterior; sin él se obtiene la primera página |

```json
{
  "items": [
    {"id":"T-0004","estado":"RECHAZADA","motivo":"CUENTA_DESTINO_NO_DISPONIBLE","cuentaOrigen":"4570018821",
     "cuentaDestino":"XXXXXX1952","monto":300000,"descripcion":null,"creadaEn":"2026-12-02T02:10:00Z"},
    {"id":"T-0003","estado":"APLICADA","motivo":null,"cuentaOrigen":"4570018821",
     "cuentaDestino":"4570026134","monto":800000,"descripcion":null,"creadaEn":"2026-12-02T01:30:00Z"}
  ],
  "siguienteCursor": "T-0003"
}
```

`siguienteCursor` es `null` en la última página. Las cuentas de destino de terceros vienen enmascaradas.

| Estado | Código | Cuándo |
|---|---|---|
| 200 | — | Página de transferencias |
| 400 | `DATOS_INVALIDOS` | `cuentaOrigen`, `limite` o `cursor` inválidos |
| 401 | `NO_AUTENTICADO` | Falta `X-Cliente-Id` |
| 403 | `CUENTA_NO_AUTORIZADA` | La cuenta no es del cliente (o no existe) |

## Desarrollo local

```bash
docker compose up -d postgres

cd IasAltamarBack && ./gradlew bootRun
cd IasAltamarFront && npm install && npm start
```
