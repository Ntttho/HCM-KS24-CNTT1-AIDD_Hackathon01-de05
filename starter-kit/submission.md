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
(Lệnh hoặc thao tác đã chạy)
```

```text
(Kết quả)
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
(Dán kết quả tại đây)
```

