# PHIẾU NỘP BÀI – HACKATHON 01

- **Mã đề:** 05
- **Họ và tên:**
- **Lớp:**
- **Link repository GitHub:** https://github.com/Ntttho/HCM-KS24-CNTT1-AIDD_Hackathon01-de05.git
- **Hệ điều hành:** Windows
- **Phiên bản Java, Node.js:** Java 21.0.13.1 (Gradle Java 17 toolchain: 17.0.19), Node.js v24.14.1

---

## 1. Tài liệu chuẩn bị trước khi giao việc cho agent (mục 4.5)

Ghi đường dẫn các tệp quy ước dự án, đặc tả và kế hoạch trong repository (giảng viên chấm trực tiếp trên các tệp này). Ghi rõ tệp và mục chứa quyết định của bạn về trường hợp tăng suất sau giờ chốt bếp (mục 4.3):

```text
- Quy ước dự án & kiến trúc: starter-kit/agent.md
- Đặc tả yêu cầu chi tiết (4.1, 4.2, 4.3): starter-kit/docs/spec.md
- Kế hoạch triển khai theo 3 chặng: starter-kit/docs/plan.md

Quyết định về trường hợp tăng suất cho đơn giao ngày mai (đã qua giờ chốt bếp – mục 4.3):
- Vị trí: starter-kit/docs/spec.md — Mục "4.2. Quy Tắc Tự Quyết: Tăng Suất Cho Đơn Giao Ngày Mai (Đã Qua Giờ Chốt Bếp)"
  (đồng bộ tại starter-kit/agent.md — Mục 2.2.E.3).
- Tóm tắt quyết định: KHÔNG cho phép tăng suất đối với đơn có deliveryDate == TODAY + 1 (trả 409 Conflict, giữ nguyên đơn); chỉ cho phép tăng suất từ TODAY + 2 trở đi.
```

---

## 2. Bằng chứng chạy thật – mục 4.1 (Sửa lỗi tạo đơn, lọc theo ngày giao, xác nhận đơn)

Ghi đầu vào và kết quả chạy thật: ca thành công và ca lỗi (VD: tạo đơn vượt số suất còn lại, tạo đơn bằng đúng số suất còn lại, lọc ngày `2026-12-18` kèm trạng thái, ngày sai, xác nhận đơn đã qua ngày giao, xác nhận đơn không tồn tại).

```shell
# Chạy bộ kiểm thử MockMvc API cho mục 4.1 (Spring Boot 3.3.5 + JUnit 5, TODAY=2026-12-16)
cd starter-kit/cateringbox-order/backend
.\gradlew.bat test --tests com.cateringbox.Stage1OrderApiTest --rerun-tasks --info

# Kiểm tra build Frontend React + Vite
cd ../frontend
npm run build
```

```text
Testsuite: com.cateringbox.Stage1OrderApiTest — tests="5" skipped="0" failures="0" errors="0" (BUILD SUCCESSFUL)

Chi tiết các ca đã xác minh qua HTTP MockMvc (TODAY = 2026-12-16):
1. tc41_01_createOrderExceedingRemainingQuotaReturns409 (PASS):
   - POST /api/orders {"menuItemId":4,"companyName":"Cong ty Test","deliveryDate":"2026-12-19","quantity":10}
     (món #4 dailyLimit=30, đơn #4 đã giữ 25 suất -> còn 5 suất)
   -> HTTP 409 Conflict, {"error": "..."}
2. tc41_02_createOrderEqualRemainingQuotaReturns201 (PASS):
   - POST /api/orders {"menuItemId":4,"companyName":"Cong ty Test","deliveryDate":"2026-12-19","quantity":5}
   -> HTTP 201 Created, order.id=23, order.quantity=5, order.status="PENDING"
3. createOrderWithFractionalQuantityReturns400 (PASS):
   - POST /api/orders {"menuItemId":4,"companyName":"Cong ty Test","deliveryDate":"2026-12-19","quantity":5.5}
   -> HTTP 400 Bad Request, {"error": "Invalid JSON payload"}
4. tc41_04_05_06_filterByDateAndStatus (PASS):
   - GET /api/orders?date=2026-12-18 -> HTTP 200 OK, 4 đơn (#5, #6, #7, #8)
   - GET /api/orders?date=2026-12-18&status=PENDING -> HTTP 200 OK, 2 đơn (#5, #7)
   - GET /api/orders?date=2026-13-01 -> HTTP 400 Bad Request, {"error": "..."}
5. tc41_07_08_09_10_confirmOrderRules (PASS):
   - POST /api/orders/2/confirm (PENDING, deliveryDate=2026-12-16 = TODAY) -> HTTP 200 OK, status="CONFIRMED"
   - POST /api/orders/1/confirm (đã CONFIRMED) -> HTTP 409 Conflict
   - POST /api/orders/999/confirm (không tồn tại) -> HTTP 404 Not Found
   - POST /api/orders/99/confirm (PENDING, deliveryDate=2026-12-15 < TODAY) -> HTTP 409 Conflict

Frontend build: vite build thành công (dist/index.html, dist/assets/index-*.js, dist/assets/index-*.css).
```

