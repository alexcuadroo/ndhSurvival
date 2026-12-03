# TODO de ndhSurvival

Tablero de trabajo. La Fase 0 está aplicada y compilada; las fases siguientes
quedan pendientes de decisión.

Última actualización: 2026-12-03.

---

## Fase 0 — Correcciones y seguridad (completada en código)

### InvSee

- [x] Hacer el slot espejo de la mano principal (52) de solo lectura para
      cerrar el vector de duplicación.
- [x] Eliminar el camino de edición del espejo y dejar la mano principal
      editable únicamente desde su slot real de hotbar.
- [x] Evitar que el refresco periódico de 10 ticks sobrescriba una edición
      pendiente (flag `modificationPending` por holder).
- [x] Resolver jugadores offline sin llamar a la API de Bukkit desde un hilo
      asíncrono.
- [x] Cachear la carpeta `playerdata` al construir `OfflineDataAccess` para no
      consultar `Bukkit.getWorlds()` desde async.
- [x] Añadir lock por UUID en la escritura de `.dat`.
- [x] Comprobar que el jugador sigue desconectado antes de escribir su `.dat`.
- [x] Mantener `.dat_old` y añadir copia diaria `.dat.bak`.
- [x] Limpiar archivos temporales si falla la escritura.

### CreeperAsk

- [x] Añadir timeout configurable a las sesiones de creeper.
- [x] Cancelar la sesión si el jugador se aleja o cambia de mundo.
- [x] Restaurar la IA del creeper al expirar la sesión.
- [x] Hacer configurable el radio de detección.
- [x] Mover el mensaje de burla del chat a configuración y permitir desactivarlo.

### Barrendero

- [x] Proteger ítems con nombre, lore o PersistentDataContainer.
- [x] Permitir una lista de materiales protegidos.
- [x] Mantener la limpieza manual `limpiar` respetando las protecciones.

### Módulos y configuración

- [x] Desacoplar `jointg.enabled` de `jointg.telegram-enabled`.
- [x] Hacer que `JoinTgModule.isEnabled()` refleje el estado del módulo y no el
      del transporte.
- [x] Revisar `ShareStatsModule.onDisable()` para que el estado sea coherente y
      se desregistren los listeners.
- [x] Manejar errores de recarga de configuración en `/ndh recargar`.

### Saludo

- [x] Añadir `saludo.hide-vanilla-join-message` para no ocultar el mensaje
      vanilla cuando no hay mensaje personalizado.

### RTP

- [x] Purgar cooldowns caducados para que el mapa no crezca sin límite.
- [x] No borrar el cooldown al desconectar (evita bypass por reconexión).

### Documentación

- [x] Actualizar `AGENTS.md` con los módulos actuales (Progresión y Saludo).
- [x] Mantener `docs/futuro.md` como backlog de propuestas.
- [x] Documentar en `config.yml` las nuevas claves.

### Verificación

- [x] `mvn clean test`
- [x] `mvn clean package`
- [ ] Prueba manual de InvSee con dos cuentas: mirar, editar, cerrar y
      reconectar.
- [ ] Prueba manual de CreeperAsk: aceptar, rechazar, alejarse y desconectar.
- [ ] Prueba manual de Barrendero con ítems nombrados y con PDC.
- [ ] Prueba manual de Saludo con mensaje vacío y con mensaje personalizado.

### Notas de la Fase 0

- InvSee: el espejo del slot 52 ya no acepta clics ni drags; la mano se edita
  desde el slot real de la hotbar. Las ediciones pendientes bloquean el refresco
  automático durante un tick.
- InvSee offline: la carpeta `playerdata` se resuelve una sola vez; la escritura
  usa un lock por UUID, verifica que el jugador siga offline, mantiene
  `.dat_old` y crea `.dat.bak` como máximo una vez al día.
- CreeperAsk: nuevo `radius`, `session-timeout-seconds`, `broadcast-on-deny` y
  `deny-message`. La sesión expira por tiempo, distancia o desaparición del
  creeper, y restaura su IA.
- Barrendero: nuevas claves `protect-named-items`, `protect-items-with-lore`,
  `protect-items-with-pdc` y `protected-materials`.
