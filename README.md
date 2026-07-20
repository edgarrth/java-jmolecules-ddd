# Payment Processing PoC

PoC profesional de un microservicio REST para **autorización, captura parcial o total y consulta de pagos tokenizados**, implementado con **Java 25**, **Spring Boot 4.1**, **DDD**, **arquitectura hexagonal** y **jMolecules**.

El objetivo es demostrar un diseño cercano a producción sin introducir infraestructura que no aporte al concepto. La única dependencia externa es **PostgreSQL**, utilizada para persistencia transaccional, idempotencia, control de concurrencia y evolución del esquema. No se incorpora un broker porque el flujo de esta PoC es síncrono y no existe un consumidor externo que justifique Kafka, RabbitMQ u otro componente.

> La PoC no recibe ni persiste PAN o CVV. El medio de pago se representa mediante un token ficticio y los últimos cuatro dígitos, reduciendo deliberadamente el alcance de datos sensibles.

## Funcionalidad

El servicio permite:

1. Autorizar un pago para un comercio activo y dentro de su límite transaccional.
2. Repetir de forma segura una autorización mediante `Idempotency-Key`.
3. Rechazar la reutilización de la misma clave con un payload diferente.
4. Capturar un pago de forma parcial o total.
5. Repetir una captura sin invocar nuevamente al procesador simulado.
6. Impedir que la suma capturada exceda el monto autorizado.
7. Consultar el estado y los importes de un pago.
8. Registrar intentos y publicar eventos de dominio después de persistir la transacción.

Estados del agregado:

```mermaid
stateDiagram-v2
    [*] --> CREATED
    CREATED --> AUTHORIZED: autorización aprobada
    CREATED --> DECLINED: autorización rechazada
    AUTHORIZED --> PARTIALLY_CAPTURED: captura parcial
    AUTHORIZED --> CAPTURED: captura total
    PARTIALLY_CAPTURED --> PARTIALLY_CAPTURED: nueva captura parcial
    PARTIALLY_CAPTURED --> CAPTURED: completa monto autorizado
    DECLINED --> [*]
    CAPTURED --> [*]
```

## Alcance técnico y decisiones

| Decisión | Implementación | Razón |
|---|---|---|
| Persistencia | PostgreSQL 18.3 | Transacciones ACID, restricciones, índices, unicidad para idempotencia y bloqueo optimista. |
| Evolución y carga inicial | Flyway | `V1` crea el esquema y `datasets/V2` carga comercios; no existen scripts duplicados. |
| Integración externa | Adaptador de gateway simulado | Permite probar el caso de uso sin credenciales ni dependencia de un PSP real. |
| Mensajería | No incluida | No es necesaria para autorizar, capturar y consultar dentro del alcance de la PoC. |
| Eventos | Eventos de dominio jMolecules publicados con Spring | Demuestra desacoplamiento interno; el manejador se ejecuta `AFTER_COMMIT`. |
| Idempotencia | Restricciones únicas y reglas de aplicación/dominio | Evita autorizaciones o capturas duplicadas y detecta payloads incompatibles. |
| Concurrencia | `@Version` en persistencia | Detecta actualizaciones concurrentes sobre el mismo pago. |
| Errores REST | `ProblemDetail` | Respuestas estandarizadas con código funcional y estado HTTP. |
| Pruebas de integración | Spring Boot + MockMvc + H2 en modo PostgreSQL | Ejecuta contexto, API, JPA y migraciones de forma rápida y reproducible. |

## Tecnologías y versiones

| Tecnología | Versión/criterio |
|---|---|
| Java | 25; Maven Enforcer exige `[25,26)`. |
| Spring Boot | 4.1.0. |
| Maven Wrapper | 3.3.4, configurado para Maven 3.9.16. |
| jMolecules | BOM 2025.0.2: core 2.0.1 e integraciones 0.33.0. |
| PostgreSQL | Imagen `postgres:18.3-alpine`. |
| Flyway | Administrado por Spring Boot; incluye soporte específico para PostgreSQL. |
| ArchUnit | 1.4.2. |
| Jackson | Jackson 3, provisto por Spring Boot 4 (`tools.jackson`). |

Las versiones de dependencias Spring, Hibernate, Flyway, Jackson, JUnit y Testcontainers relacionados son administradas por el BOM de Spring Boot. El `pom.xml` evita sobrescribirlas salvo en librerías no gestionadas como jMolecules y ArchUnit.

## Arquitectura

