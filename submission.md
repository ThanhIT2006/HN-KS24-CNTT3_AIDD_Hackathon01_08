# Phiếu nộp bài – Hackathon 01

## 1. Thông tin dự án

- **Mã đề:** 08
- **Họ và tên:** Nguyễn Ngọc Thanh
- **Lớp:** K24-CNTT3
- **Repository:** `ThanhIT2006/HN-KS24-CNTT3_AIDD_Hackathon01_08`
- **Dự án:** TutorHub (`tutorhub-sessions`) – quản lý lịch học gia sư, phụ phí gia hạn, điểm thưởng và báo cáo.
- **Công nghệ:** Spring Boot 3.3.5, Java toolchain 17, Gradle 8.10.2, MySQL, React 18, Vite 5.

## 2. Cấu trúc và tài liệu

| Đường dẫn | Mục đích |
|---|---|
| `AGENTS.md` | Kiến trúc, quy ước mã nguồn, nghiệp vụ, kiểm thử và bảo mật của dự án. |
| `tutorhub-sessions/docs/SPECIFICATION.md` | Đặc tả API, quy tắc nghiệp vụ, trường hợp biên, quyết định `actualHours` và phạm vi ngoài đề. |
| `tutorhub-sessions/docs/IMPLEMENTATION_PLAN.md` | Các giai đoạn triển khai, module liên quan, phương pháp kiểm tra và tiêu chí nghiệm thu. |
| `tutorhub-sessions/backend/` | REST API, nghiệp vụ, persistence và integration tests. |
| `tutorhub-sessions/frontend/` | Giao diện React và lớp gọi API. |
| `tutorhub-sessions/database/init.sql` | Schema và dữ liệu khởi tạo MySQL. |
| `sample-agent.diff` | Diff mẫu dùng cho phần phản biện mã nguồn. |

## 3. Chức năng

### 3.1. Danh sách và xác nhận buổi học

- `GET /api/sessions` sắp xếp `sessionDate DESC, startTime ASC, id ASC`, hỗ trợ lọc `studentId` và `status`.
- `PATCH /api/sessions/{id}/confirm` chỉ xác nhận buổi `PENDING` có ngày từ `TODAY` trở đi.
- Frontend cung cấp bộ lọc học viên/trạng thái và thao tác xác nhận.

### 3.2. Gia hạn và lịch sử

- `POST /api/sessions/{id}/extend` nhận `extraHours` là số nguyên `1` hoặc `2`.
- Phụ phí được tính theo giờ bắt đầu: trước `18:00` tính 100%, từ `18:00` tính 150%.
- Giữ nguyên `price`, cộng phí vào `extensionFee`, giới hạn tối đa hai lần gia hạn và giờ kết thúc không quá `21:00`.
- Lịch sử được lưu trong `session_extensions`, truy vấn qua `GET /api/sessions/{id}/extensions`.

### 3.3. Hoàn thành và báo cáo

- `POST /api/sessions/{id}/complete` tính tiền thực trả, điểm sử dụng và điểm tích lũy theo quy tắc 30%.
- `actualHours` mặc định bằng `hours`, có thể thấp hơn nhưng không nhỏ hơn 1; việc kết thúc sớm không làm giảm số tiền phải trả.
- `GET /api/reports/sessions?from=YYYY-MM-DD&to=YYYY-MM-DD` thống kê buổi hoàn thành, buổi hủy, tỷ lệ hủy và doanh thu.
- Chi tiết quy tắc và trường hợp biên được quy định trong `SPECIFICATION.md`.

## 4. Kiểm thử và xây dựng

### 4.1. Backend

**Lệnh:** `.\gradlew.bat clean test` tại `tutorhub-sessions/backend/`.

**Kết quả chạy ngày 2026-12-18:** `BUILD SUCCESSFUL`; 28 tests, 0 failures, 0 errors, 0 skipped. Kết quả được tổng hợp từ ba JUnit XML reports. Integration tests sử dụng Spring Boot, MockMvc và datasource cấu hình cho môi trường kiểm thử.

Các nhóm test bao phủ:

- Danh sách, bộ lọc, thứ tự và xác nhận buổi học.
- Kiểm tra đầu vào gia hạn, tính phí theo khung giờ, giới hạn, lịch sử và rollback.
- Hoàn thành buổi, điểm thưởng, `actualHours`, rollback và báo cáo.

### 4.2. Frontend

**Lệnh:** `npm run build` tại `tutorhub-sessions/frontend/`.

**Kết quả chạy ngày 2026-12-18:** thành công, Vite 5.4.21, 32 modules transformed, exit code 0.

### 4.3. Kiểm tra thủ công

| Hạng mục | Trạng thái | Ghi chú |
|---|---|---|
| Gọi API trực tiếp và kiểm tra phản hồi HTTP | NOT VERIFIED | Không thực hiện trong lần xác nhận hiện tại. |
| Gọi API qua Vite proxy | NOT VERIFIED | Chưa xác minh trực tiếp trong lần xác nhận hiện tại. |
| Kiểm tra schema bằng `SHOW TABLES`/`DESCRIBE` | NOT VERIFIED | Không chạy truy vấn thủ công; kết quả integration tests không thay thế bước này. |
| Browser: bộ lọc, xác nhận, gia hạn, lịch sử sau refresh, hoàn thành, điểm thưởng và báo cáo | NOT VERIFIED | Chưa thực hiện kiểm thử tương tác trên browser. |

## 5. Quyết định nghiệp vụ `actualHours`

