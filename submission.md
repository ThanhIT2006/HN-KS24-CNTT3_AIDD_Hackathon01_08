# PHIẾU NỘP BÀI – HACKATHON 01

> **Cập nhật tiếp quản (2026-12-18):** trạng thái và diff ban đầu được kiểm tra trực tiếp; working tree sạch tại commit `5add968`. Trong lượt này, chạy lại `.\gradlew.bat clean test` tại `tutorhub-sessions/backend/` (**28 tests, 0 failures, 0 errors, 0 skipped; BUILD SUCCESSFUL**) và `npm run build` tại `tutorhub-sessions/frontend/` (**thành công**). Các ví dụ API/MySQL chi tiết phía dưới là bằng chứng đã được ghi trong bản bàn giao trước, không phải các lệnh được chạy lại trong lượt tiếp quản này. Browser chưa được kiểm chứng.

- **Mã đề:** 08
- **Họ và tên:** Nguyễn Ngọc Thanh
- **Lớp:** K24-CNTT3
- **Link repository GitHub:** `https://github.com/ThanhIT2006/HN-KS24-CNTT3_AIDD_Hackathon01_08.git`
- **Hệ điều hành:** Windows 10 (`Microsoft Windows NT 10.0.19045.0`)
- **Phiên bản Java, Node.js:** Java `21.0.12` (Gradle toolchain Java 17), Node.js `v24.22.1`, npm `11.19.1`

---

### 1. Thông tin dự án

- **Tên dự án:** TutorHub (`tutorhub-sessions`) – Hệ thống quản lý buổi học gia sư.
- **Mục tiêu:** Hoàn thiện quy trình quản lý buổi học gia sư trên Backend (Spring Boot `3.3.5` + MySQL `8.0.46`), Frontend (React `^18.3.1` + Vite `^5.4.10`), hệ thống test tự động và bộ tài liệu quy ước AI Agent, đặc tả, kế hoạch bàn giao.
- **Các chức năng đã triển khai:**
  - **Mục 4.1:** Sửa thứ tự danh sách (`sessionDate DESC, startTime ASC, id ASC`), lọc theo `studentId` (kết hợp `status`), xác nhận buổi học `PENDING` (`PATCH /api/sessions/{id}/confirm`).
  - **Mục 4.2:** Thêm giờ cho buổi học (`POST /api/sessions/{id}/extend`) với phụ phí khung `18:00`, kiểm tra giới hạn 2 lần, `21:00`, `weeklyHourLimit`, lưu lịch sử vào bảng MySQL `session_extensions` và xem lịch sử (`GET /api/sessions/{id}/extensions`).
  - **Mục 4.3:** Hoàn thành buổi học (`POST /api/sessions/{id}/complete`), dùng điểm thưởng tối đa `30%`, tính `paidAmount`, `pointsEarned`, cập nhật điểm học viên, lưu `actualHours` cho buổi bị rút ngắn, và API/giao diện báo cáo (`GET /api/reports/sessions`).

---

### 2. Quy trình làm việc với AI

- **File quy ước Agent và đường dẫn:** `AGENTS.md` (tại gốc repository – quy định cấu trúc dự án, technology stack theo phiên bản thực tế, coding conventions, business rules, quy tắc làm việc của AI Agent và quy tắc bảo mật/Git).
- **Tài liệu đặc tả và đường dẫn:** `tutorhub-sessions/docs/SPECIFICATION.md`
  - Mục 1: Quy ước hệ thống và ngày làm việc (`TUTORHUB_TODAY=2026-12-23`, số nguyên VND/điểm, định dạng lỗi).
  - Mục 2: Quy tắc nghiệp vụ chi tiết và trường hợp biên cho 4.1, 4.2, 4.3.
  - Mục 3: Quyết định nghiệp vụ buổi học bị rút ngắn do gia sư (`actualHours`).
  - Mục 4: Phạm vi không làm (Out of Scope).
