package com.bethelreport.backend.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bethelreport.backend.bethel.entities.Bethel;
import com.bethelreport.backend.bethel.services.BethelService;
import com.bethelreport.backend.forms.services.FormService;
import com.bethelreport.backend.invitations.services.InvitationService;
import com.bethelreport.backend.notifications.services.NotificationService;
import com.bethelreport.backend.notifications.dtos.NotificationResponse;
import com.bethelreport.backend.notifications.entities.NotificationType;
import com.bethelreport.backend.permissions.entities.Permission;
import com.bethelreport.backend.permissions.entities.Role;
import com.bethelreport.backend.permissions.repositories.PermissionRepository;
import com.bethelreport.backend.permissions.services.PermissionService;
import com.bethelreport.backend.reports.services.ReportService;
import com.bethelreport.backend.users.services.AdmissionService;
import com.bethelreport.backend.transactions.services.TransactionService;
import com.bethelreport.backend.users.dtos.CompleteAdmissionRequest;
import com.bethelreport.backend.users.dtos.UserResponse;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import com.bethelreport.backend.users.services.UserService;
import java.util.Optional;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.web.servlet.MockMvc;

@ControllerSliceTest
class HttpSecurityContractTest {
  @Autowired
  private MockMvc mvc;
  @Autowired
  private AdmissionService admission;
  @Autowired
  private PermissionRepository permissions;
  @Autowired
  private JwtDecoder decoder;
  @Autowired
  private BethelService bethels;
  @Autowired
  private FormService forms;
  @Autowired
  private InvitationService invitations;
  @Autowired
  private NotificationService notifications;
  @Autowired
  private PermissionService permissionService;
  @Autowired
  private ReportService reports;
  @Autowired
  private UserService users;
  @Autowired
  private TransactionService transactions;

  @ParameterizedTest(name = "{0} {1} as {2} returns {3}")
  @CsvSource(delimiter = '|', value = {"GET | /api/bethels | ANONYMOUS | 401",
      "GET | /api/bethels | NOT_ADMITTED | 403", "GET | /api/bethels/11 | COUNCIL | 403",
      "GET | /api/bethels/10 | UNASSIGNED | 403", "PUT | /api/bethels/10 | MEMBER | 403",
      "PUT | /api/bethels/11 | COUNCIL | 403",
      "GET | /api/bethels/10/report-generations | ANONYMOUS | 401",
      "GET | /api/bethels/10/transactions | ANONYMOUS | 401",
      "GET | /api/transactions/overview | COUNCIL | 403",
      "POST | /api/bethels | NOT_ADMITTED | 403",
      "GET | /api/bethels/10/administrators | ANONYMOUS | 401",
      "GET | /api/bethels/10/administrators | COUNCIL | 403",
      "GET | /api/bethels/10/administrators | MEMBER | 403", "GET | /api/forms | ANONYMOUS | 401",
      "GET | /api/forms | COUNCIL | 403", "GET | /api/forms | MEMBER | 403",
      "GET | /api/forms/published | MEMBER | 403", "GET | /api/forms/published/1 | MEMBER | 403",
      "GET | /api/invitations | ANONYMOUS | 401", "GET | /api/invitations | NOT_ADMITTED | 403",
      "POST | /api/invitations | MEMBER | 403", "GET | /api/notifications | ANONYMOUS | 401",
      "GET | /api/notifications/unread-count | ANONYMOUS | 401",
      "GET | /api/notifications/1 | ANONYMOUS | 401",
      "PATCH | /api/notifications/1/read | NOT_ADMITTED | 403",
      "POST | /api/admission/complete | ANONYMOUS | 401", "POST | /api/permissions | MEMBER | 403",
      "POST | /api/permissions | UNASSIGNED | 403", "GET | /api/reports | ANONYMOUS | 401",
      "PATCH | /api/reports/1/reopen | COUNCIL | 403",
      "PATCH | /api/reports/1/reopen | MEMBER | 403", "GET | /api/users/me | ANONYMOUS | 401",
      "GET | /api/users | ANONYMOUS | 401", "GET | /api/users | INVALID_TOKEN | 401",
      "GET | /api/users | NOT_ADMITTED | 403", "GET | /api/users | INACTIVE_PERMISSION | 403",
      "GET | /api/users | MEMBER | 403", "POST | /api/users | MEMBER | 403"})
  void deniesAccessBeforeCallingBusinessServices(String verb, String path, Persona persona,
      int expectedStatus) throws Exception {
    var http = request(HttpMethod.valueOf(verb), path);
    if (verb.equals("POST") || verb.equals("PUT") || path.endsWith("/reopen")) {
      http.contentType(MediaType.APPLICATION_JSON).content(validBody(path));
    }
    switch (persona) {
      case ANONYMOUS -> {
      }
      case INVALID_TOKEN -> {
        when(decoder.decode("invalid-token")).thenThrow(new BadJwtException("Invalid token"));
        http.header("Authorization", "Bearer invalid-token");
      }
      default -> {
        when(admission.admittedUser(any())).thenReturn(persona != Persona.NOT_ADMITTED);
        if (persona.role != null) {
          var permission = new Permission();
          var bethel = new Bethel();
          bethel.setId(10L);
          permission.setBethel(bethel);
          permission.setRole(persona.role);
          permission.setActive(persona != Persona.INACTIVE_PERMISSION);
          when(permissions.findByUserEmail("actor@example.test"))
              .thenReturn(Optional.of(permission));
        }
        http.with(jwt().jwt(token -> token.claim("email", "actor@example.test")));
      }
    }

    mvc.perform(http).andExpect(status().is(expectedStatus))
        .andExpect(jsonPath("$.status").value(expectedStatus))
        .andExpect(jsonPath("$.error").value(expectedStatus == 401 ? "Unauthorized" : "Forbidden"))
        .andExpect(jsonPath("$.message")
            .value(expectedStatus == 401 ? "Autenticação necessária." : "Acesso não permitido."));
    verifyNoInteractions(bethels, forms, invitations, notifications, permissionService, reports,
        users, transactions);
    if (path.equals("/api/admission/complete")) {
      verifyNoInteractions(admission);
    }
  }

