package com.p3.ads.processor.validator;

import com.p3.ads.beans.input.ConnectionDetails;
import com.p3.ads.beans.input.InputBean;
import com.p3.ads.beans.input.MetadataScope;
import lombok.extern.slf4j.Slf4j;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Slf4j
public class InputBeanValidation {

  private static final int MIN_FILE_SIZE_MB = 1;
  private static final int MAX_FILE_SIZE_MB = 50;
  private static final int MIN_PORT = 1;
  private static final int MAX_PORT = 65535;

  private final InputBean inputBean;

  public InputBeanValidation(InputBean inputBean) {
    this.inputBean = inputBean;
  }

  public void validate() {
    log.info("Starting InputBean validation...");

    List<String> errors = new ArrayList<>();

    validateInputBeanNotNull(errors);

    if (errors.isEmpty()) {
      validateConnectionDetails(errors);
      validateDatasourceId(errors);
      validatePerMetadataFileSize(errors);
      validateOutputDirectory(errors);
      validateMetadataScope(errors);
    }

    if (!errors.isEmpty()) {
      log.error("InputBean validation failed with {} error(s):", errors.size());
      errors.forEach(e -> log.error("  ✗ {}", e));
      throw new IllegalArgumentException("Validation failed:\n" + String.join("\n", errors));
    }

    log.info("InputBean validation passed successfully");
  }

  private void validateInputBeanNotNull(List<String> errors) {
    if (inputBean == null) {
      errors.add("InputBean must not be null");
    }
  }

  private void validateConnectionDetails(List<String> errors) {
    ConnectionDetails cd = inputBean.getConnectionDetails();

    if (cd == null) {
      errors.add("ConnectionDetails must not be null");
      return;
    }

    if (isBlank(cd.getUsername())) {
      errors.add("ConnectionDetails.username must not be null or blank");
    }

    if (isBlank(cd.getPassword())) {
      errors.add("ConnectionDetails.password must not be null or blank");
    }

    if (isBlank(cd.getHost())) {
      errors.add("ConnectionDetails.host must not be null or blank");
    }

    if (isBlank(cd.getDatabase())) {
      errors.add("ConnectionDetails.database must not be null or blank");
    }

    if (cd.getPort() < MIN_PORT || cd.getPort() > MAX_PORT) {
      errors.add(
          String.format(
              "ConnectionDetails.port must be between %d and %d, got: %d",
              MIN_PORT, MAX_PORT, cd.getPort()));
    }
  }

  private void validateDatasourceId(List<String> errors) {
    if (isBlank(inputBean.getDatasourceId())) {
      errors.add("datasourceId is mandatory and must not be null or blank");
    }
  }

  private void validatePerMetadataFileSize(List<String> errors) {
    int size = inputBean.getPerMetadataFileSize();
    if (size < MIN_FILE_SIZE_MB || size > MAX_FILE_SIZE_MB) {
      errors.add(
          String.format(
              "perMetadataFileSize must be between %d MB and %d MB, got: %d MB",
              MIN_FILE_SIZE_MB, MAX_FILE_SIZE_MB, size));
    }
  }

  private void validateOutputDirectory(List<String> errors) {
    String dir = inputBean.getOutputDirectory();

    if (isBlank(dir)) {
      errors.add("outputDirectory must not be null or blank");
      return;
    }

    Path path = Paths.get(dir);
    if (!Files.exists(path)) {
      errors.add("outputDirectory does not exist: " + dir);
    } else if (!Files.isDirectory(path)) {
      errors.add("outputDirectory path is not a directory: " + dir);
    } else if (!Files.isWritable(path)) {
      errors.add("outputDirectory is not writable: " + dir);
    }
  }

  private void validateMetadataScope(List<String> errors) {
    MetadataScope scope = inputBean.getMetadataScope();

    if (scope == null) {
      errors.add("metadataScope must not be null");
      return;
    }

    switch (scope) {
      case ALL_SCHEMAS ->
          log.info(
              "MetadataScope=ALL: all schemas and tables will be consider for the metadata generation");

      case SELECTED_SCHEMAS -> {
        List<String> schemas = inputBean.getSchemas();
        if (schemas == null || schemas.isEmpty()) {
          errors.add("metadataScope is SELECTED_SCHEMAS but schemas list is null or empty");
        } else {
          log.info("MetadataScope=SELECTED_SCHEMAS: {} schema(s) provided", schemas.size());
        }
      }

      case SELECTED_SCHEMAS_AND_TABLES -> {
        Map<String, List<String>> map = inputBean.getSchemaTablesMap();
        if (map == null || map.isEmpty()) {
          errors.add(
              "metadataScope is SELECTED_SCHEMAS_AND_TABLES but schemaTablesMap is null or empty");
        } else {
          map.forEach(
              (schema, tables) -> {
                if (tables == null || tables.isEmpty())
                  errors.add(
                      String.format(
                          "schemaTablesMap entry for schema '%s' has no tables defined", schema));
              });
          log.info(
              "MetadataScope=SELECTED_SCHEMAS_AND_TABLES: {} schema(s) with tables provided",
              map.size());
        }
      }
      default -> {
        errors.add("metadataScope is invalid: " + scope);
      }
    }
  }

  private boolean isBlank(String value) {
    return value == null || value.isBlank();
  }
}
