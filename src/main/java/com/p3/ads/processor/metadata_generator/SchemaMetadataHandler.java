package com.p3.ads.processor.metadata_generator;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.p3.ads.beans.input.InputBean;
import com.p3.ads.beans.input.MetadataScope;
import com.p3.ads.beans.metadata.*;
import com.p3.ads.beans.metadata.ColumnMetaData;
import com.p3.ads.beans.metadata.RelationshipMetaData;
import com.p3.ads.beans.metadata.SchemaMetadata;
import com.p3.ads.beans.metadata.TableMetaData;
import com.p3.ads.beans.metadata.enums.ArchonDataCategory;
import com.p3.ads.beans.metadata.enums.ColumnOrigin;
import com.p3.ads.processor.connection_manager.ConnectionPoolManager;
import com.p3.ads.processor.report_generator.GenerationReport;
import java.io.*;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.*;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.jooq.impl.DSL;

@Slf4j
public class SchemaMetadataHandler {

  private static final String T_TABLE = "preanalysis_table";
  private static final String T_COLUMN = "preanalysis_column";
  private static final String T_RELATION = "preanalysis_relations";
  private static final String T_RELATION_JOINS = "pre_analysis_relation_model_relations_list";
  private static final String T_SCHEMA = "preanalysis_schema";

  private static final int TABLE_FETCH_BATCH = 500;
  private static final int COLUMN_FETCH_BATCH = 1000;
  private static final int WORKER_THREADS = Runtime.getRuntime().availableProcessors();
  private static final int QUEUE_CAPACITY = 200;

  private static final TableMetaData POISON =
      TableMetaData.builder().sourceName("__POISON__").build();
  private static final String SENTINEL_KEY = "__SENTINEL__";

  private final InputBean inputBean;
  private final ConnectionPoolManager poolManager;
  private final ObjectMapper objectMapper;
  private final long maxFileSizeBytes;
  private final GenerationReport report;
  private final AppProperties appProperties = new AppProperties();

  public SchemaMetadataHandler(
      InputBean inputBean,
      ConnectionPoolManager poolManager,
      ObjectMapper objectMapper,
      long maxFileSizeBytes,
      GenerationReport report) {
    this.inputBean = inputBean;
    this.poolManager = poolManager;
    this.objectMapper = objectMapper;
    this.maxFileSizeBytes = maxFileSizeBytes;
    this.report = report;
  }

