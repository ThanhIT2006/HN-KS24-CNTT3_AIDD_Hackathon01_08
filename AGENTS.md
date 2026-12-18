# AGENTS.md – Quy ước phát triển dự án TutorHub

Tài liệu này quy định kiến trúc, công nghệ, chuẩn mã nguồn, quy tắc nghiệp vụ và nguyên tắc làm việc bắt buộc cho các AI Agent và lập trình viên tham gia phát triển dự án **TutorHub**.

---

## 1. Tổng quan dự án

- **Tên dự án:** TutorHub (`tutorhub-sessions`) – Hệ thống quản lý buổi học gia sư.
- **Mục tiêu:** Quản lý đặt lịch buổi học, xác nhận buổi học, gia hạn thêm giờ có tính phí theo khung giờ, hoàn thành buổi học với thanh toán bằng điểm thưởng và thống kê báo cáo doanh thu / tỷ lệ hủy.
- **Gốc repository:** `starter-kit/`; cấu trúc chi tiết được mô tả tại mục 3.

---

## 2. Công nghệ sử dụng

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

## 3. Cấu trúc dự án

- `tutorhub-sessions/backend/src/main/java/com/tutorhub/config/`: cấu hình CORS.
- `tutorhub-sessions/backend/src/main/java/com/tutorhub/controller/`: REST controllers cho health, sessions, students, tutors và reports.
- `tutorhub-sessions/backend/src/main/java/com/tutorhub/dto/`: request/response DTOs và `ApiErrorResponse`.
- `tutorhub-sessions/backend/src/main/java/com/tutorhub/exception/`: `ApiException` và `GlobalExceptionHandler`.
- `tutorhub-sessions/backend/src/main/java/com/tutorhub/model/`: JPA entities `Tutor`, `Student`, `TutoringSession`, `SessionExtension` và enums.
- `tutorhub-sessions/backend/src/main/java/com/tutorhub/repository/`: Spring Data JPA repositories.
- `tutorhub-sessions/backend/src/main/java/com/tutorhub/service/`: nghiệp vụ tập trung tại `SessionService`.
- `tutorhub-sessions/backend/src/main/resources/`: cấu hình ứng dụng, port `8080`, datasource và JPA `ddl-auto=update`.
- `tutorhub-sessions/backend/src/test/java/com/tutorhub/`: Spring Boot integration tests với MockMvc.
- `tutorhub-sessions/frontend/src/`: React SPA; `api/sessionsApi.js` tập trung HTTP requests, `App.jsx` quản lý giao diện, `styles.css` định nghĩa kiểu hiển thị.
- `tutorhub-sessions/database/init.sql`: schema và dữ liệu khởi tạo MySQL.
- `tutorhub-sessions/docs/`: đặc tả nghiệp vụ và kế hoạch triển khai/kiểm chứng.
- Thư mục gốc: `AGENTS.md`, `submission.md` và `sample-agent.diff`.

## 4. Quy ước mã nguồn

- Đặt tên có nghĩa bằng tiếng Anh: Java classes/enums dùng `PascalCase`, methods/variables dùng `camelCase`, MySQL tables/columns dùng `snake_case`.
- Đặt Java classes đúng các tầng hiện có: `controller`, `service`, `repository`, `model`, `dto`, `exception`, `config`.
- Ưu tiên tái sử dụng service, repository, DTO và định dạng lỗi hiện có; tránh nhân đôi logic.
- Giữ thay đổi trong phạm vi yêu cầu; không đổi API contract hoặc schema ổn định nếu chưa được yêu cầu.

## 5. Quy ước Backend

- `SessionService` chịu trách nhiệm kiểm tra nghiệp vụ và tính giá, phí, điểm, báo cáo; không tin giá trị tính sẵn từ frontend.
- Các thao tác ghi nhiều bản ghi phải có transaction. `extendSession` và `completeSession` khóa session cùng student liên quan bằng `PESSIMISTIC_WRITE`.
- Với JSON integer cần từ chối số thập phân hoặc chuỗi, kiểm tra `JsonNode` bằng `isIntegralNumber()` và `canConvertToInt()`; không dựa vào Jackson coercion.
- Chuyển lỗi nghiệp vụ dự kiến thành `ApiException` với HTTP status phù hợp; không che lỗi bất ngờ bằng response giống thành công.

## 6. Quy ước Frontend

- Hiển thị dữ liệu từ API và thực hiện mọi HTTP call qua `frontend/src/api/sessionsApi.js`.
- Giữ nguyên thứ tự sessions do backend trả về; không tự sắp xếp lại trong React.
- Mỗi thao tác ghi hoặc tải báo cáo phải có loading state, chống gửi lặp và hiển thị thông báo lỗi phù hợp từ backend.
- Giữ endpoint paths, HTTP methods và JSON payload đồng nhất với backend controllers.

## 7. Quy ước Database

- Dùng MySQL và mô hình JPA entity/repository hiện có; giữ `database/init.sql` đồng bộ với fields và constraints.
- Lưu tiền VND và điểm thưởng bằng số nguyên. `SessionExtension.createdAt` là timestamp; lịch sử gia hạn sắp xếp `createdAt ASC, id ASC`.
- Ưu tiên schema changes tương thích ngược; không xóa hoặc sửa dữ liệu mẫu chỉ để làm test thành công.
- Chỉ lưu credentials trong `tutorhub-sessions/.env` đã ignore hoặc process environment; không ghi vào cấu hình được track hay commit.

## 8. Quy ước API

- Đặt REST resources dưới `/api/sessions`, `/api/students`, `/api/tutors` và `/api/reports/sessions`.
- Trả lỗi dữ liệu đầu vào, không tìm thấy tài nguyên và vi phạm nghiệp vụ lần lượt với HTTP `400`, `404`, `409` và JSON `{"error": "<message>"}`.
- Parse ngày đầu vào theo đúng `YYYY-MM-DD`; kiểm tra query parameters bắt buộc ở service để tránh lỗi HTTP `500` do input sai.
- Giữ nguyên API methods và request/response shapes nếu yêu cầu không nêu thay đổi contract.

## 9. Quy tắc nghiệp vụ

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

## 10. Quy tắc làm việc của Agent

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

## 11. Yêu cầu kiểm thử

- Thay đổi Backend yêu cầu chạy `.\gradlew.bat clean test` tại `tutorhub-sessions/backend/`.
- Thay đổi Frontend yêu cầu chạy `npm run build` tại `tutorhub-sessions/frontend/`.
- Thêm hoặc cập nhật integration tests cho nghiệp vụ và trường hợp biên mới; không xóa hoặc làm yếu tests hiện có.
- Chỉ báo cáo lệnh và kết quả đã quan sát; phân biệt kiểm tra browser/API/database với automated tests.

## 12. Quy tắc Git và bảo mật

- Không thay đổi `TUTORHUB_TODAY=2026-12-23` trong `.env`.
- Không commit `.env`, thông tin mật khẩu/token thật, `backend/build/`, `backend/.gradle/`, `frontend/node_modules/`, `frontend/dist/`, hoặc file cấu hình IDE cá nhân (`.idea/`).
- Không sửa dữ liệu mẫu hoặc xóa dữ liệu MySQL chỉ để phục vụ minh họa.
- Không `git commit --amend`, `git rebase` hoặc viết lại lịch sử commit cũ.
- Không `git push` lên remote khi chưa có yêu cầu trực tiếp từ người dùng.
