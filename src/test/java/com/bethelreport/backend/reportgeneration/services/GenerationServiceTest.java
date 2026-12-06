package com.bethelreport.backend.reportgeneration.services;

import static com.bethelreport.backend.reportgeneration.entities.GenerationStatus.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.bethelreport.backend.bethel.entities.Bethel;
import com.bethelreport.backend.bethel.repositories.BethelRepository;
import com.bethelreport.backend.permissions.services.AuthorizationService;
import com.bethelreport.backend.reportgeneration.dtos.CreateGenerationRequest;
import com.bethelreport.backend.reportgeneration.entities.GenerationFormat;
import com.bethelreport.backend.reportgeneration.entities.GenerationOutbox;
import com.bethelreport.backend.reportgeneration.entities.GenerationRequest;
import com.bethelreport.backend.reportgeneration.entities.GenerationType;
import com.bethelreport.backend.reportgeneration.entities.GenerationStatus;
import com.bethelreport.backend.reportgeneration.mappers.GenerationMapperImpl;
import com.bethelreport.backend.reportgeneration.repositories.GenerationOutboxRepository;
import com.bethelreport.backend.reportgeneration.repositories.GenerationRequestRepository;
import com.bethelreport.backend.storage.MinioStorage;
import com.bethelreport.backend.users.entities.User;
import com.bethelreport.backend.users.repositories.UserRepository;
import java.time.LocalDate;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

class GenerationServiceTest {
  private final GenerationRequestRepository requests = mock(GenerationRequestRepository.class);
  private final BethelRepository bethels = mock(BethelRepository.class);
  private final UserRepository users = mock(UserRepository.class);
  private final AuthorizationService authorization = mock(AuthorizationService.class);
  private final GenerationOutboxRepository outbox = mock(GenerationOutboxRepository.class);
  private final GenerationService service = new GenerationService(requests, bethels, users,
      authorization, new GenerationMapperImpl(), outbox, mock(MinioStorage.class));

  @Test
  void createsPendingRequestAndOutboxOnlyForAuthorizedRequester() {
    String email = "requester@example.test";
    var authentication = new JwtAuthenticationToken(
        Jwt.withTokenValue("token").header("alg", "none").claim("email", email).build());
    var date = LocalDate.of(2026, 1, 1);
    var input = new CreateGenerationRequest(GenerationType.FINANCEIRO, null, date, date);
    assertThrowsExactly(AccessDeniedException.class,
        () -> service.create(10L, input, authentication));
    verifyNoInteractions(requests, bethels, users, outbox);

    when(authorization.canManageBethel(10L, authentication)).thenReturn(true);
    var bethel = new Bethel();
    bethel.setId(10L);
    when(bethels.findById(10L)).thenReturn(Optional.of(bethel));
    var requester = new User();
    requester.setId(7L);
    requester.setEmail(email);
    when(users.findByEmailIgnoreCase(email)).thenReturn(Optional.of(requester));
    when(requests.save(any())).thenAnswer(call -> {
      GenerationRequest entity = call.getArgument(0);
      entity.setId(1L);
      return entity;
    });

    var response = service.create(10L, input, authentication);
    var row = ArgumentCaptor.forClass(GenerationOutbox.class);
    var writes = inOrder(requests, outbox);
    writes.verify(requests).save(any());
    writes.verify(outbox).save(row.capture());
    assertEquals(1L, response.id());
    assertEquals(PENDING, response.status());
    assertEquals(7L, response.requesterId());
    assertEquals(10L, row.getValue().getBethelId());
    assertEquals(response.id(), row.getValue().getGenerationRequestId());
    assertEquals(email, row.getValue().getRecipientEmail());
    assertEquals(GenerationFormat.PDF, row.getValue().getFormat());
    assertFalse(row.getValue().isPublished());
  }

  @ParameterizedTest
  @EnumSource(GenerationStatus.class)
  void appliesAllowedWorkerTransitionsForCurrentStatus(GenerationStatus current) {
    switch (current) {
      case PENDING -> assertAll(() -> assertTransition(current, PROCESSING),
          () -> assertRejected(current, COMPLETED));
      case PROCESSING -> assertAll(() -> assertTransition(current, COMPLETED),
          () -> assertTransition(current, FAILED), () -> assertRejected(current, PENDING));
      case COMPLETED -> assertAll(() -> assertIgnored(current, PROCESSING),
          () -> assertIgnored(current, COMPLETED));
      case FAILED -> assertAll(() -> assertIgnored(current, PROCESSING),
          () -> assertRejected(current, COMPLETED));
    }
  }

  private void assertTransition(GenerationStatus current, GenerationStatus incoming) {
    clearInvocations(requests);
    var request = request(current);
    service.updateStatus(1L, incoming, "report-key", "reason");
    assertEquals(incoming, request.getStatus());
    assertEquals(incoming == COMPLETED ? "report-key" : null, request.getStorageKey());
    assertEquals("reason", request.getFailureReason());
    verify(requests).save(request);
  }

  private void assertRejected(GenerationStatus current, GenerationStatus incoming) {
    clearInvocations(requests);
    var request = request(current);
    assertThrowsExactly(IllegalStateException.class,
        () -> service.updateStatus(1L, incoming, "report-key", "reason"));
    assertEquals(current, request.getStatus());
    verify(requests, never()).save(any());
  }

  private void assertIgnored(GenerationStatus current, GenerationStatus incoming) {
    clearInvocations(requests);
    var request = request(current);
    service.updateStatus(1L, incoming, "report-key", "reason");
    assertEquals(current, request.getStatus());
    assertNull(request.getFailureReason());
    verify(requests, never()).save(any());
  }

  @Test
  void requiresFileKeyBeforeCompleting() {
    var request = request(PROCESSING);
    assertAll(
        () -> assertThrowsExactly(IllegalArgumentException.class,
            () -> service.updateStatus(1L, COMPLETED, null, null)),
        () -> assertThrowsExactly(IllegalArgumentException.class,
            () -> service.updateStatus(1L, COMPLETED, " ", null)));
    assertEquals(PROCESSING, request.getStatus());
    verify(requests, never()).save(any());
  }

  private GenerationRequest request(GenerationStatus status) {
    var request = new GenerationRequest();
    request.setId(1L);
    request.setStatus(status);
    when(requests.findById(1L)).thenReturn(Optional.of(request));
    return request;
  }
}
