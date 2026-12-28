package com.xingong.activitymanage.notice.service.impl;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.xingong.activitymanage.common.constant.Constants;
import com.xingong.activitymanage.common.exception.BusinessException;
import com.xingong.activitymanage.common.result.PageResult;
import com.xingong.activitymanage.common.result.ResultCode;
import com.xingong.activitymanage.common.security.SecurityUtils;
import com.xingong.activitymanage.notice.dto.AnnouncementPreviewDTO;
import com.xingong.activitymanage.notice.dto.AnnouncementQuery;
import com.xingong.activitymanage.notice.dto.AnnouncementSaveDTO;
import com.xingong.activitymanage.notice.entity.Announcement;
import com.xingong.activitymanage.notice.mapper.AnnouncementMapper;
import com.xingong.activitymanage.notice.mapper.NoticeMapper;
import com.xingong.activitymanage.notice.service.AnnouncementService;
import com.xingong.activitymanage.notice.vo.AnnouncementPreviewVO;
import com.xingong.activitymanage.notice.vo.AnnouncementVO;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 管理员公告实现。
 *
 * <p>公告本身保存内容/范围/状态；接收明细复用 sys_notice，发送时在同一事务内
 * 批量写入，任一失败即整体回滚。现有自动通知的 afterCommit 语义不受影响。</p>
 */
@Service
public class AnnouncementServiceImpl implements AnnouncementService {

    private static final Logger log = LoggerFactory.getLogger(AnnouncementServiceImpl.class);

    private static final Set<String> SCOPES = Set.of("ALL", "MAJOR", "GRADE", "CLASS", "STUDENT");
    private static final int MAX_CONTENT_CODE_POINTS = 990;
    private static final int MAX_TARGET_DESC = 500;
    private static final int SAMPLE_LIMIT = 20;
    private static final int BATCH_SIZE = 500;

    private final AnnouncementMapper announcementMapper;
    private final NoticeMapper noticeMapper;
    private final ObjectMapper objectMapper;

    public AnnouncementServiceImpl(AnnouncementMapper announcementMapper,
                                   NoticeMapper noticeMapper,
                                   ObjectMapper objectMapper) {
        this.announcementMapper = announcementMapper;
        this.noticeMapper = noticeMapper;
        this.objectMapper = objectMapper;
    }

    @Override
    public PageResult<AnnouncementVO> page(AnnouncementQuery query) {
        requireAdmin();
        if (query.getStatus() != null && query.getStatus() != 0 && query.getStatus() != 1) {
            throw new BusinessException(ResultCode.BAD_REQUEST.getCode(), "公告状态参数不合法");
        }
        if (query.getKeyword() != null) {
            String keyword = query.getKeyword().trim();
            query.setKeyword(keyword.isEmpty() ? null : keyword);
        }
        List<AnnouncementVO> rows = announcementMapper.selectPage(query);
        for (AnnouncementVO row : rows) {
            fillStats(row);
            row.setTargetIds(parseTargetIds(row.getTargetIdsText()));
        }
        long total = announcementMapper.countPage(query);
        return PageResult.of(rows, total);
    }

    @Override
    public AnnouncementVO detail(Long id) {
        requireAdmin();
        AnnouncementVO vo = announcementMapper.selectDetail(id);
        if (vo == null) {
            throw new BusinessException(ResultCode.NOT_FOUND.getCode(), "公告不存在");
        }
        fillStats(vo);
        vo.setTargetIds(parseTargetIds(vo.getTargetIdsText()));
        return vo;
    }

    @Override
    @Transactional
    public Long create(AnnouncementSaveDTO dto) {
        requireAdmin();
        String title = normalizeTitle(dto.getTitle());
        String content = normalizeContent(dto.getContent());
        ScopeTargets target = normalizeTargets(dto.getTargetScope(), dto.getTargetIds(), true);

        Announcement entity = new Announcement();
        entity.setTitle(title);
        entity.setContent(content);
        entity.setSenderId(SecurityUtils.getUserId());
        entity.setTargetScope(target.scope());
        entity.setTargetIds(writeTargetIds(target.validIds()));
        entity.setTargetDesc(target.desc());
        entity.setStatus(0);
        announcementMapper.insert(entity);
        return entity.getId();
    }

