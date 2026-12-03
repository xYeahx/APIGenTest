package com.apigentest.service.impl;

import com.apigentest.common.BusinessException;
import com.apigentest.common.ErrorCode;
import com.apigentest.config.CaptchaProperties;
import com.apigentest.service.CaptchaService;
import com.apigentest.vo.CaptchaVO;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import javax.imageio.ImageIO;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.Base64;
import java.util.Locale;
import java.util.UUID;

/**
 * 图形验证码实现：Java2D 绘制字符图片，答案写入 Redis 并设置 TTL，校验后立即删除。
 */
@Service
public class CaptchaServiceImpl implements CaptchaService {

    /** Redis key 前缀：captcha:login:{captchaId} */
    private static final String KEY_PREFIX = "captcha:login:";
    /** 去掉 0/O/1/I 等易混淆字符 */
    private static final String CODE_CHARS = "23456789ABCDEFGHJKLMNPQRSTUVWXYZ";
    private static final int CODE_LENGTH = 4;
    private static final int WIDTH = 128;
    private static final int HEIGHT = 44;
    private static final int FONT_SIZE = 30;

    private final StringRedisTemplate redisTemplate;
    private final CaptchaProperties properties;
    private final SecureRandom random = new SecureRandom();

    public CaptchaServiceImpl(StringRedisTemplate redisTemplate, CaptchaProperties properties) {
        this.redisTemplate = redisTemplate;
        this.properties = properties;
    }

    @Override
    public CaptchaVO generate() {
        String code = randomCode();
        String captchaId = UUID.randomUUID().toString().replace("-", "");
        int ttl = Math.max(properties.getTtlSeconds(), 30);
        redisTemplate.opsForValue().set(KEY_PREFIX + captchaId, code, Duration.ofSeconds(ttl));

        CaptchaVO vo = new CaptchaVO();
        vo.setCaptchaId(captchaId);
        vo.setImageBase64("data:image/png;base64," + renderPng(code));
        vo.setExpiresIn(ttl);
        return vo;
    }

    @Override
    public boolean verifyAndConsume(String captchaId, String captchaCode) {
        if (captchaId == null || captchaId.isBlank() || captchaCode == null || captchaCode.isBlank()) {
            return false;
        }
        String key = KEY_PREFIX + captchaId.trim();
        String expected = redisTemplate.opsForValue().get(key);
        // 一次性消费：先删除再比对，避免同一验证码被反复尝试
        redisTemplate.delete(key);
        return expected != null && constantTimeEquals(expected, captchaCode.trim().toUpperCase(Locale.ROOT));
    }

    private String randomCode() {
        StringBuilder sb = new StringBuilder(CODE_LENGTH);
        for (int i = 0; i < CODE_LENGTH; i++) {
            sb.append(CODE_CHARS.charAt(random.nextInt(CODE_CHARS.length())));
        }
        return sb.toString();
    }

    private String renderPng(String code) {
        BufferedImage image = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setColor(new Color(245, 247, 250));
            g.fillRect(0, 0, WIDTH, HEIGHT);

            // 干扰线
            g.setStroke(new BasicStroke(1.2f));
            for (int i = 0; i < 5; i++) {
                g.setColor(randomColor(140, 220));
                g.drawLine(random.nextInt(WIDTH), random.nextInt(HEIGHT),
                        random.nextInt(WIDTH), random.nextInt(HEIGHT));
            }
            // 噪点
            for (int i = 0; i < 40; i++) {
                g.setColor(randomColor(150, 230));
                g.fillOval(random.nextInt(WIDTH), random.nextInt(HEIGHT), 2, 2);
            }
            // 字符：随机颜色 + 轻微旋转与上下浮动
            int step = (WIDTH - 16) / CODE_LENGTH;
            int baseY = HEIGHT / 2 + FONT_SIZE / 3;
            g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, FONT_SIZE));
            for (int i = 0; i < code.length(); i++) {
                AffineTransform origin = g.getTransform();
                int x = 8 + i * step;
                int y = baseY + random.nextInt(9) - 4;
                g.rotate((random.nextDouble() - 0.5) * 0.6, x + step / 2.0, y);
                g.setColor(randomColor(30, 130));
                g.drawString(String.valueOf(code.charAt(i)), x, y);
                g.setTransform(origin);
            }
            // 边框
            g.setColor(new Color(228, 231, 237));
            g.drawRect(0, 0, WIDTH - 1, HEIGHT - 1);
        } finally {
            g.dispose();
        }
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            ImageIO.write(image, "png", out);
            return Base64.getEncoder().encodeToString(out.toByteArray());
        } catch (IOException e) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "验证码图片生成失败");
        }
    }

    private Color randomColor(int min, int max) {
        int range = Math.max(max - min, 1);
        return new Color(min + random.nextInt(range), min + random.nextInt(range), min + random.nextInt(range));
    }

    private boolean constantTimeEquals(String a, String b) {
        return MessageDigest.isEqual(a.getBytes(StandardCharsets.UTF_8), b.getBytes(StandardCharsets.UTF_8));
    }
}
