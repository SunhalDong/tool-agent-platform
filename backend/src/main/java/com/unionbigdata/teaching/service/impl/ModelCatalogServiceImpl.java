package com.unionbigdata.teaching.service.impl;

import com.unionbigdata.teaching.common.BusinessException;
import com.unionbigdata.teaching.common.ErrorCode;
import com.unionbigdata.teaching.config.ModelCatalogProperties;
import com.unionbigdata.teaching.config.ModelCatalogProperties.ModelConfig;
import com.unionbigdata.teaching.config.ModelCatalogProperties.ProviderConfig;
import com.unionbigdata.teaching.model.ResolvedModelConfig;
import com.unionbigdata.teaching.service.IModelCatalogService;
import com.unionbigdata.teaching.vo.ModelOptionVO;
import com.unionbigdata.teaching.vo.ModelProviderVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.List;

/**
 * 由 application.yml 的 model-catalog 驱动的模型厂商/模型目录。
 *
 * <p>新增厂商或模型只需追加配置。当前演示配置只包含 DeepSeek 厂商及其 v4.1 flash 模型。
 * 对话调用通过 resolveForCall 统一解析运行时 baseUrl、API Key 与模型能力。</p>
 */
@Service
@RequiredArgsConstructor
public class ModelCatalogServiceImpl implements IModelCatalogService {

    private final ModelCatalogProperties properties;

    @Override
    public List<ModelProviderVO> listProviders() {
        List<ModelProviderVO> result = new ArrayList<>();
        if (properties.getProviders() == null) {
            return result;
        }
        for (ProviderConfig provider : properties.getProviders()) {
            result.add(toProviderVO(provider));
        }
        return result;
    }

    @Override
    public boolean isKnownProvider(String providerCode) {
        if (!StringUtils.hasText(providerCode)) {
            return false;
        }
        return findProvider(providerCode.trim()) != null;
    }

    @Override
    public String defaultProvider() {
        String configured = trimToNull(properties.getDefaultProvider());
        if (configured != null) {
            if (findProvider(configured) == null) {
                throw configError("model-catalog.default-provider 配置了不存在的厂商：" + configured);
            }
            return configured;
        }
        List<ProviderConfig> providers = properties.getProviders();
        if (providers == null || providers.isEmpty() || !StringUtils.hasText(providers.get(0).getCode())) {
            throw configError("model-catalog 未配置任何模型厂商");
        }
        return providers.get(0).getCode().trim();
    }

    @Override
    public String defaultModelId() {
        return defaultModelId(defaultProvider());
    }

    @Override
    public String defaultModelId(String providerCode) {
        return defaultModelFor(requireProvider(providerCode)).getId();
    }

    @Override
    public void validateSelection(String providerCode, String modelId) {
        requireModel(providerCode, modelId);
    }

    @Override
    public ResolvedModelConfig resolveForCall(String providerCode, String modelId) {
        ProviderConfig provider = requireProvider(providerCode);
        ModelConfig model = requireModel(providerCode, modelId);
        String key = resolveApiKey(provider);
        if (!StringUtils.hasText(key)) {
            String env = firstApiKeyEnv(provider);
            throw new BusinessException(ErrorCode.MODEL_NOT_CONFIGURED,
                    "未配置 " + displayProviderName(provider) + " API Key，请设置环境变量 "
                            + (env == null ? "" : env) + " 后重启后端");
        }
        String base = trimToNull(provider.getApiBaseUrl());
        if (base == null) {
            throw configError("模型厂商未配置 api-base-url：" + provider.getCode());
        }
        base = base.replaceAll("/+$", "");
        String endpoint = base.endsWith("/chat/completions")
                ? base
                : base + "/chat/completions";
        return new ResolvedModelConfig(
                provider.getCode().trim(),
                displayProviderName(provider),
                model.getId().trim(),
                displayModelName(model),
                base,
                endpoint,
                key,
                model.isSupportsThinking(),
                model.getFrequencyPenalty());
    }

