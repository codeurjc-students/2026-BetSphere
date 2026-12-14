package es.codeurjc.betsphere.e2e.ui;

import static org.assertj.core.api.Assertions.assertThat;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.openqa.selenium.By;
import org.openqa.selenium.Keys;
import org.openqa.selenium.OutputType;
import org.openqa.selenium.chrome.ChromeDriver;
import org.openqa.selenium.support.ui.WebDriverWait;
import org.springframework.beans.factory.annotation.Autowired;
import es.codeurjc.betsphere.model.WalletMovement;
import es.codeurjc.betsphere.model.WalletMovement.Type;
import es.codeurjc.betsphere.service.WalletService;
import es.codeurjc.betsphere.support.BrowserTestSupport;
import io.github.bonigarcia.seljup.Arguments;

class WalletUiE2ETest extends BrowserTestSupport {
    @Autowired WalletService wallet;

    @Test
    void showsFreshBalanceAndPrivatePaginatedMovementsOnDesktopAndMobile(
            @Arguments({"--headless=new"}) ChromeDriver driver) throws Exception {
        signInThroughForm(driver); // Session initially contains a zero balance.
        Long id = accountUsers.findByEmail("user@betsphere.com").orElseThrow().getId();
        String reference = "ui:" + UUID.randomUUID();
        wallet.credit(id, new WalletMovement(null, Type.TEST_CREDIT, new BigDecimal("100"), reference, null));
        WalletMovement debit = null;
        for (int i = 0; i < 11; i++) {
            debit = wallet.debit(id, new WalletMovement(null, Type.BET_STAKE, BigDecimal.ONE, reference + ":" + i, null));
        }
        wallet.reverse(id, debit.getId(), "refund:" + "x".repeat(85));
        String base = "http://127.0.0.1:" + FRONTEND_PORT;
        WebDriverWait wait = new WebDriverWait(driver, Duration.ofSeconds(60));
        driver.get(base + "/profile");
        wait.until(d -> d.findElement(By.cssSelector(".balance-panel")).getText().contains("€90.00"));
        activate(driver, By.linkText("View my history"));
        wait.until(d -> d.findElements(By.cssSelector(".wallet-movements li")).size() == 10);
        assertThat(driver.findElement(By.id("wallet")).getText()).contains("Reversal", "-€1.00", "+€1.00", "Reverses movement #");
        screenshot(driver, "wallet-desktop");
        activate(driver, By.linkText("Older movements"));
        wait.until(d -> d.findElement(By.id("wallet")).getText().contains("Test credit"));
        assertThat(driver.getCurrentUrl()).contains("walletPage=1");
        driver.navigate().refresh();
        wait.until(d -> d.findElement(By.id("wallet")).getText().contains("Test credit"));
        driver.navigate().back();
        wait.until(d -> d.findElement(By.id("wallet")).getText().contains("Reversal"));
        driver.executeCdpCommand("Emulation.setDeviceMetricsOverride", java.util.Map.of(
                "width", 400, "height", 900, "deviceScaleFactor", 1, "mobile", false));
        assertThat(((Number) driver.executeScript("return document.documentElement.scrollWidth <= innerWidth ? 1 : 0")).intValue()).isEqualTo(1);
        driver.executeScript("document.getElementById('wallet').scrollIntoView()");
        screenshot(driver, "wallet-mobile");
        activate(driver, By.xpath("//button[normalize-space()='Refresh wallet']"));
        wait.until(d -> d.findElement(By.cssSelector(".balance-panel")).getText().contains("€90.00"));
        assertThat(driver.findElement(By.tagName("main")).getText()).contains("Recently viewed matches");
    }

    private void activate(ChromeDriver driver, By locator) {
        org.openqa.selenium.WebElement element = driver.findElement(locator);
        driver.executeScript("arguments[0].scrollIntoView({block:'center'}); arguments[0].focus({preventScroll:true});", element);
        assertThat(driver.switchTo().activeElement()).isEqualTo(element);
        new org.openqa.selenium.interactions.Actions(driver).sendKeys(Keys.ENTER).perform();
    }

    private void screenshot(ChromeDriver driver, String name) throws Exception {
        Path directory = Path.of("target", "operations-screenshots");
        Files.createDirectories(directory);
        Files.write(directory.resolve(name + ".png"), driver.getScreenshotAs(OutputType.BYTES));
    }
}
