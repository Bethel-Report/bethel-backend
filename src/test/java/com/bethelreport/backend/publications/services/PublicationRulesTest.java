package com.bethelreport.backend.publications.services;

import static com.bethelreport.backend.publications.entities.PublicationAudience.*;
import static com.bethelreport.backend.publications.entities.PublicationType.*;
import static com.bethelreport.backend.permissions.entities.Role.*;
import static com.bethelreport.backend.publications.services.PublicationFixtures.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.params.provider.Arguments.arguments;
import static org.mockito.Mockito.*;

import com.bethelreport.backend.bethel.repositories.BethelRepository;
import com.bethelreport.backend.publications.dtos.PublicationRequest;
import com.bethelreport.backend.permissions.entities.Role;
import com.bethelreport.backend.permissions.repositories.PermissionRepository;
import com.bethelreport.backend.publications.entities.PublicationAudience;
import com.bethelreport.backend.publications.entities.PublicationType;
import jakarta.persistence.EntityNotFoundException;
import java.util.Arrays;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.provider.Arguments;
import org.springframework.security.access.AccessDeniedException;

class PublicationRulesTest {
  private static final Set<Long> NONE = Set.of();
  private static final Set<Long> OWN = Set.of(10L);
  private static final Set<Long> OTHER = Set.of(20L);
  private static final Set<Long> SELECTED = Set.of(7L);
  private static final String INCOMPATIBLE = "Público-alvo e destinatários incompatíveis.";
  private static final String OUTSIDE = "Público-alvo fora do próprio Bethel.";
  private static final String INACTIVE_RECIPIENT = "Destinatário sem permissão ativa.";
  private static final String LOCAL_ONLY = "Publicação local deve atingir apenas o próprio Bethel.";

  @Test
  void appliesAllowedAudiences() {
    verifyScenarios("global all", "global recipients", "council own recipient");
  }

  @Test
  void deniesLocalCouncilAudienceOutsideOwnBethel() {
    verifyScenarios("council statewide", "council foreign target");
  }

  @Test
  void rejectsIncompatibleAudienceShapesAndDisplayWindow() {
    verifyScenarios("equal display dates", "statewide has owner", "statewide has Bethels",
        "statewide has users", "Bethels need targets", "Bethels reject users",
        "users reject Bethels", "users need recipients", "activity cannot target users",
        "foreign local scope");
  }

  @Test
  void rejectsInactiveOrForeignRecipients() {
    verifyScenarios("inactive permission", "inactive recipient", "other recipient",
        "recipient without Bethel");
  }

  @Test
  void rejectsInactiveOrMissingTargetBethels() {
    verifyScenarios("inactive target Bethel", "missing target Bethel");
  }

  private void verifyScenarios(String... scenarios) {
    Map<String, Object[]> all = audiences().map(Arguments::get)
        .collect(Collectors.toMap(args -> (String) args[0], Function.identity()));
    assertAll(Arrays.stream(scenarios).map(name -> () -> {
      Object[] a = all.get(name);
      assertNotNull(a, name);
      assertDoesNotThrow(() -> checkScenario(name, (Role) a[1], (PublicationType) a[2], (Long) a[3],
          (PublicationAudience) a[4], castIds(a[5]), castIds(a[6]), (String) a[7]), name);
    }));
  }

  @SuppressWarnings("unchecked")
  private static Set<Long> castIds(Object ids) {
    return (Set<Long>) ids;
  }

  private void checkScenario(String scenario, Role role, PublicationType type, Long owner,
      PublicationAudience audience, Set<Long> targets, Set<Long> recipients, String failure) {
    var bethels = mock(BethelRepository.class);
    var permissions = mock(PermissionRepository.class);
    var actor = actor(role, role == GRANDE_CONSELHO ? null : 10L);
    var publication = publication(actor);
    publication.setContent("Conteúdo anterior");
    publication.setBethel(bethel(99L));
    publication.setActivityDate(CREATED.toLocalDate().minusDays(1));
    publication.setDisplayFrom(CREATED.minusDays(1));
    publication.setDisplayUntil(CREATED);
    publication.setTimelineAt(CREATED.minusDays(2));
    var target = actor(MEMBRO_ATIVO, switch (scenario) {
      case "other recipient" -> 20L;
      case "recipient without Bethel" -> null;
      default -> 10L;
    });
    target.setActive(!scenario.equals("inactive permission"));
    target.getUser().setActive(!scenario.equals("inactive recipient"));
    var other = bethel(20L);
    other.setActive(!scenario.equals("inactive target Bethel"));
    when(bethels.findById(10L)).thenReturn(Optional.of(bethel(10L)));
    when(bethels.findById(20L)).thenReturn(Optional.of(other));
    when(permissions.findByUserId(7L)).thenReturn(Optional.of(target));
    var rules = new PublicationRules(bethels, permissions, new PublicationDateRules());
    var request = scenario.equals("equal display dates")
        ? new PublicationRequest("Title", "Content", type, null, owner, audience, targets,
            recipients, CREATED, CREATED)
        : request(type, owner, audience, targets, recipients);

    if (failure != null) {
      Class<? extends RuntimeException> error = switch (scenario) {
        case "council statewide", "council foreign target", "other recipient",
            "recipient without Bethel" ->
          AccessDeniedException.class;
        case "missing target Bethel" -> EntityNotFoundException.class;
        default -> IllegalArgumentException.class;
      };
      assertEquals(failure,
          assertThrowsExactly(error, () -> rules.apply(publication, request, actor)).getMessage());
      assertEquals("Original", publication.getTitle());
      assertEquals("Conteúdo anterior", publication.getContent());
      assertEquals(CREATED, publication.getUpdatedAt());
      return;
    }
    rules.apply(publication, request, actor);
    assertEquals("Title", publication.getTitle());
    assertEquals("Content", publication.getContent());
    assertEquals(type, publication.getType());
    assertEquals(audience, publication.getAudience());
    assertEquals(request.activityDate(), publication.getActivityDate());
    assertEquals(request.displayFrom(), publication.getDisplayFrom());
    assertEquals(request.displayUntil(), publication.getDisplayUntil());
    assertEquals(request.activityDate() == null ? CREATED : request.activityDate().atStartOfDay(),
        publication.getTimelineAt());
    assertNotNull(publication.getUpdatedAt());
    assertNotEquals(CREATED, publication.getUpdatedAt());
    assertEquals(owner, publication.getBethel() == null ? null : publication.getBethel().getId());
    assertEquals(targets == null ? NONE : targets, publication.getTargetBethelIds());
    assertEquals(recipients == null ? NONE : recipients, publication.getTargetUserIds());
  }

