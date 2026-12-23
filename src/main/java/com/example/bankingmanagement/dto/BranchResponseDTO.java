package com.example.bankingmanagement.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/** A branch as the admin sees it. */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class BranchResponseDTO {
    private Long id;
    private String name;
    private String city;
    private String address;
    private String ifscCode;
    private boolean active;
    private long customerCount;
    private long employeeCount;
    /** Branch Managers who can sign in. Without one, nobody can approve amounts above the staff limits. */
    private List<String> managerNames;
}
