import { useEffect, useState } from "react";
import {
  confirmSession,
  createSession,
  extendSession,
  fetchHealth,
  fetchSessionExtensions,
  fetchSessions,
  fetchStudents,
  fetchTutors,
} from "./api/sessionsApi";

const INITIAL_FORM = {
  tutorId: "1",
  studentId: "1",
  sessionDate: "2026-12-29",
  startTime: "10:00",
  hours: "1",
};

const INITIAL_FILTERS = {
  status: "",
  studentId: "",
};

const STATUS_LABELS = {
  PENDING: "Chờ xác nhận",
  CONFIRMED: "Đã xác nhận",
  COMPLETED: "Đã học xong",
  CANCELLED: "Đã huỷ",
};

const MAX_EXTENSIONS = 2;
const CLOSING_HOUR = 21;
const EVENING_SURCHARGE_HOUR = 18;

const money = (value) => `${Number(value || 0).toLocaleString("vi-VN")} VND`;

function formatDateTime(value) {
  if (!value) return "";
  return String(value).replace("T", " ");
}

function previewExtension(session, extraHours) {
  const endHour = Number(String(session.endTime || "00:00").split(":")[0]);
  const hourlyRate = Number(session.tutor?.hourlyRate || 0);
  const newEndHour = endHour + extraHours;
  const newEndTime = `${String(newEndHour).padStart(2, "0")}:00`;
  const breakdown = [];
  let totalFee = 0;

  for (let i = 0; i < extraHours; i += 1) {
    const startH = endHour + i;
    const endH = startH + 1;
    const isEvening = startH >= EVENING_SURCHARGE_HOUR;
    const fee = isEvening ? Math.floor((hourlyRate * 150) / 100) : hourlyRate;
    totalFee += fee;
    breakdown.push({
      slot: `${String(startH).padStart(2, "0")}:00–${String(endH).padStart(2, "0")}:00`,
      rateLabel: isEvening ? "150%" : "100%",
      fee,
    });
  }

  return {
    newEndTime,
    exceedsClosingTime: newEndHour > CLOSING_HOUR,
    newTotalHours: Number(session.hours || 0) + extraHours,
    breakdown,
    totalFee,
  };
}

