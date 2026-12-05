package com.bethelreport.backend.notifications.services;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bethelreport.backend.forms.entities.Form;
import com.bethelreport.backend.notifications.dtos.NotificationResponse;
import com.bethelreport.backend.notifications.entities.Notification;
import com.bethelreport.backend.notifications.entities.NotificationType;
import com.bethelreport.backend.notifications.entities.UserNotification;
import com.bethelreport.backend.notifications.mappers.NotificationMapper;
import com.bethelreport.backend.notifications.repositories.NotificationRepository;
import com.bethelreport.backend.notifications.repositories.UserNotificationRepository;
import com.bethelreport.backend.permissions.services.AuthorizationService;
import com.bethelreport.backend.users.entities.User;
import jakarta.persistence.EntityManager;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.mapstruct.factory.Mappers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

@ExtendWith(MockitoExtension.class)
class NotificationServiceTest {
  @Mock
  private NotificationRepository notificationRepository;
  @Mock
  private UserNotificationRepository userNotificationRepository;
  @Mock
  private EntityManager entityManager;
  @Mock
  private AuthorizationService authorizationService;

  private NotificationService service;

  @BeforeEach
  void setUp() {
    service = new NotificationService(notificationRepository, userNotificationRepository,
        Mappers.getMapper(NotificationMapper.class), entityManager, authorizationService);
  }

  @ParameterizedTest
  @CsvSource({"0, 1", "0, 100"})
  void listsOwnedItemsAtInclusivePageSizeLimits(int page, int size) {
    allowActivePermission();
    var actor = authentication("member@example.test");
    var pageable = PageRequest.of(page, size);
    var unread = association(1L, "member@example.test", false);
    when(userNotificationRepository.findPageByUserEmail(eq("member@example.test"), eq(pageable)))
        .thenReturn(new PageImpl<>(List.of(unread), pageable, 1));

    var result = service.list(actor, page, size);

    assertEquals(1, result.getTotalElements());
    assertEquals(pageable, result.getPageable());
    assertEquals("Aviso", result.getContent().getFirst().title());
  }

  @Test
  void marksOwnedNotificationAsReadAndPreservesFirstReadTimestamp() {
    allowActivePermission();
    UserNotification association = association(4L, "member@example.test", false);
    when(userNotificationRepository.findOwnedById(4L, "member@example.test"))
        .thenReturn(Optional.of(association));

    var actor = authentication("member@example.test");
    assertEquals(new NotificationResponse(4L, "Aviso", "Conte\u00fado do aviso",
        NotificationType.PUBLICATION, 12L, null, LocalDateTime.of(2026, 11, 1, 12, 0), false, null,
        4L), service.findById(4L, actor));
    when(userNotificationRepository.countUnreadByUserEmail("member@example.test"))
        .thenAnswer(invocation -> association.isSeen() ? 0L : 1L);
    assertEquals(1L, service.countUnread(actor));
    NotificationResponse result = service.markAsRead(4L, actor);
    assertEquals(0L, service.countUnread(actor));

    assertTrue(result.seen());
    assertNotNull(result.readAt());
    assertEquals(4L, result.id());
    var repeated = service.markAsRead(4L, authentication("member@example.test"));
    assertEquals(result, repeated);
    assertEquals(result.readAt(), association.getReadAt());
    verify(userNotificationRepository, times(1)).save(association);
  }

  @ParameterizedTest
  @CsvSource({"true, Esta notifica\u00e7\u00e3o pertence a outro usu\u00e1rio.",
      "false, Notifica\u00e7\u00e3o n\u00e3o encontrada."})
  void rejectsMarkingNotificationWhenItIsNotOwned(boolean exists, String expectedMessage) {
    allowActivePermission();
    when(userNotificationRepository.findOwnedById(9L, "member@example.test"))
        .thenReturn(Optional.empty());
    when(userNotificationRepository.existsById(9L)).thenReturn(exists);

    Class<? extends RuntimeException> expectedType = exists
        ? AccessDeniedException.class
        : jakarta.persistence.EntityNotFoundException.class;
    var error = org.junit.jupiter.api.Assertions.assertThrowsExactly(expectedType,
        () -> service.markAsRead(9L, authentication("member@example.test")));

    assertEquals(expectedMessage, error.getMessage());
    verify(userNotificationRepository, org.mockito.Mockito.never()).save(any());
  }

