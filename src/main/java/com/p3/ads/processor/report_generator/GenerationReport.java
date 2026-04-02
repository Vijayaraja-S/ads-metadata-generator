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

  public String buildTextReport() {
    Duration duration =
        Duration.between(startTime, endTime != null ? endTime : LocalDateTime.now());

    StringBuilder sb = new StringBuilder();
    String line = "=".repeat(70);
    String thin = "-".repeat(70);

    sb.append(line).append("\n");
    sb.append("       ADS METADATA EXTRACTION - GENERATION REPORT\n");
    sb.append(line).append("\n\n");

    // summary
    sb.append("SUMMARY\n").append(thin).append("\n");
    sb.append(String.format("  %-25s : %s%n", "Datasource ID", datasourceId));
    sb.append(String.format("  %-25s : %s%n", "Status", status));
    sb.append(String.format("  %-25s : %s%n", "Start Time", startTime.format(FMT)));
    sb.append(
        String.format("  %-25s : %s%n", "End Time", endTime != null ? endTime.format(FMT) : "N/A"));
    sb.append(String.format("  %-25s : %s%n", "Duration", formatDuration(duration)));
    sb.append(String.format("  %-25s : %d%n", "Total Tables", totalTables.get()));
    sb.append(String.format("  %-25s : %d%n", "Processed", processedTables.get()));
    sb.append(String.format("  %-25s : %d%n", "Failed", failedTables.get()));
    sb.append(String.format("  %-25s : %d%n", "Files Generated", totalFiles.get()));
    sb.append(String.format("  %-25s : %s%n", "Total Size", formatBytes(totalSizeBytes.get())));
    sb.append("\n");

    // schema breakdown
    sb.append("SCHEMA BREAKDOWN\n").append(thin).append("\n");
    sb.append(
        String.format(
            "  %-25s %-10s %-8s %-8s %-12s %-10s%n",
            "Schema", "Status", "Tables", "Failed", "Size", "Duration"));
    sb.append("  ").append("-".repeat(66)).append("\n");

    for (SchemaReport sr : schemaReports) {
      sb.append(
          String.format(
              "  %-25s %-10s %-8d %-8d %-12s %-10s%n",
              truncate(sr.getSchemaName(), 24),
              sr.getStatus(),
              sr.getTableCount(),
              sr.getFailedCount(),
              formatBytes(sr.getTotalSizeBytes()),
              formatDuration(Duration.ofMillis(sr.getDurationMs()))));
    }
    sb.append("\n");

    // errors
    if (!errors.isEmpty()) {
      sb.append("ERRORS\n").append(thin).append("\n");
      errors.forEach(e -> sb.append("  [ERROR] ").append(e).append("\n"));
      sb.append("\n");
    }

    sb.append(line).append("\n");
    sb.append("  Report generated at : ").append(LocalDateTime.now().format(FMT)).append("\n");
    sb.append(line).append("\n");

    return sb.toString();
  }

  private String formatDuration(Duration d) {
    long h = d.toHours(), m = d.toMinutesPart(), s = d.toSecondsPart();
    return h > 0
        ? String.format("%dh %dm %ds", h, m, s)
        : m > 0 ? String.format("%dm %ds", m, s) : String.format("%ds", s);
  }

  private String formatBytes(long bytes) {
    if (bytes < 1024) return bytes + " B";
    if (bytes < 1024 * 1024) return String.format("%.1f KB", bytes / 1024.0);
    if (bytes < 1024L * 1024 * 1024) return String.format("%.1f MB", bytes / (1024.0 * 1024));
    return String.format("%.2f GB", bytes / (1024.0 * 1024 * 1024));
  }

  private String truncate(String s, int max) {
    return s == null ? "" : s.length() <= max ? s : s.substring(0, max - 1) + "…";
  }
}
