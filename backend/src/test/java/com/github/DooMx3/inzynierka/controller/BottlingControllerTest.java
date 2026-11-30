package com.github.DooMx3.inzynierka.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.github.DooMx3.inzynierka.config.TestSecurityConfig;
import com.github.DooMx3.inzynierka.dto.bottling.BottlingResponse;
import com.github.DooMx3.inzynierka.entities.User;
import com.github.DooMx3.inzynierka.service.BottlingService;
import com.github.DooMx3.inzynierka.service.JwtService;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(BottlingController.class)
@Import(TestSecurityConfig.class)
class BottlingControllerTest {
  private static final String BASE_URL = "/api/bottlings";

  @Autowired private MockMvc mockMvc;
  @MockitoBean private JwtService jwtService;
  @MockitoBean private BottlingService bottlingService;

  private User user;
  private UUID bottlingId;
  private UUID batchId;
  private BottlingResponse bottling;

  @BeforeEach
  void setUp() {
    user = org.mockito.Mockito.mock(User.class);
    bottlingId = UUID.randomUUID();
    batchId = UUID.randomUUID();
    bottling =
        new BottlingResponse(
            bottlingId,
            batchId,
            "Solaris 2026",
            "Estate",
            new BigDecimal("240.50"),
            LocalDateTime.of(2026, 11, 1, 10, 0),
            true);
  }

  @Test
  void shouldCreateListAndGetBottling() throws Exception {
    when(bottlingService.create(any(), eq(user))).thenReturn(bottling);
    when(bottlingService.getAll(user)).thenReturn(List.of(bottling));
    when(bottlingService.getById(bottlingId, user)).thenReturn(bottling);

    mockMvc
        .perform(
            post(BASE_URL)
                .with(authentication(authWith("OENOLOGIST")))
                .contentType(MediaType.APPLICATION_JSON)
                .content(bottlingJson()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.name").value("Solaris 2026"))
        .andExpect(jsonPath("$.batchId").value(batchId.toString()));

    mockMvc
        .perform(get(BASE_URL).with(authentication(authWith("OWNER"))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$[0].quantity").value(240.50));

    mockMvc
        .perform(get(BASE_URL + "/" + bottlingId).with(authentication(authWith("OENOLOGIST"))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.id").value(bottlingId.toString()));

    verify(bottlingService).create(any(), eq(user));
    verify(bottlingService).getAll(user);
    verify(bottlingService).getById(bottlingId, user);
  }

  @Test
  void shouldUpdateAndDeleteBottling() throws Exception {
    when(bottlingService.update(eq(bottlingId), any(), eq(user))).thenReturn(bottling);

    mockMvc
        .perform(
            put(BASE_URL + "/" + bottlingId)
                .with(authentication(authWith("OWNER")))
                .contentType(MediaType.APPLICATION_JSON)
                .content(bottlingJson()))
        .andExpect(status().isOk());

    mockMvc
        .perform(delete(BASE_URL + "/" + bottlingId).with(authentication(authWith("OENOLOGIST"))))
        .andExpect(status().isNoContent());

    verify(bottlingService).update(eq(bottlingId), any(), eq(user));
    verify(bottlingService).delete(bottlingId, user);
  }

  @Test
  void shouldRejectMissingBatchAndNonPositiveQuantity() throws Exception {
    mockMvc
        .perform(
            post(BASE_URL)
                .with(authentication(authWith("OWNER")))
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {"name":"Solaris 2026","quantity":240.50,"bottledAt":"2026-11-01T10:00:00"}
                    """))
        .andExpect(status().isBadRequest());

    mockMvc
        .perform(
            post(BASE_URL)
                .with(authentication(authWith("OWNER")))
                .contentType(MediaType.APPLICATION_JSON)
                .content(bottlingJson().replace("\"quantity\":240.50", "\"quantity\":0")))
        .andExpect(status().isBadRequest());

    verifyNoInteractions(bottlingService);
  }

  @Test
  void shouldRejectWorker() throws Exception {
    mockMvc
        .perform(get(BASE_URL).with(authentication(authWith("WORKER"))))
        .andExpect(status().isForbidden());

    verifyNoInteractions(bottlingService);
  }

  private String bottlingJson() {
    return """
        {"batchId":"%s","name":"Solaris 2026","description":"Estate","quantity":240.50,"bottledAt":"2026-11-01T10:00:00"}
        """
        .formatted(batchId);
  }

  private Authentication authWith(String... authorities) {
    return new UsernamePasswordAuthenticationToken(
        user, null, Stream.of(authorities).map(SimpleGrantedAuthority::new).toList());
  }
}
