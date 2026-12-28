package com.xingong.activitymanage.activity.application;

import com.xingong.activitymanage.common.exception.BusinessException;
import com.xingong.activitymanage.common.security.SecurityUtils;
import com.xingong.activitymanage.common.util.ImageFileValidator;
import com.xingong.activitymanage.system.entity.SysFile;
import com.xingong.activitymanage.system.file.FileAccessService;
import com.xingong.activitymanage.system.mapper.SysFileMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

@Component
public class ApplicationFiles {
    private final Path root;
    private final SysFileMapper files;
    private final FileAccessService access;

    public ApplicationFiles(@Value("${file.base-dir:upload}") String base,SysFileMapper files,FileAccessService access) {
        this.root=Path.of(base).toAbsolutePath().normalize().resolve("application_private");
        this.files=files;
        this.access=access;
    }

    public Long save(String category,MultipartFile file) {
        if(!Set.of("策划书","实施方案","预算说明","其他").contains(category)) throw new BusinessException("附件分类不正确");
        if(file.isEmpty() || file.getSize()>5L*1024*1024) throw new BusinessException("附件不能为空或超过5MB");
        String name=file.getOriginalFilename();
        if(name==null || name.length()>255 || name.contains("/") || name.contains("\\")
                || name.chars().anyMatch(Character::isISOControl)) throw new BusinessException("文件名不正确");
        try {
            byte[] bytes=file.getBytes();
            if(name.toLowerCase(Locale.ROOT).endsWith(".pdf")) {
                String pdf=new String(bytes,StandardCharsets.ISO_8859_1);
                if(!"application/pdf".equalsIgnoreCase(file.getContentType()) || !pdf.startsWith("%PDF-")
                        || !pdf.stripTrailing().endsWith("%%EOF")) throw new BusinessException("PDF格式不正确");
            } else ImageFileValidator.validate(file,bytes);
            Files.createDirectories(root);
            if(Files.isSymbolicLink(root)) throw new BusinessException("附件目录异常");
            String key=UUID.randomUUID().toString();
            Path path=root.resolve(key);
            Files.createFile(path);
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override public void afterCompletion(int status) {
                    if(status==STATUS_ROLLED_BACK) {
                        try { Files.deleteIfExists(path); }
                        catch(IOException e) { org.slf4j.LoggerFactory.getLogger(ApplicationFiles.class).warn("附件回滚清理失败",e); }
                    }
                }
            });
            Files.write(path,bytes,StandardOpenOption.WRITE,LinkOption.NOFOLLOW_LINKS);
            SysFile row=new SysFile();
            row.setStorageName(key);
            row.setStoragePath(path.toString());
            row.setOriginalName(name);
            row.setContentType(file.getContentType());
            row.setFileSize(file.getSize());
            row.setUploaderId(SecurityUtils.getUserId());
            files.insert(row);
            return row.getId();
        } catch(IOException e) { throw new BusinessException("附件保存失败"); }
    }

    public FileAccessService.AuthorizedFile load(Long id) {
        SysFile file=files.selectById(id);
        if(file==null || file.getUrl()!=null || Files.isSymbolicLink(root)) throw new BusinessException("立项附件不可用");
        return access.buildAuthorizedFile(file,root.toString());
    }
}
