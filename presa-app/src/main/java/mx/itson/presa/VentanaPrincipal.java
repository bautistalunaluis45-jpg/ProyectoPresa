package mx.itson.presa;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridLayout;
import java.sql.Timestamp;
import java.text.SimpleDateFormat;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Date;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JSpinner;
import javax.swing.JTabbedPane;
import javax.swing.SpinnerDateModel;
import javax.swing.SwingWorker;
import org.jfree.chart.ChartFactory;
import org.jfree.chart.ChartPanel;
import org.jfree.chart.JFreeChart;
import org.jfree.chart.axis.DateAxis;
import org.jfree.chart.plot.XYPlot;
import org.jfree.data.category.DefaultCategoryDataset;
import org.jfree.data.time.Second;
import org.jfree.data.time.TimeSeries;
import org.jfree.data.time.TimeSeriesCollection;

/**
 * Ventana principal: el usuario elige un periodo y se muestran
 * estadisticas y graficas de las lecturas de ese periodo.
 */
public class VentanaPrincipal extends JFrame {

    private final LecturaDAO dao = new LecturaDAO();

    private final JSpinner spDesde = crearSelectorFecha();
    private final JSpinner spHasta = crearSelectorFecha();
    private final JButton btnConsultar = new JButton("Consultar");

    private final JLabel lblTotal = new JLabel("-");
    private final JLabel lblNivel = new JLabel("-");
    private final JLabel lblTemp = new JLabel("-");
    private final JLabel lblDesague = new JLabel("-");
    private final JLabel lblTempAlta = new JLabel("-");

    private final ChartPanel panelNivel = new ChartPanel(null);
    private final ChartPanel panelTemp = new ChartPanel(null);
    private final ChartPanel panelEstados = new ChartPanel(null);

    public VentanaPrincipal() {
        super("Presa Inteligente - Estadísticas");
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setSize(1000, 700);
        setLocationRelativeTo(null);
        setLayout(new BorderLayout(10, 10));

        add(crearPanelPeriodo(), BorderLayout.NORTH);
        add(crearPanelGraficas(), BorderLayout.CENTER);
        add(crearPanelResumen(), BorderLayout.SOUTH);

        // Periodo inicial: la ultima hora
        ponerPeriodo(LocalDateTime.now().minusHours(1), LocalDateTime.now());
        consultar();
    }

    // ---------------- Construccion de la interfaz ----------------

    private JSpinner crearSelectorFecha() {
        JSpinner sp = new JSpinner(new SpinnerDateModel());
        sp.setEditor(new JSpinner.DateEditor(sp, "yyyy-MM-dd HH:mm"));
        return sp;
    }

