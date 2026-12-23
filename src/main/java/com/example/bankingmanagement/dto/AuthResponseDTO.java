package com.example.bankingmanagement.dto;

import com.example.bankingmanagement.model.Permission;
import com.example.bankingmanagement.model.Role;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Set;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class AuthResponseDTO {
    private String token;
    private String tokenType;
    private String email;
    private Role role;
    private Long customerId;
    private String fullName;
    private Set<Permission> permissions;
    private boolean twoFactorEnabled;
    /** Employee's role and approval limits. Null for admins and customers. */
    private DesignationDTO designation;

    /** The branch an employee works in. Null for admins and customers. */
    private String branchName;
}
