# Kế Hoạch Triển Khai (Implementation Plan) – CateringBox (`cateringbox-order`)

- **Tài liệu đặc tả tham chiếu:** `starter-kit/docs/spec.md`
- **Tài liệu quy ước kỹ thuật:** `starter-kit/agent.md`
- **Chiến lược thực hiện:** Chia thành **3 chặng độc lập theo thứ tự đặc tả Mục 2 $\rightarrow$ Mục 3 $\rightarrow$ Mục 4** (tương ứng các hạng mục **4.1 $\rightarrow$ 4.2 $\rightarrow$ 4.3**). Mỗi chặng hoàn thiện trọn vẹn từ Backend, Database (nếu có), Frontend đến kiểm thử xác minh trước khi chuyển sang chặng kế tiếp.

---

## Quy Tắc Checkpoint Bắt Buộc Sau Mỗi Chặng

> **[!IMPORTANT] Quy trình dừng & phản hồi mã nguồn sau mỗi chặng**
> Sau khi hoàn tất triển khai và kiểm thử **từng chặng (Chặng 1, Chặng 2, Chặng 3)**, bắt buộc thực hiện đúng 3 bước sau trước khi làm tiếp:
> 1. **Ghi nhận thay đổi bằng `git diff`:** Chạy lệnh `git diff` cho các thay đổi mã nguồn của chặng và ghi kết quả vào tệp **`sample-agent.diff`** (`starter-kit/sample-agent.diff`). *(Lưu ý: `starter-kit/sample-agent.diff` hiện đã có sẵn nội dung mẫu cho mục 4.4 trong đề bài — cần xác nhận lại với người dùng trước khi ghi đè trực tiếp hoặc sao lưu/ghi sang tệp diff riêng nếu muốn giữ nguyên bản gốc mục 4.4).*
> 2. **Báo cáo chặng:** Tóm tắt ngắn gọn các tệp đã thêm/sửa, kết quả chạy build (`backend` + `frontend`) và kết quả các ca kiểm thử của chặng.
> 3. **Dừng lại và hỏi người dùng:** Hỏi rõ người dùng muốn **tiếp tục sang chặng kế tiếp** hay **phản hồi / yêu cầu chỉnh sửa mã nguồn** của chặng vừa làm. **Không tự ý chuyển chặng khi chưa có xác nhận.**

---

## Tổng Quan Lộ Trình 3 Chặng

| Chặng | Phạm vi theo `spec.md` | Nội dung cốt lõi | Điểm kiểm soát (Checkpoint) |
|---|---|---|---|
| **Chặng 1** | **Mục 2** *(4.1)* | Sửa lỗi tạo đơn vượt suất còn lại, lọc đơn theo ngày giao kết hợp trạng thái, xác nhận đơn + UI tương ứng | Build xanh, pass `TC-4.1-01..10`, ghi `git diff` vào `sample-agent.diff`, hỏi người dùng |
| **Chặng 2** | **Mục 3** *(4.2)* & **Mục 4.2** *(Chốt bếp)* | Tăng số suất có tính phí bậc thang, quy tắc tự quyết chốt bếp `TODAY + 1`, lưu lịch sử MySQL (`order_quantity_histories`), API & UI xem lịch sử bền vững | Build xanh, pass `TC-4.2-01..07` & `TC-4.3-01`, F5 giữ lịch sử, ghi `git diff` vào `sample-agent.diff`, hỏi người dùng |
| **Chặng 3** | **Mục 4** *(4.3)* | Giao đơn đúng ngày `TODAY`, tính phí dịch vụ & VAT bằng số học số nguyên, báo cáo theo ngày giao + UI giao đơn & báo cáo | Build xanh, pass `TC-4.3-02..08`, kiểm thử hồi quy toàn hệ thống, ghi `git diff` vào `sample-agent.diff`, hỏi người dùng |

---

## Chặng 1 – Thực Hiện Đặc Tả Mục 2 (4.1: Sửa Lỗi Tạo Đơn, Lọc Theo Ngày Giao & Xác Nhận Đơn)

**Mục tiêu:** Chặn tạo đơn vượt số suất còn lại (`remainingQuota`), mở rộng bộ lọc danh sách đơn theo ngày giao kết hợp trạng thái, bổ sung nghiệp vụ xác nhận đơn từ `PENDING` sang `CONFIRMED` trên cả Backend và Frontend.

### Danh sách Task Chặng 1

