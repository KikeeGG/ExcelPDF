package com.horneando.facturas;

import org.apache.poi.hssf.usermodel.HSSFWorkbook;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.ss.util.CellReference;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** Genera el Excel mensual (.xls) como calco de la plantilla de agosto (formatos, bordes, colores, anchos). */
public class ExcelWriter {

    private static final String[] MESES = {"enero", "febrero", "marzo", "abril", "mayo", "junio", "julio",
            "agosto", "septiembre", "octubre", "noviembre", "diciembre"};

    // Los espacios delante de FORMACIÓN y CANAL DE VENTA son los del original
    private static final String[] CABECERA = {"FECHA", "ID", "Nº FS", "IMPORTE",
            "total al 21%", "base 21%", "Impuesto 21%",
            "Total al 10%", "Base 10%", "Impuesto 10%",
            "total 0%", " FORMACIÓN", " CANAL DE VENTA", "DETALLES"};

    private static final String EURO = "#,##0.00\\ [$€-C0A];[RED]\\-#,##0.00\\ [$€-C0A]";
    private static final String FECHA = "dd/mm/yy";
    private static final String TABS = "\t\t"; // el original los lleva delante de ID, Nº FS y DETALLES

    private static final int PRIMERA_FILA = 4; // indice 0-based (fila 5 de Excel)

    // Anchos del original (unidades de 1/256 de caracter), columnas A..O
    private static final int[] ANCHOS = {2957, 4617, 4361, 5129, 4287, 2957, 2957, 4963,
            2957, 2957, 4091, 2957, 8506, 6006, 14795};

    /** Mes mas frecuente entre las facturas (por si se cuela alguna de otro mes). */
    public static LocalDate mesDe(List<Factura> facturas) {
        Map<LocalDate, Long> cuenta = facturas.stream()
                .collect(Collectors.groupingBy(f -> f.fecha().withDayOfMonth(1), Collectors.counting()));
        return cuenta.entrySet().stream().max(Map.Entry.comparingByValue()).orElseThrow().getKey();
    }

    public static String nombreSugerido(List<Factura> facturas) {
        LocalDate mes = mesDe(facturas);
        return "ventas_en_tienda_" + MESES[mes.getMonthValue() - 1] + "_" + mes.getYear() + ".xls";
    }

    /** Fabrica y reutiliza estilos (el formato .xls tiene un limite de estilos distintos). */
    private static class Estilos {
        private final Workbook wb;
        private final Map<String, CellStyle> cache = new HashMap<>();

        Estilos(Workbook wb) { this.wb = wb; }

        /** bordes: cadena con las letras T(op) B(ottom) L(eft) R(ight) que llevan borde fino. */
        CellStyle get(String formato, HorizontalAlignment h, String bordes, Short relleno) {
            String clave = formato + "|" + h + "|" + bordes + "|" + relleno;
            return cache.computeIfAbsent(clave, k -> {
                CellStyle s = wb.createCellStyle();
                if (formato != null) s.setDataFormat(wb.createDataFormat().getFormat(formato));
                s.setAlignment(h);
                if (bordes.contains("T")) s.setBorderTop(BorderStyle.HAIR);
                if (bordes.contains("B")) s.setBorderBottom(BorderStyle.HAIR);
                if (bordes.contains("L")) s.setBorderLeft(BorderStyle.HAIR);
                if (bordes.contains("R")) s.setBorderRight(BorderStyle.HAIR);
                if (relleno != null) {
                    s.setFillForegroundColor(relleno);
                    s.setFillPattern(FillPatternType.SOLID_FOREGROUND);
                }
                return s;
            });
        }
    }

