package com.bethelreport.backend.reports.services;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrowsExactly;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bethelreport.backend.bethel.entities.Bethel;
import com.bethelreport.backend.bethel.repositories.BethelRepository;
import com.bethelreport.backend.forms.entities.Form;
import com.bethelreport.backend.forms.entities.FormField;
import com.bethelreport.backend.forms.entities.FormFieldType;
import com.bethelreport.backend.forms.entities.FormStatus;
import com.bethelreport.backend.forms.repositories.FormRepository;
import com.bethelreport.backend.permissions.services.AuthorizationService;
import com.bethelreport.backend.notifications.services.NotificationService;
import com.bethelreport.backend.reports.dtos.CreateReportRequest;
import com.bethelreport.backend.reports.dtos.ReopenReportRequest;
import com.bethelreport.backend.reports.dtos.ReportAnswerRequest;
import com.bethelreport.backend.reports.dtos.ReportResponse;
import com.bethelreport.backend.reports.dtos.SaveAnswersRequest;
import com.bethelreport.backend.reports.entities.Report;
import com.bethelreport.backend.reports.entities.ReportStatus;
import com.bethelreport.backend.reports.mappers.ReportMapper;
import com.bethelreport.backend.reports.repositories.ReportRepository;
import jakarta.persistence.EntityNotFoundException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.Authentication;

class ReportServiceTest {
  private static final LocalDate PAST = LocalDate.of(2000, 1, 1);
  private static final LocalDate FUTURE = LocalDate.of(9999, 1, 1);
  private ReportRepository reportRepository;
  private FormRepository formRepository;
  private BethelRepository bethelRepository;
  private AuthorizationService authorizationService;
  private ReportService service;
  private Authentication authentication;

  @BeforeEach
  void setUp() {
    reportRepository = mock(ReportRepository.class);
    formRepository = mock(FormRepository.class);
    bethelRepository = mock(BethelRepository.class);
    ReportMapper mapper = Mappers.getMapper(ReportMapper.class);
    authorizationService = mock(AuthorizationService.class);
    service = new ReportService(reportRepository, formRepository, bethelRepository, mapper,
        authorizationService);
    authentication = new TestingAuthenticationToken("council", null);
  }

  @Test
  void createsReportForPublishedForm() {
    when(authorizationService.getAuthorizedBethelId(authentication)).thenReturn(10L);
    when(formRepository.findById(1L)).thenReturn(Optional.of(publishedForm()));
    when(reportRepository.findByBethelIdAndFormId(10L, 1L)).thenReturn(Optional.empty());
    when(bethelRepository.findById(10L)).thenReturn(Optional.of(bethel()));
    saveReturnsArgument();

    ReportResponse result = service.create(new CreateReportRequest(1L), authentication);

    assertEquals(ReportStatus.DRAFT, result.status());
    assertEquals(10L, result.bethelId());
    assertEquals("Bethel 1", result.bethelName());
    assertEquals(1L, result.formId());
    assertEquals("Relatório Anual 2026", result.formName());
    assertNotNull(result.createdAt());
    assertNotNull(result.updatedAt());
    when(reportRepository.findByBethelIdAndFormId(10L, 1L)).thenReturn(Optional.of(draftReport()));
    var duplicate = assertThrowsExactly(IllegalStateException.class,
        () -> service.create(new CreateReportRequest(1L), authentication));
    assertEquals("Relatório já existe para este Bethel e formulário.", duplicate.getMessage());
    verify(reportRepository).save(any(Report.class));
  }

  @Test
  void rejectsCreatingReportsForMissingFormOrBethelAndOutsidePublishedWindow() {
    var request = new CreateReportRequest(1L);
    when(authorizationService.getAuthorizedBethelId(authentication)).thenReturn(10L);
    when(formRepository.findById(1L)).thenReturn(Optional.empty());
    assertEquals("Formulário não encontrado.", assertThrowsExactly(EntityNotFoundException.class,
        () -> service.create(request, authentication)).getMessage());

    Form draft = publishedForm();
    draft.setStatus(FormStatus.DRAFT);
    Form notOpened = publishedForm();
    notOpened.setOpeningDate(FUTURE);
    Form closed = publishedForm();
    closed.setClosingDate(PAST);
    when(formRepository.findById(1L)).thenReturn(Optional.of(draft));
    assertEquals("Somente formulários publicados podem receber relatórios.",
        assertThrowsExactly(IllegalStateException.class,
            () -> service.create(request, authentication)).getMessage());
    for (Form form : List.of(notOpened, closed)) {
      when(formRepository.findById(1L)).thenReturn(Optional.of(form));
      assertThrowsExactly(IllegalStateException.class,
          () -> service.create(request, authentication));
    }

    when(formRepository.findById(1L)).thenReturn(Optional.of(publishedForm()));
    when(reportRepository.findByBethelIdAndFormId(10L, 1L)).thenReturn(Optional.empty());
    when(bethelRepository.findById(10L)).thenReturn(Optional.empty());
    assertEquals("Bethel não encontrado.", assertThrowsExactly(EntityNotFoundException.class,
        () -> service.create(request, authentication)).getMessage());
    verify(reportRepository, org.mockito.Mockito.never()).save(any(Report.class));
  }

