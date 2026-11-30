package com.github.DooMx3.inzynierka.service;

import com.github.DooMx3.inzynierka.dto.bottling.BottlingRequest;
import com.github.DooMx3.inzynierka.dto.bottling.BottlingResponse;
import com.github.DooMx3.inzynierka.entities.Batch;
import com.github.DooMx3.inzynierka.entities.Bottling;
import com.github.DooMx3.inzynierka.entities.Organisation;
import com.github.DooMx3.inzynierka.entities.User;
import com.github.DooMx3.inzynierka.enums.BatchStage;
import com.github.DooMx3.inzynierka.enums.RoleName;
import com.github.DooMx3.inzynierka.exceptions.InactiveResourceException;
import com.github.DooMx3.inzynierka.exceptions.InsufficientPermissionException;
import com.github.DooMx3.inzynierka.exceptions.ResourceConflictException;
import com.github.DooMx3.inzynierka.exceptions.ResourceNotFoundException;
import com.github.DooMx3.inzynierka.exceptions.UnauthorizedException;
import com.github.DooMx3.inzynierka.repositories.BatchRepository;
import com.github.DooMx3.inzynierka.repositories.BottlingRepository;
import com.github.DooMx3.inzynierka.repositories.UserRepository;
import jakarta.transaction.Transactional;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class BottlingService {
  private final BottlingRepository bottlingRepository;
  private final BatchRepository batchRepository;
  private final UserRepository userRepository;

  @Transactional
  public BottlingResponse create(BottlingRequest request, User user) {
    User authenticatedUser = getAuthenticatedUser(user);
    Organisation organisation = getActiveOrganisation(authenticatedUser);
    requireBottlingManager(authenticatedUser);

    Bottling bottling = new Bottling();
    bottling.setOrganisation(organisation);
    applyRequest(bottling, request, organisation);
    return BottlingResponse.from(bottlingRepository.save(bottling));
  }

  @Transactional
  public List<BottlingResponse> getAll(User user) {
    User authenticatedUser = getAuthenticatedUser(user);
    Organisation organisation = getActiveOrganisation(authenticatedUser);
    requireBottlingManager(authenticatedUser);
    return bottlingRepository.findByOrganisationAndActiveTrue(organisation).stream()
        .sorted(
            Comparator.comparing(Bottling::getBottledAt).reversed().thenComparing(Bottling::getId))
        .map(BottlingResponse::from)
        .toList();
  }

  @Transactional
  public BottlingResponse getById(UUID id, User user) {
    User authenticatedUser = getAuthenticatedUser(user);
    Organisation organisation = getActiveOrganisation(authenticatedUser);
    requireBottlingManager(authenticatedUser);
    return BottlingResponse.from(getActiveBottling(id, organisation));
  }

  @Transactional
  public BottlingResponse update(UUID id, BottlingRequest request, User user) {
    User authenticatedUser = getAuthenticatedUser(user);
    Organisation organisation = getActiveOrganisation(authenticatedUser);
    requireBottlingManager(authenticatedUser);
    Bottling bottling = getActiveBottling(id, organisation);
    applyRequest(bottling, request, organisation);
    try {
      return BottlingResponse.from(bottlingRepository.saveAndFlush(bottling));
    } catch (OptimisticLockingFailureException ex) {
      throw new ResourceConflictException("Bottling was modified by another request");
    }
  }

  @Transactional
  public void delete(UUID id, User user) {
    User authenticatedUser = getAuthenticatedUser(user);
    Organisation organisation = getActiveOrganisation(authenticatedUser);
    requireBottlingManager(authenticatedUser);
    Bottling bottling = getActiveBottling(id, organisation);
    bottling.setActive(false);
    bottlingRepository.save(bottling);
  }

  private void applyRequest(Bottling bottling, BottlingRequest request, Organisation organisation) {
    bottling.setBatch(getBottledBatch(request.batchId(), organisation));
    bottling.setName(request.name().trim());
    bottling.setDescription(blankToNull(request.description()));
    bottling.setQuantity(request.quantity());
    bottling.setBottledAt(request.bottledAt());
  }

  private Batch getBottledBatch(UUID id, Organisation organisation) {
    Batch batch =
        batchRepository
            .findByIdAndOrganisation(id, organisation)
            .orElseThrow(() -> new ResourceNotFoundException("Batch not found"));
    if (batch.isDeleted()) {
      throw new InactiveResourceException("Cannot access a deleted batch");
    }
    if (batch.getStage() != BatchStage.BOTTLED) {
      throw new ResourceConflictException("Source batch must be in the BOTTLED stage");
    }
    return batch;
  }

  private Bottling getActiveBottling(UUID id, Organisation organisation) {
    Bottling bottling =
        bottlingRepository
            .findByIdAndOrganisation(id, organisation)
            .orElseThrow(() -> new ResourceNotFoundException("Bottling not found"));
    if (!bottling.isActive()) {
      throw new InactiveResourceException("Cannot access an inactive bottling");
    }
    return bottling;
  }

  private String blankToNull(String value) {
    if (value == null) {
      return null;
    }
    String trimmed = value.trim();
    return trimmed.isEmpty() ? null : trimmed;
  }

  private User getAuthenticatedUser(User user) {
    if (user == null || user.getId() == null) {
      throw new UnauthorizedException("Authenticated user is required");
    }
    return userRepository
        .findById(user.getId())
        .orElseThrow(() -> new ResourceNotFoundException("User not found"));
  }

  private Organisation getActiveOrganisation(User authenticatedUser) {
    Organisation organisation = authenticatedUser.getOrganisation();
    if (organisation == null) {
      throw new InsufficientPermissionException("User is not a member of an organisation");
    }
    if (!organisation.isActive()) {
      throw new InactiveResourceException("Cannot access bottlings of an inactive organisation");
    }
    return organisation;
  }

  private void requireBottlingManager(User user) {
    if (!user.getRoles().contains(RoleName.OWNER)
        && !user.getRoles().contains(RoleName.OENOLOGIST)) {
      throw new InsufficientPermissionException(
          "Only the organisation owner or oenologist can manage bottlings");
    }
  }
}
