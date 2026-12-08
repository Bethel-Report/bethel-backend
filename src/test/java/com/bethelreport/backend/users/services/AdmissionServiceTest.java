package com.bethelreport.backend.users.services;

import org.junit.jupiter.params.provider.CsvSource;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrowsExactly;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentCaptor.forClass;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bethelreport.backend.bethel.entities.Bethel;
import com.bethelreport.backend.invitations.entities.Invitation;
import com.bethelreport.backend.invitations.entities.InvitationStatus;
import com.bethelreport.backend.invitations.repositories.InvitationRepository;
import com.bethelreport.backend.permissions.entities.Permission;
import com.bethelreport.backend.permissions.entities.Role;
import com.bethelreport.backend.permissions.repositories.PermissionRepository;
import com.bethelreport.backend.users.dtos.CompleteAdmissionRequest;
import com.bethelreport.backend.users.entities.User;
import com.bethelreport.backend.users.mappers.UserMapper;
import com.bethelreport.backend.users.repositories.UserRepository;
import java.time.LocalDate;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.params.ParameterizedTest;
import org.mapstruct.factory.Mappers;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.oauth2.jwt.Jwt;

class AdmissionServiceTest {
  private final UserRepository userRepository = mock(UserRepository.class);
  private final InvitationRepository invitationRepository = mock(InvitationRepository.class);
  private final UserMapper userMapper = Mappers.getMapper(UserMapper.class);
  private final PermissionRepository permissionRepository = mock(PermissionRepository.class);
  private final AdmissionService admissionService = new AdmissionService(userRepository,
      invitationRepository, mock(UserService.class), userMapper, permissionRepository);

  @Test
  void completesAdmissionAndLinksPermissionToPersistedIdentity() {
    String email = "invited@example.com";
    Jwt token = Jwt.withTokenValue("test-token").header("alg", "none").subject("identity-id")
        .claim("email", email).claim("email_verified", true).build();
    Invitation invitation = new Invitation();
    invitation.setKeycloakUserId("identity-id");
    invitation.setStatus(InvitationStatus.PENDING);
    invitation.setRole(Role.MEMBRO_ATIVO);
    Bethel bethel = new Bethel();
    invitation.setBethel(bethel);
    CompleteAdmissionRequest request = new CompleteAdmissionRequest("Nome",
        LocalDate.of(2000, 1, 1), "Fortaleza", "Rua de teste", false, false, true, false);
    User savedUser = new User();
    savedUser.setId(123L);
    savedUser.setEmail(email);
    savedUser.setName(request.name());
    when(invitationRepository.findByEmailForUpdate(email)).thenReturn(Optional.of(invitation));
    when(userRepository.save(any(User.class))).thenReturn(savedUser);

    var denied = assertThrowsExactly(AccessDeniedException.class,
        () -> admissionService.complete(jwt(email, false), request));
    assertEquals("O email não foi verificado.", denied.getMessage());
    assertEquals(InvitationStatus.PENDING, invitation.getStatus());
    verifyNoInteractions(userRepository, permissionRepository, invitationRepository);

    var unrelatedIdentity = Jwt.withTokenValue("test-token").header("alg", "none")
        .subject("different-identity").claim("email", email).claim("email_verified", true).build();
    var wrongIdentity = assertThrowsExactly(AccessDeniedException.class,
        () -> admissionService.complete(unrelatedIdentity, request));
    assertEquals("Este convite não pertence ao usuário autenticado.", wrongIdentity.getMessage());
    assertEquals(InvitationStatus.PENDING, invitation.getStatus());
    verifyNoInteractions(userRepository, permissionRepository);

    var response = admissionService.complete(token, request);

    var user = forClass(User.class);
    verify(userRepository).save(user.capture());
    assertEquals(email, user.getValue().getEmail());
    assertEquals("identity-id", user.getValue().getKeycloakUserId());
    assertEquals(request.name(), user.getValue().getName());
    assertEquals(123L, response.id());
    assertEquals(email, response.email());

    var permission = forClass(Permission.class);
    verify(permissionRepository).save(permission.capture());
    assertSame(savedUser, permission.getValue().getUser());
    assertEquals(Role.MEMBRO_ATIVO, permission.getValue().getRole());
    assertSame(bethel, permission.getValue().getBethel());
    assertTrue(permission.getValue().isActive());
    assertEquals(InvitationStatus.ACCEPTED, invitation.getStatus());
    verify(invitationRepository).save(invitation);
  }

  @ParameterizedTest
  @ValueSource(booleans = {true, false})
  void admitsRegisteredUserOnlyWhenActive(boolean active) {
    String email = "user@example.com";
    User user = new User();
    user.setActive(active);
    when(userRepository.findByEmailIgnoreCase(email)).thenReturn(Optional.of(user));

    assertEquals(active, admissionService.admittedUser(jwt(email, true)));
  }

  @Test
  void admitsUserWithPendingInvitation() {
    String email = "invited@example.com";

    when(userRepository.findByEmailIgnoreCase(email)).thenReturn(Optional.empty());
    when(invitationRepository.existsByEmailIgnoreCaseAndStatus(email, InvitationStatus.PENDING))
        .thenReturn(true);

    assertTrue(admissionService.admittedUser(jwt(email, true)));
  }

  @Test
  void rejectsUserWithoutInvitationOrUserRecord() {
    String email = "unknown@example.com";

    when(userRepository.findByEmailIgnoreCase(email)).thenReturn(Optional.empty());
    when(invitationRepository.existsByEmailIgnoreCaseAndStatus(email, InvitationStatus.PENDING))
        .thenReturn(false);

    assertFalse(admissionService.admittedUser(jwt(email, true)));
  }

  @ParameterizedTest
  @CsvSource({"user@example.com, false", ", true", "'   ', true"})
  void rejectsInvalidIdentityClaims(String email, boolean verified) {
    var builder = Jwt.withTokenValue("test-token").header("alg", "none").claim("email_verified",
        verified);
    if (email != null) {
      builder.claim("email", email);
    }
    assertFalse(admissionService.admittedUser(builder.build()));
  }

  private Jwt jwt(String email, boolean emailVerified) {
    return Jwt.withTokenValue("test-token").header("alg", "none").claim("email", email)
        .claim("email_verified", emailVerified).build();
  }
}
