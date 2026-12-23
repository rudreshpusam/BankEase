package com.example.bankingmanagement.service;

import com.example.bankingmanagement.dto.NomineeRequestDTO;
import com.example.bankingmanagement.dto.NomineeResponseDTO;
import com.example.bankingmanagement.dto.PagedResponseDTO;
import com.example.bankingmanagement.exception.ResourceNotFoundException;
import com.example.bankingmanagement.model.Nominee;
import com.example.bankingmanagement.model.Permission;
import com.example.bankingmanagement.model.User;
import com.example.bankingmanagement.repository.NomineeRepository;
import com.example.bankingmanagement.security.CurrentUserService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
public class NomineeService {

    private final NomineeRepository nomineeRepository;
    private final CurrentUserService currentUserService;

    @Transactional
    public NomineeResponseDTO addNominee(NomineeRequestDTO dto) {
        User user = currentUserService.requireCurrentUser();
        if (user.getCustomer() == null) {
            throw new ResourceNotFoundException("Customer profile required to register a nominee.");
        }

        Nominee nominee = new Nominee();
        nominee.setCustomer(user.getCustomer());
        nominee.setAssetType(dto.getAssetType().trim().toUpperCase());
        nominee.setAssetReference(dto.getAssetReference().trim());
        nominee.setNomineeName(dto.getNomineeName().trim());
        nominee.setRelationship(dto.getRelationship().trim());
        nominee.setDateOfBirth(dto.getDateOfBirth());
        nominee.setSharePercentage(dto.getSharePercentage());
        nominee.setCreatedAt(LocalDateTime.now());

        return toDTO(nomineeRepository.save(nominee));
    }

    public PagedResponseDTO<NomineeResponseDTO> getNominees(int page, int size) {
        Pageable pageable = PageRequest.of(page, size);
        User user = currentUserService.getCurrentUserOrNull();
        Page<NomineeResponseDTO> nomineePage;
        if (user == null || currentUserService.isStaff(user)) {
            nomineePage = nomineeRepository.findByCustomerHomeBranchIdInOrderByCreatedAtDesc(currentUserService.branchesFor(Permission.MANAGE_ACCOUNTS), pageable).map(this::toDTO);
        } else {
            nomineePage = nomineeRepository.findByCustomerIdOrderByCreatedAtDesc(user.getCustomer().getId(), pageable).map(this::toDTO);
        }
        return PagedResponseDTO.from(nomineePage);
    }

    @Transactional
    public void deleteNominee(Long id) {
        Nominee n = nomineeRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Nominee not found: " + id));
        currentUserService.assertCustomerAccess(n.getCustomer().getId(), Permission.MANAGE_ACCOUNTS);
        nomineeRepository.deleteById(id);
    }

    private NomineeResponseDTO toDTO(Nominee n) {
        return new NomineeResponseDTO(
                n.getId(), n.getAssetType(), n.getAssetReference(), n.getNomineeName(),
                n.getRelationship(), n.getDateOfBirth(), n.getSharePercentage(), n.getCreatedAt()
        );
    }
}
