# Tài Liệu Quy Ước & Nghiệp Vụ Dự Án – CateringBox (`cateringbox-order`)

Tài liệu này định nghĩa toàn bộ **quy tắc kỹ thuật, quy tắc sửa đổi tệp, kiến trúc hệ thống (Database – Backend – Frontend), logic nghiệp vụ cốt lõi và đặc tả chi tiết các API Endpoint** cho hệ thống quản lý đơn đặt suất ăn công nghiệp **CateringBox**. Agent khi tham gia phát triển hoặc chỉnh sửa mã nguồn bắt buộc tuân thủ nghiêm ngặt tài liệu này.

---

## 1. Tổng Quan Hệ Thống & Quy Ước Nền Tảng

**CateringBox (`cateringbox-order`)** là ứng dụng nội bộ phục vụ bếp ăn công nghiệp nấu và giao suất ăn trưa cho các doanh nghiệp.

### 1.1. Công nghệ & Cổng dịch vụ
- **Database:** MySQL 8 (`cateringbox_db`, bảng mã `utf8mb4_unicode_ci`).
- **Backend:** Java 17 + Spring Boot 3.3.5 + Spring Data JPA, chạy bằng Gradle Wrapper (`gradlew` / `gradlew.bat`) tại cổng **`8080`**.
- **Frontend:** React + Vite (Node.js 18+), chạy tại cổng **`5173`**, cấu hình proxy chuyển tiếp `/api` sang `http://localhost:8080`.

### 1.2. Quy ước nền bất biến của hệ thống
1. **Ngày hiện tại của hệ thống (`TODAY`):**
   - Luôn đọc từ cấu hình `cateringbox.today` (nạp từ biến `CATERINGBOX_TODAY` trong tệp `.env`, mặc định `2026-12-16`) thông qua `MealOrderService.getToday()`.
   - **Tuyệt đối không** sử dụng `LocalDate.now()`, `new Date()` hay giờ máy chủ cho bất kỳ logic kiểm tra ngày giao, ngày thực hiện tăng suất hay ngày giao hàng thực tế nào.
2. **Đơn vị tiền tệ:**
   - Toàn bộ giá trị tiền (`unitPrice`, `baseAmount`, `addedAmount`, `fee`, `serviceFee`, `vatAmount`, `totalAmount`, `revenue`) đều là **số nguyên VND** (`int` / `long` trong Java, `INT` trong MySQL).
   - Không lưu số thực dấu phẩy động; mọi phép tính phần trăm phải thực hiện bằng số học số nguyên chuẩn xác theo đúng quy tắc làm tròn của từng nghiệp vụ.
3. **Chuẩn định dạng ngày tháng:**
   - Mọi chuỗi ngày trao đổi qua API đều theo chuẩn ISO nghiêm ngặt `YYYY-MM-DD` (kiểm tra cả biểu thức chính quy `^\d{4}-\d{2}-\d{2}$` lẫn tính hợp lệ của lịch thực tế qua `LocalDate.parse`, ví dụ `2026-13-01` hoặc `2026-02-30` là ngày không hợp lệ).
4. **Chuẩn phản hồi lỗi API:**
   - Mọi lỗi nghiệp vụ hoặc dữ liệu đầu vào đều trả về JSON thống nhất:
     ```json
     { "error": "Thông điệp mô tả lỗi rõ ràng" }
     ```
   - Phân loại mã trạng thái HTTP bắt buộc:
     - `400 Bad Request`: Thiếu tham số bắt buộc, sai kiểu dữ liệu, JSON sai cú pháp, ngày sai định dạng/lịch, hoặc giá trị số nằm ngoài miền hợp lệ cơ bản (ví dụ `quantity < 5`, `lateMinutes < 0`, `newQuantity <= quantity`, số suất tăng thêm `> 30`).
     - `404 Not Found`: Không tìm thấy tài nguyên theo ID (`menuItemId` hoặc `orderId` không tồn tại).
     - `409 Conflict`: Vi phạm trạng thái đơn hàng, vi phạm quy tắc ngày giao/giờ chốt bếp, vượt quá số lần tăng suất tối đa, hoặc vượt quá số suất còn lại của món trong ngày.

---

## 2. Quy Tắc Riêng Của Dự Án

### 2.1. Quy tắc sửa file & an toàn kho mã
1. **Các tệp và thư mục cấm sửa hoặc cấm đưa lên Git:**
   - **Không commit** tệp `.env`, các thư mục sinh tự động `backend/build/`, `backend/.gradle/`, `frontend/node_modules/`, `frontend/dist/`, `.idea/`, `*.iml`, `*.log`.
   - **Không thay đổi** giá trị `CATERINGBOX_TODAY=2026-12-16` trong `.env` / `.env.example` / `application.properties`.
   - **Không phá vỡ cấu trúc gốc** của `database/init.sql` đối với 2 bảng `menu_items` và `meal_orders`. Lưu ý: mỗi lần chạy lại `database/init.sql`, toàn bộ database `cateringbox_db` sẽ bị `DROP` và tạo lại (cần dừng Backend trước khi chạy `init.sql`, sau đó khởi động lại Backend để Hibernate tự động đồng bộ bảng mới).
2. **Ràng buộc thư viện Backend (`build.gradle`):**
   - Dự án chỉ sử dụng `spring-boot-starter-web`, `spring-boot-starter-data-jpa` và `mysql-connector-j`.
   - **Không sử dụng Lombok** (`@Data`, `@Getter`, `@Setter`, `@Builder`...) và **không sử dụng Jakarta Validation** (`@Valid`, `@NotNull`, `@Min`...) để tránh lỗi biên dịch và tránh phát sinh thêm phụ thuộc mạng. Viết Java 17 thuần (getter/setter tường minh cho `@Entity`, class hoặc `record` cho DTO) và kiểm tra hợp lệ bằng `ApiException`.
3. **Quy tắc đặt tên (Naming Conventions):**
   - Mọi tên tệp mới, class, interface, phương thức, biến, bảng MySQL và cột mới bắt buộc đặt bằng **tiếng Anh có nghĩa**:
     - Java / JS Class & React Component: `PascalCase` (VD: `OrderQuantityHistory`, `IncreaseQuantityRequest`).
     - Biến, hàm, trường JSON: `camelCase` (VD: `newQuantity`, `lateMinutes`, `deliveredOrders`).
     - Bảng & cột MySQL: `snake_case` (VD: `order_quantity_histories`, `old_quantity`, `modified_date`).
   - Nhãn giao diện người dùng (React UI) hiển thị bằng **tiếng Việt có dấu**, rõ ràng, định dạng tiền tệ có phân tách hàng nghìn kèm hậu tố `VND`.
