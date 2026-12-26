#!/usr/bin/env python3
"""
Iran Antique (iranantiq.com) Daily Coin & Banknote Price Scraper
================================================================
Works on both Windows PC and Android Termux (uses built-in `html.parser`).
Strictly scoped to Iranian coins (سکه ایرانی / سکه طلا) and banknotes (اسکناس ایرانی).
Produces a validated `catalog.json` ready to import into the Ganjineh Sekkeh Android app.

Site Structure (CS-Cart on iranantiq.com):
- Categories: /collection/coin, /collection/gold-coin, /collection/banknote
- Pagination: /collection/coin/page-2, /collection/coin/page-3, ...
- Cards: .grid-list__item
- Product code: <code>104955</code> (used for stable IDs even if titles/slugs change)
- Title: a.product-title or img[alt]
- Price: .grid-list__price .price-num (in Toman, Persian digits)
- Thumbnails: https://s.iranantiq.com/images/...
"""

from __future__ import annotations

import argparse
import hashlib
import json
import logging
import os
import re
import sys
import time
from datetime import datetime, timezone
from pathlib import Path
from typing import Dict, List, Optional, Tuple
from urllib.parse import urljoin, urlparse

import requests
from bs4 import BeautifulSoup

# ---------------------------------------------------------------------------
# Configuration
# ---------------------------------------------------------------------------

DEFAULT_BASE_URL = "https://iranantiq.com"
DEFAULT_CATEGORY_PATHS = [
    ("/collection/coin", "COIN"),
    ("/collection/gold-coin", "COIN"),
    ("/collection/banknote", "BANKNOTE"),
]
ALLOWED_HOSTS = {
    "iranantiq.com",
    "www.iranantiq.com",
    "s.iranantiq.com",
    "iranantique.com",
    "www.iranantique.com",
}
MAX_HISTORY_POINTS = 30
REQUEST_DELAY_SEC = 1.4
REQUEST_TIMEOUT_SEC = 20

EXCLUDE_KEYWORDS = (
    "تمبر", "مدال", "ژتون", "شاباش", "تابلو", "ظرف", "قلیان", "ساعت",
    "آلبوم", "قاب", "کاور", "هولدر", "کپسول", "کتاب", "سند", "بلیت",
    "کارت‌پستال", "فندک", "انگشتر", "خارجی",
    "stamp", "album", "holder", "frame", "medal", "token", "foreign",
)

HEADERS = {
    "User-Agent": (
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) "
        "AppleWebKit/537.36 (KHTML, like Gecko) "
        "Chrome/124.0.0.0 Safari/537.36"
    ),
    "Accept-Language": "fa-IR,fa;q=0.9,en-US;q=0.7,en;q=0.6",
    "Accept": "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8",
}

PERSIAN_TO_ASCII = str.maketrans("۰۱۲۳۴۵۶۷۸۹٠١٢٣٤٥٦٧٨٩", "01234567890123456789")


# ---------------------------------------------------------------------------
# Pure-Python Jalali Date Helpers
# ---------------------------------------------------------------------------

