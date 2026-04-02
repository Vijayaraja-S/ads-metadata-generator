package com.p3.ads.beans.metadata;

import java.io.Serializable;
import java.util.List;
import lombok.*;

@Data
@NoArgsConstructor
@AllArgsConstructor
@ToString
@Builder
public class RelationshipMetaData implements Serializable {
  private List<Join> join;
  private String name;
  private String cardinality;
  private String pkTable;
  private String fkSchema;
  private String fkTable;
  private String pkSchema;
}
