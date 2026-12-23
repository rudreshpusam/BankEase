package com.example.bankingmanagement.controller;

import com.example.bankingmanagement.dto.CustomerBranchDTO;
import com.example.bankingmanagement.dto.CustomerRequestDTO;
import com.example.bankingmanagement.dto.CustomerResponseDTO;
import com.example.bankingmanagement.dto.CustomerUpdateDTO;
import com.example.bankingmanagement.dto.PagedResponseDTO;
import com.example.bankingmanagement.service.CustomerService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/customers")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Customers", description = "Customer management APIs (Admin for full CRUD, Customer for own profile)")
public class CustomerController {

    private final CustomerService customerService;

    @PostMapping
    @Operation(summary = "Create a new customer (Admin)")
    public ResponseEntity<CustomerResponseDTO> createCustomer(@Valid @RequestBody CustomerRequestDTO request) {
        return new ResponseEntity<>(customerService.addCustomer(request), HttpStatus.CREATED);
    }

    @GetMapping
    @Operation(summary = "Get paginated list of customers (Admin)")
    public ResponseEntity<PagedResponseDTO<CustomerResponseDTO>> getAllCustomers(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(defaultValue = "id") String sortBy,
            @RequestParam(defaultValue = "asc") String sortDir
    ) {
        return ResponseEntity.ok(customerService.getAllCustomers(page, size, sortBy, sortDir));
    }

    @GetMapping("/me")
    @Operation(summary = "Get the currently logged-in customer's profile")
    public ResponseEntity<CustomerResponseDTO> getMyProfile() {
        return ResponseEntity.ok(customerService.getMyProfile());
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get customer by ID (Admin)")
    public ResponseEntity<CustomerResponseDTO> getCustomerById(@PathVariable Long id) {
        return ResponseEntity.ok(customerService.getCustomerById(id));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Update customer details (Admin)")
    public ResponseEntity<CustomerResponseDTO> updateCustomer(
            @PathVariable Long id,
            @Valid @RequestBody CustomerUpdateDTO request
    ) {
        return ResponseEntity.ok(customerService.updateCustomer(id, request));
    }

    @PatchMapping("/{id}/branch")
    @Operation(summary = "Move a customer to another branch (employees of the current home branch)")
    public ResponseEntity<CustomerResponseDTO> moveToBranch(@PathVariable Long id, @Valid @RequestBody CustomerBranchDTO request) {
        return ResponseEntity.ok(customerService.moveToBranch(id, request.getBranchId()));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Delete a customer (Admin)")
    public ResponseEntity<Void> deleteCustomer(@PathVariable Long id) {
        customerService.deleteCustomer(id);
        return ResponseEntity.noContent().build();
    }
}
