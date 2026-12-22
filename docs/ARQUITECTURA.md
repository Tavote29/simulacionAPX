# Arquitectura del simulador

El simulador reproduce, en la laptop, cómo se organiza y se ejecuta una aplicación **APX Online**. Lo que aprendas
aquí (nombres de clases, métodos, XML y reglas) es lo que vas a encontrar en el banco. Lo que el simulador
**simplifica** está en la tabla de equivalencias de [DESPLIEGUE.md](DESPLIEGUE.md#tabla-de-equivalencias-apx--simulador).

> Las páginas que se citan son de la documentación de APX que entregó Accenture: *General*, *APX Online*,
> *Arquitectura*, *Patrones y antipatrones*, *APX CLI* y *Versiones*.

## Las dos mitades del repositorio

| Carpeta | Qué es | ¿La tocas? |
|---|---|---|
| `architecture/` | **La arquitectura** (en el banco la mantiene otro equipo): runtime OSGi, API con las clases de APX y herramientas de build | No |
| `uuaa-simu/` | **Tu aplicación**: la unidad de despliegue online de la UUAA `SIMU` | Sí |
| `config/` | Configuración de la UUAA, tabla de errores y scripts de la base | Sí, para registrar avisos |
| `bruno/` | Colección de Bruno para probar las transacciones | Sí |

## Componentes de una aplicación APX

Una **UUAA** (unidad aplicativa) agrupa componentes que siguen una nomenclatura fija. Una **unidad de despliegue**
agrupa los componentes que comparten versión y se despliegan juntos (APX CLI, pág. 41).

| Componente | Nombre | Ejemplo en el simulador | Qué contiene |
|---|---|---|---|
| DTO | `UUAA` + `C` + código | `SIMUC001` | Entidades de negocio: datos, sin lógica (APX CLI, pág. 67) |
| Librería (interfaz) | `UUAA` + `R` + código | `SIMUR001` | Solo la interfaz que usan las transacciones (General, pág. 38) |
| Librería (implementación) | `UUAA` + `R` + código + `IMPL` | `SIMUR001IMPL` | Lógica de negocio y acceso a datos (General, págs. 37-38) |
| Transacción | `UUAA` + `T` + código + `-` versión + `-` país | `SIMUT001-01-MX` | La operación que se invoca desde fuera (General, págs. 83-91) |

```mermaid
flowchart LR
    T["SIMUT00n-01-MX<br/>transacciones"] -->|getServiceLibrary| R["SIMUR001<br/>interfaz"]
    I["SIMUR001IMPL<br/>implementación"] -->|implementa y publica| R
    T --> C["SIMUC001<br/>DTO"]
    R --> C
    I --> C
    I -->|JdbcUtils| DB[("H2<br/>SIMU.T_SIMU_ACCOUNT")]
```

Cada capa solo conoce a la de abajo. **El DTO no depende de nadie**, la interfaz solo depende del DTO y la transacción
no sabe nada de la base de datos.

## La librería por dentro

El proyecto de implementación lleva la clase abstracta, la implementación y **cuatro XML de Spring** en
`src/main/resources/META-INF/spring` (General, págs. 37-41):

| Archivo | Lo genera | Qué define |
|---|---|---|
| `SIMUR001-arc-osgi.xml` | La CLI (no se modifica) | Servicios de arquitectura que se importan (`<osgi:reference>`: `applicationConfigurationServiceFactory`, `jdbcUtilsFactory`) y el servicio que la librería exporta (`<osgi:service>`) |
| `SIMUR001-arc.xml` | La CLI (no se modifica) | Beans de arquitectura (`jdbcUtils`, `applicationConfigurationService`) y el bean abstracto `simuR001Abstract` |
| `SIMUR001-app-osgi.xml` | La aplicación | Referencias a **otras librerías de aplicación** |
| `SIMUR001-app.xml` | La aplicación | El bean de la librería (`parent="simuR001Abstract"`) y los que necesite la lógica |

- `SIMUR001Abstract` extiende `AbstractLibrary`, implementa `SIMUR001` y recibe por setters los servicios de
  arquitectura. Lo genera la CLI y no se modifica.
- `SIMUR001Impl` extiende la abstracta e implementa los métodos `execute*`.
- Las consultas van con nombre en `sql-SIMUR001IMPL.properties`, con la forma `clave=recursoLógico;SQL`
  (General, pág. 44). Se ejecutan con `this.jdbcUtils.queryForMap("account.select.by.id", parámetros)`.

## La transacción por dentro

| Archivo | Qué es |
|---|---|
| `SIMUT001-01-MX.xml` | **Descriptor**: los parámetros de entrada (`paramsIn`) y salida (`paramsOut`). Es la especificación de API de la transacción y la arquitectura lo usa para validar y convertir el JSON (General, pág. 91) |
| `AbstractSIMUT00101MXTransaction` | Clase **generada** desde el descriptor: un getter por parámetro de entrada (`getAccountid()`) y un setter por parámetro de salida (`setAccount(...)`) sobre `getParameter`/`addParameter` (Arquitectura, págs. 165-166) |
| `SIMUT00101MXTransaction` | La clase que escribes: **solo implementa `execute()`** (General, pág. 88). Además es el `Bundle-Activator` del bundle (General, pág. 83) |

> Fíjate en los nombres generados: `accountId` se convierte en `getAccountid()` y `accountList` en `setAccountlist`.
> La APX CLI pone en mayúscula la primera letra y el resto en minúsculas (Arquitectura, pág. 166: `getCustomerin()`), y
> el simulador hace lo mismo.

Dentro de `execute()` una transacción:

1. obtiene la librería con `this.getServiceLibrary(SIMUR001.class)` (General, pág. 44);
2. lee la entrada con los getters generados;
3. llama a la librería;
4. revisa los avisos con `this.getAdvice()` y **decide la severidad** con `this.setSeverity(...)`
   (APX Online, págs. 42-43);
5. escribe la salida con los setters generados.

## Avisos y severidad

- **Las librerías y las transacciones** agregan avisos con `addAdvice(código, argumentos...)`. **Solo la transacción**
  fija la severidad (APX Online, pág. 42).
- **Una librería no lanza excepciones** a su consumidor: reporta con avisos (Patrones y antipatrones, pág. 6).
- **La descripción del aviso** sale de la tabla de errores. En el simulador es `config/advices-SIMU.properties`.

| Severidad | Return-Code | HTTP | ¿Deshace la base? | Cuándo |
|---|---|---|---|---|
| `OK` | 00 | 200 | no | Todo bien |
| `WARN` | 04 | 200 | no | Bien, con aviso |
| `ENR` | 06 | 409 | **no** | Rechazo por regla de negocio, sin reversión |
| `EWR` | 08 | 409 | **sí** | Rechazo con reversión de lo escrito |
| `ERROR` | 12 | 500 | sí | **Solo la arquitectura** (APX Online, pág. 44) |
| `RESOURCE_NOT_FOUND_ENR` | 64 | 404 | no | No existe el recurso |
| `RESOURCE_NOT_FOUND_EWR` | 84 | 404 | sí | No existe, con reversión |

Fuente: APX Online, págs. 43-44. Si en `execute()` se escapa una excepción no controlada, la arquitectura responde
`ERROR` y deshace los accesos a la base (Patrones y antipatrones, pág. 6).

## La pila de ejecución de una petición

```mermaid
sequenceDiagram
    participant C as Cliente (Bruno / curl)
    participant A as Arquitectura (PGRestService)
    participant T as Transacción
    participant L as Librería
    participant D as H2
    C->>A: POST /APX_Runtime_Online/PGRestService<br/>cabeceras: logical-transaction-code, version-code, country-code
    Note over A: Pre-acciones: request-id, cabeceras, busca la transacción,<br/>valida y convierte el JSON contra el descriptor
    A->>A: abre transacción de base de datos
    A->>T: execute()
    T->>L: executeGetAccount(accountId)
    L->>D: account.select.by.id
    D-->>L: fila
    L-->>T: AccountDTO (o null + aviso)
    T->>T: setSeverity(...)
    T-->>A: fin
    Note over A: Post-acciones: commit o rollback según la severidad,<br/>Return-Code, HTTP y log con el request-id
    A-->>C: HTTP + Return-Code + {"data": {...}, "advices": [...]}
```

Es el mismo protocolo del entorno local de APX (APX CLI, págs. 142-146): `POST /APX_Runtime_Online/PGRestService`,
con la transacción en las cabeceras, los parámetros por nombre en el cuerpo y la cabecera `Return-Code` en la
respuesta.

## El runtime

El simulador corre en **Apache Felix**, un framework OSGi, como APX. Detalles:

- **Puerto y rutas:** usa el puerto **8101** y la ruta `/APX_Runtime_Online`, como el entorno local de APX
  (General, págs. 74-75).
- **Carga del cableado:** al activarse una librería, la arquitectura lee sus Spring XML, crea los beans y publica el
  servicio. Al detenerse, lo retira.
- **Referencias:** una `<osgi:reference>` es un proxy. Si el servicio desaparece un momento durante un redespliegue,
  espera hasta 10 s en lugar de fallar.
- **Transacciones:** se anuncian al arrancar su bundle. La arquitectura lee su descriptor y comprueba que la clase se
  llame como manda la nomenclatura.
- **Estado:** `/APX_Runtime_Online/system/status` muestra los bundles, el contexto Spring de cada librería y las
  transacciones registradas. `sim status` lo resume.
