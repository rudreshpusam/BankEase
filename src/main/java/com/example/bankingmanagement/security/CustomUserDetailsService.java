package com.example.bankingmanagement.security;

import com.example.bankingmanagement.model.Permission;
import com.example.bankingmanagement.model.Role;
import com.example.bankingmanagement.model.User;
import com.example.bankingmanagement.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
public class CustomUserDetailsService implements UserDetailsService {

    private final UserRepository userRepository;

    @Override
    public UserDetails loadUserByUsername(String email) throws UsernameNotFoundException {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new UsernameNotFoundException("User not found with email: " + email));

        List<GrantedAuthority> authorities = new ArrayList<>();
        authorities.add(new SimpleGrantedAuthority("ROLE_" + user.getRole().name()));

        if (user.getRole() == Role.ADMIN) {
            // The admin manages staff; it only gets the permissions in CurrentUserService.ADMIN_PERMISSIONS.
            for (Permission perm : com.example.bankingmanagement.security.CurrentUserService.ADMIN_PERMISSIONS) {
                authorities.add(new SimpleGrantedAuthority("PERM_" + perm.name()));
            }
        } else if (user.getPermissions() != null) {
            for (Permission perm : user.getPermissions()) {
                authorities.add(new SimpleGrantedAuthority("PERM_" + perm.name()));
            }
        }

        return org.springframework.security.core.userdetails.User.builder()
                .username(user.getEmail())
                .password(user.getPassword())
                .disabled(!user.isActive())
                .authorities(authorities)
                .build();
    }
}
