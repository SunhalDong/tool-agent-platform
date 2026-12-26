package com.unionbigdata.teaching.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;

/**
 * agent 智能体表（对话模块所需的字段映射，后续 Agent 模块可继续补充字段）。
 */
@Data
@TableName("agent")
public class AgentEntity {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private Long userId;

    private String name;

    private String description;

    private String avatar;

    private String systemPrompt;

    private String modelProvider;

    private String modelName;

    private BigDecimal temperature;

    private BigDecimal topP;

    private Integer maxTokens;

    private Integer historyRounds;

    private String outputFormat;

    private String openingMessage;

    /** JSON 数组字符串，如 ["问题1","问题2"] */
    private String suggestedQuestions;

    /** 深度思考：0关闭，1开启 */
    private Integer deepThinking;

    /** 状态：0草稿，1已发布，2已下线 */
    private Integer status;

}
