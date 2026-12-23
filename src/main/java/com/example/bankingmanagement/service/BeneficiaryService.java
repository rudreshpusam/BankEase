package com.example.bankingmanagement.service;

import com.example.bankingmanagement.dto.BeneficiaryRequestDTO;
import com.example.bankingmanagement.dto.BeneficiaryResponseDTO;
import com.example.bankingmanagement.dto.PagedResponseDTO;
import com.example.bankingmanagement.exception.ResourceNotFoundException;
import com.example.bankingmanagement.model.Beneficiary;
import com.example.bankingmanagement.model.Customer;
import com.example.bankingmanagement.model.OtpPurpose;
import com.example.bankingmanagement.model.Permission;
import com.example.bankingmanagement.model.User;
import com.example.bankingmanagement.repository.BeneficiaryRepository;
import com.example.bankingmanagement.security.CurrentUserService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
public class BeneficiaryService {

    private final BeneficiaryRepository beneficiaryRepository;
    private final CustomerService customerService;
    private final CurrentUserService currentUserService;
    private final OtpService otpService;

    @Transactional
    public BeneficiaryResponseDTO addBeneficiary(BeneficiaryRequestDTO dto) {
        User currentUser = currentUserService.getCurrentUserOrNull();
        if (currentUser != null && (currentUser.isTwoFactorEnabled() || (dto.getOtpCode() != null && !dto.getOtpCode().isBlank()))) {
            otpService.verifyOtp(currentUser.getEmail(), OtpPurpose.ADD_BENEFICIARY, dto.getOtpCode());
        }
        Long customerId = resolveCustomerId(dto.getCustomerId());
        Customer customer = customerService.findCustomerEntityById(customerId);

        Beneficiary beneficiary = new Beneficiary();
        beneficiary.setCustomer(customer);
        beneficiary.setBeneficiaryName(dto.getBeneficiaryName());
        beneficiary.setAccountNumber(dto.getAccountNumber());
        beneficiary.setBankName(dto.getBankName());
        beneficiary.setIfscCode(dto.getIfscCode().toUpperCase());
        beneficiary.setNickname(dto.getNickname());
        beneficiary.setCreatedAt(LocalDateTime.now());

        return toResponseDTO(beneficiaryRepository.save(beneficiary));
    }

    public PagedResponseDTO<BeneficiaryResponseDTO> getBeneficiaries(int page, int size) {
        Pageable pageable = PageRequest.of(page, size, Sort.by("createdAt").descending().and(Sort.by("id").descending()));
        User user = currentUserService.getCurrentUserOrNull();

        Page<BeneficiaryResponseDTO> benPage;
        if (user == null || currentUserService.isStaff(user)) {
            benPage = beneficiaryRepository.findByCustomerHomeBranchIdIn(currentUserService.branchesFor(Permission.PROCESS_TRANSACTIONS), pageable).map(this::toResponseDTO);
        } else {
            if (user.getCustomer() == null) {
                throw new ResourceNotFoundException("No customer profile linked to this user.");
            }
            benPage = beneficiaryRepository.findByCustomerId(user.getCustomer().getId(), pageable).map(this::toResponseDTO);
        }
        return PagedResponseDTO.from(benPage);
    }

    @Transactional
    public void deleteBeneficiary(Long id) {
        Beneficiary b = beneficiaryRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Beneficiary not found with id: " + id));
        currentUserService.assertCustomerAccess(b.getCustomer().getId(), Permission.PROCESS_TRANSACTIONS);
        beneficiaryRepository.deleteById(id);
    }

    private Long resolveCustomerId(Long requestedCustomerId) {
        User user = currentUserService.getCurrentUserOrNull();
        if (user == null || currentUserService.isStaff(user)) {
            currentUserService.assertPermission(Permission.PROCESS_TRANSACTIONS);
            if (requestedCustomerId == null) {
                throw new IllegalArgumentException("customerId is required when adding a beneficiary as staff.");
            }
            currentUserService.assertCustomerAccess(requestedCustomerId, Permission.PROCESS_TRANSACTIONS);
            return requestedCustomerId;
        }
        if (user.getCustomer() == null) {
            throw new ResourceNotFoundException("No customer profile linked to this user.");
        }
        return user.getCustomer().getId();
    }

    private BeneficiaryResponseDTO toResponseDTO(Beneficiary b) {
        return new BeneficiaryResponseDTO(
                b.getId(),
                b.getCustomer().getId(),
                b.getBeneficiaryName(),
                b.getAccountNumber(),
                b.getBankName(),
                b.getIfscCode(),
                b.getNickname(),
                b.getCreatedAt()
        );
    }
}
