package com.example.bankingmanagement.dto;

import com.example.bankingmanagement.model.Designation;
import com.example.bankingmanagement.model.Permission;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.Set;

@Data
public class EmployeeRequestDTO {

    @NotBlank(message = "Full name is required")
    private String fullName;

    @Email(message = "Enter a valid email")
    @NotBlank(message = "Email is required")
    private String email;

    @NotBlank(message = "Password is required")
    @Size(min = 6, message = "Password must be at least 6 characters")
    private String password;

    @NotBlank(message = "Department is required")
    private String department;

    @NotNull(message = "Pick the employee's role")
    private Designation designation;

    /** The branch they work in. May be left out only while the bank has a single open branch. */
    private Long branchId;

    /** Leave empty to give the role's default permissions. */
    private Set<Permission> permissions;
}
