package com.p3.ads.processor.metadata_generator;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.p3.ads.beans.metadata.AppProperties;
import com.p3.ads.beans.metadata.SchemaMetadata;
import com.p3.ads.beans.metadata.TableMetaData;
import lombok.extern.slf4j.Slf4j;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;

@Slf4j
public class SchemaFileWriter implements Closeable {

  private final Path schemaDir;
  private final String schemaName;
  private final SchemaMetadata schemaMeta;
  private final AppProperties appProperties;
  private final long maxBytes;
  private final ObjectMapper mapper;

  private BufferedWriter currentWriter;
  private File currentFile;
  private int fileIndex = 1;
  private boolean firstTableInFile = true;
  private int totalTables = 0;
  private long totalBytesWritten = 0;

  SchemaFileWriter(
      Path schemaDir,
      String schemaName,
      SchemaMetadata schemaMeta,
      AppProperties appProperties,
      long maxBytes,
      ObjectMapper mapper)
      throws IOException {
    this.schemaDir = schemaDir;
    this.schemaName = schemaName;
    this.schemaMeta = schemaMeta;
    this.appProperties = appProperties;
    this.maxBytes = maxBytes;
    this.mapper = mapper;
    openFile();
  }

  void writeTable(TableMetaData table) throws IOException {
    if (!firstTableInFile) {
      currentWriter.write(",");
      currentWriter.newLine();
    }
    // indent each table line for readability
    String tableJson = mapper.writeValueAsString(table);
    currentWriter.write("          " + tableJson);
    currentWriter.flush();
    firstTableInFile = false;
    totalTables++;

    if (currentFile.length() >= maxBytes) {
      log.info(
          "[{}] Size limit reached ({}MB) → rotating to file #{}",
          schemaName,
          maxBytes / (1024 * 1024),
          fileIndex + 1);
      closeFile();
      fileIndex++;
      openFile();
    }
  }

  private void openFile() throws IOException {
    String name = String.format("metadata_%s_%03d.json", schemaName, fileIndex);
    currentFile = schemaDir.resolve(name).toFile();
    currentWriter =
        new BufferedWriter(
            new OutputStreamWriter(new FileOutputStream(currentFile), StandardCharsets.UTF_8),
            64 * 1024);

    writeLine("{");
    writeLine("  \"metadata\": {");

    // ── applicationProperties — written only if provided ──────────────────
    if (appProperties != null) {
      writeLine("    \"applicationProperties\": {");
      writeLine("      \"system\": " + q(appProperties.getSystem()) + ",");
      writeLine("      \"subSystem\": " + toJsonArray(appProperties.getSubSystem()) + ",");
      writeLine("      \"version\": " + q(appProperties.getVersion()) + ",");
      writeLine("      \"cannedReports\": " + toJsonArray(appProperties.getCannedReports()));
      writeLine("    },");
    }

    writeLine("    \"schemas\": [");
    writeLine("      {");
    writeLine("        \"name\": " + q(schemaMeta.getName()) + ",");
    writeLine("        \"sourceName\": " + q(schemaMeta.getSourceName()) + ",");
    writeLine("        \"sourceDatabaseName\": " + q(schemaMeta.getSourceDatabaseName()) + ",");
    writeLine("        \"description\": " + q(schemaMeta.getDescription()) + ",");
    writeLine("        \"tableCount\": " + schemaMeta.getTableCount() + ",");
    writeLine("        \"fileIndex\": " + fileIndex + ",");
    writeLine("        \"tables\": [");

    firstTableInFile = true;
    log.info("[{}] Opened → {}", schemaName, name);
  }

  private void closeFile() throws IOException {
    if (currentWriter == null) return;
    currentWriter.newLine();
    writeLine("        ]"); // close tables
    writeLine("      }"); // close schema object
    writeLine("    ]"); // close schemas array
    writeLine("  }"); // close metadata object
    writeLine("}"); // close root
    currentWriter.flush();
    currentWriter.close();
    currentWriter = null;
    totalBytesWritten += currentFile.length();
    log.info(
        "[{}] Closed → {} | {}KB", schemaName, currentFile.getName(), currentFile.length() / 1024);
  }

  int getFileIndex() {
    return fileIndex;
  }

  long getTotalBytesWritten() {
    return totalBytesWritten;
  }

  @Override
  public void close() throws IOException {
    closeFile();
    log.info(
        "[{}] SchemaFileWriter done | tables={} files={} total={}KB",
        schemaName,
        totalTables,
        fileIndex,
        totalBytesWritten / 1024);
  }

  private void writeLine(String s) throws IOException {
    currentWriter.write(s);
    currentWriter.newLine();
  }

  // ── converts List<String> → JSON array string ─────────────────────────────
  private String toJsonArray(List<String> items) {
    if (items == null || items.isEmpty()) return "[]";
    StringBuilder sb = new StringBuilder("[");
    for (int i = 0; i < items.size(); i++) {
      sb.append("\n        ").append(q(items.get(i)));
      if (i < items.size() - 1) sb.append(",");
    }
    sb.append("\n      ]");
    return sb.toString();
  }

  private String q(String v) {
    return "\"" + (v == null ? "" : v.replace("\\", "\\\\").replace("\"", "\\\"")) + "\"";
  }
}
