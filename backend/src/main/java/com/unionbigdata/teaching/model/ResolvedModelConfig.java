package com.unionbigdata.teaching.model;

/**
 * 按 Agent 上保存的厂商/模型解析出的运行时调用配置，供后续对话模块发起模型请求。
 *
 * @param providerCode       厂商代码（agent.model_provider）
 * @param providerName       厂商展示名
 * @param modelId            实际传给模型 API 的 model 值
 * @param modelName          页面展示名
 * @param baseUrl            模型 API 根地址
 * @param chatCompletionsUrl Chat Completions 接口完整地址
 * @param apiKey             API Key，仅用于服务端调用，禁止返回前端或写入日志
 * @param supportsThinking   是否支持 DeepSeek 风格 thinking 参数
 * @param frequencyPenalty   可选的 frequency_penalty 参数
 */
public record ResolvedModelConfig(
        String providerCode,
        String providerName,
        String modelId,
        String modelName,
        String baseUrl,
        String chatCompletionsUrl,
        String apiKey,
        boolean supportsThinking,
        Double frequencyPenalty) {

    @Override
    public String toString() {
        return "ResolvedModelConfig{providerCode='" + providerCode + "', modelId='" + modelId
                + "', chatCompletionsUrl='" + chatCompletionsUrl + "', apiKey='***'}";
    }
}
