package com.unionbigdata.teaching.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.ArrayList;
import java.util.List;

@Data
@Schema(description = "模型厂商配置及可选模型")
public class ModelProviderVO {
    @Schema(description = "厂商代码，保存到 agent.model_provider")
    private String code;

    @Schema(description = "厂商展示名称")
    private String name;

    @Schema(description = "该厂商的默认模型 ID")
    private String defaultModel;

    @Schema(description = "模型 API 根地址")
    private String apiBaseUrl;

    @Schema(description = "读取 API Key 的环境变量名（不回传密钥）")
    private String apiKeyEnv;

    @Schema(description = "服务端是否已配置 API Key")
    private boolean apiKeyConfigured;

    @Schema(description = "可选模型")
    private List<ModelOptionVO> models = new ArrayList<>();
}
