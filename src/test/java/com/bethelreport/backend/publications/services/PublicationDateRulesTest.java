package com.bethelreport.backend.publications.services;

import static com.bethelreport.backend.publications.services.PublicationFixtures.CREATED;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrowsExactly;

import com.bethelreport.backend.publications.dtos.PublicationRequest;
import com.bethelreport.backend.publications.entities.PublicationAudience;
import com.bethelreport.backend.publications.entities.PublicationType;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class PublicationDateRulesTest {
  @ParameterizedTest
  @CsvSource({"ACTIVITY, false, true, 1, Atividade exige data de realização.",
      "ANNOUNCEMENT, true, true, 1, Data de realização é exclusiva de atividades.",
      "ANNOUNCEMENT, false, false, 1, Comunicado exige início e fim da exibição.",
      "ANNOUNCEMENT, false, true, , Comunicado exige início e fim da exibição.",
      "ACTIVITY, true, false, 1, Fim da exibição deve ser posterior ao início.",
      "ANNOUNCEMENT, false, true, 0, Fim da exibição deve ser posterior ao início."})
  void rejectsInvalidActivityDateOrDisplayWindow(PublicationType type, boolean dated,
      boolean hasStart, Integer endMinutes, String message) {
    var request = new PublicationRequest("Title", "Content", type,
        dated ? CREATED.toLocalDate() : null, null, PublicationAudience.ALL_BETHELS, null, null,
        hasStart ? CREATED : null, endMinutes == null ? null : CREATED.plusMinutes(endMinutes));
    assertEquals(message, assertThrowsExactly(IllegalArgumentException.class,
        () -> new PublicationDateRules().validate(request)).getMessage());
  }
}
