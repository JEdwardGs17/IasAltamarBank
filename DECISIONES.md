# Registro de decisiones — DS-FS-20261203-ahxh
Inicio: 2026-12-04 21:37 (UTC−5) · Fin de la Parte 1: <pendiente> · Fin: <pendiente>

## Supuestos
| # | Supuesto | Por qué lo asumí | Qué cambiaría si es falso |
|---|---|---|---|
| S-01 | El código va en inglés; el contrato de la API conserva los nombres en español del enunciado (`/v1/transferencias`, `cuentaOrigen`, `SALDO_INSUFICIENTE`...). | El contrato se debe cumplir al pie de la letra y la convención del equipo es código en inglés. | Solo cambian los DTO. |
| S-02 | Puertos locales: PostgreSQL 5434, API 8081, web 4201. | Los puertos por defecto (5432, 8080, 4200) suelen estar ocupados en un equipo de desarrollo. | Se cambian en `docker-compose.yml`, `application.yml` y `environment.ts`. |

## Decisiones

### D-01 Java 17, Spring Boot 3.5 y Gradle
- **Tema:** stack
- **Contexto:** El enunciado exige Java 17+, Spring Boot 3 y WebFlux. Spring Initializr ya solo ofrece Spring Boot 4.
- **Alternativas consideradas:** (a) Spring Boot 4: más reciente, pero incumple el requisito. (b) Maven: igual de válido, pero el equipo ya trabaja con Gradle. (c) Spring Boot 3.5.16 con Gradle Groovy y wrapper.
- **Decisión:** (c), con la misma configuración del proyecto de referencia IASBank.
- **Por qué:** Cumple el stack exigido y cualquiera compila con `./gradlew` sin instalar Gradle.
- **Consecuencias y trade-offs:** Migrar a Spring Boot 4 queda como trabajo futuro.
- **Dónde se ve:** `IasAltamarBack/build.gradle`.

### D-02 Arquitectura hexagonal con la estructura de IASBank
- **Tema:** arquitectura
- **Contexto:** El corte lo revisarán arquitectura y seguridad, y lo extenderá un desarrollador junior.
- **Alternativas consideradas:** (a) Capas controller/service/repository: menos archivos, pero la lógica de negocio queda mezclada con Spring y SQL. (b) Hexagonal: el núcleo (dominio y casos de uso) no depende del framework y se prueba sin base de datos.
- **Decisión:** (b), con la misma estructura de IASBank: `core/domain`, `core/ports/input|output`, `core/usecase`, `adapters/entrypoint`, `adapters/repository` y `config`.
- **Por qué:** Es una estructura conocida por el equipo, separa las reglas del negocio de la infraestructura y facilita extender el corte.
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
- **Por qué:** Quien revise la prueba levanta el corte completo con un comando, igual que en IASBank.
- **Consecuencias y trade-offs:** El primer build tarda unos minutos porque descarga dependencias.
- **Dónde se ve:** `docker-compose.yml`, `IasAltamarBack/Dockerfile`, `IasAltamarFront/Dockerfile`.

### D-05 Angular 21 con la estructura de IASBankFront
- **Tema:** stack
- **Contexto:** Se exige Angular 17+ para una pantalla que consume la API.
- **Alternativas consideradas:** (a) NgModules: enfoque anterior de Angular. (b) Componentes standalone, `environments` con `apiUrl` y nginx como proxy en el contenedor, igual que IASBankFront.
- **Decisión:** (b), Angular 21 con SCSS y Vitest.
- **Por qué:** Es la estructura actual de Angular y la que ya usa el equipo.
- **Consecuencias y trade-offs:** En desarrollo el navegador llama a la API en otro puerto, por eso la API habilita CORS solo para `http://localhost:4201`; en el contenedor nginx sirve web y API en el mismo origen.
- **Dónde se ve:** `IasAltamarFront`, `CorsConfig`, `nginx.conf`.

## Lo que dejé fuera y por qué

## Si tuviera más tiempo
