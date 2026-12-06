package com.bethelreport.backend.permissions.services;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;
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
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

@ExtendWith(MockitoExtension.class)
class AuthorizationServiceTest {

  @Mock
  private PermissionRepository permissionRepository;
  private AuthorizationService authorizationService;
  private Authentication council;
  private Authentication member;
  private Authentication grandCouncil;

  @BeforeEach
  void setUp() {
    authorizationService = new AuthorizationService(permissionRepository);
    council = actor("council", Role.CONSELHO_DE_BETHEL, 10L);
    member = actor("member", Role.MEMBRO_ATIVO, 10L);
    grandCouncil = actor("global", Role.GRANDE_CONSELHO, null);
  }

  private Authentication actor(String email, Role role, Long bethelId) {
    lenient().when(permissionRepository.findByUserEmail(email))
        .thenReturn(Optional.of(permission(role, bethelId)));
    return authentication(email);
  }

  @Test
  void requiresLocalCouncilToAssignOnlyMembersWithinItsBethel() {
    assertAssignment(council, Role.MEMBRO_ATIVO, 10L, true);
    assertAssignment(council, Role.MEMBRO_ATIVO, 20L, false);
    assertAssignment(council, Role.MEMBRO_ATIVO, null, false);
    assertAssignment(council, Role.GRANDE_CONSELHO, null, false);
    assertAssignment(council, Role.CONSELHO_DE_BETHEL, 10L, false);
    assertAssignment(member, Role.MEMBRO_ATIVO, 10L, false);
    assertAssignment(council, null, 10L, false);
  }

  @Test
  void requiresGrandCouncilAssignmentsToMatchRoleScope() {
    assertAssignment(grandCouncil, Role.CONSELHO_DE_BETHEL, 10L, true);
    assertAssignment(grandCouncil, Role.CONSELHO_DE_BETHEL, null, false);
    assertAssignment(grandCouncil, Role.GRANDE_CONSELHO, null, true);
    assertAssignment(grandCouncil, Role.GRANDE_CONSELHO, 10L, false);
  }

  private void assertAssignment(Authentication actor, Role role, Long bethelId, boolean allowed) {
    assertEquals(allowed, authorizationService.canAssignRole(actor, role, bethelId),
        () -> "%s assigning %s to Bethel %s".formatted(actor, role, bethelId));
  }

  @Test
  void scopesCouncilToItsBethel() {
    assertEquals(10L, authorizationService.getAuthorizedBethelId(council));
    assertTrue(authorizationService.canAccessBethel(10L, council));
    assertFalse(authorizationService.canAccessBethel(20L, council));
    assertFalse(authorizationService.canAccessBethel(null, council));
    assertFalse(authorizationService.canManageBethel(null, council));
    assertFalse(authorizationService.hasRole(council, (Role[]) null));
  }

  @Test
  void grandCouncilCanAccessAnyBethelWithoutLocalScope() {
    assertTrue(authorizationService.canAccessBethel(20L, grandCouncil));
    assertTrue(authorizationService.canManageUsers(grandCouncil, 1L));
    assertTrue(authorizationService.canManageUsers(grandCouncil, 2L));
    assertThrows(AccessDeniedException.class,
        () -> authorizationService.getAuthorizedBethelId(grandCouncil));
  }

  @Test
  void memberCanReadOwnBethelButCannotManageIt() {
    assertTrue(authorizationService.canAccessBethel(10L, member));
    assertFalse(authorizationService.canManageBethel(10L, member));
    assertFalse(authorizationService.canManageUsers(member, 1L));
  }

  @Test
  void rejectsCouncilWithoutLocalLink() {
    var unlinked = actor("unlinked", Role.CONSELHO_DE_BETHEL, null);
    assertFalse(authorizationService.canAccessBethel(10L, unlinked));
    assertFalse(authorizationService.canManageBethel(10L, unlinked));
    assertFalse(authorizationService.canManageUsers(unlinked, 1L));
    assertAssignment(unlinked, Role.MEMBRO_ATIVO, 10L, false);
    assertThrows(AccessDeniedException.class,
        () -> authorizationService.getAuthorizedBethelId(unlinked));
  }

  @Test
  void inactivePermissionCannotAuthorizeUser() {
    var inactive = permission(Role.CONSELHO_DE_BETHEL, 10L);
    inactive.setActive(false);
    when(permissionRepository.findByUserEmail("inactive")).thenReturn(Optional.of(inactive));
    var user = authentication("inactive");
    assertFalse(authorizationService.hasRole(user, Role.CONSELHO_DE_BETHEL));
    assertFalse(authorizationService.canAccessBethel(10L, user));
    assertFalse(authorizationService.canManageBethel(10L, user));
    assertAssignment(user, Role.MEMBRO_ATIVO, 10L, false);
    assertFalse(authorizationService.canManageUsers(user));
    assertFalse(authorizationService.canManageUsers(user, 1L));
    assertFalse(authorizationService.hasActivePermission(user));
    assertThrows(AccessDeniedException.class,
        () -> authorizationService.getAuthorizedBethelId(user));
  }

  @Test
  void requiresIdentifiedJwtWithActivePermission() {
    assertTrue(authorizationService.hasActivePermission(council));
    assertFalse(authorizationService.hasActivePermission(null));
    assertFalse(authorizationService.hasActivePermission(authentication(null)));
    assertFalse(authorizationService.hasActivePermission(authentication(" ")));
    var unassigned = authentication("unassigned");
    assertFalse(authorizationService.hasActivePermission(unassigned));
    assertFalse(authorizationService.canAccessBethel(20L, unassigned));
  }

  @Test
  void councilCanManageUsersWithPermissionInOwnBethelOnly() {
    when(permissionRepository.findByUserId(1L))
        .thenReturn(Optional.of(permission(Role.MEMBRO_ATIVO, 10L)));
    when(permissionRepository.findByUserId(2L))
        .thenReturn(Optional.of(permission(Role.MEMBRO_ATIVO, 20L)));
    when(permissionRepository.findByUserId(3L))
        .thenReturn(Optional.of(permission(Role.GRANDE_CONSELHO, null)));
    assertTrue(authorizationService.canManageUsers(council, 1L));
    assertFalse(authorizationService.canManageUsers(council, 2L));
    assertFalse(authorizationService.canManageUsers(council, 3L));
  }

  private Authentication authentication(String email) {
    var jwt = Jwt.withTokenValue("token").header("alg", "none").subject("test-user");
    if (email != null) {
      jwt.claim("email", email);
    }
    return new JwtAuthenticationToken(jwt.build());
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
