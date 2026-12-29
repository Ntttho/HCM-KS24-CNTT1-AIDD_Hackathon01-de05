# Đặc Tả Yêu Cầu Phần Mềm (SRS) – Dự Án CateringBox (`cateringbox-order`)

- **Phiên bản:** 1.0
- **Phạm vi:** Đặc tả chi tiết các yêu cầu nghiệp vụ, dữ liệu, API, giao diện và ca kiểm thử cho các hạng mục **4.1**, **4.2**, **4.3**.
- **Tài liệu quy ước liên quan:** `starter-kit/agent.md`

---

## 1. Bối Cảnh Hệ Thống & Quy Ước Chung

### 1.1. Quy ước nền bất biến
1. **Ngày hiện tại của hệ thống (`TODAY`):**
   - Toàn bộ nghiệp vụ kiểm tra ngày giao, chốt bếp, ghi nhận ngày tăng suất (`modifiedDate`) và ngày giao thực tế (`deliveredDate`) bắt buộc sử dụng ngày cấu hình `cateringbox.today` (biến môi trường `CATERINGBOX_TODAY`, mặc định trong dữ liệu mẫu là **`2026-12-16`**).
   - Không sử dụng giờ/ngày hệ thống của máy chủ (`LocalDate.now()`, `new Date()`).
2. **Định dạng ngày tháng (`YYYY-MM-DD`):**
   - Mọi tham số ngày trên Query String hoặc JSON Body phải khớp nghiêm ngặt định dạng `^\d{4}-\d{2}-\d{2}$` và là ngày lịch hợp lệ (ví dụ: `2026-13-01`, `2026-02-30`, `18-12-2026` đều không hợp lệ $\rightarrow$ `400 Bad Request`).
3. **Đơn vị tiền tệ & Số học số nguyên:**
   - Mọi số tiền (`unitPrice`, `baseAmount`, `addedAmount`, `fee`, `serviceFee`, `vatAmount`, `totalAmount`, `revenue`) đều lưu và trả về dưới dạng **số nguyên VND** (`INT` / `int`).
   - Mọi trường số lượng/số phút (`quantity`, `newQuantity`, `lateMinutes`) phải là **số nguyên**; nếu truyền chuỗi ký tự, giá trị `boolean` hoặc số thập phân lẻ (ví dụ `10.5`) $\rightarrow$ `400 Bad Request`.
4. **Chuẩn phản hồi lỗi API:**
   - Cấu trúc JSON thống nhất cho mọi lỗi:
     ```json
     { "error": "Thông điệp mô tả lỗi rõ ràng" }
     ```
   - Quy tắc mã trạng thái HTTP:
     - `400 Bad Request`: Thiếu tham số bắt buộc, sai định dạng JSON/kiểu dữ liệu, ngày không hợp lệ, hoặc giá trị nằm ngoài miền đầu vào cơ bản (`quantity < 5`, `newQuantity <= quantity`, số suất thêm `> 30`, `lateMinutes < 0`, `status` không thuộc tập hợp lệ).
     - `404 Not Found`: Không tìm thấy món ăn (`menuItemId`) hoặc đơn hàng (`orderId`) trong cơ sở dữ liệu.
     - `409 Conflict`: Xung đột trạng thái vòng đời đơn, vi phạm ràng buộc ngày giao/giờ chốt bếp, vượt quá số lần tăng suất tối đa (`2` lần), hoặc vượt quá số suất còn lại của món trong ngày giao.

### 1.2. Vòng đời trạng thái đơn & Công thức Số suất còn lại (`remainingQuota`)
- **Tập trạng thái đơn (`OrderStatus`):** `PENDING` (mặc định khi tạo), `CONFIRMED`, `DELIVERED`, `CANCELLED`.
- **Chuyển trạng thái hợp lệ (một chiều):**
  $$\text{PENDING} \xrightarrow{\text{Xác nhận đơn}} \text{CONFIRMED} \xrightarrow{\text{Giao đơn}} \text{DELIVERED}$$
  - Đơn đã `DELIVERED` hoặc `CANCELLED` là trạng thái kết thúc: mọi yêu cầu Xác nhận, Tăng suất hoặc Giao đơn đều trả về `409 Conflict`.
- **Quy tắc giữ suất:**
  - Các đơn ở trạng thái `PENDING`, `CONFIRMED`, `DELIVERED` **đều tính là đang giữ suất** của món trong ngày giao đó.
  - Các đơn ở trạng thái `CANCELLED` **không giữ suất**.
  - Công thức số suất còn lại của món $M$ tại ngày giao $D$:
    $$\text{remainingQuota}(M, D) = \text{dailyLimit}(M) - \sum_{\substack{o.\text{menuItemId} = M \\ o.\text{deliveryDate} = D \\ o.\text{status} \neq \text{CANCELLED}}} o.\text{quantity}$$