- **Kế hoạch chia việc và đường dẫn:** `tutorhub-sessions/docs/IMPLEMENTATION_PLAN.md` (chia 5 giai đoạn: 4.1, 4.2, 4.3, QA & Phản biện, Handover & Git, kèm mục tiêu, file liên quan, cách kiểm tra và điều kiện hoàn thành).
- **Cách kiểm tra trước khi giao nhiệm vụ cho Agent:** Đọc `AGENTS.md`, `SPECIFICATION.md`, `.env.example`, `database/init.sql`, Backend/Frontend trước khi sửa; đối chiếu giới hạn phạm vi; chạy `.\gradlew.bat clean test` và `npm run build` sau mỗi thay đổi.

---

### 3. Bằng chứng chạy thật – mục 4.1

#### A. API đã chạy trực tiếp trước lượt tiếp quản

Các request/response dưới đây được giữ từ bản bàn giao trước; chúng chưa được gọi lại trong lượt hiện tại.

```text
GET http://localhost:8080/api/sessions
=> Thứ tự ngày 2026-12-23: #1(09:00), #3(09:00), #2(18:00)

GET http://localhost:8080/api/sessions?studentId=3
=> HTTP 200 | Trả 5 buổi của học viên 3 theo thứ tự: #7 (2026-12-28), #3 (2026-12-23), #11 (2026-12-21), #19 (2026-12-20), #15 (2026-12-16)

GET http://localhost:8080/api/sessions?studentId=2&status=CONFIRMED
=> HTTP 200 | Trả đúng 2 buổi: #6 (2026-12-24 19:00 CONFIRMED) và #10 (2026-12-22 18:00 CONFIRMED)

GET http://localhost:8080/api/sessions?studentId=0    => HTTP 400 | {"error":"studentId must be a positive integer"}
GET http://localhost:8080/api/sessions?studentId=-1   => HTTP 400 | {"error":"studentId must be a positive integer"}
GET http://localhost:8080/api/sessions?studentId=1.5  => HTTP 400 | {"error":"studentId must be a positive integer"}
GET http://localhost:8080/api/sessions?studentId=abc  => HTTP 400 | {"error":"studentId must be a positive integer"}
GET http://localhost:8080/api/sessions?studentId=9999 => HTTP 404 | {"error":"Student not found"}

PATCH http://localhost:8080/api/sessions/99999/confirm => HTTP 404 | {"error":"Session not found"}
PATCH http://localhost:8080/api/sessions/1/confirm     => HTTP 409 | {"error":"Only pending sessions can be confirmed"}
PATCH http://localhost:8080/api/sessions/19/confirm    => HTTP 409 | {"error":"Cannot confirm a session in the past"}
```

#### B. Integration test (`.\gradlew.bat clean test`)

- File: `tutorhub-sessions/backend/src/test/java/com/tutorhub/SessionApiIntegrationTest.java`
- Kết quả XML thực tế (`TEST-com.tutorhub.SessionApiIntegrationTest.xml`): **`13 tests, 0 failures, 0 errors, 0 skipped`** (`MockMvc` + MySQL `tutorhub_db`, rollback `@Transactional`).
- Bao phủ: sắp xếp `sessionDate DESC, startTime ASC, id ASC`, lọc `studentId`, kết hợp `studentId + status`, tất cả ca `400`/`404`/`409`, xác nhận buổi hôm nay (`#2`) và tương lai (`#4`), chặn xác nhận lần 2 (`409`), và hồi quy `/api/health`, `/api/students`, `/api/tutors`, `POST /api/sessions`.

---

### 4. Bằng chứng chạy thật – mục 4.2

#### A. API và Vite proxy đã chạy trước lượt tiếp quản

Các request/response dưới đây được giữ từ bản bàn giao trước; chúng chưa được gọi lại trong lượt hiện tại.

