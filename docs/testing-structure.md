# Pruebas de BetSphere

## Arranque de Maven en CI: 14/12/2026

Basic Backend CI falló antes de compilar porque Maven Central devolvió HTTP 429 al descargar la distribución del wrapper. Repetir el job no resolvió el límite. Basic Backend CI y Full CI utilizan ahora el comando `mvn` preinstalado en el runner de GitHub y registran `mvn --version`; se mantienen los filtros de pruebas, Java 21 y el control de cobertura. El wrapper y su versión para desarrollo local no cambian. Los dos YAML se validaron con SnakeYAML y se comprobaron sus comandos; `git diff --check` correcto. La ejecución de estos workflows requiere el runner remoto: **Full CI del nuevo commit queda pendiente**.

## Interfaz del monedero y rutas restauradas (P4-06 · #151): 14/12/2026

- Se conservan los controladores separados y se restauran las rutas administrativas de importación/sincronización bajo `/api/v1/admin/imports` y de estadísticas bajo `/api/v1/admin/statistics`. El monedero mantiene sus rutas propias bajo `/api/v1/wallets`. Cliente, seguridad y OpenAPI están sincronizados con estas rutas. Se mantienen los mappers en los controladores.
- Frontend completo: desde `frontend`, con `NODE_OPTIONS=--experimental-strip-types`, `node node_modules/vitest/vitest.mjs run --coverage --configLoader native --pool threads --maxWorkers 1`: **218 pruebas correctas en 40 archivos**, cero fallos. **86,22 % de cobertura de líneas (1014/1176)**. Incluye saldo actualizado frente al saldo antiguo de sesión, movimientos firmados y reversiones, paginación e historial en la URL, estados vacíos, errores parciales y reintentos, cancelación de respuestas anteriores y acceso privado. Log: `frontend/node_modules/.cache/wallet-ui-coverage.log`.
- `npm.cmd run build`: tipos, TypeScript y compilación correctos. ESLint de perfil, historial, servicio/DTO del monedero, servicios de rutas restauradas y pruebas nuevas/modificadas: correcto.
- Backend/navegador: desde `backend`, con la misma variable de Node, `.\mvnw.cmd -f verification-wallet.pom.xml test '-Dtest=CalendarImportRestControllerTest,WalletRestControllerTest,MatchLifecycleApiE2ETest,WalletUiE2ETest'`: **47 pruebas correctas**, cero fallos, errores u omisiones. El POM temporal solo cambió `build.directory` a `target/wallet-frontend` y se retiró al terminar. El comando habitual utiliza el mismo filtro sin el POM temporal. Logs en `backend/target/wallet-frontend-check.log`.
- `WalletUiE2ETest` usa HTTP, MySQL, almacenamiento S3-compatible y Chrome reales desechables. Inicia sesión con saldo cero, registra movimientos mediante el servicio y comprueba el saldo nuevo en perfil e historial. Verifica cargos, reversión, diez movimientos por página, enlaces por teclado, recarga y atrás, conservación de partidos visitados y ausencia de desbordamiento a 400 px. Se inspeccionaron `backend/target/operations-screenshots/wallet-desktop.png` y `wallet-mobile.png`: referencias largas ajustadas al ancho, texto legible y estructura coherente en ambos tamaños. El foco usa el estilo visible común de la aplicación.
- OpenAPI YAML y JSON embebido en HTML válidos e idénticos, comprobados con SnakeYAML. `git diff --check` correcto. Los movimientos se crearon en bases desechables, sin modificar saldos del usuario. No se repitió una medición global de cobertura del backend.

**Full CI sobre el futuro commit de la PR queda pendiente y se acredita por separado.**

## Comprobación anterior de capas del monedero (antes de restaurar rutas): 14/12/2026

- Backend, desde `backend`: `.\mvnw.cmd -f verification-wallet.pom.xml test '-Dtest=WalletIntegrationTest,WalletUpgradeIntegrationTest,WalletRestControllerTest,CalendarImportRestControllerTest,TeamStatisticsTest,TeamStatisticsServiceTest,TeamStatisticsIntegrationTest,CalendarImportIntegrationTest,MatchLifecycleApiE2ETest,UserRegistrationTest,UserProfileValidationTest,AdminUserServiceTest'`: **89 pruebas correctas**, cero fallos, errores u omisiones. El POM temporal solo cambió `build.directory` a `target/wallet-refactor` para evitar clases antiguas o inaccesibles en la salida compartida de OneDrive; se retiró al terminar. El comando habitual utiliza el mismo filtro sin `-f verification-wallet.pom.xml`.
- `WalletUpgradeIntegrationTest` crea la antigua tabla de usuarios con saldo DOUBLE en MySQL desechable antes de arrancar Spring. Hibernate actualiza la columna y el servicio registra las aperturas en Java. Comprueba NULL, cero, 12.345 → 12.35, 99.999 → 100.00 y repetición sin duplicados. Se ha retirado el SQL manual de la primera implementación. No se actualizó la base de datos del usuario.
- Las seis pruebas de `WalletIntegrationTest` comprueban conciliación, cargos concurrentes sin sobregiro, abonos y reintentos sin duplicados, precisión, reversión por propietario y única, insuficiencia de saldo, rollback, paginación, eliminación de cuenta y edición del perfil/avatar que conserva un abono simultáneo.
- Las pruebas web usan los mappers reales de monedero y estadísticas con la cadena de seguridad. Comprueban DTO de entrada → entidad, salida sin entidades serializadas, rutas bajo `/wallets`, `/competitions` y `/matches`, privacidad, administrador y CSRF. Las diez pruebas de API de ciclo de partidos verifican también las nuevas rutas de sincronización con HTTP y MySQL reales. Estadísticas e importación conservan su comportamiento tras devolver entidades y resultados de dominio desde el servicio.
- Frontend, desde `frontend`, con `NODE_OPTIONS=--experimental-strip-types`: `node node_modules/vitest/vitest.mjs run tests/unit/services/team-statistics.test.ts tests/unit/services/calendar-import-service.test.ts tests/unit/services/match-sync.test.ts tests/unit/routes/admin-statistics.test.tsx tests/unit/routes/admin-imports.test.tsx tests/unit/routes/match-operations.test.tsx --configLoader native --pool threads --maxWorkers 1`: **75 pruebas correctas en seis archivos**. Incluye contratos nuevos, filtros, cursores y operaciones administrativas.
- `npm.cmd run build` y ESLint de los tres servicios TypeScript y sus tres archivos de pruebas: correctos. OpenAPI YAML y JSON embebido en HTML válidos e idénticos, comprobados con SnakeYAML. `git diff --check` correcto.
- Logs del backend en `backend/target/wallet-refactor-integration.log` e informes en `backend/target/wallet-refactor/surefire-reports/`. No se ha realizado una nueva medición de cobertura global ni una revisión visual, pues este ajuste afecta contratos y capas, sin cambios de presentación.

**Full CI sobre el futuro commit de la PR queda pendiente y se acredita por separado.**

## Comprobación previa a commit y PR de P4-05: 14/12/2026