---

## 2. Đặc Tả Yêu Cầu Mục 4.1: Sửa Lỗi Tạo Đơn, Lọc Theo Ngày Giao & Xác Nhận Đơn

### 2.1. Sửa lỗi tạo đơn vượt số suất còn lại (`POST /api/orders`)

#### Mô tả vấn đề & Mục tiêu
- **Hiện trạng lỗi:** Hệ thống hiện chỉ kiểm tra `quantity >= 5` mà chưa kiểm tra số suất còn lại của món trong ngày giao, dẫn đến tạo được đơn vượt quá `dailyLimit` (ví dụ trong `init.sql`: món `#4` có `dailyLimit = 30`, ngày `2026-12-19` đơn `#4` đã giữ `25` suất tức còn `5` suất, nhưng tạo đơn mới `10` suất vẫn thành công).
- **Yêu cầu sau khi sửa:** Chặn tạo đơn khi số suất vượt số suất còn lại (`409`), cho phép tạo khi nhỏ hơn hoặc bằng đúng số suất còn lại (`201`).

#### Quy tắc đầu vào & Thứ tự xử lý
1. Kiểm tra dữ liệu đầu vào hiện có (bảo toàn 100%):
   - `companyName` bắt buộc, sau `trim()` không rỗng $\rightarrow$ sai trả `400`.
   - `menuItemId` bắt buộc (`400`), phải tồn tại trong `menu_items` $\rightarrow$ không tồn tại trả `404`.
   - `deliveryDate` bắt buộc, đúng chuẩn `YYYY-MM-DD` và `deliveryDate > TODAY` $\rightarrow$ sai trả `400`.
   - `quantity` bắt buộc, là số nguyên `>= 5` $\rightarrow$ sai trả `400`.
2. **Kiểm tra số suất còn lại (bổ sung):**
   - Tính `remaining = remainingQuota(menuItemId, deliveryDate)`.
   - Nếu `quantity > remaining` $\rightarrow$ từ chối tạo đơn, trả về **`409 Conflict`**, không ghi bản ghi mới vào DB.
   - Nếu `quantity <= remaining` (bao gồm trường hợp biên `quantity == remaining`) $\rightarrow$ lưu đơn mới ở trạng thái `PENDING`, `unitPrice = menuItem.unitPrice`, `baseAmount = quantity * unitPrice`, trả về **`201 Created`** với `{ "order": { ... } }`.

---

### 2.2. Lọc danh sách đơn theo ngày giao (`GET /api/orders`)

#### Đặc tả API
- **Endpoint:** `GET /api/orders`
- **Query Parameters (không bắt buộc):**
  - `status`: `PENDING` | `CONFIRMED` | `DELIVERED` | `CANCELLED` (bỏ trống hoặc không truyền $\rightarrow$ không lọc theo trạng thái; giá trị khác $\rightarrow$ `400 Bad Request`).
  - `date`: Chuỗi ngày giao dạng `YYYY-MM-DD` (bỏ trống hoặc không truyền $\rightarrow$ không lọc theo ngày; sai định dạng hoặc ngày không có thật như `2026-13-01`, `2026-02-29` $\rightarrow$ `400 Bad Request`).
- **Quy tắc lọc & Sắp xếp:**
  - Nếu chỉ truyền `date`: trả về mọi đơn có `deliveryDate == date` (bao gồm cả đơn `CANCELLED`).
  - Nếu truyền đồng thời cả `date` và `status`: trả về các đơn thoả **cả hai** điều kiện (`deliveryDate == date AND status == status`).
  - Kết quả luôn sắp xếp theo `id` tăng dần (`ORDER BY id ASC`).
- **Phản hồi `200 OK`:** `{ "orders": [ ... ] }` (nếu không có đơn khớp thì trả mảng rỗng `[]`).
- **Đối chiếu dữ liệu mẫu (`init.sql`):**
  - `GET /api/orders?date=2026-12-18` $\rightarrow$ trả về 4 đơn: `#5`, `#6`, `#7`, `#8`.
  - `GET /api/orders?date=2026-12-18&status=PENDING` $\rightarrow$ trả về 2 đơn: `#5`, `#7`.
  - `GET /api/orders?date=2026-13-01` $\rightarrow$ trả về `400 Bad Request`.

#### Đặc tả Giao diện (UI)
- Trên thanh bộ lọc danh sách đơn, bổ sung ô chọn ngày giao (`<input type="date">`) đặt cạnh ô chọn trạng thái, kèm nút `Xoá lọc ngày` (hoặc cho phép xoá trắng ô ngày) để xem lại toàn bộ các ngày.
- Khi người dùng thay đổi trạng thái hoặc ngày giao, giao diện gọi lại `GET /api/orders` kết hợp đồng thời cả hai giá trị lọc hiện hành.

