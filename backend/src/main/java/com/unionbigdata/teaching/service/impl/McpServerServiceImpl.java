package com.unionbigdata.teaching.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.unionbigdata.teaching.common.BusinessException;
import com.unionbigdata.teaching.common.ErrorCode;
import com.unionbigdata.teaching.dto.McpServerSaveRequest;
import com.unionbigdata.teaching.entity.AgentEntity;
import com.unionbigdata.teaching.entity.AgentMcpEntity;
import com.unionbigdata.teaching.entity.AgentToolEntity;
import com.unionbigdata.teaching.entity.EntityTagEntity;
import com.unionbigdata.teaching.entity.McpServerEntity;
import com.unionbigdata.teaching.entity.SysUserEntity;
import com.unionbigdata.teaching.entity.TagEntity;
import com.unionbigdata.teaching.entity.ToolEntity;
import com.unionbigdata.teaching.enums.EnableStatus;
import com.unionbigdata.teaching.enums.EntityType;
import com.unionbigdata.teaching.enums.HealthStatus;
import com.unionbigdata.teaching.enums.McpServerStatus;
import com.unionbigdata.teaching.enums.ToolType;
import com.unionbigdata.teaching.enums.TransportType;
import com.unionbigdata.teaching.enums.Visibility;
import com.unionbigdata.teaching.mapper.AgentMapper;
import com.unionbigdata.teaching.mapper.AgentMcpMapper;
import com.unionbigdata.teaching.mapper.AgentToolMapper;
import com.unionbigdata.teaching.mapper.EntityTagMapper;
import com.unionbigdata.teaching.mapper.McpServerMapper;
import com.unionbigdata.teaching.mapper.SysUserMapper;
import com.unionbigdata.teaching.mapper.TagMapper;
import com.unionbigdata.teaching.mapper.ToolMapper;
import com.unionbigdata.teaching.mcp.IMcpClientService;
import com.unionbigdata.teaching.mcp.McpToolDescriptor;
import com.unionbigdata.teaching.service.IMcpServerService;
import com.unionbigdata.teaching.vo.McpServerOptionVO;
import com.unionbigdata.teaching.vo.McpServerVO;
import com.unionbigdata.teaching.vo.McpTestResultVO;
import com.unionbigdata.teaching.vo.TagVO;
import com.unionbigdata.teaching.vo.ToolVO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URI;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * MCP 服务管理实现。
 */
@Slf4j
@Service
public class McpServerServiceImpl implements IMcpServerService {

    private static final int MAX_TAGS = 5;
    private static final int MAX_TAG_LENGTH = 50;
    private static final int DEFAULT_PAGE_SIZE = 10;
    private static final int MAX_PAGE_SIZE = 100;
    private static final int DEFAULT_TIMEOUT_SECONDS = 30;
    private static final long DEFAULT_USER_ID = 1L;
    private static final String ARCHIVE_NAME_SUFFIX = "_deleted_";
    private static final String TOOL_CODE_PREFIX = "MCP:";
    /** PRD V1.0：名称必填，英文/数字/下划线，≤15 */
    private static final Pattern NAME_PATTERN = Pattern.compile("^[A-Za-z0-9_]{1,15}$");
    /** PRD V1.0：简介必填，≤60 */
    private static final int MAX_DESCRIPTION_LENGTH = 60;

    private final McpServerMapper mcpServerMapper;
    private final ToolMapper toolMapper;
    private final TagMapper tagMapper;
    private final EntityTagMapper entityTagMapper;
    private final AgentMapper agentMapper;
    private final AgentMcpMapper agentMcpMapper;
    private final AgentToolMapper agentToolMapper;
    private final SysUserMapper sysUserMapper;
    private final IMcpClientService mcpClientService;
    private final ObjectMapper objectMapper;

    public McpServerServiceImpl(McpServerMapper mcpServerMapper,
                                ToolMapper toolMapper,
                                TagMapper tagMapper,
                                EntityTagMapper entityTagMapper,
                                AgentMapper agentMapper,
                                AgentMcpMapper agentMcpMapper,
                                AgentToolMapper agentToolMapper,
                                SysUserMapper sysUserMapper,
                                IMcpClientService mcpClientService,
                                ObjectMapper objectMapper) {
        this.mcpServerMapper = mcpServerMapper;
        this.toolMapper = toolMapper;
        this.tagMapper = tagMapper;
        this.entityTagMapper = entityTagMapper;
        this.agentMapper = agentMapper;
        this.agentMcpMapper = agentMcpMapper;
        this.agentToolMapper = agentToolMapper;
        this.sysUserMapper = sysUserMapper;
        this.mcpClientService = mcpClientService;
        this.objectMapper = objectMapper;
    }

    // ==================== 查询 ====================

