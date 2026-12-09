# Chat System – Đồ án cuối kỳ Lập trình ứng dụng Java

| MSSV | Họ tên |
| --- | --- |
| 24127119 | Trần Phước Tài |
| 24127410 | Nguyễn Đặng Hoàng Khang |
| 24127476 | Nguyễn Trần Trung Nhân |

## Công nghệ
Java 17+, Swing + FlatLaf (giao diện desktop Windows), Maven, JFreeChart.
Phiên bản 2 chuyển sang mô hình máy khách – máy chủ: **máy chủ Spring Boot** giao tiếp với ứng dụng bằng **TCP socket thuần** (không dùng WebSocket), CSDL **PostgreSQL**.

## Chạy thử
Mở project bằng IntelliJ / NetBeans / VS Code (mở thư mục có `pom.xml`), rồi chạy:
- Phân hệ quản trị: `com.chatsystem.admin.AdminApp`
- Phân hệ người dùng: `com.chatsystem.user.UserApp`

Hoặc dùng dòng lệnh:
```
mvn compile exec:java                                              # người dùng
mvn compile exec:java -Dexec.mainClass=com.chatsystem.admin.AdminApp   # quản trị
```

## Cấu trúc thư mục
```
src/main/java/com/chatsystem/
├── admin/            AdminApp (main) + ui/ các màn hình quản trị
├── user/             UserApp (main)  + ui/ các màn hình người dùng
├── common/ui/        component dùng chung (Theme, BaseTablePanel, SidebarMenu, FormPanel, UiUtil, Async)
├── common/db/        Db (kết nối + truy vấn CSDL), DbException, DbCheck
├── common/config/    AppConfig (đọc config.properties)
├── service/          nghiệp vụ: mỗi service là 1 interface (AuthService...) + lớp cài đặt (AuthServiceImpl...), Services (nơi lấy service), ServiceException
├── net/              giao tiếp qua socket: Request, Response, PushEvent, Wire, RemoteClient (phía ứng dụng), ServiceServer (phía máy chủ)
├── dao/              truy cập CSDL: SQL (UserDao mẫu)
└── model/            lớp dữ liệu (User, Conversation, Message, ...), đều Serializable để gửi qua socket
script/               script tạo CSDL (create_db.sql, sample_data.sql)
docs/wireframe/       wireframe các màn hình
git/                  ảnh chụp commit của từng thành viên (lúc nộp bài)
```

## Component dùng chung (`common.ui`)
| Lớp | Dùng để |
| --- | --- |
| `Theme` | Màu, font, kích thước chung. Gọi `Theme.setup()` đầu `main()`. |
| `UiUtil` | Tạo nhanh tiêu đề, nút chính/nút xoá, ô nhập có placeholder, khung thẻ. |
| `BaseTablePanel` | Màn hình danh sách: tiêu đề + ô tìm + bộ lọc + sắp xếp + nút + bảng. Kế thừa lớp này cho các màn danh sách. Xem `admin/ui/UserManagementPanel` làm mẫu. |
| `SidebarMenu` | Menu dọc + vùng nội dung CardLayout, dùng trong 2 MainFrame. |
| `FormPanel` | Form 2 cột nhãn / ô nhập cho dialog và màn đăng ký, profile. |
| `PlaceholderPanel` | Màn hình tạm giữ chỗ trong menu. |

## Hướng dẫn thiết kế
**Đọc [`docs/DESIGN.md`](docs/DESIGN.md) trước khi làm màn hình mới.** File này quy định màu, font, khoảng cách, bố cục từng loại màn hình và checklist trước khi tạo PR.

## Quy ước làm việc
- Mỗi người làm trên branch `feature/<ten>-<man-hinh>`, tạo Pull Request vào `main`. Merge mỗi tối trước 22:00.
- Mỗi màn hình là 1 lớp `JPanel` (hoặc `JDialog`) riêng, đặt tên theo chức năng: `GroupListPanel`, `CreateGroupDialog`...
- Làm xong màn hình thì thay `PlaceholderPanel` tương ứng trong `AdminMainFrame` / `UserMainFrame`.
- Không tự đặt mã màu / font trong màn hình, lấy từ `Theme`.
- Phiên bản 1 chỉ cần giao diện + dữ liệu giả. Nút nào cần xử lý sự kiện ở Phiên bản 2 thì tạo getter cho nút đó.
- Commit ít nhất 1 lần mỗi ngày.

