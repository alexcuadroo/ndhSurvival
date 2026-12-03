package dev.ndh.survival.core.audit;

import org.bukkit.Location;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.jspecify.annotations.Nullable;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Predicate;
import java.util.logging.Level;
import java.util.stream.Stream;

/**
 * Registro de auditoría de acciones administrativas.
 *
 * <p>Escribe una línea JSON por entrada en
 * {@code plugins/ndhSurvival/auditoria/auditoria-YYYY-MM-DD.jsonl}. La escritura
 * se hace en un único hilo demonio para no bloquear el hilo principal y para
 * mantener el orden de las entradas. La lectura se hace desde el comando
 * {@code /ndh auditoria}, que fuerza un {@link #flush()} antes de consultar.</p>
 *
 * <p>El registro puede desactivarse con {@code auditoria.enabled: false}; las
 * entradas ya escritas siguen siendo consultables.</p>
 */
public final class AuditService implements AutoCloseable {

    private static final String FILE_PREFIX = "auditoria-";
    private static final String FILE_SUFFIX = ".jsonl";
    private static final String THREAD_NAME = "ndhSurvival-audit";
    private static final long DAY_MILLIS = 24L * 60L * 60L * 1000L;
    private static final int MAX_RESULTS_LIMIT = 500;

    private final JavaPlugin plugin;
    private final Path directory;
    private final ExecutorService executor;

    private volatile boolean enabled = true;
    private volatile int retentionDays = 30;
    private volatile int maxResults = 50;
    private volatile boolean closed;

    /**
     * Crea el servicio usando la carpeta de datos del plugin.
     *
     * @param plugin plugin propietario
     */
    public AuditService(JavaPlugin plugin) {
        this(plugin, plugin.getDataFolder().toPath().resolve("auditoria"));
    }

    /**
     * Constructor con directorio explícito, pensado para tests.
     *
     * @param plugin    plugin propietario
     * @param directory carpeta donde se guardan los JSONL
     */
    public AuditService(JavaPlugin plugin, Path directory) {
        this.plugin = plugin;
        this.directory = directory;
        this.executor = Executors.newSingleThreadExecutor(runnable -> {
            Thread thread = new Thread(runnable, THREAD_NAME);
            thread.setDaemon(true);
            return thread;
        });
        reload();
    }

    /**
     * Relee la configuración de auditoría y elimina los archivos caducados.
     */
    public void reload() {
        FileConfiguration config = plugin.getConfig();
        this.enabled = config == null || config.getBoolean("auditoria.enabled", true);
        this.retentionDays = config == null ? 30 : Math.max(0, config.getInt("auditoria.retention-days", 30));
        this.maxResults = config == null ? 50
                : Math.max(1, Math.min(MAX_RESULTS_LIMIT, config.getInt("auditoria.max-results", 50)));
        try {
            Files.createDirectories(directory);
        } catch (IOException exception) {
            plugin.getLogger().log(Level.SEVERE, "No se pudo crear la carpeta de auditoría " + directory, exception);
        }
        purgeExpired();
    }

    /**
     * Registra una acción administrativa.
     *
     * @param action  acción realizada
     * @param actor   quien la ejecutó
     * @param target  jugador o módulo afectado, si existe
     * @param success resultado de la acción
     * @param details pares clave-valor adicionales
     */
    public void record(AuditAction action, CommandSender actor, @Nullable String target,
                       boolean success, Map<String, String> details) {
        record(action, actor, target, success ? "OK" : "FALLO", details);
    }

    /**
     * Registra una acción administrativa con un resultado ya formateado.
     *
     * @param action  acción realizada
     * @param actor   quien la ejecutó
     * @param target  jugador o módulo afectado, si existe
     * @param result  resultado legible
     * @param details pares clave-valor adicionales
     */
    public void record(AuditAction action, CommandSender actor, @Nullable String target,
                       String result, Map<String, String> details) {
        if (!enabled || closed) {
            return;
        }
        String world = null;
        String location = null;
        if (actor instanceof Player player) {
            Location where = player.getLocation();
            world = where.getWorld() == null ? null : where.getWorld().getName();
            location = where.getBlockX() + ", " + where.getBlockY() + ", " + where.getBlockZ();
        }
        AuditEntry entry = new AuditEntry(
                UUID.randomUUID().toString(),
                System.currentTimeMillis(),
                actor.getName(),
                action.code(),
                target,
                world,
                location,
                result,
                new LinkedHashMap<>(details));
        try {
            executor.execute(() -> append(entry));
        } catch (RejectedExecutionException exception) {
            plugin.getLogger().log(Level.WARNING, "No se pudo encolar la entrada de auditoría", exception);
        }
    }

    /**
     * @param limit máximo de entradas
     * @return las entradas más recientes, de la más nueva a la más antigua
     */
    public List<AuditEntry> recent(int limit) {
        return query(entry -> true, limit);
    }

    /**
     * @param target nombre o UUID del jugador afectado
     * @param limit  máximo de entradas
     * @return entradas cuyo destino coincide (sin distinguir mayúsculas)
     */
    public List<AuditEntry> byTarget(String target, int limit) {
        String needle = target.toLowerCase(Locale.ROOT);
        return query(entry -> entry.target() != null
                && entry.target().toLowerCase(Locale.ROOT).contains(needle), limit);
    }

    /**
     * @param actor nombre del staff
     * @param limit máximo de entradas
     * @return entradas ejecutadas por ese staff
     */
    public List<AuditEntry> byActor(String actor, int limit) {
        String needle = actor.toLowerCase(Locale.ROOT);
        return query(entry -> entry.actor().toLowerCase(Locale.ROOT).contains(needle), limit);
    }