- **Tình huống:** Buổi học kết thúc sớm hơn số giờ đã đặt.
- **Quyết định:** Ghi nhận số giờ thực dạy vào `actualHours`, nhưng vẫn thu đủ `price + extensionFee`.
- **Lý do:** Thời lượng đặt trước giữ chỗ trong lịch của gia sư; kết thúc sớm không tự thay đổi giá đã xác lập.
- **Quy tắc:** `actualHours` mặc định bằng `session.hours`, giá trị hợp lệ từ 1 đến `session.hours`; `hours`, `price` và `extensionFee` không thay đổi khi hoàn thành.
- **Kiểm thử:** `completeSession_shortenedActualHoursRules` trong `SessionCompletionAndReportIntegrationTest`.

## 6. Phản biện diff mẫu

Đối chiếu `sample-agent.diff` với yêu cầu 4.1 và 4.2:

| # | Mức độ | Vị trí | Vấn đề và tác động | Hướng xử lý |
|---|---|---|---|---|
| 1 | Cao | `SessionService.confirmSession` (dòng 288–295); `SessionController` (dòng 36). | Không kiểm tra `PENDING` và dùng `POST` thay vì `PATCH`; có thể xác nhận lại buổi đã xác nhận hoặc chuyển buổi đã hủy sang trạng thái xác nhận. | Kiểm tra trạng thái trước khi cập nhật và dùng `PATCH /{id}/confirm`. |
| 2 | Cao | `SessionService.calculateExtraHoursFee` (dòng 224). | Chia số nguyên phần trăm trước khi nhân hourly rate khiến mức 150% bị tính thành 100%; ví dụ 180.000 VND/giờ từ 18:00 bị thiếu phụ phí. | Nhân rate với phần trăm bằng kiểu số đủ rộng trước khi chia cho 100. |
| 3 | Cao | `SessionService.extendSession` (dòng 315). | Điều kiện `!newEndTime.isBefore(CLOSING_TIME)` từ chối buổi kết thúc đúng 21:00; phép cộng `LocalTime` có thể quay vòng qua nửa đêm. | So sánh giờ kết thúc tính theo giờ nguyên với giới hạn 21:00. |
| 4 | Trung bình | `ExtendSessionRequest` (dòng 58); `SessionExtension` (dòng 100); `SessionService` (dòng 247 và phần gia hạn). | DTO nhận số nguyên trực tiếp có thể bị ép kiểu số thập phân; lịch sử chỉ lưu ngày; thiếu khóa ghi và giới hạn độ dài `studentId` gây nguy cơ tranh chấp cập nhật hoặc từ chối ID hợp lệ dài. | Kiểm tra JSON bằng `JsonNode`, lưu `createdAt`, khóa bản ghi khi ghi và parse ID số nguyên dương không giới hạn tùy tiện. |

## 7. Git và cấu hình

- Commit starter `7c17368` và các commit chức năng 4.1–4.3 được giữ trong lịch sử; không rewrite lịch sử.
- Nhánh hiện tại có các commit local chưa push so với `origin/master`; không thực hiện push.
- Working tree sạch sau khi hoàn tất cập nhật tài liệu.
- `.env`, `.idea/`, `*.iml`, `backend/build/`, `backend/.gradle/`, `frontend/node_modules/` và `frontend/dist/` không được theo dõi bởi Git.
- `application.properties` lấy `DB_USERNAME` và `DB_PASSWORD` từ biến môi trường hoặc `.env` bị ignore. Một credential literal có trong commit lịch sử; cần rotate trước khi publish/push. Không ghi giá trị credential vào tài liệu.

## 8. Checklist nghiệm thu

| Yêu cầu | Trạng thái | Căn cứ |
|---|---|---|
| Danh sách, bộ lọc và xác nhận buổi học – 4.1 | PASS | Integration tests; tổng hợp trong 28 test backend. |
| Gia hạn, phụ phí và lịch sử – 4.2 | PASS | Integration tests; tổng hợp trong 28 test backend. |
| Hoàn thành, điểm thưởng, `actualHours` và báo cáo – 4.3 | PASS | Integration tests; tổng hợp trong 28 test backend. |
| Phản biện diff mẫu – 4.4 | PASS | Bảng phân tích tại mục 6. |
| Backend clean test | PASS | 28 tests, 0 failures, 0 errors, 0 skipped; BUILD SUCCESSFUL. |
| Frontend production build | PASS | Vite build thành công, 32 modules transformed. |
| API trực tiếp và proxy | NOT VERIFIED | Chưa gọi thủ công trong lần xác nhận hiện tại. |
| Kiểm tra schema MySQL thủ công | NOT VERIFIED | Chưa chạy `SHOW TABLES`/`DESCRIBE`. |
| Kiểm thử tương tác trên browser | NOT VERIFIED | Chưa kiểm tra các luồng giao diện trực tiếp. |
| Git working tree và file loại trừ | PASS | Working tree sạch; file cấu hình cục bộ và build outputs bị ignore. |
| Xử lý credential trong toàn bộ lịch sử Git | PARTIAL | Cấu hình hiện tại dùng biến môi trường; credential lịch sử cần rotate trước khi publish. |

## 9. Kết luận

Các chức năng 4.1–4.3, integration tests, frontend build và tài liệu đặc tả đã sẵn sàng nghiệm thu theo bằng chứng nêu trên. Kiểm thử browser, API trực tiếp và kiểm tra schema thủ công vẫn chưa được xác minh. Cần rotate credential lịch sử trước khi công khai hoặc đẩy repository lên remote.
