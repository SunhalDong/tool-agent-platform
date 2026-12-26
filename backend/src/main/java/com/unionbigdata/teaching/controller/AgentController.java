package com.unionbigdata.teaching.controller;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.unionbigdata.teaching.common.CurrentUserSupport;
import com.unionbigdata.teaching.common.Result;
import com.unionbigdata.teaching.dto.AgentMcpBindRequest;
import com.unionbigdata.teaching.dto.AgentRecentRequest;
import com.unionbigdata.teaching.dto.AgentSaveRequest;
import com.unionbigdata.teaching.dto.AgentSkillBindRequest;
import com.unionbigdata.teaching.dto.AgentTagCreateRequest;
import com.unionbigdata.teaching.dto.AgentToolAuthRequest;
import com.unionbigdata.teaching.dto.AgentVisibilityRequest;
import com.unionbigdata.teaching.service.IAgentService;
import com.unionbigdata.teaching.vo.AgentDetailVO;
import com.unionbigdata.teaching.vo.AgentListVO;
import com.unionbigdata.teaching.vo.AgentOptionsVO;
import com.unionbigdata.teaching.vo.AgentPublishVO;
import com.unionbigdata.teaching.vo.AgentRecentVO;
import com.unionbigdata.teaching.vo.TagVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.core.io.Resource;
import org.springframework.http.MediaType;
import org.springframework.http.MediaTypeFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@Tag(name = "Agent管理")
@RestController
@RequestMapping("/api/v5/agent")
public class AgentController {

    private final IAgentService agentService;
    private final CurrentUserSupport currentUserSupport;

    public AgentController(IAgentService agentService, CurrentUserSupport currentUserSupport) {
        this.agentService = agentService;
        this.currentUserSupport = currentUserSupport;
    }

    @Operation(summary = "分页查询 Agent", description = "支持 keyword（名称/描述模糊）、status、isPublic（0私密/1公开）、tagId 过滤")
    @GetMapping("/page")
    public Result<IPage<AgentListVO>> page(@RequestParam(defaultValue = "1") long page,
                                            @RequestParam(defaultValue = "10") long size,
                                            @RequestParam(required = false) String keyword,
                                            @RequestParam(required = false) Integer status,
                                            @RequestParam(required = false) Integer isPublic,
                                            @RequestParam(required = false) Long tagId,
                                            HttpServletRequest request) {
        Long userId = currentUserSupport.requireUserId(request);
        return Result.ok(agentService.pageAgents(page, size, keyword, status, isPublic, tagId, userId));
    }

    @Operation(summary = "查询 Agent 详情", description = "含标签、已挂载 MCP 服务、工具白名单、Skill 绑定")
    @GetMapping("/{id}")
    public Result<AgentDetailVO> detail(@PathVariable Long id, HttpServletRequest request) {
        Long userId = currentUserSupport.requireUserId(request);
        return Result.ok(agentService.getAgentDetail(id, userId));
    }

    @Operation(summary = "新建 Agent", description = "新建为草稿，content 返回新 Agent 的 ID")
    @PostMapping
    public Result<Long> create(@Valid @RequestBody AgentSaveRequest body, HttpServletRequest request) {
        Long userId = currentUserSupport.requireUserId(request);
        return Result.ok(agentService.createAgent(body, userId));
    }

    @Operation(summary = "编辑 Agent", description = "仅负责人可编辑；不修改状态和发布信息")
    @PutMapping("/{id}")
    public Result<Void> update(@PathVariable Long id, @Valid @RequestBody AgentSaveRequest body,
                               HttpServletRequest request) {
        Long userId = currentUserSupport.requireUserId(request);
        agentService.updateAgent(id, body, userId);
        return Result.ok();
    }