  @Test
  void completesAdmissionForTheAuthenticatedIdentity() throws Exception {
    var birthday = LocalDate.of(2000, 1, 1);
    var request = new CompleteAdmissionRequest("New Member", birthday, "City", "Address", false,
        false, false, false);
    var response = new UserResponse(8L, "invitee@example.test", "New Member", birthday, true,
        "City", "Address", false, false, false, false);
    when(admission.admittedUser(any())).thenReturn(true);
    when(admission.complete(org.mockito.ArgumentMatchers.argThat(
        token -> token != null && "invitee@example.test".equals(token.getClaimAsString("email"))),
        eq(request))).thenReturn(response);

    mvc.perform(request(HttpMethod.POST, "/api/admission/complete")
        .with(jwt().jwt(token -> token.claim("email", "invitee@example.test")))
        .contentType(MediaType.APPLICATION_JSON).content(validBody("/api/admission/complete")))
        .andExpect(status().isCreated()).andExpect(jsonPath("$.id").value(8))
        .andExpect(jsonPath("$.email").value("invitee@example.test"))
        .andExpect(jsonPath("$.active").value(true));
  }

  @Test
  void exposesUnreadNotificationThroughListDetailAndReadContracts() throws Exception {
    var time = LocalDateTime.of(2026, 11, 1, 12, 0);
    var unread = new NotificationResponse(8L, "Aviso", "Conteudo", NotificationType.FORM, 3L, null,
        time, false, null, 18L);
    var read = new NotificationResponse(8L, "Aviso", "Conteudo", NotificationType.FORM, 3L, null,
        time, true, time, 18L);
    when(admission.admittedUser(any())).thenReturn(true);
    when(notifications.list(any(), eq(0), eq(20))).thenReturn(new PageImpl<>(List.of(unread)));
    when(notifications.countUnread(any())).thenReturn(1L);
    when(notifications.findById(eq(8L), any())).thenReturn(unread);
    when(notifications.markAsRead(eq(8L), any())).thenReturn(read);

    mvc.perform(request(HttpMethod.GET, "/api/notifications").with(jwt()))
        .andExpect(status().isOk()).andExpect(jsonPath("$.content[0].id").value(8));
    mvc.perform(request(HttpMethod.GET, "/api/notifications/unread-count").with(jwt()))
        .andExpect(status().isOk()).andExpect(jsonPath("$").value(1));
    mvc.perform(request(HttpMethod.GET, "/api/notifications/8").with(jwt()))
        .andExpect(status().isOk()).andExpect(jsonPath("$.seen").value(false));
    mvc.perform(request(HttpMethod.PATCH, "/api/notifications/8/read").with(jwt()))
        .andExpect(status().isOk()).andExpect(jsonPath("$.seen").value(true))
        .andExpect(jsonPath("$.userNotificationId").value(18))
        .andExpect(jsonPath("$.readAt").exists());
  }

  private String validBody(String path) {
    return switch (path) {
      case "/api/bethels", "/api/bethels/10", "/api/bethels/11" -> """
          {"number":12,"name":"Lirios","foundationDate":"2020-05-10","city":"Alexandria",
           "address":"Rua Principal","email":"bethel@example.test","sponsoringLodge":"Loja"}
          """;
      case "/api/invitations" -> """
          {"email":"new@example.test","bethelId":10,"role":"MEMBRO_ATIVO"}
          """;
      case "/api/permissions" -> """
          {"userId":2,"role":"MEMBRO_ATIVO","bethelId":10}
          """;
      case "/api/reports/1/reopen" -> """
          {"reopenDeadline":"2030-12-31T23:59:59"}
          """;
      case "/api/admission/complete" -> """
          {"name":"New Member","birthday":"2000-01-01","city":"City","address":"Address",
           "volunteer":false,"masonicRelationship":false,"member":false,"sponsorship":false}
          """;
      case "/api/users" -> """
          {"email":"new@example.test","name":"New Member","birthday":"2000-01-01",
           "city":"City","address":"Address",
           "volunteer":false,"masonicRelationship":false,"member":false,"sponsorship":false}
          """;
      default -> throw new IllegalArgumentException(path);
    };
  }

  enum Persona {
    ANONYMOUS(null), INVALID_TOKEN(null), NOT_ADMITTED(null), UNASSIGNED(null), INACTIVE_PERMISSION(
        Role.CONSELHO_DE_BETHEL), COUNCIL(Role.CONSELHO_DE_BETHEL), MEMBER(Role.MEMBRO_ATIVO);

    private final Role role;

    Persona(Role role) {
      this.role = role;
    }
  }
}