4. **Quy tắc phạm vi chỉnh sửa & bảo toàn tính năng:**
   - Chỉ chỉnh sửa/thêm mới đúng các tệp thuộc phạm vi tính năng trong `backend/` và `frontend/` (cùng DDL bổ sung nếu cần). Không sửa lan sang các tệp cấu hình wrapper hay tài nguyên ngoài phạm vi.
   - Tuyệt đối **không viết cứng (hard-code)** ID món, ID đơn, tên công ty, ngày tháng hay số tiền theo dữ liệu mẫu. Toàn bộ công thức phải tính động từ dữ liệu trong MySQL để hoạt động chính xác trên mọi bộ dữ liệu khác nhau có cùng schema.
   - Bảo toàn 100% các chức năng đã có sẵn: `GET /api/health`, `GET /api/menu-items`, lọc đơn theo trạng thái, chặn tạo đơn dưới 5 suất.
   - Sau mỗi thay đổi ở Frontend, lệnh `npm run build` tại `frontend/` phải biên dịch thành công, không có lỗi cú pháp và không phát sinh lỗi đỏ trên trình duyệt (Browser Console).

### 2.2. Quy tắc tính năng & Logic nghiệp vụ cốt lõi

#### A. Vòng đời trạng thái đơn hàng (`OrderStatus`)
Hệ thống có 4 trạng thái đơn:
- `PENDING`: Chờ xác nhận (trạng thái mặc định ngay sau khi tạo đơn).
- `CONFIRMED`: Đã xác nhận.
- `DELIVERED`: Đã giao thành công.
- `CANCELLED`: Đã huỷ (tồn tại sẵn trong dữ liệu).

**Luồng chuyển trạng thái hợp lệ (một chiều):**
- `PENDING` $\rightarrow$ `CONFIRMED` (qua nghiệp vụ **Xác nhận đơn**).
- `CONFIRMED` $\rightarrow$ `DELIVERED` (qua nghiệp vụ **Giao đơn**).
- Khi đơn đã ở trạng thái `DELIVERED` hoặc `CANCELLED`: mọi thao tác **Xác nhận đơn**, **Tăng số suất** hoặc **Giao lại đơn** đều bị từ chối với mã `409 Conflict`.

#### B. Quy tắc Đơn giữ suất & Công thức Số suất còn lại (`remainingQuota`)
- **Đơn giữ suất:** Các đơn có trạng thái `PENDING`, `CONFIRMED`, hoặc `DELIVERED`.
- **Đơn không giữ suất:** Các đơn có trạng thái `CANCELLED` (không tính vào tổng suất đã đặt trong ngày).
- **Công thức tính số suất còn lại** của một món `M` (có giới hạn `dailyLimit`) tại ngày giao `D`:
  $$\text{remainingQuota}(M, D) = \text{dailyLimit}(M) - \sum_{\substack{\text{order}.\text{menuItemId} = M \\ \text{order}.\text{deliveryDate} = D \\ \text{order}.\text{status} \neq \text{CANCELLED}}} \text{order}.\text{quantity}$$
- **Bất biến hệ thống:** `remainingQuota(M, D)` không bao giờ được âm (`>= 0`).
  - Khi tạo đơn mới: nếu `quantity > remainingQuota` $\rightarrow$ trả về `409 Conflict`; nếu `quantity == remainingQuota` $\rightarrow$ cho phép tạo (`201 Created`).
  - Khi tăng suất đơn hiện có: gọi `addedQuantity = newQuantity - currentQuantity`. Nếu `addedQuantity > remainingQuota` $\rightarrow$ trả về `409 Conflict` và giữ nguyên đơn; nếu `addedQuantity == remainingQuota` $\rightarrow$ cho phép tăng.

#### C. Quy tắc Tạo đơn & Lọc danh sách đơn
1. **Tạo đơn:**
   - `companyName`: bắt buộc, sau khi `trim()` không được rỗng (`400`).
   - `menuItemId`: bắt buộc (`400`), phải tồn tại trong bảng `menu_items` (`404`).
   - `deliveryDate`: bắt buộc, đúng định dạng `YYYY-MM-DD`, và phải **sau ngày hiện tại** (`deliveryDate > TODAY`, nếu `<= TODAY` trả về `400`).
   - `quantity`: bắt buộc, số nguyên `>= 5` (`400`).
   - Kiểm tra hạn mức: `quantity <= remainingQuota(menuItemId, deliveryDate)` (vượt quá trả về `409`).
   - Khi lưu: `unitPrice = menuItem.unitPrice`, `baseAmount = quantity * unitPrice`, `status = PENDING`, các cột đếm và phí phát sinh khởi tạo bằng `0`, `deliveredDate = null`.
2. **Lọc danh sách đơn:**
   - Danh sách đơn luôn sắp xếp tăng dần theo `id` (`ORDER BY id ASC`).
   - Hỗ trợ lọc theo `status` (nếu truyền giá trị ngoài 4 trạng thái chuẩn $\rightarrow$ `400`), lọc theo ngày giao `date` (nếu truyền chuỗi ngày sai định dạng hoặc ngày không tồn tại $\rightarrow$ `400`), và **kết hợp đồng thời cả `status` lẫn `date`**. Nếu bỏ trống tham số nào thì không lọc theo tiêu chí đó.

#### D. Quy tắc Xác nhận đơn
- Chỉ áp dụng cho đơn tồn tại (`404` nếu không có) và đang ở trạng thái `PENDING` (trạng thái khác $\rightarrow$ `409`).
- Ràng buộc ngày giao: chỉ xác nhận được đơn chưa qua ngày giao (`deliveryDate >= TODAY`).
  - Nếu `deliveryDate < TODAY` (ngày giao đã qua) $\rightarrow$ `409 Conflict`.
  - Nếu `deliveryDate == TODAY` (giao ngay hôm nay) $\rightarrow$ **hợp lệ**, vẫn xác nhận được.
- Cập nhật `status = CONFIRMED`.

#### E. Quy tắc Tăng số suất, Tính phí bậc thang & Lưu lịch sử
1. **Điều kiện trạng thái & tồn tại:**
   - Đơn phải tồn tại (`404` nếu không tìm thấy).
   - Đơn phải có trạng thái `PENDING` hoặc `CONFIRMED`. Nếu là `DELIVERED` hoặc `CANCELLED` $\rightarrow$ `409 Conflict`.