---

## 3. Bằng chứng chạy thật – mục 4.2 (Tăng suất và lịch sử)

Ghi các ca: thêm 1–10 suất, thêm từ 11 suất, thêm vượt số suất còn lại, tăng suất lần 3, số suất mới sai, đơn đã tới ngày giao, xem lịch sử.

```shell
# Chạy bộ kiểm thử MockMvc API cho mục 4.2 & quy tắc chốt bếp ngày mai (TODAY=2026-12-16)
cd starter-kit/cateringbox-order/backend
.\gradlew.bat test --tests com.cateringbox.Stage2IncreaseQuantityApiTest --rerun-tasks --info

# Kiểm tra build Frontend React + Vite
cd ../frontend
npm run build
```

```text
Testsuite: com.cateringbox.Stage2IncreaseQuantityApiTest — tests="4" skipped="0" failures="0" errors="0" (BUILD SUCCESSFUL)

Chi tiết các ca đã xác minh qua HTTP MockMvc (TODAY = 2026-12-16):
1. tc42_01_increaseEqualRemainingQuota1To10TierReturns200AndSavesHistory (PASS):
   - POST /api/orders/5/increase-quantity {"newQuantity":45}
     (đơn #5: món #1 dailyLimit=60, đơn giá 45.000, #5+#6 đã giữ 55 suất -> thêm đúng 5 suất còn lại)
   -> HTTP 200 OK: order.quantity=45, order.modifyCount=1, order.addedAmount=225000, fee=225000,
      history=[{id:1, orderId:5, oldQuantity:40, newQuantity:45, addedQuantity:5, fee:225000, modifiedDate:"2026-12-16"}]
2. tc42_02_increaseAbove10AppliesTieredFee45000x15Equals652500 (PASS):
   - POST /api/orders/25/increase-quantity {"newQuantity":35} (từ 20 -> 35, thêm 15 suất, đơn giá 45.000)
   -> HTTP 200 OK: fee=652500 (10*45.000 + 5*40.500), order.addedAmount=652500, order.quantity=35
3. tc42_03_04_05_06_and_tc43_01_errorAndCutoffRules (PASS):
   - Đơn không tồn tại (#999) -> HTTP 404 Not Found
   - newQuantity sai (40 <= 40; 71 thêm 31 > 30; body rỗng {}; số thực lẻ 42.5) -> HTTP 400 Bad Request
   - Vượt suất còn lại (#5: newQuantity=46, thêm 6 > 5 suất còn lại) -> HTTP 409 Conflict (đơn giữ nguyên)
   - Tăng suất lần 3 (#9: modifyCount=2) -> HTTP 409 Conflict
   - Đơn đã tới ngày giao (#1: deliveryDate=2026-12-16 = TODAY) -> HTTP 409 Conflict
   - Đơn giao ngày mai qua giờ chốt bếp (#3: deliveryDate=2026-12-17 = TODAY+1) -> HTTP 409 Conflict
   - Đơn đã giao (#12: DELIVERED) -> HTTP 409 Conflict
4. tc42_07_getOrderHistoryReturns200Or404 (PASS):
   - GET /api/orders/5/history -> HTTP 200 OK, orderId=5, history có bản ghi lưu trong bảng MySQL order_quantity_histories
   - GET /api/orders/999/history -> HTTP 404 Not Found

Frontend build: vite build thành công (dist/index.html, dist/assets/index-*.js, dist/assets/index-*.css).
```

---

## 4. Bằng chứng chạy thật – mục 4.3 (Giao đơn và báo cáo)

Ghi các ca: giao đúng giờ, phí dịch vụ chạm trần, giao trễ từ 30 phút, số phút trễ sai, giao đơn chưa xác nhận hoặc chưa tới ngày giao, tăng suất sau giờ chốt bếp (theo quyết định của bạn), báo cáo một ngày, báo cáo sai tham số.

