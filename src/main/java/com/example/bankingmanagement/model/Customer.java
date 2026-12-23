package com.example.bankingmanagement.model;

import java.time.LocalDate;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.ToString;


@Entity
@Table(name ="customers")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class Customer 
{
   @Id@GeneratedValue(strategy=GenerationType.IDENTITY)
   private Long id;

   @NotBlank(message="Full name is required")
   private String fullName;

   @Email(message="Enter a valid Email")
   @NotBlank(message="Email is required")
   @Column(unique=true)
   private String email;

   @NotBlank(message = "Phone number is required")
   @Pattern(regexp = "^[0-9]{10}$", message="Phone number must be 10 digit")
   @Column(unique = true)
   private String phone;

   @NotBlank(message="Address is required")
   private String address;

   private LocalDate dateOfBirth;

   @NotBlank(message="Pan is required")
   @Column(unique = true)
   private String panNumber;

   private LocalDate createdAt;

   /** Only this branch's employees can see and serve the customer. */
   @NotNull(message="Home branch is required")
   @ManyToOne(fetch = FetchType.LAZY, optional = false)
   @JoinColumn(name = "branch_id", nullable = false)
   @ToString.Exclude
   @EqualsAndHashCode.Exclude
   private Branch homeBranch;


}
