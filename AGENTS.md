# AGENTS.md – Quy ước phát triển dự án TutorHub

Tài liệu này quy định kiến trúc, công nghệ, chuẩn mã nguồn, quy tắc nghiệp vụ và nguyên tắc làm việc bắt buộc cho các AI Agent và lập trình viên tham gia phát triển dự án **TutorHub**.

---

## 1. Project Overview

- **Tên dự án:** TutorHub (`tutorhub-sessions`) – Hệ thống quản lý buổi học gia sư.
- **Mục tiêu:** Quản lý đặt lịch buổi học, xác nhận buổi học, gia hạn thêm giờ có tính phí theo khung giờ, hoàn thành buổi học với thanh toán bằng điểm thưởng và thống kê báo cáo doanh thu / tỷ lệ hủy.
- **Cấu trúc thư mục chính (từ gốc repository `starter-kit/`):**
  - `tutorhub-sessions/backend/` – Backend REST API (Spring Boot + Spring Data JPA + MySQL), gồm:
    - `src/main/java/com/tutorhub/config/` – Cấu hình CORS (`CorsConfig.java`).
    - `src/main/java/com/tutorhub/controller/` – REST Controllers (`HealthController`, `SessionController`, `StudentController`, `TutorController`, `ReportController`).
    - `src/main/java/com/tutorhub/dto/` – Request/Response DTOs và `ApiErrorResponse`.
    - `src/main/java/com/tutorhub/exception/` – `ApiException` và `GlobalExceptionHandler`.
    - `src/main/java/com/tutorhub/model/` – JPA Entities (`Tutor`, `Student`, `TutoringSession`, `SessionExtension`) và Enums (`Subject`, `SessionStatus`).
    - `src/main/java/com/tutorhub/repository/` – Spring Data JPA Repositories.
    - `src/main/java/com/tutorhub/service/` – Xử lý logic nghiệp vụ (`SessionService`).
    - `src/main/resources/application.properties` – Cấu hình port `8080`, datasource, JPA `ddl-auto=update`, import `.env`.
    - `src/test/java/com/tutorhub/` – Integration tests (`SessionApiIntegrationTest`, `SessionExtensionIntegrationTest`, `SessionCompletionAndReportIntegrationTest`).
  - `tutorhub-sessions/frontend/` – Frontend SPA (React + Vite), proxy `/api` tới `http://localhost:8080` qua `vite.config.js`:
    - `src/api/sessionsApi.js` – Tầng gọi HTTP API tập trung.
    - `src/App.jsx` – Giao diện quản lý buổi học, bộ lọc, modal xác nhận/thêm giờ/lịch sử/hoàn thành và khu vực báo cáo.
    - `src/styles.css` – Stylesheet chung.
  - `tutorhub-sessions/database/init.sql` – Script khởi tạo schema và dữ liệu mẫu MySQL.
  - `tutorhub-sessions/docs/` – Tài liệu đặc tả nghiệp vụ (`SPECIFICATION.md`) và kế hoạch triển khai (`IMPLEMENTATION_PLAN.md`).
  - `submission.md` – Phiếu nộp bài và tổng hợp bằng chứng bàn giao.
  - `sample-agent.diff` – Đoạn diff mẫu phục vụ phản biện mã agent (mục 4.4).

---

## 2. Technology Stack

Các công nghệ và phiên bản xác nhận trực tiếp từ repository và môi trường chạy:

- **Backend:**
  - Java toolchain `17` (khai báo trong `build.gradle`; JDK môi trường hiện tại `21.0.12`)
  - Gradle Wrapper `8.10.2`
  - Spring Boot `3.3.5` (`spring-boot-starter-web`, `spring-boot-starter-data-jpa`, `spring-boot-starter-test`)
  - Spring Dependency Management `1.1.6`
  - MySQL Connector/J (`com.mysql:mysql-connector-j`)
- **Database:**
  - MySQL Server `8.0.46` (`tutorhub_db`)
  - Schema migration bằng Hibernate `spring.jpa.hibernate.ddl-auto=update` kết hợp chuẩn DDL trong `database/init.sql`
- **Frontend:**
  - React `^18.3.1`, React DOM `^18.3.1`
  - Vite `^5.4.10` (`@vitejs/plugin-react` `^4.3.3`)
  - Node.js `v24.22.1`, npm `11.19.1`

---

## 3. Project Structure

