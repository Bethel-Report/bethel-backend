package com.bethelreport.backend.transactions.dtos;

import java.math.BigDecimal;
import java.util.List;

public record TransactionOverview(BigDecimal totalIncome, BigDecimal totalExpenses,
    List<TransactionResponse> content, int number, int size, long totalElements, int totalPages) {
}
