package es.codeurjc.betsphere.unit.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.Optional;
import java.util.stream.Stream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.security.crypto.password.PasswordEncoder;

import es.codeurjc.betsphere.model.User;
import es.codeurjc.betsphere.repository.UserRepository;
import es.codeurjc.betsphere.service.UserService;

class UserProfileValidationTest {

    private static final long USER_ID = 1L;
    private static final String ORIGINAL_NAME = "original_name";
    private static final LocalDate ORIGINAL_BIRTH_DATE = LocalDate.of(1990, 1, 1);

    private final UserRepository repository = mock(UserRepository.class);
    private final PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);
    private final UserService service = new UserService(repository, passwordEncoder);
    private final User existing = new User();

    @BeforeEach
    void setUpAccount() {
        existing.setUsername(ORIGINAL_NAME);
        existing.setPassword("existing-encoded-value");
        existing.setBirthDate(ORIGINAL_BIRTH_DATE);
        when(repository.findById(USER_ID)).thenReturn(Optional.of(existing));
        when(repository.save(existing)).thenReturn(existing);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = "   ")
    void registrationRejectsMissingUsername(String username) {
        User user = new User();
        user.setUsername(username);

        assertThatIllegalArgumentException().isThrownBy(() -> service.register(user))
                .withMessage("Username cannot be null or empty.");
    }

    @Test
    void registrationRejectsWhitespaceInPassword() {
        User user = new User();
        user.setUsername("new_user");
        user.setEmail("new@example.test");
        user.setPassword("Valid\tPass1!");

        assertThatIllegalArgumentException().isThrownBy(() -> service.register(user))
                .withMessage("Password cannot contain whitespace.");
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = "   ")
    void updatePreservesOmittedOrBlankFields(String value) {
        User partial = new User();
        partial.setUsername(value);
        partial.setPassword(value);

        User updated = service.update(USER_ID, partial);

        assertThat(updated.getUsername()).isEqualTo(ORIGINAL_NAME);
        assertThat(updated.getPassword()).isEqualTo("existing-encoded-value");
        assertThat(updated.getBirthDate()).isEqualTo(ORIGINAL_BIRTH_DATE);
    }

    @Test
    void updateAcceptsTheCurrentUsernameWithoutCheckingForADuplicate() {
        User partial = new User();
        partial.setUsername(ORIGINAL_NAME);

        assertThat(service.update(USER_ID, partial).getUsername()).isEqualTo(ORIGINAL_NAME);
        verify(repository, never()).findByUsername(ORIGINAL_NAME);
    }

    @Test
    void updateSavesTheNewUsernameEncodedPasswordAndBirthDate() {
        User partial = new User();
        partial.setUsername("new_name");
        partial.setPassword("NewPass123!");
        partial.setBirthDate(LocalDate.of(1995, 6, 15));
        when(passwordEncoder.encode(partial.getPassword())).thenReturn("new-encoded-value");

        User updated = service.update(USER_ID, partial);

        assertThat(updated.getUsername()).isEqualTo("new_name");
        assertThat(updated.getPassword()).isEqualTo("new-encoded-value");
        assertThat(updated.getBirthDate()).isEqualTo(partial.getBirthDate());
        verify(repository).save(existing);
    }

    @Test
    void updateRejectsAUsernameAlreadyUsedByAnotherAccount() {
        User partial = new User();
        partial.setUsername("taken_name");
        when(repository.findByUsername("taken_name")).thenReturn(Optional.of(new User()));

        assertThatIllegalArgumentException().isThrownBy(() -> service.update(USER_ID, partial))
                .withMessage("Username is already taken.");
        verify(repository, never()).save(existing);
    }

    @ParameterizedTest
    @MethodSource("invalidUsernames")
    void updateRejectsUsernamesOutsideTheLengthLimits(String username) {
        User partial = new User();
        partial.setUsername(username);

        assertThatIllegalArgumentException().isThrownBy(() -> service.update(USER_ID, partial))
                .withMessage("Username must be between 3 and 30 characters.");
    }

    static Stream<String> invalidUsernames() {
        return Stream.of("ab", "a".repeat(31));
    }

    @ParameterizedTest
    @MethodSource("invalidPasswords")
    void updateRejectsPasswordsOutsideTheLengthLimits(String password) {
        User partial = new User();
        partial.setPassword(password);

        assertThatIllegalArgumentException().isThrownBy(() -> service.update(USER_ID, partial))
                .withMessage("Password must be between 8 and 64 characters long.");
    }

    static Stream<String> invalidPasswords() {
        return Stream.of("short", "a".repeat(65));
    }

    @Test
    void updateRejectsABirthDateThatMakesTheUserUnderage() {
        User partial = new User();
        partial.setBirthDate(LocalDate.now().minusYears(17));

        assertThatIllegalArgumentException().isThrownBy(() -> service.update(USER_ID, partial))
                .withMessage("User must be 18 or older.");
        verify(repository, never()).save(existing);
    }
}
