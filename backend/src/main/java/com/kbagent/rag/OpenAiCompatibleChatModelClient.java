package com.kbagent.rag;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.net.SocketTimeoutException;
import java.net.http.HttpClient;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.List;

@Component
@ConditionalOnProperty(name = "kbagent.chat.provider", havingValue = "openai")
public class OpenAiCompatibleChatModelClient implements ChatModelClient {

    private final RestClient restClient;
    private final String model;

    public OpenAiCompatibleChatModelClient(
            RestClient.Builder builder,
            @Value("${kbagent.chat.base-url}") String baseUrl,
            @Value("${kbagent.chat.api-key}") String apiKey,
            @Value("${kbagent.chat.model}") String model,
            @Value("${kbagent.chat.connect-timeout:10s}") Duration connectTimeout,
            @Value("${kbagent.chat.read-timeout:60s}") Duration readTimeout
    ) {
        if (apiKey == null || apiKey.isBlank()) {
            throw new IllegalStateException("CHAT_PROVIDER=openai 时必须配置 CHAT_API_KEY");
        }
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(connectTimeout).build());
        requestFactory.setReadTimeout(readTimeout);
        RestClient.Builder configured = builder.baseUrl(baseUrl);
        configured.requestFactory(requestFactory);
        configured.defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey);
        this.restClient = configured.build();
        this.model = model;
    }

    @Override
    public ChatModelResult generate(String systemPrompt, String userPrompt) {
        ChatCompletionResponse response;
        try {
            response = restClient.post()
                    .uri("/chat/completions")
                    .body(new ChatCompletionRequest(model, List.of(
                            new ChatCompletionMessage("system", systemPrompt),
                            new ChatCompletionMessage("user", userPrompt)
                    ), 0.1))
                    .retrieve()
                    .body(ChatCompletionResponse.class);
        } catch (RestClientResponseException exception) {
            HttpStatusCode status = exception.getStatusCode();
            ChatModelException.Reason reason = status.value() == 429
                    ? ChatModelException.Reason.RATE_LIMIT
                    : ChatModelException.Reason.UNAVAILABLE;
            throw new ChatModelException(reason, "聊天模型 HTTP " + status.value(), exception);
        } catch (RestClientException exception) {
            throw new ChatModelException(hasTimeoutCause(exception)
                    ? ChatModelException.Reason.TIMEOUT
                    : ChatModelException.Reason.UNAVAILABLE, "聊天模型调用失败", exception);
        }
        if (response == null || response.choices() == null || response.choices().isEmpty()
                || response.choices().getFirst().message() == null
                || response.choices().getFirst().message().content() == null
                || response.choices().getFirst().message().content().isBlank()) {
            throw new ChatModelException(ChatModelException.Reason.INVALID_RESPONSE, "聊天模型返回了无效响应");
        }
        return new ChatModelResult(response.choices().getFirst().message().content().strip());
    }

    @Override
    public String model() {
        return model;
    }

    private boolean hasTimeoutCause(Throwable throwable) {
        Throwable current = throwable;
        while (current != null) {
            if (current instanceof HttpTimeoutException || current instanceof SocketTimeoutException) return true;
            current = current.getCause();
        }
        return false;
    }

    record ChatCompletionRequest(String model, List<ChatCompletionMessage> messages, double temperature) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record ChatCompletionResponse(List<Choice> choices) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Choice(ChatCompletionMessage message) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record ChatCompletionMessage(String role, String content) {
    }
}
