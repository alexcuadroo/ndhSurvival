# Futuro de ndhSurvival

Este documento recoge las propuestas de mejora para el plugin, ordenadas por
valor para el servidor. No es un compromiso de implementación: sirve como
backlog común para decidir qué fase se acomete primero.

Fecha de revisión: 2026-12-03.

---

## 1. Principios

Antes de añadir una función nueva, se aplicarán estos criterios:

1. **Seguridad primero.** Cualquier comando que lea o escriba datos de un
   jugador debe poder auditarse y debe tener una copia de seguridad.
2. **No reinventar lo que ya existe.** Para claims, economía, sanciones o
   protección de bloques se integrará WorldGuard, Vault, LiteBans o CoreProtect
   antes que escribir un sistema propio.
3. **Una única palabra en español** para el autocompletado de primer nivel de
   `/ndh`, tal como exige `AGENTS.md`.
4. **Todo mensaje visible debe ser configurable** y estar en `messages.yml`.
5. **Todo permiso nuevo debe declararse en `plugin.yml`** y, si corresponde,
   añadirse a `ndh.admin`.
6. **Toda función debe poder desactivarse en caliente** sin reiniciar y sin
   dejar tareas, listeners o sesiones huérfanas.
7. **Nada de trabajo pesado en el hilo principal.** Chunks, archivos y red van
   a asynchronous; los cambios de estado de Bukkit vuelven al hilo principal.

---

## 2. Backlog para administración

### 2.1. Auditoría de acciones administrativas — `/ndh auditoria`

**Prioridad:** máxima. Es la base de confianza en un servidor con varios admins.

**Estado: implementado en 1.2.0 (básico).** `AuditService` escribe JSONL diario
en `plugins/ndhSurvival/auditoria/` y `/ndh auditoria` permite filtrar por
jugador, staff o texto. Queda pendiente la restauración (`/ndh auditoria
restaurar <id>`).

**Qué registra:**

- Staff que ejecuta la acción y jugador afectado.
- Comando o GUI utilizado.
- Fecha, mundo y coordenadas.
- Antes/después de inventarios, enderchest y estado de módulos.
- Resultado: éxito, cancelado o error.

**Comandos propuestos:**

```text
/ndh auditoria
/ndh auditoria jugador <nombre>
/ndh auditoria staff <nombre>
/ndh auditoria buscar <texto>
/ndh auditoria restaurar <id>
```

**Almacenamiento:** JSONL por día en `plugins/ndhSurvival/auditoria/` o SQLite
si se necesita búsqueda rápida. Empezar por JSONL evita dependencias.

**Permisos:** `ndh.auditoria.ver`, `ndh.auditoria.restaurar`.

**Esfuerzo:** medio.

---

### 2.2. Diagnóstico y rendimiento — `/ndh diagnostico`

**Prioridad:** alta.

**Qué muestra:**

- TPS de 1, 5 y 15 minutos y MSPT.
- Entidades, chunks cargados e ítems en el suelo por mundo.
- Top 5 tipos de entidad y chunks con más entidades.
- Estado de cada módulo e integraciones detectadas.
- Versión de Paper, Java y del plugin.
- Espacio usado por logs, backups y datos del plugin.

**Comandos propuestos:**

```text
/ndh diagnostico
/ndh diagnostico entidades
/ndh diagnostico items
/ndh diagnostico chunks
```

**Permisos:** `ndh.diagnostico`.

**Esfuerzo:** bajo-medio.

---

### 2.3. Ficha de jugador — `/ndh quien <jugador>`

**Prioridad:** alta. Es la consulta administrativa más habitual.

**Qué muestra:**

- UUID, nombre actual y nombres anteriores.
- Primera y última conexión, tiempo jugado.
- IP (con permiso específico).
- Grupo de LuckPerms y permisos destacados.
- Gamemode, mundo, ubicación, salud y hambre.
- Hogares, balance, sanciones y notas.

**Comandos propuestos:**

```text
/ndh quien <jugador>
/ndh buscar <texto>
```

**Permisos:** `ndh.quien`, `ndh.quien.ip`, `ndh.buscar`.

**Esfuerzo:** medio.

