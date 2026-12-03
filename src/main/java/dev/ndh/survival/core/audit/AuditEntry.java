package dev.ndh.survival.core.audit;

import org.jspecify.annotations.Nullable;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Entrada inmutable de la auditoría. Se persiste como una línea JSON en
 * {@code plugins/ndhSurvival/auditoria/auditoria-YYYY-MM-DD.jsonl}.
 *
 * @param id        identificador único de la entrada
 * @param timestamp instante en milisegundos
 * @param actor     staff que ejecutó la acción
 * @param action    código de {@link AuditAction}
 * @param target    jugador o módulo afectado, si existe
 * @param world     mundo donde se ejecutó la acción, si existe
 * @param location  coordenadas redondeadas, si existen
 * @param result    resultado legible ({@code OK} o {@code FALLO})
 * @param details   pares clave-valor adicionales
 */
public record AuditEntry(
        String id,
        long timestamp,
        String actor,
        String action,
        @Nullable String target,
        @Nullable String world,
        @Nullable String location,
        String result,
        Map<String, String> details) {

    private static final DateTimeFormatter TIME_FORMAT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").withZone(ZoneId.systemDefault());

    public AuditEntry {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(actor, "actor");
        Objects.requireNonNull(action, "action");
        Objects.requireNonNull(result, "result");
        Map<String, String> sanitized = new LinkedHashMap<>();
        details.forEach((key, value) -> sanitized.put(key, value == null ? "" : value));
        details = Collections.unmodifiableMap(sanitized);
    }

    /**
     * @return fecha y hora local en formato legible
     */
    public String formattedTime() {
        return TIME_FORMAT.format(Instant.ofEpochMilli(timestamp));
    }

    /**
     * @return etiqueta en español de la acción
     */
    public String actionLabel() {
        return AuditAction.labelOf(action);
    }

    /**
     * @return detalles en formato {@code clave=valor, clave=valor}
     */
    public String detailsLabel() {
        return details.entrySet().stream()
                .map(entry -> entry.getKey() + "=" + entry.getValue())
                .reduce((left, right) -> left + ", " + right)
                .orElse("-");
    }

    /**
     * @return una línea JSON lista para escribir en el archivo diario
     */
    public String toJson() {
        StringBuilder builder = new StringBuilder(256);
        builder.append('{');
        builder.append("\"id\":").append(Json.quote(id)).append(',');
        builder.append("\"timestamp\":").append(timestamp).append(',');
        builder.append("\"actor\":").append(Json.quote(actor)).append(',');
        builder.append("\"action\":").append(Json.quote(action)).append(',');
        builder.append("\"target\":").append(optional(target)).append(',');
        builder.append("\"world\":").append(optional(world)).append(',');
        builder.append("\"location\":").append(optional(location)).append(',');
        builder.append("\"result\":").append(Json.quote(result)).append(',');
        builder.append("\"details\":{");
        boolean first = true;
        for (Map.Entry<String, String> entry : details.entrySet()) {
            if (!first) {
                builder.append(',');
            }
            first = false;
            builder.append(Json.quote(entry.getKey())).append(':').append(Json.quote(entry.getValue()));
        }
        builder.append("}}");
        return builder.toString();
    }

    /**
     * Analiza una línea JSON escrita por {@link #toJson()}.
     *
     * @param line línea del archivo
     * @return la entrada, o {@code null} si la línea está corrupta
     */
    public static @Nullable AuditEntry fromJson(String line) {
        try {
            Map<String, Object> root = Json.parseObject(line);
            String id = string(root, "id");
            String actor = string(root, "actor");
            String action = string(root, "action");
            if (id.isBlank() || actor.isBlank() || action.isBlank()) {
                return null;
            }
            Map<String, String> details = new LinkedHashMap<>();
            if (root.get("details") instanceof Map<?, ?> rawDetails) {
                for (Map.Entry<?, ?> entry : rawDetails.entrySet()) {
                    details.put(String.valueOf(entry.getKey()),
                            entry.getValue() == null ? "" : String.valueOf(entry.getValue()));
                }
            }
            Object timestamp = root.get("timestamp");
            long millis = timestamp instanceof Number number ? number.longValue() : 0L;
            return new AuditEntry(id, millis, actor, action,
                    optionalString(root, "target"),
                    optionalString(root, "world"),
                    optionalString(root, "location"),
                    string(root, "result"),
                    details);
        } catch (RuntimeException exception) {
            return null;
        }
    }

    private static String optional(@Nullable String value) {
        return value == null ? "null" : Json.quote(value);
    }

    private static String string(Map<String, Object> root, String key) {
        Object value = root.get(key);
        return value == null ? "" : String.valueOf(value);
    }

    private static @Nullable String optionalString(Map<String, Object> root, String key) {
        Object value = root.get(key);
        return value == null ? null : String.valueOf(value);
    }
}
