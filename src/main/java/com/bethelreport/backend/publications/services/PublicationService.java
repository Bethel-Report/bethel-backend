package com.bethelreport.backend.publications.services;

import com.bethelreport.backend.bethel.repositories.BethelRepository;
import com.bethelreport.backend.notifications.services.NotificationService;
import com.bethelreport.backend.permissions.entities.Permission;
import com.bethelreport.backend.permissions.entities.Role;
import com.bethelreport.backend.publications.dtos.PublicationDetailResponse;
import com.bethelreport.backend.publications.dtos.PublicationDetailResponse.Target;
import com.bethelreport.backend.publications.dtos.PublicationRequest;
import com.bethelreport.backend.publications.dtos.PublicationResponse;
import com.bethelreport.backend.publications.entities.Publication;
import com.bethelreport.backend.publications.entities.PublicationType;
import com.bethelreport.backend.publications.mappers.PublicationMapper;
import com.bethelreport.backend.publications.repositories.PublicationRepository;
import com.bethelreport.backend.users.repositories.UserRepository;
import jakarta.persistence.EntityNotFoundException;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class PublicationService {
  private final PublicationRepository publicationRepository;
  private final PublicationRules rules;
  private final PublicationAccess access;
  private final PublicationMapper mapper;
  private NotificationService notificationService;
  private final BethelRepository bethels;
  private final UserRepository users;

  public PublicationService(PublicationRepository publicationRepository, PublicationRules rules,
      PublicationAccess access, PublicationMapper mapper, BethelRepository bethels,
      UserRepository users) {
    this.publicationRepository = publicationRepository;
    this.rules = rules;
    this.access = access;
    this.mapper = mapper;
    this.bethels = bethels;
    this.users = users;
  }

  @Autowired(required = false)
  public void setNotificationService(NotificationService notificationService) {
    this.notificationService = notificationService;
  }

  @Transactional
  public PublicationResponse create(PublicationRequest request, Authentication authentication) {
    Permission actor = access.actor(authentication);
    access.requireManagement(actor, request.bethelId());
    Publication publication = new Publication();
    publication.setAuthor(actor.getUser());
    publication.setCreatedAt(LocalDateTime.now());
    rules.apply(publication, request, actor);
    Publication saved = publicationRepository.save(publication);
    if (notificationService != null) {
      notificationService.notifyPublication(saved);
    }
    return mapper.toResponse(saved);
  }

  public Page<PublicationResponse> list(int page, int size, Sort.Direction order, Long bethelFilter,
      PublicationType type, String title, boolean management, Authentication authentication) {
    Permission actor = access.actor(authentication);
    if (page < 0 || size < 1 || size > 100) {
      throw new IllegalArgumentException("Página deve ser >= 0 e tamanho entre 1 e 100.");
    }
    Long bethelId = actor.getBethel() == null ? null : actor.getBethel().getId();
    if (management) {
      access.requireManagement(actor, bethelId);
    }
    String titleFilter = title == null || title.isBlank() ? null : title.strip();
    return publicationRepository.findFeed(management, actor.getRole() == Role.GRANDE_CONSELHO,
        bethelId, actor.getUser().getId(), LocalDateTime.now(), bethelFilter, type, titleFilter,
        PageRequest.of(page, size, Sort.by(order, "timelineAt", "id"))).map(mapper::toResponse);
  }

  public PublicationDetailResponse get(Long id, boolean management, Authentication authentication) {
    Permission actor = access.actor(authentication);
    Publication publication = find(id);
    Long bethelId = access.bethelId(publication);
    if (management) {
      access.requireManagement(actor, bethelId);
    } else {
      access.requireRead(actor, publication);
      if (!access.canManage(actor, bethelId)) {
        return new PublicationDetailResponse(mapper.toResponse(publication), null, null);
      }
    }
    List<Target> targetBethels = publication.getTargetBethelIds().isEmpty()
        ? List.of()
        : bethels.findAllById(publication.getTargetBethelIds()).stream()
            .map(bethel -> new Target(bethel.getId(), bethel.getName()))
            .sorted(Comparator.comparing(Target::id)).toList();
    List<Target> targetUsers = publication.getTargetUserIds().isEmpty()
        ? List.of()
        : users.findAllById(publication.getTargetUserIds()).stream()
            .map(user -> new Target(user.getId(), user.getName()))
            .sorted(Comparator.comparing(Target::id)).toList();
    return new PublicationDetailResponse(mapper.toResponse(publication), targetBethels,
        targetUsers);
  }

  @Transactional
  public PublicationResponse update(Long id, PublicationRequest request,
      Authentication authentication) {
    Permission actor = access.actor(authentication);
    Publication publication = publicationRepository.findForUpdate(id)
        .orElseThrow(() -> new EntityNotFoundException("Publicação não encontrada."));
    access.requireManagement(actor, access.bethelId(publication));
    access.requireManagement(actor, request.bethelId());
    rules.apply(publication, request, actor);
    return mapper.toResponse(publicationRepository.save(publication));
  }

  public Publication find(Long id) {
    return publicationRepository.findById(id)
        .orElseThrow(() -> new EntityNotFoundException("Publicação não encontrada."));
  }
}
