# v0.6 混合检索评测

v0.6 必须复用 `evaluation/v0.3` 的同一语料、30 题、文件 SHA 与切块参数，对比已通过真实语义模型门禁的 v0.3 Dense-only 报告。当前合成集只有两份文档、27 道可答题、3 道拒答题，编号题仅 `V03-Q012`；它只作为固定回归，不能证明真实地灾资料上的泛化能力。

## 发布门禁

- Hybrid Recall@5 为 27/27，且不低于 Dense 基线；
- `V03-Q012` 编号命中率为 1/1，且不低于基线；
- 拒答为 3/3，引用可定位率 100%；
- MRR 相对基线下降不超过 0.02；
- 单独记录检索 P50/P95，不得用模型生成耗时替代；
- Sparse 失败时 Dense-only 仍为 27/27；
- Rerank 超时返回 RRF 结果且仍为 27/27；
- Dense 失败时 Sparse-only 不返回 5xx，目标至少 25/27 且编号题命中；
- 邻块扩展去重，最终上下文不得超过配置的 Token 预算。

若 v0.3 仍只有 local-hash 或确定性聊天模型结果，则 v0.6 不得发布。建议正式 Demo 冻结前另建至少 5–10 份真实脱敏资料、100 道盲测题，其中编号/条款题至少 20 道。

## 对比工具

```bash
python evaluation/v0.6/compare_runs.py \
  --baseline evaluation/v0.3/results/semantic.json \
  --candidate evaluation/v0.6/results/hybrid.json
```

候选报告沿用 v0.3 runner 的 `summary`。runner 仅将引用列表前 5 项作为 Recall@5，保存题目标签、题集版本、语料 SHA、检索模式和显式 `semanticEmbedding` 声明；对比工具会严格核对这些配对元数据，并拒绝 provider/model 为 `unknown` 或包含 `local` 的报告。

当前 HTTP API 尚未输出独立检索耗时与故障注入报告，因此 P50/P95 和三种降级场景仍是明确的发布待办；完整问答的 `latencyMs` 不得冒充检索延迟。本地 Reranker 是词项重叠加权，不等同于语义交叉编码 Reranker。完成可执行降级报告和真实语义配对运行前，不得合并、打 Tag 或发布 v0.6.0。
