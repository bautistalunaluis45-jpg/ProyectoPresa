package mx.itson.presa;

import java.time.LocalDateTime;

/**
 * Una lectura enviada por el ESP32 y guardada en la tabla lecturas.
 *
 * @param fecha       fecha y hora de la lectura
 * @param nivel       nivel del agua en cm
 * @param temperatura temperatura del agua en grados C
 * @param desaguando  true si el estado de nivel era DESAGUE
 * @param tempAlta    true si el estado de temperatura era TEMP_ALTA
 */
public record Lectura(LocalDateTime fecha, double nivel, double temperatura,
                      boolean desaguando, boolean tempAlta) {
}
