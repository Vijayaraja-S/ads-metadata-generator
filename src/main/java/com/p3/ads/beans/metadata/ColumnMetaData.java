package com.p3.ads.beans.metadata;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

import com.p3.ads.beans.metadata.enums.ArchonDataCategory;
import lombok.*;

@Data
@NoArgsConstructor
@AllArgsConstructor
@ToString
@Builder
@JsonInclude(value = JsonInclude.Include.NON_NULL)
public class ColumnMetaData implements Serializable {
  private String name;
  private long ordinal;
  private ArchonDataCategory dataType;
  private long length;
  private String description;
  private boolean encrypt;

  @JsonInclude(JsonInclude.Include.NON_NULL)
  @Builder.Default
  private ArchonDataCategory nestedColumnType = null;

  @Builder.Default private boolean sorted = false;
  @Builder.Default private boolean partitioned = false;
  private SourceColumnInfo source;
  private ColumnFieldProperty fieldProperties;
  private ColumnDataProperty dataProperties;
  @Builder.Default private List<ColumnMetaData> fields = new ArrayList<>();
}
