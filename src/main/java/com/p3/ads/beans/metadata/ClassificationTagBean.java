package com.p3.ads.beans.metadata;

import java.io.Serializable;
import java.util.List;
import lombok.*;

@Data
@NoArgsConstructor
@AllArgsConstructor
@ToString
@Builder
public class ClassificationTagBean implements Serializable {
    private String name;
    private String description;
    private boolean mutualExclusive;
    private List<ClassificationTagValueBean> values;
}
