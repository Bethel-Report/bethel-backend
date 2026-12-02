package com.bethelreport.backend.transactions.repositories;

import java.math.BigDecimal;

public record TransactionTotals(BigDecimal income, BigDecimal expenses) {
}
