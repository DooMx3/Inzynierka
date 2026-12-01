package com.github.DooMx3.inzynierka.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.github.DooMx3.inzynierka.entities.Batch;
import com.github.DooMx3.inzynierka.entities.Bottling;
import com.github.DooMx3.inzynierka.entities.Organisation;
import com.github.DooMx3.inzynierka.entities.User;
import com.github.DooMx3.inzynierka.enums.BatchStage;
import com.github.DooMx3.inzynierka.enums.RoleName;
import com.github.DooMx3.inzynierka.repositories.BatchRepository;
import com.github.DooMx3.inzynierka.repositories.BottlingRepository;
import com.github.DooMx3.inzynierka.repositories.OrganisationRepository;
import com.github.DooMx3.inzynierka.repositories.UserRepository;
import com.jayway.jsonpath.JsonPath;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("integration")
@Transactional
class BottlingIntegrationTest {

  private static final String BASE_URL = "/api/bottlings";

  @Autowired private MockMvc mockMvc;
  @Autowired private OrganisationRepository organisationRepository;
  @Autowired private BatchRepository batchRepository;
  @Autowired private BottlingRepository bottlingRepository;
  @Autowired private UserRepository userRepository;
  @Autowired private PlatformTransactionManager transactionManager;

  @PersistenceContext private EntityManager entityManager;

  private Organisation organisation;
  private Batch bottledBatch;
  private User owner;

  @BeforeEach
  void setUp() {
    organisation =
        organisationRepository.save(
            Organisation.builder().name("Test winery").city("Test city").build());
    bottledBatch = saveBatch(organisation, BatchStage.BOTTLED);
    owner = saveUser("owner@example.com", organisation, RoleName.OWNER);
  }