def gregorian_to_jalali(gy: int, gm: int, gd: int) -> Tuple[int, int, int]:
    g_d_m = [0, 31, 59, 90, 120, 151, 181, 212, 243, 273, 304, 334]
    gy2 = gy + 1 if gm > 2 else gy
    days = (
        355666 + (365 * gy) + ((gy2 + 3) // 4) - ((gy2 + 99) // 100)
        + ((gy2 + 399) // 400) + gd + g_d_m[gm - 1]
    )
    jy = -1595 + (33 * (days // 12053))
    days %= 12053
    jy += 4 * (days // 1461)
    days %= 1461
    if days > 365:
        jy += (days - 1) // 365
        days = (days - 1) % 365
    if days < 186:
        jm = 1 + (days // 31)
        jd = 1 + (days % 31)
    else:
        jm = 7 + ((days - 186) // 30)
        jd = 1 + ((days - 186) % 30)
    return jy, jm, jd


def now_jalali_datetime() -> str:
    now = datetime.now()
    jy, jm, jd = gregorian_to_jalali(now.year, now.month, now.day)
    return f"{jy:04d}/{jm:02d}/{jd:02d} {now.hour:02d}:{now.minute:02d}"


def now_jalali_date() -> str:
    now = datetime.now()
    jy, jm, jd = gregorian_to_jalali(now.year, now.month, now.day)
    return f"{jy:04d}/{jm:02d}/{jd:02d}"


# ---------------------------------------------------------------------------
# Data Extraction & Classification Helpers
# ---------------------------------------------------------------------------

def normalize_digits(text: str) -> str:
    return (text or "").translate(PERSIAN_TO_ASCII)


def parse_price_toman(raw_text: str, unit_hint: str = "") -> int:
    """Parse Persian/English price text and normalize to Toman int."""
    if not raw_text:
        return 0
    norm = normalize_digits(raw_text).replace("٬", ",").replace(" ", "")
    match = re.search(r"(\d[\d,]{2,})", norm)
    if not match:
        return 0
    value = int(match.group(1).replace(",", ""))
    combined_unit = f"{raw_text} {unit_hint}"
    if ("ریال" in combined_unit or "ريال" in combined_unit or "IRR" in combined_unit.upper()) and "تومان" not in combined_unit:
        value = value // 10
    return value if value >= 1000 else 0


def is_excluded(title: str, href: str) -> bool:
    haystack = f"{title} {href}".lower()
    if any(skip in haystack for skip in ("/blog/", "/news/", "/pages/", "/announce/")):
        return True
    return any(bad in haystack for bad in EXCLUDE_KEYWORDS)


def detect_era(title: str) -> str:
    if any(k in title for k in ("قاجار", "ناصرالدین", "احمدشاه", "احمد شاه", "مظفرالدین", "محمدعلی شاه", "فتحعلی")):
        return "قاجار"
    if any(k in title for k in ("پهلوی اول", "رضاشاه", "رضا شاه")):
        return "پهلوی اول"
    if any(k in title for k in ("پهلوی دوم", "محمدرضاشاه", "محمدرضا شاه", "پهلوی", "آریامهر")):
        return "پهلوی دوم"
    if any(k in title for k in ("جمهوری اسلامی", "امام", "نوربخش", "عادلی", "شیبانی", "مظاهری", "بهمنی", "حسینی", "سیف", "همتی")):
        return "جمهوری اسلامی"
    if any(k in title for k in ("پیشه وری", "پیشه‌وری", "دمکرات")):
        return "پهلوی دوم (آذربایجان)"
    return "سایر دوره‌ها"


def detect_year(title: str) -> str:
    norm = normalize_digits(title)
    match = re.search(r"\b(1[234]\d{2})\b", norm)
    return match.group(1) if match else ""


def detect_signature_or_model(title: str) -> str:
    parts: List[str] = []
    # Signature in parentheses, e.g. (حسینی - بهمنی)
    paren = re.search(r"\(([^)]+)\)", title)
    if paren:
        val = paren.group(1).strip()
        if val:
            parts.append(val)
    # Explicit "امضا ..." if present
    if not parts:
        sig = re.search(r"(امضا[ی]?[^،()\-–]+)", title)
        if sig:
            parts.append(sig.group(1).strip())
    # Numismatic grade tag, e.g. VF35, EF45, UNC63, MS65, F15
    grade = re.search(r"\b((?:UNC|MS|AU|XF|EF|VF|F|VG|G|PR|PF)\s*\d{2})\b", title, re.IGNORECASE)
    if grade:
        parts.append(grade.group(1).upper().replace(" ", ""))
    return " • ".join(parts)


def make_stable_id(product_code: str, source_url: str, item_type: str) -> str:
    prefix = "note" if item_type == "BANKNOTE" else "coin"
    code = normalize_digits(product_code).strip()
    if code.isdigit():
        return f"{prefix}_{code}"
    url_num = re.search(r"/(\d{4,})-", source_url)
    if url_num:
        return f"{prefix}_{url_num.group(1)}"
    digest = hashlib.sha1(source_url.encode("utf-8")).hexdigest()[:10]
    return f"{prefix}_{digest}"


def is_allowed_url(url: str, allowed_host: str) -> bool:
    try:
        parsed = urlparse(url)
        host = (parsed.hostname or "").lower()
        return parsed.scheme in {"http", "https"} and (host in ALLOWED_HOSTS or host == allowed_host)
    except Exception:
        return False


# ---------------------------------------------------------------------------
# Fetching Layer (requests primary + optional Playwright fallback)
# ---------------------------------------------------------------------------

def fetch_html_requests(session: requests.Session, url: str) -> Tuple[Optional[str], int, str]:
    try:
        resp = session.get(url, headers=HEADERS, timeout=REQUEST_TIMEOUT_SEC)
        if resp.status_code == 200:
            resp.encoding = "utf-8"
            return resp.text, 200, ""
        return None, resp.status_code, f"HTTP {resp.status_code}"
    except requests.RequestException as exc:
        return None, 0, str(exc)


def fetch_html_playwright(url: str) -> Tuple[Optional[str], int, str]:
    try:
        from playwright.sync_api import sync_playwright  # type: ignore
    except ImportError:
        return None, 0, "Playwright not installed (optional fallback)"

    try:
        with sync_playwright() as p:
            browser = p.chromium.launch(headless=True)
            context = browser.new_context(user_agent=HEADERS["User-Agent"], locale="fa-IR")
            page = context.new_page()
            response = page.goto(url, wait_until="domcontentloaded", timeout=25000)
            page.wait_for_timeout(1500)
            status = response.status if response else 0
            html = page.content()
            browser.close()
            if status in (200, 304) and html:
                return html, status, ""
            return None, status, f"Playwright HTTP {status}"
    except Exception as exc:
        return None, 0, f"Playwright error: {exc}"


# ---------------------------------------------------------------------------
# CS-Cart Parser for iranantiq.com (.grid-list__item)
# ---------------------------------------------------------------------------

def find_next_page_url(soup: BeautifulSoup, current_url: str, base_url: str, allowed_host: str) -> Optional[str]:
    # 1) Explicit next link
    for selector in ("a.ty-pagination__next", "a.next", "a[rel='next']"):
        el = soup.select_one(selector)
        if el and el.get("href"):
            nxt = urljoin(base_url, el["href"].strip())
            if is_allowed_url(nxt, allowed_host) and nxt != current_url:
                return nxt

    # 2) CS-Cart numeric pagination: /collection/coin/page-2
    page_match = re.search(r"/page-(\d+)/?$", current_url)
    current_page = int(page_match.group(1)) if page_match else 1
    target_suffix = f"/page-{current_page + 1}"
    for a in soup.find_all("a", href=True):
        href = urljoin(base_url, a["href"].strip())
        if href.rstrip("/").endswith(target_suffix) and is_allowed_url(href, allowed_host):
            return href
    return None


def parse_listing_page(
    html: str,
    current_url: str,
    base_url: str,
    allowed_host: str,
    category_type: str,
) -> Tuple[List[dict], Optional[str]]:
    soup = BeautifulSoup(html, "html.parser")
    cards = soup.select(".grid-list__item")
    items: List[dict] = []

    for card in cards:
        # Product link & image
        img_el = card.select_one(".grid-list__image img, img.cm-image, img")
        link_el = card.select_one(".grid-list__image a[href], a.product-title[href], a[href]")
        if not link_el:
            continue
        href = urljoin(base_url, link_el.get("href", "").strip())
        if not is_allowed_url(href, allowed_host):
            continue

        # Title: prefer explicit title link text, fallback to img alt/title
        title_el = card.select_one("a.product-title, .grid-list__item-name a")
        title = title_el.get_text(" ", strip=True) if title_el else ""
        if not title and img_el:
            title = (img_el.get("alt") or img_el.get("title") or "").strip()
        if not title:
            continue

        if is_excluded(title, href):
            continue

        # Product code (e.g. <code>104955</code>)
        code_el = card.select_one(".grid-list__image code, code")
        product_code = code_el.get_text(strip=True) if code_el else ""

        # Price (CS-Cart: .price-num inside .grid-list__price, e.g. ۲,۵۰۰,۰۰۰ تومان)
        price_box = card.select_one(".grid-list__price, .price-box")
        price_num_el = card.select_one(".price-num, [id^='sec_discounted_price_'], .price")
        unit_hint = price_box.get_text(" ", strip=True) if price_box else card.get_text(" ", strip=True)
        price_toman = parse_price_toman(
            price_num_el.get_text(" ", strip=True) if price_num_el else "",
            unit_hint=unit_hint,
        )

        # Out-of-stock detection
        card_text = card.get_text(" ", strip=True)
        is_sold_out = any(k in card_text for k in ("ناموجود", "فروخته شد", "اتمام موجودی"))

        thumb_url = ""
        if img_el:
            raw_src = (img_el.get("data-src") or img_el.get("src") or "").strip()
            if raw_src and not raw_src.startswith("data:"):
                candidate = urljoin(base_url, raw_src)
                if is_allowed_url(candidate, allowed_host):
                    thumb_url = candidate

        stable_id = make_stable_id(product_code, href, category_type)
        items.append(
            {
                "id": stable_id,
                "title": title,
                "type": category_type,
                "era": detect_era(title),
                "year": detect_year(title),
                "signature_or_model": detect_signature_or_model(title),
                "thumbnail_key": (
                    "banknote" if category_type == "BANKNOTE"
                    else ("coin_gold" if ("طلا" in title or "gold-coin" in current_url or "پهلوی" in title) else "coin_silver")
                ),
                "thumbnail_url": thumb_url,
                "source_url": href,
                "latest_price_toman": price_toman,
                "last_updated": now_jalali_datetime(),
                "sync_status": (
                    "UNAVAILABLE_NEEDS_REVIEW" if (is_sold_out or price_toman == 0) else "AVAILABLE"
                ),
                "review_reason": (
                    "در سایت ناموجود یا فروخته شده است؛ آخرین قیمت معتبر حفظ می‌شود."
                    if is_sold_out
                    else ("" if price_toman > 0 else "قیمت در کارت محصول پیدا نشد؛ نیازمند بررسی.")
                ),
            }
        )

    next_url = find_next_page_url(soup, current_url, base_url, allowed_host)
    return items, next_url


# ---------------------------------------------------------------------------
# Catalog Loading, Safe Merge & Atomic Save
# ---------------------------------------------------------------------------

def load_existing_catalog(path: Path) -> Dict[str, dict]:
    if not path.exists():
        return {}
    try:
        data = json.loads(path.read_text(encoding="utf-8-sig"))
        return {
            item["id"]: item
            for item in data.get("items", [])
            if isinstance(item, dict) and item.get("id")
        }
    except Exception as exc:
        logging.warning("Could not read existing catalog %s: %s", path, exc)
        return {}


def merge_catalog(existing: Dict[str, dict], scraped: List[dict], today_jalali: str) -> Tuple[List[dict], dict]:
    merged: Dict[str, dict] = {}
    stats = {"updated": 0, "unchanged": 0, "unavailable": 0, "added": 0}

    for item in scraped:
        item_id = item["id"]
        prev = existing.get(item_id)
        price = int(item.get("latest_price_toman", 0))

        if prev is None:
            item["price_history"] = (
                [{"date": today_jalali, "price_toman": price}] if price > 0 else []
            )
            merged[item_id] = item
            stats["added"] += 1
        else:
            prev_price = int(prev.get("latest_price_toman", 0))
            effective_price = price if price > 0 else prev_price
            history = list(prev.get("price_history", []))
            if effective_price > 0:
                if history and history[-1].get("date") == today_jalali:
                    history[-1] = {"date": today_jalali, "price_toman": effective_price}
                else:
                    history.append({"date": today_jalali, "price_toman": effective_price})
            item["price_history"] = history[-MAX_HISTORY_POINTS:]
            item["latest_price_toman"] = effective_price

            if item.get("sync_status") == "UNAVAILABLE_NEEDS_REVIEW" or price == 0:
                item["sync_status"] = "UNAVAILABLE_NEEDS_REVIEW"
                stats["unavailable"] += 1
            elif effective_price != prev_price:
                item["sync_status"] = "UPDATED"
                item["review_reason"] = ""
                stats["updated"] += 1
            else:
                item["sync_status"] = "UNCHANGED"
                item["review_reason"] = ""
                stats["unchanged"] += 1
            merged[item_id] = item

    # CRITICAL: Never delete previously tracked items missing/renamed on the site
    for old_id, old_item in existing.items():
        if old_id not in merged:
            preserved = dict(old_item)
            preserved["sync_status"] = "UNAVAILABLE_NEEDS_REVIEW"
            preserved["review_reason"] = (
                "در آخرین بررسی سایت یافت نشد یا تغییر نام داده است؛ آخرین قیمت معتبر حفظ شد."
            )
            merged[old_id] = preserved
            stats["unavailable"] += 1

    return list(merged.values()), stats


def validate_and_write_atomic(output_path: Path, payload: dict) -> None:
    if not isinstance(payload.get("items"), list):
        raise ValueError("Invalid catalog payload: 'items' must be a list.")
    for entry in payload["items"]:
        if not entry.get("id") or not entry.get("title"):
            raise ValueError(f"Invalid item entry missing id/title: {entry}")
        if entry.get("type") not in ("COIN", "BANKNOTE"):
            raise ValueError(f"Invalid item type (only COIN/BANKNOTE allowed): {entry}")

    output_path.parent.mkdir(parents=True, exist_ok=True)
    tmp_path = output_path.with_suffix(".json.tmp")
    tmp_path.write_text(json.dumps(payload, ensure_ascii=False, indent=2), encoding="utf-8")
    os.replace(tmp_path, output_path)


# ---------------------------------------------------------------------------
# Entry Point
# ---------------------------------------------------------------------------

def main() -> int:
    parser = argparse.ArgumentParser(description="Daily Iran Antique (iranantiq.com) coin & banknote price scraper")
    parser.add_argument("--base-url", default=DEFAULT_BASE_URL, help="Target Iran Antique base URL")
    parser.add_argument("--output", default="catalog.json", help="Output catalog JSON path")
    parser.add_argument("--log", default="scraper.log", help="Log file path")
    parser.add_argument("--max-pages", type=int, default=5, help="Max pagination pages per category")
    parser.add_argument("--use-playwright", action="store_true", help="Force Playwright headless fallback")
    parser.add_argument("--dry-run", action="store_true", help="Validate without overwriting catalog.json")
    args = parser.parse_args()

    logging.basicConfig(
        level=logging.INFO,
        format="%(asctime)s [%(levelname)s] %(message)s",
        handlers=[
            logging.FileHandler(args.log, encoding="utf-8"),
            logging.StreamHandler(sys.stdout),
        ],
    )

    allowed_host = (urlparse(args.base_url).hostname or "iranantiq.com").lower()
    output_path = Path(args.output)
    existing = load_existing_catalog(output_path)
    logging.info("Loaded %d existing cached items from %s", len(existing), output_path)

    session = requests.Session()
    scraped_items: List[dict] = []
    errors = 0

    for rel_path, cat_type in DEFAULT_CATEGORY_PATHS:
        url: Optional[str] = urljoin(args.base_url, rel_path)
        page_count = 0
        while url and page_count < args.max_pages:
            page_count += 1
            logging.info("Fetching %s (page %d)", url, page_count)

            if args.use_playwright:
                html, status, err = fetch_html_playwright(url)
            else:
                html, status, err = fetch_html_requests(session, url)
                if not html and status in (0, 403, 429, 503):
                    logging.warning("Requests blocked (%s); trying Playwright fallback...", err)
                    html, status, err = fetch_html_playwright(url)

            if not html:
                logging.error("Failed to fetch %s: %s", url, err)
                errors += 1
                break

            page_items, next_url = parse_listing_page(html, url, args.base_url, allowed_host, cat_type)
            logging.info("Parsed %d valid %s items from %s", len(page_items), cat_type, url)
            scraped_items.extend(page_items)
            url = next_url
            time.sleep(REQUEST_DELAY_SEC)

    if not scraped_items and existing:
        logging.warning("No new items scraped (errors=%d). Preserving existing catalog intact.", errors)
        return 1

    merged_items, stats = merge_catalog(existing, scraped_items, now_jalali_date())
    payload = {
        "schema_version": 1,
        "source_site": allowed_host,
        "generated_at": datetime.now(timezone.utc).isoformat(),
        "generated_at_jalali": now_jalali_datetime(),
        "sync_summary": {**stats, "errors": errors, "total_items": len(merged_items)},
        "items": merged_items,
    }

    if args.dry_run:
        logging.info("Dry run complete: %s", payload["sync_summary"])
        for sample in merged_items[:3]:
            logging.info("Sample: [%s] %s => %s Toman (%s)", sample["id"], sample["title"], sample["latest_price_toman"], sample["sync_status"])
        return 0

    validate_and_write_atomic(output_path, payload)
    logging.info("Successfully wrote %s | summary=%s", output_path, payload["sync_summary"])
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