    @Override
    public IPage<McpServerVO> pageMcpServers(long page, long size, String keyword, String tag, Integer status, String health, Long currentUserId) {
        long current = page < 1 ? 1 : page;
        long pageSize = size < 1 ? DEFAULT_PAGE_SIZE : Math.min(size, MAX_PAGE_SIZE);
        long uid = currentUserId == null ? DEFAULT_USER_ID : currentUserId;

        LambdaQueryWrapper<McpServerEntity> wrapper = new LambdaQueryWrapper<>();
        // 可见范围：公开的，或自己创建的（私密仅拥有者可见；管理员私密服务普通用户看不到）
        wrapper.and(w -> w.eq(McpServerEntity::getIsPublic, Visibility.PUBLIC.code())
                .or().eq(McpServerEntity::getUserId, uid));
        if (keyword != null && !keyword.isBlank()) {
            String kw = keyword.trim();
            wrapper.and(w -> w.like(McpServerEntity::getName, kw).or().like(McpServerEntity::getDescription, kw));
        }
        if (status != null) {
            wrapper.eq(McpServerEntity::getStatus, status);
        } else {
            // v3.1：status=2 为已归档（等同删除），列表默认不展示
            wrapper.ne(McpServerEntity::getStatus, McpServerStatus.ARCHIVED.code());
        }
        // PRD：连接状态筛选（可用/异常/待检测）
        if (health != null && !health.isBlank()) {
            String h = health.trim();
            if (HealthStatus.FILTER_NONE.equalsIgnoreCase(h)) {
                wrapper.isNull(McpServerEntity::getHealthStatus);
            } else {
                HealthStatus healthStatus = HealthStatus.fromCode(h);
                if (healthStatus == null) {
                    throw new BusinessException(ErrorCode.BAD_REQUEST, "health 只能是 ok、fail 或 none");
                }
                wrapper.eq(McpServerEntity::getHealthStatus, healthStatus.code());
            }
        }
        if (tag != null && !tag.isBlank()) {
            // 按标签名筛选：全部用 LambdaQueryWrapper，避免手写 SQL / 字符串列名
            List<TagEntity> matchedTags = tagMapper.selectList(new LambdaQueryWrapper<TagEntity>()
                    .eq(TagEntity::getName, tag.trim()));
            if (matchedTags.isEmpty()) {
                return emptyPage(current, pageSize);
            }
            List<Long> tagIds = matchedTags.stream().map(TagEntity::getId).toList();
            List<EntityTagEntity> links = entityTagMapper.selectList(new LambdaQueryWrapper<EntityTagEntity>()
                    .eq(EntityTagEntity::getEntityType, EntityType.MCP_SERVER.code())
                    .in(EntityTagEntity::getTagId, tagIds));
            List<Long> taggedServerIds = links.stream()
                    .map(EntityTagEntity::getEntityId)
                    .distinct()
                    .toList();
            if (taggedServerIds.isEmpty()) {
                return emptyPage(current, pageSize);
            }
            wrapper.in(McpServerEntity::getId, taggedServerIds);
        }
        wrapper.orderByDesc(McpServerEntity::getUpdatedAt).orderByDesc(McpServerEntity::getId);

        Page<McpServerEntity> entityPage = mcpServerMapper.selectPage(new Page<>(current, pageSize), wrapper);
        IPage<McpServerVO> voPage = entityPage.convert(this::toVO);
        fillExtra(voPage.getRecords());
        return voPage;
    }

    @Override
    public McpServerVO getMcpServer(Long id, Long currentUserId) {
        McpServerVO vo = toVO(requireVisible(id, currentUserId));
        fillExtra(List.of(vo));
        return vo;
    }

    @Override
    public List<ToolVO> listTools(Long id, Long currentUserId) {
        requireVisible(id, currentUserId);
        List<ToolEntity> tools = toolMapper.selectList(new LambdaQueryWrapper<ToolEntity>()
                .eq(ToolEntity::getMcpServerId, id)
                .orderByAsc(ToolEntity::getId));
        return tools.stream().map(this::toToolVO).toList();
    }

    @Override
    public List<TagVO> listTags(Long currentUserId) {
        long uid = currentUserId == null ? DEFAULT_USER_ID : currentUserId;
        // 标签候选同样只取当前用户可见的 MCP 服务所关联的标签（避免泄露他人私密服务的标签）
        List<McpServerEntity> visibleServers = mcpServerMapper.selectList(new LambdaQueryWrapper<McpServerEntity>()
                .select(McpServerEntity::getId)
                .ne(McpServerEntity::getStatus, McpServerStatus.ARCHIVED.code())
                .and(w -> w.eq(McpServerEntity::getIsPublic, Visibility.PUBLIC.code())
                        .or().eq(McpServerEntity::getUserId, uid)));
        if (visibleServers.isEmpty()) {
            return List.of();
        }
        List<Long> serverIds = visibleServers.stream().map(McpServerEntity::getId).toList();
        List<EntityTagEntity> links = entityTagMapper.selectList(new LambdaQueryWrapper<EntityTagEntity>()
                .eq(EntityTagEntity::getEntityType, EntityType.MCP_SERVER.code())
                .in(EntityTagEntity::getEntityId, serverIds));
        if (links.isEmpty()) {
            return List.of();
        }
        Set<Long> tagIds = links.stream().map(EntityTagEntity::getTagId).collect(Collectors.toSet());
        return tagMapper.selectList(new LambdaQueryWrapper<TagEntity>()
                        .in(TagEntity::getId, tagIds)
                        .orderByAsc(TagEntity::getId))
                .stream().map(t -> {
                    TagVO vo = new TagVO();
                    vo.setId(t.getId());
                    vo.setName(t.getName());
                    return vo;
                }).toList();
    }

