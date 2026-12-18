# Đặc tả nghiệp vụ TutorHub

## 1. Quy ước hệ thống và ngày làm việc

- Biến môi trường `TUTORHUB_TODAY` trong `.env` (mặc định `2026-12-23`, thứ Tư) là ngày hệ thống chuẩn (`TODAY`) cho mọi kiểm tra nghiệp vụ; không dùng đồng hồ máy chủ thay thế.
- Trung tâm hoạt động từ `08:00` đến `21:00`; giờ bắt đầu buổi học là giờ tròn (`HH:00`).
- Các trạng thái hợp lệ của buổi học: `PENDING`, `CONFIRMED`, `COMPLETED`, `CANCELLED`.
- Khi đặt buổi mới (`POST /api/sessions`), thời lượng từ `1` đến `3` giờ; mỗi gia sư và mỗi học viên tối đa `1` buổi mỗi ngày (không tính buổi `CANCELLED`); hạn mức giờ tuần (`weeklyHourLimit`) tính theo tuần Thứ Hai – Chủ Nhật (không tính buổi `CANCELLED`).
- Tất cả giá trị tiền tệ được tính và lưu bằng số nguyên VND; điểm thưởng là số nguyên (`1 điểm = 1.000 VND`).
- Mọi thao tác thay đổi dữ liệu và kiểm tra nghiệp vụ đều xử lý trong transaction tại Backend; lỗi trả về chuẩn JSON `{"error": "..."}` với HTTP `400` (dữ liệu đầu vào sai), `404` (không tìm thấy tài nguyên) hoặc `409` (vi phạm trạng thái/nghiệp vụ).

---

## 2. Quy tắc nghiệp vụ chi tiết và trường hợp biên

### 2.1. Mục 4.1 – Thứ tự danh sách, lọc học viên và xác nhận buổi

- **Thứ tự danh sách (`GET /api/sessions`):** luôn sắp xếp `session_date DESC, start_time ASC, id ASC` cho mọi chế độ xem (toàn bộ, lọc `status`, lọc `studentId`, kết hợp `studentId` + `status`). Frontend giữ nguyên thứ tự từ Backend.
- **Lọc `studentId`:**
  - Không truyền `studentId`: trả toàn bộ theo bộ lọc còn lại.
  - `studentId` hợp lệ (số nguyên dương tồn tại trong DB): chỉ trả buổi của học viên đó.
  - Biên lỗi: `0`, `-1`, số thập phân (`1.5`), chuỗi không phải số (`abc`) → HTTP `400`; ID nguyên dương không tồn tại → HTTP `404`.
- **Xác nhận buổi (`PATCH /api/sessions/{id}/confirm`):**
  - Không tồn tại ID → HTTP `404`.
  - Chỉ xác nhận buổi `PENDING` có `sessionDate >= TODAY`.
  - Biên lỗi: trạng thái `CONFIRMED`, `COMPLETED`, `CANCELLED` → HTTP `409`; `sessionDate < TODAY` → HTTP `409`.
  - Không thay đổi `price`, `hours`, `extensionFee`, `sessionDate`, `startTime`.

### 2.2. Mục 4.2 – Thêm giờ có tính phí và lịch sử MySQL

- **API:** `POST /api/sessions/{id}/extend` với `{"extraHours": 1 | 2}` và `GET /api/sessions/{id}/extensions`.
- **Biên đầu vào `extraHours`:** chỉ nhận số nguyên `1` hoặc `2`; thiếu trường, `0`, số âm, `>= 3`, số thập phân (`1.5`), chuỗi (`"1"`, `"abc"`) → HTTP `400`.
- **Điều kiện nghiệp vụ:**
  - Buổi không tồn tại → HTTP `404`.
  - Trạng thái `COMPLETED` hoặc `CANCELLED` → HTTP `409`; `sessionDate < TODAY` → HTTP `409`.
  - Tối đa `2` lần thêm giờ mỗi buổi (tính theo số lần, không tính theo tổng giờ; lần thứ 3 → HTTP `409`).
  - Giờ kết thúc mới `<= 21:00` (cho phép kết thúc đúng `21:00` và tổng thời lượng > 3 giờ; vượt `21:00` → HTTP `409`).
  - Tổng giờ trong tuần Thứ Hai – Chủ Nhật chứa `sessionDate` (gồm `PENDING`, `CONFIRMED`, `COMPLETED`, gồm giờ đã thêm trước đó, loại trừ `CANCELLED`) + `extraHours <= weeklyHourLimit` (vượt → HTTP `409`).
