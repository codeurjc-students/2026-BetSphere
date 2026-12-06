# Pruebas de BetSphere

| Tipo | Carpeta | Punto de entrada y ejemplo |
| --- | --- | --- |
| E2E de API REST | `backend/src/test/java/es/codeurjc/betsphere/e2e/api/` | Petición HTTP con Rest Assured. `CompetitionApiE2ETest` comprueba la respuesta de la API de competiciones. |
| E2E de UI | `backend/src/test/java/es/codeurjc/betsphere/e2e/ui/` | Interacción con la interfaz en Chrome. `BetSphereUiE2ETest` comprueba lo que puede hacer y ver el usuario. |
| Integración servidor–base de datos | `backend/src/test/java/es/codeurjc/betsphere/integration/database/` | Llamada a Java con MySQL real. `MatchIntegrationTest` comprueba que el servicio recupera la página solicitada. |
| Integración cliente–API REST | `backend/src/test/java/es/codeurjc/betsphere/integration/clientapi/` | Llamada directa al código TypeScript contra la API real. `BrowserClientApiIntegrationTest` ejecuta ese código en Chrome. |
| Contrato web y seguridad | `backend/src/test/java/es/codeurjc/betsphere/integration/web/` | MockMvc con la cadena real de seguridad y servicios simulados. `CalendarImportRestControllerTest` comprueba permisos, CSRF, autoría y contratos HTTP sin MySQL. No es una E2E de la aplicación completa. |
| Unitaria de servidor | `backend/src/test/java/es/codeurjc/betsphere/unit/service/` | Código Java con dependencias controladas mediante Mockito. `MatchServiceTest` comprueba la lógica de paginación. |
| Unitaria de cliente | `frontend/tests/unit/` | Código TypeScript o componentes React con Vitest. `LoadMore.test.tsx` comprueba la respuesta del botón a sus propiedades y al clic. |

Las pruebas HTTP del catálogo tienen clases dedicadas a deportes, competiciones, equipos, listado de partidos y detalle de partido. Las pruebas HTTP de autenticación y administración también tienen clases propias. Las integraciones de catálogo y cuenta con MySQL se pueden localizar en `CatalogDatabaseIntegrationTest` y `AccountDatabaseIntegrationTest`.

Las dos suites de navegador comparten el arranque de Chrome, Vite, Spring, MySQL y el almacenamiento compatible con S3 mediante `support/BrowserTestSupport.java`. En la E2E de UI el test entra por una interacción como pulsar un botón. En la integración cliente–API el test invoca una función TypeScript y verifica su comunicación con el servidor. Una E2E HTTP también puede verificar que un efecto de la petición se ha persistido. Las integraciones servidor–BD entran directamente por Java.

## Referencias externas (P4-03, en desarrollo)

| Suite | Comportamiento que verifica |
| --- | --- |
| `ExternalReferencesTest` | Validación de identificadores, límite de 1000 caracteres ASCII para equipos, normalización del código de competición, IDs numéricos positivos de partido y referencias obligatorias. |
| `ExternalTeamReferenceIntegrationTest` | Persistencia de la identidad del equipo y de sus datos locales tras renombrarlo, unicidad de los vínculos y almacenamiento completo de IDs de 1000 caracteres que difieren en el último carácter. |
| `ExternalCompetitionReferenceIntegrationTest` | Conservación de la competición y sus relaciones, correspondencias independientes para distintas ligas y rechazo de códigos o vínculos locales duplicados. La referencia es única e independiente de la temporada. |
| `ExternalMatchReferenceIntegrationTest` | Conservación de los IDs locales, participantes y referencia al cambiar la hora de inicio, rechazo de vínculos duplicados y eliminación de la referencia sin borrar el partido. Usa los repositorios; no acredita todavía la idempotencia de un importador. |
| `ExternalTeamServiceTest` | Prioridad del ID externo sobre el nombre, conservación de datos locales, revisión de candidatos, creación, elección manual, repetición de vínculos, conflictos y competición válida. |
| `ExternalTeamServiceIntegrationTest` | Persistencia de un solo equipo, referencia e inscripción tras repetir la resolución; revisión sin efectos y elección manual que conserva los datos locales. |
| `FootballDataClientTest` | Petición HTTP con competición, temporada y cabecera de autenticación; conversión del JSON; estados, fechas y marcadores; errores HTTP y de conexión; respuestas inconsistentes y arranque sin token. Usa `MockRestServiceServer` sin red ni credenciales reales. |
| `CalendarImportServiceTest` | Orden de consulta y escritura, errores del proveedor, parámetros, autor y competición válida antes de hacer peticiones. |
| `CalendarImportWriterTest` | Creación, repetición sin escritura, nueva fecha con cuotas conservadas, candidatos, conflictos manuales, resultados históricos, datos incompletos y cambio del vínculo. |
| `CalendarImportIntegrationTest` | Misma identidad al repetir el calendario y cambiar la fecha, partido pendiente por equipo sin resolver y rollback real de equipos, referencias e inscripciones ante un fallo del dominio. |
| `CompetitionImportServiceTest` | Configuración normalizada, repetición sin duplicar, conflictos de vínculo, deporte válido y confirmación de equipos con el proveedor de la competición. |
| `CalendarImportRestControllerTest` | Permisos de anónimo, usuario y administrador; CSRF; 201/200 de configuración; autor obtenido del principal; DTO de pendientes; confirmación de equipos y traducción de errores. |
| `ExternalReferenceDeletionServiceTest` | Orden de limpieza antes del borrado local, conservación de otros recursos, rechazo sin tocar referencias y errores de limpieza que impiden borrar la entidad. |
| `ExternalReferenceDeletionIntegrationTest` | Borrado real de partido, equipo y competición vinculados; preservación de relaciones ajenas; rechazo de competiciones con equipos aunque no tengan partidos; demás rechazos por partidos existentes y rollback que restaura la entidad y su referencia. |

