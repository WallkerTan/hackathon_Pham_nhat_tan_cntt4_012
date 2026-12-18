# LaundryGo

- Giữ các API tạo đơn và danh mục đang có. Lỗi nghiệp vụ dùng `ApiException` với 400, 404 hoặc 409.
- Đọc ngày hệ thống từ `LAUNDRYGO_TODAY`. Đọc giá và sức chứa từ cơ sở dữ liệu.
- Cập nhật đơn, lịch sử và điểm trong giao dịch. Kiểm tra kết quả qua API và dữ liệu lưu sau khi tải lại.
- Giữ nguyên `sample-agent.diff` và dữ liệu mẫu. Kiểm tra danh sách tệp staging trước mỗi commit, loại trừ `.env`, Gradle cache, build và node_modules.
