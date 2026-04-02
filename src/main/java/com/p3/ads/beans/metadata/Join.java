package com.p3.ads.beans.metadata;

import java.io.Serializable;
import lombok.*;

@Data
@NoArgsConstructor
@AllArgsConstructor
@ToString
@Builder
public class Join implements Serializable {
    private String pkColumn;
    private String fkColumn;
}
