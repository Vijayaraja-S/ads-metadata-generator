package com.p3.ads.processor.metadata_generator;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.p3.ads.beans.input.InputBean;
import com.p3.ads.beans.input.MetadataScope;
import com.p3.ads.beans.metadata.*;
import com.p3.ads.processor.connection_manager.ConnectionPoolManager;
import com.p3.ads.processor.report_generator.GenerationReport;
import com.p3.ads.processor.report_generator.ReportWriter;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.jooq.*;
import org.jooq.Record;
import org.jooq.impl.DSL;

@Slf4j
public class MetadataGenerator {

  private static final String T_SCHEMA = "preanalysis_schema";

  private static final int WORKER_THREADS = Runtime.getRuntime().availableProcessors();

  private final InputBean inputBean;
  private final ConnectionPoolManager poolManager;
  private final ObjectMapper objectMapper;
  private final long maxFileSizeBytes;
  private final GenerationReport report;

  public MetadataGenerator(InputBean inputBean, ConnectionPoolManager poolManager) {
    this.inputBean = inputBean;
    this.poolManager = poolManager;
    this.maxFileSizeBytes = (long) inputBean.getPerMetadataFileSize() * 1024 * 1024;
    this.objectMapper = new ObjectMapper().setSerializationInclusion(JsonInclude.Include.NON_NULL);
    this.report = new GenerationReport(inputBean.getDatasourceId());
  }

  // ── entry point ───────────────────────────────────────────────────────────
  public GenerationReport generate() {
    String datasourceId = inputBean.getDatasourceId();
    startedLog();
    boolean hasErrors = false;

    try {
      DSLContext masterDsl = poolManager.getDslContext();
      Result<Record> schemas = fetchSchemas(masterDsl, datasourceId);

      if (schemas.isEmpty()) {
        log.warn("No schemas found for datasourceId={}", datasourceId);
        report.complete(false);
        writeReport();
        return report;
      }

      report.getTotalTables().set(0L);

      for (Record schemaRecord : schemas) {
        SchemaMetadataHandler schemaMetadataHandler =
            new SchemaMetadataHandler(
                inputBean, poolManager, objectMapper, maxFileSizeBytes, report);
        boolean schemaFailed =
            schemaMetadataHandler.processSchema(schemaRecord, datasourceId, masterDsl);
        if (schemaFailed) hasErrors = true;
      }

    } catch (Exception e) {
      String schemaName = inputBean.getConnectionDetails().getSchema();
      String database = inputBean.getConnectionDetails().getDatabase();
      log.error(
          "Fatal error during generation :database = {} , schemaName = {}",
          database,
          schemaName,
          e);
      report.addError(
          "Fatal error during generation :database = "
              + database
              + " , schemaName = "
              + schemaName
              + "\n"
              + e.getMessage());
      hasErrors = true;
    }
    report.complete(hasErrors);
    writeReport();
    completedLog();

    return report;
  }

  private Result<Record> fetchSchemas(DSLContext dsl, String datasourceId) {
    Result<Record> schemas =
        dsl.select().from(T_SCHEMA).where(DSL.field("datasource_id").eq(datasourceId)).fetch();
    MetadataScope scope = inputBean.getMetadataScope();
    if (scope == MetadataScope.ALL_SCHEMAS) {
      return schemas;
    }

    Set<String> requested = requiredSchemas(scope);
    Set<String> existingIgnoreCase =
        schemas.stream()
            .map(r -> r.get("schema_name", String.class))
            .filter(Objects::nonNull)
            .map(String::toLowerCase)
            .collect(Collectors.toSet());

    for (String schemaName : requested) {
      if (!existingIgnoreCase.contains(schemaName.toLowerCase())) {
        throw new IllegalArgumentException("Schema '" + schemaName + "' not found in datasource");
      }
    }

    schemas.removeIf(
        record -> {
          String schemaName = record.get("schema_name", String.class);
          return schemaName == null
              || requested.stream().noneMatch(req -> req.equalsIgnoreCase(schemaName));
        });

    return schemas;
  }

  private HashSet<String> requiredSchemas(MetadataScope scope) {
    return (scope == MetadataScope.SELECTED_SCHEMAS)
        ? new HashSet<>(inputBean.getSchemas())
        : new HashSet<>(inputBean.getSchemaTablesMap().keySet());
  }

  private void writeReport() {
    ReportWriter.write(report, inputBean.getOutputDirectory());
  }

  private void completedLog() {
    log.info("╔══════════════════════════════════════════════════════════════╗");
    log.info("║           Metadata Generation Complete                       ║");
    log.info("╠══════════════════════════════════════════════════════════════╣");

    log.info(String.format("║  %-12s : %-44s ║ ", "Status", report.getStatus()));
    log.info(String.format("║  %-12s : %-44s ║ ", "Processed", report.getProcessedTables().get()));
    log.info(String.format("║  %-12s : %-44s ║ ", "Failed", report.getFailedTables().get()));
    log.info(String.format("║  %-12s : %-44s ║ ", "Files", report.getTotalFiles().get()));

    log.info("╚══════════════════════════════════════════════════════════════╝");
  }

  private void startedLog() {
    String id = inputBean.getDatasourceId();

    String masked = id.replaceAll("(?<=.{8}).(?=.{8})", "*");
    log.info("╔══════════════════════════════════════════════════════════════╗");
    log.info("║           Metadata Generation Started                        ║");
    log.info("╠══════════════════════════════════════════════════════════════╣");

    log.info(String.format("║  %-12s : %-44s ║ ", "datasourceId", masked));
    log.info(String.format("║  %-12s : %-44s ║ ", "scope", inputBean.getMetadataScope()));
    log.info(String.format("║  %-12s : %-44s ║ ", "workers", WORKER_THREADS));
    log.info(
        String.format(
            "║  %-12s : %-44s ║ ", "fileSize", inputBean.getPerMetadataFileSize() + " MB"));

    log.info("╚══════════════════════════════════════════════════════════════╝");
  }
}
