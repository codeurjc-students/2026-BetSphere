package es.codeurjc.betsphere.integration.database;

import static org.assertj.core.api.Assertions.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageRequest;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import es.codeurjc.betsphere.model.WalletMovement;
import es.codeurjc.betsphere.model.User;
import es.codeurjc.betsphere.model.WalletMovement.Type;
import es.codeurjc.betsphere.repository.UserRepository;
import es.codeurjc.betsphere.service.WalletService;
import es.codeurjc.betsphere.support.MysqlTestConfiguration;

@SpringBootTest
@Import(MysqlTestConfiguration.class)
class WalletIntegrationTest {
    @Autowired WalletService wallet;
    @Autowired es.codeurjc.betsphere.service.UserService profiles;
    @Autowired UserRepository users;
    @Autowired PlatformTransactionManager transactions;
    private Long account() {
        String suffix = UUID.randomUUID().toString();
        return users.saveAndFlush(new User("wallet", suffix + "@test.example", "unused", List.of("ROLE_REGISTERED"),
                LocalDate.of(1990, 1, 1))).getId();
    }
    private WalletMovement credit(Long id, BigDecimal amount, String reference, Type type) {
        return wallet.credit(id, new WalletMovement(null, type, amount, reference, null));
    }
    private WalletMovement debit(Long id, BigDecimal amount, String reference, Type type) {
        return wallet.debit(id, new WalletMovement(null, type, amount, reference, null));
    }
    private BigDecimal balance(Long id) { return wallet.balance(id).getVirtualBalance(); }
    private BigDecimal money(String amount) { return new BigDecimal(amount); }

