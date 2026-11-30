package com.github.DooMx3.inzynierka.dto.bottling;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

@Schema(description = "Bottling of a batch that is already in the BOTTLED stage.")
public record BottlingRequest(
    @Schema(description = "Source batch identifier") @NotNull UUID batchId,
    @Schema(description = "Bottling name", example = "Solaris 2026") @NotBlank @Size(max = 255)
        String name,
    @Schema(description = "Optional description") @Size(max = 2000) String description,
    @Schema(description = "Bottled quantity", example = "240.00")
        @NotNull
        @Positive
        @Digits(integer = 8, fraction = 2)
        BigDecimal quantity,
    @Schema(description = "When the wine was bottled") @NotNull LocalDateTime bottledAt) {}
