# Ejercicio 01: contar las cuentas por estado

**Objetivo.** Recorrer el ciclo completo de un componente APX:
1. agregar un método a una librería;
2. crear una transacción nueva;
3. escribir sus pruebas y pasar la cobertura;
4. desplegarla en caliente y hacer rollback;
5. probarla con Bruno.

**Tiempo estimado:** 60 a 90 minutos.

**Antes de empezar**
- Lee [ARQUITECTURA.md](../ARQUITECTURA.md) y ten a la mano [CREAR-TRANSACCION.md](../CREAR-TRANSACCION.md).
- El runtime debe estar corriendo (`./sim start`) con la unidad desplegada (`./sim deploy`).
- La colección de Bruno debe pasar completa.
- **En Windows**, donde esta guía dice `./sim`, escribe `.\sim.cmd` (por ejemplo, `.\sim.cmd deploy`).

## El requerimiento

> Negocio quiere saber cuántas cuentas hay en un estado determinado (`ACTIVE`, `BLOCKED` o `CLOSED`).
> Si el estado no es uno de esos tres, se rechaza la petición con un aviso.

| | |
|---|---|
| Transacción | `SIMUT006-01-MX` |
| Entrada | `statusType`, texto, máximo 10, obligatorio |
| Salida | `accountsNumber`, número entero (`Long`) |
| Estado válido | HTTP 200, Return-Code `00` y `{"data":{"accountsNumber":3}}` |
| Estado inválido | HTTP 409, Return-Code `06`, aviso `SIMU00000003` (ya existe en la tabla de errores) |

Con los datos de ejemplo hay **3** cuentas `ACTIVE`, **1** `BLOCKED` y **1** `CLOSED`.

## Paso 1. La consulta

En `uuaa-simu/SIMUR001IMPL/src/main/resources/sql-SIMUR001IMPL.properties` agrega una consulta con nombre, por ejemplo
`account.count.by.status`, que cuente las filas de `SIMU.T_SIMU_ACCOUNT` con un `STATUS_TYPE` dado.

- Recuerda la forma `clave=recursoLógico;SQL` (General, pág. 44).
- Usa el esquema y una variable BIND (`:statusType`); nunca concatenes el valor (Patrones y antipatrones, pág. 12).

## Paso 2. El método de la librería

1. En la interfaz `SIMUR001`, declara un método que reciba el estado y devuelva el número de cuentas.
   - ¿Cómo debe empezar su nombre? ¿Cuántos caracteres puede tener como máximo? (General, págs. 38-39)
   - ¿Puede declarar `throws`? (Patrones y antipatrones, pág. 6)
   - Escribe su Javadoc, que diga qué aviso deja.
2. Impleméntalo en `SIMUR001Impl`:
   - si el estado no es válido, deja el aviso `SIMU00000003` y devuelve `null`. La clase ya tiene una validación de
     estados que puedes reutilizar;
   - si es válido, ejecuta la consulta con `this.jdbcUtils.queryForLong(...)`.
3. En `SIMUR001ImplTest` agrega al menos dos pruebas: un estado válido (el mock de `jdbcUtils` devuelve un número) y
   uno inválido (verifica el aviso).

Comprueba:

```bash
./mvnw -f uuaa-simu/pom.xml verify -pl SIMUR001IMPL -am
```

Debe terminar en `BUILD SUCCESS`, con «All coverage checks have been met».

## Paso 3. La transacción

