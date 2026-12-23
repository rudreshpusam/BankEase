package com.example.bankingmanagement.controller;

import com.example.bankingmanagement.dto.DesignationDTO;
import com.example.bankingmanagement.dto.EmployeePermissionsUpdateDTO;
import com.example.bankingmanagement.dto.EmployeeRequestDTO;
import com.example.bankingmanagement.dto.EmployeeResponseDTO;
import com.example.bankingmanagement.dto.PagedResponseDTO;
import com.example.bankingmanagement.model.Permission;
import com.example.bankingmanagement.service.EmployeeService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/employees")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Employees", description = "Admin-only management of Bank Employees and per-task permissions")
public class EmployeeController {

    private final EmployeeService employeeService;

    @PostMapping
    @Operation(summary = "Create a new bank employee with task permissions (Admin)")
    public ResponseEntity<EmployeeResponseDTO> createEmployee(@Valid @RequestBody EmployeeRequestDTO request) {
        return new ResponseEntity<>(employeeService.createEmployee(request), HttpStatus.CREATED);
    }

    @GetMapping
    @Operation(summary = "List paginated bank employees (Admin)")
    public ResponseEntity<PagedResponseDTO<EmployeeResponseDTO>> getAllEmployees(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size
    ) {
        return ResponseEntity.ok(employeeService.getAllEmployees(page, size));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get bank employee details by ID (Admin)")
    public ResponseEntity<EmployeeResponseDTO> getEmployeeById(@PathVariable Long id) {
        return ResponseEntity.ok(employeeService.getEmployeeById(id));
    }

    @PutMapping("/{id}/permissions")
    @Operation(summary = "Update an employee's role, task permissions, department, or active status (Admin)")
    public ResponseEntity<EmployeeResponseDTO> updatePermissions(
            @PathVariable Long id,
            @Valid @RequestBody EmployeePermissionsUpdateDTO request
    ) {
        return ResponseEntity.ok(employeeService.updatePermissions(id, request));
    }

    @GetMapping("/designations")
    @Operation(summary = "List employee roles with their default permissions and approval limits (Admin)")
    public ResponseEntity<List<DesignationDTO>> listDesignations() {
        return ResponseEntity.ok(employeeService.listDesignations());
    }

    @GetMapping("/permissions")
    @Operation(summary = "List all available bank task permissions")
    public ResponseEntity<Permission[]> listPermissions() {
        return ResponseEntity.ok(Permission.values());
    }
}
