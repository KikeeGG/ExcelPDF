package com.horneando.facturas;

import javax.swing.*;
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

    public VentanaPrincipal() {
        super("Facturas a Excel");
        setDefaultCloseOperation(EXIT_ON_CLOSE);

        log.setEditable(false);
        log.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        log.setText("Elige la carpeta con las facturas (o varios PDFs).\n");
        btnGenerar.setEnabled(false);

        btnElegir.addActionListener(e -> elegir());
        btnGenerar.addActionListener(e -> generar());

        JPanel botones = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 10));
        botones.add(btnElegir);
        botones.add(btnGenerar);

        add(botones, BorderLayout.NORTH);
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
        if (!sel.isEmpty()) {
            File primero = sel.get(0);
            ultimaCarpeta = primero.isDirectory() ? primero : primero.getParentFile();
        }
        btnElegir.setEnabled(false);
        btnGenerar.setEnabled(false);
        log.setText("Leyendo facturas…\n");

        new SwingWorker<Procesador.Resultado, Void>() {
            @Override protected Procesador.Resultado doInBackground() {
                return Procesador.leer(sel);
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
        facturas = res.facturas();
        StringBuilder sb = new StringBuilder();
        sb.append("Facturas leídas: ").append(facturas.size()).append("\n");
        if (!facturas.isEmpty()) {
            BigDecimal total = facturas.stream().map(Factura::importe).reduce(BigDecimal.ZERO, BigDecimal::add);
            sb.append("Total importe:   ").append(total).append(" €\n");
            sb.append("Del ").append(facturas.get(0).id()).append(" al ")
              .append(facturas.get(facturas.size() - 1).id()).append("\n");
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
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this,
                    "No se pudo guardar el Excel.\n¿Está abierto en Excel? Ciérralo e inténtalo de nuevo.\n\n" + ex.getMessage(),
                    "Error", JOptionPane.ERROR_MESSAGE);
        }
    }
}
