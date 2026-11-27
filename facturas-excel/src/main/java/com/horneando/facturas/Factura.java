package com.horneando.facturas;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Una factura simplificada ya interpretada. Los importes en 0 significan "no aplica". */
public record Factura(
        LocalDate fecha,
        String id,            // 2026-08-1-24
        String numeroFs,      // 2026-1-FS-1011
        BigDecimal importe,
        BigDecimal total21, BigDecimal base21, BigDecimal impuesto21,
        BigDecimal total10, BigDecimal base10, BigDecimal impuesto10,
        BigDecimal total0,
        String formacion,     // "/", "Suscripción online", "Curso presencial"
        String canal,         // mostrador, Stripe, Stripe - Woocommerce, Bizum
        String detalles,
        List<String> avisos) { // cosas raras a revisar (la factura SÍ se incluye)

    /** Numero final del ID (2026-08-1-24 -> 24), para ordenar. */
    public int ordenId() {
        String[] p = id.split("-");
        return Integer.parseInt(p[p.length - 1]);
    }
}
