package com.unionbigdata.teaching.controller;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.unionbigdata.teaching.common.CurrentUserSupport;
import com.unionbigdata.teaching.common.Result;
import com.unionbigdata.teaching.dto.McpServerSaveRequest;
import com.unionbigdata.teaching.service.IMcpServerService;
import com.unionbigdata.teaching.vo.McpServerOptionVO;
import com.unionbigdata.teaching.vo.McpServerVO;
import com.unionbigdata.teaching.vo.McpTestResultVO;
import com.unionbigdata.teaching.vo.TagVO;
import com.unionbigdata.teaching.vo.ToolVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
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

import java.util.List;

/**
 * MCP 服务管理接口（任务 3.1 / 3.2 / 3.3，按 PRD V1.0「MCP 服务管理」）。
 * <p>
 * 路径按团队《接口规范》统一为 {@code /api/v4/mcp-server/**}。
 * 统一返回 {@link Result}，HTTP 状态码固定 200，成败看 code。
 * 业务错误码按规范：400 参数错误、401 未认证、404 资源不存在、409 资源冲突、1006 MCP Server 连接失败等。
 * <p>
 * 当前用户统一由 {@link CurrentUserSupport} 从 Authorization: Bearer token 解析（登录态，未登录返回 401）；
 * 可见范围用「公开/私密」（is_public）表达。
 */
@Tag(name = "MCP 服务管理")
@RestController
@RequestMapping("/api/v4/mcp-server")
public class McpServerController {

    private final IMcpServerService mcpServerService;
    private final CurrentUserSupport currentUserSupport;

    public McpServerController(IMcpServerService mcpServerService, CurrentUserSupport currentUserSupport) {
        this.mcpServerService = mcpServerService;
        this.currentUserSupport = currentUserSupport;
    }

    @Operation(summary = "分页查询 MCP 服务列表",
            description = "支持关键字（名称/简介）、标签名、启用状态、连接状态（health：ok 可用 / fail 异常 / none 待检测）筛选；只返回公开的或自己创建的 MCP 服务（私密仅拥有者可见）")
    @GetMapping("/page")
    public Result<IPage<McpServerVO>> page(
            @Parameter(description = "页码，从 1 开始") @RequestParam(defaultValue = "1") long page,
            @Parameter(description = "每页条数") @RequestParam(defaultValue = "10") long size,
            @Parameter(description = "关键字，匹配名称或简介") @RequestParam(required = false) String keyword,
            @Parameter(description = "标签名") @RequestParam(required = false) String tag,
            @Parameter(description = "启用状态：0 禁用，1 启用") @RequestParam(required = false) Integer status,
            @Parameter(description = "连接状态筛选：ok=可用，fail=异常，none=待检测") @RequestParam(required = false) String health,
            HttpServletRequest request) {
        return Result.ok(mcpServerService.pageMcpServers(page, size, keyword, tag, status, health,
                currentUserSupport.requireUserId(request)));
    }

    @Operation(summary = "查询 MCP 服务详情", description = "含标签、工具数量、拥有者、外部应用关联数、公开/私密等")
    @GetMapping("/{id}")
    public Result<McpServerVO> detail(@PathVariable Long id, HttpServletRequest request) {
        return Result.ok(mcpServerService.getMcpServer(id, currentUserSupport.requireUserId(request)));
    }

    @Operation(summary = "新建 MCP 服务", description = "content 为新记录 ID；名称必填（英文/数字/下划线 ≤15），简介必填（≤60），归属当前平台用户")
    @PostMapping
    public Result<Long> create(@Valid @RequestBody McpServerSaveRequest vo,
                               HttpServletRequest request) {
        return Result.ok(mcpServerService.createMcpServer(vo, currentUserSupport.requireUserId(request)));
    }

