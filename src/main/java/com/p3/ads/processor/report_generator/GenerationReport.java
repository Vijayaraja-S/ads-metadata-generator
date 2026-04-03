package com.p3.ads.processor.report_generator;

import lombok.Builder;
import lombok.Data;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicLong;

@Data
public class GenerationReport {

  private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

  private final String datasourceId;
  private final LocalDateTime startTime = LocalDateTime.now();
  private LocalDateTime endTime;

  private final AtomicLong totalTables = new AtomicLong();
  private final AtomicLong processedTables = new AtomicLong();
  private final AtomicLong failedTables = new AtomicLong();
  private final AtomicLong totalFiles = new AtomicLong();
  private final AtomicLong totalSizeBytes = new AtomicLong();

  private final List<SchemaReport> schemaReports = Collections.synchronizedList(new ArrayList<>());
  private final Queue<String> errors = new ConcurrentLinkedQueue<>();
  private Status status = Status.RUNNING;

  public enum Status {
    RUNNING,
    SUCCESS,
    PARTIAL_FAILURE,
    FAILED
  }

  @Data
  @Builder
  public static class SchemaReport {
    private String schemaName;
    private long tableCount;
    private long failedCount;
    private int fileCount;
    private long totalSizeBytes;
    private long durationMs;
    private Status status;
    private String errorMessage;
  }

  public void complete(boolean hasErrors) {
    this.endTime = LocalDateTime.now();
    this.status =
        hasErrors
            ? (processedTables.get() > 0 ? Status.PARTIAL_FAILURE : Status.FAILED)
            : Status.SUCCESS;
  }

  public void addError(String msg) {
    errors.add(msg);
  }
}
