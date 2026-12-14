# Funcionalidades detalladas

La siguiente lista actualiza las funcionalidades previstas según el comportamiento implementado en la aplicación. **Implementada** indica que la funcionalidad está disponible; **Parcial** indica que solo se ha desarrollado una parte, descrita en la tabla; **Pendiente** indica que todavía no está disponible.

Las funcionalidades disponibles desde la interfaz se presentan con sus capturas en [Funcionalidades de la versión 0.1](functionalities.md). La [especificación inicial](initial-functionalities.md) recoge el alcance definido al comenzar el proyecto.

## Funcionalidad básica

| Rol | Funcionalidad | Estado | Descripción actual |
| :--- | :--- | :--- | :--- |
| Anónimo | Navegación por deportes, competiciones y partidos. | Implementada | Se puede explorar el catálogo, acceder a las competiciones de un deporte y consultar sus equipos y partidos. Las competiciones de un deporte pueden filtrarse por país cuando hay varios disponibles. |
| Anónimo | Consulta estática de cuotas. | Implementada | Los listados y las fichas de partido muestran las cuotas de referencia 1X2 almacenadas: victoria local, empate y victoria visitante. No se actualizan en directo. |
| Anónimo | Simulación de apuesta sin ejecución. | Pendiente | Las cuotas de la ficha están deshabilitadas. No hay selección de pronóstico, introducción de importe ni cálculo de una apuesta simulada. |
| Anónimo | Búsqueda y filtrado de partidos. | Implementada | El listado general abre en hoy y permite navegar por días o saltar a una fecha. All dates muestra el calendario completo con los filtros All, Upcoming y Finished. La API aplica equipo, fecha y estado antes de devolver cada página de diez. Las fichas de competición y equipo reutilizan el mismo selector diario, abren en hoy y permiten All dates; filtran su calendario completo antes de mostrarlo de diez en diez. Los equipos aparecen juntos. |
| Anónimo | Consulta de equipos y comparación de estadísticas. | Implementada | La ficha de equipo permite seleccionar competición y temporada para consultar sus estadísticas de fútbol guardadas. La ficha de partido compara ambos equipos en la competición y temporada del encuentro. Los totales se actualizan al finalizar, corregir o eliminar resultados; la cobertura depende de los partidos disponibles en BetSphere. Una muestra vacía o un deporte sin métricas compatibles se muestra como no disponible, distinguiéndolo de cero goles medidos. |
| Usuario registrado | Registro de cuenta, comprobación de edad e inicio de sesión. | Implementada | El registro solicita usuario, correo, contraseña y fecha de nacimiento y rechaza fechas correspondientes a menores de 18 años. La edad se comprueba sobre la fecha declarada, sin verificación documental. Se inicia sesión con correo y contraseña y se puede cerrar la sesión desde el menú de cuenta. |
| Usuario registrado | Gestión del perfil. | Parcial | La pantalla permite consultar usuario, correo, fecha de nacimiento y saldo virtual y cambiar el avatar. La actualización de usuario, contraseña y fecha de nacimiento y la eliminación de la cuenta están disponibles en la API para el propietario o un administrador, pero no tienen formularios en la interfaz. |
| Usuario registrado | Consulta de deportes, competiciones y partidos. | Implementada | El usuario autenticado conserva el acceso a todas las consultas del catálogo público. |
| Usuario registrado | Realización de apuestas simples. | Pendiente | La herramienta de apuestas de la ficha de partido muestra un aviso de disponibilidad futura. No permite registrar ni liquidar apuestas. |
| Usuario administrador | Acceso al panel de administración. | Implementada | El panel requiere sesión y rol de administrador. Las operaciones de escritura del catálogo están restringidas también en la API. |
| Usuario administrador | Recuperación de estadísticas de resultados guardados. | Implementada | Statistics backfill permite elegir una competición de fútbol y una temporada ya guardada. Procesa lotes locales sin consultar al proveedor ni volver a importar el calendario. Repetirlo no duplica resultados; permite reintentar desde el último lote completado. Los partidos sin temporada quedan excluidos y no se les asigna un año automáticamente. |
| Usuario administrador | Listado de usuarios registrados. | Implementada | La pestaña de usuarios muestra nombre, correo y roles, con búsqueda entre registros cargados y carga de más resultados. Es una vista de consulta. |
| Usuario administrador | Creación y edición de deportes, competiciones y partidos. | Implementada | El panel permite crear y editar deportes y competiciones. En los partidos se seleccionan competición, equipos, fecha, cuotas y estado. Los equipos deben ser distintos y pertenecer a la competición. |
| Usuario administrador | Gestión de equipos e imágenes del catálogo. | Implementada | Se pueden crear equipos vinculados a una competición, editarlos y subir o sustituir imágenes de deportes, competiciones y equipos. La API también permite vincular equipos existentes a una competición y desvincularlos, operaciones sin controles específicos en el panel. |

