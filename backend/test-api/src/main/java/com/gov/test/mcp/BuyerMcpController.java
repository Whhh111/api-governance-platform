package com.gov.test.mcp;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.gov.test.common.ApiResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.dao.DataAccessException;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.request.async.WebAsyncTask;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;

@RestController
@RequestMapping("/ec/mcp")
class BuyerMcpController {
    private static final int MAX_QUESTION_LENGTH = 500;
    private static final int MAX_ANSWER_LENGTH = 4000;

    private final BuyerMcpClient client;
    private final QwenShoppingAssistant assistant;
    private final AssistantHistory history;
    private final AssistantRateLimiter rateLimiter;

    BuyerMcpController(BuyerMcpClient client, QwenShoppingAssistant assistant,
                       AssistantHistory history, AssistantRateLimiter rateLimiter) {
        this.client = client;
        this.assistant = assistant;
        this.history = history;
        this.rateLimiter = rateLimiter;
    }

    @PostMapping("/assistant")
    WebAsyncTask<Object> ask(@RequestBody JsonNode body,
                                         @RequestAttribute("currentUserId") long userId,
                                         @RequestHeader(HttpHeaders.AUTHORIZATION) String authorization) {
        String question = body.path("question").asText("").strip();
        Callable<Object> task = () -> {
            if (question.isBlank() || question.length() > MAX_QUESTION_LENGTH) {
                return ApiResponse.fail("请输入 1 至 500 字的商城问题");
            }
            String id = body.path("requestId").asText(UUID.randomUUID().toString());
            if (!id.matches("[0-9a-f-]{32,36}")) {
                return ApiResponse.fail("对话请求编号无效");
            }
            var conversation = history.read(userId);
            for (var turn : conversation.turns()) {
                if (id.equals(turn.id())) {
                    return question.equals(turn.question()) ? ApiResponse.ok(Map.of("answer", turn.answer(), "sources", turn.sources()))
                            : ApiResponse.fail("对话请求编号已使用");
                }
            }
            long retryAfter = rateLimiter.acquire(userId);
            if (retryAfter > 0) {
                return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                        .header(HttpHeaders.RETRY_AFTER, Long.toString(retryAfter))
                        .body(ApiResponse.fail("提问过于频繁，请 " + retryAfter + " 秒后重试"));
            }
            var result = assistant.answer(question, history.context(conversation), authorization);
            String answer = result.answer();
            if (answer.length() > MAX_ANSWER_LENGTH) answer = answer.substring(0, MAX_ANSWER_LENGTH);
            history.append(userId, conversation, new AssistantHistory.Turn(id, question, answer, result.sources()));
            return ApiResponse.ok(Map.of("answer", answer, "sources", result.sources()));
        };
        var request = new WebAsyncTask<>(95_000L, task);
        request.onTimeout(() -> ApiResponse.fail("Qwen 查询超时，请缩小查询范围后重试"));
        return request;
    }

    @GetMapping("/assistant/history")
    Map<String, Object> history(@RequestAttribute("currentUserId") long userId) {
        return ApiResponse.ok(history.read(userId).turns());
    }

    @DeleteMapping("/assistant/history")
    Map<String, Object> resetHistory(@RequestAttribute("currentUserId") long userId) {
        history.reset(userId);
        return ApiResponse.ok("已开启新对话");
    }

    @GetMapping("/tools")
    Map<String, Object> tools() {
        JsonNode tools = client.list();
        return tools.isArray() ? ApiResponse.ok(tools) : ApiResponse.fail("MCP 服务返回了无效工具列表");
    }

    @PostMapping("/tools/{name}")
    Callable<Object> call(@PathVariable String name, @RequestBody(required = false) JsonNode arguments,
                          @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization) {
        // Release the servlet thread while the MCP server calls back to the ecommerce query endpoint.
        return () -> {
            JsonNode body = client.call(name, arguments == null ? JsonNodeFactory.instance.objectNode() : arguments,
                    authorization);
            return body.isObject() ? body : ApiResponse.fail("MCP 服务返回了无效查询结果");
        };
    }

    @ExceptionHandler({ResourceAccessException.class, RestClientResponseException.class})
    Map<String, Object> serviceUnavailable() {
        return ApiResponse.fail("MCP 查询暂不可用");
    }

    @ExceptionHandler({RestClientException.class, IllegalStateException.class})
    Map<String, Object> queryFailed(RuntimeException exception) {
        return ApiResponse.fail(exception.getMessage());
    }

    @ExceptionHandler(DataAccessException.class)
    Map<String, Object> historyUnavailable() {
        return ApiResponse.fail("对话记录暂不可用，请稍后重试");
    }
}
