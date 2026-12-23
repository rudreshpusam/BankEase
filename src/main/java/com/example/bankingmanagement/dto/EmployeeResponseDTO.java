package com.example.bankingmanagement.dto;

import com.example.bankingmanagement.model.Permission;
import com.example.bankingmanagement.model.Role;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.Set;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class EmployeeResponseDTO {
    private Long id;
    private String employeeCode;
    private String fullName;
    private String email;
    private String department;
    private Role role;
    private DesignationDTO designation;
    private boolean active;
    private Set<Permission> permissions;
    private LocalDateTime createdAt;
    private Long branchId;
    private String branchName;
}
