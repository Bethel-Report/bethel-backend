package com.bethelreport.backend.reports.services;

import org.junit.jupiter.params.provider.ValueSource;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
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
import com.bethelreport.backend.reports.entities.ReportAnswer;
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
import org.junit.jupiter.params.ParameterizedTest;
import org.mapstruct.factory.Mappers;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;

class ReportServiceTest {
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
    authentication = mock(Authentication.class);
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
    verify(reportRepository).save(any(Report.class));
  }

  @ParameterizedTest
  @ValueSource(strings = {"draft", "closed", "before opening", "after closing"})
  void rejectsCreatingReportsOutsidePublishedWindow(String partition) {
    Form form = publishedForm();
    switch (partition) {
      case "draft" -> form.setStatus(FormStatus.DRAFT);
      case "closed" -> form.setStatus(FormStatus.CLOSED);
      case "before opening" -> form.setOpeningDate(LocalDate.now().plusDays(1));
      case "after closing" -> form.setClosingDate(LocalDate.now().minusDays(1));
      default -> throw new IllegalArgumentException(partition);
    }
    when(authorizationService.getAuthorizedBethelId(authentication)).thenReturn(10L);
    when(formRepository.findById(1L)).thenReturn(Optional.of(form));

    assertThrows(IllegalStateException.class,
        () -> service.create(new CreateReportRequest(1L), authentication));
    verify(reportRepository, org.mockito.Mockito.never()).save(any(Report.class));
  }

  @Test
  void rejectsDuplicateReport() {
    when(authorizationService.getAuthorizedBethelId(authentication)).thenReturn(10L);
    when(formRepository.findById(1L)).thenReturn(Optional.of(publishedForm()));
    when(reportRepository.findByBethelIdAndFormId(10L, 1L)).thenReturn(Optional.of(draftReport()));

    assertThrows(IllegalStateException.class,
        () -> service.create(new CreateReportRequest(1L), authentication));
  }

  @Test
  void savesAndUpdatesSameAnswerForDraftReport() {
    Report report = draftReport();
    when(reportRepository.findByIdWithAnswers(1L)).thenReturn(Optional.of(report));
    when(authorizationService.canManageBethel(10L, authentication)).thenReturn(true);
    saveReturnsArgument();

    SaveAnswersRequest request = new SaveAnswersRequest(List.of(new ReportAnswerRequest(1L, "42")));
    ReportResponse result = service.saveAnswers(1L, request, authentication);

    assertEquals(1, result.answers().size());
    assertEquals("42", result.answers().get(0).value());
    assertEquals(1L, result.answers().get(0).fieldId());
    assertEquals("Reuniões realizadas", result.answers().get(0).fieldLabel());
    ReportAnswer persisted = report.getAnswers().getFirst();
    org.junit.jupiter.api.Assertions.assertSame(report, persisted.getReport());
    var previousUpdate = LocalDateTime.of(2000, 1, 1, 0, 0);
    persisted.setUpdatedAt(previousUpdate);
    var change = new SaveAnswersRequest(List.of(new ReportAnswerRequest(1L, "20")));
    var updated = service.saveAnswers(1L, change, authentication);

    assertEquals(1, updated.answers().size());
    assertEquals("20", updated.answers().getFirst().value());
    org.junit.jupiter.api.Assertions.assertSame(persisted, report.getAnswers().getFirst());
    org.junit.jupiter.api.Assertions.assertNotEquals(previousUpdate, persisted.getUpdatedAt());
  }

  @Test
  void rejectsAnswerForInvalidField() {
    Report report = draftReport();
    when(reportRepository.findByIdWithAnswers(1L)).thenReturn(Optional.of(report));
    when(authorizationService.canManageBethel(10L, authentication)).thenReturn(true);

    SaveAnswersRequest request = new SaveAnswersRequest(
        List.of(new ReportAnswerRequest(999L, "valor")));
    assertThrows(IllegalArgumentException.class,
        () -> service.saveAnswers(1L, request, authentication));
  }

  @Test
  void rejectsAnswersForSubmittedReport() {
    Report report = draftReport();
    report.setStatus(ReportStatus.SUBMITTED);
    when(reportRepository.findByIdWithAnswers(1L)).thenReturn(Optional.of(report));
    when(authorizationService.canManageBethel(10L, authentication)).thenReturn(true);

    SaveAnswersRequest request = new SaveAnswersRequest(List.of(new ReportAnswerRequest(1L, "42")));
    assertThrows(IllegalStateException.class,
        () -> service.saveAnswers(1L, request, authentication));
  }

  @Test
  void submitsReportWithAllRequiredFields() {
    Report report = draftReport();
    ReportAnswer answer = new ReportAnswer();
    answer.setId(1L);
    answer.setReport(report);
    answer.setField(report.getForm().getFields().get(0));
    answer.setValue("42");
    report.getAnswers().add(answer);

    when(reportRepository.findByIdWithAnswers(1L)).thenReturn(Optional.of(report));
    when(authorizationService.canManageBethel(10L, authentication)).thenReturn(true);
    saveReturnsArgument();

    var notifications = mock(NotificationService.class);
    service.setNotificationService(notifications);
    ReportResponse result = service.submit(1L, authentication);

    assertEquals(ReportStatus.SUBMITTED, result.status());
    assertNotNull(result.submittedAt());
    assertNotNull(result.updatedAt());
    org.junit.jupiter.api.Assertions.assertNotEquals(report.getCreatedAt(), result.updatedAt());
    verify(notifications).notifyReportSubmitted(report);
  }

  @Test
  void rejectsSubmitWithMissingRequiredField() {
    Report report = draftReport();
    when(reportRepository.findByIdWithAnswers(1L)).thenReturn(Optional.of(report));
    when(authorizationService.canManageBethel(10L, authentication)).thenReturn(true);

    assertThrows(IllegalStateException.class, () -> service.submit(1L, authentication));
  }

  @Test
  void reopensSubmittedReport() {
    Report report = draftReport();
    report.setStatus(ReportStatus.SUBMITTED);
    when(reportRepository.findById(1L)).thenReturn(Optional.of(report));
    saveReturnsArgument();

    LocalDateTime deadline = LocalDateTime.now().plusDays(7);
    var notifications = mock(NotificationService.class);
    service.setNotificationService(notifications);
    ReportResponse result = service.reopen(1L, new ReopenReportRequest(deadline));

    assertEquals(ReportStatus.REOPENED, result.status());
    assertNotNull(result.reopenedAt());
    assertEquals(deadline, result.reopenDeadline());
    verify(notifications).notifyReportReopened(report);
  }

  @Test
  void rejectsReopenOfDraftReport() {
    Report report = draftReport();
    when(reportRepository.findById(1L)).thenReturn(Optional.of(report));

    assertThrows(IllegalStateException.class,
        () -> service.reopen(1L, new ReopenReportRequest(LocalDateTime.now().plusDays(7))));
  }

  @Test
  void listsAllReportsForGrandeConselho() {
    when(authorizationService.isGrandeConselho(authentication)).thenReturn(true);
    when(reportRepository.findAllByOrderByCreatedAtDesc()).thenReturn(List.of(draftReport()));

    List<ReportResponse> result = service.findAll(authentication);

    assertEquals(1, result.size());
    assertEquals("Bethel 1", result.get(0).bethelName());
  }

  @Test
  void listsBethelReportsForConselho() {
    when(authorizationService.isGrandeConselho(authentication)).thenReturn(false);
    when(authorizationService.getAuthorizedBethelId(authentication)).thenReturn(10L);
    when(reportRepository.findAllByBethelIdOrderByCreatedAtDesc(10L))
        .thenReturn(List.of(draftReport()));

    List<ReportResponse> result = service.findAll(authentication);

    assertEquals(1, result.size());
  }

  @Test
  void findsReportById() {
    Report report = draftReport();
    when(reportRepository.findByIdWithAnswers(1L)).thenReturn(Optional.of(report));
    when(authorizationService.canAccessBethel(10L, authentication)).thenReturn(true);

    ReportResponse result = service.findById(1L, authentication);

    assertEquals(1L, result.id());
  }

  @Test
  void throwsWhenReportNotFound() {
    when(reportRepository.findByIdWithAnswers(99L)).thenReturn(Optional.empty());

    assertThrows(EntityNotFoundException.class, () -> service.findById(99L, authentication));
  }

  @Test
  void rejectsAccessToOtherBethelsReport() {
    Report report = draftReport();
    when(reportRepository.findByIdWithAnswers(1L)).thenReturn(Optional.of(report));
    when(authorizationService.canAccessBethel(10L, authentication)).thenReturn(false);

    assertThrows(AccessDeniedException.class, () -> service.findById(1L, authentication));
  }

  @ParameterizedTest
  @ValueSource(booleans = {false, true})
  void rejectsChangingReportWithoutOwnership(boolean submit) {
    Report report = draftReport();
    when(reportRepository.findByIdWithAnswers(1L)).thenReturn(Optional.of(report));
    when(authorizationService.canManageBethel(10L, authentication)).thenReturn(false);

    var request = new SaveAnswersRequest(List.of(new ReportAnswerRequest(1L, "42")));
    var error = assertThrows(AccessDeniedException.class, () -> {
      if (submit) {
        service.submit(1L, authentication);
      } else {
        service.saveAnswers(1L, request, authentication);
      }
    });
    assertEquals("Sem permiss\u00e3o para gerenciar este relat\u00f3rio.", error.getMessage());
    assertEquals(ReportStatus.DRAFT, report.getStatus());
    assertTrue(report.getAnswers().isEmpty());
  }

  @Test
  void rejectsReopenWithPastDeadline() {
    Report report = draftReport();
    report.setStatus(ReportStatus.SUBMITTED);
    when(reportRepository.findById(1L)).thenReturn(Optional.of(report));

    assertThrows(IllegalArgumentException.class,
        () -> service.reopen(1L, new ReopenReportRequest(LocalDateTime.now().minusDays(1))));
  }

  @Test
  void rejectsInvalidAnswerWithoutChangingReport() {
    Report report = draftReport();
    addField(report.getForm(), 2L, "Campo opcional", FormFieldType.NUMBER, false);
    when(reportRepository.findByIdWithAnswers(1L)).thenReturn(Optional.of(report));
    when(authorizationService.canManageBethel(10L, authentication)).thenReturn(true);
    var request = new SaveAnswersRequest(List.of(new ReportAnswerRequest(2L, "abc")));

    assertThrows(IllegalArgumentException.class,
        () -> service.saveAnswers(1L, request, authentication));
    assertTrue(report.getAnswers().isEmpty());
    verify(reportRepository, org.mockito.Mockito.never()).save(any());
  }

  @Test
  void preservesValidAnswersOfDifferentTypesInOneSubmission() {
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

    var answers = List.of(new ReportAnswerRequest(2L, "-0.5"),
        new ReportAnswerRequest(3L, "2024-02-29"), new ReportAnswerRequest(4L, "true"),
        new ReportAnswerRequest(5L, "FALSE"), new ReportAnswerRequest(6L, "B"));
    ReportResponse response = service.saveAnswers(1L, new SaveAnswersRequest(answers),
        authentication);

    assertEquals(answers, response.answers().stream()
        .map(answer -> new ReportAnswerRequest(answer.fieldId(), answer.value())).toList());
  }

  @ParameterizedTest
  @ValueSource(booleans = {false, true})
  void rejectsChangesWhenFormIsClosed(boolean manuallyClosed) {
    Report report = draftReport();
    if (manuallyClosed) {
      report.getForm().setStatus(FormStatus.CLOSED);
    } else {
      report.getForm().setClosingDate(LocalDate.now().minusDays(1));
    }
    when(reportRepository.findByIdWithAnswers(1L)).thenReturn(Optional.of(report));
    when(authorizationService.canManageBethel(10L, authentication)).thenReturn(true);

    var request = new SaveAnswersRequest(List.of(new ReportAnswerRequest(1L, "42")));
    assertThrows(IllegalStateException.class,
        () -> service.saveAnswers(1L, request, authentication));
    assertTrue(report.getAnswers().isEmpty());
  }

  @Test
  void rejectsDuplicateFieldIdsInRequest() {
    Report report = draftReport();
    when(reportRepository.findByIdWithAnswers(1L)).thenReturn(Optional.of(report));
    when(authorizationService.canManageBethel(10L, authentication)).thenReturn(true);

    SaveAnswersRequest request = new SaveAnswersRequest(
        List.of(new ReportAnswerRequest(1L, "10"), new ReportAnswerRequest(1L, "20")));
    assertThrows(IllegalArgumentException.class,
        () -> service.saveAnswers(1L, request, authentication));
  }

  @Test
  void savesAndSubmitsReopenedReportAfterFormClosed() {
    Report report = draftReport();
    report.setStatus(ReportStatus.REOPENED);
    report.setReopenDeadline(LocalDateTime.now().plusDays(7));
    report.getForm().setClosingDate(LocalDate.now().minusDays(1));
    when(reportRepository.findByIdWithAnswers(1L)).thenReturn(Optional.of(report));
    when(authorizationService.canManageBethel(10L, authentication)).thenReturn(true);
    saveReturnsArgument();

    var request = new SaveAnswersRequest(List.of(new ReportAnswerRequest(1L, "42")));
    ReportResponse saved = service.saveAnswers(1L, request, authentication);
    assertEquals("42", saved.answers().getFirst().value());
    ReportResponse submitted = service.submit(1L, authentication);
    assertEquals(ReportStatus.SUBMITTED, submitted.status());
    assertEquals("42", submitted.answers().getFirst().value());
  }

  @Test
  void rejectsSubmitWhenFormAlreadyClosed() {
    Report report = draftReport();
    report.getForm().setClosingDate(LocalDate.now().minusDays(1));
    ReportAnswer answer = new ReportAnswer();
    answer.setId(1L);
    answer.setReport(report);
    answer.setField(report.getForm().getFields().get(0));
    answer.setValue("42");
    report.getAnswers().add(answer);

    when(reportRepository.findByIdWithAnswers(1L)).thenReturn(Optional.of(report));
    when(authorizationService.canManageBethel(10L, authentication)).thenReturn(true);

    assertThrows(IllegalStateException.class, () -> service.submit(1L, authentication));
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
    form.setOpeningDate(LocalDate.now().minusDays(30));
    form.setClosingDate(LocalDate.now().plusDays(30));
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
