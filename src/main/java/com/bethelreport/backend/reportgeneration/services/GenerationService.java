package com.bethelreport.backend.reportgeneration.services;

import com.bethelreport.backend.bethel.repositories.BethelRepository;
import com.bethelreport.backend.permissions.services.AuthorizationService;
import com.bethelreport.backend.reportgeneration.dtos.CreateGenerationRequest;
import com.bethelreport.backend.reportgeneration.dtos.GenerationDownload;
import com.bethelreport.backend.reportgeneration.dtos.GenerationPage;
import com.bethelreport.backend.reportgeneration.dtos.GenerationResponse;
import com.bethelreport.backend.reportgeneration.entities.GenerationFormat;
import com.bethelreport.backend.reportgeneration.entities.GenerationOutbox;
import com.bethelreport.backend.reportgeneration.entities.GenerationRequest;
import com.bethelreport.backend.reportgeneration.entities.GenerationStatus;
import com.bethelreport.backend.reportgeneration.mappers.GenerationMapper;
import com.bethelreport.backend.reportgeneration.repositories.GenerationOutboxRepository;
import com.bethelreport.backend.reportgeneration.repositories.GenerationRequestRepository;
import com.bethelreport.backend.storage.MinioStorage;
import com.bethelreport.backend.users.entities.User;
import com.bethelreport.backend.users.repositories.UserRepository;
import jakarta.persistence.EntityNotFoundException;
import jakarta.validation.Valid;
import java.time.LocalDateTime;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

@Service
@Validated
@Transactional(readOnly = true)
public class GenerationService {

  private final GenerationRequestRepository repository;
  private final BethelRepository bethels;
  private final UserRepository users;
  private final AuthorizationService authorization;
  private final GenerationMapper mapper;
  private final GenerationOutboxRepository outboxRepository;
  private final MinioStorage storage;

  public GenerationService(GenerationRequestRepository repository, BethelRepository bethels,
      UserRepository users, AuthorizationService authorization, GenerationMapper mapper,
      GenerationOutboxRepository outboxRepository, MinioStorage storage) {
    this.repository = repository;
    this.bethels = bethels;
    this.users = users;
    this.authorization = authorization;
    this.mapper = mapper;
    this.outboxRepository = outboxRepository;
    this.storage = storage;
  }

  @Transactional
  public GenerationResponse create(Long bethelId, @Valid CreateGenerationRequest request,
      Authentication authentication) {
    requireAccess(bethelId, authentication);
    validatePeriod(request);

    GenerationRequest entity = new GenerationRequest();
    entity.setBethel(bethels.findById(bethelId)
        .orElseThrow(() -> new EntityNotFoundException("Bethel não encontrado.")));

    if (!(authentication instanceof JwtAuthenticationToken jwt)) {
      throw new AccessDeniedException("Autenticação necessária.");
    }
    String email = jwt.getToken().getClaimAsString("email");
    User requester = users.findByEmailIgnoreCase(email)
        .orElseThrow(() -> new AccessDeniedException("Usuário não encontrado."));
    entity.setRequester(requester);

    entity.setGenerationType(request.type());
    entity.setFormat(request.format() != null ? request.format() : GenerationFormat.PDF);
    entity.setStatus(GenerationStatus.PENDING);
    entity.setPeriodStart(request.periodStart());
    entity.setPeriodEnd(request.periodEnd());
    entity.setCreatedAt(LocalDateTime.now());
    entity.setUpdatedAt(LocalDateTime.now());

    GenerationRequest saved = repository.save(entity);

    GenerationOutbox outbox = new GenerationOutbox();
    outbox.setGenerationRequestId(saved.getId());
    outbox.setBethelId(bethelId);
    outbox.setRecipientEmail(requester.getEmail());
    outbox.setGenerationType(saved.getGenerationType());
    outbox.setFormat(saved.getFormat());
    outbox.setPeriodStart(saved.getPeriodStart());
    outbox.setPeriodEnd(saved.getPeriodEnd());
    outbox.setCreatedAt(LocalDateTime.now());
    outbox.setNextAttemptAt(LocalDateTime.now());
    outbox.setAttempts(0);
    outbox.setPublished(false);
    outboxRepository.save(outbox);

    return mapper.toResponse(saved);
  }