- Suite completa del frontend: con `NODE_OPTIONS=--experimental-strip-types`, `node node_modules/vitest/vitest.mjs run --coverage --configLoader native --pool threads --maxWorkers 1`: **211 pruebas correctas en 38 archivos**, **85,73 % de cobertura de líneas (986/1150)**. La prueba de foto de perfil que había fallado intermitentemente el día 10 pasó en esta ejecución, sin modificarla.
- Tras sustituir los diez `var` introducidos en la issue por tipos explícitos, desde `backend`, `.\mvnw.cmd -f verification-explicit-types.pom.xml test '-Dtest=TeamStatisticsTest,TeamStatisticsServiceTest'`: **seis pruebas unitarias correctas**, con compilación del código principal y de todas las clases de prueba. El POM temporal solo cambió `build.directory` y se retiró al terminar.
- `git diff --check` correcto. Los logs de verificación quedan en directorios ignorados, sin archivos temporales de verificación en el diff. Se conserva la evidencia seleccionada de MySQL, HTTP, navegador, compilación del frontend y ESLint de los apartados siguientes; no se ha repetido una verificación completa del backend en esta comprobación.

**Full CI sobre el commit publicado en la PR sigue pendiente.** La comprobación local permite preparar el commit y una PR en borrador; no acredita todavía su aprobación para merge.

## Backfill desde administración por competición y temporada: 10/12/2026

- Backend local: desde `backend`, con `BETSPHERE_MATCH_SYNC_ENABLED=false`, `.\mvnw.cmd -f verification-scoped-backfill.pom.xml test '-Dtest=TeamStatisticsServiceTest,TeamStatisticsIntegrationTest,CalendarImportRestControllerTest,CalendarImportIntegrationTest'`: **51 pruebas correctas**, cero fallos, errores u omisiones. Incluye MySQL real desechable, filtros de competición/temporada, exclusión de años desconocidos, lotes y cursor, repetición sin duplicar, comprobación del ámbito bajo bloqueo, rechazo de otros deportes y protección de administrador/CSRF. La consulta de temporadas devuelve solo años guardados y ordenados, incluso sin resúmenes previos. La integración de calendario sigue comprobando la recuperación verificada de temporadas y la contabilización de resultados importados.
- Frontend local: con `NODE_OPTIONS=--experimental-strip-types`, `node node_modules/vitest/vitest.mjs run tests/unit/routes/admin-statistics.test.tsx tests/unit/services/team-statistics.test.ts tests/unit/routes/admin.test.tsx --configLoader native --pool threads --maxWorkers 1`: **15 pruebas correctas en tres archivos**. Incluye loaders y acciones de React Router, filtros e historial, temporadas vacías, varias peticiones limitadas por lote, informe agregado, prevención de doble envío, reintento desde el cursor confirmado, limpieza del informe al cambiar de ámbito, parámetros inválidos, autorización y cancelación de la secuencia.
- El recorrido real detectó que `requireUser` descartaba los parámetros al preparar el regreso desde login. Se conserva ahora `pathname + search`. La regresión `admin-access.test.ts` comprueba el enlace filtrado sin sesión; ejecutada junto a `admin-statistics.test.tsx` con el mismo comando, **11 pruebas correctas en dos archivos**, siete de ellas repetidas del grupo anterior. Se volvieron a comprobar compilación y ESLint tras la corrección.
- Navegador: `.\mvnw.cmd -f verification-scoped-backfill.pom.xml test '-Dtest=TeamStatisticsUiE2ETest#administratorBackfillsSavedResultsWithoutImportingOrAssigningUnknownSeasons'`: **un recorrido correcto con HTTP, MySQL y Chrome reales**, con inicio de sesión desde el enlace filtrado, ejecución por teclado, repetición sin duplicar y conservación del partido sin temporada. Se verificó ausencia de desbordamiento en 400 px y se inspeccionaron `statistics-backfill-desktop.png` y `statistics-backfill-mobile.png` en `backend/target/operations-screenshots/`. En una ejecución anterior pasaron el recorrido público de estadísticas y los **33 casos de `CalendarImportRestControllerTest`**, incluida la apertura directa de `/admin/statistics`; el recorrido nuevo falló entonces por la pérdida de filtros al iniciar sesión y quedó corregido en la ejecución final anterior. Las primeras ejecuciones también corrigieron una ambigüedad de tipos y un ternario que desempaquetaba `null` en la preparación de datos de la prueba, sin cambiar el comportamiento de producción por esos dos errores.
- `npm.cmd run build` (tipos, TypeScript y producción) y ESLint de la nueva ruta, rutas de administración, servicio y pruebas afectados: correctos. La nueva ruta no añade `useState` ni `useEffect`. OpenAPI YAML validado con SnakeYAML y copia JSON del HTML sincronizada con el mismo documento.
- Los logs de esta comprobación se guardan en `backend/target/` y `frontend/node_modules/.cache/`, fuera del diff de la aplicación. La ejecución usa un POM temporal que cambia únicamente `build.directory` y se retira al terminar. No se ha ejecutado un backfill contra datos del usuario.

**Full CI del commit de la PR queda pendiente y se comprueba por separado.** Estas pruebas seleccionadas no acreditan una nueva cobertura global del backend o frontend.

## Refactorización de estadísticas con React Router: 10/12/2026

- Comprobación local específica: con `NODE_OPTIONS=--experimental-strip-types`, `node node_modules/vitest/vitest.mjs run tests/unit/routes/team-statistics.test.tsx tests/unit/routes/team-detail.test.tsx tests/unit/routes/match-detail.test.tsx tests/unit/routes/live-match.test.tsx tests/unit/routes/catalog-loaders.test.ts --configLoader native --pool threads --maxWorkers 1`: **27 pruebas correctas en cinco archivos**. Se usan loaders y un router reales para comprobar URL compartida, recarga, atrás/adelante, conservación de parámetros ajenos, selección de temporada válida, cancelación y descarte de respuestas anteriores y reintentos sin perder el perfil ni el marcador.
- `npm.cmd run build` (generación de tipos, TypeScript y producción), ESLint de los componentes, servicios, rutas y pruebas afectados y `git diff --check`: correctos. `TeamSeasonStatistics` no usa `useState` ni `useEffect`; `MatchTeamComparison` conserva solo el estado visual de la métrica. Los datos y estados de navegación proceden de React Router.
- Regresión completa: `node node_modules/vitest/vitest.mjs run --coverage --configLoader native --pool threads --maxWorkers 1`, con la misma variable de Node: **201 pruebas correctas y una fallida, en 37 archivos**. La prueba existente `account-activity.test.tsx > updates the profile photo and the current session after uploading` encontró `avatarUrl` todavía indefinido en el store después de actualizarse el DOM. Al repetir ese archivo aisladamente con el mismo comando sin `--coverage`, sus **cuatro pruebas pasaron**. Este resultado no acredita una suite completa verde ni una nueva cobertura global; no se modificó el código de perfil.
- Navegador: desde `backend`, `.\mvnw.cmd -f verification-router-statistics.pom.xml test '-Dtest=TeamStatisticsUiE2ETest'`: **un recorrido correcto con HTTP, MySQL y Chrome reales**, con sincronización externa desactivada. Incluye cambiar competición/temporada, comprobar sus parámetros en la URL, recargar, volver atrás, avanzar, comparación del partido, foco por teclado y ausencia de desbordamiento en 400 px. Se inspeccionaron las tres capturas de estadísticas de escritorio y móvil en `backend/target/operations-screenshots/`. El POM temporal solo cambió `build.directory` y se retiró al terminar. No se modificaron datos de la aplicación del usuario.

