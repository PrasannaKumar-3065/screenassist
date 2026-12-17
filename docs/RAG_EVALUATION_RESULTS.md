# BM25 retrieval evaluation (connected device)

Corpus: `app/src/androidTest/assets/rag-eval-v1.csv` (20 synthetic, deterministic questions, one expected source document and first chunk per question). The test indexed the documents with the production SQLite postings index on RMX3771 / Android 15. It measured rank of the expected document in the returned top five.

- Recall@5: **20/20 = 1.00**
- Mean reciprocal rank: **1.00** (all 20 expected documents ranked first)
- Failed retrievals: **0/20**

| Query | Expected document | Rank |
|---|---|---:|
| q01 | eval-01.txt | 1 |
| q02 | eval-02.txt | 1 |
| q03 | eval-03.txt | 1 |
| q04 | eval-04.txt | 1 |
| q05 | eval-05.txt | 1 |
| q06 | eval-06.txt | 1 |
| q07 | eval-07.txt | 1 |
| q08 | eval-08.txt | 1 |
| q09 | eval-09.txt | 1 |
| q10 | eval-10.txt | 1 |
| q11 | eval-11.txt | 1 |
| q12 | eval-12.txt | 1 |
| q13 | eval-13.txt | 1 |
| q14 | eval-14.txt | 1 |
| q15 | eval-15.txt | 1 |
| q16 | eval-16.txt | 1 |
| q17 | eval-17.txt | 1 |
| q18 | eval-18.txt | 1 |
| q19 | eval-19.txt | 1 |
| q20 | eval-20.txt | 1 |

Ground truth is an explicit deterministic mapping in the CSV: each row specifies the complete question, expected logical source filename, expected chunk index (`0`), and a required phrase in that passage. The instrumentation evaluation finds a top-five passage matching all three (filename, index and phrase) to count as a hit. Runtime chunk UUIDs depend on randomly assigned imported document UUIDs; the test prints those actual UUIDs per run, but does not use unstable UUIDs as ground truth. The index is cleared by test setup, documents are freshly imported, and then indexed before evaluation, so results do not depend on a previous device index.

The tightened CSV-driven evaluator was run on RMX3771 / Android 15 as part of the 2026-12-17 full connected test run. It imported the 20 corpus documents into a clean test index, required filename, chunk index, and expected passage phrase to match, and passed its assertions: Recall@5 **20/20 = 1.00**, MRR **1.00**, failures **0/20**. Since all 20 queries were hits and the measured MRR was 1.00, every expected result ranked first. The connected-test XML records `deterministicTwentyQuestionRetrievalEvaluation` as passed; the Gradle report does not retain the test's per-query stdout or random runtime chunk UUIDs. The logical ground-truth mapping in the CSV is stable and reproducible; runtime document/chunk UUIDs are intentionally generated afresh.

This is a small synthetic smoke evaluation with distinct query anchors, not an independent or representative accuracy estimate. The 1.00 scores should not be generalized to real document collections.
