package com.joelfinance.entities;

import com.joelfinance.enums.IncomeStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "income_transactions", uniqueConstraints = @UniqueConstraint(name = "uq_income_occurrence", columnNames = {"schedule_id", "occurrence_date"}))
public class IncomeTransaction extends BaseEntity {
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private UserEntity user;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "source_id", nullable = false)
    private IncomeSource source;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "schedule_id")
    private IncomeSchedule schedule;

    @Column(nullable = false)
    private LocalDate occurrenceDate;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal amount;

    @Column(nullable = false, length = 3)
    private String currency;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private IncomeStatus status;

    @Column(nullable = false, length = 200)
    private String description;

    @Column(length = 1000)
    private String notes;

    @Column(nullable = false)
    private boolean overridden;

    private Instant confirmedAt;

    @Column(length = 64)
    private String transferRef;
}
