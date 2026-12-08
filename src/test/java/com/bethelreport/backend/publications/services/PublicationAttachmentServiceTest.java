package com.bethelreport.backend.publications.services;

import static com.bethelreport.backend.permissions.entities.Role.CONSELHO_DE_BETHEL;
import static com.bethelreport.backend.publications.services.PublicationFixtures.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.bethelreport.backend.permissions.repositories.PermissionRepository;
import com.bethelreport.backend.publications.entities.PublicationAttachment;
import com.bethelreport.backend.publications.mappers.PublicationMapperImpl;
import com.bethelreport.backend.publications.repositories.PublicationAttachmentRepository;
import com.bethelreport.backend.publications.repositories.PublicationRepository;
import com.bethelreport.backend.storage.MinioStorage;
import com.bethelreport.backend.storage.StorageCleanup;
import com.bethelreport.backend.storage.UploadPolicy;
import jakarta.persistence.EntityNotFoundException;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.server.ResponseStatusException;

class PublicationAttachmentServiceTest {
  private final PublicationRepository publications = mock(PublicationRepository.class);
  private final PublicationAttachmentRepository attachments = mock(
      PublicationAttachmentRepository.class);
  private final PermissionRepository permissions = mock(PermissionRepository.class);
  private final MinioStorage storage = mock(MinioStorage.class);
  private final StorageCleanup cleanup = mock(StorageCleanup.class);
  private final PublicationAttachmentService service = new PublicationAttachmentService(
      publications, attachments, new PublicationAccess(permissions), storage, cleanup,
      new UploadPolicy("pdf,png,mp4", "5MB"), new PublicationMapperImpl());
  private final org.springframework.security.core.Authentication authentication = jwt(EMAIL);
  private final com.bethelreport.backend.permissions.entities.Permission owner = actor(
      CONSELHO_DE_BETHEL, 10L);
  private final com.bethelreport.backend.publications.entities.Publication item = publication(
      owner);

  @BeforeEach
  void setUp() {
    when(permissions.findByUserEmail(EMAIL)).thenReturn(Optional.of(owner));
    when(publications.findForUpdate(1L)).thenReturn(Optional.of(item));
    when(publications.findById(1L)).thenReturn(Optional.of(item));
  }

  @ParameterizedTest
  @CsvSource({"png, 89504e470d0a1a0a, image/png, fotos",
      "mp4, 0000000c667479706d703432, video/mp4, videos"})
  void classifiesUploadByValidatedContentAndPersistsMetadata(String extension, String hex,
      String mime, String category) {
    byte[] bytes = HexFormat.of().parseHex(hex);
    when(attachments.saveAndFlush(any())).thenAnswer(call -> call.getArgument(0));
    var result = service.upload(1L, file(extension, bytes), authentication);
    var saved = ArgumentCaptor.forClass(PublicationAttachment.class);
    verify(attachments).saveAndFlush(saved.capture());
    String key = saved.getValue().getObjectKey();

    assertSame(item, saved.getValue().getPublication());
    assertNotNull(saved.getValue().getCreatedAt());
    assertTrue(key.startsWith(category + "/publicacoes/1/"));
    assertEquals("upload." + extension, result.filename());
    assertEquals(mime, result.contentType());
    assertEquals(bytes.length, result.size());
    verify(storage).upload(eq(key), any(), eq((long) bytes.length), eq(mime));
    verify(cleanup).registerUpload(key);
    verify(cleanup).cancelUploadCleanup(key);
  }

  @Test
  void failedUploadRetainsCleanupAndRetryPersistsValidatedPdf() {
    byte[] pdf = HexFormat.of().parseHex("255044462d");
    owner.setRole(com.bethelreport.backend.permissions.entities.Role.MEMBRO_ATIVO);
    assertThrowsExactly(AccessDeniedException.class,
        () -> service.upload(1L, file("pdf", pdf), authentication));
    verifyNoInteractions(storage, cleanup, attachments);
    owner.setRole(com.bethelreport.backend.permissions.entities.Role.CONSELHO_DE_BETHEL);
    doThrow(new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE)).when(storage).upload(any(),
        any(), anyLong(), any());
    assertThrowsExactly(ResponseStatusException.class, () -> service.upload(1L,
        file("pdf", HexFormat.of().parseHex("255044462d")), authentication));
    verify(cleanup).registerUpload(startsWith("documentos/publicacoes/1/"));
    verify(cleanup, never()).cancelUploadCleanup(any());
    verifyNoInteractions(attachments);
    assertThrowsExactly(EntityNotFoundException.class,
        () -> service.upload(99L, file("pdf", new byte[0]), authentication));

