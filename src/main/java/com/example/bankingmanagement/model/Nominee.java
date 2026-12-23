package com.example.bankingmanagement.model;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Table(name = "nominees")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class Nominee {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "customer_id", nullable = false)
    private Customer customer;

    @Column(nullable = false)
    private String assetType; // ACCOUNT, FIXED_DEPOSIT, INSURANCE

    @Column(nullable = false)
    private String assetReference;

    @Column(nullable = false)
    private String nomineeName;

    @Column(nullable = false)
    private String relationship;

    private LocalDate dateOfBirth;

    @Column(nullable = false)
    private Integer sharePercentage = 100;

    @Column(nullable = false)
    private LocalDateTime createdAt;
}