**Full CI del commit de la PR queda pendiente y se comprueba por separado.**

## Estadísticas por competición y temporada (P4-05): 10/12/2026

- Backend seleccionado: desde `backend`, `.\mvnw.cmd -f verification-statistics.pom.xml test '-Dtest=TeamStatisticsTest,TeamStatisticsServiceTest,TeamStatisticsIntegrationTest,CalendarImportIntegrationTest,CalendarImportRestControllerTest,MatchServiceTest,MatchSyncWriterTest,CalendarImportWriterTest,ExternalReferenceDeletionIntegrationTest,ExternalReferenceDeletionServiceTest,ExternalTeamServiceIntegrationTest,ExternalTeamReferenceIntegrationTest,TeamApiE2ETest,TeamServiceTest,CompetitionServiceTest,ExternalTeamServiceTest'`: **137 pruebas correctas**, cero fallos, errores u omisiones. Incluye unicidad por equipo/competición/temporada, finalización, corrección, repetición, backfill, temporadas desconocidas, concurrencia, rollback, importación, sincronización y borrado. Las pruebas web comprueban parámetros, lectura pública, DTO y protección de administrador/CSRF del backfill. `TeamStatisticsServiceTest` comprueba que la lectura no consulta partidos ni carga la colección de estadísticas de `Team`.
- La primera prueba de concurrencia expuso una conversión de bloqueo sobre `Team` al insertar partidos con claves foráneas. Se corrigió usando actualizaciones atómicas de los resúmenes en MySQL y ordenando los ámbitos afectados. La regresión final también verifica que la sincronización manual asigne la temporada por el recorrido de metadatos verificados, sin permitir que una edición ordinaria cambie la temporada de un partido importado.
- Frontend: con `NODE_OPTIONS=--experimental-strip-types`, `node node_modules/vitest/vitest.mjs run --coverage --configLoader native --pool threads --maxWorkers 1`: **200 pruebas correctas en 37 archivos**, **84,89 % de cobertura de líneas (927/1092)**. Las nuevas pruebas cubren los dos parámetros de consulta, cambio de competición y temporada, reinicio de una selección incompatible, descarte de respuestas atrasadas, errores recuperables, ausencia de muestra frente a cero medido y ocultación de métricas de fútbol en otros deportes. Se adaptaron las pruebas de las fichas al contrato sin contadores en `TeamDTO`.
- `npm.cmd run build` y ESLint de los componentes, servicios, rutas y pruebas modificados correctos. La ejecución inicial de Vitest con el cargador habitual no avanzó durante el arranque de workers y se interrumpió; el comando anterior con cargador nativo completó toda la suite. No se modificó la configuración permanente para esquivar esa limitación local.
- Navegador: `.\mvnw.cmd -f verification-statistics-ui.pom.xml test '-Dtest=TeamStatisticsUiE2ETest'`, **un recorrido correcto con HTTP, MySQL y Chrome reales**, headless. Verifica los totales 3, 5 y 7 al cambiar entre dos temporadas y dos competiciones, la selección automática de temporada válida, el foco por teclado y la comparación del partido en su propio ámbito. Comprueba ausencia de desbordamiento con un viewport CSS de 400 px. Se inspeccionaron las capturas `backend/target/operations-screenshots/statistics-team-desktop.png`, `statistics-team-mobile.png` y `statistics-match-mobile.png`.
- Los POM temporales de esta verificación solo cambian `build.directory` para conservar las clases del servidor local activo y se retiran al terminar. Las pruebas usan bases desechables y `BETSPHERE_MATCH_SYNC_ENABLED=false` en sus procesos. No se han importado calendarios ni ejecutado el backfill contra los datos del usuario.
- OpenAPI YAML validado con SnakeYAML y copia JSON incrustada en HTML sincronizada con el mismo documento. `git diff --check` correcto.

**Full CI del commit de la PR queda pendiente y se verifica por separado.** Estas comprobaciones locales no acreditan todavía una ejecución completa de todas las suites del backend ni una nueva cobertura global del servidor.

## Cierre de verificación local de P4-04: 09/12/2026

Este es el resultado local más reciente del código preparado para la PR. Los apartados inferiores conservan el historial de comprobaciones parciales y errores corregidos durante el desarrollo.

- Backend completo: `.\mvnw.cmd -f verification-frontend-live.pom.xml clean verify`, **422 pruebas en 51 suites**, cero fallos, cero errores y cero omisiones. JaCoCo generó el informe y pasó su umbral del 70 %: **87,18 % de líneas (2366/2714)**. Incluye los 28 recorridos de interfaz y los 19 de integración cliente–API, además de HTTP, MySQL, seguridad web y unidades.
- Se usó un POM temporal que únicamente cambia `build.directory` a `target/frontend-live-check`, evitando borrar las clases del servidor local activo. Chrome se ejecutó headless con anotaciones temporales en las dos suites de navegador; se restauraron al terminar y el POM se retiró. `BETSPHERE_MATCH_SYNC_ENABLED=false` se pasó solo al proceso de pruebas, para evitar consultas reales del proveedor durante la regresión. El caso de configuración habilitada se comprueba explícitamente con ApplicationContextRunner.
- Frontend del mismo código: `npm.cmd run test:coverage -- --maxWorkers 1`, **194 pruebas en 35 archivos**, **84,10 % de líneas (873/1038)**. `npm.cmd run build` y ESLint de los archivos afectados correctos. `node --test .github/scripts/*.test.mjs`: **17 pruebas correctas**.
- El recorrido real del partido local 128 y el encuentro externo 564771 confirmó el resultado final 5–6 y su frescura después de corregir la recuperación. No se midió una sesión continua de latencia de un partido en juego; esa medición de piloto sigue siendo una limitación de la evidencia manual.

**Full CI del commit publicado se verifica aparte en la PR.** Este resultado local no se presenta como un resultado de GitHub Actions.

## Recuperación de resultados atrasados y calendario compartido: 09/12/2026

