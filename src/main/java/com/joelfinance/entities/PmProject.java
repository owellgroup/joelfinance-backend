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
@Table(name = "projects")
public class PmProject extends BaseEntity {
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private UserEntity user;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "category_id")
    private PmCategory category;

    @Column(nullable = false, length = 160)
    private String name;

    @Column(length = 4000)
    private String description;

    @Column(nullable = false, length = 16)
    private String color = "#FF8A00";

    @Column(nullable = false, length = 60)
    private String icon = "folder";

    private LocalDate startDate;
    private LocalDate deadline;

    @Column(nullable = false, length = 20)
    private String priority;

    @Column(nullable = false, length = 30)
    private String status;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal estimatedBudget = BigDecimal.ZERO;

    @Column(nullable = false, length = 3)
    private String currency = "NAD";

    @Column(length = 4000)
    private String notes;

    @Column(length = 4000)
    private String objectives;

    @Column(nullable = false)
    private boolean archived;
}
