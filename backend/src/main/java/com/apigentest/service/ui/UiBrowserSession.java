package com.apigentest.service.ui;

import com.apigentest.entity.UiElement;
import org.openqa.selenium.By;
import org.openqa.selenium.OutputType;
import org.openqa.selenium.TakesScreenshot;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.chrome.ChromeDriver;
import org.openqa.selenium.chrome.ChromeOptions;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.WebDriverWait;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * 一次浏览器会话：负责驱动生命周期、元素定位等待与失败截图。
 * 每个 UI 场景独立启动/关闭浏览器，保证场景之间互不残留登录态与本地存储
 */
public class UiBrowserSession implements AutoCloseable {

    private static final Logger log = LoggerFactory.getLogger(UiBrowserSession.class);
    /** text 定位的次选候选探测时长：首选候选已等满超时，次选只需短探针 */
    private static final long FALLBACK_PROBE_MS = 1000L;

    private final UiRunConfig config;
    private final Path uploadRoot;
    private final WebDriver driver;

    public UiBrowserSession(UiRunConfig config, Path uploadRoot) {
        this.config = config;
        this.uploadRoot = uploadRoot;
        this.driver = createDriver(config);
    }

    private static WebDriver createDriver(UiRunConfig config) {
        if (!"chrome".equalsIgnoreCase(config.getBrowser())) {
            throw new UiStepFailedException("暂不支持的浏览器：" + config.getBrowser() + "（本期仅支持 chrome）");
        }
        ChromeOptions options = new ChromeOptions();
        if (config.isHeadless()) {
            options.addArguments("--headless=new");
        }
        options.addArguments("--window-size=" + config.getWindowWidth() + "," + config.getWindowHeight());
        options.addArguments("--disable-gpu", "--no-first-run", "--no-default-browser-check", "--disable-extensions");
        if (config.isIgnoreCertError()) {
            options.addArguments("--ignore-certificate-errors");
        }
        try {
            return new ChromeDriver(options);
        } catch (Exception e) {
            throw new UiStepFailedException("浏览器启动失败：" + UiMessages.rootMessage(e));
        }
    }

    public WebDriver driver() {
        return driver;
    }

    public UiRunConfig config() {
        return config;
    }

    public long stepTimeoutMs() {
        return config.getStepTimeoutMs();
    }

    /** 当前页面地址；浏览器已崩溃时返回空串，保证失败信息仍可写出 */
    public String currentUrl() {
        try {
            return driver.getCurrentUrl();
        } catch (Exception e) {
            return "";
        }
    }

    public String pageTitle() {
        return driver.getTitle();
    }

    /** 页面可见文本，用于文本存在断言 */
    public String bodyText() {
        try {
            return driver.findElement(By.tagName("body")).getText();
        } catch (Exception e) {
            return "";
        }
    }

    public void sleep(long ms) {
        if (ms <= 0) {
            return;
        }
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new UiStepFailedException("等待被中断");
        }
    }

    /**
     * 定位并等待元素：按候选顺序逐个尝试，首选候选吃满超时，其余候选只做短探针。
     * clickable = true 时要求元素可点击
     */
    public WebElement find(UiElement element, long timeoutMs, boolean clickable) {
        List<By> candidates = UiLocators.candidates(element);
        long budget = timeoutMs;
        for (By by : candidates) {
            WebDriverWait wait = new WebDriverWait(driver, Duration.ofMillis(budget));
            try {
                return clickable
                        ? wait.until(ExpectedConditions.elementToBeClickable(by))
                        : wait.until(ExpectedConditions.visibilityOfElementLocated(by));
            } catch (Exception e) {
                log.debug("定位候选未命中 element={} by={}", element.getName(), by);
            }
            budget = Math.min(budget, FALLBACK_PROBE_MS);
        }
        throw new UiStepFailedException("元素定位超时：" + element.getName() + "（" + UiLocators.describe(element)
                + "），当前页面：" + currentUrl());
    }

    /** 断言场景使用：短探针查找，找不到返回 null（让断言产出"失败"而非抛异常） */
    public WebElement findQuietly(UiElement element) {
        try {
            return find(element, Math.min(stepTimeoutMs(), 3000L), false);
        } catch (UiStepFailedException e) {
            return null;
        }
    }

    /** 元素是否存在（短探针，避免"存在性断言失败"时长时间挂起） */
    public boolean exists(UiElement element, long timeoutMs) {
        List<By> candidates = UiLocators.candidates(element);
        long budget = timeoutMs;
        for (By by : candidates) {
            try {
                new WebDriverWait(driver, Duration.ofMillis(budget))
                        .until(ExpectedConditions.presenceOfElementLocated(by));
                return true;
            } catch (Exception e) {
                log.debug("存在性探测未命中 element={} by={}", element.getName(), by);
            }
            budget = Math.min(budget, FALLBACK_PROBE_MS);
        }
        return false;
    }

    /**
     * 失败截图：落盘到 uploads/ui-screenshot/{yyyyMM}/{executionId}/step-{seq}.png，
     * 返回可直接给前端访问的相对路径；截图失败不影响执行结果
     */
    public String saveScreenshot(long executionId, int seq) {
        try {
            File source = ((TakesScreenshot) driver).getScreenshotAs(OutputType.FILE);
            String month = DateTimeFormatter.ofPattern("yyyyMM").format(LocalDate.now());
            Path dir = uploadRoot.resolve("ui-screenshot").resolve(month).resolve(String.valueOf(executionId));
            Files.createDirectories(dir);
            Path target = dir.resolve("step-" + seq + ".png");
            Files.copy(source.toPath(), target, StandardCopyOption.REPLACE_EXISTING);
            return "/uploads/ui-screenshot/" + month + "/" + executionId + "/step-" + seq + ".png";
        } catch (Exception e) {
            log.warn("UI 失败截图保存失败 executionId={} seq={}", executionId, seq, e);
            return null;
        }
    }

    @Override
    public void close() {
        try {
            driver.quit();
        } catch (Exception e) {
            log.warn("浏览器关闭异常", e);
        }
    }
}