  boolean processSchema(org.jooq.Record schemaRecord, String datasourceId, DSLContext masterDsl) {
    String schemaId = schemaRecord.get("id", String.class);
    String schemaName = schemaRecord.get("schema_name", String.class);
    long schemaStart = System.currentTimeMillis();

    log.info("[{}] ── Schema started ──", schemaName);

    Path schemaDir = Paths.get(inputBean.getOutputDirectory(), sanitize(schemaName));
    boolean schemaHasError = false;
    ExecutorService workerPool = null;

    // track schema-level metrics
    AtomicLong schemaTables = new AtomicLong();
    AtomicLong schemaFailed = new AtomicLong();
    AtomicLong schemaFiles = new AtomicLong();
    AtomicLong schemaBytes = new AtomicLong();
    AtomicBoolean fatalError = new AtomicBoolean(false);

    try {
      Files.createDirectories(schemaDir);
      long tableCount = getTableCount(masterDsl, schemaId, schemaName);
      SchemaMetadata schemaMeta =
          SchemaMetadata.builder()
              .name(schemaRecord.get("archon_formatted_schema_name", String.class))
              .sourceName(schemaName)
              .tableCount(tableCount)
              .description(schemaRecord.get("description", String.class))
              .build();

      BlockingQueue<org.jooq.Record> tableQueue = new LinkedBlockingQueue<>(QUEUE_CAPACITY);
      BlockingQueue<TableMetaData> resultQueue = new LinkedBlockingQueue<>(QUEUE_CAPACITY);

      AtomicLong totalCount = new AtomicLong(0);
      AtomicLong processedCount = new AtomicLong(0);

      workerPool =
          Executors.newFixedThreadPool(
              WORKER_THREADS,
              r -> {
                Thread t = new Thread(r);
                t.setDaemon(true);
                return t;
              });

      // ── FETCHER ────────────────────────────────────────────────────────
      Thread fetcherThread =
          new Thread(
              () -> {
                DSLContext fetchDsl = null;
                try {
                  fetchDsl = poolManager.getDslContext();
                  int offset = 0;
                  while (!fatalError.get()) {
                    List<org.jooq.Record> batch =
                        fetchTablesBatch(fetchDsl, datasourceId, schemaId, schemaName, offset);
                    if (batch.isEmpty()) break;
                    totalCount.addAndGet(batch.size());
                    report.getTotalTables().addAndGet(batch.size());
                    schemaTables.addAndGet(batch.size());
                    for (org.jooq.Record r : batch) tableQueue.put(r);
                    if (batch.size() < TABLE_FETCH_BATCH) break;
                    offset += TABLE_FETCH_BATCH;
                  }
                } catch (InterruptedException e) {
                  Thread.currentThread().interrupt();
                  log.warn("[{}] Fetcher interrupted", schemaName);
                } catch (Exception e) {
                  log.error("[{}] Fetcher error: {}", schemaName, e.getMessage(), e);
                  report.addError("[" + schemaName + "] Fetcher: " + e.getMessage());
                  fatalError.set(true);
                } finally {
                  // always push sentinels — even on error — so workers don't hang
                  pushSentinels(tableQueue, schemaName);
                  closeQuietly(fetchDsl);
                }
              },
              "fetcher-" + schemaName);

      // ── WORKERS ────────────────────────────────────────────────────────
      List<Future<?>> workerFutures = new ArrayList<>();
      for (int i = 0; i < WORKER_THREADS; i++) {
        workerFutures.add(
            workerPool.submit(
                () -> {
                  DSLContext workerDsl = null;
                  try {
                    workerDsl = poolManager.getDslContext();
                    while (true) {
                      org.jooq.Record tableRecord = tableQueue.take();
                      if (isSentinel(tableRecord)) {
                        resultQueue.put(POISON);
                        break;
                      }
                      if (fatalError.get()) {
                        resultQueue.put(POISON);
                        break;
                      }
                      String tableName = tableRecord.get("table_name", String.class);
                      try {
                        TableMetaData tm =
                            buildTableMetaData(workerDsl, tableRecord, datasourceId, schemaId);
                        resultQueue.put(tm);
                        long done = processedCount.incrementAndGet();
                        report.getProcessedTables().incrementAndGet();
                        if (done % 500 == 0)
                          log.info("[{}] Progress: {}/{}", schemaName, done, totalCount.get());
                      } catch (Exception e) {
                        log.error(
                            "[{}] Table '{}' failed: {}", schemaName, tableName, e.getMessage());
                        report.addError(
                            "[" + schemaName + "] Table '" + tableName + "': " + e.getMessage());
                        schemaFailed.incrementAndGet();
                        report.getFailedTables().incrementAndGet();
                        // don't rethrow — continue with next table
                      }
                    }
                  } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                  } catch (Exception e) {
                    log.error("[{}] Worker fatal error: {}", schemaName, e.getMessage(), e);
                    try {
                      resultQueue.put(POISON);
                    } catch (InterruptedException ie) {
                      Thread.currentThread().interrupt();
                    }
                  } finally {
                    closeQuietly(workerDsl);
                  }
                }));
      }

      // ── WRITER ─────────────────────────────────────────────────────────
      // single thread — owns all file handles — zero race condition
      Thread writerThread =
          new Thread(
              () -> {
                SchemaFileWriter writer = null;
                try {
                  writer =
                      new SchemaFileWriter(
                          schemaDir,
                          schemaName,
                          schemaMeta,
                          appProperties,
                          maxFileSizeBytes,
                          objectMapper);
                  int poisonCount = 0;
                  while (poisonCount < WORKER_THREADS) {
                    TableMetaData tm = resultQueue.take();
                    if (tm == POISON) {
                      poisonCount++;
                      continue;
                    }
                    writer.writeTable(tm);
                  }
                } catch (InterruptedException e) {
                  Thread.currentThread().interrupt();
                  log.warn("[{}] Writer interrupted", schemaName);
                } catch (Exception e) {
                  log.error("[{}] Writer error: {}", schemaName, e.getMessage(), e);
                  report.addError("[" + schemaName + "] Writer: " + e.getMessage());
                  fatalError.set(true);
                } finally {
                  if (writer != null) {
                    schemaFiles.set(writer.getFileIndex());
                    schemaBytes.set(writer.getTotalBytesWritten());
                    report.getTotalFiles().addAndGet(writer.getFileIndex());
                    report.getTotalSizeBytes().addAndGet(writer.getTotalBytesWritten());
                    closeQuietly(writer); // closes current file with proper JSON footer
                  }
                }
              },
              "writer-" + schemaName);

      // ── orchestrate ────────────────────────────────────────────────────
      fetcherThread.start();
      writerThread.start();
      fetcherThread.join();

      for (Future<?> f : workerFutures) {
        try {
          f.get();
        } catch (ExecutionException e) {
          log.error("[{}] Worker exception", schemaName, e.getCause());
        }
      }

      writerThread.join();

      if (fatalError.get()) {
        schemaHasError = true;
      }
    } catch (Exception e) {
      schemaHasError = true;
      log.error("[{}] Schema processing failed: {}", schemaName, e.getMessage(), e);
      report.addError("[" + schemaName + "] " + e.getMessage());

    } finally {
      shutdownPool(workerPool, schemaName);
    }

