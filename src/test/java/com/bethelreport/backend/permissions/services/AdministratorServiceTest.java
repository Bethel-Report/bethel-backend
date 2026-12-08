package com.bethelreport.backend.permissions.services;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrowsExactly;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bethelreport.backend.bethel.entities.Bethel;
import com.bethelreport.backend.bethel.repositories.BethelRepository;
import com.bethelreport.backend.pagination.Pagination;
import com.bethelreport.backend.permissions.dtos.CreatePermissionRequest;
import com.bethelreport.backend.permissions.dtos.UpdatePermissionRequest;
import com.bethelreport.backend.permissions.entities.Permission;
import com.bethelreport.backend.permissions.entities.Role;
import com.bethelreport.backend.permissions.mappers.PermissionMapper;
import com.bethelreport.backend.permissions.repositories.PermissionRepository;
import com.bethelreport.backend.users.entities.User;
import com.bethelreport.backend.users.repositories.UserRepository;
import jakarta.persistence.EntityNotFoundException;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mapstruct.factory.Mappers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

@ExtendWith(MockitoExtension.class)
class AdministratorServiceTest {
  @Mock
  private PermissionRepository permissions;
  @Mock
  private UserRepository users;
  @Mock
  private BethelRepository bethels;
  private PermissionService service;
  private User user;
  private Bethel bethel;
  private Permission existing;
  private Permission actor;