- Caso real comunicado: el partido local 128, Atlético de Madrid–Betis del 06/12, estaba SCHEDULED, sin marcador ni última sincronización. Una consulta de solo lectura al proveedor encontró el encuentro externo 564771 FINISHED, 5–6. La selección de las últimas 24 horas lo excluía aunque el interruptor estuviera activado. Tras la corrección se comprobó en la API local FINISHED, 5–6, última sincronización válida y stale=false. No se llamó al endpoint manual de sincronización.
- Se recompiló el backend con `.\mvnw.cmd compile`. La recarga de DevTools dejó de escuchar; se recuperó únicamente el proceso local de BetSphere con sus mismos argumentos y las clases de este checkout. La API volvió a responder por HTTPS en 443 y sus consultas periódicas incluyen el grupo de recuperación. No se modificó el `.env`. La ejecución local recuperada usa el inicializador desactivado; no se reiniciaron MySQL ni MinIO.
- Backend y navegador: `.\mvnw.cmd -f verification-frontend-live.pom.xml test '-Dtest=MatchSyncSchedulerTest,MatchSyncSchedulingConfigTest,ExternalMatchReferenceIntegrationTest,MatchLifecycleApiE2ETest,BetSphereUiE2ETest#competitionAndTeamReuseTheDailyCalendar+openingCompetitionShowsItsScheduledMatch'`: **30 pruebas correctas**, sin errores ni omisiones (10 scheduler, dos configuración, seis persistencia, 10 HTTP/ciclo de vida y dos navegador). El POM temporal solo cambia el directorio de salida y se retira, igual que las anotaciones headless.
- El recorrido automático con MySQL crea un partido de tres días antes, devuelve un final desde Football-Data simulado, llama al scheduler y comprueba el marcador final y autoría Football-Data por HTTP. Un ciclo posterior no vuelve a pedirlo. Las pruebas unitarias verifican reserva para recuperación, aprovechamiento de capacidad libre, cursores independientes, límite por ciclo y reparto con un presupuesto de una petición. La prueba de repositorio comprueba exclusión de pausados y finalizados y el caso del día 6 fuera de la ventana reciente.
- Frontend: `npm.cmd run test:coverage -- --maxWorkers 1`, **194 pruebas en 35 archivos**, todas correctas; **84,10 % de líneas (873/1038)**. La ejecución inicial concurrente con Docker obtuvo un tiempo de espera al montar perfil; no se modificó esa ruta ni su prueba. Compilación de producción y ESLint de los archivos afectados correctos.
- `FixtureSchedule` reutiliza el selector diario en competición y equipo. Sus pruebas comprueban día inicial, navegación, conservación de búsqueda, All dates y refresco del resultado. El navegador verifica ambos tipos de ficha, enlace del partido y vista completa; la competición se revisó en escritorio y a 400 px sin desbordamiento horizontal. Capturas locales en `backend/target/operations-screenshots/competition-calendar-*.png`.

Estos resultados son locales. No se acredita una nueva ejecución completa del backend ni Full CI del commit publicado.

## Verificación local del calendario diario y accesos administrativos: 09/12/2026

- Frontend: `npm.cmd run test:coverage -- --maxWorkers 2`, **192 pruebas correctas en 34 archivos**, **83,91 % de cobertura de líneas (861/1026)**. Pasaron generación de tipos, TypeScript, compilación con `npm.cmd run build` y ESLint de las rutas, componentes, servicios y pruebas modificados. Se adaptaron las dos comprobaciones de paginación de `catalog-loaders.test.ts` al nuevo día actual por defecto; la primera ejecución las señalaba porque aún esperaban una consulta sin fecha.
- `calendar-navigation.test.tsx` comprueba hoy por defecto, envío de fecha y orden estable al servidor, día siguiente, regreso con el navegador, conservación de búsqueda, All dates y filtros de estado, salto a una fecha lejana, rechazo de fechas inexistentes y acceso al menú según el rol. Las pruebas anteriores de búsqueda y carga de más resultados usan explícitamente la vista completa.
- Backend seleccionado: `.\mvnw.cmd -f verification-frontend-live.pom.xml test '-Dtest=MatchServiceTest,MatchApiE2ETest,MatchIntegrationTest,BetSphereUiE2ETest#calendarStartsTodayAndAdminMenuOpensScoreSynchronization+loadMoreAppendsFinalPageOfMatches+searchAndStatusFiltersSurviveLoadingMoreAndCanBeCleared+openingMatchShowsBothTeamsAndHomeOdds'`. Pasaron **13 unitarias, siete de persistencia y cuatro de navegador**. La suite HTTP detectó que una fecha inválida se convertía en 401 durante el despacho de errores. Tras añadir el manejador explícito de parámetros inválidos en `MatchRestController`, se repitió `MatchApiE2ETest` y pasaron sus **cinco casos**. El total seleccionado de 29 casos queda comprobado entre ambas ejecuciones; no se repitió toda la selección tras el ajuste HTTP.
- HTTP y MySQL reales: fecha bisiesta, inclusión de la primera medianoche, exclusión de la siguiente, búsqueda y estado combinados antes de paginar y conservación de la API sin fecha. Los formatos inválidos devuelven 400 con un mensaje de fecha. OpenAPI YAML y el contrato HTML del listado coinciden, comprobados con SnakeYAML.
- Navegador: hoy por defecto, cambio de día, All dates, ausencia de filtros de estado en la vista diaria, paginación y búsqueda del calendario completo, apertura de ficha y acceso directo desde Administration a Scores & synchronization. Se revisaron las capturas `calendar-desktop.png`, `calendar-mobile.png` y `admin-menu-desktop.png` en `backend/target/operations-screenshots/`. El viewport móvil CSS es de 400 px y se comprueba que la página no desborde horizontalmente.

- Se amplió y repitió `BetSphereUiE2ETest#calendarStartsTodayAndAdminMenuOpensScoreSynchronization`: **un caso correcto**, con menú administrativo móvil a 400 px, cierre con Escape, navegación a sincronización e importación y ausencia de desbordamiento. Se revisó además `admin-menu-mobile.png`; `admin-tasks-desktop.png` muestra las tarjetas descriptivas del panel.

La copia temporal del POM solo cambia el directorio de salida a `target/frontend-live-check`; las anotaciones headless de Chrome se retiran al terminar. No se consultó Football-Data ni se cambió la configuración del usuario. Estos resultados son locales: **Full CI y la nueva cobertura completa del backend siguen pendientes.**

## Verificación local del frontend de sincronización: 09/12/2026

- `npm.cmd run test:coverage -- --maxWorkers 2`: **186 pruebas en 33 archivos**, todas correctas; **83,61 % de cobertura de líneas (827/989)**. La primera ejecución sin limitar workers tuvo un tiempo de espera al montar la ruta de perfil; la ejecución completa con dos workers pasó sin modificar esa ruta ni sus pruebas.
- `npm.cmd run build`: generación de tipos, TypeScript y compilación de producción correctas. ESLint pasó en los componentes, hooks, servicios, rutas y pruebas modificados.
- `live-data.test.tsx` y `live-match.test.tsx` comprueban actualización del marcador, parada al finalizar o cancelar, conservación de datos ante errores y recuperación, pausa por visibilidad, ausencia de peticiones solapadas, cancelación al desmontar y descarte de respuestas de la ruta anterior. También comprueban que se conservan búsqueda, filtro y filas expandidas, y que la paginación cambia cuando aparecen más encuentros.
- `match-operations.test.tsx` comprueba la protección de acciones administrativas, pausa antes de editar, reanudación explícita, errores HTTP y todos los resultados de sincronización. `match-sync.test.ts` comprueba los contratos de las peticiones usando el cliente compartido de autenticación y CSRF.

