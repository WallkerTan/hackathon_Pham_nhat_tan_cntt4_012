import { useEffect, useRef, useState } from "react";
import CustomerReport from "./CustomerReport";
import OrderAction from "./OrderAction";
import { createOrder, fetchCustomers, fetchHealth, fetchOrders, fetchServiceTypes, updateOrder } from "./api/ordersApi";

const INITIAL_FORM = {
  customerId: "1",
  serviceType: "WASH_FOLD",
  weightKg: "3",
  washDate: "2026-12-28",
};

const STATUS_LABELS = {
  RECEIVED: "Đã nhận đồ",
  READY: "Giặt xong",
  PICKED_UP: "Khách đã lấy",
  CANCELLED: "Đã huỷ",
};

const money = (value) => `${Number(value || 0).toLocaleString("vi-VN")} VND`;

export default function App() {
  const [today, setToday] = useState("...");
  const [serviceTypes, setServiceTypes] = useState([]);
  const [customers, setCustomers] = useState([]);
  const [orders, setOrders] = useState([]);
  const [form, setForm] = useState(INITIAL_FORM);
  const [filters, setFilters] = useState({ status: "", serviceType: "", washDate: "" });
  const [banner, setBanner] = useState(null);
  const [selected, setSelected] = useState(null);
  const [readyBusy, setReadyBusy] = useState(false);
  const currentFilters = useRef(filters);
  const listRequest = useRef(0);

  async function refreshList(nextFilters = currentFilters.current) {
    const request = ++listRequest.current;
    try {
      const [healthData, ordersData] = await Promise.all([fetchHealth(), fetchOrders(nextFilters)]);
      if (request !== listRequest.current) return;
      setToday(healthData.today);
      setOrders(ordersData.orders);
    } catch (err) {
      if (request === listRequest.current) setBanner({ type: "err", text: err.message });
    }
  }

  useEffect(() => {
    refreshList();
    Promise.all([fetchServiceTypes(), fetchCustomers()])
      .then(([serviceData, customerData]) => {
        setServiceTypes(serviceData.serviceTypes);
        setCustomers(customerData.customers);
      })
      .catch((err) => setBanner({ type: "err", text: err.message }));
  }, []);

  async function handleCreate(event) {
    event.preventDefault();
    try {
      const payload = { ...form, customerId: Number(form.customerId), weightKg: Number(form.weightKg) };
      const data = await createOrder(payload);
      setBanner({ type: "ok", text: `Đã tạo đơn #${data.order.id}` });
      setForm(INITIAL_FORM);
      await refreshList();
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    }
  }

  function changeFilter(field, value) {
    const next = { ...filters, [field]: value };
    currentFilters.current = next;
    setFilters(next);
    refreshList(next);
  }

  async function markReady(id) {
    setReadyBusy(true);
    try {
      await updateOrder(id, "ready");
      setBanner({ type: "ok", text: `Đơn #${id} đã giặt xong.` });
      await refreshList();
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    } finally {
      setReadyBusy(false);
    }
  }

  return (
    <div>
      <h1>LaundryGo</h1>
      <div className="meta">Quản lý đơn giặt là · Ngày hệ thống: {today}</div>

      {banner && <div className={`banner ${banner.type}`}>{banner.text}</div>}

      <div className="card">
        <h3>Tạo đơn giặt</h3>
        <form className="form-grid" onSubmit={handleCreate}>
          <select value={form.customerId} onChange={(e) => setForm({ ...form, customerId: e.target.value })}>
            {customers.map((customer) => (
              <option key={customer.id} value={customer.id}>{customer.name}</option>
            ))}
          </select>
          <select value={form.serviceType} onChange={(e) => setForm({ ...form, serviceType: e.target.value })}>
            {serviceTypes.map((service) => (
              <option key={service.id} value={service.code}>
                {service.name} ({money(service.pricePerKg)}/kg)
              </option>
            ))}
          </select>
          <label>
            Số kg <input type="number" min="1" max="20" value={form.weightKg} onChange={(e) => setForm({ ...form, weightKg: e.target.value })} />
          </label>
          <label>
            Ngày giặt <input type="date" value={form.washDate} onChange={(e) => setForm({ ...form, washDate: e.target.value })} />
          </label>
          <span />
          <button type="submit">Tạo đơn</button>
        </form>
      </div>

      <div className="card">
        <div className="filter-row">
          <select aria-label="Lọc theo dịch vụ" value={filters.serviceType} onChange={(e) => changeFilter("serviceType", e.target.value)}>
            <option value="">Tất cả dịch vụ</option>
            {serviceTypes.map((service) => <option key={service.code} value={service.code}>{service.name}</option>)}
          </select>
          <select aria-label="Lọc theo trạng thái" value={filters.status} onChange={(e) => changeFilter("status", e.target.value)}>
            <option value="">Tất cả trạng thái</option>
            {Object.entries(STATUS_LABELS).map(([value, label]) => (
              <option key={value} value={value}>{label}</option>
            ))}
          </select>
          <label>
            Ngày giặt <input type="date" value={filters.washDate} onChange={(e) => changeFilter("washDate", e.target.value)} />
          </label>
        </div>
        {selected && (
          <OrderAction key={`${selected.action}-${selected.id}`} {...selected} money={money}
            onClose={() => setSelected(null)}
            onSuccess={(message, showHistory) => {
              setBanner({ type: "ok", text: message });
              setSelected(showHistory ? { action: "history", id: selected.id } : null);
              refreshList();
            }}
          />
        )}
        <div className="table-scroll">
        <table>
          <thead>
            <tr>
              <th>ID</th><th>Khách</th><th>Dịch vụ</th><th>Số kg</th><th>Ngày giặt</th><th>Tiền giặt</th><th>Hạn lấy</th><th>Trạng thái</th><th>Thao tác</th>
            </tr>
          </thead>
          <tbody>
            {orders.map((order) => (
              <tr key={order.id}>
                <td>{order.id}</td>
                <td>{order.customer?.name}</td>
                <td>{order.serviceType?.name}</td>
                <td>{order.weightKg}</td>
                <td>{order.washDate}</td>
                <td>{money(order.washFee)}</td>
                <td>{order.pickupDeadline || ""}</td>
                <td>
                  {STATUS_LABELS[order.status] || order.status}
                  {order.paymentMethod && <small>{order.paymentMethod === "CASH" ? "Tiền mặt" : "Thẻ"} · {order.pointsEarned} điểm</small>}
                  {order.storageFee > 0 && <small>Lưu kho {money(order.storageFee)}</small>}
                  {order.rescheduleFee > 0 && <small>Dời lịch {money(order.rescheduleFee)}</small>}
                  {order.partialLoss && <small>Thất lạc một phần</small>}
                </td>
                <td>
                  <div className="row-actions">
                    {order.status === "RECEIVED" && order.washDate <= today &&
                      <button disabled={readyBusy} onClick={() => markReady(order.id)}>Giặt xong</button>}
                    {order.status === "RECEIVED" && order.washDate > today && order.rescheduleCount < 2 &&
                      <button onClick={() => setSelected({ action: "reschedule", id: order.id })}>Dời lịch</button>}
                    {order.status === "READY" && <button onClick={() => setSelected({ action: "pickup", id: order.id })}>Lấy đồ</button>}
                    <button onClick={() => setSelected({ action: "history", id: order.id })}>Lịch sử</button>
                  </div>
                </td>
              </tr>
            ))}
          </tbody>
        </table>
        </div>
      </div>
      <CustomerReport money={money} />
    </div>
  );
}
