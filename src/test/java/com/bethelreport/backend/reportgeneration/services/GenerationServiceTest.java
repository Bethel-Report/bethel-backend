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
import com.bethelreport.backend.reportgeneration.entities.GenerationStatus;
import com.bethelreport.backend.reportgeneration.entities.GenerationType;
import com.bethelreport.backend.reportgeneration.mappers.GenerationMapperImpl;
import com.bethelreport.backend.reportgeneration.repositories.GenerationOutboxRepository;
import com.bethelreport.backend.reportgeneration.repositories.GenerationRequestRepository;
import com.bethelreport.backend.storage.MinioStorage;
import com.bethelreport.backend.users.entities.User;
import com.bethelreport.backend.users.repositories.UserRepository;
import java.time.LocalDate;
import java.util.Optional;
import org.junit.jupiter.api.Test;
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
    var inverted = new CreateGenerationRequest(GenerationType.FINANCEIRO, null, date.plusDays(1),
        date);
    var periodError = assertThrowsExactly(IllegalArgumentException.class,
        () -> service.create(10L, inverted, authentication));
    assertEquals("Data inicial deve ser anterior ou igual à data final.", periodError.getMessage());
    verifyNoInteractions(requests, bethels, users, outbox);

    var bethel = new Bethel();
    bethel.setId(10L);
    when(bethels.findById(10L)).thenReturn(Optional.of(bethel));
    assertEquals("Usuário não encontrado.", assertThrowsExactly(AccessDeniedException.class,
        () -> service.create(10L, input, authentication)).getMessage());
    verifyNoInteractions(requests, outbox);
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
    verify(outbox).save(row.capture());
    var saved = ArgumentCaptor.forClass(GenerationRequest.class);
    verify(requests).save(saved.capture());
    assertNotNull(saved.getValue().getCreatedAt());
    assertNotNull(saved.getValue().getUpdatedAt());
    assertEquals(1L, response.id());
    assertEquals(PENDING, response.status());
    assertEquals(7L, response.requesterId());
    assertEquals(10L, row.getValue().getBethelId());
    assertEquals(response.id(), row.getValue().getGenerationRequestId());
    assertEquals(email, row.getValue().getRecipientEmail());
    assertEquals(GenerationFormat.PDF, row.getValue().getFormat());
    assertEquals(GenerationType.FINANCEIRO, row.getValue().getGenerationType());
    assertEquals(date, row.getValue().getPeriodStart());
    assertEquals(date, row.getValue().getPeriodEnd());
    assertNotNull(row.getValue().getCreatedAt());
    assertNotNull(row.getValue().getNextAttemptAt());
    assertFalse(row.getValue().isPublished());
  }

  @Test
  void appliesOnlyAllowedWorkerTransitionsForEachStatus() {
    when(requests.findById(99L)).thenReturn(Optional.empty());
    assertThrowsExactly(jakarta.persistence.EntityNotFoundException.class,
        () -> service.updateStatus(99L, PROCESSING, null));
    assertAll(() -> assertTransition(PENDING, PROCESSING), () -> assertRejected(PENDING, COMPLETED),
        this::assertMissingFileKeyRejected, () -> assertTransition(PROCESSING, COMPLETED),
        () -> assertTransition(PROCESSING, FAILED), () -> assertRejected(PROCESSING, PENDING),
        () -> assertIgnored(COMPLETED, PROCESSING), () -> assertIgnored(COMPLETED, COMPLETED),
        () -> assertIgnored(FAILED, PROCESSING), () -> assertRejected(FAILED, COMPLETED));

    var request = request(PROCESSING);
    service.updateStatus(1L, FAILED, "worker error");
    assertEquals(FAILED, request.getStatus());
    assertNull(request.getStorageKey());
    assertEquals("worker error", request.getFailureReason());
  }

  private void assertTransition(GenerationStatus current, GenerationStatus incoming) {
    clearInvocations(requests);
    var request = request(current);
    service.updateStatus(1L, incoming, "report-key", "reason");
    assertEquals(incoming, request.getStatus());
    assertEquals(incoming == COMPLETED ? "report-key" : null, request.getStorageKey());
    assertEquals("reason", request.getFailureReason());
    assertNotNull(request.getUpdatedAt());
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

  private void assertMissingFileKeyRejected() {
    clearInvocations(requests);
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
