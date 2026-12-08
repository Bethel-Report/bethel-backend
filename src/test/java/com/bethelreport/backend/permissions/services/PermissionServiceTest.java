package com.bethelreport.backend.permissions.services;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import com.bethelreport.backend.bethel.entities.Bethel;
import com.bethelreport.backend.bethel.repositories.BethelRepository;
import com.bethelreport.backend.permissions.dtos.CreatePermissionRequest;
import com.bethelreport.backend.permissions.dtos.PermissionResponse;
import com.bethelreport.backend.permissions.dtos.UpdatePermissionRequest;
import com.bethelreport.backend.permissions.entities.Permission;
import com.bethelreport.backend.permissions.entities.Role;
import com.bethelreport.backend.users.entities.User;
import com.bethelreport.backend.permissions.mappers.PermissionMapper;
import com.bethelreport.backend.permissions.repositories.PermissionRepository;
import com.bethelreport.backend.users.repositories.UserRepository;
import jakarta.persistence.EntityNotFoundException;
import org.springframework.security.access.AccessDeniedException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;
import java.util.Optional;

@ExtendWith(MockitoExtension.class)
class PermissionServiceTest {

  @Mock
  private PermissionRepository permissionRepository;

  @Mock
  private UserRepository userRepository;

  @Mock
  private BethelRepository bethelRepository;

  @Mock
  private AuthorizationService authorizationService;

  private PermissionService permissionService;

  private User user;
  private Bethel bethel;

  @BeforeEach
  void setUp() {
    var mapper = org.mapstruct.factory.Mappers.getMapper(PermissionMapper.class);
    permissionService = new PermissionService(permissionRepository, userRepository,
        bethelRepository, mapper, authorizationService);
    Mockito.lenient().when(authorizationService.canAssignRole(any(), any(), any()))
        .thenReturn(true);
    user = new User();
    user.setId(1L);
    user.setActive(true);

    bethel = new Bethel();
    bethel.setId(10L);
  }

  @Test
  void shouldCreatePermissionForActiveMember() {
    CreatePermissionRequest request = new CreatePermissionRequest(1L, Role.MEMBRO_ATIVO, 10L);

    when(userRepository.findById(1L)).thenReturn(Optional.of(user));
    when(permissionRepository.existsByUserId(1L)).thenReturn(false);
    when(bethelRepository.findById(10L)).thenReturn(Optional.of(bethel));
    when(permissionRepository.save(any(Permission.class)))
        .thenAnswer(invocation -> invocation.getArgument(0));

    PermissionResponse result = permissionService.create(request);

    assertNotNull(result);
    assertEquals(Role.MEMBRO_ATIVO, result.role());
    assertEquals(user.getId(), result.userId());
    assertEquals(bethel.getId(), result.bethelId());
    assertTrue(result.active());

    var stored = new Permission();
    stored.setId(2L);
    stored.setUser(user);
    stored.setRole(Role.MEMBRO_ATIVO);
    stored.setBethel(bethel);
    stored.setActive(true);
    when(permissionRepository.findById(2L)).thenReturn(Optional.of(stored));
    assertEquals(result.role(), permissionService.findById(2L).role());

    when(authorizationService.canAssignRole(any(), any(), any())).thenReturn(false);
    var denied = org.junit.jupiter.api.Assertions.assertThrowsExactly(AccessDeniedException.class,
        () -> permissionService.findById(2L));
    assertEquals("Você não tem permissão para gerenciar este perfil", denied.getMessage());
  }

  @Test
  void deniesCreatingMemberInAnotherBethel() {
    CreatePermissionRequest request = new CreatePermissionRequest(1L, Role.MEMBRO_ATIVO, 11L);
    when(authorizationService.canAssignRole(any(), any(), any())).thenReturn(false);

    assertThrows(AccessDeniedException.class, () -> permissionService.create(request));
    verify(permissionRepository, never()).save(any(Permission.class));
  }

  @Test
  void deniesChangingGrandCouncilPermission() {
    Permission permission = new Permission();
    permission.setId(2L);
    permission.setRole(Role.GRANDE_CONSELHO);
    when(permissionRepository.findById(2L)).thenReturn(Optional.of(permission));
    when(authorizationService.canAssignRole(any(), any(), any())).thenReturn(false);

    assertThrows(AccessDeniedException.class,
        () -> permissionService.update(2L, new UpdatePermissionRequest(Role.MEMBRO_ATIVO, 10L)));
    verify(permissionRepository, never()).save(any(Permission.class));
  }