```shell
# Chạy toàn bộ bộ kiểm thử MockMvc API (Chặng 1 + Chặng 2 + Chặng 3, TODAY=2026-12-16)
cd starter-kit/cateringbox-order/backend
.\gradlew.bat test --rerun-tasks

# Kiểm tra build Frontend React + Vite
cd ../frontend
npm run build
```

```text
Testsuite: com.cateringbox.Stage3DeliverAndReportApiTest — tests="4" skipped="0" failures="0" errors="0" (BUILD SUCCESSFUL; tổng hồi quy 13/13 test pass)

Chi tiết các ca mục 4.3 đã xác minh qua HTTP MockMvc (TODAY = 2026-12-16):
1. tc43_02_deliverOnTimeSubtotal1350000CalculatesExactFeesAndBlocksSubsequentOps (PASS):
   - Giao đúng giờ (body {} -> lateMinutes=0): POST /api/orders/1/deliver (CONFIRMED, giao 2026-12-16, subtotal=1.350.000)
     -> HTTP 200 OK: status="DELIVERED", lateMinutes=0, serviceFee=68000, vatAmount=113000, totalAmount=1531000, deliveredDate="2026-12-16"
   - Hậu kiểm sau khi DELIVERED: POST /api/orders/1/confirm -> 409; POST /api/orders/1/increase-quantity -> 409; POST /api/orders/1/deliver -> 409
2. deliverCeilingRounding1224000WithLate29AndCap3200000AndLate30Waiver (PASS):
   - Làm tròn lên & trễ 29 phút: subtotal=1.224.000, lateMinutes=29 -> serviceFee=62000 (không phải 61000), vatAmount=103000, totalAmount=1389000
   - Phí dịch vụ chạm trần: subtotal=3.200.000, lateMinutes=0 -> serviceFee=150000 (trần tối đa), vatAmount=268000, totalAmount=3618000
   - Giao trễ từ 30 phút: POST /api/orders/20/deliver {"lateMinutes":30} (subtotal=1.100.000) -> serviceFee=0, vatAmount=88000, totalAmount=1188000
3. tc43_04_05_deliverValidationAndConflictErrors (PASS):
   - Đơn không tồn tại (#999) -> HTTP 404 Not Found
   - lateMinutes sai (-5, "abc", 10.5) -> HTTP 400 Bad Request
   - Đơn chưa xác nhận (#2 PENDING) -> HTTP 409 Conflict
   - Chưa tới ngày giao (#3 CONFIRMED, deliveryDate=2026-12-17 != TODAY) -> HTTP 409 Conflict
4. Tăng suất sau giờ chốt bếp (quy tắc tự quyết tại spec.md Mục 4.2, pass trong Stage2IncreaseQuantityApiTest):
   - POST /api/orders/3/increase-quantity {"newQuantity":30} (đơn #3 giao ngày mai 2026-12-17 = TODAY + 1) -> HTTP 409 Conflict, giữ nguyên số suất cũ
5. tc43_07_08_dailyReportExactSampleDataAndHalfUpRoundingAndInvalidDate (PASS):
   - GET /api/reports/daily?date=2026-12-15 (dữ liệu mẫu init.sql: 4 đơn DELIVERED #12,#13,#14,#16, bỏ qua #15 CANCELLED)
     -> HTTP 200 OK: deliveredOrders=4, deliveredQuantity=100, totalDailyLimit=250, occupancyRate=40, revenue=5338000
   - Kiểm tra làm tròn 0,5 lên: 90 suất / 240 suất (37,5%) -> occupancyRate=38
   - Báo cáo thiếu tham số date hoặc ngày sai (2026-02-30) -> HTTP 400 Bad Request
```

---

## 5. Phản biện mã agent – mục 4.4 (`sample-agent.diff`)