    /**
     * Busca texto libre en todos los campos de la entrada.
     *
     * @param text  texto a buscar
     * @param limit máximo de entradas
     * @return entradas coincidentes
     */
    public List<AuditEntry> search(String text, int limit) {
        String needle = text.toLowerCase(Locale.ROOT);
        return query(entry -> contains(entry, needle), limit);
    }

    /**
     * @return estado actual del registro
     */
    public Status status() {
        List<Path> files = files();
        long bytes = 0L;
        for (Path file : files) {
            try {
                bytes += Files.size(file);
            } catch (IOException ignored) {
                // El tamaño es informativo; un archivo ilegible no debe romper el comando.
            }
        }
        return new Status(enabled, files.size(), bytes, retentionDays, directory);
    }

    /**
     * @return máximo de entradas configurado para una consulta
     */
    public int getMaxResults() {
        return maxResults;
    }

    /**
     * Espera a que se escriban las entradas pendientes.
     */
    public void flush() {
        if (closed || THREAD_NAME.equals(Thread.currentThread().getName())) {
            return;
        }
        try {
            executor.submit(() -> {
            }).get(5L, TimeUnit.SECONDS);
        } catch (RejectedExecutionException ignored) {
            // El servicio ya se cerró.
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
        } catch (TimeoutException | java.util.concurrent.ExecutionException exception) {
            plugin.getLogger().log(Level.WARNING, "No se pudo vaciar la cola de auditoría", exception);
        }
    }

    @Override
    public void close() {
        if (closed) {
            return;
        }
        closed = true;
        executor.shutdown();
        try {
            if (!executor.awaitTermination(5L, TimeUnit.SECONDS)) {
                executor.shutdownNow();
            }
        } catch (InterruptedException exception) {
            executor.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }

    private List<AuditEntry> query(Predicate<AuditEntry> predicate, int limit) {
        flush();
        int cap = Math.max(1, Math.min(limit, maxResults));
        List<AuditEntry> results = new ArrayList<>();
        for (Path file : files()) {
            if (results.size() >= cap) {
                break;
            }
            try {
                List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
                for (int index = lines.size() - 1; index >= 0 && results.size() < cap; index--) {
                    AuditEntry entry = AuditEntry.fromJson(lines.get(index));
                    if (entry != null && predicate.test(entry)) {
                        results.add(entry);
                    }
                }
            } catch (IOException exception) {
                plugin.getLogger().log(Level.WARNING, "No se pudo leer " + file, exception);
            }
        }
        return Collections.unmodifiableList(results);
    }

    private boolean contains(AuditEntry entry, String needle) {
        return entry.actor().toLowerCase(Locale.ROOT).contains(needle)
                || entry.action().toLowerCase(Locale.ROOT).contains(needle)
                || entry.actionLabel().toLowerCase(Locale.ROOT).contains(needle)
                || (entry.target() != null && entry.target().toLowerCase(Locale.ROOT).contains(needle))
                || (entry.world() != null && entry.world().toLowerCase(Locale.ROOT).contains(needle))
                || (entry.location() != null && entry.location().contains(needle))
                || entry.result().toLowerCase(Locale.ROOT).contains(needle)
                || entry.detailsLabel().toLowerCase(Locale.ROOT).contains(needle)
                || entry.id().toLowerCase(Locale.ROOT).contains(needle);
    }

    private void append(AuditEntry entry) {
        LocalDate day = Instant.ofEpochMilli(entry.timestamp()).atZone(ZoneId.systemDefault()).toLocalDate();
        Path file = directory.resolve(FILE_PREFIX + day + FILE_SUFFIX);
        try {
            Files.createDirectories(directory);
            Files.writeString(file, entry.toJson() + System.lineSeparator(), StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException exception) {
            plugin.getLogger().log(Level.SEVERE, "No se pudo escribir la auditoría en " + file, exception);
        }
    }

    private List<Path> files() {
        if (!Files.isDirectory(directory)) {
            return List.of();
        }
        try (Stream<Path> stream = Files.list(directory)) {
            return stream.filter(Files::isRegularFile)
                    .filter(path -> {
                        String name = path.getFileName().toString();
                        return name.startsWith(FILE_PREFIX) && name.endsWith(FILE_SUFFIX);
                    })
                    .sorted(Comparator.comparing(path -> path.getFileName().toString(), Comparator.reverseOrder()))
                    .toList();
        } catch (IOException exception) {
            plugin.getLogger().log(Level.WARNING, "No se pudo listar la carpeta de auditoría " + directory, exception);
            return List.of();
        }
    }

    private void purgeExpired() {
        if (retentionDays <= 0) {
            return;
        }
        long cutoff = System.currentTimeMillis() - retentionDays * DAY_MILLIS;
        for (Path file : files()) {
            try {
                if (Files.getLastModifiedTime(file).toMillis() < cutoff) {
                    Files.deleteIfExists(file);
                }
            } catch (IOException exception) {
                plugin.getLogger().log(Level.WARNING, "No se pudo borrar la auditoría caducada " + file, exception);
            }
        }
    }

    /**
     * Resumen del estado del registro.
     *
     * @param enabled       si se están registrando acciones
     * @param files         número de archivos diarios
     * @param bytes         tamaño total en bytes
     * @param retentionDays días de retención configurados
     * @param directory     carpeta de almacenamiento
     */
    public record Status(boolean enabled, int files, long bytes, int retentionDays, Path directory) {
    }
}
