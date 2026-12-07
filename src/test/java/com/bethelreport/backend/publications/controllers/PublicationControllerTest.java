package com.bethelreport.backend.publications.controllers;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bethelreport.backend.bethel.entities.Bethel;
import com.bethelreport.backend.bethel.repositories.BethelRepository;
import com.bethelreport.backend.security.config.SecurityConfig;
import com.bethelreport.backend.permissions.entities.Permission;
import com.bethelreport.backend.permissions.entities.Role;
import com.bethelreport.backend.permissions.repositories.PermissionRepository;
import com.bethelreport.backend.publications.entities.Publication;
import com.bethelreport.backend.publications.entities.PublicationAttachment;
import com.bethelreport.backend.publications.entities.PublicationAudience;
import com.bethelreport.backend.publications.entities.PublicationType;
import com.bethelreport.backend.publications.mappers.PublicationMapperImpl;
import com.bethelreport.backend.publications.repositories.PublicationAttachmentRepository;
import com.bethelreport.backend.publications.repositories.PublicationRepository;
import com.bethelreport.backend.publications.services.PublicationAccess;
import com.bethelreport.backend.publications.services.PublicationAttachmentService;
import com.bethelreport.backend.publications.services.PublicationDateRules;
import com.bethelreport.backend.publications.services.PublicationDeletionService;
import com.bethelreport.backend.publications.services.PublicationRules;
import com.bethelreport.backend.publications.services.PublicationService;
import com.bethelreport.backend.storage.MinioStorage;
import com.bethelreport.backend.storage.StorageCleanup;
import com.bethelreport.backend.storage.StorageDeletionQueue;
import com.bethelreport.backend.storage.UploadPolicy;
import com.bethelreport.backend.users.entities.User;
import com.bethelreport.backend.users.repositories.UserRepository;
import com.bethelreport.backend.users.services.AdmissionService;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import tools.jackson.databind.ObjectMapper;

@WebMvcTest({PublicationController.class, PublicationAttachmentController.class})
@Import({SecurityConfig.class, PublicationService.class, PublicationAccess.class,
    PublicationRules.class, PublicationDateRules.class, PublicationDeletionService.class,
    PublicationAttachmentService.class, UploadPolicy.class, PublicationMapperImpl.class})
@TestPropertySource(properties = {"storage.upload.allowed-extensions=pdf,png,mp4",
    "storage.upload.max-size=5MB"})
class PublicationControllerTest {
  private static final LocalDate ACTIVITY_DATE = LocalDate.of(2020, 1, 2);
  @Autowired
  private MockMvc mvc;
  @Autowired
  private ObjectMapper mapper;
  @MockitoBean
  private PublicationRepository publications;
  @MockitoBean
  private PublicationAttachmentRepository attachments;
  @MockitoBean
  private PermissionRepository permissions;
  @MockitoBean
  private BethelRepository bethels;
  @MockitoBean
  private UserRepository users;
  @MockitoBean
  private MinioStorage storage;
  @MockitoBean
  private StorageCleanup cleanup;
  @MockitoBean
  private StorageDeletionQueue deletionQueue;
  @MockitoBean
  private AdmissionService admission;
  @MockitoBean
  private JwtDecoder jwtDecoder;
  private Permission actor;
  private Publication publication;
  private Bethel bethel;
  private PublicationAttachment attachment;

  @BeforeEach
  void setUp() {
    when(admission.admittedUser(any())).thenReturn(true);
    User user = new User();
    user.setId(7L);
    user.setActive(true);
    bethel = new Bethel();
    bethel.setId(10L);
    actor = new Permission();
    actor.setRole(Role.CONSELHO_DE_BETHEL);
    actor.setUser(user);
    actor.setBethel(bethel);
    when(permissions.findByUserEmail("actor@example.com")).thenReturn(Optional.of(actor));
    when(bethels.findById(10L)).thenReturn(Optional.of(bethel));
    publication = new Publication();
    publication.setId(1L);
    publication.setTitle("Original");
    publication.setContent("Content");
    publication.setType(PublicationType.ACTIVITY);
    publication.setAudience(PublicationAudience.BETHELS);
    publication.setTargetBethelIds(Set.of(10L));
    publication.setActivityDate(ACTIVITY_DATE);
    publication.setBethel(bethel);
    publication.setAuthor(user);
    publication.setCreatedAt(LocalDateTime.of(2026, 10, 1, 10, 0));
    publication.setUpdatedAt(publication.getCreatedAt());
    when(publications.findById(1L)).thenReturn(Optional.of(publication));
    when(publications.findForUpdate(1L)).thenReturn(Optional.of(publication));
    when(publications.save(any())).thenAnswer(call -> {
      Publication entity = call.getArgument(0);
      entity.setId(1L);
      return entity;
    });
    attachment = new PublicationAttachment();
    attachment.setId(2L);
    attachment.setPublication(publication);
    attachment.setFilename("manual.pdf");
    attachment.setContentType("application/pdf");
    attachment.setObjectKey("documentos/publicacoes/1/random");
    attachment.setSize(10);
    attachment.setCreatedAt(LocalDateTime.now());
    when(attachments.findByIdAndPublicationId(2L, 1L)).thenReturn(Optional.of(attachment));
    when(attachments.findAllByPublicationIdOrderByIdAsc(1L)).thenReturn(List.of(attachment));
    when(attachments.saveAndFlush(any())).thenAnswer(call -> {
      PublicationAttachment entity = call.getArgument(0);
      entity.setId(2L);
      return entity;
    });
  }

