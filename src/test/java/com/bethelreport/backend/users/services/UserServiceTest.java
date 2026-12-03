package com.bethelreport.backend.users.services;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.ArgumentMatchers.eq;

import com.bethelreport.backend.bethel.entities.Bethel;
import com.bethelreport.backend.exceptions.DuplicateEmailException;
import com.bethelreport.backend.exceptions.UserNotFoundException;
import com.bethelreport.backend.invitations.entities.Invitation;
import com.bethelreport.backend.invitations.entities.InvitationStatus;
import com.bethelreport.backend.invitations.repositories.InvitationRepository;
import com.bethelreport.backend.keycloak.services.KeycloakUserService;
import com.bethelreport.backend.pagination.Pagination;
import com.bethelreport.backend.permissions.entities.Permission;
import com.bethelreport.backend.permissions.entities.Role;
import com.bethelreport.backend.permissions.repositories.PermissionRepository;
import com.bethelreport.backend.permissions.services.AuthorizationService;
import com.bethelreport.backend.permissions.services.PermissionService;
import com.bethelreport.backend.users.dtos.CreateUserRequest;
import com.bethelreport.backend.users.dtos.UpdateUserRequest;
import com.bethelreport.backend.users.dtos.UserFilters;
import com.bethelreport.backend.users.dtos.UserProfileResponse;
import com.bethelreport.backend.users.dtos.UserResponse;
import com.bethelreport.backend.users.entities.User;
import com.bethelreport.backend.users.mappers.UserMapper;
import com.bethelreport.backend.users.mappers.UserMapperImpl;
import com.bethelreport.backend.users.repositories.UserRepository;
import org.mockito.Mockito;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.access.AccessDeniedException;

class UserServiceTest {
  private final UserRepository userRepository = mock(UserRepository.class);
  private final UserMapper userMapper = new UserMapperImpl();
  private final PermissionService permissionService = mock(PermissionService.class);
  private final AuthorizationService authorizationService = mock(AuthorizationService.class);
  private final InvitationRepository invitationRepository = mock(InvitationRepository.class);
  private final PermissionRepository permissionRepository = mock(PermissionRepository.class);
  private final KeycloakUserService keycloakUserService = mock(KeycloakUserService.class);
  private final UserService userService = new UserService(userRepository, userMapper,
      permissionService, authorizationService, invitationRepository, permissionRepository,
      keycloakUserService);
  private final Authentication authentication = authentication("council@example.com");
  private final Authentication authenticationOwner = authentication("owner@example.com");

  @BeforeEach
  void setUp() {
    SecurityContextHolder.getContext().setAuthentication(authentication);
    when(authorizationService.canManageUsers(eq(authentication), any(Long.class))).thenReturn(true);
    when(authorizationService.isGrandeConselho(authentication)).thenReturn(false);
    when(authorizationService.hasRole(authentication, Role.CONSELHO_DE_BETHEL)).thenReturn(true);
    when(authorizationService.getAuthorizedBethelId(authentication)).thenReturn(10L);
  }

  @Test
  void createsUserSuccessfully() {
    CreateUserRequest request = new CreateUserRequest("user@example.com", "Test User",
        LocalDate.of(1990, 1, 1), "City", "Address", true, false, true, false);

    when(userRepository.existsByEmailIgnoreCase("user@example.com")).thenReturn(false);
    when(userRepository.saveAndFlush(any(User.class))).thenAnswer(invocation -> {
      User saved = invocation.getArgument(0);
      saved.setId(1L);
      return saved;
    });
    when(invitationRepository.findByEmailIgnoreCaseAndStatus("user@example.com",
        InvitationStatus.PENDING)).thenReturn(Optional.empty());

    when(keycloakUserService.provisionUser("user@example.com", "Test User", null))
        .thenReturn("new-identity");
    UserResponse response = userService.createUser(request);
    verify(keycloakUserService).sendInvitationActionsEmail("new-identity");

    assertEquals(1L, response.id());
    assertEquals("user@example.com", response.email());
    assertEquals("Test User", response.name());
    assertTrue(response.active());
    assertTrue(response.volunteer());
    assertTrue(response.member());
    assertFalse(response.masonicRelationship());
    assertFalse(response.sponsorship());
  }

