package com.example.bankingmanagement.service;

import com.example.bankingmanagement.dto.CustomerRequestDTO;
import com.example.bankingmanagement.dto.CustomerResponseDTO;
import com.example.bankingmanagement.dto.CustomerUpdateDTO;
import com.example.bankingmanagement.dto.PagedResponseDTO;
import com.example.bankingmanagement.exception.DuplicateResourceException;
import com.example.bankingmanagement.exception.ResourceNotFoundException;
import com.example.bankingmanagement.model.Branch;
import com.example.bankingmanagement.model.Customer;
import com.example.bankingmanagement.model.NotificationType;
import com.example.bankingmanagement.model.Permission;
import com.example.bankingmanagement.model.User;
import com.example.bankingmanagement.repository.CustomerRepository;
import com.example.bankingmanagement.security.CurrentUserService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;

@Service
@RequiredArgsConstructor
public class CustomerService {

    private final CustomerRepository customerRepository;
    private final CurrentUserService currentUserService;
    private final BranchService branchService;
    private final NotificationService notificationService;

    @Transactional
    public CustomerResponseDTO addCustomer(CustomerRequestDTO dto) {
        currentUserService.requireOwnBranches();
        if (customerRepository.findByEmail(dto.getEmail()).isPresent()) {
            throw new DuplicateResourceException("A customer with this email already exists.");
        }
        if (customerRepository.findByPhone(dto.getPhone()).isPresent()) {
            throw new DuplicateResourceException("A customer with this phone number already exists.");
        }
        if (customerRepository.findByPanNumber(dto.getPanNumber()).isPresent()) {
            throw new DuplicateResourceException("A customer with this PAN number already exists.");
        }

        Customer customer = new Customer();
        customer.setFullName(dto.getFullName());
        customer.setEmail(dto.getEmail());
        customer.setPhone(dto.getPhone());
        customer.setAddress(dto.getAddress());
        customer.setDateOfBirth(dto.getDateOfBirth());
        customer.setPanNumber(dto.getPanNumber().toUpperCase());
        customer.setCreatedAt(LocalDate.now());
        // The employee is at the counter with the customer, so the customer joins the employee's branch.
        customer.setHomeBranch(currentUserService.requireCurrentUser().getBranch());

        return toResponseDTO(customerRepository.save(customer));
    }

    public PagedResponseDTO<CustomerResponseDTO> getAllCustomers(int page, int size, String sortBy, String sortDir) {
        // Only known columns can be sorted on; anything else falls back to id.
        if (!java.util.Set.of("id", "fullName", "email", "createdAt").contains(sortBy)) {
            sortBy = "id";
        }
        Sort sort = "desc".equalsIgnoreCase(sortDir)
                ? Sort.by(sortBy).descending()
                : Sort.by(sortBy).ascending();
        Pageable pageable = PageRequest.of(page, size, sort);
        Page<CustomerResponseDTO> customerPage = customerRepository.findByHomeBranchIdIn(
                currentUserService.branchesFor(Permission.MANAGE_CUSTOMERS), pageable).map(this::toResponseDTO);
        return PagedResponseDTO.from(customerPage);
    }

    public CustomerResponseDTO getCustomerById(Long id) {
        return toResponseDTO(findInOwnBranch(id));
    }

    public CustomerResponseDTO getMyProfile() {
        User currentUser = currentUserService.requireCurrentUser();
        if (currentUser.getCustomer() == null) {
            throw new ResourceNotFoundException("No customer profile linked to this account.");
        }
        return toResponseDTO(findCustomerEntityById(currentUser.getCustomer().getId()));
    }

    @Transactional
    public CustomerResponseDTO updateCustomer(Long id, CustomerUpdateDTO dto) {
        Customer existingCustomer = findInOwnBranch(id);

        customerRepository.findByPhone(dto.getPhone())
                .filter(other -> !other.getId().equals(id))
                .ifPresent(other -> {
                    throw new DuplicateResourceException("A customer with this phone number already exists.");
                });

        existingCustomer.setFullName(dto.getFullName());
        existingCustomer.setPhone(dto.getPhone());
        existingCustomer.setAddress(dto.getAddress());
        if (dto.getDateOfBirth() != null) {
            existingCustomer.setDateOfBirth(dto.getDateOfBirth());
        }

        return toResponseDTO(customerRepository.save(existingCustomer));
    }

    @Transactional
    public void deleteCustomer(Long id) {
        Customer existingCustomer = findInOwnBranch(id);
        customerRepository.deleteById(existingCustomer.getId());
    }

    /**
     * Moves a customer to another branch, with everything they have and any request still waiting.
     * The home branch does this, and can't see the customer afterwards.
     */
    @Transactional
    public CustomerResponseDTO moveToBranch(Long id, Long branchId) {
        Customer customer = findInOwnBranch(id);
        Branch branch = branchService.resolveOpenBranch(branchId);
        if (branch.getId().equals(customer.getHomeBranch().getId())) {
            throw new IllegalArgumentException(customer.getFullName() + " already belongs to " + branch.getName() + ".");
        }
        customer.setHomeBranch(branch);
        Customer moved = customerRepository.save(customer);
        notificationService.notifyCustomer(moved, "Your branch has changed",
                "Your home branch is now " + branch.getName() + ". Your account numbers stay the same. "
                        + "The new IFSC code for receiving money is " + branch.getIfscCode() + ".",
                NotificationType.SYSTEM, "IN_APP");
        return toResponseDTO(moved);
    }

    private Customer findInOwnBranch(Long id) {
        Customer customer = findCustomerEntityById(id);
        currentUserService.assertCustomerAccess(id, Permission.MANAGE_CUSTOMERS);
        return customer;
    }

    public Customer findCustomerEntityById(Long id) {
        return customerRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Customer not found with id: " + id));
    }

    public CustomerResponseDTO toResponseDTO(Customer customer) {
        return new CustomerResponseDTO(
                customer.getId(),
                customer.getFullName(),
                customer.getEmail(),
                customer.getPhone(),
                customer.getAddress(),
                customer.getDateOfBirth(),
                customer.getPanNumber(),
                customer.getCreatedAt(),
                customer.getHomeBranch().getId(),
                customer.getHomeBranch().getName(),
                customer.getHomeBranch().getIfscCode()
        );
    }
}
