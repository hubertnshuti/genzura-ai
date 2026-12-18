# Feature extraction used by Genzura.
# This is an exact copy of the function defined in notebooks/01_data_preparation.ipynb.
# It is kept here only so the Android (Kotlin) version can be checked against it.

import math

# Words that scammers like to put inside fake web addresses
SUSPICIOUS_WORDS = ["login", "signin", "verify", "secure", "account", "update",
                    "bank", "confirm", "password", "wallet", "free", "bonus",
                    "gift", "prize", "reward", "claim", "promo", "support",
                    "billing", "recover"]

# Free website builders and hosting services often abused for fake pages
FREE_HOSTS = ["firebaseapp.com", "web.app", "repl.co", "surge.sh", "workers.dev",
              "pages.dev", "godaddysites.com", "weebly.com", "wixsite.com",
              "000webhostapp.com", "glitch.me", "netlify.app", "vercel.app",
              "github.io", "blogspot.com", "herokuapp.com", "webflow.io",
              "ipfs.io", "cloudflare-ipfs.com", "infura-ipfs.io", "dweb.link"]

# Top-level domains that public abuse reports often list as cheap or free and widely misused
RISKY_TLDS = ["tk", "ml", "ga", "cf", "gq", "top", "xyz", "site", "online", "link",
              "club", "icu", "buzz", "live", "shop", "info", "work", "click",
              "rest", "cfd", "sbs", "cyou", "fun", "monster"]

# Endings that only official or academic bodies can register (e.g. gov.rw, ac.rw, .edu)
TRUSTED_ENDINGS = ["gov", "edu", "mil", "ac"]

FEATURE_NAMES = ["host_length", "num_dots", "num_hyphens", "num_digits",
                 "digit_ratio", "letter_ratio", "vowel_ratio", "num_subdomains",
                 "tld_length", "longest_label", "max_consonant_run", "entropy",
                 "is_ip", "suspicious_words", "is_free_hosting", "risky_tld",
                 "trusted_tld"]


def get_host(url):
    """Return the host name of a link, for example 'mtn.co.rw'."""
    text = url.strip().lower()
    if "://" in text:
        text = text.split("://", 1)[1]
    # the host ends at the first '/', '?' or '#'
    end = len(text)
    for sign in ["/", "?", "#"]:
        position = text.find(sign)
        if position != -1 and position < end:
            end = position
    host = text[:end]
    host = host.split("@")[-1]           # 'real.com@fake.com' really goes to fake.com
    host = host.split(":")[0]            # remove a port number like ':8080'
    host = host.strip(".")
    if host.startswith("www."):
        host = host[4:]
    return host


def extract_features(url):
    """Turn one link into a list of numbers that a model can learn from."""
    host = get_host(url)
    length = max(len(host), 1)
    parts = host.split(".")
    tld = parts[-1] if len(parts) > 1 else ""

    letters = sum(1 for c in host if "a" <= c <= "z")
    digits = sum(1 for c in host if "0" <= c <= "9")
    vowels = sum(1 for c in host if c in "aeiou")

    # sub-domains: labels in front of the main name (e.g. 'login' in login.paypal.com)
    main_parts = 2
    if len(parts) >= 3 and len(tld) == 2 and parts[-2] in ["co", "com", "org", "net", "gov", "ac", "edu"]:
        main_parts = 3                    # names like mtn.co.rw or bk.rw style domains
    num_subdomains = max(0, len(parts) - main_parts)

    # longest run of consonants (random-looking names such as 'xkqwzt' have long runs)
    max_run = 0
    run = 0
    for c in host:
        if "a" <= c <= "z" and c not in "aeiou":
            run += 1
            max_run = max(max_run, run)
        else:
            run = 0

    # Shannon entropy: how random the characters of the host look
    entropy = 0.0
    for c in sorted(set(host)):
        p = host.count(c) / length
        entropy -= p * math.log2(p)

    is_ip = 1 if len(parts) == 4 and all(p.isdigit() for p in parts) else 0
    suspicious = sum(1 for word in SUSPICIOUS_WORDS if word in host)
    is_free_hosting = 1 if any(host == h or host.endswith("." + h) for h in FREE_HOSTS) else 0

    risky_tld = 1 if tld in RISKY_TLDS else 0
    trusted_tld = 1 if tld in TRUSTED_ENDINGS or (len(parts) >= 3 and parts[-2] in TRUSTED_ENDINGS) else 0

    return [len(host), host.count("."), host.count("-"), digits,
            digits / length, letters / length, vowels / length, num_subdomains,
            len(tld), max(len(p) for p in parts), max_run, entropy,
            is_ip, suspicious, is_free_hosting, risky_tld, trusted_tld]