1. Copia la carpeta `uuaa-simu/SIMUT001-01-MX` como `uuaa-simu/SIMUT006-01-MX` y borra su `target`.
2. Agrega `<module>SIMUT006-01-MX</module>` en `uuaa-simu/pom.xml`. Sin eso, Maven no encuentra el módulo nuevo.
3. Renombra la transacción completa (tabla en [CREAR-TRANSACCION.md](../CREAR-TRANSACCION.md#2-la-transacción)): el `pom.xml`
   (`artifactId`, `name`, `Bundle-Activator`), el descriptor (archivo y `transactionName="SIMUT006"`), la clase y la
   prueba.
4. Escribe el descriptor `SIMUT006-01-MX.xml` con la entrada y la salida del requerimiento. La salida es un
   `<parameter>` de tipo `Long`.
5. Compila el módulo; antes de compilar, Maven genera la clase abstracta a partir del descriptor:
   ```bash
   ./mvnw -f uuaa-simu/pom.xml compile -pl SIMUT006-01-MX -am
   ```
   Lo más probable es que termine en `BUILD FAILURE`: la clase copiada todavía llama a los métodos de SIMUT001. Es
   normal hasta el paso 6; la clase abstracta ya se generó. Ábrela:
   `uuaa-simu/SIMUT006-01-MX/target/generated-sources/apx/com/bbva/simu/AbstractSIMUT00601MXTransaction.java`.
   ¿Cómo se llaman el getter de `statusType` y el setter de `accountsNumber`?
6. Escribe `execute()`. Debe:
   - obtener la librería;
   - leer el estado;
   - llamar al método nuevo;
   - si no hubo aviso, escribir la salida con `Severity.OK`; si lo hubo, usar `Severity.ENR`.
7. Adapta la prueba: un caso con estado válido y otro donde el mock de la librería deja el aviso.

## Paso 4. Desplegar

Primero, **a propósito**, despliega solo la transacción:

```bash
./sim deploy --module SIMUT006-01-MX
```

Llámala desde Bruno (adelántate a crear la petición del paso 5) o con curl. **¿Qué responde y por qué?**

<details>
<summary>Respuesta</summary>

HTTP 500, Return-Code `12` y un aviso `ARQ00000007` con `NoSuchMethodError`. La transacción se desplegó, pero la
librería que está corriendo es la vieja, sin el método nuevo. Cuando cambia una interfaz (o un DTO), sus consumidores
se despliegan en la misma vuelta: en APX, todos los componentes de una unidad de despliegue comparten versión y se
despliegan juntos (APX CLI, pág. 41).
</details>

Ahora despliega toda la unidad:

```bash
./sim deploy
./sim status
```

La salida del `deploy` debe decir `SIMUT006-01-MX 0.1.0 ACTIVO (bundle …) - transaccion registrada`, y `status`, `Active`.

## Paso 5. Probar con Bruno

En la colección, duplica `01 SIMUT001 Consultar cuenta` y nómbrala `12 SIMUT006 Contar cuentas activas`.
- Cambia `logical-transaction-code` a `SIMUT006` y el cuerpo a `{"statusType": "ACTIVE"}`.
- En *Tests*, comprueba HTTP 200, `return-code` `00` y que `res.getBody().data.accountsNumber` sea `3`.
- Agrega otra petición con un estado inválido de 10 caracteres o menos, por ejemplo `"OPEN"`, que compruebe HTTP 409,
  `06` y el aviso `SIMU00000003`. (Con más de 10 caracteres la rechaza antes la arquitectura, con `ARQ00000005`.)
- Comprueba que tus dos peticiones queden al final de la colección, después de la 11: el Runner las corre en ese
  orden, y entre la 05 y la 09 hay una cuenta de prueba que cambia el conteo.

Corre la colección completa: todo debe pasar.

## Paso 6. El pipeline te protege

Haz cada cambio, intenta desplegar con `./sim deploy --module ...`, lee el mensaje y **deshaz el cambio**:

| Cambio | ¿Qué lo detiene? |
|---|---|
| En `execute()`, agrega `System.out.println(statusType);` | La regla de logs (APX Online, pág. 41) |
| En la librería, cambia un `catch (DuplicateKeyException e)` por `catch (Exception e)` | La regla de excepciones (Patrones y antipatrones, págs. 6, 10 y 14) |
| En `SIMUR001ImplTest`, comenta todas las pruebas menos una | La cobertura (`lines covered ratio is ..., but expected minimum is 0.80`) |
| Renombra tu método de librería a `countAccountsByStatus` | La regla de nombres de los métodos de librería (General, pág. 38) |

En todos los casos, `runtime/felix/deploy` no cambia: **si el pipeline falla, no se despliega nada**.

## Paso 7. Un error que el pipeline no ve, y el rollback

1. En el SQL de tu consulta, cambia el `WHERE` por algo incorrecto, por ejemplo
   `WHERE STATUS_TYPE <> :statusType OR 1 = 1`.
2. `./sim deploy --module SIMUR001IMPL`. **Pasa**: las pruebas unitarias simulan `JdbcUtils` y no ejecutan el SQL.
3. Corre tu petición de Bruno: falla (`expected 5 to equal 3`). Las pruebas de integración atrapan lo que las
   unitarias no ven.
4. Vuelve a la versión anterior sin reiniciar nada:
   ```bash
   ./sim rollback --module SIMUR001IMPL
   ```
5. Corre Bruno otra vez: pasa. Después corrige el SQL en el código. Si no, el próximo `sim deploy` vuelve a subir el
   error.

## Entrega

- [ ] El código del método de librería, la transacción y sus pruebas, en inglés.
- [ ] `./mvnw verify` en verde desde la raíz.
- [ ] La colección de Bruno con tus dos peticiones nuevas, en verde.
- [ ] Respuestas breves:
  1. En el paso 4, ¿por qué falló la llamada cuando desplegaste solo la transacción?
  2. ¿Por qué la severidad es `ENR` y no `EWR` cuando el estado es inválido?
  3. ¿Qué detectó Bruno en el paso 7 que las pruebas unitarias no podían detectar?
- [ ] Revisa el [checklist de REGLAS.md](../REGLAS.md#checklist-de-revisión-antes-de-desplegar).