### Navegador, sesión e integración cliente–API

- Comando desde `backend`: `.\mvnw.cmd -f verification-frontend-live.pom.xml test '-Dtest=BetSphereUiE2ETest,BrowserClientApiIntegrationTest'`. La copia temporal solo cambió `build.directory` a `target/frontend-live-check`; Chrome se ejecutó headless con anotaciones temporales, retiradas al terminar. La ejecución comprobó **45 casos: 44 correctos y un error de clic interceptado** en Clear filters. Los tres errores originales de registro y sesión pasaron; se conservan las comprobaciones de registro de menores/adultos, sesión tras recarga, cookie inválida y cierre de sesión. También pasaron los **19 casos de integración cliente–API**.
- Se corrigió Clear filters usando el mismo helper de teclado que coloca el foco y envía Enter al control activo, evitando un segundo desplazamiento de Selenium bajo la cabecera fija. La repetición `.\mvnw.cmd -f verification-frontend-live.pom.xml test '-Dtest=BetSphereUiE2ETest#searchAndStatusFiltersSurviveLoadingMoreAndCanBeCleared+liveScoresRefreshAndAdministratorCanPauseCorrectAndResume'` pasó sus **dos casos**. No se repitió la suite completa después de ese ajuste del test. Los informes de la ejecución de 45 casos se conservan en `backend/target/frontend-live-check/browser-suite-initial/`.
- El nuevo recorrido usa HTTP y MySQL reales con Football-Data simulado: abre la ficha pública, cambia el marcador persistido y espera a verlo sin recargar; inicia sesión como administrador, pausa, corrige, reanuda y conserva la corrección cuando el proveedor omite el partido. El test limpia primero su referencia externa mediante el borrado transaccional del repositorio y después el partido. No consulta al proveedor real ni modifica la base de datos del usuario.
- Se revisaron las capturas del detalle público y los controles administrativos en escritorio y móvil. La repetición fija un **viewport CSS real de 400 px**, comprueba ausencia de desbordamiento horizontal y recorre los controles por teclado. Se mejoró el contraste de los campos bloqueados. Capturas locales en `backend/target/operations-screenshots/synchronization-*.png`.

Se inició además una regresión `clean verify`, interrumpida para corregir la limpieza de la nueva prueba antes de ejecutar el navegador; **no acredita una ejecución completa ni nueva cobertura del backend**. Los resultados completos del backend del 08/12 siguen documentados debajo. **Full CI sobre el commit publicado sigue pendiente.** La automatización del proveedor continúa desactivada por defecto; el refresco del navegador no la activa.

## Verificación local del backend de sincronización: 08/12/2026

`MatchLifecycleApiE2ETest.publicMatchShowsFreshnessAndPreservesScoresThroughProviderFailurePauseAndResume` recorre HTTP y MySQL reales con respuestas controladas de Football-Data: partido manual sin fuente, marcador en directo, caducidad de la última sincronización, error 429 sin pérdida de datos, pausa, corrección manual, reanudación y resultado final. Sus nueve casos de clase pasaron. `MatchSyncControlServiceTest` comprueba además el límite exacto de cinco minutos y que un resultado final confirmado no caduque.

- Backend seleccionado: **170 pruebas correctas**, con `.\mvnw.cmd -f verification-backend-final.pom.xml test '-Dtest=CalendarImportRestControllerTest,MatchSyncServiceTest,MatchSyncWriterTest,MatchSyncControlServiceTest,MatchServiceTest,FootballDataClientTest,FootballDataRequestBudgetTest,MatchSyncSchedulerTest,MatchSyncSchedulingConfigTest,CalendarImportWriterTest,CalendarImportServiceTest'`. La copia temporal del POM solo cambia `build.directory` a `target/backend-final-check` y se retira al terminar.
- Frontend: `npm.cmd run test:coverage`, **161 pruebas en 30 archivos**, **82,83 % de líneas (772/932)**; `npm.cmd run build` correcto. Son comprobaciones de regresión; la interfaz de actualización en directo de #149 sigue pendiente.
- Scripts de CI: `node --test .github/scripts/*.test.mjs`, **17 pruebas correctas**. OpenAPI YAML y el contrato JSON incrustado en HTML coinciden para los campos nuevos de sincronización.
- Proveedor real: una consulta de solo lectura a `/v4/matches?ids=564770` devolvió el encuentro finalizado y su marcador 2–2. No se modificaron datos de la aplicación ni se midió el retraso de un partido en directo.
- Regresión completa: `.\mvnw.cmd -f verification-backend-final.pom.xml clean verify` ejecutó **412 pruebas: 409 correctas y tres errores**, sin omisiones. Pasaron todas las pruebas de API, persistencia, contrato web y unidades, además de las 19 de integración cliente–API. En `BetSphereUiE2ETest` fallaron `registrationFormRejectsMinorAndAcceptsAdult` (clic interceptado), `reloadRestoresSessionAndInvalidCookieRedirectsToLogin` y `logoutFromHeaderPreventsAccessToProfile` (tiempos de espera). Se usó Chrome headless mediante anotaciones temporales, retiradas al terminar. No se acredita una regresión completa verde ni se atribuyen estos errores al entorno sin investigarlos.
- Cobertura de esa ejecución: **87,05 % de líneas del backend (2340/2688)**. Como Surefire detuvo `verify`, se ejecutó después `.\mvnw.cmd -f verification-backend-final.pom.xml jacoco:report jacoco:check@check-coverage-threshold` sobre sus datos de cobertura; el umbral del 70 % pasó. Esta comprobación separada no convierte el `clean verify` fallido en correcto.

Estas comprobaciones son locales. **Full CI sobre el commit publicado sigue pendiente.** La sincronización automática continúa desactivada por defecto; se habilita expresamente con `BETSPHERE_MATCH_SYNC_ENABLED=true`.

## Estructura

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

## Consulta de marcadores por IDs (P4-04, primer bloque)

`FootballDataClientTest` cubre `fetchMatches(ids)` con HTTP simulado: consulta agrupada con IDs únicos, respuesta desordenada de distintas competiciones y temporadas, traducción de estados y marcadores, resultados vacíos o parciales, IDs no solicitados o repetidos, datos inválidos y errores HTTP o de conexión. Los marcadores desconocidos permanecen nulos. Esta capa solo consulta y traduce; todavía no actualiza partidos ni programa consultas periódicas.

Verificación local del 08/12/2026, desde `backend`: `.\mvnw.cmd test '-Dtest=FootballDataClientTest'`. Resultado: **57 pruebas correctas**, sin errores, fallos ni omisiones, incluyendo la regresión del cliente de calendario. Se compiló con el JDK 23 local y destino Java 21. No se consultó al proveedor real ni se ejecutaron Full CI o la comprobación completa de cobertura.

## Guardado de la sincronización manual (P4-04, segundo bloque)

