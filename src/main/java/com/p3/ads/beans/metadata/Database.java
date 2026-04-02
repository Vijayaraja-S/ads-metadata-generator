package com.p3.ads.beans.metadata;

import java.io.Serializable;
import java.util.List;

import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Database implements Serializable {
    private List<SchemaMetadata> schemas;
    @NotBlank
    private String name;
    private String sourceName;
    private long schemaCount;
}
