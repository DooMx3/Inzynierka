package com.github.DooMx3.inzynierka.dto.offering;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.util.UUID;

public record OfferingRequest(
    @NotNull UUID wineId,
    @NotBlank @Size(max = 255) String name,
    String description,
    @PositiveOrZero int price) {}