  @BeforeEach
  void setUp() {
    service = new PermissionService(permissions, users, bethels,
        Mappers.getMapper(PermissionMapper.class), new AuthorizationService(permissions));
    user = new User();
    user.setId(1L);
    user.setActive(true);
    bethel = new Bethel();
    bethel.setId(10L);
    existing = new Permission();
    existing.setId(2L);
    existing.setRole(Role.CONSELHO_DE_BETHEL);
    existing.setBethel(bethel);
    existing.setUser(user);
    actor = new Permission();
    actor.setRole(Role.GRANDE_CONSELHO);
    actor.setBethel(bethel);
    Jwt jwt = Jwt.withTokenValue("test").header("alg", "none").claim("email", "actor@example.com")
        .build();
    SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));
    when(permissions.findByUserEmail("actor@example.com")).thenReturn(Optional.of(actor));
  }

  @AfterEach
  void clearContext() {
    SecurityContextHolder.clearContext();
  }

  @Test
  void createsMovesAndRemovesAdministrativeLink() {
    when(users.findById(1L)).thenReturn(Optional.of(user));
    when(bethels.findById(10L)).thenReturn(Optional.of(bethel));
    when(permissions.save(any())).thenAnswer(i -> {
      Permission saved = i.getArgument(0);
      saved.setId(2L);
      return saved;
    });
    var response = service.create(request());
    assertEquals(1L, response.userId());
    assertEquals(10L, response.bethelId());
    assertEquals(Role.CONSELHO_DE_BETHEL, response.role());
    assertTrue(response.active());

    var saved = org.mockito.ArgumentCaptor.forClass(Permission.class);
    verify(permissions).save(saved.capture());
    when(permissions.findById(2L)).thenReturn(Optional.of(saved.getValue()));
    Bethel destination = new Bethel();
    destination.setId(20L);
    when(bethels.findById(20L)).thenReturn(Optional.of(destination));

    var moved = service.update(2L, new UpdatePermissionRequest(Role.CONSELHO_DE_BETHEL, 20L));
    assertEquals(2L, moved.id());
    assertEquals(1L, moved.userId());
    assertEquals(20L, moved.bethelId());
    service.delete(2L);
    verify(permissions).delete(saved.getValue());
  }

  @Test
  void rejectsCreatingLinkForUnknownInactiveOrLinkedUserAndUnknownOrInactiveBethel() {
    assertThrowsExactly(EntityNotFoundException.class, () -> service.create(request()));

    when(users.findById(1L)).thenReturn(Optional.of(user));
    user.setActive(false);
    assertThrowsExactly(IllegalArgumentException.class, () -> service.create(request()));
    user.setActive(true);

    when(permissions.existsByUserId(1L)).thenReturn(true);
    assertThrowsExactly(IllegalStateException.class, () -> service.create(request()));
    when(permissions.existsByUserId(1L)).thenReturn(false);

    assertThrowsExactly(EntityNotFoundException.class, () -> service.create(request()));
    bethel.setActive(false);
    when(bethels.findById(10L)).thenReturn(Optional.of(bethel));
    assertThrowsExactly(IllegalArgumentException.class, () -> service.create(request()));
    verify(permissions, never()).save(any());
  }

  @Test
  void rejectsInactiveBethelOrInactiveUserAdministratorButAllowsDemotion() {
    bethel.setActive(false);
    when(permissions.findById(2L)).thenReturn(Optional.of(existing));
    when(bethels.findById(10L)).thenReturn(Optional.of(bethel));
    assertThrowsExactly(IllegalArgumentException.class,
        () -> service.update(2L, new UpdatePermissionRequest(Role.CONSELHO_DE_BETHEL, 10L)));
    verify(permissions, never()).save(any());

    bethel.setActive(true);
    user.setActive(false);
    existing.setActive(false);
    assertEquals("Não é possível atribuir perfil a usuário inativo",
        assertThrowsExactly(IllegalArgumentException.class, () -> service.activate(2L))
            .getMessage());
    assertFalse(existing.isActive());

    assertEquals("Não é possível atribuir perfil a usuário inativo",
        assertThrowsExactly(IllegalArgumentException.class,
            () -> service.update(2L, new UpdatePermissionRequest(Role.CONSELHO_DE_BETHEL, 10L)))
            .getMessage());
    verify(permissions, never()).save(any());
    when(permissions.save(existing)).thenReturn(existing);
    assertEquals(Role.MEMBRO_ATIVO,
        service.update(2L, new UpdatePermissionRequest(Role.MEMBRO_ATIVO, 10L)).role());
    assertEquals(Role.MEMBRO_ATIVO, existing.getRole());
  }

  @Test
  void listsActiveAdministratorsOnlyForExistingBethel() {
    var page = Pagination.request(0, 20);
    assertThrowsExactly(EntityNotFoundException.class,
        () -> service.findAdministratorsByBethelId(10L, page));

    when(bethels.existsById(10L)).thenReturn(true);
    when(permissions.findAllByBethelIdAndRoleAndActiveTrueAndUserActiveTrueOrderByIdAsc(10L,
        Role.CONSELHO_DE_BETHEL, page))
        .thenReturn(new PageImpl<>(List.of(existing), page, 1), Page.empty(page));
    assertEquals(1L,
        service.findAdministratorsByBethelId(10L, page).getContent().getFirst().userId());
    assertTrue(service.findAdministratorsByBethelId(10L, page).isEmpty());
  }

  @Test
  void otherRolesCannotManageAdministrators() {
    when(permissions.findById(2L)).thenReturn(Optional.of(existing));
    assertAll(Arrays.stream(Role.values()).filter(role -> role != Role.GRANDE_CONSELHO)
        .map(role -> () -> {
          actor.setRole(role);
          assertAll(role.name(),
              () -> assertThrowsExactly(AccessDeniedException.class,
                  () -> service.create(request())),
              () -> assertThrowsExactly(AccessDeniedException.class,
                  () -> service.update(2L, new UpdatePermissionRequest(Role.MEMBRO_ATIVO, 10L))),
              () -> assertThrowsExactly(AccessDeniedException.class, () -> service.delete(2L)),
              () -> assertThrowsExactly(AccessDeniedException.class, () -> service.activate(2L)),
              () -> assertThrowsExactly(AccessDeniedException.class, () -> service.deactivate(2L)),
              () -> assertThrowsExactly(AccessDeniedException.class,
                  () -> service.findAdministratorsByBethelId(10L, Pagination.request(0, 20))));
        }));
    verify(permissions, never()).save(any());
    verify(permissions, never()).delete(any(Permission.class));
  }

  @Test
  void deniesPromotionByLocalCouncilAndCreationByInactiveGrandCouncil() {
    actor.setActive(false);
    assertThrowsExactly(AccessDeniedException.class, () -> service.create(request()));

    actor.setActive(true);
    actor.setRole(Role.CONSELHO_DE_BETHEL);
    existing.setRole(Role.MEMBRO_ATIVO);
    when(permissions.findById(2L)).thenReturn(Optional.of(existing));
    when(bethels.findById(10L)).thenReturn(Optional.of(bethel));
    assertThrowsExactly(AccessDeniedException.class,
        () -> service.update(2L, new UpdatePermissionRequest(Role.CONSELHO_DE_BETHEL, 10L)));
    assertEquals(Role.MEMBRO_ATIVO, existing.getRole());
    verify(permissions, never()).save(any());
  }

  private CreatePermissionRequest request() {
    return new CreatePermissionRequest(1L, Role.CONSELHO_DE_BETHEL, 10L);
  }
}