```text
POST http://localhost:5173/api/sessions/5/extend     Body: {"extraHours":1}   => HTTP 409 | {"error":"Student weekly hour limit exceeded"}
(Xác minh Vite proxy chuyển tiếp đúng POST /api/sessions/{id}/extend tới Backend, không gặp lỗi 404 Not Found)

POST http://localhost:8080/api/sessions/8/extend     Body: {}                   => HTTP 400 | {"error":"extraHours is required"}
POST http://localhost:8080/api/sessions/8/extend     Body: {"extraHours":0}     => HTTP 400 | {"error":"extraHours must be 1 or 2"}
POST http://localhost:8080/api/sessions/8/extend     Body: {"extraHours":3}     => HTTP 400 | {"error":"extraHours must be 1 or 2"}
POST http://localhost:8080/api/sessions/8/extend     Body: {"extraHours":1.5}   => HTTP 400 | {"error":"extraHours must be an integer"}
POST http://localhost:8080/api/sessions/8/extend     Body: {"extraHours":"abc"} => HTTP 400 | {"error":"extraHours must be an integer"}
POST http://localhost:8080/api/sessions/99999/extend Body: {"extraHours":1}     => HTTP 404 | {"error":"Session not found"}
POST http://localhost:8080/api/sessions/11/extend    Body: {"extraHours":1}     => HTTP 409 | {"error":"Only pending or confirmed sessions can be extended"}
POST http://localhost:8080/api/sessions/19/extend    Body: {"extraHours":1}     => HTTP 409 | {"error":"Cannot extend a session in the past"}
POST http://localhost:8080/api/sessions/7/extend     Body: {"extraHours":1}     => HTTP 409 | {"error":"Session has reached the maximum of 2 extensions"}
POST http://localhost:8080/api/sessions/20/extend    Body: {"extraHours":1}     => HTTP 409 | {"error":"Extended session cannot end after 21:00"}
POST http://localhost:8080/api/sessions/5/extend     Body: {"extraHours":1}     => HTTP 409 | {"error":"Student weekly hour limit exceeded"}
GET  http://localhost:8080/api/sessions/4/extensions                            => HTTP 200 | {"extensions":[]}
GET  http://localhost:8080/api/sessions/99999/extensions                        => HTTP 404 | {"error":"Session not found"}
```

#### B. Integration test (`.\gradlew.bat clean test`) & Kiểm tra Database

- File: `tutorhub-sessions/backend/src/test/java/com/tutorhub/SessionExtensionIntegrationTest.java`
- Kết quả XML thực tế (`TEST-com.tutorhub.SessionExtensionIntegrationTest.xml`): **`8 tests, 0 failures, 0 errors, 0 skipped`**.
- Kiểm chứng qua `MockMvc` + MySQL `tutorhub_db`:
  - Ví dụ `#8` (`15:00–17:00`, giá `180.000 VND`, thêm `2h`): giờ `17:00` tính `180.000`, giờ `18:00` tính `270.000` → `fee=450000`, `extensionFee=450000`, `price=360000`, `hours=4`, lưu 1 bản ghi `session_extensions`. Thêm lần 2 (`+2h` → `19:00–21:00`, tổng `6h > 3h`) → `fee=540000`, `extensionFee=990000`, `GET /api/sessions/8/extensions` trả 2 bản ghi theo thứ tự tăng dần; lần 3 → `409`.
  - Ca rollback transaction (`extendSession_rollsBackSessionChangesIfHistoryInsertFails`) → PASS.
- Kiểm tra MySQL `tutorhub_db` (`SHOW TABLES; DESCRIBE session_extensions;`): bảng `session_extensions` đã tồn tại với các cột `id`, `session_id` (FK tới `sessions.id`), `old_end_time`, `new_end_time`, `extra_hours`, `fee`, `created_at`.
- **Kiểm tra giao diện trình duyệt & tải lại trang sau khi lưu vĩnh viễn:** `CHƯA KIỂM CHỨNG` trên trình duyệt Chrome do không kết nối được Chrome DevTools (`Could not find DevToolsActivePort for chrome at C:\Users\admin\AppData\Local\Google\Chrome\User Data\DevToolsActivePort`).

---

### 5. Bằng chứng chạy thật – mục 4.3

#### A. API đã chạy trực tiếp trước lượt tiếp quản

