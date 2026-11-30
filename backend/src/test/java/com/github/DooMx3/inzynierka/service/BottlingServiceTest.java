package com.github.DooMx3.inzynierka.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.github.DooMx3.inzynierka.dto.bottling.BottlingRequest;
import com.github.DooMx3.inzynierka.dto.bottling.BottlingResponse;
import com.github.DooMx3.inzynierka.entities.Batch;
import com.github.DooMx3.inzynierka.entities.Bottling;
import com.github.DooMx3.inzynierka.entities.Organisation;
import com.github.DooMx3.inzynierka.entities.User;
import com.github.DooMx3.inzynierka.enums.BatchStage;
import com.github.DooMx3.inzynierka.enums.RoleName;
import com.github.DooMx3.inzynierka.exceptions.InactiveResourceException;
import com.github.DooMx3.inzynierka.exceptions.ResourceConflictException;
import com.github.DooMx3.inzynierka.exceptions.ResourceNotFoundException;
import com.github.DooMx3.inzynierka.repositories.BatchRepository;
import com.github.DooMx3.inzynierka.repositories.BottlingRepository;
import com.github.DooMx3.inzynierka.repositories.UserRepository;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.orm.ObjectOptimisticLockingFailureException;

@ExtendWith(MockitoExtension.class)
class BottlingServiceTest {
  @Mock private BottlingRepository bottlingRepository;
  @Mock private BatchRepository batchRepository;
  @Mock private UserRepository userRepository;
  @InjectMocks private BottlingService service;

  private Organisation organisation;
  private User oenologist;
  private Batch bottledBatch;

  @BeforeEach
  void setUp() {
    organisation = Organisation.builder().id(UUID.randomUUID()).active(true).build();
    oenologist =
        User.builder()
            .id(UUID.randomUUID())
            .organisation(organisation)
            .roles(new HashSet<>(Set.of(RoleName.OENOLOGIST)))
            .build();
    bottledBatch = batch(BatchStage.BOTTLED, false);
  }

  @Test
  void shouldCreateBottlingWhenBatchIsBottled() {
    when(userRepository.findById(oenologist.getId())).thenReturn(Optional.of(oenologist));
    when(batchRepository.findByIdAndOrganisation(bottledBatch.getId(), organisation))
        .thenReturn(Optional.of(bottledBatch));
    when(bottlingRepository.save(any(Bottling.class)))
        .thenAnswer(
            invocation -> {
              Bottling saved = invocation.getArgument(0);
              saved.setId(UUID.randomUUID());
              return saved;
            });

    BottlingResponse response =
        service.create(request(bottledBatch.getId(), "  Solaris 2026  "), oenologist);

    assertEquals(bottledBatch.getId(), response.batchId());
    assertEquals("Solaris 2026", response.name());
    assertEquals(new BigDecimal("240.50"), response.quantity());
    assertEquals(true, response.active());
  }

  @Test
  void shouldRejectBatchThatIsNotBottled() {
    Batch fermenting = batch(BatchStage.FERMENTING, false);
    when(userRepository.findById(oenologist.getId())).thenReturn(Optional.of(oenologist));
    when(batchRepository.findByIdAndOrganisation(fermenting.getId(), organisation))
        .thenReturn(Optional.of(fermenting));

    assertThrows(
        ResourceConflictException.class,
        () -> service.create(request(fermenting.getId(), "Solaris 2026"), oenologist));
  }

  @Test
  void shouldRejectMissingBatch() {
    UUID missingId = UUID.randomUUID();
    when(userRepository.findById(oenologist.getId())).thenReturn(Optional.of(oenologist));
    when(batchRepository.findByIdAndOrganisation(missingId, organisation))
        .thenReturn(Optional.empty());

    assertThrows(
        ResourceNotFoundException.class,
        () -> service.create(request(missingId, "Solaris 2026"), oenologist));
  }

