package com.p3.ads.beans.metadata;

import java.io.Serializable;
import java.util.List;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.*;

@Data
@NoArgsConstructor
@AllArgsConstructor
@ToString
@Builder
public class SchemaMetadata implements Serializable {
  private long tableCount;
  private String sourceName;
  private String description;
  private String sourceDatabaseName;

  @NotBlank(message = "Schema name must not be blank")
  @Pattern(
      regexp = "^[a-zA-Z][a-zA-Z0-9_]\\S*$",
      message =
          "Schema name must start with a letter and contain only letters, numbers, or underscores — no spaces allowed")
  private String name;

  private List<TableMetaData> tables;
}