- [x] **Task 1.1 – Chuẩn hóa cấu hình parse JSON & xử lý ngoại lệ đầu vào (Backend Foundation)**
  - `backend/src/main/resources/application.properties`: thêm `spring.jackson.deserialization.accept-float-as-int=false` để mọi trường số nguyên (`quantity`, `newQuantity`, `lateMinutes`) khi nhận số thực lẻ (VD `10.5`) đều trả về `400 Bad Request` thay vì tự cắt phần thập phân.
  - `backend/src/main/java/com/cateringbox/exception/GlobalExceptionHandler.java`: bổ sung handler cho `MethodArgumentTypeMismatchException` trả `400 Bad Request` với `{ "error": "..." }` khi tham số đường dẫn/query sai kiểu.

- [x] **Task 1.2 – Tính `remainingQuota` & Sửa lỗi tạo đơn vượt số suất còn lại (`POST /api/orders`)**
  - `backend/src/main/java/com/cateringbox/repository/MealOrderRepository.java`: thêm truy vấn tính tổng `quantity` của các đơn giữ suất (`status <> OrderStatus.CANCELLED`) theo `menuItemId` và `deliveryDate` (trả về `0` nếu chưa có đơn).
  - `backend/src/main/java/com/cateringbox/service/MealOrderService.java`:
    - Tạo hàm dùng chung `calculateRemainingQuota(MenuItem menuItem, LocalDate deliveryDate)`.
    - Cập nhật `createOrder(CreateOrderRequest request)` (gắn `@Transactional`): giữ nguyên toàn bộ kiểm tra đầu vào hiện tại (`400`/`404`), bổ sung kiểm tra nếu `quantity > remaining` $\rightarrow$ ném `ApiException(HttpStatus.CONFLICT, ...)` (`409`); nếu `quantity <= remaining` (bao gồm `==`) $\rightarrow$ lưu và trả `201 Created`.

- [x] **Task 1.3 – Mở rộng lọc danh sách đơn theo ngày giao kết hợp trạng thái (`GET /api/orders`)**
  - `backend/src/main/java/com/cateringbox/service/MealOrderService.java`: mở rộng `listOrders(String statusFilter, String dateFilter)`:
    - Kiểm tra `dateFilter` bằng `parseStrictDate(dateFilter, "date")` khi không rỗng (sai định dạng/lịch $\rightarrow$ `400`).
    - Lọc kết hợp đồng thời `status` và `deliveryDate` theo thứ tự `id ASC`.
  - `backend/src/main/java/com/cateringbox/controller/MealOrderController.java`: cập nhật `GET /api/orders` nhận thêm `@RequestParam(required = false) String date`.

- [x] **Task 1.4 – Bổ sung nghiệp vụ Xác nhận đơn (`POST /api/orders/{id}/confirm`)**
  - `backend/src/main/java/com/cateringbox/service/MealOrderService.java`: thêm `confirmOrder(Long orderId)` (`@Transactional`):
    1. Tìm đơn theo `id` (không thấy $\rightarrow$ `404`).
    2. Kiểm tra `status == PENDING` (trạng thái khác $\rightarrow$ `409`).
    3. Kiểm tra `!deliveryDate.isBefore(getToday())` (`deliveryDate < TODAY` $\rightarrow$ `409`; `deliveryDate == TODAY` vẫn xác nhận được).
    4. Đổi `status = OrderStatus.CONFIRMED` và lưu DB.
  - `backend/src/main/java/com/cateringbox/controller/MealOrderController.java`: thêm `@PostMapping("/{id}/confirm")` trả `200 OK` `{ "order": ... }`.

- [x] **Task 1.5 – Cập nhật Giao diện React cho Chặng 1**
  - `frontend/src/api/ordersApi.js`: cập nhật `fetchOrders({ status, date })` gửi query `date`; thêm `confirmOrder(orderId)`.
  - `frontend/src/App.jsx` & `frontend/src/styles.css`:
    - Bổ sung ô chọn ngày giao (`<input type="date">`) và nút `Xoá lọc ngày` trong `.filter-row`, đồng bộ lọc kết hợp cùng ô trạng thái.
    - Bổ sung cột `Thao tác` trong bảng đơn hàng với nút **`Xác nhận`** cho các đơn `PENDING`, hiển thị banner thông báo thành công/lỗi rõ ràng và tự tải lại danh sách.

- [x] **Task 1.6 – Build & Kiểm thử Chặng 1**
  - Biên dịch Backend (`gradlew.bat compileJava test`) và Frontend (`npm run build`).
  - Nạp mới `init.sql`, chạy kiểm thử đầy đủ các ca `TC-4.1-01` đến `TC-4.1-10` trong `spec.md` (API và thao tác trên trình duyệt).

