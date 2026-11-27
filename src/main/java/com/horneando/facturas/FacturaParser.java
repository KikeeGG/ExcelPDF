package com.horneando.facturas;

import java.math.BigDecimal;
import java.text.Normalizer;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Convierte el TEXTO de una factura (ya extraido del PDF) en un objeto Factura.
 * No depende de ninguna libreria, asi se puede probar facilmente.
 *
 * Dos tipos de problema:
 *  - Error (IllegalArgumentException): no se puede interpretar; la factura NO se incluye.
 *  - Aviso (Factura.avisos): se interpreta, pero hay algo raro que conviene revisar.
 */
public class FacturaParser {

    private static final String NUM = "(-?\\d+(?:[.,]\\d+)?)";

    private static final Pattern DOCUMENTO = Pattern.compile("^\\s*([A-ZÁÉÍÓÚÑ][A-ZÁÉÍÓÚÑ ]+?)\\s+\\d{4}-\\d+-[A-Z]+-\\d+", Pattern.MULTILINE);
    private static final Pattern FS = Pattern.compile("SIMPLIFICADA\\s+(\\S+)");
    private static final Pattern FECHA = Pattern.compile("Fecha\\s*:\\s*(\\d{2}/\\d{2}/\\d{4})");
    // Anclado al inicio de linea para no confundirlo con "N° ID: NIF:" de la cabecera
    private static final Pattern ID = Pattern.compile("^\\s*ID\\s*:\\s*(\\d{4}-\\d{2}-\\d+-\\d+)", Pattern.MULTILINE);
    private static final Pattern IMPORTE = Pattern.compile("Importe\\s*:\\s*" + NUM + "\\s*EUR");
    private static final Pattern PAGINAS = Pattern.compile("Pagina\\s+\\d+\\s*/\\s*(\\d+)");

    private static final Pattern T21 = Pattern.compile("Tipo general 21%\\s+" + NUM + "\\s+" + NUM + "\\s+" + NUM);
    private static final Pattern T10 = Pattern.compile("Tipo reducido 10%\\s+" + NUM + "\\s+" + NUM + "\\s+" + NUM);
    private static final Pattern T0 = Pattern.compile("Tipo 0%\\s+" + NUM + "\\s+" + NUM + "\\s+" + NUM);

    // Todos los porcentajes que aparecen: "(21%)" en las lineas y "Tipo ... 4%" en el desglose
    private static final Pattern PORC_LINEA = Pattern.compile("\\((\\d+(?:[.,]\\d+)?)%\\)");
    private static final Pattern PORC_TIPO = Pattern.compile("^\\s*Tipo [^\\r\\n]*?(\\d+(?:[.,]\\d+)?)%", Pattern.MULTILINE);

    private static final Pattern BIZUM = Pattern.compile("Bizum\\s+\\d{1,2}/\\d{1,2}[^\\r\\n]*");
    private static final Pattern EMAIL = Pattern.compile("[\\w.+-]+@[\\w-]+(?:\\.[\\w-]+)+");
    // Pedido de WooCommerce: "Pedido 16729 <email o nombre del cliente>"
    private static final Pattern PEDIDO = Pattern.compile("Pedido\\s+\\d+[^\\r\\n]*");

    // Palabras que sugieren formacion y no estan reconocidas (se busca sin acentos y en minusculas)
    private static final Pattern PALABRAS_FORMACION =
            Pattern.compile("\\b(curso|taller|clase|clases|masterclass|workshop|formacion|online)\\b");

    // STRICT: una fecha imposible como 31/02/2026 se rechaza en lugar de convertirse en 28/02
    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("dd/MM/uuuu").withResolverStyle(ResolverStyle.STRICT);
    private static final Pattern FORMATO_FS = Pattern.compile("\\d{4}-\\d+-[A-Za-z]+-\\d+");
    private static final Pattern LINEA_IMPORTE = Pattern.compile("Importe\\s*:[^\\r\\n]*");

