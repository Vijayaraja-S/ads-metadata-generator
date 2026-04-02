package com.p3.ads.beans.metadata;

import lombok.*;


@Data
@NoArgsConstructor
@AllArgsConstructor
@ToString
@Builder
public class ColumnFieldProperty {
    private long precision;
    private long scale;
    private boolean nullable;
    private boolean autoIncrement;
    private boolean primaryKey;
}