    @Override
    public List<McpServerOptionVO> listOptions(Long currentUserId) {
        long uid = currentUserId == null ? DEFAULT_USER_ID : currentUserId;
        List<McpServerEntity> servers = mcpServerMapper.selectList(new LambdaQueryWrapper<McpServerEntity>()
                .eq(McpServerEntity::getStatus, McpServerStatus.ENABLED.code())
                // 可挂载：公开的，或自己创建的
                .and(w -> w.eq(McpServerEntity::getIsPublic, Visibility.PUBLIC.code())
                        .or().eq(McpServerEntity::getUserId, uid))
                .orderByAsc(McpServerEntity::getId));
        if (servers.isEmpty()) {
            return List.of();
        }
        List<Long> serverIds = servers.stream().map(McpServerEntity::getId).toList();

        // 标签：一次查出所有关联再分组
        List<EntityTagEntity> links = entityTagMapper.selectList(new LambdaQueryWrapper<EntityTagEntity>()
                .eq(EntityTagEntity::getEntityType, EntityType.MCP_SERVER.code())
                .in(EntityTagEntity::getEntityId, serverIds));
        Map<Long, String> tagNameById = new HashMap<>();
        if (!links.isEmpty()) {
            tagMapper.selectByIds(links.stream().map(EntityTagEntity::getTagId).collect(Collectors.toSet()))
                    .forEach(t -> tagNameById.put(t.getId(), t.getName()));
        }
        Map<Long, List<String>> tagsByServer = new HashMap<>();
        for (EntityTagEntity link : links) {
            String name = tagNameById.get(link.getTagId());
            if (name != null) {
                tagsByServer.computeIfAbsent(link.getEntityId(), k -> new ArrayList<>()).add(name);
            }
        }

        // 启用中的工具
        List<ToolEntity> tools = toolMapper.selectList(new LambdaQueryWrapper<ToolEntity>()
                .in(ToolEntity::getMcpServerId, serverIds)
                .eq(ToolEntity::getStatus, EnableStatus.ENABLED.code())
                .orderByAsc(ToolEntity::getId));
        Map<Long, List<ToolVO>> toolsByServer = tools.stream().map(this::toToolVO)
                .collect(Collectors.groupingBy(ToolVO::getMcpServerId));

        return servers.stream().map(s -> {
            McpServerOptionVO vo = new McpServerOptionVO();
            vo.setId(s.getId());
            vo.setName(s.getName());
            vo.setDescription(s.getDescription());
            vo.setTransportType(s.getTransportType());
            vo.setTags(tagsByServer.getOrDefault(s.getId(), List.of()));
            vo.setTools(toolsByServer.getOrDefault(s.getId(), List.of()));
            return vo;
        }).toList();
    }

