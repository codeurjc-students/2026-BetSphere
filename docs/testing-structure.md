# Pruebas de BetSphere

| Tipo | Carpeta | Punto de entrada y ejemplo |
| --- | --- | --- |
| E2E de API REST | `backend/src/test/java/es/codeurjc/betsphere/e2e/api/` | Petición HTTP con Rest Assured. `CompetitionApiE2ETest` comprueba la respuesta de la API de competiciones. |
| E2E de UI | `backend/src/test/java/es/codeurjc/betsphere/e2e/ui/` | Interacción con la interfaz en Chrome. `BetSphereUiE2ETest` comprueba lo que puede hacer y ver el usuario. |
| Integración servidor–base de datos | `backend/src/test/java/es/codeurjc/betsphere/integration/database/` | Llamada a Java con MySQL real. `MatchIntegrationTest` comprueba que el servicio recupera la página solicitada. |
| Integración cliente–API REST | `backend/src/test/java/es/codeurjc/betsphere/integration/clientapi/` | Llamada directa al código TypeScript contra la API real. `BrowserClientApiIntegrationTest` ejecuta ese código en Chrome. |
| Unitaria de servidor | `backend/src/test/java/es/codeurjc/betsphere/unit/service/` | Código Java con dependencias controladas mediante Mockito. `MatchServiceTest` comprueba la lógica de paginación. |
| Unitaria de cliente | `frontend/tests/unit/` | Código TypeScript o componentes React con Vitest. `LoadMore.test.tsx` comprueba la respuesta del botón a sus propiedades y al clic. |

Las pruebas HTTP del catálogo tienen clases dedicadas a deportes, competiciones, equipos, listado de partidos y detalle de partido. Las pruebas HTTP de autenticación y administración también tienen clases propias. Las integraciones de catálogo y cuenta con MySQL se pueden localizar en `CatalogDatabaseIntegrationTest` y `AccountDatabaseIntegrationTest`.

Las dos suites de navegador comparten el arranque de Chrome, Vite, Spring, MySQL y el almacenamiento compatible con S3 mediante `support/BrowserTestSupport.java`. En la E2E de UI el test entra por una interacción como pulsar un botón. En la integración cliente–API el test invoca una función TypeScript y verifica su comunicación con el servidor. Una E2E HTTP también puede verificar que un efecto de la petición se ha persistido. Las integraciones servidor–BD entran directamente por Java.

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

