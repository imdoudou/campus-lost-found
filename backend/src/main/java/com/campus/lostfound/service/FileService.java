package com.campus.lostfound.service;

import com.campus.lostfound.common.BusinessException;
import com.campus.lostfound.config.CampusProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.UUID;

/**
 * 文件上传服务
 * <p>
 * 安全措施（参考 OWASP 文件上传安全建议）：
 * <ol>
 *     <li>不信任浏览器提交的文件扩展名与 MIME 类型，改为读取文件头字节判断真实类型；</li>
 *     <li>服务端生成随机文件名，避免路径穿越与覆盖已有文件；</li>
 *     <li>限制文件大小与允许的类型；</li>
 *     <li>按日期分目录存储，数据库中只保存相对访问路径。</li>
 * </ol>
 */
@Service
@RequiredArgsConstructor
public class FileService {

    private final CampusProperties properties;

    private static final DateTimeFormatter DIR_FORMAT = DateTimeFormatter.ofPattern("yyyy/MM");

    /** 允许的图片类型及其文件头特征 */
    private static final List<ImageType> ALLOWED_TYPES = List.of(
            new ImageType("image/jpeg", ".jpg", new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF}),
            new ImageType("image/png", ".png", new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47}),
            new ImageType("image/gif", ".gif", new byte[]{0x47, 0x49, 0x46, 0x38}),
            new ImageType("image/webp", ".webp", new byte[]{0x52, 0x49, 0x46, 0x46})
    );

    /**
     * 保存图片并返回可访问的相对路径，例如 /uploads/2026/10/xxxx.jpg
     */
    public String uploadImage(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BusinessException("请选择要上传的图片文件");
        }
        long maxSize = properties.getUpload().getMaxSize();
        if (file.getSize() > maxSize) {
            throw new BusinessException("图片大小不能超过 " + (maxSize / 1024 / 1024) + "MB");
        }

        byte[] header;
        try {
            byte[] bytes = file.getBytes();
            header = new byte[Math.min(12, bytes.length)];
            System.arraycopy(bytes, 0, header, 0, header.length);
            ImageType type = detect(header);
            if (type == null) {
                throw new BusinessException("只允许上传 JPG、PNG、GIF、WEBP 格式的图片，且文件内容必须为真实图片");
            }

            String subDir = LocalDate.now().format(DIR_FORMAT);
            Path baseDir = Paths.get(properties.getUpload().getDir()).toAbsolutePath().normalize();
            Path targetDir = baseDir.resolve(subDir).normalize();
            if (!targetDir.startsWith(baseDir)) {
                throw new BusinessException("非法的上传路径");
            }
            Files.createDirectories(targetDir);

            // 服务端生成文件名，忽略用户提交的文件名
            String fileName = UUID.randomUUID().toString().replace("-", "") + type.extension();
            Path target = targetDir.resolve(fileName);
            Files.write(target, bytes);
            return "/uploads/" + subDir + "/" + fileName;
        } catch (IOException e) {
            throw new BusinessException("图片保存失败：" + e.getMessage());
        }
    }

    /** 通过文件头字节判断真实图片类型 */
    private ImageType detect(byte[] header) {
        if (header.length < 4) {
            return null;
        }
        for (ImageType type : ALLOWED_TYPES) {
            byte[] magic = type.magic();
            if (header.length < magic.length) {
                continue;
            }
            boolean match = true;
            for (int i = 0; i < magic.length; i++) {
                if (header[i] != magic[i]) {
                    match = false;
                    break;
                }
            }
            if (match) {
                // WEBP 需要额外校验第 8-11 字节是否为 WEBP
                if ("image/webp".equals(type.mime())) {
                    if (header.length < 12) {
                        return null;
                    }
                    if (header[8] != 'W' || header[9] != 'E' || header[10] != 'B' || header[11] != 'P') {
                        continue;
                    }
                }
                return type;
            }
        }
        return null;
    }

    private record ImageType(String mime, String extension, byte[] magic) {
    }
}