- [x] **Task 1.7 – Checkpoint Chặng 1 (Bắt buộc)**
  - Thực hiện `git diff` cho toàn bộ thay đổi của Chặng 1 và ghi vào `sample-agent.diff`.
  - Trình bày tóm tắt kết quả Chặng 1 và **dừng lại hỏi người dùng** xem tiếp tục sang Chặng 2 hay phản hồi chỉnh sửa mã nguồn.

---

## Chặng 2 – Thực Hiện Đặc Tả Mục 3 (4.2: Tăng Số Suất Có Tính Phí & Lưu Lịch Sử)

**Mục tiêu:** Cho phép tăng số suất đơn `PENDING`/`CONFIRMED` theo đúng giới hạn suất/lần, số lần tối đa, hạn mức còn lại và **quy tắc tự quyết chốt bếp (`TODAY + 1`)**, tính phí bậc thang 2 mức, lưu bền vững lịch sử vào MySQL và hiển thị trên UI.

### Danh sách Task Chặng 2

- [x] **Task 2.1 – Tạo Entity & Repository bảng lịch sử `order_quantity_histories`**
  - Tạo mới `backend/src/main/java/com/cateringbox/model/OrderQuantityHistory.java`:
    - `@Entity`, `@Table(name = "order_quantity_histories")`.
    - Các cột: `id`, `orderId` (liên kết khóa ngoại tới `meal_orders(id)`), `oldQuantity`, `newQuantity`, `addedQuantity`, `fee`, `modifiedDate`.
    - Viết Java 17 thuần (getter/setter tường minh, không dùng Lombok). Khi khởi động Backend, Hibernate `ddl-auto=update` tự đồng bộ bảng mới vào MySQL.
  - Tạo mới `backend/src/main/java/com/cateringbox/repository/OrderQuantityHistoryRepository.java` với truy vấn `findByOrderIdOrderByIdAsc(Long orderId)`.

- [x] **Task 2.2 – Tạo DTO cho Tăng số suất**
  - Tạo mới `backend/src/main/java/com/cateringbox/dto/IncreaseQuantityRequest.java` (`Integer newQuantity`).
  - Tạo mới `backend/src/main/java/com/cateringbox/dto/IncreaseQuantityResponse.java` (`MealOrder order`, `int fee`, `List<OrderQuantityHistory> history`).

- [x] **Task 2.3 – Triển khai Service & Controller Tăng số suất và Xem lịch sử**
  - `backend/src/main/java/com/cateringbox/service/MealOrderService.java`:
    - Thêm hằng số: `MAX_ADDED_QUANTITY_PER_MODIFICATION = 30`, `MAX_MODIFY_COUNT = 2`, `TIER1_LIMIT = 10`.
    - Thêm `increaseOrderQuantity(Long orderId, IncreaseQuantityRequest request)` (`@Transactional`):
      1. Tìm đơn `orderId` (`404` nếu không tồn tại).
      2. Kiểm tra `request != null && request.getNewQuantity() != null`; tính `addedQuantity = newQuantity - order.getQuantity()`, bắt buộc `1 <= addedQuantity <= 30` (sai $\rightarrow$ `400`).
      3. Kiểm tra trạng thái chỉ nhận `PENDING` hoặc `CONFIRMED` (`DELIVERED`/`CANCELLED` $\rightarrow$ `409`).
      4. Kiểm tra ngày giao:
         - `deliveryDate <= TODAY` $\rightarrow$ `409` (đã tới hoặc qua ngày giao).
         - `deliveryDate == TODAY + 1` $\rightarrow$ `409` (**Quy tắc tự quyết giờ chốt bếp** tại Mục 4.2 của `spec.md`).
      5. Kiểm tra `order.getModifyCount() < 2` (nếu `>= 2` $\rightarrow$ `409`).
      6. Kiểm tra `addedQuantity <= calculateRemainingQuota(order.getMenuItem(), order.getDeliveryDate())` (vượt quá $\rightarrow$ `409`, giữ nguyên đơn).
      7. Tính `fee` bằng số học số nguyên theo `order.getUnitPrice()` (`1..10`: `100%`, `11+`: `90%`).
      8. Cập nhật `order` (`quantity`, `modifyCount + 1`, `addedAmount + fee`, giữ nguyên `baseAmount`), lưu `meal_orders`.
      9. Tạo và lưu `OrderQuantityHistory` với `modifiedDate = getToday()`.
      10. Trả về `IncreaseQuantityResponse(savedOrder, fee, historyList)`.
    - Thêm `getOrderHistory(Long orderId)`: kiểm tra đơn tồn tại (`404`), trả danh sách lịch sử theo `id ASC`.
  - `backend/src/main/java/com/cateringbox/controller/MealOrderController.java`:
    - Thêm `@PostMapping("/{id}/increase-quantity")`.
    - Thêm `@GetMapping("/{id}/history")` trả `{ "orderId": id, "history": [...] }`.

