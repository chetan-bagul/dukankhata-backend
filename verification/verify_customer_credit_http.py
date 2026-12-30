"""Verify customer credit against a local API backed by disposable PostgreSQL and Redis."""

import os
import uuid
from datetime import datetime, timedelta
from zoneinfo import ZoneInfo

import httpx


API_URL = os.environ.get("DUKAAN_TEST_URL", "http://127.0.0.1:8080").rstrip("/")
assert API_URL.startswith(("http://127.0.0.1:", "http://localhost:")), "Localhost only"
assert os.environ.get("DUKAAN_ALLOW_TEST_DATA") == "yes", "Confirm disposable test database"

BUSINESS_DATE = datetime.now(ZoneInfo("Asia/Kolkata")).date().isoformat()
PREVIOUS_DATE = (datetime.now(ZoneInfo("Asia/Kolkata")).date() - timedelta(days=1)).isoformat()
DAY_ENTRIES = "/day-entries"


def request_id():
    return str(uuid.uuid4())


def call(client, method, path, payload=None, expected_status=200):
    if method != "GET":
        csrf = client.get(API_URL + "/api/v1/auth/csrf").json()["data"]
        client.headers[csrf["headerName"]] = csrf["token"]

    response = client.request(method, API_URL + path, json=payload)
    assert response.status_code == expected_status, (
        method, path, response.status_code, response.text[:800]
    )
    return response.json().get("data")


def owner_session():
    client = httpx.Client(trust_env=False, timeout=30, headers={"Origin": "http://localhost:5173"})
    email = request_id() + "@example.test"
    password = "LocalFixture!123A"
    call(client, "POST", "/api/v1/auth/register",
         {"email": email, "name": "Credit QA", "password": password}, 201)
    call(client, "POST", "/api/v1/auth/login", {"email": email, "password": password})
    return client


def check(label, passed):
    assert passed, label
    print("PASS", label, flush=True)


