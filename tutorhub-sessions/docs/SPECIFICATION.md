# Đặc tả nghiệp vụ TutorHub

## 1. Quy ước hệ thống và ngày làm việc

- Biến môi trường `TUTORHUB_TODAY` trong `.env` (mặc định `2026-12-23`) là ngày hệ thống chuẩn (`TODAY`) cho mọi kiểm tra nghiệp vụ; không dùng đồng hồ máy chủ thay thế.
- Tất cả giá trị tiền tệ được tính và lưu bằng số nguyên VND; điểm thưởng là số nguyên.
- Mọi thao tác làm thay đổi trạng thái, số dư điểm hoặc lịch sử đều chạy trong transaction và kiểm tra đầy đủ ở Backend.

---

## 2. Quyết định nghiệp vụ: Trường hợp buổi học bị rút ngắn do gia sư (Mục 4.3 – Phần II)

### 2.1. Câu hỏi nghiệp vụ

Khi một buổi học đã được đặt và xác nhận (`CONFIRMED`) với tổng thời lượng `hours` (ví dụ 2 giờ từ `09:00` đến `11:00`), nhưng thực tế gia sư kết thúc sớm hơn thời gian dự kiến (ví dụ chỉ dạy 1 giờ từ `09:00` đến `10:00`), hệ thống cần xử lý:

1. Học phí thanh toán giữ nguyên theo giá đã đặt hay tính giảm theo số giờ thực tế?
2. Có ghi nhận lại số giờ thực tế đã dạy hay không?

### 2.2. Quyết định đã chọn

**Học viên vẫn thanh toán đầy đủ giá trị buổi học đã đặt (`price + extensionFee`), kể cả khi gia sư kết thúc sớm hơn thời gian dự kiến; đồng thời hệ thống lưu `actualHours` để ghi nhận thời lượng thực dạy.**

### 2.3. Lý do

1. Buổi học đã được đặt và giữ chỗ trước cho gia sư và học viên.
2. Gia sư đã dành khung thời gian đó cho lịch học đã cam kết.
3. Việc kết thúc sớm không tự động làm thay đổi hợp đồng giá của buổi học.
4. Tránh làm sai lệch `price` và `extensionFee` đã được xác lập ở các nghiệp vụ đặt buổi (4.1) và thêm giờ (4.2).

### 2.4. Quy tắc triển khai

- Trong yêu cầu hoàn thành buổi (`POST /api/sessions/{id}/complete`), bổ sung trường tùy chọn `actualHours` (số nguyên dương):
  - Nếu không truyền `actualHours`, mặc định bằng tổng `hours` hiện tại của buổi học.
  - Nếu truyền `actualHours <= 0`, số thập phân, chuỗi không hợp lệ hoặc `actualHours > session.hours` → trả HTTP `400`.
- Lưu `actualHours` vào cột `actual_hours` của bảng `sessions`.
- Giữ nguyên `hours`, `price` và `extensionFee`.
- Tổng tiền thanh toán vẫn là `totalAmount = price + extensionFee`.
- Điểm sử dụng (`pointsUsed`), tiền thực trả (`paidAmount = totalAmount - pointsUsed * 1000`) và điểm thưởng (`pointsEarned = floor(paidAmount / 10000)`) tính trên `paidAmount` bình thường.

### 2.5. Ca kiểm thử minh họa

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
