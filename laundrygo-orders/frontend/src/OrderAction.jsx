import { useEffect, useState } from "react";
import { fetchHistory, updateOrder } from "./api/ordersApi";

const titles = { reschedule: "Dời lịch", pickup: "Lấy đồ", history: "Lịch sử dời lịch" };

export default function OrderAction({ action, id, onClose, onSuccess, money }) {
  const [history, setHistory] = useState(null);
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    if (action !== "history") return;
    let active = true;
    fetchHistory(id).then((data) => {
      if (active) setHistory(data.history);
    }).catch((err) => {
      if (active) setError(err.message);
    });
    return () => { active = false; };
  }, [id, action]);

  async function submit(event) {
    event.preventDefault();
    const form = new FormData(event.currentTarget);
    const payload = action === "reschedule"
      ? { newWashDate: form.get("date") }
      : { paymentMethod: form.get("method"), partialLoss: form.has("partialLoss") };
    setBusy(true);
    setError("");
    try {
      const data = await updateOrder(id, action, payload);
      const summary = action === "reschedule"
        ? `Phí dời ${money(data.fee)}.`
        : `Phí lưu kho ${money(data.order.storageFee)}, cộng ${data.order.pointsEarned} điểm.`;
      onSuccess(`Đã cập nhật đơn #${id}. ${summary}`, action === "reschedule");
    } catch (err) {
      setError(err.message);
    } finally {
      setBusy(false);
    }
  }

  return (
    <section className="order-action" aria-label={titles[action]}>
      <div className="filter-row"><h3>{titles[action]} · Đơn #{id}</h3><button onClick={onClose} disabled={busy}>Đóng</button></div>
      {error && <p role="alert" className="banner err">{error}</p>}
      {action === "history" && !history && !error && <p>Đang tải lịch sử…</p>}
      {history?.length === 0 && <p>Chưa có lịch sử dời được ghi nhận.</p>}
      {history?.length > 0 && (
        <table>
          <thead><tr><th>Ngày trước</th><th>Ngày mới</th><th>Số ngày dời</th><th>Phí</th><th>Ngày thao tác</th></tr></thead>
          <tbody>{history.map((row) => (
            <tr key={row.id}><td>{row.oldWashDate}</td><td>{row.newWashDate}</td><td>{row.movedDays}</td><td>{money(row.fee)}</td><td>{row.createdAt}</td></tr>
          ))}</tbody>
        </table>
      )}
      {action !== "history" && (
        <form className="filter-row" onSubmit={submit}>
          {action === "reschedule" ? (
            <label>Ngày giặt mới <input name="date" type="date" required /></label>
          ) : (
            <>
              <label>Thanh toán{" "}
                <select name="method" required defaultValue="">
                  <option value="">Chọn hình thức</option>
                  <option value="CASH">Tiền mặt</option>
                  <option value="CARD">Thẻ</option>
                </select>
              </label>
              <label><input name="partialLoss" type="checkbox" /> Thất lạc một phần</label>
            </>
          )}
          <button disabled={busy}>Xác nhận</button>
        </form>
      )}
    </section>
  );
}