---

### 2.4. Copias de seguridad — `/ndh respaldo`

**Prioridad:** alta. InvSee escribe directamente en `playerdata`.

**Qué incluye:**

- `config.yml`, `messages.yml` y configuración de módulos.
- `playerdata` de los jugadores.
- Estado de progresión.
- Opcionalmente, mundos completos si el admin lo confirma.

**Comandos propuestos:**

```text
/ndh respaldo crear
/ndh respaldo listar
/ndh respaldo restaurar <archivo>
/ndh respaldo borrar <archivo>
```

**Reglas:**

- Restauración con confirmación y jugador desconectado.
- Retención configurable (por ejemplo, 7 días).
- Nunca restaurar con el servidor arrancando o apagándose.

**Permisos:** `ndh.respaldo`.

**Esfuerzo:** medio.

---

### 2.5. Panel administrativo — `/ndh panel`

**Prioridad:** media-alta.

Un GUI con:

- Módulos y su estado, con clic para activar/desactivar.
- Acciones rápidas: teletransporte, heal, feed, gamemode, vanish.
- Lista de jugadores conectados con acceso a su ficha.
- Avisos de configuración inválida.

**Permisos:** `ndh.panel`.

**Esfuerzo:** medio.

---

### 2.6. Mensajes centralizados — `messages.yml`

**Prioridad:** media-alta.

**Estado: implementado en 1.2.0.** `MessageService` carga `messages.yml`,
sobrescribe solo las claves definidas por el servidor y recarga junto a
`/ndh recargar`. InvSee, CreeperAsk y sus GUI ya usan el archivo; RTP,
Barrendero y Saludo conservan todavía sus claves en `config.yml` y pueden
migrarse de forma incremental.

Pendiente de migrar a `messages.yml`:

- RTP, Barrendero y Saludo (hoy siguen en `config.yml`).
- Mensajes de error, avisos, títulos, action bars y GUI restantes.
- Placeholders documentados.

**Comandos propuestos:**

```text
/ndh mensajes recargar
/ndh mensajes probar <clave>
```

**Permisos:** `ndh.mensajes`.

**Esfuerzo:** medio.

---

### 2.7. Moderación ligera y mantenimiento

**Prioridad:** media.

```text
/ndh anuncio <mensaje>
/ndh mantenimiento activar|desactivar
/ndh congelar <jugador>
/ndh revivir <jugador>
/ndh reinicio <segundos>
```

- Cuenta atrás para reinicios.
- Whitelist de staff durante mantenimiento.
- Mensajes configurables.

Para sanciones serias se integrará LiteBans o un plugin equivalente.

**Permisos:** `ndh.moderacion`, `ndh.mantenimiento`.

**Esfuerzo:** medio.

---

### 2.8. Configuración tipada y validada — `/ndh config`

**Prioridad:** media.

```text
/ndh config validar
/ndh config preset survival|minimal
/ndh config set <ruta> <valor>
/ndh config exportar
```

- Validar rangos y relaciones entre valores.
- Detectar secciones ausentes o con tipos incorrectos.
- Presets para arrancar un servidor nuevo sin editar YAML a mano.

**Permisos:** `ndh.config`.

**Esfuerzo:** medio.

---

### 2.9. Estadísticas y ranking — `/ndh ranking`

**Prioridad:** media.

- Tiempo jugado, muertes, mobs eliminados, bloques colocados/rotos.
- Ranking por categoría y por temporada.
- Ficha de actividad dentro de `/ndh quien`.
- Exportación a PlaceholderAPI para hologramas o web.

**Permisos:** `ndh.ranking`, `ndh.ranking.admin`.

**Esfuerzo:** medio.

---

### 2.10. Staff mode y vanish — `/ndh staff`

**Prioridad:** media.

- Vanish, vuelo, gamemode rápido y teletransporte a jugadores.
- Herramientas de inspección rápida: inventario, enderchest, ficha.
- Ocultar al staff de la lista de jugadores y de los avisos.
- Integración con LuckPerms para activar el modo solo a rangos concretos.

**Permisos:** `ndh.staff`.

**Esfuerzo:** medio.

