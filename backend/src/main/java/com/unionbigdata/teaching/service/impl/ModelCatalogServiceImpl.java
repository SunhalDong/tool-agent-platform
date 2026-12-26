package com.unionbigdata.teaching.service.impl;

import com.unionbigdata.teaching.common.BusinessException;
import com.unionbigdata.teaching.common.ErrorCodes;
import com.unionbigdata.teaching.model.ResolvedModelConfig;
import com.unionbigdata.teaching.service.IModelCatalogService;
import com.unionbigdata.teaching.vo.ModelOptionVO;
import com.unionbigdata.teaching.vo.ModelProviderVO;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.List;

/**
 * 当前阶段只内置一个厂商：DeepSeek，模型为 V4.1 Flash。
 *
 * <p>DeepSeek 当前官方 API 模型 ID 为 deepseek-flash（对应 V4.1 Flash），
 * 参考：https://api-docs.deepseek.com/news/news260910/ 。
 * 后续接入真实对话时，通过 resolveForCall(provider, model) 取 baseUrl、API Key 与完整 Chat Completions 地址。</p>
 */
@Service
public class ModelCatalogServiceImpl implements IModelCatalogService {

    private static final String DEEPSEEK_CODE = "deepseek";
    private static final String DEEPSEEK_NAME = "DeepSeek";
    private static final String DEEPSEEK_MODEL_ID = "deepseek-flash";
    private static final String DEEPSEEK_MODEL_NAME = "v4.1 flash";
    private static final String DEEPSEEK_DEFAULT_BASE_URL = "https://api.deepseek.com";
    private static final String DEEPSEEK_API_KEY_ENV = "DEEPSEEK_API_KEY";
    private static final String DEEPSEEK_BASE_URL_ENV = "DEEPSEEK_BASE_URL";

    @Override
    public List<ModelProviderVO> listProviders() {
        ModelOptionVO flash = new ModelOptionVO(DEEPSEEK_MODEL_ID, DEEPSEEK_MODEL_NAME);
        ModelProviderVO provider = new ModelProviderVO();
        provider.setCode(DEEPSEEK_CODE);
        provider.setName(DEEPSEEK_NAME);
        provider.setDefaultModel(DEEPSEEK_MODEL_ID);
        provider.setApiBaseUrl(baseUrl());
        provider.setApiKeyEnv(DEEPSEEK_API_KEY_ENV);
        provider.setApiKeyConfigured(StringUtils.hasText(apiKey()));
        provider.setModels(List.of(flash));
        List<ModelProviderVO> providers = new ArrayList<>();
        providers.add(provider);
        return providers;
    }

    @Override
    public String defaultProvider() {
        return DEEPSEEK_CODE;
    }

    @Override
    public String defaultModelId() {
        return DEEPSEEK_MODEL_ID;
    }

    @Override
    public String defaultModelId(String providerCode) {
        if (!DEEPSEEK_CODE.equals(providerCode)) {
            throw new BusinessException(ErrorCodes.BAD_REQUEST, "不支持的模型厂商：" + providerCode);
        }
        return DEEPSEEK_MODEL_ID;
    }

    @Override
    public void validateSelection(String providerCode, String modelId) {
        if (!DEEPSEEK_CODE.equals(providerCode)) {
            throw new BusinessException(ErrorCodes.BAD_REQUEST, "不支持的模型厂商：" + providerCode);
        }
        if (!DEEPSEEK_MODEL_ID.equals(modelId)) {
            throw new BusinessException(ErrorCodes.BAD_REQUEST,
                    "DeepSeek 当前仅支持模型：" + DEEPSEEK_MODEL_NAME);
        }
    }

    @Override
    public ResolvedModelConfig resolveForCall(String providerCode, String modelId) {
        validateSelection(providerCode, modelId);
        String key = apiKey();
        if (!StringUtils.hasText(key)) {
            throw new BusinessException(ErrorCodes.MODEL_NOT_CONFIGURED,
                    "未配置 DeepSeek API Key，请设置环境变量 DEEPSEEK_API_KEY 后重启后端");
        }
        String base = baseUrl();
        String endpoint = base.endsWith("/chat/completions")
                ? base
                : base.replaceAll("/+$", "") + "/chat/completions";
        return new ResolvedModelConfig(
                DEEPSEEK_CODE,
                DEEPSEEK_NAME,
                DEEPSEEK_MODEL_ID,
                DEEPSEEK_MODEL_NAME,
                base,
                endpoint,
                key);
    }

    private String baseUrl() {
        String value = firstNonBlank(
                System.getenv(DEEPSEEK_BASE_URL_ENV),
                System.getenv("MODEL_BASE_URL"),
                DEEPSEEK_DEFAULT_BASE_URL);
        return value.replaceAll("/+$", "");
    }

    private String apiKey() {
        return firstNonBlank(
                System.getenv(DEEPSEEK_API_KEY_ENV),
                System.getenv("MODEL_API_KEY"));
    }

    private String firstNonBlank(String... values) {
        for (String value : values) {
            if (StringUtils.hasText(value)) {
                return value.trim();
            }
        }
        return null;
    }
}