  @Test
  void createsUserAndMarksInvitationAsAccepted() {
    CreateUserRequest request = new CreateUserRequest("invited@example.com", "Invited User",
        LocalDate.of(1995, 3, 15), "City", "Address", false, false, false, false);

    Invitation pendingInvitation = new Invitation();
    pendingInvitation.setId(10L);
    pendingInvitation.setKeycloakUserId("invited-identity");
    pendingInvitation.setEmail("invited@example.com");
    pendingInvitation.setStatus(InvitationStatus.PENDING);

    when(userRepository.existsByEmailIgnoreCase("invited@example.com")).thenReturn(false);
    when(userRepository.saveAndFlush(any(User.class))).thenAnswer(invocation -> {
      User saved = invocation.getArgument(0);
      saved.setId(2L);
      return saved;
    });
    when(invitationRepository.findByEmailIgnoreCaseAndStatus("invited@example.com",
        InvitationStatus.PENDING)).thenReturn(Optional.of(pendingInvitation));
    when(invitationRepository.save(any(Invitation.class)))
        .thenAnswer(invocation -> invocation.getArgument(0));

    userService.createUser(request);

    assertEquals(InvitationStatus.ACCEPTED, pendingInvitation.getStatus());
    verify(invitationRepository).save(pendingInvitation);
    verify(keycloakUserService).sendInvitationActionsEmail("invited-identity");
    verify(keycloakUserService, never()).provisionUser(any(), any(), any());
  }

  @Test
  void createUserThrowsOnDuplicateEmail() {
    CreateUserRequest request = new CreateUserRequest("dup@example.com", "User",
        LocalDate.of(1990, 1, 1), "City", "Address", false, false, false, false);

    when(userRepository.existsByEmailIgnoreCase("dup@example.com")).thenReturn(true);

    assertThrows(DuplicateEmailException.class, () -> userService.createUser(request));
    verify(userRepository, never()).save(any());
  }

