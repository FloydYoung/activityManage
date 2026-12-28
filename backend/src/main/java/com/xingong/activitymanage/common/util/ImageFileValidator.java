package com.xingong.activitymanage.common.util;

import com.xingong.activitymanage.common.exception.BusinessException;
import org.springframework.web.multipart.MultipartFile;

import java.util.Locale;

/**
 * 图片上传安全校验：扩展名、Content-Type 与文件魔数三者一致。
 *
 * <p>只依靠扩展名/Content-Type 会允许把任意字节伪装成图片写入公开静态目录，
 * 因此在落盘前读取文件头做最小内容校验。支持 jpg/jpeg/png/webp。</p>
 */
public final class ImageFileValidator {

    private static final byte[] PNG_SIGNATURE = {
            (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A
    };

    private ImageFileValidator() {
    }

    public static void validate(MultipartFile file, byte[] bytes) {
        String ext = extractExt(file.getOriginalFilename());
        String expected = expectedType(ext);
        if (expected == null) {
            throw new BusinessException("仅支持 jpg/png/webp 格式图片");
        }
        String contentType = file.getContentType();
        if (contentType != null && !contentType.isBlank()) {
            String normalized = contentType.toLowerCase(Locale.ROOT);
            boolean typeOk = "image/jpeg".equals(normalized)
                    || "image/png".equals(normalized)
                    || "image/webp".equals(normalized);
            if (!typeOk) {
                throw new BusinessException("仅支持 jpg/png/webp 格式图片");
            }
        }
        String actual = detect(bytes);
        if (!expected.equals(actual)) {
            throw new BusinessException("图片内容与文件格式不匹配");
        }
    }

    private static String expectedType(String ext) {
        if ("jpg".equals(ext) || "jpeg".equals(ext)) {
            return "jpeg";
        }
        if ("png".equals(ext)) {
            return "png";
        }
        if ("webp".equals(ext)) {
            return "webp";
        }
        return null;
    }

    private static String detect(byte[] bytes) {
        if (bytes == null || bytes.length < 3) {
            return null;
        }
        if ((bytes[0] & 0xFF) == 0xFF && (bytes[1] & 0xFF) == 0xD8 && (bytes[2] & 0xFF) == 0xFF) {
            return "jpeg";
        }
        if (bytes.length >= 8) {
            boolean png = true;
            for (int i = 0; i < PNG_SIGNATURE.length; i++) {
                if (bytes[i] != PNG_SIGNATURE[i]) {
                    png = false;
                    break;
                }
            }
            if (png) {
                return "png";
            }
        }
        if (bytes.length >= 12
                && bytes[0] == 'R' && bytes[1] == 'I' && bytes[2] == 'F' && bytes[3] == 'F'
                && bytes[8] == 'W' && bytes[9] == 'E' && bytes[10] == 'B' && bytes[11] == 'P') {
            return "webp";
        }
        return null;
    }

    private static String extractExt(String filename) {
        if (filename == null) {
            return "";
        }
        int idx = filename.lastIndexOf('.');
        if (idx < 0 || idx == filename.length() - 1) {
            return "";
        }
        return filename.substring(idx + 1).toLowerCase(Locale.ROOT);
    }
}