  @ParameterizedTest
  @CsvSource({"-1, 1", "0, 0", "0, 101"})
  void rejectsPaginationOutsideLimits(int page, int size) {
    var error = assertThrows(IllegalArgumentException.class,
        () -> service.list(authentication("member@example.test"), page, size));

    assertEquals("Página deve ser >= 0 e tamanho entre 1 e 100.", error.getMessage());
    verifyNoInteractions(userNotificationRepository);
  }

  @Test
  void rejectsNotificationAccessWhenPermissionIsInactive() {
    when(authorizationService.hasActivePermission(any())).thenReturn(false);

    assertThrows(AccessDeniedException.class,
        () -> service.list(authentication("inactive@example.test"), 0, 10));
    verify(userNotificationRepository, org.mockito.Mockito.never()).findPageByUserEmail(any(),
        any());
  }

  @Test
  @SuppressWarnings("unchecked")
  void persistsNotificationAndRecipientAssociationsForPublishedForm() {
    Form form = new Form();
    form.setId(20L);
    form.setName("Relatório mensal");
    when(notificationRepository.findActiveUserRecipientIds()).thenReturn(List.of(1L, 2L, 1L));
    when(notificationRepository.save(any(Notification.class)))
        .thenAnswer(invocation -> invocation.getArgument(0));
    var first = new User();
    var second = new User();
    when(entityManager.getReference(User.class, 1L)).thenReturn(first);
    when(entityManager.getReference(User.class, 2L)).thenReturn(second);

    service.notifyFormPublished(form);

    ArgumentCaptor<Notification> notificationCaptor = ArgumentCaptor.forClass(Notification.class);
    verify(notificationRepository).save(notificationCaptor.capture());
    assertEquals(NotificationType.FORM, notificationCaptor.getValue().getSourceType());
    assertEquals(20L, notificationCaptor.getValue().getResourceId());
    assertEquals("Novo formulário disponível: Relatório mensal",
        notificationCaptor.getValue().getTitle());

    ArgumentCaptor<List<UserNotification>> associationsCaptor = ArgumentCaptor.forClass(List.class);
    assertEquals(
        "Um novo formul\u00e1rio foi publicado e est\u00e1 dispon\u00edvel para preenchimento.",
        notificationCaptor.getValue().getContent());
    assertNotNull(notificationCaptor.getValue().getCreatedAt());
    verify(userNotificationRepository).saveAll(associationsCaptor.capture());
    assertEquals(List.of(first, second),
        associationsCaptor.getValue().stream().map(UserNotification::getUser).toList());
    assertTrue(associationsCaptor.getValue().stream().noneMatch(UserNotification::isSeen));
    assertTrue(associationsCaptor.getValue().stream()
        .allMatch(item -> item.getNotification() == notificationCaptor.getValue()));
  }

  private UserNotification association(Long id, String email, boolean seen) {
    Notification notification = new Notification();
    notification.setId(id);
    notification.setTitle("Aviso");
    notification.setContent("Conteúdo do aviso");
    notification.setSourceType(NotificationType.PUBLICATION);
    notification.setResourceId(12L);
    notification.setCreatedAt(LocalDateTime.of(2026, 11, 1, 12, 0));

    User user = new User();
    user.setEmail(email);
    UserNotification association = new UserNotification();
    association.setId(id);
    association.setNotification(notification);
    association.setUser(user);
    association.setSeen(seen);
    return association;
  }

  private JwtAuthenticationToken authentication(String email) {
    Jwt jwt = Jwt.withTokenValue("token").header("alg", "none").claim("email", email).build();
    return new JwtAuthenticationToken(jwt);
  }

  private void allowActivePermission() {
    when(authorizationService.hasActivePermission(any())).thenReturn(true);
  }
}