---

### 2.3. Xác nhận đơn (`POST /api/orders/{id}/confirm`)

#### Đặc tả API
- **Endpoint:** `POST /api/orders/{id}/confirm`
- **Path Variable:** `id` (mã đơn hàng). Không yêu cầu Request Body.
- **Quy tắc kiểm tra theo thứ tự:**
  1. **Tồn tại:** Không tìm thấy đơn `id` $\rightarrow$ **`404 Not Found`**.
  2. **Trạng thái:** Chỉ xác nhận được đơn đang ở trạng thái `PENDING`. Nếu đơn đang là `CONFIRMED`, `DELIVERED` hoặc `CANCELLED` $\rightarrow$ **`409 Conflict`**.
  3. **Ngày giao:**
     - Nếu ngày giao đã qua (`deliveryDate < TODAY`) $\rightarrow$ **`409 Conflict`**.
     - Nếu đơn giao đúng hôm nay hoặc tương lai (`deliveryDate >= TODAY`, ví dụ đơn `#2` có `deliveryDate = 2026-12-16 = TODAY`) $\rightarrow$ **hợp lệ**.
- **Kết quả thành công:**
  - Cập nhật `order.status = CONFIRMED` trong MySQL.
  - Phản hồi **`200 OK`**: `{ "order": { "id": 2, "status": "CONFIRMED", ... } }`.

#### Đặc tả Giao diện (UI)
- Tại bảng danh sách đơn, hiển thị nút **`Xác nhận`** trên các dòng đơn có trạng thái `PENDING`.
- Khi nhấn nút, gọi `POST /api/orders/{id}/confirm`, hiển thị thông báo thành công (hoặc thông báo lỗi đỏ nếu vi phạm như ngày giao đã qua) và cập nhật lại danh sách đơn.

---

## 3. Đặc Tả Yêu Cầu Mục 4.2: Tăng Số Suất Có Tính Phí & Lưu Lịch Sử

### 3.1. Mô hình dữ liệu lưu lịch sử trong MySQL
- Bổ sung bảng **`order_quantity_histories`** trong MySQL (ánh xạ qua JPA Entity `OrderQuantityHistory`, tự động đồng bộ qua Hibernate `ddl-auto=update` và tồn tại bền vững sau khi tải lại trang hoặc khởi động lại Backend):

| Tên cột | Kiểu dữ liệu | Ràng buộc | Mô tả |
|---|---|---|---|
| `id` | `BIGINT` | `PK, AUTO_INCREMENT` | Mã bản ghi lịch sử |
| `order_id` | `BIGINT` | `NOT NULL, FK -> meal_orders(id)` | Mã đơn hàng được tăng suất |
| `old_quantity` | `INT` | `NOT NULL` | Số suất trước lần tăng này |
| `new_quantity` | `INT` | `NOT NULL` | Số suất mới sau lần tăng này |
| `added_quantity` | `INT` | `NOT NULL` | Số suất tăng thêm (`new_quantity - old_quantity`) |
| `fee` | `INT` | `NOT NULL` | Phí tăng suất của riêng lần tăng này (VND) |
| `modified_date` | `DATE` | `NOT NULL` | Ngày thực hiện tăng suất (`= TODAY`) |

---

### 3.2. API Tăng số suất (`POST /api/orders/{id}/increase-quantity`)

#### Đầu vào
- **Path Variable:** `id` (mã đơn hàng).
- **Request Body:**
  ```json
  { "newQuantity": 35 }
  ```

#### Quy tắc kiểm tra & Xử lý (thực thi nguyên tử trong `@Transactional`)
1. **Tồn tại đơn:** Đơn `id` không tồn tại $\rightarrow$ **`404 Not Found`**.
2. **Kiểm tra `newQuantity` (`400 Bad Request`):**
   - Body rỗng/null, thiếu `newQuantity`, hoặc `newQuantity` không phải số nguyên $\rightarrow$ **`400 Bad Request`**.
   - Gọi `addedQuantity = newQuantity - order.quantity`.
   - Bắt buộc `newQuantity > order.quantity` (tức `addedQuantity >= 1`) và mỗi lần thêm tối đa `30` suất (`addedQuantity <= 30`). Nếu `addedQuantity <= 0` hoặc `addedQuantity > 30` $\rightarrow$ **`400 Bad Request`**.
3. **Kiểm tra trạng thái đơn (`409 Conflict`):**
   - Chỉ cho phép đơn ở trạng thái `PENDING` hoặc `CONFIRMED`.
   - Nếu đơn ở trạng thái `DELIVERED` hoặc `CANCELLED` $\rightarrow$ **`409 Conflict`**.
