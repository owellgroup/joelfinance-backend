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

@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "forex_projection_scenarios")
public class ForexProjectionScenario extends BaseEntity {
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "account_id", nullable = false)
    private ForexAccount account;

    @Column(nullable = false, length = 120)
    private String name;

    @Column(nullable = false, length = 32)
    private String scenarioType;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal startingBalance;

    @Column(nullable = false, precision = 8, scale = 4)
    private BigDecimal dailyPercent = BigDecimal.ZERO;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal fixedDailyProfit = BigDecimal.ZERO;

    @Column(nullable = false)
    private int tradingDaysPerWeek = 5;

    @Column(nullable = false)
    private int expectedLosingDaysPerMonth;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal averageLosingAmount = BigDecimal.ZERO;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal monthlyDeposits = BigDecimal.ZERO;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal monthlyWithdrawals = BigDecimal.ZERO;

    @Column(nullable = false)
    private boolean compounding;

    @Column(length = 1000)
    private String notes;
}
