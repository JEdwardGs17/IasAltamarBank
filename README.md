# IasAltamarBank

Corte vertical del módulo **«Transferir a cuentas Altamar»** de Banco Altamar: una API reactiva con su persistencia y la pantalla web que la consume.

| Carpeta | Contenido |
|---|---|
| `IasAltamarBack` | API: Java 17, Spring Boot 3.5, WebFlux, R2DBC, PostgreSQL 16, Gradle |
| `IasAltamarFront` | Web: Angular 21, TypeScript, Vitest |

## Levantar todo con un solo comando

Con Docker instalado, desde la raíz del repositorio:

```bash
docker compose up --build -d
```

Ese único comando construye y levanta los tres servicios del corte:

| Servicio | Qué es | URL |
|---|---|---|
| `frontend` | Pantalla «Transferir» (Angular servido por nginx) | http://localhost:4201 |
| `backend` | API (Spring Boot WebFlux) | http://localhost:8081/v1/transferencias |
| `postgres` | Base de datos PostgreSQL 16 | `localhost:5434` (base `ias_altamar`, usuario y contraseña `altamar`) |

- Al arrancar, la API crea las tablas y carga los datos del enunciado: 7 cuentas y 6 transferencias.
- La primera vez tarda unos minutos porque descarga las imágenes y compila la API y la web; después tarda segundos.
- La API espera a que la base de datos esté lista antes de iniciar.

Para comprobar que quedó arriba:

```bash
docker compose ps                     # los tres servicios en estado "Up" (postgres "healthy")
```

Y abrir http://localhost:4201: debe mostrar el formulario y las transferencias de la cuenta Nómina del cliente `C-1001`.

Para detener: `docker compose down`. Con `docker compose down -v` también se borran los datos.

## Requisitos

- **Docker** con Docker Compose: es lo único necesario para levantar el corte y para correr las pruebas de la API.
- Para desarrollar sin contenedores: **JDK 17+** y **Node.js 20.19+**. No hace falta instalar Gradle: el proyecto trae su wrapper.
- Opcional, para medir rendimiento: **k6**.

## Instalación

```bash
git clone https://github.com/JEdwardGs17/IasAltamarBank.git
cd IasAltamarBank
git checkout develop
docker compose up --build -d
```

## Modo desarrollo

```bash
docker compose up -d postgres                 # solo la base de datos

cd IasAltamarBack && ./gradlew bootRun        # API en http://localhost:8081
cd IasAltamarFront && npm install && npm start  # web en http://localhost:4201
```

## Pruebas

Todas las pruebas con un solo comando (requiere Docker para las pruebas de integración de la API):

```bash
./run-tests.sh
```

Ejecuta las 44 pruebas de la API (unitarias e integración con PostgreSQL real) y las 27 de la web (componentes, interceptores y accesibilidad con axe-core). También se pueden correr por separado:

```bash
cd IasAltamarBack && ./gradlew test
cd IasAltamarFront && npm test
```

## Volumen sintético y rendimiento

Para la medición, carga 400.000 transferencias de la cuenta `8800004417` repartidas en 13 meses (la API debe haber iniciado al menos una vez) y ejecuta k6:

```bash
docker compose up --build -d
docker compose exec -T postgres psql -U altamar -d ias_altamar < IasAltamarBack/scripts/generate-transfers.sql
k6 run IasAltamarBack/perf/transfers-load.js
```

k6 envía 50 usuarios concurrentes al GET (cuenta 8800004417, primera y segunda página) y luego 50 al POST (repartidos entre 4 clientes). La prueba falla si el p95 supera 200 ms en el GET o 300 ms en el POST.

Resultado en un equipo de desarrollo (99.077 solicitudes, 0 errores):

| Endpoint | p95 | Límite |
|---|---|---|
| GET `/v1/transferencias` | 45,78 ms | 200 ms |
| POST `/v1/transferencias` | 145,56 ms | 300 ms |

## Contrato del API

Todas las llamadas requieren el encabezado `X-Cliente-Id`. Formato de error:
`{"code":"...","message":"...","fields":[{"field":"...","message":"..."}]}`.