`MatchSyncServiceTest` comprueba la resolución del ID externo, el orden consulta/guardado, la respuesta vacía, errores del proveedor y rechazo de solicitudes inválidas sin HTTP. `MatchSyncWriterTest` utiliza el `MatchService` real con repositorios simulados para comprobar el avance a directo y final, el resultado final sin haber observado el directo, idempotencia, conservación de cuotas y fecha, protección ante marcadores incompletos, estados no soportados, regresiones y conflictos de identidad.

Comando local del 08/12/2026, desde `backend`: `.\mvnw.cmd test '-Dtest=MatchSyncServiceTest,MatchSyncWriterTest,MatchServiceTest,FootballDataClientTest'`. Resultado: **85 pruebas correctas**, sin fallos, errores ni omisiones (15 de sincronización, 13 del dominio y 57 del cliente HTTP).

Se añadió `CalendarImportIntegrationTest#synchronizedResultPersistsOnTheImportedMatchAndRepeatedDataDoesNotChangeItsAuthor` para verificar el guardado real, la identidad y la repetición sin alterar la autoría tras recargar desde MySQL. Comando: `.\mvnw.cmd test '-Dtest=CalendarImportIntegrationTest#synchronizedResultPersistsOnTheImportedMatchAndRepeatedDataDoesNotChangeItsAuthor'`. Compiló, pero la prueba quedó **bloqueada al inicializar Testcontainers**, que no encontró un entorno Docker válido, también al reintentar fuera del sandbox. La persistencia real, Full CI y la cobertura completa siguen pendientes. No se hicieron llamadas al proveedor real ni cambios en la base de datos de la aplicación.

## Coordinación de la consulta agrupada (P4-04, tercer bloque)

`MatchSyncServiceTest` añade siete pruebas: una petición para varios partidos con respuesta desordenada e IDs locales repetidos, respuesta parcial, continuación ante conflictos o errores de escritura, validación completa antes del guardado, fallo HTTP sin escrituras y selección inválida o vacía. Las escrituras se simulan: estas pruebas verifican la coordinación, pero no demuestran rollback ni aislamiento real entre transacciones MySQL.

Comando local del 08/12/2026, desde `backend`: `.\mvnw.cmd test '-Dtest=MatchSyncServiceTest,MatchSyncWriterTest,MatchServiceTest,FootballDataClientTest'`. Resultado: **92 pruebas correctas**, sin fallos, errores ni omisiones. La verificación con MySQL permanece pendiente por el bloqueo de Testcontainers descrito arriba; no se ha repetido en este bloque. Full CI y cobertura completa pendientes.

## Endpoint de sincronización manual (P4-04, cuarto bloque)

`CalendarImportRestControllerTest` incluye `MatchSyncRestController` con el filtro de seguridad real y el servicio simulado. Verifica rechazo de anónimo y usuario ordinario, CSRF obligatorio para el administrador, autor obtenido del principal aunque el JSON incluya datos falsificados, informe por partido mediante DTO, selección ausente, JSON mal formado, lista vacía, errores de dominio y traducción de fallos HTTP del proveedor. No consulta la API externa ni requiere MySQL.

Comando local del 08/12/2026 desde `backend`: `.\mvnw.cmd test '-Dtest=CalendarImportRestControllerTest,MatchSyncServiceTest,MatchSyncWriterTest,MatchServiceTest,FootballDataClientTest'`. Resultado: **118 pruebas correctas**, sin fallos, errores ni omisiones (26 de controladores de importación/sincronización y 92 de cliente y servicios). Full CI, cobertura completa, persistencia real y ejecución manual contra el proveedor siguen pendientes.

Tras renombrar el manejador compartido a `ImportExceptionHandler`, se repitió `CalendarImportRestControllerTest`: **26 pruebas correctas**, sin fallos, errores ni omisiones. `clean` no pudo borrar `target/classes` por un bloqueo local; se usó `.\mvnw.cmd -f verification-import-handler.pom.xml test '-Dtest=CalendarImportRestControllerTest'` con una copia temporal del POM que solo cambió `build.directory` a `target/import-handler-check`. Así se recompiló sin reutilizar la clase anterior. El POM temporal se retiró al terminar.

## Pausa y reanudación por partido (P4-04, quinto bloque)

`MatchSyncControlServiceTest` comprueba lectura, bloqueo del partido antes de cambiar la pausa, repetición sin escritura y rechazo de IDs o vínculos inexistentes. Las suites de sincronización verifican que un partido pausado no consulta al proveedor, que una selección mixta consulta solo los habilitados, que el writer respeta una pausa confirmada durante el HTTP y que solo la reanudación explícita permite aplicar el siguiente resultado. Una regresión comprueba el valor escalar actual de la pausa aunque la entidad de referencia cargada previamente siga mostrando `false`. Las pruebas web cubren GET/PUT, permisos, CSRF y exigencia de `paused` explícito.

Comando local del 08/12/2026 desde `backend`: `.\mvnw.cmd -f verification-sync-pause.pom.xml test '-Dtest=CalendarImportRestControllerTest,MatchSyncServiceTest,MatchSyncWriterTest,MatchSyncControlServiceTest,MatchServiceTest,FootballDataClientTest'`. Resultado final: **129 pruebas correctas**, sin fallos, errores ni omisiones. Se usó un POM temporal que solo cambió `build.directory` a `target/sync-pause-check` para evitar el bloqueo de la salida habitual; se retiró al terminar.

Se añadió `CalendarImportIntegrationTest#persistedPauseProtectsManualScoreAfterReloadAndExplicitResumeEnablesUpdates` para comprobar la pausa persistida, recarga, corrección manual y reanudación con MySQL. Se intentó con el mismo POM temporal y `-Dtest=CalendarImportIntegrationTest#persistedPauseProtectsManualScoreAfterReloadAndExplicitResumeEnablesUpdates`: compiló, pero Testcontainers no pudo inicializarse por `AccessDeniedException` en `docker_engine`. La persistencia y actualización del esquema reales, la concurrencia con MySQL, Full CI y cobertura completa siguen pendientes. No se modificaron los datos de la aplicación ni se consultó al proveedor real.

## Fecha de la última sincronización válida (P4-04, sexto bloque)

`MatchSyncWriterTest` utiliza un reloj fijo para verificar que `UPDATED` y `UNCHANGED` refrescan `lastSuccessfulSyncAt`, sin cambiar la autoría o fecha del marcador si los datos son idénticos. Las respuestas incompletas, estados no soportados y pausas conservan el instante anterior. `MatchSyncControlServiceTest` comprueba el valor nulo inicial y que pausar/reanudar no alteran una fecha existente; la suite web verifica su serialización UTC en el DTO de control.

Comando local del 08/12/2026 desde `backend`: `.\mvnw.cmd -f verification-sync-freshness.pom.xml test '-Dtest=CalendarImportRestControllerTest,MatchSyncServiceTest,MatchSyncWriterTest,MatchSyncControlServiceTest,MatchServiceTest,FootballDataClientTest'`. Resultado: **133 pruebas correctas**, sin fallos, errores ni omisiones. El POM temporal solo cambió `build.directory` a `target/sync-freshness-check` y se retiró al terminar.