  private RequestPostProcessor token() {
    return jwt().jwt(value -> value.claim("email", "actor@example.com"));
  }

  private Map<String, Object> activity() {
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("title", " Activity ");
    body.put("content", "Description");
    body.put("type", "ACTIVITY");
    body.put("activityDate", ACTIVITY_DATE.toString());
    body.put("bethelId", 10);
    body.put("audience", "BETHELS");
    body.put("targetBethelIds", List.of(10));
    return body;
  }

  @Test
  void createsActivityWithAuthenticatedAuthorAndRealizationDate() throws Exception {
    var body = activity();
    body.put("authorId", 999);
    mvc.perform(post("/api/publications").with(token()).contentType(MediaType.APPLICATION_JSON)
        .content(mapper.writeValueAsString(body))).andExpect(status().isCreated())
        .andExpect(jsonPath("$.authorId").value(7)).andExpect(jsonPath("$.title").value("Activity"))
        .andExpect(jsonPath("$.activityDate").value(ACTIVITY_DATE.toString()));
    body.put("title", " Updated ");
    mvc.perform(put("/api/publications/1").with(token()).contentType(MediaType.APPLICATION_JSON)
        .content(mapper.writeValueAsString(body))).andExpect(status().isOk())
        .andExpect(jsonPath("$.title").value("Updated"));
  }

  @Test
  void feedSupportsBothChronologicalOrdersAndBoundsPagination() throws Exception {
    mvc.perform(get("/api/publications").param("size", "101").with(token()))
        .andExpect(status().isBadRequest())
        .andExpect(result -> assertEquals(IllegalArgumentException.class,
            result.getResolvedException().getClass()));
    mvc.perform(get("/api/publications?order=INVALID").with(token()))
        .andExpect(status().isBadRequest());
    verifyNoInteractions(publications);

    when(publications.findFeed(anyBoolean(), anyBoolean(), any(), any(), any(), any(), any(), any(),
        any())).thenReturn(new PageImpl<>(List.of(publication)));
    for (String order : List.of("ASC", "DESC")) {
      mvc.perform(get("/api/publications?order=" + order + "&page=1&size=5").with(token()))
          .andExpect(status().isOk()).andExpect(jsonPath("$.content[0].id").value(1));
      verify(publications)
          .findFeed(eq(false), eq(false), eq(10L), eq(7L), any(), isNull(), isNull(), isNull(),
              org.mockito.ArgumentMatchers.argThat((Pageable page) -> page.getPageNumber() == 1
                  && page.getPageSize() == 5
                  && page.getSort().getOrderFor("timelineAt").getDirection().name().equals(order)));
    }
    mvc.perform(
        get("/api/publications?type=ANNOUNCEMENT").param("title", "  Aviso  ").with(token()))
        .andExpect(status().isOk());
    verify(publications).findFeed(eq(false), eq(false), eq(10L), eq(7L), any(), isNull(),
        eq(PublicationType.ANNOUNCEMENT), eq("Aviso"), any());

  }

  @Test
  void rejectsInvalidJsonFieldsAndFutureActivityDate() throws Exception {
    for (String field : List.of("title", "content", "type", "audience")) {
      var body = activity();
      body.remove(field);
      mvc.perform(post("/api/publications").with(token()).contentType(MediaType.APPLICATION_JSON)
          .content(mapper.writeValueAsString(body))).andExpect(status().isBadRequest());
    }
    var body = activity();
    body.put("activityDate", "9999-01-01");
    mvc.perform(post("/api/publications").with(token()).contentType(MediaType.APPLICATION_JSON)
        .content(mapper.writeValueAsString(body))).andExpect(status().isBadRequest());
  }

