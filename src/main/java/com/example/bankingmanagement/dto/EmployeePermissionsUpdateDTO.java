package com.example.bankingmanagement.dto;

import com.example.bankingmanagement.model.Designation;
import com.example.bankingmanagement.model.Permission;
import lombok.Data;

import java.util.Set;

@Data
public class EmployeePermissionsUpdateDTO {

    /** Leave out to keep the current permissions. */
    private Set<Permission> permissions;

    /** A new role. When given without permissions, the role's default permissions are applied. */
    private Designation designation;

    private Boolean active;
    private String department;

    /** Moves the employee to another branch. Leave out to keep the current one. */
    private Long branchId;
}