La prueba de persistencia `CalendarImportIntegrationTest#synchronizedResultPersistsOnTheImportedMatchAndRepeatedDataDoesNotChangeItsAuthor` incluye ahora la recarga de la fecha desde MySQL. Compiló con la suite, pero no se volvió a ejecutar por el bloqueo de acceso a Docker ya observado. Persistencia, evolución del esquema, Full CI y cobertura completa pendientes. No se consultó al proveedor real ni se modificaron datos de la aplicación.

## Sincronización periódica y presupuesto de peticiones (P4-04)

`MatchSyncSchedulerTest` verifica selección de la ventana en `Europe/Madrid`, división en grupos, límite por ciclo, cursor y vuelta al principio, ausencia de HTTP sin candidatos, espera tras 429, recuperación de errores y exclusión de ciclos solapados. `MatchSyncSchedulingConfigTest` comprueba la activación explícita y el registro real de la tarea de Spring. `FootballDataRequestBudgetTest` comprueba la ventana móvil y el bloqueo tras una respuesta de cuota; `FootballDataClientTest` verifica que calendario y marcadores comparten el presupuesto y que se rechazan nuevas peticiones antes de hacer HTTP.

`MatchSyncWriterTest#scheduledCyclesApplyLiveGoalsAndStopQueryingOnceTheMatchIsFinished` recorre scheduler, servicio y writer reales con proveedor y repositorios simulados: `PLAYING 1–0`, `PLAYING 2–0`, `FINISHED 2–1` y ningún nuevo HTTP después del cierre. Se comprueba también la atribución `Football-Data` con ID de administrador nulo, manteniendo las reglas de marcador y la pausa.

Comando local del 08/12/2026 desde `backend`: `.\mvnw.cmd -f verification-sync-scheduler.pom.xml test '-Dtest=CalendarImportRestControllerTest,MatchSyncServiceTest,MatchSyncWriterTest,MatchSyncControlServiceTest,MatchServiceTest,FootballDataClientTest,FootballDataRequestBudgetTest,MatchSyncSchedulerTest,MatchSyncSchedulingConfigTest,CalendarImportWriterTest,CalendarImportServiceTest'`. Resultado: **169 pruebas correctas**, sin fallos, errores ni omisiones.

Docker resultó accesible fuera del sandbox. Se ejecutó `.\mvnw.cmd -f verification-sync-scheduler.pom.xml test '-Dtest=ExternalMatchReferenceIntegrationTest,CalendarImportIntegrationTest'` con MySQL 8.0.46 aislado de Testcontainers: **10 pruebas correctas**, sin fallos, errores ni omisiones. Incluyen la selección JPQL con exclusión de pausados/finalizados/fuera de ventana y cursor, así como las regresiones de persistencia del marcador, fecha válida y pausa/reanudación que habían quedado bloqueadas en los pasos anteriores. Esta ejecución supera el bloqueo de acceso local descrito arriba; no acredita pruebas concurrentes entre procesos ni una migración sobre una base de producción existente.

El POM temporal solo cambió `build.directory` a `target/sync-scheduler-check` y se retiró al terminar. Ambos Compose pasaron `docker compose -f ARCHIVO config --quiet` (avisos por variables de despliegue no definidas en ese comando). No se reconstruyeron servicios ni se activó la tarea contra datos del usuario. No se hicieron llamadas al proveedor real. Full CI y cobertura completa siguen pendientes; la frecuencia y retraso del proveedor requieren una comprobación con un partido real.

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

El servicio, los endpoints administrativos y la pantalla Calendar imports coordinan la importación. Desde `backend`, las pruebas unitarias se ejecutan sin Docker:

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

### Verificación local de Calendar imports: 06/12/2026

- `admin-imports.test.tsx` y `calendar-import-service.test.ts`: 22 pruebas nuevas de acceso, configuración, elección de temporada, ausencia de consultas externas automáticas, agrupación y confirmación de equipos, errores, controles ocupados y limpieza del informe al cambiar de competición.
- Vitest completo: **151 pruebas en 30 archivos**, todas correctas; **82,12 % de cobertura de líneas**. Comando desde `frontend`: `node node_modules/vitest/vitest.mjs run --coverage --configLoader native --pool threads`, con `NODE_OPTIONS=--experimental-strip-types` para cargar la configuración TypeScript sin el proceso auxiliar bloqueado por el entorno.
- Generación de tipos de React Router, `tsc -b` y compilación de producción correctas. `npm.cmd run build` encontró `spawn EPERM` al resolver dependencias de la configuración de Vite en Windows. Se ejecutaron los mismos pasos con una configuración temporal `.mjs` que conservaba los plugins y el proxy de `vite.config.ts`, cargándolos mediante imports dinámicos; se retiró al terminar. No se modificaron las dependencias ni la configuración de producción.
- ESLint sin incidencias en los seis archivos nuevos de TypeScript y pruebas.
- `CalendarImportRestControllerTest`: **13 pruebas correctas**, incluida la nueva comprobación de navegación directa a `/admin/imports` sin cabecera bearer. La API sigue cubierta por las comprobaciones de roles y CSRF de esta suite. Comando desde `backend`: `.\mvnw.cmd -f verification-import-page.pom.xml test '-Dtest=CalendarImportRestControllerTest'`. La copia temporal solo cambió `build.directory` y se retiró al terminar; se recompilaron las 103 clases principales y las 47 de prueba.
- Revisión manual en Chrome de la SPA compilada, a ancho de escritorio y con viewport móvil de **400 px**: estado inicial, configuración, importación, informe con pendientes, confirmación por teclado con foco visible, repetición y error recuperable del proveedor. Se usó una API local de respuestas sintéticas; no se consumió la API externa ni se validó persistencia real. La interfaz nueva no añade animaciones y respeta las reglas existentes de movimiento reducido.

La importación completa contra el backend con MySQL, la cobertura de Maven y **Full CI sobre el commit de la PR** siguen pendientes; la revisión de navegador con respuestas sintéticas no sustituye esas comprobaciones.

#### Correcciones tras la prueba manual: 06/12/2026

