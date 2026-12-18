"""Run once against a disposable backend seeded with the original init.sql."""
import json
import sys
from urllib.error import HTTPError
from urllib.request import Request, urlopen


BASE = sys.argv[1] if len(sys.argv) > 1 else "http://localhost:8080"
CREATE = {"customerId": 1, "serviceType": "WASH_FOLD", "weightKg": 3, "washDate": "2026-12-27"}


def check(path, status, body=None, project=None, expected=None):
    method = "POST" if body is not None else "GET"
    request = Request(
        f"{BASE}/api/{path}", None if body is None else json.dumps(body).encode(),
        headers={"Content-Type": "application/json"}, method=method,
    )
    try:
        response = urlopen(request, timeout=10)
    except HTTPError as error:
        response = error

    with response:
        data = json.load(response)
        code = response.status

    assert code == status, (method, path, code, data)
    if project is None:
        assert isinstance(data.get("error"), str), data
        observed = data
    else:
        observed = project(data)
        assert observed == expected, (method, path, observed, expected)
    payload = "" if body is None else f" {json.dumps(body)}"
    print(f"{method} /api/{path}{payload} -> {code} {json.dumps(observed)}")


def subset(source, fields):
    return {field: source[field] for field in fields}


def order_fields(**expected):
    return {
        "project": lambda data: subset(data["order"], expected),
        "expected": expected,
    }


def report(data):
    return [[row[k] for k in ("customerId", "orderCount", "lateOrderCount", "totalAmount")]
            for row in data["customers"]]


def pickup_fields(fee, points, method, loss=False):
    return order_fields(status="PICKED_UP", storageFee=fee, pointsEarned=points,
                        paymentMethod=method, partialLoss=loss, pickedUpDate="2026-12-22")


print("4.1")
check("health", 200, project=lambda d: d["today"], expected="2026-12-22")
check("orders?status=RECEIVED&serviceType=WASH_FOLD&washDate=2026-12-27", 200,
      project=lambda d: [o["id"] for o in d["orders"]], expected=[8, 9])
for query in ("status=DONE", "washDate=2026-13-01", "serviceType=IRON"):
    check(f"orders?{query}", 400)
check("orders/2/ready", 409, {})
check("orders/12/ready", 409, {})
check("orders/99999/ready", 404, {})
check("orders/3/ready", 200, {}, **order_fields(status="READY", pickupDeadline="2026-12-24"))
check("orders", 201, CREATE, **order_fields(status="RECEIVED", washFee=60000))
check("orders", 409, {**CREATE, "weightKg": 1})

print("4.2")
check("orders", 201, {**CREATE, "serviceType": "DRY_CLEAN", "washDate": "2026-12-25"},
      **order_fields(status="RECEIVED", washFee=135000))
for order_id, date, status in (
    (5, "2026-12-27", 409), (6, "2026-12-28", 409), (2, "2026-02-30", 400),
    (2, "2026-12-30", 400), (2, "2026-12-24", 400), (1, "2026-12-23", 409),
    (10, "2026-12-26", 409), (12, "2026-12-21", 409), (99999, "2026-12-26", 404),
):
    check(f"orders/{order_id}/reschedule", status, {"newWashDate": date})
for order_id, date, fee, cumulative, count in (
    (2, "2026-12-25", 6000, 6000, 1), (2, "2026-12-27", 15000, 21000, 2),
    (5, "2026-12-28", 24000, 24000, 1),
):
    check(f"orders/{order_id}/reschedule", 200, {"newWashDate": date},
          project=lambda d: [d["fee"], d["order"]["washDate"], d["order"]["rescheduleFee"],
                             d["order"]["rescheduleCount"], len(d["history"])],
          expected=[fee, date, cumulative, count, count])
check("orders/2/history", 200,
      project=lambda d: [[h[k] for k in ("oldWashDate", "newWashDate", "movedDays", "fee", "createdAt")]
                         for h in d["history"]],
      expected=[["2026-12-24", "2026-12-25", 1, 6000, "2026-12-22"],
                ["2026-12-25", "2026-12-27", 2, 15000, "2026-12-22"]])

print("4.3")
check("reports/customers?from=2026-12-10&to=2026-12-21", 200,
      project=report, expected=[[1, 1, 0, 150000], [2, 1, 1, 81000], [5, 2, 0, 270000], [6, 1, 1, 213000]])
check("reports/customers?from=2026-12-11&to=2026-12-11", 200,
      project=report, expected=[[5, 1, 0, 90000]])
for query in ("from=2026-12-21", "from=2026-02-30&to=2026-12-21", "from=2026-12-21&to=2026-12-10"):
    check(f"reports/customers?{query}", 400)
check("orders/12/pickup", 400, {})
check("orders/12/pickup", 400, {"paymentMethod": "WIRE"})
check("orders/2/pickup", 409, {"paymentMethod": "CASH"})
check("orders/99999/pickup", 404, {"paymentMethod": "CASH"})
for order_id, fee, points, method, loss in (
    (12, 0, 14, "CASH", False), (13, 15000, 0, "CARD", False),
    (14, 33000, 0, "CARD", False), (15, 40000, 0, "CASH", False),
    (3, 0, 0, "CASH", True),
):
    payload = {"paymentMethod": method}
    if loss:
        payload["partialLoss"] = True
    check(f"orders/{order_id}/pickup", 200, payload, **pickup_fields(fee, points, method, loss))
check("customers", 200, project=lambda d: {c["id"]: c["points"] for c in d["customers"] if c["id"] in (3, 6)},
      expected={3: 0, 6: 74})
check("orders/12/pickup", 409, {"paymentMethod": "CASH"})
check("orders/12/ready", 409, {})
check("orders/12/reschedule", 409, {"newWashDate": "2026-12-23"})
check("reports/customers?from=2026-12-22&to=2026-12-22", 200,
      project=report, expected=[[1, 1, 1, 150000], [2, 1, 1, 213000], [3, 2, 1, 200000], [6, 1, 0, 140000]])
