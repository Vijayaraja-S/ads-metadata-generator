package com.p3.ads.beans.metadata;

import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ApplicationMetadataBean implements Serializable {
    @NotNull
    private MetadataEntity metadata;
}
