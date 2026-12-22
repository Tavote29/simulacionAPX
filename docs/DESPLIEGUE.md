# Despliegue en el simulador (y cómo es en el banco)

## Los comandos

| Comando | Qué hace |
|---|---|
| `sim start [--rebuild]` | Arma el runtime Felix y lo deja corriendo en esa terminal (Ctrl+C para detenerlo). `--rebuild` recompila la arquitectura |
| `sim deploy` | Pipeline de **toda la unidad de despliegue** `uuaa-simu`. Si pasa, despliega en caliente |
| `sim deploy --module X` | Pipeline de `X` (y de los módulos de los que depende). Solo despliega `X` |
| `sim rollback --module X` | Vuelve a la versión anterior de `X`. Si lo repites, deshace el rollback |
| `sim status` | Estado de los bundles, de los contextos Spring y de las transacciones |

En macOS y Linux se escribe `./sim`. En Windows, `.\sim.cmd`, que funciona en PowerShell y en cmd. En PowerShell,
`sim` a secas no funciona, porque PowerShell no ejecuta lo que está en la carpeta actual sin `.\` delante.

## Qué hace `sim deploy`, paso a paso

1. **Revisa que el pom padre no declare dependencias.** Si las declara, no sigue (Patrones y antipatrones,
   pág. 24).
2. **Corre `mvn verify`, el «pipeline».** Incluye:
   - compilación;
   - generación de la abstracta de cada transacción desde su descriptor;
   - pruebas unitarias;
   - cobertura con JaCoCo (mínimo 80 % de líneas en librerías y transacciones);
   - reglas APX (ver [REGLAS.md](REGLAS.md)).
3. **Si algo falla, no despliega nada.** Igual que en el banco, el pipeline corta antes del despliegue.
4. **Si todo pasa, copia cada jar a `runtime/felix/deploy`.** El jar anterior se guarda en `runtime/felix/rollback`.
5. **FileInstall detecta el jar y actualiza el bundle sin reiniciar Felix.**
6. **`sim deploy` espera la confirmación de la arquitectura:**
   - que el bundle quede `Active`;
   - si es una librería, que su contexto Spring arranque;
   - si es una transacción, que quede registrada.

   Si la arquitectura lo rechaza (por ejemplo, un XML de Spring con una clase que no existe), muestra la causa y te
   sugiere el rollback.

## ¿Qué despliego según lo que cambié?

| Cambiaste... | Despliega |
|---|---|
| La lógica de una transacción (`execute()`) | `sim deploy --module SIMUT00n-01-MX` |
| El descriptor de una transacción | `sim deploy --module SIMUT00n-01-MX` |
| La implementación de una librería (`SIMUR001Impl`, su SQL o sus XML) | `sim deploy --module SIMUR001IMPL` |
| **La interfaz** de una librería o **un DTO** | **`sim deploy`** (toda la unidad) |
| Algo de `config/` (avisos, propiedades) | Nada: el runtime lo relee solo |
| La arquitectura (`architecture/`) | `sim start --rebuild` (reinicia) |

Por qué la interfaz y el DTO van con toda la unidad: si despliegas una transacción que llama a un método nuevo de
`SIMUR001`, pero la librería desplegada es la vieja, la transacción revienta con `NoSuchMethodError` (HTTP 500,
Return-Code 12). Por eso en APX **todos los componentes de una unidad de despliegue comparten versión y se despliegan
juntos** (APX CLI, pág. 41).

## Tabla de equivalencias APX ↔ simulador

Aquí está todo lo que el simulador **simplifica** o **no simula**, para que sepas qué será distinto en el banco.

### Desarrollo

| En APX real | En el simulador | Por qué la diferencia |
|---|---|---|
| Creas los proyectos con la APX CLI (`apx init dto`, `apx init library`, `apx init transaction`, `apx add in/out`) (APX CLI) | Copias un módulo existente y lo renombras | La CLI es una herramienta interna del banco |
| La CLI genera la abstracta de la transacción al agregar parámetros, y se versiona | `sim-maven-plugin` la regenera en cada build en `target/generated-sources`, a partir del descriptor | Así no se edita a mano, como pide la doc («no debe modificarse»). Los nombres generados son los mismos |
| El formato interno de `paramsIn`/`paramsOut` del descriptor (la doc solo muestra el elemento raíz, General, pág. 91) | `<parameter>`, `<dto>` y `<list>` con los atributos de las columnas de `apx show in` (APX CLI, págs. 103-105) | El formato exacto no está documentado |
| Tipos de parámetro de la CLI | `String`, `Long`, `Double`, DTO y lista de DTO | Son suficientes para los ejercicios |
| Spring DM (Spring Dynamic Modules) lee los XML de `META-INF/spring` | Un *extender* propio lee **los mismos XML** con Spring 6. Soporta `<osgi:reference>` (`interface`, `bean-name`, `filter`, `timeout`) y `<osgi:service>` | Spring DM está descontinuado y no corre en Java 17. Faltan cardinalidades y listeners |
| El método de fábrica de `ApplicationConfigurationServiceFactory` | `getApplicationConfigurationService(BundleContext)` | La doc solo muestra la referencia (General, pág. 40); se tomó el patrón de `getJdbcUtils` (General, pág. 35) |
| Pruebas con JUnit 4 y Mockito (Arquitectura, págs. 162-193) | Igual | — |
| JDK 17 desde APX 8.2 (Versiones, pág. 6) | Compila con `release 17` y corre en JDK 17 o superior | — |

### Ejecución

| En APX real | En el simulador | Por qué la diferencia |
|---|---|---|
| Entorno local: JBoss + arquitectura APX (`apx start online`, General, págs. 74-75) | Apache Felix 7 + Jetty 12, mismo puerto (8101) y misma ruta | Ligero y sin licencias |
| Los consumidores (ASO, PSI, otras transacciones) invocan las transacciones | Bruno o curl directo a `PGRestService` | ASO está fuera de alcance; exponer verbos REST es trabajo de ASO |
| Cabeceras de la «mochila» GL01 (APX Online, págs. 17 y 36-40) | Se usan `logical-transaction-code`, `version-code` y `country-code` (obligatorias), `request-id`, `user-code`, `branch-code` y unas pocas más | Bastan para elegir la transacción y leer el `RequestHeader` |
| Respuesta de un rechazo de validación de entrada | 409 con Return-Code 06 y un aviso `ARQ0000000n` | No está documentado; es una decisión del simulador |
| Dónde viaja el aviso en la respuesta | En el cuerpo, en `"advices": [{code, description, type}]` | No está documentado; es una decisión del simulador |
| La tabla de errores se registra en la consola de operaciones de APX; cada UUAA tiene su rango de códigos (APX Online, pág. 44) | `config/advices-SIMU.properties` (se relee sola) | Sin consola de operaciones |
| La configuración de la UUAA está en la consola de APX | `config/SIMU.properties` (se relee sola) | Sin consola |
| Oracle o PostgreSQL con JDBC (Patrones y antipatrones, pág. 12) | H2 en archivo (`runtime/data`). El entorno local de APX también usa H2 con h2console (General, pág. 78) | Sin instalar base de datos |
| Esquemas y tablas los crea y administra otro equipo | `config/db/schema.sql` y `data.sql`, que se ejecutan la primera vez | Para empezar rápido |
| La arquitectura captura las excepciones y deshace los accesos transaccionales | Igual: transacción de base de datos por ejecución. `EWR`, `ERROR` y las excepciones no controladas hacen rollback; `ENR` hace commit | — |
| Log de operaciones (ROP), Atenea, consola APX para ver ejecuciones | `runtime/felix/logs/felix.log`, una línea por petición con su `request-id`; la consola web de Felix | Herramientas internas del banco |

### Despliegue

| En APX real | En el simulador |
|---|---|
| Los artefactos no se copian a mano: se publican en Artifactory y se despliegan con Ether | `sim deploy` copia el jar a `runtime/felix/deploy` y FileInstall lo recoge |
| Pipeline en GitHub Actions (Versiones, pág. 4), con build, pruebas, Sonar y las validaciones de Samuel | `mvn verify` con pruebas, JaCoCo y las reglas de `sim-quality` |
| Quality Gate de Sonar: cobertura sobre **código nuevo** (Patrones y antipatrones, pág. 27); el pom de APX trae `jacoco.no.coverage = 0.00` (Arquitectura, pág. 261) | JaCoCo exige **80 % de líneas sobre todo el bundle**. El 80 % viene del material previo de Accenture |
| Reglas de Sonar y comportamientos de Samuel | Las reglas documentadas que se pueden comprobar en el bytecode (ver [REGLAS.md](REGLAS.md)) |
| Versionado con Gitflow (feature, develop, release, hotfix, bugfix) y PR con aprobación | Un solo repositorio, sin ramas obligatorias |
| Rollback: volver a desplegar la versión anterior desde Ether, o el plan de rollback del CRQ | `sim rollback --module X`: un nivel de versión anterior |
| Despliegue por entornos (desarrollo, integración, calidad, producción); a producción con CRQ, Change Lead y Release Manager | Un solo entorno local |
| Sonar, Samuel, Chimera (vulnerabilidades), CRQ, X-Ray, Release Manager y delegación | **No se simulan** |

### Hacia dónde va APX

Las notas de versión 8.3 y 8.4 dicen que, tras la migración a JBoss 8 y Java 17, **«comienza la eliminación de OSGi
de la arquitectura»**, con la evolución hacia contenedores (L-APX) (Versiones, págs. 1 y 4). El modelo de bundles,
servicios y XML de Spring que practicas aquí es el vigente en la documentación, pero puede cambiar en las versiones
siguientes.
