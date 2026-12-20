"""Public RSS headlines used as context, never as observed prices or demand."""
from datetime import datetime, timedelta, timezone
from contextlib import contextmanager
from email.utils import parsedate_to_datetime
import hashlib
import logging
import os
from pathlib import Path
import re
import sqlite3
import threading
from urllib.parse import urlsplit, urlunsplit, parse_qsl, urlencode
import xml.etree.ElementTree as ET

import httpx

log = logging.getLogger(__name__)
FEEDS = (
    ("PIB", "https://pib.gov.in/RssMain.aspx?ModId=6&Lang=1&Regid=3"),
    ("ET Agriculture", "https://agriculture.economictimes.indiatimes.com/rss/markets-and-trade"),
    ("ET Agriculture", "https://agriculture.economictimes.indiatimes.com/rss/food-and-value-chains"),
)
FOOD = ("agricultur", "crop", "food", "grocery", "grain", "vegetable", "fruit", "rice", "wheat",
        "onion", "tomato", "potato", "milk", "dairy", "pulse", "sugar", "maize", "spice",
        "coffee", "coconut", "arecanut", "edible oil", "ರೈತ", "ಕೃಷಿ", "ಅಕ್ಕಿ", "ಈರುಳ್ಳಿ", "ಟೊಮೆಟೊ")
REGIONS = ("karnataka", "bengaluru", "bangalore", "mysuru", "mysore", "hubballi", "dharwad",
           "ಕರ್ಣಾಟಕ", "ಕರ್ನಾಟಕ", "ಬೆಂಗಳೂರು", "ಮೈಸೂರು")
CATEGORIES = {
    "supply_disruption": ("disruption", "transport strike", "blockade", "supply chain"),
    "shortage": ("shortage", "scarcity", "deficit"),
    "weather": ("rain", "flood", "drought", "cyclone", "heatwave", "ಮಳೆ"),
    "policy": ("policy", "government", "subsidy", "export ban", "msp"),
    "festival": ("festival", "diwali", "onam", "ugadi", "pongal"),
    "price_change": ("price", "prices", "inflation", "ದರ"),
}


def now():
    return datetime.now(timezone.utc)


@contextmanager
def database():
    path = Path(os.getenv("NEWS_DATABASE_PATH", "data/news.sqlite"))
    path.parent.mkdir(parents=True, exist_ok=True)
    db = sqlite3.connect(path, timeout=10)
    try:
        db.row_factory = sqlite3.Row
        with db:
            db.execute("""CREATE TABLE IF NOT EXISTS articles (
                id TEXT PRIMARY KEY, headline TEXT NOT NULL, url TEXT NOT NULL, source TEXT NOT NULL,
                published_at TEXT NOT NULL, retrieved_at TEXT NOT NULL, category TEXT NOT NULL,
                region TEXT NOT NULL)""")
            db.execute("""CREATE TABLE IF NOT EXISTS feed_status (
                url TEXT PRIMARY KEY, checked_at TEXT NOT NULL, status TEXT NOT NULL)""")
            yield db
    finally:
        db.close()


def canonical_url(url):
    parts = urlsplit(url.strip())
    if parts.scheme not in ("http", "https") or not parts.hostname:
        return None
    query = [(k, v) for k, v in parse_qsl(parts.query) if not k.lower().startswith("utm_")]
    return urlunsplit((parts.scheme.lower(), parts.netloc.lower(), parts.path.rstrip("/"), urlencode(query), ""))


def parse_feed(content, source, retrieved):
    root = ET.fromstring(content)
    entries = root.findall(".//item") + root.findall(".//{http://www.w3.org/2005/Atom}entry")
    result = []
    for entry in entries[:200]:
        def field(*names):
            for name in names:
                node = entry.find(name)
                if node is not None:
                    return (node.text or node.get("href", "")).strip()
            return ""
        title = field("title", "{http://www.w3.org/2005/Atom}title")
        link = canonical_url(field("link", "{http://www.w3.org/2005/Atom}link"))
        raw_date = field("pubDate", "{http://www.w3.org/2005/Atom}published", "{http://purl.org/dc/elements/1.1/}date")
        try:
            try:
                published = parsedate_to_datetime(raw_date)
            except (ValueError, TypeError):
                published = datetime.fromisoformat(raw_date.replace("Z", "+00:00"))
            if published.tzinfo is None:
                continue
            published = published.astimezone(timezone.utc)
        except (ValueError, TypeError, OverflowError):
            continue
        lower = title.casefold()
        if not link or not title or published > retrieved + timedelta(minutes=5) or retrieved - published > timedelta(days=30):
            continue
        if not any(term in lower for term in FOOD):
            continue
        category = next((name for name, terms in CATEGORIES.items() if any(t in lower for t in terms)), "agriculture")
        region = "Karnataka" if any(term in lower for term in REGIONS) else "unspecified"
        result.append(dict(headline=title[:500], url=link, source=source, published_at=published.isoformat(),
                           retrieved_at=retrieved.isoformat(), category=category, region=region))
    return result


