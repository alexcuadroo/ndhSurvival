package dev.ndh.survival.modules.tpa.model;

/**
 * Dirección de una solicitud de teletransporte.
 */
public enum TpaType {

    /** El solicitante quiere teletransportarse hasta el jugador destino. */
    TO_TARGET,

    /** El solicitante quiere que el jugador destino vaya hasta él. */
    TO_SENDER;

    /**
     * @return {@code true} si el solicitante es quien se teletransporta
     */
    public boolean isToTarget() {
        return this == TO_TARGET;
    }
}