- [x] **Task 2.4 – Cập nhật Giao diện React cho Chặng 2**
  - `frontend/src/api/ordersApi.js`: thêm `increaseOrderQuantity(orderId, newQuantity)` và `fetchOrderHistory(orderId)`.
  - `frontend/src/App.jsx` & `frontend/src/styles.css`:
    - Hiển thị số lần đã tăng (`modifyCount/2`) ở cột số suất.
    - Thêm nút **`Tăng suất`** (trên đơn `PENDING` / `CONFIRMED`) mở form/panel nhập `newQuantity`, hiển thị phí tăng suất `fee` khi thành công và cập nhật ngay danh sách + lịch sử.
    - Thêm nút **`Lịch sử`** trên từng dòng đơn để mở panel/khối hiển thị danh sách lịch sử tăng suất lấy trực tiếp từ `GET /api/orders/{id}/history` (đảm bảo khi tải lại trang `F5`, bấm xem lại vẫn còn đầy đủ dữ liệu từ MySQL).

- [x] **Task 2.5 – Build & Kiểm thử Chặng 2**
  - Biên dịch Backend và Frontend (`npm run build`).
  - Nạp mới `init.sql`, chạy kiểm thử đầy đủ `TC-4.2-01` đến `TC-4.2-07` và `TC-4.3-01` (kiểm chứng quy tắc chốt bếp đơn `#3` ngày `2026-12-17` trả `409`, đơn `#5` ngày `2026-12-18` trả `200`, tải lại trang `F5` kiểm tra lịch sử còn nguyên).

- [x] **Task 2.6 – Checkpoint Chặng 2 (Bắt buộc)**
  - Thực hiện `git diff` cho toàn bộ thay đổi tính đến hết Chặng 2 và ghi vào `sample-agent.diff`.
  - Trình bày tóm tắt kết quả Chặng 2 và **dừng lại hỏi người dùng** xem tiếp tục sang Chặng 3 hay phản hồi chỉnh sửa mã nguồn.

---

## Chặng 3 – Thực Hiện Đặc Tả Mục 4 (4.3: Giao Đơn, Phí Dịch Vụ, VAT & Báo Cáo Ngày Giao)

**Mục tiêu:** Hoàn thiện vòng đời giao đơn đúng ngày `TODAY`, tính phí dịch vụ & thuế VAT chính xác tuyệt đối bằng số nguyên, khóa đơn sau `DELIVERED`, và cung cấp API + UI báo cáo thống kê theo ngày giao.

### Danh sách Task Chặng 3

- [ ] **Task 3.1 – Tạo DTO cho Giao đơn & Báo cáo ngày giao**
  - Tạo mới `backend/src/main/java/com/cateringbox/dto/DeliverOrderRequest.java` (`Integer lateMinutes`).
  - Tạo mới `backend/src/main/java/com/cateringbox/dto/DailyReportResponse.java` (`String date`, `int deliveredOrders`, `int deliveredQuantity`, `int totalDailyLimit`, `int occupancyRate`, `int revenue`).

