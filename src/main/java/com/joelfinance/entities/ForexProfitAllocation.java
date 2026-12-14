package com.joelfinance.entities;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;

@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "forex_profit_allocations")
public class ForexProfitAllocation extends BaseEntity {
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "account_id", nullable = false)
    private ForexAccount account;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal totalProfit;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal reinvestedAmount;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal savingsAmount;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal withdrawalAmount;

    @Column(nullable = false)
    private LocalDate periodStart;

    @Column(nullable = false)
    private LocalDate periodEnd;

    @Column(nullable = false)
    private boolean confirmed = true;

    @Column(length = 1000)
    private String notes;
}
