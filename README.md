# Genzura

Genzura checks whether a link received on WhatsApp is likely a scam (phishing). A machine-learning model reads the website name, measures 17 simple clues and gives a risk score.

Hubert Nshuti Ngendahayo (224006525), University of Rwanda, Department of Computer and Software Engineering. CE80561 Computing Intelligence and Applications.

## The app (version 2)

The app now combines a verified list of Rwandan websites, checks for copied brand names (MTN MoMo, Irembo, banks and others), warnings for short links and free hosting, and a new letter-based model trained on 588,837 website names. File names such as `document.pdf` are no longer treated as links. Everything runs on the phone; the app has no internet permission. The app speaks English and Kinyarwanda.

On the same test names, version 1 wrongly flagged 31.2% of safe websites; the version 2 model flags 3.1%. Full results, data sources and known limits: [training/README.md](training/README.md).

The sections below describe version 1, the course project.

## How the model was built (read in this order)

1. [notebooks/01_data_preparation.ipynb](notebooks/01_data_preparation.ipynb): load the PhiUSIIL dataset (235,795 links), clean it, remove a shortcut in the data, and turn each website name into 17 numbers. Result: 219,036 websites.
2. [notebooks/02_model_training_and_comparison.ipynb](notebooks/02_model_training_and_comparison.ipynb): train and compare 8 algorithms, choose the best, save it.

## Results (43,808 unseen test websites)

| Model | Accuracy | Precision | Recall | F1 |
|---|---|---|---|---|
| **Gradient Boosting (chosen)** | 86.0% | 94.9% | 67.2% | **0.787** |
| MLP Neural Network | 86.0% | 96.0% | 66.2% | 0.784 |
| Random Forest | 84.9% | 89.7% | 68.6% | 0.777 |
| Logistic Regression | 85.0% | 93.9% | 65.3% | 0.771 |
| Linear SVM | 85.0% | 94.3% | 64.9% | 0.769 |
| Decision Tree | 84.3% | 89.1% | 67.4% | 0.768 |
| K-Nearest Neighbours | 83.9% | 86.5% | 68.9% | 0.767 |
| Gaussian Naive Bayes | 82.2% | 91.6% | 59.0% | 0.718 |

Gradient Boosting was chosen: best F1, stable in 5-fold cross-validation (0.785), fast and small enough to run on a phone. With the decision threshold set to 0.35 it catches 70.2% of phishing websites with 89.7% precision (accuracy 85.4%).

### Improvement: reading the letters of the name

Cutting each website name into small pieces of 2 to 5 letters (character n-grams, TF-IDF) and adding them to the 17 clues, then training Logistic Regression, gives the best result on the same test set:

| Model | Accuracy | Precision | Recall | F1 |
|---|---|---|---|---|
| Gradient Boosting, 17 clues | 86.0% | 95.1% | 67.1% | 0.787 |
| **Letter pieces + 17 clues** | **88.1%** | 92.2% | **75.4%** | **0.829** |

Accuracy stops near 88% because the model sees only the website name. Using the full link would score close to 100% on this dataset, but only through a writing-style shortcut (explained in Notebook 1).

## Run the notebooks

```
pip install -r requirements.txt
jupyter notebook
```

## Files

- `data/` cleaned dataset
- `model/` trained model (`.joblib`), phone version (`.onnx`), figures
- `docs/Genzura_Presentation.pptx` presentation
- `app/` Android app, version 2.1
- `training/` version 2 data and training scripts
- `data/rwanda/` verified Rwandan websites
