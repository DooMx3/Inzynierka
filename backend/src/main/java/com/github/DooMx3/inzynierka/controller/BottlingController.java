package com.github.DooMx3.inzynierka.controller;

import com.github.DooMx3.inzynierka.dto.bottling.BottlingRequest;
import com.github.DooMx3.inzynierka.dto.bottling.BottlingResponse;
import com.github.DooMx3.inzynierka.entities.User;
import com.github.DooMx3.inzynierka.service.BottlingService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@Tag(name = "Bottlings", description = "Bottled wine records linked to a production batch")
@SecurityRequirement(name = "cookieAuth")
@RestController
@RequestMapping("/api/bottlings")
@RequiredArgsConstructor
@PreAuthorize("hasAuthority('OWNER') or hasAuthority('OENOLOGIST')")
public class BottlingController {
  private final BottlingService bottlingService;

  @Operation(
      summary = "Create bottling",
      description = "Records a bottling. The source batch must be in the BOTTLED stage.")
  @ApiResponses({
    @ApiResponse(responseCode = "200", description = "Bottling created"),
    @ApiResponse(responseCode = "400", description = "Validation error", content = @Content),
    @ApiResponse(responseCode = "401", description = "Not authenticated", content = @Content),
    @ApiResponse(
        responseCode = "403",
        description = "Organisation owner or oenologist required",
        content = @Content),
    @ApiResponse(
        responseCode = "409",
        description = "Source batch is inactive or not in the BOTTLED stage",
        content = @Content)
  })
  @PostMapping
  public ResponseEntity<BottlingResponse> create(
      @RequestBody @Valid BottlingRequest request,
      @Parameter(hidden = true) @AuthenticationPrincipal User user) {
    return ResponseEntity.ok(bottlingService.create(request, user));
  }

  @Operation(
      summary = "List bottlings",
      description = "Returns active bottlings belonging to the authenticated user's organisation.")
  @ApiResponses({
    @ApiResponse(responseCode = "200", description = "Bottlings returned"),
    @ApiResponse(responseCode = "401", description = "Not authenticated", content = @Content),
    @ApiResponse(
        responseCode = "403",
        description = "Organisation owner or oenologist required",
        content = @Content)
  })
  @GetMapping
  public ResponseEntity<List<BottlingResponse>> getAll(
      @Parameter(hidden = true) @AuthenticationPrincipal User user) {
    return ResponseEntity.ok(bottlingService.getAll(user));
  }

  @Operation(summary = "Get bottling")
  @ApiResponses({
    @ApiResponse(responseCode = "200", description = "Bottling returned"),
    @ApiResponse(responseCode = "401", description = "Not authenticated", content = @Content),
    @ApiResponse(
        responseCode = "403",
        description = "Organisation owner or oenologist required",
        content = @Content),
    @ApiResponse(responseCode = "404", description = "Bottling not found", content = @Content)
  })
  @GetMapping("/{id}")
  public ResponseEntity<BottlingResponse> getById(
      @Parameter(description = "Bottling identifier") @PathVariable UUID id,
      @Parameter(hidden = true) @AuthenticationPrincipal User user) {
    return ResponseEntity.ok(bottlingService.getById(id, user));
  }

  @Operation(
      summary = "Replace bottling",
      description = "Replaces a bottling. The source batch must be in the BOTTLED stage.")
  @ApiResponses({
    @ApiResponse(responseCode = "200", description = "Bottling updated"),
    @ApiResponse(responseCode = "400", description = "Validation error", content = @Content),
    @ApiResponse(responseCode = "401", description = "Not authenticated", content = @Content),
    @ApiResponse(
        responseCode = "403",
        description = "Organisation owner or oenologist required",
        content = @Content),
    @ApiResponse(responseCode = "404", description = "Bottling not found", content = @Content),
    @ApiResponse(
        responseCode = "409",
        description = "Source batch is inactive or not in the BOTTLED stage",
        content = @Content)
  })
  @PutMapping("/{id}")
  public ResponseEntity<BottlingResponse> update(
      @Parameter(description = "Bottling identifier") @PathVariable UUID id,
      @RequestBody @Valid BottlingRequest request,
      @Parameter(hidden = true) @AuthenticationPrincipal User user) {
    return ResponseEntity.ok(bottlingService.update(id, request, user));
  }

  @Operation(
      summary = "Delete bottling",
      description = "Deactivates the bottling. Offerings and tasks keep the historical reference.")
  @ApiResponses({
    @ApiResponse(responseCode = "204", description = "Bottling deactivated", content = @Content),
    @ApiResponse(responseCode = "401", description = "Not authenticated", content = @Content),
    @ApiResponse(
        responseCode = "403",
        description = "Organisation owner or oenologist required",
        content = @Content),
    @ApiResponse(responseCode = "404", description = "Bottling not found", content = @Content)
  })
  @DeleteMapping("/{id}")
  public ResponseEntity<Void> delete(
      @Parameter(description = "Bottling identifier") @PathVariable UUID id,
      @Parameter(hidden = true) @AuthenticationPrincipal User user) {
    bottlingService.delete(id, user);
    return ResponseEntity.noContent().build();
  }
}
