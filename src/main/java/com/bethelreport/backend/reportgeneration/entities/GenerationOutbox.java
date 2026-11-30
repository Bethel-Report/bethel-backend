package com.bethelreport.backend.reportgeneration.entities;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "report_generation_outbox")
@Getter
@Setter
@NoArgsConstructor
public class GenerationOutbox {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(nullable = false, updatable = false)
  private Long generationRequestId;

  @Column(nullable = false, updatable = false)
  private Long bethelId;

  @Column(nullable = false, updatable = false, length = 320)
  private String recipientEmail;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, updatable = false, length = 20)
  private com.bethelreport.backend.reportgeneration.entities.GenerationType generationType;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, updatable = false, length = 10)
  private GenerationFormat format;

  @Column(nullable = false, updatable = false)
  private LocalDate periodStart;

  @Column(nullable = false, updatable = false)
  private LocalDate periodEnd;

  @Column(nullable = false, updatable = false)
  private LocalDateTime createdAt;

  @Column(nullable = false)
  private LocalDateTime nextAttemptAt;

  @Column(nullable = false)
  private int attempts;

  @Column(nullable = false)
  private boolean published;
}