El servicio y los endpoints administrativos ya coordinan la importación; la interfaz sigue pendiente. Desde `backend`, las pruebas unitarias se ejecutan sin Docker:

```powershell
.\mvnw.cmd test '-Dtest=ExternalReferencesTest,ExternalTeamServiceTest,TeamServiceTest'
```

La coordinación de la importación y sus reglas se comprueban con:

```powershell
.\mvnw.cmd test '-Dtest=CalendarImportServiceTest,CalendarImportWriterTest,MatchServiceTest,ExternalTeamServiceTest,FootballDataClientTest'
```

La configuración y el contrato HTTP se comprueban sin Docker con:

```powershell
.\mvnw.cmd test '-Dtest=CompetitionImportServiceTest,CalendarImportRestControllerTest,CalendarImportServiceTest,CalendarImportWriterTest'
```

La prueba MVC registra una sola vez `springSecurityFilterChain`, que ya contiene el filtro JWT, y usa el endpoint CSRF real. Las identidades devueltas por el validador JWT y los servicios de negocio se simulan: se comprueban permisos y contratos, no firmas JWT, inicio de sesión real ni persistencia. El mapeador REST es real y comprueba la respuesta JSON.

Los borrados y su integración con los servicios existentes se verifican localmente con:

```powershell
.\mvnw.cmd test '-Dtest=ExternalReferenceDeletionServiceTest,TeamServiceTest,CompetitionServiceTest,MatchServiceTest,CalendarImportWriterTest,ExternalTeamServiceTest'
```

La consulta al proveedor y su traducción se prueban sin Docker ni acceso a Football-Data.org:

```powershell
.\mvnw.cmd test '-Dtest=FootballDataClientTest'
```

`src/test/resources/football-data/calendar.json` es un ejemplo sintético para estas pruebas; no es una captura de una petición real ni acredita la cobertura de una cuenta. El servidor simulado comprueba la URL y la credencial ficticia. La prueba de arranque fuerza un token vacío para no depender de las variables del equipo.

Las pruebas de persistencia requieren Docker disponible para arrancar MySQL con Testcontainers:

```powershell
.\mvnw.cmd test '-Dtest=ExternalTeamReferenceIntegrationTest,ExternalCompetitionReferenceIntegrationTest,ExternalMatchReferenceIntegrationTest,ExternalTeamServiceIntegrationTest,CalendarImportIntegrationTest,ExternalReferenceDeletionIntegrationTest'
```

Comprobación local del 06/12/2026, con las reglas de borrado completas: **30 pruebas pasaron**, sin errores ni omisiones (`ExternalReferenceDeletionServiceTest`: 10, `SportServiceTest`: 3, `CompetitionServiceTest`: 2, `TeamServiceTest`: 2 y `MatchServiceTest`: 13). Se recompilaron las 103 clases principales y las 47 clases de prueba. Se verificó expresamente que una competición con equipos, aunque no tenga partidos, conserva su referencia y no puede borrarse.

Se usó `.\mvnw.cmd -f verification-p4-03.pom.xml test '-Dtest=ExternalReferenceDeletionServiceTest,SportServiceTest,CompetitionServiceTest,TeamServiceTest,MatchServiceTest'`. La copia temporal del POM solo cambiaba `build.directory` para evitar clases con errores pendientes en `target`; se retiró al terminar y el POM original no se modificó. Informes: `C:/Users/cmhug/AppData/Local/Temp/betsphere-p4-03-delete-rules-41cd27a564c644f9ad5f48a578f7544f/surefire-reports/`.

Las **24 pruebas de persistencia** siguen pendientes, incluidas las siete de borrado: la última llamada a `docker info` devolvió permiso denegado al conectar con `dockerDesktopLinuxEngine`. Estas pruebas están escritas y compiladas, pero todavía no acreditan el comportamiento real de las claves foráneas, el bloqueo concurrente ni el rollback en MySQL. El recorrido HTTP completo contra MySQL y Full CI sobre el commit de la PR también siguen pendientes. No se hicieron peticiones reales al proveedor.

