package com.bethelreport.backend.forms.services;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bethelreport.backend.forms.dtos.CloneFormRequest;
import com.bethelreport.backend.forms.dtos.CreateFormRequest;
import com.bethelreport.backend.forms.dtos.FormFieldRequest;
import com.bethelreport.backend.forms.dtos.FormFieldResponse;
import com.bethelreport.backend.notifications.services.NotificationService;
import com.bethelreport.backend.forms.dtos.FormResponse;
import com.bethelreport.backend.forms.dtos.UpdateFormRequest;
import com.bethelreport.backend.forms.entities.Form;
import com.bethelreport.backend.forms.entities.FormField;
import com.bethelreport.backend.forms.entities.FormFieldType;
import com.bethelreport.backend.forms.entities.FormStatus;
import com.bethelreport.backend.forms.mappers.FormMapper;
import com.bethelreport.backend.forms.repositories.FormRepository;
import com.bethelreport.backend.pagination.Pagination;
import org.springframework.data.domain.PageImpl;
import jakarta.persistence.EntityNotFoundException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.ParameterizedTest;
import org.mapstruct.factory.Mappers;

class FormServiceTest {
  private FormRepository repository;
  private FormMapper mapper;
  private FormService service;

  @BeforeEach
  void setUp() {
    repository = mock(FormRepository.class);
    mapper = Mappers.getMapper(FormMapper.class);
    service = new FormService(repository, mapper);
  }

  @Test
  void createsDraftWithCompleteFieldConfiguration() {
    saveReturnsArgument();
    FormFieldRequest field = new FormFieldRequest("Categoria", FormFieldType.SELECT, true,
        "Atividades", "category", true, "{}", 1, List.of("A", "B"));
    var request = new CreateFormRequest("Form", null, 2026, LocalDate.of(2026, 1, 1),
        LocalDate.of(2026, 1, 2), List.of(field));

    FormResponse result = service.create(request);

    assertEquals("Form", result.name());
    assertEquals(2026, result.referenceYear());
    assertEquals(FormStatus.DRAFT, result.status());
    assertNotNull(result.createdAt());
    assertEquals(List.of(new FormFieldResponse(null, "Categoria", FormFieldType.SELECT, true,
        "Atividades", "category", true, "{}", 1, List.of("A", "B"))), result.fields());

    var saved = org.mockito.ArgumentCaptor.forClass(Form.class);
    verify(repository).save(saved.capture());
    when(repository.findById(result.id())).thenReturn(Optional.of(saved.getValue()));
    assertEquals(result, service.findById(result.id()));
    var page = Pagination.request(0, 20);
    when(repository.findAllByOrderByReferenceYearDescIdDesc(page))
        .thenReturn(new PageImpl<>(List.of(saved.getValue()), page, 1));
    assertEquals(List.of(result), service.findAll(page).getContent());
    assertThrows(EntityNotFoundException.class, () -> service.findById(99L));
  }

  @Test
  void listsPublishedFormsWithInclusiveResponseWindows() {
    LocalDate today = LocalDate.now();
    var pageable = Pagination.request(0, 20);
    var forms = List.of(publishedForm(1L, null, today.plusDays(1)),
        publishedForm(2L, today.minusDays(1), null),
        publishedForm(3L, today.plusDays(1), today.plusDays(2)),
        publishedForm(4L, today, today.plusDays(1)), publishedForm(5L, today.minusDays(1), today),
        publishedForm(6L, today.minusDays(2), today.minusDays(1)));
    when(repository.findByStatusAndActiveTrueOrderByReferenceYearDescIdDesc(FormStatus.PUBLISHED,
        pageable)).thenReturn(new PageImpl<>(forms, pageable, forms.size()));

    var statuses = service.findPublished(pageable)
        .map(form -> Map.entry(form.id(), form.openForResponses())).getContent();
    assertEquals(List.of(Map.entry(1L, false), Map.entry(2L, false), Map.entry(3L, false),
        Map.entry(4L, true), Map.entry(5L, true), Map.entry(6L, false)), statuses);
  }

  @Test
  void rejectsClosingDateEqualToOpeningDate() {
    LocalDate opening = LocalDate.of(2026, 6, 1);
    CreateFormRequest request = new CreateFormRequest("Formulário", null, 2026, opening, opening,
        List.of(fieldRequest()));
    assertThrows(IllegalArgumentException.class, () -> service.create(request));
  }

  @Test
  void rejectsSelectFieldWithoutOptions() {
    FormFieldRequest selectField = new FormFieldRequest("Categoria", FormFieldType.SELECT, true,
        null, null, null, null, 1, null);
    CreateFormRequest request = new CreateFormRequest("Formulário", null, 2026, null, null,
        List.of(selectField));
    assertThrows(IllegalArgumentException.class, () -> service.create(request));
  }

  @Test
  void updatesDraftForm() {
    Form existing = draftForm(1L);
    addField(existing, "Campo substituído", FormFieldType.NUMBER);
    when(repository.findById(1L)).thenReturn(Optional.of(existing));
    saveReturnsArgument();

    UpdateFormRequest request = new UpdateFormRequest("Nome Atualizado", "Descrição", 2026,
        LocalDate.of(2026, 2, 1), LocalDate.of(2026, 4, 30),
        List.of(new FormFieldRequest("Campo Novo", FormFieldType.TEXT, false, null, null, null,
            null, 1, null)));

    FormResponse result = service.update(1L, request);
    assertEquals("Nome Atualizado", result.name());
    assertEquals(List.of(new FormFieldResponse(null, "Campo Novo", FormFieldType.TEXT, false, null,
        null, false, null, 1, List.of())), result.fields());
  }

