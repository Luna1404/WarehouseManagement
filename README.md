# Warehouse Management

Ứng dụng quản lý kho hàng sử dụng **Spring Boot**, **Spring Data MongoDB**, **Thymeleaf** và **Bootstrap**.

## Yêu cầu môi trường

- **Java (JDK):** 17 trở lên (hỗ trợ JDK 17, 21, 25).
- **MongoDB:** Đang chạy tại `localhost:27017` (không cần tạo trước database, MongoDB sẽ tự tạo database `warehouse_db` và collection `products` khi thêm sản phẩm đầu tiên).
- Không cần cài sẵn Maven (project đã kèm sẵn Maven Wrapper `mvnw` / `mvnw.cmd`).
- Cần kết nối Internet ở lần chạy đầu tiên để Maven tải dependencies và trình duyệt tải Bootstrap CDN.

## Cấu hình

Cấu hình mặc định nằm tại `src/main/resources/application.properties`:

```properties
spring.application.name=warehouse-management
spring.mongodb.uri=mongodb://localhost:27017/warehouse_db
server.port=8080
spring.thymeleaf.cache=false
```

## Cách chạy ứng dụng

1. Đảm bảo dịch vụ **MongoDB** đang chạy ở cổng `27017`.
2. Mở terminal tại thư mục gốc của project (`WarehouseManagement`) và chạy:

   **Windows (PowerShell / CMD):**
   ```powershell
   .\mvnw.cmd spring-boot:run
   ```

   **macOS / Linux:**
   ```bash
   ./mvnw spring-boot:run
   ```

3. Mở trình duyệt và truy cập:
   - `http://localhost:8080/products`

## Chức năng chính

- **Dashboard thống kê kho:** Tổng mặt hàng, tổng số lượng tồn, tổng giá trị tồn kho, cảnh báo sắp hết/hết hàng và phân bổ danh mục.
- **Quản lý sản phẩm (CRUD):** Thêm, xem chi tiết, chỉnh sửa, xóa sản phẩm kèm xác nhận và thông báo lỗi thân thiện (bắt trùng mã sản phẩm).
- **Thuộc tính mở rộng (MongoDB):** Thêm/xóa không giới hạn các cặp thuộc tính tùy biến (Màu sắc, Bảo hành, Xuất xứ, Vị trí kệ...).
- **Nhập / Xuất / Kiểm kê nhanh:** Điều chỉnh tồn kho trực tiếp từ danh sách với kiểm tra vượt tồn và xem trước kết quả.
- **Lọc & sắp xếp đa tiêu chí:** Tìm theo tên/mã SP/thương hiệu, lọc theo danh mục & trạng thái tồn kho, sắp xếp theo ngày cập nhật/tên/giá/tồn kho.
- **Xuất báo cáo CSV:** Xuất danh sách sản phẩm (hỗ trợ tiếng Việt UTF-8 trên Excel) theo đúng bộ lọc đang xem.