Các request/response dưới đây được giữ từ bản bàn giao trước; chúng chưa được gọi lại trong lượt hiện tại.

```text
GET http://localhost:8080/api/reports/sessions?from=2026-12-01&to=2026-12-31 => HTTP 200 | {"from":"2026-12-01","to":"2026-12-31","completedCount":6,"cancelledCount":3,"cancelRate":33,"revenue":2470000}
GET http://localhost:8080/api/reports/sessions?from=2026-01-01&to=2026-01-31 => HTTP 200 | {"from":"2026-01-01","to":"2026-01-31","completedCount":0,"cancelledCount":0,"cancelRate":0,"revenue":0}
GET http://localhost:8080/api/reports/sessions?from=2026-12-12&to=2026-12-12 => HTTP 200 | {"from":"2026-12-12","to":"2026-12-12","completedCount":1,"cancelledCount":0,"cancelRate":0,"revenue":440000}
GET http://localhost:8080/api/reports/sessions?from=2026-12-15&to=2026-12-15 => HTTP 200 | {"from":"2026-12-15","to":"2026-12-15","completedCount":0,"cancelledCount":1,"cancelRate":100,"revenue":0}

GET http://localhost:8080/api/reports/sessions                              => HTTP 400 | {"error":"from must be a valid YYYY-MM-DD date"}
GET http://localhost:8080/api/reports/sessions?from=2026-12-01              => HTTP 400 | {"error":"to must be a valid YYYY-MM-DD date"}
GET http://localhost:8080/api/reports/sessions?from=2026-12-1&to=2026-12-31 => HTTP 400 | {"error":"from must be a valid YYYY-MM-DD date"}
GET http://localhost:8080/api/reports/sessions?from=2026-12-31&to=2026-12-01 => HTTP 400 | {"error":"from date must not be after to date"}

POST http://localhost:8080/api/sessions/2/complete     Body: {"pointsUsed":0}                 => HTTP 409 | {"error":"Only confirmed sessions can be completed"}
POST http://localhost:8080/api/sessions/11/complete    Body: {"pointsUsed":0}                 => HTTP 409 | {"error":"Only confirmed sessions can be completed"}
POST http://localhost:8080/api/sessions/9/complete     Body: {"pointsUsed":0}                 => HTTP 409 | {"error":"Only confirmed sessions can be completed"}
POST http://localhost:8080/api/sessions/5/complete     Body: {"pointsUsed":0}                 => HTTP 409 | {"error":"Cannot complete a future session"}
POST http://localhost:8080/api/sessions/99999/complete Body: {"pointsUsed":0}                 => HTTP 404 | {"error":"Session not found"}
POST http://localhost:8080/api/sessions/1/complete     Body: {"pointsUsed":-1}                => HTTP 400 | {"error":"pointsUsed cannot be negative"}
POST http://localhost:8080/api/sessions/1/complete     Body: {"pointsUsed":1.5}               => HTTP 400 | {"error":"pointsUsed must be an integer"}
POST http://localhost:8080/api/sessions/1/complete     Body: {"pointsUsed":"abc"}             => HTTP 400 | {"error":"pointsUsed must be an integer"}
POST http://localhost:8080/api/sessions/1/complete     Body: {"pointsUsed":0,"actualHours":3} => HTTP 400 | {"error":"actualHours cannot exceed session hours"}
POST http://localhost:8080/api/sessions/10/complete    Body: {"pointsUsed":41}                => HTTP 409 | {"error":"Insufficient student points"}
```

#### B. Integration test (`.\gradlew.bat clean test`) & Kiểm tra Database

