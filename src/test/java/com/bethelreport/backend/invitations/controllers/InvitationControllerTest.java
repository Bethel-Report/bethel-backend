package com.bethelreport.backend.invitations.controllers;

import com.bethelreport.backend.web.ControllerSliceTest;
import static org.junit.jupiter.api.Assertions.assertAll;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bethelreport.backend.bethel.entities.Bethel;
import com.bethelreport.backend.pagination.Pagination;
import com.bethelreport.backend.invitations.dtos.CreateInvitationRequest;
import com.bethelreport.backend.invitations.dtos.InvitationResponse;
import com.bethelreport.backend.invitations.entities.InvitationStatus;
import com.bethelreport.backend.invitations.services.InvitationService;
import com.bethelreport.backend.permissions.entities.Permission;
import com.bethelreport.backend.permissions.entities.Role;
import com.bethelreport.backend.permissions.repositories.PermissionRepository;
import com.bethelreport.backend.users.services.AdmissionService;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageImpl;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.ObjectMapper;

@ControllerSliceTest
class InvitationControllerTest {

  @Autowired
  private MockMvc mockMvc;

  @Autowired
  private ObjectMapper objectMapper;

  @Autowired
  private InvitationService invitationService;

  @Autowired
  private AdmissionService admissionService;

  @Autowired
  private PermissionRepository permissionRepository;

  @BeforeEach
  void setUp() {
    when(admissionService.admittedUser(any())).thenReturn(true);
    Permission councilPermission = new Permission();
    councilPermission.setRole(Role.CONSELHO_DE_BETHEL);
    Bethel bethel = new Bethel();
    bethel.setId(10L);
    councilPermission.setBethel(bethel);
    when(permissionRepository.findByUserEmail("council@example.com"))
        .thenReturn(java.util.Optional.of(councilPermission));
  }

  private org.springframework.test.web.servlet.request.RequestPostProcessor councilJwt() {
    return jwt().jwt(token -> token.claim("email", "council@example.com"));
  }

  @Test
  void createInvitationReturnsCreated() throws Exception {
    CreateInvitationRequest request = new CreateInvitationRequest("invited@example.com", 10L,
        Role.MEMBRO_ATIVO);
    InvitationResponse response = new InvitationResponse(1L, "invited@example.com",
        InvitationStatus.PENDING, LocalDateTime.of(2026, 10, 31, 10, 0), 10L);

    when(invitationService.createInvitation(any(CreateInvitationRequest.class),
        any(Authentication.class))).thenReturn(response);

    mockMvc
        .perform(post("/api/invitations").with(councilJwt()).contentType(MediaType.APPLICATION_JSON)
            .content(objectMapper.writeValueAsString(request)))
        .andExpect(status().isCreated()).andExpect(jsonPath("$.id").value(1))
        .andExpect(jsonPath("$.email").value("invited@example.com"))
        .andExpect(jsonPath("$.status").value("PENDING"))
        .andExpect(jsonPath("$.bethelId").value(10));
  }

  @Test
  void createInvitationWithInvalidEmailReturnsBadRequest() throws Exception {
    CreateInvitationRequest invalid = new CreateInvitationRequest("", 10L, Role.MEMBRO_ATIVO);

    mockMvc
        .perform(post("/api/invitations").with(councilJwt()).contentType(MediaType.APPLICATION_JSON)
            .content(objectMapper.writeValueAsString(invalid)))
        .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors").exists());
  }

  @Test
  void rejectsCrossBethelCreationAndReads() throws Exception {
    assertAll(() -> assertAll("create invitation for another bethel returns forbidden", () -> {
      CreateInvitationRequest request = new CreateInvitationRequest("new@example.com", 20L,
          Role.MEMBRO_ATIVO);

      when(invitationService.createInvitation(any(CreateInvitationRequest.class),
          any(Authentication.class)))
          .thenThrow(new AccessDeniedException("Você não pode convidar para este Bethel."));

      mockMvc
          .perform(
              post("/api/invitations").with(councilJwt()).contentType(MediaType.APPLICATION_JSON)
                  .content(objectMapper.writeValueAsString(request)))
          .andExpect(status().isForbidden());
    }), () -> assertAll("get invitation from another bethel returns forbidden", () -> {
      when(invitationService.getInvitationById(eq(5L), any(Authentication.class)))
          .thenThrow(new AccessDeniedException("Você não pode gerenciar este convite."));

      mockMvc.perform(get("/api/invitations/5").with(councilJwt()))
          .andExpect(status().isForbidden());
    }));
  }

  @Test
  void listInvitationsReturnsOk() throws Exception {
    InvitationResponse response = new InvitationResponse(1L, "a@example.com",
        InvitationStatus.PENDING, LocalDateTime.of(2026, 10, 31, 10, 0), 10L);

    when(invitationService.listInvitations(Pagination.request(0, 20)))
        .thenReturn(new PageImpl<>(List.of(response), Pagination.request(0, 20), 1));

    mockMvc.perform(get("/api/invitations").with(councilJwt())).andExpect(status().isOk())
        .andExpect(jsonPath("$.content[0].email").value("a@example.com"))
        .andExpect(jsonPath("$.content[0].status").value("PENDING"))
        .andExpect(jsonPath("$.content[0].bethelId").value(10));
  }

  @Test
  void getInvitationByIdReturnsOk() throws Exception {
    InvitationResponse response = new InvitationResponse(1L, "a@example.com",
        InvitationStatus.PENDING, LocalDateTime.of(2026, 10, 31, 10, 0), 10L);

    when(invitationService.getInvitationById(eq(1L), any(Authentication.class)))
        .thenReturn(response);

    mockMvc.perform(get("/api/invitations/1").with(councilJwt())).andExpect(status().isOk())
        .andExpect(jsonPath("$.id").value(1)).andExpect(jsonPath("$.email").value("a@example.com"));
  }

  @Test
  void revokeInvitationReturnsNoContent() throws Exception {
    mockMvc.perform(delete("/api/invitations/1").with(councilJwt()))
        .andExpect(status().isNoContent());

    verify(invitationService).revokeInvitation(eq(1L), any(Authentication.class));
  }

}
