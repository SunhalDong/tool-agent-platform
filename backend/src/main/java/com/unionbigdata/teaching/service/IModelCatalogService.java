package com.unionbigdata.teaching.service;

import com.unionbigdata.teaching.model.ResolvedModelConfig;
import com.unionbigdata.teaching.vo.ModelProviderVO;

import java.util.List;

/**
 * 平台内置的模型厂商/模型目录。对话模块通过 resolveForCall 获取实际调用配置。
 */
public interface IModelCatalogService {

    List<ModelProviderVO> listProviders();

    boolean isKnownProvider(String providerCode);

    String defaultProvider();

    String defaultModelId();

    String defaultModelId(String providerCode);

    void validateSelection(String providerCode, String modelId);

    ResolvedModelConfig resolveForCall(String providerCode, String modelId);

}
