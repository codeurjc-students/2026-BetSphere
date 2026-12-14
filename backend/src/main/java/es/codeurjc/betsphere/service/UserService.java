package es.codeurjc.betsphere.service;

import java.time.LocalDate;
import java.math.BigDecimal;
import java.time.Period;
import java.time.ZoneId;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.regex.Pattern;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import es.codeurjc.betsphere.model.User;
import es.codeurjc.betsphere.repository.UserRepository;

@Service
public class UserService {

    private static final Pattern WHITESPACE = Pattern.compile("\\s");

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    public UserService(UserRepository userRepository, PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

    public User getUser(Long id) {
        return userRepository.findById(id).orElseThrow(() -> new NoSuchElementException("User not found."));
    }


    @Transactional
    public User register(User user) {
        // Username
        if (user.getUsername() == null || user.getUsername().trim().isEmpty()) {
            throw new IllegalArgumentException("Username cannot be null or empty.");
        }
        if (user.getUsername().length() < 3 || user.getUsername().length() > 30) {
            throw new IllegalArgumentException("Username must be between 3 and 30 characters.");
        }
        if (!user.getUsername().matches("^[a-zA-Z0-9_]+$")) {
            throw new IllegalArgumentException("Username can only contain letters, numbers and underscores.");
        }
        if (userRepository.findByUsername(user.getUsername()).isPresent()) {
            throw new IllegalArgumentException("Username '" + user.getUsername() + "' is already taken.");
        }

        // Email
        if (user.getEmail() == null || user.getEmail().trim().isEmpty()) {
            throw new IllegalArgumentException("Email cannot be null or empty.");
        }
        if (!user.getEmail().matches("^[A-Za-z0-9+_.-]+@(.+)$")) {
            throw new IllegalArgumentException("Invalid email format.");
        }
        if (userRepository.findByEmail(user.getEmail()).isPresent()) {
            throw new IllegalArgumentException("Email '" + user.getEmail() + "' is already registered.");
        }

        // Password
        if (user.getPassword() == null || user.getPassword().trim().isEmpty()) {
            throw new IllegalArgumentException("Password cannot be null or empty.");
        }
        if (user.getPassword().length() < 8 || user.getPassword().length() > 64) {
            throw new IllegalArgumentException("Password must be between 8 and 64 characters long.");
        }
        if (WHITESPACE.matcher(user.getPassword()).find()) {
            throw new IllegalArgumentException("Password cannot contain whitespace.");
        }
        if (!user.getPassword().matches("^(?=.*[A-Z])(?=.*[a-z])(?=.*\\d)(?=.*[@$!%*?&#_\\-]).{8,64}$")) {
            throw new IllegalArgumentException("Password must contain at least one uppercase letter, one lowercase letter, one number, and one special character.");
        }

        // Age
        if (user.getBirthDate() == null) {
            throw new IllegalArgumentException("Birth date is required.");
        }
        int age = Period.between(user.getBirthDate(), LocalDate.now(ZoneId.systemDefault())).getYears();
        if (age < 18) {
            throw new IllegalArgumentException("User must be 18 or older.");
        }

        user.setPassword(passwordEncoder.encode(user.getPassword()));
        user.setRole(List.of("ROLE_REGISTERED"));
        user.setVerified18(true);
        user.setVirtualBalance(new BigDecimal("0.00"));

        return userRepository.save(user);
    }

    public User getByEmail(String email) {
        return userRepository.findByEmail(email).orElseThrow(() -> new NoSuchElementException("User not found."));
    }

    @Transactional
    public User updateAvatar(Long id, String avatarUrl) {
        User user = getUser(id);
        user.setAvatarUrl(avatarUrl);
        return userRepository.save(user);
    }

    @Transactional
    public User update(Long id, User partialUser) {
        User existingUser = getUser(id);

        if (partialUser.getUsername() != null && !partialUser.getUsername().isBlank()) {
            if (partialUser.getUsername().length() < 3 || partialUser.getUsername().length() > 30) {
                throw new IllegalArgumentException("Username must be between 3 and 30 characters.");
            }
            if (!existingUser.getUsername().equals(partialUser.getUsername()) && userRepository.findByUsername(partialUser.getUsername()).isPresent()) {
                throw new IllegalArgumentException("Username is already taken.");
            }
            existingUser.setUsername(partialUser.getUsername());
        }

        if (partialUser.getPassword() != null && !partialUser.getPassword().isBlank()) {
            if (partialUser.getPassword().length() < 8 || partialUser.getPassword().length() > 64) {
                throw new IllegalArgumentException("Password must be between 8 and 64 characters long.");
            }
            existingUser.setPassword(passwordEncoder.encode(partialUser.getPassword()));
        }

        if (partialUser.getBirthDate() != null) {
            int age = Period.between(partialUser.getBirthDate(), LocalDate.now(ZoneId.systemDefault())).getYears();
            if (age < 18) {
                throw new IllegalArgumentException("User must be 18 or older.");
            }
            existingUser.setBirthDate(partialUser.getBirthDate());
        }

        return userRepository.save(existingUser);
    }

    @Transactional
    public void delete(Long id) {
        if (!userRepository.existsById(id)) {
            throw new NoSuchElementException("User not found.");
        }
        userRepository.deleteById(id);
    }

    public Page<User> getAllUsers(Pageable pageable) {
        return userRepository.findAll(pageable);
    }
    
}
