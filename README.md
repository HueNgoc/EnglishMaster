# EngMaster

Ứng dụng học tiếng Anh dùng Spring Boot, JDK 21 và MongoDB Atlas.

## Chạy trên Windows

1. Trong Atlas, tạo cluster, thêm IP hiện tại vào **IP Access List** và tạo tài khoản database có quyền đọc/ghi database `engmaster`. Vào **Connect → Drivers** để lấy chuỗi kết nối.
2. Trong PowerShell, chạy từ thư mục gốc của repo. Thay giá trị mẫu bằng URI của bạn.

   ```powershell
   cd .\EngMaster
   $env:JAVA_HOME = 'C:\Program Files\Java\jdk-21'
   $env:MONGODB_URI = 'mongodb+srv://USERNAME:PASSWORD@CLUSTER.mongodb.net/?retryWrites=true&w=majority'
   .\mvnw.cmd spring-boot:run
   ```

   Nếu mật khẩu có ký tự đặc biệt như `@`, hãy mã hóa ký tự đó trong URI, ví dụ `%40`.

3. Mở [http://localhost:8080](http://localhost:8080).

## Cấu hình lưu ảnh bìa

Trong Cloudinary Console, lấy chuỗi `CLOUDINARY_URL` từ **Settings → API Keys**. Nếu chạy bằng IntelliJ, mở **Run → Edit Configurations → EngMasterApplication → Environment variables**, thêm biến `CLOUDINARY_URL` rồi chạy lại ứng dụng.

Nếu chạy bằng PowerShell, đặt biến trong cùng cửa sổ trước khi chạy Maven.

```powershell
$env:CLOUDINARY_URL = 'cloudinary://API_KEY:API_SECRET@CLOUD_NAME'
```

Ảnh bìa tải lên mới lưu trên Cloudinary. MongoDB lưu URL hiển thị và mã ảnh. Các ảnh cũ đã lưu trong MongoDB vẫn được trang danh sách khóa học đọc như trước.

## Chuyển dữ liệu hiện có từ XAMPP

Chạy các lệnh sau trong thư mục `EngMaster`, cùng phiên PowerShell đã đặt `MONGODB_URI`. Bật MySQL trong XAMPP và dừng ứng dụng trong lúc chuyển dữ liệu. Dùng database đích còn trống cho lần chuyển đầu tiên.

```powershell
python -m pip install pymongo PyMySQL
python .\migrate_xampp_to_atlas.py
```

Script mặc định đọc database `EngMaster` từ `127.0.0.1:3306` bằng tài khoản `root` và hỏi mật khẩu MySQL. Nếu cấu hình XAMPP của bạn khác, đặt `MYSQL_DATABASE`, `MYSQL_HOST`, `MYSQL_PORT` hoặc `MYSQL_USER` trước khi chạy. Script giữ nguyên ID, liên kết, tiến độ và tệp đính kèm. Bạn có thể chạy lại nếu quá trình bị gián đoạn. Các bản ghi có cùng ID đã tồn tại được giữ nguyên.

Sau khi kiểm tra số bản ghi được chuyển, chạy `.\mvnw.cmd spring-boot:run`. Bạn có thể tắt XAMPP khi chạy ứng dụng với Atlas.
