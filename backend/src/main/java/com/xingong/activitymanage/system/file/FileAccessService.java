package com.xingong.activitymanage.system.file;

import com.xingong.activitymanage.activity.constant.ActivityStatus;
import com.xingong.activitymanage.activity.entity.Activity;
import com.xingong.activitymanage.activity.entity.ActivityResult;
import com.xingong.activitymanage.activity.mapper.ActivityMapper;
import com.xingong.activitymanage.activity.mapper.ActivityResultMapper;
import com.xingong.activitymanage.activity.vo.ActivityResultVO;
import com.xingong.activitymanage.activity.vo.ActivityVO;
import com.xingong.activitymanage.common.constant.Constants;
import com.xingong.activitymanage.common.security.LoginUser;
import com.xingong.activitymanage.common.security.SecurityUtils;
import com.xingong.activitymanage.system.entity.SysFile;
import com.xingong.activitymanage.system.mapper.SysFileMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.List;
import java.util.Objects;

/**
 * 成果照片/活动海报的文件访问签名与业务权限校验。
 *
 * <p>图片组件不能携带 Authorization，因此受控文件 URL 使用短期 HMAC 签名
 * （查询参数仅含 expires/signature，不携带 JWT）。签名 URL 由已通过业务权限校验的
 * 列表/详情接口生成；直接访问文件接口时，若没有有效签名，则使用当前 JWT 重新做业务校验。</p>
 */
@Service
public class FileAccessService {

    private static final String RESULT_URL_PREFIX = "/files/activity_result/";
    private static final String POSTER_URL_PREFIX = "/files/activity_poster/";
    private static final String SIGN_PREFIX = "file-access:";

    @org.springframework.beans.factory.annotation.Autowired
    private com.xingong.activitymanage.activity.service.ActivityOrganizationService organizations;
    private final SysFileMapper sysFileMapper;
    private final ActivityResultMapper activityResultMapper;
    private final ActivityMapper activityMapper;
    private final byte[] signingKey;
    private final long expireSeconds;
    private final String resultUploadDir;
    private final String posterUploadDir;

    public FileAccessService(SysFileMapper sysFileMapper,
                             ActivityResultMapper activityResultMapper,
                             ActivityMapper activityMapper,
                             @Value("${token.secret}") String signingSecret,
                             @Value("${file.access.url-expire-seconds:600}") long expireSeconds,
                             @Value("${file.result-upload-dir:upload/activity_result}") String resultUploadDir,
                             @Value("${file.poster-upload-dir:upload/activity_poster}") String posterUploadDir) {
        this.sysFileMapper = sysFileMapper;
        this.activityResultMapper = activityResultMapper;
        this.activityMapper = activityMapper;
        this.signingKey = (SIGN_PREFIX + signingSecret).getBytes(StandardCharsets.UTF_8);
        this.expireSeconds = expireSeconds;
        this.resultUploadDir = resultUploadDir;
        this.posterUploadDir = posterUploadDir;
    }

    /** 生成短期签名 URL；只传 fileId，不传用户身份或业务 URL。 */
    public String signedUrl(Long fileId) {
        if (fileId == null) {
            return null;
        }
        long expires = Instant.now().getEpochSecond() + expireSeconds;
        String signature = sign(fileId, expires);
        return "/api/files/" + fileId + "?expires=" + expires + "&signature=" + signature;
    }

    public void signPosterUrl(ActivityVO vo) {
        if (vo != null && vo.getPosterFileId() != null) {
            vo.setPosterUrl(signedUrl(vo.getPosterFileId()));
        }
    }

    public void signPosterUrls(List<? extends ActivityVO> list) {
        if (list != null) {
            list.forEach(this::signPosterUrl);
        }
    }

    public void signResultUrl(ActivityResultVO vo) {
        if (vo != null && vo.getFileId() != null) {
            vo.setUrl(signedUrl(vo.getFileId()));
        }
    }

