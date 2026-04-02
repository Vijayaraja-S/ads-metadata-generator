package com.p3.ads.processor.metadata_generator;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.p3.ads.beans.metadata.*;
import java.io.*;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;

import lombok.extern.slf4j.Slf4j;
import org.jooq.*;

@Slf4j
public class SchemaFileWriter implements Closeable {

  private final Path schemaDir;
  private final String schemaName;
  private final SchemaMetadata schemaMeta;
  private final long maxBytes;
  private final ObjectMapper mapper;

  private BufferedWriter currentWriter;
  private File currentFile;
  private int fileIndex = 1;
  private boolean firstInFile = true;
  private int totalTables = 0;
  private long totalBytesWritten = 0;

  SchemaFileWriter(
      Path schemaDir,
      String schemaName,
      SchemaMetadata schemaMeta,
      long maxBytes,
      ObjectMapper mapper)
      throws IOException {
    this.schemaDir = schemaDir;
    this.schemaName = schemaName;
    this.schemaMeta = schemaMeta;
    this.maxBytes = maxBytes;
    this.mapper = mapper;
    openFile();
  }

  void writeTable(TableMetaData table) throws IOException {
    if (!firstInFile) {
      currentWriter.write(",");
      currentWriter.newLine();
    }
    currentWriter.write(mapper.writeValueAsString(table));
    currentWriter.flush();
    firstInFile = false;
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

  int getFileIndex() {
    return fileIndex;
  }

  long getTotalBytesWritten() {
    return totalBytesWritten;
  }

  private void openFile() throws IOException {
    String name = String.format("metadata_%s_%03d.json", schemaName, fileIndex);
    currentFile = schemaDir.resolve(name).toFile();
    currentWriter =
        new BufferedWriter(
            new OutputStreamWriter(new FileOutputStream(currentFile), StandardCharsets.UTF_8),
            64 * 1024); // 64KB buffer
    writeLine("{");
    writeLine("  \"schema\": {");
    writeLine("    \"name\": " + q(schemaMeta.getName()) + ",");
    writeLine("    \"sourceName\": " + q(schemaMeta.getSourceName()) + ",");
    writeLine("    \"tables\": [");
    firstInFile = true;
    log.info("[{}] Opened → {}", schemaName, name);
  }

  private void closeFile() throws IOException {
    if (currentWriter == null) return;
    currentWriter.newLine();
    writeLine("    ]"); // close tables
    writeLine("  }"); // close schema
    writeLine("}"); // close root
    currentWriter.flush();
    currentWriter.close();
    currentWriter = null;
    totalBytesWritten += currentFile.length();
    log.info(
        "[{}] Closed → {} | {}KB", schemaName, currentFile.getName(), currentFile.length() / 1024);
  }

  private void writeLine(String s) throws IOException {
    currentWriter.write(s);
    currentWriter.newLine();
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

  private String q(String v) {
    return "\"" + (v == null ? "" : v.replace("\\", "\\\\").replace("\"", "\\\"")) + "\"";
  }
}
