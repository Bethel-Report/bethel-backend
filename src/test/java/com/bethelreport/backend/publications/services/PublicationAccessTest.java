package com.bethelreport.backend.publications.services;

import static com.bethelreport.backend.permissions.entities.Role.*;
import static com.bethelreport.backend.publications.services.PublicationFixtures.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.bethelreport.backend.permissions.entities.Permission;
import com.bethelreport.backend.permissions.repositories.PermissionRepository;
import com.bethelreport.backend.publications.entities.PublicationAudience;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.security.access.AccessDeniedException;

class PublicationAccessTest {
  private final PermissionRepository permissions = mock(PermissionRepository.class);
  private final PublicationAccess access = new PublicationAccess(permissions);

  @ParameterizedTest
  @CsvSource({"anonymous, Autenticação necessária.", "missing email, Usuário não identificado.",
      "blank email, Usuário não identificado.",
      "missing permission, Permissão ativa não encontrada.",
      "inactive permission, Permissão ativa não encontrada.",
      "missing user, Permissão ativa não encontrada.",
      "inactive user, Permissão ativa não encontrada.",
      "missing role, Permissão ativa não encontrada.",
      "inactive Bethel, Permissão ativa não encontrada."})
  void rejectsInvalidIdentity(String scenario, String message) {
    var permission = actor(CONSELHO_DE_BETHEL, 10L);
    switch (scenario) {
      case "inactive permission" -> permission.setActive(false);
      case "missing user" -> permission.setUser(null);
      case "inactive user" -> permission.getUser().setActive(false);
      case "missing role" -> permission.setRole(null);
      case "inactive Bethel" -> permission.getBethel().setActive(false);
      default -> {
      }
    }
    if (!scenario.equals("missing permission")) {
      when(permissions.findByUserEmail(EMAIL)).thenReturn(Optional.of(permission));
    }
    var authentication = switch (scenario) {
      case "anonymous" -> null;
      case "missing email" -> jwt(null);
      case "blank email" -> jwt(" ");
      default -> jwt(EMAIL);
    };
    assertEquals(message,
        assertThrowsExactly(AccessDeniedException.class, () -> access.actor(authentication))
            .getMessage());
  }

  @Test
  void readsStatewidePublicationOnlyInsideDisplayWindow() {
    var reader = actor(MEMBRO_ATIVO, 10L);
    var item = publication(reader);
    item.setBethel(null);
    item.setAudience(PublicationAudience.ALL_BETHELS);
    assertDoesNotThrow(() -> access.requireRead(reader, item));

    item.setDisplayFrom(LocalDateTime.of(9999, 1, 1, 0, 0));
    assertThrowsExactly(AccessDeniedException.class, () -> access.requireRead(reader, item));
    item.setDisplayFrom(null);
    item.setDisplayUntil(CREATED);
    assertThrowsExactly(AccessDeniedException.class, () -> access.requireRead(reader, item));
  }

  @Test
  void readsBethelPublicationOnlyWhenTargeted() {
    var reader = actor(MEMBRO_ATIVO, 10L);
    var item = publication(reader);
    item.setAudience(PublicationAudience.BETHELS);
    item.setTargetBethelIds(Set.of(10L));
    item.setDisplayFrom(CREATED);
    assertDoesNotThrow(() -> access.requireRead(reader, item));

    item.setBethel(null);
    item.setTargetBethelIds(Set.of(20L));
    assertThrowsExactly(AccessDeniedException.class, () -> access.requireRead(reader, item));
  }

  @Test
  void readsPrivatePublicationOnlyForTargetUserWithinOwnerScope() {
    var reader = actor(MEMBRO_ATIVO, null);
    var item = publication(reader);
    item.setAudience(PublicationAudience.USERS);
    item.setTargetUserIds(Set.of(7L));
    assertDoesNotThrow(() -> access.requireRead(reader, item));

    item.setTargetUserIds(Set.of(8L));
    assertThrowsExactly(AccessDeniedException.class, () -> access.requireRead(reader, item));

    item.setTargetUserIds(Set.of(7L));
    item.setBethel(bethel(20L));
    var linkedReader = actor(MEMBRO_ATIVO, 10L);
    assertThrowsExactly(AccessDeniedException.class, () -> access.requireRead(linkedReader, item));
  }

  @Test
  void globalCouncilManagesOtherBethelsWithoutLocalLink() {
    var manager = actor(GRANDE_CONSELHO, null);
    when(permissions.findByUserEmail(EMAIL)).thenReturn(Optional.of(manager));
    assertSame(manager, access.actor(jwt(EMAIL)));
    assertTrue(access.canManage(manager, 20L));
  }

  @Test
  void localCouncilManagesOnlyItsActiveBethel() {
    var manager = actor(CONSELHO_DE_BETHEL, 10L);
    assertAll(() -> assertTrue(access.canManage(manager, 10L)),
        () -> assertFalse(access.canManage(manager, 20L)),
        () -> assertFalse(access.canManage(manager, null)));

    manager.getBethel().setActive(false);
    assertFalse(access.canManage(manager, 10L));

    manager.setBethel(null);
    assertFalse(access.canManage(manager, 10L));
  }

  @Test
  void memberCannotManageEvenWithinOwnBethel() {
    Permission member = actor(MEMBRO_ATIVO, 10L);
    assertFalse(access.canManage(member, 10L));
  }
}
