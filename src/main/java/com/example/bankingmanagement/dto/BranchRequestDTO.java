package com.example.bankingmanagement.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class BranchRequestDTO {

    @NotBlank(message = "Branch name is required")
    @Size(max = 100, message = "Branch name can have at most 100 characters")
    private String name;

    @NotBlank(message = "City is required")
    @Size(max = 100, message = "City can have at most 100 characters")
    private String city;

    @Size(max = 255, message = "Address can have at most 255 characters")
    private String address;

    @NotBlank(message = "IFSC code is required")
    @Pattern(regexp = "^NOVA0[A-Z0-9]{6}$", message = "IFSC must be NOVA0 followed by 6 letters or digits, e.g. NOVA0001002")
    private String ifscCode;

    /** Leave out to keep the current value. A new branch starts open. */
    private Boolean active;
}
