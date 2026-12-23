package com.example.bankingmanagement.security;

import com.example.bankingmanagement.exception.ResourceNotFoundException;
import com.example.bankingmanagement.exception.UnauthorizedActionException;
import com.example.bankingmanagement.model.Account;
import com.example.bankingmanagement.model.Designation;
import com.example.bankingmanagement.model.Permission;
import com.example.bankingmanagement.model.Role;
import com.example.bankingmanagement.model.User;
import com.example.bankingmanagement.repository.BranchRepository;
import com.example.bankingmanagement.repository.CustomerRepository;
import com.example.bankingmanagement.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class CurrentUserService {

    private final UserRepository userRepository;
    private final CustomerRepository customerRepository;
    private final BranchRepository branchRepository;

    public User getCurrentUserOrNull() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null
                || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken) {
            return null;
        }
        return userRepository.findByEmail(authentication.getName())
                .orElseThrow(() -> new ResourceNotFoundException("Authenticated user not found"));
    }

    public User requireCurrentUser() {
        User user = getCurrentUserOrNull();
        if (user == null) {
            throw new UnauthorizedActionException("Please sign in first.");
        }
        return user;
    }

    public boolean isAdmin(User user) {
        return user != null && user.getRole() == Role.ADMIN;
    }

    public boolean isEmployee(User user) {
        return user != null && user.getRole() == Role.EMPLOYEE;
    }

    public boolean isStaff(User user) {
        return isAdmin(user) || isEmployee(user);
    }

    /**
     * The admin does not do day-to-day bank work. It manages employees and their permissions,
     * runs batch jobs and reads reports. Everything else is done by employees with the matching permission.
     */
    public static final Set<Permission> ADMIN_PERMISSIONS = Collections.unmodifiableSet(EnumSet.of(Permission.VIEW_REPORTS));

    /** Nobody signed in means no permission: checks fail closed. Batch jobs don't go through these checks. */
    public boolean hasPermission(User user, Permission permission) {
        if (user == null) {
            return false;
        }
        if (isAdmin(user)) {
            return ADMIN_PERMISSIONS.contains(permission);
        }
        return isEmployee(user) && user.getPermissions() != null && user.getPermissions().contains(permission);
    }

    private UnauthorizedActionException missing(User user, Permission permission) {
        if (isAdmin(user)) {
            return new UnauthorizedActionException(
                    "Admins don't handle day-to-day bank work. Give an employee the " + permission + " permission to do this.");
        }
        return new UnauthorizedActionException("Missing required permission: " + permission);
    }

    /** What an approval limit applies to. */
    public enum ApprovalKind {
        LOAN("loan"), CLAIM("claim payout"), CHECKER("transfer");
        private final String noun;
        ApprovalKind(String noun) { this.noun = noun; }
    }

    /**
     * Returns the most this employee may approve for the given kind, or null for no limit.
     * Admins, system jobs and employees without a role have no limit here (their permissions still apply).
     */
    public java.math.BigDecimal approvalLimit(User user, ApprovalKind kind) {
        if (user == null || !isEmployee(user) || user.getDesignation() == null) {
            return null;
        }
        Designation d = user.getDesignation();
        return switch (kind) {
            case LOAN -> d.getLoanApprovalLimit();
            case CLAIM -> d.getClaimApprovalLimit();
            case CHECKER -> d.getCheckerApprovalLimit();
        };
    }

    /** Stops an approval above the current employee's limit and says who must approve it instead. */
    public void assertWithinApprovalLimit(ApprovalKind kind, java.math.BigDecimal amount) {
        User user = getCurrentUserOrNull();
        java.math.BigDecimal limit = approvalLimit(user, kind);
        if (limit != null && amount != null && amount.compareTo(limit) > 0) {
            throw new UnauthorizedActionException(String.format(
                    "This %s of %s is above your approval limit of %s as %s. A Branch Manager must approve it.",
                    kind.noun, rupees(amount), rupees(limit), user.getDesignation().getLabel()));
        }
    }

    /** Formats rupees with Indian digit grouping, e.g. ₹8,00,000. */
    private static String rupees(java.math.BigDecimal amount) {
        String digits = amount.setScale(0, java.math.RoundingMode.HALF_UP).toPlainString();
        if (digits.length() > 3) {
            String head = digits.substring(0, digits.length() - 3);
            String tail = digits.substring(digits.length() - 3);
            head = head.replaceAll("\\B(?=(\\d{2})+$)", ",");
            digits = head + "," + tail;
        }
        return "\u20B9" + digits;
    }

    /**
     * The branches whose customers this staff user works with: every branch for the admin, and an
     * employee's own branch. It is a set so that a role looking after several branches can be added here.
     */
    private Set<Long> branchesOf(User staff) {
        if (isAdmin(staff)) {
            return branchRepository.findAllIds();
        }
        if (staff.getBranch() == null) {
            throw new UnauthorizedActionException("You don't belong to a branch yet. Ask the admin to choose your branch.");
        }
        return Set.of(staff.getBranch().getId());
    }

    /** Checks that the current staff user has one of the permissions, and returns the branches to show them. */
    public Set<Long> branchesFor(Permission first, Permission... others) {
        assertAnyPermission(first, others);
        return branchesOf(requireCurrentUser());
    }

    /** The current employee's branches, for lists every employee may open whatever their permissions. */
    public Set<Long> requireOwnBranches() {
        User user = requireCurrentUser();
        if (!isEmployee(user)) {
            throw new UnauthorizedActionException("Only bank employees can do this.");
        }
        return branchesOf(user);
    }

    private static UnauthorizedActionException otherBranch() {
        return new UnauthorizedActionException("This customer belongs to another branch. Only that branch's employees can do this.");
    }

    /** True when the current user may see the account's balance: its holders, and employees of its branch. */
    public boolean canSeeBalance(Account account) {
        User user = getCurrentUserOrNull();
        if (user == null) {
            return false;
        }
        if (isStaff(user)) {
            return branchesOf(user).contains(account.getCustomer().getHomeBranch().getId());
        }
        return holds(user, account);
    }

    private static boolean holds(User user, Account account) {
        if (user.getCustomer() == null) {
            return false;
        }
        Long callerId = user.getCustomer().getId();
        return account.getCustomer().getId().equals(callerId)
                || (account.getJointHolders() != null
                        && account.getJointHolders().stream().anyMatch(c -> c.getId().equals(callerId)));
    }

    /** Passes when the current staff user has at least one of the permissions. */
    public void assertAnyPermission(Permission first, Permission... others) {
        User user = requireCurrentUser();
        if (hasPermission(user, first)) {
            return;
        }
        for (Permission p : others) {
            if (hasPermission(user, p)) {
                return;
            }
        }
        throw missing(user, first);
    }

    public void assertPermission(Permission permission) {
        User user = requireCurrentUser();
        if (!hasPermission(user, permission)) {
            throw missing(user, permission);
        }
    }

    public void assertCustomerAccess(Long targetCustomerId, Permission staffPermission) {
        User user = requireCurrentUser();
        if (isStaff(user)) {
            if (!hasPermission(user, staffPermission)) {
                throw missing(user, staffPermission);
            }
            if (!customerRepository.existsByIdAndHomeBranchIdIn(targetCustomerId, branchesOf(user))) {
                throw otherBranch();
            }
            return;
        }
        if (user.getCustomer() == null || !user.getCustomer().getId().equals(targetCustomerId)) {
            throw new UnauthorizedActionException("You are not authorized to access this customer's resources");
        }
    }

    public void assertCustomerAccess(Long targetCustomerId) {
        assertCustomerAccess(targetCustomerId, Permission.MANAGE_ACCOUNTS);
    }

    /** An account belongs to the branch of its main holder, also when a joint holder is from another branch. */
    public void assertAccountAccess(Account account, Permission staffPermission) {
        User user = requireCurrentUser();
        if (isStaff(user)) {
            if (!hasPermission(user, staffPermission)) {
                throw missing(user, staffPermission);
            }
            if (!branchesOf(user).contains(account.getCustomer().getHomeBranch().getId())) {
                throw otherBranch();
            }
            return;
        }
        if (user.getCustomer() == null) {
            throw new UnauthorizedActionException("No customer profile linked to this user");
        }
        if (!holds(user, account)) {
            throw new UnauthorizedActionException("You are not authorized to access this account");
        }
    }
}
