# Logging and tracing diagrams (WAL-0.6)

Read the pages in number order. Open a `.puml` in IntelliJ (PlantUML plugin) to see the picture.

| Page | Diagram | What it answers |
|---|---|---|
| 1 | `1-where-a-log-line-goes.puml` | The whole path: code → stdout → shipper → Elasticsearch → Kibana, with an example at every step. |
| 2 | `2-why-json-and-traceid.puml` | Plain text vs JSON log lines, ECS field names, the problem a traceId solves. |
| 3 | `3-one-request-step-by-step.puml` | One request from browser to Kibana; the design decisions marked red. |
| 4 | `4-log-shipper-inside.puml` | Filebeat step by step as a timeline: Docker log file, offset + registry, cleaning a line, sending, Elasticsearch down, restart, when lines are lost. |
| 4b | `4b-can-logging-slow-a-request.puml` | Can logging block a request thread: stdout vs file vs network appender; the IntelliJ problem (design Q1). |
| 5 | `5-elasticsearch-inside.puml` | Document, index, data stream, ILM, mapping (text vs keyword), inverted index, mapping conflicts, heap rule, health, disk watermarks. |
| 6 | `6-kibana.puml` | Data view, creating it by API (idempotent), KQL searches, UTC vs browser time zone. |
| 7 | `7-traceid-how-it-works.puml` | Micrometer Tracing + OpenTelemetry bridge, span, MDC, `traceparent`, where the traceId is missing, returning it to the client. |
| 8 | `8-secrets-and-pii-in-logs.puml` | What a JWT looks like, where it leaks into logs, how to prove AC 3, PII rules. |
| 9 | `9-memory-profile-failures.puml` | Memory budget (AC 4) + `docker stats`, the `observability` Compose profile, failure table (what breaks, who notices). |

## After reading, you should be able to explain (without looking)

1. Why Elasticsearch does not read Docker's logs itself, and what the shipper's 4 jobs are.
2. What happens to the API, and to the log lines, when Elasticsearch is down. Same question for the shipper, and for a full disk.
3. Why our current setup (API in IntelliJ) breaks the "shipper reads Docker's files" option, and two ways out.
4. Which appender can make a user's request slow, and why.
5. Document vs index vs data stream; text vs keyword; what an inverted index is.
6. Why a mapping conflict loses log lines without any error in the API.
7. The heap rule for Elasticsearch and why the other half of the memory matters.
8. What a data view is, how to create it without clicking, and why the script must be idempotent.
9. How a traceId gets from Micrometer Tracing into a JSON log line (MDC), and 3 places where it is missing.
10. What `traceparent` is, and what the frontend needs to read an `X-Trace-Id` header (CORS).
11. 5 ways a JWT token can leak into logs, and a test that proves it does not (seen red once).
12. How you split 2.5 GB between Elasticsearch, Kibana and the shipper, and how you prove it.

**Writing style:** plain technical names, a real example in every box, pages under 4096 px.