- La API local devolvió La Liga con 308 partidos guardados, todos con IDs de ambos participantes. Madrid y Barcelona solo tenían sus partidos de ejemplo; el listado de la ficha de equipo aún no existía. Se añadió el calendario por IDs de participante, acceso permanente a las competiciones guardadas y Retry pending matches. El informe distingue los vínculos confirmados de los pendientes de la última ejecución; un nuevo resultado reinicia el estado de revisión. La temporada del reintento se toma del informe, aunque se cambie el año del formulario.
- Vitest completo: **155 pruebas en 30 archivos**, todas correctas; **82,39 % de cobertura de líneas (749/909)**. Se ejecutó el comando de cobertura anterior con `--maxWorkers 2`. La prueba con dos equipos pendientes del mismo partido comprueba que confirmar uno no oculta ni bloquea el otro y que el reintento puede completar el informe. También se comprueba la consulta de calendarios sin importación y la selección de partidos por ID aunque cambie el nombre del equipo.
- Pasaron TypeScript, la compilación de producción con la configuración temporal equivalente y ESLint de las rutas y componentes modificados. Los controles nuevos reutilizan el diseño adaptable de la revisión inicial; su nueva revisión visual se interrumpió al detectarse actividad del usuario en el navegador.
- Backend: **44 pruebas distintas correctas** entre `ImageReadControllerTest` (7), `CalendarImportWriterTest` (13), `CalendarImportRestControllerTest` (13) y `ExternalTeamServiceTest` (11). La primera ejecución completó 43; tras añadir la regresión de ambos participantes se repitió `CalendarImportWriterTest` y pasaron sus 13 casos. Se usó `verification-import-fixes.pom.xml` con salida en un directorio temporal y se retiró al terminar. No se realizó una nueva importación del proveedor sobre los datos del usuario.
- Imágenes: se reprodujo el fallo real en las URLs del catálogo. Docker Desktop confirmó el volumen `docker_minio_dev_data` y los puertos 9000/9001 sin publicar. El usuario recreó únicamente MinIO con Compose, conservando el volumen. Después, `/minio/health/live` devolvió **200** y las tres imágenes de deportes comprobadas devolvieron **200 image/png**. El controlador ahora devuelve directamente **404** para imágenes inexistentes y **503** para fallos de almacenamiento, evitando que un despacho de error enmascare el fallo como 401 y sin devolver detalles internos de S3.
- Configuración: una comprobación con el cargador real `ConfigDataEnvironmentPostProcessor` confirmó que `football-data.api-token` se resuelve desde `FOOTBALL_DATA_TOKEN` al iniciar desde la raíz y desde `backend`, sin mostrar la credencial. Se validó la sintaxis de ambos Compose con `config --quiet`. El acceso de esta sesión a la API de Docker sigue denegado; no se acreditan nuevas pruebas de persistencia ni Full CI.

## Ejecución

### Regresión de borrado de referencias cargadas: 06/12/2026

El fallo de CI comunicado en `ExternalReferenceDeletionIntegrationTest.deletingAnImportedMatchPreservesItsTeamsCompetitionAndTheirReferences` expone una referencia de partido que permanece gestionada después de un borrado JPQL masivo. `ExternalMatchReferenceRepository.deleteByMatchId` pasa a ser un borrado derivado: Hibernate elimina también la entidad gestionada antes de borrar el partido. El test cubre dos variantes, con datos recién creados y con datos recargados desde MySQL; ambas mantienen la referencia cargada al iniciar el borrado y comprueban que deja de estar gestionada, además de conservar equipos, competición y sus referencias. No se añade cascada ni se vacía el contexto para ocultar el caso original.

Comando local desde `backend`: `.\mvnw.cmd -f verification-reference-delete.pom.xml test '-Dtest=ExternalReferenceDeletionServiceTest,CompetitionMappingResetServiceTest,MatchServiceTest,ExternalReferenceDeletionIntegrationTest'`. La copia temporal solo cambió `build.directory` y se retiró al terminar. Compilaron las 107 clases principales y las 49 de prueba. Pasaron **34 pruebas unitarias** (10 de borrado de referencias, 11 de limpieza del vínculo y 13 de partidos). La ejecución conjunta terminó en **BUILD FAILURE** porque los 11 casos de integración no pudieron inicializar Testcontainers por `AccessDeniedException` en `docker_engine`. No se acredita todavía el resultado de esta regresión con MySQL ni Full CI del commit corregido. No se modificaron datos de la aplicación en ejecución.

### Corrección de asociaciones de importación: 06/12/2026

- `CompetitionMappingResetServiceTest`: 11 casos correctos de vista previa sin escrituras, limpieza selectiva, conservación de partidos manuales, selección expresa de inscripciones, rechazo de equipos protegidos y confirmaciones desactualizadas por cambios en partidos, vínculos o inscripciones.
- Backend seleccionado: **67 pruebas correctas**, sin errores, entre esa suite, `CompetitionImportServiceTest`, `CompetitionServiceTest`, `CalendarImportRestControllerTest`, `CalendarImportWriterTest`, `ExternalTeamServiceTest` e `ImageReadControllerTest`. El controlador incluye las comprobaciones de permisos, CSRF, contrato JSON y conflicto al confirmar una vista previa antigua. Comando: `.\mvnw.cmd -f verification-mapping-reset.pom.xml test '-Dtest=CompetitionMappingResetServiceTest,CompetitionImportServiceTest,CalendarImportRestControllerTest,CalendarImportWriterTest,ExternalTeamServiceTest,ImageReadControllerTest,CompetitionServiceTest'`. La copia temporal solo cambió el directorio de salida y se retiró al terminar; compiló 107 clases principales y 49 de prueba.
- Vitest completo: **161 pruebas en 30 archivos**, todas correctas; **82,83 % de cobertura de líneas (772/932)**. Comando desde `frontend`: `node node_modules/vitest/vitest.mjs run --coverage --configLoader native --pool threads --maxWorkers 2`, con `NODE_OPTIONS=--experimental-strip-types`. Las 31 pruebas de las dos suites de importación verifican también vista previa, cancelar sin limpiar, selección inicialmente vacía, confirmación, errores recuperables, ausencia de peticiones al proveedor y descarte del informe anterior tras desconectar.
- Generación de tipos, `tsc -b`, compilación de producción y ESLint de los archivos TypeScript nuevos o modificados correctos. La compilación utilizó la configuración temporal equivalente descrita arriba, retirada al terminar.
- `ExternalReferenceDeletionIntegrationTest` incorpora tres regresiones de limpieza con MySQL: conservación de partidos manuales y recursos compartidos, rechazo de una vista previa antigua y rollback completo. Se intentó ejecutar `.\mvnw.cmd -f verification-mapping-reset.pom.xml test '-Dtest=ExternalReferenceDeletionIntegrationTest'`; sus diez casos quedaron con error de inicialización porque Testcontainers recibió `AccessDeniedException` al acceder a `docker_engine`. No se acredita validación real de estas transacciones ni cobertura completa del backend.
- La revisión visual del nuevo panel en escritorio y móvil quedó bloqueada: el navegador de esta sesión devolvió `No ChatGPT browser route is available`. Permanecen sin verificar visualmente el ajuste, contraste y foco del panel de corrección, aunque sus controles y estados están cubiertos por Vitest. No se ejecutó ninguna limpieza contra los datos del usuario. **Full CI sobre el commit de la PR sigue pendiente.**
- Validación manual comunicada por el usuario el 06/12/2026: importación desde la aplicación, resolución de equipos pendientes y corrección de vínculos con Correct connection comprobadas. Esta confirmación cubre el recorrido funcional; no sustituye las pruebas de integración automatizadas ni Full CI del commit publicado.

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

Full CI ejecuta `xvfb-run mvn clean verify` en Linux y ejecuta Vitest y la compilación del frontend. La fase `verify` genera el informe de JaCoCo y exige al menos un 70 % de cobertura de líneas en el backend. Vitest exige el mismo mínimo en el cliente. Ejecutar únicamente `mvn test` no alcanza la comprobación de JaCoCo. La ejecución limpia evita reutilizar datos de cobertura de pruebas anteriores.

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

