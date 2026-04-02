package com.p3.ads.beans.metadata;

import lombok.*;

@Data
@NoArgsConstructor
@AllArgsConstructor
@ToString
@Builder
public class ColumnDataProperty {
  private boolean analysed;
  private Additional additional;
}
