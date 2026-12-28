package com.xingong.activitymanage.system.file;

import com.xingong.activitymanage.common.result.Result;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.nio.file.Files;
import java.util.Set;
import java.util.concurrent.TimeUnit;

/**
 * 受控文件读取：成果照片与活动海报。
 *
 * <p>支持两种访问方式：</p>
 * <ol>
 *   <li>已登录用户直接请求，由 Service 按活动归属/角色重新校验；</li>
 *   <li>图片组件使用列表/详情接口返回的短期 HMAC 签名 URL，不携带 JWT。</li>
 * </ol>
 * 未通过任一方式时返回 401/403；文件不存在返回 404。
 */
@RestController
@RequestMapping("/api/files")
public class FileAccessController {

    private static final Set<String> ALLOWED_IMAGE_TYPES = Set.of(
            "image/jpeg", "image/png", "image/webp");

    private final FileAccessService fileAccessService;

    public FileAccessController(FileAccessService fileAccessService) {
        this.fileAccessService = fileAccessService;
    }

    @GetMapping("/{fileId}")
    public ResponseEntity<?> read(@PathVariable Long fileId,
                                  @RequestParam(required = false) Long expires,
                                  @RequestParam(required = false) String signature) {
        try {
            FileAccessService.AuthorizedFile authorized =
                    fileAccessService.loadAuthorized(fileId, expires, signature);
            Resource resource = new FileSystemResource(authorized.path());
            MediaType mediaType = mediaTypeOf(authorized.file().getContentType());
            long size;
            try {
                size = authorized.file().getFileSize() != null && authorized.file().getFileSize() > 0
                        ? authorized.file().getFileSize() : Files.size(authorized.path());
            } catch (Exception e) {
                size = 0;
            }
            ResponseEntity.BodyBuilder builder = ResponseEntity.ok()
                    .contentType(mediaType)
                    .header("X-Content-Type-Options", "nosniff")
                    .cacheControl(CacheControl.maxAge(60, TimeUnit.SECONDS).cachePrivate());
            if (size > 0) {
                builder.contentLength(size);
            }
            return builder.body(resource);
        } catch (FileAccessException e) {
            return ResponseEntity.status(e.getStatus())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Result.error(e.getStatus(), e.getMessage()));
        }
    }

    private MediaType mediaTypeOf(String contentType) {
        if (contentType == null || contentType.isBlank()
                || !ALLOWED_IMAGE_TYPES.contains(contentType.toLowerCase())) {
            return MediaType.APPLICATION_OCTET_STREAM;
        }
        try {
            return MediaType.parseMediaType(contentType);
        } catch (Exception e) {
            return MediaType.APPLICATION_OCTET_STREAM;
        }
    }
}
