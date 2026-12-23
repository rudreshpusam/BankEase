package com.example.bankingmanagement.service;

import com.example.bankingmanagement.dto.CurrentRateDTO;
import com.example.bankingmanagement.dto.InterestRateDTO;
import com.example.bankingmanagement.dto.PagedResponseDTO;
import com.example.bankingmanagement.dto.RateProposalDTO;
import com.example.bankingmanagement.dto.RateReviewDTO;
import com.example.bankingmanagement.exception.InvalidAccountStateException;
import com.example.bankingmanagement.exception.ResourceNotFoundException;
import com.example.bankingmanagement.exception.UnauthorizedActionException;
import com.example.bankingmanagement.model.*;
import com.example.bankingmanagement.repository.InterestRateRepository;
import com.example.bankingmanagement.security.CurrentUserService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;

/**
 * Bank interest rates with history. A Treasury Officer proposes a change, a different person with
 * APPROVE_RATES (the Branch Manager) approves it. Deposits and loans lock the rate in force when they
 * are opened; savings interest uses the rate in force on each credit date.
 */
@Service
@RequiredArgsConstructor
public class InterestRateService {

    private final InterestRateRepository rateRepository;
    private final CurrentUserService currentUserService;

    /** The rate in force on the given date. Falls back to the starting rate if the table has none. */
    public BigDecimal rateOn(RateCode code, LocalDate date) {
        return rateRepository
                .findFirstByRateCodeAndStatusAndEffectiveFromLessThanEqualOrderByEffectiveFromDescIdDesc(
                        code, RateChangeStatus.APPROVED, date)
                .map(InterestRate::getAnnualRate)
                .orElse(code.getStartingRate());
    }

    public BigDecimal currentRate(RateCode code) {
        return rateOn(code, LocalDate.now());
    }

    /** Today's rates for every product. Open to everyone, including the public website. */
    public List<CurrentRateDTO> currentRates() {
        LocalDate today = LocalDate.now();
        List<InterestRate> upcoming = rateRepository
                .findByStatusAndEffectiveFromAfterOrderByEffectiveFromAsc(RateChangeStatus.APPROVED, today);
        return Arrays.stream(RateCode.values()).map(code -> {
            InterestRate now = rateRepository
                    .findFirstByRateCodeAndStatusAndEffectiveFromLessThanEqualOrderByEffectiveFromDescIdDesc(
                            code, RateChangeStatus.APPROVED, today)
                    .orElse(null);
            InterestRate next = upcoming.stream().filter(r -> r.getRateCode() == code).findFirst().orElse(null);
            return new CurrentRateDTO(code, code.getLabel(), code.getGroup(), code.getDetail(),
                    now != null ? now.getAnnualRate() : code.getStartingRate(),
                    now != null ? now.getEffectiveFrom() : null,
                    next != null ? next.getAnnualRate() : null,
                    next != null ? next.getEffectiveFrom() : null);
        }).toList();
    }

    /** Every change with its status, newest first. Staff who propose or approve rates only. */
    public PagedResponseDTO<InterestRateDTO> history(RateChangeStatus status, int page, int size) {
        currentUserService.assertAnyPermission(Permission.PROPOSE_RATES, Permission.APPROVE_RATES);
        PageRequest pageable = PageRequest.of(page, size);
        return PagedResponseDTO.from((status == null
                ? rateRepository.findAllByOrderByProposedAtDescIdDesc(pageable)
                : rateRepository.findByStatusOrderByProposedAtDescIdDesc(status, pageable)).map(this::toDTO));
    }

    @Transactional
    public InterestRateDTO propose(RateProposalDTO dto) {
        currentUserService.assertPermission(Permission.PROPOSE_RATES);
        User maker = currentUserService.requireCurrentUser();

        LocalDate today = LocalDate.now();
        LocalDate from = dto.getEffectiveFrom() != null ? dto.getEffectiveFrom() : today;
        if (from.isBefore(today)) {
            throw new IllegalArgumentException("A rate change can't start in the past. Pick today or a later date.");
        }
        if (rateRepository.existsByRateCodeAndStatus(dto.getRateCode(), RateChangeStatus.PENDING)) {
            throw new InvalidAccountStateException("A change to the " + dto.getRateCode().getLabel()
                    + " rate is already waiting for approval. Wait for it to be approved or rejected first.");
        }
        BigDecimal rate = dto.getAnnualRate().setScale(2, RoundingMode.HALF_UP);
        BigDecimal inForce = rateOn(dto.getRateCode(), from);
        if (rate.compareTo(inForce) == 0) {
            throw new IllegalArgumentException("The " + dto.getRateCode().getLabel() + " rate is already " + inForce + "% on that date.");
        }

        InterestRate change = new InterestRate();
        change.setRateCode(dto.getRateCode());
        change.setAnnualRate(rate);
        change.setPreviousRate(inForce);
        change.setEffectiveFrom(from);
        change.setStatus(RateChangeStatus.PENDING);
        change.setReason(dto.getReason().trim());
        change.setProposedBy(maker.getEmail());
        change.setProposedAt(LocalDateTime.now());
        return toDTO(rateRepository.save(change));
    }

    @Transactional
    public InterestRateDTO review(Long id, RateReviewDTO dto) {
        currentUserService.assertPermission(Permission.APPROVE_RATES);
        User checker = currentUserService.requireCurrentUser();

        InterestRate change = rateRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Rate change not found: " + id));
        if (change.getStatus() != RateChangeStatus.PENDING) {
            throw new InvalidAccountStateException("This rate change is already " + change.getStatus().name().toLowerCase() + ".");
        }
        if (change.getProposedBy().equalsIgnoreCase(checker.getEmail())) {
            throw new UnauthorizedActionException("You proposed this change, so someone else has to approve it.");
        }

        LocalDateTime now = LocalDateTime.now();
        change.setReviewedBy(checker.getEmail());
        change.setReviewedAt(now);
        change.setRemarks(dto.getRemarks());
        if (Boolean.TRUE.equals(dto.getApprove())) {
            // A change approved after its start date takes effect from the day it is approved.
            if (change.getEffectiveFrom().isBefore(now.toLocalDate())) {
                change.setEffectiveFrom(now.toLocalDate());
            }
            change.setStatus(RateChangeStatus.APPROVED);
        } else {
            change.setStatus(RateChangeStatus.REJECTED);
        }
        return toDTO(rateRepository.save(change));
    }

    private InterestRateDTO toDTO(InterestRate r) {
        return new InterestRateDTO(r.getId(), r.getRateCode(), r.getRateCode().getLabel(), r.getRateCode().getGroup(),
                r.getAnnualRate(), r.getPreviousRate(), r.getEffectiveFrom(), r.getStatus(), r.getReason(),
                r.getProposedBy(), r.getProposedAt(), r.getReviewedBy(), r.getReviewedAt(), r.getRemarks());
    }
}