## Funcionalidad adicional

El monedero virtual de P4-06 incorpora importes exactos, movimientos privados
paginados en el historial del usuario y operaciones internas de abono, cargo y reversión.
El perfil y el historial consultan el saldo actual; los movimientos muestran fecha,
referencia, tipo e importe firmado y permiten reintentar si falla la carga. La carga
de créditos de prueba requiere administrador y activación expresa. Esta base se
describe en la [guía del monedero](wallet.md); las apuestas, el historial de
resultados y los pagos de Stripe siguen pendientes de sus respectivas issues.

| Rol | Funcionalidad | Estado | Descripción actual |
| :--- | :--- | :--- | :--- |
| Usuario registrado | Chat en directo de los partidos. | Pendiente | La herramienta de chat muestra un aviso de disponibilidad futura. No se pueden enviar ni consultar mensajes. |
| Usuario registrado | Apuestas combinadas. | Pendiente | No hay cupón de selecciones múltiples ni ejecución de apuestas combinadas. |
| Usuario registrado | Ingresos y retiradas de saldo virtual mediante pasarelas de pago. | Pendiente | El saldo se muestra en el perfil y el historial, pero no hay operaciones de ingreso ni retirada. Las nuevas cuentas se crean con saldo cero. |
| Usuario registrado | Historial de pérdidas y ganancias. | Pendiente | El apartado de actividad de apuestas está vacío. No se muestran apuestas realizadas, movimientos financieros ni gráficos de pérdidas y ganancias. |
| Usuario registrado | Consulta de partidos visitados recientemente. | Implementada | El historial muestra hasta cinco partidos visitados con la sesión iniciada y permite volver a sus fichas. Se guardan por usuario en ese navegador, sin sincronización entre dispositivos. |
| Usuario administrador | Moderación del chat en directo. | Pendiente | No hay chat operativo ni controles para eliminar mensajes. |
| Usuario administrador | Bloqueo, desbloqueo y baneo de usuarios. | Pendiente | El panel solo permite consultar usuarios; no implementa estos controles de moderación. |
| Usuario administrador | Inicio/cierre de eventos y actualización de marcadores. | Implementada | El administrador dispone de Match operations, con búsqueda y filtro de partidos y una ficha para iniciar, aplazar, cancelar o finalizar eventos y actualizar marcadores. Fútbol y baloncesto usan totales; tenis usa sets y formato al mejor de tres o cinco. La ficha pública y el calendario muestran el marcador guardado. Se identifica al último administrador que modificó el partido y la fecha del cambio, sin almacenar un historial. La versión 0.2 incorpora sincronización opcional con Football-Data y refresco periódico del marcador público. Los partidos importados disponen de controles para sincronizar, pausar y reanudar; la edición manual requiere pausar primero. |

### Importación de calendarios en desarrollo para la versión 0.2

El administrador dispone de **Calendar imports** desde el panel. Selecciona una competición local de fútbol, configura su código de Football-data.org e importa una temporada indicando el año inicial. El informe muestra partidos creados, actualizados, sin cambios y pendientes. Para equipos que requieren revisión, permite elegir expresamente entre coincidencias sugeridas y otros equipos existentes, confirmar el vínculo y procesar los encuentros con Retry pending matches. El calendario local se puede consultar desde el panel y la pantalla de importación aunque haya pendientes; las fichas de equipo muestran sus encuentros guardados. Cambiar la selección o guardar un vínculo no consulta al proveedor. Los partidos nuevos se crean sin cuotas. El backend puede sincronizar después sus marcadores y estados al habilitar la función descrita a continuación.