```mermaid
flowchart LR
    Client[Cliente REST / archivo .http]

    subgraph BC[Bounded Context: Payment Processing]
        REST[PaymentController<br/>Primary Adapter]
        IN[Primary Ports<br/>Authorize / Capture / Get]
        APP[PaymentApplicationService<br/>Application Layer]
        DOMAIN[Payment Aggregate<br/>Entities, Value Objects,<br/>Factory, Policy, Events]
        REPO[PaymentRepositoryPort<br/>Secondary Port]
        MERCHANT[MerchantProfilePort<br/>Secondary Port]
        GATEWAY[PaymentGatewayPort<br/>Secondary Port]
        EVENTS[DomainEventPublisherPort<br/>Secondary Port]

        JPA[JPA Persistence Adapters]
        PSP[Simulated Payment Gateway]
        SPRINGEV[Spring Event Publisher]
        HANDLER[AFTER_COMMIT Event Handler]
    end

    DB[(PostgreSQL)]

    Client --> REST
    REST --> IN
    IN --> APP
    APP --> DOMAIN
    APP --> REPO
    APP --> MERCHANT
    APP --> GATEWAY
    APP --> EVENTS
    REPO --> JPA
    MERCHANT --> JPA
    JPA --> DB
    GATEWAY --> PSP
    EVENTS --> SPRINGEV
    SPRINGEV --> HANDLER
```

### Flujo de autorización

```mermaid
sequenceDiagram
    autonumber
    participant C as Cliente
    participant R as REST Adapter
    participant A as Application Service
    participant D as Dominio Payment
    participant P as PostgreSQL Adapter
    participant G as Gateway simulado
    participant E as Event Publisher

    C->>R: POST /authorizations + Idempotency-Key
    R->>A: AuthorizePaymentCommand
    A->>P: buscar por comercio + clave
    alt ya procesado y payload equivalente
        P-->>A: Payment existente
        A-->>R: resultado replayed=true
        R-->>C: 200 + Idempotent-Replayed: true
    else operación nueva
        A->>P: consultar MerchantProfile
        A->>D: validar política y crear agregado
        A->>G: authorize(...)
        G-->>A: approved / declined
        A->>D: recordAuthorization(...)
        A->>P: guardar agregado e intentos
        A->>E: publicar eventos de dominio
        A-->>R: resultado replayed=false
        R-->>C: 201 + Location
    end
```

## DDD y jMolecules

jMolecules se utiliza como lenguaje arquitectónico ejecutable, no solo como anotaciones decorativas.

| Concepto | Implementación |
|---|---|
| Bounded Context | `payment/package-info.java` con `@BoundedContext`. |
| Módulo de dominio | `payment/domain/package-info.java` con `@Module`. |
| Agregado raíz | `Payment implements AggregateRoot<Payment, PaymentId>` y `@Identity`. |
| Entidad interna | `PaymentAttempt implements Entity<Payment, PaymentAttemptId>`. |
| Value Objects | `Money`, `PaymentMethod`, `IdempotencyKey`, `AuthorizationCode`, `DeclineReason`, perfiles e identificadores. |
| Identificadores | `PaymentId`, `PaymentAttemptId` y `MerchantId` implementan `Identifier`. |
| Fábrica de dominio | `PaymentFactory` con `@Factory`. |
| Servicio de dominio | `PaymentAuthorizationPolicy` con `@Service` de jMolecules. |
| Repositorio de dominio | Puerto `PaymentRepositoryPort` con `@Repository`. |
| Eventos de dominio | `PaymentAuthorizedEvent`, `PaymentDeclinedEvent`, `PaymentCapturedEvent` implementan `DomainEvent`. |
| Publicador/manejador | `DomainEventPublisher` y `DomainEventHandler` de jMolecules. |
| Capa de aplicación | Paquete y servicio anotados con `@Application`. |
| Puertos primarios | Interfaces de casos de uso con `@PrimaryPort`. |
| Puertos secundarios | Repositorio, comercio, gateway y eventos con `@SecondaryPort`. |
| Adaptadores primarios | API REST con `@PrimaryAdapter`. |
| Adaptadores secundarios | Persistencia, gateway y eventos con `@SecondaryAdapter`. |

El dominio no depende de Spring, JPA ni Jakarta Validation. Esta regla se verifica automáticamente con ArchUnit.

## Estructura del proyecto

