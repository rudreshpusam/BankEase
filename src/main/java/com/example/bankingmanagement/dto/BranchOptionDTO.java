package com.example.bankingmanagement.dto;

import com.example.bankingmanagement.model.Branch;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** An open branch to choose from. Shown to people who haven't signed in, so it holds public details only. */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class BranchOptionDTO {
    private Long id;
    private String name;
    private String city;
    private String address;
    private String ifscCode;

    public static BranchOptionDTO from(Branch b) {
        return new BranchOptionDTO(b.getId(), b.getName(), b.getCity(), b.getAddress(), b.getIfscCode());
    }
}