2. **Điều kiện số suất mới (`newQuantity`):**
   - `newQuantity` bắt buộc là số nguyên, phải **lớn hơn** số suất hiện tại (`newQuantity > order.quantity`).
   - Số suất tăng thêm mỗi lần: `addedQuantity = newQuantity - order.quantity` phải nằm trong đoạn `[1, 30]` (mỗi lần thêm tối đa 30 suất).
   - Nếu thiếu `newQuantity`, không phải số nguyên, `newQuantity <= order.quantity`, hoặc `addedQuantity > 30` $\rightarrow$ `400 Bad Request`.
3. **Điều kiện ngày giao & Quy tắc riêng về Giờ chốt bếp (`TODAY + 1`):**
   - Đơn đã tới hoặc đã qua ngày giao (`deliveryDate <= TODAY`) $\rightarrow$ `409 Conflict`.
   - **Quy tắc chốt bếp đối với đơn giao ngày mai (`deliveryDate == TODAY + 1`):**
     - *Vấn đề nghiệp vụ:* Bếp ăn công nghiệp chốt tổng số suất của ngày giao `D` vào lúc `15:00` ngày `D - 1`. Do hệ thống chỉ quản lý theo ngày (không lưu giờ), mọi đơn có ngày giao vào ngày mai (`deliveryDate == TODAY + 1`) đều được coi là **đã qua giờ chốt bếp**. Hệ thống cần quy định rõ cách xử lý khi khách yêu cầu tăng suất cho đơn giao ngày mai.
     - *Quyết định của dự án:* **Không cho phép tăng suất** đối với đơn có ngày giao vào ngày mai (`deliveryDate == TODAY + 1`), trả về mã lỗi **`409 Conflict`** với thông báo rõ ràng (ví dụ: `"Cannot increase quantity after kitchen cutoff time for tomorrow's delivery"`). Chỉ cho phép tăng suất đối với các đơn có `deliveryDate > TODAY + 1` (tức từ `TODAY + 2` trở đi). Lưu ý: Giờ chốt bếp chỉ chặn nghiệp vụ **Tăng suất**, không ảnh hưởng đến nghiệp vụ Tạo đơn mới hay Xác nhận đơn.
     - *Lý do nghiệp vụ:* Bếp ăn công nghiệp phải chốt đơn đặt nguyên liệu tươi sống và phân ca sơ chế với nhà cung cấp từ 15:00 hôm trước; vì hệ thống không lưu dấu thời gian theo giờ nên việc khóa tăng suất ở mốc `TODAY + 1` giúp đảm bảo kỷ luật vận hành bếp, tránh vỡ kế hoạch nguyên liệu và giao trễ hàng loạt.
     - *Kịch bản kiểm chứng:* Với `TODAY = 2026-12-16`, gửi yêu cầu tăng suất cho đơn có `deliveryDate = 2026-12-17` (đang ở trạng thái `PENDING` hoặc `CONFIRMED`, số lần tăng `< 2`, số suất thêm hợp lệ và còn đủ suất) $\rightarrow$ hệ thống từ chối với HTTP `409 Conflict` và giữ nguyên số suất cũ; trong khi đơn có `deliveryDate >= 2026-12-18` thoả điều kiện thì tăng suất thành công (`200 OK`).
4. **Điều kiện số lần tăng & hạn mức món:**
   - Mỗi đơn chỉ được tăng suất **tối đa 2 lần** (`modifyCount < 2`). Nếu `modifyCount >= 2` $\rightarrow$ `409 Conflict`.
   - Số suất tăng thêm không được vượt quá số suất còn lại của món trong ngày giao đó (`addedQuantity <= remainingQuota`). Nếu vượt quá $\rightarrow$ `409 Conflict`, toàn bộ thông tin đơn giữ nguyên.
5. **Công thức tính phí tăng suất (`fee`):**
   - Tính riêng cho từng lần tăng, dựa trên **`order.unitPrice`** (đơn giá đã chốt trên đơn lúc tạo):
     - Từ suất thêm thứ `1` đến thứ `10` (`tier1 = min(addedQuantity, 10)`): tính **`100%`** đơn giá.
     - Từ suất thêm thứ `11` trở đi (`tier2 = max(0, addedQuantity - 10)`): tính **`90%`** đơn giá.
   - Công thức số nguyên:
     ```java
     int tier1 = Math.min(addedQuantity, 10);
     int tier2 = Math.max(0, addedQuantity - 10);
     int fee = (int) (tier1 * (long) unitPrice + (tier2 * (long) unitPrice * 9 + 5) / 10);
     ```
   - *Ví dụ đối chiếu:* `unitPrice = 45.000`, thêm `15` suất $\rightarrow$ `10 * 45.000 + 5 * 40.500 = 652.500 VND`.
6. **Cập nhật dữ liệu & Lưu lịch sử (trong một Transaction):**
   - Cập nhật trên `meal_orders`:
     - `quantity = newQuantity`
     - `modifyCount = modifyCount + 1`
     - `addedAmount = addedAmount + fee`
     - (`baseAmount` giữ nguyên không đổi vì `baseAmount` là tiền suất lúc tạo đơn).
   - Lưu thêm 1 bản ghi vào bảng lịch sử trong MySQL gồm: `orderId`, `oldQuantity`, `newQuantity`, `addedQuantity`, `fee`, và `modifiedDate = TODAY`.

#### F. Quy tắc Giao đơn, Tính phí dịch vụ & Thuế VAT
1. **Điều kiện giao đơn:**
   - Đơn phải tồn tại (`404` nếu không tìm thấy).
   - Đơn bắt buộc đang ở trạng thái `CONFIRMED` (nếu là `PENDING`, `DELIVERED`, hoặc `CANCELLED` $\rightarrow$ `409 Conflict`).
   - Chỉ được giao đúng vào ngày giao hàng (`order.deliveryDate.equals(TODAY)`). Nếu `deliveryDate` khác `TODAY` (trước hoặc sau `TODAY`) $\rightarrow$ `409 Conflict`.
2. **Tham số số phút giao trễ (`lateMinutes`):**
   - Không bắt buộc: nếu body rỗng `{}` hoặc `lateMinutes == null` thì mặc định `lateMinutes = 0`.
   - Nếu có truyền: phải là số nguyên `>= 0`. Nếu âm (`< 0`), không phải số nguyên (chuỗi chữ, số thực lẻ...) $\rightarrow$ `400 Bad Request`.
