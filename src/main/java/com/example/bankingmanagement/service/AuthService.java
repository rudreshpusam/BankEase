package com.example.bankingmanagement.service;

import com.example.bankingmanagement.dto.*;
import com.example.bankingmanagement.exception.DuplicateResourceException;
import com.example.bankingmanagement.exception.ResourceNotFoundException;
import com.example.bankingmanagement.exception.UnauthorizedActionException;
import com.example.bankingmanagement.model.*;
import com.example.bankingmanagement.repository.CustomerRepository;
import com.example.bankingmanagement.repository.UserRepository;
import com.example.bankingmanagement.security.CurrentUserService;
import com.example.bankingmanagement.security.CustomUserDetailsService;
import com.example.bankingmanagement.security.JwtService;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserRepository userRepository;
    private final CustomerRepository customerRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final AuthenticationManager authenticationManager;
    private final CustomUserDetailsService userDetailsService;
    private final OtpService otpService;
    private final CurrentUserService currentUserService;
    private final BranchService branchService;
    private final MeterRegistry meterRegistry;

    @Transactional
    public AuthResponseDTO register(RegisterRequestDTO request) {
        if (userRepository.existsByEmail(request.getEmail())
                || customerRepository.findByEmail(request.getEmail()).isPresent()) {
            throw new DuplicateResourceException("A customer with this email already exists.");
        }
        if (customerRepository.findByPhone(request.getPhone()).isPresent()) {
            throw new DuplicateResourceException("A customer with this phone number already exists.");
        }
        if (customerRepository.findByPanNumber(request.getPanNumber()).isPresent()) {
            throw new DuplicateResourceException("A customer with this PAN number already exists.");
        }

        Customer customer = new Customer();
        customer.setFullName(request.getFullName());
        customer.setEmail(request.getEmail());
        customer.setPhone(request.getPhone());
        customer.setAddress(request.getAddress());
        customer.setDateOfBirth(request.getDateOfBirth());
        customer.setPanNumber(request.getPanNumber().toUpperCase());
        customer.setCreatedAt(LocalDate.now());
        customer.setHomeBranch(branchService.resolveOpenBranch(request.getBranchId()));
        Customer savedCustomer = customerRepository.save(customer);

        User user = new User();
        user.setEmail(request.getEmail());
        user.setPassword(passwordEncoder.encode(request.getPassword()));
        user.setFullName(request.getFullName());
        user.setRole(Role.CUSTOMER);
        user.setActive(true);
        user.setTwoFactorEnabled(false);
        user.setCustomer(savedCustomer);
        user.setCreatedAt(LocalDateTime.now());
        userRepository.save(user);

        UserDetails userDetails = userDetailsService.loadUserByUsername(user.getEmail());
        String token = jwtService.generateToken(userDetails, user.getRole().name(), savedCustomer.getId());

        return new AuthResponseDTO(
                token, "Bearer", user.getEmail(), user.getRole(),
                savedCustomer.getId(), savedCustomer.getFullName(), Set.of(), false, null, null
        );
    }

    /** Customer internet banking login. Staff accounts are refused here. */
    public AuthResponseDTO login(LoginRequestDTO request) {
        return login(request, LoginPortal.CUSTOMER);
    }

    /**
     * Signs a user in on one portal. The password is checked first, so the portal message never
     * tells a stranger which emails exist.
     */
    public AuthResponseDTO login(LoginRequestDTO request, LoginPortal portal) {
        try {
            authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(request.getEmail(), request.getPassword())
            );
        } catch (AuthenticationException ex) {
            meterRegistry.counter("bank.auth.login.failure").increment();
            throw ex;
        }

        User user = userRepository.findByEmail(request.getEmail())
                .orElseThrow(() -> new ResourceNotFoundException("User not found with email: " + request.getEmail()));

        boolean staffAccount = user.getRole() == Role.ADMIN || user.getRole() == Role.EMPLOYEE;
        if (portal == LoginPortal.CUSTOMER && staffAccount) {
            meterRegistry.counter("bank.auth.login.wrong_portal").increment();
            throw new UnauthorizedActionException(
                    "This is the customer login. Bank staff sign in on the staff portal at /staff/login.");
        }
        if (portal == LoginPortal.STAFF && !staffAccount) {
            meterRegistry.counter("bank.auth.login.wrong_portal").increment();
            throw new UnauthorizedActionException(
                    "This is the staff portal. Customers sign in to internet banking at /login.");
        }

        if (user.isTwoFactorEnabled()) {
            otpService.verifyOtp(user.getEmail(), OtpPurpose.LOGIN, request.getOtpCode());
        }

        meterRegistry.counter("bank.auth.login.success").increment();

        UserDetails userDetails = userDetailsService.loadUserByUsername(user.getEmail());
        Long customerId = user.getCustomer() != null ? user.getCustomer().getId() : null;
        String fullName = resolveFullName(user);
        Set<Permission> permissions = user.getRole() == Role.ADMIN
                ? new HashSet<>(com.example.bankingmanagement.security.CurrentUserService.ADMIN_PERMISSIONS)
                : (user.getPermissions() != null ? new HashSet<>(user.getPermissions()) : Set.of());

        String token = jwtService.generateToken(userDetails, user.getRole().name(), customerId);

        return new AuthResponseDTO(
                token, "Bearer", user.getEmail(), user.getRole(),
                customerId, fullName, permissions, user.isTwoFactorEnabled(),
                user.getRole() == Role.EMPLOYEE ? com.example.bankingmanagement.dto.DesignationDTO.from(user.getDesignation()) : null,
                user.getBranch() != null ? user.getBranch().getName() : null
        );
    }

    public OtpResponseDTO sendPublicOtp(OtpSendRequestDTO request) {
        if (request.getPurpose() != OtpPurpose.LOGIN && request.getPurpose() != OtpPurpose.PASSWORD_RESET) {
            throw new IllegalArgumentException("Public OTP endpoint only supports LOGIN or PASSWORD_RESET.");
        }
        // Same answer whether or not the email exists, so this can't be used to find accounts.
        if (userRepository.findByEmail(request.getEmail()).isPresent()) {
            return otpService.sendOtp(request.getEmail(), request.getPurpose(), request.getChannel());
        }
        String channel = request.getChannel() != null && !request.getChannel().isBlank() ? request.getChannel().toUpperCase() : "EMAIL";
        return new OtpResponseDTO("We sent a 6-digit code via " + channel + ". It is valid for 5 minutes.",
                request.getPurpose(), channel, LocalDateTime.now().plusMinutes(5), null);
    }

    @Transactional
    public void resetPassword(PasswordResetRequestDTO request) {
        User user = userRepository.findByEmail(request.getEmail())
                .orElseThrow(() -> new UnauthorizedActionException("That code is not valid. Request a new one."));
        otpService.verifyOtp(user.getEmail(), OtpPurpose.PASSWORD_RESET, request.getOtpCode());
        user.setPassword(passwordEncoder.encode(request.getNewPassword()));
        // Signs the user out everywhere: tokens issued before now stop working.
        user.setCredentialsChangedAt(LocalDateTime.now());
        userRepository.save(user);
    }

    @Transactional
    public boolean toggleTwoFactor(boolean enabled, String currentPassword) {
        User user = currentUserService.requireCurrentUser();
        if (!enabled && user.isTwoFactorEnabled()
                && (currentPassword == null || !passwordEncoder.matches(currentPassword, user.getPassword()))) {
            throw new UnauthorizedActionException("Enter your current password to turn off two-step sign-in.");
        }
        user.setTwoFactorEnabled(enabled);
        userRepository.save(user);
        return user.isTwoFactorEnabled();
    }

    private String resolveFullName(User user) {
        if (user.getCustomer() != null) {
            return user.getCustomer().getFullName();
        }
        if (user.getFullName() != null && !user.getFullName().isBlank()) {
            return user.getFullName();
        }
        return user.getRole() == Role.ADMIN ? "Bank Administrator" : "Bank Employee";
    }
}
