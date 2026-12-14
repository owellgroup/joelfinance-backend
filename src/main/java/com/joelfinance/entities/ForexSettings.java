package com.joelfinance.entities;

import com.joelfinance.enums.GrowthMethod;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;

@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "forex_settings")
public class ForexSettings extends BaseEntity {
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "account_id", nullable = false, unique = true)
    private ForexAccount account;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal dailyProfitTarget = BigDecimal.ZERO;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal dailyMaxLoss = BigDecimal.ZERO;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal weeklyProfitTarget = BigDecimal.ZERO;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal monthlyProfitTarget = BigDecimal.ZERO;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal annualProfitTarget = BigDecimal.ZERO;

    @Column(nullable = false)
    private int tradingDaysPerWeek = 5;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private GrowthMethod growthMethod = GrowthMethod.FIXED;

    @Column(nullable = false, precision = 8, scale = 4)
    private BigDecimal dailyGrowthPercent = BigDecimal.ZERO;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal ultimateTarget = new BigDecimal("1000000.00");

    @Column(nullable = false, precision = 8, scale = 2)
    private BigDecimal reinvestPercent = new BigDecimal("70.00");

    @Column(nullable = false, precision = 8, scale = 2)
    private BigDecimal savingsPercent = new BigDecimal("20.00");

    @Column(nullable = false, precision = 8, scale = 2)
    private BigDecimal withdrawalPercent = new BigDecimal("10.00");
}