  @Test
  void rejectsInvalidAnswersAndThenSavesAndUpdatesTheDraft() {
    Report report = draftReport();
    var form = report.getForm();
    addField(form, 2L, "Número", FormFieldType.NUMBER, false);
    addField(form, 3L, "Data", FormFieldType.DATE, false);
    addField(form, 4L, "Confirmação", FormFieldType.BOOLEAN, false);
    addField(form, 5L, "Outra confirmação", FormFieldType.BOOLEAN, false);
    addField(form, 6L, "Opção", FormFieldType.SELECT, false);
    form.getFields().getLast().setOptions(new ArrayList<>(List.of("A", "B", "C")));
    when(reportRepository.findByIdWithAnswers(1L)).thenReturn(Optional.of(report));
    when(authorizationService.canManageBethel(10L, authentication)).thenReturn(true);
    saveReturnsArgument();

    assertEquals("Campo 999 não pertence ao formulário.",
        assertThrowsExactly(IllegalArgumentException.class,
            () -> service.saveAnswers(1L,
                new SaveAnswersRequest(List.of(new ReportAnswerRequest(999L, "valor"))),
                authentication))
            .getMessage());
    assertEquals("A requisição contém campos duplicados.",
        assertThrowsExactly(IllegalArgumentException.class,
            () -> service.saveAnswers(1L,
                new SaveAnswersRequest(
                    List.of(new ReportAnswerRequest(1L, "10"), new ReportAnswerRequest(1L, "20"))),
                authentication))
            .getMessage());
    assertThrowsExactly(IllegalArgumentException.class, () -> service.saveAnswers(1L,
        new SaveAnswersRequest(List.of(new ReportAnswerRequest(2L, "abc"))), authentication));
    assertTrue(report.getAnswers().isEmpty());
    verify(reportRepository, org.mockito.Mockito.never()).save(any());

    var answers = List.of(new ReportAnswerRequest(1L, "42"), new ReportAnswerRequest(2L, "-0.5"),
        new ReportAnswerRequest(3L, "2024-02-29"), new ReportAnswerRequest(4L, "true"),
        new ReportAnswerRequest(5L, "FALSE"), new ReportAnswerRequest(6L, "B"));
    var result = service.saveAnswers(1L, new SaveAnswersRequest(answers), authentication);
    assertEquals(answers, result.answers().stream()
        .map(answer -> new ReportAnswerRequest(answer.fieldId(), answer.value())).toList());
    assertEquals("42", result.answers().get(0).value());
    assertEquals(1L, result.answers().get(0).fieldId());
    assertEquals("Reuniões realizadas", result.answers().get(0).fieldLabel());
    org.junit.jupiter.api.Assertions.assertNotEquals(report.getCreatedAt(), result.updatedAt());
    var persisted = report.getAnswers().getFirst();
    org.junit.jupiter.api.Assertions.assertSame(report, persisted.getReport());
    var previousUpdate = LocalDateTime.of(2000, 1, 1, 0, 0);
    persisted.setUpdatedAt(previousUpdate);
    var change = new SaveAnswersRequest(List.of(new ReportAnswerRequest(1L, "20")));
    var updated = service.saveAnswers(1L, change, authentication);

    assertEquals(answers.size(), updated.answers().size());
    assertEquals("20", updated.answers().getFirst().value());
    org.junit.jupiter.api.Assertions.assertSame(persisted, report.getAnswers().getFirst());
    org.junit.jupiter.api.Assertions.assertNotEquals(previousUpdate, persisted.getUpdatedAt());
  }