```text
payment-processing-poc/
├── datasets/
│   └── V2__seed_merchants.sql              # Dataset Flyway de comercios de prueba
├── infrastructure/
│   ├── docker-compose.yml                   # PostgreSQL, única infraestructura requerida
│   ├── .env.example                         # Variables de Docker Compose
│   ├── requests/payment-processing.http     # Flujo REST ejecutable desde IntelliJ/REST Client
│   └── responses/                           # Respuestas esperadas de referencia
├── src/main/java/pe/axiz/paymentprocessing/
│   ├── configuration/                       # Beans sin acoplar el dominio a Spring
│   └── payment/
│       ├── domain/                          # Agregado, entidades, VO, servicios y eventos
│       ├── application/                     # Casos de uso, comandos y puertos
│       └── adapter/
│           ├── in/rest/                     # Adaptador REST primario
│           └── out/                         # JPA, gateway simulado y eventos
├── src/main/resources/
│   ├── application.yml                      # Configuración externalizable
│   └── db/migration/V1__create_payment_schema.sql
├── src/test/                                # Dominio, aplicación, integración y arquitectura
├── pom.xml
├── mvnw / mvnw.cmd                          # Maven Wrapper
└── README.md                                # Toda la documentación de la PoC
```

## Código principal

### `Payment`

Agregado raíz y única frontera para modificar un pago. Protege las invariantes:

- una autorización solo puede registrarse desde `CREATED`;
- un pago rechazado no puede capturarse;
- la captura debe ser positiva;
- la suma de capturas no puede exceder la autorización;
- una clave de captura no puede producir dos intentos;
- `CAPTURED` exige que el total autorizado esté capturado.

El agregado registra `PaymentAttempt` y acumula eventos de dominio. La aplicación extrae los eventos, persiste el agregado y luego los publica dentro de la transacción; el manejador está configurado para actuar después del commit.

### `PaymentApplicationService`

Orquesta los casos de uso sin contener reglas intrínsecas del pago:

- busca operaciones previas para resolver idempotencia;
- consulta el perfil del comercio mediante un puerto;
- invoca `PaymentAuthorizationPolicy`;
- crea el agregado mediante `PaymentFactory`;
- llama al gateway mediante `PaymentGatewayPort`;
- persiste mediante `PaymentRepositoryPort`;
- publica los eventos mediante `DomainEventPublisherPort`.

### Adaptadores de persistencia

Las entidades JPA están separadas del modelo de dominio. `PaymentPersistenceMapper` rehidrata y persiste el agregado, incluidos sus intentos. Las restricciones de base de datos refuerzan las invariantes críticas:

- clave única `(merchant_id, idempotency_key)` para autorizaciones;
- clave única `(payment_id, type, idempotency_key)` para intentos;
- `captured_amount <= authorized_amount`;
- claves foráneas e índices de consulta;
- versión optimista del pago.

### Gateway simulado

`SimulatedPaymentGatewayAdapter` es determinista para el resultado funcional:

- cualquier token válido distinto de `tok_declined_funds` aprueba la autorización;
- `tok_declined_funds` responde `INSUFFICIENT_FUNDS`;
- las capturas válidas son aprobadas;
- las referencias externas se generan con prefijos `gw_auth_` y `gw_cap_`.

Para una implementación real, este adaptador se reemplaza sin modificar dominio, casos de uso ni API.

## Modelo de datos

| Tabla | Propósito |
|---|---|
| `merchants` | Comercios habilitados, moneda y máximo por transacción. |
| `payments` | Estado actual del agregado, importes, token, resultado y versión optimista. |
| `payment_attempts` | Historial de autorizaciones/capturas, resultado, referencia e idempotencia. |

Los importes se almacenan como `NUMERIC(14,2)` y el tiempo como `TIMESTAMP WITH TIME ZONE` en UTC.

## Endpoints en orden de ejecución

| Orden | Método y ruta | Descripción funcional | Comportamiento técnico |
|---:|---|---|---|
| 1 | `GET /actuator/health` | Verifica disponibilidad. | Endpoint Actuator; responde `UP` cuando aplicación y datasource están saludables. |
| 2 | `POST /api/v1/payments/authorizations` | Autoriza un pago tokenizado. | Requiere `Idempotency-Key`; valida comercio, moneda, límite y payload. Responde `201`, `Location` e `Idempotent-Replayed: false` para una operación nueva. |
| 3 | `POST /api/v1/payments/authorizations` | Reintenta la misma autorización. | Misma clave y payload devuelve el pago existente con `200` e `Idempotent-Replayed: true`; payload diferente devuelve `409`. |
| 4 | `POST /api/v1/payments/{paymentId}/captures` | Ejecuta captura parcial o total. | Requiere una clave propia; valida estado y monto antes de invocar el gateway. Responde `200`. |
| 5 | `POST /api/v1/payments/{paymentId}/captures` | Reintenta una captura. | Misma clave y monto devuelve el estado existente sin invocar el gateway; monto diferente devuelve `409`. |
| 6 | `GET /api/v1/payments/{paymentId}` | Consulta el pago. | Rehidrata el agregado desde PostgreSQL y devuelve importes, estado y medio enmascarado. |

