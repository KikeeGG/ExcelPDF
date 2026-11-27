package com.horneando.facturas;

import java.math.BigDecimal;
import java.text.Normalizer;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Convierte el TEXTO de una factura (ya extraido del PDF) en un objeto Factura.
 * No depende de ninguna libreria, asi se puede probar facilmente.
 */
public class FacturaParser {

    private static final String NUM = "(-?\\d+(?:[.,]\\d+)?)";

    private static final Pattern FS = Pattern.compile("SIMPLIFICADA\\s+(\\S+)");
    private static final Pattern FECHA = Pattern.compile("Fecha\\s*:\\s*(\\d{2}/\\d{2}/\\d{4})");
    // Anclado al inicio de linea para no confundirlo con "N° ID: NIF:" de la cabecera
    private static final Pattern ID = Pattern.compile("^\\s*ID\\s*:\\s*(\\d{4}-\\d{2}-\\d+-\\d+)", Pattern.MULTILINE);
    private static final Pattern IMPORTE = Pattern.compile("Importe\\s*:\\s*" + NUM + "\\s*EUR");

    private static final Pattern T21 = Pattern.compile("Tipo general 21%\\s+" + NUM + "\\s+" + NUM + "\\s+" + NUM);
    private static final Pattern T10 = Pattern.compile("Tipo reducido 10%\\s+" + NUM + "\\s+" + NUM + "\\s+" + NUM);
    private static final Pattern T0 = Pattern.compile("Tipo 0%\\s+" + NUM + "\\s+" + NUM + "\\s+" + NUM);

    private static final Pattern BIZUM = Pattern.compile("Bizum\\s+\\d{1,2}/\\d{1,2}[^\\r\\n]*");
    private static final Pattern EMAIL = Pattern.compile("[\\w.+-]+@[\\w-]+(?:\\.[\\w-]+)+");
    // Pedido de WooCommerce: "Pedido 16729 <email o nombre del cliente>"
    private static final Pattern PEDIDO = Pattern.compile("Pedido\\s+\\d+[^\\r\\n]*");

    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    /** Interpreta una factura. Lanza IllegalArgumentException si falta algun dato imprescindible. */
    public static Factura parsear(String texto) {
        // PDFBox usa espacios "no separables" (U+00A0 y similares) que \s no reconoce: se pasan a espacio normal
        texto = texto.replaceAll("[\\u00A0\\u2007\\u202F\\u200B]", " ");
        String fs = obligatorio(FS, texto, "número de factura (SIMPLIFICADA ...)");
        LocalDate fecha = LocalDate.parse(obligatorio(FECHA, texto, "fecha"), FMT);
        String id = obligatorio(ID, texto, "ID");
        BigDecimal importe = dec(obligatorio(IMPORTE, texto, "importe"));

        BigDecimal t21 = BigDecimal.ZERO, b21 = BigDecimal.ZERO, i21 = BigDecimal.ZERO;
        BigDecimal t10 = BigDecimal.ZERO, b10 = BigDecimal.ZERO, i10 = BigDecimal.ZERO;
        BigDecimal t0 = BigDecimal.ZERO;

        // Las lineas "Tipo general/reducido" ya traen base, impuesto y total redondeados: se leen tal cual
        Matcher m = T21.matcher(texto);
        if (m.find()) { b21 = dec(m.group(1)); i21 = dec(m.group(2)); t21 = dec(m.group(3)); }
        m = T10.matcher(texto);
        if (m.find()) { b10 = dec(m.group(1)); i10 = dec(m.group(2)); t10 = dec(m.group(3)); }
        m = T0.matcher(texto);
        if (m.find()) { t0 = dec(m.group(3)); }

        BigDecimal suma = t21.add(t10).add(t0);
        if (suma.compareTo(importe) != 0) {
            throw new IllegalArgumentException("los desgloses de IVA (" + suma + ") no suman el importe (" + importe + ")");
        }

        // Canal y detalles: Bizum > Pedido WooCommerce > email (Stripe) > mostrador
        String canal, detalles;
        Matcher bz = BIZUM.matcher(texto);
        Matcher pd = PEDIDO.matcher(texto);
        Matcher em = EMAIL.matcher(texto);
        if (bz.find()) {
            canal = "Bizum";
            detalles = bz.group().trim();
        } else if (pd.find()) {
            canal = "Stripe - Woocommerce";
            detalles = pd.group().trim().replaceAll("\\s+", " ");
        } else if (em.find()) {
            canal = "Stripe";
            detalles = em.group();
        } else {
            canal = "mostrador";
            detalles = "";
        }

        return new Factura(fecha, id, fs, importe, t21, b21, i21, t10, b10, i10, t0,
                formacion(descripcion(texto)), canal, detalles);
    }

    /** Texto entre la cabecera "Descripción ..." y la linea "TOTAL ...". */
    static String descripcion(String texto) {
        List<String> lineas = new ArrayList<>();
        boolean dentro = false;
        for (String l : texto.split("\\R")) {
            String t = l.trim();
            if (!dentro) {
                if (sinAcentos(t).startsWith("Descripcion")) dentro = true;
                continue;
            }
            if (t.matches("TOTAL\\s+.*\\d.*")) break;
            lineas.add(t);
        }
        return String.join(" ", lineas);
    }

    static String formacion(String descripcion) {
        String d = sinAcentos(descripcion).toLowerCase();
        if (d.contains("suscripcion")) return "Suscripción online";
        if (d.contains("curso presencial")) return "Curso presencial";
        return "/";
    }

    private static String sinAcentos(String s) {
        return Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
    }

    private static String obligatorio(Pattern p, String texto, String nombre) {
        Matcher m = p.matcher(texto);
        if (!m.find()) throw new IllegalArgumentException("no se encontró " + nombre);
        return m.group(1);
    }

    private static BigDecimal dec(String s) {
        return new BigDecimal(s.replace(',', '.'));
    }
}