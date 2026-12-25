package com.unionbigdata.teaching.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.unionbigdata.teaching.common.BusinessException;
import com.unionbigdata.teaching.common.ErrorCodes;
import com.unionbigdata.teaching.entity.AgentMcpEntity;
import com.unionbigdata.teaching.entity.AgentToolEntity;
import com.unionbigdata.teaching.entity.EntityTagEntity;
import com.unionbigdata.teaching.entity.McpServerEntity;
import com.unionbigdata.teaching.entity.TagEntity;
import com.unionbigdata.teaching.entity.ToolEntity;
import com.unionbigdata.teaching.mapper.AgentMcpMapper;
import com.unionbigdata.teaching.mapper.AgentToolMapper;
import com.unionbigdata.teaching.mapper.EntityTagMapper;
import com.unionbigdata.teaching.mapper.McpServerMapper;
import com.unionbigdata.teaching.mapper.TagMapper;
import com.unionbigdata.teaching.mapper.ToolMapper;
import com.unionbigdata.teaching.mcp.McpClientService;
import com.unionbigdata.teaching.mcp.McpToolDescriptor;
import com.unionbigdata.teaching.service.IMcpServerService;
import com.unionbigdata.teaching.vo.McpServerOptionVO;
import com.unionbigdata.teaching.vo.McpServerSaveVO;
import com.unionbigdata.teaching.vo.McpServerVO;
import com.unionbigdata.teaching.vo.McpTestResultVO;
import com.unionbigdata.teaching.vo.TagVO;
import com.unionbigdata.teaching.vo.ToolVO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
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
import java.util.Locale;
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

    /** entity_tag.entity_type 中 MCP 服务的取值 */
    private static final String ENTITY_TYPE = "MCP_SERVER";
    private static final Set<String> TRANSPORTS = Set.of("STDIO", "STREAMABLE_HTTP", "SSE");
    private static final Set<String> SCOPES = Set.of("all", "mine", "builtin");
    private static final int MAX_TAGS = 5;
    private static final int MAX_TAG_LENGTH = 50;
    /**
     * 平台内置 MCP 服务的归属账号（对应 sql/seed.sql 里的管理员 id=1）。
     * 约定：user_id=1 的服务为「基础 MCP」，所有用户可见、只读、可被 Agent 挂载；
     * 其他 user_id 的服务为「用户 MCP」，仅本人可见、可管理。
     */
    private static final long PLATFORM_OWNER_ID = 1L;

    private final McpServerMapper mcpServerMapper;
    private final ToolMapper toolMapper;
    private final TagMapper tagMapper;
    private final EntityTagMapper entityTagMapper;
    private final AgentMcpMapper agentMcpMapper;
    private final AgentToolMapper agentToolMapper;
    private final McpClientService mcpClientService;
    private final ObjectMapper objectMapper;
    private final JdbcTemplate jdbcTemplate;

    public McpServerServiceImpl(McpServerMapper mcpServerMapper,
                                ToolMapper toolMapper,
                                TagMapper tagMapper,
                                EntityTagMapper entityTagMapper,
                                AgentMcpMapper agentMcpMapper,
                                AgentToolMapper agentToolMapper,
                                McpClientService mcpClientService,
                                ObjectMapper objectMapper,
                                JdbcTemplate jdbcTemplate) {
        this.mcpServerMapper = mcpServerMapper;
        this.toolMapper = toolMapper;
        this.tagMapper = tagMapper;
        this.entityTagMapper = entityTagMapper;
        this.agentMcpMapper = agentMcpMapper;
        this.agentToolMapper = agentToolMapper;
        this.mcpClientService = mcpClientService;
        this.objectMapper = objectMapper;
        this.jdbcTemplate = jdbcTemplate;
    }

    // ==================== 查询 ====================

    @Override
    public IPage<McpServerVO> pageMcpServers(long page, long size, String keyword, String tag, Integer status,
                                             String scope, Long currentUserId) {
        long current = page < 1 ? 1 : page;
        long pageSize = size < 1 ? 10 : Math.min(size, 100);
        long uid = currentUserId == null ? PLATFORM_OWNER_ID : currentUserId;
        String normalizedScope = scope == null || scope.isBlank() ? "all" : scope.trim().toLowerCase(Locale.ROOT);
        if (!SCOPES.contains(normalizedScope)) {
            throw new BusinessException(ErrorCodes.BAD_REQUEST, "scope 只能是 all、mine 或 builtin");
        }

        LambdaQueryWrapper<McpServerEntity> wrapper = new LambdaQueryWrapper<>();
        // 归属隔离：任何 scope 都不会返回其他用户的私有 MCP
        if ("builtin".equals(normalizedScope)) {
            wrapper.eq(McpServerEntity::getUserId, PLATFORM_OWNER_ID);
        } else if ("mine".equals(normalizedScope)) {
            wrapper.eq(McpServerEntity::getUserId, uid);
        } else {
            // all = 平台内置 + 我的
            wrapper.and(w -> w.eq(McpServerEntity::getUserId, PLATFORM_OWNER_ID)
                    .or().eq(McpServerEntity::getUserId, uid));
        }
        if (keyword != null && !keyword.isBlank()) {
            String kw = keyword.trim();
            wrapper.and(w -> w.like(McpServerEntity::getName, kw).or().like(McpServerEntity::getDescription, kw));
        }
        if (status != null) {
            wrapper.eq(McpServerEntity::getStatus, status);
        } else {
            // v3.1：status=2 为已归档（等同删除），列表默认不展示
            wrapper.ne(McpServerEntity::getStatus, 2);
        }
        if (tag != null && !tag.isBlank()) {
            // 按标签名筛选：entity_tag 里 entity_type=MCP_SERVER 且关联到该标签名的实体
            wrapper.apply("EXISTS (SELECT 1 FROM entity_tag et JOIN tag t ON et.tag_id = t.id"
                            + " WHERE et.entity_type = 'MCP_SERVER' AND et.entity_id = mcp_server.id AND t.name = {0})",
                    tag.trim());
        }
        wrapper.orderByDesc(McpServerEntity::getUpdatedAt).orderByDesc(McpServerEntity::getId);

        Page<McpServerEntity> entityPage = mcpServerMapper.selectPage(new Page<>(current, pageSize), wrapper);
        IPage<McpServerVO> voPage = entityPage.convert(e -> toVO(e, uid));
        fillExtra(voPage.getRecords());
        return voPage;
    }

    @Override
    public McpServerVO getMcpServer(Long id, Long currentUserId) {
        long uid = currentUserId == null ? PLATFORM_OWNER_ID : currentUserId;
        McpServerVO vo = toVO(requireVisible(id, uid), uid);
        fillExtra(List.of(vo));
        return vo;
    }

    @Override
    public List<ToolVO> listTools(Long id, Long currentUserId) {
        long uid = currentUserId == null ? PLATFORM_OWNER_ID : currentUserId;
        requireVisible(id, uid);
        List<ToolEntity> tools = toolMapper.selectList(new LambdaQueryWrapper<ToolEntity>()
                .eq(ToolEntity::getMcpServerId, id)
                .orderByAsc(ToolEntity::getId));
        return tools.stream().map(this::toToolVO).toList();
    }

    @Override
    public List<TagVO> listTags() {
        return tagMapper.selectList(new LambdaQueryWrapper<TagEntity>().orderByAsc(TagEntity::getId))
                .stream().map(t -> {
                    TagVO vo = new TagVO();
                    vo.setId(t.getId());
                    vo.setName(t.getName());
                    return vo;
                }).toList();
    }

    @Override
    public List<McpServerOptionVO> listOptions(Long currentUserId) {
        long uid = currentUserId == null ? PLATFORM_OWNER_ID : currentUserId;
        List<McpServerEntity> servers = mcpServerMapper.selectList(new LambdaQueryWrapper<McpServerEntity>()
                .eq(McpServerEntity::getStatus, 1)
                .and(w -> w.eq(McpServerEntity::getUserId, PLATFORM_OWNER_ID)
                        .or().eq(McpServerEntity::getUserId, uid))
                .orderByAsc(McpServerEntity::getId));
        if (servers.isEmpty()) {
            return List.of();
        }
        List<Long> serverIds = servers.stream().map(McpServerEntity::getId).toList();

        // 标签：一次查出所有关联再分组
        List<EntityTagEntity> links = entityTagMapper.selectList(new LambdaQueryWrapper<EntityTagEntity>()
                .eq(EntityTagEntity::getEntityType, ENTITY_TYPE)
                .in(EntityTagEntity::getEntityId, serverIds));
        Map<Long, String> tagNameById = new HashMap<>();
        if (!links.isEmpty()) {
            tagMapper.selectBatchIds(links.stream().map(EntityTagEntity::getTagId).collect(Collectors.toSet()))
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
                .eq(ToolEntity::getStatus, 1)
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
    public Long createMcpServer(McpServerSaveVO vo, Long userId) {
        Long ownerId = userId == null ? 1L : userId;
        Integer userCount = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM sys_user WHERE id = ?", Integer.class, ownerId);
        if (userCount == null || userCount == 0) {
            throw new BusinessException(ErrorCodes.UNAUTHORIZED,
                    "当前用户不存在（sys_user.id=" + ownerId + "），请先初始化用户数据");
        }
        McpServerEntity entity = new McpServerEntity();
        entity.setUserId(ownerId);
        applySave(entity, vo);
        // v3.1：uk_mcp_server_user_name，名称在同一用户下唯一
        checkNameUnique(entity.getName(), ownerId, null);
        entity.setUpdatedBy(ownerId);
        if (entity.getStatus() == null) {
            entity.setStatus(1);
        }
        mcpServerMapper.insert(entity);
        replaceTags(entity.getId(), normalizeTags(vo.getTags()));
        return entity.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateMcpServer(Long id, McpServerSaveVO vo, Long userId) {
        long uid = userId == null ? PLATFORM_OWNER_ID : userId;
        McpServerEntity entity = requireEditable(id, uid);
        applySave(entity, vo);
        checkNameUnique(entity.getName(), entity.getUserId(), id);
        entity.setUpdatedBy(uid);
        mcpServerMapper.updateById(entity);
        replaceTags(id, normalizeTags(vo.getTags()));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteMcpServer(Long id, Long currentUserId) {
        long uid = currentUserId == null ? PLATFORM_OWNER_ID : currentUserId;
        McpServerEntity server = requireEditable(id, uid);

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
                if (tool.getStatus() == null || tool.getStatus() != 0) {
                    tool.setStatus(0);
                    toolMapper.updateById(tool);
                }
            }
        }

        String suffix = "_deleted_" + id;
        String baseName = server.getName() == null ? "mcp" : server.getName();
        if (baseName.length() + suffix.length() > 100) {
            baseName = baseName.substring(0, 100 - suffix.length());
        }
        server.setName(baseName + suffix);
        server.setStatus(2);
        mcpServerMapper.updateById(server);
    }

    @Override
    public void updateStatus(Long id, Integer status, Long currentUserId) {
        if (status == null || (status != 0 && status != 1)) {
            throw new BusinessException(ErrorCodes.BAD_REQUEST, "状态只能为 0（禁用）或 1（启用）");
        }
        long uid = currentUserId == null ? PLATFORM_OWNER_ID : currentUserId;
        McpServerEntity entity = requireEditable(id, uid);
        entity.setStatus(status);
        mcpServerMapper.updateById(entity);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public String publishMcpServer(Long id, Long currentUserId) {
        long uid = currentUserId == null ? PLATFORM_OWNER_ID : currentUserId;
        McpServerEntity entity = requireEditable(id, uid);
        Long toolCount = toolMapper.selectCount(new LambdaQueryWrapper<ToolEntity>()
                .eq(ToolEntity::getMcpServerId, id)
                .eq(ToolEntity::getStatus, 1));
        if (toolCount == null || toolCount == 0) {
            throw new BusinessException(ErrorCodes.CONFLICT, "请先获取工具清单（同步工具）后再发布");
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
        long uid = currentUserId == null ? PLATFORM_OWNER_ID : currentUserId;
        McpServerEntity server = requireEditable(id, uid);
        long start = System.currentTimeMillis();
        LocalDateTime now = LocalDateTime.now();
        try {
            List<McpToolDescriptor> tools = mcpClientService.listTools(server);
            server.setHealthStatus("ok");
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
            log.warn("测试 MCP 连接失败，serverId={} : {}", id, e.getMessage());
            server.setHealthStatus("fail");
            server.setLastCheckedAt(now);
            mcpServerMapper.updateById(server);
            throw e;
        } catch (Exception e) {
            log.warn("测试 MCP 连接失败，serverId={} : {}", id, e.getMessage());
            server.setHealthStatus("fail");
            server.setLastCheckedAt(now);
            mcpServerMapper.updateById(server);
            throw new BusinessException(ErrorCodes.MCP_SERVER_CONNECT_FAILED,
                    "连接 MCP 服务失败：" + (e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage()));
        }
    }

    @Override
    public List<ToolVO> syncTools(Long id, Long currentUserId) {
        long uid = currentUserId == null ? PLATFORM_OWNER_ID : currentUserId;
        McpServerEntity server = requireEditable(id, uid);
        List<McpToolDescriptor> remoteTools;
        try {
            remoteTools = mcpClientService.listTools(server);
        } catch (BusinessException e) {
            server.setHealthStatus("fail");
            server.setLastCheckedAt(LocalDateTime.now());
            mcpServerMapper.updateById(server);
            throw e;
        } catch (Exception e) {
            server.setHealthStatus("fail");
            server.setLastCheckedAt(LocalDateTime.now());
            mcpServerMapper.updateById(server);
            throw new BusinessException(ErrorCodes.MCP_SERVER_CONNECT_FAILED, "获取工具清单失败：" + e.getMessage());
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
                entity.setToolType("MCP");
                entity.setMcpServerId(id);
                entity.setInputSchema(desc.inputSchema());
                entity.setUsageCount(0L);
                entity.setStatus(1);
                toolMapper.insert(entity);
            } else {
                // 保留已有的 status / usage_count，只刷新工具描述信息
                entity.setName(desc.name());
                entity.setDescription(desc.description());
                entity.setInputSchema(desc.inputSchema());
                entity.setToolType("MCP");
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
        server.setHealthStatus("ok");
        server.setLastCheckedAt(now);
        mcpServerMapper.updateById(server);

        return listTools(id, uid);
    }

    // ==================== 内部工具方法 ====================

    /** 把保存入参校验、规范化后写入 entity（跨字段规则都在这里）。 */
    private void applySave(McpServerEntity entity, McpServerSaveVO vo) {
        if (vo == null) {
            throw new BusinessException(ErrorCodes.BAD_REQUEST, "请求参数不能为空");
        }
        String name = vo.getName() == null ? "" : vo.getName().trim();
        if (name.isEmpty()) {
            throw new BusinessException(ErrorCodes.BAD_REQUEST, "服务名称不能为空");
        }
        String transport = vo.getTransportType() == null ? "" : vo.getTransportType().trim().toUpperCase(Locale.ROOT);
        if (!TRANSPORTS.contains(transport)) {
            throw new BusinessException(ErrorCodes.BAD_REQUEST, "传输方式只能是 STDIO、STREAMABLE_HTTP 或 SSE");
        }

        entity.setName(name);
        entity.setDescription(trimToNull(vo.getDescription()));
        entity.setTransportType(transport);
        if (vo.getTimeoutSeconds() != null) {
            if (vo.getTimeoutSeconds() < 1 || vo.getTimeoutSeconds() > 600) {
                throw new BusinessException(ErrorCodes.BAD_REQUEST, "超时时间需在 1~600 秒之间");
            }
            entity.setTimeoutSeconds(vo.getTimeoutSeconds());
        } else if (entity.getTimeoutSeconds() == null) {
            entity.setTimeoutSeconds(30);
        }
        if (vo.getStatus() != null) {
            if (vo.getStatus() != 0 && vo.getStatus() != 1) {
                throw new BusinessException(ErrorCodes.BAD_REQUEST, "状态只能为 0（禁用）或 1（启用）");
            }
            entity.setStatus(vo.getStatus());
        } else if (entity.getStatus() == null) {
            entity.setStatus(1);
        }

        if ("STDIO".equals(transport)) {
            String command = trimToNull(vo.getCommand());
            if (command == null) {
                throw new BusinessException(ErrorCodes.BAD_REQUEST, "STDIO 传输方式需要填写启动命令 command");
            }
            entity.setCommand(command);
            entity.setUrl(null);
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
                throw new BusinessException(ErrorCodes.BAD_REQUEST, "STREAMABLE_HTTP / SSE 传输方式需要填写服务地址 url");
            }
            validateUrl(url);
            entity.setUrl(url);
            entity.setCommand(null);
            entity.setArgs(null);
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
            throw new BusinessException(ErrorCodes.BAD_REQUEST, "服务地址不合法：" + url + "（" + e.getMessage() + "）");
        }
    }

    private void checkNameUnique(String name, Long userId, Long excludeId) {
        Long count = mcpServerMapper.selectCount(new LambdaQueryWrapper<McpServerEntity>()
                .eq(userId != null, McpServerEntity::getUserId, userId)
                .eq(McpServerEntity::getName, name)
                .ne(excludeId != null, McpServerEntity::getId, excludeId));
        if (count != null && count > 0) {
            throw new BusinessException(ErrorCodes.CONFLICT, "服务名称已存在：" + name);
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
                throw new BusinessException(ErrorCodes.BAD_REQUEST, "单个标签不能超过 " + MAX_TAG_LENGTH + " 个字符");
            }
            result.add(name);
        }
        if (result.size() > MAX_TAGS) {
            throw new BusinessException(ErrorCodes.BAD_REQUEST, "标签最多 " + MAX_TAGS + " 个");
        }
        return new ArrayList<>(result);
    }

    /** 全量替换某 MCP 服务的标签关联：删旧关联，不存在的标签自动创建。 */
    private void replaceTags(Long serverId, List<String> tags) {
        entityTagMapper.delete(new LambdaQueryWrapper<EntityTagEntity>()
                .eq(EntityTagEntity::getEntityType, ENTITY_TYPE)
                .eq(EntityTagEntity::getEntityId, serverId));
        for (String name : tags) {
            TagEntity tag = tagMapper.selectOne(new LambdaQueryWrapper<TagEntity>()
                    .eq(TagEntity::getName, name).last("LIMIT 1"));
            if (tag == null) {
                tag = new TagEntity();
                tag.setName(name);
                tagMapper.insert(tag);
            }
            EntityTagEntity link = new EntityTagEntity();
            link.setEntityType(ENTITY_TYPE);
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
                .eq(EntityTagEntity::getEntityType, ENTITY_TYPE)
                .in(EntityTagEntity::getEntityId, ids));
        Map<Long, String> tagNames = new HashMap<>();
        if (!links.isEmpty()) {
            tagMapper.selectBatchIds(links.stream().map(EntityTagEntity::getTagId).collect(Collectors.toSet()))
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

        for (McpServerVO vo : list) {
            vo.setTags(tagsByEntity.getOrDefault(vo.getId(), List.of()));
            vo.setToolCount(toolCounts.getOrDefault(vo.getId(), 0L));
        }
    }

    private McpServerEntity requireExist(Long id) {
        McpServerEntity entity = id == null ? null : mcpServerMapper.selectById(id);
        if (entity == null || (entity.getStatus() != null && entity.getStatus() == 2)) {
            throw new BusinessException(ErrorCodes.NOT_FOUND, "MCP 服务不存在或已归档，id=" + id);
        }
        return entity;
    }

    /** 是否平台内置服务：user_id = 1（平台账号）的预置服务，所有用户可见、只读 */
    private boolean isBuiltin(McpServerEntity e) {
        return e.getUserId() != null && e.getUserId() == PLATFORM_OWNER_ID;
    }

    /** 查看权限：平台内置服务所有人可见；用户 MCP 仅本人可见；其他用户的服务返回 403 */
    private McpServerEntity requireVisible(Long id, long currentUserId) {
        McpServerEntity entity = requireExist(id);
        if (!isBuiltin(entity) && !Objects.equals(entity.getUserId(), currentUserId)) {
            throw new BusinessException(ErrorCodes.FORBIDDEN, "无权查看该 MCP 服务（仅平台内置服务或本人创建的服务可见）");
        }
        return entity;
    }

    /** 管理权限：只有服务所有者可编辑 / 启停 / 删除 / 测试 / 同步 / 发布；平台内置服务仅平台账号可操作 */
    private McpServerEntity requireEditable(Long id, long currentUserId) {
        McpServerEntity entity = requireExist(id);
        if (!Objects.equals(entity.getUserId(), currentUserId)) {
            if (isBuiltin(entity)) {
                throw new BusinessException(ErrorCodes.FORBIDDEN, "平台内置 MCP 服务仅平台账号可操作，普通用户只读");
            }
            throw new BusinessException(ErrorCodes.FORBIDDEN, "无权操作该 MCP 服务：只能管理自己创建的 MCP");
        }
        return entity;
    }

    private McpServerVO toVO(McpServerEntity e, long currentUserId) {
        McpServerVO vo = new McpServerVO();
        vo.setId(e.getId());
        vo.setUserId(e.getUserId());
        vo.setName(e.getName());
        vo.setDescription(e.getDescription());
        vo.setTransportType(e.getTransportType());
        vo.setUrl(e.getUrl());
        vo.setCommand(e.getCommand());
        vo.setArgs(readStringList(e.getArgs()));
        vo.setEnv(readStringMap(e.getEnv()));
        vo.setTimeoutSeconds(e.getTimeoutSeconds());
        vo.setStatus(e.getStatus());
        vo.setHealthStatus(e.getHealthStatus());
        vo.setLastCheckedAt(e.getLastCheckedAt());
        vo.setToolsSyncedAt(e.getToolsSyncedAt());
        vo.setPublishedVersion(e.getPublishedVersion());
        vo.setPublishedAt(e.getPublishedAt());
        vo.setBuiltin(isBuiltin(e));
        vo.setEditable(Objects.equals(e.getUserId(), currentUserId));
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
        String code = "MCP:" + serverId + ":" + toolName;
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
            throw new BusinessException(ErrorCodes.BAD_REQUEST, fieldLabel + " 不是合法的 JSON");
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
