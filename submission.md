# PHIẾU NỘP BÀI – HACKATHON 01

- **Mã đề** 12
- **Họ và tên** Phạm Nhật Tân
- **Lớp** CNTT4
- **Repository GitHub ghi trong phiếu gốc** [WallkerTan/hackathon_Pham_nhat_tan_cntt4_012](https://github.com/WallkerTan/hackathon_Pham_nhat_tan_cntt4_012)
- **Môi trường kiểm thử** Windows, Java 17.0.21.1, Node.js 22.18.0, MySQL 9.6.0 (instance kiểm thử riêng)

## 1. Tài liệu chuẩn bị trước khi triển khai

- [AGENTS.md](AGENTS.md) quy ước dự án.
- [spec.md](spec.md) đặc tả, trường hợp biên và mục **Thất lạc một phần**.
- [plan.md](plan.md) các bước triển khai và tiêu chí kiểm tra.

Schema được cập nhật qua Hibernate khi boot với `database/init.sql` gốc. Các lượt dời đã có sẵn chỉ mang tổng phí và số lần, nên bảng lịch sử ghi các lượt phát sinh kể từ khi sử dụng chức năng mới.

## Bằng chứng chạy API

Chạy đúng một lần trên dữ liệu mẫu vừa nạp vào instance MySQL kiểm thử. Script thực hiện thao tác ghi và dừng khi trạng thái HTTP hoặc kết quả khác mong đợi.

```powershell
python verify_api.py http://127.0.0.1:8080
```

Các kết quả bên dưới được in từ lượt chạy thành công. Với báo cáo, mỗi mảng con lần lượt là mã khách, số đơn, số đơn trễ và tổng VND.

## 2. Lọc đơn và giặt xong – mục 4.1

```text
GET /api/health -> 200 "2026-12-22"
GET /api/orders?status=RECEIVED&serviceType=WASH_FOLD&washDate=2026-12-27 -> 200 [8, 9]
GET /api/orders?status=DONE -> 400 {"error": "Invalid status"}
GET /api/orders?washDate=2026-13-01 -> 400 {"error": "washDate is not a valid calendar date"}
GET /api/orders?serviceType=IRON -> 400 {"error": "Invalid serviceType"}
POST /api/orders/2/ready {} -> 409 {"error": "Wash date has not arrived"}
POST /api/orders/12/ready {} -> 409 {"error": "Order must be RECEIVED"}
POST /api/orders/99999/ready {} -> 404 {"error": "Order not found"}
POST /api/orders/3/ready {} -> 200 {"status": "READY", "pickupDeadline": "2026-12-24"}
POST /api/orders {"customerId": 1, "serviceType": "WASH_FOLD", "weightKg": 3, "washDate": "2026-12-27"} -> 201 {"status": "RECEIVED", "washFee": 60000}
POST /api/orders {"customerId": 1, "serviceType": "WASH_FOLD", "weightKg": 1, "washDate": "2026-12-27"} -> 409 {"error": "Daily machine capacity of this service is full on that day"}
```

## 3. Dời lịch và lịch sử – mục 4.2

```text
POST /api/orders {"customerId": 1, "serviceType": "DRY_CLEAN", "weightKg": 3, "washDate": "2026-12-25"} -> 201 {"status": "RECEIVED", "washFee": 135000}
POST /api/orders/5/reschedule {"newWashDate": "2026-12-27"} -> 409 {"error": "Daily machine capacity is full on the new date"}
POST /api/orders/6/reschedule {"newWashDate": "2026-12-28"} -> 409 {"error": "Order has already been rescheduled twice"}
POST /api/orders/2/reschedule {"newWashDate": "2026-02-30"} -> 400 {"error": "newWashDate is not a valid calendar date"}
POST /api/orders/2/reschedule {"newWashDate": "2026-12-30"} -> 400 {"error": "Move the wash date forward by 1 to 5 days"}
POST /api/orders/2/reschedule {"newWashDate": "2026-12-24"} -> 400 {"error": "Move the wash date forward by 1 to 5 days"}
POST /api/orders/1/reschedule {"newWashDate": "2026-12-23"} -> 409 {"error": "Wash date has already arrived"}
POST /api/orders/10/reschedule {"newWashDate": "2026-12-26"} -> 409 {"error": "Order must be RECEIVED"}
POST /api/orders/12/reschedule {"newWashDate": "2026-12-21"} -> 409 {"error": "Order must be RECEIVED"}
POST /api/orders/99999/reschedule {"newWashDate": "2026-12-26"} -> 404 {"error": "Order not found"}
POST /api/orders/2/reschedule {"newWashDate": "2026-12-25"} -> 200 [6000, "2026-12-25", 6000, 1, 1]
POST /api/orders/2/reschedule {"newWashDate": "2026-12-27"} -> 200 [15000, "2026-12-27", 21000, 2, 2]
POST /api/orders/5/reschedule {"newWashDate": "2026-12-28"} -> 200 [24000, "2026-12-28", 24000, 1, 1]
GET /api/orders/2/history -> 200 [["2026-12-24", "2026-12-25", 1, 6000, "2026-12-22"], ["2026-12-25", "2026-12-27", 2, 15000, "2026-12-22"]]
```

## 4. Lấy đồ và báo cáo – mục 4.3

```text
GET /api/reports/customers?from=2026-12-10&to=2026-12-21 -> 200 [[1, 1, 0, 150000], [2, 1, 1, 81000], [5, 2, 0, 270000], [6, 1, 1, 213000]]
GET /api/reports/customers?from=2026-12-11&to=2026-12-11 -> 200 [[5, 1, 0, 90000]]
GET /api/reports/customers?from=2026-12-21 -> 400 {"error": "to must be a valid YYYY-MM-DD date"}
GET /api/reports/customers?from=2026-02-30&to=2026-12-21 -> 400 {"error": "from is not a valid calendar date"}
GET /api/reports/customers?from=2026-12-21&to=2026-12-10 -> 400 {"error": "from must be on or before to"}
POST /api/orders/12/pickup {} -> 400 {"error": "paymentMethod must be CASH or CARD"}
POST /api/orders/12/pickup {"paymentMethod": "WIRE"} -> 400 {"error": "Invalid paymentMethod"}
POST /api/orders/2/pickup {"paymentMethod": "CASH"} -> 409 {"error": "Order must be READY"}
POST /api/orders/99999/pickup {"paymentMethod": "CASH"} -> 404 {"error": "Order not found"}
POST /api/orders/12/pickup {"paymentMethod": "CASH"} -> 200 {"status": "PICKED_UP", "storageFee": 0, "pointsEarned": 14, "paymentMethod": "CASH", "partialLoss": false, "pickedUpDate": "2026-12-22"}
POST /api/orders/13/pickup {"paymentMethod": "CARD"} -> 200 {"status": "PICKED_UP", "storageFee": 15000, "pointsEarned": 0, "paymentMethod": "CARD", "partialLoss": false, "pickedUpDate": "2026-12-22"}
POST /api/orders/14/pickup {"paymentMethod": "CARD"} -> 200 {"status": "PICKED_UP", "storageFee": 33000, "pointsEarned": 0, "paymentMethod": "CARD", "partialLoss": false, "pickedUpDate": "2026-12-22"}
POST /api/orders/15/pickup {"paymentMethod": "CASH"} -> 200 {"status": "PICKED_UP", "storageFee": 40000, "pointsEarned": 0, "paymentMethod": "CASH", "partialLoss": false, "pickedUpDate": "2026-12-22"}
POST /api/orders/3/pickup {"paymentMethod": "CASH", "partialLoss": true} -> 200 {"status": "PICKED_UP", "storageFee": 0, "pointsEarned": 0, "paymentMethod": "CASH", "partialLoss": true, "pickedUpDate": "2026-12-22"}
GET /api/customers -> 200 {"3": 0, "6": 74}
POST /api/orders/12/pickup {"paymentMethod": "CASH"} -> 409 {"error": "Order must be READY"}
POST /api/orders/12/ready {} -> 409 {"error": "Order must be RECEIVED"}
POST /api/orders/12/reschedule {"newWashDate": "2026-12-23"} -> 409 {"error": "Order must be RECEIVED"}
GET /api/reports/customers?from=2026-12-22&to=2026-12-22 -> 200 [[1, 1, 1, 150000], [2, 1, 1, 213000], [3, 2, 1, 200000], [6, 1, 0, 140000]]
```

Dữ liệu bổ sung chỉ có trong instance kiểm thử. Đơn READY #25 có ngày giặt 2026-12-19, hạn lấy 2026-12-21 và tiền giặt 20.000 VND.

```text
POST /api/orders/25/pickup with CASH -> 200, status=PICKED_UP, storageFee=6000, pointsEarned=0
```

## 5. Phản biện mã agent – mục 4.4

| STT | Đoạn mã lỗi | Hậu quả trên dữ liệu mẫu | Cách sửa đúng |
| --- | --- | --- | --- |
| 1 | `DAYS.between(order.getWashDate(), today) > 0` trong `markReady` | Đơn #3 ngày giặt 12-21 bị từ chối vào 12-22. Đơn #2 ngày giặt 12-24 lại có thể giặt xong sớm. | Từ chối khi `order.getWashDate().isAfter(today)`. |
| 2 | `rescheduleOrder` thiếu kiểm tra trạng thái sau khi tìm đơn | Đơn #10 đã CANCELLED vẫn có thể chuyển lịch từ 12-25 sang 12-26 vì ngày hợp lệ và dịch vụ còn sức chứa. | Kiểm tra trạng thái RECEIVED ngay sau khi tìm thấy đơn, trả 409 cho trạng thái khác. |
| 3 | `LOW_DAILY_HOLDING_FEE * movedDays` rồi cộng thêm phí cao cho các ngày còn lại | Đơn #5 dời 12-25 sang 12-28 bị tính 36.000 thay vì 24.000 VND. | Tính 6.000 một lần cho ngày đầu, cộng 9.000 cho mỗi ngày tiếp theo. |

## 6. Git, phạm vi sửa và build

Backend khởi động bằng `gradlew.bat --no-daemon bootRun` với Gradle 8.10.2 và Java 17 sau khi nạp `database/init.sql` gốc. Cả 44 ca trong script API chạy thành công.

### Kiểm tra trình duyệt

Edge headless mở http://localhost:5173. Bài kiểm tra chọn hai bộ lọc, giặt xong đơn #1, dời lịch đơn #4, tải lại để xem lịch sử, lấy đơn #1 và chạy báo cáo từ 2026-12-10 đến 2026-12-21.

```text
System.Object[]
```

### Build frontend

```text
PS frontend> npm run build
System.Object[]
```

### Lịch sử và phạm vi sửa

Ảnh chụp lệnh Git tại commit triển khai cuối, trước commit ghi phiếu nộp.

```text
git log --oneline
System.Object[]

git diff --stat b0b6a8e HEAD
System.Object[]
```

Thay đổi nằm trong mã ứng dụng, tài liệu và kiểm chứng. Git bỏ qua .env và các thư mục sinh khi cài đặt hoặc build. Hai tệp sample-agent.diff và database/init.sql khớp commit gốc. Sau commit phiếu, git status báo cây làm việc sạch.