def store_articles(articles):
    with database() as db:
        for article in articles:
            # Same URL or normalized headline is treated as the same story.
            headline_key = re.sub(r"\W+", "", article["headline"].casefold())
            key = hashlib.sha256(headline_key.encode()).hexdigest()
            if db.execute("SELECT 1 FROM articles WHERE url = ? OR id = ?", (article["url"], key)).fetchone():
                continue
            db.execute("INSERT OR IGNORE INTO articles VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                       (key, *(article[k] for k in ("headline", "url", "source", "published_at", "retrieved_at", "category", "region"))))


def collect_once(fetch=None):
    fetch = fetch or fetch_feed
    for source, url in FEEDS:
        status = "failed"
        for _ in range(2):
            try:
                articles = parse_feed(fetch(url), source, now())
                store_articles(articles)
                status = "ok"
                break
            except (httpx.HTTPError, ET.ParseError, ValueError, OSError) as error:
                log.warning("News feed %s unavailable: %s", source, type(error).__name__)
        with database() as db:
            db.execute("INSERT OR REPLACE INTO feed_status VALUES (?, ?, ?)", (url, now().isoformat(), status))


def fetch_feed(url):
    with httpx.stream("GET", url, timeout=6, follow_redirects=True) as response:
        response.raise_for_status()
        data = bytearray()
        for chunk in response.iter_bytes():
            data.extend(chunk)
            if len(data) > 2_000_000:
                raise ValueError("Feed exceeds size limit")
        return bytes(data)


def relevant_news(product, locality=None, at=None):
    at = at or now()
    words = {word.casefold() for word in re.findall(r"\w+", product) if len(word) >= 3}
    variants = set(words)
    for word in words:
        if word.isascii() and word.isalpha():
            variants.add(word + ("es" if word.endswith(("o", "s", "ch", "sh")) else "s"))
            if word.endswith("y"):
                variants.add(word[:-1] + "ies")
            if word.endswith("s") and len(word) > 3:
                variants.add(word[:-1])
    if not words:
        return []
    try:
        with database() as db:
            rows = db.execute("SELECT * FROM articles WHERE published_at >= ? ORDER BY published_at DESC LIMIT 500",
                              ((at - timedelta(days=7)).isoformat(),)).fetchall()
    except (OSError, sqlite3.Error):
        return []
    scored = []
    for row in rows:
        article = dict(row)
        title = article["headline"].casefold()
        if not any(re.search(r"(?<!\w)" + re.escape(word) + r"(?!\w)", title) for word in variants):
            continue
        local = article["region"] == "Karnataka" and bool(locality and
                any(t in locality.casefold() for t in ("karnataka", "bengaluru", "bangalore", "mysuru", "mysore", "hubballi", "dharwad")))
        if article["region"] == "Karnataka" and not local:
            continue
        age = max(0, (at - datetime.fromisoformat(article["published_at"])).total_seconds() / 86400)
        article["relevance_score"] = round(max(0, 1 - age / 7) * 0.5 + 0.4 + (0.1 if local else 0), 3)
        article["local_match"] = local
        scored.append(article)
    return sorted(scored, key=lambda item: item["relevance_score"], reverse=True)[:3]


def start_collector():
    stop = threading.Event()
    if os.getenv("NEWS_COLLECTION_ENABLED", "true").lower() == "false":
        return stop, None
    def run():
        interval = max(300, int(os.getenv("NEWS_COLLECTION_INTERVAL_SECONDS", "21600")))
        while not stop.is_set():
            try:
                collect_once()
            except Exception:
                log.exception("News collection failed")
            stop.wait(interval)
    thread = threading.Thread(target=run, name="news-collector", daemon=True)
    thread.start()
    return stop, thread
