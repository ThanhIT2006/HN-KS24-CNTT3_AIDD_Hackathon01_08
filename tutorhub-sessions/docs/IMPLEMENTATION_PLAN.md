# Kế hoạch triển khai TutorHub (Implementation Plan)

## 1. Project Preparation

1. **Đọc đề bài & tài liệu khởi đầu:** Rà soát yêu cầu mục 4.1, 4.2, 4.3, 4.4 và 4.5.
2. **Kiểm tra cấu trúc starter-kit:** Khảo sát cấu trúc `tutorhub-sessions/backend/`, `tutorhub-sessions/frontend/`, `database/init.sql`, `.env.example`, `.gitignore` và `sample-agent.diff`.
3. **Đọc quy ước Agent & đặc tả:** Đối chiếu `AGENTS.md` và `tutorhub-sessions/docs/SPECIFICATION.md` (bao gồm quyết định nghiệp vụ `actualHours` và mục Out of Scope).
4. **Kiểm tra môi trường:** Xác nhận MySQL `8.0` (`tutorhub_db`), Java `21` / Gradle `8.10.2` (toolchain Java 17), Node.js `v24.22.1`, npm `11.19.1` và cấu hình `TUTORHUB_TODAY=2026-12-23`.
5. **Xác định phạm vi:** Phân rã công việc thành 5 giai đoạn tuần tự theo các commit và kiểm thử độc lập.

---

## 2. Implementation Steps

### Giai đoạn 1 – Mục 4.1: Thứ tự danh sách, lọc học viên và xác nhận buổi

- **Mục tiêu:** Trả danh sách buổi học đúng thứ tự `sessionDate DESC, startTime ASC, id ASC`, lọc được theo `studentId` (kết hợp `status`), và cho phép xác nhận buổi `PENDING` hợp lệ.
- **File / module liên quan:**
  - Backend: `TutoringSessionRepository.java`, `SessionService.java`, `SessionController.java`, `GlobalExceptionHandler.java`, `CorsConfig.java`.
  - Frontend: `frontend/src/api/sessionsApi.js`, `frontend/src/App.jsx`, `frontend/src/styles.css`.
  - Test: `backend/src/test/java/com/tutorhub/SessionApiIntegrationTest.java`.
- **Công việc thực hiện:**
  - Sửa truy vấn sắp xếp sang JPQL `findFilteredOrdered` hỗ trợ lọc `studentId` + `status` đồng thời.
  - Bổ sung kiểm tra `studentId` (số nguyên dương → `400`, tồn tại → `404`) và xử lý `MethodArgumentTypeMismatchException`.
  - Thêm `PATCH /api/sessions/{id}/confirm` kiểm tra tồn tại (`404`), trạng thái `PENDING` (`409`), ngày `>= TODAY` (`409`) và cho phép `PATCH` trong CORS.
  - Cập nhật Frontend: dropdown chọn học viên từ `/api/students`, giữ nguyên bộ lọc `status`, nút đặt lại bộ lọc, nút **Xác nhận** + modal xác nhận có loading.
- **Cách kiểm tra:** Chạy `SessionApiIntegrationTest` (13 ca test) và kiểm tra thứ tự ngày `2026-12-23` (`#1, #3, #2`) cùng các ca `400`/`404`/`409`.
- **Điều kiện hoàn thành:** Toàn bộ test 4.1 PASS, không làm hỏng API đặt buổi/tutors/students/health, build Backend và Frontend thành công.

### Giai đoạn 2 – Mục 4.2: Thêm giờ có tính phí và lịch sử MySQL

- **Mục tiêu:** Cho phép gia hạn buổi `PENDING`/`CONFIRMED` thêm `1` hoặc `2` giờ, tính phí theo mốc `18:00`, kiểm tra đủ giới hạn và lưu lịch sử bền vững vào MySQL.
- **File / module liên quan:**
  - Database & Model: `database/init.sql`, `SessionExtension.java`, `SessionExtensionRepository.java`, `TutoringSessionRepository.java`, `StudentRepository.java`.
  - DTO & API: `ExtendSessionRequest.java`, `ExtendSessionResponse.java`, `SessionService.java`, `SessionController.java`.
  - Frontend: `sessionsApi.js`, `App.jsx`, `styles.css`.
  - Test: `backend/src/test/java/com/tutorhub/SessionExtensionIntegrationTest.java`.
- **Công việc thực hiện:**
  - Tạo bảng `session_extensions` (qua JPA entity + `ddl-auto=update` và cập nhật `init.sql`).
  - Dùng `JsonNode` kiểm tra chặt `extraHours` (`1` hoặc `2`), khóa `PESSIMISTIC_WRITE` trên buổi và học viên trong `@Transactional`.
  - Kiểm tra trạng thái, `sessionDate >= TODAY`, tối đa 2 lần thêm, giờ đóng cửa `<= 21:00` (cho phép tổng > 3 giờ), và `weeklyHourLimit` Thứ Hai – Chủ Nhật.
  - Tính phí từng giờ (`100%` trước `18:00`, `150%` từ `18:00`), cộng vào `extensionFee`, giữ nguyên `price`, lưu lịch sử và thêm `GET /api/sessions/{id}/extensions`.
  - Thêm nút **Thêm giờ**, modal dự kiến phí, và modal **Lịch sử thêm giờ** lấy dữ liệu từ API trên Frontend.
