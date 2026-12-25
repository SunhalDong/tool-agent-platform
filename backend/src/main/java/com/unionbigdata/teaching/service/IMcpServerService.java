package com.unionbigdata.teaching.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.unionbigdata.teaching.vo.McpServerOptionVO;
import com.unionbigdata.teaching.vo.McpServerSaveVO;
import com.unionbigdata.teaching.vo.McpServerVO;
import com.unionbigdata.teaching.vo.McpTestResultVO;
import com.unionbigdata.teaching.vo.TagVO;
import com.unionbigdata.teaching.vo.ToolVO;

import java.util.List;

/**
 * MCP 服务管理：列表筛选、增删改、启停、测试连接、同步/查看工具。
 */
public interface IMcpServerService {

    /**
     * 分页查询 MCP 服务。
     *
     * @param page    页码，从 1 开始
     * @param size    每页条数
     * @param keyword 关键字，匹配名称或简介，可为空
     * @param tag     标签名，可为空
     * @param status  状态：0 禁用，1 启用，可为空
     */
    IPage<McpServerVO> pageMcpServers(long page, long size, String keyword, String tag, Integer status);

    /** 查询 MCP 服务详情（含标签、工具数量）。 */
    McpServerVO getMcpServer(Long id);

    /** 新建 MCP 服务，返回新记录 ID。 */
    Long createMcpServer(McpServerSaveVO vo, Long userId);

    /** 更新 MCP 服务基础信息与标签。 */
    void updateMcpServer(Long id, McpServerSaveVO vo, Long userId);

    /**
     * 删除 MCP 服务。按 v3.1 数据库约定走「归档」：不物理删除服务行，
     * 自动解除 Agent 挂载与工具授权、停用工具，并把服务 status 置为 2、改名释放唯一键。
     */
    void deleteMcpServer(Long id);

    /** 启用 / 禁用：status 只能为 0 或 1。 */
    void updateStatus(Long id, Integer status);

    /**
     * 发布 MCP 服务版本：要求已同步至少 1 个启用中的工具。
     * 版本号从 1.0.0 起，每次发布递增补丁位，写入 published_version / published_at。
     *
     * @return 新的版本号
     */
    String publishMcpServer(Long id);

    /**
     * 测试连接：尝试连接并拉取工具清单，更新 health_status / last_checked_at。
     * 成功时返回结果；失败时同样把 health_status 记为 fail，并抛 BusinessException（1006 MCP Server 连接失败 / 400 配置错误）。
     */
    McpTestResultVO testConnection(Long id);

    /** 同步工具清单：调用 MCP 服务 tools/list，把工具写入 tool 表并返回最新清单。 */
    List<ToolVO> syncTools(Long id);

    /** 查询某 MCP 服务已入库的工具列表。 */
    List<ToolVO> listTools(Long id);

    /** 查询全部标签（用于筛选与新建表单的候选项）。 */
    List<TagVO> listTags();

    /** 供 Agent 编排页选择挂载：启用中的 MCP 服务 + 其启用中的工具。 */
    List<McpServerOptionVO> listOptions();

}
