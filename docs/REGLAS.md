# Reglas de APX que aplica el simulador

Cada regla viene de la documentación de APX que entregó Accenture, con su documento y página. La columna «Trato»
dice qué hace el simulador:

- **Bloquea:** `sim deploy` no despliega si la regla falla. Lo comprueba el módulo `architecture/sim-quality` con
  ArchUnit, que corre como prueba en cada componente; o el propio `sim deploy`.
- **Runtime:** la arquitectura la hace cumplir al ejecutar.
- **Revisión:** no se puede automatizar sin falsos positivos; está en el checklist de abajo.

| # | Regla | Fuente | Trato |
|---|---|---|---|
| 1 | Todo el código (clases, métodos, variables y comentarios) se escribe en inglés | Patrones y antipatrones, pág. 1 | Revisión |
| 2 | Antipatrón **Blob**: una librería no concentra la lógica de muchos temas | Patrones y antipatrones, pág. 1 | Revisión |
| 3 | Antipatrón **contenedor mágico**: un método por operación. Ni la librería ni la transacción usan un campo para hacer cosas distintas (p. ej. `action` = «A», «B» o «M») | Patrones y antipatrones, pág. 1 | Revisión |
| 4 | Logs solo con el `LOGGER` de SLF4J: nada de `System.out`, `System.err`, `printStackTrace` ni archivos de log propios | APX Online, pág. 41; Patrones y antipatrones, pág. 2 | **Bloquea** |
| 5 | No se captura `Exception`, `RuntimeException` ni nada que herede de `RuntimeException`. Solo se capturan las excepciones permitidas: las de `com.bbva.apx.exception.*` (p. ej. `BusinessException`, `TimeoutException`, `DuplicateKeyException`, `NoResultException`), `NumberFormatException`, `RestClientException`, `HttpStatusCodeException` y las de la aplicación | Patrones y antipatrones, págs. 6, 10 y 14; APX Online, pág. 44 | **Bloquea** (lista de permitidas) |
| 6 | Una librería no lanza excepciones a su consumidor: reporta los errores con avisos (`addAdvice`) | Patrones y antipatrones, pág. 6 | **Bloquea** (la interfaz no declara `throws`) |
| 7 | Los métodos de la interfaz de librería empiezan con `execute` y tienen como máximo 48 caracteres | General, págs. 38-39 | **Bloquea** |
| 8 | La interfaz de librería devuelve DTOs (o tipos simples), nunca `JSONObject` ni `Map` | Patrones y antipatrones, pág. 24 | **Bloquea** (lista de tipos permitidos) |
| 9 | El acceso a datos se hace solo desde las librerías. Una transacción no usa `JdbcUtils`, `java.sql`, archivos, etc. | Patrones y antipatrones, pág. 12 | **Bloquea** (lista de dependencias permitidas) |
| 10 | La clase de la transacción implementa únicamente `execute()`; los parámetros están en la abstracta generada | General, pág. 88 | **Bloquea** (no puede tener otros métodos públicos o protegidos) |
| 11 | Paquetes: `com.bbva.[uuaa]` para la transacción, `com.bbva.[uuaa].lib.rNNN(.impl)` para la librería y `com.bbva.[uuaa].dto.[dominio]` para el DTO | General, págs. 38 y 88; APX CLI, pág. 67 | **Bloquea** |
| 12 | El pom padre no declara dependencias; cada componente declara las suyas | Patrones y antipatrones, pág. 24 | **Bloquea** (`sim deploy`) |
| 13 | La severidad la decide la transacción; `Severity.ERROR` es solo para la arquitectura | APX Online, págs. 42-44 | **Runtime** (HTTP 500, aviso `ARQ00000008`) |
| 14 | Cobertura de código con JaCoCo | General, pág. 83; Patrones y antipatrones, pág. 27 | **Bloquea** (ver la nota) |
| 15 | Consultas con el nombre del esquema y variables BIND; sin SQL propio de un gestor (p. ej. `ROWNUM`) | Patrones y antipatrones, pág. 12 | Revisión |
| 16 | La clase abstracta generada y los XML `-arc` de la librería no se modifican | General, págs. 37 y 39-40 | Revisión (la abstracta de la transacción se regenera en cada build) |