export default function App() {
  const [today, setToday] = useState("...");
  const [tutors, setTutors] = useState([]);
  const [students, setStudents] = useState([]);
  const [sessions, setSessions] = useState([]);
  const [form, setForm] = useState(INITIAL_FORM);
  const [filters, setFilters] = useState(INITIAL_FILTERS);
  const [loadingSessions, setLoadingSessions] = useState(false);
  const [confirmingId, setConfirmingId] = useState(null);
  const [pendingConfirmSession, setPendingConfirmSession] = useState(null);
  const [extendTargetSession, setExtendTargetSession] = useState(null);
  const [extendHours, setExtendHours] = useState(1);
  const [extendingId, setExtendingId] = useState(null);
  const [extendError, setExtendError] = useState("");
  const [historyTargetSession, setHistoryTargetSession] = useState(null);
  const [historyItems, setHistoryItems] = useState([]);
  const [historyLoading, setHistoryLoading] = useState(false);
  const [historyError, setHistoryError] = useState("");
  const [banner, setBanner] = useState(null);

  async function refreshList(nextFilters = filters, { preserveBanner = false } = {}) {
    setLoadingSessions(true);
    try {
      const [healthData, sessionsData] = await Promise.all([fetchHealth(), fetchSessions(nextFilters)]);
      setToday(healthData.today);
      setSessions(sessionsData.sessions);
      if (!preserveBanner) {
        setBanner(null);
      }
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    } finally {
      setLoadingSessions(false);
    }
  }

  useEffect(() => {
    refreshList(INITIAL_FILTERS);
    Promise.all([fetchTutors(), fetchStudents()])
      .then(([tutorsData, studentsData]) => {
        setTutors(tutorsData.tutors);
        setStudents(studentsData.students);
      })
      .catch((err) => setBanner({ type: "err", text: err.message }));
  }, []);

  async function handleCreate(event) {
    event.preventDefault();
    try {
      const data = await createSession({
        ...form,
        tutorId: Number(form.tutorId),
        studentId: Number(form.studentId),
        hours: Number(form.hours),
      });
      setBanner({ type: "ok", text: `Đã đặt buổi #${data.session.id}` });
      setForm(INITIAL_FORM);
      await refreshList(filters, { preserveBanner: true });
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    }
  }

  function changeFilter(field, value) {
    const next = { ...filters, [field]: value };
    setFilters(next);
    refreshList(next);
  }

  function resetFilters() {
    setFilters(INITIAL_FILTERS);
    refreshList(INITIAL_FILTERS);
  }

  function canConfirmSession(session) {
    return (
      session.status === "PENDING" &&
      today !== "..." &&
      session.sessionDate >= today
    );
  }

  function canExtendSession(session) {
    return (
      (session.status === "PENDING" || session.status === "CONFIRMED") &&
      today !== "..." &&
      session.sessionDate >= today &&
      Number(session.extensionCount || 0) < MAX_EXTENSIONS
    );
  }

  async function handleConfirmSubmit() {
    if (!pendingConfirmSession || confirmingId !== null) return;
    const targetId = pendingConfirmSession.id;
    setConfirmingId(targetId);
    try {
      const data = await confirmSession(targetId);
      setSessions((prev) =>
        prev.map((item) => (item.id === data.session.id ? data.session : item))
      );
      setPendingConfirmSession(null);
      setBanner({ type: "ok", text: `Đã xác nhận buổi #${data.session.id}` });
      await refreshList(filters, { preserveBanner: true });
    } catch (err) {
      setPendingConfirmSession(null);
      setBanner({ type: "err", text: err.message });
    } finally {
      setConfirmingId(null);
    }
  }

  function openExtendModal(session) {
    setExtendTargetSession(session);
    setExtendHours(1);
    setExtendError("");
  }

  async function handleExtendSubmit() {
    if (!extendTargetSession || extendingId !== null) return;
    const targetId = extendTargetSession.id;
    setExtendingId(targetId);
    setExtendError("");
    try {
      const data = await extendSession(targetId, extendHours);
      setSessions((prev) =>
        prev.map((item) => (item.id === data.session.id ? data.session : item))
      );
      setExtendTargetSession(null);
      setBanner({
        type: "ok",
        text: `Đã thêm ${extendHours} giờ cho buổi #${data.session.id} (Phí thêm: ${money(data.fee)})`,
      });
      await refreshList(filters, { preserveBanner: true });
    } catch (err) {
      setExtendError(err.message);
    } finally {
      setExtendingId(null);
    }
  }

  async function openHistoryModal(session) {
    setHistoryTargetSession(session);
    setHistoryItems([]);
    setHistoryError("");
    setHistoryLoading(true);
    try {
      const data = await fetchSessionExtensions(session.id);
      setHistoryItems(data.extensions || []);
    } catch (err) {
      setHistoryError(err.message);
    } finally {
      setHistoryLoading(false);
    }
  }

  const hasActiveFilters = Boolean(filters.status || filters.studentId);
  const extendPreview = extendTargetSession
    ? previewExtension(extendTargetSession, extendHours)
    : null;

  return (
    <div>
      <h1>TutorHub</h1>
      <div className="meta">Quản lý buổi học gia sư · Ngày hệ thống: {today}</div>

      {banner && <div className={`banner ${banner.type}`}>{banner.text}</div>}

      <div className="card">
        <h3>Đặt buổi học</h3>
        <form className="form-grid" onSubmit={handleCreate}>
          <select value={form.tutorId} onChange={(e) => setForm({ ...form, tutorId: e.target.value })}>
            {tutors.map((tutor) => (
              <option key={tutor.id} value={tutor.id}>
                {tutor.name} - {tutor.subject} ({money(tutor.hourlyRate)}/giờ)
              </option>
            ))}
          </select>
          <select value={form.studentId} onChange={(e) => setForm({ ...form, studentId: e.target.value })}>
            {students.map((student) => (
              <option key={student.id} value={student.id}>{student.name}</option>
            ))}
          </select>
          <span />
          <label>
            Ngày học <input type="date" value={form.sessionDate} onChange={(e) => setForm({ ...form, sessionDate: e.target.value })} />
          </label>
          <label>
            Giờ bắt đầu <input value={form.startTime} onChange={(e) => setForm({ ...form, startTime: e.target.value })} />
          </label>
          <label>
            Số giờ{" "}
            <select value={form.hours} onChange={(e) => setForm({ ...form, hours: e.target.value })}>
              <option value="1">1</option>
              <option value="2">2</option>
              <option value="3">3</option>
            </select>
          </label>
          <button type="submit">Đặt buổi</button>
        </form>
      </div>

      <div className="card">
        <div className="filter-row">
          <select
            aria-label="Lọc theo học viên"
            value={filters.studentId}
            onChange={(e) => changeFilter("studentId", e.target.value)}
            disabled={loadingSessions}
          >
            <option value="">Tất cả học viên</option>
            {students.map((student) => (
              <option key={student.id} value={String(student.id)}>
                {student.name}
              </option>
            ))}
          </select>
          <select
            aria-label="Lọc theo trạng thái"
            value={filters.status}
            onChange={(e) => changeFilter("status", e.target.value)}
            disabled={loadingSessions}
          >
            <option value="">Tất cả trạng thái</option>
            {Object.entries(STATUS_LABELS).map(([value, label]) => (
              <option key={value} value={value}>{label}</option>
            ))}
          </select>
          <button
            type="button"
            className="secondary"
            onClick={resetFilters}
            disabled={!hasActiveFilters || loadingSessions}
          >
            Đặt lại bộ lọc
          </button>
          {loadingSessions && <span className="loading-text">Đang tải...</span>}
        </div>
        <table>
          <thead>
            <tr>
              <th>ID</th><th>Gia sư</th><th>Học viên</th><th>Ngày học</th><th>Giờ</th><th>Tiền</th><th>Trạng thái</th><th>Hành động</th>
            </tr>
          </thead>
          <tbody>
            {loadingSessions && sessions.length === 0 ? (
              <tr>
                <td colSpan={8} className="empty-state">Đang tải danh sách buổi học...</td>
              </tr>
            ) : sessions.length === 0 ? (
              <tr>
                <td colSpan={8} className="empty-state">Không có buổi học nào phù hợp.</td>
              </tr>
            ) : (
              sessions.map((session) => (
                <tr key={session.id}>
                  <td>{session.id}</td>
                  <td>{session.tutor?.name}</td>
                  <td>{session.student?.name}</td>
                  <td>{session.sessionDate}</td>
                  <td>
                    <div>{session.startTime} – {session.endTime} ({session.hours} giờ)</div>
                    {session.extensionCount > 0 && (
                      <div className="sub-meta">Đã thêm: {session.extensionCount}/{MAX_EXTENSIONS} lần</div>
                    )}
                  </td>
                  <td>
                    <div>{money(session.status === "COMPLETED" ? session.paidAmount : session.price + session.extensionFee)}</div>
                    {session.extensionFee > 0 && (
                      <div className="sub-meta">Gốc {money(session.price)} · Phí thêm {money(session.extensionFee)}</div>
                    )}
                  </td>
                  <td>{STATUS_LABELS[session.status] || session.status}</td>
                  <td>
                    <div className="actions-cell">
                      {canConfirmSession(session) && (
                        <button
                          type="button"
                          onClick={() => setPendingConfirmSession(session)}
                          disabled={confirmingId !== null}
                        >
                          {confirmingId === session.id ? "Đang xác nhận..." : "Xác nhận"}
                        </button>
                      )}
                      {canExtendSession(session) && (
                        <button
                          type="button"
                          onClick={() => openExtendModal(session)}
                          disabled={extendingId !== null}
                        >
                          Thêm giờ
                        </button>
                      )}
                      <button
                        type="button"
                        className="secondary"
                        onClick={() => openHistoryModal(session)}
                      >
                        Lịch sử thêm giờ
                      </button>
                    </div>
                  </td>
                </tr>
              ))
            )}
          </tbody>
        </table>
      </div>

      {pendingConfirmSession && (
        <div className="modal-backdrop" role="presentation">
          <div
            className="modal"
            role="dialog"
            aria-modal="true"
            aria-labelledby="confirm-dialog-title"
          >
            <h3 id="confirm-dialog-title">Xác nhận buổi học</h3>
            <p>Bạn có chắc chắn muốn xác nhận buổi học này không?</p>
            <div className="modal-meta">
              Buổi #{pendingConfirmSession.id} · {pendingConfirmSession.student?.name} ·{" "}
              {pendingConfirmSession.sessionDate} ({pendingConfirmSession.startTime} – {pendingConfirmSession.endTime})
            </div>
            <div className="modal-actions">
              <button
                type="button"
                className="secondary"
                onClick={() => setPendingConfirmSession(null)}
                disabled={confirmingId !== null}
              >
                Hủy
              </button>
              <button
                type="button"
                onClick={handleConfirmSubmit}
                disabled={confirmingId !== null}
              >
                {confirmingId === pendingConfirmSession.id ? "Đang xác nhận..." : "Xác nhận"}
              </button>
            </div>
          </div>
        </div>
      )}

      {extendTargetSession && extendPreview && (
        <div className="modal-backdrop" role="presentation">
          <div
            className="modal modal-wide"
            role="dialog"
            aria-modal="true"
            aria-labelledby="extend-dialog-title"
          >
            <h3 id="extend-dialog-title">Thêm giờ buổi học #{extendTargetSession.id}</h3>

            {extendError && <div className="banner err">{extendError}</div>}

            <div className="modal-details-grid">
              <div><strong>Mã buổi học:</strong> #{extendTargetSession.id}</div>
              <div><strong>Học viên:</strong> {extendTargetSession.student?.name}</div>
              <div><strong>Gia sư:</strong> {extendTargetSession.tutor?.name}</div>
              <div><strong>Ngày học:</strong> {extendTargetSession.sessionDate}</div>
              <div><strong>Giờ bắt đầu:</strong> {extendTargetSession.startTime}</div>
              <div><strong>Giờ kết thúc hiện tại:</strong> {extendTargetSession.endTime}</div>
              <div><strong>Số giờ hiện tại:</strong> {extendTargetSession.hours} giờ</div>
              <div><strong>Giá giờ gia sư:</strong> {money(extendTargetSession.tutor?.hourlyRate)}/giờ</div>
              <div><strong>Số lần đã thêm giờ:</strong> {extendTargetSession.extensionCount}</div>
              <div><strong>Số lần còn được thêm:</strong> {Math.max(0, MAX_EXTENSIONS - extendTargetSession.extensionCount)}</div>
            </div>

            <div className="modal-field">
              <label htmlFor="extra-hours-select"><strong>Chọn số giờ thêm:</strong></label>
              <select
                id="extra-hours-select"
                value={String(extendHours)}
                onChange={(e) => {
                  setExtendHours(Number(e.target.value));
                  setExtendError("");
                }}
                disabled={extendingId !== null}
              >
                <option value="1">1 giờ</option>
                <option value="2">2 giờ</option>
              </select>
            </div>

            <div className="modal-meta">
              <div><strong>Dự kiến sau khi thêm:</strong></div>
              <div>
                Giờ kết thúc mới: <strong>{extendPreview.newEndTime}</strong>
                {extendPreview.exceedsClosingTime && (
                  <span className="warn-text"> (Vượt quá giờ đóng cửa 21:00)</span>
                )}
              </div>
              <div>Tổng số giờ sau khi thêm: <strong>{extendPreview.newTotalHours} giờ</strong></div>
              <div className="fee-breakdown">
                <div>Phí từng giờ:</div>
                <ul>
                  {extendPreview.breakdown.map((item) => (
                    <li key={item.slot}>
                      {item.slot} ({item.rateLabel}): {money(item.fee)}
                    </li>
                  ))}
                </ul>
              </div>
              <div>Tổng phí thêm giờ dự kiến: <strong>{money(extendPreview.totalFee)}</strong></div>
              <div className="sub-meta">Phí hiển thị mang tính tham khảo; Backend sẽ tính lại chính xác khi xác nhận.</div>
            </div>

            <div className="modal-actions">
              <button
                type="button"
                className="secondary"
                onClick={() => setExtendTargetSession(null)}
                disabled={extendingId !== null}
              >
                Hủy
              </button>
              <button
                type="button"
                onClick={handleExtendSubmit}
                disabled={extendingId !== null}
              >
                {extendingId === extendTargetSession.id ? "Đang xử lý..." : "Xác nhận thêm giờ"}
              </button>
            </div>
          </div>
        </div>
      )}

      {historyTargetSession && (
        <div className="modal-backdrop" role="presentation">
          <div
            className="modal modal-wide"
            role="dialog"
            aria-modal="true"
            aria-labelledby="history-dialog-title"
          >
            <h3 id="history-dialog-title">Lịch sử thêm giờ · Buổi #{historyTargetSession.id}</h3>
            <div className="modal-meta">
              {historyTargetSession.student?.name} · Gia sư: {historyTargetSession.tutor?.name} · {historyTargetSession.sessionDate}
            </div>

            {historyError && <div className="banner err">{historyError}</div>}

            {historyLoading ? (
              <div className="empty-state">Đang tải lịch sử thêm giờ...</div>
            ) : !historyError && historyItems.length === 0 ? (
              <div className="empty-state">Buổi học này chưa từng thêm giờ.</div>
            ) : !historyError ? (
              <table>
                <thead>
                  <tr>
                    <th>Lần</th>
                    <th>Giờ kết thúc cũ</th>
                    <th>Giờ kết thúc mới</th>
                    <th>Số giờ thêm</th>
                    <th>Phí</th>
                    <th>Ngày thực hiện</th>
                  </tr>
                </thead>
                <tbody>
                  {historyItems.map((item, idx) => (
                    <tr key={item.id}>
                      <td>{idx + 1}</td>
                      <td>{item.oldEndTime}</td>
                      <td>{item.newEndTime}</td>
                      <td>{item.extraHours}</td>
                      <td>{money(item.fee)}</td>
                      <td>{formatDateTime(item.createdAt)}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            ) : null}

            <div className="modal-actions modal-actions-spaced">
              <button
                type="button"
                className="secondary"
                onClick={() => setHistoryTargetSession(null)}
              >
                Đóng
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
}