    @Operation(summary = "更新 MCP 服务基础信息、连接配置、标签与公开/私密")
    @PutMapping("/{id}")
    public Result<Void> update(@PathVariable Long id,
                               @Valid @RequestBody McpServerSaveRequest vo,
                               HttpServletRequest request) {
        mcpServerService.updateMcpServer(id, vo, currentUserSupport.requireUserId(request));
        return Result.ok();
    }

    @Operation(summary = "删除 MCP 服务（归档）", description = "v3.1 约定：软删除为归档 status=2；自动解除 Agent 挂载与工具授权、停用工具，不物理删行")
    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id, HttpServletRequest request) {
        mcpServerService.deleteMcpServer(id, currentUserSupport.requireUserId(request));
        return Result.ok();
    }

    @Operation(summary = "启用 / 禁用 MCP 服务", description = "status：0 禁用，1 启用")
    @PutMapping("/{id}/status")
    public Result<Void> updateStatus(@PathVariable Long id, @RequestParam Integer status, HttpServletRequest request) {
        mcpServerService.updateStatus(id, status, currentUserSupport.requireUserId(request));
        return Result.ok();
    }

    @Operation(summary = "公开 / 私密切换（扩展）", description = "isPublic：0 私密（仅自己可见），1 公开（所有用户可见）")
    @PutMapping("/{id}/public")
    public Result<Void> updatePublic(@PathVariable Long id, @RequestParam Integer isPublic, HttpServletRequest request) {
        mcpServerService.updatePublic(id, isPublic, currentUserSupport.requireUserId(request));
        return Result.ok();
    }

    @Operation(summary = "发布 MCP 服务版本", description = "要求已同步至少 1 个启用中的工具；版本号从 1.0.0 起每次发布补丁位 +1，写入 published_version / published_at")
    @PostMapping("/{id}/publish")
    public Result<String> publish(@PathVariable Long id, HttpServletRequest request) {
        return Result.ok(mcpServerService.publishMcpServer(id, currentUserSupport.requireUserId(request)));
    }

    @Operation(summary = "测试连接", description = "成功返回工具数量与耗时；失败返回业务码 1006（MCP Server 连接失败）或 400（配置错误）")
    @PostMapping("/{id}/test")
    public Result<McpTestResultVO> testConnection(@PathVariable Long id, HttpServletRequest request) {
        return Result.ok(mcpServerService.testConnection(id, currentUserSupport.requireUserId(request)));
    }

    @Operation(summary = "获取并同步工具清单", description = "规范接口：GET。调用 MCP 服务 tools/list，写入 tool 表并返回最新工具列表；连接失败返回 1006")
    @GetMapping("/{id}/tool/sync")
    public Result<List<ToolVO>> syncTools(@PathVariable Long id, HttpServletRequest request) {
        return Result.ok(mcpServerService.syncTools(id, currentUserSupport.requireUserId(request)));
    }

    @Operation(summary = "查询某 MCP 服务的工具列表（扩展）", description = "读取已入库的 tool 记录，供前端工具列表/编辑页展示")
    @GetMapping("/{id}/tool")
    public Result<List<ToolVO>> listTools(@PathVariable Long id, HttpServletRequest request) {
        return Result.ok(mcpServerService.listTools(id, currentUserSupport.requireUserId(request)));
    }

    @Operation(summary = "查询可见标签（扩展）", description = "只返回当前用户可见的 MCP 服务关联的标签，用于筛选下拉和新建表单的标签候选项")
    @GetMapping("/tag")
    public Result<List<TagVO>> listTags(HttpServletRequest request) {
        return Result.ok(mcpServerService.listTags(currentUserSupport.requireUserId(request)));
    }

    @Operation(summary = "选择 MCP 服务", description = "规范接口 /option。供 Agent 编排页使用：启用中的公开服务或自己的服务 + 其启用中的工具")
    @GetMapping("/option")
    public Result<List<McpServerOptionVO>> options(HttpServletRequest request) {
        return Result.ok(mcpServerService.listOptions(currentUserSupport.requireUserId(request)));
    }

}