**Nota sobre la cobertura.** La documentación **no fija un umbral**:
- **Lo que dice la doc:** el pom de ejemplo trae `jacoco.no.coverage = 0.00` (Arquitectura, pág. 261) y remite al
  Quality Gate de Sonar (Patrones y antipatrones, pág. 27).
- **De dónde sale el 80 %:** del material previo de Accenture, que pide **≥ 80 % sobre código nuevo**.
- **Cómo lo aplica el simulador:** exige 80 % de líneas sobre todo el bundle, con
  `jacoco.type.coverage = LINE` y `jacoco.no.coverage = 0.80` en `uuaa-simu/pom.xml`.
- **El DTO:** no cuenta, porque la doc permite excluirlo (Patrones y antipatrones, pág. 27).

## Lo que **no** es regla

Hay cosas que se dicen en el día a día pero que la documentación no respalda; el simulador no las impone:

- **«Normalmente piden 95 % de coverage».** La documentación remite al Quality Gate de Sonar; el material de
  Accenture dice ≥ 80 % sobre código nuevo.
- **«Jenkins ya no se usa».** Las notas de versión hablan de la migración de los pipelines de APX a GitHub Actions
  (Versiones, pág. 4), pero no dicen nada de Jenkins.
- **«El DTO va en su propio proyecto para evitar dependencias circulares».** Que el DTO es un componente propio
  (`UUAAC001`) sí está documentado (APX CLI, págs. 41 y 67). El argumento de las dependencias circulares, no.

Por eso el simulador no impone ninguna de las tres.

En cambio, el prefijo `execute` en los métodos de librería **sí** es obligatorio: la documentación dice que hay una
regla de Sonar que lo comprueba (General, pág. 38).

## Un contraejemplo de la propia documentación

La transacción del codelab de la documentación (`QWAIT00101ESTransaction`, Arquitectura, págs. 163-164) recibe un
parámetro `option` y hace `switch (option)` con los casos `insert`, `update`, `delete`... Es justo el antipatrón
**contenedor mágico** que prohíbe Patrones y antipatrones, pág. 1. Por eso el simulador usa **una transacción por
operación** (`SIMUT001` consultar, `SIMUT002` listar, `SIMUT003` abrir, `SIMUT004` modificar, `SIMUT005` eliminar).

## Checklist de revisión (antes de desplegar)

- [ ] Clases, métodos, variables y comentarios en inglés.
- [ ] Un método de librería por operación, con un nombre que diga qué hace (`executeListAccounts`, no
      `executeQuery(String type)`).
- [ ] La librería no mezcla temas ajenos (Blob) y la transacción no tiene un campo que cambie lo que hace (contenedor
      mágico).
- [ ] La interfaz de la librería solo declara métodos y solo usa DTOs y tipos simples.
- [ ] El acceso a datos está solo en la implementación de la librería, con consultas con nombre en
      `sql-SIMUR001IMPL.properties`, con esquema y variables BIND.
- [ ] Los errores de negocio se reportan con `addAdvice` y el código está registrado en `config/advices-SIMU.properties`.
- [ ] La transacción decide la severidad para cada aviso posible y nunca usa `Severity.ERROR`.
- [ ] No hay `catch (Exception)`; solo se capturan las excepciones permitidas.
- [ ] Logs con el `LOGGER` de SLF4J, en el nivel adecuado (debug, info, warn o error).
- [ ] Hay pruebas para la librería y para la transacción, y la cobertura pasa del 80 %.
- [ ] El descriptor declara todos los parámetros de entrada y salida, con su obligatoriedad y longitud.
- [ ] La colección de Bruno tiene una petición para la transacción nueva, con sus pruebas.