- **Tính phí và lưu lịch sử:**
  - Tính riêng từng giờ thêm theo giờ bắt đầu: `< 18:00` tính `100%` `hourlyRate`, `>= 18:00` tính `150%` `hourlyRate` bằng số nguyên VND.
  - Giữ nguyên `price`, cộng dồn phí mới vào `extensionFee`, tăng `hours` và `extensionCount`.
  - Lưu 1 bản ghi lịch sử vào `session_extensions` (`old_end_time`, `new_end_time`, `extra_hours`, `fee`, `created_at`) trong cùng transaction kèm khóa `PESSIMISTIC_WRITE`.

### 2.3. Mục 4.3 – Hoàn thành buổi, tích điểm và báo cáo

- **Hoàn thành buổi (`POST /api/sessions/{id}/complete`):**
  - Chỉ cho phép buổi `CONFIRMED` với `sessionDate <= TODAY` (`PENDING`, `COMPLETED`, `CANCELLED`, hoặc `sessionDate > TODAY` → HTTP `409`; không tồn tại → HTTP `404`).
  - `pointsUsed` không bắt buộc (mặc định `0`); âm, thập phân, chuỗi không hợp lệ → HTTP `400`.
  - `totalAmount = price + extensionFee`; `maxPointsAllowed = floor(totalAmount * 30 / 100 / 1000)`. Nếu `pointsUsed > maxPointsAllowed` hoặc `pointsUsed > student.points` → HTTP `409`.
  - `paidAmount = totalAmount - pointsUsed * 1000`; `pointsEarned = floor(paidAmount / 10000)`; `newStudentPoints = oldStudentPoints - pointsUsed + pointsEarned`.
  - Lưu `status = COMPLETED`, `pointsUsed`, `paidAmount`, `pointsEarned`, `completedDate = TODAY`, `actualHours` và cập nhật `student.points` trong cùng transaction với khóa `PESSIMISTIC_WRITE`. Sau khi `COMPLETED`, khóa mọi thao tác xác nhận, thêm giờ, hoàn thành lại.
- **Báo cáo (`GET /api/reports/sessions?from=YYYY-MM-DD&to=YYYY-MM-DD`):**
  - Bắt buộc đủ `from`, `to` đúng định dạng `YYYY-MM-DD`, ngày hợp lệ và `from <= to` (vi phạm → HTTP `400`).
  - Chỉ thống kê các buổi có `sessionDate` thuộc `[from, to]` với trạng thái `COMPLETED` và `CANCELLED` (bỏ qua `PENDING`, `CONFIRMED`).
  - `cancelRate = round_half_up(cancelledCount * 100 / (completedCount + cancelledCount))` (trả `0` nếu mẫu số bằng `0`).
  - `revenue = SUM(paidAmount)` của các buổi `COMPLETED`.

---

## 3. Quyết định nghiệp vụ: Trường hợp buổi học bị rút ngắn do gia sư (Mục 4.3 – Phần II)

### 3.1. Câu hỏi nghiệp vụ

Khi một buổi học đã được đặt và xác nhận (`CONFIRMED`) với tổng thời lượng `hours` (ví dụ 2 giờ từ `09:00` đến `11:00`), nhưng thực tế gia sư kết thúc sớm hơn thời gian dự kiến (ví dụ chỉ dạy 1 giờ từ `09:00` đến `10:00`), hệ thống cần xử lý:

1. Học phí thanh toán giữ nguyên theo giá đã đặt hay tính giảm theo số giờ thực tế?
2. Có ghi nhận lại số giờ thực tế đã dạy hay không?

### 3.2. Quyết định đã chọn

**Học viên vẫn thanh toán đầy đủ giá trị buổi học đã đặt (`price + extensionFee`), kể cả khi gia sư kết thúc sớm hơn thời gian dự kiến; đồng thời hệ thống lưu `actualHours` để ghi nhận thời lượng thực dạy.**

