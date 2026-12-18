async function parseResponse(res) {
  const data = await res.json().catch(() => ({}));
  if (!res.ok) {
    throw new Error(data.error || `Request failed (${res.status})`);
  }
  return data;
}

function postJson(url, body) {
  return fetch(url, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(body),
  });
}

export async function fetchHealth() {
  return parseResponse(await fetch("/api/health"));
}

export async function fetchServiceTypes() {
  return parseResponse(await fetch("/api/service-types"));
}

export async function fetchCustomers() {
  return parseResponse(await fetch("/api/customers"));
}

export async function fetchOrders({ status = "", serviceType = "", washDate = "" } = {}) {
  const params = new URLSearchParams();
  if (status) params.set("status", status);
  if (serviceType) params.set("serviceType", serviceType);
  if (washDate) params.set("washDate", washDate);
  const query = params.toString();
  return parseResponse(await fetch(`/api/orders${query ? `?${query}` : ""}`));
}

export async function createOrder(payload) {
  return parseResponse(await postJson("/api/orders", payload));
}

export async function fetchHistory(id) {
  return parseResponse(await fetch(`/api/orders/${id}/history`));
}

export async function updateOrder(id, action, payload = {}) {
  return parseResponse(await postJson(`/api/orders/${id}/${action}`, payload));
}

export async function fetchReport(from, to) {
  return parseResponse(await fetch(`/api/reports/customers?${new URLSearchParams({ from, to })}`));
}