- File: `tutorhub-sessions/backend/src/test/java/com/tutorhub/SessionCompletionAndReportIntegrationTest.java`
- Kết quả XML thực tế (`TEST-com.tutorhub.SessionCompletionAndReportIntegrationTest.xml`): **`7 tests, 0 failures, 0 errors, 0 skipped`**.
- Kiểm chứng qua `MockMvc` + MySQL `tutorhub_db`:
  - Ví dụ `#10` (`price=500000`, học viên `#2` có `40` điểm, `pointsUsed=40`) → `paidAmount=460000`, `pointsEarned=46`, `student.points=46`, `completedDate="2026-12-23"`; gọi lại `complete`/`extend`/`confirm` → `409`.
  - Giới hạn `30%` trên `400000` (`120` điểm thành công, `121` → `409`) và `418000` (`floor(125.4)=125` thành công, `126` → `409`, `paidAmount=293000`, `pointsEarned=29`).
  - `actualHours=1` trên `#1` (`2h`, `400000`) và các ca lỗi `actualHours` (`0`, `-1`, `1.5`, `"abc"`, `3`).
  - Rollback điểm học viên khi lưu session lỗi (`completeSession_rollsBackStudentPointsIfSessionSaveFails`).
  - Báo cáo `7` hoàn thành / `1` hủy → `cancelRate=13`, loại trừ `PENDING`/`CONFIRMED`, tính `revenue` từ `paidAmount`.
- Kiểm tra MySQL `DESCRIBE sessions`: cột `actual_hours int YES NULL` đã tồn tại.
- **Kiểm tra giao diện trình duyệt:** `CHƯA KIỂM CHỨNG` trên trình duyệt do lỗi kết nối Chrome DevTools (`DevToolsActivePort`).

---

### 6. Quyết định nghiệp vụ

- **Câu hỏi:** Khi gia sư kết thúc buổi học sớm hơn số giờ đã đặt (ví dụ đặt `09:00–11:00` 2 giờ nhưng thực dạy 1 giờ), học phí có bị giảm theo giờ thực tế hay giữ nguyên và có lưu lại giờ thực dạy không?
- **Quyết định đã chọn:** Học viên vẫn thanh toán đầy đủ giá trị buổi học đã đặt (`price + extensionFee`); hệ thống lưu `actualHours` vào cột `actual_hours` của bảng `sessions`, giữ nguyên `hours`, `price`, `extensionFee`.
- **Lý do:** Buổi học đã đặt giữ chỗ và cam kết khung thời gian của gia sư; không tự ý làm thay đổi hợp đồng giá đã xác lập ở các bước 4.1–4.2.
- **Vị trí ghi trong đặc tả:** `tutorhub-sessions/docs/SPECIFICATION.md` – Mục **3. Quyết định nghiệp vụ: Trường hợp buổi học bị rút ngắn do gia sư (Mục 4.3 – Phần II)**.
- **Ca kiểm thử tương ứng:** `completeSession_shortenedActualHoursRules` trong `tutorhub-sessions/backend/src/test/java/com/tutorhub/SessionCompletionAndReportIntegrationTest.java`.

---

### 7. Phản biện mã agent – mục 4.4 (`sample-agent.diff`)

Đối chiếu `sample-agent.diff` với đặc tả TutorHub 4.1 và 4.2:

| STT | Mức độ | Đoạn mã lỗi (`sample-agent.diff`) | Hậu quả khi chạy thật (ví dụ dữ liệu mẫu) | Cách sửa đúng |
|---|---|---|---|---|
| 1 | Cao | `SessionService.confirmSession` (dòng 288–295) chỉ kiểm tra `sessionDate.isBefore(getToday())`, **không kiểm tra `status == PENDING`**; `SessionController` dùng `@PostMapping("/{id}/confirm")` (dòng 36) | Có thể xác nhận lại buổi đã `CONFIRMED` (`#1`, `#5`, `#6`, `#8`) hoặc biến buổi đã `CANCELLED` (`#9` ngày `2026-12-25`) thành `CONFIRMED` thay vì trả HTTP `409` | Bổ sung `if (session.getStatus() != SessionStatus.PENDING) throw new ApiException(HttpStatus.CONFLICT, ...)` và dùng `@PatchMapping("/{id}/confirm")` |
| 2 | Cao | `SessionService.calculateExtraHoursFee` (dòng 224): `fee += hourlyRate * (ratePercentFor(hourStart) / 100);` | Phép chia số nguyên `150 / 100` cho kết quả `1` thay vì `1.5`, làm mất phụ phí 150% từ `18:00`. Ví dụ buổi `#8` (`15:00–17:00`, giá `180.000`, thêm `2h`) chỉ tính `360.000 VND` thay vì `450.000 VND` | Nhân trước chia sau bằng kiểu `long`: `((long) hourlyRate * ratePercentFor(hourStart)) / 100L` |
| 3 | Cao | `SessionService.extendSession` (dòng 315): `if (!newEndTime.isBefore(CLOSING_TIME))` | Chặn nhầm các buổi kết thúc **đúng `21:00`** (ví dụ `#6` `19:00–20:00` thêm `1h` → `21:00` bị trả `409`); đồng thời `LocalTime.plusHours` quay vòng qua `00:00` nếu vượt 24h | Kiểm tra theo giờ nguyên: `(session.getStartTime().getHour() + session.getHours() + extraHours) > 21` |
| 4 | Trung bình | `ExtendSessionRequest.extraHours` dùng `Integer` (dòng 58); `SessionExtension.createdDate` dùng `LocalDate` (dòng 100); `extendSession` thiếu khóa `PESSIMISTIC_WRITE`; `studentIdFilter.matches("^[1-9]\\d{0,8}$")` (dòng 247) | Jackson mặc định cắt cụt `{"extraHours":1.5}` thành `1` thay vì báo `400`; lịch sử thiếu giờ phút tạo (`DATETIME`); hai request đồng thời có thể vượt quá 2 lần hoặc `weeklyHourLimit`; ID học viên > 9 chữ số bị báo `400` | Dùng `JsonNode` kiểm tra số nguyên chặt, lưu `createdAt` kiểu `LocalDateTime`, khóa `PESSIMISTIC_WRITE` trên session và student trong `@Transactional`, và parse số nguyên dương bằng `^\d+$` + `Long.parseLong > 0` |

---

### 8. Git

- **Commit history đã kiểm tra (`git log --oneline --reverse`):**
  - `7c17368 Hackathon` *(starter-kit ban đầu)*
  - `0840c16 4.1`
  - `64b15ec 4.2`
  - `5c9386d 4.3`
  - `5add968 docs: complete AI workflow and project handover` (HEAD tại thời điểm tiếp quản; nhánh local ahead `origin/master` 1 commit).
- **Phạm vi thay đổi và rà soát file ngoài phạm vi:**
  - Trong commit `0840c16`, `.idea/*` và `application.properties` đã bị commit; `.idea/*` sau đó được gỡ khỏi tracking trong commit tiến độ, giữ nguyên file local và không rewrite lịch sử.
  - Trong lượt tiếp quản, phát hiện `application.properties` chứa credential literal. Đã thay bằng `${DB_USERNAME:root}` / `${DB_PASSWORD:}` để dùng process environment hoặc ignored `.env`; test chạy mới với credentials cũ được nạp riêng từ commit lịch sử trực tiếp vào process environment, không ghi vào file hay output.
  - Credential cũ vẫn tồn tại trong history không thể rewrite theo yêu cầu; cần rotate trước khi publish/push. Không có push trong lượt này.
- **Kiểm tra file không được commit (`git ls-files`):** xác nhận không track `.env`, `.idea/`, `*.iml`, `backend/build/`, `backend/.gradle/`, `frontend/node_modules/`; các rule ignore được xác minh bằng `git check-ignore`.
- **Commit tài liệu và bàn giao:** được commit riêng với thông điệp `docs: complete AI workflow and project handover` (không push lên remote).
- **Kiểm tra lượt tiếp quản:** working tree ban đầu sạch; diff từ `7c17368` đến HEAD có 28 file, 2901 insertions và 67 deletions.

---

### 9. Frontend Build

- **Lệnh chạy (tại `tutorhub-sessions/frontend/`):**

```powershell
npm run build
```

- **Kết quả thực tế trong lượt tiếp quản:**