3. **Công thức tính tiền thanh toán khi giao đơn:**
   - **Tạm tính (`subtotal`):**
     $$\text{subtotal} = \text{baseAmount} + \text{addedAmount}$$
   - **Phí dịch vụ (`serviceFee`):**
     - Nếu giao trễ **từ 30 phút trở lên** (`lateMinutes >= 30`): `serviceFee = 0` (trễ từ 0 đến 29 phút vẫn tính phí dịch vụ bình thường).
     - Nếu `lateMinutes < 30`: bằng `5%` của `subtotal`, **làm tròn lên đến hàng nghìn**, và **tối đa `150.000`**.
     - Công thức số học số nguyên tuyệt đối chính xác (không sai số float):
       ```java
       int serviceFee = 0;
       if (lateMinutes < 30) {
         long roundedUp5Percent = (((long) subtotal * 5 + 99_999L) / 100_000L) * 1000L;
         serviceFee = (int) Math.min(150_000L, roundedUp5Percent);
       }
       ```
     - *Ví dụ đối chiếu:*
       - `subtotal = 1.350.000`, `lateMinutes = 0`: `5% = 67.500` $\rightarrow$ làm tròn lên `68.000`.
       - `subtotal = 1.224.000`, `lateMinutes = 0`: `5% = 61.200` $\rightarrow$ làm tròn lên `62.000`.
       - `subtotal = 3.200.000`, `lateMinutes = 0`: `5% = 160.000` $\rightarrow$ chạm trần `150.000`.
   - **Thuế VAT (`vatAmount`):**
     - Bằng `8%` của `(subtotal + serviceFee)`, **làm tròn đến hàng nghìn gần nhất (phần lẻ từ `500` trở lên thì làm tròn lên)**.
     - Công thức số học số nguyên tuyệt đối chính xác:
       ```java
       long taxable = (long) subtotal + serviceFee;
       int vatAmount = (int) (((taxable * 8L + 50_000L) / 100_000L) * 1000L);
       ```
     - *Ví dụ đối chiếu:* `subtotal = 1.350.000`, `serviceFee = 68.000` $\rightarrow$ `taxable = 1.418.000` $\rightarrow$ `8% = 113.440` $\rightarrow$ `113.000`.
   - **Tổng tiền (`totalAmount`):**
     $$\text{totalAmount} = \text{subtotal} + \text{serviceFee} + \text{vatAmount}$$
4. **Cập nhật khi giao thành công:**
   - Lưu `lateMinutes`, `serviceFee`, `vatAmount`, `totalAmount`.
   - Đổi `status = DELIVERED` và gán `deliveredDate = TODAY`.

#### G. Quy tắc Báo cáo theo ngày giao
- Nhận tham số bắt buộc `date` (`YYYY-MM-DD`). Nếu thiếu `date`, rỗng, hoặc ngày sai định dạng/lịch $\rightarrow$ `400 Bad Request`.
- Tập đơn thống kê: chỉ tính các đơn có **`status == DELIVERED`** và **`deliveryDate == date`**.
- Các chỉ số cần tính:
  1. **Số đơn đã giao (`deliveredOrders`):** số lượng đơn thoả điều kiện (không có đơn nào $\rightarrow$ `0`).
  2. **Tổng số suất đã giao (`deliveredQuantity`):** tổng `quantity` của các đơn trên (không có đơn nào $\rightarrow$ `0`).
  3. **Tổng năng lực suất/ngày (`totalDailyLimit`):** tổng `dailyLimit` của **tất cả các món** trong bảng `menu_items`.
  4. **Tỷ lệ lấp đầy (`occupancyRate`, đơn vị `%`):**
     - Công thức: `deliveredQuantity * 100 / totalDailyLimit`, **làm tròn đến số nguyên gần nhất (`0.5` làm tròn lên)**.
     - Công thức số nguyên an toàn:
       ```java
       int occupancyRate = totalDailyLimit == 0
           ? 0
           : (int) (((long) deliveredQuantity * 100L * 2L + totalDailyLimit) / (2L * totalDailyLimit));
       ```
     - *Ví dụ đối chiếu:* giao `100` suất trên tổng `250` suất $\rightarrow$ `40%`; giao `90` suất trên tổng `240` suất (`37.5%`) $\rightarrow$ `38%`.
  5. **Doanh thu (`revenue`):** tổng `totalAmount` của các đơn `DELIVERED` trong ngày `date` (không có đơn nào $\rightarrow$ `0`).

#### H. Phạm vi không thực hiện (Out of Scope)
- Không xây dựng chức năng đăng nhập, đăng ký hay phân quyền người dùng.
- Không làm chức năng giảm số suất, đổi món ăn, đổi tên công ty, đổi ngày giao hoặc huỷ đơn (`CANCELLED`) từ giao diện/API.
- Không làm chức năng thêm/sửa/xoá danh mục món ăn (`menu_items`).

---

## 3. Cấu Trúc Dự Án: Database – Backend – Frontend

```text
cateringbox-order/
├── .env                        # Cấu hình kết nối MySQL local & CATERINGBOX_TODAY (không commit)
├── .env.example                # Mẫu biến môi trường
├── .gitignore                  # Danh sách loại trừ Git
├── database/
│   └── init.sql                # Script khởi tạo schema gốc và dữ liệu mẫu
├── backend/                    # Ứng dụng Spring Boot 3 (Java 17, cổng 8080)
└── frontend/                   # Ứng dụng React + Vite (cổng 5173)
```

### 3.1. Cấu trúc Database (MySQL 8 – `cateringbox_db`)

#### 1. Bảng `menu_items` (Đã có sẵn)
Lưu danh mục món ăn và năng lực phục vụ tối đa mỗi ngày.
| Cột | Kiểu dữ liệu | Ràng buộc | Ý nghĩa |
|---|---|---|---|
| `id` | `BIGINT` | `PK, AUTO_INCREMENT` | Mã định danh món ăn |
| `name` | `VARCHAR(100)` | `NOT NULL` | Tên món ăn |
| `unit_price` | `INT` | `NOT NULL` | Đơn giá hiện hành (VND/suất) |
| `daily_limit` | `INT` | `NOT NULL` | Số suất tối đa bếp nấu được mỗi ngày |

