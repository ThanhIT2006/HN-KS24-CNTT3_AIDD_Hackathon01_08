import { useEffect, useState } from "react";
import {
  confirmSession,
  createSession,
  fetchHealth,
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

const money = (value) => `${Number(value || 0).toLocaleString("vi-VN")} VND`;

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

  const hasActiveFilters = Boolean(filters.status || filters.studentId);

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
                  <td>{session.startTime} – {session.endTime} ({session.hours} giờ)</td>
                  <td>{money(session.status === "COMPLETED" ? session.paidAmount : session.price + session.extensionFee)}</td>
                  <td>{STATUS_LABELS[session.status] || session.status}</td>
                  <td>
                    {canConfirmSession(session) ? (
                      <button
                        type="button"
                        onClick={() => setPendingConfirmSession(session)}
                        disabled={confirmingId !== null}
                      >
                        {confirmingId === session.id ? "Đang xác nhận..." : "Xác nhận"}
                      </button>
                    ) : session.status === "PENDING" && today !== "..." && session.sessionDate < today ? (
                      <span className="muted-text">Đã quá ngày</span>
                    ) : (
                      <span className="muted-text">—</span>
                    )}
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
    </div>
  );
}
