package com.horneando.facturas;

import javax.swing.*;
import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * Sin argumentos abre la ventana.
 * Por consola:  java -jar facturas-excel.jar carpeta_o_pdf [mas...] --salida ventas.xls
 */
public class App {

    public static void main(String[] args) throws Exception {
        if (args.length == 0) {
            try { UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName()); } catch (Exception ignored) {}
            SwingUtilities.invokeLater(() -> new VentanaPrincipal().setVisible(true));
            return;
        }

        List<File> entradas = new ArrayList<>();
        File salida = null;
        for (int i = 0; i < args.length; i++) {
            if (args[i].equals("--salida") && i + 1 < args.length) salida = new File(args[++i]);
            else entradas.add(new File(args[i]));
        }

        Procesador.Resultado res = Procesador.leer(entradas);
        res.excluidas().forEach(a -> System.err.println("NO INCLUIDA: " + a));
        res.revisar().forEach(a -> System.err.println("REVISAR: " + a));
        if (res.facturas().isEmpty()) {
            System.err.println("No se leyó ninguna factura.");
            System.exit(1);
        }
        if (salida == null) salida = new File(ExcelWriter.nombreSugerido(res.facturas()));
        ExcelWriter.escribir(res.facturas(), salida);
        System.out.println(res.facturas().size() + " facturas -> " + salida.getAbsolutePath());
    }
}