#### 2. Bảng `meal_orders` (Đã có sẵn đủ cột)
Lưu thông tin đơn đặt suất ăn và toàn bộ số liệu tài chính theo vòng đời đơn.
| Cột | Kiểu dữ liệu | Ràng buộc | Ý nghĩa |
|---|---|---|---|
| `id` | `BIGINT` | `PK, AUTO_INCREMENT` | Mã đơn đặt suất ăn |
| `menu_item_id` | `BIGINT` | `NOT NULL, FK -> menu_items(id)` | Món ăn được đặt |
| `company_name` | `VARCHAR(100)` | `NOT NULL` | Tên công ty đặt suất ăn |
| `delivery_date` | `DATE` | `NOT NULL` | Ngày hẹn giao suất ăn |
| `quantity` | `INT` | `NOT NULL` | Số suất hiện tại của đơn (sau các lần tăng nếu có) |
| `unit_price` | `INT` | `NOT NULL` | Đơn giá chốt tại thời điểm tạo đơn (VND) |
| `base_amount` | `INT` | `NOT NULL` | Tiền suất gốc lúc tạo đơn (`initialQuantity * unit_price`) |
| `status` | `VARCHAR(20)` | `NOT NULL, DEFAULT 'PENDING'` | Trạng thái: `PENDING`, `CONFIRMED`, `DELIVERED`, `CANCELLED` |
| `modify_count` | `INT` | `NOT NULL, DEFAULT 0` | Số lần đã tăng suất (`0..2`) |
| `added_amount` | `INT` | `NOT NULL, DEFAULT 0` | Tổng phí tăng suất cộng dồn của các lần tăng (VND) |
| `late_minutes` | `INT` | `NOT NULL, DEFAULT 0` | Số phút giao trễ khi giao đơn |
| `service_fee` | `INT` | `NOT NULL, DEFAULT 0` | Phí dịch vụ tính lúc giao đơn (VND) |
| `vat_amount` | `INT` | `NOT NULL, DEFAULT 0` | Tiền thuế VAT 8% tính lúc giao đơn (VND) |
| `total_amount` | `INT` | `NOT NULL, DEFAULT 0` | Tổng tiền thanh toán cuối cùng khi `DELIVERED` (VND) |
| `delivered_date` | `DATE` | `NULL` | Ngày thực tế hoàn tất giao đơn (`TODAY` khi giao) |

#### 3. Bảng `order_quantity_histories` (Thiết kế bổ sung cho lịch sử tăng suất)
- **Cơ chế khởi tạo:** Khai báo JPA `@Entity` `@Table(name = "order_quantity_histories")`. Nhờ cấu hình `spring.jpa.hibernate.ddl-auto=update` trong `application.properties`, Spring Boot sẽ **tự động tạo bảng này** ngay khi khởi động, đảm bảo hệ thống vẫn chạy đúng kể cả khi nạp một tệp `init.sql` khác chỉ chứa 2 bảng gốc. (Có thể bổ sung thêm câu lệnh `CREATE TABLE` tương ứng vào `database/init.sql` nếu cần đối chiếu).
- **Cấu trúc cột:**

| Cột | Kiểu dữ liệu | Ràng buộc | Ý nghĩa |
|---|---|---|---|
| `id` | `BIGINT` | `PK, AUTO_INCREMENT` | Mã bản ghi lịch sử tăng suất |
| `order_id` | `BIGINT` | `NOT NULL, FK -> meal_orders(id)` | Mã đơn hàng được tăng suất |
| `old_quantity` | `INT` | `NOT NULL` | Số suất trước khi tăng |
| `new_quantity` | `INT` | `NOT NULL` | Số suất sau khi tăng |
| `added_quantity` | `INT` | `NOT NULL` | Số suất tăng thêm ở lần này (`new - old`) |
| `fee` | `INT` | `NOT NULL` | Phí tăng suất của riêng lần này (VND) |
| `modified_date` | `DATE` | `NOT NULL` | Ngày thực hiện tăng suất (`= TODAY`) |

---

### 3.2. Cấu trúc Backend (`backend/src/main/java/com/cateringbox`)

Kiến trúc phân tầng chuẩn Spring Boot:

- **`config/`**
  - `CorsConfig.java` *(có sẵn)*: Cấu hình CORS cho phép Frontend gọi API.
- **`model/`**
  - `MenuItem.java` *(có sẵn)*: Entity ánh xạ bảng `menu_items`.
  - `MealOrder.java` *(có sẵn)*: Entity ánh xạ bảng `meal_orders`.
  - `OrderStatus.java` *(có sẵn)*: Enum `PENDING`, `CONFIRMED`, `DELIVERED`, `CANCELLED`.
  - `OrderQuantityHistory.java` *(mới)*: Entity ánh xạ bảng `order_quantity_histories` (chứa `id`, `orderId` hoặc `@ManyToOne`/`@JsonIgnore` `MealOrder`, `oldQuantity`, `newQuantity`, `addedQuantity`, `fee`, `modifiedDate`).
- **`repository/`**
  - `MenuItemRepository.java` *(có sẵn)*: Truy vấn danh sách món (`findAllByOrderByIdAsc()`).
  - `MealOrderRepository.java` *(có sẵn -> mở rộng)*: Bổ sung truy vấn tính tổng suất của các đơn giữ suất theo `menuItemId` + `deliveryDate` (`status <> CANCELLED`), lọc đơn theo `status` & `deliveryDate`, và truy vấn các đơn `DELIVERED` theo `deliveryDate` cho báo cáo.
  - `OrderQuantityHistoryRepository.java` *(mới)*: Truy vấn danh sách lịch sử của một đơn theo `orderId` sắp xếp `id ASC` (`findByOrderIdOrderByIdAsc(Long orderId)`).
- **`dto/`**
  - `ApiErrorResponse.java` *(có sẵn)*: `{ "error": "..." }`.
  - `CreateOrderRequest.java` *(có sẵn)*: Body tạo đơn.
  - `IncreaseQuantityRequest.java` *(mới)*: Body tăng suất (`Integer newQuantity`).
  - `IncreaseQuantityResponse.java` *(mới)*: Phản hồi tăng suất gồm `order`, `fee`, `history`.
  - `DeliverOrderRequest.java` *(mới)*: Body giao đơn (`Integer lateMinutes`).
  - `DailyReportResponse.java` *(mới)*: Phản hồi báo cáo ngày (`date`, `deliveredOrders`, `deliveredQuantity`, `totalDailyLimit`, `occupancyRate`, `revenue`).
- **`exception/`**
  - `ApiException.java` & `GlobalExceptionHandler.java` *(có sẵn -> mở rộng nếu cần)*: Bắt `ApiException`, `HttpMessageNotReadableException` (JSON sai kiểu, ví dụ truyền chuỗi `"abc"` vào trường `Integer` sẽ tự động trả `400 Bad Request` với `{ "error": "Invalid JSON payload" }`), và `MethodArgumentTypeMismatchException` để mọi lỗi đầu vào đều trả đúng cấu trúc `{ "error": "..." }`.
- **`service/`**
  - `MealOrderService.java` *(có sẵn -> mở rộng)*: Đặt toàn bộ logic kiểm tra điều kiện, tính số suất còn lại, tính phí bậc thang, phí dịch vụ, VAT, báo cáo ngày và quản lý `@Transactional`.