    private ModelProviderVO toProviderVO(ProviderConfig provider) {
        ModelProviderVO vo = new ModelProviderVO();
        vo.setCode(provider.getCode() == null ? null : provider.getCode().trim());
        vo.setName(displayProviderName(provider));
        vo.setDefaultModel(defaultModelFor(provider).getId().trim());
        vo.setApiBaseUrl(StringUtils.hasText(provider.getApiBaseUrl())
                ? provider.getApiBaseUrl().trim().replaceAll("/+$", "")
                : null);
        vo.setApiKeyEnv(firstApiKeyEnv(provider));
        vo.setApiKeyConfigured(resolveApiKey(provider) != null);
        List<ModelOptionVO> models = new ArrayList<>();
        for (ModelConfig model : provider.getModels()) {
            if (model == null || !StringUtils.hasText(model.getId())) {
                continue;
            }
            models.add(new ModelOptionVO(model.getId().trim(), displayModelName(model)));
        }
        vo.setModels(models);
        return vo;
    }

    private ProviderConfig findProvider(String providerCode) {
        if (properties.getProviders() == null) {
            return null;
        }
        for (ProviderConfig provider : properties.getProviders()) {
            if (provider != null && provider.getCode() != null
                    && provider.getCode().trim().equalsIgnoreCase(providerCode == null ? "" : providerCode.trim())) {
                return provider;
            }
        }
        return null;
    }

    private ProviderConfig requireProvider(String providerCode) {
        if (!StringUtils.hasText(providerCode)) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "未选择模型厂商");
        }
        ProviderConfig provider = findProvider(providerCode);
        if (provider == null) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "不支持的模型厂商：" + providerCode);
        }
        if (provider.getModels() == null || provider.getModels().isEmpty()) {
            throw configError("模型厂商未配置任何模型：" + provider.getCode());
        }
        return provider;
    }

    private ModelConfig defaultModelFor(ProviderConfig provider) {
        String configured = trimToNull(provider.getDefaultModel());
        if (configured != null) {
            ModelConfig configuredModel = findModel(provider, configured);
            if (configuredModel == null) {
                throw configError("模型厂商的 default-model 不存在：" + configured);
            }
            return configuredModel;
        }
        for (ModelConfig model : provider.getModels()) {
            if (model != null && StringUtils.hasText(model.getId())) {
                return model;
            }
        }
        throw configError("模型厂商未配置任何模型：" + provider.getCode());
    }

    private ModelConfig requireModel(String providerCode, String modelId) {
        ProviderConfig provider = requireProvider(providerCode);
        if (!StringUtils.hasText(modelId)) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "未选择模型");
        }
        ModelConfig model = findModel(provider, modelId);
        if (model == null) {
            String supported = provider.getModels().stream()
                    .filter(item -> item != null && StringUtils.hasText(item.getName()))
                    .map(item -> item.getName().trim())
                    .toList()
                    .toString();
            throw new BusinessException(ErrorCode.BAD_REQUEST,
                    displayProviderName(provider) + " 当前不支持该模型，可选模型：" + supported);
        }
        return model;
    }

    private ModelConfig findModel(ProviderConfig provider, String modelId) {
        if (provider.getModels() == null || !StringUtils.hasText(modelId)) {
            return null;
        }
        for (ModelConfig model : provider.getModels()) {
            if (model != null && model.getId() != null && model.getId().trim().equals(modelId.trim())) {
                return model;
            }
        }
        return null;
    }

    private String resolveApiKey(ProviderConfig provider) {
        if (provider.getApiKeyEnvs() == null) {
            return null;
        }
        for (String envName : provider.getApiKeyEnvs()) {
            if (!StringUtils.hasText(envName)) {
                continue;
            }
            String value = System.getenv(envName.trim());
            if (StringUtils.hasText(value)) {
                return value.trim();
            }
        }
        return null;
    }

    private String firstApiKeyEnv(ProviderConfig provider) {
        if (provider.getApiKeyEnvs() == null) {
            return null;
        }
        for (String envName : provider.getApiKeyEnvs()) {
            if (StringUtils.hasText(envName)) {
                return envName.trim();
            }
        }
        return null;
    }

    private String displayProviderName(ProviderConfig provider) {
        return StringUtils.hasText(provider.getName()) ? provider.getName().trim() : provider.getCode();
    }

    private String displayModelName(ModelConfig model) {
        return StringUtils.hasText(model.getName()) ? model.getName().trim() : model.getId().trim();
    }

    private BusinessException configError(String message) {
        return new BusinessException(ErrorCode.INTERNAL_ERROR, "模型目录配置错误：" + message);
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