def verify_customer_credit():
    session = owner_session()
    business_id = call(
        session, "POST", "/api/v1/businesses",
        {"name": "Credit QA shop", "businessType": "Retail"}, 201
    )["id"]
    business_path = f"/api/v1/businesses/{business_id}"

    def get(path):
        return call(session, "GET", business_path + path)

    def post(path, payload, expected_status=200):
        return call(session, "POST", business_path + path, payload, expected_status)

    product_id = post("/products", {
        "name": "Water bottle",
        "trackingType": "QUANTITY_BASED",
        "sellingUnit": "piece",
        "sellingPrice": 10,
    }, 201)["id"]
    post("/purchases", {
        "requestId": request_id(),
        "purchaseDate": BUSINESS_DATE,
        "supplierName": "QA",
        "items": [{
            "itemType": "PRODUCT", "itemId": product_id, "quantity": 20,
            "unit": "PIECE", "lineTotalPaise": 12500,
        }],
    })

    def stock_quantity():
        return get(f"/inventory/products/{product_id}")["currentQuantity"]

    def daily(date=BUSINESS_DATE):
        return get(f"{DAY_ENTRIES}/day?date={date}")

    def day_entry(day, sold=5):
        ledger = day["creditLedger"]
        return {
            "requestId": request_id(),
            "businessDate": BUSINESS_DATE,
            "expectedDailyRevision": day["revision"],
            "production": [],
            "sales": [{"productId": product_id, "quantity": sold}] if sold else [],
            "cashPaise": 0,
            "upiPaise": 0,
            "creditGivenPaise": ledger["creditGivenPaise"],
            "creditReceivedPaise": ledger["creditReceivedPaise"],
            "creditLedgerToken": ledger["token"],
        }

    customer_request = {
        "requestId": request_id(),
        "name": "QA customer",
        "phone": "9876543210",
        "address": "",
        "openingBalancePaise": 6000,
    }
    customer_id = post("/customers", customer_request)["id"]
    customer_path = f"/customers/{customer_id}"
    check("customer creation retry", post("/customers", customer_request)["id"] == customer_id)
    call(session, "PUT", business_path + customer_path,
         {"name": "QA customer updated", "phone": "9876543210", "address": "Test"})
    check("edit persisted", get(customer_path)["name"] == "QA customer updated")

    # Credit and repayments change the customer balance before Day Entry posts stock.
    credit_request = {
        "requestId": request_id(),
        "date": BUSINESS_DATE,
        "items": [{"productId": product_id, "quantity": 5, "expectedUnitPricePaise": 1000}],
        "cashAdvancePaise": 10000,
        "notes": "Product and cash",
    }
    post(customer_path + "/credits", credit_request)
    post(customer_path + "/credits", credit_request)
    check("credit retry leaves one transaction and the original stock balance",
          len(get(customer_path)["transactions"]) == 1 and stock_quantity() == 20)

    payment = {
        "requestId": request_id(), "date": BUSINESS_DATE, "amountPaise": 4000,
        "paymentMethod": "UPI", "notes": "Recovery",
    }
    post(customer_path + "/payments", payment)
    post(customer_path + "/payments", payment)
    check("recovery retry leaves one payment", len(get(customer_path)["transactions"]) == 2)
    overpayment = {**payment, "requestId": request_id(), "amountPaise": 999999}
    post(customer_path + "/payments", overpayment, 400)
    check("overpayment prevented", len(get(customer_path)["transactions"]) == 2)

    original_day = daily()
    ledger = original_day["creditLedger"]
    check("product credit, cash advance, and UPI recovery are tracked separately",
          ledger["creditGivenPaise"] == 5000 and ledger["cashAdvancePaise"] == 10000
          and ledger["creditReceivedPaise"] == 4000 and ledger["creditReceivedUpiPaise"] == 4000)
    check("previous date has no pending credit", daily(PREVIOUS_DATE)["creditLedger"]["transactionCount"] == 0)

    post(DAY_ENTRIES + "/preview", day_entry(original_day, sold=4), 400)
    check("credit quantity must be included", stock_quantity() == 20)

    stale_entry = day_entry(original_day)
    post(customer_path + "/payments", {
        **payment, "requestId": request_id(), "amountPaise": 1000, "paymentMethod": "CASH",
    })
    post(DAY_ENTRIES + "/preview", stale_entry, 409)
    check("stale credit token rejected", stock_quantity() == 20)

    # The saved revision posts stock once and accounts for credit separately from receipts.
    fresh_entry = day_entry(daily())
    post(DAY_ENTRIES + "/preview", fresh_entry)
    saved_entry = post(DAY_ENTRIES, fresh_entry)
    entry_id = saved_entry["id"]
    check("stock deducted exactly once", stock_quantity() == 15)
    check("reported sales include product credit and collections include repayments",
          saved_entry["reportedSalesPaise"] == 5000 and saved_entry["collectionPaise"] == 5000
          and saved_entry["cashAdvancePaise"] == 10000)
    check("day entry retry leaves stock and credit links in place",
          daily()["creditLedger"]["transactionCount"] == 0
          and post(DAY_ENTRIES, fresh_entry)["id"] == entry_id and stock_quantity() == 15)
    summary = get(f"{DAY_ENTRIES}/summary?from={BUSINESS_DATE}&to={BUSINESS_DATE}")
    check("net collection subtracts cash advances", summary["netCollectionPaise"] == -5000)

    post(f"{DAY_ENTRIES}/{entry_id}/cancel", {"reason": "QA correction"})
    check("cancellation releases credit links and restores stock",
          stock_quantity() == 20 and daily()["creditLedger"]["transactionCount"] == 3
          and len(get(customer_path)["transactions"]) == 3)
    post(DAY_ENTRIES, day_entry(daily()))
    check("corrected entry links credit once",
          stock_quantity() == 15 and daily()["creditLedger"]["transactionCount"] == 0)

    # A cash-only advance has no stock item.
    post(customer_path + "/credits", {
        "requestId": request_id(), "date": BUSINESS_DATE, "items": [], "cashAdvancePaise": 2000,
    })
    cash_only_entry = post(DAY_ENTRIES, day_entry(daily(), sold=0))
    check("cash-only entry leaves stock and revenue unchanged",
          stock_quantity() == 15 and cash_only_entry["reportedSalesPaise"] == 0
          and cash_only_entry["cashAdvancePaise"] == 2000)

    call(session, "PATCH", business_path + customer_path + "/archive", {}, 400)
    other_owner = owner_session()
    call(other_owner, "GET", business_path + customer_path, expected_status=404)
    check("other owner denied", True)
    print("ALL CUSTOMER CREDIT WORKFLOW CHECKS PASSED")


if __name__ == "__main__":
    verify_customer_credit()
