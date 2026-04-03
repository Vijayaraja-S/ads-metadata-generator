package com.p3.ads;

import com.p3.ads.beans.input.InputBean;
import com.p3.ads.processor.connection_manager.ConnectionPoolManager;
import com.p3.ads.processor.metadata_generator.InputBeanBuilder;
import com.p3.ads.processor.metadata_generator.MetadataGenerator;
import com.p3.ads.processor.report_generator.GenerationReport;
import com.p3.ads.processor.validator.InputBeanValidation;
import lombok.extern.slf4j.Slf4j;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

@Slf4j
public class Main {

  public static void main(String[] args) {
    try {
      String configFile = validateArgs(args);
      InputBean inputBean = InputBeanBuilder.fromJsonFile(configFile);
      new InputBeanValidation(inputBean).validate();
      modifyOutputDir(inputBean);


      // pool owns all connections — closed in finally → all threads get clean shutdown
      try (ConnectionPoolManager pool =
          new ConnectionPoolManager(inputBean.getConnectionDetails())) {
        GenerationReport report = new MetadataGenerator(inputBean, pool).generate();
        log.info("╔══════════════════════════════════════╗");
        log.info("{}", String.format("║ %-15s : %-18s ║", "Final Status", report.getStatus()));
        log.info("╚══════════════════════════════════════╝");

        // non-zero exit if partial or full failure — useful for shell scripting / CI
        if (report.getStatus() == GenerationReport.Status.FAILED) {
          System.exit(2);
        } else if (report.getStatus() == GenerationReport.Status.PARTIAL_FAILURE) {
          System.exit(1);
        }
      }

    } catch (IllegalArgumentException e) {
      System.err.println("ERROR: " + e.getMessage());
      log.error("Validation failed: {}", e.getMessage());
      System.exit(1);

    } catch (Exception e) {
      System.err.println("ERROR: " + e.getMessage());
      log.error("Application failed", e);
      System.exit(1);
    }
  }

  private static void modifyOutputDir(InputBean inputBean) {
    String baseDirectory = inputBean.getOutputDirectory();
    String today = LocalDate.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd"));
    String millis = String.valueOf(System.currentTimeMillis());
    Path finalPath = Paths.get(baseDirectory, today, millis);

    try {
      Files.createDirectories(finalPath);
      inputBean.setOutputDirectory(finalPath.toString());
    } catch (Exception e) {
      throw new RuntimeException("Failed to create output directory: " + finalPath, e);
    }
  }

  private static String validateArgs(String[] args) {
    if (args == null || args.length != 1)
      throw new IllegalArgumentException(
          "Usage: java -jar ads-metadata-extractor.jar <config-file.json>");
    String configFile = args[0];
    if (configFile.trim().isEmpty())
      throw new IllegalArgumentException("Config file path is empty");

    if (!configFile.toLowerCase().endsWith(".json"))
      throw new IllegalArgumentException("Invalid file type. Expected a .json file");

    File file = new File(configFile);

    if (!file.exists())
      throw new IllegalArgumentException("Config file does not exist: " + configFile);

    if (!file.isFile())
      throw new IllegalArgumentException("Provided path is not a file: " + configFile);

    if (!file.canRead())
      throw new IllegalArgumentException("Config file is not readable: " + configFile);

    return configFile;
  }
}
