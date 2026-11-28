package com.bethelreport.backend.permissions.services;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

import com.bethelreport.backend.bethel.entities.Bethel;
import com.bethelreport.backend.permissions.entities.Permission;
import com.bethelreport.backend.permissions.entities.Role;
import com.bethelreport.backend.permissions.repositories.PermissionRepository;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

@ExtendWith(MockitoExtension.class)
class AuthorizationServiceTest {

  private static final Long COUNCIL_BETHEL_ID = 10L;
  private static final Long OTHER_BETHEL_ID = 20L;

  @Mock
  private PermissionRepository permissionRepository;

  private AuthorizationService authorizationService;
  private Authentication council;
  private Authentication member;
  private Authentication grandCouncil;

  @BeforeEach
  void setUp() {
    authorizationService = new AuthorizationService(permissionRepository);
    council = authentication("council@example.com");
    member = authentication("member@example.com");
    grandCouncil = authentication("gc@example.com");
    lenient().when(permissionRepository.findByUserEmail("council@example.com"))
        .thenReturn(Optional.of(permission(Role.CONSELHO_DE_BETHEL, COUNCIL_BETHEL_ID)));
    lenient().when(permissionRepository.findByUserEmail("member@example.com"))
        .thenReturn(Optional.of(permission(Role.MEMBRO_ATIVO, COUNCIL_BETHEL_ID)));
    lenient().when(permissionRepository.findByUserEmail("gc@example.com"))
        .thenReturn(Optional.of(permission(Role.GRANDE_CONSELHO, null)));
  }

  @Test
  void requiresLocalCouncilToAssignOnlyMembersWithinItsBethel() {
    assertAll("local role assignment",
        () -> assertAssignment(council, Role.MEMBRO_ATIVO, 10L, true),
        () -> assertAssignment(council, Role.MEMBRO_ATIVO, 20L, false),
        () -> assertAssignment(council, Role.MEMBRO_ATIVO, null, false),
        () -> assertAssignment(council, Role.GRANDE_CONSELHO, null, false),
        () -> assertAssignment(council, Role.CONSELHO_DE_BETHEL, 10L, false),
        () -> assertAssignment(member, Role.MEMBRO_ATIVO, 10L, false));
  }

  @Test
  void requiresGrandCouncilAssignmentsToMatchRoleScope() {
    assertAll("global role assignment",
        () -> assertAssignment(grandCouncil, Role.CONSELHO_DE_BETHEL, 10L, true),
        () -> assertAssignment(grandCouncil, Role.CONSELHO_DE_BETHEL, null, false),
        () -> assertAssignment(grandCouncil, Role.GRANDE_CONSELHO, null, true),
        () -> assertAssignment(grandCouncil, Role.GRANDE_CONSELHO, 10L, false));
  }

  private void assertAssignment(Authentication actor, Role role, Long bethelId, boolean allowed) {
    assertEquals(allowed, authorizationService.canAssignRole(actor, role, bethelId),
        () -> "%s assigning %s to Bethel %s".formatted(actor, role, bethelId));
  }

  @Test
  void councilCanAccessOwnBethelButNotOtherBethel() {
    assertTrue(authorizationService.canAccessBethel(COUNCIL_BETHEL_ID, council));
    assertFalse(authorizationService.canAccessBethel(OTHER_BETHEL_ID, council));
  }

  @Test
  void grandCouncilCanAccessAnyBethel() {
    assertTrue(authorizationService.canAccessBethel(OTHER_BETHEL_ID, grandCouncil));
  }

  @Test
  void memberCanReadOwnBethelButCannotManageIt() {
    assertTrue(authorizationService.canAccessBethel(COUNCIL_BETHEL_ID, member));
    assertFalse(authorizationService.canManageBethel(COUNCIL_BETHEL_ID, member));
  }

  @Test
  void unassignedUserCannotAccessProtectedBethel() {
    assertFalse(authorizationService.canAccessBethel(OTHER_BETHEL_ID,
        authentication("unassigned@example.com")));
  }

  @Test
  void inactivePermissionCannotAuthorizeUser() {
    Permission inactivePermission = permission(Role.CONSELHO_DE_BETHEL, COUNCIL_BETHEL_ID);
    inactivePermission.setActive(false);
    Authentication inactiveUser = authentication("inactive@example.com");
    when(permissionRepository.findByUserEmail("inactive@example.com"))
        .thenReturn(Optional.of(inactivePermission));

    assertFalse(authorizationService.hasRole(inactiveUser, Role.CONSELHO_DE_BETHEL));
    assertFalse(authorizationService.canAccessBethel(COUNCIL_BETHEL_ID, inactiveUser));
    assertFalse(
        authorizationService.canAssignRole(inactiveUser, Role.MEMBRO_ATIVO, COUNCIL_BETHEL_ID));
    assertFalse(authorizationService.canManageUsers(inactiveUser));
  }

  @Test
  void councilCanManageUsersWithPermissionInOwnBethelOnly() {
    when(permissionRepository.findByUserId(1L))
        .thenReturn(Optional.of(permission(Role.MEMBRO_ATIVO, COUNCIL_BETHEL_ID)));
    when(permissionRepository.findByUserId(2L))
        .thenReturn(Optional.of(permission(Role.MEMBRO_ATIVO, OTHER_BETHEL_ID)));

    assertTrue(authorizationService.canManageUsers(council, 1L));
    assertFalse(authorizationService.canManageUsers(council, 2L));
  }

  @Test
  void grandCouncilCanManageUsersFromAnyBethel() {
    assertTrue(authorizationService.canManageUsers(grandCouncil, 1L));
    assertTrue(authorizationService.canManageUsers(grandCouncil, 2L));
  }

  private Authentication authentication(String email) {
    Jwt jwt = Jwt.withTokenValue("token").header("alg", "none").claim("email", email).build();
    return new JwtAuthenticationToken(jwt);
  }

  private Permission permission(Role role, Long bethelId) {
    Permission permission = new Permission();
    permission.setRole(role);
    if (bethelId != null) {
      Bethel bethel = new Bethel();
      bethel.setId(bethelId);
      permission.setBethel(bethel);
    }
    return permission;
  }
}