    /** Interpreta una factura. Lanza IllegalArgumentException si no se puede interpretar. */
    public static Factura parsear(String texto) {
        // PDFBox usa espacios "no separables" (U+00A0 y similares) que \s no reconoce: se pasan a espacio normal
        texto = texto.replaceAll("[\\u00A0\\u2007\\u202F\\u200B]", " ");

        comprobarTipoDocumento(texto);
        String fs = obligatorio(FS, texto, "número de factura (SIMPLIFICADA ...)");
        if (!FORMATO_FS.matcher(fs).matches()) {
            throw new IllegalArgumentException("número de factura con formato no reconocido: «" + fs + "»");
        }
        String textoFecha = obligatorio(FECHA, texto, "fecha");
        LocalDate fecha;
        try {
            fecha = LocalDate.parse(textoFecha, FMT);
        } catch (DateTimeParseException ex) {
            throw new IllegalArgumentException("fecha no válida: «" + textoFecha + "»");
        }
        String id = obligatorio(ID, texto, "ID");
        if (!IMPORTE.matcher(texto).find()) {
            Matcher linea = LINEA_IMPORTE.matcher(texto);
            throw new IllegalArgumentException(linea.find()
                    ? "importe con formato no reconocido: «" + linea.group().trim() + "» (¿separador de miles?)"
                    : "no se encontró importe");
        }
        BigDecimal importe = dec(obligatorio(IMPORTE, texto, "importe"));

        comprobarIvaContemplado(texto);

        BigDecimal t21 = BigDecimal.ZERO, b21 = BigDecimal.ZERO, i21 = BigDecimal.ZERO;
        BigDecimal t10 = BigDecimal.ZERO, b10 = BigDecimal.ZERO, i10 = BigDecimal.ZERO;
        BigDecimal t0 = BigDecimal.ZERO, b0 = BigDecimal.ZERO, i0 = BigDecimal.ZERO;

        // Las lineas "Tipo general/reducido" ya traen base, impuesto y total redondeados: se leen tal cual
        Matcher m = T21.matcher(texto);
        if (m.find()) { b21 = dec(m.group(1)); i21 = dec(m.group(2)); t21 = dec(m.group(3)); }
        m = T10.matcher(texto);
        if (m.find()) { b10 = dec(m.group(1)); i10 = dec(m.group(2)); t10 = dec(m.group(3)); }
        m = T0.matcher(texto);
        if (m.find()) { b0 = dec(m.group(1)); i0 = dec(m.group(2)); t0 = dec(m.group(3)); }

        BigDecimal suma = t21.add(t10).add(t0);
        if (suma.compareTo(importe) != 0) {
            throw new IllegalArgumentException("los desgloses de IVA (" + suma + ") no suman el importe (" + importe + ")");
        }

        // Canal y detalles: Bizum > Pedido WooCommerce > email (Stripe) > mostrador
        String canal, detalles;
        Matcher bz = BIZUM.matcher(texto);
        Matcher pd = PEDIDO.matcher(texto);
        Matcher em = EMAIL.matcher(texto);
        boolean hayBizum = bz.find();
        boolean hayPedido = pd.find();
        boolean hayEmail = em.find();
        if (hayBizum) {
            canal = "Bizum";
            detalles = bz.group().trim();
        } else if (hayPedido) {
            canal = "Stripe - Woocommerce";
            detalles = pd.group().trim().replaceAll("\\s+", " ");
        } else if (hayEmail) {
            canal = "Stripe";
            detalles = em.group();
        } else {
            canal = "mostrador";
            detalles = "";
        }

        String descripcion = descripcion(texto);
        String formacion = formacion(descripcion);

        // ---- Avisos: la factura se incluye, pero conviene revisarla ----
        List<String> avisos = new ArrayList<>();
        if (importe.signum() < 0 || t21.signum() < 0 || t10.signum() < 0 || t0.signum() < 0) {
            avisos.add("importe negativo (¿devolución o abono?)");
        }
        if (!cuadra(b21, i21, t21)) avisos.add("21%: base + impuesto no suman el total");
        if (!cuadra(b10, i10, t10)) avisos.add("10%: base + impuesto no suman el total");
        if (!cuadra(b0, i0, t0)) avisos.add("0%: base + impuesto no suman el total");
        if (t0.signum() != 0 && formacion.equals("/")) {
            avisos.add("IVA 0% pero FORMACIÓN no reconocida: ¿curso o servicio nuevo?");
        }
        if (formacion.equals("Curso presencial") && t0.signum() == 0) {
            avisos.add("«Curso presencial» con IVA (lo normal es exento)");
        }
        if (formacion.equals("/")) {
            Matcher pf = PALABRAS_FORMACION.matcher(sinAcentos(descripcion).toLowerCase());
            if (pf.find()) {
                avisos.add("la descripción menciona «" + pf.group() + "» pero FORMACIÓN queda en «/»");
            }
        }
        if (hayBizum && (hayPedido || hayEmail)) {
            avisos.add("contiene Bizum y también email/pedido: se ha tomado como Bizum");
        }
        Matcher pg = PAGINAS.matcher(texto);
        if (pg.find() && Integer.parseInt(pg.group(1)) > 1) {
            avisos.add("factura de " + pg.group(1) + " páginas (revisa que no falte ninguna línea)");
        }

        return new Factura(fecha, id, fs, importe, t21, b21, i21, t10, b10, i10, t0,
                formacion, canal, detalles, List.copyOf(avisos));
    }

    /** Si no es una factura simplificada, el mensaje dice que tipo de documento parece (abono, factura...). */
    private static void comprobarTipoDocumento(String texto) {
        if (FS.matcher(texto).find()) return;
        Matcher d = DOCUMENTO.matcher(texto);
        if (d.find()) {
            throw new IllegalArgumentException("tipo de documento no soportado: «" + d.group(1).trim()
                    + "» (solo se leen facturas SIMPLIFICADAS)");
        }
        throw new IllegalArgumentException("no se encontró número de factura (SIMPLIFICADA ...)");
    }

    /** Solo se admiten 21%, 10% y 0%: cualquier otro tipo no tiene columna en el Excel. */
    private static void comprobarIvaContemplado(String texto) {
        Set<String> raros = new LinkedHashSet<>();
        for (Pattern p : new Pattern[]{PORC_LINEA, PORC_TIPO}) {
            Matcher m = p.matcher(texto);
            while (m.find()) {
                BigDecimal v = dec(m.group(1));
                if (v.compareTo(new BigDecimal("21")) != 0 && v.compareTo(new BigDecimal("10")) != 0
                        && v.signum() != 0) {
                    raros.add(m.group(1));
                }
            }
        }
        if (!raros.isEmpty()) {
            throw new IllegalArgumentException("IVA al " + String.join("%, ", raros)
                    + "% no contemplado (solo hay columnas para 21%, 10% y 0%)");
        }
    }

    private static boolean cuadra(BigDecimal base, BigDecimal impuesto, BigDecimal total) {
        return base.add(impuesto).subtract(total).abs().compareTo(new BigDecimal("0.011")) <= 0;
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
