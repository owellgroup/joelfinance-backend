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

import java.time.LocalDate;

@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "project_milestones")
public class PmMilestone extends BaseEntity {
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "project_id", nullable = false)
    private PmProject project;

    @Column(nullable = false, length = 160)
    private String name;

    @Column(length = 2000)
    private String description;

    private LocalDate targetDate;

    @Column(nullable = false, length = 30)
    private String status;

    private LocalDate completedOn;

    @Column(length = 2000)
    private String notes;
}
