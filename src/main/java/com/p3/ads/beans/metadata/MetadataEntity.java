package com.p3.ads.beans.metadata;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.*;

import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
@ToString
@Builder
public class MetadataEntity {
  @JsonInclude(JsonInclude.Include.NON_NULL)
  private ApplicationProperties applicationProperties;

  private List<Database> database;
}
