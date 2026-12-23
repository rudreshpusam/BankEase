package com.example.bankingmanagement.service;

import com.example.bankingmanagement.dto.DesignationDTO;
import com.example.bankingmanagement.dto.EmployeePermissionsUpdateDTO;
import com.example.bankingmanagement.dto.EmployeeRequestDTO;
import com.example.bankingmanagement.dto.EmployeeResponseDTO;
import com.example.bankingmanagement.dto.PagedResponseDTO;
import com.example.bankingmanagement.exception.DuplicateResourceException;
import com.example.bankingmanagement.exception.ResourceNotFoundException;
import com.example.bankingmanagement.model.Designation;
import com.example.bankingmanagement.model.Role;
import com.example.bankingmanagement.model.User;
import com.example.bankingmanagement.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class EmployeeService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final BranchService branchService;

    @Transactional
    public EmployeeResponseDTO createEmployee(EmployeeRequestDTO dto) {
        if (userRepository.existsByEmail(dto.getEmail())) {
            throw new DuplicateResourceException("A user with this email already exists.");
        }

        User employee = new User();
        employee.setEmail(dto.getEmail());
        employee.setPassword(passwordEncoder.encode(dto.getPassword()));
        employee.setFullName(dto.getFullName());
        employee.setDepartment(dto.getDepartment());
        employee.setDesignation(dto.getDesignation());
        employee.setBranch(branchService.resolveOpenBranch(dto.getBranchId()));
        employee.setEmployeeCode("EMP-" + UUID.randomUUID().toString().substring(0, 6).toUpperCase());
        employee.setRole(Role.EMPLOYEE);
        employee.setActive(true);
        employee.setPermissions(dto.getPermissions() == null || dto.getPermissions().isEmpty()
                ? new HashSet<>(dto.getDesignation().getDefaultPermissions())
                : new HashSet<>(dto.getPermissions()));
        employee.setCreatedAt(LocalDateTime.now());

        return toResponseDTO(userRepository.save(employee));
    }

    public PagedResponseDTO<EmployeeResponseDTO> getAllEmployees(int page, int size) {
        Pageable pageable = PageRequest.of(page, size, Sort.by("id").ascending());
        return PagedResponseDTO.from(userRepository.findByRole(Role.EMPLOYEE, pageable).map(this::toResponseDTO));
    }

    public EmployeeResponseDTO getEmployeeById(Long id) {
        User employee = findEmployeeById(id);
        return toResponseDTO(employee);
    }

    @Transactional
    public EmployeeResponseDTO updatePermissions(Long id, EmployeePermissionsUpdateDTO dto) {
        User employee = findEmployeeById(id);
        if (dto.getDesignation() != null) {
            employee.setDesignation(dto.getDesignation());
        }
        if (dto.getPermissions() != null) {
            employee.setPermissions(new HashSet<>(dto.getPermissions()));
        } else if (dto.getDesignation() != null) {
            employee.setPermissions(new HashSet<>(dto.getDesignation().getDefaultPermissions()));
        }
        if (dto.getActive() != null) {
            if (employee.isActive() && !dto.getActive()) {
                employee.setCredentialsChangedAt(LocalDateTime.now());
            }
            employee.setActive(dto.getActive());
        }
        if (dto.getDepartment() != null && !dto.getDepartment().isBlank()) {
            employee.setDepartment(dto.getDepartment());
        }
        if (dto.getBranchId() != null) {
            employee.setBranch(branchService.resolveOpenBranch(dto.getBranchId()));
        }
        return toResponseDTO(userRepository.save(employee));
    }

    public List<DesignationDTO> listDesignations() {
        return Arrays.stream(Designation.values()).map(DesignationDTO::from).toList();
    }

    private User findEmployeeById(Long id) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Employee not found with id: " + id));
        if (user.getRole() != Role.EMPLOYEE) {
            throw new ResourceNotFoundException("Employee not found with id: " + id);
        }
        return user;
    }

    private EmployeeResponseDTO toResponseDTO(User user) {
        return new EmployeeResponseDTO(
                user.getId(),
                user.getEmployeeCode(),
                user.getFullName(),
                user.getEmail(),
                user.getDepartment(),
                user.getRole(),
                DesignationDTO.from(user.getDesignation()),
                user.isActive(),
                user.getPermissions(),
                user.getCreatedAt(),
                user.getBranch() != null ? user.getBranch().getId() : null,
                user.getBranch() != null ? user.getBranch().getName() : null
        );
    }
}
