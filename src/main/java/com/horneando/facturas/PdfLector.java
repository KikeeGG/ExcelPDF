package com.horneando.facturas;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;

import java.io.File;
import java.io.IOException;

/** Extrae el texto de un PDF con Apache PDFBox. */
public class PdfLector {

    public static String leerTexto(File pdf) throws IOException {
        try (PDDocument doc = Loader.loadPDF(pdf)) {
            PDFTextStripper stripper = new PDFTextStripper();
            stripper.setSortByPosition(true); // mantiene cada fila de la tabla en una sola linea
            return stripper.getText(doc);
        }
    }
}
