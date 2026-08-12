# v0.4 SSE 黑盒契约测试

该目录不包含语料或密钥。`sse_contract.py` 只使用 Python 标准库，可验证 kbAgent v0.4 的 SSE 解析、事件顺序、首 Token、主动断线、停止生成与历史恢复契约。

v0.4 当前是建立在 v0.3 上的堆叠开发版本，不是正式发布版本。只有 v0.3 独立验收、合并并发布后，v0.4 才能进入发布验收。

## 事件契约

流式接口：

```text
POST /api/v1/sessions/{sessionId}/questions/stream
Accept: text/event-stream
Content-Type: application/json
```

请求体沿用 v0.3：

```json
{"question":"橙色响应的采样周期是多少？","clientRequestId":"v04-sse-contract-001"}
```

允许事件如下：

| Event | 必需字段 | 约束 |
| --- | --- | --- |
| `start` | `assistantMessageId`, `requestId` | 每个流的首个事件 |
| `status` | `assistantMessageId`, `status` | `RETRIEVING` 后进入 `GENERATING`；首个 `delta` 前必须出现 `GENERATING` |
| `delta` | `assistantMessageId`, `delta` | UTF-8 增量可正确拼接；SSE `id` 连续递增 |
| `citations` | `assistantMessageId`, `citations` | 引用来自服务端真实召回，不从 Markdown 文本推导 |
| `done` | `assistantMessageId`, `status`, `metrics` | 正常完成终态；metrics 数值非负 |
| `cancelled` | `assistantMessageId`, `status` | 主动停止或断线取消终态 |
| `error` | `assistantMessageId`, 结构化错误 | 与其他终态互斥，且为唯一终态事件 |

所有带 `assistantMessageId` 的事件必须一致。响应必须为 `text/event-stream`，并建议设置 `Cache-Control: no-cache`。心跳注释行会被测试器安全忽略。

## 执行

先验证测试器本身，CI 可无后端执行：

```bash
python evaluation/v0.4/sse_contract.py self-test
```

启动基础设施、后端并准备一个已入库语料的会话后执行：

```bash
python evaluation/v0.4/sse_contract.py stream --session-id <SESSION_ID>
python evaluation/v0.4/sse_contract.py disconnect --session-id <SESSION_ID> --client-request-id v04-disconnect-001
python evaluation/v0.4/sse_contract.py cancel --session-id <SESSION_ID> --client-request-id v04-cancel-001
```

`stream` 验证 MIME、事件白名单、顺序、连续序号、首 Token 时间和唯一终态。`disconnect` 在首 Token 后断开，用于配合服务端日志/资源指标确认连接和模型调用被释放。`cancel` 在首 Token 后断开并调用停止接口，随后重新读取会话，要求对应消息恢复为 `CANCELLED`。

如果最终实现采用不同路径，可通过 `--stream-path`、`--cancel-path` 和 `--session-path` 覆盖，不需要修改脚本。

## 仍需后端或浏览器测试覆盖

黑盒脚本不能单独证明进程内部资源已经释放，也不能执行浏览器中的 Markdown XSS。发布门禁还必须包含：

- 断线或停止后 in-flight registry 最终为空，模型 publisher/call 被取消；
- 取消不重试，收到首 Token 后的临时故障不自动重放文本；
- 429/可重试 5xx 只在尚未输出 Token 时执行有限重试；
- 页面刷新恢复 COMPLETED、FAILED 或 CANCELLED 状态；
- Markdown 对脚本、事件属性和危险 URL 完成清理；
- 上下文裁剪保留 system、当前证据、当前问题和最近完整轮次，并且不超过 Token 预算；
- v0.3 的 30 题检索、引用和拒答门禁完整回归。