  @Test
  void submitsCompleteDraftAndReopensItOnlyWithFutureDeadline() {
    var report = draftReport();
    when(reportRepository.findById(1L)).thenReturn(Optional.of(report));
    when(reportRepository.findByIdWithAnswers(1L)).thenReturn(Optional.of(report));
    when(authorizationService.canManageBethel(10L, authentication)).thenReturn(true);
    saveReturnsArgument();
    var notifications = mock(NotificationService.class);
    service.setNotificationService(notifications);
    var deadline = FUTURE.atStartOfDay();
    var answers = new SaveAnswersRequest(List.of(new ReportAnswerRequest(1L, "42")));

    assertEquals("Relatório não encontrado.", assertThrowsExactly(EntityNotFoundException.class,
        () -> service.reopen(99L, new ReopenReportRequest(deadline))).getMessage());
    assertEquals("Somente relatórios submetidos podem ser reabertos.",
        assertThrowsExactly(IllegalStateException.class,
            () -> service.reopen(1L, new ReopenReportRequest(deadline))).getMessage());
    service.saveAnswers(1L, new SaveAnswersRequest(List.of(new ReportAnswerRequest(1L, " "))),
        authentication);
    assertEquals("Campo obrigatório não preenchido: Reuniões realizadas",
        assertThrowsExactly(IllegalStateException.class, () -> service.submit(1L, authentication))
            .getMessage());
    assertEquals(ReportStatus.DRAFT, report.getStatus());
    service.saveAnswers(1L, answers, authentication);
    report.setUpdatedAt(report.getCreatedAt());
    var submitted = service.submit(1L, authentication);
    assertEquals(ReportStatus.SUBMITTED, submitted.status());
    assertEquals("42", submitted.answers().getFirst().value());
    assertNotNull(submitted.submittedAt());
    assertNotNull(submitted.updatedAt());
    org.junit.jupiter.api.Assertions.assertNotEquals(report.getCreatedAt(), submitted.updatedAt());
    verify(notifications).notifyReportSubmitted(report);

    assertEquals("Relatório já submetido não pode ser alterado.",
        assertThrowsExactly(IllegalStateException.class,
            () -> service.saveAnswers(1L, answers, authentication)).getMessage());
    assertEquals("Relatório já submetido não pode ser alterado.",
        assertThrowsExactly(IllegalStateException.class, () -> service.submit(1L, authentication))
            .getMessage());
    assertEquals("O prazo para reenvio deve ser uma data futura.",
        assertThrowsExactly(IllegalArgumentException.class,
            () -> service.reopen(1L, new ReopenReportRequest(PAST.atStartOfDay()))).getMessage());
    assertEquals(ReportStatus.SUBMITTED, report.getStatus());
    report.setUpdatedAt(report.getCreatedAt());
    var reopened = service.reopen(1L, new ReopenReportRequest(deadline));
    assertEquals(ReportStatus.REOPENED, reopened.status());
    org.junit.jupiter.api.Assertions.assertNotEquals(report.getCreatedAt(), reopened.updatedAt());
    assertNotNull(reopened.reopenedAt());
    assertEquals(deadline, reopened.reopenDeadline());
    verify(notifications).notifyReportReopened(report);
  }

  @Test
  void listsAllReportsForGlobalCouncilAndOnlyLocalReportsForLocalCouncil() {
    var local = draftReport();
    var foreign = draftReport();
    foreign.setId(2L);
    foreign.getBethel().setId(20L);
    when(authorizationService.isGrandeConselho(authentication)).thenReturn(true);
    when(reportRepository.findAllByOrderByCreatedAtDesc()).thenReturn(List.of(foreign, local));
    assertEquals(List.of(2L, 1L),
        service.findAll(authentication).stream().map(ReportResponse::id).toList());

    when(authorizationService.isGrandeConselho(authentication)).thenReturn(false);
    when(authorizationService.getAuthorizedBethelId(authentication)).thenReturn(10L);
    when(reportRepository.findAllByBethelIdOrderByCreatedAtDesc(10L)).thenReturn(List.of(local));
    assertEquals(List.of(1L),
        service.findAll(authentication).stream().map(ReportResponse::id).toList());
  }

  @Test
  void readsExistingReportOnlyWithinItsBethel() {
    when(reportRepository.findByIdWithAnswers(99L)).thenReturn(Optional.empty());
    assertEquals("Relatório não encontrado.", assertThrowsExactly(EntityNotFoundException.class,
        () -> service.findById(99L, authentication)).getMessage());
    when(reportRepository.findByIdWithAnswers(1L)).thenReturn(Optional.of(draftReport()));
    assertEquals("Sem acesso a este relatório.",
        assertThrowsExactly(AccessDeniedException.class, () -> service.findById(1L, authentication))
            .getMessage());
    when(authorizationService.canAccessBethel(10L, authentication)).thenReturn(true);
    var response = service.findById(1L, authentication);
    assertEquals(1L, response.id());
    assertEquals(10L, response.bethelId());
    assertEquals("Bethel 1", response.bethelName());
  }

