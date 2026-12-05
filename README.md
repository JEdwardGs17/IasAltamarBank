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

Para detener: `docker compose down` (con `-v` también borra los datos).

## Desarrollo local

```bash
docker compose up -d postgres

cd IasAltamarBack && ./gradlew bootRun
cd IasAltamarFront && npm install && npm start
```
