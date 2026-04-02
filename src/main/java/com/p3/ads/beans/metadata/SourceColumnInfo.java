package com.p3.ads.beans.metadata;

import lombok.*;

@Data
@NoArgsConstructor
@AllArgsConstructor
@ToString
@Builder
public class SourceColumnInfo {
  private String origin;
  private String name;
  private long typeLength;
  private String type;
  private boolean index;
}