- **`controller/`**
  - `HealthController.java` *(có sẵn)*: `GET /api/health`.
  - `MenuItemController.java` *(có sẵn)*: `GET /api/menu-items`.
  - `MealOrderController.java` *(có sẵn -> mở rộng)*: Quản lý toàn bộ API `/api/orders/**`.
  - `ReportController.java` *(mới, hoặc đặt trong `MealOrderController`)*: Phục vụ API báo cáo theo ngày giao.

---

### 3.3. Cấu trúc Frontend (`frontend/src`)

```text
frontend/src/
├── main.jsx                # Điểm vào ứng dụng React
├── styles.css              # CSS giao diện bảng, thẻ card, bộ lọc, hộp thoại/panel, banner
├── App.jsx                 # Trang quản lý chính kết nối toàn bộ luồng nghiệp vụ
└── api/
    └── ordersApi.js        # Các hàm fetch gọi REST API Backend & chuẩn hóa xử lý lỗi data.error
```
*(Có thể tách thêm thư mục `frontend/src/components/` như `DailyReportCard.jsx`, `OrderHistoryModal.jsx` hoặc `DeliverOrderModal.jsx` nếu `App.jsx` dài, đảm bảo component gọn gàng, dễ bảo trì).*

**Yêu cầu chức năng trên Giao diện React:**
1. **Thanh thông tin & Thông báo (`Banner`):** Hiển thị ngày hệ thống `today` và thông báo xanh (thành công) / đỏ (lỗi `data.error` từ Backend) rõ ràng cho mọi thao tác.
2. **Biểu mẫu Tạo đơn:** Chọn món, nhập tên công ty, chọn ngày giao, nhập số suất (`>= 5`), nút `Tạo đơn`.
3. **Khu vực Báo cáo theo ngày giao:**
   - Ô chọn ngày báo cáo (`input type="date"`, mặc định có thể để ngày giao cần xem) và nút `Xem báo cáo`.
   - Hiển thị rõ 4 chỉ số: **Số đơn đã giao**, **Tổng số suất đã giao**, **Tỷ lệ lấp đầy (%)**, **Doanh thu (VND)**.
4. **Bộ lọc Danh sách đơn kết hợp:**
   - Ô chọn `Trạng thái` (`Tất cả`, `Chờ xác nhận`, `Đã xác nhận`, `Đã giao`, `Đã huỷ`).
   - Ô chọn `Ngày giao` (`input type="date"`) kèm nút `Xoá lọc ngày` để dễ quay về xem tất cả ngày. Hai bộ lọc hoạt động độc lập hoặc kết hợp cùng lúc.
5. **Bảng danh sách đơn & Các thao tác trên từng dòng đơn:**
   - Hiển thị đầy đủ thông tin đơn: ID, Món, Công ty, Ngày giao, Số suất (kèm số lần đã tăng `modifyCount/2`), Chi tiết tiền (Tiền suất + tăng suất; nếu đã `DELIVERED` hiển thị rõ Phí dịch vụ, VAT, Tổng thanh toán, số phút trễ), Trạng thái.
   - **Nút `Xác nhận`:** Hiển thị/kích hoạt cho đơn `PENDING` (gọi API xác nhận, làm mới danh sách).
   - **Nút `Tăng suất`:** Mở form/hộp thoại nhập `newQuantity` cho đơn `PENDING` / `CONFIRMED`, gửi API tăng suất, hiển thị phí tăng suất vừa tính và cập nhật ngay danh sách + lịch sử.
   - **Chỗ xem `Lịch sử tăng suất`:** Cho phép bấm xem danh sách các lần tăng suất của từng đơn (gọi API lấy lịch sử từ MySQL gồm số suất cũ $\rightarrow$ mới, số suất thêm, phí, ngày thực hiện). **Khi tải lại trang (F5), mở xem lịch sử của đơn vẫn hiển thị đầy đủ dữ liệu từ MySQL.**
   - **Nút `Giao đơn`:** Mở ô nhập `lateMinutes` (không bắt buộc, mặc định `0`) cho đơn `CONFIRMED`, gọi API giao đơn và hiển thị kết quả phí dịch vụ, VAT, tổng tiền.

---

## 4. Đặc Tả Chi Tiết Các API Endpoint

### Tổng hợp danh sách Endpoint

| STT | Method | Đường dẫn (Path) | Nhóm | Tóm tắt chức năng |
|---|---|---|---|---|
| 1 | `GET` | `/api/health` | Có sẵn | Kiểm tra trạng thái Backend và lấy ngày hệ thống `today` |
| 2 | `GET` | `/api/menu-items` | Có sẵn | Lấy danh sách thực đơn, đơn giá và giới hạn suất/ngày |
| 3 | `GET` | `/api/orders` | Mở rộng | Lấy danh sách đơn, hỗ trợ lọc kết hợp theo `status` và `date` |
| 4 | `POST` | `/api/orders` | Sửa lỗi | Tạo đơn mới (bổ sung kiểm tra không vượt số suất còn lại) |
| 5 | `POST` | `/api/orders/{id}/confirm` | Mới | Xác nhận đơn từ `PENDING` sang `CONFIRMED` |
| 6 | `POST` | `/api/orders/{id}/increase-quantity` | Mới | Tăng số suất ăn, tính phí bậc thang và lưu lịch sử vào MySQL |
| 7 | `GET` | `/api/orders/{id}/history` | Mới | Xem danh sách lịch sử các lần tăng suất của đơn `{id}` |
| 8 | `POST` | `/api/orders/{id}/deliver` | Mới | Giao đơn đúng ngày `TODAY`, tính phí dịch vụ, VAT và tổng tiền |
| 9 | `GET` | `/api/reports/daily` | Mới | Xem báo cáo ngày giao (số đơn, số suất, tỷ lệ lấp đầy, doanh thu) |

---

### 4.1. `GET /api/health` *(Có sẵn – giữ nguyên)*
- **Chức năng:** Kiểm tra dịch vụ Backend đang hoạt động và trả về ngày hiện tại của hệ thống.
- **Phản hồi `200 OK`:**
  ```json
  { "ok": true, "today": "2026-12-16" }
  ```

---

### 4.2. `GET /api/menu-items` *(Có sẵn – giữ nguyên)*
- **Chức năng:** Trả về toàn bộ danh sách món ăn sắp xếp theo `id` tăng dần.
- **Phản hồi `200 OK`:**
  ```json
  {
    "menuItems": [
      { "id": 1, "name": "Com ga xoi mo", "unitPrice": 45000, "dailyLimit": 60 }
    ]
  }
  ```

---

