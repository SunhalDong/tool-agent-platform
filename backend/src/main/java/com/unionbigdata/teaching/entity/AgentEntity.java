package com.unionbigdata.teaching.entity;

import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.experimental.Accessors;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@Accessors(chain = true)
@TableName("agent")
public class AgentEntity {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private Long userId;
    private String name;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String description;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String avatar;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String systemPrompt;
    private String modelProvider;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String modelName;
    private BigDecimal temperature;
    private BigDecimal topP;
    private Integer maxTokens;
    private Integer historyRounds;
    private String outputFormat;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String openingMessage;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String suggestedQuestions;
    private Integer deepThinking;
    private String agentType;
    private String editMode;
    private String publishedVersion;
    private LocalDateTime publishedAt;
    private Long updatedBy;
    private Integer status;
    private Integer isPublic;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
