package com.p3.ads.beans.metadata;

import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Additional {
    private Long minValue;
    private Long maxValue;
    private Long whiteSpaceCount;
    private List<String> highFrequencyCharData;
    private Long nullCount;
    private Long distinctRecord;
    private Boolean lengthUniform;
    private Boolean allNumeric;
}
