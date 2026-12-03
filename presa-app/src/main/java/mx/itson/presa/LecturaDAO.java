package mx.itson.presa;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Acceso a la base de datos local MySQL (presa_db).
 */
public class LecturaDAO {

    private static final String URL =
            "jdbc:mysql://localhost:3306/presa_db?serverTimezone=America/Mazatlan";
    private static final String USUARIO = "presa";
    private static final String CONTRASENA = "Presa_2026";

    private static final String SQL_POR_PERIODO =
            "SELECT fecha, nivel, temperatura, estado_nivel, estado_temp "
            + "FROM lecturas WHERE fecha BETWEEN ? AND ? ORDER BY fecha";

    /**
     * Obtiene las lecturas registradas dentro del periodo indicado.
     */
    public List<Lectura> obtenerPorPeriodo(LocalDateTime desde, LocalDateTime hasta)
            throws SQLException {
        List<Lectura> lecturas = new ArrayList<>();

        try (Connection con = DriverManager.getConnection(URL, USUARIO, CONTRASENA);
             PreparedStatement ps = con.prepareStatement(SQL_POR_PERIODO)) {

            ps.setTimestamp(1, Timestamp.valueOf(desde));
            ps.setTimestamp(2, Timestamp.valueOf(hasta));

            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    lecturas.add(new Lectura(
                            rs.getTimestamp("fecha").toLocalDateTime(),
                            rs.getDouble("nivel"),
                            rs.getDouble("temperatura"),
                            "DESAGUE".equals(rs.getString("estado_nivel")),
                            "TEMP_ALTA".equals(rs.getString("estado_temp"))));
                }
            }
        }
        return lecturas;
    }
}