- [ ] **Task 3.2 – Triển khai Service & Controller Giao đơn (`POST /api/orders/{id}/deliver`)**
  - `backend/src/main/java/com/cateringbox/service/MealOrderService.java`: thêm `deliverOrder(Long orderId, DeliverOrderRequest request)` (`@Transactional`):
    1. Tìm đơn `orderId` (`404`).
    2. Xác định `lateMinutes = (request == null || request.getLateMinutes() == null) ? 0 : request.getLateMinutes()`. Nếu `lateMinutes < 0` $\rightarrow$ `400`.
    3. Kiểm tra `order.getStatus() == OrderStatus.CONFIRMED` (trạng thái khác $\rightarrow$ `409`).
    4. Kiểm tra `order.getDeliveryDate().equals(getToday())` (ngày khác $\rightarrow$ `409`).
    5. Tính tiền bằng số học số nguyên:
       - `subtotal = order.getBaseAmount() + order.getAddedAmount()`
       - `serviceFee`: `0` nếu `lateMinutes >= 30`; ngược lại `min(150_000, ((subtotal * 5L + 99_999L) / 100_000L) * 1000L)`
       - `vatAmount`: `(((subtotal + serviceFee) * 8L + 50_000L) / 100_000L) * 1000L`
       - `totalAmount = subtotal + serviceFee + vatAmount`
    6. Lưu `lateMinutes`, `serviceFee`, `vatAmount`, `totalAmount`, `status = DELIVERED`, `deliveredDate = getToday()`, trả `order` đã cập nhật.
  - `backend/src/main/java/com/cateringbox/controller/MealOrderController.java`: thêm `@PostMapping("/{id}/deliver")` nhận `@RequestBody(required = false) DeliverOrderRequest`.

- [ ] **Task 3.3 – Triển khai Repository, Service & Controller Báo cáo ngày giao (`GET /api/reports/daily`)**
  - `backend/src/main/java/com/cateringbox/repository/MealOrderRepository.java`: thêm `findByStatusAndDeliveryDateOrderByIdAsc(OrderStatus status, LocalDate deliveryDate)`.
  - `backend/src/main/java/com/cateringbox/service/MealOrderService.java`: thêm `getDailyReport(String rawDate)`:
    1. Kiểm tra `rawDate` qua `parseStrictDate(rawDate, "date")` (thiếu/rỗng/sai lịch $\rightarrow$ `400`).
    2. Lấy các đơn `DELIVERED` có `deliveryDate == targetDate`.
    3. Tính `deliveredOrders`, `deliveredQuantity`, `totalDailyLimit` (tổng `dailyLimit` tất cả món từ `menuItemRepository`), `occupancyRate` (làm tròn `0,5` lên bằng số nguyên), và `revenue` (tổng `totalAmount`).
  - Tạo mới `backend/src/main/java/com/cateringbox/controller/ReportController.java` phục vụ `@GetMapping("/api/reports/daily")`.

- [ ] **Task 3.4 – Cập nhật Giao diện React cho Chặng 3**
  - `frontend/src/api/ordersApi.js`: thêm `deliverOrder(orderId, lateMinutes)` và `fetchDailyReport(date)`.
  - `frontend/src/App.jsx` & `frontend/src/styles.css`:
    - Trên đơn `CONFIRMED`, thêm nút **`Giao đơn`** mở ô nhập `lateMinutes` (không bắt buộc, để trống mặc định `0`), gửi API và cập nhật lại danh sách.
    - Mở rộng bảng đơn hiển thị rõ chi tiết tài chính cho đơn `DELIVERED`: Phí dịch vụ, VAT, Tổng thanh toán, số phút trễ (nếu có).
    - Thêm thẻ **`Báo cáo theo ngày giao`** (chọn ngày + nút `Xem báo cáo`) hiển thị rõ 4 chỉ số: Số đơn đã giao, Tổng số suất đã giao (`/ totalDailyLimit`), Tỷ lệ lấp đầy (`%`), Doanh thu (`VND`).

- [ ] **Task 3.5 – Build, Kiểm thử Chặng 3 & Kiểm thử Hồi quy Toàn hệ thống**
  - Biên dịch Backend và chạy `npm run build` tại `frontend/` đảm bảo không lỗi cú pháp, không lỗi console.
  - Kiểm thử đầy đủ các ca `TC-4.3-02` đến `TC-4.3-08` (đặc biệt các ca tính phí dịch vụ làm tròn lên `1.224.000 -> 62.000`, chạm trần `150.000`, trễ `29` vs `30` phút, hậu kiểm sau `DELIVERED`, báo cáo ngày `2026-12-15` và ngày không hợp lệ).
  - Kiểm thử hồi quy các chức năng nền (`GET /api/health`, `GET /api/menu-items`, chặn tạo đơn `< 5` suất) và kiểm tra `git status` / `git diff --stat` không sửa tệp ngoài phạm vi.

- [ ] **Task 3.6 – Checkpoint Chặng 3 (Bắt buộc)**
  - Thực hiện `git diff` cho toàn bộ thay đổi và ghi vào `sample-agent.diff`.
  - Trình bày tổng kết toàn bộ Chặng 3 và **dừng lại hỏi người dùng** xem xác nhận hoàn tất hay cần phản hồi/chỉnh sửa thêm.
