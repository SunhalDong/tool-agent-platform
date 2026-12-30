package com.unionbigdata.teaching.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.unionbigdata.teaching.common.BusinessException;
import com.unionbigdata.teaching.common.ErrorCode;
import com.unionbigdata.teaching.common.AgentConstants.AgentStatus;
import com.unionbigdata.teaching.common.AgentConstants.EditMode;
import com.unionbigdata.teaching.common.AgentConstants.EntityType;
import com.unionbigdata.teaching.common.AgentConstants.Flag;
import com.unionbigdata.teaching.common.AgentConstants.OutputFormat;
import com.unionbigdata.teaching.common.AgentConstants.ToolType;
import com.unionbigdata.teaching.common.AgentConstants.Type;
import com.unionbigdata.teaching.dto.AgentMcpBindRequest;
import com.unionbigdata.teaching.dto.AgentRecentRequest;
import com.unionbigdata.teaching.dto.AgentSaveRequest;
import com.unionbigdata.teaching.dto.AgentSkillBindRequest;
import com.unionbigdata.teaching.dto.AgentTagCreateRequest;
import com.unionbigdata.teaching.dto.AgentToolAuthRequest;
import com.unionbigdata.teaching.dto.AgentVisibilityRequest;
import com.unionbigdata.teaching.entity.AgentEntity;
import com.unionbigdata.teaching.entity.AgentMcpEntity;
import com.unionbigdata.teaching.entity.AgentSkillEntity;
import com.unionbigdata.teaching.entity.AgentToolEntity;
import com.unionbigdata.teaching.entity.ConversationEntity;
import com.unionbigdata.teaching.entity.EntityTagEntity;
import com.unionbigdata.teaching.entity.McpServerEntity;
import com.unionbigdata.teaching.entity.SkillEntity;
import com.unionbigdata.teaching.entity.SysUserEntity;
import com.unionbigdata.teaching.entity.TagEntity;
import com.unionbigdata.teaching.entity.ToolEntity;
import com.unionbigdata.teaching.entity.UserAgentRecentEntity;
import com.unionbigdata.teaching.mapper.AgentMapper;
import com.unionbigdata.teaching.mapper.AgentMcpMapper;
import com.unionbigdata.teaching.mapper.AgentSkillMapper;
import com.unionbigdata.teaching.mapper.AgentToolMapper;
import com.unionbigdata.teaching.mapper.ConversationMapper;
import com.unionbigdata.teaching.mapper.EntityTagMapper;
import com.unionbigdata.teaching.mapper.McpServerMapper;
import com.unionbigdata.teaching.enums.Visibility;
import com.unionbigdata.teaching.mapper.SkillMapper;
import com.unionbigdata.teaching.mapper.SysUserMapper;
import com.unionbigdata.teaching.mapper.TagMapper;
import com.unionbigdata.teaching.mapper.ToolMapper;
import com.unionbigdata.teaching.mapper.UserAgentRecentMapper;
import com.unionbigdata.teaching.service.IAgentService;
import com.unionbigdata.teaching.service.IModelCatalogService;
import com.unionbigdata.teaching.vo.AgentDetailVO;
import com.unionbigdata.teaching.vo.AgentListVO;
import com.unionbigdata.teaching.vo.AgentMcpBindingVO;
import com.unionbigdata.teaching.vo.AgentOptionsVO;
import com.unionbigdata.teaching.vo.AgentPublishVO;
import com.unionbigdata.teaching.vo.AgentRecentVO;
import com.unionbigdata.teaching.vo.AgentSkillBindingVO;
import com.unionbigdata.teaching.vo.AgentToolBindingVO;
import com.unionbigdata.teaching.vo.McpOptionVO;
import com.unionbigdata.teaching.vo.SkillOptionVO;
import com.unionbigdata.teaching.vo.TagVO;
import com.unionbigdata.teaching.vo.ToolOptionVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class AgentServiceImpl implements IAgentService {

    private static final long MAX_AVATAR_BYTES = 2L * 1024 * 1024;
    private static final Set<String> AVATAR_CONTENT_TYPES = Set.of(
            "image/jpeg", "image/png", "image/gif", "image/webp");
    private static final Set<String> AVATAR_EXTENSIONS = Set.of("jpg", "jpeg", "png", "gif", "webp");
    private static final Path AVATAR_DIR = Paths.get(System.getProperty("user.dir"), "uploads", "avatars")
            .toAbsolutePath().normalize();

    private final AgentMapper agentMapper;
    private final AgentMcpMapper agentMcpMapper;
    private final AgentToolMapper agentToolMapper;
    private final AgentSkillMapper agentSkillMapper;
    private final ConversationMapper conversationMapper;
    private final TagMapper tagMapper;
    private final EntityTagMapper entityTagMapper;
    private final UserAgentRecentMapper recentMapper;
    private final SysUserMapper sysUserMapper;
    private final McpServerMapper mcpServerMapper;
    private final ToolMapper toolMapper;
    private final SkillMapper skillMapper;
    private final IModelCatalogService modelCatalogService;
    private final ObjectMapper objectMapper;

    // ---------------------------------------------------------------------
    // 查询
    // ---------------------------------------------------------------------

    @Override
    public IPage<AgentListVO> pageAgents(long page, long size, String keyword, Integer status, Integer isPublic,
                                         Long tagId, Long currentUserId) {
        if (page < 1) {
            throw badRequest("page 必须大于等于 1");
        }
        if (size < 1) {
            throw badRequest("size 必须大于等于 1");
        }
        long safeSize = Math.min(size, 100);
        if (status != null && status != AgentStatus.DRAFT && status != AgentStatus.PUBLISHED && status != AgentStatus.OFFLINE) {
            throw badRequest("status 只能是 0、1 或 2");
        }
        if (isPublic != null && isPublic != Flag.OFF && isPublic != Flag.ON) {
            throw badRequest("isPublic 只能是 0 或 1");
        }
        requireUser(currentUserId);

        String kw = trimToNull(keyword);
        LambdaQueryWrapper<AgentEntity> qw = new LambdaQueryWrapper<>();
        qw.and(w -> w.eq(AgentEntity::getUserId, currentUserId)
                .or().eq(AgentEntity::getStatus, AgentStatus.PUBLISHED)
                .eq(AgentEntity::getIsPublic, Flag.ON));
        if (status == null) {
            qw.ne(AgentEntity::getStatus, AgentStatus.OFFLINE);
        } else {
            qw.eq(AgentEntity::getStatus, status);
        }
        if (isPublic != null) {
            qw.eq(AgentEntity::getIsPublic, isPublic);
        }
        if (kw != null) {
            qw.and(w -> w.like(AgentEntity::getName, kw).or().like(AgentEntity::getDescription, kw));
        }
        if (tagId != null) {
            List<EntityTagEntity> tagLinks = entityTagMapper.selectList(new LambdaQueryWrapper<EntityTagEntity>()
                    .eq(EntityTagEntity::getEntityType, EntityType.AGENT)
                    .eq(EntityTagEntity::getTagId, tagId));
            Set<Long> taggedAgentIds = tagLinks.stream().map(EntityTagEntity::getEntityId).collect(Collectors.toSet());
            if (taggedAgentIds.isEmpty()) {
                Page<AgentListVO> empty = new Page<>(page, safeSize, 0);
                empty.setRecords(new ArrayList<>());
                return empty;
            }
            qw.in(AgentEntity::getId, taggedAgentIds);
        }
        // 列表固定按主键升序，避免切换公开/私密或编辑后因 updated_at 变化而重新排序。
        qw.orderByAsc(AgentEntity::getId);

        Page<AgentEntity> entityPage = agentMapper.selectPage(new Page<>(page, safeSize), qw);
        Page<AgentListVO> voPage = new Page<>(entityPage.getCurrent(), entityPage.getSize(), entityPage.getTotal());
        voPage.setRecords(toListVOs(entityPage.getRecords()));
        return voPage;
    }

    @Override
    public AgentDetailVO getAgentDetail(Long id, Long currentUserId) {
        requireUser(currentUserId);
        AgentEntity entity = requireReadable(id, currentUserId);
        AgentDetailVO vo = new AgentDetailVO();
        BeanUtils.copyProperties(toListVOs(Collections.singletonList(entity)).get(0), vo);

        vo.setSystemPrompt(entity.getSystemPrompt());
        vo.setModelProvider(entity.getModelProvider());
        vo.setModelName(entity.getModelName());
        vo.setTemperature(entity.getTemperature());
        vo.setTopP(entity.getTopP());
        vo.setMaxTokens(entity.getMaxTokens());
        vo.setHistoryRounds(entity.getHistoryRounds());
        vo.setOutputFormat(entity.getOutputFormat());
        vo.setOpeningMessage(entity.getOpeningMessage());
        vo.setSuggestedQuestions(parseSuggestions(entity.getSuggestedQuestions()));
        vo.setDeepThinking(entity.getDeepThinking());

        // 已挂载 MCP 服务
        List<AgentMcpEntity> mcpLinks = agentMcpMapper.selectList(new LambdaQueryWrapper<AgentMcpEntity>()
                .eq(AgentMcpEntity::getAgentId, id).orderByAsc(AgentMcpEntity::getId));
        List<Long> mcpIds = mcpLinks.stream().map(AgentMcpEntity::getMcpServerId).filter(Objects::nonNull).toList();
        Map<Long, McpServerEntity> serverMap = mcpIds.isEmpty() ? Collections.emptyMap()
                : mcpServerMapper.selectByIds(mcpIds).stream().collect(Collectors.toMap(McpServerEntity::getId, Function.identity()));
        List<AgentMcpBindingVO> mcpVos = new ArrayList<>();
        for (Long mcpId : mcpIds) {
            McpServerEntity server = serverMap.get(mcpId);
            if (server == null) {
                continue;
            }
            AgentMcpBindingVO m = new AgentMcpBindingVO();
            m.setId(server.getId());
            m.setName(server.getName());
            m.setDescription(server.getDescription());
            m.setStatus(server.getStatus());
            mcpVos.add(m);
        }
        vo.setMcpServers(mcpVos);

        // 工具白名单（enabled=1 的授权项）
        List<AgentToolEntity> toolLinks = agentToolMapper.selectList(new LambdaQueryWrapper<AgentToolEntity>()
                .eq(AgentToolEntity::getAgentId, id).eq(AgentToolEntity::getEnabled, Flag.ON)
                .orderByAsc(AgentToolEntity::getToolId));
        List<Long> toolIds = toolLinks.stream().map(AgentToolEntity::getToolId).filter(Objects::nonNull).toList();
        Map<Long, ToolEntity> toolMap = toolIds.isEmpty() ? Collections.emptyMap()
                : toolMapper.selectByIds(toolIds).stream().collect(Collectors.toMap(ToolEntity::getId, Function.identity()));
        List<AgentToolBindingVO> toolVos = new ArrayList<>();
        for (AgentToolEntity link : toolLinks) {
            ToolEntity tool = toolMap.get(link.getToolId());
            if (tool == null) {
                continue;
            }
            AgentToolBindingVO tv = new AgentToolBindingVO();
            tv.setToolId(tool.getId());
            tv.setToolCode(tool.getToolCode());
            tv.setName(tool.getName());
            tv.setDescription(tool.getDescription());
            tv.setToolType(tool.getToolType());
            tv.setMcpServerId(tool.getMcpServerId());
            tv.setStatus(tool.getStatus());
            tv.setEnabled(link.getEnabled());
            toolVos.add(tv);
        }
        vo.setTools(toolVos);

        // Skill 绑定
        List<AgentSkillEntity> skillLinks = agentSkillMapper.selectList(new LambdaQueryWrapper<AgentSkillEntity>()
                .eq(AgentSkillEntity::getAgentId, id).orderByAsc(AgentSkillEntity::getSortOrder).orderByAsc(AgentSkillEntity::getId));
        List<Long> skillIds = skillLinks.stream().map(AgentSkillEntity::getSkillId).filter(Objects::nonNull).toList();
        Map<Long, SkillEntity> skillMap = skillIds.isEmpty() ? Collections.emptyMap()
                : skillMapper.selectByIds(skillIds).stream().collect(Collectors.toMap(SkillEntity::getId, Function.identity()));
        List<AgentSkillBindingVO> skillVos = new ArrayList<>();
        for (AgentSkillEntity link : skillLinks) {
            SkillEntity skill = skillMap.get(link.getSkillId());
            if (skill == null) {
                continue;
            }
            AgentSkillBindingVO sv = new AgentSkillBindingVO();
            sv.setSkillId(skill.getId());
            sv.setName(skill.getName());
            sv.setDescription(skill.getDescription());
            sv.setVersion(skill.getVersion());
            sv.setEnabled(link.getEnabled());
            sv.setSortOrder(link.getSortOrder());
            skillVos.add(sv);
        }
        vo.setSkills(skillVos);
        return vo;
    }

    // ---------------------------------------------------------------------
    // 增删改
    // ---------------------------------------------------------------------

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createAgent(AgentSaveRequest request, Long currentUserId) {
        requireUser(currentUserId);
        String name = requireName(request);
        if (nameExists(currentUserId, name, null)) {
            throw conflict("Agent 名称已存在：" + name);
        }
        AgentEntity entity = buildEntity(request, name);
        entity.setUserId(currentUserId);
        entity.setStatus(AgentStatus.DRAFT);
        entity.setUpdatedBy(currentUserId);
        agentMapper.insert(entity);
        replaceAgentTags(entity.getId(), request.getTagIds());
        return entity.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateAgent(Long id, AgentSaveRequest request, Long currentUserId) {
        requireUser(currentUserId);
        AgentEntity existing = requireOwned(id, currentUserId);
        String name = requireName(request);
        if (nameExists(currentUserId, name, existing.getId())) {
            throw conflict("Agent 名称已存在：" + name);
        }
        AgentEntity entity = buildEntity(request, name);
        entity.setId(existing.getId());
        entity.setUpdatedBy(currentUserId);
        agentMapper.updateById(entity);
        replaceAgentTags(existing.getId(), request.getTagIds());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteAgent(Long id, Long currentUserId) {
        requireUser(currentUserId);
        AgentEntity existing = requireOwned(id, currentUserId);
        // 先删除该 Agent 名下的所有对话（message 表外键配置了 ON DELETE CASCADE，会自动级联删除历史消息）
        conversationMapper.delete(new LambdaQueryWrapper<ConversationEntity>()
                .eq(ConversationEntity::getAgentId, existing.getId()));
        recentMapper.delete(new LambdaQueryWrapper<UserAgentRecentEntity>()
                .eq(UserAgentRecentEntity::getAgentId, existing.getId()));
        entityTagMapper.delete(new LambdaQueryWrapper<EntityTagEntity>()
                .eq(EntityTagEntity::getEntityType, EntityType.AGENT)
                .eq(EntityTagEntity::getEntityId, existing.getId()));
        // 物理删除 Agent（agent_mcp / agent_tool / agent_skill 通过外键 ON DELETE CASCADE 自动清理）
        agentMapper.deleteById(existing.getId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateAgentVisibility(Long id, AgentVisibilityRequest request, Long currentUserId) {
        requireUser(currentUserId);
        AgentEntity existing = requireOwned(id, currentUserId);
        if (request == null || request.getIsPublic() == null
                || (request.getIsPublic() != Flag.OFF && request.getIsPublic() != Flag.ON)) {
            throw badRequest("isPublic 只能是 0 或 1");
        }
        agentMapper.update(null, new LambdaUpdateWrapper<AgentEntity>()
                .eq(AgentEntity::getId, existing.getId())
                .set(AgentEntity::getIsPublic, request.getIsPublic())
                .set(AgentEntity::getUpdatedBy, currentUserId));
    }

    // ---------------------------------------------------------------------
    // MCP / Tool / Skill 绑定
    // ---------------------------------------------------------------------

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void bindMcp(Long id, AgentMcpBindRequest request, Long currentUserId) {
        requireUser(currentUserId);
        AgentEntity agent = requireOwned(id, currentUserId);
        if (request == null || request.getMcpServerIds() == null) {
            throw badRequest("mcpServerIds 不能为空");
        }
        LinkedHashSet<Long> newIds = toIdSet(request.getMcpServerIds(), "mcpServerIds");
        for (Long serverId : newIds) {
            McpServerEntity server = mcpServerMapper.selectById(serverId);
            if (server == null) {
                throw new BusinessException(ErrorCode.NOT_FOUND, "MCP 服务不存在：" + serverId);
            }
            if (!Objects.equals(server.getUserId(), currentUserId) && !Integer.valueOf(Flag.ON).equals(server.getIsPublic())) {
                throw forbidden("无权挂载该 MCP 服务：" + serverId);
            }
            if (server.getStatus() == null || server.getStatus() != 1) {
                throw badRequest("MCP 服务未启用或已归档：" + server.getName());
            }
        }

        List<AgentMcpEntity> oldLinks = agentMcpMapper.selectList(new LambdaQueryWrapper<AgentMcpEntity>()
                .eq(AgentMcpEntity::getAgentId, agent.getId()));
        Set<Long> oldIds = oldLinks.stream().map(AgentMcpEntity::getMcpServerId).collect(Collectors.toSet());
        Set<Long> removedIds = oldIds.stream().filter(old -> !newIds.contains(old)).collect(Collectors.toSet());

        agentMcpMapper.delete(new LambdaQueryWrapper<AgentMcpEntity>().eq(AgentMcpEntity::getAgentId, agent.getId()));
        for (Long serverId : newIds) {
            agentMcpMapper.insert(new AgentMcpEntity().setAgentId(agent.getId()).setMcpServerId(serverId));
        }

        if (!removedIds.isEmpty()) {
            List<ToolEntity> removedTools = toolMapper.selectList(new LambdaQueryWrapper<ToolEntity>()
                    .in(ToolEntity::getMcpServerId, removedIds));
            List<Long> removedToolIds = removedTools.stream().map(ToolEntity::getId).toList();
            if (!removedToolIds.isEmpty()) {
                agentToolMapper.delete(new LambdaQueryWrapper<AgentToolEntity>()
                        .eq(AgentToolEntity::getAgentId, agent.getId())
                        .in(AgentToolEntity::getToolId, removedToolIds));
            }
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void bindTools(Long id, AgentToolAuthRequest request, Long currentUserId) {
        requireUser(currentUserId);
        AgentEntity agent = requireOwned(id, currentUserId);
        if (request == null || request.getToolIds() == null) {
            throw badRequest("toolIds 不能为空");
        }
        LinkedHashSet<Long> newToolIds = toIdSet(request.getToolIds(), "toolIds");

        Set<Long> mountedMcpIds = agentMcpMapper.selectList(new LambdaQueryWrapper<AgentMcpEntity>()
                        .eq(AgentMcpEntity::getAgentId, agent.getId()))
                .stream().map(AgentMcpEntity::getMcpServerId).collect(Collectors.toSet());

        for (Long toolId : newToolIds) {
            ToolEntity tool = toolMapper.selectById(toolId);
            if (tool == null) {
                throw new BusinessException(ErrorCode.TOOL_NOT_FOUND, "Tool 不存在：" + toolId);
            }
            if (tool.getStatus() == null || tool.getStatus() != Flag.ON) {
                throw badRequest("工具已禁用：" + tool.getName());
            }
            String type = tool.getToolType();
            if (ToolType.MCP.equals(type)) {
                if (tool.getMcpServerId() == null || !mountedMcpIds.contains(tool.getMcpServerId())) {
                    throw new BusinessException(ErrorCode.TOOL_NOT_BOUND,
                            "Tool 未绑定到当前 Agent（所属 MCP 服务未挂载）：" + tool.getName());
                }
                McpServerEntity server = mcpServerMapper.selectById(tool.getMcpServerId());
                if (server == null || server.getStatus() == null || server.getStatus() != Flag.ON) {
                    throw new BusinessException(ErrorCode.TOOL_NOT_BOUND,
                            "Tool 所属 MCP 服务不可用：" + tool.getName());
                }
            } else if (ToolType.CUSTOM.equals(type)) {
                if (!Objects.equals(tool.getUserId(), currentUserId)) {
                    throw forbidden("无权授权该 CUSTOM 工具：" + tool.getName());
                }
            } else if (ToolType.BUILTIN.equals(type)) {
                if (tool.getUserId() != null) {
                    throw badRequest("BUILTIN 工具的 user_id 必须为空：" + tool.getName());
                }
            } else {
                throw badRequest("未知的工具类型：" + type);
            }
        }

        agentToolMapper.delete(new LambdaQueryWrapper<AgentToolEntity>()
                .eq(AgentToolEntity::getAgentId, agent.getId()));
        for (Long toolId : newToolIds) {
            agentToolMapper.insert(new AgentToolEntity()
                    .setAgentId(agent.getId()).setToolId(toolId).setEnabled(Flag.ON));
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void bindSkills(Long id, AgentSkillBindRequest request, Long currentUserId) {
        requireUser(currentUserId);
        AgentEntity agent = requireOwned(id, currentUserId);
        if (request == null || request.getSkills() == null) {
            throw badRequest("skills 不能为空");
        }
        LinkedHashMap<Long, AgentSkillBindRequest.SkillBindingItem> items = new LinkedHashMap<>();
        for (AgentSkillBindRequest.SkillBindingItem item : request.getSkills()) {
            if (item == null || item.getSkillId() == null) {
                throw badRequest("skillId 不能为空");
            }
            if (items.put(item.getSkillId(), item) != null) {
                throw badRequest("Skill 重复：" + item.getSkillId());
            }
            SkillEntity skill = skillMapper.selectById(item.getSkillId());
            if (skill == null) {
                throw new BusinessException(ErrorCode.SKILL_NOT_FOUND, "Skill 不存在：" + item.getSkillId());
            }
            if (!Objects.equals(skill.getUserId(), currentUserId)) {
                throw forbidden("无权挂载该 Skill：" + item.getSkillId());
            }
            if (skill.getStatus() == null || skill.getStatus() != Flag.ON) {
                throw badRequest("Skill 未启用：" + skill.getName());
            }
            if (!StringUtils.hasText(skill.getPublishedVersion())) {
                throw badRequest("Skill 尚未发布：" + skill.getName());
            }
            if (item.getEnabled() != null && item.getEnabled() != Flag.OFF && item.getEnabled() != Flag.ON) {
                throw badRequest("enabled 只能是 0 或 1");
            }
            if (item.getSortOrder() != null && item.getSortOrder() < 0) {
                throw badRequest("sortOrder 不能小于 0");
            }
        }
        agentSkillMapper.delete(new LambdaQueryWrapper<AgentSkillEntity>()
                .eq(AgentSkillEntity::getAgentId, agent.getId()));
        int index = 0;
        for (AgentSkillBindRequest.SkillBindingItem item : items.values()) {
            int enabled = item.getEnabled() == null ? Flag.ON : item.getEnabled();
            int sort = item.getSortOrder() == null ? index : item.getSortOrder();
            agentSkillMapper.insert(new AgentSkillEntity()
                    .setAgentId(agent.getId())
                    .setSkillId(item.getSkillId())
                    .setEnabled(enabled)
                    .setSortOrder(sort));
            index++;
        }
    }

    // ---------------------------------------------------------------------
    // 最近使用
    // ---------------------------------------------------------------------

    @Override
    public List<AgentRecentVO> listRecent(Long currentUserId) {
        requireUser(currentUserId);
        List<UserAgentRecentEntity> recents = recentMapper.selectList(new LambdaQueryWrapper<UserAgentRecentEntity>()
                .eq(UserAgentRecentEntity::getUserId, currentUserId)
                .orderByDesc(UserAgentRecentEntity::getPinned)
                .orderByDesc(UserAgentRecentEntity::getLastUsedAt)
                .orderByDesc(UserAgentRecentEntity::getId));
        if (recents.isEmpty()) {
            return new ArrayList<>();
        }
        List<Long> agentIds = recents.stream().map(UserAgentRecentEntity::getAgentId).filter(Objects::nonNull).distinct().toList();
        Map<Long, AgentEntity> agentMap = agentIds.isEmpty() ? Collections.emptyMap()
                : agentMapper.selectByIds(agentIds).stream().collect(Collectors.toMap(AgentEntity::getId, Function.identity()));
        List<AgentRecentVO> result = new ArrayList<>();
        for (UserAgentRecentEntity recent : recents) {
            AgentEntity agent = agentMap.get(recent.getAgentId());
            if (agent == null || agent.getStatus() == null || agent.getStatus() == AgentStatus.OFFLINE) {
                continue;
            }
            if (!Objects.equals(agent.getUserId(), currentUserId)
                    && (agent.getStatus() != AgentStatus.PUBLISHED || !Objects.equals(agent.getIsPublic(), Flag.ON))) {
                continue;
            }
            AgentRecentVO vo = new AgentRecentVO();
            vo.setId(recent.getId());
            vo.setAgentId(agent.getId());
            vo.setName(agent.getName());
            vo.setDescription(agent.getDescription());
            vo.setAvatar(agent.getAvatar());
            vo.setStatus(agent.getStatus());
            vo.setPinned(recent.getPinned());
            vo.setLastUsedAt(recent.getLastUsedAt());
            result.add(vo);
        }
        return result;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void touchRecent(AgentRecentRequest request, Long currentUserId) {
        requireUser(currentUserId);
        if (request == null || request.getAgentId() == null) {
            throw badRequest("agentId 不能为空");
        }
        if (request.getPinned() != null && request.getPinned() != Flag.OFF && request.getPinned() != Flag.ON) {
            throw badRequest("pinned 只能是 0 或 1");
        }
        AgentEntity agent = agentMapper.selectById(request.getAgentId());
        if (agent == null || agent.getStatus() == null || agent.getStatus() == AgentStatus.OFFLINE) {
            throw new BusinessException(ErrorCode.AGENT_NOT_FOUND, "Agent 不存在：" + request.getAgentId());
        }
        if (!Objects.equals(agent.getUserId(), currentUserId)
                && (agent.getStatus() != AgentStatus.PUBLISHED || !Objects.equals(agent.getIsPublic(), Flag.ON))) {
            throw forbidden("无权使用该 Agent");
        }
        List<UserAgentRecentEntity> recentMatches = recentMapper.selectList(new LambdaQueryWrapper<UserAgentRecentEntity>()
                .eq(UserAgentRecentEntity::getUserId, currentUserId)
                .eq(UserAgentRecentEntity::getAgentId, request.getAgentId())
                .orderByAsc(UserAgentRecentEntity::getId));
        UserAgentRecentEntity existing = recentMatches.isEmpty() ? null : recentMatches.get(0);
        LocalDateTime now = LocalDateTime.now();
        if (existing == null) {
            UserAgentRecentEntity recent = new UserAgentRecentEntity()
                    .setUserId(currentUserId)
                    .setAgentId(request.getAgentId())
                    .setPinned(request.getPinned() == null ? Flag.OFF : request.getPinned())
                    .setLastUsedAt(now);
            recentMapper.insert(recent);
        } else {
            existing.setLastUsedAt(now);
            if (request.getPinned() != null) {
                existing.setPinned(request.getPinned());
            }
            recentMapper.updateById(existing);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void removeRecent(Long recentId, Long currentUserId) {
        requireUser(currentUserId);
        UserAgentRecentEntity recent = recentMapper.selectById(recentId);
        if (recent == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "最近使用记录不存在：" + recentId);
        }
        if (!Objects.equals(recent.getUserId(), currentUserId)) {
            throw forbidden("无权删除该最近使用记录");
        }
        recentMapper.deleteById(recentId);
    }

    // ---------------------------------------------------------------------
    // 发布 & 选项
    // ---------------------------------------------------------------------

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AgentPublishVO publishAgent(Long id, Long currentUserId) {
        requireUser(currentUserId);
        AgentEntity agent = requireOwned(id, currentUserId);
        String nextVersion = nextVersion(agent.getPublishedVersion());
        LocalDateTime now = LocalDateTime.now();
        agentMapper.update(null, new LambdaUpdateWrapper<AgentEntity>()
                .eq(AgentEntity::getId, agent.getId())
                .set(AgentEntity::getStatus, AgentStatus.PUBLISHED)
                .set(AgentEntity::getPublishedVersion, nextVersion)
                .set(AgentEntity::getPublishedAt, now)
                .set(AgentEntity::getUpdatedBy, currentUserId));
        return new AgentPublishVO(nextVersion, now, AgentStatus.PUBLISHED);
    }

    @Override
    public AgentOptionsVO getOptions(Long currentUserId) {
        requireUser(currentUserId);
        AgentOptionsVO options = new AgentOptionsVO();

        List<McpServerEntity> servers = mcpServerMapper.selectList(new LambdaQueryWrapper<McpServerEntity>()
                .eq(McpServerEntity::getStatus, Flag.ON)
                // 可挂载的 MCP：启用中的公开服务，或自己的服务（与 MCP 列表可见权限口径一致）
                .and(w -> w.eq(McpServerEntity::getIsPublic, Visibility.PUBLIC.code())
                        .or().eq(McpServerEntity::getUserId, currentUserId))
                .orderByAsc(McpServerEntity::getId));
        LinkedHashMap<Long, McpOptionVO> mcpMap = new LinkedHashMap<>();
        for (McpServerEntity server : servers) {
            McpOptionVO m = new McpOptionVO();
            m.setId(server.getId());
            m.setName(server.getName());
            m.setDescription(server.getDescription());
            m.setTransportType(server.getTransportType());
            m.setStatus(server.getStatus());
            mcpMap.put(server.getId(), m);
        }

        List<ToolEntity> tools = toolMapper.selectList(new LambdaQueryWrapper<ToolEntity>()
                .eq(ToolEntity::getStatus, Flag.ON).orderByAsc(ToolEntity::getId));
        for (ToolEntity tool : tools) {
            ToolOptionVO t = toToolOption(tool);
            if (ToolType.MCP.equals(tool.getToolType())) {
                McpOptionVO mcp = mcpMap.get(tool.getMcpServerId());
                if (mcp != null) {
                    mcp.getTools().add(t);
                }
            } else if (ToolType.BUILTIN.equals(tool.getToolType())) {
                if (tool.getUserId() == null) {
                    options.getStandaloneTools().add(t);
                }
            } else if (ToolType.CUSTOM.equals(tool.getToolType())) {
                if (Objects.equals(tool.getUserId(), currentUserId)) {
                    options.getStandaloneTools().add(t);
                }
            }
        }
        options.setMcpServers(new ArrayList<>(mcpMap.values()));

        List<SkillEntity> skills = skillMapper.selectList(new LambdaQueryWrapper<SkillEntity>()
                .eq(SkillEntity::getUserId, currentUserId)
                .eq(SkillEntity::getStatus, Flag.ON)
                .isNotNull(SkillEntity::getPublishedVersion)
                .ne(SkillEntity::getPublishedVersion, "")
                .orderByAsc(SkillEntity::getName).orderByAsc(SkillEntity::getId));
        List<SkillOptionVO> skillVos = new ArrayList<>();
        for (SkillEntity skill : skills) {
            SkillOptionVO sv = new SkillOptionVO();
            sv.setId(skill.getId());
            sv.setName(skill.getName());
            sv.setDescription(skill.getDescription());
            sv.setVersion(skill.getVersion());
            sv.setSourceType(skill.getSourceType());
            sv.setStatus(skill.getStatus());
            skillVos.add(sv);
        }
        options.setSkills(skillVos);

        List<TagEntity> tags = tagMapper.selectList(new LambdaQueryWrapper<TagEntity>().orderByAsc(TagEntity::getId));
        options.setTags(tags.stream().map(t -> new TagVO(t.getId(), t.getName())).toList());

        options.setModelProviders(modelCatalogService.listProviders());
        options.setDefaultModelProvider(modelCatalogService.defaultProvider());
        options.setDefaultModelName(modelCatalogService.defaultModelId());
        return options;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public TagVO createTag(AgentTagCreateRequest request, Long currentUserId) {
        requireUser(currentUserId);
        if (request == null) {
            throw badRequest("请求体不能为空");
        }
        String name = trimToNull(request.getName());
        if (name == null) {
            throw badRequest("标签名称不能为空");
        }
        TagEntity existing = tagMapper.selectOne(new LambdaQueryWrapper<TagEntity>()
                .eq(TagEntity::getName, name));
        if (existing != null) {
            return new TagVO(existing.getId(), existing.getName());
        }
        TagEntity tag = new TagEntity();
        tag.setName(name);
        tagMapper.insert(tag);
        return new TagVO(tag.getId(), tag.getName());
    }

    @Override
    public String uploadAvatar(MultipartFile file, Long currentUserId) {
        requireUser(currentUserId);
        if (file == null || file.isEmpty()) {
            throw badRequest("请选择头像文件");
        }
        if (file.getSize() > MAX_AVATAR_BYTES) {
            throw badRequest("头像大小不能超过 2MB");
        }
        String contentType = file.getContentType();
        if (contentType == null || !AVATAR_CONTENT_TYPES.contains(contentType.toLowerCase())) {
            throw badRequest("头像仅支持 jpg/jpeg/png/gif/webp 图片");
        }
        String originalName = file.getOriginalFilename();
        String extension = StringUtils.getFilenameExtension(originalName == null ? "" : originalName);
        extension = extension == null ? "" : extension.toLowerCase();
        if (!AVATAR_EXTENSIONS.contains(extension)) {
            throw badRequest("头像文件扩展名不合法");
        }
        try {
            Files.createDirectories(AVATAR_DIR);
            String filename = UUID.randomUUID().toString().replace("-", "") + "." + extension;
            Path target = AVATAR_DIR.resolve(filename).normalize();
            if (!target.startsWith(AVATAR_DIR)) {
                throw badRequest("头像文件路径不合法");
            }
            file.transferTo(target.toFile());
            return "/api/v5/agent/avatar/" + filename;
        } catch (IOException e) {
            log.error("头像保存失败，userId={}", currentUserId, e);
            throw new BusinessException(ErrorCode.INTERNAL_ERROR, "头像保存失败");
        }
    }

    @Override
    public Resource loadAvatar(String filename) {
        if (filename == null || !filename.matches("[A-Za-z0-9]+\\.(jpg|jpeg|png|gif|webp)")) {
            throw badRequest("头像文件名不合法");
        }
        Path file = AVATAR_DIR.resolve(filename).normalize();
        if (!file.startsWith(AVATAR_DIR) || !Files.isRegularFile(file)) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "头像不存在");
        }
        return new FileSystemResource(file);
    }

    // ---------------------------------------------------------------------
    // 内部辅助
    // ---------------------------------------------------------------------

    private List<AgentListVO> toListVOs(List<AgentEntity> agents) {
        List<AgentListVO> result = new ArrayList<>();
        if (agents == null || agents.isEmpty()) {
            return result;
        }
        List<Long> agentIds = agents.stream().map(AgentEntity::getId).toList();
        List<EntityTagEntity> links = entityTagMapper.selectList(new LambdaQueryWrapper<EntityTagEntity>()
                .eq(EntityTagEntity::getEntityType, EntityType.AGENT)
                .in(EntityTagEntity::getEntityId, agentIds));
        Set<Long> allTagIds = links.stream().map(EntityTagEntity::getTagId).filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, TagEntity> tagById = allTagIds.isEmpty() ? Collections.emptyMap()
                : tagMapper.selectByIds(allTagIds).stream().collect(Collectors.toMap(TagEntity::getId, Function.identity()));
        Map<Long, List<TagVO>> tagsByEntity = new HashMap<>();
        for (EntityTagEntity link : links) {
            TagEntity tag = tagById.get(link.getTagId());
            if (tag == null) {
                continue;
            }
            tagsByEntity.computeIfAbsent(link.getEntityId(), k -> new ArrayList<>()).add(new TagVO(tag.getId(), tag.getName()));
        }

        Set<Long> userIds = new LinkedHashSet<>();
        for (AgentEntity a : agents) {
            if (a.getUserId() != null) {
                userIds.add(a.getUserId());
            }
            if (a.getUpdatedBy() != null) {
                userIds.add(a.getUpdatedBy());
            }
        }
        Map<Long, SysUserEntity> userById = userIds.isEmpty() ? Collections.emptyMap()
                : sysUserMapper.selectByIds(userIds).stream().collect(Collectors.toMap(SysUserEntity::getId, Function.identity()));

        for (AgentEntity a : agents) {
            AgentListVO vo = new AgentListVO();
            vo.setId(a.getId());
            vo.setName(a.getName());
            vo.setDescription(a.getDescription());
            vo.setAvatar(a.getAvatar());
            vo.setStatus(a.getStatus());
            vo.setIsPublic(a.getIsPublic());
            vo.setEditMode(a.getEditMode());
            vo.setAgentType(a.getAgentType());
            vo.setModelName(a.getModelName());
            vo.setOwnerId(a.getUserId());
            vo.setOwnerName(displayName(userById.get(a.getUserId()), a.getUserId()));
            vo.setUpdatedBy(a.getUpdatedBy());
            vo.setUpdatedByName(displayName(userById.get(a.getUpdatedBy()), a.getUpdatedBy()));
            vo.setCreatedAt(a.getCreatedAt());
            vo.setUpdatedAt(a.getUpdatedAt());
            vo.setPublishedVersion(a.getPublishedVersion());
            vo.setPublishedAt(a.getPublishedAt());
            vo.setPublished(a.getStatus() != null && a.getStatus() == AgentStatus.PUBLISHED);
            vo.setTags(tagsByEntity.getOrDefault(a.getId(), new ArrayList<>()));
            result.add(vo);
        }
        return result;
    }

    private AgentEntity requireOwned(Long id, Long currentUserId) {
        AgentEntity agent = requireAgent(id);
        if (!Objects.equals(agent.getUserId(), currentUserId)) {
            throw forbidden("无权操作该 Agent");
        }
        return agent;
    }

    private AgentEntity requireReadable(Long id, Long currentUserId) {
        AgentEntity agent = requireAgent(id);
        if (Objects.equals(agent.getUserId(), currentUserId)) {
            return agent;
        }
        if (agent.getStatus() != null && agent.getStatus() == AgentStatus.PUBLISHED
                && Objects.equals(agent.getIsPublic(), Flag.ON)) {
            return agent;
        }
        throw forbidden("无权查看该 Agent");
    }

    private AgentEntity requireAgent(Long id) {
        if (id == null) {
            throw new BusinessException(ErrorCode.AGENT_NOT_FOUND, "Agent 不存在");
        }
        AgentEntity agent = agentMapper.selectById(id);
        if (agent == null) {
            throw new BusinessException(ErrorCode.AGENT_NOT_FOUND, "Agent 不存在：" + id);
        }
        return agent;
    }

    private void requireUser(Long userId) {
        if (userId == null) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "未登录或身份认证失败");
        }
        SysUserEntity user = sysUserMapper.selectById(userId);
        if (user == null) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "未登录或身份认证失败");
        }
        if (!Integer.valueOf(Flag.ON).equals(user.getStatus())) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "账号已被禁用");
        }
    }

    private boolean nameExists(Long userId, String name, Long excludeId) {
        LambdaQueryWrapper<AgentEntity> qw = new LambdaQueryWrapper<AgentEntity>()
                .eq(AgentEntity::getUserId, userId)
                .eq(AgentEntity::getName, name);
        if (excludeId != null) {
            qw.ne(AgentEntity::getId, excludeId);
        }
        return agentMapper.selectCount(qw) > 0;
    }

    private String requireName(AgentSaveRequest request) {
        if (request == null) {
            throw badRequest("请求体不能为空");
        }
        String name = trimToNull(request.getName());
        if (name == null) {
            throw badRequest("名称不能为空");
        }
        return name;
    }

    private AgentEntity buildEntity(AgentSaveRequest req, String name) {
        AgentEntity e = new AgentEntity();
        e.setName(name);
        e.setDescription(req.getDescription());
        e.setAvatar(trimToNull(req.getAvatar()));
        e.setSystemPrompt(req.getSystemPrompt());
        String provider = defaultIfBlank(req.getModelProvider(), modelCatalogService.defaultProvider());
        String model = trimToNull(req.getModelName());
        if (model == null) {
            model = modelCatalogService.defaultModelId(provider);
        }
        modelCatalogService.validateSelection(provider, model);
        e.setModelProvider(provider);
        e.setModelName(model);
        e.setTemperature(req.getTemperature() == null ? new BigDecimal("0.70") : req.getTemperature());
        e.setTopP(req.getTopP() == null ? new BigDecimal("1.00") : req.getTopP());
        e.setMaxTokens(req.getMaxTokens() == null ? 2048 : req.getMaxTokens());
        e.setHistoryRounds(req.getHistoryRounds() == null ? 10 : req.getHistoryRounds());
        e.setOpeningMessage(req.getOpeningMessage());
        e.setSuggestedQuestions(writeJson(req.getSuggestedQuestions()));
        e.setDeepThinking(req.getDeepThinking() == null ? Flag.OFF : req.getDeepThinking());
        e.setAgentType(defaultIfBlank(req.getAgentType(), Type.CHAT));
        e.setEditMode(defaultIfBlank(req.getEditMode(), EditMode.SINGLE));
        e.setOutputFormat(defaultIfBlank(req.getOutputFormat(), OutputFormat.MARKDOWN));
        e.setIsPublic(req.getIsPublic());
        return e;
    }

    private void replaceAgentTags(Long agentId, List<Long> tagIds) {
        entityTagMapper.delete(new LambdaQueryWrapper<EntityTagEntity>()
                .eq(EntityTagEntity::getEntityType, EntityType.AGENT)
                .eq(EntityTagEntity::getEntityId, agentId));
        if (tagIds == null || tagIds.isEmpty()) {
            return;
        }
        LinkedHashSet<Long> unique = new LinkedHashSet<>();
        for (Long id : tagIds) {
            if (id == null) {
                throw badRequest("tagIds 中存在空值");
            }
            unique.add(id);
        }
        if (unique.size() > 5) {
            throw badRequest("最多选择 5 个标签");
        }
        List<TagEntity> tags = tagMapper.selectByIds(unique);
        if (tags.size() != unique.size()) {
            throw badRequest("存在无效的标签");
        }
        for (Long tagId : unique) {
            entityTagMapper.insert(new EntityTagEntity()
                    .setEntityType(EntityType.AGENT)
                    .setEntityId(agentId)
                    .setTagId(tagId));
        }
    }

    private ToolOptionVO toToolOption(ToolEntity tool) {
        ToolOptionVO t = new ToolOptionVO();
        t.setId(tool.getId());
        t.setToolCode(tool.getToolCode());
        t.setName(tool.getName());
        t.setDescription(tool.getDescription());
        t.setToolType(tool.getToolType());
        t.setMcpServerId(tool.getMcpServerId());
        t.setInputSchema(tool.getInputSchema());
        t.setStatus(tool.getStatus());
        return t;
    }

    private LinkedHashSet<Long> toIdSet(List<Long> ids, String field) {
        LinkedHashSet<Long> result = new LinkedHashSet<>();
        for (Long id : ids) {
            if (id == null) {
                throw badRequest(field + " 中存在空值");
            }
            result.add(id);
        }
        return result;
    }

    private String displayName(SysUserEntity user, Long id) {
        if (user == null) {
            return id == null ? null : "用户" + id;
        }
        if (StringUtils.hasText(user.getNickname())) {
            return user.getNickname();
        }
        return user.getUsername();
    }

    private String nextVersion(String current) {
        if (!StringUtils.hasText(current)) {
            return "v1";
        }
        String s = current.trim();
        if (s.startsWith("v") || s.startsWith("V")) {
            s = s.substring(1);
        }
        try {
            long n = Long.parseLong(s);
            return "v" + (n + 1);
        } catch (NumberFormatException e) {
            return "v1";
        }
    }

    private String writeJson(List<String> list) {
        if (list == null) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(list);
        } catch (JsonProcessingException e) {
            throw new BusinessException(ErrorCode.INTERNAL_ERROR, "引导问题序列化失败");
        }
    }

    private List<String> parseSuggestions(String json) {
        if (!StringUtils.hasText(json)) {
            return new ArrayList<>();
        }
        try {
            List<String> list = objectMapper.readValue(json, new TypeReference<List<String>>() {
            });
            return list == null ? new ArrayList<>() : list;
        } catch (JsonProcessingException e) {
            return new ArrayList<>();
        }
    }

    private static String trimToNull(String s) {
        if (s == null) {
            return null;
        }
        String t = s.trim();
        return t.isEmpty() ? null : t;
    }

    private static String defaultIfBlank(String s, String def) {
        String t = trimToNull(s);
        return t == null ? def : t;
    }

    private static BusinessException badRequest(String msg) {
        return new BusinessException(ErrorCode.BAD_REQUEST, msg);
    }

    private static BusinessException forbidden(String msg) {
        return new BusinessException(ErrorCode.FORBIDDEN, msg);
    }

    private static BusinessException conflict(String msg) {
        return new BusinessException(ErrorCode.CONFLICT, msg);
    }
}