### Cabecera de idempotencia

```http
Idempotency-Key: order-2026-000001
```

Debe tener entre 8 y 80 caracteres y solo puede contener letras, números, `.`, `_`, `:`, `-`.

### Solicitud de autorización

```json
{
  "merchantId": "11111111-1111-1111-1111-111111111111",
  "amount": 150.00,
  "currency": "PEN",
  "paymentMethod": {
    "type": "CARD_TOKEN",
    "token": "tok_approved_visa",
    "last4": "4242"
  }
}
```

### Respuesta de autorización

```json
{
  "paymentId": "5ed63f0c-79af-42b9-b059-f3f969750df3",
  "merchantId": "11111111-1111-1111-1111-111111111111",
  "status": "AUTHORIZED",
  "authorizedAmount": 150.00,
  "capturedAmount": 0.00,
  "currency": "PEN",
  "paymentMethodType": "CARD_TOKEN",
  "maskedPaymentMethod": "****4242",
  "authorizationCode": "5ED63F0C",
  "decline": null,
  "createdAt": "2026-07-18T18:00:00Z",
  "updatedAt": "2026-07-18T18:00:00Z",
  "idempotentReplay": false
}
```

### Solicitud de captura

```json
{
  "amount": 50.00
}
```

El flujo completo listo para ejecutar se encuentra en `infrastructure/requests/payment-processing.http`. Las respuestas de referencia están en `infrastructure/responses/`.

## Errores

Los errores se representan mediante `application/problem+json` y agregan la propiedad `code`.

| Estado | Código de ejemplo | Caso |
|---:|---|---|
| 400 | `VALIDATION_ERROR` / `INVALID_REQUEST` | Cabecera o payload inválido. |
| 404 | `PAYMENT_NOT_FOUND` / `MERCHANT_NOT_FOUND` | Recurso inexistente. |
| 409 | `IDEMPOTENCY_CONFLICT` | Misma clave usada con un payload diferente. |
| 409 | `CONCURRENT_PAYMENT_MODIFICATION` | Actualización concurrente detectada. |
| 422 | `MERCHANT_INACTIVE` | Comercio inactivo. |
| 422 | `CURRENCY_NOT_SUPPORTED` | Moneda distinta a la configurada. |
| 422 | `MERCHANT_LIMIT_EXCEEDED` | Monto superior al máximo del comercio. |
| 422 | `CAPTURE_EXCEEDS_AUTHORIZATION` | La captura acumulada excede la autorización. |
| 422 | `PAYMENT_NOT_CAPTURABLE` | Estado incompatible con captura. |

## Dataset y Flyway

Flyway es el único mecanismo de creación y carga de datos. No debe ejecutar manualmente los SQL.

Orden automático:

1. `src/main/resources/db/migration/V1__create_payment_schema.sql`: crea tablas, restricciones e índices.
2. `datasets/V2__seed_merchants.sql`: carga los comercios de prueba.

Comercios precargados:

| ID | Estado | Moneda | Máximo | Uso |
|---|---|---|---:|---|
| `11111111-1111-1111-1111-111111111111` | Activo | PEN | 10,000.00 | Flujo aprobado en soles. |
| `22222222-2222-2222-2222-222222222222` | Activo | USD | 3,000.00 | Pruebas en dólares. |
| `33333333-3333-3333-3333-333333333333` | Inactivo | PEN | 5,000.00 | Prueba de regla `MERCHANT_INACTIVE`. |

`application.yml` incluye ambas ubicaciones en `spring.flyway.locations`, por lo que el dataset se aplica al arrancar la aplicación y durante las pruebas de integración.

## Requisitos locales

- JDK 25.
- Docker Engine o Docker Desktop con Docker Compose v2.
- Puertos libres `5432` y `8080` o variables alternativas.
- No es obligatorio instalar Maven: se incluye Maven Wrapper.

Comprobación:

```bash
java -version
docker version
docker compose version
```

## Levantar la infraestructura

Desde la raíz del proyecto:

### Linux, macOS o WSL

```bash
cd infrastructure
cp .env.example .env
docker compose up -d
docker compose ps
docker compose logs -f postgres
```

### PowerShell

```powershell
Set-Location infrastructure
Copy-Item .env.example .env
docker compose up -d
docker compose ps
```

El servicio PostgreSQL estará disponible en `localhost:5432` y se considerará listo cuando el health check indique `healthy`.

Detener sin borrar datos:

```bash
cd infrastructure
docker compose down
```

Recrear completamente la base y volver a ejecutar Flyway/dataset:

```bash
cd infrastructure
docker compose down -v
docker compose up -d
```

## Ejecutar el microservicio

Desde la raíz, después de levantar PostgreSQL:

### Linux, macOS o WSL

```bash
./mvnw clean spring-boot:run
```

### Windows

```powershell
.\mvnw.cmd clean spring-boot:run
```

La aplicación inicia en `http://localhost:8080`.

### Ejecutar el JAR

```bash
./mvnw clean package
java -jar target/payment-processing-poc-1.0.0-SNAPSHOT.jar
```

### Variables configurables

| Variable | Default | Uso |
|---|---|---|
| `SERVER_PORT` | `8080` | Puerto HTTP. |
| `DB_URL` | `jdbc:postgresql://localhost:5432/payment_processing` | URL JDBC. |
| `DB_USERNAME` | `payment_user` | Usuario de PostgreSQL. |
| `DB_PASSWORD` | `payment_password` | Contraseña de PostgreSQL. |
| `DB_MAX_POOL_SIZE` | `10` | Máximo de conexiones HikariCP. |
| `DB_MIN_IDLE` | `2` | Conexiones mínimas inactivas. |
| `POSTGRES_PORT` | `5432` | Puerto publicado por Docker Compose. |

En un entorno real, las credenciales deben suministrarse mediante un secret manager y no conservarse en archivos versionados.

## Probar manualmente el servicio

Abra `infrastructure/requests/payment-processing.http` en IntelliJ IDEA y ejecute las solicitudes de arriba hacia abajo. El archivo almacena dinámicamente el `paymentId` obtenido en la autorización.

También puede usar `curl`:

```bash
curl -i -X POST http://localhost:8080/api/v1/payments/authorizations \
  -H 'Content-Type: application/json' \
  -H 'Idempotency-Key: order-2026-000001' \
  -d '{
    "merchantId":"11111111-1111-1111-1111-111111111111",
    "amount":150.00,
    "currency":"PEN",
    "paymentMethod":{
      "type":"CARD_TOKEN",
      "token":"tok_approved_visa",
      "last4":"4242"
    }
  }'
```

Copie el `paymentId` y capture parcialmente:

```bash
curl -i -X POST http://localhost:8080/api/v1/payments/<PAYMENT_ID>/captures \
  -H 'Content-Type: application/json' \
  -H 'Idempotency-Key: capture-2026-000001' \
  -d '{"amount":50.00}'
```

Consulta:

```bash
curl http://localhost:8080/api/v1/payments/<PAYMENT_ID>
```

## Pruebas automatizadas

Ejecutar toda la suite:

```bash
./mvnw clean test
```

Ejecutar compilación, pruebas y empaquetado completo:

```bash
./mvnw clean verify
```

Las pruebas usan el perfil `test`, una base H2 en modo de compatibilidad PostgreSQL y las mismas migraciones Flyway. No requieren Docker.

### Qué valida cada test