    doNothing().when(storage).upload(any(), any(), anyLong(), any());
    when(attachments.saveAndFlush(any())).thenAnswer(call -> call.getArgument(0));
    var retry = service.upload(1L, file("pdf", pdf), authentication);
    var saved = ArgumentCaptor.forClass(PublicationAttachment.class);
    verify(attachments).saveAndFlush(saved.capture());
    String key = saved.getValue().getObjectKey();
    assertTrue(key.startsWith("documentos/publicacoes/1/"));
    assertEquals("upload.pdf", retry.filename());
    assertEquals("application/pdf", retry.contentType());
    assertEquals(pdf.length, retry.size());
    verify(storage).upload(eq(key), any(), eq((long) pdf.length), eq("application/pdf"));
    verify(cleanup).cancelUploadCleanup(key);
  }

  @Test
  void checksScopeBeforeDownloadingAndQueuesCleanupOnDeletion() {
    var attachment = new PublicationAttachment();
    attachment.setId(2L);
    attachment.setPublication(item);
    attachment.setFilename("manual.pdf");
    attachment.setObjectKey("stored-key");
    attachment.setContentType("application/pdf");
    when(attachments.findByIdAndPublicationId(2L, 1L)).thenReturn(Optional.of(attachment));
    var outsider = actor(CONSELHO_DE_BETHEL, 20L);
    when(permissions.findByUserEmail("outside")).thenReturn(Optional.of(outsider));
    assertThrowsExactly(AccessDeniedException.class,
        () -> service.download(1L, 2L, false, jwt("outside")));
    verifyNoInteractions(storage);
    assertThrowsExactly(EntityNotFoundException.class,
        () -> service.download(1L, 99L, true, authentication));

    var page = PageRequest.of(0, 20);
    var missing = assertThrowsExactly(EntityNotFoundException.class,
        () -> service.list(99L, true, authentication, page));
    assertEquals("Publicação não encontrada.", missing.getMessage());
    var deniedList = assertThrowsExactly(AccessDeniedException.class,
        () -> service.list(1L, true, jwt("outside"), page));
    assertEquals("Sem permissão para gerenciar esta publicação.", deniedList.getMessage());
    verify(attachments, never()).findAllByPublicationIdOrderByIdAsc(anyLong(), any());
    when(attachments.findAllByPublicationIdOrderByIdAsc(1L, page))
        .thenReturn(new PageImpl<>(List.of(attachment), page, 1));
    item.setDisplayUntil(CREATED);
    assertEquals("manual.pdf",
        service.list(1L, true, authentication, page).getContent().getFirst().filename());
    item.setDisplayUntil(null);
    owner.setRole(com.bethelreport.backend.permissions.entities.Role.MEMBRO_ATIVO);
    when(storage.download("stored-key")).thenReturn(new byte[]{1, 2});
    var download = service.download(1L, 2L, false, authentication);
    assertArrayEquals(new byte[]{1, 2}, download.getBody());
    assertEquals("nosniff", download.getHeaders().getFirst("X-Content-Type-Options"));

    var deniedDelete = assertThrowsExactly(AccessDeniedException.class,
        () -> service.delete(1L, 2L, authentication));
    assertEquals("Sem permissão para gerenciar esta publicação.", deniedDelete.getMessage());
    verify(attachments, never()).delete(any());
    verifyNoInteractions(cleanup);

    owner.setRole(com.bethelreport.backend.permissions.entities.Role.CONSELHO_DE_BETHEL);
    service.delete(1L, 2L, authentication);
    verify(cleanup).enqueueDeletion("stored-key");
    verify(attachments).delete(attachment);
    verify(publications, never()).delete(any());
    verify(storage, never()).delete(any());
  }

  private MockMultipartFile file(String extension, byte[] bytes) {
    return new MockMultipartFile("file", "upload." + extension, "text/plain", bytes);
  }
}
