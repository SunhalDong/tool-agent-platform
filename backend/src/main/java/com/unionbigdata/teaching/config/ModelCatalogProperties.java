package com.unionbigdata.teaching.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * 模型厂商/模型目录配置，对应 application.yml 中的 model-catalog。
 * 新增厂商或模型只需追加配置，不需要修改 Agent 与对话业务代码。
 */
@Data
@Component
@ConfigurationProperties(prefix = "model-catalog")
public class ModelCatalogProperties {

    /** 默认厂商 code；为空时使用 providers 的第一项。 */
    private String defaultProvider;

    private List<ProviderConfig> providers = new ArrayList<>();

    @Data
    public static class ProviderConfig {
        /** 厂商唯一标识，写入 agent.model_provider。 */
        private String code;
        /** 页面展示名称。 */
        private String name;
        /** 兼容 OpenAI Chat Completions 协议的 API 根地址。 */
        private String apiBaseUrl;
        /** API Key 环境变量，按顺序取第一个非空值。 */
        private List<String> apiKeyEnvs = new ArrayList<>();
        private String defaultModel;
        private List<ModelConfig> models = new ArrayList<>();
    }

    @Data
    public static class ModelConfig {
        /** 实际调用模型 API 时传给 model 字段的 ID。 */
        private String id;
        /** 页面展示名称。 */
        private String name;
        /** 是否支持 DeepSeek 风格的 thinking 参数。 */
        private boolean supportsThinking;
        /** 可选的 frequency_penalty 参数。 */
        private Double frequencyPenalty;
    }
}
