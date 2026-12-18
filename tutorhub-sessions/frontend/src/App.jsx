import { useEffect, useState } from "react";
import {
  completeSession,
  confirmSession,
  createSession,
  extendSession,
  fetchHealth,
  fetchSessionExtensions,
  fetchSessionReport,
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

const INITIAL_REPORT_FILTERS = {
  from: "2026-12-01",
  to: "2026-12-31",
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
const POINT_VALUE_VND = 1000;
const POINTS_EARNED_STEP_VND = 10000;
const MAX_POINTS_USAGE_PERCENT = 30;

const money = (value) => `${Number(value || 0).toLocaleString("vi-VN")} VND`;
const moneySymbol = (value) => `${Number(value || 0).toLocaleString("vi-VN")} ₫`;

function formatDateTime(value) {
  if (!value) return "";
  return String(value).replace("T", " ");
}

function parseInputNumberOrRaw(raw) {
  const trimmed = String(raw ?? "").trim();
  if (trimmed === "") return undefined;
  const parsed = Number(trimmed);
  return Number.isNaN(parsed) ? trimmed : parsed;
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
  const [completeTargetSession, setCompleteTargetSession] = useState(null);
  const [pointsUsedInput, setPointsUsedInput] = useState("0");
  const [actualHoursInput, setActualHoursInput] = useState("1");
  const [completingId, setCompletingId] = useState(null);
  const [completeError, setCompleteError] = useState("");
  const [reportFilters, setReportFilters] = useState(INITIAL_REPORT_FILTERS);
  const [report, setReport] = useState(null);
  const [reportLoading, setReportLoading] = useState(false);
  const [reportError, setReportError] = useState("");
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

  async function loadReport(nextRange = reportFilters) {
    setReportLoading(true);
    setReportError("");
    try {
      const data = await fetchSessionReport(nextRange);
      setReport(data);
    } catch (err) {
      setReportError(err.message);
    } finally {
      setReportLoading(false);
    }
  }

  useEffect(() => {
    refreshList(INITIAL_FILTERS);
    loadReport(INITIAL_REPORT_FILTERS);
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

  function canCompleteSession(session) {
    return (
      session.status === "CONFIRMED" &&
      today !== "..." &&
      session.sessionDate <= today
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

  function openCompleteModal(session) {
    setCompleteTargetSession(session);
    setPointsUsedInput("0");
    setActualHoursInput(String(session.hours));
    setCompleteError("");
  }

  async function handleCompleteSubmit() {
    if (!completeTargetSession || completingId !== null) return;
    const targetId = completeTargetSession.id;
    setCompletingId(targetId);
    setCompleteError("");
    try {
      const parsedPoints = parseInputNumberOrRaw(pointsUsedInput);
      const parsedActualHours = parseInputNumberOrRaw(actualHoursInput);
      const data = await completeSession(targetId, {
        pointsUsed: parsedPoints === undefined ? 0 : parsedPoints,
        actualHours: parsedActualHours,
      });
      setSessions((prev) =>
        prev.map((item) => (item.id === data.session.id ? data.session : item))
      );
      if (data.student) {
        setStudents((prev) =>
          prev.map((st) => (st.id === data.student.id ? { ...st, points: data.student.points } : st))
        );
      }
      setCompleteTargetSession(null);
      setBanner({
        type: "ok",
        text: `Đã hoàn thành buổi #${data.session.id} · Thực trả: ${money(data.session.paidAmount)} · Dùng ${data.session.pointsUsed} điểm · Nhận +${data.session.pointsEarned} điểm (Số dư: ${data.student?.points ?? 0} điểm)`,
      });
      await Promise.all([
        refreshList(filters, { preserveBanner: true }),
        loadReport(reportFilters),
      ]);
    } catch (err) {
      setCompleteError(err.message);
    } finally {
      setCompletingId(null);
    }
  }

  function changeReportFilter(field, value) {
    const next = { ...reportFilters, [field]: value };
    setReportFilters(next);
    loadReport(next);
  }

  function resetReportFilters() {
    setReportFilters(INITIAL_REPORT_FILTERS);
    loadReport(INITIAL_REPORT_FILTERS);
  }

  const hasActiveFilters = Boolean(filters.status || filters.studentId);
  const extendPreview = extendTargetSession
    ? previewExtension(extendTargetSession, extendHours)
    : null;

  let completePreview = null;
  if (completeTargetSession) {
    const totalAmount =
      Number(completeTargetSession.price || 0) + Number(completeTargetSession.extensionFee || 0);
    const matchedStudent = students.find((s) => s.id === completeTargetSession.student?.id);
    const currentStudentPoints =
      matchedStudent?.points ?? completeTargetSession.student?.points ?? 0;
    const maxPointsByRule = Math.floor(
      (totalAmount * MAX_POINTS_USAGE_PERCENT) / 100 / POINT_VALUE_VND
    );
    const rawPoints = pointsUsedInput.trim() === "" ? 0 : Number(pointsUsedInput);
    const isPointsValidInt = Number.isInteger(rawPoints) && rawPoints >= 0;
    const previewPointsUsed = isPointsValidInt ? rawPoints : 0;
    const discountAmount = previewPointsUsed * POINT_VALUE_VND;
    const previewPaidAmount = Math.max(0, totalAmount - discountAmount);
    const previewPointsEarned = Math.floor(previewPaidAmount / POINTS_EARNED_STEP_VND);
    const previewRemainingPoints =
      currentStudentPoints - previewPointsUsed + previewPointsEarned;

    const rawActual = actualHoursInput.trim() === "" ? Number(completeTargetSession.hours) : Number(actualHoursInput);
    const isActualHoursValid =
      Number.isInteger(rawActual) &&
      rawActual >= 1 &&
      rawActual <= Number(completeTargetSession.hours || 0);

    completePreview = {
      totalAmount,
      currentStudentPoints,
      maxPointsByRule,
      isPointsValidInt,
      previewPointsUsed,
      discountAmount,
      previewPaidAmount,
      previewPointsEarned,
      previewRemainingPoints,
      isShortened: isActualHoursValid && rawActual < Number(completeTargetSession.hours || 0),
      isActualHoursValid,
    };
  }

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
              <option key={student.id} value={student.id}>
                {student.name} ({student.points} điểm)
              </option>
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
              sessions.map((session) => {
                const currentStudent = students.find((s) => s.id === session.student?.id);
                const studentPoints = currentStudent?.points ?? session.student?.points ?? 0;
                return (
                  <tr key={session.id}>
                    <td>{session.id}</td>
                    <td>{session.tutor?.name}</td>
                    <td>
                      <div>{session.student?.name}</div>
                      <div className="sub-meta">Điểm: {studentPoints}</div>
                    </td>
                    <td>{session.sessionDate}</td>
                    <td>
                      <div>{session.startTime} – {session.endTime} ({session.hours} giờ)</div>
                      {session.extensionCount > 0 && (
                        <div className="sub-meta">Đã thêm: {session.extensionCount}/{MAX_EXTENSIONS} lần</div>
                      )}
                      {session.actualHours != null && session.actualHours < session.hours && (
                        <div className="sub-meta">Thực dạy: {session.actualHours}/{session.hours} giờ</div>
                      )}
                    </td>
                    <td>
                      <div>{money(session.status === "COMPLETED" ? session.paidAmount : session.price + session.extensionFee)}</div>
                      {session.extensionFee > 0 && (
                        <div className="sub-meta">Gốc {money(session.price)} · Phí thêm {money(session.extensionFee)}</div>
                      )}
                      {session.status === "COMPLETED" && (
                        <div className="sub-meta">
                          Dùng {session.pointsUsed} điểm · Nhận +{session.pointsEarned} điểm
                        </div>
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
                        {canCompleteSession(session) && (
                          <button
                            type="button"
                            onClick={() => openCompleteModal(session)}
                            disabled={completingId !== null}
                          >
                            Hoàn thành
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
                );
              })
            )}
          </tbody>
        </table>
      </div>

      <div className="card">
        <h3>Báo cáo buổi học</h3>
        <form
          className="filter-row"
          onSubmit={(e) => {
            e.preventDefault();
            loadReport(reportFilters);
          }}
        >
          <label>
            Từ ngày{" "}
            <input
              type="date"
              aria-label="Từ ngày"
              value={reportFilters.from}
              onChange={(e) => changeReportFilter("from", e.target.value)}
            />
          </label>
          <label>
            Đến ngày{" "}
            <input
              type="date"
              aria-label="Đến ngày"
              value={reportFilters.to}
              onChange={(e) => changeReportFilter("to", e.target.value)}
            />
          </label>
          <button type="submit" disabled={reportLoading}>
            {reportLoading ? "Đang tải..." : "Xem báo cáo"}
          </button>
          <button
            type="button"
            className="secondary"
            onClick={resetReportFilters}
            disabled={reportLoading}
          >
            Đặt lại
          </button>
        </form>

        {reportError && <div className="banner err">{reportError}</div>}

        {reportLoading && !report ? (
          <div className="empty-state">Đang tải báo cáo...</div>
        ) : report ? (
          <>
            <div className="report-grid">
              <div className="stat-card">
                <div className="stat-label">Số buổi hoàn thành</div>
                <div className="stat-value">{report.completedCount}</div>
              </div>
              <div className="stat-card">
                <div className="stat-label">Số buổi hủy</div>
                <div className="stat-value">{report.cancelledCount}</div>
              </div>
              <div className="stat-card">
                <div className="stat-label">Tỷ lệ hủy</div>
                <div className="stat-value">{report.cancelRate}%</div>
              </div>
              <div className="stat-card">
                <div className="stat-label">Tổng doanh thu</div>
                <div className="stat-value">{moneySymbol(report.revenue)}</div>
              </div>
            </div>
            {report.completedCount === 0 && report.cancelledCount === 0 && (
              <div className="empty-state">
                Không có buổi hoàn thành hoặc buổi hủy nào trong khoảng ngày đã chọn.
              </div>
            )}
          </>
        ) : null}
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

      {completeTargetSession && completePreview && (
        <div className="modal-backdrop" role="presentation">
          <div
            className="modal modal-wide"
            role="dialog"
            aria-modal="true"
            aria-labelledby="complete-dialog-title"
          >
            <h3 id="complete-dialog-title">Hoàn thành buổi học #{completeTargetSession.id}</h3>

            {completeError && <div className="banner err">{completeError}</div>}

            <div className="modal-details-grid">
              <div><strong>Mã buổi học:</strong> #{completeTargetSession.id}</div>
              <div><strong>Học viên:</strong> {completeTargetSession.student?.name}</div>
              <div><strong>Gia sư:</strong> {completeTargetSession.tutor?.name}</div>
              <div><strong>Ngày học:</strong> {completeTargetSession.sessionDate}</div>
              <div><strong>Giờ bắt đầu:</strong> {completeTargetSession.startTime}</div>
              <div><strong>Giờ kết thúc:</strong> {completeTargetSession.endTime}</div>
              <div><strong>Tổng số giờ:</strong> {completeTargetSession.hours} giờ</div>
              <div><strong>Giá buổi ban đầu:</strong> {money(completeTargetSession.price)}</div>
              <div><strong>Phí thêm giờ:</strong> {money(completeTargetSession.extensionFee)}</div>
              <div><strong>Tổng tiền:</strong> {money(completePreview.totalAmount)}</div>
            </div>

            <div className="modal-field-row">
              <label htmlFor="actual-hours-input">
                <strong>Số giờ thực tế đã dạy</strong> (tối đa {completeTargetSession.hours} giờ):
              </label>
              <input
                id="actual-hours-input"
                type="number"
                min="1"
                max={completeTargetSession.hours}
                step="1"
                value={actualHoursInput}
                onChange={(e) => {
                  setActualHoursInput(e.target.value);
                  setCompleteError("");
                }}
                disabled={completingId !== null}
              />
            </div>
            {completePreview.isShortened && (
              <div className="sub-meta modal-note">
                Buổi học bị rút ngắn — học phí và điểm thưởng vẫn tính theo giá trị buổi học đã đặt.
              </div>
            )}
            {!completePreview.isActualHoursValid && (
              <div className="warn-text modal-note">
                Số giờ thực tế phải là số nguyên từ 1 đến {completeTargetSession.hours}.
              </div>
            )}

            <div className="modal-field-row">
              <label htmlFor="points-used-input">
                <strong>Số điểm muốn sử dụng</strong> (Hiện có: {completePreview.currentStudentPoints} · Tối đa 30%: {completePreview.maxPointsByRule} điểm):
              </label>
              <input
                id="points-used-input"
                type="number"
                min="0"
                step="1"
                value={pointsUsedInput}
                onChange={(e) => {
                  setPointsUsedInput(e.target.value);
                  setCompleteError("");
                }}
                disabled={completingId !== null}
              />
            </div>
            {!completePreview.isPointsValidInt && (
              <div className="warn-text modal-note">
                Số điểm sử dụng phải là số nguyên không âm.
              </div>
            )}

            <div className="modal-meta">
              <div><strong>Chi tiết thanh toán dự kiến:</strong></div>
              <div className="modal-details-grid modal-details-compact">
                <div>Tổng tiền: <strong>{money(completePreview.totalAmount)}</strong></div>
                <div>Điểm hiện có: <strong>{completePreview.currentStudentPoints} điểm</strong></div>
                <div>Điểm tối đa (30%): <strong>{completePreview.maxPointsByRule} điểm</strong></div>
                <div>Số tiền được giảm: <strong>{money(completePreview.discountAmount)}</strong></div>
                <div>Số tiền thực trả: <strong>{money(completePreview.previewPaidAmount)}</strong></div>
                <div>Điểm thưởng dự kiến nhận: <strong>+{completePreview.previewPointsEarned} điểm</strong></div>
                <div>Điểm còn lại sau hoàn thành: <strong>{completePreview.previewRemainingPoints} điểm</strong></div>
              </div>
              <div className="sub-meta">Số tiền và điểm hiển thị mang tính dự kiến; Backend sẽ tính lại chính thức khi lưu.</div>
            </div>

            <div className="modal-actions">
              <button
                type="button"
                className="secondary"
                onClick={() => setCompleteTargetSession(null)}
                disabled={completingId !== null}
              >
                Hủy
              </button>
              <button
                type="button"
                onClick={handleCompleteSubmit}
                disabled={completingId !== null}
              >
                {completingId === completeTargetSession.id ? "Đang hoàn thành..." : "Xác nhận hoàn thành"}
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
