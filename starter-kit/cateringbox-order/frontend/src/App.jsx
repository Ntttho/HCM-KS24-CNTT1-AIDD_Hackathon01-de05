import { useEffect, useState } from "react";
import {
  confirmOrder,
  createOrder,
  deliverOrder,
  fetchDailyReport,
  fetchHealth,
  fetchMenuItems,
  fetchOrderHistory,
  fetchOrders,
  increaseOrderQuantity,
} from "./api/ordersApi";

const INITIAL_FORM = {
  menuItemId: "1",
  companyName: "",
  deliveryDate: "2026-12-18",
  quantity: "10",
};

const STATUS_LABELS = {
  PENDING: "Chờ xác nhận",
  CONFIRMED: "Đã xác nhận",
  DELIVERED: "Đã giao",
  CANCELLED: "Đã huỷ",
};

const money = (value) => `${Number(value || 0).toLocaleString("vi-VN")} VND`;

export default function App() {
  const [today, setToday] = useState("...");
  const [menuItems, setMenuItems] = useState([]);
  const [orders, setOrders] = useState([]);
  const [form, setForm] = useState(INITIAL_FORM);
  const [filters, setFilters] = useState({ status: "", date: "" });
  const [banner, setBanner] = useState(null);
  const [increaseTarget, setIncreaseTarget] = useState(null);
  const [newQuantityInput, setNewQuantityInput] = useState("");
  const [historyPanel, setHistoryPanel] = useState(null);
  const [deliverTarget, setDeliverTarget] = useState(null);
  const [lateMinutesInput, setLateMinutesInput] = useState("");
  const [reportDate, setReportDate] = useState("2026-12-15");
  const [report, setReport] = useState(null);

  async function refreshList(nextFilters = filters) {
    try {
      const [healthData, ordersData] = await Promise.all([fetchHealth(), fetchOrders(nextFilters)]);
      setToday(healthData.today);
      setOrders(ordersData.orders);
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    }
  }

  async function loadReport(targetDate = reportDate) {
    try {
      const data = await fetchDailyReport(targetDate);
      setReport(data);
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    }
  }

  useEffect(() => {
    refreshList();
    fetchMenuItems()
      .then((data) => setMenuItems(data.menuItems))
      .catch((err) => setBanner({ type: "err", text: err.message }));
    fetchDailyReport("2026-12-15")
      .then((data) => setReport(data))
      .catch(() => {});
  }, []);

  async function handleCreate(event) {
    event.preventDefault();
    try {
      const data = await createOrder({ ...form, menuItemId: Number(form.menuItemId), quantity: Number(form.quantity) });
      setBanner({ type: "ok", text: `Đã tạo đơn #${data.order.id}` });
      setForm(INITIAL_FORM);
      await refreshList();
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    }
  }

  async function handleConfirm(orderId) {
    try {
      await confirmOrder(orderId);
      setBanner({ type: "ok", text: `Đã xác nhận đơn #${orderId}` });
      await refreshList();
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    }
  }

  function openIncreaseForm(order) {
    setDeliverTarget(null);
    setIncreaseTarget(order);
    setNewQuantityInput(String(order.quantity + 5));
  }

  async function handleIncreaseSubmit(event) {
    event.preventDefault();
    if (!increaseTarget) return;
    try {
      const parsedQty = newQuantityInput === "" ? null : Number(newQuantityInput);
      const data = await increaseOrderQuantity(increaseTarget.id, parsedQty);
      setBanner({
        type: "ok",
        text: `Đã tăng suất đơn #${data.order.id} lên ${data.order.quantity} suất · Phí tăng suất: ${money(data.fee)}`,
      });
      setHistoryPanel({
        orderId: data.order.id,
        companyName: data.order.companyName,
        records: data.history || [],
      });
      setIncreaseTarget(null);
      setNewQuantityInput("");
      await refreshList();
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    }
  }

  async function handleViewHistory(order) {
    try {
      const data = await fetchOrderHistory(order.id);
      setHistoryPanel({
        orderId: order.id,
        companyName: order.companyName,
        records: data.history || [],
      });
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    }
  }

  function openDeliverForm(order) {
    setIncreaseTarget(null);
    setDeliverTarget(order);
    setLateMinutesInput("");
  }

  async function handleDeliverSubmit(event) {
    event.preventDefault();
    if (!deliverTarget) return;
    try {
      const lateMinutes = lateMinutesInput === "" ? null : Number(lateMinutesInput);
      const data = await deliverOrder(deliverTarget.id, lateMinutes);
      const o = data.order;
      setBanner({
        type: "ok",
        text: `Đã giao đơn #${o.id} · Phí DV: ${money(o.serviceFee)} · VAT: ${money(o.vatAmount)} · Tổng: ${money(o.totalAmount)}`,
      });
      setDeliverTarget(null);
      setLateMinutesInput("");
      await refreshList();
      if (report && report.date === o.deliveryDate) {
        await loadReport(o.deliveryDate);
      }
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    }
  }

  function handleReportSubmit(event) {
    event.preventDefault();
    loadReport(reportDate);
  }

  function changeFilter(field, value) {
    const next = { ...filters, [field]: value };
    setFilters(next);
    refreshList(next);
  }

  return (
    <div>
      <h1>CateringBox</h1>
      <div className="meta">Đặt suất ăn cho công ty · Ngày hệ thống: {today}</div>

      {banner && <div className={`banner ${banner.type}`}>{banner.text}</div>}

      <div className="card">
        <h3>Tạo đơn suất ăn</h3>
        <form className="form-grid" onSubmit={handleCreate}>
          <select value={form.menuItemId} onChange={(e) => setForm({ ...form, menuItemId: e.target.value })}>
            {menuItems.map((item) => (
              <option key={item.id} value={item.id}>
                {item.name} ({money(item.unitPrice)}/suất, {item.dailyLimit} suất/ngày)
              </option>
            ))}
          </select>
          <input
            placeholder="Tên công ty"
            value={form.companyName}
            onChange={(e) => setForm({ ...form, companyName: e.target.value })}
          />
          <span />
          <label>
            Ngày giao <input type="date" value={form.deliveryDate} onChange={(e) => setForm({ ...form, deliveryDate: e.target.value })} />
          </label>
          <label>
            Số suất <input type="number" min="5" value={form.quantity} onChange={(e) => setForm({ ...form, quantity: e.target.value })} />
          </label>
          <button type="submit">Tạo đơn</button>
        </form>
      </div>

      <div className="card">
        <h3>Báo cáo theo ngày giao</h3>
        <form className="inline-form" onSubmit={handleReportSubmit}>
          <label className="filter-label">
            Ngày giao
            <input
              type="date"
              value={reportDate}
              onChange={(e) => setReportDate(e.target.value)}
            />
          </label>
          <button type="submit">Xem báo cáo</button>
        </form>
        {report && (
          <div className="report-grid">
            <div className="stat-box">
              <div className="stat-label">Số đơn đã giao ({report.date})</div>
              <div className="stat-value">{report.deliveredOrders}</div>
            </div>
            <div className="stat-box">
              <div className="stat-label">Tổng số suất đã giao</div>
              <div className="stat-value">{report.deliveredQuantity} / {report.totalDailyLimit}</div>
            </div>
            <div className="stat-box">
              <div className="stat-label">Tỷ lệ lấp đầy</div>
              <div className="stat-value">{report.occupancyRate}%</div>
            </div>
            <div className="stat-box">
              <div className="stat-label">Doanh thu</div>
              <div className="stat-value">{money(report.revenue)}</div>
            </div>
          </div>
        )}
      </div>

      {increaseTarget && (
        <div className="card panel-highlight">
          <h3>Tăng số suất – Đơn #{increaseTarget.id} ({increaseTarget.companyName})</h3>
          <div className="panel-meta">
            Món: <strong>{increaseTarget.menuItem?.name}</strong> · Ngày giao: <strong>{increaseTarget.deliveryDate}</strong> ·
            Hiện tại: <strong>{increaseTarget.quantity} suất</strong> · Số lần đã tăng: <strong>{increaseTarget.modifyCount}/2</strong>
          </div>
          <form className="inline-form" onSubmit={handleIncreaseSubmit}>
            <label className="filter-label">
              Số suất mới
              <input
                type="number"
                value={newQuantityInput}
                onChange={(e) => setNewQuantityInput(e.target.value)}
                placeholder="Nhập số suất mới"
              />
            </label>
            <button type="submit">Xác nhận tăng suất</button>
            <button type="button" className="secondary" onClick={() => setIncreaseTarget(null)}>
              Đóng
            </button>
          </form>
        </div>
      )}

      {deliverTarget && (
        <div className="card panel-highlight">
          <h3>Giao đơn – Đơn #{deliverTarget.id} ({deliverTarget.companyName})</h3>
          <div className="panel-meta">
            Món: <strong>{deliverTarget.menuItem?.name}</strong> · Ngày giao: <strong>{deliverTarget.deliveryDate}</strong> ·
            Tạm tính: <strong>{money(deliverTarget.baseAmount + deliverTarget.addedAmount)}</strong>
          </div>
          <form className="inline-form" onSubmit={handleDeliverSubmit}>
            <label className="filter-label">
              Số phút giao trễ (không bắt buộc)
              <input
                type="number"
                min="0"
                value={lateMinutesInput}
                onChange={(e) => setLateMinutesInput(e.target.value)}
                placeholder="0"
              />
            </label>
            <button type="submit">Xác nhận giao đơn</button>
            <button type="button" className="secondary" onClick={() => setDeliverTarget(null)}>
              Đóng
            </button>
          </form>
        </div>
      )}

      {historyPanel && (
        <div className="card panel-highlight">
          <div className="panel-header">
            <h3>Lịch sử tăng suất – Đơn #{historyPanel.orderId} ({historyPanel.companyName})</h3>
            <button type="button" className="secondary" onClick={() => setHistoryPanel(null)}>
              Đóng
            </button>
          </div>
          {historyPanel.records.length === 0 ? (
            <div className="panel-meta">Đơn #{historyPanel.orderId} chưa có lịch sử tăng suất.</div>
          ) : (
            <table>
              <thead>
                <tr>
                  <th>Lần</th>
                  <th>Ngày thực hiện</th>
                  <th>Số suất cũ</th>
                  <th>Số suất mới</th>
                  <th>Số suất thêm</th>
                  <th>Phí tăng suất</th>
                </tr>
              </thead>
              <tbody>
                {historyPanel.records.map((item, idx) => (
                  <tr key={item.id}>
                    <td>{idx + 1}</td>
                    <td>{item.modifiedDate}</td>
                    <td>{item.oldQuantity}</td>
                    <td>{item.newQuantity}</td>
                    <td>+{item.addedQuantity}</td>
                    <td>{money(item.fee)}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          )}
        </div>
      )}

      <div className="card">
        <div className="filter-row">
          <select value={filters.status} onChange={(e) => changeFilter("status", e.target.value)}>
            <option value="">Tất cả trạng thái</option>
            {Object.entries(STATUS_LABELS).map(([value, label]) => (
              <option key={value} value={value}>{label}</option>
            ))}
          </select>
          <label className="filter-label">
            Ngày giao
            <input
              type="date"
              value={filters.date}
              onChange={(e) => changeFilter("date", e.target.value)}
            />
          </label>
          {filters.date && (
            <button type="button" className="secondary" onClick={() => changeFilter("date", "")}>
              Xoá lọc ngày
            </button>
          )}
        </div>
        <table>
          <thead>
            <tr>
              <th>ID</th><th>Món</th><th>Công ty</th><th>Ngày giao</th><th>Số suất</th><th>Thanh toán</th><th>Trạng thái</th><th>Thao tác</th>
            </tr>
          </thead>
          <tbody>
            {orders.map((order) => (
              <tr key={order.id}>
                <td>{order.id}</td>
                <td>{order.menuItem?.name}</td>
                <td>{order.companyName}</td>
                <td>{order.deliveryDate}</td>
                <td>
                  {order.quantity}
                  <div className="sub-meta">Đã tăng: {order.modifyCount}/2</div>
                </td>
                <td>
                  <div>Tạm tính: {money(order.baseAmount + order.addedAmount)}</div>
                  {order.status === "DELIVERED" && (
                    <div className="sub-meta">
                      Phí DV: {money(order.serviceFee)} · VAT: {money(order.vatAmount)}
                      {order.lateMinutes > 0 ? ` · Trễ ${order.lateMinutes} phút` : ""}
                      <div className="total-highlight">Tổng: {money(order.totalAmount)}</div>
                    </div>
                  )}
                </td>
                <td>{STATUS_LABELS[order.status] || order.status}</td>
                <td className="actions-cell">
                  {order.status === "PENDING" && (
                    <button type="button" onClick={() => handleConfirm(order.id)}>
                      Xác nhận
                    </button>
                  )}
                  {order.status === "CONFIRMED" && (
                    <button type="button" onClick={() => openDeliverForm(order)}>
                      Giao đơn
                    </button>
                  )}
                  {(order.status === "PENDING" || order.status === "CONFIRMED") && (
                    <button type="button" className="secondary" onClick={() => openIncreaseForm(order)}>
                      Tăng suất
                    </button>
                  )}
                  <button type="button" className="secondary" onClick={() => handleViewHistory(order)}>
                    Lịch sử
                  </button>
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </div>
  );
}