**Correct connection** permite corregir un código equivocado: presenta una vista previa, exige escribir el código actual y elimina los partidos importados de esa competición en todas las temporadas y su vínculo con el proveedor. Los partidos manuales, la competición y los equipos del catálogo se conservan. Se pueden seleccionar expresamente inscripciones de equipos para quitarlas solo de esa competición, siempre que no sean necesarias para partidos conservados. Tras la limpieza se configura el código correcto. Si los datos cambian desde la vista previa, se exige actualizarla antes de borrar. Estas operaciones no consultan al proveedor.

### Sincronización de marcadores en desarrollo para la versión 0.2

El backend permite consultar Football-Data periódicamente para actualizar marcadores y estados de partidos importados. Agrupa las consultas, respeta un presupuesto compartido con el calendario y conserva los datos anteriores ante errores. Recupera también los partidos antiguos que siguen pendientes, reservándoles capacidad sin desplazar las consultas del directo. Excluye los partidos finalizados, cancelados y pausados. El administrador puede sincronizar una selección y pausar o reanudar un partido mediante la API, protegiendo las correcciones manuales.

La ficha pública de la API incluye el proveedor, la fecha de la última sincronización válida y los indicadores de pausa y datos desactualizados. La automatización se habilita expresamente en la configuración del servidor; no se activa con solo visitar una ficha. El frontend consulta la API propia cada 30 segundos mientras la pestaña está visible y hay partidos abiertos. Refresca la ficha, el listado general, los calendarios de competición y equipo y los encuentros de la portada; conserva los últimos datos ante errores y deja de sondear los resultados cerrados. La ficha muestra fuente, última sincronización, pausa y datos desactualizados. Match operations ofrece Synchronize now, Pause synchronization y Resume synchronization. La gestión conserva el refresco manual para no sustituir borradores. La sincronización no implementa ni liquida apuestas.

### Gestión manual de partidos en desarrollo para la versión 0.2

Administration → Scores & synchronization abre directamente la gestión de marcadores y sincronización; también tiene una tarjeta descriptiva en Admin Panel y acceso desde la ficha pública para administradores. Catalog & users agrupa la gestión de registros y Calendar imports la importación de temporadas. La ficha de gestión permite actualizar el marcador y el estado por separado y muestra el último administrador y la fecha de modificación. La edición del marcador está limitada a partidos en directo o finalizados.

![Gestión de un partido de fútbol y datos de última modificación en escritorio](images/v0.2/match-operations-desktop.png)

![Estado y última modificación de un partido de tenis en móvil](images/v0.2/match-operations-mobile.png)

## Funcionalidad avanzada

| Rol | Funcionalidad | Estado | Descripción actual |
| :--- | :--- | :--- | :--- |
| Anónimo | Métricas deportivas obtenidas de APIs externas. | Pendiente | Las estadísticas disponibles se consultan desde la base de datos mediante la API propia. No incluyen ingesta desde proveedores deportivos externos. |
| Usuario registrado | Resúmenes analíticos y previas mediante IA generativa. | Pendiente | La herramienta de análisis de la ficha de partido muestra un aviso de disponibilidad futura. No genera resúmenes ni previas. |
| Usuario registrado | Estadísticas avanzadas para asistencia en pronósticos mediante servicios externos. | Pendiente | Se consultan y comparan estadísticas básicas almacenadas, sin servicios externos ni asistencia en pronósticos. |
| Usuario registrado | Procesamiento de saldo mediante Stripe. | Pendiente | No existe integración operativa de pago con Stripe. |
| Usuario administrador | Acceso a las funciones avanzadas de usuario registrado. | Pendiente | Los módulos de IA, estadísticas externas y operaciones financieras tampoco están disponibles para el administrador. |
| Usuario administrador | Gestión avanzada del catálogo: borrado en cascada, ajustes globales de cuotas y analíticas. | Parcial | Se pueden editar las cuotas de cada partido y eliminar registros individualmente. Se impide borrar deportes con competiciones, competiciones con equipos o partidos y equipos que participan en partidos. Al borrar un equipo sin partidos se eliminan sus asociaciones con competiciones. Borrar un partido conserva sus equipos y su competición. Los borrados permitidos eliminan las referencias externas del recurso dentro de la misma transacción. No hay borrado en cascada del catálogo, ajustes globales de cuotas ni analíticas del panel. |