## Phiên bản 2: kiến trúc máy khách – máy chủ

```
 chat-user.jar ─┐                                   ┌─ Service (…Impl) ─ DAO ─ PostgreSQL
                ├── TCP socket (Request/Response) ──┤
 chat-admin.jar ┘   + máy chủ đẩy tin xuống         └─ chat-server.jar (Spring Boot)
```

- **Ứng dụng (user, admin)** không giữ thông tin kết nối CSDL, chỉ biết địa chỉ máy chủ (`server.host`, `server.port` trong `config.properties`).
- **Máy chủ** chạy các service thật và truy cập CSDL. Mỗi ứng dụng mở 1 kết nối socket, máy chủ xử lý mỗi kết nối bằng 1 luồng và nhớ người đang đăng nhập của kết nối đó.
- **Online** = đang có kết nối socket tới máy chủ. Kết nối đứt (tắt ứng dụng, mất mạng) thì người đó thành offline ngay, không còn cơ chế chờ 3 phút.
- **Tin nhắn mới và thông báo** do máy chủ đẩy xuống ứng dụng của người đang online (`PushEvent`), ứng dụng không phải hỏi lại liên tục.
- Gói tin là đối tượng Java (`ObjectOutputStream`). Phía nhận chỉ chấp nhận lớp của dự án và một số kiểu cơ bản của JDK (xem `net/Wire`), lớp khác bị từ chối. Mật khẩu băm của người dùng không bao giờ gửi xuống ứng dụng.

**Màn hình lấy service qua `Services`**, không tự `new`:
```java
private final FriendService friendService = Services.friend();
```
Khoá `mode` trong `config.properties` chọn cách chạy:
| `mode` | Ý nghĩa |
| --- | --- |
| `local` | service chạy ngay trong ứng dụng, nối thẳng CSDL (dùng khi phát triển, không cần bật máy chủ) |
| `remote` | service chạy ở máy chủ, ứng dụng gọi qua socket (cách chạy bản nộp) |

Màn hình chỉ biết interface của service nên giữ nguyên mã ở cả hai chế độ. Thêm hàm mới cho service: khai báo vào interface, cài đặt vào `…Impl`; hàm nhận/trả kiểu nào thì kiểu đó phải `Serializable` (các lớp trong `model` đã có sẵn; không trả `Optional` lồng hoặc lớp ẩn danh).

**Tình trạng chuyển đổi:**
| Việc | Trạng thái |
| --- | --- |
| Tách interface service + `Services` | xong |
| Giao thức socket, `RemoteClient`, `ServiceServer`, phân quyền và ẩn dữ liệu nhạy cảm ở máy chủ | xong |
| Máy chủ Spring Boot (`chat-server.jar`) khởi động `ServiceServer` | xong |
| `Services` chế độ `remote`; người dùng và admin đăng nhập qua socket | xong |
| Chuyển CSDL sang PostgreSQL (script, DAO người dùng, bạn bè, tin nhắn, thống kê) | xong |
| Đẩy tin nhắn mới xuống ứng dụng; online theo kết nối | xong |

**Dùng kênh đẩy ở ứng dụng:** `Services.addPushListener(e -> ...)` nhận `PushEvent` (ví dụ `NEW_MESSAGE`, payload là `Message`). Hàm nghe chạy ở luồng socket, cập nhật giao diện phải qua `SwingUtilities.invokeLater`. Ở `mode=local` không có gì được đẩy nên khung chat vẫn hỏi lại mỗi giây. Phía service, đẩy cho người khác bằng `PushPublisher.toUsers(danhSachMaNguoi, new PushEvent(...))`.

