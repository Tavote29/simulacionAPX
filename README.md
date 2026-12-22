# Simulador APX Online

Simulador de entrenamiento «estilo APX Online» para los alumnos de la academia del curso de APX. Permite recorrer en la
laptop el ciclo de un componente: crear una transacción (con su librería y su DTO si hacen falta), probarla con
coverage, desplegarla en caliente con rollback y probarla con Bruno.

> **Reimplementación didáctica.** Todo el código se escribió desde cero a partir de la documentación de APX que
> entregó Accenture. Usa los nombres de clases, métodos y paquetes de la arquitectura para que lo aprendido sirva
> en el banco, pero **no es código de BBVA ni de Accenture** y no contiene su implementación.

## Documentación

| Documento | Para qué |
|---|---|
| [docs/USO.md](docs/USO.md) | Arrancar, URLs, Bruno, datos de ejemplo, logs y problemas frecuentes |
| [docs/ARQUITECTURA.md](docs/ARQUITECTURA.md) | Componentes APX (DTO, librería, transacción), cableado Spring XML, severidad y pila de ejecución |
| [docs/CREAR-TRANSACCION.md](docs/CREAR-TRANSACCION.md) | Paso a paso para agregar una operación |
| [docs/DESPLIEGUE.md](docs/DESPLIEGUE.md) | `sim deploy` y `sim rollback`, qué desplegar según el cambio y la **tabla de equivalencias APX ↔ simulador** |
| [docs/REGLAS.md](docs/REGLAS.md) | Reglas de APX con documento y página, cuáles bloquean el despliegue, y checklist de revisión |
| [docs/guias/01-contar-cuentas.md](docs/guias/01-contar-cuentas.md) | **Ejercicio 01**: crear `SIMUT006-01-MX` de punta a punta |

## Requisitos

- JDK 17 o superior (APX usa Java 17 desde la versión 8.2).
- [Bruno](https://www.usebruno.com) para probar las transacciones (colección en `bruno/`).
- Conexión a Maven Central la primera vez. `mvnw` descarga Maven 3.9.11 y las dependencias.
- Windows, macOS o Linux. No hace falta PowerShell ni Git Bash.

## Arranque rápido

```bash
./sim start          # compila la arquitectura la primera vez; Ctrl+C para detenerlo
```

> **En Windows** escribe `.\sim.cmd` donde estas guías dicen `./sim`, por ejemplo `.\sim.cmd start`. Funciona en
> PowerShell y en cmd. En PowerShell, `sim start` a secas no funciona («The term 'sim' is not recognized»), porque
> PowerShell no ejecuta lo que está en la carpeta actual sin `.\` delante.

En otra terminal:

```bash
./sim status
curl http://localhost:8101/APX_Runtime_Online/system/status
```

Consola de Felix: <http://localhost:8101/APX_Runtime_Online/system/console/bundles> (usuario `admin`, clave `admin`;
la misma ruta y las mismas credenciales que el entorno local de APX).

## Desplegar la UUAA SIMU y llamar a una transacción

```bash
./sim deploy        # pipeline de toda la unidad de despliegue uuaa-simu (DTO, librería y transacciones)
```

Igual que en el entorno local de APX (APX CLI, págs. 142-146): `POST /APX_Runtime_Online/PGRestService`, con la
transacción en las cabeceras y los parámetros de entrada en el cuerpo.

```bash
curl -i -X POST http://localhost:8101/APX_Runtime_Online/PGRestService \
  -H 'Content-Type: application/json' \
  -H 'logical-transaction-code: SIMUT001' -H 'version-code: 01' -H 'country-code: MX' \
  -H 'user-code: U0001' -H 'branch-code: 0182' \
  -d '{"accountId":"0100000001"}'
```

La cabecera `Return-Code` lleva la severidad (`00` OK, `04` WARN, `06` ENR, `08` EWR, `12` ERROR, `64`/`84` recurso
no encontrado) y el código HTTP sigue la tabla de APX Online, págs. 43-44. Los avisos van en `advices`.

| Pieza | Dónde |
|---|---|
| DTO `AccountDTO` | `uuaa-simu/SIMUC001` |
| Interfaz de la librería `SIMUR001` | `uuaa-simu/SIMUR001` |
| Implementación, 4 Spring XML y `sql-SIMUR001IMPL.properties` | `uuaa-simu/SIMUR001IMPL` |
| Transacción `SIMUT00101MXTransaction` y descriptor `SIMUT001-01-MX.xml` | `uuaa-simu/SIMUT001-01-MX` |
| Tabla de errores, configuración y scripts de la base | `config/` |

La base es H2 y vive en `runtime/data`. Para empezar de cero, detén el runtime y borra esa carpeta. La consola de H2
está en <http://localhost:8101/APX_Runtime_Online/h2console> (URL `jdbc:h2:file:<repo>/runtime/data/simu`, usuario
`sa`, sin clave).

### Transacciones de la UUAA SIMU

| Transacción | Operación | Entrada | Salida |
|---|---|---|---|
| `SIMUT001-01-MX` | Consultar cuenta | `accountId` | `account` |
| `SIMUT002-01-MX` | Listar cuentas | — | `accountList` |
| `SIMUT003-01-MX` | Abrir cuenta | `account` (DTO) | `account` |
| `SIMUT004-01-MX` | Modificar titular o estado | `accountId`, `holderName`, `statusType` | `account` |
| `SIMUT005-01-MX` | Eliminar cuenta (solo con saldo cero) | `accountId` | — |

## El pipeline: qué impide un despliegue

`sim deploy` corre `mvn verify` y solo copia los jars si todo pasa:

- compilación y pruebas unitarias;
- **cobertura ≥ 80 % de líneas con JaCoCo** en librerías y transacciones (el DTO está excluido, Patrones y
  antipatrones, pág. 27);
- **reglas APX** (módulo `architecture/sim-quality`, con ArchUnit). Cada regla cita su página de la documentación:
  - nada de `System.out`, `printStackTrace` ni logs propios;
  - solo se capturan las excepciones permitidas, nunca `catch (Exception)`;
  - los métodos de librería empiezan con `execute`, tienen 48 caracteres como máximo, no declaran `throws` y usan DTOs
    o tipos simples;
  - las transacciones no acceden a datos y solo implementan `execute()`;
  - cada clase va en el paquete de su componente;
- el pom padre de la unidad de despliegue no declara dependencias.

## Despliegue en caliente y rollback

```bash
./sim deploy --module SIMUR001IMPL     # build + pruebas; si algo falla, NO despliega
./sim rollback --module SIMUR001IMPL   # vuelve a la versión anterior (repetirlo deshace el rollback)
```

`sim deploy` corre el pipeline local (compilación y pruebas). Si pasa, copia el jar a `runtime/felix/deploy`,
donde lo recoge FileInstall, y guarda el anterior en `runtime/felix/rollback`. Felix no se reinicia.

## Estado

| Fase | Contenido | Estado |
|---|---|---|
| 1 | Runtime Felix, hot deploy y rollback | ✅ |
| 2 | DTO, librería, transacción y canal PGRestService con el contrato de APX | ✅ |
| 3 | CRUD completo, JaCoCo ≥ 80 %, reglas de calidad | ✅ |
| 4 | Colección de Bruno, docs y la guía del primer ejercicio | ✅ |
| 5 | Front (opcional) | pendiente |