  @Test
  void rejectsChangesWithoutOwnershipOrAfterFormClosed() {
    var request = new SaveAnswersRequest(List.of(new ReportAnswerRequest(1L, "42")));
    Report foreign = draftReport();
    when(reportRepository.findByIdWithAnswers(1L)).thenReturn(Optional.of(foreign));
    assertAll(
        () -> assertEquals("Sem permissão para gerenciar este relatório.",
            assertThrowsExactly(AccessDeniedException.class,
                () -> service.saveAnswers(1L, request, authentication)).getMessage()),
        () -> assertThrowsExactly(AccessDeniedException.class,
            () -> service.submit(1L, authentication)));
    assertEquals(ReportStatus.DRAFT, foreign.getStatus());
    assertTrue(foreign.getAnswers().isEmpty());

    when(authorizationService.canManageBethel(10L, authentication)).thenReturn(true);
    Report manuallyClosed = draftReport();
    manuallyClosed.getForm().setStatus(FormStatus.CLOSED);
    Report expired = draftReport();
    expired.getForm().setClosingDate(PAST);
    for (Report report : List.of(manuallyClosed, expired)) {
      when(reportRepository.findByIdWithAnswers(1L)).thenReturn(Optional.of(report));
      assertThrowsExactly(IllegalStateException.class,
          () -> service.saveAnswers(1L, request, authentication));
      assertTrue(report.getAnswers().isEmpty());
    }
    verify(reportRepository, org.mockito.Mockito.never()).save(any());
  }

  @Test
  void savesAndSubmitsReopenedReportAfterFormClosedOnlyBeforeItsDeadline() {
    Report report = draftReport();
    report.getForm().setClosingDate(PAST);
    when(reportRepository.findByIdWithAnswers(1L)).thenReturn(Optional.of(report));
    when(authorizationService.canManageBethel(10L, authentication)).thenReturn(true);
    saveReturnsArgument();

    assertEquals("O período de preenchimento do formulário já encerrou.",
        assertThrowsExactly(IllegalStateException.class, () -> service.submit(1L, authentication))
            .getMessage());
    assertEquals(ReportStatus.DRAFT, report.getStatus());
    report.setStatus(ReportStatus.REOPENED);
    var request = new SaveAnswersRequest(List.of(new ReportAnswerRequest(1L, "42")));
    report.setReopenDeadline(PAST.atStartOfDay());
    assertEquals("Prazo para reenvio expirado.", assertThrowsExactly(IllegalStateException.class,
        () -> service.saveAnswers(1L, request, authentication)).getMessage());
    assertTrue(report.getAnswers().isEmpty());
    report.setReopenDeadline(FUTURE.atStartOfDay());
    ReportResponse saved = service.saveAnswers(1L, request, authentication);
    assertEquals("42", saved.answers().getFirst().value());
    ReportResponse submitted = service.submit(1L, authentication);
    assertEquals(ReportStatus.SUBMITTED, submitted.status());
    assertEquals("42", submitted.answers().getFirst().value());
  }

  private Bethel bethel() {
    Bethel bethel = new Bethel();
    bethel.setId(10L);
    bethel.setName("Bethel 1");
    bethel.setNumber(1);
    bethel.setCity("São Paulo");
    bethel.setAddress("Rua A");
    bethel.setEmail("bethel@example.com");
    bethel.setSponsoringLodge("Loja 1");
    return bethel;
  }

  private Form publishedForm() {
    Form form = new Form();
    form.setId(1L);
    form.setName("Relatório Anual 2026");
    form.setStatus(FormStatus.PUBLISHED);
    form.setReferenceYear(2026);
    form.setOpeningDate(PAST);
    form.setClosingDate(FUTURE);
    addField(form, 1L, "Reuniões realizadas", FormFieldType.NUMBER, true);
    return form;
  }

  private void addField(Form form, Long fieldId, String label, FormFieldType type,
      boolean required) {
    FormField field = new FormField();
    field.setId(fieldId);
    field.setForm(form);
    field.setLabel(label);
    field.setType(type);
    field.setRequired(required);
    field.setDisplayOrder(form.getFields().size() + 1);
    field.setOptions(new ArrayList<>());
    form.getFields().add(field);
  }

  private Report draftReport() {
    Report report = new Report();
    report.setId(1L);
    report.setBethel(bethel());
    report.setForm(publishedForm());
    report.setStatus(ReportStatus.DRAFT);
    report.setCreatedAt(LocalDateTime.of(2000, 1, 1, 0, 0));
    report.setUpdatedAt(report.getCreatedAt());
    return report;
  }

  private void saveReturnsArgument() {
    when(reportRepository.save(any(Report.class))).thenAnswer(inv -> {
      Report r = inv.getArgument(0);
      if (r.getId() == null) {
        r.setId(1L);
      }
      return r;
    });
  }
}
