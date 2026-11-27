package com.horneando.facturas;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

/** Lee PDFs (sueltos o carpetas) y devuelve las facturas ordenadas, junto con los avisos encontrados. */
public class Procesador {

    public record Resultado(List<Factura> facturas, List<String> avisos) {}

    public static Resultado leer(List<File> entradas) {
        List<File> pdfs = new ArrayList<>();
        List<String> avisos = new ArrayList<>();

        for (File e : entradas) {
            if (e.isDirectory()) {
                try (Stream<Path> s = Files.walk(e.toPath())) {
                    s.filter(p -> p.toString().toLowerCase().endsWith(".pdf"))
                     .forEach(p -> pdfs.add(p.toFile()));
                } catch (IOException ex) {
                    avisos.add("No se pudo leer la carpeta " + e.getName() + ": " + ex.getMessage());
                }
            } else if (e.getName().toLowerCase().endsWith(".pdf")) {
                pdfs.add(e);
            }
        }

        List<Factura> facturas = new ArrayList<>();
        Set<String> ids = new HashSet<>();
        for (File pdf : pdfs) {
            try {
                Factura f = FacturaParser.parsear(PdfLector.leerTexto(pdf));
                if (!ids.add(f.id())) {
                    avisos.add(pdf.getName() + ": el ID " + f.id() + " está repetido, se ignora.");
                    continue;
                }
                facturas.add(f);
            } catch (Exception ex) {
                avisos.add(pdf.getName() + ": " + ex.getMessage());
            }
        }
        facturas.sort(Comparator.comparing(Factura::fecha).thenComparingInt(Factura::ordenId));
        return new Resultado(facturas, avisos);
    }
}