  @ParameterizedTest
  @EnumSource(value = FormStatus.class, names = {"PUBLISHED", "CLOSED"})
  void rejectsUpdatingFormsThatAreNotDrafts(FormStatus status) {
    Form form = draftForm(1L);
    form.setStatus(status);
    when(repository.findById(1L)).thenReturn(Optional.of(form));

    UpdateFormRequest request = new UpdateFormRequest("Novo Nome", null, 2026, null, null,
        List.of(fieldRequest()));
    assertThrows(IllegalStateException.class, () -> service.update(1L, request), status.name());
  }

  @Test
  void publishesAndClosesForm() {
    Form form = draftForm(1L);
    form.setOpeningDate(LocalDate.of(2026, 1, 1));
    form.setClosingDate(LocalDate.of(2026, 3, 31));
    addField(form, "Campo 1", FormFieldType.TEXT);
    when(repository.findById(1L)).thenReturn(Optional.of(form));
    saveReturnsArgument();

    var notifications = org.mockito.Mockito.mock(NotificationService.class);
    service.setNotificationService(notifications);
    FormResponse result = service.publish(1L);
    assertEquals(FormStatus.PUBLISHED, result.status());
    var duplicate = assertThrows(IllegalStateException.class, () -> service.publish(1L));
    assertEquals("Formulário publicado ou encerrado não pode ser alterado.",
        duplicate.getMessage());
    assertEquals(FormStatus.CLOSED, service.close(1L).status());
    verify(notifications).notifyFormPublished(form);
  }

  @ParameterizedTest
  @org.junit.jupiter.params.provider.CsvSource({
      "false, true, true, Formulário deve possuir ao menos um campo para ser publicado.",
      "true, false, true, Formulário deve possuir datas de abertura e encerramento para ser publicado.",
      "true, true, false, Formulário deve possuir datas de abertura e encerramento para ser publicado."})
  void rejectsPublishingBeforeAllRequirementsAreMet(boolean hasField, boolean hasOpening,
      boolean hasClosing, String expectedMessage) {
    Form form = draftForm(1L);
    if (hasField) {
      addField(form, "Campo 1", FormFieldType.TEXT);
    }
    form.setOpeningDate(hasOpening ? LocalDate.of(2026, 1, 1) : null);
    form.setClosingDate(hasClosing ? LocalDate.of(2026, 3, 31) : null);
    when(repository.findById(1L)).thenReturn(Optional.of(form));

    var error = assertThrows(IllegalStateException.class, () -> service.publish(1L));
    assertEquals(expectedMessage, error.getMessage());
    assertEquals(FormStatus.DRAFT, form.getStatus());
  }

  @Test
  void rejectsClosingDraftForm() {
    Form form = draftForm(1L);
    when(repository.findById(1L)).thenReturn(Optional.of(form));

    assertThrows(IllegalStateException.class, () -> service.close(1L));
  }

  @Test
  void clonesFormWithFields() {
    Form source = draftForm(1L);
    source.setDescription("Descrição original");
    addField(source, "Categoria", FormFieldType.SELECT);
    FormField field = source.getFields().getFirst();
    field.setSection("Atividades");
    field.setKey("category");
    field.setFinancial(true);
    field.setValidationRules("{}");
    field.setDisplayOrder(4);
    field.setOptions(new ArrayList<>(List.of("A", "B")));
    when(repository.findById(1L)).thenReturn(Optional.of(source));
    saveReturnsArgument();

    CloneFormRequest request = new CloneFormRequest("Relatório 2027", 2027,
        LocalDate.of(2027, 1, 1), LocalDate.of(2027, 3, 31));
    FormResponse result = service.clone(1L, request);

    assertEquals("Relatório 2027", result.name());
    assertEquals(2027, result.referenceYear());
    assertEquals(FormStatus.DRAFT, result.status());
    assertEquals(1L, result.clonedFromId());
    assertEquals("Descrição original", result.description());
    assertEquals(List.of(new FormFieldResponse(null, "Categoria", FormFieldType.SELECT, true,
        "Atividades", "category", true, "{}", 4, List.of("A", "B"))), result.fields());
  }

  private FormFieldRequest fieldRequest() {
    return new FormFieldRequest("Reuniões realizadas", FormFieldType.NUMBER, true, null, null, null,
        null, 1, null);
  }

  private Form publishedForm(Long id, LocalDate opening, LocalDate closing) {
    Form form = draftForm(id);
    form.setStatus(FormStatus.PUBLISHED);
    form.setOpeningDate(opening);
    form.setClosingDate(closing);
    return form;
  }

  private Form draftForm(Long id) {
    Form form = new Form();
    form.setId(id);
    form.setName("Relatório Anual 2026");
    form.setReferenceYear(2026);
    form.setStatus(FormStatus.DRAFT);
    return form;
  }

  private void addField(Form form, String label, FormFieldType type) {
    FormField field = new FormField();
    field.setId((long) (form.getFields().size() + 1));
    field.setForm(form);
    field.setLabel(label);
    field.setType(type);
    field.setRequired(true);
    field.setDisplayOrder(form.getFields().size() + 1);
    field.setOptions(new ArrayList<>());
    form.getFields().add(field);
  }

  private void saveReturnsArgument() {
    when(repository.save(any(Form.class))).thenAnswer(inv -> {
      Form f = inv.getArgument(0);
      if (f.getId() == null) {
        f.setId(1L);
      }
      return f;
    });
  }
}