    // ==================== 新增 / 修改 / 删除 ====================

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createMcpServer(McpServerSaveRequest vo, Long userId) {
        Long ownerId = userId == null ? DEFAULT_USER_ID : userId;
        Long userCount = sysUserMapper.selectCount(new LambdaQueryWrapper<SysUserEntity>()
                .eq(SysUserEntity::getId, ownerId));
        if (userCount == null || userCount == 0) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED,
                    "当前用户不存在（sys_user.id=" + ownerId + "），请先初始化用户数据");
        }
        McpServerEntity entity = new McpServerEntity();
        entity.setUserId(ownerId);
        applySave(entity, vo);
        // v3.1：uk_mcp_server_user_name，名称在同一用户下唯一
        checkNameUnique(entity.getName(), ownerId, null);
        entity.setUpdatedBy(ownerId);
        if (entity.getStatus() == null) {
            entity.setStatus(McpServerStatus.ENABLED.code());
        }
        mcpServerMapper.insert(entity);
        replaceTags(entity.getId(), normalizeTags(vo.getTags()));
        return entity.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateMcpServer(Long id, McpServerSaveRequest vo, Long userId) {
        long uid = userId == null ? DEFAULT_USER_ID : userId;
        McpServerEntity entity = requireOwner(id, uid);
        applySave(entity, vo);
        checkNameUnique(entity.getName(), entity.getUserId(), id);
        entity.setUpdatedBy(uid);
        mcpServerMapper.updateById(entity);
        replaceTags(id, normalizeTags(vo.getTags()));
        if (Objects.equals(entity.getIsPublic(), Visibility.PRIVATE.code())) {
            unbindNonOwnerAgents(entity.getId(), entity.getUserId());
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteMcpServer(Long id, Long currentUserId) {
        McpServerEntity server = requireOwner(id, currentUserId);

        // v3.1 归档流程（替代物理删除，四步必须在同一事务内）：
        //   a. 删除 Agent 挂载关系
        //   b. 删除这些工具对应的 Agent 授权记录
        //   c. 停用服务下的工具（保留工具行，保证 message.tool_id 历史引用不断）
        //   d. 服务 status=2 并改名释放 (user_id, name) 唯一键
        agentMcpMapper.delete(new LambdaQueryWrapper<AgentMcpEntity>()
                .eq(AgentMcpEntity::getMcpServerId, id));

        List<ToolEntity> tools = toolMapper.selectList(new LambdaQueryWrapper<ToolEntity>()
                .eq(ToolEntity::getMcpServerId, id));
        if (!tools.isEmpty()) {
            List<Long> toolIds = tools.stream().map(ToolEntity::getId).toList();
            agentToolMapper.delete(new LambdaQueryWrapper<AgentToolEntity>()
                    .in(AgentToolEntity::getToolId, toolIds));
            for (ToolEntity tool : tools) {
                if (!EnableStatus.isDisabled(tool.getStatus())) {
                    tool.setStatus(EnableStatus.DISABLED.code());
                    toolMapper.updateById(tool);
                }
            }
        }

        String suffix = ARCHIVE_NAME_SUFFIX + id;
        String baseName = server.getName() == null ? "mcp" : server.getName();
        if (baseName.length() + suffix.length() > 100) {
            baseName = baseName.substring(0, 100 - suffix.length());
        }
        server.setName(baseName + suffix);
        server.setStatus(McpServerStatus.ARCHIVED.code());
        mcpServerMapper.updateById(server);
    }

    @Override
    public void updateStatus(Long id, Integer status, Long currentUserId) {
        if (!McpServerStatus.isValidEnableStatus(status)) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "状态只能为 0（禁用）或 1（启用）");
        }
        McpServerEntity entity = requireOwner(id, currentUserId);
        entity.setStatus(status);
        mcpServerMapper.updateById(entity);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updatePublic(Long id, Integer isPublic, Long currentUserId) {
        if (!Visibility.isValid(isPublic)) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "isPublic 只能为 0（私密）或 1（公开）");
        }
        McpServerEntity entity = requireOwner(id, currentUserId);
        entity.setIsPublic(isPublic);
        mcpServerMapper.updateById(entity);
        if (Visibility.PRIVATE.code() == isPublic) {
            unbindNonOwnerAgents(entity.getId(), entity.getUserId());
        }
    }

    /**
     * 当 MCP 服务改为私密时，自动解除非拥有者名下 Agent 对该服务的挂载与对应工具授权，
     * 防止他人先前在公开期挂载的 Agent 继续访问私密服务。
     */
    private void unbindNonOwnerAgents(Long serverId, Long ownerUserId) {
        List<AgentMcpEntity> links = agentMcpMapper.selectList(new LambdaQueryWrapper<AgentMcpEntity>()
                .eq(AgentMcpEntity::getMcpServerId, serverId));
        if (links.isEmpty()) {
            return;
        }
        List<Long> boundAgentIds = links.stream()
                .map(AgentMcpEntity::getAgentId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        if (boundAgentIds.isEmpty()) {
            return;
        }
        List<Long> nonOwnerAgentIds = agentMapper.selectByIds(boundAgentIds).stream()
                .filter(agent -> !Objects.equals(agent.getUserId(), ownerUserId))
                .map(AgentEntity::getId)
                .toList();
        if (nonOwnerAgentIds.isEmpty()) {
            return;
        }
        agentMcpMapper.delete(new LambdaQueryWrapper<AgentMcpEntity>()
                .eq(AgentMcpEntity::getMcpServerId, serverId)
                .in(AgentMcpEntity::getAgentId, nonOwnerAgentIds));

        List<ToolEntity> serverTools = toolMapper.selectList(new LambdaQueryWrapper<ToolEntity>()
                .select(ToolEntity::getId)
                .eq(ToolEntity::getMcpServerId, serverId));
        if (!serverTools.isEmpty()) {
            List<Long> toolIds = serverTools.stream().map(ToolEntity::getId).toList();
            agentToolMapper.delete(new LambdaQueryWrapper<AgentToolEntity>()
                    .in(AgentToolEntity::getAgentId, nonOwnerAgentIds)
                    .in(AgentToolEntity::getToolId, toolIds));
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public String publishMcpServer(Long id, Long currentUserId) {
        McpServerEntity entity = requireOwner(id, currentUserId);
        Long toolCount = toolMapper.selectCount(new LambdaQueryWrapper<ToolEntity>()
                .eq(ToolEntity::getMcpServerId, id)
                .eq(ToolEntity::getStatus, EnableStatus.ENABLED.code()));
        if (toolCount == null || toolCount == 0) {
            throw new BusinessException(ErrorCode.CONFLICT, "请先获取工具清单（同步工具）后再发布");
        }
        String nextVersion = nextVersion(entity.getPublishedVersion());
        entity.setPublishedVersion(nextVersion);
        entity.setPublishedAt(LocalDateTime.now());
        mcpServerMapper.updateById(entity);
        return nextVersion;
    }

    /** 版本号规则：默认 1.0.0；已是 x.y.z 则补丁位 +1。 */
    private String nextVersion(String current) {
        if (current != null && !current.isBlank()) {
            Matcher matcher = Pattern.compile("^(\\d+)\\.(\\d+)\\.(\\d+)$").matcher(current.trim());
            if (matcher.matches()) {
                try {
                    int major = Integer.parseInt(matcher.group(1));
                    int minor = Integer.parseInt(matcher.group(2));
                    int patch = Integer.parseInt(matcher.group(3)) + 1;
                    return major + "." + minor + "." + patch;
                } catch (NumberFormatException ignored) {
                    // 数值溢出等异常情况回落到 1.0.0
                }
            }
        }
        return "1.0.0";
    }

    // ==================== MCP 连接：测试 / 同步工具 ====================

    @Override
    public McpTestResultVO testConnection(Long id, Long currentUserId) {
        McpServerEntity server = requireOwner(id, currentUserId);
        long start = System.currentTimeMillis();
        LocalDateTime now = LocalDateTime.now();
        try {
            List<McpToolDescriptor> tools = mcpClientService.listTools(server);
            server.setHealthStatus(HealthStatus.OK.code());
            server.setLastCheckedAt(now);
            mcpServerMapper.updateById(server);
            McpTestResultVO result = new McpTestResultVO();
            result.setOk(true);
            result.setToolCount(tools.size());
            result.setMessage("连接成功，发现 " + tools.size() + " 个工具");
            result.setLatencyMs(System.currentTimeMillis() - start);
            result.setCheckedAt(now);
            return result;
        } catch (BusinessException e) {
            log.warn("测试 MCP 连接失败，serverId={}", id, e);
            server.setHealthStatus(HealthStatus.FAIL.code());
            server.setLastCheckedAt(now);
            mcpServerMapper.updateById(server);
            throw e;
        } catch (Exception e) {
            log.warn("测试 MCP 连接失败，serverId={}", id, e);
            server.setHealthStatus(HealthStatus.FAIL.code());
            server.setLastCheckedAt(now);
            mcpServerMapper.updateById(server);
            throw new BusinessException(ErrorCode.MCP_SERVER_CONNECT_FAILED,
                    "连接 MCP 服务失败：" + (e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage()));
        }
    }

    @Override
    public List<ToolVO> syncTools(Long id, Long currentUserId) {
        McpServerEntity server = requireOwner(id, currentUserId);
        List<McpToolDescriptor> remoteTools;
        try {
            remoteTools = mcpClientService.listTools(server);
        } catch (BusinessException e) {
            log.warn("获取 MCP 工具清单失败，serverId={}", id, e);
            server.setHealthStatus(HealthStatus.FAIL.code());
            server.setLastCheckedAt(LocalDateTime.now());
            mcpServerMapper.updateById(server);
            throw e;
        } catch (Exception e) {
            log.warn("获取 MCP 工具清单失败，serverId={}", id, e);
            server.setHealthStatus(HealthStatus.FAIL.code());
            server.setLastCheckedAt(LocalDateTime.now());
            mcpServerMapper.updateById(server);
            throw new BusinessException(ErrorCode.MCP_SERVER_CONNECT_FAILED, "获取工具清单失败：" + e.getMessage());
        }

        // 远端工具按 tool_code 去重（同名取第一个）
        Map<String, McpToolDescriptor> remoteByCode = new LinkedHashMap<>();
        for (McpToolDescriptor desc : remoteTools) {
            if (desc.name() == null || desc.name().isBlank()) {
                continue;
            }
            String code = toolCode(id, desc.name());
            remoteByCode.putIfAbsent(code, desc);
        }

        List<ToolEntity> existing = toolMapper.selectList(new LambdaQueryWrapper<ToolEntity>()
                .eq(ToolEntity::getMcpServerId, id));
        Map<String, ToolEntity> existingByCode = existing.stream()
                .collect(Collectors.toMap(ToolEntity::getToolCode, t -> t, (a, b) -> a));

        Set<String> seenCodes = new HashSet<>();
        for (Map.Entry<String, McpToolDescriptor> entry : remoteByCode.entrySet()) {
            String code = entry.getKey();
            McpToolDescriptor desc = entry.getValue();
            seenCodes.add(code);
            ToolEntity entity = existingByCode.get(code);
            if (entity == null) {
                entity = new ToolEntity();
                entity.setToolCode(code);
                entity.setName(desc.name());
                entity.setDescription(desc.description());
                entity.setToolType(ToolType.MCP.code());
                entity.setMcpServerId(id);
                entity.setInputSchema(desc.inputSchema());
                entity.setUsageCount(0L);
                entity.setStatus(EnableStatus.ENABLED.code());
                toolMapper.insert(entity);
            } else {
                // 保留已有的 status / usage_count，只刷新工具描述信息
                entity.setName(desc.name());
                entity.setDescription(desc.description());
                entity.setInputSchema(desc.inputSchema());
                entity.setToolType(ToolType.MCP.code());
                entity.setMcpServerId(id);
                toolMapper.updateById(entity);
            }
        }

        // 远端已不存在的旧工具：删掉（agent_tool 有级联删除）
        List<Long> staleIds = existing.stream()
                .filter(t -> !seenCodes.contains(t.getToolCode()))
                .map(ToolEntity::getId)
                .toList();
        if (!staleIds.isEmpty()) {
            toolMapper.delete(new LambdaQueryWrapper<ToolEntity>().in(ToolEntity::getId, staleIds));
        }

        LocalDateTime now = LocalDateTime.now();
        server.setToolsSyncedAt(now);
        server.setHealthStatus(HealthStatus.OK.code());
        server.setLastCheckedAt(now);
        mcpServerMapper.updateById(server);

        return listTools(id, currentUserId);
    }

    // ==================== 内部工具方法 ====================

    /** 把保存入参校验、规范化后写入 entity（跨字段规则都在这里）。 */
    private void applySave(McpServerEntity entity, McpServerSaveRequest vo) {
        if (vo == null) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "请求参数不能为空");
        }
        String name = vo.getName() == null ? "" : vo.getName().trim();
        if (name.isEmpty()) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "服务名称不能为空");
        }
        if (!NAME_PATTERN.matcher(name).matches()) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "服务名称只能包含英文字母、数字、下划线，且不超过 15 个字符");
        }
        String description = trimToNull(vo.getDescription());
        if (description == null) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "简介不能为空");
        }
        if (description.length() > MAX_DESCRIPTION_LENGTH) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "简介不能超过 " + MAX_DESCRIPTION_LENGTH + " 个字符");
        }
        TransportType transport = TransportType.fromCode(vo.getTransportType());
        if (transport == null) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "传输方式只能是 STDIO、STREAMABLE_HTTP 或 SSE");
        }

        entity.setName(name);
        entity.setDescription(description);
        entity.setTransportType(transport.code());
        if (vo.getIsPublic() != null) {
            if (!Visibility.isValid(vo.getIsPublic())) {
                throw new BusinessException(ErrorCode.BAD_REQUEST, "isPublic 只能为 0（私密）或 1（公开）");
            }
            entity.setIsPublic(vo.getIsPublic());
        } else if (entity.getIsPublic() == null) {
            entity.setIsPublic(Visibility.PUBLIC.code());
        }
        if (vo.getTimeoutSeconds() != null) {
            if (vo.getTimeoutSeconds() < 1 || vo.getTimeoutSeconds() > 600) {
                throw new BusinessException(ErrorCode.BAD_REQUEST, "超时时间需在 1~600 秒之间");
            }
            entity.setTimeoutSeconds(vo.getTimeoutSeconds());
        } else if (entity.getTimeoutSeconds() == null) {
            entity.setTimeoutSeconds(DEFAULT_TIMEOUT_SECONDS);
        }
        if (vo.getStatus() != null) {
            if (!McpServerStatus.isValidEnableStatus(vo.getStatus())) {
                throw new BusinessException(ErrorCode.BAD_REQUEST, "状态只能为 0（禁用）或 1（启用）");
            }
            entity.setStatus(vo.getStatus());
        } else if (entity.getStatus() == null) {
            entity.setStatus(McpServerStatus.ENABLED.code());
        }

        if (transport == TransportType.STDIO) {
            String command = trimToNull(vo.getCommand());
            if (command == null) {
                throw new BusinessException(ErrorCode.BAD_REQUEST, "STDIO 传输方式需要填写启动命令 command");
            }
            entity.setCommand(command);
            entity.setUrl(null);
            String cwd = trimToNull(vo.getCwd());
            if (cwd != null && cwd.length() > 512) {
                throw new BusinessException(ErrorCode.BAD_REQUEST, "工作目录不能超过 512 个字符");
            }
            entity.setCwd(cwd);
            List<String> args = vo.getArgs() == null ? List.of() : vo.getArgs().stream()
                    .filter(a -> a != null && !a.isBlank()).toList();
            entity.setArgs(args.isEmpty() ? null : writeJson(args, "启动参数 args"));
            Map<String, String> env = new LinkedHashMap<>();
            if (vo.getEnv() != null) {
                vo.getEnv().forEach((k, v) -> {
                    if (k != null && !k.isBlank()) {
                        env.put(k.trim(), v == null ? "" : v);
                    }
                });
            }
            entity.setEnv(env.isEmpty() ? null : writeJson(env, "环境变量 env"));
        } else {
            String url = trimToNull(vo.getUrl());
            if (url == null) {
                throw new BusinessException(ErrorCode.BAD_REQUEST, "STREAMABLE_HTTP / SSE 传输方式需要填写服务地址 url");
            }
            validateUrl(url);
            entity.setUrl(url);
            entity.setCommand(null);
            entity.setArgs(null);
            entity.setCwd(null);
            entity.setEnv(null);
        }
    }

    private void validateUrl(String url) {
        try {
            URI uri = URI.create(url);
            String scheme = uri.getScheme();
            if (scheme == null || (!"http".equalsIgnoreCase(scheme) && !"https".equalsIgnoreCase(scheme))
                    || uri.getHost() == null) {
                throw new IllegalArgumentException("需为 http:// 或 https:// 开头的完整地址");
            }
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "服务地址不合法：" + url + "（" + e.getMessage() + "）");
        }
    }

    private void checkNameUnique(String name, Long userId, Long excludeId) {
        Long count = mcpServerMapper.selectCount(new LambdaQueryWrapper<McpServerEntity>()
                .eq(userId != null, McpServerEntity::getUserId, userId)
                .eq(McpServerEntity::getName, name)
                .ne(excludeId != null, McpServerEntity::getId, excludeId));
        if (count != null && count > 0) {
            throw new BusinessException(ErrorCode.CONFLICT, "服务名称已存在：" + name);
        }
    }

    private List<String> normalizeTags(List<String> tags) {
        if (tags == null || tags.isEmpty()) {
            return List.of();
        }
        LinkedHashSet<String> result = new LinkedHashSet<>();
        for (String tag : tags) {
            if (tag == null || tag.isBlank()) {
                continue;
            }
            String name = tag.trim();
            if (name.length() > MAX_TAG_LENGTH) {
                throw new BusinessException(ErrorCode.BAD_REQUEST, "单个标签不能超过 " + MAX_TAG_LENGTH + " 个字符");
            }
            result.add(name);
        }
        if (result.size() > MAX_TAGS) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "标签最多 " + MAX_TAGS + " 个");
        }
        return new ArrayList<>(result);
    }

    /** 全量替换某 MCP 服务的标签关联：删旧关联，不存在的标签自动创建。 */
    private void replaceTags(Long serverId, List<String> tags) {
        entityTagMapper.delete(new LambdaQueryWrapper<EntityTagEntity>()
                .eq(EntityTagEntity::getEntityType, EntityType.MCP_SERVER.code())
                .eq(EntityTagEntity::getEntityId, serverId));
        for (String name : tags) {
            List<TagEntity> found = tagMapper.selectList(new LambdaQueryWrapper<TagEntity>()
                    .eq(TagEntity::getName, name));
            TagEntity tag = found.isEmpty() ? null : found.get(0);
            if (tag == null) {
                tag = new TagEntity();
                tag.setName(name);
                tagMapper.insert(tag);
            }
            EntityTagEntity link = new EntityTagEntity();
            link.setEntityType(EntityType.MCP_SERVER.code());
            link.setEntityId(serverId);
            link.setTagId(tag.getId());
            entityTagMapper.insert(link);
        }
    }

    /** 批量给列表补上 tags 与 toolCount，避免 N+1 查询。 */
    private void fillExtra(List<McpServerVO> list) {
        if (list == null || list.isEmpty()) {
            return;
        }
        List<Long> ids = list.stream().map(McpServerVO::getId).toList();

        List<EntityTagEntity> links = entityTagMapper.selectList(new LambdaQueryWrapper<EntityTagEntity>()
                .eq(EntityTagEntity::getEntityType, EntityType.MCP_SERVER.code())
                .in(EntityTagEntity::getEntityId, ids));
        Map<Long, String> tagNames = new HashMap<>();
        if (!links.isEmpty()) {
            tagMapper.selectByIds(links.stream().map(EntityTagEntity::getTagId).collect(Collectors.toSet()))
                    .forEach(t -> tagNames.put(t.getId(), t.getName()));
        }
        Map<Long, List<String>> tagsByEntity = new HashMap<>();
        for (EntityTagEntity link : links) {
            String name = tagNames.get(link.getTagId());
            if (name != null) {
                tagsByEntity.computeIfAbsent(link.getEntityId(), k -> new ArrayList<>()).add(name);
            }
        }

        List<ToolEntity> toolRefs = toolMapper.selectList(new LambdaQueryWrapper<ToolEntity>()
                .select(ToolEntity::getMcpServerId)
                .in(ToolEntity::getMcpServerId, ids));
        Map<Long, Long> toolCounts = toolRefs.stream()
                .collect(Collectors.groupingBy(ToolEntity::getMcpServerId, Collectors.counting()));

        // 拥有者名称（sys_user.nickname / username）
        Map<Long, String> ownerNames = new HashMap<>();
        List<Long> ownerIds = list.stream().map(McpServerVO::getUserId)
                .filter(Objects::nonNull).distinct().toList();
        if (!ownerIds.isEmpty()) {
            sysUserMapper.selectList(new LambdaQueryWrapper<SysUserEntity>()
                            .select(SysUserEntity::getId, SysUserEntity::getUsername, SysUserEntity::getNickname)
                            .in(SysUserEntity::getId, ownerIds))
                    .forEach(user -> ownerNames.put(user.getId(), user.displayName()));
        }

        // 外部应用关联数：挂载了该 MCP 服务的 Agent 数量
        List<AgentMcpEntity> mounts = agentMcpMapper.selectList(new LambdaQueryWrapper<AgentMcpEntity>()
                .select(AgentMcpEntity::getMcpServerId)
                .in(AgentMcpEntity::getMcpServerId, ids));
        Map<Long, Long> agentCounts = mounts.stream()
                .collect(Collectors.groupingBy(AgentMcpEntity::getMcpServerId, Collectors.counting()));

        for (McpServerVO vo : list) {
            vo.setTags(tagsByEntity.getOrDefault(vo.getId(), List.of()));
            vo.setToolCount(toolCounts.getOrDefault(vo.getId(), 0L));
            vo.setOwnerName(ownerNames.get(vo.getUserId()));
            vo.setAgentCount(agentCounts.getOrDefault(vo.getId(), 0L));
        }
    }

    private McpServerEntity requireExist(Long id) {
        McpServerEntity entity = id == null ? null : mcpServerMapper.selectById(id);
        if (entity == null || McpServerStatus.isArchived(entity.getStatus())) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "MCP 服务不存在或已归档，id=" + id);
        }
        return entity;
    }

    /** 可见权限：公开的或自己创建的 MCP 服务才可查看（私密仅拥有者可见；与 Skill 模块口径一致）。 */
    private McpServerEntity requireVisible(Long id, Long currentUserId) {
        McpServerEntity entity = requireExist(id);
        long uid = currentUserId == null ? DEFAULT_USER_ID : currentUserId;
        if (!Visibility.isPublic(entity.getIsPublic()) && !Objects.equals(entity.getUserId(), uid)) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "无权查看该 MCP 服务");
        }
        return entity;
    }

    /** 管理权限：仅拥有者可编辑 / 启停 / 公开私密 / 删除 / 测试 / 同步 / 发布。 */
    private McpServerEntity requireOwner(Long id, Long currentUserId) {
        McpServerEntity entity = requireExist(id);
        long uid = currentUserId == null ? DEFAULT_USER_ID : currentUserId;
        if (entity.getUserId() != null && !Objects.equals(entity.getUserId(), uid)) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "无权操作该 MCP 服务：仅拥有者可修改");
        }
        return entity;
    }

    /** 空分页结果（例如按不存在的标签筛选时提前返回，避免拼接空的 IN 条件） */
    private IPage<McpServerVO> emptyPage(long current, long pageSize) {
        Page<McpServerVO> empty = new Page<>(current, pageSize);
        empty.setTotal(0);
        empty.setRecords(List.of());
        return empty;
    }

    private McpServerVO toVO(McpServerEntity e) {
        McpServerVO vo = new McpServerVO();
        vo.setId(e.getId());
        vo.setUserId(e.getUserId());
        vo.setName(e.getName());
        vo.setDescription(e.getDescription());
        vo.setTransportType(e.getTransportType());
        vo.setUrl(e.getUrl());
        vo.setCommand(e.getCommand());
        vo.setArgs(readStringList(e.getArgs()));
        vo.setCwd(e.getCwd());
        vo.setEnv(readStringMap(e.getEnv()));
        vo.setTimeoutSeconds(e.getTimeoutSeconds());
        vo.setStatus(e.getStatus());
        vo.setIsPublic(e.getIsPublic());
        vo.setHealthStatus(e.getHealthStatus());
        vo.setLastCheckedAt(e.getLastCheckedAt());
        vo.setToolsSyncedAt(e.getToolsSyncedAt());
        vo.setPublishedVersion(e.getPublishedVersion());
        vo.setPublishedAt(e.getPublishedAt());
        vo.setCreatedAt(e.getCreatedAt());
        vo.setUpdatedAt(e.getUpdatedAt());
        return vo;
    }

    private ToolVO toToolVO(ToolEntity e) {
        ToolVO vo = new ToolVO();
        vo.setId(e.getId());
        vo.setToolCode(e.getToolCode());
        vo.setName(e.getName());
        vo.setDescription(e.getDescription());
        vo.setToolType(e.getToolType());
        vo.setMcpServerId(e.getMcpServerId());
        vo.setInputSchema(readJson(e.getInputSchema()));
        vo.setUsageCount(e.getUsageCount());
        vo.setStatus(e.getStatus());
        vo.setCreatedAt(e.getCreatedAt());
        vo.setUpdatedAt(e.getUpdatedAt());
        return vo;
    }

    private String toolCode(Long serverId, String toolName) {
        String code = TOOL_CODE_PREFIX + serverId + ":" + toolName;
        return code.length() > 100 ? code.substring(0, 100) : code;
    }

    private List<String> readStringList(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<List<String>>() {
            });
        } catch (Exception e) {
            return Collections.emptyList();
        }
    }

    private Map<String, String> readStringMap(String json) {
        if (json == null || json.isBlank()) {
            return Map.of();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<Map<String, String>>() {
            });
        } catch (Exception e) {
            return Map.of();
        }
    }

    private Object readJson(String json) {
        if (json == null || json.isBlank()) {
            return null;
        }
        try {
            return objectMapper.readValue(json, Object.class);
        } catch (Exception e) {
            return json;
        }
    }

    private String writeJson(Object value, String fieldLabel) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception e) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, fieldLabel + " 不是合法的 JSON");
        }
    }

    private String trimToNull(String s) {
        if (s == null) {
            return null;
        }
        String trimmed = s.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

}
