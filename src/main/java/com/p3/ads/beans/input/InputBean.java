package com.p3.ads.beans.input;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class InputBean {
  private ConnectionDetails connectionDetails;
  private String datasourceId;
  @Builder.Default private int perMetadataFileSize = 5; // in MB
  private String outputDirectory;
  @Builder.Default private MetadataScope metadataScope = MetadataScope.ALL_SCHEMAS;
  @Builder.Default private List<String> schemas = new ArrayList<>();
  @Builder.Default private Map<String, List<String>> schemaTablesMap = new HashMap<>();
}