### 3.3. Lý do

1. Buổi học đã được đặt và giữ chỗ trước cho gia sư và học viên.
2. Gia sư đã dành khung thời gian đó cho lịch học đã cam kết.
3. Việc kết thúc sớm không tự động làm thay đổi hợp đồng giá của buổi học.
4. Tránh làm sai lệch `price` và `extensionFee` đã được xác lập ở các nghiệp vụ đặt buổi (4.1) và thêm giờ (4.2).

### 3.4. Quy tắc triển khai

- Trong yêu cầu hoàn thành buổi (`POST /api/sessions/{id}/complete`), bổ sung trường tùy chọn `actualHours` (số nguyên dương):
  - Nếu không truyền `actualHours`, mặc định bằng tổng `hours` hiện tại của buổi học.
  - Nếu truyền `actualHours <= 0`, số thập phân, chuỗi không hợp lệ hoặc `actualHours > session.hours` → trả HTTP `400`.
- Lưu `actualHours` vào cột `actual_hours` của bảng `sessions`.
- Giữ nguyên `hours`, `price` và `extensionFee`.
- Tổng tiền thanh toán vẫn là `totalAmount = price + extensionFee`.
- Điểm sử dụng (`pointsUsed`), tiền thực trả (`paidAmount = totalAmount - pointsUsed * 1000`) và điểm thưởng (`pointsEarned = floor(paidAmount / 10000)`) tính trên `paidAmount` bình thường.

### 3.5. Ca kiểm thử minh họa

- **Ngữ cảnh:** Buổi đặt `09:00–11:00`, tổng `hours = 2`, `price = 360000`, `extensionFee = 0`, `pointsUsed = 0`.
- **Thao tác:** Gia sư thực tế dạy 1 giờ, nhân viên gửi `{"pointsUsed": 0, "actualHours": 1}`.
- **Kết quả mong đợi:**
  - `status = COMPLETED`
  - `actualHours = 1`
  - `hours = 2`, `price = 360000`, `extensionFee = 0` (không thay đổi)
  - `paidAmount = 360000`, `pointsEarned = 36`
  - `completedDate = TODAY`
- **Các ca biên đầu vào `actualHours`:**
  - `actualHours = 0` → HTTP `400`
  - `actualHours = -1` → HTTP `400`
  - `actualHours = 1.5` → HTTP `400`
  - `actualHours > session.hours` → HTTP `400`
  - Không truyền `actualHours` → `actualHours` mặc định bằng `session.hours`.

---

## 4. Phạm vi không làm (Out of Scope)

Căn cứ đề bài Hackathon 01 (đề 08) và kiến trúc hiện tại của dự án, các hạng mục sau nằm ngoài phạm vi triển khai:

1. **Xác thực, phân quyền và quản lý tài khoản người dùng:** Không triển khai đăng nhập, đăng xuất, JWT, vai trò admin/gia sư/học viên vì đề bài tập trung vào nghiệp vụ điều phối và thanh toán buổi học nội bộ.
2. **Thanh toán trực tuyến hoặc ví điện tử bên ngoài:** Không tích hợp cổng thanh toán (VNPay, MoMo, Stripe...); trạng thái thanh toán được ghi nhận trực tiếp bằng số nguyên VND (`paidAmount`) khi hoàn thành buổi học.
3. **CRUD riêng cho gia sư, học viên hoặc hủy/đổi lịch buổi học:** Không thêm các API tạo/sửa/xóa gia sư, học viên hay chức năng hủy buổi mới ngoài các API đọc `/api/tutors`, `/api/students` và các luồng đặt/xác nhận/thêm giờ/hoàn thành đã yêu cầu.
4. **Tính lại hoặc hoàn trả học phí khi buổi học kết thúc sớm:** Theo quyết định nghiệp vụ ở mục 3, không hoàn tiền hoặc giảm `price`/`extensionFee` khi `actualHours < hours`.
5. **Thay đổi các quy tắc nền của hệ thống:** Không sửa `TUTORHUB_TODAY=2026-12-23` trong `.env`, không sửa cơ chế đặt buổi `1–3` giờ ban đầu và không chuyển đổi tiền/điểm sang số thực.