4. **Kiểm tra ngày giao & Giờ chốt bếp (`409 Conflict`):**
   - Đã tới hoặc đã qua ngày giao (`deliveryDate <= TODAY`) $\rightarrow$ **`409 Conflict`**.
   - Đơn giao ngày mai (`deliveryDate == TODAY + 1`, đã qua giờ chốt bếp theo quy tắc tự quyết tại **Mục 4.2 của tài liệu này / Mục 4.3 đề bài**) $\rightarrow$ **`409 Conflict`**.
   - Chỉ các đơn có `deliveryDate >= TODAY + 2` mới vượt qua bước kiểm tra ngày giao.
5. **Kiểm tra số lần tăng suất (`409 Conflict`):**
   - Mỗi đơn chỉ được tăng suất tối đa **2 lần** (`order.modifyCount < 2`).
   - Nếu `order.modifyCount >= 2` (ví dụ đơn `#9` trong `init.sql` đã có `modify_count = 2`) $\rightarrow$ **`409 Conflict`**.
6. **Kiểm tra số suất còn lại của món trong ngày giao (`409 Conflict`):**
   - Tính `remaining = remainingQuota(order.menuItem.id, order.deliveryDate)`.
   - Nếu `addedQuantity > remaining` $\rightarrow$ **`409 Conflict`**, toàn bộ dữ liệu đơn giữ nguyên.
   - Nếu `addedQuantity <= remaining` (bao gồm `addedQuantity == remaining`) $\rightarrow$ hợp lệ.
   - *Đối chiếu dữ liệu mẫu:* Đơn `#5` (món `#1` có `dailyLimit = 60`, giao ngày `2026-12-18`, đang đặt `40` suất); trong ngày `2026-12-18` món `#1` có `#5` (`40`) + `#6` (`15`) = `55` suất đã giữ $\rightarrow$ còn lại `5` suất. Đơn `#5` tăng lên `45` suất (thêm `5`) thành công; tăng lên `46` suất (thêm `6`) bị chặn `409`.
7. **Công thức tính phí tăng suất (`fee`):**
   - Tính riêng cho từng lần tăng, theo `unitPrice` đã lưu trên đơn (`order.unitPrice`):
     - Suất thêm thứ `1` đến thứ `10` (`tier1 = min(addedQuantity, 10)`): **`100%`** đơn giá.
     - Từ suất thêm thứ `11` trở đi (`tier2 = max(0, addedQuantity - 10)`): **`90%`** đơn giá.
     $$\text{fee} = \text{tier1} \times \text{unitPrice} + \left\lfloor \frac{\text{tier2} \times \text{unitPrice} \times 9 + 5}{10} \right\rfloor$$
   - *Ví dụ kiểm chứng:* `unitPrice = 45.000`, thêm `15` suất (`20` $\rightarrow$ `35`):
     $$\text{fee} = 10 \times 45.000 + 5 \times 40.500 = 450.000 + 202.500 = 652.500\text{ VND}$$
