"""Exercise combined purchase, production, and sales against disposable local services."""

import copy
import os
import uuid
from concurrent.futures import ThreadPoolExecutor
from decimal import Decimal

import httpx


API_URL = os.environ.get("DUKAAN_TEST_URL", "http://127.0.0.1:18080").rstrip("/")
assert API_URL.startswith(("http://127.0.0.1:", "http://localhost:")), "Local test only"

BUSINESS_DATE = "2026-12-19"
DAY_ENTRIES = "/day-entries"


def request_id():
    return str(uuid.uuid4())


def new_client():
    client = httpx.Client(trust_env=False)
    client.headers.update({"Origin": "http://localhost:5173"})
    return client


def call(client, method, path, payload=None, expected_status=200):
    if method != "GET":
        token_response = client.get(API_URL + "/api/v1/auth/csrf", timeout=20)
        assert token_response.status_code == 200, (
            token_response.status_code, token_response.text[:300]
        )
        csrf = token_response.json()["data"]
        client.headers[csrf["headerName"]] = csrf["token"]

    response = client.request(method, API_URL + path, json=payload, timeout=30)
    allowed_statuses = [expected_status] if isinstance(expected_status, int) else expected_status
    assert response.status_code in allowed_statuses, (
        method, path, response.status_code, response.text[:800]
    )
    return response.json().get("data")


def owner_session():
    client = new_client()
    email = request_id() + "@example.test"
    password = "LocalFixture!123A"
    call(client, "POST", "/api/v1/auth/register",
         {"email": email, "name": "QA owner", "password": password}, 201)
    call(client, "POST", "/api/v1/auth/login", {"email": email, "password": password})
    return client


def check(label, passed):
    assert passed, label
    print("PASS", label, flush=True)


def purchase_line(item_type, item_id, quantity, unit, total_paise):
    return {
        "itemType": item_type,
        "itemId": item_id,
        "quantity": quantity,
        "unit": unit,
        "lineTotalPaise": total_paise,
    }


def day_entry(revision, batches=None, sales=None, cash=0, upi=0, credit=0, recovered=0):
    return {
        "requestId": request_id(),
        "businessDate": BUSINESS_DATE,
        "expectedDailyRevision": revision,
        "production": batches or [],
        "sales": sales or [],
        "cashPaise": cash,
        "upiPaise": upi,
        "creditGivenPaise": credit,
        "creditReceivedPaise": recovered,
    }


def production_line(product_id, count=1, actual=80, sold=40):
    return {
        "productId": product_id,
        "batchCount": count,
        "actualServings": actual,
        "actualSoldServings": sold,
        "expectedRecipeVersion": 1,
    }


