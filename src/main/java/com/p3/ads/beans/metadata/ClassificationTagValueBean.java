package com.p3.ads.beans.metadata;

import java.io.Serializable;
import lombok.*;

@Data
@NoArgsConstructor
@AllArgsConstructor
@ToString
@Builder
public class ClassificationTagValueBean implements Serializable {
    private String name;
    private String color;
}