### 4.3. `GET /api/orders` *(Mở rộng thêm lọc `date`)*
- **Chức năng:** Lấy danh sách đơn đặt suất ăn sắp xếp theo `id` tăng dần, cho phép lọc theo trạng thái, ngày giao, hoặc kết hợp đồng thời cả hai.
- **Query Parameters (đều không bắt buộc):**
  - `status`: `PENDING` | `CONFIRMED` | `DELIVERED` | `CANCELLED` (nếu rỗng thì bỏ qua).
  - `date`: Chuỗi ngày giao định dạng `YYYY-MM-DD` (nếu rỗng thì bỏ qua).
- **Xử lý:**
  1. Nếu `status` có truyền và không rỗng: parse sang `OrderStatus` (sai giá trị $\rightarrow$ `400`).
  2. Nếu `date` có truyền và không rỗng: kiểm tra bằng `parseStrictDate(date, "date")` (sai định dạng hoặc ngày không hợp lệ như `2026-13-01` $\rightarrow$ `400`).
  3. Lọc các đơn thoả tất cả điều kiện được truyền, trả về theo thứ tự `id` tăng dần.
- **Phản hồi `200 OK`:**
  ```json
  { "orders": [ { "id": 5, "companyName": "Cong ty Tan Tien", "...": "..." } ] }
  ```
- **Mã lỗi:** `400 Bad Request` nếu `status` hoặc `date` không hợp lệ.

---

### 4.4. `POST /api/orders` *(Sửa lỗi vượt số suất còn lại)*
- **Chức năng:** Tạo đơn đặt suất ăn mới ở trạng thái `PENDING`.
- **Request Body:**
  ```json
  {
    "menuItemId": 4,
    "companyName": "Cong ty ABC",
    "deliveryDate": "2026-12-19",
    "quantity": 5
  }
  ```
- **Xử lý & Thứ tự kiểm tra:**
  1. Kiểm tra `companyName` khác rỗng (`400`), `menuItemId` khác null (`400`).
  2. Tìm `MenuItem` theo `menuItemId` (không có $\rightarrow$ `404`).
  3. Parse `deliveryDate` chuẩn `YYYY-MM-DD` và kiểm tra `deliveryDate > TODAY` (sai $\rightarrow$ `400`).
  4. Kiểm tra `quantity != null && quantity >= 5` (sai $\rightarrow$ `400`).
  5. Tính `remainingQuota` của `menuItemId` tại `deliveryDate` (tổng suất các đơn khác `CANCELLED`). Nếu `quantity > remainingQuota` $\rightarrow$ ném `409 Conflict` (nếu `quantity == remainingQuota` vẫn cho tạo bình thường).
  6. Lưu đơn mới với `unitPrice = menuItem.unitPrice`, `baseAmount = quantity * unitPrice`, `status = PENDING`.
- **Phản hồi `201 Created`:**
  ```json
  { "order": { "id": 23, "status": "PENDING", "...": "..." } }
  ```
- **Mã lỗi:** `400` (dữ liệu đầu vào sai), `404` (món không tồn tại), `409` (vượt số suất còn lại trong ngày).

---

### 4.5. `POST /api/orders/{id}/confirm` *(Mới)*
- **Chức năng:** Xác nhận đơn đặt suất ăn, chuyển trạng thái từ `PENDING` sang `CONFIRMED`.
- **Path Variable:** `id` (Long) – mã đơn hàng.
- **Request Body:** Không yêu cầu body.
- **Xử lý & Thứ tự kiểm tra:**
  1. Tìm đơn theo `id` (không tồn tại $\rightarrow$ `404`).
  2. Kiểm tra `order.status == PENDING` (nếu đang là `CONFIRMED`, `DELIVERED`, hoặc `CANCELLED` $\rightarrow$ `409`).
  3. Kiểm tra `order.deliveryDate >= TODAY` (nếu `deliveryDate < TODAY` $\rightarrow$ `409`; nếu `deliveryDate == TODAY` vẫn xác nhận được).
  4. Cập nhật `order.status = CONFIRMED`, lưu DB.
- **Phản hồi `200 OK`:**
  ```json
  { "order": { "id": 2, "status": "CONFIRMED", "...": "..." } }
  ```
- **Mã lỗi:** `404` (đơn không tồn tại), `409` (sai trạng thái hoặc đã qua ngày giao).

---

### 4.6. `POST /api/orders/{id}/increase-quantity` *(Mới)*
- **Chức năng:** Tăng số suất của đơn hiện có, tính phí tăng suất theo bậc thang, cập nhật đơn và lưu bản ghi lịch sử vào MySQL.
- **Path Variable:** `id` (Long) – mã đơn hàng.
- **Request Body:**
  ```json
  { "newQuantity": 35 }
  ```
- **Xử lý & Thứ tự kiểm tra (trong `@Transactional`):**
  1. Tìm đơn theo `id` (không tồn tại $\rightarrow$ `404`).
  2. Kiểm tra `newQuantity`: nếu `request == null || newQuantity == null` $\rightarrow$ `400`. Tính `addedQuantity = newQuantity - order.quantity`. Nếu `addedQuantity <= 0` hoặc `addedQuantity > 30` $\rightarrow$ `400`. *(Lưu ý: nếu client gửi chuỗi hoặc số thập phân cho `newQuantity`, `GlobalExceptionHandler` trả `400`)*.
  3. Kiểm tra trạng thái đơn: chỉ chấp nhận `PENDING` hoặc `CONFIRMED` (nếu `DELIVERED` hoặc `CANCELLED` $\rightarrow$ `409`).
  4. Kiểm tra ngày giao & giờ chốt bếp:
     - Nếu `order.deliveryDate <= TODAY` $\rightarrow$ `409` (đã tới hoặc qua ngày giao).
     - Nếu `order.deliveryDate.equals(TODAY.plusDays(1))` $\rightarrow$ `409` (đơn giao ngày mai đã qua giờ chốt bếp theo quy tắc dự án).
  5. Kiểm tra số lần tăng suất: nếu `order.modifyCount >= 2` $\rightarrow$ `409` (tối đa 2 lần/đơn).
  6. Kiểm tra số suất còn lại của món trong `order.deliveryDate`: nếu `addedQuantity > remainingQuota` $\rightarrow$ `409`.
  7. Tính phí `fee` của lần tăng này theo `order.unitPrice`: 10 suất thêm đầu `100%`, từ suất thêm thứ 11 tính `90%`.
  8. Cập nhật đơn: `oldQuantity = order.quantity`, `order.quantity = newQuantity`, `order.modifyCount += 1`, `order.addedAmount += fee`, lưu `meal_orders`.
  9. Tạo và lưu bản ghi `OrderQuantityHistory` (`orderId`, `oldQuantity`, `newQuantity`, `addedQuantity`, `fee`, `modifiedDate = TODAY`).
  10. Truy vấn toàn bộ danh sách lịch sử tăng suất của đơn này (`ORDER BY id ASC`) để trả về.
