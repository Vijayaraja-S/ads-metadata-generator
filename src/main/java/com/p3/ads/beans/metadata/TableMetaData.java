package com.p3.ads.beans.metadata;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class TableMetaData implements Serializable {
  private Long recordCount;
  private String sourceName;
  private String description;
  private List<ColumnMetaData> columns;
  @NotBlank private String name;
  private Long columnCount;
  @Builder.Default private List<ClassificationTagBean> tags = new ArrayList<>();
  @Builder.Default private List<RelationshipMetaData> relationship = new ArrayList<>();
  @Builder.Default private List<String> partitionOrder = new ArrayList<>();
  @Builder.Default private List<String> sortOrder = new ArrayList<>();
}