| STT | Đoạn mã lỗi | Hậu quả khi chạy thật (ví dụ bằng dữ liệu mẫu) | Cách sửa đúng |
|---|---|---|---|
| 1 | `MealOrderService.listOrders(statusFilter, dateFilter)`: đặt nhánh lọc `if (status != null)` bên trong khối `else` của `if (date != null)` (`if (date != null) { orders = findByDeliveryDateOrderByIdAsc(date); } else { ... if (status != null) ... }`). | Khi lọc kết hợp đồng thời cả ngày giao lẫn trạng thái, điều kiện `status` bị bỏ qua hoàn toàn. VD với dữ liệu mẫu `init.sql`: gọi `GET /api/orders?date=2026-12-18&status=PENDING` lại trả về cả 4 đơn `#5` (`PENDING`), `#6` (`CONFIRMED`), `#7` (`PENDING`), `#8` (`CANCELLED`) thay vì chỉ 2 đơn `#5, #7`. | Tách điều kiện lọc `status` ra ngoài `else` để luôn áp dụng đồng thời cả `date` và `status` (VD lọc `orders` theo `status` nếu `status != null`, sau đó tiếp tục lọc theo `deliveryDate` nếu `date != null`, hoặc dùng truy vấn Repository theo cả hai tham số). |
| 2 | `MealOrderService.remainingBoxes(MenuItem menuItem, LocalDate deliveryDate)`: gọi `menuItem.setDailyLimit(menuItem.getDailyLimit() - usedBoxes); return menuItem.getDailyLimit();`. | `menuItem` là JPA managed entity nằm trong `@Transactional` (của `changeQuantity`), nên gọi `setDailyLimit(...)` làm Hibernate dirty-checking tự động `UPDATE menu_items SET daily_limit = ...` ghi đè vĩnh viễn vào MySQL. VD: tăng suất đơn `#5` (món `#1` `daily_limit=60`, ngày `2026-12-18` đã giữ `55` suất) làm `daily_limit` của món `#1` bị ghi đè vĩnh viễn từ `60` xuống còn `5` → làm sai hạn mức mọi ngày giao khác của món `#1` và làm sai `totalDailyLimit` (từ `250` xuống `195`) của báo cáo tỷ lệ lấp đầy. | Tuyệt đối không gọi `menuItem.setDailyLimit(...)`. Chỉ tính và trả về giá trị số suất còn lại bằng biểu thức cục bộ: `return menuItem.getDailyLimit() - usedBoxes;`. |
| 3 | `MealOrderService.changeQuantity(orderId, newQuantity)`: kiểm tra ngày giao bằng `if (order.getDeliveryDate().isBefore(today))` (chỉ chặn `< TODAY`). | Bỏ lọt trường hợp đơn đã tới đúng ngày giao (`deliveryDate == TODAY`), vi phạm quy tắc `deliveryDate <= TODAY -> 409`. VD với `TODAY = 2026-12-16` trên `init.sql`: đơn `#1` (`CONFIRMED`, `deliveryDate = 2026-12-16`) hoặc đơn `#2` (`PENDING`, `deliveryDate = 2026-12-16`) gọi tăng suất vẫn thành công (`200 OK`) thay vì bị từ chối `409 Conflict`. | Đổi điều kiện thành `if (!order.getDeliveryDate().isAfter(today))` (tương đương `deliveryDate <= today`) → trả `409 Conflict`; đồng thời bổ sung kiểm tra `order.getDeliveryDate().equals(today.plusDays(1))` theo quy tắc tự quyết chốt bếp ngày mai ở mục 4.3. |

**Ghi nhận bổ sung từ quá trình phản biện & rà soát mã giữa các chặng (Chặng 1 – Chặng 2):**
- *Rà soát phạm vi "tồn kho / số suất còn lại" (Chặng 1):* Xác nhận rõ số suất còn lại được tính độc lập theo cặp `(menuItemId, deliveryDate)` chứ không trừ tồn kho cố định xuyên ngày, và loại trừ các đơn `CANCELLED` (chỉ đơn `PENDING`, `CONFIRMED`, `DELIVERED` giữ suất).
- *Rà soát cơ chế lưu lịch sử tăng suất vào MySQL (Chặng 2):* Kiểm chứng rằng lịch sử tăng suất không lưu trong session/RAM mà được lưu bền vững vào bảng MySQL `order_quantity_histories` thông qua JPA Entity `OrderQuantityHistory` + `OrderQuantityHistoryRepository.save(...)` (Hibernate `ddl-auto=update` tự đồng bộ bảng khi khởi động Backend) và đọc lại qua `GET /api/orders/{id}/history` khi tải lại trang (`F5`).

---

## 6. Git, phạm vi sửa và build (mục 4.5)

Dán kết quả `git log --oneline`, `git diff --stat <commit đầu> HEAD`, `git status` và `npm run build` (trong `frontend/`). Ghi 1–2 câu nhận xét: có tệp nào bị sửa ngoài phạm vi không.