8. **Cập nhật DB & Phản hồi khi thành công:**
   - Cập nhật bảng `meal_orders`:
     - `quantity = newQuantity`
     - `modifyCount = modifyCount + 1`
     - `addedAmount = addedAmount + fee`
     - (`baseAmount` giữ nguyên giá trị ban đầu lúc tạo đơn).
   - Thêm mới 1 dòng vào bảng `order_quantity_histories` với `modifiedDate = TODAY`.
   - Phản hồi **`200 OK`** gồm đơn đã cập nhật, `fee` của lần tăng này và danh sách toàn bộ lịch sử `history` của đơn (sắp xếp theo thứ tự thực hiện `id ASC`):
     ```json
     {
       "order": {
         "id": 5,
         "quantity": 45,
         "modifyCount": 1,
         "addedAmount": 225000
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

---

### 3.3. API Xem lịch sử tăng suất (`GET /api/orders/{id}/history`) & Giao diện
- **Endpoint:** `GET /api/orders/{id}/history`
  - Nếu đơn `id` không tồn tại $\rightarrow$ **`404 Not Found`**.
  - Nếu đơn tồn tại $\rightarrow$ truy vấn bảng `order_quantity_histories` theo `order_id = id` (`ORDER BY id ASC`), trả về **`200 OK`**:
    ```json
    {
      "orderId": 5,
      "history": [ ... ]
    }
    ```
- **Giao diện (UI):**
  - Trên các dòng đơn `PENDING` hoặc `CONFIRMED`, có nút **`Tăng suất`** cho phép nhập số suất mới `newQuantity` và gửi yêu cầu. Khi thành công, hiển thị rõ phí tăng suất `fee` vừa tính và cập nhật lại đơn.
  - Mỗi đơn có nút/khu vực **`Lịch sử`** để xem chi tiết các lần tăng suất (số suất cũ, số suất mới, số suất thêm, phí, ngày thực hiện). Khi người dùng **tải lại trang (F5)**, bấm xem lịch sử sẽ gọi `GET /api/orders/{id}/history` để hiển thị đầy đủ dữ liệu đã lưu trong MySQL.

---

## 4. Đặc Tả Yêu Cầu Mục 4.3: Giao Đơn, Phí Dịch Vụ, VAT, Quy Tắc Tự Quyết & Báo Cáo

### 4.1. Giao đơn, tính phí dịch vụ và VAT (`POST /api/orders/{id}/deliver`)

#### Đầu vào
- **Endpoint:** `POST /api/orders/{id}/deliver`
- **Path Variable:** `id` (mã đơn hàng).
- **Request Body (không bắt buộc):**
  ```json
  { "lateMinutes": 0 }
  ```
  - Nếu không gửi body, gửi `{}` hoặc `"lateMinutes": null` $\rightarrow$ mặc định `lateMinutes = 0`.
  - Nếu có truyền `lateMinutes`: bắt buộc là số nguyên `>= 0`. Nếu âm (`< 0`), chuỗi không phải số, hoặc số thực lẻ $\rightarrow$ **`400 Bad Request`**.

#### Quy tắc kiểm tra điều kiện
1. **Tồn tại:** Đơn `id` không tồn tại $\rightarrow$ **`404 Not Found`**.
2. **Tham số `lateMinutes`:** Kiểm tra hợp lệ số nguyên `>= 0` (sai $\rightarrow$ **`400 Bad Request`**).
3. **Trạng thái:** Chỉ giao được đơn đang ở trạng thái **`CONFIRMED`**. Mọi trạng thái khác (`PENDING`, `DELIVERED`, `CANCELLED`) $\rightarrow$ **`409 Conflict`**.
4. **Ngày giao:** Chỉ giao được đúng ngày giao hàng (`deliveryDate == TODAY`). Nếu `deliveryDate < TODAY` hoặc `deliveryDate > TODAY` $\rightarrow$ **`409 Conflict`**.

#### Công thức tính tiền thanh toán
1. **Tạm tính (`subtotal`):**
   $$\text{subtotal} = \text{baseAmount} + \text{addedAmount}$$
2. **Phí dịch vụ (`serviceFee`):**
   - Nếu giao trễ từ **30 phút trở lên** (`lateMinutes >= 30`) $\rightarrow$ `serviceFee = 0`.
   - Nếu giao đúng giờ hoặc trễ dưới 30 phút (`0 <= lateMinutes <= 29`):
     - Bằng **`5%`** của `subtotal`, **làm tròn LÊN đến hàng nghìn** (`ceiling` tới bội số `1.000`), và **tối đa `150.000` VND**:
     $$\text{serviceFee} = \min\left(150.000,\ \left\lceil \frac{5\% \times \text{subtotal}}{1.000} \right\rceil \times 1.000\right) = \min\left(150.000,\ \left\lfloor \frac{\text{subtotal} \times 5 + 99.999}{100.000} \right\rfloor \times 1.000\right)$$
3. **Thuế VAT (`vatAmount`):**
   - Bằng **`8%`** của `(subtotal + serviceFee)`, **làm tròn đến hàng nghìn gần nhất** (phần lẻ từ `500` VND trở lên làm tròn lên, dưới `500` VND làm tròn xuống):
     $$\text{vatAmount} = \left\lfloor \frac{(\text{subtotal} + \text{serviceFee}) \times 8 + 50.000}{100.000} \right\rfloor \times 1.000$$
4. **Tổng tiền (`totalAmount`):**
   $$\text{totalAmount} = \text{subtotal} + \text{serviceFee} + \text{vatAmount}$$

#### Bảng ví dụ đối chiếu bắt buộc
| Tạm tính (`subtotal`) | `lateMinutes` | `5%` tạm tính | `serviceFee` | `subtotal + serviceFee` | `8%` chịu thuế | `vatAmount` | `totalAmount` |
|---:|---:|---:|---:|---:|---:|---:|---:|
| `1.350.000` | `0` | `67.500` | `68.000` | `1.418.000` | `113.440` | `113.000` | `1.531.000` |
| `1.224.000` | `29` | `61.200` | `62.000` | `1.286.000` | `102.880` | `103.000` | `1.389.000` |
| `3.200.000` | `0` | `160.000` | `150.000` | `3.350.000` | `268.000` | `268.000` | `3.618.000` |
| `1.350.000` | `30` | `67.500` | `0` | `1.350.000` | `108.000` | `108.000` | `1.458.000` |

#### Lưu dữ liệu, Phản hồi & Hậu điều kiện
- Cập nhật trên `meal_orders`: lưu `lateMinutes`, `serviceFee`, `vatAmount`, `totalAmount`, chuyển `status = DELIVERED`, gán `deliveredDate = TODAY`.
- Phản hồi **`200 OK`**: `{ "order": { ... } }` chứa đầy đủ trạng thái `DELIVERED`, `deliveredDate` và các trường tiền vừa tính.
- **Hậu điều kiện:** Sau khi đơn chuyển sang `DELIVERED`, mọi yêu cầu gọi lại Xác nhận (`/confirm`), Tăng suất (`/increase-quantity`), hoặc Giao đơn (`/deliver`) trên đơn đó đều trả về **`409 Conflict`**.
- **Giao diện (UI):** Trên đơn `CONFIRMED`, cung cấp nút **`Giao đơn`** kèm ô nhập số phút giao trễ (không bắt buộc, để trống tính là `0`); sau khi giao, hiển thị chi tiết phí dịch vụ, VAT và tổng tiền trên danh sách đơn.

---

### 4.2. Quy Tắc Tự Quyết: Tăng Suất Cho Đơn Giao Ngày Mai (Đã Qua Giờ Chốt Bếp)

1. **Câu hỏi nghiệp vụ:**
   > Đề bài quy định không cho tăng suất khi đã tới ngày giao (`deliveryDate <= TODAY`), nhưng chưa quy định trường hợp khách yêu cầu **tăng số suất cho đơn giao vào ngày mai (`deliveryDate = TODAY + 1`)** khi đã qua giờ chốt bếp (15:00 ngày hôm trước). Hệ thống có cho phép tăng suất trong trường hợp này không; nếu có thì áp dụng điều kiện hoặc phụ phí gì?
2. **Quyết định thiết kế:**
   - **KHÔNG cho phép tăng suất** đối với mọi đơn có ngày giao vào ngày mai (`deliveryDate == TODAY + 1`).
   - Khi nhận yêu cầu `POST /api/orders/{id}/increase-quantity` cho đơn có `deliveryDate == TODAY + 1`, hệ thống từ chối với mã **`409 Conflict`** và trả về thông báo lỗi rõ ràng (ví dụ: `"Cannot increase quantity after kitchen cutoff time for tomorrow's delivery"`), giữ nguyên toàn bộ thông tin đơn.
   - Như vậy, điều kiện ngày giao hợp lệ để được tăng suất là **`deliveryDate >= TODAY + 2`** (tức sau `TODAY + 1`).
   - *Phạm vi ảnh hưởng:* Quy tắc giờ chốt bếp này **chỉ áp dụng cho nghiệp vụ Tăng suất**; không ảnh hưởng tới nghiệp vụ Tạo đơn mới (`deliveryDate >= TODAY + 1` vẫn tạo được nếu còn suất) hay Xác nhận đơn (`deliveryDate >= TODAY` vẫn xác nhận được).
3. **Lý do lựa chọn:**
   - Trong vận hành bếp ăn công nghiệp, bếp phải khóa sổ tổng định lượng nguyên liệu tươi sống đặt nhà cung cấp và xếp ca sơ chế từ 15:00 ngày `D - 1` cho đơn giao ngày `D`.
   - Hệ thống CateringBox chỉ lưu ngày hệ thống `TODAY` dạng `DATE` (không lưu giờ phút thực tế), do đó không thể phân biệt yêu cầu gửi trước hay sau 15:00 trong ngày `D - 1` và mặc định coi đơn giao ngày mai đã qua giờ chốt bếp. Việc chặn dứt khoát bằng `409 Conflict` ở mốc `TODAY + 1` đảm bảo tính tất định 100% khi kiểm thử tự động, ngăn rủi ro thiếu hụt nguyên liệu và tránh làm trễ dây chuyền giao hàng của các đơn đã chốt.
4. **Ca kiểm thử (Test Case) đối chứng trên dữ liệu mẫu (`TODAY = 2026-12-16`):**
   - **Đầu vào:** Gửi `POST /api/orders/3/increase-quantity` với body `{ "newQuantity": 30 }` cho đơn `#3` (`Cong ty Sao Viet`, món `#3` có `dailyLimit = 40`, `deliveryDate = 2026-12-17 = TODAY + 1`, `status = CONFIRMED`, `quantity = 25`, `modifyCount = 0`, số suất còn lại `= 15`).
   - **Kết quả kỳ vọng:** Phản hồi HTTP **`409 Conflict`** với JSON `{ "error": "..." }`; kiểm tra lại đơn `#3` vẫn giữ nguyên `quantity = 25`, `modifyCount = 0`, `addedAmount = 0`, và `GET /api/orders/3/history` trả về danh sách rỗng `[]`.
   - **Đối chứng thành công:** Gửi `POST /api/orders/5/increase-quantity` với `{ "newQuantity": 45 }` cho đơn `#5` (`deliveryDate = 2026-12-18 = TODAY + 2`) $\rightarrow$ phản hồi HTTP **`200 OK`**.

