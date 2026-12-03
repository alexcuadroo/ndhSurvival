package dev.ndh.survival.core.audit;

/**
 * Acciones administrativas que se registran en la auditoría.
 * El {@code code} es estable y se escribe en disco; la etiqueta es solo para
 * mostrar en {@code /ndh auditoria}.
 */
public enum AuditAction {

    MODULE_TOGGLE("modulo.cambiar", "cambiar estado de módulo"),
    CONFIG_RELOAD("config.recargar", "recargar configuración"),
    INVSEE_OPEN("inventario.abrir", "abrir inventario"),
    INVSEE_EDIT("inventario.editar", "editar inventario"),
    ENDERCHEST_OPEN("enderchest.abrir", "abrir Ender Chest"),
    ENDERCHEST_EDIT("enderchest.editar", "editar Ender Chest"),
    RTP_TELEPORT("rtp.teletransporte", "teletransporte RTP forzado"),
    RTP_COOLDOWN_CLEAR("rtp.limpiar_cooldown", "limpiar cooldown RTP"),
    CLEANUP("barrendero.limpiar", "limpieza manual de items"),
    CREEPER_TOGGLE("creeper.cambiar", "cambiar estado de CreeperAsk"),
    PROGRESSION_CHANGE("progresion.cambiar", "cambiar progresión");

    private final String code;
    private final String label;

    AuditAction(String code, String label) {
        this.code = code;
        this.label = label;
    }

    /**
     * @return código estable guardado en el JSONL
     */
    public String code() {
        return code;
    }

    /**
     * @return etiqueta legible en español
     */
    public String label() {
        return label;
    }

    /**
     * @param code código guardado en disco
     * @return etiqueta legible o el propio código si no se reconoce
     */
    public static String labelOf(String code) {
        for (AuditAction action : values()) {
            if (action.code.equals(code)) {
                return action.label;
            }
        }
        return code;
    }
}