- **Cách kiểm tra:** Chạy `SessionExtensionIntegrationTest` (8 ca test gồm rollback khi lỗi lưu lịch sử) và kiểm tra `DESCRIBE session_extensions` trong MySQL.
- **Điều kiện hoàn thành:** Test 4.2 PASS, bảng `session_extensions` tồn tại trong MySQL, Frontend build thành công.

### Giai đoạn 3 – Mục 4.3: Hoàn thành buổi, tích điểm, `actualHours` và báo cáo

- **Mục tiêu:** Hoàn thành buổi `CONFIRMED`, cho phép dùng tối đa 30% điểm thưởng, ghi nhận `actualHours` cho buổi rút ngắn, cập nhật điểm học viên và xây dựng API + giao diện báo cáo.
- **File / module liên quan:**
  - Database & Model: `TutoringSession.java` (`actualHours`), `database/init.sql`.
  - DTO & Controller: `CompleteSessionRequest.java`, `CompleteSessionResponse.java`, `SessionReportResponse.java`, `SessionController.java`, `ReportController.java`, `SessionService.java`, `TutoringSessionRepository.java`.
  - Frontend & Docs: `sessionsApi.js`, `App.jsx`, `styles.css`, `docs/SPECIFICATION.md`.
  - Test: `backend/src/test/java/com/tutorhub/SessionCompletionAndReportIntegrationTest.java`.
- **Công việc thực hiện:**
  - Bổ sung `POST /api/sessions/{id}/complete` kiểm tra `CONFIRMED`, `sessionDate <= TODAY`, `pointsUsed`, `actualHours`, giới hạn 30% và số dư điểm với `@Transactional` + `PESSIMISTIC_WRITE`.
  - Tính `paidAmount`, `pointsEarned`, cập nhật `student.points`, lưu `actualHours` và khóa mọi thao tác sửa sau khi `COMPLETED`.
  - Bổ sung `GET /api/reports/sessions` thống kê `completedCount`, `cancelledCount`, `cancelRate` (`HALF_UP`), `revenue` theo `paidAmount`.
  - Thêm nút/modal **Hoàn thành** (tính trước tiền & điểm, nhập `actualHours`) và khu vực **Báo cáo buổi học** trên Frontend.
  - Ghi rõ quyết định nghiệp vụ buổi rút ngắn vào `SPECIFICATION.md`.
- **Cách kiểm tra:** Chạy `SessionCompletionAndReportIntegrationTest` (7 ca test gồm ca ví dụ `500k / 40 điểm`, ca `418k`, ca `actualHours=1`, ca rollback và báo cáo `7/1 -> 13%`).
- **Điều kiện hoàn thành:** Tất cả test 4.3 PASS, cột `actual_hours` có trong MySQL, Frontend build thành công.

### Giai đoạn 4 – QA & Phản biện

- **Mục tiêu:** Kiểm tra hồi quy toàn hệ thống, đối chiếu trường hợp biên và phân tích lỗi trong `sample-agent.diff` (mục 4.4).
- **File / module liên quan:** Toàn bộ `backend/src/test/`, `frontend/`, `tutorhub_db`, `sample-agent.diff`.
- **Công việc thực hiện:**
  - Chạy lại `.\gradlew.bat clean test` (28/28 tests) và `npm run build`.
  - Gọi kiểm tra API trực tiếp các ca đọc và ca lỗi `400`/`404`/`409` trên `http://localhost:8080`.
  - Kiểm tra bảng `sessions`, `session_extensions` trong MySQL và rà soát giao diện trực tiếp trên trình duyệt (nếu môi trường hỗ trợ).
  - Đọc `sample-agent.diff`, phân loại các lỗi nghiệp vụ/kỹ thuật và ghi phân tích vào `submission.md`.
- **Cách kiểm tra:** Đối chiếu từng đầu mục trong danh sách kiểm thử bắt buộc của 4.1, 4.2, 4.3, 4.4.
- **Điều kiện hoàn thành:** Không có hồi quy, không có test fail, dữ liệu mẫu không bị hỏng.

### Giai đoạn 5 – Handover & Git

- **Mục tiêu:** Rà soát Git tracking, dọn phạm vi file cá nhân nếu an toàn, cập nhật đầy đủ `submission.md` với bằng chứng xác thực.
- **File / module liên quan:** `.gitignore`, `AGENTS.md`, `docs/SPECIFICATION.md`, `docs/IMPLEMENTATION_PLAN.md`, `submission.md`.
- **Công việc thực hiện:**
  - Kiểm tra `git log --oneline --reverse`, `git diff --stat 7c17368 HEAD`, `git ls-files`.
  - Đảm bảo không track `.env`, `build/`, `.gradle/`, `node_modules/`, và loại `.idea/` khỏi Git tracking (giữ nguyên file local).
  - Hoàn thiện `submission.md` phân biệt rõ bằng chứng API trực tiếp, integration test, kiểm tra database, kiểm tra trình duyệt và phần chưa kiểm chứng.
  - Tạo commit tài liệu `docs: complete AI workflow and project handover` (không push khi chưa được yêu cầu).
- **Cách kiểm tra:** Chạy `git status`, `git log --oneline -5`, `git diff --stat`, `git ls-files`.
- **Điều kiện hoàn thành:** Working tree sạch, tài liệu đầy đủ và trung thực 100%.
