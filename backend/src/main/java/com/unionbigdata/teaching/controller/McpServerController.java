package com.unionbigdata.teaching.controller;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.unionbigdata.teaching.common.Result;
import com.unionbigdata.teaching.service.IMcpServerService;
import com.unionbigdata.teaching.vo.McpServerOptionVO;
import com.unionbigdata.teaching.vo.McpServerSaveVO;
import com.unionbigdata.teaching.vo.McpServerVO;
import com.unionbigdata.teaching.vo.McpTestResultVO;
import com.unionbigdata.teaching.vo.TagVO;
import com.unionbigdata.teaching.vo.ToolVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * MCP 服务管理接口（任务 3.1 / 3.2 / 3.3）。
 * <p>
 * 路径按团队《接口规范》统一为 {@code /api/v4/mcp-server/**}。
 * 统一返回 {@link Result}，HTTP 状态码固定 200，成败看 code。
 * 业务错误码按规范：400 参数错误、401 未认证、403 无权限、404 资源不存在、409 资源冲突、1006 MCP Server 连接失败等。
 * <p>
 * 归属与权限（基础 MCP vs 用户 MCP）：
 * <ul>
 *   <li>平台内置 MCP：user_id = 1（平台管理员账号）的预置服务，所有用户可见、只读、可挂载</li>
 *   <li>用户 MCP：user_id = 当前用户的服务，仅本人可见、可管理</li>
 * </ul>
 * 当前项目尚未接入登录模块：用请求头 X-User-Id 标识当前用户（缺省 1 = 平台管理员），前端有演示身份切换。
 */
@Tag(name = "MCP 服务管理")
@RestController
@RequestMapping("/api/v4/mcp-server")
public class McpServerController {

    private final IMcpServerService mcpServerService;

    public McpServerController(IMcpServerService mcpServerService) {
        this.mcpServerService = mcpServerService;
    }

    @Operation(summary = "分页查询 MCP 服务列表",
            description = "支持关键字（名称/简介）、标签名、状态筛选；scope：all=平台内置+我的（默认）、mine=我的、builtin=平台内置；不会返回其他用户的私有 MCP")
    @GetMapping("/page")
    public Result<IPage<McpServerVO>> page(
            @Parameter(description = "页码，从 1 开始") @RequestParam(defaultValue = "1") long page,
            @Parameter(description = "每页条数") @RequestParam(defaultValue = "10") long size,
            @Parameter(description = "关键字，匹配名称或简介") @RequestParam(required = false) String keyword,
            @Parameter(description = "标签名") @RequestParam(required = false) String tag,
            @Parameter(description = "状态：0 禁用，1 启用") @RequestParam(required = false) Integer status,
            @Parameter(description = "可见范围：all（平台内置+我的，默认）、mine（我的）、builtin（平台内置）")
            @RequestParam(required = false, defaultValue = "all") String scope,
            @Parameter(description = "当前用户 ID（演示用，缺省 1=平台管理员）")
            @RequestHeader(value = "X-User-Id", required = false, defaultValue = "1") Long userId) {
        return Result.ok(mcpServerService.pageMcpServers(page, size, keyword, tag, status, scope, userId));
    }

    @Operation(summary = "查询 MCP 服务详情", description = "含标签、工具数量、builtin/editable；平台内置或本人可见，否则 403")
    @GetMapping("/{id}")
    public Result<McpServerVO> detail(@PathVariable Long id,
                                      @RequestHeader(value = "X-User-Id", required = false, defaultValue = "1") Long userId) {
        return Result.ok(mcpServerService.getMcpServer(id, userId));
    }

    @Operation(summary = "新建 MCP 服务", description = "content 为新记录 ID；归属为当前 X-User-Id 用户（缺省 1=平台管理员，创建的是平台内置服务）")
    @PostMapping
    public Result<Long> create(@Valid @RequestBody McpServerSaveVO vo,
                               @RequestHeader(value = "X-User-Id", required = false, defaultValue = "1") Long userId) {
        return Result.ok(mcpServerService.createMcpServer(vo, userId));
    }

    @Operation(summary = "更新 MCP 服务基础信息与标签", description = "仅本人创建的服务可改；平台内置服务仅平台账号可改，普通用户 403")
    @PutMapping("/{id}")
    public Result<Void> update(@PathVariable Long id,
                               @Valid @RequestBody McpServerSaveVO vo,
                               @RequestHeader(value = "X-User-Id", required = false, defaultValue = "1") Long userId) {
        mcpServerService.updateMcpServer(id, vo, userId);
        return Result.ok();
    }

    @Operation(summary = "删除 MCP 服务（归档）", description = "仅本人可删。v3.1 约定：软删除为归档 status=2；自动解除 Agent 挂载与工具授权、停用工具，不物理删行")
    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id,
                               @RequestHeader(value = "X-User-Id", required = false, defaultValue = "1") Long userId) {
        mcpServerService.deleteMcpServer(id, userId);
        return Result.ok();
    }

    @Operation(summary = "启用 / 禁用 MCP 服务", description = "status：0 禁用，1 启用；仅本人可操作")
    @PutMapping("/{id}/status")
    public Result<Void> updateStatus(@PathVariable Long id,
                                     @RequestParam Integer status,
                                     @RequestHeader(value = "X-User-Id", required = false, defaultValue = "1") Long userId) {
        mcpServerService.updateStatus(id, status, userId);
        return Result.ok();
    }

    @Operation(summary = "发布 MCP 服务版本", description = "仅本人可操作；要求已同步至少 1 个启用中的工具；版本号从 1.0.0 起每次发布补丁位 +1，写入 published_version / published_at")
    @PostMapping("/{id}/publish")
    public Result<String> publish(@PathVariable Long id,
                                  @RequestHeader(value = "X-User-Id", required = false, defaultValue = "1") Long userId) {
        return Result.ok(mcpServerService.publishMcpServer(id, userId));
    }

    @Operation(summary = "测试连接", description = "仅本人可操作。成功返回工具数量与耗时；失败返回业务码 1006（MCP Server 连接失败）或 400（配置错误）")
    @PostMapping("/{id}/test")
    public Result<McpTestResultVO> testConnection(@PathVariable Long id,
                                                  @RequestHeader(value = "X-User-Id", required = false, defaultValue = "1") Long userId) {
        return Result.ok(mcpServerService.testConnection(id, userId));
    }

    @Operation(summary = "获取并同步工具清单", description = "规范接口：GET，仅本人可操作。调用 MCP 服务 tools/list，写入 tool 表并返回最新工具列表；连接失败返回 1006")
    @GetMapping("/{id}/tool/sync")
    public Result<List<ToolVO>> syncTools(@PathVariable Long id,
                                          @RequestHeader(value = "X-User-Id", required = false, defaultValue = "1") Long userId) {
        return Result.ok(mcpServerService.syncTools(id, userId));
    }

    @Operation(summary = "查询某 MCP 服务的工具列表（扩展）", description = "读取已入库的 tool 记录，供前端抽屉/编辑页展示；平台内置或本人可见")
    @GetMapping("/{id}/tool")
    public Result<List<ToolVO>> listTools(@PathVariable Long id,
                                          @RequestHeader(value = "X-User-Id", required = false, defaultValue = "1") Long userId) {
        return Result.ok(mcpServerService.listTools(id, userId));
    }

    @Operation(summary = "查询全部标签（扩展）", description = "用于筛选下拉和新建表单的标签候选项")
    @GetMapping("/tag")
    public Result<List<TagVO>> listTags() {
        return Result.ok(mcpServerService.listTags());
    }

    @Operation(summary = "选择 MCP 服务", description = "规范接口 /option。供 Agent 编排页使用：当前用户可用的启用中服务（平台内置 + 我的）+ 其启用中的工具")
    @GetMapping("/option")
    public Result<List<McpServerOptionVO>> options(
            @RequestHeader(value = "X-User-Id", required = false, defaultValue = "1") Long userId) {
        return Result.ok(mcpServerService.listOptions(userId));
    }

}
