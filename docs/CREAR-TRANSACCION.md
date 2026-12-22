# Cómo agregar una operación nueva

En APX se avanza siempre de abajo hacia arriba: **DTO → librería → transacción**. Cada capa solo conoce a la de abajo.
Antes de escribir código, contesta estas preguntas.

| Pregunta | Si la respuesta es sí... |
|---|---|
| ¿La operación usa una entidad que no existe? | Crea o amplía un DTO en `SIMUC001` (o un DTO nuevo `SIMUC002`). Si la entidad ya existe, reutiliza `AccountDTO` |
| ¿La operación es sobre cuentas? | Va en la librería `SIMUR001`. No crees otra librería para la misma entidad |
| ¿Hace falta un método nuevo en la librería? | **Un método por operación**, que empiece con `execute` (General, págs. 38-39). Nada de un `execute(String action, ...)` genérico (contenedor mágico, Patrones y antipatrones, pág. 1) |
| ¿Hay un error de negocio nuevo? | Registra un código de aviso nuevo en `config/advices-SIMU.properties` |
| ¿Qué código de transacción toca? | El siguiente libre: `SIMUT001` a `SIMUT005` ya están ocupados |

## 1. La librería

1. **Consulta con nombre:** agrégala en `uuaa-simu/SIMUR001IMPL/src/main/resources/sql-SIMUR001IMPL.properties`, con
   el esquema (`SIMU.`) y variables BIND (`:nombre`):
   ```properties
   account.algo=SIMU;SELECT ... FROM SIMU.T_SIMU_ACCOUNT WHERE ... = :parametro
   ```
2. **Firma del método:** declárala en la interfaz `uuaa-simu/SIMUR001/.../SIMUR001.java`. Solo DTOs y tipos simples,
   sin `throws`, y un Javadoc que diga qué avisos puede dejar.
3. **Implementación:** va en `SIMUR001Impl`. Accede a datos solo con `this.jdbcUtils`. Si algo falla por negocio,
   usa `this.addAdvice(CÓDIGO, argumentos...)` y devuelve `null` (no lances excepciones). Solo puedes capturar las
   excepciones permitidas, por ejemplo `DuplicateKeyException` o `NoResultException`.
4. **Pruebas:** van en `SIMUR001ImplTest`, siguiendo el patrón que ya está ahí (Arquitectura, págs. 191-193):
   - `@Mock JdbcUtils` y `@InjectMocks SIMUR001Impl`;
   - `ThreadContext.set(new Context())` en el `setUp`;
   - un caso por camino (caso feliz y cada aviso).

> Las pruebas unitarias de la librería **no ejecutan el SQL** (`JdbcUtils` es un mock). El SQL se prueba al llamar la
> transacción desplegada (Bruno): son las pruebas de integración.

## 2. La transacción

1. **Copia una transacción parecida.** Por ejemplo, copia `uuaa-simu/SIMUT001-01-MX` como `uuaa-simu/SIMUT00N-01-MX`
   y borra su carpeta `target`.
2. **Renombra** (en APX lo hace la APX CLI con `apx init transaction`):

   | Dónde | Qué cambia |
   |---|---|
   | `pom.xml` | `artifactId`, `name`, el comentario y el `Bundle-Activator` (`com.bbva.simu.SIMUT00N01MXTransaction`) |
   | `src/main/resources/` | El descriptor pasa a llamarse `SIMUT00N-01-MX.xml` |
   | `src/main/java/com/bbva/simu/` | La clase pasa a ser `SIMUT00N01MXTransaction` |
   | `src/test/java/com/bbva/simu/` | La prueba pasa a ser `SIMUT00N01MXTransactionTest` |

3. **Escribe el descriptor** (General, pág. 91): `transactionName="SIMUT00N"`, `paramsIn`, `paramsOut` y
   `description`. Cada parámetro lleva:
   ```xml
   <parameter order="1" name="statusType" type="String" length="10" mandatory="1"/>   <!-- String, Long o Double -->
   <dto order="1" name="account" package="com.bbva.simu.dto.accounts.AccountDTO" artifact="SIMUC001" mandatory="1"/>
   <list order="1" name="accountList" mandatory="0">
       <dto package="com.bbva.simu.dto.accounts.AccountDTO" artifact="SIMUC001"/>
   </list>
   ```
   Al compilar se genera `AbstractSIMUT00N01MXTransaction` en `target/generated-sources/apx`, con un getter por
   entrada y un setter por salida. Ábrela para ver los nombres exactos: `statusType` se convierte en
   `getStatustype()`.
4. **Escribe `execute()`:**
   ```java
   SIMUR001 simuR001 = this.getServiceLibrary(SIMUR001.class);
   // leer la entrada con los getters generados, llamar a la librería...
   if (this.getAdvice() == null) {
       // escribir la salida con los setters generados
       this.setSeverity(Severity.OK);
   } else {
       this.setSeverity(Severity.ENR);   // o RESOURCE_NOT_FOUND_ENR, EWR... según el aviso
   }
   ```
   No escribas otros métodos públicos ni accedas a datos desde la transacción: la puerta de calidad lo bloquea.
5. **Pruebas:** usa el patrón de la doc (Arquitectura, págs. 166-169), que ya trae la prueba que copiaste.
   - La transacción es una subclase anónima que sobrescribe `getParameter`, `addParameter` y `getServiceLibrary`
     sobre mapas que controla la prueba.
   - La librería es un `@Mock`. Para simular un aviso, haz que el mock lo agregue:
     `transaction.getContext().addAdvice(new Advice("SIMU0000000N"))`.
6. **Registra el módulo** en `uuaa-simu/pom.xml`, dentro de `<modules>`.

## 3. Desplegar y probar

1. `./sim deploy`. Despliega toda la unidad, porque cambió la interfaz de la librería (ver
   [DESPLIEGUE.md](DESPLIEGUE.md#qué-despliego-según-lo-que-cambié)).
2. `./sim status`: tu transacción debe salir como «transaccion registrada».
3. En Bruno, duplica una petición y cambia:
   - `logical-transaction-code`;
   - el cuerpo;
   - las pruebas (`res.getStatus()`, `res.getHeader("return-code")` y `res.getBody().data...`).
4. Prueba también los caminos de error: un parámetro obligatorio que falta, valores inválidos y cada aviso.

## 4. Revisión

Repasa el [checklist de REGLAS.md](REGLAS.md#checklist-de-revisión-antes-de-desplegar).