- `tutorhub-sessions/backend/src/main/java/com/tutorhub/`: REST controllers, DTOs, exceptions, JPA models, repositories, and `SessionService`.
- `tutorhub-sessions/backend/src/test/java/com/tutorhub/`: Spring Boot integration tests using MockMvc and the configured MySQL database.
- `tutorhub-sessions/frontend/src/`: React SPA; `api/sessionsApi.js` owns HTTP requests, `App.jsx` owns page behavior, and `styles.css` owns shared styling.
- `tutorhub-sessions/database/init.sql`: MySQL schema and sample data.
- `tutorhub-sessions/docs/`: business specification and implementation/verification plan.
- Repository root: `AGENTS.md`, `submission.md`, and `sample-agent.diff`.

## 4. Coding Conventions

- Use meaningful English names: Java classes/enums in `PascalCase`, methods/variables in `camelCase`, and MySQL tables/columns in `snake_case`.
- Keep Java classes in their existing layers: `controller`, `service`, `repository`, `model`, `dto`, `exception`, and `config`.
- Prefer the existing service/repository methods and established DTO/error patterns over duplicate logic.
- Keep changes within the requested scope; do not change API contracts or stable schema without an explicit requirement.

## 5. Backend Conventions

- `SessionService` owns business validation and all price, fee, point, and report calculations; never trust calculated values supplied by the frontend.
- Keep multi-record writes transactional. `extendSession` and `completeSession` must lock the session and affected student with `PESSIMISTIC_WRITE`.
- For integer JSON inputs where decimals or strings must be rejected, retain `JsonNode` validation using `isIntegralNumber()` and `canConvertToInt()`; do not rely on Jackson coercion into an integer field.
- Convert expected business failures to `ApiException` with the appropriate HTTP status; do not hide unexpected failures behind success-shaped responses.

## 6. Frontend Conventions

- Render API data and route all HTTP calls through `frontend/src/api/sessionsApi.js`.
- Preserve backend session ordering; do not independently sort the list in React.
- Each mutating or report-fetch operation must expose loading state, prevent duplicate submissions, and show useful backend error text.
- Keep current endpoint paths, methods, and JSON payload shapes aligned with the backend controllers.

## 7. Database Conventions

- Use MySQL and the existing JPA entity/repository model; keep `database/init.sql` aligned with persistent entity fields and constraints.
- Store VND amounts and reward points as integers. `SessionExtension.createdAt` is a timestamp and extension history is ordered by `createdAt ASC, id ASC`.
- Keep schema changes backward-compatible where possible; do not delete or rewrite sample data to make a test pass.
- Credentials belong in the ignored `tutorhub-sessions/.env` or process environment, never in tracked configuration or commits.

## 8. API Conventions

- Keep REST resources under `/api/sessions`, `/api/students`, `/api/tutors`, and `/api/reports/sessions`.
- Return validation, missing-resource, and business-state errors as JSON `{"error": "<message>"}` with HTTP `400`, `404`, and `409`, respectively.
- Parse external dates strictly as `YYYY-MM-DD`; validate required query parameters in the service so malformed inputs do not become HTTP `500`.
- Preserve established API methods and request/response shapes unless the task specifically changes the contract.

## 9. Business Rules

- **Quy ước nền:**
  - Ngày hệ thống `TODAY` cấu hình qua biến `TUTORHUB_TODAY` trong `.env` (mặc định `2026-12-23`, thứ Tư). Không dùng ngày đồng hồ hệ thống.
  - Trạng thái buổi học: `PENDING`, `CONFIRMED`, `COMPLETED`, `CANCELLED`.
  - Giờ hoạt động trung tâm: `08:00` – `21:00`; giờ bắt đầu là giờ tròn (`HH:00`).
  - Khi đặt mới: thời lượng `1–3` giờ. Mỗi gia sư và mỗi học viên tối đa `1` buổi/ngày (loại trừ `CANCELLED`).
  - Hạn mức giờ tuần (`weeklyHourLimit`) tính theo tuần Thứ Hai – Chủ Nhật; `CANCELLED` không tính vào giới hạn tuần.
  - Tiền lưu số nguyên VND; điểm thưởng lưu số nguyên (`1 điểm = 1.000 VND`).
- **Mục 4.1 – Thứ tự, lọc học viên & xác nhận buổi:**
  - `GET /api/sessions`: luôn sắp xếp `sessionDate DESC, startTime ASC, id ASC`.
  - Hỗ trợ `studentId` (phải là số nguyên dương → `400` nếu sai, `404` nếu không tồn tại) và kết hợp với `status`.
  - `PATCH /api/sessions/{id}/confirm`: chỉ xác nhận `PENDING` với `sessionDate >= TODAY` (không tồn tại → `404`, trạng thái khác hoặc quá khứ → `409`).
