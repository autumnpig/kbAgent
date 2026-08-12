#!/usr/bin/env python3
"""Run the public v0.3 RAG evaluation through the HTTP API."""

from __future__ import annotations

import argparse
import json
import statistics
import time
import hashlib
import urllib.error
import urllib.request
from datetime import datetime, timezone
from pathlib import Path


ROOT = Path(__file__).resolve().parent


def request(base_url: str, method: str, path: str, payload=None, file_path: Path | None = None):
    headers = {"Accept": "application/json"}
    body = None
    if file_path is not None:
        boundary = f"----kbAgent{time.time_ns()}"
        content = file_path.read_bytes()
        body = (f"--{boundary}\r\nContent-Disposition: form-data; name=\"file\"; "
                f"filename=\"{file_path.name}\"\r\n"
                "Content-Type: application/vnd.openxmlformats-officedocument.wordprocessingml.document\r\n\r\n"
                ).encode() + content + f"\r\n--{boundary}--\r\n".encode()
        headers["Content-Type"] = f"multipart/form-data; boundary={boundary}"
    elif payload is not None:
        body = json.dumps(payload, ensure_ascii=False).encode("utf-8")
        headers["Content-Type"] = "application/json; charset=utf-8"
    call = urllib.request.Request(base_url.rstrip("/") + path, data=body, headers=headers, method=method)
    try:
        with urllib.request.urlopen(call, timeout=180) as response:
            envelope = json.loads(response.read().decode("utf-8"))
    except urllib.error.HTTPError as exc:
        detail = exc.read().decode("utf-8", errors="replace")
        raise RuntimeError(f"{method} {path} failed with HTTP {exc.code}: {detail}") from exc
    if envelope.get("code") != 0:
        raise RuntimeError(f"{method} {path} failed: {envelope}")
    return envelope.get("data")