  @Test
  void onlyDetailReturnsDistributionTargetsWithNames() throws Exception {
    mvc.perform(get("/api/publications/99").with(token())).andExpect(status().isNotFound());
    bethel.setName("Bethel 10");
    when(bethels.findAllById(Set.of(10L))).thenReturn(List.of(bethel));
    when(publications.findFeed(anyBoolean(), anyBoolean(), any(), any(), any(), any(), any(), any(),
        any())).thenReturn(new PageImpl<>(List.of(publication)));
    for (boolean management : List.of(false, true)) {
      mvc.perform(get("/api/publications/1?management=" + management).with(token()))
          .andExpect(status().isOk()).andExpect(jsonPath("$.authorId").value(7))
          .andExpect(jsonPath("$.bethelId").value(10))
          .andExpect(jsonPath("$.targetBethelIds[0].id").value(10))
          .andExpect(jsonPath("$.targetBethelIds[0].name").value("Bethel 10"))
          .andExpect(jsonPath("$.targetUserIds").isEmpty());
      mvc.perform(get("/api/publications?management=" + management).with(token()))
          .andExpect(status().isOk())
          .andExpect(jsonPath("$.content[0].targetBethelIds").doesNotExist())
          .andExpect(jsonPath("$.content[0].targetUserIds").doesNotExist());
    }
    mvc.perform(put("/api/publications/1").with(token()).contentType(MediaType.APPLICATION_JSON)
        .content(mapper.writeValueAsString(activity()))).andExpect(status().isOk())
        .andExpect(jsonPath("$.targetBethelIds").doesNotExist())
        .andExpect(jsonPath("$.targetUserIds").doesNotExist());

    publication.setType(PublicationType.ANNOUNCEMENT);
    publication.setAudience(PublicationAudience.USERS);
    publication.setTargetBethelIds(Set.of());
    publication.setTargetUserIds(Set.of(7L));
    actor.getUser().setName("Usuário selecionado");
    when(users.findAllById(Set.of(7L))).thenReturn(List.of(actor.getUser()));
    mvc.perform(get("/api/publications/1").with(token())).andExpect(status().isOk())
        .andExpect(jsonPath("$.targetBethelIds").isEmpty())
        .andExpect(jsonPath("$.targetUserIds[0].id").value(7))
        .andExpect(jsonPath("$.targetUserIds[0].name").value("Usuário selecionado"));
  }

  private MockMultipartFile pdf() {
    return new MockMultipartFile("file", "manual.pdf", "application/pdf",
        "%PDF-1.7 file".getBytes(java.nio.charset.StandardCharsets.US_ASCII));
  }

  @Test
  void uploadsDownloadsAndDeletesAttachmentWithPublicHttpContract() throws Exception {
    mvc.perform(get("/api/publications/1/attachments/99").with(token()))
        .andExpect(status().isNotFound());
    mvc.perform(multipart("/api/publications/1/attachments").file(pdf()).with(token()))
        .andExpect(status().isCreated()).andExpect(jsonPath("$.filename").value("manual.pdf"))
        .andExpect(jsonPath("$.objectKey").doesNotExist());
    when(attachments.findAllByPublicationIdOrderByIdAsc(eq(1L), any(Pageable.class)))
        .thenReturn(new PageImpl<>(List.of(attachment)));
    mvc.perform(get("/api/publications/1/attachments").with(token())).andExpect(status().isOk())
        .andExpect(jsonPath("$.content[0].filename").value("manual.pdf"))
        .andExpect(jsonPath("$.content[0].objectKey").doesNotExist());
    when(storage.download(attachment.getObjectKey())).thenReturn(new byte[]{1, 2});
    mvc.perform(get("/api/publications/1/attachments/2").with(token())).andExpect(status().isOk())
        .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.content()
            .bytes(new byte[]{1, 2}));
    mvc.perform(delete("/api/publications/1/attachments/2").with(token()))
        .andExpect(status().isNoContent());
    verify(attachments).delete(attachment);
    verify(cleanup).enqueueDeletion(attachment.getObjectKey());
  }

  @Test
  void deletionQueuesPhysicalCleanupInsideDatabaseTransaction() throws Exception {
    mvc.perform(delete("/api/publications/99").with(token())).andExpect(status().isNotFound());
    actor.setRole(Role.MEMBRO_ATIVO);
    mvc.perform(delete("/api/publications/1").with(token())).andExpect(status().isForbidden());
    verify(deletionQueue, never()).enqueueDeletion(any());
    verify(publications, never()).delete(any());
    actor.setRole(Role.CONSELHO_DE_BETHEL);
    mvc.perform(delete("/api/publications/1").with(token())).andExpect(status().isNoContent());
    verify(deletionQueue).enqueueDeletion(attachment.getObjectKey());
    verify(attachments).deleteAll(List.of(attachment));
    verify(publications).delete(publication);
    verify(storage, never()).delete(any());
  }

}