def verify_unified_workflow():
    session = owner_session()
    check("authenticated local session", call(session, "GET", "/api/v1/users/me") is not None)
    business_id = call(
        session, "POST", "/api/v1/businesses",
        {"name": "Unified test shop", "businessType": "Retail"}, 201
    )["id"]
    business_path = f"/api/v1/businesses/{business_id}"

    def get(path):
        return call(session, "GET", business_path + path)

    def post(path, payload, expected_status=200):
        return call(session, "POST", business_path + path, payload, expected_status)

    def create_product(name, tracking_type, selling_price, selling_unit):
        return post("/products", {
            "name": name,
            "trackingType": tracking_type,
            "sellingUnit": selling_unit,
            "sellingPrice": selling_price,
        }, 201)["id"]

    def purchase(items):
        return post("/purchases", {
            "requestId": request_id(),
            "purchaseDate": BUSINESS_DATE,
            "supplierName": "Local QA",
            "items": items,
        })

    def inventory(item_type, item_id):
        return get(f"/inventory/{item_type}/{item_id}")

    bottle_id = create_product("Water bottle", "QUANTITY_BASED", 10, "piece")
    milk_id = post("/ingredients", {"name": "Milk", "baseUnit": "ML"}, 201)["id"]
    call(session, "PATCH", business_path + f"/inventory/ingredients/{milk_id}/tracking", {
        "inventoryTrackingEnabled": True, "openingStock": {"quantity": 0, "totalCost": 0},
    })
    tea_id = create_product("Tea", "BATCH_BASED", 12, "cup")
    gul_tea_id = create_product("Gul tea", "BATCH_BASED", 12, "cup")
    for product_id in (tea_id, gul_tea_id):
        post(f"/products/{product_id}/recipes", {
            "batchUnit": "jar",
            "outputMode": "FIXED_YIELD",
            "lossMode": "NONE",
            "servingsPerBatch": 80,
            "ingredients": [{"ingredientId": milk_id, "quantity": 3000, "measurementUnit": "ML"}],
        }, 201)

    def bottle_sale(quantity):
        return {"productId": bottle_id, "quantity": quantity}

    def bottles_in_stock():
        return inventory("products", bottle_id)["currentQuantity"]

    def milk_in_stock():
        return inventory("ingredients", milk_id)["currentQuantity"]

    first_invoice = purchase([purchase_line("PRODUCT", bottle_id, 20, "PIECE", 12500)])
    second_invoice = purchase([
        purchase_line("PRODUCT", bottle_id, 30, "PIECE", 21000),
        purchase_line("INGREDIENT", milk_id, 12, "LITRE", 60000),
    ])
    check("one expense per invoice",
          first_invoice["expense"]["amountPaise"] == 12500
          and second_invoice["expense"]["amountPaise"] == 81000)
    unit_cost = Decimal(str(inventory("products", bottle_id)["averageUnitCost"]))
    check("weighted bottle cost 6.70", unit_cost == Decimal("6.70"))
    check("ingredient purchase normalized litres to ml", milk_in_stock() == 12000)

    shortage = day_entry(
        0, [production_line(tea_id, 3), production_line(gul_tea_id, 3)], [bottle_sale(10)]
    )
    preview = post(DAY_ENTRIES + "/preview", shortage)
    check("aggregate ingredient shortage",
          preview["sufficientStock"] is False and preview["stock"][0]["requiredQuantity"] == 18000)
    post(DAY_ENTRIES, shortage, 400)
    check("failed entry rolls back stock and daily history",
          bottles_in_stock() == 50 and milk_in_stock() == 12000
          and get(DAY_ENTRIES + "?size=20")["totalElements"] == 0)

    sales_entry = day_entry(
        0, [production_line(tea_id), production_line(gul_tea_id)], [bottle_sale(10)],
        cash=10000, upi=20000, credit=5000, recovered=3000,
    )
    preview = post(DAY_ENTRIES + "/preview", sales_entry)
    check("combined preview sufficient",
          preview["sufficientStock"] and preview["productionCostPaise"] == 30000
          and preview["cogsPaise"] == 21700)

    saved_entry = post(DAY_ENTRIES, sales_entry)
    entry_id = saved_entry["id"]
    check("one entry and two production batches",
          saved_entry["revision"] == 1 and len(saved_entry["production"]) == 2
          and len(saved_entry["sales"]) == 1)
    check("quantity sale COGS 67", saved_entry["sales"][0]["cogsPaise"] == 6700)
    check("credit recovery is counted in collections",
          saved_entry["reportedSalesPaise"] == 35000 and saved_entry["collectionPaise"] == 33000)
    check("Redis inventory refresh after commit", bottles_in_stock() == 40 and milk_in_stock() == 6000)
    check("same request replays without duplicate stock deduction",
          post(DAY_ENTRIES, sales_entry)["id"] == entry_id and bottles_in_stock() == 40)

    changed_entry = copy.deepcopy(sales_entry)
    changed_entry["cashPaise"] = 1
    post(DAY_ENTRIES, changed_entry, 409)
    post(DAY_ENTRIES, day_entry(0, [], [bottle_sale(1)]), 409)
    check("changed payload or stale revision leaves stock at 40", bottles_in_stock() == 40)

    linked_batch_id = saved_entry["production"][0]["id"]
    post(f"/production/{linked_batch_id}/cancel", {"reason": "Mistake"}, 400)
    check("linked production cancellation requires its day entry", True)
    cancel_path = f"{DAY_ENTRIES}/{entry_id}/cancel"
    post(cancel_path, {"reason": "Fixture mistaken entry"})
    check("grouped reversal restores all stock", bottles_in_stock() == 50 and milk_in_stock() == 12000)
    check("cancelled entry excluded from summary", get(DAY_ENTRIES + "/summary")["entryCount"] == 0)
    check("repeat cancellation is safe",
          post(cancel_path, {"reason": "Fixture retry"})["status"] == "CANCELLED"
          and bottles_in_stock() == 50)

    partial_entry = post(DAY_ENTRIES, day_entry(
        1, [production_line(tea_id, 1, None, None)], [bottle_sale(2)], cash=1000
    ))
    check("unknown batch costs produce partial COGS",
          partial_entry["cogsPaise"] is None and partial_entry["knownCogsPaise"] == 1340)

    # Both requests submit revision 2. Only the first committed request can advance it.
    def submit_concurrent_sale(_):
        competing_session = new_client()
        competing_session.cookies.update(session.cookies)
        try:
            response = call(
                competing_session, "POST", business_path + DAY_ENTRIES,
                day_entry(2, [], [bottle_sale(1)]), 200,
            )
            return response["revision"]
        except AssertionError as error:
            assert error.args[0][2] == 409, error
            return "conflict"

    with ThreadPoolExecutor(max_workers=2) as executor:
        outcomes = list(executor.map(submit_concurrent_sale, range(2)))
    check("concurrent daily revision conflict", outcomes.count(3) == 1 and outcomes.count("conflict") == 1)

    post(f"{DAY_ENTRIES}/{partial_entry['id']}/cancel", {"reason": "Late cancellation"}, 400)
    check("unsafe cancellation after later stock movement rejected", True)
    other_owner = owner_session()
    call(other_owner, "GET", business_path + DAY_ENTRIES, expected_status=404)
    check("other owner denied", True)
    check("summary counts the two active revisions", get(DAY_ENTRIES + "/summary")["entryCount"] == 2)
    print("ALL LIVE UNIFIED WORKFLOW CHECKS PASSED", flush=True)


if __name__ == "__main__":
    verify_unified_workflow()
