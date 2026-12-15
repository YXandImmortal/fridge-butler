package com.yx.fridgebutler.util;

import com.wf.captcha.base.Captcha;
import lombok.extern.slf4j.Slf4j;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.OutputStream;
import javax.imageio.ImageIO;

/**
 * 支持自定义背景色的 PNG 验证码
 * <p>
 * 基于 easy-captcha 1.6.2 的 SpecCaptcha 实现，添加了背景色设置能力。
 * </p>
 */
@Slf4j
public final class ThemedSpecCaptcha extends Captcha {

    /**
     * 亮色主题背景色 - #FFFFFF 纯白
     */
    public static final int[] BG_LIGHT = new int[]{255, 255, 255};
    /**
     * 暗色主题背景色 - #1E293B 深蓝灰
     */
    public static final int[] BG_DARK = new int[]{30, 41, 59};

    private Color backgroundColor = Color.WHITE;

    /** 创建空画布验证码实例，宽高与字符长度由后续 setter 设置。 */
    public ThemedSpecCaptcha() {
    }

    /**
     * 创建指定宽高的验证码实例。
     *
     * @param width  图片宽度（像素）
     * @param height 图片高度（像素）
     */
    public ThemedSpecCaptcha(int width, int height) {
        this();
        setWidth(width);
        setHeight(height);
    }

    /**
     * 创建指定宽高和字符个数的验证码实例。
     *
     * @param width  图片宽度（像素）
     * @param height 图片高度（像素）
     * @param len    验证码字符个数
     */
    public ThemedSpecCaptcha(int width, int height, int len) {
        this(width, height);
        setLen(len);
    }


    /**
     * 设置背景色
     *
     * @param rgb RGB 数组，如 new int[]{245, 245, 245}
     */
    public void setBackground(int[] rgb) {
        this.backgroundColor = new Color(rgb[0], rgb[1], rgb[2]);
    }

    /**
     * {@inheritDoc}
     * <p>使用当前设置的背景色将验证码绘制为 PNG 图片并写入输出流。</p>
     */
    @Override
    public boolean out(OutputStream out) {
        return graphicsImage(textChar(), out);
    }

    /**
     * {@inheritDoc}
     * <p>返回带 {@code data:image/png;base64,} 前缀的 PNG Base64 字符串。</p>
     */
    @Override
    public String toBase64() {
        return toBase64("data:image/png;base64,");
    }

    /** 将验证码字符绘制为指定背景色的 PNG 图片并写入输出流。 */
    private boolean graphicsImage(char[] strs, OutputStream out) {
        BufferedImage bi = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D g2d = (Graphics2D) bi.getGraphics();
        try (OutputStream os = out) {
            // 填充背景
            g2d.setColor(backgroundColor);
            g2d.fillRect(0, 0, width, height);
            // 抗锯齿
            g2d.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            // 画干扰圆
            drawOval(2, g2d);
            // 画干扰线
            g2d.setStroke(new BasicStroke(2f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_BEVEL));
            drawBesselLine(1, g2d);
            // 画字符串
            g2d.setFont(getFont());
            FontMetrics fontMetrics = g2d.getFontMetrics();
            int fW = width / strs.length;
            int fSp = (fW - (int) fontMetrics.getStringBounds("W", g2d).getWidth()) / 2;
            for (int i = 0; i < strs.length; i++) {
                g2d.setColor(color());
                int fY = height - ((height - (int) fontMetrics.getStringBounds(String.valueOf(strs[i]), g2d).getHeight()) >> 1);
                g2d.drawString(String.valueOf(strs[i]), i * fW + fSp + 3, fY - 3);
            }
            ImageIO.write(bi, "png", os);
            os.flush();
            return true;
        } catch (IOException e) {
            log.error("生成验证码图片失败", e);
            return false;
        } finally {
            g2d.dispose();
        }
    }
}
