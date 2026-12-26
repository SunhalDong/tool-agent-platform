package com.unionbigdata.teaching.common;

/**
 * Agent 模块统一的状态、类型常量，避免魔法数字和裸字符串散落各处。
 */
public final class AgentConstants {

    private AgentConstants() {
    }

    /** 发布状态，对应 agent.status。 */
    public static final class AgentStatus {
        public static final int DRAFT = 0;
        public static final int PUBLISHED = 1;
        public static final int OFFLINE = 2;

        private AgentStatus() {
        }
    }

    /** 0/1 标记（是否公开、是否启用、是否深度思考等）。 */
    public static final class Flag {
        public static final int OFF = 0;
        public static final int ON = 1;

        private Flag() {
        }
    }

    /** 工具类型，对应 tool.tool_type。 */
    public static final class ToolType {
        public static final String MCP = "MCP";
        public static final String BUILTIN = "BUILTIN";
        public static final String CUSTOM = "CUSTOM";

        private ToolType() {
        }
    }

    /** 标签关联的实体类型，对应 entity_tag.entity_type。 */
    public static final class EntityType {
        public static final String AGENT = "AGENT";

        private EntityType() {
        }
    }

    /** 输出格式，对应 agent.output_format。 */
    public static final class OutputFormat {
        public static final String TEXT = "text";
        public static final String MARKDOWN = "markdown";
        public static final String JSON = "json";

        private OutputFormat() {
        }
    }

    /** Agent 类型，对应 agent.agent_type。 */
    public static final class Type {
        public static final String CHAT = "CHAT";

        private Type() {
        }
    }

    /** 编辑模式，对应 agent.edit_mode。 */
    public static final class EditMode {
        public static final String SINGLE = "SINGLE";

        private EditMode() {
        }
    }
}
