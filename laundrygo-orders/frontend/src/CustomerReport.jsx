import { useState } from "react";
import { fetchReport } from "./api/ordersApi";

export default function CustomerReport({ money }) {
  const [rows, setRows] = useState(null);
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);

  async function submit(event) {
    event.preventDefault();
    const form = new FormData(event.currentTarget);
    setRows(null);
    setError("");
    setBusy(true);
    try {
      const data = await fetchReport(form.get("from"), form.get("to"));
      setRows(data.customers);
    } catch (err) {
      setError(err.message);
    } finally {
      setBusy(false);
    }
  }

  return (
    <section className="card">
      <h3>Báo cáo theo khách</h3>
      <form className="filter-row" onSubmit={submit}>
        <label>Từ ngày <input name="from" type="date" required /></label>
        <label>Đến ngày <input name="to" type="date" required /></label>
        <button disabled={busy}>Xem báo cáo</button>
      </form>
      {error && <p role="alert" className="banner err">{error}</p>}
      {rows?.length === 0 && <p>Không có đơn đã lấy trong khoảng ngày này.</p>}
      {rows?.length > 0 && (
        <table>
          <thead><tr><th>Mã khách</th><th>Khách</th><th>Đơn đã lấy</th><th>Đơn lấy trễ</th><th>Tổng tiền</th></tr></thead>
          <tbody>{rows.map((row) => (
            <tr key={row.customerId}>
              <td>{row.customerId}</td><td>{row.customerName}</td><td>{row.orderCount}</td>
              <td>{row.lateOrderCount}</td><td>{money(row.totalAmount)}</td>
            </tr>
          ))}</tbody>
        </table>
      )}
    </section>
  );
}