### `POST /v1/transferencias`

Encabezados: `X-Cliente-Id` e `Idempotency-Key` (UUID, uno por intención de transferencia).

```json
{"sourceAccount":"4570018821","destinationAccount":"4570033307","amount":250000,"description":"Arriendo diciembre"}
```

| Estado | Código | Cuándo |
|---|---|---|
| 201 | — | Transferencia aplicada. Respuesta: `id, status, sourceAccount, destinationAccount, amount, createdAt`; la cuenta de destino de un tercero viene enmascarada (`XXXXXX3307`) |
| 200 | — | La clave ya se procesó con los mismos datos: respuesta original |
| 400 | `DATOS_INVALIDOS` | Datos con formato inválido; `fields` lista cada campo con su mensaje, por ejemplo `[{"field":"amount","message":"Must be at least 1,000"}]` |
| 401 | `NO_AUTENTICADO` | Falta `X-Cliente-Id` |
| 403 | `CUENTA_NO_AUTORIZADA` | La cuenta de origen no es del cliente |
| 409 | `IDEMPOTENCIA_CONFLICTO` | La clave ya se usó con otros datos |
| 422 | `MISMA_CUENTA`, `CUENTA_ORIGEN_NO_DISPONIBLE`, `CUENTA_DESTINO_NO_DISPONIBLE`, `SALDO_INSUFICIENTE`, `LIMITE_DIARIO_EXCEDIDO` | Regla de negocio incumplida; la transferencia queda rechazada sin mover saldos. Repetir la misma intención devuelve el mismo 422 |

Reglas: cuentas de 10 dígitos; `amount` entero de 1.000 a 3.000.000; `description` opcional, máximo 60 caracteres, sin caracteres de control. Límite diario de COP 5.000.000 por cliente sumando todas sus cuentas, por día calendario de Colombia (UTC−5).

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

### Probar la API a mano

Con el corte levantado, una transferencia del cliente `C-1001` y la consulta de su cuenta:

```bash
curl -i -X POST http://localhost:8081/v1/transferencias \
  -H "Content-Type: application/json" \
  -H "X-Cliente-Id: C-1001" \
  -H "Idempotency-Key: 0b6c1e5a-8a4f-4f43-9b8e-2f3d4c5b6a71" \
  -d '{"sourceAccount":"4570018821","destinationAccount":"4570033307","amount":250000,"description":"Arriendo diciembre"}'

curl -i "http://localhost:8081/v1/transferencias?sourceAccount=4570018821&limit=5" \
  -H "X-Cliente-Id: C-1001"
```

Repetir el POST con la misma `Idempotency-Key` devuelve 200 con la misma respuesta; cambiar el monto con esa clave devuelve 409.

## Pantalla «Transferir»

http://localhost:4201 trabaja con la sesión simulada del cliente `C-1001` y sus cuentas 4570018821 (Nómina) y 4570026134 (Gastos).

- Arriba, el formulario: cuenta de origen, cuenta de destino (otra cuenta propia u otra cuenta de Banco Altamar), monto y descripción, validados con las mismas reglas del servidor.
- Al confirmar se muestra el comprobante; los errores aparecen junto a su campo o como mensaje general.
- Abajo, las transferencias de la cuenta de origen seleccionada, con «Cargar más».
- Si no hay respuesta en 8 segundos o la API responde 503, la pantalla reintenta hasta 2 veces con la misma `Idempotency-Key`.
- Tema claro y oscuro: inicia con la preferencia del sistema y se cambia desde el menú lateral.

## Documentos

| Documento | Contenido |
|---|---|
| [DECISIONES.md](DECISIONES.md) | Supuestos, decisiones con sus alternativas, qué se probó y qué quedó fuera |
| [INCIDENTE.md](INCIDENTE.md) | Análisis del incidente del 30 de noviembre: cronología, causa raíz y correcciones |
| [RIESGOS.md](RIESGOS.md) | Riesgos técnicos del corte con probabilidad, impacto y mitigación |
| [GUIA-EXTENSION.md](GUIA-EXTENSION.md) | Paso a paso para agregar un filtro por rango de fechas |