    /**
     * 校验访问权并返回可读取的物理文件。
     *
     * @param fileId     sys_file.id
     * @param expires    签名过期时间（epoch 秒），可为空
     * @param signature  HMAC 签名，可为空
     */
    public AuthorizedFile loadAuthorized(Long fileId, Long expires, String signature) {
        if (fileId == null) {
            throw new FileAccessException(404, "文件不存在");
        }
        boolean signed = isSignatureValid(fileId, expires, signature);
        LoginUser user = SecurityUtils.getLoginUser();
        if (!signed && user == null) {
            throw new FileAccessException(401, "请先登录");
        }

        SysFile file = sysFileMapper.selectById(fileId);
        if (file == null || file.getUrl() == null) {
            throw new FileAccessException(404, "文件不存在");
        }
        String url = file.getUrl();
        if (url.startsWith(RESULT_URL_PREFIX)) {
            ActivityResult result = activityResultMapper.selectByFileId(fileId);
            if (result == null) {
                throw new FileAccessException(404, "文件不存在");
            }
            Activity activity = activityMapper.selectById(result.getActivityId());
            if (activity == null) {
                throw new FileAccessException(404, "活动不存在");
            }
            if (!signed && !canReadResult(activity, user)) {
                throw new FileAccessException(403, "无权访问该成果");
            }
            return buildAuthorizedFile(file, resultUploadDir);
        }
        if (url.startsWith(POSTER_URL_PREFIX)) {
            Long activityId = activityMapper.selectActivityIdByPosterFileId(fileId);
            if (activityId == null) {
                // 上传后尚未绑定活动的海报：仅上传者/管理员或有效签名可预览
                if (!signed && !canReadUnattachedPoster(file, user)) {
                    throw new FileAccessException(403, "无权访问该海报");
                }
                return buildAuthorizedFile(file, posterUploadDir);
            }
            Activity activity = activityMapper.selectById(activityId);
            if (activity == null) {
                throw new FileAccessException(404, "活动不存在");
            }
            if (!signed && !canReadPoster(activity, user)) {
                throw new FileAccessException(403, "无权访问该海报");
            }
            return buildAuthorizedFile(file, posterUploadDir);
        }
        throw new FileAccessException(404, "文件不存在");
    }

    private boolean canReadResult(Activity activity, LoginUser user) {
        if (organizations.isOrganizationAdmin(activity)) {
            return true;
        }
        if (hasRole(user, Constants.ROLE_ACTIVITY_OWNER)
                && organizations.isAuthorizedOwner(activity)) {
            return true;
        }
        Integer status = activity.getStatus();
        return hasRole(user, Constants.ROLE_STUDENT)
                && status != null
                && status >= ActivityStatus.PUBLISHED
                && status != ActivityStatus.CANCELLED;
    }

    private boolean canReadPoster(Activity activity, LoginUser user) {
        if (organizations.isOrganizationAdmin(activity)) {
            return true;
        }
        if (hasRole(user, Constants.ROLE_ACTIVITY_OWNER)
                && organizations.isAuthorizedOwner(activity)) {
            return true;
        }
        // 与学生活动详情读取规则保持一致：已发布及之后可见，归档/取消保留历史可见性
        Integer status = activity.getStatus();
        return hasRole(user, Constants.ROLE_STUDENT)
                && status != null
                && status >= ActivityStatus.PUBLISHED;
    }

    private boolean canReadUnattachedPoster(SysFile file, LoginUser user) {
        return Objects.equals(file.getUploaderId(), user.getUserId());
    }

    private boolean hasRole(LoginUser user, String role) {
        return user != null && user.effectiveRoles() != null && user.effectiveRoles().contains(role);
    }

    /** 仅供已完成业务授权的私有附件接口复用路径检查。 */
    public AuthorizedFile scopedResult(long fileId) {
        var file=sysFileMapper.selectById(fileId);
        if(file==null||file.getUrl()==null||!file.getUrl().startsWith("/files/activity_result/"))
            throw com.xingong.activitymanage.common.security.DynamicAccess.denied();
        return buildAuthorizedFile(file,resultUploadDir);
    }

    public AuthorizedFile buildAuthorizedFile(SysFile file, String uploadDir) {
        String storagePath = file.getStoragePath();
        if (storagePath == null || storagePath.isBlank()) {
            throw new FileAccessException(404, "文件不存在");
        }
        try {
            Path base = Paths.get(uploadDir).toAbsolutePath().normalize();
            Path candidate = Paths.get(storagePath).toAbsolutePath().normalize();
            if (!candidate.startsWith(base) || !Files.isRegularFile(candidate)) {
                throw new FileAccessException(404, "文件不存在");
            }
            Path realBase = base.toRealPath();
            Path realFile = candidate.toRealPath();
            if (!realFile.startsWith(realBase)) {
                throw new FileAccessException(403, "文件访问被拒绝");
            }
            return new AuthorizedFile(file, realFile);
        } catch (FileAccessException e) {
            throw e;
        } catch (Exception e) {
            throw new FileAccessException(404, "文件不存在");
        }
    }

    private boolean isSignatureValid(Long fileId, Long expires, String signature) {
        if (expires == null || signature == null || signature.isBlank()) {
            return false;
        }
        if (expires < Instant.now().getEpochSecond()) {
            return false;
        }
        byte[] expected = sign(fileId, expires).getBytes(StandardCharsets.US_ASCII);
        byte[] actual = signature.trim().getBytes(StandardCharsets.US_ASCII);
        return MessageDigest.isEqual(expected, actual);
    }

    private String sign(Long fileId, long expires) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(signingKey, "HmacSHA256"));
            byte[] digest = mac.doFinal((fileId + ":" + expires).getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(digest.length * 2);
            for (byte b : digest) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (Exception e) {
            throw new IllegalStateException("文件签名不可用", e);
        }
    }

    public record AuthorizedFile(SysFile file, Path path) {
    }
}