    public static void escribir(List<Factura> facturas, File destino) throws IOException {
        LocalDate mes = mesDe(facturas);
        String nombreMes = MESES[mes.getMonthValue() - 1];

        try (HSSFWorkbook wb = new HSSFWorkbook()) {
            Sheet hoja = wb.createSheet(nombreMes + " " + mes.getYear());
            Estilos est = new Estilos(wb);

            CellStyle sTitulo = est.get(null, HorizontalAlignment.LEFT, "", null);
            CellStyle sCabecera = est.get(null, HorizontalAlignment.CENTER, "TBLR", null);
            CellStyle sFecha = est.get(FECHA, HorizontalAlignment.CENTER, "TBLR", null);
            CellStyle sTextoSuelto = est.get(null, HorizontalAlignment.GENERAL, "", null);          // ID y Nº FS
            CellStyle sImporte = est.get(EURO, HorizontalAlignment.RIGHT, "TBLR", null);
            CellStyle sCentrado = est.get(null, HorizontalAlignment.CENTER, "TBLR", null);
            CellStyle sDetalles = est.get(null, HorizontalAlignment.GENERAL, "TBLR", null);
            CellStyle sCanalWoo = est.get(null, HorizontalAlignment.CENTER, "TBLR", IndexedColors.GOLD.getIndex());
            CellStyle sCanalBizum = est.get(null, HorizontalAlignment.CENTER, "TBLR", IndexedColors.WHITE.getIndex());

            // Titulo
            Row r1 = hoja.createRow(1);
            texto(r1, 1, "ventas " + nombreMes + " " + mes.getYear(), sTitulo);
            texto(r1, 3, "TODAS LAS VENTAS HAN SIDO A CLIENTES DE ESPAÑA", sTitulo);

            // Cabecera
            Row rc = hoja.createRow(3);
            for (int i = 0; i < CABECERA.length; i++) texto(rc, i + 1, CABECERA[i], sCabecera);

            // Facturas
            int fila = PRIMERA_FILA;
            for (Factura f : facturas) {
                Row r = hoja.createRow(fila++);
                Cell c = r.createCell(1);
                c.setCellValue(Date.from(f.fecha().atStartOfDay(ZoneId.systemDefault()).toInstant()));
                c.setCellStyle(sFecha);
                texto(r, 2, TABS + f.id(), sTextoSuelto);
                texto(r, 3, TABS + f.numeroFs(), sTextoSuelto);
                numero(r, 4, f.importe(), sImporte);
                numero(r, 5, f.total21(), sImporte);
                numero(r, 6, f.base21(), sImporte);
                numero(r, 7, f.impuesto21(), sImporte);
                numero(r, 8, f.total10(), sImporte);
                numero(r, 9, f.base10(), sImporte);
                numero(r, 10, f.impuesto10(), sImporte);
                numero(r, 11, f.total0(), sImporte);
                texto(r, 12, f.formacion(), sCentrado);
                CellStyle sCanal = switch (f.canal()) {
                    case "Stripe - Woocommerce" -> sCanalWoo;
                    case "Bizum" -> sCanalBizum;
                    default -> sCentrado;
                };
                texto(r, 13, f.canal(), sCanal);
                texto(r, 14, f.detalles().isEmpty() ? "" : TABS + f.detalles(), sDetalles);
            }
            int ultima = fila - 1;                 // indice 0-based de la ultima factura

            // El original deja una fila vacia con bordes justo debajo de la ultima factura
            Row vacia = hoja.createRow(fila);
            vacia.createCell(1).setCellStyle(sFecha);
            vacia.createCell(2).setCellStyle(sTextoSuelto);
            vacia.createCell(3).setCellStyle(sTextoSuelto);
            for (int col = 4; col <= 11; col++) vacia.createCell(col).setCellStyle(sImporte);
            vacia.createCell(12).setCellStyle(sCentrado);
            vacia.createCell(13).setCellStyle(sCentrado);
            vacia.createCell(14).setCellStyle(sDetalles);

            // Totales (formulas SUM, asi se recalculan si editas filas a mano)
            int filaEtiquetas = ultima + 3;
            int filaMedio = filaEtiquetas + 1;
            int filaTotales = filaEtiquetas + 2;
            String[] etiquetas = {"total venta mes:", "Al 21%", "base 21%", "Impuesto 21%",
                    "Al 10%", "Base 10%", "Impuesto 10%", "Iva 0"};
            Row re = hoja.createRow(filaEtiquetas);
            Row rm = hoja.createRow(filaMedio);
            Row rt = hoja.createRow(filaTotales);
            CellStyle sEtiquetaTotal = est.get(null, HorizontalAlignment.CENTER, "", null);
            CellStyle sEtiqueta = est.get(null, HorizontalAlignment.CENTER, "TLR", null);
            CellStyle sMedio = est.get(null, HorizontalAlignment.GENERAL, "LR", null);
            CellStyle sTotalMes = est.get(EURO, HorizontalAlignment.CENTER, "TBLR", null);
            CellStyle sTotal = est.get(EURO, HorizontalAlignment.CENTER, "BLR", null);
            for (int i = 0; i < etiquetas.length; i++) {
                int col = 4 + i;
                texto(re, col, etiquetas[i], i == 0 ? sEtiquetaTotal : sEtiqueta);
                if (i > 0) rm.createCell(col).setCellStyle(sMedio);
                String letra = CellReference.convertNumToColString(col);
                Cell c = rt.createCell(col);
                c.setCellFormula("SUM(" + letra + (PRIMERA_FILA + 1) + ":" + letra + (ultima + 1) + ")");
                c.setCellStyle(i == 0 ? sTotalMes : sTotal);
            }

            // Anchos, zoom y panel inmovilizado
            for (int i = 0; i < ANCHOS.length; i++) hoja.setColumnWidth(i, ANCHOS[i]);
            for (int i = ANCHOS.length; i < 30; i++) hoja.setColumnWidth(i, 2957);
            hoja.setZoom(90);
            hoja.createFreezePane(0, 4);

            // Guarda tambien el resultado de las formulas (asi se ven en cualquier visor)
            wb.getCreationHelper().createFormulaEvaluator().evaluateAll();
            wb.setForceFormulaRecalculation(true);

            try (FileOutputStream out = new FileOutputStream(destino)) {
                wb.write(out);
            }
        }
    }

    private static void texto(Row r, int col, String valor, CellStyle estilo) {
        Cell c = r.createCell(col);
        if (valor != null && !valor.isEmpty()) c.setCellValue(valor);
        c.setCellStyle(estilo);
    }

    /** Los importes a cero se dejan en blanco (con el formato aplicado), como en la plantilla. */
    private static void numero(Row r, int col, BigDecimal v, CellStyle estilo) {
        Cell c = r.createCell(col);
        if (v != null && v.signum() != 0) c.setCellValue(v.doubleValue());
        c.setCellStyle(estilo);
    }
}
