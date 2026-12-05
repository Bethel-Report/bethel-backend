package com.bethelreport.backend.reportgeneration.repositories;

import com.bethelreport.backend.reportgeneration.entities.GenerationOutbox;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface GenerationOutboxRepository extends JpaRepository<GenerationOutbox, Long> {
  List<GenerationOutbox> findTop50ByPublishedFalseAndNextAttemptAtLessThanEqualOrderByIdAsc(
      LocalDateTime now);
}
