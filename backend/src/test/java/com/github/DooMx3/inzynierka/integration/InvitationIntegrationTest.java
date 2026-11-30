package com.github.DooMx3.inzynierka.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.github.DooMx3.inzynierka.entities.Organisation;
import com.github.DooMx3.inzynierka.entities.User;
import com.github.DooMx3.inzynierka.enums.MembershipStatus;
import com.github.DooMx3.inzynierka.enums.RoleName;
import com.github.DooMx3.inzynierka.repositories.OrganisationRepository;
import com.github.DooMx3.inzynierka.repositories.UserRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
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
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("integration")
@Transactional
class InvitationIntegrationTest {

  private static final String ORGANISATION_INVITATIONS_URL = "/api/organisations/invitations";
  private static final String USER_INVITATIONS_URL = "/api/user/invitations";

  @Autowired private MockMvc mockMvc;
  @Autowired private OrganisationRepository organisationRepository;
  @Autowired private UserRepository userRepository;

  @PersistenceContext private EntityManager entityManager;

  private Organisation organisation;
  private User owner;
  private User invitee;

  @BeforeEach
  void setUp() {
    organisation =
        organisationRepository.save(
            Organisation.builder().name("Test winery").city("Test city").build());
    owner =
        saveUser(
            "owner@example.com", "Owner", organisation, MembershipStatus.MEMBER, RoleName.OWNER);
    invitee =
        saveUser("invitee@example.com", "Invitee", null, MembershipStatus.NONE, RoleName.WORKER);
  }

  @Test
  void ownerCanInviteUserAndBothCanSeePendingInvitation() throws Exception {
    mockMvc
        .perform(
            post(ORGANISATION_INVITATIONS_URL)
                .with(authenticatedAs(owner))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"invitee@example.com\"}"))
        .andExpect(status().isNoContent());

    mockMvc
        .perform(get(ORGANISATION_INVITATIONS_URL).with(authenticatedAs(owner)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$[0].userId").value(invitee.getId().toString()))
        .andExpect(jsonPath("$[0].email").value("invitee@example.com"));

    mockMvc
        .perform(get(USER_INVITATIONS_URL).with(authenticatedAs(invitee)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.organisationId").value(organisation.getId().toString()))
        .andExpect(jsonPath("$.organisationName").value("Test winery"));

    User savedInvitee = reloadUser(invitee.getId());
    assertEquals(MembershipStatus.PENDING, savedInvitee.getMembershipStatus());
    assertEquals(organisation.getId(), savedInvitee.getOrganisation().getId());
  }

  @Test
  void invitedUserCanAcceptInvitation() throws Exception {
    createPendingInvitation();

    mockMvc
        .perform(post(USER_INVITATIONS_URL + "/accept").with(authenticatedAs(invitee)))
        .andExpect(status().isNoContent());

    User savedInvitee = reloadUser(invitee.getId());
    assertEquals(MembershipStatus.MEMBER, savedInvitee.getMembershipStatus());
    assertEquals(organisation.getId(), savedInvitee.getOrganisation().getId());

    mockMvc
        .perform(get(USER_INVITATIONS_URL).with(authenticatedAs(invitee)))
        .andExpect(status().isNoContent());
  }

  @Test
  void invitedUserCanRejectInvitation() throws Exception {
    createPendingInvitation();

    mockMvc
        .perform(delete(USER_INVITATIONS_URL).with(authenticatedAs(invitee)))
        .andExpect(status().isNoContent());

    User savedInvitee = reloadUser(invitee.getId());
    assertEquals(MembershipStatus.NONE, savedInvitee.getMembershipStatus());
    assertNull(savedInvitee.getOrganisation());

    mockMvc
        .perform(get(USER_INVITATIONS_URL).with(authenticatedAs(invitee)))
        .andExpect(status().isNoContent());
  }

  @Test
  void ownerCanCancelPendingInvitation() throws Exception {
    createPendingInvitation();

    mockMvc
        .perform(
            delete(ORGANISATION_INVITATIONS_URL + "/" + invitee.getId())
                .with(authenticatedAs(owner)))
        .andExpect(status().isNoContent());

    User savedInvitee = reloadUser(invitee.getId());
    assertEquals(MembershipStatus.NONE, savedInvitee.getMembershipStatus());
    assertNull(savedInvitee.getOrganisation());

    mockMvc
        .perform(get(ORGANISATION_INVITATIONS_URL).with(authenticatedAs(owner)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$").isEmpty());
  }

  @Test
  void nonOwnerCannotInviteUser() throws Exception {
    User nonOwner =
        saveUser(
            "member@example.com",
            "Member",
            organisation,
            MembershipStatus.MEMBER,
            RoleName.OENOLOGIST);

    mockMvc
        .perform(
            post(ORGANISATION_INVITATIONS_URL)
                .with(authenticatedAs(nonOwner))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"invitee@example.com\"}"))
        .andExpect(status().isForbidden());

    User unchangedInvitee = reloadUser(invitee.getId());
    assertEquals(MembershipStatus.NONE, unchangedInvitee.getMembershipStatus());
    assertNull(unchangedInvitee.getOrganisation());
  }

  private void createPendingInvitation() {
    invitee.setOrganisation(organisation);
    invitee.setMembershipStatus(MembershipStatus.PENDING);
    invitee = userRepository.save(invitee);
  }

  private User saveUser(
      String email,
      String firstname,
      Organisation userOrganisation,
      MembershipStatus membershipStatus,
      RoleName role) {
    return userRepository.save(
        User.builder()
            .firstname(firstname)
            .lastname("Test")
            .email(email)
            .password("test-password")
            .active(true)
            .organisation(userOrganisation)
            .membershipStatus(membershipStatus)
            .roles(new HashSet<>(Set.of(role)))
            .build());
  }

  private RequestPostProcessor authenticatedAs(User user) {
    return authentication(
        new UsernamePasswordAuthenticationToken(user, null, user.getAuthorities()));
  }

  private User reloadUser(java.util.UUID userId) {
    entityManager.flush();
    entityManager.clear();
    return userRepository.findById(userId).orElseThrow();
  }
}