  @Test
  void ownerCanCreateListUpdateAndSoftDeleteBottling() throws Exception {
    MvcResult created =
        mockMvc
            .perform(
                post(BASE_URL)
                    .with(authenticatedAs(owner))
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(bottlingJson(bottledBatch.getId(), "  Solaris 2026  ", "240.50")))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.batchId").value(bottledBatch.getId().toString()))
            .andExpect(jsonPath("$.name").value("Solaris 2026"))
            .andExpect(jsonPath("$.description").value("Estate"))
            .andExpect(jsonPath("$.quantity").value(240.50))
            .andExpect(jsonPath("$.active").value(true))
            .andReturn();

    String bottlingId = JsonPath.read(created.getResponse().getContentAsString(), "$.id");

    mockMvc
        .perform(get(BASE_URL).with(authenticatedAs(owner)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$[0].id").value(bottlingId))
        .andExpect(jsonPath("$[0].name").value("Solaris 2026"));

    mockMvc
        .perform(get(BASE_URL + "/" + bottlingId).with(authenticatedAs(owner)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.bottledAt").value("2026-11-01T10:00:00"));

    mockMvc
        .perform(
            put(BASE_URL + "/" + bottlingId)
                .with(authenticatedAs(owner))
                .contentType(MediaType.APPLICATION_JSON)
                .content(bottlingJson(bottledBatch.getId(), "Reserve", "180.00")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.name").value("Reserve"))
        .andExpect(jsonPath("$.quantity").value(180.00));

    mockMvc
        .perform(delete(BASE_URL + "/" + bottlingId).with(authenticatedAs(owner)))
        .andExpect(status().isNoContent());

    mockMvc
        .perform(get(BASE_URL).with(authenticatedAs(owner)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$").isEmpty());

    mockMvc
        .perform(get(BASE_URL + "/" + bottlingId).with(authenticatedAs(owner)))
        .andExpect(status().isConflict());

    entityManager.flush();
    entityManager.clear();
    Bottling stored = bottlingRepository.findById(UUID.fromString(bottlingId)).orElseThrow();
    assertFalse(stored.isActive());
    assertEquals("Reserve", stored.getName());
    assertEquals(2L, stored.getVersion());
  }

  @Test
  void oenologistCanCreateBottling() throws Exception {
    User oenologist = saveUser("oenologist@example.com", organisation, RoleName.OENOLOGIST);

    mockMvc
        .perform(
            post(BASE_URL)
                .with(authenticatedAs(oenologist))
                .contentType(MediaType.APPLICATION_JSON)
                .content(bottlingJson(bottledBatch.getId(), "Cuvee", "90.00")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.name").value("Cuvee"));

    assertEquals(1, activeBottlings().size());
  }

  @Test
  void cannotBottleBatchThatIsNotBottled() throws Exception {
    Batch fermenting = saveBatch(organisation, BatchStage.FERMENTING);

    mockMvc
        .perform(
            post(BASE_URL)
                .with(authenticatedAs(owner))
                .contentType(MediaType.APPLICATION_JSON)
                .content(bottlingJson(fermenting.getId(), "Solaris 2026", "240.50")))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.error").value("Source batch must be in the BOTTLED stage"));

    assertEquals(0, activeBottlings().size());
  }

  @Test
  void cannotBottleBatchFromAnotherOrganisation() throws Exception {
    Organisation other =
        organisationRepository.save(
            Organisation.builder().name("Other winery").city("Other city").build());
    Batch foreignBatch = saveBatch(other, BatchStage.BOTTLED);

    mockMvc
        .perform(
            post(BASE_URL)
                .with(authenticatedAs(owner))
                .contentType(MediaType.APPLICATION_JSON)
                .content(bottlingJson(foreignBatch.getId(), "Solaris 2026", "240.50")))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.error").value("Batch not found"));

    assertEquals(0, activeBottlings().size());
  }

  @Test
  void workerCannotManageBottlings() throws Exception {
    User worker = saveUser("worker@example.com", organisation, RoleName.WORKER);

    mockMvc.perform(get(BASE_URL).with(authenticatedAs(worker))).andExpect(status().isForbidden());

    mockMvc
        .perform(
            post(BASE_URL)
                .with(authenticatedAs(worker))
                .contentType(MediaType.APPLICATION_JSON)
                .content(bottlingJson(bottledBatch.getId(), "Solaris 2026", "240.50")))
        .andExpect(status().isForbidden());

    assertEquals(0, activeBottlings().size());
  }

  @Test
  void staleUpdateCannotOverwriteCommittedDeletion() throws Exception {
    TransactionTemplate tx = new TransactionTemplate(transactionManager);
    tx.setPropagationBehavior(TransactionTemplate.PROPAGATION_REQUIRES_NEW);

    PersistedBottling fixture =
        tx.execute(
            status -> {
              Organisation lockedOrganisation =
                  organisationRepository.save(
                      Organisation.builder().name("Lock winery").city("Lock city").build());
              Batch batch = saveBatch(lockedOrganisation, BatchStage.BOTTLED);
              Bottling bottling = saveBottling(lockedOrganisation, batch);
              return new PersistedBottling(
                  lockedOrganisation.getId(), batch.getId(), bottling.getId());
            });
    try {
      CountDownLatch loaded = new CountDownLatch(2);
      CountDownLatch deleted = new CountDownLatch(1);
      AtomicReference<Throwable> deleteFailure = new AtomicReference<>();
      AtomicReference<Throwable> updateFailure = new AtomicReference<>();

      Thread deleter =
          new Thread(
              () -> {
                try {
                  tx.executeWithoutResult(
                      status -> {
                        Bottling current =
                            bottlingRepository.findById(fixture.bottlingId()).orElseThrow();
                        loaded.countDown();
                        await(loaded);
                        current.setActive(false);
                        bottlingRepository.saveAndFlush(current);
                      });
                } catch (Throwable ex) {
                  deleteFailure.set(ex);
                } finally {
                  deleted.countDown();
                }
              });

      Thread updater =
          new Thread(
              () -> {
                try {
                  tx.executeWithoutResult(
                      status -> {
                        Bottling current =
                            bottlingRepository.findById(fixture.bottlingId()).orElseThrow();
                        loaded.countDown();
                        await(loaded);
                        await(deleted);
                        current.setName("Restored");
                        current.setActive(true);
                        bottlingRepository.saveAndFlush(current);
                      });
                } catch (Throwable ex) {
                  updateFailure.set(ex);
                }
              });

      deleter.start();
      updater.start();
      deleter.join(5_000);
      updater.join(5_000);

      assertNull(deleteFailure.get());
      assertInstanceOf(OptimisticLockingFailureException.class, updateFailure.get());

      Bottling stored =
          tx.execute(status -> bottlingRepository.findById(fixture.bottlingId()).orElseThrow());
      assertFalse(stored.isActive());
      assertEquals("Solaris 2026", stored.getName());
    } finally {
      tx.executeWithoutResult(
          status -> {
            bottlingRepository.deleteById(fixture.bottlingId());
            batchRepository.deleteById(fixture.batchId());
            Organisation lockedOrganisation =
                organisationRepository.findById(fixture.organisationId()).orElseThrow();
            lockedOrganisation.setActive(false);
            organisationRepository.save(lockedOrganisation);
          });
    }
  }

  private List<Bottling> activeBottlings() {
    return bottlingRepository.findByOrganisationAndActiveTrue(organisation);
  }

  private Batch saveBatch(Organisation batchOrganisation, BatchStage stage) {
    Batch batch = new Batch();
    batch.setOrganisation(batchOrganisation);
    batch.setStage(stage);
    batch.setQuantity(new BigDecimal("500.00"));
    return batchRepository.save(batch);
  }

  private Bottling saveBottling(Organisation bottlingOrganisation, Batch batch) {
    Bottling bottling = new Bottling();
    bottling.setOrganisation(bottlingOrganisation);
    bottling.setBatch(batch);
    bottling.setName("Solaris 2026");
    bottling.setQuantity(new BigDecimal("240.50"));
    bottling.setBottledAt(LocalDateTime.of(2026, 11, 1, 10, 0));
    return bottlingRepository.save(bottling);
  }

  private User saveUser(String email, Organisation userOrganisation, RoleName role) {
    return userRepository.save(
        User.builder()
            .firstname("Test")
            .lastname("User")
            .email(email)
            .password("test-password")
            .active(true)
            .organisation(userOrganisation)
            .roles(new HashSet<>(Set.of(role)))
            .build());
  }

  private String bottlingJson(UUID batchId, String name, String quantity) {
    return """
        {"batchId":"%s","name":"%s","description":" Estate ","quantity":%s,"bottledAt":"2026-11-01T10:00:00"}
        """
        .formatted(batchId, name, quantity);
  }

  private RequestPostProcessor authenticatedAs(User user) {
    return authentication(
        new UsernamePasswordAuthenticationToken(user, null, user.getAuthorities()));
  }

  private static void await(CountDownLatch latch) {
    try {
      if (!latch.await(5, TimeUnit.SECONDS)) {
        throw new AssertionError("timed out waiting for the other bottling transaction");
      }
    } catch (InterruptedException ex) {
      Thread.currentThread().interrupt();
      throw new AssertionError(ex);
    }
  }

  private record PersistedBottling(UUID organisationId, UUID batchId, UUID bottlingId) {}
}