---

### 2.11. Gestión de mundos — `/ndh mundo`

**Prioridad:** baja-media.

- Cargar, descargar y listar mundos.
- Ajustar borde, hora, clima y gamerules.
- Teletransporte entre mundos con permisos.

**Permisos:** `ndh.mundo`.

**Esfuerzo:** medio.

---

## 3. Backlog para jugadores

### 3.1. TPA / TPAHERE — `/ndh tpa`, `/ndh tpaqui`

**Prioridad:** máxima dentro de jugadores. **Estado: implementado.**

- Solicitud con aceptar/rechazar y expiración.
- Warmup, cancelar al moverse o recibir daño.
- Cooldown por rango.
- Lista de ignorados (en memoria por ahora; persistencia pendiente).
- `/ndh tpa <jugador>` y `/ndh tpaqui <jugador>`.

**Permisos:** `ndh.tpa.use`, `ndh.tpaqui.use`, `ndh.tpa.bypass.cooldown`, `ndh.tpa.bypass.warmup`.

**Esfuerzo:** bajo-medio.

---

### 3.2. Hogares — `/ndh hogar`

**Prioridad:** alta.

- Límite por permiso (`ndh.hogar.limite.1`, `3`, `5`…).
- Cooldown, warmup y cancelación por daño.
- Hogar por mundo o global.
- `/ndh hogares`, `/ndh hogar <nombre>`.
- Administración de hogares de otros jugadores.

**Permisos:** `ndh.hogar`, `ndh.hogar.admin`.

**Esfuerzo:** medio.

---

### 3.3. Tumbas / death chests — `/ndh tumba`

**Prioridad:** alta en survival.

- Guardar el drop en una tumba protegida.
- Solo el dueño puede abrirla.
- Expiración configurable.
- `/ndh tumba listar`, `/ndh tumba liberar` para admins.
- Integración con CoreProtect para auditoría.

**Permisos:** `ndh.tumba`, `ndh.tumba.admin`.

**Esfuerzo:** medio.

---

### 3.4. Chat con canales y menciones — `/ndh chat`

**Prioridad:** media-alta.

- Canal global y local.
- Menciones con sonido.
- Anti-spam y cooldown.
- Modo silenciado.
- Puente con Discord/Telegram.
- Formato de entrada/salida unificado con Saludo.

**Permisos:** `ndh.chat`, `ndh.chat.local`, `ndh.chat.bypass`.

**Esfuerzo:** medio.

---

### 3.5. Equipos o clanes — `/ndh equipo`

**Prioridad:** media.

- Invitaciones, líder y miembros.
- Chat de equipo.
- Fuego amigo desactivable.
- Hogar compartido y límite de miembros.
- Relaciones aliadas/enemigas (opcional).

**Permisos:** `ndh.equipo`, `ndh.equipo.admin`.

**Esfuerzo:** alto.

---

### 3.6. Mercado o subastas — `/ndh mercado`

**Prioridad:** media, solo si hay economía Vault.

- `/ndh mercado vender`, `/ndh mercado comprar`.
- Subastas con tiempo y comisión.
- Historial y logs para admins.
- Límite de anuncios por jugador.

**Permisos:** `ndh.mercado`, `ndh.mercado.admin`.

**Esfuerzo:** alto.

---

### 3.7. Reportes y sugerencias — `/ndh reporte`

**Prioridad:** media.

- `/ndh reporte <jugador> <motivo>`.
- Cola para admins con estado: pendiente, revisado, cerrado.
- Notificación a Telegram/Discord.
- Historial por jugador.

**Permisos:** `ndh.reporte`, `ndh.reporte.admin`.

**Esfuerzo:** medio.

---

### 3.8. Eventos automáticos — `/ndh evento`

**Prioridad:** media.

- Drop party.
- Oleadas de mobs.
- Arena o boss temporal.
- Anuncios programados.
- Recompensas por participación.

**Permisos:** `ndh.evento`, `ndh.evento.admin`.

**Esfuerzo:** alto.

---

### 3.9. Mochila virtual — `/ndh mochila`

**Prioridad:** media.

