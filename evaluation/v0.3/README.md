# v0.3 RAG 评测资产

本目录提供可公开提交、可重复生成的合成地质灾害 Demo 语料和 30 题评测集。所有地点、阈值、编号和流程均为人工虚构，只用于软件检索与拒答测试，不得作为现实防灾依据。

## 目录

- `corpus/corpus.json`：DOCX 的权威结构化内容源；
- `corpus/documents/*.docx`：可通过 v0.2 上传接口直接入库的两个文件；
- `questions.json`：30 题 gold set；
- `schema/evaluation-set.schema.json`：题库 JSON Schema；
- `manifest.json`：语料、模型和切块参数，以及文件 SHA-256；
- `generate_corpus.py`：从 JSON 重新生成 DOCX；
- `validate_assets.py`：校验题数、ID、版本、哈希和稳定原文定位。

## 运行

在仓库根目录执行：

```bash
python evaluation/v0.3/validate_assets.py
```

后端和 WSL Docker 基础设施启动后，可执行完整 API 评测：

```bash
python evaluation/v0.3/run_evaluation.py --base-url http://127.0.0.1:58081 \
  --embedding-provider openai-compatible --embedding-model <model> \
  --chat-provider openai-compatible --chat-model <model> --minimum-score <value>
```

报告默认写入 `evaluation/v0.3/results/latest.json`（该运行产物不提交）。Runner 会保存每题 query、引用 Top 5 与 score，以 gold stableQuote 在引用原文中的真实定位计算 Recall@5/MRR，并记录模型、阈值和切块参数。

若有意修改 `corpus.json`，先安装 `python-docx`，再重新生成文件：

```bash
python evaluation/v0.3/generate_corpus.py
```

重新生成后必须更新 `manifest.json` 中的 SHA-256，并再次运行校验。无意修改语料时不要重新生成 DOCX，以免 ZIP 元数据造成哈希变化。

## Runner 契约

后端 runner 应逐题记录 query、Top 5 chunk、score、gold 命中、answer、citations 和耗时。`stableQuote` 必须是目标 chunk 可回查的连续原文；`pageNumber` 为 `null` 时不得编造页码。发布门禁为：

- 全部 27 道可回答题的 gold material 进入 Top 5；
- 3 道不可回答题全部明确拒答且 `citations=[]`；
- 所有引用均能按文档和连续原文定位；
- 同时记录 MRR、P50/P95、模型、语料版本和切块参数。

评测运行必须使用真实语义 Embedding。默认的本地 hash Embedding 只用于工程联通，不作为 RAG 质量验收依据。