  public GenerationResponse getStatus(Long bethelId, Long id, Authentication authentication) {
    requireAccess(bethelId, authentication);
    return mapper.toResponse(find(bethelId, id));
  }

  public GenerationPage list(Long bethelId, int page, int size, Authentication authentication) {
    requireAccess(bethelId, authentication);
    validatePagination(page, size);
    if (!bethels.existsById(bethelId)) {
      throw new EntityNotFoundException("Bethel não encontrado.");
    }
    return mapper.toPage(repository.findByBethelId(bethelId,
        PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"))));
  }

  @Transactional
  public void updateStatus(Long id, GenerationStatus status, String failureReason) {
    updateStatus(id, status, null, failureReason);
  }

  @Transactional
  public void updateStatus(Long id, GenerationStatus status, String storageKey,
      String failureReason) {
    GenerationRequest entity = repository.findById(id)
        .orElseThrow(() -> new EntityNotFoundException("Solicitação de geração não encontrada."));
    if (isDuplicateOrStaleStatus(entity.getStatus(), status)) {
      return;
    }
    validateStatusTransition(entity.getStatus(), status);
    if (status == GenerationStatus.COMPLETED && (storageKey == null || storageKey.isBlank())) {
      throw new IllegalArgumentException("Chave do arquivo obrigatória para conclusão.");
    }
    entity.setStatus(status);
    if (status == GenerationStatus.COMPLETED) {
      entity.setStorageKey(storageKey);
    }
    entity.setFailureReason(failureReason);
    entity.setUpdatedAt(LocalDateTime.now());
    repository.save(entity);
  }

  public GenerationDownload download(Long bethelId, Long id, Authentication authentication) {
    requireAccess(bethelId, authentication);
    GenerationRequest entity = find(bethelId, id);
    if (entity.getStatus() != GenerationStatus.COMPLETED || entity.getStorageKey() == null) {
      throw new EntityNotFoundException("Relatório concluído não encontrado.");
    }
    return new GenerationDownload(storage.download(entity.getStorageKey()), entity.getFormat());
  }

  private boolean isDuplicateOrStaleStatus(GenerationStatus current, GenerationStatus incoming) {
    return current == incoming
        || ((current == GenerationStatus.COMPLETED || current == GenerationStatus.FAILED)
            && incoming == GenerationStatus.PROCESSING);
  }

  private void validateStatusTransition(GenerationStatus current, GenerationStatus incoming) {
    boolean valid = switch (current) {
      case PENDING -> incoming == GenerationStatus.PROCESSING;
      case PROCESSING ->
        incoming == GenerationStatus.COMPLETED || incoming == GenerationStatus.FAILED;
      case COMPLETED, FAILED -> false;
    };
    if (!valid) {
      throw new IllegalStateException(
          "Transição de status inválida: " + current + " -> " + incoming);
    }
  }

  private GenerationRequest find(Long bethelId, Long id) {
    return repository.findByIdAndBethelId(id, bethelId)
        .orElseThrow(() -> new EntityNotFoundException("Solicitação de geração não encontrada."));
  }

  private void validatePeriod(CreateGenerationRequest request) {
    if (request.periodStart().isAfter(request.periodEnd())) {
      throw new IllegalArgumentException("Data inicial deve ser anterior ou igual à data final.");
    }
  }

  private void validatePagination(int page, int size) {
    if (page < 0 || size < 1 || size > 100) {
      throw new IllegalArgumentException(
          "Página deve ser maior ou igual a zero e tamanho entre 1 e 100.");
    }
  }

  private void requireAccess(Long bethelId, Authentication authentication) {
    if (!authorization.canManageBethel(bethelId, authentication)) {
      throw new AccessDeniedException("Sem permissão para gerenciar relatórios deste Bethel.");
    }
  }
}
