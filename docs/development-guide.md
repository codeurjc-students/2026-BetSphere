# Guía de desarrollo

## Índice

- [Introducción](#introducción)
- [Tecnologías](#tecnologías)
- [Herramientas](#herramientas)
- [Arquitectura](#arquitectura)
- [Control de calidad](#control-de-calidad)
- [Despliegue](#despliegue)
- [Proceso de desarrollo](#proceso-de-desarrollo)
- [Ejecución y edición del código](#ejecución-y-edición-del-código)

## Introducción

BetSphere es una aplicación web para consultar un catálogo deportivo y gestionar sus datos. El alcance de la versión 0.1 incluye deportes, competiciones, equipos y partidos, registro e inicio de sesión, perfil con avatar y administración del catálogo. La interfaz también muestra los últimos partidos visitados por cada usuario en ese navegador. Consulta las [funcionalidades de la versión 0.1](functionalities.md) y el [estado de las funcionalidades previstas](detailed-functionalities.md).

El navegador ejecuta una SPA de React que consume una API REST de Spring Boot. MySQL guarda las entidades del catálogo y las cuentas. MinIO proporciona almacenamiento de objetos compatible con S3 para imágenes. Durante el desarrollo Vite y Spring Boot se ejecutan por separado. La imagen distribuida sirve el cliente y la API desde Spring Boot, bajo el mismo origen HTTPS.

## Tecnologías

| Área | Tecnologías | Uso |
| --- | --- | --- |
| Cliente | React, TypeScript, React Router, Vite, Bootstrap y React Bootstrap | Interfaz, rutas, compilación y estilos. |
| Estado del cliente | Zustand y almacenamiento del navegador | Estado de sesión en memoria y registro local de partidos visitados. |
| Servidor | Java 21, Spring Boot y Spring MVC | API REST y distribución del cliente compilado. |
| Seguridad | Spring Security y JWT | Autenticación, renovación de sesión y autorización por rol. |
| Persistencia | Spring Data JPA, Hibernate y MySQL 8.0 | Mapeo y almacenamiento de las entidades relacionales. |
| Intercambio de datos | DTO, MapStruct y Lombok | Contratos de la API, transformación de entidades y reducción de código repetitivo. |
| Imágenes | AWS SDK para S3 y MinIO | Almacenamiento de avatares, logos e iconos. |

## Herramientas

| Herramienta | Uso |
| --- | --- |
| Git, GitHub Issues y GitHub Projects | Control de versiones y seguimiento de tareas. |
| GitHub Actions | Integración continua, compilación de imágenes y publicación de artefactos. |
| Maven Wrapper | Compilación, pruebas y arranque local del servidor. |
| Node.js y npm | Instalación de dependencias, servidor de desarrollo, pruebas y compilación del cliente. |
| Docker, Compose y Docker Hub | Servicios auxiliares locales y distribución del despliegue. |
| Springdoc OpenAPI y Postman | Inspección y pruebas manuales de la API REST. |
| ESLint, Vitest, JUnit, Mockito, Testcontainers, REST Assured, Selenium y JaCoCo | Análisis del cliente, pruebas automatizadas y cobertura. |

## Arquitectura

Los recursos REST usan `/api/v1/{entidades}`, con el nombre en plural. La autorización
se configura en Spring Security, sin añadir un prefijo `/admin` a los recursos.
El controlador recibe el DTO y utiliza su mapper para obtener la entidad que entrega
al servicio. El servicio trabaja con entidades y devuelve entidades; el controlador
las convierte a DTO mediante el mapper antes de responder. Los resultados de
operaciones, como un informe de backfill o importación, son objetos del dominio y
también se convierten en el controlador. Los servicios del dominio no construyen DTO.

El [monedero virtual (P4-06)](wallet.md) mantiene el saldo exacto en `User` y
registra sus cambios en `WalletMovement`, mediante un servicio transaccional.
La guía incluye API, carga de créditos de prueba y migración de saldos existentes.

### Modelo del dominio

El diagrama recoge las entidades principales del catálogo, las estadísticas y las cuentas. Las entidades de vinculación con proveedores se describen a continuación. Los extremos indican cuántas instancias pueden participar en cada relación. Las referencias JPA aparecen como asociaciones y los demás campos como atributos.

```mermaid
classDiagram
direction TB
class Sport {
    -Long id
    -String name
    -String iconUrl
}
class Competition {
    -Long id
    -String name
    -String country
    -String iconUrl
}
class Team {
    -Long id
    -String name
    -String country
    -String logoUrl
}
class TeamStatistics {
    -Long id
    -int season
    -long totalMatches
    -long wins
    -long draws
    -long losses
    -long goalsFor
    -long goalsAgainst
}
class Match {
    -Long id
    -String homeTeam
    -String awayTeam
    -LocalDateTime matchDate
    -Integer season
    -Double homeOdds
    -Double drawOdds
    -Double awayOdds
    -String gameStatus
}
class User {
    -Long id
    -String username
    -String email
    -String password
    -List~String~ roles
    -BigDecimal virtualBalance
    -String avatarUrl
    -Boolean verified18
    -LocalDate birthDate
}
Sport "1" -- "0..*" Competition : deporte
Competition "0..*" -- "0..*" Team : equipos inscritos
Competition "0..1" -- "0..*" Match : competición
Match "0..*" --> "0..1" Team : local
Match "0..*" --> "0..1" Team : visitante
Team "1" -- "0..*" TeamStatistics : estadísticas
Competition "1" -- "0..*" TeamStatistics : competición
```

Cada competición requiere un deporte. Las inscripciones de equipos se guardan en una tabla de unión. Un partido puede conservar los nombres de los participantes aunque las referencias a equipos sean nulas. Las asociaciones local y visitante corresponden a `homeTeamRef` y `awayTeamRef`, respectivamente. Los roles de usuario se guardan como una colección de cadenas y la contraseña se almacena codificada. Los campos de imagen guardan URLs y los binarios se guardan en MinIO. El historial de partidos visitados se guarda en el navegador y carece de entidad JPA.

#### Estadísticas por competición y temporada (P4-05)

`TeamStatistics` almacena un resumen por equipo, competición y año inicial de temporada: `2026` representa `2026/27`. Sus relaciones con `Team` y `Competition` son `ManyToOne`; `Team.statistics` es una colección `OneToMany` diferida. La restricción única `(team_id, competition_id, season)` impide duplicar un ámbito y permite consultarlo directamente por índice. No se carga esa colección ni se recorren los partidos para mostrar un resumen. Los contadores se han retirado de la entidad `Team` y de `TeamDTO`; el cliente consulta el recurso específico.

| Capa | Responsabilidad |
| --- | --- |
| `TeamStatistics`, `TeamStatisticsScope` y `TeamStatisticsChange` | Resumen persistido, identidad de ámbito y diferencias de resultados. El piloto contabiliza fútbol; otros deportes devuelven disponibilidad falsa y métricas nulas. |
| `TeamStatisticsRepository` | Consultas por ámbito y escritura atómica en MySQL. Un `INSERT ... ON DUPLICATE KEY UPDATE` crea el ámbito si falta y un `UPDATE` aplica las diferencias sin perder escrituras simultáneas. Las condiciones del `UPDATE` impiden totales negativos. |
| `TeamStatisticsService` | Lectura, opciones disponibles, contabilización y backfill acotado. Ordena los ámbitos afectados antes de escribir para mantener un orden de bloqueo consistente. Refresca los resúmenes gestionados tras las escrituras nativas. |
| `TeamStatisticsRestController`, `TeamStatisticsMapper` y DTO | Consultas públicas filtradas y backfill exclusivo de administrador con la regla de CSRF existente. No hay un CRUD público de contadores ni serialización de entidades. |

`Match.season` conserva la temporada independientemente de la fecha de inicio. El importador guarda el año recibido y verifica la identidad externa, competición y participantes antes de recuperar una temporada antigua. No cambia una temporada conocida por otra distinta. Incluso cuando un marcador corregido manualmente queda protegido frente al proveedor, puede recuperarse su temporada y contabilizarse el resultado local conservado. La sincronización también valida la temporada y la incorpora por el servicio de partidos. Las ediciones manuales conservan la temporada al omitirla dentro de la misma competición; pueden asignarla o corregirla en partidos manuales, mientras que los importados la reciben del proveedor. Cambiar de competición un partido manual sin marcador requiere indicar la temporada nueva o deja el dato sin resolver.

Solo contribuyen partidos de fútbol finalizados, con equipos vinculados, temporada conocida y resultado completo válido. Un 0–0 sí cuenta. Cada partido guarda en `statisticsContribution` el resultado y ámbito que ya se aplicaron. `MatchService` coordina resultado y resumen en una sola transacción: una corrección calcula la diferencia, una repetición no vuelve a sumar y un borrado retira la aportación. Las operaciones de importación, sincronización y limpieza de conexión reutilizan ese recorrido. Los partidos existentes se bloquean al modificarlos; las filas de estadísticas se actualizan atómicamente sin bloquear `Team`, evitando el conflicto de conversión de bloqueos producido por las claves foráneas al insertar partidos concurrentes. Si una transacción falla, se revierten resultado, aportación y totales juntos.

La ficha de equipo ofrece Competition y Season independientes del recorrido de navegación. La competición inicial es la primera disponible por ID y se selecciona su temporada más reciente. Al cambiar de competición se selecciona la temporada más reciente disponible para ella. Los filtros se envían mediante un `Form` GET de React Router y quedan en `competitionId` y `season` en la URL; el `clientLoader` selecciona el ámbito y consulta el resumen con `request.signal`. El historial, la recarga y los enlaces compartidos conservan la selección. `useNavigation` presenta la carga y `useRevalidator` permite reintentar sin mantener copias locales de filtros o respuestas. La ficha de partido compara ambos equipos en la competición y temporada del encuentro; su loader carga la comparación y `useFetcher` permite reintentar o refrescarla tras un cambio del marcador en directo sin sustituir el marcador si falla. La métrica visible es estado local de presentación. `hasResults=false` distingue una muestra vacía de un resultado con cero goles; las medias de una muestra vacía son nulas. Las vistas indican que los totales proceden de partidos guardados y que la cobertura puede ser parcial. No hay llamadas al proveedor al consultar estas pantallas ni estadísticas detalladas inventadas de posesión, tiros o córners.

##### Recuperación de datos anteriores

No se ejecuta una migración de resultados ni una consulta al proveedor al arrancar. La configuración actual de Hibernate añade la tabla y los campos nuevos. Al retirar los antiguos contadores de `Team`, `ddl-auto=update` no elimina sus columnas físicas: quedan sin usar, conservando sus valores hasta una futura migración revisada. Esos totales generales no se reparten entre competiciones ni temporadas porque no contienen ese desglose.

1. Reimportar los calendarios de cada competición y temporada para recuperar los años mediante sus identidades verificadas, incluidos los encuentros ya finalizados. Las correcciones locales protegidas se mantienen.
2. Asignar explícitamente la temporada de los partidos manuales mediante el campo Season starting year del catálogo o `MatchDTO.season`. No se deduce de su fecha.
3. En Administration → Statistics backfill (`/admin/statistics`), elegir competición y temporada guardada y pulsar Backfill statistics. Los filtros se mantienen en la URL y los datos de operación pertenecen a `useFetcher`, sin estados o efectos locales. El botón procesa automáticamente lotes de hasta cien partidos mediante `POST /api/v1/admin/statistics/backfill?competitionId=…&season=2026&afterId=0&limit=100`, con autenticación y CSRF, continuando con `nextAfterId` mientras `hasMore=true`. Cada lote se aplica en una transacción y puede repetirse sin duplicar aportaciones. Si falla, el informe conserva el cursor del último lote completado y Retry backfill continúa desde ahí. Si se perdió una respuesta después del commit, repetir ese lote sigue siendo seguro.
4. Los años del desplegable proceden de `GET /api/v1/admin/statistics/seasons?competitionId=…`: consulta años distintos en los partidos locales, incluso cuando aún no existen resúmenes. Se excluyen los partidos sin temporada; el botón no asigna años ni consulta al proveedor. La búsqueda de IDs filtra competición y temporada en MySQL y el servicio vuelve a comprobar ambos datos después de bloquear cada partido, por si cambiaron mientras tanto. El número procesado incluye partidos revisados que no aportan todavía un resultado final.
5. Contrastar los resúmenes con los resultados disponibles. El backfill procesa resultados guardados; no descarga datos ausentes ni reconstruye contadores alterados externamente. No se debe editar la tabla de resúmenes de forma independiente de las aportaciones de partidos.

La importación y el botón no ejecutan dos cálculos diferentes: al importar, `CalendarImportWriter` establece `Match.season` para partidos nuevos o recupera el año verificado de un partido existente y llama a `MatchService`; este termina en `TeamStatisticsService.synchronize`. El backfill llama a ese mismo método sobre los partidos locales seleccionados por su ámbito. `synchronize` compara la aportación guardada con la aportación actual: si son iguales no suma; si cambian, retira la anterior y aplica la nueva. Por eso importar, pulsar el botón o repetir cualquiera de esas operaciones no duplica un resultado.

El alcance acordado sigue siendo fútbol. `ScoreRule` ya diferencia fútbol, baloncesto y tenis en los marcadores, pero `MatchStatisticsContribution.from` solo admite fútbol y el backfill rechaza otras competiciones. Sus estadísticas no se guardan ni se presentan como ceros. Para ampliar el modelo se usarán contadores comunes de anotación y una unidad indicada por el backend: goles, puntos o sets ganados. En tenis habrá que contar `homeSetsWon`/`awaySetsWon`, no sumar juegos ni usar `homeTotal`. Esa ampliación y el cambio de contrato de las métricas quedan pendientes; los campos actuales siguen siendo `goalsFor` y `goalsAgainst`.

API pública: `GET /api/v1/teams/{id}/statistics?competitionId=…&season=2026` y `GET /api/v1/teams/{id}/statistics/scopes`. El primer recurso devuelve 400 para parámetros inválidos o una competición ajena y 404 para recursos inexistentes. Los contratos YAML y HTML están en `docs/api/`.

#### Vínculos con proveedores externos (P4-03, en desarrollo)

Las referencias externas se guardan en entidades separadas del catálogo local. Vincular un recurso conserva su nombre, imagen, estadísticas y relaciones existentes. `SportsDataProvider` identifica la fuente y por ahora contiene `FOOTBALL_DATA`.

| Entidad | Datos de la correspondencia | Restricciones de identidad |
| --- | --- | --- |
| `ExternalTeamReference` | Proveedor, ID externo y equipo local. | Un ID externo solo apunta a un equipo por proveedor. Un equipo local solo tiene un ID por proveedor. La identidad del equipo es independiente de la temporada. |
| `ExternalCompetitionReference` | Proveedor, código de competición y competición local. | Un código externo solo apunta a una competición por proveedor. Cada competición local tiene como máximo una referencia externa, mediante una relación `OneToOne`. |
| `ExternalMatchReference` | Proveedor, ID numérico externo y partido local. | Un ID externo solo apunta a un partido por proveedor. Cada partido local tiene como máximo una referencia externa, mediante una relación `OneToOne`. |

Por ejemplo, `FOOTBALL_DATA / PD` puede vincularse una vez a La Liga de BetSphere. La temporada se selecciona como parámetro al solicitar una importación; no forma parte de la referencia ni requiere crear un nuevo vínculo. El panel incluye Calendar imports (`/admin/imports`): permite conectar una competición de fútbol, indicar el año inicial de la temporada, ejecutar la importación y confirmar equipos pendientes. Elegir la competición o modificar la temporada no consulta al proveedor: la petición externa solo se hace al pulsar Import calendar. Los usuarios consultan los datos guardados en MySQL a través de la API propia.

Los IDs de equipo admiten hasta 1000 caracteres ASCII visibles, sin espacios internos. La columna usa `ascii_bin` para comparar el valor completo de forma sensible a mayúsculas y mantener el índice único dentro del límite de MySQL. Los códigos de competición admiten hasta 100 caracteres ASCII visibles y se normalizan a mayúsculas: `pd` y `PD` representan el mismo vínculo. Su columna usa el mapeo JPA habitual, sin una definición SQL específica. Los constructores eliminan espacios exteriores y rechazan valores vacíos o no válidos.

El ID externo del partido se guarda como `Long` positivo. La referencia no copia la fecha ni los participantes: apunta al mismo `Match` aunque se cambie su hora de inicio. El futuro importador deberá buscar primero por proveedor e ID externo y actualizar ese partido si ya existe; la referencia y sus restricciones, por sí solas, no ejecutan la importación ni actualizan el calendario.

Las tres referencias tienen un repositorio Spring Data para buscar el vínculo desde la identidad externa o desde el recurso local. La asociación con el recurso local es obligatoria y no propaga su eliminación. El cliente HTTP, el servicio de importación y sus endpoints administrativos se describen a continuación. Sus controles de interfaz siguen pendientes.

El borrado del catálogo limpia las referencias externas explícitamente desde el servicio, dentro de la misma transacción. Los repositorios eliminan únicamente los vínculos del ID local indicado antes de borrar su entidad. Para partidos, `deleteByMatchId` es un borrado derivado de Spring Data: elimina las referencias como entidades, de modo que Hibernate también las marque como eliminadas si ya estaban cargadas en la transacción. Así no quedan objetos gestionados apuntando al partido que se acaba de borrar. Los repositorios de referencias de equipos y competiciones mantienen sus consultas `@Modifying`. No se configura un borrado en cascada entre recursos del catálogo.

| Recurso que se borra | Condición y limpieza |
| --- | --- |
| Partido | `MatchService` comprueba su existencia, elimina sus referencias externas y borra el partido. Conserva los equipos, la competición y sus vínculos. |
| Equipo | `TeamService` rechaza el borrado si participa en partidos, antes de tocar su referencia. Si se permite, elimina sus referencias, retira las inscripciones en competiciones y borra el equipo. Las competiciones permanecen. |
| Competición | `CompetitionService` rechaza el borrado si contiene equipos o partidos, conservando su referencia y sus relaciones. Solo si no tiene ninguno se elimina el vínculo externo y después la competición. |

Si una escritura posterior falla, la transacción revierte también la limpieza de referencias. Borrar localmente no elimina datos del proveedor ni crea una exclusión de futuras importaciones: un recurso eliminado podría crearse de nuevo al importar otra vez su calendario.

`ExternalTeamService` resuelve los participantes para una competición previamente vinculada al mismo proveedor. Para Football-Data exige una competición de fútbol. Recibe un `ExternalTeamData` con ID externo, nombre, nombre corto opcional y país. No descarga escudos ni modifica datos de un equipo local existente.

Los tipos de datos internos están en archivos independientes dentro de `model/importing`, sin anotaciones JPA ni HTTP. El servicio contiene las operaciones y sus métodos auxiliares; no declara tipos anidados.

| Tipo interno | Responsabilidad |
| --- | --- |
| `ExternalTeamData` | Entrada de datos del proveedor al servicio, con su validación de construcción. |
| `TeamResolutionResult` | Resultado interno con el estado, el equipo resuelto o los candidatos. Puede contener entidades del dominio. |
| `TeamResolutionStatus` | Estados `LINKED`, `CREATED` y `REVIEW_REQUIRED`. |
| `ExternalMatchData` | Entrada de partido para la importación: identidad, competición, temporada, instante de inicio, estado, participantes y marcador opcional. |
| `ExternalMatchStatus` | Estado externo normalizado; conserva los casos `SUSPENDED` y `AWARDED` sin tratarlos automáticamente como partidos finalizados. |

| Situación | Resultado del servicio | Efectos |
| --- | --- | --- |
| El ID externo ya tiene vínculo. | `LINKED` | Reutiliza el equipo y lo asocia a la competición si falta, aunque el proveedor haya cambiado su nombre o país. |
| No hay vínculo, pero existen candidatos por nombre o nombre corto. | `REVIEW_REQUIRED` | Devuelve los candidatos sin crear equipos, referencias ni inscripciones. Incluso un único candidato requiere confirmación. |
| No hay vínculo ni candidatos. | `CREATED` | Crea el equipo, guarda su referencia y lo asocia a la competición. |

La búsqueda de candidatos compara nombres normalizados sin distinguir mayúsculas o tildes y omite abreviaturas de club como FC y CF. Usa el catálogo completo para el piloto, de tamaño reducido. Es una búsqueda por las variantes de nombre recibidas, no una identificación semántica: alias completamente distintos requieren vinculación manual previa. Las normalizaciones solo sirven para proponer candidatos; no cambian los nombres guardados.

`linkExistingTeam` permite confirmar un equipo local por su ID, incluso con un nombre distinto. Repetir el mismo vínculo no crea otra referencia ni otra inscripción. Se rechaza reasignar un ID externo a otro equipo o asignar un segundo ID del mismo proveedor al mismo equipo. Las escrituras son transaccionales y las restricciones únicas permanecen como protección ante conflictos concurrentes; el futuro importador deberá gestionar esos errores sin tratarlos como una importación correcta.

`TeamResolutionResult` es un resultado interno del servicio. `REVIEW_REQUIRED` todavía no se guarda en una bandeja persistente. `CalendarImportRestController` exige acceso de administrador mediante la regla de seguridad existente y convierte los resultados con `CalendarImportRestMapper` a DTO de `dto/importing`, sin serializar las entidades JPA directamente. Las tres entidades de referencia no requieren tres controladores CRUD: las operaciones se agrupan en configurar vínculos, importar calendarios y resolver participantes. Las dependencias siguen la estructura por capas: los controladores llaman a servicios, los servicios coordinan repositorios y modelos, y los repositorios persisten las entidades. Los modelos internos no dependen de controladores o servicios.

#### Cliente de Football-Data.org

| Ubicación | Responsabilidad |
| --- | --- |
| `config/FootballDataConfig` | Construye un único cliente HTTP con la URL oficial, cinco segundos de conexión y quince de lectura, configurables en `application.properties`. No hace peticiones al arrancar. |
| `client/footballdata/FootballDataClient` | Consulta el calendario con `fetchCalendar(code, season)`, añade la credencial privada y transforma los errores HTTP o de conexión en mensajes controlados. |
| `client/footballdata/dto` | Records independientes que representan exclusivamente el JSON del proveedor. Ignoran campos que esta integración no consume. |
| `client/footballdata/FootballDataMapper` | Traduce esos DTO a `ExternalMatchData` y `ExternalTeamData`, sin consultar repositorios ni guardar entidades. |
| `model/importing` | Contratos internos de entrada y resultado. No dependen del cliente ni de los DTO del proveedor. |

El cliente usa `RestClient`, disponible en las dependencias actuales de Spring, para `GET /v4/competitions/{code}/matches?season={year}`. Valida el código y un año de inicio de cuatro cifras antes de enviar la petición. La [documentación del proveedor](https://docs.football-data.org/general/v4/competition.html#_matches) describe el recurso y el filtro de temporada. Los equipos se entregan al servicio con su ID numérico convertido a cadena; no se deduce su país a partir del país de la competición. La fecha se conserva como `Instant` en UTC y los marcadores desconocidos permanecen nulos.

`TIMED` y `SCHEDULED` se traducen a `SCHEDULED`; `IN_PLAY` y `PAUSED`, a `PLAYING`. Los demás estados conocidos conservan su significado. La decisión de cómo importar `SUSPENDED` y `AWARDED` pertenece al futuro servicio de importación, que deberá respetar las reglas del dominio. Un estado desconocido, un participante sin identificar, una temporada distinta o IDs de partido duplicados hacen que se rechace la respuesta completa. Un calendario vacío es válido. Una fecha desconocida se conserva nula y deberá resolverse al importar; el cliente no inventa horas ni resultados.

La variable privada `FOOTBALL_DATA_TOKEN` se carga desde el `.env` de la raíz del proyecto (también al arrancar desde `backend`) o desde el entorno del proceso. Un `.env` del directorio de arranque tiene prioridad sobre el del directorio padre. Compose la pasa explícitamente al contenedor de la aplicación y se envía en `X-Auth-Token`. Su entrada está vacía en `backend/.env.template`. Sin token, la aplicación puede arrancar, pero `fetchCalendar` falla antes de enviar una petición. La integración no registra la credencial ni propaga cuerpos de error del proveedor. Distingue HTTP 401, 403, 404 y 429 de los demás errores; no realiza reintentos automáticos ni consulta periódica en este bloque. Tampoco guarda el calendario ni expone endpoints REST.

#### Sincronización manual de un partido importado (P4-04, en desarrollo)

`MatchSyncService.synchronize(matchId, author)` resuelve el ID externo guardado y consulta `FootballDataClient.fetchMatches`. Se ejecuta con `NOT_SUPPORTED`: la petición HTTP no mantiene una transacción de base de datos. Una respuesta vacía devuelve `MISSING_FROM_FEED` sin escribir. Los errores del proveedor se propagan sin llamar al guardado.

`MatchSyncWriter` abre la fase transaccional, bloquea el partido y vuelve a comprobar la identidad de su referencia, el proveedor, la competición y ambos participantes. Conserva la fecha, los participantes y las cuotas locales. Reutiliza `MatchService.update` para validar y aplicar el estado y el marcador juntos, con la autoría del administrador que solicitó la operación. Devuelve `UPDATED`, `UNCHANGED`, `INCOMPLETE_SCORE` o `UNSUPPORTED_STATUS`; los dos últimos conservan el estado anterior. `SUSPENDED` y `AWARDED` no se convierten en resultados finales. Repetir datos idénticos no cambia la fecha ni la autoría de modificación.

`synchronizeBatch(matchIds, author)` admite una selección de partidos locales importados. Elimina IDs locales repetidos, valida todos los vínculos antes de consultar y hace una sola llamada a `fetchMatches` con los IDs externos. Asocia la respuesta por ID externo, no por posición, y valida la lista completa antes de guardar. Los partidos ausentes reciben `MISSING_FROM_FEED`. Invoca el writer por partido con una transacción independiente; los conflictos de dominio o identidad reciben `CONFLICT` y los errores de acceso a datos, `WRITE_FAILED`, sin impedir el procesamiento del siguiente partido. Un fallo del proveedor aborta el bloque antes de cualquier escritura. El resultado conserva el orden de los IDs locales únicos recibidos.

El endpoint `POST /api/v1/admin/imports/matches/sync` permite ejecutar la operación manualmente. Recibe `{"matchIds":[10,11]}` con IDs **locales** de BetSphere; una lista con un ID actualiza un solo partido y una lista vacía no consulta al proveedor. `MatchSyncRestController` obtiene al autor del principal autenticado, nunca del JSON, y llama a `synchronizeBatch`. `CalendarImportRestMapper` convierte el resultado a DTO con `matchId` y `outcome`, sin exponer entidades ni datos del administrador. Un informe puede mezclar `UPDATED`, `UNCHANGED`, `MISSING_FROM_FEED`, `INCOMPLETE_SCORE`, `UNSUPPORTED_STATUS`, `CONFLICT` y `WRITE_FAILED`; HTTP 200 indica que hay un informe, no que todos los partidos se hayan actualizado.

Para probarlo desde un cliente HTTP se necesita una sesión de administrador, el token y la cookie CSRF obtenidos con `GET /api/v1/auth/csrf`, partidos vinculados y `FOOTBALL_DATA_TOKEN` configurado en el servidor. Enviar el JSON anterior con `Content-Type: application/json`, la autenticación y la cabecera/cookie CSRF. Ejemplo de respuesta: `[{"matchId":10,"outcome":"UPDATED"},{"matchId":11,"outcome":"MISSING_FROM_FEED"}]`. Una ejecución real modifica los marcadores guardados. Las pruebas automatizadas del endpoint simulan el servicio y no contactan con el proveedor.

La seguridad existente exige administrador y CSRF. JSON mal formado devuelve 400; solicitudes sin `matchIds` o con IDs inválidos, 422; vínculos inexistentes, 404; respuesta externa inconsistente, 409. Los errores HTTP del proveedor conservan la traducción del calendario (429 a 503; 401 a 502, sin confundirse con un fallo de autenticación local).

`ExternalMatchReference.syncPaused` guarda la pausa por partido, inicialmente desactivada. La columna tiene valor por defecto `false` para las referencias existentes cuando Hibernate actualice el esquema. `GET /api/v1/admin/imports/matches/{matchId}/sync-control` devuelve `{"matchId":10,"paused":false}`. Un administrador puede enviar `PUT` a esa ruta con `{"paused":true}` para pausar y `{"paused":false}` para reanudar; la escritura requiere CSRF y un valor explícito, y repetir el mismo valor no vuelve a guardar. Ninguna de estas operaciones consulta al proveedor ni modifica el marcador o su autoría.

Para corregir un partido importado: pausar, modificar el estado o marcador mediante los endpoints administrativos existentes y mantenerlo pausado hasta que se decida reanudar. Las sincronizaciones omiten los IDs pausados y devuelven `PAUSED`. `MatchSyncControlService` toma el mismo bloqueo de partido que el writer. Este consulta además el valor escalar actual de la pausa antes de aplicar datos, evitando reutilizar una referencia cargada antes del HTTP. Una pausa confirmada antes de que el writer obtenga el bloqueo protege también frente a una petición externa ya en curso. Reanudar solo habilita las siguientes sincronizaciones; no dispara una actualización inmediata.

`ExternalMatchReference.lastSuccessfulSyncAt` conserva el instante UTC en que BetSphere aceptó la última respuesta válida del proveedor, con precisión de microsegundos. Inicialmente es nulo: importar el calendario no acredita una sincronización de marcadores. El writer lo actualiza tanto en `UPDATED` como en `UNCHANGED`, dentro de la misma transacción; confirmar un marcador idéntico refresca esta fecha sin alterar `Match.lastModifiedAt` ni su autoría. Las respuestas incompletas, estados no soportados, pausas, conflictos, partidos ausentes y errores HTTP conservan la fecha anterior. Pausar o reanudar tampoco la modifica.

El GET/PUT administrativo de `sync-control` incluye `lastSuccessfulSyncAt`, `provider` y `stale`. `GET /api/v1/matches/{id}` expone el mismo bloque bajo `synchronization`, sin datos de autoría administrativa ni IDs externos. Para un partido manual devuelve `synchronization: null`. Por ejemplo: `{"matchId":10,"paused":false,"lastSuccessfulSyncAt":"2026-12-08T12:00:00Z","provider":"FOOTBALL_DATA","stale":false}`.

`MatchSyncControlService` calcula `stale` con el reloj del servidor: es verdadero si la sincronización está pausada, nunca tuvo una respuesta válida o, para partidos activos, han pasado al menos cinco minutos desde la última respuesta válida. El umbral es configurable en `betsphere.sync.stale-after`, inicialmente `PT5M`, y debe ser positivo. Los resultados `FINISHED`/`CANCELLED` ya confirmados no caducan por edad, porque se excluyen del sondeo. El instante lo genera el servidor al aceptar los datos; no es la hora del último gol ni la fecha de actualización interna de Football-Data. Por sí solo tampoco confirma un resultado final: siguen siendo necesarios `FINISHED` y un marcador completo.

#### Configuración y acceso a la sincronización

Para desarrollo local, añade `BETSPHERE_MATCH_SYNC_ENABLED=true` al `.env` de la raíz del proyecto y reinicia el backend. `application.properties` lo traduce a `betsphere.sync.enabled`. No pertenece al frontend. Un `backend/.env` o una variable del entorno del proceso pueden tener prioridad; no dupliques valores contradictorios. También es necesario configurar `FOOTBALL_DATA_TOKEN`. En Docker, ambos Compose locales transmiten el interruptor al servicio `app`. Desde la raíz, para el Compose de desarrollo local: `docker compose --env-file .env -f docker/docker-compose-dev.yml up -d --no-deps --force-recreate app`. Esto requiere una imagen de la aplicación que contenga la integración. Si Spring se ejecuta en el IDE y Docker solo aloja MySQL/MinIO, basta con reiniciar Spring.

La navbar ofrece Administration → Scores & synchronization, Calendar imports y Catalog & users, con una descripción de cada tarea. Los accesos a marcadores y calendario se repiten como tarjetas en Admin Panel. La tabla Matches del catálogo gestiona registros; la pantalla Scores & synchronization gestiona estado, marcador y proveedor. Los accesos siguen sujetos al rol de administrador y a la protección de los loaders y de la API.

#### Navegación del calendario por días

`/matches` abre en el día local actual del navegador. `MatchCalendar` muestra una ventana móvil de siete días, botones de día anterior/siguiente y un campo para saltar a otra fecha. La fecha se conserva en `?date=YYYY-MM-DD`; `?date=all` selecciona la vista completa y recupera All, Upcoming y Finished. La búsqueda por equipo permanece disponible en ambas vistas. Cambiar de fecha conserva la búsqueda, elimina el estado anterior y vuelve a la primera página. Cada cambio de día permite volver atrás con el navegador.

`match-calendar.ts` construye el día actual con componentes locales, sin `toISOString` sobre una medianoche local; los desplazamientos de días y sus etiquetas usan una fecha de calendario UTC a mediodía para no saltarse días por cambios de hora. La cadena elegida no se convierte a otro huso horario al enviarla al servidor.

`clientLoader` valida la URL y pasa la fecha a `getMatchesPage`. La API acepta un `LocalDate` opcional. `MatchService.searchMatches` calcula `[date.atStartOfDay(), date.plusDays(1).atStartOfDay())` y el repositorio aplica ambos límites junto con equipo y estado antes de paginar. La consulta se refiere al calendario en que está guardado `matchDate`. La API sin fecha conserva su comportamiento anterior; `date=all` es una convención de la interfaz y no se envía al servidor. En un día concreto la interfaz solicita orden por hora y después ID para estabilizar las páginas. El refresco automático reutiliza la misma fecha y filtros y descarta respuestas de otra selección.

El listado general, la competición y el equipo comparten `MatchCalendar` y `selectedCalendarDate`. Para las colecciones completas de competición y equipo, `FixtureSchedule` une el selector de fecha con `FixtureExplorer`. Este aplica fecha, equipo y estado antes de recortar las diez filas visibles, y mantiene el refresco del marcador sobre la colección. La búsqueda local se conserva al cambiar de día. En el listado general la fecha se sigue filtrando en SQL, porque sus datos llegan paginados. `?view=all` de los enlaces antiguos de competición conserva el acceso al calendario completo.

##### Cómo seguir el código del calendario

1. En [`matches.tsx`](../frontend/app/routes/matches.tsx), `readFilters` convierte la URL en `{ query, filter, date }`. La ausencia de fecha significa hoy; `date=all` significa `date: null`. `changeDate` elimina `page` y `status` porque los resultados anteriores ya no corresponden al nuevo día. No elimina `q`: puedes recorrer los días buscando el mismo equipo.
2. `clientLoader` llama a [`getMatchesPage`](../frontend/app/services/match-service.ts). Este construye la petición; no filtra en memoria. Al elegir un día añade `date` y dos órdenes: hora e ID. El segundo evita que dos partidos a la misma hora cambien de página arbitrariamente.
3. [`MatchRestController`](../backend/src/main/java/es/codeurjc/betsphere/controller/MatchRestController.java) recibe un `LocalDate`. [`MatchService`](../backend/src/main/java/es/codeurjc/betsphere/service/MatchService.java) calcula el intervalo; [`MatchRepository`](../backend/src/main/java/es/codeurjc/betsphere/repository/MatchRepository.java) aplica `matchDate >= from` y `matchDate < to` antes de que MySQL construya la página. La primera medianoche pertenece al día; la siguiente pertenece al próximo. Los parámetros que Spring no puede convertir reciben 400 mediante `invalidParameter`, sin volver a pasar por el despacho de error que ocultaba el fallo como 401.
4. El loader devuelve también los filtros que usó. Al recibir otra página, la pantalla comprueba **equipo, estado y fecha** antes de añadirla. Así una respuesta antigua no se mezcla con la selección nueva. El sondeo de `useLiveData` reutiliza esos filtros y su identidad de origen cancela la lectura anterior cuando cambia la selección.

#### Actualización del marcador en el navegador (P4-04)

El backend actualiza la base de datos de forma independiente de las visitas; el navegador consulta exclusivamente la API de BetSphere. `useLiveData` comparte el refresco cada 30 segundos entre la ficha, los listados y la portada. Usa una petición por ciclo y origen de datos, con límite de diez segundos, sin solapar ciclos; los listados paginados consultan sus páginas cargadas en el mismo ciclo. Al ocultar la pestaña o desmontar la pantalla cancela la petición. Al volver a la pestaña refresca los datos y reanuda el temporizador. Una respuesta anterior al cambio de ruta no puede sustituir la nueva pantalla.

Ante un fallo conserva la última respuesta válida, muestra un aviso y vuelve a intentar el refresco. Un partido `FINISHED` o `CANCELLED` deja de consultarse; una colección deja de refrescarse cuando no contiene partidos abiertos. Esto no es una suscripción a nuevos encuentros: si toda la colección está cerrada o vacía, hay que recargar o navegar para descubrir nuevas incorporaciones. El refresco general recupera las páginas cargadas con los mismos filtros y actualiza también la paginación. Los calendarios usan sus endpoints de colección, sin lanzar una petición de detalle por partido. La ficha de equipo reutiliza la consulta existente de competiciones y filtra por sus IDs de participante.

`MatchSynchronization` presenta los datos públicos de fuente y frescura. Si falla el refresco del navegador no afirma que los datos estén al día. El marcador de la ficha se anuncia mediante una región `aria-live` sin mover el foco ni recargar la página.

En `admin-match.tsx`, las acciones `sync`, `pause-sync` y `resume-sync` requieren administrador y usan `match-sync-service.ts` con el cliente común de autenticación y CSRF. Solo `UPDATED` y `UNCHANGED` se presentan como éxito: un HTTP 200 con conflicto, datos incompletos, fallo de escritura o partido ausente muestra el resultado correspondiente. React Router revalida el detalle tras cada acción. Los controles se bloquean durante la operación. La edición manual de un encuentro importado exige pausar primero; reanudar avisa de que las siguientes respuestas del proveedor pueden sustituir la corrección. La pantalla de edición mantiene su botón Refresh match y no aplica sondeo automático sobre los campos en edición.

#### Sincronización periódica de marcadores (P4-04, en desarrollo)

Con `BETSPHERE_MATCH_SYNC_ENABLED=true`, Spring registra `MatchSyncScheduler` y ejecuta el primer ciclo después del intervalo configurado, inicialmente un minuto. Se requiere `FOOTBALL_DATA_TOKEN` y un calendario ya importado con vínculos válidos. La función está desactivada por defecto para que las pruebas y los arranques ordinarios no hagan peticiones externas en segundo plano. Para activarla en desarrollo, añadir esa variable al entorno o al `.env` del servidor y reiniciarlo. No se ha activado contra los datos del usuario durante esta implementación.

Cada ciclo separa los partidos de fútbol vinculados a Football-Data, sin pausa y con estado SCHEDULED, PLAYING, LIVE o POSTPONED en dos grupos. El grupo reciente abarca desde las últimas 24 horas hasta las próximas dos horas. El grupo de recuperación incluye todos los anteriores que siguen abiertos: la antigüedad no deja sus resultados pendientes fuera del proceso. Ambos usan la zona de importación, inicialmente Europe/Madrid. Se excluyen partidos manuales, finalizados y cancelados. Cada grupo tiene un cursor por ID independiente que vuelve al principio al agotarse, para repartir las consultas sin bloquear los IDs posteriores por un dato ausente o conflictivo.

Con el máximo inicial de dos peticiones por ciclo, se reserva una para recuperación cuando existen pendientes antiguos. Las peticiones restantes consultan partidos recientes. La capacidad que no necesita el directo se aprovecha para recuperación. El total de ambos grupos nunca supera `max-requests-per-cycle`; no se añade otro temporizador ni se aumenta el presupuesto compartido del proveedor. Con un máximo de una petición, recuperación recibe un turno al menos cada cinco ciclos cuando ambos grupos tienen trabajo. Los errores del proveedor mantienen la espera global anterior y no provocan reintentos inmediatos.

`synchronizeAutomaticBatch` reutiliza la traducción, las comprobaciones de identidad, la pausa y las transacciones por partido. `MatchSyncWriter.writeAutomatic` llama a `MatchService.updateFromProvider`: conserva las reglas del dominio y atribuye los cambios a `Football-Data`, con `lastModifiedById` nulo. No crea cuentas ficticias ni usa la identidad de un administrador. Una respuesta idéntica solo refresca `lastSuccessfulSyncAt`; un marcador completo en `FINISHED` permite cerrar el partido y dejar de seleccionarlo en los siguientes ciclos. La automatización no liquida apuestas.

| Propiedad | Valor inicial | Efecto |
| --- | --- | --- |
| `betsphere.sync.interval` | `PT1M` | Espera entre ciclos terminados; mínimo un minuto. |
| `betsphere.sync.look-ahead` / `look-back` | `PT2H` / `PT24H` | Ventana reciente; los abiertos anteriores pasan a recuperación. |
| `betsphere.sync.batch-size` | `20` | Partidos por petición HTTP; admite 1-50. |
| `betsphere.sync.max-requests-per-cycle` | `2` | Máximo de grupos por ciclo; admite 1-5. |
| `betsphere.sync.retry-backoff` | `PT5M` | Espera tras errores del proveedor o fallos de coordinación. |
| `football-data.requests-per-minute` | `8` | Presupuesto compartido por calendario y marcadores, configurable mediante `FOOTBALL_DATA_REQUESTS_PER_MINUTE`. |
| `football-data.quota-backoff` | `PT5M` | Bloqueo compartido después de recibir HTTP 429 del proveedor. |

`FootballDataRequestBudget` cuenta intentos HTTP en una ventana móvil de 60 segundos y rechaza el exceso antes de enviar peticiones. El presupuesto inicial de ocho deja margen frente a las diez peticiones por minuto del plan gratuito; la configuración admite como máximo diez. Tras un 429, también bloquea temporalmente las importaciones manuales del mismo cliente. El scheduler no duerme ni reintenta inmediatamente: registra la próxima hora de intento y conserva estado, marcador y fecha válida anteriores. Una guarda evita ciclos solapados. Los límites, el cursor y la espera se mantienen en memoria y se reinician con el proceso; esta coordinación corresponde al despliegue de una sola instancia del piloto. Varias réplicas o aplicaciones compartiendo el token necesitan un presupuesto coordinado entre ellas. [Política del proveedor](https://docs.football-data.org/general/v4/policies.html#_request_throttling).

El refresco y los controles del navegador se describen en el apartado anterior. Habilitar la automatización del backend sigue siendo una operación de configuración del servidor, independiente del sondeo público.

#### Importación manual de calendario

`CalendarImportRestController` llama a `CalendarImportService.importCalendar(competitionId, season, author)`. Obtiene `author` desde el principal autenticado mediante `UserService`, como ya ocurre en las operaciones de partidos; nunca del JSON enviado por el usuario. La regla de Spring Security para `/api/v1/admin/**` exige administrador y mantiene CSRF en las escrituras. El servicio exige una cuenta identificada y una competición de fútbol vinculada a Football-Data antes de contactar con el proveedor.

| Clase o tipo | Responsabilidad |
| --- | --- |
| `CalendarImportService` | Recupera el vínculo, consulta el calendario y llama a la fase de persistencia. Usa `NOT_SUPPORTED` para no mantener una transacción de BD durante la petición HTTP. |
| `CalendarImportWriter` | Procesa el calendario dentro de una transacción. Es un bean separado para que Spring aplique la transacción al llamarlo desde el servicio. Coordina `ExternalTeamService`, `MatchService` y los repositorios. |
| `CalendarImportResult` | Resumen interno: competición, temporada, creados, actualizados, sin cambios y partidos pendientes. No contiene entidades JPA. |
| `CalendarImportIssue` | ID externo del encuentro pendiente, motivo y participantes que necesitan revisión. |
| `TeamImportReview` | ID externo y nombre del equipo recibido, junto con los IDs locales candidatos. |
| `CalendarImportIssueReason` | Motivos de revisión: equipos sin resolver, fecha desconocida, marcador incompleto, estado no soportado, conflicto de identidad o partido protegido. |

Antes de escribir, se bloquea el vínculo de la competición con `findByCompetitionIdForUpdate` y se comprueba que sigue siendo el que existía antes de la llamada HTTP. Esto serializa importaciones de la misma competición. Se valida el calendario completo para rechazar IDs duplicados, otra competición o temporada y datos inconsistentes antes de resolver participantes. Las restricciones únicas protegen también los conflictos entre importaciones de distintas competiciones; un fallo inesperado aborta la transacción, sin devolver un resumen de éxito.

Por cada encuentro, se comprueban fecha y estado, se resuelven los participantes y se busca el ID local por proveedor e ID externo. La consulta de identidad solo obtiene el ID; el partido existente se carga después con bloqueo para no preparar una actualización con datos anteriores a un cambio manual concurrente. Se reutilizan `MatchService.create` y `MatchService.update` para conservar las validaciones del dominio y la última autoría.

| Caso | Comportamiento |
| --- | --- |
| Partido nuevo, equipos resueltos y datos completos. | Se crea junto con su referencia externa. Las cuotas quedan nulas. Un encuentro en directo o finalizado requiere ambos marcadores; no se inventa un 0–0. |
| Partido ya importado, con identidad, fecha, estado y marcador coincidentes. | Se cuenta como sin cambios y se conserva la autoría. |
| Nueva fecha de un partido programado o aplazado, sin marcador ni otros conflictos. | Se actualiza el mismo ID local, conservando las cuotas y registrando al administrador que importa. |
| Cambio de participantes o competición respecto al encuentro vinculado. | Se devuelve `IDENTITY_CONFLICT`, sin sustituir sus relaciones. |
| Cambio de estado o marcador de un encuentro existente, o nueva fecha de un encuentro protegido. | Se devuelve `PROTECTED_MATCH`. La importación de calendario no sustituye la operación manual ni la sincronización de #149. |
| Equipo con candidatos, fecha desconocida, resultado incompleto, estado suspendido o adjudicado. | El encuentro queda pendiente con su motivo y, cuando corresponda, los candidatos. No se crea el partido. |

Los equipos resueltos o creados de un partido pendiente pueden quedar preparados e inscritos en la competición para reutilizarlos al repetir la importación; no se vincula automáticamente ningún candidato. Los pendientes se devuelven como datos del resultado, sin bandeja persistente. La API permite confirmar el equipo local y volver a importar; la pantalla de revisión sigue pendiente.

El proveedor entrega instantes UTC. El modelo actual guarda `Match.matchDate` como `LocalDateTime`, igual que el formulario manual; el importador adapta cada instante a `betsphere.import.match-zone`, cuyo valor inicial es `Europe/Madrid` y puede sobrescribirse con `BETSPHERE_MATCH_ZONE`. Por ejemplo, las 20:00 UTC del 4 de diciembre de 2026 se guardan como 21:00 en Madrid. Esto no migra el resto del catálogo ni convierte su contrato de fechas a instantes con zona.

#### Operaciones REST de importación (versión 0.2 en desarrollo)

El prefijo de estas rutas es `/api/v1/admin/imports/competitions`. Todas requieren un token de acceso de administrador. Las escrituras requieren además el token y la cookie CSRF obtenidos con `GET /api/v1/auth/csrf`, igual que el resto de escrituras de la aplicación.

| Método y ruta relativa | Entrada JSON | Respuesta correcta |
| --- | --- | --- |
| `GET /{competitionId}/mapping` | Sin cuerpo. | `200`, con ID local, proveedor y código externo. `404` si falta el vínculo. |
| `PUT /{competitionId}/mapping` | `{"provider":"FOOTBALL_DATA","competitionCode":"PD"}` | `201` y `Location` si crea el vínculo; `200` al repetir exactamente el mismo. |
| `GET /{competitionId}/mapping/reset-preview` | Sin cuerpo. | `200`, con código actual, IDs de partidos importados, equipos desvinculables y token de confirmación. No modifica datos. |
| `DELETE /{competitionId}/mapping` | `{"confirmationToken":"…","confirmedCode":"PD","detachTeamIds":[]}` | `204`, tras limpiar los partidos importados y quitar el vínculo. Una vista previa desactualizada produce `409`. |
| `POST /{competitionId}/calendar` | `{"season":2026}` | `200`, con creados, actualizados, sin cambios y pendientes detallados. Un resultado puede contener pendientes sin ser un error de transporte. |
| `PUT /{competitionId}/teams/{externalTeamId}` | `{"teamId":20}` | `200`, con el ID local confirmado y estado `LINKED`. No vuelve a consultar el calendario. |

`CompetitionImportService` consulta y crea vínculos y coordina la confirmación de equipos con `ExternalTeamService`. Bloquea la competición antes de crear su referencia y comprueba deporte, proveedor y código. Los vínculos existentes no se reasignan: cambiar uno por otro, o usar un código ya vinculado a otra competición, produce `409`. La configuración no consulta al proveedor, por lo que guardar un código no acredita que la cuenta tenga acceso a su calendario.

Para corregir una asociación equivocada se utiliza `CompetitionMappingResetService`: primero calcula una vista previa y después ejecuta una limpieza explícita. Borra únicamente los partidos de esa competición identificados por referencias del proveedor vinculado, de todas las temporadas importadas, junto con sus referencias. También se pierden las modificaciones manuales hechas a esos partidos importados. Conserva los partidos creados manualmente, la competición y todos los equipos y sus identidades externas globales. Las inscripciones de equipos se mantienen salvo las seleccionadas expresamente; no se presupone que una inscripción antigua proceda de una importación. Los equipos necesarios para partidos conservados no se pueden desvincular. Las inscripciones en otras competiciones permanecen intactas.

La limpieza requiere escribir el código actual y enviar el token de la vista previa, calculado a partir del vínculo, los partidos y las inscripciones actuales. Si cambian antes de confirmar, se rechaza la operación sin borrar datos y se solicita otra vista previa. El servicio bloquea primero el vínculo, como el escritor de importación, y después la competición y sus partidos. Reutiliza `MatchService.delete` y realiza toda la limpieza en una transacción. La confirmación de equipos y las operaciones de inscripción coordinan sus bloqueos con esta limpieza. Una importación que estaba descargando datos no puede escribir después de sustituirse su vínculo. No se consulta al proveedor al previsualizar ni al limpiar.

Los DTO de petición y respuesta están separados en `dto/importing`. `CalendarImportRestMapper` convierte el resultado interno a los contratos HTTP. El controlador no accede a repositorios ni abre una transacción alrededor de la consulta externa. `ImportExceptionHandler` comparte la traducción de errores entre `CalendarImportRestController` y `MatchSyncRestController`: datos inválidos a `422`, recursos inexistentes a `404` y conflictos a `409`, sin propagar detalles SQL. La ausencia de token del proveedor, los fallos de conexión y su límite de peticiones producen `503`; su rechazo de credenciales produce `502`, y la falta de acceso a competición o temporada produce `422`. Los `401/403` de la aplicación siguen correspondiendo a su autenticación y permisos.

#### Pantalla de importación de calendarios

Desde **Admin Panel → Calendar imports**, el administrador abre una competición cuyo deporte usa la regla de fútbol. El vínculo guardado se muestra como conectado y se reutiliza al importar otras temporadas. Si aún no existe, el formulario solicita el código del proveedor, por ejemplo `PD` para La Liga. Guardar este código no comprueba el acceso de la cuenta al calendario externo.

`routes/admin-imports.tsx` protege tanto la carga como las acciones con `requireAdmin`. Su `clientLoader` consulta el catálogo local, el vínculo y los equipos; su `clientAction` valida el formulario y delega en `services/calendar-import-service.ts`. Los contratos TypeScript están en `dtos/CalendarImportDTO.ts`. El servicio reutiliza `api-client`, con las mismas cabeceras de autenticación y protección CSRF que el resto del cliente.

`components/MappingCorrection.tsx` añade Correct connection al vínculo guardado. Muestra el alcance de la limpieza, los IDs afectados y las inscripciones opcionales, inicialmente sin seleccionar. Exige escribir el código actual antes de habilitar una confirmación válida. Tras limpiar se muestra el formulario para configurar el código correcto y se descarta el informe del vínculo anterior. Cancelar o solicitar una vista previa no elimina datos. Antes de importar, la pantalla muestra el destino local y el nombre asociado a los códigos sugeridos para facilitar la detección de errores.

`components/ImportReport.tsx` presenta el resumen devuelto por el servidor, agrupa los equipos pendientes por ID externo y separa las coincidencias sugeridas de los demás equipos existentes. Incluso una única sugerencia requiere selección expresa. Confirmar un equipo guarda su vínculo, lo marca como vinculado y actualiza qué participantes faltan en cada pendiente. El botón Retry pending matches vuelve a solicitar la temporada del informe para crear los encuentros ya resolubles. La confirmación del vínculo no consulta automáticamente al proveedor; los contadores siguen identificados como los de la última ejecución. Los pendientes por fecha, marcador, estado o identidad se muestran con su motivo y se revisan fuera del formulario de equipos.

La pantalla inicial permite abrir los calendarios locales de las competiciones sin ejecutar una importación. El enlace View saved calendar también permanece disponible al configurar o revisar una competición y abre sus partidos con el filtro All. Los nombres de competiciones y equipos en el panel enlazan a sus fichas. La ficha de equipo muestra sus encuentros guardados, seleccionados por ID de participante entre los calendarios locales, con filtros de estado y búsqueda. El campo del código del proveedor ofrece sugerencias y un enlace a su tabla oficial; un código válido no garantiza que el plan contratado incluya la temporada solicitada.

El informe corresponde a la última respuesta de importación de la página y se limpia al abrir otra competición o recargar. No es un historial persistido. Durante las operaciones se deshabilitan los formularios para evitar envíos simultáneos. Spring sirve también la ruta `/admin/imports` al acceder directamente: el documento de la SPA es público, mientras que React protege la pantalla y `/api/v1/admin/**` mantiene la autorización de administrador en el servidor.

### API REST

La API usa el prefijo `/api/v1` y se sirve por HTTPS en `https://localhost` con la configuración local del backend. Las operaciones de catálogo y cuenta intercambian JSON. Las cargas de imágenes usan `multipart/form-data` y la consulta de una imagen devuelve el binario.

La tabla usa rutas relativas a `/api/v1`. La autenticación devuelve un token de acceso que el cliente envía como `Authorization: Bearer <token>`. El servidor entrega el token de renovación mediante una cookie HttpOnly.

| Recurso | Operaciones disponibles | Acceso |
| --- | --- | --- |
| `/sports` | `GET` listado, `/options` y `/{id}`. `POST` alta e imagen en `/{id}/image`. `PUT` y `DELETE` en `/{id}`. | Lectura pública. Escritura de administrador. |
| `/competitions` | `GET` listado, `/options`, `/by-sport/{sportId}` y `/{id}`. `POST` alta e imagen en `/{id}/image`. `PUT` y `DELETE` en `/{id}`. `POST /{id}/teams` crea y vincula un equipo. `POST` o `DELETE /{id}/teams/{teamId}` vincula o desvincula uno existente. | Lectura pública. Escritura de administrador. |
| `/teams` | `GET` listado y `/{id}`. `PUT` y `DELETE` en `/{id}`. `POST /{id}/image` actualiza su imagen. | Lectura pública. Escritura de administrador. |
| `/matches` | `GET` listado, `/by-competition/{competitionId}` y `/{id}`. `POST` alta. `PUT` y `DELETE` en `/{id}`. | Lectura pública. Escritura de administrador. |
| `/auth` | `POST /login`, `POST /refresh` y `POST /logout`. | Entrada pública. La renovación requiere una cookie válida. |
| `/users` | `POST /` registro. `GET /me` sesión actual. `GET /` listado. `GET`, `PUT` y `DELETE` en `/{id}`. | Registro público. Listado de administrador. Consulta, edición y eliminación de una cuenta sujetas a los permisos del titular o administrador. |
| `/images` | `GET /{key}` consulta, `POST` carga de avatar y `DELETE /{key}` retirada del avatar propio. | Lectura pública. Escritura autenticada. |

`GET /api/v1/matches` acepta los parámetros opcionales `q` y `status`. `q` busca texto en los nombres de los equipos local y visitante sin distinguir mayúsculas. `status=FINISHED` selecciona los finalizados y `status=SCHEDULED` selecciona todos los programados, incluidos aquellos cuya fecha ya ha pasado pero que aún no han cambiado de estado. Ambos filtros se combinan antes de aplicar `page` y `size`. La página inicial es `0` y, si se omite `sort`, se ordena por ID ascendente. Por ejemplo, `/api/v1/matches/?q=Chelsea&status=FINISHED&page=0&size=10` devuelve la primera página de hasta diez partidos finalizados que coinciden con Chelsea.

En la ficha de una competición, el frontend filtra el calendario que recibe y muestra diez resultados cada vez. La lista de equipos se muestra completa.

Los filtros `status=PLAYING` y `status=LIVE` incluyen ambos nombres de estado en directo para mantener la compatibilidad con los registros anteriores. El detalle conserva los nombres de los participantes aunque sus referencias sean nulas; en ese caso se muestran los datos disponibles sin enlaces ni estadísticas de equipos inexistentes. Las rutas `/admin/matches` y `/admin/matches/{id}` sirven el HTML de la SPA también al abrirlas directamente; las acciones de administración y sus datos privados siguen protegidos por la API.

El proyecto configura `/docs/api` para Swagger UI y `/v3/api-docs` para el JSON de OpenAPI. El POM combina Spring Boot 4.1 con Springdoc 2.5, fuera de la [matriz de compatibilidad de Springdoc](https://springdoc.org/#what-is-the-compatibility-matrix-of-springdoc-openapi-with-spring-boot). La generación dinámica de la especificación queda por verificar. El [contrato OpenAPI estático](api/api-docs.yaml) documenta las 41 operaciones REST de la 0.1, sus DTO, filtros, permisos y respuestas. El [visor HTML](api/api-docs.html) incorpora el mismo contrato y carga ReDoc desde su CDN para mostrarlo. Ambos archivos se mantienen a partir de los controladores y DTO del repositorio.

La [colección de Postman de la 0.1](api/postman/BetSphere_API.postman_collection.json) incluye 54 peticiones para autenticación, cuentas, catálogo, relaciones de equipos, imágenes y permisos. Importa el archivo y ejecuta las cinco carpetas en orden con la aplicación y sus datos de ejemplo arrancados. Las respuestas guardan los tokens y los IDs en variables de colección. El login y la renovación usan la cookie `RefreshToken` que administra Postman.

Las operaciones de administración crean recursos identificados con `Postman` y la carpeta final los elimina usando sus IDs. La carpeta de imágenes usa el PNG de fútbol de `backend/src/main/resources/demo-images/catalog/sports/football.png`. Configura la raíz del repositorio como directorio de trabajo de Postman o selecciona el archivo en cada petición multipart. `base_url` apunta a `https://localhost/api/v1`. Configura la confianza en el certificado de demostración y conserva los valores de los tokens en el cliente local.

### Arquitectura del servidor

Cada flecha discontinua va desde una clase a su dependencia directa. Las vistas se leen de izquierda a derecha. Si una clase aparece en varias, se trata de la misma clase.

#### Recorrido del catálogo

```mermaid
classDiagram
direction LR
namespace Controladores {
    class SportRestController
    class CompetitionRestController
    class TeamRestController
    class MatchRestController
}
namespace Servicios {
    class SportService
    class CompetitionService
    class TeamService
    class MatchService
}
namespace Repositorios {
    class SportRepository
    class CompetitionRepository
    class TeamRepository
    class MatchRepository
}
namespace Entidades {
    class Sport
    class Competition
    class Team
    class Match
}
SportRestController ..> SportService
SportService ..> SportRepository
SportRepository ..> Sport
CompetitionRestController ..> CompetitionService
CompetitionService ..> CompetitionRepository
CompetitionRepository ..> Competition
TeamRestController ..> TeamService
TeamService ..> TeamRepository
TeamRepository ..> Team
MatchRestController ..> MatchService
MatchService ..> MatchRepository
MatchRepository ..> Match
```

#### Consultas entre recursos del catálogo

```mermaid
classDiagram
direction LR
namespace Servicios {
    class CompetitionService
    class TeamService
    class MatchService
}
namespace Servicio_compartido {
    class SportService
}
namespace Repositorios {
    class TeamRepository
    class MatchRepository
    class CompetitionRepository
}
CompetitionService ..> SportService
CompetitionService ..> TeamRepository
CompetitionService ..> MatchRepository
TeamService ..> MatchRepository
MatchService ..> TeamRepository
MatchService ..> CompetitionRepository
```

#### Cuentas y almacenamiento de imágenes

```mermaid
classDiagram
direction LR
namespace Controladores {
    class UserRestController
    class ImageRestController
    class SportRestController
    class CompetitionRestController
    class TeamRestController
}
namespace Servicios {
    class UserService
    class ImageStorageService
}
namespace Acceso_a_datos {
    class UserRepository
    class S3Client
}
namespace Entidades {
    class User
}
UserRestController ..> UserService
ImageRestController ..> UserService
ImageRestController ..> ImageStorageService
SportRestController ..> ImageStorageService
CompetitionRestController ..> ImageStorageService
TeamRestController ..> ImageStorageService
UserService ..> UserRepository
UserRepository ..> User
ImageStorageService ..> S3Client
```

#### Inicio de sesión y verificación del token

```mermaid
classDiagram
direction LR
namespace Entrada {
    class LoginRestController
    class SecurityConfig
}
namespace Autenticacion {
    class UserLoginService
    class JwtRequestFilter
}
namespace Identidad {
    class JwtTokenProvider
    class RepositoryUserDetailsService
}
namespace Repositorios {
    class UserRepository
}
SecurityConfig ..> JwtRequestFilter
LoginRestController ..> UserLoginService
JwtRequestFilter ..> JwtTokenProvider
JwtRequestFilter ..> RepositoryUserDetailsService
UserLoginService ..> JwtTokenProvider
UserLoginService ..> RepositoryUserDetailsService
RepositoryUserDetailsService ..> UserRepository
```

#### Conversión de entidades a DTO

```mermaid
classDiagram
direction LR
namespace Controladores {
    class SportRestController
    class CompetitionRestController
    class TeamRestController
    class MatchRestController
    class UserRestController
}
namespace Mapeadores {
    class SportMapper
    class CompetitionMapper
    class TeamMapper
    class MatchMapper
    class UserMapper
}
SportRestController ..> SportMapper
CompetitionRestController ..> CompetitionMapper
CompetitionRestController ..> TeamMapper
TeamRestController ..> TeamMapper
MatchRestController ..> MatchMapper
UserRestController ..> UserMapper
```

#### Inicialización de datos de ejemplo

```mermaid
classDiagram
direction LR
namespace Arranque {
    class DatabaseInitializer
}
namespace Almacenamiento {
    class InitImageStorage["ImageStorageService"]
}
namespace Repositorios {
    class SportRepository
    class CompetitionRepository
    class TeamRepository
    class MatchRepository
    class UserRepository
}
DatabaseInitializer ..> SportRepository
DatabaseInitializer ..> CompetitionRepository
DatabaseInitializer ..> TeamRepository
DatabaseInitializer ..> MatchRepository
DatabaseInitializer ..> UserRepository
DatabaseInitializer ..> InitImageStorage
```

Cuando está activado, `DatabaseInitializer` carga las imágenes propias del catálogo en MinIO mediante `ImageStorageService` y guarda sus URLs en la base de datos. Los [créditos de las imágenes](../backend/src/main/resources/demo-images/CREDITS.md) describen su origen.

#### Dependencias de infraestructura

```mermaid
classDiagram
direction LR
namespace Servicios {
    class UserService
    class UserLoginService
    class DatabaseInitializer
    class ImageStorageService
}
namespace Configuracion {
    class S3StorageConfig
}
namespace Infraestructura {
    class PasswordEncoder
    class AuthenticationManager
    class S3Client
}
UserService ..> PasswordEncoder
DatabaseInitializer ..> PasswordEncoder
UserLoginService ..> AuthenticationManager
ImageStorageService ..> S3Client
S3StorageConfig ..> S3Client : configura
```

La capa web también incluye `WebController`, que reenvía las rutas de navegación a `index.html`. Este controlador no invoca servicios del dominio.

| Capa | Responsabilidad |
| --- | --- |
| Controladores REST | Reciben peticiones, coordinan servicios y devuelven respuestas HTTP. Los controladores de deportes, competiciones y equipos también usan `ImageStorageService` para sus imágenes. |
| Presentación web | `WebController` reenvía las rutas de navegación a `index.html` para que React Router resuelva la vista. |
| Servicios | Aplican las reglas del catálogo y las cuentas, coordinan repositorios y gestionan imágenes mediante S3. `DatabaseInitializer` usa los repositorios para preparar los datos de ejemplo cuando está habilitado. |
| Repositorios y entidades | Los repositorios Spring Data JPA consultan y guardan entidades. Hibernate persiste atributos y relaciones en MySQL. |
| DTO y mapeadores | Delimitan los datos de entrada y salida. Los controladores usan mapeadores como `CompetitionMapper` y `UserMapper` para convertir entidades a los DTO correspondientes. |
| Seguridad y configuración | `SecurityConfig` aplica las reglas de acceso y usa `JwtRequestFilter` para resolver la identidad con `JwtTokenProvider` y `RepositoryUserDetailsService`. `S3StorageConfig` configura el cliente de almacenamiento. |

### Arquitectura del cliente

Las cajas representan módulos TypeScript y componentes React. Las flechas muestran los imports directos entre los módulos propios de cada vista. Las vistas separan los usos de un mismo módulo para evitar cruces entre recorridos. Los DTO describen los datos intercambiados en la API.

#### Pantallas y lectura del catálogo

```mermaid
classDiagram
direction LR
namespace Pantallas {
    class sports_index["sports-index.tsx"]
    class sports["sports.tsx"]
    class competitions["competitions.tsx"]
    class team["team.tsx"]
    class matches["matches.tsx"]
}
namespace Servicios {
    class sport_service["sport-service.ts"]
    class competition_service["competition-service.ts"]
    class team_service["team-service.ts"]
    class match_service["match-service.ts"]
}
sports_index ..> sport_service
sports_index ..> match_service
sports ..> sport_service
competitions ..> competition_service
team ..> team_service
team ..> competition_service
matches ..> match_service
```

#### Componentes compartidos de navegación y catálogo

```mermaid
classDiagram
direction LR
namespace Pantallas {
    class home["home.tsx"]
    class competitions["competitions.tsx"]
    class matches["matches.tsx"]
    class admin["admin.tsx"]
}
namespace Componentes {
    class Header["Header.tsx"]
    class Footer["Footer.tsx"]
    class FixtureExplorer["FixtureExplorer.tsx"]
    class LoadMore["LoadMore.tsx"]
}
namespace Utilidades {
    class format_date["format-date.ts"]
    class format_odds["format-odds.ts"]
}
home ..> Header
home ..> Footer
competitions ..> FixtureExplorer
matches ..> FixtureExplorer
matches ..> LoadMore
admin ..> LoadMore
FixtureExplorer ..> format_date
FixtureExplorer ..> format_odds
```

#### Administración del catálogo

```mermaid
classDiagram
direction LR
namespace Pantallas {
    class admin["admin.tsx"]
}
namespace Acciones {
    class admin_actions["admin-actions.ts"]
}
namespace Servicios {
    class sport_service["sport-service.ts"]
    class competition_service["competition-service.ts"]
    class team_service["team-service.ts"]
    class match_service["match-service.ts"]
    class user_service["user-service.ts"]
}
admin ..> admin_actions
admin ..> sport_service
admin ..> competition_service
admin ..> team_service
admin ..> match_service
admin ..> user_service
admin_actions ..> sport_service
admin_actions ..> competition_service
admin_actions ..> team_service
admin_actions ..> match_service
```

#### Transporte HTTP de catálogo y usuarios

```mermaid
classDiagram
direction LR
namespace Servicios {
    class sport_service["sport-service.ts"]
    class competition_service["competition-service.ts"]
    class team_service["team-service.ts"]
    class match_service["match-service.ts"]
    class user_service["user-service.ts"]
}
namespace Transporte {
    class api_client["api-client.ts"]
}
sport_service ..> api_client
competition_service ..> api_client
team_service ..> api_client
match_service ..> api_client
user_service ..> api_client
```

#### Formularios y validación

```mermaid
classDiagram
direction LR
namespace Pantallas {
    class login["login.tsx"]
    class register["register.tsx"]
}
namespace Componentes {
    class PasswordField["PasswordField.tsx"]
}
namespace Servicios {
    class auth_service["auth-service.ts"]
    class auth_validation["auth-validation.ts"]
}
namespace Estado {
    class auth_store["auth-store.ts"]
}
login ..> PasswordField
login ..> auth_service
login ..> auth_validation
login ..> auth_store
register ..> PasswordField
register ..> auth_service
register ..> auth_validation
PasswordField ..> auth_validation
```

#### Sesión, perfil y control de acceso

```mermaid
classDiagram
direction LR
namespace Entrada {
    class root["root.tsx"]
    class Header["Header.tsx"]
    class profile["profile.tsx"]
}
namespace Control_de_acceso {
    class auth_guards["auth-guards.ts"]
}
namespace Estado {
    class auth_store["auth-store.ts"]
}
namespace Servicios {
    class auth_service["auth-service.ts"]
}
namespace Transporte {
    class api_client["api-client.ts"]
    class auth_token["auth-token.ts"]
}
root ..> auth_store
Header ..> auth_store
Header ..> auth_service
profile ..> auth_store
profile ..> api_client
profile ..> auth_guards
auth_guards ..> auth_store
auth_store ..> auth_service
auth_service ..> api_client
auth_service ..> auth_token
api_client ..> auth_store
api_client ..> auth_token
```

#### Detalle de partido, historial y utilidades

```mermaid
classDiagram
direction LR
namespace Pantallas {
    class match["match.tsx"]
    class history["history.tsx"]
    class admin["admin.tsx"]
    class sports_index["sports-index.tsx"]
}
namespace Servicios {
    class match_service["match-service.ts"]
    class recent_matches["recent-matches.ts"]
    class auth_guards["auth-guards.ts"]
}
namespace Utilidades {
    class format_date["format-date.ts"]
    class format_odds["format-odds.ts"]
}
match ..> match_service
match ..> recent_matches
match ..> auth_guards
match ..> format_date
match ..> format_odds
history ..> recent_matches
history ..> auth_guards
history ..> format_date
admin ..> auth_guards
admin ..> format_date
sports_index ..> format_date
```

| Capa | Responsabilidad |
| --- | --- |
| Rutas y diseño común | `routes.ts` asocia URLs con pantallas. Las rutas cargan datos y coordinan vistas. `root.tsx` restaura la sesión y `home.tsx` incorpora el encabezado y el pie comunes. |
| Componentes | Presentan datos y controles reutilizables. `FixtureExplorer` muestra partidos, `LoadMore` activa la carga de más resultados y `PasswordField` encapsula el campo de contraseña. |
| Servicios | Agrupan las llamadas al catálogo, cuentas y autenticación. `admin-actions.ts` coordina operaciones del catálogo. `user-service.ts` alimenta la lista de usuarios en administración. `recent-matches.ts` guarda en `localStorage` las visitas registradas desde `match.tsx`. |
| Estado y transporte | `auth-store.ts` conserva la sesión en memoria con Zustand. `api-client.ts` realiza las peticiones HTTP y coordina la renovación con `auth-token.ts`. Los tipos de `dtos/` describen los datos intercambiados. |

### Última modificación de partidos

El partido guarda el ID y nombre del último administrador y la fecha UTC de su última modificación. No se conserva un historial de cambios ni existe una entidad adicional para ello. Los partidos anteriores mantienen estos valores vacíos hasta su primera modificación administrativa.

El controlador identifica la cuenta a partir del Principal validado por Spring Security y obtiene el usuario mediante UserService. Las operaciones de escritura de MatchService exigen ese autor; no hay una variante que permita omitirlo. La identidad y la fecha nunca se toman del formulario. El servicio valida el cambio y actualiza los datos de última modificación en la misma transacción, usando un Clock UTC inyectado para controlar el tiempo en pruebas. Las peticiones rechazadas y las repeticiones sin cambios conservan los valores existentes.

La consulta existente del detalle devuelve el nombre y la fecha únicamente a administradores; para el resto de usuarios son nulos. El ID del autor se conserva internamente y no se publica. MapStruct ignora estos campos al transformar entradas del cliente. La ficha de Match operations los muestra junto al estado actual, sin otra petición ni paginación.

## Control de calidad

| Nivel | Herramientas y alcance |
| --- | --- |
| Unitaria del servidor | JUnit y Mockito para reglas del catálogo, cuentas, autenticación e imágenes con dependencias controladas. |
| Unitaria del cliente | Vitest y Testing Library para componentes, rutas, formularios, sesión y servicios TypeScript. |
| Integración del servidor | Spring Boot y Testcontainers con MySQL y almacenamiento compatible con S3 para comprobar persistencia y servicios. |
| Integración cliente y API | Selenium ejecuta funciones TypeScript del cliente en Chrome contra la API real. |
| E2E de API | REST Assured prueba operaciones HTTP de catálogo, autenticación, cuentas, administración e imágenes. |
| E2E de interfaz | Selenium comprueba recorridos de usuario en Chrome con cliente, servidor y servicios reales de prueba. |

Maven escribe los resultados de Surefire en `backend/target/surefire-reports/` y JaCoCo genera cobertura en `backend/target/site/jacoco/`. Vitest genera cobertura en `frontend/coverage/`. Full CI ejecuta `clean verify` para exigir el mínimo del 70 % de cobertura de líneas del backend; Vitest exige el mismo umbral para el cliente. Los informes disponibles se conservan en el artefacto `coverage-reports`. Los porcentajes dependen del commit y de la ejecución consultada. La [estructura de pruebas](testing-structure.md) identifica las suites, los comandos y la comprobación del buscador en los seis niveles de pruebas.

### Análisis estático con SonarQube Cloud

SonarQube Cloud analiza el código Java y TypeScript para señalar posibles defectos, duplicación y problemas de mantenibilidad. JaCoCo y Vitest miden la cobertura al ejecutar las pruebas. SonarQube importa sus informes XML y LCOV junto con los resultados del análisis estático.

1. Importa el repositorio como un único proyecto en [SonarQube Cloud](https://sonarcloud.io/). En la configuración de análisis del proyecto, desactiva el análisis automático para usar GitHub Actions.
2. En GitHub, abre **Settings → Secrets and variables → Actions**. En **Variables**, crea `SONAR_ORGANIZATION` y `SONAR_PROJECT_KEY` con los identificadores del proyecto en SonarQube Cloud. En **Secrets**, añade un token con permiso de análisis como `SONAR_TOKEN`.
3. Ejecuta **Basic Backend CI** en `main`, una vez que esa rama incluya la configuración. El análisis también se ejecuta en cada push a `main` cuando están definidas ambas variables. El workflow compila y prueba el backend, genera ambos informes de cobertura y después ejecuta el escáner para las rutas definidas en [`sonar-project.properties`](../sonar-project.properties).
4. Abre el enlace al análisis en el log del paso **Analyze with SonarQube Cloud**. En el proyecto, revisa **Issues** y el resultado del **Quality Gate**. Registra las incidencias que requieran cambios y comprueba su resolución en un análisis posterior.

## Despliegue

### Empaquetado y distribución

El [Dockerfile](../docker/dockerfile) compila el cliente con Node.js, copia su salida estática al backend y empaqueta ambos en un JAR de Spring Boot. La imagen resultante contiene una única aplicación con cliente y servidor y expone HTTPS en el puerto 443.

[Docker Compose](../docker/docker-compose.yml) coordina esa imagen con MySQL, MinIO y la tarea `minio-init`, que prepara el bucket antes de arrancar la aplicación. MySQL y MinIO conservan sus datos en volúmenes. El método de distribución de esta entrega es Compose como artefacto OCI.

| Artefacto | Distribución |
| --- | --- |
| Imagen de aplicación | [huugoocm/betsphere](https://hub.docker.com/r/huugoocm/betsphere/tags) |
| Compose OCI | [huugoocm/betsphere-compose](https://hub.docker.com/r/huugoocm/betsphere-compose/tags) |

Para ejecutar las imágenes publicadas y preparar un servidor externo, consulta la [guía de ejecución](execution.md).

## Proceso de desarrollo

### Gestión de tareas

El desarrollo es iterativo e incremental. GitHub Issues recoge las tareas de cada fase y GitHub Projects permite seguirlas con Kanban a través de los estados Todo, In Progress, Review y Done. Cada tarea describe un resultado verificable y sus criterios de aceptación. La [metodología](methodology.md) detalla la organización del trabajo.

### Git

El trabajo se realiza en ramas cortas asociadas a un issue, como `docs/p3-44-development-guide`. Cada rama propone su integración en `main` mediante una pull request. La revisión de la PR y el resultado de Full CI sirven para decidir la integración.

Para las ramas nuevas, usa `feat/` para funcionalidades, `fix/` para correcciones, `docs/` para documentación, `test/` para cambios de pruebas y `chore/` para mantenimiento. Incluye el identificador de fase si ya está asignado. Si falta, usa el número del issue en GitHub.

### Flujo con Codex

El archivo [AGENTS.md](../AGENTS.md) reúne las convenciones del repositorio. Las skills se guardan en `.agents/skills/` y los perfiles de revisión se guardan en `.codex/agents/`.

| Acción | Ejemplo de petición |
| --- | --- |
| Preparar o iniciar un issue | `$betsphere-issue prepara un issue en inglés a partir de estos criterios`. Si ya existe un issue y quieres empezar a trabajar, pide `$betsphere-issue inicia el #123 y crea su rama vinculada`. |
| Preparar o publicar una PR | `$betsphere-pr prepara la PR de esta rama a partir del diff y el issue #123`. Usa `publica` cuando quieras abrirla en GitHub. |
| Diseñar o verificar un cambio | `$betsphere-design revisa el formulario en móvil y con teclado` o `$betsphere-verification comprueba los criterios del issue`. |
| Revisar con subagentes | `Revisa este diff con spring_architecture y security_review`. Para infraestructura o cambios visuales, usa `infrastructure_review` o `frontend_review` según corresponda. |

Para publicar, usa una sesión de GitHub con acceso al repositorio. Con GitHub CLI, el comando `gh issue develop` crea la rama vinculada al issue. Las plantillas de [issue](../.github/ISSUE_TEMPLATE/task.md) y [PR](../.github/pull_request_template.md) también están disponibles para el flujo manual una vez integradas en la rama predeterminada.

### Integración y entrega continua

| Workflow | Disparador | Resultado |
| --- | --- | --- |
| Basic Backend CI | Push o ejecución manual | Compila el servidor y ejecuta las pruebas de Maven salvo las suites de navegador. |
| Basic Frontend CI | Push | Compila el cliente y ejecuta Vitest con cobertura. |
| Full CI | Pull request hacia `main` | Ejecuta pruebas del cliente, compilación, suites completas de Maven y pruebas de los scripts de versiones. |
| Continuous Delivery | Push a `main` | Publica la imagen y el Compose OCI con el tag `dev`, a partir del SHA del cambio. |
| Manual Build | Ejecución manual con rama y SHA opcional | Publica una build identificable por rama, fecha UTC y SHA abreviado. |
| GitHub Release | Publicación de una release | Valida el tag y publica la imagen y el Compose OCI con las etiquetas de la versión y `latest`. |

El [publicador reutilizable](../.github/workflows/publish-artifacts.yml) construye la imagen y prepara el Compose con la etiqueta correspondiente. Usa `DOCKERHUB_USERNAME` y `DOCKERHUB_TOKEN` como secretos de GitHub Actions. Al terminar registra el SHA, el digest de la imagen y las referencias publicadas. Las builds de Continuous Delivery se serializan y las de Manual Build usan etiquetas propias.

### Versionado

**Prepare Version** requiere que GitHub Actions pueda crear pull requests. Si el token predeterminado deja las comprobaciones esperando aprobación, apruébalas desde la PR. El workflow admite el secreto opcional `VERSION_BUMP_TOKEN` con acceso de escritura a Contents y Pull requests para iniciar las comprobaciones automáticamente.

### Publicación de una release de GitHub

1. Ejecuta **Prepare Version** con `operation=release` y la versión elegida. Revisa los cambios en Maven, npm, el lockfile y la etiqueta de Compose. Integra la PR cuando pase CI.
2. Crea una release en GitHub sobre el commit de `main` que contiene las versiones preparadas. Usa notas con las funcionalidades principales, cambios y limitaciones. Para la entrega 0.1 se usa el tag `0.1` y los paquetes se versionan como `0.1.0`.
3. Publica la release y revisa el resultado de **GitHub Release**. El workflow valida las versiones a partir del commit etiquetado y publica sus artefactos con los tags de versión y `latest`. Para `0.1` publica también `0.1.0` como alias. Una prerelease numérica también actualiza `latest` con el workflow actual.
4. Tras la publicación correcta, revisa la PR de preparación de la siguiente versión de desarrollo. Después de `0.1` se propone `0.2.0-SNAPSHOT` en Maven y `0.2.0` en npm.

En [GitHub Releases](https://github.com/codeurjc-students/2026-BetSphere/releases) se consultan las fechas de publicación de las releases y en el [changelog](../CHANGELOG.md) los hitos registrados del proyecto.

| Hito | Fecha registrada | Alcance |
| --- | --- | --- |
| `0.1.0-fase1` | 2026-09-18, changelog de Fase 1 | Definición del alcance, navegación y arquitectura inicial. |
| `0.2.0-fase2` | 2026-10-06, changelog de Fase 2 | Primera SPA y API del catálogo de partidos, persistencia inicial y pruebas automatizadas. |
| [Entrega `0.1`](https://github.com/codeurjc-students/2026-BetSphere/releases/tag/0.1) | 2026-12-01 | Catálogo deportivo, registro y sesión, perfil con avatar, historial local de partidos visitados y administración. |

La entrega `0.1` se verificó arrancando la aplicación desde el Compose OCI publicado en Docker Hub. MySQL y MinIO quedaron saludables, el catálogo cargó por HTTPS y se comprobó el inicio de sesión con las cuentas de demostración configuradas en `.env`. Consulta la [guía de ejecución](execution.md#versión-específica) para reproducir la prueba.

BetSphere todavía no tiene ninguna release publicada. Las fechas de las dos primeras filas corresponden a hitos del changelog. El tag `dev` identifica una build de desarrollo que se actualiza con los cambios de `main`. Cuando se publique la primera release, se añadirá su fecha y el enlace a sus notas en GitHub.

## Ejecución y edición del código

Para trabajar con el código instala Git, un JDK 21, Node.js 22 compatible con Vite y npm, y Docker con Compose. Para las pruebas de navegador instala Chrome. Clona el repositorio:

```sh
git clone https://github.com/codeurjc-students/2026-BetSphere.git
cd 2026-BetSphere
```

### MySQL y MinIO

Arranca MySQL y MinIO desde la raíz. En Bash puedes usar `bash start_db.sh` y `bash start_minio.sh`. En PowerShell 7, puedes iniciar una instancia nueva con estos comandos:

```powershell
$env:MYSQL_ROOT_PASSWORD = Read-Host 'Contraseña para MySQL local' -MaskInput
docker run --name mysql-betsphere -e MYSQL_ROOT_PASSWORD -e MYSQL_DATABASE=betsphere -p 3306:3306 -d mysql:8.0
Remove-Item Env:MYSQL_ROOT_PASSWORD
docker compose -f docker/docker-compose-dev.yml up -d minio
```

Si el contenedor MySQL ya existe, reutilízalo con `docker start mysql-betsphere`. Si usaste el script Bash, utiliza el valor de desarrollo definido en ese script. Si la base ya existe, utiliza sus credenciales. MinIO escucha en el puerto 9000 y su consola en el 9001.

### Backend

Desde `backend/`, copia [`.env.template`](../backend/.env.template) a `.env` y rellena la configuración local. Para el contenedor de ejemplo usa `DB_HOST=localhost`, `DB_PORT=3306`, `DB_NAME=betsphere` y `DB_USER=root`, junto con la contraseña elegida al crear MySQL. Los valores `S3_*` deben corresponder a la instancia de MinIO. Las variables `KEYSTORE_PASSWORD` y `KEYSTORE_SECRET` deben corresponder a `backend/src/main/resources/keystore.jks`. Guarda los valores propios fuera del control de versiones.

Si necesitas las cuentas de demostración, rellena `BETSPHERE_DEMO_ADMIN_PASSWORD` y `BETSPHERE_DEMO_USER_PASSWORD` en `backend/.env` antes de arrancar. Con el inicializador activo, deben estar definidas las dos contraseñas y la tabla de usuarios debe estar vacía. Consulta [los correos de acceso y el comportamiento con datos existentes](execution.md#datos-y-cuentas-de-ejemplo).

```powershell
cd backend
.\mvnw.cmd spring-boot:run
```

En Bash usa `./mvnw spring-boot:run`. La API escucha en `https://localhost`. Una comprobación básica es consultar `GET https://localhost/api/v1/matches/`. La colección de Postman utiliza esta misma URL base.

### Frontend

Desde una segunda terminal en la raíz del repositorio:

```sh
cd frontend
npm ci
npm run dev
```

Abre `http://localhost:5173` o la URL indicada por Vite. Vite redirige las peticiones a `/api` hacia `https://localhost:443` de forma predeterminada. La variable `API_PROXY_TARGET` permite cambiar ese destino al iniciar Vite.

Edita pantallas y servicios en `frontend/app/` y el servidor en `backend/src/main/java/es/codeurjc/betsphere/`. Vite actualiza el navegador al editar el cliente. Para cambios del backend, vuelve a iniciar Maven si la aplicación no se reinicia automáticamente.

### Compilación y pruebas

Desde `frontend/`:

```sh
npm run lint
npm run test:coverage
npm run build
```

Desde `backend/`, con Docker activo y dependencias del frontend instaladas:

```powershell
.\mvnw.cmd test
```

En Bash usa `./mvnw test`. Para comprobar desde la raíz los scripts de publicación y versionado:

```sh
node --test .github/scripts/*.test.mjs
```

Para construir la imagen conjunta desde la raíz:

```sh
docker build -f docker/dockerfile -t betsphere:local .
```