    long durationMs = System.currentTimeMillis() - schemaStart;

    GenerationReport.SchemaReport schemaReport =
        GenerationReport.SchemaReport.builder()
            .schemaName(schemaName)
            .tableCount(schemaTables.get())
            .failedCount(schemaFailed.get())
            .fileCount((int) schemaFiles.get())
            .totalSizeBytes(schemaBytes.get())
            .durationMs(durationMs)
            .status(
                schemaHasError
                    ? GenerationReport.Status.PARTIAL_FAILURE
                    : GenerationReport.Status.SUCCESS)
            .build();

    report.getSchemaReports().add(schemaReport);

    log.info(
        "[{}] ── Schema completed | tables={} failed={} files={} duration={}ms ──",
        schemaName,
        schemaTables.get(),
        schemaFailed.get(),
        schemaFiles.get(),
        durationMs);

    return schemaHasError;
  }

  private long getTableCount(DSLContext masterDsl, String schemaId, String schemaName) {
    var q =
        masterDsl
            .selectCount()
            .from(T_TABLE)
            .where(DSL.field("schema_id").eq(schemaId))
            .and(DSL.field("is_soft_deleted").eq(false));

    // narrow count to match what will actually be processed
    if (inputBean.getMetadataScope() == MetadataScope.SELECTED_SCHEMAS_AND_TABLES) {
      List<String> tables =
          inputBean.getSchemaTablesMap().getOrDefault(schemaName, Collections.emptyList());
      if (!tables.isEmpty()) q = q.and(DSL.field("table_name").in(tables));
    }

    return Optional.ofNullable(q.fetchOne(0, Long.class)).orElse(0L);
  }

  // ── table build ───────────────────────────────────────────────────────────
  private TableMetaData buildTableMetaData(
      DSLContext dsl, org.jooq.Record table, String datasourceId, String schemaId) {
    String tableId = table.get("id", String.class);
    String tableName = table.get("table_name", String.class);
    log.debug("[table={}] building", tableName);

    return TableMetaData.builder()
        .name(table.get("archon_formatted_table_name", String.class))
        .sourceName(tableName)
        .description(table.get("table_description", String.class))
        .recordCount(table.get("row_count", Long.class))
        .columnCount(toLong(table.get("column_count", Integer.class)))
        .columns(buildColumnList(dsl, datasourceId, tableId))
        .relationship(buildRelationshipList(dsl, datasourceId, schemaId, tableId))
        .build();
  }

  // ── columns ───────────────────────────────────────────────────────────────
  private List<ColumnMetaData> buildColumnList(
      DSLContext dsl, String datasourceId, String tableId) {
    List<ColumnMetaData> result = new ArrayList<>();
    int offset = 0;
    while (true) {
      List<Record> batch =
          dsl.select()
              .from(T_COLUMN)
              .where(DSL.field("datasource_id").eq(datasourceId))
              .and(DSL.field("table_id").eq(tableId))
              .orderBy(DSL.field("ordinal_position").asc())
              .limit(COLUMN_FETCH_BATCH)
              .offset(offset)
              .fetch();
      batch.stream().map(this::mapToColumnMetaData).forEach(result::add);
      if (batch.size() < COLUMN_FETCH_BATCH) break;
      offset += COLUMN_FETCH_BATCH;
    }
    return result;
  }

  private ArchonDataCategory resolveDataCategory(String archonType, String dataType) {
    if (archonType == null) return ArchonDataCategory.STRING;
    try {
      return switch (ArchonDataCategory.valueOf(archonType.toUpperCase())) {
        case BIGINT, INTEGER -> ArchonDataCategory.NUMBER;
        case CLOB, SQLXML -> ArchonDataCategory.STRING;
        case FILE_BLOB -> ArchonDataCategory.BLOB;
        default -> ArchonDataCategory.valueOf(archonType.toUpperCase());
      };
    } catch (IllegalArgumentException e) {
      return ArchonDataCategory.STRING;
    }
  }

  // ── column mapping ────────────────────────────────────────────────────────
  private ColumnMetaData mapToColumnMetaData(Record col) {
    String dataType = col.get("data_type", String.class);
    String archonType = col.get("archon_columntype", String.class);
    Integer precision = col.get("precision", Integer.class);
    Integer scale = col.get("scale", Integer.class);
    String colSize = col.get("column_size", String.class);
    ArchonDataCategory category = resolveDataCategory(archonType, dataType);

    ColumnMetaData cm =
        ColumnMetaData.builder()
            .name(col.get("archon_formatted_column_name", String.class))
            .ordinal(col.get("ordinal_position", Integer.class))
            .dataType(category)
            .description(col.get("description", String.class))
            .encrypt(false)
            .sorted(false)
            .partitioned(false)
            .length(colSize != null ? parseLong(colSize) : 0L)
            .source(
                SourceColumnInfo.builder()
                    .origin(ColumnOrigin.SOURCE_SYSTEM.toString())
                    .name(col.get("column_name", String.class))
                    .type(dataType)
                    .typeLength(colSize != null ? parseLong(colSize) : 0L)
                    .index(Boolean.TRUE.equals(col.get("indexed", Boolean.class)))
                    .build())
            .fieldProperties(
                ColumnFieldProperty.builder()
                    .scale(scale != null ? scale : 0)
                    .precision(precision != null ? precision : 0)
                    .autoIncrement(false)
                    .nullable(Boolean.TRUE.equals(col.get("nullable", Boolean.class)))
                    .primaryKey("PRIMARY".equalsIgnoreCase(col.get("column_type", String.class)))
                    .build())
            .dataProperties(
                ColumnDataProperty.builder()
                    .analysed(false)
                    .additional(
                        Additional.builder()
                            .minValue(0L)
                            .maxValue(0L)
                            .whiteSpaceCount(0L)
                            .highFrequencyCharData(new ArrayList<>())
                            .nullCount(0L)
                            .distinctRecord(0L)
                            .lengthUniform(false)
                            .allNumeric(false)
                            .build())
                    .build())
            .build();

    if (category == ArchonDataCategory.DECIMAL) {
      int p = precision != null ? precision : 0;
      int s = scale != null ? scale : 0;
      if (!((p > 0 && p <= 38) && (s >= 0 && s <= 38) && (s < p || s == p)))
        cm.setDataType(ArchonDataCategory.DOUBLE);
    }
    return cm;
  }

  // ── relationships ─────────────────────────────────────────────────────────
  private List<RelationshipMetaData> buildRelationshipList(
      DSLContext dsl, String datasourceId, String schemaId, String tableId) {

    return dsl
        .select()
        .from(T_RELATION)
        .where(DSL.field("datasource_id").eq(datasourceId))
        .and(DSL.field("schema_id").eq(schemaId))
        .and(DSL.field("source_table").eq(tableId).or(DSL.field("target_table").eq(tableId)))
        .fetch()
        .stream()
        .map(
            rel -> {
              String relationId = rel.get("id", String.class);
              return RelationshipMetaData.builder()
                  .name(rel.get("join_name", String.class))
                  .cardinality(rel.get("cardinality", String.class))
                  .pkSchema(
                      resolveSchemaNameById(
                          dsl, datasourceId, rel.get("schema_id", String.class)))
                  .fkSchema(
                      resolveSchemaNameById(
                          dsl, datasourceId, rel.get("schema_id", String.class)))
                  .pkTable(resolveTableName(dsl, rel.get("source_table", String.class)))
                  .fkTable(resolveTableName(dsl, rel.get("target_table", String.class)))
                  .join(buildJoinList(dsl, relationId)) // ← fetch actual column pairs
                  .build();
            })
        .collect(Collectors.toList());
  }

  private List<Join> buildJoinList(DSLContext dsl, String relationId) {
    if (relationId == null) return Collections.emptyList();

    // ── step 1: fetch all source/target column ID pairs in one query ──────
    List<Record> joinRows = dsl.select()
            .from(T_RELATION_JOINS)
            .where(DSL.field("pre_analysis_relation_model_id").eq(relationId))
            .fetch();

    if (joinRows.isEmpty()) return Collections.emptyList();

    // ── step 2: collect all unique column IDs (source + target) ──────────
    Set<String> allColumnIds = new HashSet<>();
    for (Record row : joinRows) {
      String src = row.get("source", String.class);
      String tgt = row.get("target", String.class);
      if (src != null) allColumnIds.add(src);
      if (tgt != null) allColumnIds.add(tgt);
    }

    // ── step 3: ONE batch query to resolve all column names at once ───────
    // instead of hitting DB per column → single IN query for all
    Map<String, String> columnIdToName = dsl
            .select(DSL.field("id", String.class), DSL.field("archon_formatted_column_name", String.class))
            .from(T_COLUMN)
            .where(DSL.field("id").in(allColumnIds))
            .fetchMap(
                    r -> r.get("id", String.class),
                    r -> r.get("archon_formatted_column_name", String.class)
            );

    // ── step 4: map using the resolved names — zero extra DB calls ────────
    return joinRows.stream()
            .map(row -> {
              String sourceId = row.get("source", String.class);
              String targetId = row.get("target", String.class);
              return Join.builder()
                      .pkColumn(columnIdToName.getOrDefault(sourceId, sourceId)) // fallback to id if not found
                      .fkColumn(columnIdToName.getOrDefault(targetId, targetId))
                      .build();
            })
            .collect(Collectors.toList());
  }

  private void pushSentinels(BlockingQueue<Record> q, String schema) {
    for (int i = 0; i < SchemaMetadataHandler.WORKER_THREADS; i++) {
      try {
        q.put(sentinelRecord());
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
        log.warn("[{}] Interrupted while pushing sentinels", schema);
        break;
      }
    }
  }

  // ── sentinel ──────────────────────────────────────────────────────────────
  private Record sentinelRecord() {
    return DSL.using(org.jooq.SQLDialect.DEFAULT)
        .newRecord(DSL.field(SENTINEL_KEY, String.class))
        .with(DSL.field(SENTINEL_KEY, String.class), SENTINEL_KEY);
  }

  private boolean isSentinel(Record r) {
    try {
      return SENTINEL_KEY.equals(r.get(SENTINEL_KEY, String.class));
    } catch (Exception e) {
      return false;
    }
  }

  private String resolveTableName(DSLContext dsl, String tableId) {
    if (tableId == null) return "";
    Record r =
        dsl.select(DSL.field("archon_formatted_table_name"))
            .from(T_TABLE)
            .where(DSL.field("id").eq(tableId))
            .fetchOne();
    return r != null ? r.get("archon_formatted_table_name", String.class) : tableId;
  }

  private List<Record> fetchTablesBatch(
      DSLContext dsl, String datasourceId, String schemaId, String schemaName, int offset) {
    var q =
        dsl.select()
            .from(T_TABLE)
            .where(DSL.field("datasource_id").eq(datasourceId))
            .and(DSL.field("schema_id").eq(schemaId));
    if (inputBean.getMetadataScope() == MetadataScope.SELECTED_SCHEMAS_AND_TABLES) {
      List<String> tables =
          inputBean.getSchemaTablesMap().getOrDefault(schemaName, Collections.emptyList());
      if (!tables.isEmpty()) q = q.and(DSL.field("table_name").in(tables));
    }
    return q.orderBy(DSL.field("id").asc()).limit(TABLE_FETCH_BATCH).offset(offset).fetch();
  }

  private String resolveSchemaNameById(DSLContext dsl, String datasourceId, String schemaId) {
    if (schemaId == null) return "";
    Record r =
        dsl.select(DSL.field("archon_formatted_schema_name"))
            .from(T_SCHEMA)
            .where(DSL.field("id").eq(schemaId))
            .and(DSL.field("datasource_id").eq(datasourceId))
            .fetchOne();
    return r != null ? r.get("archon_formatted_schema_name", String.class) : "";
  }

  private Long toLong(Integer v) {
    return v != null ? v.longValue() : 0L;
  }

  private String sanitize(String n) {
    return n == null ? "unknown" : n.replaceAll("[^a-zA-Z0-9_\\-]", "_");
  }

  // closes DSLContext (returns connection to pool) silently
  private void closeQuietly(DSLContext dsl) {
    if (dsl == null) return;
    try {
      java.sql.Connection conn = dsl.configuration().connectionProvider().acquire();
      if (conn != null) {
        conn.close(); // HikariCP intercepts this → returns to pool, not actually closed
      }
    } catch (Exception e) {
      log.warn("DSLContext connection close error: {}", e.getMessage());
    }
  }

  private void closeQuietly(Closeable c) {
    if (c == null) return;
    try {
      c.close();
    } catch (Exception e) {
      log.warn("Close error: {}", e.getMessage());
    }
  }

  private long parseLong(String v) {
    try {
      return Long.parseLong(v);
    } catch (Exception e) {
      return 0L;
    }
  }

  private void shutdownPool(ExecutorService pool, String schemaName) {
    if (pool == null) return;
    pool.shutdown();
    try {
      if (!pool.awaitTermination(30, TimeUnit.SECONDS)) {
        pool.shutdownNow();
        log.warn("[{}] Worker pool force-shutdown after timeout", schemaName);
      }
    } catch (InterruptedException e) {
      pool.shutdownNow();
      Thread.currentThread().interrupt();
    }
  }
}
