# Uso del simulador

## Requisitos

- **JDK 17 o superior.** Comprueba con `java -version`.
- **Conexión a Maven Central la primera vez.** El wrapper `mvnw` descarga Maven 3.9.11 y las dependencias; después ya
  no hace falta salvo que cambien las versiones.
- **Bruno** ([usebruno.com](https://www.usebruno.com)) para probar las transacciones. Opcional: el CLI de Bruno
  (`npx @usebruno/cli`), que necesita Node.js 18 o superior.
- **Sistema operativo:** Windows, macOS o Linux. No hace falta PowerShell ni Git Bash.

## Arrancar

```bash
./sim start
```

> **En Windows** escribe `.\sim.cmd` donde estas guías dicen `./sim`, por ejemplo `.\sim.cmd start`. Funciona en
> PowerShell y en cmd. En PowerShell, `sim start` a secas no funciona («The term 'sim' is not recognized»), porque
> PowerShell no ejecuta lo que está en la carpeta actual sin `.\` delante.

La primera vez compila la arquitectura, que tarda un par de minutos. Cuando aparece «Runtime listo», el runtime ya
responde. **Esa terminal queda ocupada** con el log de Felix: abre otra para trabajar. Para detenerlo, usa **Ctrl+C**
en la terminal del runtime. En Windows, la consola pregunta antes «¿Desea terminar el trabajo por lotes (S/N)?»
(«Terminate batch job (Y/N)?» si Windows está en inglés): responde `S` (o `Y`).

Luego despliega la unidad de despliegue de la UUAA:

```bash
./sim deploy
./sim status
```

La salida de `sim deploy` dice «contexto Spring iniciado» en la librería y «transaccion registrada» en las
transacciones; después, `sim status` debe mostrar los 8 componentes como `Active`.

## URLs

| Qué | URL |
|---|---|
| Canal de las transacciones | `POST http://localhost:8101/APX_Runtime_Online/PGRestService` |
| Estado (bundles, contextos Spring, transacciones) | <http://localhost:8101/APX_Runtime_Online/system/status> |
| Consola web de Felix (usuario y clave: `admin`) | <http://localhost:8101/APX_Runtime_Online/system/console/bundles> |
| Consola de H2 | <http://localhost:8101/APX_Runtime_Online/h2console> |

Datos para la consola de H2:
- **JDBC URL:** `jdbc:h2:file:<ruta del repo>/runtime/data/simu`, sustituyendo la ruta absoluta (en Windows, con `/`).
- **Usuario:** `sa`, sin clave.
- **Tabla:** `SIMU.T_SIMU_ACCOUNT`.

## Llamar a una transacción

### Con Bruno

Abre la carpeta `bruno/` como colección (*Open Collection*) y elige el entorno **local**. Las peticiones están
numeradas en el orden en que conviene ejecutarlas, y cada una trae sus pruebas (status y `Return-Code`) y una nota en
*Docs*. Para correrlas todas, usa el *Runner* de la colección (*Run Collection*).

Con Bruno 4:
- La primera vez abre una bienvenida: elige *I'll explore on my own*. La «Sample API Collection» que trae es de
  ejemplo y no tiene que ver con el simulador.
- **No conviertas la colección.** Bruno ofrece «Migrate to YML» o «Convert to YML» porque la colección está en formato
  `.bru`. Si lo aceptas, se reescriben todos los archivos de `bruno/`. Cierra el aviso con la ✕.

Desde la terminal:

```bash
cd bruno
npx @usebruno/cli run --env local
```

### Con curl

En PowerShell usa `curl.exe` y comillas dobles escapadas, o mejor usa Bruno.

```bash
curl -i -X POST http://localhost:8101/APX_Runtime_Online/PGRestService \
  -H 'Content-Type: application/json' \
  -H 'logical-transaction-code: SIMUT001' -H 'version-code: 01' -H 'country-code: MX' \
  -d '{"accountId":"0100000001"}'
```

### La respuesta

- `HTTP` y la cabecera `Return-Code`: la severidad (ver [ARQUITECTURA.md](ARQUITECTURA.md#avisos-y-severidad)).
- `Request-Id`: el identificador de la petición; búscalo en el log.
- Cuerpo: `{"data": {parámetros de salida}, "advices": [{code, description, type}]}`. `advices` solo aparece si hubo
  avisos.

## Datos de ejemplo

| accountId | Titular | Divisa | Saldo | Estado |
|---|---|---|---|---|
| 0100000001 | Ana Torres Ruiz | MXN | 15230.50 | ACTIVE |
| 0100000002 | Luis Mendoza Paredes | MXN | 0.00 | ACTIVE |
| 0100000003 | Carla Ibarra Soto | USD | 2750.00 | BLOCKED |
| 0100000004 | Jorge Salas Ochoa | MXN | 0.00 | CLOSED |
| 0100000005 | Elena Vidal Campos | EUR | 980.25 | ACTIVE |

**Para volver a los datos de ejemplo:** detén el runtime, borra la carpeta `runtime/data` y vuelve a arrancar.

## Logs

Todo queda en `runtime/felix/logs/felix.log`, además de verse en la terminal del runtime. Cada petición deja una línea
como esta:

```
INFO sim.runtime.channel.TransactionExecutor - [7c1f...] SIMUT001-01-MX -> Return-Code 00 HTTP 200 (3 ms)
```

## Configuración

| Archivo | Para qué |
|---|---|
| `config/SIMU.properties` | Propiedades de la UUAA (`ApplicationConfigurationService`), p. ej. `account.default.currency` |
| `config/advices-SIMU.properties` | Tabla de errores: código de aviso → descripción |
| `config/db/schema.sql`, `config/db/data.sql` | Esquema y datos de ejemplo (solo la primera vez) |

Los `.properties` se releen solos: no hace falta reiniciar.

Propiedades de la JVM del runtime, para casos especiales:
- `simu.data.path`: dónde está la base;
- `simu.config.path`: dónde está `config/`;
- `simu.cors.origin`: origen permitido si un front llama directo al puerto 8101.

## Problemas frecuentes

| Síntoma | Causa y solución |
|---|---|
| `El puerto 8101 ya esta ocupado` | Ya hay un runtime corriendo (o una instancia que quedó colgada). Detenla con Ctrl+C en su terminal o cierra el proceso `java` |
| `EL PIPELINE FALLO: no se despliega nada` | Lee la salida de Maven de arriba: el error de compilación, la prueba que falló, `Rule violated ... lines covered ratio` (cobertura) o `REGLA APX INCUMPLIDA` (con la regla y su página) |
| `... esta ACTIVE pero la arquitectura lo rechazo` | El bundle arrancó pero su contexto Spring o su registro falló; el mensaje dice por qué. Corrige y vuelve a desplegar, o `sim rollback --module X` |
| HTTP 404 con `ARQ00000002` | La transacción no está desplegada, o las cabeceras `logical-transaction-code`, `version-code` o `country-code` no coinciden con su descriptor |
| HTTP 500 con `NoSuchMethodError` | Cambiaste una interfaz o un DTO y desplegaste solo un módulo: despliega toda la unidad (`sim deploy`) |
| HTTP 500 con `No library publishes ...` | La librería no está activa o su contexto Spring falló: `sim status` |
| `Se necesita Java 17 o superior` | Instala un JDK 17+ y verifica `java -version` |
| La primera compilación falla descargando dependencias | Revisa la conexión a Maven Central (o el proxy de la red) |
