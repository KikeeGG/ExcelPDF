package com.horneando.facturas;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.YearMonth;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Lee PDFs (sueltos o carpetas) y devuelve las facturas ordenadas.
 *  - excluidas: PDFs que no se han podido leer (NO estan en el Excel).
 *  - revisar:   cosas raras en facturas que SI estan en el Excel.
 */
public class Procesador {

    public record Resultado(List<Factura> facturas, List<String> excluidas, List<String> revisar) {}

    private static final Pattern FS_NUM = Pattern.compile("^(.*?)(\\d+)$");

    public static Resultado leer(List<File> entradas) {
        List<File> pdfs = new ArrayList<>();
        List<String> excluidas = new ArrayList<>();

        for (File e : entradas) {
            if (e.isDirectory()) {
                try (Stream<Path> s = Files.walk(e.toPath())) {
                    s.filter(p -> p.toString().toLowerCase().endsWith(".pdf"))
                     .forEach(p -> pdfs.add(p.toFile()));
                } catch (IOException ex) {
                    excluidas.add("No se pudo leer la carpeta " + e.getName() + ": " + ex.getMessage());
                }
            } else if (e.getName().toLowerCase().endsWith(".pdf")) {
                pdfs.add(e);
            }
        }

        List<Factura> facturas = new ArrayList<>();
        Set<String> ids = new HashSet<>();
        Set<String> fsVistos = new HashSet<>();
        Set<String> rutas = new HashSet<>();
        for (File pdf : pdfs) {
            // Si se elige una carpeta y una subcarpeta (o el mismo fichero dos veces) no se lee dos veces
            try {
                if (!rutas.add(pdf.getCanonicalPath())) continue;
            } catch (IOException ex) {
                // si no se puede resolver la ruta, se lee igualmente
            }
            try {
                Factura f = FacturaParser.parsear(PdfLector.leerTexto(pdf));
                if (!ids.add(f.id())) {
                    excluidas.add(pdf.getName() + ": el ID " + f.id() + " está repetido, se ignora.");
                    continue;
                }
                if (!fsVistos.add(f.numeroFs())) {
                    excluidas.add(pdf.getName() + ": el Nº FS " + f.numeroFs() + " ya está en otra factura, se ignora.");
                    ids.remove(f.id());
                    continue;
                }
                facturas.add(f);
            } catch (Exception ex) {
                excluidas.add(pdf.getName() + ": " + ex.getMessage());
            }
        }
        facturas.sort(Comparator.comparing(Factura::fecha).thenComparingInt(Factura::ordenId));

        return new Resultado(facturas, excluidas, revisar(facturas));
    }

    /** Avisos de cada factura + comprobaciones del conjunto (huecos, varios meses). */
    static List<String> revisar(List<Factura> facturas) {
        List<String> r = new ArrayList<>();
        if (facturas.isEmpty()) return r;

        for (Factura f : facturas) {
            for (String a : f.avisos()) r.add(f.id() + ": " + a);
        }

        // Huecos en la numeracion. ID: la serie debe empezar en 1. Nº FS: solo entre la primera y la ultima.
        Map<String, TreeSet<Integer>> idsPorSerie = new TreeMap<>();
        Map<String, TreeSet<Integer>> fsPorSerie = new TreeMap<>();
        for (Factura f : facturas) {
            agrupar(idsPorSerie, f.id(), "-");
            Matcher m = FS_NUM.matcher(f.numeroFs());
            if (m.matches()) {
                fsPorSerie.computeIfAbsent(m.group(1), k -> new TreeSet<>()).add(Integer.parseInt(m.group(2)));
            }
        }
        idsPorSerie.forEach((serie, nums) -> {
            String faltan = huecos(nums, 1);
            if (!faltan.isEmpty()) r.add("Serie de ID " + serie + ": faltan los números " + faltan);
        });
        fsPorSerie.forEach((serie, nums) -> {
            String faltan = huecos(nums, nums.first());
            if (!faltan.isEmpty()) r.add("Nº FS " + serie + "…: faltan los números " + faltan);
        });

        // Varios meses en el mismo lote
        Map<YearMonth, Integer> meses = new TreeMap<>();
        for (Factura f : facturas) meses.merge(YearMonth.from(f.fecha()), 1, Integer::sum);
        if (meses.size() > 1) {
            List<String> partes = new ArrayList<>();
            meses.forEach((ym, n) -> partes.add(
                    ym.getMonth().getDisplayName(TextStyle.FULL, Locale.forLanguageTag("es")) + " " + ym.getYear() + ": " + n));
            r.add("Hay facturas de varios meses (" + String.join(", ", partes)
                    + "). El Excel se nombra con el mes más frecuente.");
        }
        return r;
    }

    /** Nº FS con el numero mas bajo del lote, p. ej. "2026-1-FS-1041" (null si no hay facturas). */
    public static String primerFs(List<Factura> facturas) {
        return facturas.stream().map(Factura::numeroFs).filter(x -> FS_NUM.matcher(x).matches())
                .min(Comparator.comparingInt(Procesador::numeroDeFs)).orElse(null);
    }

    /** Nº FS con el numero mas alto del lote (null si no hay facturas). */
    public static String ultimoFs(List<Factura> facturas) {
        return facturas.stream().map(Factura::numeroFs).filter(x -> FS_NUM.matcher(x).matches())
                .max(Comparator.comparingInt(Procesador::numeroDeFs)).orElse(null);
    }

    /** true si 'esperado' es el primer Nº FS del lote: texto completo ("2026-1-FS-1041") o solo el numero ("1041"). */
    public static boolean coincideConPrimerFs(List<Factura> facturas, String esperado) {
        String primero = primerFs(facturas);
        if (primero == null || esperado == null) return false;
        esperado = esperado.trim();
        if (esperado.matches("\\d+")) return numeroDeFs(primero) == Integer.parseInt(esperado);
        return esperado.equals(primero);
    }

    /** "2026-1-FS-1040" -> "2026-1-FS-1041". */
    public static String siguienteFs(String fs) {
        Matcher m = FS_NUM.matcher(fs);
        if (!m.matches()) throw new IllegalArgumentException("Nº FS no reconocido: " + fs);
        return m.group(1) + (Integer.parseInt(m.group(2)) + 1);
    }

    private static int numeroDeFs(String fs) {
        Matcher m = FS_NUM.matcher(fs);
        m.matches();
        return Integer.parseInt(m.group(2));
    }

    private static void agrupar(Map<String, TreeSet<Integer>> mapa, String id, String sep) {
        int i = id.lastIndexOf(sep);
        mapa.computeIfAbsent(id.substring(0, i), k -> new TreeSet<>()).add(Integer.parseInt(id.substring(i + 1)));
    }

    /** Numeros que faltan entre 'desde' y el maximo, agrupados en rangos: "7, 12–14". */
    static String huecos(TreeSet<Integer> nums, int desde) {
        List<String> partes = new ArrayList<>();
        int max = nums.last();
        int n = desde;
        while (n <= max) {
            if (nums.contains(n)) { n++; continue; }
            int ini = n;
            while (n <= max && !nums.contains(n)) n++;
            partes.add(n - 1 == ini ? String.valueOf(ini) : ini + "–" + (n - 1));
        }
        return String.join(", ", partes);
    }
}
