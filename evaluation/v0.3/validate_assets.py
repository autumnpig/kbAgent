"""Validate v0.3 evaluation assets using only the Python standard library."""

from __future__ import annotations

import hashlib
import json
import sys
from collections import Counter
from pathlib import Path
from zipfile import ZipFile


ROOT = Path(__file__).resolve().parent


def sha256(path: Path) -> str:
    digest = hashlib.sha256()
    with path.open("rb") as stream:
        for block in iter(lambda: stream.read(1024 * 1024), b""):
            digest.update(block)
    return digest.hexdigest()


def docx_text(path: Path) -> str:
    with ZipFile(path) as archive:
        xml = archive.read("word/document.xml").decode("utf-8")
    return xml


def require(condition: bool, message: str, errors: list[str]) -> None:
    if not condition:
        errors.append(message)


def main() -> int:
    errors: list[str] = []
    corpus = json.loads((ROOT / "corpus/corpus.json").read_text(encoding="utf-8"))
    evaluation = json.loads((ROOT / "questions.json").read_text(encoding="utf-8"))
    manifest = json.loads((ROOT / "manifest.json").read_text(encoding="utf-8"))
    documents = {item["id"]: item for item in corpus["documents"]}
    questions = evaluation["questions"]

    require(len(questions) >= 30, "questions must contain at least 30 cases", errors)
    counts = Counter(question["id"] for question in questions)
    require(all(count == 1 for count in counts.values()), "question IDs must be unique", errors)
    require(evaluation["corpusVersion"] == corpus["corpusVersion"], "corpus versions differ", errors)
    require(manifest["corpusVersion"] == corpus["corpusVersion"], "manifest corpus version differs", errors)
    require(sum(not q["answerable"] for q in questions) >= 3, "at least 3 refusal cases required", errors)

    docx_xml: dict[str, str] = {}
    for item in manifest["files"]:
        path = ROOT / item["path"]
        require(path.is_file(), f"missing manifest file: {item['path']}", errors)
        if path.is_file():
            require(sha256(path) == item["sha256"], f"SHA-256 mismatch: {item['path']}", errors)

    for document_id, document in documents.items():
        path = ROOT / "corpus/documents" / document["fileName"]
        if path.is_file():
            docx_xml[document_id] = docx_text(path)

    for question in questions:
        require(bool(question["expectedFacts"]), f"{question['id']}: expectedFacts empty", errors)
        if question["answerable"]:
            require(bool(question["goldSources"]), f"{question['id']}: answerable but no gold source", errors)
        else:
            require(not question["goldSources"], f"{question['id']}: refusal case has gold source", errors)
        for source in question["goldSources"]:
            require(source["documentId"] in documents, f"{question['id']}: unknown documentId", errors)
            require(source["fileName"] == documents.get(source["documentId"], {}).get("fileName"), f"{question['id']}: fileName mismatch", errors)
            require(source["stableQuote"] in docx_xml.get(source["documentId"], ""), f"{question['id']}: stableQuote not found", errors)

    if errors:
        print("v0.3 evaluation asset validation FAILED", file=sys.stderr)
        for error in errors:
            print(f"- {error}", file=sys.stderr)
        return 1
    print(f"v0.3 evaluation assets OK: {len(documents)} documents, {len(questions)} questions")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