- Saludo: si `chat-join-message` está vacío y `hide-vanilla-join-message` es
  `false`, se conserva el mensaje vanilla.
- Telegram: `enabled` y `telegram-enabled` vuelven a ser independientes.
- RTP: los cooldowns caducados se purgan al usar RTP o al desconectar.

---

## Fase 1 — Utilidad diaria

- [ ] `/ndh quien <jugador>` y `/ndh buscar <texto>`.
- [ ] `/ndh diagnostico` con TPS, MSPT, entidades y chunks.
- [ ] `/ndh respaldo crear|listar|restaurar`.
- [x] `/ndh tpa` y `/ndh tpaqui`.
- [ ] `/ndh hogar` y `/ndh hogares`.
- [x] Auditoría básica de acciones administrativas.
- [x] `messages.yml` con los textos de InvSee, CreeperAsk y GUI.

### Implementado: mensajes y auditoría

- [x] `MessageService` con `messages.yml` empaquetado, sobrescritura por
      servidor y recarga en caliente vía `/ndh recargar`.
- [x] Placeholders seguros (`<clave>`) para no permitir inyección de
      MiniMessage desde nombres de jugador.
- [x] Textos de InvSee, CreeperAsk y GUI de ambos módulos migrados.
- [x] `AuditService` con JSONL diario en `plugins/ndhSurvival/auditoria/`.
- [x] `/ndh auditoria [jugador|staff|buscar|estado]` con permiso
      `ndh.auditoria.ver`.
- [x] Registro de cambios de módulo, recargas, apertura/edición de
      inventarios y Ender Chest, RTP forzado, limpieza manual, CreeperAsk y
      progresión.
- [x] Retención configurable y límite de resultados (`auditoria.*`).
- [x] Tests de `MessageService` y `AuditService`.

### Implementado: TPA

- [x] Solicitud con `/ndh tpa <jugador>` para ir al destino.
- [x] Solicitud con `/ndh tpaqui <jugador>` para traer al destino.
- [x] Aceptar, rechazar y cancelar con botones clicables en el chat.
- [x] Cooldown configurable y bypass por permiso.
- [x] Warmup configurable, cancelación al moverse, recibir daño, morir o
      teletransportarse.
- [x] Caducidad de solicitudes y limpieza periódica.
- [x] Lista de ignorados con `/ndh tpa ignorar|desbloquear`.
- [x] Estado con `/ndh tpa estado`.
- [x] Permisos `ndh.tpa.use`, `ndh.tpaqui.use`, `ndh.tpa.bypass.cooldown` y
      `ndh.tpa.bypass.warmup`.
- [x] Configuración `tpa` en `config.yml`.
- [x] Tests de `TpaRequestManager` y `TpaConfig`.

---

## Fase 2 — Comunidad

- [ ] `/ndh tumba`.
- [ ] `/ndh chat` con canales y menciones.
- [ ] `/ndh equipo`.
- [ ] `/ndh panel`.
- [ ] `/ndh staff` con vanish y modo inspección.
- [ ] `/ndh ranking` con estadísticas de actividad.
- [ ] Integración con Discord o Telegram para reportes.

---

## Fase 3 — Economía y eventos

- [ ] `/ndh mercado` con Vault.
- [ ] `/ndh evento`.
- [ ] `/ndh reporte`.
- [ ] `/ndh mochila`.
- [ ] `/ndh correo` offline.
- [ ] `/ndh duelo`.
- [ ] `/ndh guia` de onboarding.

---

## Deuda técnica

- [ ] Contenedor de servicios y dependencias entre módulos.
- [ ] Estado explícito de módulo (`ENABLED`, `DISABLED`, `FAILED`).
- [ ] `ConfigService` con `config-version` y migraciones.
- [ ] `PlayerLookupService` compartido.
- [ ] `AuditService` en `core`.
- [ ] Tests de NBT, RTP, Barrendero y configuración.
- [ ] Revisar avisos de JSpecify en las fronteras con Paper.
- [ ] Valorar `@NullMarked` por paquete cuando la API lo permita.