## Phiên bản 2: kết nối CSDL, cấu hình và đóng gói
**Cài CSDL** (một lần, cần PostgreSQL 14 trở lên; đã thử trên 14, 16, 17). Tạo CSDL rồi chạy hai script (trong PowerShell nên đặt `$env:PGCLIENTENCODING="UTF8"` trước):
```
psql -U postgres -c "CREATE DATABASE chat_system ENCODING 'UTF8'"
psql -U postgres -d chat_system -f script/create_db.sql
psql -U postgres -d chat_system -f script/sample_data.sql
```
Nếu `psql` chưa nằm trong PATH, dùng đường dẫn đầy đủ (ví dụ `C:\Program Files\PostgreSQL\17\bin\psql.exe`). Hướng dẫn chi tiết và tài khoản mẫu: `script/README.md`.

**Cấu hình:** sửa `config.properties` (host, port, user PostgreSQL...). Mật khẩu PostgreSQL của riêng bạn ghi vào `config.local.properties` (cùng thư mục, đã nằm trong `.gitignore`); file này ghi đè file chung. Ví dụ để ứng dụng chạy qua máy chủ:
```
mode=remote
db.password=mat_khau_cua_ban
```
Ứng dụng tìm `config.properties` ở **thư mục đang chạy trước**, rồi mới đến thư mục chứa jar. Vì vậy chạy bản `release` thì phải đứng trong thư mục `release` (`cd release`), nếu không ứng dụng đọc nhầm file ở thư mục gốc dự án.
Thử kết nối: `mvn compile exec:java -Dexec.mainClass=com.chatsystem.common.db.DbCheck`

**Chạy máy chủ và ứng dụng (mode=remote)**, mỗi lệnh ở một cửa sổ, đều đứng trong `release`:
```
cd release
java -jar chat-server.jar     # bật trước, giữ mở (cổng server.port, mặc định 9000)
java -jar chat-user.jar
java -jar chat-admin.jar
```
Máy chủ cần `db.*` đúng; hai ứng dụng chỉ cần `server.host` và `server.port`. Tài khoản mẫu: `admin`/`admin123` (quản trị), các user còn lại `123456`.

**Kiến trúc 3 lớp (Phiên bản 2).** Mỗi lớp chỉ gọi lớp ngay bên dưới:
```
Màn hình (admin.ui, user.ui)  ->  Services  ->  Service (interface; cài đặt ở …Impl)  ->  DAO (dao)  ->  Db  ->  CSDL
                         dùng chung: model (User, Conversation, Message)
```
| Lớp | Làm gì | Không được làm |
| --- | --- | --- |
| Màn hình | Hiện dữ liệu, bắt sự kiện bấm nút, hiện thông báo lỗi | Gọi DAO trực tiếp, viết SQL, tự kiểm tra quy tắc của đề |
| Service | **Quy tắc của đề**: kiểm tra dữ liệu, quyền, điều kiện; ghép nhiều lời gọi DAO; ném `ServiceException` (tiếng Việt) khi vi phạm | Dùng Swing (JOptionPane, JPanel...), viết SQL |
| DAO | Đọc ghi CSDL bằng SQL (`PreparedStatement`) qua `Db`, đổi `ResultSet` thành model | Quyết định quy tắc nghiệp vụ, dùng Swing |

Ví dụ quy tắc nằm ở service: chỉ admin nhóm mới được xoá thành viên; người đã chặn mình không hiện trong Tìm người; chặn một người thì huỷ kết bạn luôn (trong 1 transaction); tài khoản bị khoá không đăng nhập được.
Màn chỉ hiển thị danh sách mà không có quy tắc thì service chỉ chuyển lời gọi sang DAO, vẫn đi qua service để thống nhất.
Mẫu: `service/AuthService` + `AuthServiceImpl` (kèm chú thích cách viết), `dao/UserDao`. Mỗi người đặt tên service theo mảng của mình: Tài `AuthService`, `UserService`; Khang `GroupService`, `StatsService`, `LlmService`; Nhân `FriendService`, `ChatService`, `GroupKeyService`.

