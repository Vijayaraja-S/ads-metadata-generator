package com.p3.ads.processor.report_generator;

import com.itextpdf.kernel.colors.ColorConstants;
import com.itextpdf.kernel.pdf.PdfDocument;
import com.itextpdf.kernel.pdf.PdfWriter;
import com.itextpdf.layout.Document;
import com.itextpdf.layout.element.*;
import com.itextpdf.layout.properties.TextAlignment;
import com.itextpdf.layout.properties.UnitValue;
import lombok.extern.slf4j.Slf4j;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

@Slf4j
public class ReportWriter {

  private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss");

  public static void write(GenerationReport report, String outputDirectory) {
//    writeTextReport(report, outputDirectory);
    writePdfReport(report, outputDirectory);
  }

  // ── text report ───────────────────────────────────────────────────────────
  private static void writeTextReport(GenerationReport report, String outputDirectory) {
    String fileName = "metadata_report_" + LocalDateTime.now().format(FMT) + ".txt";
    Path path = Paths.get(outputDirectory, fileName);
    try (BufferedWriter writer = new BufferedWriter(
        new OutputStreamWriter(new FileOutputStream(path.toFile()), StandardCharsets.UTF_8))) {
      writer.write(report.buildTextReport());
      writer.flush();
      log.info("Text report written → {}", path);
    } catch (IOException e) {
      log.error("Failed to write text report", e);
    }
  }

  // ── PDF report ────────────────────────────────────────────────────────────
  private static void writePdfReport(GenerationReport report, String outputDirectory) {
    String fileName = "metadata_report_" + LocalDateTime.now().format(FMT) + ".pdf";
    Path path = Paths.get(outputDirectory, fileName);
    try (PdfWriter pdfWriter = new PdfWriter(path.toFile());
         PdfDocument pdfDoc  = new PdfDocument(pdfWriter);
         Document    doc     = new Document(pdfDoc)) {

      // title
      doc.add(new Paragraph("ADS Metadata Extraction Report")
          .setFontSize(18).setBold()
          .setTextAlignment(TextAlignment.CENTER)
          .setMarginBottom(20));

      // summary table
      doc.add(new Paragraph("Summary").setFontSize(13).setBold().setMarginBottom(5));
      Table summaryTable = new Table(UnitValue.createPercentArray(new float[]{40, 60}))
          .setWidth(UnitValue.createPercentValue(100));

      addSummaryRow(summaryTable, "Datasource ID",    report.getDatasourceId());
      addSummaryRow(summaryTable, "Status",           report.getStatus().name());
      addSummaryRow(summaryTable, "Start Time",       report.getStartTime() != null ? report.getStartTime().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")) : "N/A");
      addSummaryRow(summaryTable, "End Time",         report.getEndTime()   != null ? report.getEndTime().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"))   : "N/A");
      addSummaryRow(summaryTable, "Total Tables",     String.valueOf(report.getTotalTables().get()));
      addSummaryRow(summaryTable, "Processed Tables", String.valueOf(report.getProcessedTables().get()));
      addSummaryRow(summaryTable, "Failed Tables",    String.valueOf(report.getFailedTables().get()));
      addSummaryRow(summaryTable, "Files Generated",  String.valueOf(report.getTotalFiles().get()));
      doc.add(summaryTable);

      // schema breakdown
      doc.add(new Paragraph("Schema Breakdown").setFontSize(13).setBold()
          .setMarginTop(15).setMarginBottom(5));

      Table schemaTable = new Table(UnitValue.createPercentArray(new float[]{25, 15, 12, 12, 18, 18}))
          .setWidth(UnitValue.createPercentValue(100));

      // header
      for (String h : new String[]{"Schema", "Status", "Tables", "Failed", "Size", "Duration"}) {
        schemaTable.addHeaderCell(new Cell().add(new Paragraph(h).setBold().setFontSize(9))
            .setBackgroundColor(ColorConstants.LIGHT_GRAY));
      }

      for (GenerationReport.SchemaReport sr : report.getSchemaReports()) {
        schemaTable.addCell(cell(sr.getSchemaName()));
        schemaTable.addCell(cell(sr.getStatus().name()));
        schemaTable.addCell(cell(String.valueOf(sr.getTableCount())));
        schemaTable.addCell(cell(String.valueOf(sr.getFailedCount())));
        schemaTable.addCell(cell(formatBytes(sr.getTotalSizeBytes())));
        schemaTable.addCell(cell(formatMs(sr.getDurationMs())));
      }
      doc.add(schemaTable);

      // errors
      if (!report.getErrors().isEmpty()) {
        doc.add(new Paragraph("Errors").setFontSize(13).setBold()
            .setMarginTop(15).setMarginBottom(5));
        report.getErrors().forEach(e ->
            doc.add(new Paragraph("• " + e).setFontSize(9)
                .setFontColor(ColorConstants.RED)));
      }

      log.info("PDF report written → {}", path);
    } catch (Exception e) {
      log.error("Failed to write PDF report", e);
    }
  }

  private static void addSummaryRow(Table t, String key, String value) {
    t.addCell(new Cell().add(new Paragraph(key).setBold().setFontSize(9)));
    t.addCell(new Cell().add(new Paragraph(value).setFontSize(9)));
  }

  private static Cell cell(String v) {
    return new Cell().add(new Paragraph(v != null ? v : "").setFontSize(9));
  }

  private static String formatBytes(long b) {
    if (b < 1024)             return b + " B";
    if (b < 1024 * 1024)     return String.format("%.1f KB", b / 1024.0);
    if (b < 1024L*1024*1024) return String.format("%.1f MB", b / (1024.0*1024));
    return String.format("%.2f GB", b / (1024.0*1024*1024));
  }

  private static String formatMs(long ms) {
    if (ms < 1000)      return ms + "ms";
    if (ms < 60_000)    return String.format("%.1fs", ms / 1000.0);
    return String.format("%dm %ds", ms / 60000, (ms % 60000) / 1000);
  }
}