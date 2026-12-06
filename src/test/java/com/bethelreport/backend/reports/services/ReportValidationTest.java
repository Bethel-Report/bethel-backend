package com.bethelreport.backend.reports.services;

import static org.junit.jupiter.api.Assertions.*;

import com.bethelreport.backend.forms.entities.Form;
import com.bethelreport.backend.forms.entities.FormField;
import com.bethelreport.backend.forms.entities.FormFieldType;
import com.bethelreport.backend.forms.entities.FormStatus;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class ReportValidationTest {
  @Test
  void allowsPublishedFormWithoutDateBounds() {
    var form = new Form();
    form.setStatus(FormStatus.PUBLISHED);
    assertDoesNotThrow(() -> ReportValidation.requireFormOpen(form));
  }

  @Test
  void skipsTypeValidationForAbsentAndBlankAnswers() {
    var field = new FormField();
    field.setType(FormFieldType.NUMBER);
    assertAll(() -> assertDoesNotThrow(() -> ReportValidation.validateAnswerValue(field, null)),
        () -> assertDoesNotThrow(() -> ReportValidation.validateAnswerValue(field, " ")));
  }

  @ParameterizedTest
  @CsvSource({"NUMBER, abc, valor numérico", "DATE, 2026-02-30, data válida",
      "BOOLEAN, yes, verdadeiro ou falso", "SELECT, unavailable, opções disponíveis"})
  void rejectsInvalidRepresentation(FormFieldType type, String value, String expectedMessage) {
    var field = new FormField();
    field.setLabel("Resposta");
    field.setType(type);
    field.setOptions(List.of("available"));
    var failure = assertThrowsExactly(IllegalArgumentException.class,
        () -> ReportValidation.validateAnswerValue(field, value));
    assertTrue(failure.getMessage().contains(expectedMessage));
  }
}
