package com.github.DooMx3.inzynierka.dto.bottling;

import com.github.DooMx3.inzynierka.entities.Bottling;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

@Schema(description = "Bottled wine record.")
public record BottlingResponse(
    @Schema(description = "Bottling identifier") UUID id,
    @Schema(description = "Source batch identifier") UUID batchId,
    String name,
    String description,
    BigDecimal quantity,
    LocalDateTime bottledAt,
    boolean active) {
  public static BottlingResponse from(Bottling bottling) {
    return new BottlingResponse(
        bottling.getId(),
        bottling.getBatch().getId(),
        bottling.getName(),
        bottling.getDescription(),
        bottling.getQuantity(),
        bottling.getBottledAt(),
        bottling.isActive());
  }
}
