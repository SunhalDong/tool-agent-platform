package com.unionbigdata.teaching.enums;

/**
 * entity_tag.entity_type：实体类型。
 */
public enum EntityType {

    AGENT("AGENT"),
    MCP_SERVER("MCP_SERVER"),
    SKILL("SKILL");

    private final String code;

    EntityType(String code) {
        this.code = code;
    }

    public String code() {
        return code;
    }
}
