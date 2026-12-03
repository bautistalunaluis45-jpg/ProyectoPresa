package mx.itson.presa;

import javax.swing.SwingUtilities;
import javax.swing.UIManager;

/**
 * Proyecto Presa Inteligente - Sistemas Empotrados.
 * Subsistema principal (Java): muestra estadisticas y graficas de las
 * lecturas guardadas en la base de datos local MySQL.
 */
public class App {

    public static void main(String[] args) {
            SwingUtilities.invokeLater(() -> new VentanaPrincipal().setVisible(true));
    }
}