    @Override
    @Transactional
    public void update(Long id, AnnouncementSaveDTO dto) {
        requireAdmin();
        Announcement existing = announcementMapper.selectByIdForUpdate(id);
        if (existing == null) {
            throw new BusinessException(ResultCode.NOT_FOUND.getCode(), "公告不存在");
        }
        if (existing.getStatus() != null && existing.getStatus() == 1) {
            throw new BusinessException("已发送公告不能修改");
        }
        String title = normalizeTitle(dto.getTitle());
        String content = normalizeContent(dto.getContent());
        ScopeTargets target = normalizeTargets(dto.getTargetScope(), dto.getTargetIds(), true);

        Announcement update = new Announcement();
        update.setId(id);
        update.setTitle(title);
        update.setContent(content);
        update.setTargetScope(target.scope());
        update.setTargetIds(writeTargetIds(target.validIds()));
        update.setTargetDesc(target.desc());
        if (announcementMapper.updateDraft(update) != 1) {
            throw new BusinessException("公告已发送或状态已变化，无法修改");
        }
    }

    @Override
    @Transactional
    public void delete(Long id) {
        requireAdmin();
        Announcement existing = announcementMapper.selectByIdForUpdate(id);
        if (existing == null) {
            throw new BusinessException(ResultCode.NOT_FOUND.getCode(), "公告不存在");
        }
        if (existing.getStatus() != null && existing.getStatus() == 1) {
            throw new BusinessException("已发送公告不能删除");
        }
        if (announcementMapper.deleteDraft(id) != 1) {
            throw new BusinessException("公告已发送或状态已变化，无法删除");
        }
    }

    @Override
    public AnnouncementPreviewVO preview(AnnouncementPreviewDTO dto) {
        requireAdmin();
        ScopeTargets target = normalizeTargets(dto.getTargetScope(), dto.getTargetIds(), false);
        List<Long> recipients = target.validIds().isEmpty() && !"ALL".equals(target.scope())
                ? Collections.emptyList()
                : announcementMapper.selectRecipientUserIds(target.scope(), target.validIds());
        List<Long> distinctRecipients = recipients == null ? Collections.emptyList() : recipients;

        AnnouncementPreviewVO vo = new AnnouncementPreviewVO();
        vo.setRecipientCount(distinctRecipients.size());
        vo.setTargetDesc(target.desc());
        vo.setInvalidTargetIds(target.invalidIds());
        if (!"ALL".equals(target.scope()) && target.validIds().isEmpty()) {
            vo.setSamples(Collections.emptyList());
        } else {
            vo.setSamples(announcementMapper.selectRecipientSamples(
                    target.scope(), target.validIds(), SAMPLE_LIMIT));
        }
        return vo;
    }

    @Override
    @Transactional
    public void send(Long id) {
        requireAdmin();
        Announcement announcement = announcementMapper.selectByIdForUpdate(id);
        if (announcement == null) {
            throw new BusinessException(ResultCode.NOT_FOUND.getCode(), "公告不存在");
        }
        if (announcement.getStatus() != null && announcement.getStatus() == 1) {
            throw new BusinessException("公告已发送，请勿重复发送");
        }
        String title = normalizeTitle(announcement.getTitle());
        String content = normalizeContent(announcement.getContent());
        // 发送前再次校验范围，防止草稿保存后组织数据变化/ID被删除
        ScopeTargets target = normalizeTargets(announcement.getTargetScope(),
                parseTargetIds(announcement.getTargetIds()), true);

        List<Long> recipients = announcementMapper.selectRecipientUserIds(
                target.scope(), target.validIds());
        if (recipients == null || recipients.isEmpty()) {
            throw new BusinessException("没有符合条件的接收人，公告仍为草稿");
        }
        for (int start = 0; start < recipients.size(); start += BATCH_SIZE) {
            int end = Math.min(start + BATCH_SIZE, recipients.size());
            List<Long> chunk = recipients.subList(start, end);
            int inserted = noticeMapper.insertAnnouncementBatch(id, chunk, title, content);
            if (inserted != chunk.size()) {
                throw new BusinessException("公告通知写入数量异常，发送已回滚");
            }
        }
        if (announcementMapper.updateSent(id, recipients.size(), LocalDateTime.now()) != 1) {
            throw new BusinessException("公告状态更新失败，发送已回滚");
        }
    }

    // ---------- 内部工具 ----------

    private void requireAdmin() {
        if (!SecurityUtils.hasRole(Constants.ROLE_ADMIN)) {
            throw new BusinessException(ResultCode.FORBIDDEN.getCode(), "仅管理员可管理公告");
        }
    }

    private String normalizeTitle(String title) {
        String value = title == null ? null : title.trim();
        if (value == null || value.isEmpty()) {
            throw new BusinessException(ResultCode.BAD_REQUEST.getCode(), "公告标题不能为空");
        }
        if (value.length() > 200) {
            throw new BusinessException(ResultCode.BAD_REQUEST.getCode(), "公告标题不能超过200字");
        }
        return value;
    }

