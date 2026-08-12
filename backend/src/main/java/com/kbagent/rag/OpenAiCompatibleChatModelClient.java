package com.kbagent.rag;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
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
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.List;
import java.util.Map;

@Component
@ConditionalOnProperty(name = "kbagent.chat.provider", havingValue = "openai")
public class OpenAiCompatibleChatModelClient implements ChatModelClient {

    private final RestClient restClient;
    private final String model;
    private final String baseUrl;
    private final String apiKey;
    private final HttpClient httpClient;
    private final ObjectMapper objectMapper = new ObjectMapper();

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
        this.baseUrl = baseUrl.replaceFirst("/$", "");
        this.apiKey = apiKey;
        this.httpClient = HttpClient.newBuilder().connectTimeout(connectTimeout).build();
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

    @Override
    public ChatStreamResult stream(String systemPrompt, String userPrompt, java.util.function.Consumer<String> consumer) {
        int attempts = 0;
        while (true) {
            attempts++;
            try {
                String json = objectMapper.writeValueAsString(new StreamingRequest(model, List.of(
                        new ChatCompletionMessage("system", systemPrompt),
                        new ChatCompletionMessage("user", userPrompt)), 0.1, true, Map.of("include_usage", true)));
                HttpRequest request = HttpRequest.newBuilder(URI.create(baseUrl + "/chat/completions"))
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey)
                        .header(HttpHeaders.CONTENT_TYPE, "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(json)).build();
                HttpResponse<java.util.stream.Stream<String>> response = httpClient.send(request,
                        HttpResponse.BodyHandlers.ofLines());
                if (response.statusCode() >= 400) {
                    if (attempts < 2 && (response.statusCode() == 429 || response.statusCode() >= 500)) continue;
                    throw new ChatModelException(response.statusCode() == 429 ? ChatModelException.Reason.RATE_LIMIT
                            : ChatModelException.Reason.UNAVAILABLE, "聊天模型 HTTP " + response.statusCode());
                }
                StringBuilder content = new StringBuilder();
                int promptTokens = 0, completionTokens = 0;
                try (var lines = response.body()) {
                    var iterator = lines.iterator();
                    while (iterator.hasNext()) {
                        if (Thread.currentThread().isInterrupted()) throw new StreamCancelledException();
                        String line = iterator.next();
                        if (!line.startsWith("data:")) continue;
                        String payload = line.substring(5).strip();
                        if (payload.equals("[DONE]")) break;
                        JsonNode event = objectMapper.readTree(payload);
                        String delta = event.path("choices").path(0).path("delta").path("content").asText("");
                        if (!delta.isEmpty()) { consumer.accept(delta); content.append(delta); }
                        JsonNode usage = event.path("usage");
                        if (!usage.isMissingNode() && !usage.isNull()) {
                            promptTokens = usage.path("prompt_tokens").asInt(promptTokens);
                            completionTokens = usage.path("completion_tokens").asInt(completionTokens);
                        }
                    }
                }
                if (content.isEmpty()) throw new ChatModelException(ChatModelException.Reason.INVALID_RESPONSE, "聊天模型返回空流");
                ChatUsage estimated = ChatUsage.estimated(systemPrompt + userPrompt, content.toString(), attempts);
                return new ChatStreamResult(content.toString(), new ChatUsage(
                        promptTokens == 0 ? estimated.promptTokens() : promptTokens,
                        completionTokens == 0 ? estimated.completionTokens() : completionTokens, attempts));
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                throw new StreamCancelledException();
            } catch (StreamCancelledException | ChatModelException exception) {
                throw exception;
            } catch (Exception exception) {
                if (attempts < 2) continue;
                throw new ChatModelException(ChatModelException.Reason.UNAVAILABLE, "聊天模型流式调用失败", exception);
            }
        }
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

    record StreamingRequest(String model, List<ChatCompletionMessage> messages, double temperature,
                            boolean stream, java.util.Map<String, Boolean> stream_options) { }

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
