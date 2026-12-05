package com.bethelreport.backend.publications.services;

import com.bethelreport.backend.bethel.entities.Bethel;
import com.bethelreport.backend.permissions.entities.Permission;
import com.bethelreport.backend.permissions.entities.Role;
import com.bethelreport.backend.publications.dtos.PublicationRequest;
import com.bethelreport.backend.publications.entities.Publication;
import com.bethelreport.backend.publications.entities.PublicationAudience;
import com.bethelreport.backend.publications.entities.PublicationType;
import com.bethelreport.backend.users.entities.User;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Set;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

final class PublicationFixtures {
  static final LocalDateTime CREATED = LocalDateTime.of(2020, 1, 1, 12, 0);
  static final String EMAIL = "actor@example.test";

  private PublicationFixtures() {
  }

  static Bethel bethel(long id) {
    var bethel = new Bethel();
    bethel.setId(id);
    bethel.setName("Bethel " + id);
    bethel.setActive(true);
    return bethel;
  }

  static Permission actor(Role role, Long owner) {
    var user = new User();
    user.setId(7L);
    user.setName("Selected user");
    user.setActive(true);
    var permission = new Permission();
    permission.setActive(true);
    permission.setUser(user);
    permission.setRole(role);
    permission.setBethel(owner == null ? null : bethel(owner));
    return permission;
  }

  static JwtAuthenticationToken jwt(String email) {
    var builder = Jwt.withTokenValue("token").header("alg", "none").subject("actor");
    if (email != null) {
      builder.claim("email", email);
    }
    return new JwtAuthenticationToken(builder.build());
  }

  static Publication publication(Permission owner) {
    var publication = new Publication();
    publication.setId(1L);
    publication.setTitle("Original");
    publication.setContent("Content");
    publication.setType(PublicationType.ACTIVITY);
    publication.setAudience(PublicationAudience.BETHELS);
    publication.setTargetBethelIds(Set.of(10L));
    publication.setActivityDate(CREATED.toLocalDate());
    publication.setBethel(owner.getBethel());
    publication.setAuthor(owner.getUser());
    publication.setCreatedAt(CREATED);
    publication.setTimelineAt(CREATED);
    publication.setUpdatedAt(CREATED);
    return publication;
  }

  static PublicationRequest request(PublicationType type, Long owner, PublicationAudience audience,
      Set<Long> bethels, Set<Long> users) {
    LocalDate date = type == PublicationType.ACTIVITY ? CREATED.toLocalDate() : null;
    return new PublicationRequest(" Title ", " Content ", type, date, owner, audience, bethels,
        users, CREATED, CREATED.plusDays(1));
  }
}