**Viết code truy vấn CSDL** (xem `UserDao` làm mẫu):
- Mọi truy vấn đi qua `common.db.Db`, viết trong lớp `XxxDao` ở package `dao`. Không viết SQL trong lớp màn hình hoặc service, không tự mở kết nối.
- Luôn dùng dấu `?` và `PreparedStatement`, không cộng chuỗi SQL.
- Từ màn hình, lấy service bằng `Services.xxx()` rồi gọi (không gọi DAO) qua `common.ui.Async.run(...)` để cửa sổ không bị đứng:
  ```java
  Async.run(() -> Services.auth().login(name, pass, User.Role.USER), user -> { /* mở màn chính */ },
            err -> { /* hiện err.getMessage() */ });
  ```
  Không truyền lambda thứ ba thì lỗi (`ServiceException`, `DbException`) tự hiện thành hộp thoại.
- Lớp model đặt trong `model` (`User`, `Conversation`, `Message`). Thiếu model thì thêm cùng kiểu.
- Cột `id` mới thêm hoặc thêm bảng thì nói với Nhân để cập nhật `create_db.sql` và ERD.

**Đóng gói bản nộp:** `mvn clean package` tạo `release/chat-user.jar`, `release/chat-admin.jar`, `release/chat-server.jar` và chép `config.properties` vào `release/`. Mỗi lần `package`, `config.properties` trong `release` bị ghi đè bằng file ở thư mục gốc, nên cấu hình riêng (`mode=remote`, mật khẩu) để ở `release/config.local.properties`. Khi nộp bài, `config.properties` đặt `mode=remote` và để trống `db.password`, `smtp.password`, `llm.api.key`. Các file `.jar` không đưa lên GitHub.

### Dùng chung: người đang đăng nhập và trạng thái online

**Ai đang đăng nhập:** gọi `Session.currentUser()` (trả về `User`, hoặc `null` nếu chưa đăng nhập) hoặc `Session.currentUserId()`. Không tự lưu người dùng hiện tại ở màn hình của mình. Sau khi cập nhật thông tin tài khoản, `Session` được làm mới nên các màn khác thấy dữ liệu mới.

**Ai đang online:** một người online khi `is_online = 1` **và** `last_seen` trong 3 phút gần nhất. Ứng dụng người dùng gửi tín hiệu `last_seen` khi đăng nhập và mỗi 30 giây, nên ứng dụng bị tắt ngang thì sau 3 phút người đó tự thành offline. Vì vậy **không đọc trực tiếp cột `is_online`**, mà dùng một trong ba cách:

| Trường hợp | Cách dùng |
| --- | --- |
| Kiểm tra 1 người | `userDao.isOnline(userId)` (gọi trong service) |
| Đã có đối tượng `User` đọc từ `UserDao` | `user.isOnline()` (đã tính theo `last_seen` lúc truy vấn) |
| Viết câu SQL có bảng `users` | chèn `UserDao.onlineSql("u")`, với `u` là bí danh của bảng `users` |

Ví dụ trong DAO bạn bè:

```java
String sql = "SELECT u.id, u.username, u.full_name, " + UserDao.onlineSql("u") + " AS online "
        + "FROM friendships f JOIN users u ON u.id = f.friend_id WHERE f.user_id = ?";
// Danh sách bạn đang online: thêm  " AND " + UserDao.onlineSql("u")  vào WHERE
```

Đọc kết quả bằng `rs.getBoolean("online")`. Thời gian chờ 3 phút nằm ở `UserDao.ONLINE_TIMEOUT_MINUTES`, chu kỳ 30 giây ở `AuthService.HEARTBEAT_SECONDS` (cả hai chỉ áp dụng khi chạy `local`; ở `remote` online tính theo kết nối); muốn đổi thì chỉ sửa ở đó.

Màn hình hiển thị trạng thái online (danh sách bạn bè, bạn đang online, Quản lý người dùng) nên tải lại định kỳ hoặc khi mở màn, vì trạng thái có thể đổi sau khi đã tải.
