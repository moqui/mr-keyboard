# Typing accuracy

Scores the released `TypingCorrection.kt` with the real dictionary and prediction model on words that people typed on phones.
`run.sh` lists its commands. Run `GATE=1 test/typing/run.sh score test.dump` before a release. It fails when upstream is better.

1. Get the Aalto "Typing on mobile" log (`https://userinterfaces.aalto.fi/typing37k`). It is large and is not in this repository.
2. `extract.py` makes a training set and a test set. `extra.py` adds misspellings and missing spaces.
3. `run.sh dump` asks the native engine for candidates. Repeat it only after an engine or model change.
4. To change the rules, run `run.sh features` and `train.py` on the training sets, then copy the weights to `TypingCorrection.kt`.
5. Score the test sets last. Do not fit on them.

Test sets, December 2026:

| | Upstream | 1.0.21 | 1.0.22 | 1.0.23 |
|---|---|---|---|---|
| Typos fixed (3,751) | 51.5% | 59.0% | 57.0% | 57.0% |
| Typos changed to a wrong word | 6.2% | 6.6% | 5.7% | 5.4% |
| Correct words broken (10,000) | 0.24% | 0.57% | 0.22% | 0.20% |
| Misspellings fixed (700) | 49.3% | 79.7% | 76.7% | 77.4% |
| Missing spaces fixed (500) | 16.8% | 75.2% | 70.2% | 69.8% |

1.0.23 was also scored on tweets from the W-NUT 2015 normalization data (`https://noisy-text.github.io`), because the Aalto text has no slang or names. Slang and typos changed to a wrong word: 12.7% in 1.0.22, 6.1% in 1.0.23. The word list was written with this data in view.