- Tamaño por permiso.
- Apertura con cooldown.
- Inspección para admins.
- Persistencia por jugador.

**Permisos:** `ndh.mochila`, `ndh.mochila.admin`.

**Esfuerzo:** medio.

---

### 3.10. Correo offline — `/ndh correo`

**Prioridad:** baja-media.

- Enviar mensajes o ítems a jugadores desconectados.
- Buzón con límite y expiración.
- Aviso al entrar y comando `/ndh correo leer`.

**Permisos:** `ndh.correo`, `ndh.correo.admin`.

**Esfuerzo:** medio.

---

### 3.11. PvP y duelos — `/ndh duelo`

**Prioridad:** baja-media.

- Duelos con apuesta opcional.
- Arena o zona segura.
- Fuego amigo y protección de espectadores.
- Integración con WorldGuard para las arenas.

**Permisos:** `ndh.duelo`, `ndh.duelo.admin`.

**Esfuerzo:** alto.

---

### 3.12. Guías y onboarding — `/ndh guia`

**Prioridad:** baja.

- Tutorial interactivo para nuevos jugadores.
- Objetivos por fases con recompensas.
- Texto configurable y botones clicables.
- Estadísticas de progreso del tutorial.

**Permisos:** `ndh.guia`, `ndh.guia.admin`.

**Esfuerzo:** medio.

---

## 4. Mejoras de arquitectura

1. **Estado de módulo explícito:** `REGISTERED`, `ENABLED`, `DISABLED`,
   `FAILED`, con motivo y última recarga.
2. **Dependencias entre módulos:** registrar servicios en un contenedor en vez
   de buscar `"progresion"` a mano desde ShareStats.
3. **`MessageService`:** un único punto para MiniMessage, `messages.yml` y
   placeholders.
4. **`AuditService` en `core`:** disponible para todos los módulos.
5. **`PlayerLookupService`:** resolución online/offline sin repetir lógica.
6. **`ConfigService`:** validación, `config-version` y migraciones.
7. **Tests nuevos:** roundtrip NBT de InvSee, RTP seguro, Barrendero,
   configuración y permisos.
8. **Integraciones antes que reinvención:** LuckPerms, PlaceholderAPI, Vault,
   WorldGuard, CoreProtect, DiscordSRV.

---

## 5. Roadmap propuesto

| Fase | Contenido | Objetivo |
|---|---|---|
| **Fase 0** | Correcciones de seguridad, backups y auditoría básica | Confianza y estabilidad |
| **Fase 1** | `/ndh quien`, `/ndh diagnostico`, `/ndh respaldo`, `/ndh tpa`, `/ndh hogar` | Utilidad diaria |
| **Fase 2** | `/ndh tumba`, `/ndh chat`, `/ndh equipo`, `/ndh panel` | Comunidad y retención |
| **Fase 3** | `/ndh mercado`, `/ndh evento`, `/ndh reporte` | Economía y contenido recurrente |

---

## 6. Integraciones recomendadas

| Integración | Uso |
|---|---|
| LuckPerms | Permisos, rangos y prefijos |
| PlaceholderAPI | Placeholders de estadísticas y progresión |
| Vault | Economía para mercado y subastas |
| WorldGuard | Protección de claims y regiones |
| CoreProtect | Auditoría de bloques y rollback |
| LiteBans | Sanciones y moderación |
| DiscordSRV o Telegram | Puente de chat y avisos |
| bStats | Métricas anónimas de uso |

---

## 7. Lo que no haría

- Un sistema de claims propio si ya hay WorldGuard.
- Una economía propia si ya hay Vault.
- Un sistema de sanciones propio si ya hay LiteBans.
- Un motor de minijuegos completo: mejor un plugin especializado.
- Añadir módulos sin tests ni permisos declarados.

---

## 8. Próxima decisión

La Fase 0 quedó cerrada y la base de mensajes y auditoría está disponible
desde 1.2.0. El siguiente bloque recomendado de la Fase 1 es `/ndh quien` +
`/ndh buscar`, seguido de `/ndh respaldo` y `/ndh diagnostico`; `/ndh hogar`
puede esperar a que exista el `PlayerLookupService` compartido.
