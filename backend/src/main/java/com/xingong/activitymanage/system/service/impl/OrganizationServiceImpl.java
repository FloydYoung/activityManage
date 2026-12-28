package com.xingong.activitymanage.system.service.impl;

import com.xingong.activitymanage.common.exception.BusinessException;
import com.xingong.activitymanage.system.dto.OrganizationDTO;
import com.xingong.activitymanage.system.entity.Organization;
import com.xingong.activitymanage.system.mapper.OrganizationMapper;
import com.xingong.activitymanage.system.service.OrganizationService;
import com.xingong.activitymanage.system.vo.OrganizationVO;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

@Service
public class OrganizationServiceImpl implements OrganizationService {
    private final OrganizationMapper mapper;

    public OrganizationServiceImpl(OrganizationMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public List<OrganizationVO> tree() {
        List<OrganizationVO> nodes = mapper.list();
        Map<Long, OrganizationVO> index = new HashMap<>();
        nodes.forEach(node -> index.put(node.getId(), node));
        List<OrganizationVO> roots = new ArrayList<>();
        for (OrganizationVO node : nodes) {
            if (node.getParentId() == null) roots.add(node);
            else index.get(node.getParentId()).getChildren().add(node);
        }
        return roots;
    }

    @Override
    public OrganizationVO detail(Long id) {
        OrganizationVO node = mapper.detail(id);
        if (node == null) throw new BusinessException("组织不存在");
        return node;
    }

    // 组织维护低频，按主键顺序锁定全树，确保移动、启停与新增使用同一份层级关系。
    private Map<Long, Organization> lockTree() {
        Map<Long, Organization> nodes = new HashMap<>();
        mapper.lockTree().forEach(node -> nodes.put(node.getId(), node));
        return nodes;
    }

    private Organization require(Map<Long, Organization> nodes, Long id) {
        Organization node = nodes.get(id);
        if (node == null) throw new BusinessException("组织不存在");
        return node;
    }

    @Override
    @Transactional
    public Long add(OrganizationDTO dto) {
        Map<Long, Organization> nodes = lockTree();
        Organization node = new Organization();
        node.setStatus(1);
        node.setSortOrder(0);
        save(nodes, node, dto);
        return node.getId();
    }

    @Override
    @Transactional
    public void update(Long id, OrganizationDTO dto) {
        Map<Long, Organization> nodes = lockTree();
        save(nodes, require(nodes, id), dto);
    }

    private void save(Map<Long, Organization> nodes, Organization node, OrganizationDTO dto) {
        boolean creating = node.getId() == null;
        boolean moving = !Objects.equals(node.getParentId(), dto.parentId());
        for (Organization other : nodes.values()) {
            if (other == node) continue;
            if (other.getOrgCode().equalsIgnoreCase(dto.orgCode().trim()))
                throw new BusinessException("组织编码已存在");
            if ("SCHOOL".equals(dto.orgType()) && "SCHOOL".equals(other.getOrgType()))
                throw new BusinessException("学校根组织已存在");
        }
        if (!creating && !node.getOrgType().equals(dto.orgType())
                && ("SCHOOL".equals(node.getOrgType()) || "SCHOOL".equals(dto.orgType())))
            throw new BusinessException("不能变更学校根组织类型");

        if (!creating && !node.getOrgType().equals(dto.orgType()) && mapper.hasMajors(node.getId()))
            throw new BusinessException("该组织已关联专业，不能变更组织类型");
        node.setParentId(dto.parentId());
        node.setOrgType(dto.orgType());
        node.setOrgCode(dto.orgCode().trim());
        node.setOrgName(dto.orgName().trim());
        node.setRemark(dto.remark());
        if (dto.sortOrder() != null) node.setSortOrder(dto.sortOrder());
        if (dto.status() != null) node.setStatus(dto.status());
        validate(nodes, node, creating || moving);
        try {
            if (creating) mapper.insert(node);
            else mapper.update(node);
        } catch (DuplicateKeyException e) {
            throw new BusinessException("组织编码或学校根组织已存在");
        }
    }

    private String parentType(String type) {
        return switch (type) {
            case "SCHOOL" -> null;
            case "COLLEGE", "FUNCTIONAL_DEPARTMENT" -> "SCHOOL";
            case "DEPARTMENT" -> "COLLEGE";
            default -> throw new BusinessException("无效组织类型");
        };
    }

    private void validate(Map<Long, Organization> nodes, Organization node, boolean newParent) {
        String expected = parentType(node.getOrgType());
        Organization parent = nodes.get(node.getParentId());
        Set<Long> visited = new HashSet<>();
        visited.add(node.getId());
        for (Long id = node.getParentId(); id != null; id = require(nodes, id).getParentId()) {
            if (!visited.add(id)) throw new BusinessException("上级不能是自身或下级组织");
        }
        if (!Objects.equals(expected, parent == null ? null : parent.getOrgType()))
            throw new BusinessException("上级组织类型不符合层级规则");
        if (parent != null && parent.getStatus() == 0 && (newParent || node.getStatus() == 1))
            throw new BusinessException("上级组织已停用");
        if (node.getId() == null) return;
        if (node.getStatus() == 0 && mapper.hasActiveMembers(node.getId()))
            throw new BusinessException("请先停用或解除该组织下的有效用户归属");
        for (Organization child : nodes.values()) {
            if (!node.getId().equals(child.getParentId())) continue;
            if (!node.getOrgType().equals(parentType(child.getOrgType())))
                throw new BusinessException("组织类型与现有下级不匹配");
            if (node.getStatus() == 0 && child.getStatus() == 1)
                throw new BusinessException("请先停用下级组织");
        }
    }

    @Override
    @Transactional
    public void changeStatus(Long id, int status) {
        Map<Long, Organization> nodes = lockTree();
        Organization node = require(nodes, id);
        if (status != 0 && status != 1) throw new BusinessException("无效状态");
        node.setStatus(status);
        validate(nodes, node, false);
        mapper.update(node);
    }

    @Override
    @Transactional
    public void delete(Long id) {
        Map<Long, Organization> nodes = lockTree();
        require(nodes, id);
        if (nodes.values().stream().anyMatch(n -> id.equals(n.getParentId())))
            throw new BusinessException("存在下级组织，无法删除");
        // 由业务表的限制删除外键保护关联数据。
        try {
            mapper.delete(id);
        } catch (DataIntegrityViolationException e) {
            throw new BusinessException("已有业务数据引用该组织，无法删除");
        }
    }
}