## Ejecución

La prueba `MatchLifecycleApiE2ETest#lastModificationUsesTheAuthenticatedAuthorAndSurvivesRejectedOrRepeatedChanges` comprueba la última modificación con dos administradores, la resistencia a datos falsificados en la petición, las fechas del servidor y la privacidad de la respuesta pública. Las operaciones rechazadas o repetidas sin cambios deben conservar la autoría y fecha existentes. `MatchServiceTest` usa un reloj fijo y comprueba que no se pueda escribir sin autor. La presentación de estos datos se verifica en `match-operations.test.tsx`.

La gestión de estados y marcadores tiene cobertura en `MatchLifecycleApiE2ETest` (permisos, reglas por deporte, cierre e idempotencia), `MatchServiceTest` (validación y formato), `match-operations.test.tsx` (rutas protegidas, formularios, errores y revalidación) y `match-updates.test.ts` (contratos de escritura del cliente). `BetSphereUiE2ETest#administratorCanManageFootballBasketballAndTennisScores` recorre la gestión de los tres deportes y comprueba el marcador público, el ancho móvil y el foco de teclado.

El siguiente comando ejecuta todas las pruebas de Maven. Lánzalo desde `backend` en PowerShell con Docker activo y las dependencias del frontend instaladas.

```powershell
.\mvnw.cmd clean verify
```

Este filtro reproduce la selección de Basic Backend CI.

```powershell
.\mvnw.cmd test '-Dtest=!**/e2e/ui/**,!**/integration/clientapi/**'
```

Los comandos de Vitest y de compilación se ejecutan desde `frontend`.

```powershell
npm.cmd run test:coverage
npm.cmd run build
```

Full CI ejecuta `xvfb-run ./mvnw clean verify` en Linux y ejecuta Vitest y la compilación del frontend. La fase `verify` genera el informe de JaCoCo y exige al menos un 70 % de cobertura de líneas en el backend. Vitest exige el mismo mínimo en el cliente. Ejecutar únicamente `mvn test` no alcanza la comprobación de JaCoCo. La ejecución limpia evita reutilizar datos de cobertura de pruebas anteriores.

Los informes de Maven están en `backend/target/surefire-reports/`. Los informes de cobertura están en `backend/target/site/jacoco/` y `frontend/coverage/`. Full CI guarda los informes disponibles en el artefacto `coverage-reports`, incluso si falla un paso anterior. El umbral configurado no demuestra por sí solo el porcentaje: debe consultarse el informe de una ejecución completa del commit evaluado.

## Verificación de la búsqueda de partidos

| Nivel | Prueba y comportamiento |
| --- | --- |
| Unitaria del servidor | `MatchServiceTest`: normalización de criterios, delegación al repositorio, paginación e inclusión de partidos programados atrasados. |
| Integración servidor-BD | `MatchIntegrationTest`: búsqueda por local o visitante sin distinguir mayúsculas, filtros combinados, metadatos de paginación, resultados vacíos y inclusión de partidos programados aunque su fecha haya pasado. |
| E2E de API | `MatchApiE2ETest`: parámetros HTTP `q`, `status`, `page` y `size` contra el servidor y MySQL reales. |
| Unitaria del cliente | `matches.test.tsx` y `catalog-service.test.ts`: búsqueda y estado al cargar más, limpieza de filtros, codificación de parámetros y señal de cancelación. |
| Integración cliente-API | `BrowserClientApiIntegrationTest`: el servicio TypeScript consulta la API real con ambos filtros, recorre las páginas y comprueba una búsqueda sin coincidencias. |
| E2E de interfaz | `BetSphereUiE2ETest`: escritura en el buscador, selección de estado, carga de más resultados sin duplicados y recuperación del listado al limpiar una búsqueda vacía. |

### Última comprobación local: 27/11/2026

En la rama `fix/p3-51-coverage-search-tests`, Vitest completó 88 pruebas en 25 archivos y midió un **77,64 % de cobertura de líneas (521/671)** del cliente. La ejecución usó la configuración de cobertura del proyecto, con workers `threads` y resolución `preserveSymlinks` para evitar una restricción local de arranque de Vite. También pasaron las 21 pruebas unitarias del backend, la comprobación de TypeScript y ESLint.

La integración con MySQL quedó bloqueada por un error de permisos al conectar con el motor Docker desde el entorno de ejecución. Por ello, la cobertura completa del backend y las suites de navegador siguen pendientes de una ejecución completa en una terminal con acceso a Docker o en Full CI. Estos resultados parciales no acreditan todavía el 70 % del backend ni el éxito de las nuevas pruebas de integración y E2E.

