package com.bethelreport.backend.transactions.controllers;

import static org.springframework.format.annotation.DateTimeFormat.ISO.DATE;

import com.bethelreport.backend.security.annotations.GrandeConselhoOnly;
import com.bethelreport.backend.transactions.dtos.TransactionOverview;
import com.bethelreport.backend.transactions.entities.TransactionType;
import com.bethelreport.backend.transactions.services.TransactionService;
import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class TransactionOverviewController {
  private final TransactionService service;

  public TransactionOverviewController(TransactionService service) {
    this.service = service;
  }

  @GrandeConselhoOnly
  @GetMapping("/api/transactions/overview")
  public TransactionOverview overview(@RequestParam(required = false) TransactionType type,
      @RequestParam(required = false) @DateTimeFormat(iso = DATE) LocalDate startDate,
      @RequestParam(required = false) @DateTimeFormat(iso = DATE) LocalDate endDate,
      @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
    return service.overview(type, startDate, endDate, page, size);
  }
}
