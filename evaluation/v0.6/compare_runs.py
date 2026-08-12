#!/usr/bin/env python3
"""Compare a v0.6 hybrid run with the paired v0.3 semantic baseline."""

from __future__ import annotations

import argparse
import json
from pathlib import Path


def load(path: Path) -> dict:
    return json.loads(path.read_text(encoding="utf-8"))


def semantic(report: dict) -> bool:
    config = report.get("configuration", {})
    values = " ".join(str(config.get(key, "")) for key in
                      ("embeddingProvider", "embeddingModel", "chatProvider", "chatModel")).lower()
    return (report.get("reportSchemaVersion") == "2"
            and config.get("semanticEmbedding") is True
            and bool(config.get("embeddingModel"))
            and "unknown" not in values and "local" not in values)


def metric(report: dict, name: str) -> float:
    value = report.get("summary", {}).get(name)
    if not isinstance(value, (int, float)):
        raise ValueError(f"missing numeric summary.{name}")
    return float(value)


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--baseline", type=Path, required=True)
    parser.add_argument("--candidate", type=Path, required=True)
    args = parser.parse_args()
    baseline, candidate = load(args.baseline), load(args.candidate)
    baseline_results = baseline.get("results", [])
    candidate_results = candidate.get("results", [])
    baseline_ids = {item.get("id") for item in baseline_results}
    candidate_ids = {item.get("id") for item in candidate_results}
    expected_ids = {f"V03-Q{number:03d}" for number in range(1, 31)}
    paired_fields = ("corpusVersion", "evaluationSetVersion", "corpusFilesSha256")
    baseline_config, candidate_config = baseline.get("configuration", {}), candidate.get("configuration", {})
    checks = {
        "semanticBaseline": semantic(baseline),
        "semanticCandidate": semantic(candidate),
        "sameEvaluationInputs": all(baseline.get(key) == candidate.get(key) and baseline.get(key) is not None for key in paired_fields),
        "sameChunking": all(baseline_config.get(key) == candidate_config.get(key) for key in ("topK", "chunkTokens", "chunkOverlapTokens")),
        "expectedModes": baseline_config.get("retrievalMode") == "dense-only" and candidate_config.get("retrievalMode") == "hybrid-milvus-bm25",
        "completePairedQuestionSet": baseline_ids == expected_ids and candidate_ids == expected_ids,
        "expectedQuestionCounts": sum(bool(item.get("answerable")) for item in candidate_results) == 27 and sum(not bool(item.get("answerable")) for item in candidate_results) == 3,
        "recallNotLower": metric(candidate, "recallAt5") >= metric(baseline, "recallAt5"),
        "candidateRecallPerfect": metric(candidate, "recallAt5") == 1.0,
        "mrrRegressionWithin002": metric(candidate, "mrr") + 0.02 >= metric(baseline, "mrr"),
        "refusalPerfect": metric(candidate, "refusalAccuracy") == 1.0,
        "citationsPerfect": metric(candidate, "citationLocatability") == 1.0,
    }
    baseline_identifier = [item for item in baseline_results if item.get("id") == "V03-Q012" and "identifier" in item.get("tags", [])]
    candidate_identifier = [item for item in candidate_results if item.get("id") == "V03-Q012" and "identifier" in item.get("tags", [])]
    checks["identifierOneOfOne"] = (len(baseline_identifier) == len(candidate_identifier) == 1
                                      and bool(baseline_identifier[0].get("goldHitAt5"))
                                      and bool(candidate_identifier[0].get("goldHitAt5")))
    result = {"status": "PASS" if all(checks.values()) else "FAIL", "checks": checks}
    print(json.dumps(result, ensure_ascii=False, indent=2))
    return 0 if result["status"] == "PASS" else 1


if __name__ == "__main__":
    raise SystemExit(main())
