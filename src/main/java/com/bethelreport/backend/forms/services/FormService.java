package com.bethelreport.backend.forms.services;

import com.bethelreport.backend.forms.dtos.CloneFormRequest;
import com.bethelreport.backend.forms.dtos.CreateFormRequest;
import com.bethelreport.backend.forms.dtos.FormFieldRequest;
import com.bethelreport.backend.forms.dtos.FormResponse;
import com.bethelreport.backend.forms.dtos.PublishedFormDetailsResponse;
import com.bethelreport.backend.forms.dtos.PublishedFormResponse;
import com.bethelreport.backend.forms.dtos.UpdateFormRequest;
import com.bethelreport.backend.forms.entities.Form;
import com.bethelreport.backend.forms.entities.FormField;
import com.bethelreport.backend.forms.entities.FormFieldType;
import com.bethelreport.backend.forms.entities.FormStatus;
import com.bethelreport.backend.forms.mappers.FormMapper;
import com.bethelreport.backend.forms.repositories.FormRepository;
import com.bethelreport.backend.notifications.services.NotificationService;
import jakarta.persistence.EntityNotFoundException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class FormService {
  private final FormRepository formRepository;
  private final FormMapper formMapper;
  private NotificationService notificationService;

  public FormService(FormRepository formRepository, FormMapper formMapper) {
    this.formRepository = formRepository;
    this.formMapper = formMapper;
  }

  @Autowired(required = false)
  public void setNotificationService(NotificationService notificationService) {
    this.notificationService = notificationService;
  }

  public Page<FormResponse> findAll(Pageable pageable) {
    return formRepository.findAllByOrderByReferenceYearDescIdDesc(pageable)
        .map(formMapper::toResponse);
  }

  public Page<PublishedFormResponse> findPublished(Pageable pageable) {
    LocalDate today = LocalDate.now();
    return formRepository
        .findByStatusAndActiveTrueOrderByReferenceYearDescIdDesc(FormStatus.PUBLISHED, pageable)
        .map(form -> toPublishedForm(form, today));
  }

  public PublishedFormDetailsResponse findPublishedById(Long id) {
    Form form = formRepository.findByIdAndStatusAndActiveTrue(id, FormStatus.PUBLISHED)
        .orElseThrow(() -> new EntityNotFoundException("Formulário publicado não encontrado."));
    return new PublishedFormDetailsResponse(toPublishedForm(form, LocalDate.now()),
        formMapper.toResponse(form).fields());
  }

  private PublishedFormResponse toPublishedForm(Form form, LocalDate today) {
    LocalDate openingDate = form.getOpeningDate();
    LocalDate closingDate = form.getClosingDate();
    boolean openForResponses = openingDate != null && closingDate != null
        && !today.isBefore(openingDate) && !today.isAfter(closingDate);
    return new PublishedFormResponse(form.getId(), form.getName(), form.getDescription(),
        form.getReferenceYear(), openingDate, closingDate, openForResponses);
  }

  public FormResponse findById(Long id) {
    return formMapper.toResponse(findOrThrow(id));
  }

  @Transactional
  public FormResponse create(CreateFormRequest request) {
    validateDates(request.openingDate(), request.closingDate());
    validateFields(request.fields());

    Form form = formMapper.toEntity(request);
    form.setStatus(FormStatus.DRAFT);
    form.setCreatedAt(LocalDateTime.now());
    form.setUpdatedAt(LocalDateTime.now());
    addFields(form, request.fields());

    return formMapper.toResponse(formRepository.save(form));
  }

  @Transactional
  public FormResponse update(Long id, UpdateFormRequest request) {
    Form form = findOrThrow(id);
    requireDraft(form);
    validateDates(request.openingDate(), request.closingDate());
    validateFields(request.fields());

    formMapper.updateEntity(request, form);
    form.setUpdatedAt(LocalDateTime.now());
    form.getFields().clear();
    addFields(form, request.fields());

    return formMapper.toResponse(formRepository.save(form));
  }

  @Transactional
  public FormResponse publish(Long id) {
    Form form = findOrThrow(id);
    requireDraft(form);
    if (form.getFields().isEmpty()) {
      throw new IllegalStateException(
          "Formulário deve possuir ao menos um campo para ser publicado.");
    }
    if (form.getOpeningDate() == null || form.getClosingDate() == null) {
      throw new IllegalStateException(
          "Formulário deve possuir datas de abertura e encerramento para ser publicado.");
    }

    form.setStatus(FormStatus.PUBLISHED);
    form.setUpdatedAt(LocalDateTime.now());
    Form published = formRepository.save(form);
    if (notificationService != null) {
      notificationService.notifyFormPublished(published);
    }
    return formMapper.toResponse(published);
  }

  @Transactional
  public FormResponse close(Long id) {
    Form form = findOrThrow(id);
    if (form.getStatus() != FormStatus.PUBLISHED) {
      throw new IllegalStateException("Somente formulários publicados podem ser encerrados.");
    }

    form.setStatus(FormStatus.CLOSED);
    form.setUpdatedAt(LocalDateTime.now());
    return formMapper.toResponse(formRepository.save(form));
  }

  @Transactional
  public FormResponse clone(Long id, CloneFormRequest request) {
    Form source = findOrThrow(id);
    validateDates(request.openingDate(), request.closingDate());

    Form clone = new Form();
    clone.setName(request.name());
    clone.setDescription(source.getDescription());
    clone.setReferenceYear(request.referenceYear());
    clone.setStatus(FormStatus.DRAFT);
    clone.setOpeningDate(request.openingDate());
    clone.setClosingDate(request.closingDate());
    clone.setClonedFromId(source.getId());
    clone.setCreatedAt(LocalDateTime.now());
    clone.setUpdatedAt(LocalDateTime.now());

    source.getFields().stream().map(sf -> cloneField(sf, clone)).forEach(clone.getFields()::add);

    return formMapper.toResponse(formRepository.save(clone));
  }

  private Form findOrThrow(Long id) {
    return formRepository.findById(id)
        .orElseThrow(() -> new EntityNotFoundException("Formulário não encontrado."));
  }

  private void requireDraft(Form form) {
    if (form.getStatus() != FormStatus.DRAFT) {
      throw new IllegalStateException("Formulário publicado ou encerrado não pode ser alterado.");
    }
  }

  private void validateDates(LocalDate opening, LocalDate closing) {
    if (opening != null && closing != null && !closing.isAfter(opening)) {
      throw new IllegalArgumentException(
          "A data de encerramento deve ser posterior à data de abertura.");
    }
  }

  private void validateFields(List<FormFieldRequest> fields) {
    for (FormFieldRequest field : fields) {
      if (field.type() == FormFieldType.SELECT
          && (field.options() == null || field.options().isEmpty())) {
        throw new IllegalArgumentException("Campo do tipo SELECT deve possuir ao menos uma opção.");
      }
    }
  }

  private void addFields(Form form, List<FormFieldRequest> fieldRequests) {
    fieldRequests.stream().map(r -> toField(r, form)).forEach(form.getFields()::add);
  }

  private FormField toField(FormFieldRequest request, Form form) {
    FormField field = new FormField();
    field.setForm(form);
    field.setLabel(request.label());
    field.setType(request.type());
    field.setRequired(request.required());
    field.setSection(request.section());
    field.setKey(request.key());
    field.setFinancial(request.financial() != null && request.financial());
    field.setValidationRules(request.validationRules());
    field.setDisplayOrder(request.displayOrder());
    if (request.options() != null) {
      field.setOptions(new ArrayList<>(request.options()));
    }
    return field;
  }

  private FormField cloneField(FormField source, Form target) {
    FormField field = new FormField();
    field.setForm(target);
    field.setLabel(source.getLabel());
    field.setType(source.getType());
    field.setRequired(source.isRequired());
    field.setSection(source.getSection());
    field.setKey(source.getKey());
    field.setFinancial(source.isFinancial());
    field.setValidationRules(source.getValidationRules());
    field.setDisplayOrder(source.getDisplayOrder());
    if (source.getOptions() != null && !source.getOptions().isEmpty()) {
      field.setOptions(new ArrayList<>(source.getOptions()));
    }
    return field;
  }
}