---

### 4.3. Báo cáo theo ngày giao (`GET /api/reports/daily`)

#### Đặc tả API
- **Endpoint:** `GET /api/reports/daily?date=YYYY-MM-DD`
- **Query Parameter (bắt buộc):**
  - `date`: Ngày giao cần xem báo cáo (`YYYY-MM-DD`). Nếu thiếu tham số `date`, chuỗi rỗng, hoặc ngày sai định dạng/lịch $\rightarrow$ **`400 Bad Request`**.
- **Tập dữ liệu thống kê:** Chỉ tính các đơn có **`status == DELIVERED`** và **`deliveryDate == date`** (bỏ qua các đơn `PENDING`, `CONFIRMED`, `CANCELLED`).
- **Công thức các chỉ số:**
  1. `deliveredOrders`: Số lượng đơn `DELIVERED` trong ngày `date` (không có đơn nào $\rightarrow$ `0`).
  2. `deliveredQuantity`: Tổng `quantity` của các đơn `DELIVERED` trong ngày `date` (không có đơn nào $\rightarrow$ `0`).
  3. `totalDailyLimit`: Tổng `dailyLimit` của **tất cả các món ăn** hiện có trong bảng `menu_items` (trong `init.sql`: `60 + 50 + 40 + 30 + 40 + 30 = 250`).
  4. `occupancyRate` (`%`): Tỷ lệ lấp đầy làm tròn đến số nguyên gần nhất (`0,5` làm tròn lên; nếu `totalDailyLimit == 0` thì bằng `0`):
     $$\text{occupancyRate} = \left\lfloor \frac{\text{deliveredQuantity} \times 100 \times 2 + \text{totalDailyLimit}}{2 \times \text{totalDailyLimit}} \right\rfloor$$
     - *Ví dụ 1 (`init.sql`, ngày `2026-12-15`):* 4 đơn đã giao (`#12`, `#13`, `#14`, `#16`; bỏ qua `#15` vì `CANCELLED`), tổng số suất giao `= 35 + 28 + 22 + 15 = 100`, tổng `dailyLimit = 250` $\rightarrow$ `100 * 100 / 250 = 40%`, doanh thu `= 1.786.000 + 1.512.000 + 1.360.000 + 680.000 = 5.338.000`.
     - *Ví dụ 2 (kiểm tra làm tròn `0,5`):* Giao `90` suất trên tổng `240` suất $\rightarrow$ `90 * 100 / 240 = 37,5%` $\rightarrow$ làm tròn lên **`38`**.
  5. `revenue`: Tổng `totalAmount` của các đơn `DELIVERED` trong ngày `date` (không có đơn nào $\rightarrow$ `0`).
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

