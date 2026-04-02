package com.p3.ads.processor.connection_manager;

import com.p3.ads.beans.input.ConnectionDetails;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import lombok.extern.slf4j.Slf4j;
import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;

import java.io.Closeable;
import java.sql.Connection;

@Slf4j
public class ConnectionPoolManager implements Closeable {

  private final HikariDataSource dataSource;

  // postgres default max_connections = 100
  // reserve 10 for other clients → 90 usable
  // worker threads = CPU cores (typically 8–16)
  // fetcher=1 + writer=1 + workers=N → N+2 connections max
  private static final int POOL_SIZE = Runtime.getRuntime().availableProcessors() + 4;

  public ConnectionPoolManager(ConnectionDetails details) {
    HikariConfig config = new HikariConfig();
    String jdbcUrl =
        String.format(
            "jdbc:postgresql://%s:%d/%s?currentSchema=%s",
            details.getHost(), details.getPort(), details.getDatabase(), details.getSchema());
    config.setJdbcUrl(jdbcUrl);
    config.setUsername(details.getUsername());
    config.setPassword(details.getPassword());

    // ── pool sizing ──────────────────────────────────────────────────────
    config.setMaximumPoolSize(POOL_SIZE);
    config.setMinimumIdle(2);

    // ── timeouts ─────────────────────────────────────────────────────────
    config.setConnectionTimeout(30_000); // 30s to get a connection from pool
    config.setIdleTimeout(600_000); // 10m idle before eviction
    config.setMaxLifetime(1_800_000); // 30m max connection lifetime
    config.setKeepaliveTime(60_000); // ping every 1m to keep alive

    // ── postgres specific ────────────────────────────────────────────────
    config.addDataSourceProperty("ApplicationName", "ads-metadata-extractor");
    config.addDataSourceProperty("reWriteBatchedInserts", "true");
    config.addDataSourceProperty("ssl", "false");

    config.setPoolName("ads-metadata-pool");
    config.setLeakDetectionThreshold(60_000); // warn if connection held > 1m

    this.dataSource = new HikariDataSource(config);
    log.info(
        "Connection pool initialized | maxSize={} | host={}:{}",
        POOL_SIZE,
        details.getHost(),
        details.getPort());
  }

  // each call borrows a connection from pool — returned when DSLContext is closed
  public DSLContext getDslContext() {
    try {
      Connection conn = dataSource.getConnection();
      return DSL.using(conn, SQLDialect.POSTGRES);
    } catch (Exception e) {
      throw new RuntimeException("Failed to get connection from pool", e);
    }
  }

  @Override
  public void close() {
    if (dataSource != null && !dataSource.isClosed()) {
      dataSource.close();
      log.info("Connection pool closed");
    }
  }
}