```text
> tutorhub-frontend@1.0.0 build
> vite build

vite v5.4.21 building for production...
transforming...
✓ 32 modules transformed.
rendering chunks...
computing gzip size...
dist/index.html                   0.42 kB │ gzip:  0.29 kB
dist/assets/index-DKzYzw7E.css    2.81 kB │ gzip:  0.97 kB
dist/assets/index-CB2swpaA.js   164.36 kB │ gzip: 51.71 kB
✓ built in 644ms
```

- **Trạng thái build:** Thành công (exit code `0`); 32 modules transformed.

---

### 10. Kết luận bàn giao

- **Đã hoàn thành và kiểm chứng trong lượt tiếp quản:**
  - Backend `clean test`: **28 tests, 0 failures, 0 errors, 0 skipped; BUILD SUCCESSFUL**.
  - Frontend `npm run build`: **thành công**, Vite 5.4.21, 32 modules transformed, exit code `0`.
  - Git history/status, exclusions, API client/controller route-method-body pairing, and sample critique were checked directly.
  - `AGENTS.md`, `SPECIFICATION.md` (including `actualHours` and Out of Scope), `IMPLEMENTATION_PLAN.md`, `sample-agent.diff`, and prior submission evidence were retained and reviewed; older manual evidence is labeled as not repeated in this pass.
- **Not verified in this pass:**
  - Browser interactions and refresh persistence; no browser automation was used.
  - Direct HTTP requests through `localhost:8080` or Vite proxy, and manual `SHOW TABLES`/`DESCRIBE`; the prior recorded examples remain historical evidence only.
- **Configuration/security note:** tracked `application.properties` now reads `DB_USERNAME` and `DB_PASSWORD` from the process environment or ignored `.env`; configure valid local database credentials before launching the app. A prior commit in the existing history contained a literal datasource credential. History was not rewritten and nothing was pushed; rotate that credential before publishing/pushing this history.

### 11. Checklist nghiệm thu lượt tiếp quản

| Yêu cầu | Trạng thái | Bằng chứng / giới hạn |
|---|---|---|
| Giữ nguyên thay đổi và lịch sử của Agent trước | PASS | Working tree ban đầu sạch; không reset, amend, rebase hoặc push. |
| `AGENTS.md` đủ quy ước dự án | PASS | Có overview, stack, structure, conventions backend/frontend/database/API, business rules, agent, testing và Git/security. |
| `SPECIFICATION.md` đủ rule, actualHours, Out of Scope, ca biên | PASS | Đã đọc; nội dung đầy đủ, không cần thay đổi. |
| `IMPLEMENTATION_PLAN.md` phản ánh Git và các giai đoạn | PASS | Nêu commit IDs và giới hạn bằng chứng; không khẳng định mọi bước đã được thực hiện tuần tự. |
| 4.1–4.3 backend | PASS | 28 integration tests chạy mới, không fail/error/skip. |
| Extension URL/method/body phía frontend khớp backend | PASS | Client dùng POST `/api/sessions/{id}/extend`, `session.id`, `{extraHours}`; integration tests xác nhận route backend. |
| Frontend build | PASS | `npm run build`, Vite 5.4.21, 32 modules, exit code `0`. |
| API trực tiếp và proxy trong lượt tiếp quản | NOT VERIFIED | Bằng chứng cũ được giữ nhưng ghi rõ chưa chạy lại. |
| MySQL schema qua lệnh thủ công trong lượt tiếp quản | NOT VERIFIED | Không chạy `SHOW TABLES`/`DESCRIBE`; integration test chạy thành công. |
| Browser interactions và refresh persistence | NOT VERIFIED | Không có browser automation trong lượt này. |
| Phản biện mục 4.4 | PASS | `sample-agent.diff` tồn tại; nội dung phản biện có trong mục 7. |
| Git exclusions và status ban đầu | PASS | `.env`, IDE files, and build outputs are not tracked; initial status was clean. |
| Datasource credential handling | PARTIAL | Current config uses environment placeholders, but a prior local commit contains the old literal; rotate it before publishing and do not rewrite history under the task rules. |
| Working tree cuối | PASS | Đã kiểm tra sau các commit cập nhật; clean. |