#### Đặc tả Giao diện (UI)
- Bổ sung thẻ/khu vực **`Báo cáo theo ngày giao`** trên giao diện chính, gồm ô chọn ngày (`<input type="date">`) và nút **`Xem báo cáo`**.
- Hiển thị trực quan các chỉ số: **Số đơn đã giao**, **Tổng số suất đã giao** (kèm tổng năng lực suất/ngày), **Tỷ lệ lấp đầy (%)**, và **Doanh thu (VND)**.

---

## 5. Ma Trận Ca Kiểm Thử Chấp Nhận (Acceptance Test Matrix)

*(Giả định cơ sở dữ liệu vừa nạp mới từ `database/init.sql` và `CATERINGBOX_TODAY = 2026-12-16`)*

| Mã ca | Hạng mục | Thao tác / Request | Dữ liệu kiểm thử | Kỳ vọng HTTP & Kết quả |
|---|---|---|---|---|
| `TC-4.1-01` | Tạo đơn | `POST /api/orders` | Món `#4`, ngày `2026-12-19`, `quantity: 10` (còn `5` suất) | `409 Conflict`, không tạo đơn |
| `TC-4.1-02` | Tạo đơn | `POST /api/orders` | Món `#4`, ngày `2026-12-19`, `quantity: 5` (bằng đúng suất còn lại) | `201 Created`, đơn mới `PENDING` |
| `TC-4.1-03` | Tạo đơn | `POST /api/orders` | Món `#2`, ngày `2026-12-18`, `quantity: 50` (đơn `#8` `12` suất đã `CANCELLED` nên còn đủ `50`) | `201 Created`, đơn `CANCELLED` không giữ suất |
| `TC-4.1-04` | Lọc đơn | `GET /api/orders?date=2026-12-18` | Lọc riêng theo ngày giao | `200 OK`, trả về các đơn `#5, #6, #7, #8` |
| `TC-4.1-05` | Lọc đơn | `GET /api/orders?date=2026-12-18&status=PENDING` | Lọc kết hợp ngày giao + trạng thái | `200 OK`, trả về các đơn `#5, #7` |
| `TC-4.1-06` | Lọc đơn | `GET /api/orders?date=2026-13-01` | Ngày không hợp lệ | `400 Bad Request` |
| `TC-4.1-07` | Xác nhận | `POST /api/orders/2/confirm` | Đơn `#2` (`PENDING`, `deliveryDate = 2026-12-16 = TODAY`) | `200 OK`, `status = CONFIRMED` |
| `TC-4.1-08` | Xác nhận | `POST /api/orders/1/confirm` | Đơn `#1` đã `CONFIRMED` | `409 Conflict` |
| `TC-4.1-09` | Xác nhận | `POST /api/orders/999/confirm` | Đơn không tồn tại | `404 Not Found` |
| `TC-4.1-10` | Xác nhận | `POST /api/orders/{id}/confirm` | Đơn `PENDING` nhưng `deliveryDate < TODAY` | `409 Conflict` |
| `TC-4.2-01` | Tăng suất | `POST /api/orders/5/increase-quantity` | `{ "newQuantity": 45 }` (đơn `#5`, thêm `5` suất = đúng suất còn lại, giá `45.000`) | `200 OK`, `fee = 225000`, `modifyCount = 1`, `history` có 1 mục |
| `TC-4.2-02` | Tăng suất | `POST /api/orders/10/increase-quantity` | `{ "newQuantity": 35 }` (đơn `#10`, thêm `15` suất, giá `55.000`) | `200 OK`, `fee = 10*55000 + 5*49500 = 797500` |
| `TC-4.2-03` | Tăng suất | `POST /api/orders/5/increase-quantity` | `{ "newQuantity": 46 }` (thêm `6` > `5` suất còn lại trên DB gốc) | `409 Conflict`, đơn `#5` giữ nguyên `40` suất |
| `TC-4.2-04` | Tăng suất | `POST /api/orders/9/increase-quantity` | `{ "newQuantity": 20 }` (đơn `#9` đã có `modifyCount = 2`) | `409 Conflict` |
| `TC-4.2-05` | Tăng suất | `POST /api/orders/17/increase-quantity` | `{ "newQuantity": 30 }` (`<= 30`) hoặc `{ "newQuantity": 61 }` (thêm `31 > 30`) | `400 Bad Request` |
| `TC-4.2-06` | Tăng suất | `POST /api/orders/1/increase-quantity` | `{ "newQuantity": 35 }` (đơn `#1` có `deliveryDate = TODAY`) | `409 Conflict` |
| `TC-4.2-07` | Lịch sử | `GET /api/orders/5/history` | Sau khi tăng suất đơn `#5` và tải lại trang | `200 OK`, trả về bản ghi lịch sử từ MySQL |
| `TC-4.3-01` | Chốt bếp | `POST /api/orders/3/increase-quantity` | `{ "newQuantity": 30 }` (đơn `#3` giao `2026-12-17 = TODAY + 1`) | `409 Conflict` (theo quy tắc tự quyết Mục 4.2) |
| `TC-4.3-02` | Giao đơn | `POST /api/orders/1/deliver` | `{}` (đơn `#1`, `CONFIRMED`, giao `TODAY`, `subtotal = 1.350.000`) | `200 OK`, `serviceFee = 68000`, `vatAmount = 113000`, `totalAmount = 1531000`, `status = DELIVERED` |
| `TC-4.3-03` | Giao đơn | `POST /api/orders/20/deliver` | `{ "lateMinutes": 30 }` (đơn `#20`, `CONFIRMED`, giao `TODAY`, `subtotal = 1.100.000`) | `200 OK`, `serviceFee = 0`, `vatAmount = 88000`, `totalAmount = 1188000` |
| `TC-4.3-04` | Giao đơn | `POST /api/orders/20/deliver` | `{ "lateMinutes": -5 }` hoặc `{ "lateMinutes": "abc" }` | `400 Bad Request` |
| `TC-4.3-05` | Giao đơn | `POST /api/orders/3/deliver` | Đơn `#3` (`CONFIRMED` nhưng `deliveryDate = 2026-12-17 != TODAY`) | `409 Conflict` |
| `TC-4.3-06` | Hậu kiểm | `POST /api/orders/12/confirm` & `/increase-quantity` | Đơn `#12` đã `DELIVERED` | `409 Conflict` cho cả 2 thao tác |
| `TC-4.3-07` | Báo cáo | `GET /api/reports/daily?date=2026-12-15` | Báo cáo ngày có 4 đơn `DELIVERED` và 1 đơn `CANCELLED` | `200 OK`, `deliveredOrders = 4`, `deliveredQuantity = 100`, `occupancyRate = 40`, `revenue = 5338000` |
| `TC-4.3-08` | Báo cáo | `GET /api/reports/daily` hoặc `?date=2026-02-30` | Thiếu ngày hoặc ngày sai lịch | `400 Bad Request` |
