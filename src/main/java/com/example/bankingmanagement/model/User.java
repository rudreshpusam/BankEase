package com.example.bankingmanagement.model;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.Set;

@Entity
@Table(name = "users")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String email;

    @Column(nullable = false)
    private String password;

    private String fullName;

    private String employeeCode;

    private String department;

    /** Job role of an employee. Null for admins and customers. */
    @Enumerated(EnumType.STRING)
    @Column(length = 40)
    private Designation designation;

    /** The branch an employee works in. Null for admins, who manage every branch, and for customers. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "branch_id")
    @lombok.ToString.Exclude
    @lombok.EqualsAndHashCode.Exclude
    private Branch branch;

    @Column(nullable = false)
    private boolean active = true;

    @Column(nullable = false)
    private boolean twoFactorEnabled = false;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Role role;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "user_permissions", joinColumns = @JoinColumn(name = "user_id"))
    @Enumerated(EnumType.STRING)
    @Column(name = "permission")
    private Set<Permission> permissions = new HashSet<>();

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "customer_id", unique = true)
    private Customer customer;

    private LocalDateTime createdAt;

    /** Set when the password changes or the account is switched off. Tokens issued before this stop working. */
    private LocalDateTime credentialsChangedAt;
}