    private JPanel crearPanelPeriodo() {
        JPanel p = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 8));
        p.setBorder(BorderFactory.createTitledBorder("Periodo a consultar"));

        JButton btnHora = new JButton("Última hora");
        JButton btnHoy = new JButton("Hoy");
        JButton btnSemana = new JButton("Últimos 7 días");

        btnHora.addActionListener(e -> {
            ponerPeriodo(LocalDateTime.now().minusHours(1), LocalDateTime.now());
            consultar();
        });
        btnHoy.addActionListener(e -> {
            ponerPeriodo(LocalDateTime.now().toLocalDate().atStartOfDay(), LocalDateTime.now());
            consultar();
        });
        btnSemana.addActionListener(e -> {
            ponerPeriodo(LocalDateTime.now().minusDays(7), LocalDateTime.now());
            consultar();
        });
        btnConsultar.addActionListener(e -> consultar());

        p.add(new JLabel("Desde:"));
        p.add(spDesde);
        p.add(new JLabel("Hasta:"));
        p.add(spHasta);
        p.add(btnConsultar);
        p.add(new JLabel("   Rápido:"));
        p.add(btnHora);
        p.add(btnHoy);
        p.add(btnSemana);
        return p;
    }

    private JTabbedPane crearPanelGraficas() {
        JTabbedPane tabs = new JTabbedPane();
        tabs.addTab("Nivel del agua", panelNivel);
        tabs.addTab("Temperatura", panelTemp);
        tabs.addTab("Estados del sistema", panelEstados);
        return tabs;
    }

    private JPanel crearPanelResumen() {
        JPanel p = new JPanel(new GridLayout(5, 2, 10, 4));
        p.setBorder(BorderFactory.createTitledBorder("Resumen del periodo"));
        agregarFila(p, "Lecturas registradas:", lblTotal);
        agregarFila(p, "Nivel (mín / máx / promedio):", lblNivel);
        agregarFila(p, "Temperatura (mín / máx / promedio):", lblTemp);
        agregarFila(p, "Desagüe (eventos / % del tiempo):", lblDesague);
        agregarFila(p, "Temperatura alta (eventos / % del tiempo):", lblTempAlta);
        return p;
    }

    private void agregarFila(JPanel p, String texto, JLabel valor) {
        p.add(new JLabel(texto));
        valor.setFont(valor.getFont().deriveFont(Font.BOLD));
        p.add(valor);
    }

    // ---------------- Logica ----------------

    private void ponerPeriodo(LocalDateTime desde, LocalDateTime hasta) {
        spDesde.setValue(aDate(desde));
        spHasta.setValue(aDate(hasta));
    }

    private void consultar() {
        LocalDateTime desde = aLocal((Date) spDesde.getValue());
        LocalDateTime hasta = aLocal((Date) spHasta.getValue());

        if (!desde.isBefore(hasta)) {
            JOptionPane.showMessageDialog(this,
                    "La fecha 'Desde' debe ser anterior a la fecha 'Hasta'.",
                    "Periodo inválido", JOptionPane.WARNING_MESSAGE);
            return;
        }

        btnConsultar.setEnabled(false);

        // La consulta se hace en segundo plano para no congelar la ventana
        new SwingWorker<List<Lectura>, Void>() {
            @Override
            protected List<Lectura> doInBackground() throws Exception {
                return dao.obtenerPorPeriodo(desde, hasta);
            }

            @Override
            protected void done() {
                btnConsultar.setEnabled(true);
                try {
                    mostrar(get());
                } catch (Exception ex) {
                    Throwable causa = ex.getCause() != null ? ex.getCause() : ex;
                    JOptionPane.showMessageDialog(VentanaPrincipal.this,
                            "No se pudo consultar la base de datos:\n" + causa.getMessage(),
                            "Error", JOptionPane.ERROR_MESSAGE);
                }
            }
        }.execute();
    }

    private void mostrar(List<Lectura> lecturas) {
        Estadisticas e = new Estadisticas(lecturas);

        lblTotal.setText(String.valueOf(e.total));
        lblNivel.setText(String.format("%.1f / %.1f / %.1f cm", e.nivelMin, e.nivelMax, e.nivelProm));
        lblTemp.setText(String.format("%.1f / %.1f / %.1f °C", e.tempMin, e.tempMax, e.tempProm));
        lblDesague.setText(String.format("%d eventos / %.1f %%",
                e.eventosDesague, e.porcentaje(e.lecturasDesague)));
        lblTempAlta.setText(String.format("%d eventos / %.1f %%",
                e.eventosTempAlta, e.porcentaje(e.lecturasTempAlta)));

        panelNivel.setChart(graficaTiempo(lecturas, true));
        panelTemp.setChart(graficaTiempo(lecturas, false));
        panelEstados.setChart(graficaEstados(e));

        if (lecturas.isEmpty()) {
            JOptionPane.showMessageDialog(this,
                    "No hay lecturas registradas en el periodo seleccionado.",
                    "Sin datos", JOptionPane.INFORMATION_MESSAGE);
        }
    }

    /** Grafica de linea del nivel o la temperatura a lo largo del tiempo. */
    private JFreeChart graficaTiempo(List<Lectura> lecturas, boolean esNivel) {
        String nombre = esNivel ? "Nivel (cm)" : "Temperatura (°C)";
        TimeSeries serie = new TimeSeries(nombre);
        for (Lectura l : lecturas) {
            serie.addOrUpdate(new Second(Timestamp.valueOf(l.fecha())),
                    esNivel ? l.nivel() : l.temperatura());
        }

        JFreeChart chart = ChartFactory.createTimeSeriesChart(
                esNivel ? "Nivel del agua" : "Temperatura del agua",
                "Fecha y hora", nombre,
                new TimeSeriesCollection(serie), false, true, false);

        XYPlot plot = chart.getXYPlot();
        plot.setBackgroundPaint(Color.WHITE);
        plot.setDomainGridlinePaint(Color.LIGHT_GRAY);
        plot.setRangeGridlinePaint(Color.LIGHT_GRAY);
        plot.getRenderer().setSeriesPaint(0, esNivel ? new Color(31, 78, 121) : new Color(216, 90, 48));
        ((DateAxis) plot.getDomainAxis()).setDateFormatOverride(new SimpleDateFormat("dd/MM HH:mm"));
        return chart;
    }

    /** Grafica de barras con el porcentaje del tiempo en cada estado. */
    private JFreeChart graficaEstados(Estadisticas e) {
        DefaultCategoryDataset ds = new DefaultCategoryDataset();
        ds.addValue(e.porcentaje(e.total - e.lecturasDesague), "Nivel", "Nivel normal");
        ds.addValue(e.porcentaje(e.lecturasDesague), "Nivel", "Desagüe");
        ds.addValue(e.porcentaje(e.total - e.lecturasTempAlta), "Temperatura", "Temperatura normal");
        ds.addValue(e.porcentaje(e.lecturasTempAlta), "Temperatura", "Temperatura alta");

        JFreeChart chart = ChartFactory.createBarChart(
                "Porcentaje del tiempo en cada estado", "Estado", "% del tiempo", ds);
        chart.getCategoryPlot().setBackgroundPaint(Color.WHITE);
        chart.getCategoryPlot().setRangeGridlinePaint(Color.LIGHT_GRAY);
        return chart;
    }

    // ---------------- Conversion de fechas ----------------

    private static Date aDate(LocalDateTime ldt) {
        return Date.from(ldt.atZone(ZoneId.systemDefault()).toInstant());
    }

    private static LocalDateTime aLocal(Date d) {
        return LocalDateTime.ofInstant(d.toInstant(), ZoneId.systemDefault());
    }
}
