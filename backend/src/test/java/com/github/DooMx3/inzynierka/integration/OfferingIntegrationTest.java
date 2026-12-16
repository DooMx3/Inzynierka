package com.github.DooMx3.inzynierka.integration;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.github.DooMx3.inzynierka.entities.Batch;
import com.github.DooMx3.inzynierka.entities.Bottling;
import com.github.DooMx3.inzynierka.entities.Offering;
import com.github.DooMx3.inzynierka.entities.Organisation;
import com.github.DooMx3.inzynierka.entities.User;
import com.github.DooMx3.inzynierka.enums.BatchStage;
import com.github.DooMx3.inzynierka.enums.RoleName;
import com.github.DooMx3.inzynierka.repositories.BatchRepository;
import com.github.DooMx3.inzynierka.repositories.BottlingRepository;
import com.github.DooMx3.inzynierka.repositories.OfferingRepository;
import com.github.DooMx3.inzynierka.repositories.OrganisationRepository;
import com.github.DooMx3.inzynierka.repositories.UserRepository;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("integration")
@Transactional
class OfferingIntegrationTest {

  private static final String BASE_URL = "/api/offerings";

  @Autowired private MockMvc mockMvc;
  @Autowired private OrganisationRepository organisationRepository;
  @Autowired private BatchRepository batchRepository;
  @Autowired private BottlingRepository bottlingRepository;
  @Autowired private OfferingRepository offeringRepository;
  @Autowired private UserRepository userRepository;

  private Organisation organisation;
  private Bottling wine;
  private User owner;

  @BeforeEach
  void setUp() {
    organisation =
        organisationRepository.save(
            Organisation.builder().name("Test winery").city("Test city").build());

    Batch batch = new Batch();
    batch.setOrganisation(organisation);
    batch.setStage(BatchStage.BOTTLED);
    batch.setQuantity(new BigDecimal("100.00"));
    batch = batchRepository.save(batch);

    wine = new Bottling();
    wine.setOrganisation(organisation);
    wine.setBatch(batch);
    wine.setName("Reserve");
    wine.setDescription("Dry red");
    wine.setQuantity(new BigDecimal("50.00"));
    wine.setBottledAt(LocalDateTime.now());
    wine = bottlingRepository.save(wine);

    owner =
        userRepository.save(
            User.builder()
                .firstname("Test")
                .lastname("Owner")
                .email("owner@example.com")
                .password("test-password")
                .active(true)
                .organisation(organisation)
                .roles(new HashSet<>(Set.of(RoleName.OWNER)))
                .build());
  }

  @Test
  void guestCanReadPersistedOffering() throws Exception {
    Offering offering =
        offeringRepository.save(
            Offering.builder()
                .organisation(organisation)
                .wine(wine)
                .name("Reserve offering")
                .description("Aged reserve")
                .price(125)
                .build());

    mockMvc
        .perform(get(BASE_URL))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$[0].id").value(offering.getId().toString()))
        .andExpect(jsonPath("$[0].wineName").value("Reserve"))
        .andExpect(jsonPath("$[0].price").value(125));

    mockMvc
        .perform(get(BASE_URL + "/" + offering.getId()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.organisationId").value(organisation.getId().toString()))
        .andExpect(jsonPath("$.wineId").value(wine.getId().toString()));
  }

  @Test
  void guestCanReadOfferingBatchHistory() throws Exception {
    Offering offering =
        offeringRepository.save(
            Offering.builder()
                .organisation(organisation)
                .wine(wine)
                .name("Reserve offering")
                .description("Aged reserve")
                .price(125)
                .build());

    mockMvc
        .perform(get(BASE_URL + "/" + offering.getId() + "/history"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.batch.id").value(wine.getBatch().getId().toString()))
        .andExpect(jsonPath("$.batch.stage").value(BatchStage.BOTTLED.name()))
        .andExpect(jsonPath("$.batch.quantity").value(100.0))
        .andExpect(jsonPath("$.harvestSources").isArray())
        .andExpect(jsonPath("$.harvestSources").isEmpty())
        .andExpect(jsonPath("$.sourceChanges").isEmpty())
        .andExpect(jsonPath("$.targetChanges").isEmpty());
  }

  @Test
  void ownerCanCreateOfferingAndGuestCanReadIt() throws Exception {
    mockMvc
        .perform(
            post(BASE_URL)
                .with(
                    authentication(
                        new UsernamePasswordAuthenticationToken(
                            owner, null, owner.getAuthorities())))
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {"wineId":"%s","name":"Reserve offering","description":"Aged reserve","price":150}
                    """
                        .formatted(wine.getId())))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.wineId").value(wine.getId().toString()))
        .andExpect(jsonPath("$.name").value("Reserve offering"))
        .andExpect(jsonPath("$.price").value(150));

    mockMvc
        .perform(get(BASE_URL))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$[0].wineName").value("Reserve"))
        .andExpect(jsonPath("$[0].name").value("Reserve offering"))
        .andExpect(jsonPath("$[0].price").value(150));

    org.junit.jupiter.api.Assertions.assertEquals(1, offeringRepository.count());
  }

  @Test
  void nonOwnerCannotCreateOffering() throws Exception {
    User nonOwner =
        userRepository.save(
            User.builder()
                .firstname("Test")
                .lastname("Member")
                .email("member@example.com")
                .password("test-password")
                .active(true)
                .organisation(organisation)
                .roles(new HashSet<>(Set.of(RoleName.OENOLOGIST)))
                .build());

    mockMvc
        .perform(
            post(BASE_URL)
                .with(
                    authentication(
                        new UsernamePasswordAuthenticationToken(
                            nonOwner, null, nonOwner.getAuthorities())))
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {"wineId":"%s","name":"Reserve offering","price":150}
                    """
                        .formatted(wine.getId())))
        .andExpect(status().isForbidden());

    org.junit.jupiter.api.Assertions.assertEquals(0, offeringRepository.count());
  }
}