| Clase / prueba | Validación |
|---|---|
| `PaymentTest.shouldAuthorizeAndCaptureInTwoSteps` | Autoriza, captura parcialmente y completa el total preservando estados e importes. |
| `PaymentTest.shouldRejectCaptureAboveAuthorizedAmountBeforeCallingAnAdapter` | La invariante de sobrecaptura falla dentro del agregado, antes de tocar infraestructura. |
| `PaymentTest.shouldKeepDeclinedPaymentNonCapturable` | Un pago rechazado no puede capturarse. |
| `PaymentTest.shouldFindCaptureAttemptByIdempotencyKey` | El agregado localiza el intento previo para resolver un replay. |
| `PaymentApplicationServiceTest.shouldReturnSamePaymentWithoutCallingGatewayAgainForSameAuthorizationKey` | Una autorización repetida devuelve el mismo pago y no llama nuevamente al gateway. |
| `PaymentApplicationServiceTest.shouldRejectSameAuthorizationKeyWithDifferentPayload` | La clave repetida con otro monto produce conflicto. |
| `PaymentApplicationServiceTest.shouldReplayCaptureWithoutCallingGatewayAgain` | La captura repetida conserva el importe y no vuelve a invocar al gateway. |
| `PaymentApiIntegrationTest.shouldAuthorizeReplayCaptureReplayAndQueryPayment` | Flujo REST completo con Spring, Jackson 3, validación, Flyway, JPA, headers y consulta. |
| `PaymentApiIntegrationTest.shouldRejectAuthorizationIdempotencyKeyReusedWithDifferentPayload` | Contrato HTTP `409` y código `IDEMPOTENCY_CONFLICT`. |
| `PaymentApiIntegrationTest.shouldReturnProblemDetailWhenCaptureExceedsAuthorization` | Contrato HTTP `422` y `ProblemDetail` para sobrecaptura. |
| `ArchitectureRulesTest.jmoleculesDddRulesMustPass` | Ejecuta las reglas DDD oficiales de jMolecules: pertenencia de entidades, referencias entre agregados, identidades y aislamiento de value objects. |
| `ArchitectureRulesTest.jmoleculesHexagonalRulesMustPass` | Ejecuta la verificación oficial de arquitectura hexagonal basada en los estereotipos jMolecules. |
| `ArchitectureRulesTest.domainMustNotDependOnSpringJpaOrRest` | El dominio permanece independiente de Spring, JPA y Jakarta Validation. |
| `ArchitectureRulesTest.adaptersMustBeNamedAsAdaptersControllersOrHandlers` | Convención de nombres de todos los adaptadores. |

## Verificación realizada sobre este entregable

El proyecto fue verificado antes de empaquetarse con:

- Temurin OpenJDK `25.0.3`;
- Apache Maven `3.9.16`;
- Spring Boot `4.1.0`;
- `mvn clean verify` exitoso;
- **14 pruebas ejecutadas, 0 fallas, 0 errores, 0 omitidas**;
- JAR ejecutable generado;
- bytecode principal compilado con nivel Java 25;
- dos migraciones Flyway aplicadas correctamente durante integración;
- descriptor Docker Compose validado sintácticamente;
- smoke test HTTP real exitoso: health `UP`, autorización `201`, captura parcial `200` y consulta del pago.

## Importar en un IDE

### IntelliJ IDEA

1. Seleccione **Open** y abra la carpeta raíz `payment-processing-poc`.
2. Configure **Project SDK = JDK 25**.
3. Importe el proyecto como Maven si IntelliJ no lo detecta automáticamente.
4. Habilite la delegación de build/run a Maven cuando el JDK esté alojado en WSL.
5. Ejecute `PaymentProcessingApplication` o el objetivo `spring-boot:run`.
6. Use `infrastructure/requests/payment-processing.http` para probar el flujo.

No se requiere Lombok ni procesamiento de anotaciones adicional.

## Consideraciones para evolucionar a producción

La PoC aplica prácticas productivas, pero no pretende sustituir controles regulatorios ni operacionales completos. Antes de producción se debería incorporar, según el contexto:

- autenticación y autorización de clientes de API;
- mTLS y gestión de secretos/certificados;
- integración con un PSP/adquirente real, timeouts, circuit breaker y política de reintentos segura;
- cifrado/tokenización administrada y evaluación PCI DSS;
- outbox transaccional y broker solo cuando existan integraciones asíncronas reales;
- trazas, métricas de negocio, logs correlacionados y alertas;
- rate limiting, antifraude y controles de velocity;
- conciliación, reversos, anulaciones, devoluciones y expiración de autorizaciones;
- pruebas contra PostgreSQL real en CI mediante Testcontainers;
- OpenAPI publicado y pruebas de contrato con consumidores;
- estrategia de alta disponibilidad, backups, RPO/RTO y migraciones expand/contract.

## Solución de problemas

### PostgreSQL no inicia

```bash
cd infrastructure
docker compose logs postgres
```

Verifique que el puerto configurado esté libre. Si cambió `POSTGRES_PORT`, actualice también `DB_URL` al ejecutar el servicio.

### Flyway indica checksum inválido

No modifique una migración ya aplicada. Para desarrollo local puede recrear el volumen:

```bash
cd infrastructure
docker compose down -v
docker compose up -d
```

### Maven rechaza el JDK

El proyecto exige Java 25 mediante Maven Enforcer. Revise:

```bash
java -version
./mvnw -version
```

Ambos deben mostrar un JDK 25 activo.