    private String normalizeContent(String content) {
        String value = content == null ? null : content.trim();
        if (value == null || value.isEmpty()) {
            throw new BusinessException(ResultCode.BAD_REQUEST.getCode(), "公告正文不能为空");
        }
        if (value.codePointCount(0, value.length()) > MAX_CONTENT_CODE_POINTS) {
            throw new BusinessException(ResultCode.BAD_REQUEST.getCode(),
                    "公告正文不能超过" + MAX_CONTENT_CODE_POINTS + "个字符");
        }
        return value;
    }

    private ScopeTargets normalizeTargets(String scopeText, List<Long> targetIds, boolean strict) {
        String scope = scopeText == null ? "" : scopeText.trim().toUpperCase();
        if (!SCOPES.contains(scope)) {
            throw new BusinessException(ResultCode.BAD_REQUEST.getCode(), "发送范围不合法");
        }
        if ("ALL".equals(scope)) {
            if (targetIds != null && targetIds.stream().anyMatch(id -> id != null)) {
                throw new BusinessException(ResultCode.BAD_REQUEST.getCode(), "全院学生范围不能指定目标ID");
            }
            return new ScopeTargets(scope, Collections.emptyList(), Collections.emptyList(), "全院学生");
        }

        Set<Long> distinct = new LinkedHashSet<>();
        if (targetIds != null) {
            for (Long id : targetIds) {
                if (id != null) {
                    distinct.add(id);
                }
            }
        }
        if (distinct.isEmpty()) {
            throw new BusinessException(ResultCode.BAD_REQUEST.getCode(), "请选择发送目标");
        }
        List<Long> input = new ArrayList<>(distinct);
        List<Long> existing = announcementMapper.selectExistingTargetIds(scope, input);
        Set<Long> existingSet = new LinkedHashSet<>(existing == null ? Collections.emptyList() : existing);
        List<Long> invalid = new ArrayList<>();
        List<Long> valid = new ArrayList<>();
        for (Long id : input) {
            if (existingSet.contains(id)) {
                valid.add(id);
            } else {
                invalid.add(id);
            }
        }
        if (strict && !invalid.isEmpty()) {
            throw new BusinessException(ResultCode.BAD_REQUEST.getCode(),
                    "存在无效的发送范围目标ID：" + invalid);
        }
        return new ScopeTargets(scope, valid, invalid, buildTargetDesc(scope, valid));
    }

    private String buildTargetDesc(String scope, List<Long> validIds) {
        if (validIds.isEmpty()) {
            return "所选范围（无有效目标）";
        }
        List<String> names = announcementMapper.selectTargetNames(scope, validIds);
        String prefix = switch (scope) {
            case "MAJOR" -> "专业：";
            case "GRADE" -> "年级：";
            case "CLASS" -> "班级：";
            case "STUDENT" -> "学生：";
            default -> "";
        };
        String desc = prefix + String.join("、", names == null ? Collections.emptyList() : names);
        if (desc.codePointCount(0, desc.length()) > MAX_TARGET_DESC) {
            int end = desc.offsetByCodePoints(0, MAX_TARGET_DESC - 1);
            desc = desc.substring(0, end) + "…";
        }
        return desc;
    }

    private String writeTargetIds(List<Long> ids) {
        try {
            return objectMapper.writeValueAsString(ids == null ? Collections.emptyList() : ids);
        } catch (Exception e) {
            throw new BusinessException("发送范围序列化失败");
        }
    }

    private List<Long> parseTargetIds(String json) {
        if (json == null || json.isBlank()) {
            return Collections.emptyList();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<List<Long>>() { });
        } catch (Exception e) {
            log.warn("公告发送范围JSON解析失败: {}", json);
            return Collections.emptyList();
        }
    }

    private void fillStats(AnnouncementVO vo) {
        int actual = vo.getRecipientCount() == null ? 0 : vo.getRecipientCount();
        int stored = vo.getStoredRecipientCount() == null ? 0 : vo.getStoredRecipientCount();
        int read = vo.getReadCount() == null ? 0 : vo.getReadCount();
        vo.setRecipientCount(actual);
        vo.setReadCount(read);
        vo.setUnreadCount(Math.max(0, actual - read));
        vo.setReadRate(actual > 0 ? Math.round(read * 1000.0 / actual) / 10.0 : 0.0);
        boolean mismatch = vo.getStatus() != null && vo.getStatus() == 1 && actual != stored;
        vo.setRecipientCountMismatch(mismatch);
        if (mismatch) {
            log.warn("公告接收人数不一致 announcementId={}, stored={}, actual={}",
                    vo.getId(), stored, actual);
        }
    }

    private record ScopeTargets(String scope, List<Long> validIds, List<Long> invalidIds, String desc) {
    }
}
