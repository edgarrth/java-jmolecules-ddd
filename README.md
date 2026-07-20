# Payment Processing PoC

PoC de microservicio REST para la implementacion de **jMolecules**, usa **autorización, captura parcial o total y consulta de pagos tokenizados**,
implementado con **Java 25**, **Spring Boot 4.1**, **DDD**, **arquitectura hexagonal**.

## Sobre JMolecules
jMolecules es una librería que permite representar de forma explícita los conceptos de Domain-Driven Design y arquitectura hexagonal dentro del código Java.

Su principal beneficio es mejorar la claridad del proyecto. Al implementar interfaces como AggregateRoot, Entity, ValueObject, Identifier o Repository, es posible identificar rápidamente la responsabilidad de cada clase dentro del modelo de dominio.

Por ejemplo, al implementar AggregateRoot se indica que una clase es la raíz de un agregado y que debe controlar las reglas e invariantes relacionadas con dicho agregado. De la misma manera, ValueObject permite identificar objetos definidos por sus valores y no por una identidad propia.

jMolecules también permite expresar los componentes de una arquitectura hexagonal mediante anotaciones como @PrimaryPort, @SecondaryPort, @PrimaryAdapter y @SecondaryAdapter. Esto facilita distinguir los casos de uso, los puertos y las implementaciones que conectan el dominio con tecnologías externas.

Otro beneficio importante es que la arquitectura puede validarse automáticamente. Mediante las reglas de jMolecules para ArchUnit, las pruebas verifican que el código respete las dependencias definidas por DDD y por la arquitectura hexagonal.

Estas validaciones permiten detectar, por ejemplo, si el dominio depende directamente de una clase de infraestructura, si un adaptador se encuentra en una capa incorrecta o si existen dependencias no permitidas entre los componentes.

Al ejecutar mvn verify, las reglas arquitectónicas se evalúan junto con las pruebas unitarias y de integración. Una violación de arquitectura provoca que la compilación falle, evitando que el problema llegue a etapas posteriores del desarrollo.

jMolecules también ayuda a estandarizar la implementación de microservicios. Todos los equipos pueden utilizar los mismos conceptos y convenciones para representar agregados, entidades, value objects, repositorios, puertos y adaptadores.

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

## Tecnologías y versiones

| Tecnología | Versión/criterio |
|---|---|
| Java | 25; Maven Enforcer exige `[25,26)`. |
| Spring Boot | 4.1.0. |
| Maven Wrapper | 3.3.4 |
| jMolecules | BOM 2025.0.2: core 2.0.1 e integraciones 0.33.0. |
| PostgreSQL | Imagen `postgres:18.3-alpine`. |
| ArchUnit | 1.4.2. |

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

El agregado registra `PaymentAttempt` y acumula eventos de dominio. La aplicación extrae los eventos, persiste el agregado
y luego los publica dentro de la transacción; el manejador está configurado para actuar después del commit.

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

Las entidades JPA están separadas del modelo de dominio. `PaymentPersistenceMapper` rehidrata y persiste el agregado,
incluidos sus intentos. Las restricciones de base de datos refuerzan las invariantes críticas:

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

`application.yml` incluye ambas ubicaciones en `spring.flyway.locations`, por lo que el dataset se aplica al arrancar la aplicación y durante las pruebas de integración.

## Levantar la infraestructura

Desde la raíz del proyecto:

### Linux, macOS o WSL

```bash
cd infrastructure
cp .env.example .env
docker compose up -d
```

## Ejecutar el microservicio

Desde la raíz, después de levantar PostgreSQL:

### Linux, macOS o WSL

```bash
mvn clean verify
mvn spring-boot:run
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
mvn clean test
```

Ejecutar compilación, pruebas y empaquetado completo:

```bash
mvn clean verify
```