  @Test
  void removesNewIdentityOnRollbackAfterEmailFailure() {
    CreateUserRequest request = new CreateUserRequest("new@example.com", "New User",
        LocalDate.of(1990, 1, 1), "City", "Address", false, false, false, false);
    when(keycloakUserService.provisionUser("new@example.com", "New User", null))
        .thenReturn("new-identity");
    when(userRepository.saveAndFlush(any(User.class)))
        .thenAnswer(invocation -> invocation.getArgument(0));
    Mockito.doThrow(new IllegalStateException("Email unavailable")).when(keycloakUserService)
        .sendInvitationActionsEmail("new-identity");

    TransactionSynchronizationManager.initSynchronization();
    try {
      assertThrows(IllegalStateException.class, () -> userService.createUser(request));
      verify(userRepository).saveAndFlush(any(User.class));
      for (TransactionSynchronization synchronization : TransactionSynchronizationManager
          .getSynchronizations()) {
        synchronization.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK);
      }
      verify(keycloakUserService).deleteUser("new-identity");
    } finally {
      TransactionSynchronizationManager.clearSynchronization();
    }
  }

  @Test
  void doesNotSendEmailWhenPersistenceFails() {
    CreateUserRequest request = new CreateUserRequest("new@example.com", "New User",
        LocalDate.of(1990, 1, 1), "City", "Address", false, false, false, false);
    when(keycloakUserService.provisionUser("new@example.com", "New User", null))
        .thenReturn("new-identity");
    when(userRepository.saveAndFlush(any(User.class)))
        .thenThrow(new IllegalStateException("Database unavailable"));

    assertThrows(IllegalStateException.class, () -> userService.createUser(request));
    verify(keycloakUserService, never()).sendInvitationActionsEmail(any());
  }

  @Test
  void doesNotDeleteExistingInvitationIdentityOnRollback() {
    CreateUserRequest request = new CreateUserRequest("invited@example.com", "Invited User",
        LocalDate.of(1990, 1, 1), "City", "Address", false, false, false, false);
    Invitation invitation = new Invitation();
    invitation.setKeycloakUserId("existing-identity");
    when(invitationRepository.findByEmailIgnoreCaseAndStatus(request.email(),
        InvitationStatus.PENDING)).thenReturn(Optional.of(invitation));
    Mockito.doThrow(new IllegalStateException("Email unavailable")).when(keycloakUserService)
        .sendInvitationActionsEmail("existing-identity");

    TransactionSynchronizationManager.initSynchronization();
    try {
      assertThrows(IllegalStateException.class, () -> userService.createUser(request));
      assertTrue(TransactionSynchronizationManager.getSynchronizations().isEmpty());
      verify(keycloakUserService, never()).deleteUser(any());
      verify(keycloakUserService, never()).provisionUser(any(), any(), any());
    } finally {
      TransactionSynchronizationManager.clearSynchronization();
    }
  }

  @Test
  void councilFiltersUsersOnlyWithinAuthorizedBethel() {
    User user = buildUser(1L, "a@example.com", true);
    when(userRepository.searchUsers("a@example.com", 10L, true, Role.MEMBRO_ATIVO,
        Pagination.request(0, 20)))
        .thenReturn(new PageImpl<>(List.of(user), Pagination.request(0, 20), 1));

    UserFilters filters = new UserFilters(" a@example.com ", 99L, true, Role.MEMBRO_ATIVO);
    Page<UserResponse> result = userService.listUsers(filters, Pagination.request(0, 20));

    assertEquals(1, result.getNumberOfElements());
    assertEquals("a@example.com", result.getContent().getFirst().email());
    verify(userRepository).searchUsers("a@example.com", 10L, true, Role.MEMBRO_ATIVO,
        Pagination.request(0, 20));
  }

  @Test
  void grandCouncilCanApplyFiltersAcrossAllBethels() {
    when(authorizationService.isGrandeConselho(authentication)).thenReturn(true);
    User user = buildUser(1L, "gc@example.com", false);
    when(userRepository.searchUsers("gc@example.com", 20L, false, Role.CONSELHO_DE_BETHEL,
        Pagination.request(0, 20)))
        .thenReturn(new PageImpl<>(List.of(user), Pagination.request(0, 20), 1));

    Page<UserResponse> result = userService.listUsers(
        new UserFilters("gc@example.com", 20L, false, Role.CONSELHO_DE_BETHEL),
        Pagination.request(0, 20));

    assertEquals(1, result.getNumberOfElements());
    assertEquals("gc@example.com", result.getContent().getFirst().email());
    verify(userRepository).searchUsers("gc@example.com", 20L, false, Role.CONSELHO_DE_BETHEL,
        Pagination.request(0, 20));
  }

  @Test
  void grandCouncilCanListUsersWithoutBethelScope() {
    when(authorizationService.isGrandeConselho(authentication)).thenReturn(true);
    User user = buildUser(1L, "any@example.com", true);
    when(userRepository.searchUsers(null, null, null, null, Pagination.request(0, 20)))
        .thenReturn(new PageImpl<>(List.of(user), Pagination.request(0, 20), 1));

    Page<UserResponse> result = userService.listUsers(null, Pagination.request(0, 20));

    assertEquals(1, result.getNumberOfElements());
    verify(userRepository).searchUsers(null, null, null, null, Pagination.request(0, 20));
  }

  @Test
  void getsUserById() {
    User user = buildUser(1L, "a@example.com", true);
    when(userRepository.findById(1L)).thenReturn(Optional.of(user));

    UserResponse response = userService.getUserById(1L, authentication);

    assertEquals(1L, response.id());
    assertEquals("a@example.com", response.email());
  }

  @Test
  void getUserByIdThrowsWhenNotFound() {
    when(userRepository.findById(99L)).thenReturn(Optional.empty());

    assertThrows(UserNotFoundException.class, () -> userService.getUserById(99L, authentication));
    verify(authorizationService, never()).canManageUsers(authentication, 99L);
  }

  @Test
  void deniesManagingUserFromAnotherBethel() {
    when(userRepository.findById(20L))
        .thenReturn(Optional.of(buildUser(20L, "another@example.com", true)));
    when(authorizationService.canManageUsers(authentication, 20L)).thenReturn(false);

    assertThrows(AccessDeniedException.class, () -> userService.getUserById(20L, authentication));
    verify(userRepository).findById(20L);
    verify(authorizationService).canManageUsers(authentication, 20L);
  }

  @Test
  void updatesUserSuccessfully() {
    User existing = buildUser(1L, "old@example.com", true);
    when(userRepository.findById(1L)).thenReturn(Optional.of(existing));
    when(userRepository.existsByEmailIgnoreCase("new@example.com")).thenReturn(false);
    when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

    UpdateUserRequest request = new UpdateUserRequest("new@example.com", "New Name",
        LocalDate.of(1995, 5, 5), "New City", "New Address", true, true, true, true);

    UserResponse response = userService.updateUser(1L, request, authentication);

    assertEquals("new@example.com", response.email());
    assertEquals("New Name", response.name());
    assertTrue(response.volunteer());
  }

  @Test
  void updateUserAllowsSameEmail() {
    User existing = buildUser(1L, "same@example.com", true);
    when(userRepository.findById(1L)).thenReturn(Optional.of(existing));
    when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

    UpdateUserRequest request = new UpdateUserRequest("same@example.com", "Updated",
        LocalDate.of(1990, 1, 1), "City", "Addr", false, false, false, false);

    UserResponse response = userService.updateUser(1L, request, authentication);

    assertEquals("same@example.com", response.email());
    verify(userRepository, never()).existsByEmailIgnoreCase(any());
  }

  @Test
  void updateUserThrowsOnDuplicateEmail() {
    User existing = buildUser(1L, "old@example.com", true);
    when(userRepository.findById(1L)).thenReturn(Optional.of(existing));
    when(userRepository.existsByEmailIgnoreCase("taken@example.com")).thenReturn(true);

    UpdateUserRequest request = new UpdateUserRequest("taken@example.com", "Name",
        LocalDate.of(1990, 1, 1), "City", "Addr", false, false, false, false);

    assertThrows(DuplicateEmailException.class,
        () -> userService.updateUser(1L, request, authentication));
    verify(userRepository, never()).save(any());
  }

  @Test
  void activatesUser() {
    User user = buildUser(1L, "a@example.com", false);
    when(userRepository.findById(1L)).thenReturn(Optional.of(user));
    when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

    UserResponse response = userService.activateUser(1L, authentication);

    assertTrue(response.active());
  }

  @Test
  void deactivatesUser() {
    User user = buildUser(1L, "a@example.com", true);
    when(userRepository.findById(1L)).thenReturn(Optional.of(user));
    when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

    UserResponse response = userService.deactivateUser(1L, authentication);

    assertFalse(response.active());
    Mockito.verify(permissionService).deactivateByUserId(1L);
  }

  @Test
  void deletesAndAnonymizesOwnAccountAndRevokesRelatedAccess() {
    User user = buildUser(7L, "owner@example.com", true);
    user.setKeycloakUserId("identity-7");
    Invitation acceptedInvitation = new Invitation();
    acceptedInvitation.setEmail("owner@example.com");
    acceptedInvitation.setKeycloakUserId("identity-7");
    acceptedInvitation.setStatus(InvitationStatus.ACCEPTED);
    when(userRepository.findByEmailIgnoreCase("owner@example.com")).thenReturn(Optional.of(user));
    when(invitationRepository.findByEmailIgnoreCase("owner@example.com"))
        .thenReturn(Optional.of(acceptedInvitation));

    userService.deleteOwnAccount(authenticationOwner);

    assertFalse(user.isActive());
    assertEquals("deleted+7@deleted.invalid", user.getEmail());
    assertEquals("Conta excluída", user.getName());
    assertNull(user.getKeycloakUserId());
    assertNotNull(user.getDeletedAt());
    assertNotNull(user.getAnonymizedAt());
    assertEquals("deleted+7@deleted.invalid", acceptedInvitation.getEmail());
    assertNull(acceptedInvitation.getKeycloakUserId());
    verify(userRepository).save(user);
    verify(invitationRepository).save(acceptedInvitation);
    verify(permissionService).deactivateByUserId(7L);
    verify(keycloakUserService).deleteUser("identity-7");
  }

  @Test
  void schedulesKeycloakDeletionOnlyAfterDatabaseCommit() {
    User user = buildUser(8L, "owner@example.com", true);
    user.setKeycloakUserId("identity-8");
    when(userRepository.findByEmailIgnoreCase("owner@example.com")).thenReturn(Optional.of(user));
    TransactionSynchronizationManager.initSynchronization();
    try {
      userService.deleteOwnAccount(authenticationOwner);

      verify(keycloakUserService, never()).deleteUser(any());
      TransactionSynchronizationManager.getSynchronizations()
          .forEach(TransactionSynchronization::afterCommit);
      verify(keycloakUserService).deleteUser("identity-8");
    } finally {
      TransactionSynchronizationManager.clearSynchronization();
    }
  }

  @Test
  void rejectsOwnAccountDeletionWithoutJwtAuthentication() {
    assertThrows(AccessDeniedException.class,
        () -> userService.deleteOwnAccount(mock(Authentication.class)));
    verify(userRepository, never()).findByEmailIgnoreCase(any());
  }

  @Test
  void throwsWhenOwnAccountDoesNotExist() {
    when(userRepository.findByEmailIgnoreCase("council@example.com")).thenReturn(Optional.empty());

    assertThrows(UserNotFoundException.class, () -> userService.deleteOwnAccount(authentication));
    verify(permissionService, never()).deactivateByUserId(any());
    verify(keycloakUserService, never()).deleteUser(any());
  }

  @Test
  void activateThrowsWhenUserNotFound() {
    when(userRepository.findById(99L)).thenReturn(Optional.empty());

    assertThrows(UserNotFoundException.class, () -> userService.activateUser(99L, authentication));
  }

  @Test
  void deactivateThrowsWhenUserNotFound() {
    when(userRepository.findById(99L)).thenReturn(Optional.empty());

    assertThrows(UserNotFoundException.class,
        () -> userService.deactivateUser(99L, authentication));
  }

  @Test
  void getsAuthenticatedUserWithPermission() {
    User user = buildUser(1L, "council@example.com", true);
    Bethel bethel = new Bethel();
    bethel.setId(10L);
    bethel.setName("Bethel Test");
    Permission permission = new Permission();
    permission.setRole(Role.CONSELHO_DE_BETHEL);
    permission.setBethel(bethel);
    permission.setActive(true);

    when(userRepository.findByEmailIgnoreCase("council@example.com")).thenReturn(Optional.of(user));
    when(permissionRepository.findByUserEmail("council@example.com"))
        .thenReturn(Optional.of(permission));

    UserProfileResponse response = userService.getAuthenticatedUser(authentication);

    assertEquals(1L, response.id());
    assertEquals("council@example.com", response.email());
    assertEquals(Role.CONSELHO_DE_BETHEL, response.permission().role());
    assertEquals(10L, response.permission().bethelId());
    assertEquals("Bethel Test", response.permission().bethelName());
  }

  @Test
  void getsAuthenticatedUserWithoutPermission() {
    User user = buildUser(1L, "council@example.com", true);

    when(userRepository.findByEmailIgnoreCase("council@example.com")).thenReturn(Optional.of(user));
    when(permissionRepository.findByUserEmail("council@example.com")).thenReturn(Optional.empty());

    UserProfileResponse response = userService.getAuthenticatedUser(authentication);

    assertEquals(1L, response.id());
    assertEquals("council@example.com", response.email());
    assertEquals(null, response.permission());
  }

  @Test
  void getAuthenticatedUserThrowsWhenUserNotFound() {
    when(userRepository.findByEmailIgnoreCase("council@example.com")).thenReturn(Optional.empty());

    assertThrows(UserNotFoundException.class,
        () -> userService.getAuthenticatedUser(authentication));
  }

  private User buildUser(Long id, String email, boolean active) {
    User user = new User();
    user.setId(id);
    user.setEmail(email);
    user.setName("Test User");
    user.setBirthday(LocalDate.of(1990, 1, 1));
    user.setActive(active);
    user.setCity("City");
    user.setAddress("Address");
    return user;
  }

  private Authentication authentication(String email) {
    Jwt jwt = Jwt.withTokenValue("token").header("alg", "none").claim("email", email).build();
    return new JwtAuthenticationToken(jwt);
  }
}
