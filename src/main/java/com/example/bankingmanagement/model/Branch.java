package com.example.bankingmanagement.model;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * A branch of the bank. Every customer has a home branch and every employee works in one branch.
 * Everything a customer has (accounts, loans, cards, requests) belongs to the customer's home branch,
 * so nothing else stores a branch of its own.
 */
@Entity
@Table(name = "branches")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class Branch {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 100)
    private String name;

    @Column(nullable = false, length = 100)
    private String city;

    private String address;

    @Column(nullable = false, unique = true, length = 11)
    private String ifscCode;

    /** A closed branch takes no new customers or employees. */
    @Column(nullable = false)
    private boolean active = true;

    @Column(nullable = false)
    private LocalDateTime createdAt;
}
