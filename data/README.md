# Data

**Source:** PhiUSIIL Phishing URL Dataset (Prasad and Chandra, 2024), UCI Machine Learning Repository, dataset id 967.
https://archive.ics.uci.edu/dataset/967/phiusiil+phishing+url+dataset

- `raw/` (not stored on GitHub, about 55 MB): the original CSV file. Notebook 1 downloads it automatically the first time it runs.
  To download it by hand, get https://archive.ics.uci.edu/static/public/967/phiusiil+phishing+url+dataset.zip and unzip it into `data/raw/`.
- `genzura_features.csv.gz`: the cleaned dataset produced by `notebooks/01_data_preparation.ipynb`.
  One row per website host: the host name, 17 numeric features and the label (1 = phishing, 0 = safe).