- **Mục 4.2 – Thêm giờ & lịch sử:**
  - `POST /api/sessions/{id}/extend`: `extraHours` chỉ nhận `1` hoặc `2` (`400` nếu sai). Chỉ áp dụng cho `PENDING`/`CONFIRMED` với `sessionDate >= TODAY`, tối đa `2` lần thêm giờ/buổi, giờ kết thúc mới `<= 21:00` (được vượt quá 3 giờ), tổng giờ tuần không vượt `weeklyHourLimit`.
  - Phí thêm tính từng giờ bắt đầu: `< 18:00` là `100%` `hourlyRate`, `>= 18:00` là `150%` `hourlyRate`. Giữ nguyên `price` gốc, cộng dồn vào `extensionFee`.
  - Lưu đồng thời 1 bản ghi vào `session_extensions` và cập nhật `sessions`; truy vấn lịch sử qua `GET /api/sessions/{id}/extensions` theo `createdAt ASC, id ASC`.
- **Mục 4.3 – Hoàn thành, điểm thưởng, `actualHours` & báo cáo:**
  - `POST /api/sessions/{id}/complete`: chỉ áp dụng cho `CONFIRMED` với `sessionDate <= TODAY`.
  - `totalAmount = price + extensionFee`; `pointsUsed` không âm, tối đa `floor(totalAmount * 30 / 100 / 1000)` và `<= student.points` (vượt → `409`).
  - `paidAmount = totalAmount - pointsUsed * 1000`; `pointsEarned = floor(paidAmount / 10000)`; `newStudentPoints = oldStudentPoints - pointsUsed + pointsEarned`.
  - `actualHours`: mặc định bằng `session.hours`, chấp nhận `1..session.hours`; buổi bị rút ngắn vẫn thanh toán đủ `totalAmount` và lưu `actual_hours`.
  - Sau khi `COMPLETED`: khóa mọi thao tác xác nhận, thêm giờ, hoàn thành lại (`409`).
  - `GET /api/reports/sessions?from=YYYY-MM-DD&to=YYYY-MM-DD`: bắt buộc đủ `from`, `to` đúng định dạng và `from <= to` (`400` nếu sai). Chỉ thống kê `COMPLETED` và `CANCELLED` trong `[from, to]`; `cancelRate` làm tròn `HALF_UP` (0% nếu không có buổi); `revenue = SUM(paidAmount)` của `COMPLETED`.

---

## 10. AI Agent Rules

Mọi AI Agent làm việc trên repository này phải tuân thủ:

1. Đọc `AGENTS.md` trước khi bắt đầu bất kỳ thay đổi nào.
2. Đọc `tutorhub-sessions/docs/SPECIFICATION.md` trước khi sửa hoặc bổ sung quy tắc nghiệp vụ.
3. Xác định rõ phạm vi file cần sửa; không sửa ngoài phạm vi được giao.
4. Không tự ý thay đổi contract API hiện có hoặc schema đang chạy ổn định nếu yêu cầu không đề cập.
5. Không xóa hoặc làm hỏng các test đang có; mọi nghiệp vụ mới phải có test kiểm chứng tương ứng.
6. Sau khi sửa Backend, chạy `.\gradlew.bat clean test` tại `tutorhub-sessions/backend/`.
7. Sau khi sửa Frontend, chạy `npm run build` tại `tutorhub-sessions/frontend/`.
8. Chỉ báo cáo những gì đã thực sự chạy và quan sát được; không tự tạo log/response hoặc đánh dấu PASS khi chưa kiểm chứng.

---

## 11. Testing Requirements

- Backend changes require `.\gradlew.bat clean test` from `tutorhub-sessions/backend/`.
- Frontend changes require `npm run build` from `tutorhub-sessions/frontend/`.
- Add or update integration tests for new business behavior and edge cases; do not remove or weaken existing tests.
- Report only commands and outcomes actually observed. Mark browser/API/database checks separately from automated test evidence.

## 12. Git and Security Rules

- Không thay đổi `TUTORHUB_TODAY=2026-12-23` trong `.env`.
- Không commit `.env`, thông tin mật khẩu/token thật, `backend/build/`, `backend/.gradle/`, `frontend/node_modules/`, `frontend/dist/`, hoặc file cấu hình IDE cá nhân (`.idea/`).
- Không sửa dữ liệu mẫu hoặc xóa dữ liệu MySQL chỉ để phục vụ minh họa.
- Không `git commit --amend`, `git rebase` hoặc viết lại lịch sử commit cũ.
- Không `git push` lên remote khi chưa có yêu cầu trực tiếp từ người dùng.