```text
# git log --oneline (trước khi commit Chặng 3)
d855cb3 4.2 submission git diff
9862745 stage1 4.1
fa62a4c agent spec plan
12e8b12 first-commit
221d96b first commit

# git diff --stat 12e8b12 (bao gồm toàn bộ thay đổi đến hết Chặng 3)
 starter-kit/agent.md                               | 564 ++++++++++++++++
 .../controller/MealOrderController.java            |  33 +-
 .../cateringbox/controller/ReportController.java   |  23 +
 .../com/cateringbox/dto/DailyReportResponse.java   |  45 ++
 .../com/cateringbox/dto/DeliverOrderRequest.java   |   8 +
 .../cateringbox/dto/IncreaseQuantityRequest.java   |   8 +
 .../cateringbox/dto/IncreaseQuantityResponse.java  |  28 +
 .../exception/GlobalExceptionHandler.java          |   6 +
 .../cateringbox/model/OrderQuantityHistory.java    |  65 ++
 .../repository/MealOrderRepository.java            |  12 +
 .../repository/OrderQuantityHistoryRepository.java |   9 +
 .../com/cateringbox/service/MealOrderService.java  | 194 +++++-
 .../src/main/resources/application.properties      |   1 +
 .../java/com/cateringbox/Stage1OrderApiTest.java   | 183 +++++
 .../cateringbox/Stage2IncreaseQuantityApiTest.java | 264 ++++++++
 starter-kit/cateringbox-order/frontend/src/App.jsx | 294 ++++++++-
 .../frontend/src/api/ordersApi.js                  |  46 +-
 .../cateringbox-order/frontend/src/styles.css      |  71 ++
 starter-kit/docs/plan.md                           | 176 +++++
 starter-kit/docs/spec.md                           | 344 ++++++++++
 starter-kit/sample-agent.diff                      | 734 +++++++++++++--------
 starter-kit/submission.md                          |  92 ++-
 (+ tệp test mới Chặng 3: Stage3DeliverAndReportApiTest.java)

# git status --short (trước khi commit Chặng 3)
 M starter-kit/cateringbox-order/backend/src/main/java/com/cateringbox/controller/MealOrderController.java
 A starter-kit/cateringbox-order/backend/src/main/java/com/cateringbox/controller/ReportController.java
 A starter-kit/cateringbox-order/backend/src/main/java/com/cateringbox/dto/DailyReportResponse.java
 A starter-kit/cateringbox-order/backend/src/main/java/com/cateringbox/dto/DeliverOrderRequest.java
 M starter-kit/cateringbox-order/backend/src/main/java/com/cateringbox/repository/MealOrderRepository.java
 M starter-kit/cateringbox-order/backend/src/main/java/com/cateringbox/service/MealOrderService.java
 M starter-kit/cateringbox-order/frontend/src/App.jsx
 M starter-kit/cateringbox-order/frontend/src/api/ordersApi.js
 M starter-kit/cateringbox-order/frontend/src/styles.css
 M starter-kit/docs/plan.md
 M starter-kit/sample-agent.diff
 M starter-kit/submission.md
?? starter-kit/cateringbox-order/backend/src/test/java/com/cateringbox/Stage3DeliverAndReportApiTest.java

# npm run build (trong starter-kit/cateringbox-order/frontend/)
vite v5.4.21 building for production...
✓ 32 modules transformed.
dist/index.html                   0.42 kB │ gzip:  0.29 kB
dist/assets/index-BVYdgchz.css    1.88 kB │ gzip:  0.71 kB
dist/assets/index-DKRhBgar.js   153.26 kB │ gzip: 48.82 kB
✓ built in 406ms

Nhận xét phạm vi sửa đổi:
- Toàn bộ thay đổi mã nguồn đều nằm gọn trong phạm vi yêu cầu tại `backend/` và `frontend/` (cùng các tệp tài liệu `agent.md`, `docs/spec.md`, `docs/plan.md`, `submission.md`), không sửa `.env`, `init.sql`, `build.gradle` hay các tệp wrapper ngoài phạm vi.
- Riêng tệp `starter-kit/sample-agent.diff` được dùng làm nơi lưu checkpoint `git diff` qua từng chặng theo quy trình làm việc đã thống nhất; trước khi nộp cuối cùng có thể giữ nguyên hoặc khôi phục bản gốc bằng `git checkout 12e8b12 -- starter-kit/sample-agent.diff` nếu cần giữ đúng file mẫu ban đầu của đề bài.
```

