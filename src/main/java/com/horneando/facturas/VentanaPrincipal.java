package com.horneando.facturas;

import javax.swing.*;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.filechooser.FileNameExtensionFilter;
import java.awt.*;
import java.io.File;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;

/** Ventana sencilla: elegir carpeta o PDFs, revisar el resumen y generar el Excel. */
public class VentanaPrincipal extends JFrame {

    private final JTextArea log = new JTextArea();
    private final JButton btnElegir = new JButton("1. Elegir carpeta o PDFs…");
    private final JButton btnGenerar = new JButton("2. Generar Excel…");
    private List<Factura> facturas = List.of();
    private File ultimaCarpeta;

    // Nº FS del primer PDF del mes: se escribe a mano cada vez (no se guarda nada entre sesiones)
    private final JTextField txtFsEsperado = new JTextField(16);
    private Procesador.Resultado ultimoResultado; // para refrescar el resumen al escribir el Nº FS

    public VentanaPrincipal() {
        super("Facturas Robertini");
        setDefaultCloseOperation(EXIT_ON_CLOSE);

        // Logo de la ventana: src/main/resources/icono.png
        java.net.URL icono = getClass().getResource("/icono.png");
        if (icono != null) setIconImage(new ImageIcon(icono).getImage());

        log.setEditable(false);
        log.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        log.setText("Elige la carpeta con las facturas (o varios PDFs).\n");
        btnGenerar.setEnabled(false);

        btnElegir.addActionListener(e -> elegir());
        btnGenerar.addActionListener(e -> generar());

        JPanel botones = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 10));
        botones.add(btnElegir);
        botones.add(btnGenerar);

        txtFsEsperado.getDocument().addDocumentListener(new DocumentListener() {
            private void refrescar() { if (ultimoResultado != null) mostrar(ultimoResultado); }
            @Override public void insertUpdate(DocumentEvent e) { refrescar(); }
            @Override public void removeUpdate(DocumentEvent e) { refrescar(); }
            @Override public void changedUpdate(DocumentEvent e) { refrescar(); }
        });

        JPanel filaFs = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
        filaFs.add(new JLabel("Nº FS del primer PDF del mes:"));
        filaFs.add(txtFsEsperado);
        filaFs.add(new JLabel("(ej. 2026-1-FS-1041, o solo 1041)"));

        JPanel norte = new JPanel(new GridLayout(2, 1));
        norte.add(botones);
        norte.add(filaFs);

        add(norte, BorderLayout.NORTH);
        add(new JScrollPane(log), BorderLayout.CENTER);
        setSize(720, 460);
        setLocationRelativeTo(null);
    }

    private void elegir() {
        JFileChooser fc = new JFileChooser(ultimaCarpeta);
        fc.setDialogTitle("Selecciona la carpeta o los PDFs");
        fc.setFileSelectionMode(JFileChooser.FILES_AND_DIRECTORIES);
        fc.setMultiSelectionEnabled(true);
        fc.setFileFilter(new FileNameExtensionFilter("Carpetas y PDFs", "pdf"));
        if (fc.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) return;

        List<File> sel = Arrays.asList(fc.getSelectedFiles());
        if (sel.isEmpty() && fc.getSelectedFile() != null) sel = List.of(fc.getSelectedFile()); // si se escribió la ruta a mano
        final List<File> seleccion = sel;
        if (!sel.isEmpty()) {
            File primero = sel.get(0);
            ultimaCarpeta = primero.isDirectory() ? primero : primero.getParentFile();
        }
        btnElegir.setEnabled(false);
        btnGenerar.setEnabled(false);
        ultimoResultado = null;
        log.setText("Leyendo facturas…\n");

        new SwingWorker<Procesador.Resultado, Void>() {
            @Override protected Procesador.Resultado doInBackground() {
                return Procesador.leer(seleccion);
            }
            @Override protected void done() {
                btnElegir.setEnabled(true);
                try {
                    mostrar(get());
                } catch (Exception ex) {
                    log.setText("Error inesperado: " + ex.getMessage() + "\n");
                }
            }
        }.execute();
    }

    private void mostrar(Procesador.Resultado res) {
        ultimoResultado = res;
        facturas = res.facturas();
        StringBuilder sb = new StringBuilder();
        sb.append("Facturas leídas: ").append(facturas.size()).append("\n");
        if (!facturas.isEmpty()) {
            BigDecimal total = facturas.stream().map(Factura::importe).reduce(BigDecimal.ZERO, BigDecimal::add);
            sb.append("Total importe:   ").append(total).append(" €\n");
            sb.append("Del ").append(facturas.get(0).id()).append(" al ")
              .append(facturas.get(facturas.size() - 1).id()).append("\n");
            sb.append("Nº FS:           ").append(Procesador.primerFs(facturas)).append(" a ")
              .append(Procesador.ultimoFs(facturas)).append("\n");
            String esperado = txtFsEsperado.getText().trim();
            if (esperado.isEmpty()) {
                sb.append("Primer Nº FS: sin comprobar (escribe arriba el que esperas)\n");
            } else if (Procesador.coincideConPrimerFs(facturas, esperado)) {
                sb.append("Primer Nº FS: OK, empieza en ").append(Procesador.primerFs(facturas)).append(" como se esperaba\n");
            } else {
                sb.append("¡ATENCIÓN! El primer Nº FS es ").append(Procesador.primerFs(facturas))
                  .append(" y se esperaba ").append(esperado).append("\n");
            }
        }
        if (!res.excluidas().isEmpty()) {
            sb.append("\nNO INCLUIDAS en el Excel (no se han podido leer):\n");
            res.excluidas().forEach(a -> sb.append("  - ").append(a).append("\n"));
        }
        if (!res.revisar().isEmpty()) {
            sb.append("\nREVISAR (sí están en el Excel, pero hay algo raro):\n");
            res.revisar().forEach(a -> sb.append("  - ").append(a).append("\n"));
        }
        if (res.excluidas().isEmpty() && res.revisar().isEmpty() && !facturas.isEmpty()) {
            sb.append("\nSin avisos.\n");
        }
        log.setText(sb.toString());
        btnGenerar.setEnabled(!facturas.isEmpty());
    }

    private void generar() {
        String esperado = txtFsEsperado.getText().trim();
        String primero = Procesador.primerFs(facturas);
        if (esperado.isEmpty()) {
            int r = JOptionPane.showConfirmDialog(this,
                    "No has escrito el Nº FS con el que debe empezar el Excel (arriba),\n"
                    + "así que no se puede comprobar que no falten facturas.\n"
                    + "Este Excel empezaría en " + primero + ".\n\n¿Generar el Excel igualmente?",
                    "Primer Nº FS sin comprobar", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
            if (r != JOptionPane.YES_OPTION) return;
        } else if (!Procesador.coincideConPrimerFs(facturas, esperado)) {
            int r = JOptionPane.showConfirmDialog(this,
                    "El Excel empezaría en " + primero + " pero debería empezar en " + esperado + ".\n"
                    + "Puede que falten facturas del principio del mes, o que sobren del mes anterior.\n\n"
                    + "¿Generar el Excel igualmente?",
                    "El primer Nº FS no coincide", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
            if (r != JOptionPane.YES_OPTION) return;
        }

        JFileChooser fc = new JFileChooser(ultimaCarpeta);
        fc.setDialogTitle("Guardar Excel");
        fc.setSelectedFile(new File(ultimaCarpeta, ExcelWriter.nombreSugerido(facturas)));
        fc.setFileFilter(new FileNameExtensionFilter("Excel 97-2003 (.xls)", "xls"));
        if (fc.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) return;

        File destino = fc.getSelectedFile();
        if (!destino.getName().toLowerCase().endsWith(".xls")) {
            destino = new File(destino.getParentFile(), destino.getName() + ".xls");
        }
        if (destino.exists() && JOptionPane.showConfirmDialog(this,
                "El archivo ya existe. ¿Quieres sobrescribirlo?", "Confirmar",
                JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) return;

        try {
            ExcelWriter.escribir(facturas, destino);
            log.append("\nExcel guardado en:\n  " + destino.getAbsolutePath() + "\n");
            String ultimo = Procesador.ultimoFs(facturas);
            if (ultimo != null) {
                log.append("Último Nº FS de este Excel: " + ultimo
                        + ". El mes siguiente debería empezar en " + Procesador.siguienteFs(ultimo) + ".\n");
            }
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this,
                    "No se pudo guardar el Excel.\n¿Está abierto en Excel? Ciérralo e inténtalo de nuevo.\n\n" + ex.getMessage(),
                    "Error", JOptionPane.ERROR_MESSAGE);
        }
    }
}
