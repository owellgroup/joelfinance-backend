package com.joelfinance.entities;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;

@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "financial_monthly_summaries", uniqueConstraints = @UniqueConstraint(name = "uq_monthly_summary", columnNames = {"user_id", "year", "month"}))
public class FinancialMonthlySummary extends BaseEntity {
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private UserEntity user;

    @Column(nullable = false)
    private int year;

    @Column(nullable = false)
    private int month;

    @Column(nullable = false, length = 3)
    private String currency;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal totalExpectedIncome;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal totalReceivedIncome;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal totalPaidExpenses;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal totalCommittedUnpaid;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal pocketAllocated;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal pocketSpent;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal savingsAllocated;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal savingsConfirmed;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal unallocated;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal actualCash;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal projectedRemaining;
}
