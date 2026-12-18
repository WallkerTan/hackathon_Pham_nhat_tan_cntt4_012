# Đặc tả đề 12

- Lọc theo giao của trạng thái, dịch vụ và ngày giặt. Trường trống tương đương không lọc. Ngày phải đúng YYYY-MM-DD và tồn tại, mã không hợp lệ trả 400. Danh sách tăng dần theo ID.
- Chỉ RECEIVED có ngày giặt không sau TODAY mới được chuyển READY. Hạn lấy là TODAY + 2. Đơn không tồn tại trả 404, trạng thái hoặc thời điểm không phù hợp trả 409.
- Chỉ dời đơn RECEIVED có ngày giặt sau TODAY, tối đa hai lần, mỗi lần từ 1 đến 5 ngày. Sai ngày trả 400. Vượt sức chứa trả 409. Tổng bằng sức chứa được chấp nhận, bỏ qua CANCELLED. Phí mỗi lần là 6.000 ngày đầu và 9.000 cho mỗi ngày tiếp theo. Dời thành công mới thay ngày, cộng phí và lưu lịch sử.
- Chỉ READY được lấy, bắt buộc CASH hoặc CARD. Trễ bằng số ngày từ hạn lấy đến TODAY, tối thiểu 0. Phí tính cùng thang phí dời, tối đa bằng tiền giặt. Đúng hạn nhận phần nguyên của tiền giặt chia 10.000 điểm, trễ nhận 0.
- Báo cáo lấy hai mốc ngày bao gồm cả biên. Kiểm tra thiếu ngày, ngày sai và khoảng đảo. Chỉ gom PICKED_UP theo ngày lấy, cộng tiền giặt, phí dời và lưu kho, đếm trễ dựa trên hạn lấy, sắp theo ID khách.
- Phạm vi ngoài bài gồm huỷ đơn, cổng thanh toán thật và quy trình tra soát thất lạc.

## Thất lạc một phần

**Câu hỏi.** Khi khách đồng ý lấy phần đồ còn lại, có sửa số tiền hoặc thưởng điểm không?

**Quyết định.** Đánh dấu `partialLoss=true` khi lấy, lưu cờ vào đơn. Thu các khoản theo công thức chung, không giảm tiền hoặc bồi thường trong giao dịch này. Đơn thất lạc không thưởng điểm, kể cả đúng hạn. Cờ mặc định là false.

**Lý do.** Giữ số tiền đã tính trong báo cáo và ghi nhận sự cố để tiệm tra soát bằng quy trình riêng.

**Ca kiểm.** Đánh dấu đơn mẫu #3 giặt xong rồi lấy ngay với CASH và partialLoss=true. Đơn PICKED_UP, phí lưu kho 0, tiền giặt 120.000, điểm thưởng 0 và điểm khách vẫn là 0.
