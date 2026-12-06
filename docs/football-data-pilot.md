# Proveedor de datos de fútbol para la fase 4

## Decisión

BetSphere usará **Football-Data.org Free** para el calendario y los resultados del piloto de fútbol, con un presupuesto de **0 €**. El piloto empieza por La Liga. La cuenta gratuita incluye Premier League y Bundesliga, que se habilitarán cuando se compruebe su cobertura con la misma cuenta. El plan anuncia marcadores con retraso y un límite de diez peticiones por minuto. [P4-01](https://github.com/codeurjc-students/2026-BetSphere/issues/146) · [Plan gratuito](https://www.football-data.org/pricing) · [Cobertura](https://www.football-data.org/coverage)

## Evidencia del estudio

| Prueba | Resultado observado |
| --- | --- |
| Football-Data.org, `GET /v4/competitions/PD/matches?dateFrom=2026-12-03&dateTo=2026-12-10` | Devolvió 11 partidos de la temporada 2026/27. El Alavés–Espanyol ya figuraba como `TIMED` con hora e identificadores de partido y equipos. |
| Football-Data.org, `GET /v4/matches/564770` | Devolvió el mismo encuentro, programado para el 4 de diciembre de 2026 a las 21:00 en `Europe/Madrid`. Los identificadores de Alavés y Espanyol eran `263` y `80`. La respuesta indicaba que las cuotas requieren otro paquete. |
| Football-Data.org, `GET /v4/competitions/PD/matches?status=FINISHED&dateFrom=2026-11-27&dateTo=2026-12-03` | Devolvió 12 partidos con estado `FINISHED` y marcador final completo. La muestra contiene victorias de local, victorias de visitante y empates. |
| API-Football, `GET /fixtures?league=140&season=2026` | El plan gratuito rechazó la temporada 2026/27. La consulta de control con `season=2024` devolvió partidos y confirmó que la clave, el endpoint y el identificador de liga funcionaban. |
| API-Football, `GET /fixtures?live=all` | Devolvió 14 partidos en curso, entre ellos encuentros de la temporada 2026. La muestra no incluyó partidos de La Liga. |

Una medición independiente en una jornada de Serie A observó unos seis minutos de retraso en los goles y unos seis minutos y medio para el estado `FINISHED`. El piloto acepta ese orden de magnitud para la demostración académica. La medición propia de La Liga se aplaza a la verificación de la sincronización. [Medición independiente](https://github.com/tbayryyev/worldcup-dashboard/blob/main/docs/findings.md#lag-results--full-numbers) · [Sincronización](https://github.com/codeurjc-students/2026-BetSphere/issues/149)

## Uso previsto en BetSphere

1. **Importar el calendario.** El administrador puede configurar el vínculo, importar una temporada y confirmar equipos mediante la API bajo `/api/v1/admin/imports/competitions`. `CalendarImportService` consulta al proveedor y coordina la creación o actualización mediante una fase transaccional separada. El formulario sigue pendiente; seleccionar una temporada en él no deberá enviar por sí solo una petición al proveedor. El cliente conserva el instante UTC y el importador lo adapta a la zona configurada para `Match.matchDate`, que actualmente es un `LocalDateTime`. La consulta periódica y la sincronización se abordarán en #149. El token de Football-Data.org se envía en `X-Auth-Token` desde el backend. Las comprobaciones actuales usan respuestas e identidades simuladas y la verificación con MySQL sigue pendiente. [Consulta por competición](https://docs.football-data.org/general/v4/competition.html#_matches)
2. **Mantener la identidad local.** BetSphere asociará cada partido y equipo a su identificador externo dentro del proveedor. Al volver a recibir el partido `564770`, actualizará la ficha existente. El chat y las apuestas seguirán asociados al mismo partido local. Si un equipo existente tiene una coincidencia ambigua con el proveedor, el administrador resolverá el vínculo. [Importación y vínculos externos](https://github.com/codeurjc-students/2026-BetSphere/issues/148)
3. **Actualizar los encuentros activos.** Otra tarea recuperará los IDs guardados de encuentros cercanos al inicio, en juego o pendientes de resultado. Podrá agruparlos en `GET /v4/matches?ids=...`. React leerá los datos guardados a través de la API de BetSphere. La interfaz indicará que el marcador puede llegar con retraso y mostrará cuándo se actualizó por última vez. Ante un fallo o límite de peticiones, el proceso conservará la última respuesta válida y espaciará los reintentos. [Consulta por IDs](https://docs.football-data.org/general/v4/match.html#_available_filters_for_the_list_resource) · [Sincronización](https://github.com/codeurjc-students/2026-BetSphere/issues/149)
4. **Aplicar las reglas de partido.** La hora programada permite abrir el chat dos horas antes y cerrar las apuestas prepartido al inicio programado, o antes si ya se detectó que el partido empezó. La liquidación automática exigirá estado `FINISHED` y marcador final completo. Mientras falte esa confirmación, las apuestas seguirán pendientes. El piloto usará cuotas de simulación de BetSphere. [Estados y marcador](https://docs.football-data.org/general/v4/overtime.html) · [Liquidación](https://github.com/codeurjc-students/2026-BetSphere/issues/153) · [Chat](https://github.com/codeurjc-students/2026-BetSphere/issues/155)

## Cuota y condiciones de uso

Para una liga, refrescar el calendario cada seis horas supone **cuatro peticiones diarias**. Una consulta agrupada por minuto durante seis horas añade **hasta 360 peticiones** en esa ventana, si los partidos caben en un solo grupo por consulta. Es una estimación inicial de una petición por minuto durante la ventana activa, con margen para el calendario y los reintentos dentro del límite de diez por minuto. El presupuesto se verificará con la integración. [Límites de la API](https://docs.football-data.org/general/v4/policies.html#_request_throttling)

El despliegue incluirá la atribución visible «Football data provided by the Football-Data.org API». El token permanecerá en la configuración privada del servidor. Para publicar escudos o fotografías se comprobarán los derechos correspondientes. Si se cancela la suscripción al servicio, se aplicarán las restricciones del proveedor sobre seguir mostrando sus datos. [Condiciones de uso, secciones 6, 7 y 9](https://www.football-data.org/about)

## Verificación durante la integración

- Durante la verificación de la sincronización, observar un encuentro de La Liga y registrar la hora del pitido final y la de la primera respuesta con `FINISHED` y ambos marcadores. La diferencia es el retraso observado de publicación y detección. El campo `lastUpdated` por sí solo no permite medirlo.
- Registrar los campos disponibles durante el encuentro. El estudio verificó calendario y resultado final, y el proveedor ofrece estadísticas detalladas en un complemento de pago. [Planes y complementos](https://www.football-data.org/pricing)
- Antes de habilitar Premier League o Bundesliga, consultar su calendario actual y sus resultados finales con la misma cuenta gratuita.
