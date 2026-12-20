from datetime import datetime, timezone

import httpx

from app.services import news
from app.schemas.ai import ProcurementRecommendationsRequest
from app.services.ai_service import procurement_recommendations


def feed(title="Karnataka onion prices rise after rain", date="Mon, 14 Dec 2026 10:00:00 GMT"):
    return (f"<rss><channel><item><title>{title}</title><link>https://example.org/story?utm_source=x</link>"
            f"<pubDate>{date}</pubDate></item></channel></rss>").encode()


def test_filter_deduplicate_and_score(tmp_path, monkeypatch):
    monkeypatch.setenv("NEWS_DATABASE_PATH", str(tmp_path / "news.sqlite"))
    at = datetime(2026, 12, 15, tzinfo=timezone.utc)
    articles = news.parse_feed(feed(), "PIB", at)
    assert articles[0]["region"] == "Karnataka"
    assert articles[0]["category"] == "weather"
    assert articles[0]["url"] == "https://example.org/story"
    news.store_articles(articles + articles)
    assert len(news.relevant_news("Onion", "Karnataka", at)) == 1
    assert news.relevant_news("Onion", "Karnataka", at)[0]["local_match"]
    assert news.relevant_news("Onion", "Delhi", at) == []
    assert news.parse_feed(feed("Cinema awards announced"), "PIB", at) == []
    assert news.parse_feed(feed(date="invalid"), "PIB", at) == []


def test_plural_commodity_matches(tmp_path, monkeypatch):
    monkeypatch.setenv("NEWS_DATABASE_PATH", str(tmp_path / "news.sqlite"))
    at = datetime(2026, 12, 15, tzinfo=timezone.utc)
    news.store_articles(news.parse_feed(feed("Onions and tomatoes face supply disruption"), "PIB", at))
    assert news.relevant_news("Onion", "Karnataka", at)
    assert news.relevant_news("Tomato", "Karnataka", at)


def test_outage_keeps_cached_articles(tmp_path, monkeypatch):
    monkeypatch.setenv("NEWS_DATABASE_PATH", str(tmp_path / "news.sqlite"))
    at = datetime(2026, 12, 15, tzinfo=timezone.utc)
    news.store_articles(news.parse_feed(feed(), "PIB", at))
    calls = []
    def fail(url):
        calls.append(url)
        raise httpx.ConnectError("unavailable")
    news.collect_once(fail)
    assert len(calls) == len(news.FEEDS) * 2
    assert len(news.relevant_news("Onion", "Karnataka", at)) == 1


def test_news_is_context_only_in_procurement(tmp_path, monkeypatch):
    monkeypatch.setenv("NEWS_DATABASE_PATH", str(tmp_path / "news.sqlite"))
    at = news.now()
    article = dict(headline="Karnataka onion shortage", url="https://example.org/onion", source="PIB",
                   published_at=at.isoformat(), retrieved_at=at.isoformat(), category="shortage", region="Karnataka")
    news.store_articles([article])
    request = ProcurementRecommendationsRequest(news_locality="Karnataka", products=[
        dict(product_id=1, product_name="Onion", unit="kg", current_stock=5, low_stock_threshold=10)])
    result = procurement_recommendations(request, {})
    recommendation = result["recommendations"][0]
    assert recommendation.news_signals[0].url == article["url"]
    assert "do not change" in recommendation.reason
