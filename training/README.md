# Genzura 2.0: data, model and results

## Data
Website names only, collected on 24 December 2026.

| Source | Used for | Licence / terms |
|---|---|---|
| PhiUSIIL | safe and phishing names | CC BY 4.0 |
| Phishing.Database (active domains) | phishing names | MIT |
| Tranco top 1M, Cisco Umbrella top 1M | safe names and sub-domains | see the providers' terms |
| `.rw` names found by following links from Rwandan websites (own crawl) | safe Rwandan names | names only |
| Public Suffix List | knowing which text is a website | MPL 2.0 |
| phishdestroy list, OpenPhish feed | testing only | MIT; OpenPhish is free for non-commercial use only |

`data/rwanda/official_sites.csv` holds the 133 official websites, with the evidence for each one. "Automated visit refused or timed out" means that the name exists but the page was not opened by the script; check those by hand before a public launch.

785,571 names in total. All names under one registered domain stay in the same part (75% training, 10% validation, 15% test).

## Model
Hashed letter pieces (2 to 5 letters) and logistic regression, stored as 262,144 one-byte weights. The warning level was chosen on validation data to flag about 3% of safe names. A second-stage tree model gave recall of 0.593 instead of 0.569 at that level; the simpler model was kept because it is small and needs no extra library.

## Old and new model on the same 118,313 test names

| Model alone | Scam names caught | Safe names flagged | AUC |
|---|---|---|---|
| Version 1, as shipped | 61.4% | 31.2% | 0.712 |
| Version 2 | 56.9% | 3.1% | 0.891 |
| Version 1, set to the same 3% level | 27.3% | 3.0% | 0.712 |

## Whole engine (rules + lists + model)

| Test set | Names | Safe / official | Be careful | Likely scam |
|---|---|---|---|---|
| Safe: PhiUSIIL | 20,335 | 88.1% | 9.8% | 2.1% |
| Safe: Tranco | 34,907 | 86.2% | 10.1% | 3.8% |
| Safe: Umbrella | 26,489 | 89.8% | 7.5% | 2.7% |
| Safe: Rwandan | 109 | 100% | 0% | 0% |
| Phishing: Phishing.Database | 29,246 | 21.9% | 16.2% | 61.8% |
| Phishing: PhiUSIIL | 7,227 | 44.1% | 18.8% | 37.1% |
| Phishing: phishdestroy (not used in training) | 20,000 | 31.5% | 21.4% | 47.1% |
| Phishing: OpenPhish feed (not used in training) | 233 | 8.2% | 18.5% | 73.4% |

## How to read these numbers
- Only the website name is read. A scam on an ordinary-looking or hacked website can pass as "Looks safe".
- The app's list of popular websites comes from Tranco, so some safe test names are on that list. This makes the safe results a little better than for unknown websites.
- Three quarters of the Rwandan test names are official or under `gov.rw`, so 100% on 109 names does not prove perfection.
- Phishing lists contain some errors, and scam names change every day. Retrain regularly.

## Run it again
```
python training/build_data.py <data folder>
python training/train_v2.py <data folder> 18 5
python training/export_assets.py <data folder> <data folder>/m_18_5.npz 0.03
python training/external_sets.py <data folder>
python training/stack.py <data folder> 18 5
```
Then run `./gradlew testDebugUnitTest` in `app/`. Set `GENZURA_TEST_SETS` to `<data folder>/sets` to print the whole-engine table.