  static Stream<Arguments> audiences() {
    return Stream.of(
        arguments("equal display dates", GRANDE_CONSELHO, ANNOUNCEMENT, null, ALL_BETHELS, null,
            null, "Fim da exibição deve ser posterior ao início."),
        arguments("global all", GRANDE_CONSELHO, ACTIVITY, null, ALL_BETHELS, null, null, null),
        arguments("global recipients", GRANDE_CONSELHO, ANNOUNCEMENT, null, USERS, NONE, SELECTED,
            null),
        arguments("council own recipient", CONSELHO_DE_BETHEL, ANNOUNCEMENT, 10L, USERS, NONE,
            SELECTED, null),
        arguments("council statewide", CONSELHO_DE_BETHEL, ACTIVITY, null, ALL_BETHELS, NONE, NONE,
            OUTSIDE),
        arguments("council foreign target", CONSELHO_DE_BETHEL, ACTIVITY, null, BETHELS, OTHER,
            NONE, OUTSIDE),
        arguments("statewide has owner", GRANDE_CONSELHO, ACTIVITY, 10L, ALL_BETHELS, NONE, NONE,
            INCOMPATIBLE),
        arguments("statewide has Bethels", GRANDE_CONSELHO, ACTIVITY, null, ALL_BETHELS, OWN, NONE,
            INCOMPATIBLE),
        arguments("statewide has users", GRANDE_CONSELHO, ACTIVITY, null, ALL_BETHELS, NONE,
            SELECTED, INCOMPATIBLE),
        arguments("Bethels need targets", GRANDE_CONSELHO, ACTIVITY, null, BETHELS, NONE, NONE,
            INCOMPATIBLE),
        arguments("Bethels reject users", GRANDE_CONSELHO, ACTIVITY, null, BETHELS, OWN, SELECTED,
            INCOMPATIBLE),
        arguments("users reject Bethels", GRANDE_CONSELHO, ANNOUNCEMENT, null, USERS, OWN, SELECTED,
            INCOMPATIBLE),
        arguments("users need recipients", GRANDE_CONSELHO, ANNOUNCEMENT, null, USERS, NONE, NONE,
            INCOMPATIBLE),
        arguments("activity cannot target users", GRANDE_CONSELHO, ACTIVITY, null, USERS, NONE,
            SELECTED, "Atividade deve ser destinada a Bethels."),
        arguments("foreign local scope", GRANDE_CONSELHO, ACTIVITY, 10L, BETHELS, OTHER, NONE,
            LOCAL_ONLY),
        arguments("inactive permission", GRANDE_CONSELHO, ANNOUNCEMENT, null, USERS, NONE, SELECTED,
            INACTIVE_RECIPIENT),
        arguments("inactive recipient", GRANDE_CONSELHO, ANNOUNCEMENT, null, USERS, NONE, SELECTED,
            INACTIVE_RECIPIENT),
        arguments("other recipient", CONSELHO_DE_BETHEL, ANNOUNCEMENT, 10L, USERS, NONE, SELECTED,
            "Destinatário de outro Bethel."),
        arguments("recipient without Bethel", CONSELHO_DE_BETHEL, ANNOUNCEMENT, 10L, USERS, NONE,
            SELECTED, "Destinatário de outro Bethel."),
        arguments("inactive target Bethel", GRANDE_CONSELHO, ACTIVITY, null, BETHELS, OTHER, NONE,
            "Bethel inativo."),
        arguments("missing target Bethel", GRANDE_CONSELHO, ACTIVITY, null, BETHELS, Set.of(99L),
            NONE, "Bethel não encontrado."));
  }
}
