package com.example.bankingmanagement.dto;

import com.example.bankingmanagement.model.Designation;
import com.example.bankingmanagement.model.Permission;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.Set;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class DesignationDTO {
    private Designation code;
    private String label;
    private String description;
    private Set<Permission> defaultPermissions;
    /** Null means no limit. */
    private BigDecimal loanApprovalLimit;
    private BigDecimal claimApprovalLimit;
    private BigDecimal checkerApprovalLimit;

    public static DesignationDTO from(Designation d) {
        if (d == null) {
            return null;
        }
        return new DesignationDTO(d, d.getLabel(), d.getDescription(), d.getDefaultPermissions(),
                d.getLoanApprovalLimit(), d.getClaimApprovalLimit(), d.getCheckerApprovalLimit());
    }
}
