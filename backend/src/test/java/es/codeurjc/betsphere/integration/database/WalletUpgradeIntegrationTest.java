package es.codeurjc.betsphere.integration.database;

import static org.assertj.core.api.Assertions.assertThat;
import java.sql.DriverManager;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import es.codeurjc.betsphere.model.WalletMovement;
import es.codeurjc.betsphere.service.WalletService;

@SpringBootTest(properties = "betsphere.seeder.enabled=false")
@Testcontainers
class WalletUpgradeIntegrationTest {
    @Container @ServiceConnection
    static final MySQLContainer<?> mysql = new MySQLContainer<>("mysql:8.0");
    @Autowired WalletService wallet;

    @DynamicPropertySource
    static void existingDatabase(DynamicPropertyRegistry registry) throws Exception {
        // Simulate the former users table BEFORE Hibernate updates its mapping.
        try (java.sql.Connection connection = DriverManager.getConnection(mysql.getJdbcUrl(), mysql.getUsername(), mysql.getPassword());
                java.sql.Statement statement = connection.createStatement()) {
            statement.execute("CREATE TABLE users (id BIGINT PRIMARY KEY AUTO_INCREMENT, username VARCHAR(255) NOT NULL, "
                    + "email VARCHAR(255) NOT NULL UNIQUE, password VARCHAR(255) NOT NULL, virtual_balance DOUBLE)");
            statement.execute("INSERT INTO users (username,email,password,virtual_balance) VALUES "
                    + "('legacy1','one@test.example','unused',12.345),('legacy2','two@test.example','unused',NULL),"
                    + "('legacy3','three@test.example','unused',0),('legacy4','four@test.example','unused',99.999)");
        }
    }

    @Test
    void hibernateConvertsExistingBalancesAndJavaCreatesOpeningEntriesOnce() {
        wallet.initializeExistingBalances(); // Repeating startup is safe.
        String[] expected = {"12.35", "0.00", "0.00", "100.00"};
        for (int i = 0; i < expected.length; i++) {
            Long id = (long) i + 1;
            BigDecimal balance = wallet.balance(id).getVirtualBalance();
            assertThat(balance).isEqualByComparingTo(expected[i]);
            org.springframework.data.domain.Page<WalletMovement> history = wallet.history(id, PageRequest.of(0, 10));
            assertThat(history.getTotalElements()).isEqualTo(1);
            assertThat(history.getContent().getFirst().getAmount()).isEqualByComparingTo(balance);
            assertThat(history.getContent().getFirst().getType()).isEqualTo(WalletMovement.Type.OPENING);
        }
    }
}
