# Kế hoạch triển khai TutorHub (Implementation Plan)

> Đây là kế hoạch và bản đối chiếu bàn giao được hoàn thiện sau khi tiếp quản repository, không khẳng định các bước chuẩn bị/QA đã được thực hiện tuần tự như dưới đây. Tiến độ có thể xác minh từ Git: `7c17368` (starter), `0840c16` (4.1), `64b15ec` (4.2), `5c9386d` (4.3), `5add968` (tài liệu bàn giao). Các bước bên dưới mô tả phạm vi triển khai và cách kiểm chứng; kết quả thực tế của lượt tiếp quản được ghi trong `submission.md`.

## 1. Project Preparation

| Mục tiêu | File/module | Công việc | Cách kiểm tra | Điều kiện hoàn thành |
|---|---|---|---|---|
| Xác định trạng thái được tiếp quản mà không làm mất công việc trước đó. | Git history/status, `.gitignore`, các file backend/frontend và docs. | Ghi nhận commit starter và các commit 4.1–4.3; kiểm tra staged/unstaged changes, tracked credentials/build outputs, và tài liệu/diff mẫu hiện có trước khi sửa. | `git status`, `git log --oneline --reverse`, `git diff`, `git ls-files`, đọc các tài liệu và cấu hình. | Phạm vi thay đổi, nguồn gốc file và phần chưa kiểm chứng được ghi rõ; không reset hoặc rewrite lịch sử. |
| Nắm yêu cầu nghiệp vụ và môi trường chạy. | `AGENTS.md`, `docs/SPECIFICATION.md`, `.env.example`, `database/init.sql`, `backend/`, `frontend/`. | Đối chiếu API, rule, toolchain và cấu hình; giữ `TUTORHUB_TODAY=2026-12-23`. | Kiểm tra cấu hình và source; không đọc/ghi credential vào bằng chứng. | Có thể xác định đúng lệnh kiểm thử và các quyết định nghiệp vụ trước khi sửa. |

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
- **Cách kiểm tra:** Đối chiếu từng đầu mục trong danh sách kiểm thử bắt buộc của 4.1, 4.2, 4.3, 4.4; phân biệt test tự động, gọi API trực tiếp, kiểm tra MySQL và browser.
- **Điều kiện hoàn thành:** Test/build có kết quả chạy mới; các kiểm tra thủ công chưa chạy được được ghi `CHƯA KIỂM CHỨNG`, không suy diễn thành PASS.

### Giai đoạn 5 – Handover & Git

- **Mục tiêu:** Rà soát Git tracking, dọn phạm vi file cá nhân nếu an toàn, cập nhật đầy đủ `submission.md` với bằng chứng xác thực.
- **File / module liên quan:** `.gitignore`, `AGENTS.md`, `docs/SPECIFICATION.md`, `docs/IMPLEMENTATION_PLAN.md`, `submission.md`.
- **Công việc thực hiện:**
  - Kiểm tra `git log --oneline --reverse`, `git diff --stat 7c17368 HEAD`, `git ls-files`.
  - Đảm bảo không track `.env`, `build/`, `.gradle/`, `node_modules/`, và loại `.idea/` khỏi Git tracking (giữ nguyên file local).
  - Hoàn thiện `submission.md` phân biệt rõ bằng chứng API trực tiếp, integration test, kiểm tra database, kiểm tra trình duyệt và phần chưa kiểm chứng.
  - Commit tài liệu thành commit riêng chỉ sau khi đối chiếu nội dung và bằng chứng; không push khi chưa được yêu cầu. Commit bàn giao đã có trong lịch sử là `5add968 docs: complete AI workflow and project handover`; các cập nhật tiếp theo cần ghi nhận bằng commit mới, không amend.
- **Cách kiểm tra:** Chạy `git status`, `git log --oneline -5`, `git diff --stat`, `git diff --cached --stat`, `git ls-files` và `git check-ignore`.
- **Điều kiện hoàn thành:** Working tree sạch sau khi các thay đổi đã được rà soát/commit hoặc phần còn lại được giải thích; không track `.env`, credentials hoặc build outputs.