    @Operation(summary = "删除 Agent", description = "软删：status 置为 2（已下线）")
    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id, HttpServletRequest request) {
        Long userId = currentUserSupport.requireUserId(request);
        agentService.deleteAgent(id, userId);
        return Result.ok();
    }

    @Operation(summary = "切换 Agent 公开/私密", description = "仅负责人可操作；isPublic：0私密，1公开")
    @PutMapping("/{id}/visibility")
    public Result<Void> updateVisibility(@PathVariable Long id, @Valid @RequestBody AgentVisibilityRequest body,
                                         HttpServletRequest request) {
        Long userId = currentUserSupport.requireUserId(request);
        agentService.updateAgentVisibility(id, body, userId);
        return Result.ok();
    }

    @Operation(summary = "挂载 MCP 服务", description = "全量替换该 Agent 挂载的 MCP 服务 ID 列表")
    @PutMapping("/{id}/mcp")
    public Result<Void> bindMcp(@PathVariable Long id, @Valid @RequestBody AgentMcpBindRequest body,
                                HttpServletRequest request) {
        Long userId = currentUserSupport.requireUserId(request);
        agentService.bindMcp(id, body, userId);
        return Result.ok();
    }

    @Operation(summary = "工具授权白名单", description = "全量替换允许该 Agent 使用的工具 ID 列表")
    @PutMapping("/{id}/tool")
    public Result<Void> bindTools(@PathVariable Long id, @Valid @RequestBody AgentToolAuthRequest body,
                                  HttpServletRequest request) {
        Long userId = currentUserSupport.requireUserId(request);
        agentService.bindTools(id, body, userId);
        return Result.ok();
    }

    @Operation(summary = "挂载 Skill", description = "全量替换该 Agent 挂载的 Skill（可带启用状态和排序）")
    @PutMapping("/{id}/skill")
    public Result<Void> bindSkills(@PathVariable Long id, @Valid @RequestBody AgentSkillBindRequest body,
                                   HttpServletRequest request) {
        Long userId = currentUserSupport.requireUserId(request);
        agentService.bindSkills(id, body, userId);
        return Result.ok();
    }

    @Operation(summary = "最近使用 / 置顶列表")
    @GetMapping("/recent")
    public Result<List<AgentRecentVO>> recentList(HttpServletRequest request) {
        Long userId = currentUserSupport.requireUserId(request);
        return Result.ok(agentService.listRecent(userId));
    }

    @Operation(summary = "记录使用 / 切换置顶", description = "请求体 agentId 必填；pinned 传 0/1 可切换置顶")
    @PutMapping("/recent")
    public Result<Void> recentTouch(@Valid @RequestBody AgentRecentRequest body, HttpServletRequest request) {
        Long userId = currentUserSupport.requireUserId(request);
        agentService.touchRecent(body, userId);
        return Result.ok();
    }

    @Operation(summary = "移除最近使用", description = "id 为最近使用记录 ID（列表返回的 id）")
    @DeleteMapping("/recent/{id}")
    public Result<Void> recentRemove(@PathVariable Long id, HttpServletRequest request) {
        Long userId = currentUserSupport.requireUserId(request);
        agentService.removeRecent(id, userId);
        return Result.ok();
    }

    @Operation(summary = "发布 Agent 版本", description = "扩展接口：设置已发布并递增 published_version（v1/v2...）")
    @PostMapping("/{id}/publish")
    public Result<AgentPublishVO> publish(@PathVariable Long id, HttpServletRequest request) {
        Long userId = currentUserSupport.requireUserId(request);
        return Result.ok(agentService.publishAgent(id, userId));
    }

    @Operation(summary = "Agent 编辑器可选项", description = "MCP 服务及工具、BUILTIN/CUSTOM 工具、Skill、标签、模型名候选")
    @GetMapping("/options")
    public Result<AgentOptionsVO> options(HttpServletRequest request) {
        Long userId = currentUserSupport.requireUserId(request);
        return Result.ok(agentService.getOptions(userId));
    }

    @Operation(summary = "创建标签", description = "标签已存在时返回已有标签；成功后前端刷新 options 标签列表")
    @PostMapping("/tag")
    public Result<TagVO> createTag(@Valid @RequestBody AgentTagCreateRequest body, HttpServletRequest request) {
        Long userId = currentUserSupport.requireUserId(request);
        return Result.ok(agentService.createTag(body, userId));
    }

    @Operation(summary = "上传头像", description = "multipart 字段名 file；仅支持图片，大小不超过2MB，返回可访问的 URL")
    @PostMapping(value = "/avatar", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Result<String> uploadAvatar(@RequestParam("file") MultipartFile file, HttpServletRequest request) {
        Long userId = currentUserSupport.requireUserId(request);
        return Result.ok(agentService.uploadAvatar(file, userId));
    }

    @Operation(summary = "读取头像", description = "根据上传返回的文件名读取头像资源")
    @GetMapping("/avatar/{filename}")
    public ResponseEntity<Resource> getAvatar(@PathVariable String filename) {
        Resource resource = agentService.loadAvatar(filename);
        MediaType mediaType = MediaTypeFactory.getMediaType(resource).orElse(MediaType.APPLICATION_OCTET_STREAM);
        return ResponseEntity.ok().contentType(mediaType).body(resource);
    }
}