    @Test
    void reconcilesCreditDebitReversalAndRejectsConflictingRetries() {
        Long id = account();
        credit(id, money("100"), "fund:1", Type.TEST_CREDIT);
        WalletMovement debit = debit(id, money("10"), "bet:1", Type.BET_STAKE);
        assertThat(debit(id, money("10.00"), "bet:1", Type.BET_STAKE).getId()).isEqualTo(debit.getId());
        WalletMovement reversal = wallet.reverse(id, debit.getId(), "refund:1");
        assertThat(wallet.reverse(id, debit.getId(), "refund:1").getId()).isEqualTo(reversal.getId());
        assertThatThrownBy(() -> wallet.reverse(id, debit.getId(), "refund:2")).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> credit(id, money("11"), "bet:1", Type.TEST_CREDIT)).isInstanceOf(IllegalStateException.class);
        assertThat(balance(id)).isEqualByComparingTo("100.00");
        assertThat(wallet.history(id, PageRequest.of(0, 10)).stream().map(WalletMovement::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add)).isEqualByComparingTo(balance(id));
        assertThat(wallet.history(account(), PageRequest.of(0, 10))).isEmpty();
        assertThatThrownBy(() -> wallet.reverse(account(), debit.getId(), "other")).isInstanceOf(java.util.NoSuchElementException.class);
        assertThatThrownBy(() -> wallet.reverse(id, reversal.getId(), "again")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void invalidAmountsAndInsufficientBalanceLeaveNoMovement() {
        Long id = account();
        for (String invalid : List.of("0", "-1", "0.001", "100000000000000000")) {
            assertThatThrownBy(() -> credit(id, money(invalid), "invalid", Type.TEST_CREDIT))
                    .isInstanceOf(IllegalArgumentException.class);
        }
        assertThatThrownBy(() -> debit(id, money("1"), "empty", Type.BET_STAKE)).isInstanceOf(IllegalArgumentException.class);
        assertThat(balance(id)).isEqualByComparingTo("0.00");
        assertThat(wallet.history(id, PageRequest.of(0, 10))).isEmpty();
        credit(id, money("2"), "case-1", Type.TEST_CREDIT);
        credit(id, money("2"), "case-2", Type.TEST_CREDIT);
        assertThat(balance(id)).isEqualByComparingTo("4");
    }

    @Test
    void enclosingTransactionRollsBackBothBalanceAndMovement() {
        Long id = account();
        TransactionTemplate tx = new TransactionTemplate(transactions);
        assertThatThrownBy(() -> tx.executeWithoutResult(status -> {
            credit(id, money("10"), "rollback", Type.DEPOSIT);
            throw new IllegalStateException("simulate failure after wallet write");
        })).isInstanceOf(IllegalStateException.class);
        assertThat(balance(id)).isEqualByComparingTo("0");
        assertThat(wallet.history(id, PageRequest.of(0, 10))).isEmpty();
    }

    @Test
    void profileEditCannotOverwriteAConcurrentWalletCredit() {
        Long id = account();
        TransactionTemplate tx = new TransactionTemplate(transactions);
        tx.executeWithoutResult(status -> {
            User profile = users.findById(id).orElseThrow();
            CompletableFuture.runAsync(() -> credit(id, money("25"), "during-profile", Type.TEST_CREDIT)).join();
            profile.setUsername("changed-profile");
            users.saveAndFlush(profile);
        });
        assertThat(balance(id)).isEqualByComparingTo("25");
        assertThat(users.findById(id).orElseThrow().getUsername()).isEqualTo("changed-profile");
        profiles.updateAvatar(id, "/api/v1/images/demo");
        assertThat(balance(id)).isEqualByComparingTo("25");
        assertThat(users.findById(id).orElseThrow().getAvatarUrl()).isEqualTo("/api/v1/images/demo");
    }

    @Test
    void reversingSpentCreditFailsWithoutChangingHistory() {
        Long id = account();
        WalletMovement credit = credit(id, money("10"), "fund", Type.TEST_CREDIT);
        debit(id, money("8"), "stake", Type.BET_STAKE);
        assertThatThrownBy(() -> wallet.reverse(id, credit.getId(), "undo-fund"))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("Insufficient virtual balance.");
        assertThat(balance(id)).isEqualByComparingTo("2");
        assertThat(wallet.history(id, PageRequest.of(0, 1)).getTotalElements()).isEqualTo(2);
        assertThat(wallet.history(id, PageRequest.of(1, 1)).getContent().getFirst().getId()).isEqualTo(credit.getId());
    }

    @Test
    void concurrentDebitsCannotOverspendAndIdenticalCreditsApplyOnce() {
        Long id = account();
        credit(id, money("100"), "fund", Type.TEST_CREDIT);
        CountDownLatch start = new CountDownLatch(1);
        CompletableFuture<Boolean> first = debitAsync(id, "first", start);
        CompletableFuture<Boolean> second = debitAsync(id, "second", start);
        start.countDown();
        assertThat(List.of(first.join(), second.join())).containsExactlyInAnyOrder(true, false);
        assertThat(balance(id)).isEqualByComparingTo("20");
        CompletableFuture<?> credit1 = CompletableFuture.runAsync(() -> credit(id, money("5"), "same", Type.DEPOSIT));
        CompletableFuture<?> credit2 = CompletableFuture.runAsync(() -> credit(id, money("5"), "same", Type.DEPOSIT));
        CompletableFuture.allOf(credit1, credit2).join();
        assertThat(balance(id)).isEqualByComparingTo("25");
        assertThat(wallet.history(id, PageRequest.of(0, 10)).getTotalElements()).isEqualTo(3);
        profiles.delete(id); // Existing account deletion remains possible with a wallet history.
    }

    private CompletableFuture<Boolean> debitAsync(Long id, String reference, CountDownLatch start) {
        return CompletableFuture.supplyAsync(() -> {
            try { start.await(); } catch (InterruptedException error) { throw new RuntimeException(error); }
            try { debit(id, money("80"), reference, Type.BET_STAKE); return true; }
            catch (IllegalArgumentException error) { return false; }
        });
    }
}