  @Test
  void shouldRejectDeletedBatch() {
    Batch deleted = batch(BatchStage.BOTTLED, true);
    when(userRepository.findById(oenologist.getId())).thenReturn(Optional.of(oenologist));
    when(batchRepository.findByIdAndOrganisation(deleted.getId(), organisation))
        .thenReturn(Optional.of(deleted));

    assertThrows(
        InactiveResourceException.class,
        () -> service.create(request(deleted.getId(), "Solaris 2026"), oenologist));
  }

  @Test
  void shouldUpdateBottling() {
    Bottling bottling = bottling(bottledBatch);
    Batch replacement = batch(BatchStage.BOTTLED, false);
    when(userRepository.findById(oenologist.getId())).thenReturn(Optional.of(oenologist));
    when(bottlingRepository.findByIdAndOrganisation(bottling.getId(), organisation))
        .thenReturn(Optional.of(bottling));
    when(batchRepository.findByIdAndOrganisation(replacement.getId(), organisation))
        .thenReturn(Optional.of(replacement));
    when(bottlingRepository.saveAndFlush(any(Bottling.class)))
        .thenAnswer(invocation -> invocation.getArgument(0));

    BottlingResponse response =
        service.update(bottling.getId(), request(replacement.getId(), "Reserve"), oenologist);

    assertEquals(replacement.getId(), response.batchId());
    assertEquals("Reserve", response.name());
    verify(bottlingRepository).saveAndFlush(bottling);
  }

  @Test
  void shouldRejectStaleUpdateAfterConcurrentChange() {
    Bottling bottling = bottling(bottledBatch);
    when(userRepository.findById(oenologist.getId())).thenReturn(Optional.of(oenologist));
    when(bottlingRepository.findByIdAndOrganisation(bottling.getId(), organisation))
        .thenReturn(Optional.of(bottling));
    when(batchRepository.findByIdAndOrganisation(bottledBatch.getId(), organisation))
        .thenReturn(Optional.of(bottledBatch));
    when(bottlingRepository.saveAndFlush(any(Bottling.class)))
        .thenThrow(new ObjectOptimisticLockingFailureException(Bottling.class, bottling.getId()));

    assertThrows(
        ResourceConflictException.class,
        () ->
            service.update(bottling.getId(), request(bottledBatch.getId(), "Reserve"), oenologist));
  }

  @Test
  void shouldSoftDeleteBottling() {
    Bottling bottling = bottling(bottledBatch);
    when(userRepository.findById(oenologist.getId())).thenReturn(Optional.of(oenologist));
    when(bottlingRepository.findByIdAndOrganisation(bottling.getId(), organisation))
        .thenReturn(Optional.of(bottling));

    service.delete(bottling.getId(), oenologist);

    assertFalse(bottling.isActive());
    verify(bottlingRepository).save(bottling);
  }

  @Test
  void shouldRejectInactiveBottling() {
    Bottling bottling = bottling(bottledBatch);
    bottling.setActive(false);
    when(userRepository.findById(oenologist.getId())).thenReturn(Optional.of(oenologist));
    when(bottlingRepository.findByIdAndOrganisation(bottling.getId(), organisation))
        .thenReturn(Optional.of(bottling));

    assertThrows(
        InactiveResourceException.class, () -> service.getById(bottling.getId(), oenologist));
  }

  private Batch batch(BatchStage stage, boolean deleted) {
    Batch batch = new Batch();
    batch.setId(UUID.randomUUID());
    batch.setOrganisation(organisation);
    batch.setStage(stage);
    batch.setDeleted(deleted);
    batch.setQuantity(new BigDecimal("500.00"));
    return batch;
  }

  private Bottling bottling(Batch batch) {
    Bottling bottling = new Bottling();
    bottling.setId(UUID.randomUUID());
    bottling.setOrganisation(organisation);
    bottling.setBatch(batch);
    bottling.setName("Solaris 2026");
    bottling.setQuantity(new BigDecimal("240.50"));
    bottling.setBottledAt(LocalDateTime.of(2026, 11, 1, 10, 0));
    bottling.setActive(true);
    return bottling;
  }

  private BottlingRequest request(UUID batchId, String name) {
    return new BottlingRequest(
        batchId, name, " Estate ", new BigDecimal("240.50"), LocalDateTime.of(2026, 11, 1, 10, 0));
  }
}
