package com.bethelreport.backend.publications.services;

import static com.bethelreport.backend.permissions.entities.Role.*;
import static com.bethelreport.backend.publications.entities.PublicationAudience.*;
import static com.bethelreport.backend.publications.entities.PublicationType.ACTIVITY;
import static com.bethelreport.backend.publications.services.PublicationFixtures.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.bethelreport.backend.bethel.repositories.BethelRepository;
import com.bethelreport.backend.notifications.services.NotificationService;
import com.bethelreport.backend.permissions.repositories.PermissionRepository;
import com.bethelreport.backend.publications.dtos.PublicationDetailResponse.Target;
import com.bethelreport.backend.publications.entities.Publication;
import com.bethelreport.backend.publications.mappers.PublicationMapperImpl;
import com.bethelreport.backend.publications.repositories.PublicationRepository;
import com.bethelreport.backend.users.repositories.UserRepository;
import jakarta.persistence.EntityNotFoundException;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.AccessDeniedException;

class PublicationServiceTest {
  private final PublicationRepository publications = mock(PublicationRepository.class);
  private final BethelRepository bethels = mock(BethelRepository.class);
  private final UserRepository users = mock(UserRepository.class);
  private final PermissionRepository permissions = mock(PermissionRepository.class);
  private final PublicationService service = new PublicationService(publications,
      new PublicationRules(bethels, permissions, new PublicationDateRules()),
      new PublicationAccess(permissions), new PublicationMapperImpl(), bethels, users);
  private final org.springframework.security.core.Authentication authentication = jwt(EMAIL);

  @Test
  void preservesAuthorAndCreationTimeWhenUpdatingWithinScope() {
    var author = actor(CONSELHO_DE_BETHEL, 10L);
    when(permissions.findByUserEmail(EMAIL)).thenReturn(Optional.of(author));
    when(bethels.findById(10L)).thenReturn(Optional.of(author.getBethel()));
    var notifications = mock(NotificationService.class);
    service.setNotificationService(notifications);
    var request = request(ACTIVITY, 10L, BETHELS, Set.of(10L), Set.of());
    var published = new java.util.concurrent.atomic.AtomicReference<Publication>();
    when(publications.save(any())).thenAnswer(call -> {
      Publication saved = call.getArgument(0);
      saved.setId(1L);
      published.set(saved);
      return saved;
    });

    author.setRole(MEMBRO_ATIVO);
    assertThrowsExactly(AccessDeniedException.class, () -> service.create(request, authentication));
    assertNull(published.get());
    author.setRole(CONSELHO_DE_BETHEL);
    var created = service.create(request, authentication);
    assertEquals(7L, created.authorId());
    assertEquals("Title", created.title());
    verify(notifications).notifyPublication(published.get());
    when(publications.findForUpdate(1L)).thenReturn(Optional.of(published.get()));
    var editor = actor(CONSELHO_DE_BETHEL, 10L);
    editor.getUser().setId(8L);
    when(permissions.findByUserEmail("editor")).thenReturn(Optional.of(editor));
    var edited = new com.bethelreport.backend.publications.dtos.PublicationRequest(" Edited ",
        request.content(), request.type(), request.activityDate(), request.bethelId(),
        request.audience(), request.targetBethelIds(), request.targetUserIds(),
        request.displayFrom(), request.displayUntil());
    var updated = service.update(1L, edited, jwt("editor"));
    assertEquals("Edited", updated.title());
    assertEquals(created.authorId(), updated.authorId());
    assertEquals(created.createdAt(), updated.createdAt());
    assertEquals(10L, updated.bethelId());
    assertThrowsExactly(AccessDeniedException.class, () -> service.update(1L,
        request(ACTIVITY, 20L, BETHELS, Set.of(20L), Set.of()), authentication));
    assertEquals(10L, published.get().getBethel().getId());
  }

  @ParameterizedTest
  @CsvSource({"-1, 1", "0, 0", "0, 101"})
  void rejectsOutOfRangePaginationBeforeQuerying(int page, int size) {
    when(permissions.findByUserEmail(EMAIL))
        .thenReturn(Optional.of(actor(CONSELHO_DE_BETHEL, 10L)));
    assertThrowsExactly(IllegalArgumentException.class, () -> service.list(page, size,
        Sort.Direction.ASC, null, null, null, false, authentication));
    verifyNoInteractions(publications);
  }

  @ParameterizedTest
  @CsvSource({"'', , false", "' Title ', Title, true"})
  void normalizesTitleAndRestrictsManagement(String title, String expected, boolean management) {
    var owner = actor(CONSELHO_DE_BETHEL, 10L);
    when(permissions.findByUserEmail(EMAIL)).thenReturn(Optional.of(owner));
    var page = PageRequest.of(0, 100, Sort.by(Sort.Direction.ASC, "timelineAt", "id"));
    when(publications.findFeed(eq(management), eq(false), eq(10L), eq(7L), any(), isNull(),
        isNull(), eq(expected), eq(page)))
        .thenReturn(new PageImpl<>(List.of(publication(owner)), page, 1));

    var result = service.list(0, 100, Sort.Direction.ASC, null, null, title, management,
        authentication);
    assertEquals(List.of("Original"), result.map(value -> value.title()).getContent());
    if (management) {
      owner.setRole(MEMBRO_ATIVO);
      assertThrowsExactly(AccessDeniedException.class,
          () -> service.list(0, 100, Sort.Direction.ASC, null, null, title, true, authentication));
    }
  }

  @Test
  void returnsNamedTargetsOnlyWhenActorCanManage() {
    var owner = actor(CONSELHO_DE_BETHEL, 10L);
    var item = publication(owner);
    item.setTargetUserIds(Set.of(7L));
    when(permissions.findByUserEmail(EMAIL)).thenReturn(Optional.of(owner));
    when(publications.findById(1L)).thenReturn(Optional.of(item));
    when(bethels.findAllById(Set.of(10L))).thenReturn(List.of(owner.getBethel()));
    when(users.findAllById(Set.of(7L))).thenReturn(List.of(owner.getUser()));

    item.setDisplayUntil(CREATED);
    var detail = service.get(1L, true, authentication);
    assertEquals(List.of(new Target(10L, "Bethel 10")), detail.targetBethelIds());
    assertEquals(List.of(new Target(7L, "Selected user")), detail.targetUserIds());
    owner.setRole(MEMBRO_ATIVO);
    assertThrowsExactly(AccessDeniedException.class, () -> service.get(1L, true, authentication));
    assertThrowsExactly(AccessDeniedException.class, () -> service.get(1L, false, authentication));
    item.setDisplayUntil(null);
    var publicDetail = service.get(1L, false, authentication);
    assertNull(publicDetail.targetBethelIds());
    assertNull(publicDetail.targetUserIds());
    assertThrowsExactly(EntityNotFoundException.class, () -> service.find(99L));
    assertThrowsExactly(EntityNotFoundException.class, () -> service.update(99L,
        request(ACTIVITY, 10L, BETHELS, Set.of(10L), Set.of()), authentication));
  }
}
