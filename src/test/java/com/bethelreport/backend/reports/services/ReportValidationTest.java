package com.bethelreport.backend.reports.services;

import static org.junit.jupiter.api.Assertions.*;

import com.bethelreport.backend.forms.entities.Form;
import com.bethelreport.backend.forms.entities.FormField;
import com.bethelreport.backend.forms.entities.FormFieldType;
import com.bethelreport.backend.forms.entities.FormStatus;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ReportValidationTest {
  @Test
  void acceptsUnboundedPublishedFormAndSkipsAbsentAnswers() {
    var form = new Form();
    form.setStatus(FormStatus.PUBLISHED);
    var field = field(FormFieldType.NUMBER);
    assertAll(() -> assertDoesNotThrow(() -> ReportValidation.requireFormOpen(form)),
        () -> assertDoesNotThrow(() -> ReportValidation.validateAnswerValue(field, null)),
        () -> assertDoesNotThrow(() -> ReportValidation.validateAnswerValue(field, " ")));
  }

  @Test
  void rejectsInvalidRepresentationOfEachTypedField() {
    var invalid = Map.of(FormFieldType.NUMBER, List.of("abc", "valor numérico"), FormFieldType.DATE,
        List.of("2026-02-30", "data válida"), FormFieldType.BOOLEAN,
        List.of("yes", "verdadeiro ou falso"), FormFieldType.SELECT,
        List.of("unavailable", "opções disponíveis"));
    assertAll(invalid.entrySet().stream().map(entry -> () -> {
      var failure = assertThrowsExactly(
          IllegalArgumentException.class, () -> ReportValidation
              .validateAnswerValue(field(entry.getKey()), entry.getValue().get(0)),
          entry.getKey().name());
      assertTrue(failure.getMessage().contains(entry.getValue().get(1)), failure.getMessage());
    }));
  }

  private FormField field(FormFieldType type) {
    var field = new FormField();
    field.setLabel("Resposta");
    field.setType(type);
    field.setOptions(List.of("available"));
    return field;
  }
}
