package com.example.bankingmanagement.service;

import com.example.bankingmanagement.dto.BranchOptionDTO;
import com.example.bankingmanagement.dto.BranchRequestDTO;
import com.example.bankingmanagement.dto.BranchResponseDTO;
import com.example.bankingmanagement.exception.DuplicateResourceException;
import com.example.bankingmanagement.exception.InvalidAccountStateException;
import com.example.bankingmanagement.exception.ResourceNotFoundException;
import com.example.bankingmanagement.model.Branch;
import com.example.bankingmanagement.model.Designation;
import com.example.bankingmanagement.model.User;
import com.example.bankingmanagement.repository.BranchRepository;
import com.example.bankingmanagement.repository.CustomerRepository;
import com.example.bankingmanagement.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

/** The admin's work on branches. What each employee may see in a branch is decided in CurrentUserService. */
@Service
@RequiredArgsConstructor
public class BranchService {

    private final BranchRepository branchRepository;
    private final CustomerRepository customerRepository;
    private final UserRepository userRepository;

    public List<BranchOptionDTO> getOpenBranches() {
        return branchRepository.findByActiveTrueOrderByNameAsc().stream().map(BranchOptionDTO::from).toList();
    }

    public List<BranchResponseDTO> getAllBranches() {
        return branchRepository.findAllByOrderByNameAsc().stream().map(this::toDTO).toList();
    }

    @Transactional
    public BranchResponseDTO createBranch(BranchRequestDTO dto) {
        assertUnique(dto, null);
        Branch branch = new Branch();
        branch.setIfscCode(dto.getIfscCode());
        branch.setActive(!Boolean.FALSE.equals(dto.getActive()));
        branch.setCreatedAt(LocalDateTime.now());
        copyDetails(dto, branch);
        return toDTO(branchRepository.save(branch));
    }

    @Transactional
    public BranchResponseDTO updateBranch(Long id, BranchRequestDTO dto) {
        Branch branch = findBranch(id);
        assertUnique(dto, id);
        if (!branch.getIfscCode().equals(dto.getIfscCode())) {
            if (customerRepository.countByHomeBranchId(id) > 0) {
                throw new InvalidAccountStateException(
                        "The IFSC code can't change once the branch has customers, because they give it to people who pay them.");
            }
            branch.setIfscCode(dto.getIfscCode());
        }
        if (branch.isActive() && Boolean.FALSE.equals(dto.getActive())) {
            assertEmpty(branch);
        }
        if (dto.getActive() != null) {
            branch.setActive(dto.getActive());
        }
        copyDetails(dto, branch);
        return toDTO(branchRepository.save(branch));
    }

    /**
     * The branch for a new customer or employee, or the one they move to. It may be left out only while
     * the bank has a single open branch, because then there is nothing to choose.
     */
    public Branch resolveOpenBranch(Long branchId) {
        if (branchId == null) {
            List<Branch> open = branchRepository.findByActiveTrueOrderByNameAsc();
            if (open.size() == 1) {
                return open.get(0);
            }
            throw new IllegalArgumentException("Choose a branch.");
        }
        Branch branch = findBranch(branchId);
        if (!branch.isActive()) {
            throw new InvalidAccountStateException(branch.getName() + " is closed. Choose another branch.");
        }
        return branch;
    }

    private Branch findBranch(Long id) {
        return branchRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Branch not found with id: " + id));
    }

    private void copyDetails(BranchRequestDTO dto, Branch branch) {
        branch.setName(dto.getName().trim());
        branch.setCity(dto.getCity().trim());
        branch.setAddress(dto.getAddress() == null || dto.getAddress().isBlank() ? null : dto.getAddress().trim());
    }

    private void assertUnique(BranchRequestDTO dto, Long ownId) {
        branchRepository.findByNameIgnoreCase(dto.getName().trim())
                .filter(other -> !other.getId().equals(ownId))
                .ifPresent(other -> {
                    throw new DuplicateResourceException("A branch with this name already exists.");
                });
        branchRepository.findByIfscCode(dto.getIfscCode())
                .filter(other -> !other.getId().equals(ownId))
                .ifPresent(other -> {
                    throw new DuplicateResourceException(other.getName() + " already has this IFSC code.");
                });
    }

    /** Nobody may be left in a closed branch, or their requests would reach no one. */
    private void assertEmpty(Branch branch) {
        long customers = customerRepository.countByHomeBranchId(branch.getId());
        long employees = userRepository.countByBranchId(branch.getId());
        if (customers + employees > 0) {
            throw new InvalidAccountStateException(String.format(
                    "%s still has %d customer(s) and %d employee(s). Move them to another branch before closing it.",
                    branch.getName(), customers, employees));
        }
    }

    private BranchResponseDTO toDTO(Branch b) {
        return new BranchResponseDTO(
                b.getId(), b.getName(), b.getCity(), b.getAddress(), b.getIfscCode(), b.isActive(),
                customerRepository.countByHomeBranchId(b.getId()),
                userRepository.countByBranchId(b.getId()),
                userRepository.findByBranchIdAndDesignationAndActiveTrue(b.getId(), Designation.BRANCH_MANAGER)
                        .stream().map(User::getFullName).toList()
        );
    }
}
