# docs-rag-assistant

[![CI](https://github.com/jaymac22/docs-rag-assistant/actions/workflows/ci.yml/badge.svg)](https://github.com/jaymac22/docs-rag-assistant/actions/workflows/ci.yml)
![Java 21](https://img.shields.io/badge/Java-21-orange)
![Spring Boot 3.4](https://img.shields.io/badge/Spring%20Boot-3.4-6db33f)
![LangChain4j](https://img.shields.io/badge/LangChain4j-1.0-7a5cff)
![pgvector](https://img.shields.io/badge/pgvector-HNSW-336791)

A **retrieval-augmented generation (RAG)** service in Java. Upload PDFs, Markdown or text and ask
questions about them. Every answer cites the exact passages it used, and the service declines to
answer when the documents don't contain the answer.

It's built like an enterprise GenAI platform rather than a demo notebook:
- the model provider can be swapped by config
- PII is masked before it leaves the service
- retrieval quality is measured in CI

![Chat UI showing an answer that cites two sources with similarity scores (sample response)](docs/screenshot.png)

## Highlights

| | |
|---|---|
| **Hybrid retrieval** | pgvector HNSW cosine search **and** Postgres full-text search, merged with **Reciprocal Rank Fusion**. Embeddings handle paraphrases ("totaled" ≈ "total loss"), and keywords catch exact terms such as codes, names and amounts. |
| **Grounded answers with citations** | Sources are numbered in the prompt, the model must cite `[n]`, and the response returns only the sources it actually cited. Uncited answers are flagged `grounded: false`. |
| **Retrieval guardrail** | If the best match falls below a similarity threshold, the service answers "I couldn't find that in the documents" **without calling the LLM**. That means no hallucinated answer and no wasted tokens. |
| **Pluggable models** | `rag.llm.provider = ollama \| openai \| extractive`. The pipeline depends on a one-method `LlmClient` interface, so adding Azure OpenAI or Bedrock is a single adapter class. |
| **Local, free embeddings** | all-MiniLM-L6-v2 runs in-process via ONNX. Document text is never sent to a third party just to be indexed. |
| **PII redaction** | Emails, phone numbers, SSNs and card numbers are masked before chunks are embedded or sent to a model. |
| **Prompt-injection hygiene** | Retrieved text is fenced as data, and the system prompt tells the model to ignore instructions inside sources. |
| **Retrieval eval in CI** | A golden question set measures doc hit@3, passage recall@5 and MRR on every build. The build **fails if quality regresses**. |

## Architecture

```mermaid
flowchart LR
    subgraph Ingest
        U[Upload .pdf/.md/.txt] --> X[Extract text<br/>PDFBox] --> R[Redact PII] --> S[Recursive split<br/>600 chars / 100 overlap] --> E[Embed<br/>MiniLM ONNX, in-process]
    end
    E --> PG[(PostgreSQL + pgvector<br/>HNSW + GIN tsvector)]
    subgraph Ask
        Q[Question] --> QE[Embed] --> V[Vector top-N]
        Q --> K[Full-text top-N]
        V --> F[RRF fusion → top-k]
        K --> F
        F --> G{best similarity<br/>≥ threshold?}
        G -- no --> NF[Not in documents<br/>LLM not called]
        G -- yes --> P[Grounded prompt<br/>numbered sources] --> L[LlmClient<br/>Ollama / OpenAI / extractive] --> C[Parse citations]
    end
    PG --> V
    PG --> K
```

## Run it

```bash
docker compose up --build -d
docker compose exec ollama ollama pull llama3.2     # first time only (~2 GB)
open http://localhost:8090                          # chat UI, preloaded with sample documents
```

To skip running a local model, use `RAG_LLM_PROVIDER=extractive docker compose up` (it returns the cited passages)
or `RAG_LLM_PROVIDER=openai OPENAI_API_KEY=sk-... docker compose up`.

The bundled sample corpus is documentation for a **fictional** insurer: an auto policy handbook, a claims process guide and a roadside/glass FAQ.

```bash
curl -s localhost:8090/api/ask -H 'Content-Type: application/json' \
  -d '{"question":"When is a car considered a total loss?"}' | jq
```
```json
{
  "answer": "A vehicle is a total loss when repair costs exceed 75% of its actual cash value [1]. Harbor Mutual then pays the ACV minus your deductible [1].",
  "grounded": true,
  "citations": [
    { "number": 1, "title": "claims-process-guide", "chunkIndex": 3, "similarity": 0.612, "snippet": "A vehicle is declared a total loss when..." }
  ],
  "model": "ollama/llama3.2",
  "retrievalMs": 18,
  "generationMs": 1430
}
```
*(The output above is illustrative. Exact wording depends on the model.)*

## API

| Method | Path | |
|---|---|---|
| `POST` | `/api/documents` | multipart `file`: `.pdf`, `.md`, `.txt` |
| `GET` | `/api/documents` | List the knowledge base |
| `DELETE` | `/api/documents/{id}` | Remove a document and its chunks |
| `POST` | `/api/ask` | `{ "question": "...", "topK": 5 }` |

Swagger UI: `/swagger-ui.html` · Metrics: `/actuator/prometheus` (`rag.answers{outcome}`, `rag.generation{model}`)

## Tests and evaluation

```bash
gradle test   # JDK 21 + Gradle 8.14; needs Docker for the pgvector Testcontainer
```

CI prints a scorecard like this:

```
  OK   How far will you tow my vehicle?                       -> rank 1
  OK   When is a vehicle considered totaled?                  -> rank 1
  ...
Retrieval eval (13 questions): doc hit@3=…  passage recall@5=…  MRR=…
```

Add a question to `src/test/resources/eval/golden.json` whenever you find a retrieval miss. The question then becomes
a regression test.

## Configuration

| Property | Default | |
|---|---|---|
| `rag.chunk-size` / `rag.chunk-overlap` | `600` / `100` | characters |
| `rag.top-k` | `5` | sources passed to the model |
| `rag.min-similarity` | `0.30` | guardrail threshold |
| `rag.llm.provider` | `ollama` | `ollama`, `openai`, `extractive` |
| `rag.llm.ollama.model` | `llama3.2` | any Ollama model |
| `rag.llm.openai.model` | `gpt-4o-mini` | needs `OPENAI_API_KEY` |

## What I'd add next
Streaming answers (SSE), a cross-encoder re-ranker, per-user document ACLs enforced in the SQL,
LLM-as-judge faithfulness scoring in the eval, and Azure OpenAI / Bedrock adapters.

## Tech
Java 21 · Spring Boot 3.4 · LangChain4j 1.0 · ONNX Runtime (all-MiniLM-L6-v2) · PostgreSQL 16 + pgvector ·
Flyway · Apache PDFBox · Ollama / OpenAI · Testcontainers · JUnit 5 · Micrometer · Docker · GitHub Actions
