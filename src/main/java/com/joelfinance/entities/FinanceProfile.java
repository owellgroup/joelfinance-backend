package com.joelfinance.entities;

import com.joelfinance.enums.Frequency;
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
@Table(name = "finance_profiles")
public class FinanceProfile extends BaseEntity {
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, unique = true)
    private UserEntity user;

    @Column(nullable = false, length = 3)
    private String currency = "NAD";

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal monthlyIncome = BigDecimal.ZERO;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private Frequency frequency = Frequency.MONTHLY;

    private Integer paymentDay;
    private Integer secondPaymentDay;

    @Column(nullable = false)
    private boolean isFixed = true;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal pocketMoneyMonthly = BigDecimal.ZERO;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal monthlySavings = BigDecimal.ZERO;

    @Column(nullable = false)
    private boolean setupCompleted;

    @Column(nullable = false)
    private boolean autoConfirmIncome;
}
