# Typing accuracy

Scores the released `TypingCorrection.kt` with the real dictionary and prediction model on words that people typed on phones.
`run.sh` lists its commands. Run `GATE=1 test/typing/run.sh score test.dump` before a release. It fails when upstream is better.

1. Get the Aalto "Typing on mobile" log (`https://userinterfaces.aalto.fi/typing37k`). It is large and is not in this repository.
2. `extract.py` makes a training set and a test set. `extra.py` adds misspellings and missing spaces.
3. `run.sh dump` asks the native engine for candidates. Repeat it only after an engine or model change.
4. To change the rules, run `run.sh features` and `train.py` on the training sets, then copy the weights to `TypingCorrection.kt`.
5. Score the test sets last. Do not fit on them.

Test sets, December 2026:

| | Upstream | 1.0.21 | 1.0.22 |
|---|---|---|---|
| Typos fixed (3,751) | 51.5% | 59.0% | 57.0% |
| Typos changed to a wrong word | 6.2% | 6.6% | 5.7% |
| Correct words broken (10,000) | 0.24% | 0.57% | 0.22% |
| Misspellings fixed (700) | 49.3% | 79.7% | 76.7% |
| Missing spaces fixed (500) | 16.8% | 75.2% | 70.2% |