- **Phản hồi `200 OK`:**
  ```json
  {
    "order": {
      "id": 5,
      "quantity": 45,
      "modifyCount": 1,
      "addedAmount": 225000,
      "...": "..."
    },
    "fee": 225000,
    "history": [
      {
        "id": 1,
        "orderId": 5,
        "oldQuantity": 40,
        "newQuantity": 45,
        "addedQuantity": 5,
        "fee": 225000,
        "modifiedDate": "2026-12-16"
      }
    ]
  }
  ```
- **Mã lỗi:** `400` (`newQuantity` thiếu, `<= quantity`, hoặc tăng quá 30 suất), `404` (đơn không tồn tại), `409` (sai trạng thái, đã tới ngày giao, qua giờ chốt bếp ngày mai, quá 2 lần tăng, hoặc vượt số suất còn lại).

---

### 4.7. `GET /api/orders/{id}/history` *(Mới)*
- **Chức năng:** Lấy danh sách lịch sử tất cả các lần tăng suất đã lưu trong MySQL của một đơn hàng (đảm bảo khi tải lại trang giao diện vẫn xem lại được đầy đủ lịch sử).
- **Path Variable:** `id` (Long) – mã đơn hàng.
- **Xử lý:**
  1. Kiểm tra đơn `id` có tồn tại trong `meal_orders` không (không tồn tại $\rightarrow$ `404`).
  2. Lấy danh sách `OrderQuantityHistory` theo `orderId = id` sắp xếp `id ASC` (nếu đơn chưa từng có bản ghi trong bảng lịch sử thì trả mảng rỗng `[]`).
- **Phản hồi `200 OK`:**
  ```json
  {
    "orderId": 5,
    "history": [
      {
        "id": 1,
        "orderId": 5,
        "oldQuantity": 40,
        "newQuantity": 45,
        "addedQuantity": 5,
        "fee": 225000,
        "modifiedDate": "2026-12-16"
      }
    ]
  }
  ```
- **Mã lỗi:** `404` (đơn không tồn tại).

---

### 4.8. `POST /api/orders/{id}/deliver` *(Mới)*
- **Chức năng:** Xác nhận giao đơn thành công trong ngày hôm nay, tính tạm tính, phí dịch vụ, thuế VAT và tổng tiền thanh toán.
- **Path Variable:** `id` (Long) – mã đơn hàng.
- **Request Body (không bắt buộc; nếu gửi có thể để `{}` hoặc truyền `lateMinutes`):**
  ```json
  { "lateMinutes": 10 }
  ```
- **Xử lý & Thứ tự kiểm tra:**
  1. Tìm đơn theo `id` (không tồn tại $\rightarrow$ `404`).
  2. Xử lý `lateMinutes`: nếu body `null` hoặc `request.lateMinutes == null` $\rightarrow$ gán `lateMinutes = 0`. Nếu `lateMinutes < 0` $\rightarrow$ `400` (nếu truyền kiểu không phải số nguyên như chuỗi chữ hoặc số thực lẻ $\rightarrow$ `400`).
  3. Kiểm tra trạng thái: bắt buộc `order.status == CONFIRMED` (trạng thái khác $\rightarrow$ `409`).
  4. Kiểm tra ngày giao: bắt buộc `order.deliveryDate.equals(TODAY)` (ngày khác $\rightarrow$ `409`).
  5. Tính toán số tiền:
     - `subtotal = order.baseAmount + order.addedAmount`
     - `serviceFee`: `0` nếu `lateMinutes >= 30`; ngược lại `min(150000, roundUpToThousand(5% * subtotal))`
     - `vatAmount`: `roundHalfUpToThousand(8% * (subtotal + serviceFee))`
     - `totalAmount = subtotal + serviceFee + vatAmount`
  6. Cập nhật đơn: `lateMinutes`, `serviceFee`, `vatAmount`, `totalAmount`, `status = DELIVERED`, `deliveredDate = TODAY`, lưu vào MySQL.
- **Phản hồi `200 OK`:**
  ```json
  {
    "order": {
      "id": 1,
      "status": "DELIVERED",
      "baseAmount": 1350000,
      "addedAmount": 0,
      "lateMinutes": 0,
      "serviceFee": 68000,
      "vatAmount": 113000,
      "totalAmount": 1531000,
      "deliveredDate": "2026-12-16",
      "...": "..."
    }
  }
  ```
- **Mã lỗi:** `400` (`lateMinutes` âm hoặc không phải số nguyên), `404` (đơn không tồn tại), `409` (đơn không ở trạng thái `CONFIRMED` hoặc ngày giao không phải `TODAY`).

---

### 4.9. `GET /api/reports/daily` *(Mới)*
- **Chức năng:** Thống kê hiệu quả giao hàng và doanh thu theo một ngày giao cụ thể.
- **Query Parameter (bắt buộc):**
  - `date`: Chuỗi ngày định dạng `YYYY-MM-DD` (VD: `/api/reports/daily?date=2026-12-15`).
- **Xử lý:**
  1. Kiểm tra `date` bằng `parseStrictDate(date, "date")`: nếu thiếu `date`, rỗng, hoặc ngày không hợp lệ $\rightarrow$ `400`.
  2. Lấy tất cả các đơn có `status == DELIVERED` và `deliveryDate == targetDate`.
  3. Tính `deliveredOrders = orders.size()`.
  4. Tính `deliveredQuantity = SUM(order.quantity)`.
  5. Tính `totalDailyLimit = SUM(menuItem.dailyLimit)` trên toàn bộ bảng `menu_items`.
  6. Tính `occupancyRate = roundHalfUp(deliveredQuantity * 100.0 / totalDailyLimit)` (số nguyên `%`, `0.5` làm tròn lên; nếu `totalDailyLimit == 0` thì bằng `0`).
  7. Tính `revenue = SUM(order.totalAmount)`.
- **Phản hồi `200 OK`:**
  ```json
  {
    "date": "2026-12-15",
    "deliveredOrders": 4,
    "deliveredQuantity": 100,
    "totalDailyLimit": 250,
    "occupancyRate": 40,
    "revenue": 5338000
  }
  ```
- **Mã lỗi:** `400 Bad Request` (thiếu tham số `date` hoặc ngày sai định dạng/lịch).