  @Test
  void councilCannotMovePermissionToAnotherBethel() {
    Permission permission = new Permission();
    permission.setId(2L);
    permission.setRole(Role.MEMBRO_ATIVO);
    permission.setBethel(bethel);
    when(permissionRepository.findById(2L)).thenReturn(Optional.of(permission));
    Bethel otherBethel = new Bethel();
    otherBethel.setId(20L);
    when(bethelRepository.findById(20L)).thenReturn(Optional.of(otherBethel));
    when(authorizationService.canAssignRole(any(), any(), any()))
        .thenAnswer(invocation -> !Long.valueOf(20L).equals(invocation.getArgument(2)));

    assertThrows(AccessDeniedException.class,
        () -> permissionService.update(2L, new UpdatePermissionRequest(Role.MEMBRO_ATIVO, 20L)));
    verify(permissionRepository, never()).save(any(Permission.class));
  }

  @Test
  void councilCannotDeletePermissionFromAnotherBethel() {
    Permission permission = new Permission();
    permission.setId(2L);
    permission.setRole(Role.MEMBRO_ATIVO);
    Bethel otherBethel = new Bethel();
    otherBethel.setId(20L);
    permission.setBethel(otherBethel);
    when(permissionRepository.findById(2L)).thenReturn(Optional.of(permission));
    when(authorizationService.canAssignRole(any(), any(), any())).thenReturn(false);

    assertThrows(AccessDeniedException.class, () -> permissionService.delete(2L));
    verify(permissionRepository, never()).delete(any(Permission.class));
  }

  @Test
  void deactivatesAndRestoresMembershipWithoutChangingOwnership() {
    Permission permission = new Permission();
    permission.setId(1L);
    permission.setRole(Role.MEMBRO_ATIVO);
    permission.setUser(user);
    permission.setBethel(bethel);
    when(permissionRepository.findById(1L)).thenReturn(Optional.of(permission));
    when(permissionRepository.save(any(Permission.class)))
        .thenAnswer(invocation -> invocation.getArgument(0));

    assertFalse(permissionService.deactivate(1L).active());
    assertTrue(permissionService.activate(1L).active());
    assertEquals(new PermissionResponse(1L, 1L, Role.MEMBRO_ATIVO, 10L, true),
        permissionService.findById(1L));
  }

  @org.junit.jupiter.params.ParameterizedTest
  @org.junit.jupiter.params.provider.CsvSource({
      "missing user, MEMBRO_ATIVO, 10, Usuário não encontrado",
      "inactive user, MEMBRO_ATIVO, 10, Não é possível atribuir perfil a usuário inativo",
      "duplicate, MEMBRO_ATIVO, 10, O usuário já possui um perfil associado",
      "global with link, GRANDE_CONSELHO, 10, Grande Conselho não deve estar associado a um Bethel",
      "local without link, CONSELHO_DE_BETHEL, , Este perfil exige um Bethel",
      "missing Bethel, MEMBRO_ATIVO, 99, Bethel não encontrado",
      "inactive Bethel, MEMBRO_ATIVO, 10, Não é possível vincular usuário a Bethel inativo",
      "missing role, , 10, O perfil é obrigatório"})
  void rejectsInvalidPermissionCreation(String partition, Role role, Long bethelId,
      String message) {
    if (!partition.equals("missing user")) {
      user.setActive(!partition.equals("inactive user"));
      when(userRepository.findById(1L)).thenReturn(Optional.of(user));
    }
    Class<? extends RuntimeException> type = switch (partition) {
      case "missing user", "missing Bethel" -> EntityNotFoundException.class;
      case "duplicate" -> IllegalStateException.class;
      default -> IllegalArgumentException.class;
    };
    if (partition.equals("duplicate")) {
      when(permissionRepository.existsByUserId(1L)).thenReturn(true);
    }
    if (partition.equals("inactive Bethel")) {
      bethel.setActive(false);
      when(bethelRepository.findById(10L)).thenReturn(Optional.of(bethel));
    }

    var request = new CreatePermissionRequest(1L, role, bethelId);
    var error = org.junit.jupiter.api.Assertions.assertThrowsExactly(type,
        () -> permissionService.create(request));
    assertEquals(message, error.getMessage());
    verify(permissionRepository, never()).save(any(Permission.class));
  }
}