def percentile(values: list[float], fraction: float) -> float:
    ordered = sorted(values)
    if not ordered:
        return 0.0
    index = min(len(ordered) - 1, max(0, round((len(ordered) - 1) * fraction)))
    return ordered[index]


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--base-url", default="http://127.0.0.1:58081")
    parser.add_argument("--output", type=Path, default=ROOT / "results" / "latest.json")
    parser.add_argument("--poll-timeout", type=int, default=180)
    parser.add_argument("--embedding-provider", default="unknown")
    parser.add_argument("--embedding-model", default="unknown")
    parser.add_argument("--chat-provider", default="unknown")
    parser.add_argument("--chat-model", default="unknown")
    parser.add_argument("--minimum-score", default="unknown")
    parser.add_argument("--retrieval-mode", choices=("dense-only", "hybrid-milvus-bm25"), default="dense-only")
    parser.add_argument("--semantic-embedding", action="store_true")
    args = parser.parse_args()

    evaluation = json.loads((ROOT / "questions.json").read_text(encoding="utf-8"))
    manifest = json.loads((ROOT / "manifest.json").read_text(encoding="utf-8"))
    name = f"v0.3-evaluation-{int(time.time())}"
    kb = request(args.base_url, "POST", "/api/v1/knowledge-bases", {"name": name, "description": "public evaluation"})
    kb_id = kb["id"]
    document_ids: dict[str, str] = {}
    for item in manifest["files"]:
        path = ROOT / item["path"]
        uploaded = request(args.base_url, "POST", f"/api/v1/knowledge-bases/{kb_id}/documents", file_path=path)
        document_ids[item["documentId"]] = uploaded["id"]

    deadline = time.monotonic() + args.poll_timeout
    while True:
        documents = request(args.base_url, "GET", f"/api/v1/knowledge-bases/{kb_id}/documents")
        failed = [item for item in documents if item["status"] == "FAILED"]
        if failed:
            raise RuntimeError(f"Document ingestion failed: {failed}")
        if documents and all(item["status"] == "COMPLETED" for item in documents):
            break
        if time.monotonic() >= deadline:
            raise TimeoutError("Timed out waiting for document ingestion")
        time.sleep(1)

    session = request(args.base_url, "POST", f"/api/v1/knowledge-bases/{kb_id}/sessions", {})
    results = []
    latencies = []
    for question in evaluation["questions"]:
        started = time.perf_counter()
        answer = request(args.base_url, "POST", f"/api/v1/sessions/{session['id']}/questions", {
            "question": question["question"], "clientRequestId": f"eval-{question['id']}"
        })
        latency_ms = round((time.perf_counter() - started) * 1000, 2)
        latencies.append(latency_ms)
        citations = answer["assistantMessage"].get("citations") or []
        expected_sources = [
            (document_ids[source["documentId"]], source["stableQuote"])
            for source in question["goldSources"]
        ]
        retrieval_top5 = citations[:manifest["releaseEvaluation"]["topK"]]
        matching_ranks = [
            rank for rank, citation in enumerate(retrieval_top5, 1)
            if any(citation.get("documentId") == document_id
                   and stable_quote in (citation.get("quote") or "")
                   for document_id, stable_quote in expected_sources)
        ]
        hit = bool(matching_ranks)
        quotes_locatable = all(
            citation.get("documentId") in document_ids.values()
            and bool(citation.get("chunkId"))
            and bool(citation.get("quote"))
            and isinstance(citation.get("score"), (int, float))
            for citation in citations
        )
        results.append({
            "id": question["id"], "answerable": question["answerable"], "tags": question.get("tags", []),
            "query": question["question"], "refused": answer["refused"], "goldHitAt5": hit,
            "firstRelevantRank": min(matching_ranks) if matching_ranks else None,
            "citationsLocatable": quotes_locatable, "latencyMs": latency_ms,
            "answer": answer["assistantMessage"]["content"], "citations": citations,
            "retrievalTop5": retrieval_top5,
        })

    answerable = [item for item in results if item["answerable"]]
    unanswerable = [item for item in results if not item["answerable"]]
    summary = {
        "recallAt5": sum(item["goldHitAt5"] for item in answerable) / len(answerable),
        "mrr": sum((1 / item["firstRelevantRank"]) if item["firstRelevantRank"] else 0 for item in answerable)
               / len(answerable),
        "refusalAccuracy": sum(item["refused"] and not item["citations"] for item in unanswerable) / len(unanswerable),
        "citationLocatability": sum(item["citationsLocatable"] for item in results) / len(results),
        "p50LatencyMs": round(statistics.median(latencies), 2),
        "p95LatencyMs": round(percentile(latencies, 0.95), 2),
    }
    report = {
        "generatedAt": datetime.now(timezone.utc).isoformat(),
        "baseUrl": args.base_url, "knowledgeBaseId": kb_id,
        "reportSchemaVersion": "2", "corpusVersion": manifest["corpusVersion"],
        "evaluationSetVersion": evaluation["evaluationSetVersion"],
        "corpusFilesSha256": {item["documentId"]: hashlib.sha256((ROOT / item["path"]).read_bytes()).hexdigest() for item in manifest["files"]},
        "summary": summary, "results": results,
        "configuration": {
            "embeddingProvider": args.embedding_provider, "embeddingModel": args.embedding_model,
            "chatProvider": args.chat_provider, "chatModel": args.chat_model,
            "topK": manifest["releaseEvaluation"]["topK"], "minimumScore": args.minimum_score,
            "chunkTokens": manifest["ingestion"]["chunkTokens"],
            "chunkOverlapTokens": manifest["ingestion"]["chunkOverlapTokens"],
            "retrievalMode": args.retrieval_mode, "semanticEmbedding": args.semantic_embedding,
        },
    }
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(report, ensure_ascii=False, indent=2), encoding="utf-8")
    print(json.dumps(summary, ensure_ascii=False))
    print(f"Report: {args.output}")


if __name__ == "__main__":
    main()
