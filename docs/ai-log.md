# Nhật ký sử dụng AI – Đồ án Java, Hệ thống Chat

Nhóm 10, lớp 24KTPM2: Trần Phước Tài (24127119), Nguyễn Đặng Hoàng Khang (24127410), Nguyễn Trần Trung Nhân (24127476).

File này gồm nhật ký của cả hai phiên bản: Phần A là Phiên bản 1 (đã nộp), Phần B là Phiên bản 2 (đang làm, mỗi người tự điền phần của mình).

## Phần A – Phiên bản 1 (giao diện và cơ sở dữ liệu, đã nộp)

Mỗi thành viên tự ghi phần của mình. Phần của Khang và Nhân do chính hai bạn điền.

### A.1. Trần Phước Tài (24127119)

**Công cụ:** Claude (Anthropic), dùng qua giao diện chat/agent. Không dùng công cụ AI nào khác cho đồ án.

#### Việc đã dùng AI hỗ trợ

| Ngày | Việc | Cách dùng AI | Tài kiểm tra và quyết định |
| --- | --- | --- | --- |
| 16–17/11 | Đọc đề "Final Project 1", chia việc cho 3 người, lập lịch theo ngày, hướng dẫn milestone và label, soạn nội dung issue đầu tiên | Claude đọc đề và soạn kế hoạch, soạn nội dung issue | Tài sửa hạn, tự tạo milestone, label và issue trên GitHub, tự giao lại cho Khang và Nhân; lịch dời 1 ngày vì hai bạn chậm việc thứ Hai |
| 16–17/11 | Khung Maven, component dùng chung (Theme, BaseTablePanel, BaseDialog, FormPanel, SidebarMenu), 5 dialog của màn Quản lý người dùng | Claude viết bản nháp mã và gợi ý cấu trúc | Tài chạy thử, chỉnh quy ước giao diện (`docs/DESIGN.md`) và tự commit |
| 16–17/11 | Sửa lỗi nút đè lên tiêu đề khi cửa sổ hẹp | Claude viết `WrapLayout` và sắp xếp lại phần đầu `BaseTablePanel` | Tài kiểm tra ở các độ rộng 1280, 1000 và 760 px |
| 17/11 | Đối chiếu `create_db.sql` của Nhân (12 bảng, 1 view) | Claude đọc script, chạy thử trên MySQL 8.4.13, chỉ ra 3 chỗ cần sửa: tạo trùng chat riêng giữa 2 người (thêm `conversations.private_key`), `cleared_at` đổi sang `DATETIME(3)`, nhãn "ẩn tin" trong ERD | Tài quyết định các chỗ sửa, giữ nguyên xuống dòng CRLF, kiểm tra ảnh ERD xuất lại |
| 17/11 | Cài MySQL 8.4 trên Windows (đổi thư mục dữ liệu sang `E:\MySQL\Data`), chạy Maven trong VS Code, commit và push các nhánh | Claude hướng dẫn từng bước | Tài tự thực hiện và báo lỗi gặp phải |
| 18/11 | Màn Đăng nhập, Đăng ký, Quên mật khẩu; Thông tin tài khoản, Đổi mật khẩu | Claude viết mã giao diện | Tài chụp màn hình thấy bố cục lệch, yêu cầu sửa cho đối xứng; Claude sửa lại; Tài chạy thử rồi commit |
| 19/11 | Tìm người, dialog Báo cáo spam, Tạo nhóm, Quản lý nhóm; nối các dialog vào khung chat và màn Bạn bè đang online | Claude viết mã, đọc mã của Nhân để nối đúng chỗ | Tài chạy ứng dụng, phát hiện chỗ chưa mở được dialog, kiểm tra trước khi merge |
| 19–20/11 | Đối chiếu công việc của Khang và Nhân với kế hoạch, viết nội dung issue | Claude đọc nhánh và mô tả PR, soạn nội dung issue | Tài tự tạo issue, tự merge pull request |
| 20/11 | Chạy thử hai ứng dụng, sửa số liệu giả của 2 biểu đồ cho khớp `sample_data.sql` | Claude chạy kiểm thử tự động, đề xuất số liệu | Tài phát hiện biểu đồ không khớp danh sách người dùng mới; Tài kiểm tra bằng truy vấn trên MySQL rồi commit |
| 20–21/11 | Khung báo cáo và file Word | Claude dựng nội dung từ tài liệu của cả nhóm và dựng file theo mẫu | Tài đọc lại, sửa tên giảng viên, tên nhóm, tự chụp ảnh màn hình của mình |

#### Cách kiểm soát

- Mọi commit và merge do Tài tự thực hiện trên máy của mình. Vì vậy lịch sử git không có dòng đồng tác giả của AI.
- Từ tối 20/11, repository được gắn vào phiên làm việc với AI với quyền đọc và ghi để AI đọc issue và pull request. AI chỉ đọc; không tạo, sửa hay đóng issue, không push, không merge. Mọi issue do Tài tự tạo và tự đóng trên GitHub.
- Mọi đoạn mã do AI viết đều được Tài chạy thử (`mvn compile exec:java`) trước khi commit.
- Các con số trong báo cáo (số bảng, số commit, số màn hình) được đối chiếu lại với repository.

#### Giới hạn đã gặp

- AI từng nhận nhầm một số liệu khi tổng hợp (ví dụ báo sai số lần một người bị báo cáo spam); Tài đối chiếu với `sample_data.sql` và yêu cầu sửa.
- Ảnh chụp 9 màn hình của Tài trong báo cáo do Tài tự chụp từ ứng dụng đang chạy, không do AI tạo. Ảnh màn hình của Khang và Nhân xem phần ghi của hai bạn.

### A.2. Nguyễn Đặng Hoàng Khang (24127410)

**Công cụ:** Claude (Anthropic), dùng qua dự án Claude trên claude.ai; Claude chạy trong môi trường đám mây, được đọc và ghi repository của nhóm qua tài khoản GitHub của Khang. Không dùng công cụ AI nào khác cho đồ án.

#### Việc đã dùng AI hỗ trợ

| Ngày | Việc | Cách dùng AI | Khang kiểm tra và quyết định |
| --- | --- | --- | --- |
| 17/11 | Wireframe 2 phân hệ; 8 màn admin (A2–A9) và 2 dialog nhóm, gắn vào menu | Claude viết wireframe và mã giao diện theo `docs/DESIGN.md`, `BaseTablePanel`; tạo commit đứng tên Khang và mở PR #7 | Khang yêu cầu đặt tên nhánh `feature/...` theo quy ước nhóm (PR đầu bị đóng, mở lại thành PR #7); Tài review và merge |
| 18/11 | Đối chiếu A3, A4 với `create_db.sql` | Claude thêm cột Người tạo (A3), Lý do và Xử lý (A4) | Nhóm thống nhất giao diện phải bám wireframe, nên Khang tự revert 2 commit này trên máy mình, tự gắn nút Xem thành viên / Xem admin vào dialog và thêm ảnh màn hình, rồi push (PR #11) |
| 19/11 | Rà A5, A6, A9 với wireframe và CSDL | Claude kiểm tra, ghi chú truy vấn dự kiến cho Phiên bản 2 (Javadoc), tạo commit và PR #24 | Tài review và merge |
| 20–21/11 | Rà A7, A8; đổi tên menu "Lịch sử đăng nhập" thành "Danh sách đăng nhập" theo issue #28 | Claude soạn bản vá (patch) và hướng dẫn từng lệnh git | Khang tự áp bản vá, tự commit và push trên máy mình; Claude tạo PR #30, #31 giúp vì trình duyệt máy Khang chưa đăng nhập GitHub |
| 21/11 | Ảnh chụp 9 màn admin cho báo cáo | Ảnh được dựng bằng chương trình chạy chính mã giao diện của ứng dụng (FlatLaf) trên môi trường của Claude | Khang thay ảnh vào `docs/screens/admin/`, tự commit; ảnh git log do Khang tự chụp trên máy mình |
| 21/11 | Gom bài gửi Tài, rà báo cáo, điền nhật ký này | Claude gom ảnh, mô tả, link; đọc bản PDF báo cáo; soạn nội dung phần này | Khang đọc lại trước khi gửi Tài |

#### Cách kiểm soát

- Lịch sử git cho thấy rõ phần nào do AI tạo commit: 12 commit ngày 17–19/11 dùng email `...@users.noreply.github.com`, trong đó 11 commit có dòng `Co-Authored-By: Claude`. 8 commit còn lại (18/11 và 21/11) dùng email `ndhkhang2429@clc.fitus.edu.vn`, do Khang tự commit trên máy mình.
- Merge vào `main` do Tài thực hiện sau khi review.
- Tên nhánh, việc bỏ các cột không có trong wireframe, và nội dung gửi Tài do Khang quyết định.

#### Giới hạn đã gặp

- AI tự thêm cột cho khớp CSDL (18/11) nhưng làm giao diện lệch wireframe đã chốt; Khang phát hiện và revert.
- AI từng đặt tên nhánh `claude/...` không đúng quy ước nhóm; phải đóng PR và mở lại trên nhánh `feature/...`.
- Ảnh màn hình admin không phải chụp trực tiếp trên máy Khang mà do chương trình của AI dựng từ mã ứng dụng (xem dòng 21/11 ở trên).

### A.3. Nguyễn Trần Trung Nhân (24127476)

**Công cụ:** Claude Code (Claude, Anthropic), chạy trong ứng dụng Claude trên máy của Nhân, được đọc và ghi thư mục repository, chạy lệnh và dùng GitHub CLI bằng tài khoản của Nhân. Không dùng công cụ AI nào khác cho đồ án.

#### Việc đã dùng AI hỗ trợ

| Ngày | Việc | Cách dùng AI | Nhân kiểm tra và quyết định |
| --- | --- | --- | --- |
| 17/11 | Bản nháp ERD (Mermaid), `create_db.sql` | Claude đọc đề bài và kế hoạch nhóm, viết sơ đồ và script | Chạy thử script trên MySQL 8.4 (Docker). Thử nghiệm cho thấy FULLTEXT không tìm được chuỗi con nên đổi sang `LIKE`; thêm `last_read_at` để đếm tin chưa đọc |
| 18/11 | Màn Bạn bè, Lời mời kết bạn | Claude viết mã giao diện theo `docs/DESIGN.md` | Biên dịch, chạy thử, xem ảnh chụp màn hình rồi mới tạo PR |
| 19/11 | Màn Bạn bè đang online, khung chat (chat riêng, chat nhóm mã hoá) | Claude viết mã, tách renderer trạng thái dùng chung | Xem ảnh chụp, phát hiện bong bóng chat bị nền trắng và yêu cầu sửa trước khi tạo PR |
| 20/11 | Màn Tìm trong tin nhắn, `sample_data.sql`, xuất lại ảnh ERD | Claude viết mã và dữ liệu mẫu, viết truy vấn kiểm tra tính toàn vẹn | Chạy 2 script trên MySQL trống, các truy vấn kiểm tra trả về 0 lỗi; tin dài bị cắt nên yêu cầu hiện đoạn quanh từ khoá |
| 20/11 | Phần Thiết kế CSDL trong báo cáo, ảnh màn hình, ảnh git log | Claude soạn nội dung từ `create_db.sql` và `docs/erd/`; ảnh màn hình được dựng bằng chương trình chạy chính mã giao diện của ứng dụng (FlatLaf); ảnh git log dựng từ kết quả lệnh `git log` thật | Đối chiếu số bảng, số khoá ngoại, số commit với repository |
| 21/11 | Sửa 2 lỗi trong file Word theo issue #29 | Claude sửa file | Kiểm tra lại nội dung trước khi gửi Tài |

#### Cách kiểm soát

- Mỗi việc đều bắt đầu từ issue Tài giao trên GitHub; Nhân giao việc cho AI và xem kết quả.
- Commit được tạo trên máy của Nhân, đứng tên Nhân, có thêm dòng `Co-Authored-By: Claude` để ghi rõ có AI hỗ trợ (cả 14 commit).
- Push, tạo pull request và comment trên GitHub đều được Nhân đồng ý trước khi AI thực hiện. Merge vào `main` do Tài làm.
- Mã được biên dịch và chạy thử; script SQL được chạy trên MySQL thật trước khi nộp.

#### Giới hạn đã gặp

- Lúc đầu AI dùng FULLTEXT cho tìm kiếm; khi chạy thử thì không tìm được chuỗi con nên phải đổi sang `LIKE`.
- Ảnh ERD từng bị cũ sau khi Tài thêm cột `private_key`; phát hiện khi rà lại và đã xuất lại.
- Bản đầu của ảnh git log có một dòng dấu nhắc lệnh do AI tự thêm, không có trong kết quả thật; đã bỏ để ảnh đúng với kết quả lệnh.

## Phần B – Phiên bản 2 (xử lý nghiệp vụ, PostgreSQL, server socket)

Phần này được điền dần trong lúc làm Phiên bản 2. Mỗi người chỉ ghi phần của mình.

### Cách điền (đọc trước khi ghi)

1. **Công cụ:** ghi tên công cụ AI đã dùng (Claude, Claude Code, ChatGPT, Copilot...), dùng qua đâu (chat, trình soạn mã, dòng lệnh), AI được quyền gì (chỉ đọc, hay đọc và ghi repository).
2. **Bảng việc:** mỗi dòng là một việc. Cột "Cách dùng AI" ghi AI làm gì cụ thể (viết mã, đọc mã, soạn nội dung, gợi ý). Cột "Tôi kiểm tra và quyết định" ghi bạn đã chạy thử, đối chiếu, sửa hoặc từ chối gì.
3. **Cách kiểm soát:** ai commit, ai push, ai merge; commit có dòng `Co-Authored-By` của AI hay không.
4. **Giới hạn đã gặp:** AI làm sai hoặc thiếu chỗ nào, bạn phát hiện và xử lý ra sao. Nếu chưa gặp thì ghi rõ "chưa ghi nhận", không để trống.
5. Ghi ngày theo dạng `ngày/tháng`. Việc không dùng AI thì không cần ghi.

### B.1. Trần Phước Tài (24127119)

**Công cụ:** Claude (Anthropic), dùng qua giao diện chat/agent. Không dùng công cụ AI nào khác cho đồ án.

#### Việc đã dùng AI hỗ trợ

| Ngày | Việc | Cách dùng AI | Tài kiểm tra và quyết định |
| --- | --- | --- | --- |
| 25–26/11 | Nối màn Đăng nhập, Đăng ký, Đăng xuất, Thông tin tài khoản, Đổi mật khẩu với CSDL (`Session`, `AuthService`, `UserService`, `LoginDao`) | Claude viết bản nháp mã theo kiến trúc 3 lớp (màn hình → service → DAO → CSDL) | Tài chạy ứng dụng với MySQL, tự thử đăng ký, đăng nhập, đổi mật khẩu, email trùng, kiểm tra bảng `login_history` bằng truy vấn; tự commit |
| 26/11 | Tín hiệu còn sống `last_seen`, hàm kiểm tra online dùng chung (`UserDao.onlineSql`), hướng dẫn trong README | Claude đề xuất cách tính online và viết mã | Tài quyết định không chấp nhận sai số trạng thái online, chọn thiết kế nhịp tim 30 giây và ngưỡng 3 phút |
| 26/11 | Đóng gói hai file chạy `chat-user.jar`, `chat-admin.jar` bằng Maven | Claude viết cấu hình `maven-assembly-plugin` | Tài cài Maven, chạy `mvn clean package` và chạy thử hai file jar |
| 29/11, 1/12 | Review pull request của Khang và Nhân (#39, #42, #45, #46) | Claude đọc nhánh, đối chiếu với kế hoạch và quy ước, ghi chú chỗ lệch | Tài đọc ghi chú, quyết định merge hay yêu cầu sửa; tự merge trên GitHub |
| 3/12 | Màn Quản lý người dùng (admin) nối CSDL (`AdminUserService`, `UserDao.findForAdmin`); review PR #49 của Khang | Claude viết mã, biên dịch thử toàn dự án, đọc và đánh giá PR #49 | Tài chạy `AdminApp`, thử lọc và sắp xếp; tự commit, tự tạo PR, tự merge |
| 5/12 | Đối chiếu yêu cầu kỹ thuật của thầy (PostgreSQL, Spring Boot + TCP socket) với hiện trạng; đề xuất thiết kế và phân công lại | Claude đọc mã và báo cáo Phiên bản 1, đề xuất kiến trúc server socket và cách chuyển PostgreSQL | Tài hỏi lại thầy về yêu cầu bắt buộc, chốt hướng làm và phân công với nhóm |
| 5/12 | Tách mỗi service thành interface và lớp cài đặt `XxxServiceImpl`, thêm `Services` để chọn chạy `local` hoặc `remote`; đổi 16 màn hình sang `Services.xxx()` (PR #53) | Claude viết script tách interface, viết `Services`, sửa các màn hình, biên dịch thử toàn dự án | Tài chạy `mvn -q compile`, mở `chat-user` và `chat-admin` thử đăng nhập và mở màn hình, tự commit, tự tạo và merge PR |
| 5/12 | Gói `net` giao tiếp qua TCP socket: `Request`, `Response`, `PushEvent`, `Wire` (chỉ nhận lớp trong danh sách cho phép), `RemoteClient`, `ServiceServer`; các lớp `model` thành `Serializable` | Claude thiết kế giao thức và viết mã, viết chương trình thử 12 tình huống bằng service giả (đăng nhập song song 200 lượt, lỗi nghiệp vụ, `Optional`, đẩy tin, ngắt kết nối) | Tài đọc thiết kế, chạy lại bằng ứng dụng thật ở bước sau, quyết định giữ socket thuần theo yêu cầu thầy |
| 5/12 | Máy chủ Spring Boot (`ChatServerApp`, `ServerConfig`), cấu hình `pom.xml` đóng gói `chat-server.jar`, loại Spring khỏi hai jar ứng dụng (`src/assembly/client.xml`) | Claude viết mã và cấu hình; không biên dịch được phần Spring vì môi trường của AI không có mạng, chỉ kiểm tra bằng bản giả | Tài chạy `mvn clean package`, bật `chat-server.jar`, đăng nhập `chat-user` qua socket và thấy log "Người dùng … vào/ra", thử đăng nhập sai và tắt máy chủ giữa chừng |
| 5/12 | Lỗi cấu hình: `mode=remote` bị bỏ qua vì ký tự BOM đầu file; sửa `AppConfig` tự bỏ BOM | Claude suy ra nguyên nhân từ kết quả lệnh Tài gửi, viết sửa và thử với file có BOM | Tài tạo file cấu hình, chạy lại, xác nhận ứng dụng đã đi qua máy chủ |
| 5/12 | Rà lại `main`: phát hiện máy chủ còn gửi mật khẩu băm của người khác và không kiểm tra quyền; sửa thành kiểm tra quyền theo kết nối và bỏ dữ liệu nhạy cảm khỏi kết quả | Claude đọc mã `main`, viết chương trình thử các kiểu dữ liệu qua bộ lọc socket, viết sửa và 19 kiểm tra | Tài chạy `chat-admin` thấy bị báo "Bạn chưa đăng nhập" (do admin chưa có màn đăng nhập, việc của Khang), quyết định chờ Khang thay vì làm tạm |
| 5/12 | Chuyển `Db`, `DbException`, `UserDao`, `LoginDao`, `pom.xml` sang PostgreSQL (nhánh `feature/tai-postgres`, chưa vào `main` vì phải đợi cả nhóm chuyển xong) | Claude đổi cú pháp SQL, dựng PostgreSQL 16 thử trong môi trường của AI và chạy từng câu SQL đã đổi với bảng thử | Tài cài PostgreSQL 17, kiểm tra tìm tên không dấu (`unaccent`) với chữ Việt, tự commit và push nhánh; sẽ chạy thử đăng nhập khi có script của Nhân |
| 8/12 | Rà các PR #54, #58, #59: gộp thử ba nhánh vào `main`, biên dịch, chạy hai script và các câu SQL trên PostgreSQL 16 trong môi trường của AI; chuẩn hoá múi giờ `Asia/Saigon` trong `Db` | Claude kéo nhánh về, gộp thử, chạy script và SQL, viết sửa `Db` | Tài merge ba PR theo thứ tự, chạy lại hai script trên PostgreSQL 17, `mvn clean package` và thử `chat-server`, `chat-user`, `chat-admin` ở `mode=remote`; phát hiện phải chạy từ thư mục `release` thì mới đọc đúng file cấu hình |
| 8/12 | Đẩy tin nhắn mới qua socket (`PushPublisher`, `ChatServiceImpl.sendText` đẩy `NEW_MESSAGE`, `Services.addPushListener`) và đặt mọi tài khoản về offline khi máy chủ khởi động | Claude viết mã, viết công cụ thử `PushTool` (không đưa vào kho), biên dịch phần không cần Spring trong môi trường của AI | Tài đóng gói, bật máy chủ, mở hai cửa sổ người gửi/người nhận, xác nhận tin đến đúng người và log máy chủ ghi "đã gửi" / "đang offline", rồi tự commit và push |
| 9/12 | Cập nhật `README.md`: cài PostgreSQL, cấu hình, cách chạy máy chủ và ứng dụng trong thư mục `release`, tình trạng chuyển đổi | Claude viết lại các mục theo kết quả Tài đã chạy | Tài đọc lại, chạy theo từng lệnh trên máy, tự commit |
| 9–10/12 | Màn **Đã chặn** (`BlockListPanel`, `UnblockDialog`, `FriendService.listBlocked / unblock`) và nút **Chặn** trong dialog Quản lý nhóm (PR #65); dialog Quản lý nhóm tự cập nhật khi vai trò hoặc thành viên đổi (qua sự kiện đẩy) | Claude viết mã, biên dịch thử, đọc mã `ManageGroupDialog` của Nhân để nối đúng chỗ | Tài chạy hai ứng dụng, thử chặn / bỏ chặn và đổi vai trò trên hai máy; tự commit |
| 9–10/12 | Admin 1.2–1.7 (PR #66): thêm, sửa, xoá, đổi mật khẩu, **cấp lại mật khẩu qua email**, xem lịch sử đăng nhập và danh sách bạn của người dùng (`AdminUserService`, `common/mail/MailSender`, `UserDao`) | Claude viết mã; viết `MailSender` bằng socket (STARTTLS / SSL, AUTH LOGIN) và thử với máy chủ SMTP giả; chạy các câu SQL (kể cả xoá kéo theo bảng khác) trên PostgreSQL 16 | Tài phát hiện đổi mật khẩu về đúng mật khẩu hiện tại vẫn được và yêu cầu chặn; tự thử các hộp thoại với `mode=remote` và email giả (`fake_smtp.py`); tự commit |
| 12/12 | Issue #69: **Quên mật khẩu** gửi mật khẩu mới qua email (`AuthService.resetPassword`, mở cho người chưa đăng nhập, giới hạn 1 lần mỗi 60 giây, luôn báo cùng một câu); nút **Chặn** ở Bạn bè đang online; **+ Tạo nhóm** ở Tìm người và Bạn bè đang online (tích sẵn người đang chọn); nối `GroupCrypto.ensureKeyPair` sau đăng nhập và `clear()` khi đăng xuất; ghi IP đăng nhập vào `login_history` (lỗi Khang báo) | Claude đọc mã sau khi `main` có PR #70 và #71, viết mã, biên dịch thử, thử riêng `CryptoUtil` (9 ca) và `Session` | Tài build lại và thử trên hai máy: IP hiện ở Lịch sử đăng nhập, Quên mật khẩu nhận email giả và đăng nhập được bằng mật khẩu mới, nhóm mã hoá nhắn qua lại đọc được (kể cả sau khi đăng nhập lại và khi thêm người thứ ba), `content` trong CSDL là bản mã, nút Chặn và Tạo nhóm; tự commit |
| 15/12 | Issue #85 (Nhân báo): một tài khoản mở 2 cửa sổ, đăng xuất ở 1 cửa sổ thì cửa sổ kia bị heartbeat đẩy ra, báo nhầm là bị khoá. Sửa `ServiceServer`: khi tài khoản còn kết nối khác thì chỉ gỡ kết nối vừa đăng xuất, không gọi `AuthService.logout` | Claude đọc `ServiceServer` và luồng `logout`, viết `hasOtherSession`, thử bằng 2 kết nối socket thật tới `ServiceServer` với `AuthService` giả (đăng xuất cửa sổ 1 thì heartbeat cửa sổ 2 vẫn `true`; đăng xuất cửa sổ cuối và tắt ngang vẫn gọi `logout`) | Tài build lại, thử 2 cửa sổ cùng tài khoản trên máy mình; tự commit |

#### Cách kiểm soát

- Mọi commit và merge do Tài tự thực hiện trên máy của mình, đứng tên Tài. Lịch sử git không có dòng đồng tác giả của AI.
- Repository gắn vào phiên làm việc với AI với quyền đọc trên GitHub. AI không tạo, sửa hay đóng issue, không push, không merge. Mọi issue và pull request do Tài tự tạo trên GitHub.
- Từ 5/12, AI còn ghi file trực tiếp vào thư mục dự án trên máy Tài (qua kết nối với ứng dụng máy tính). AI không chạy `git commit`, `git push` hay `git merge`; Tài xem `git status` và `git diff` rồi mới commit.
- Mọi đoạn mã do AI viết đều được Tài chạy thử trước khi commit.

#### Giới hạn đã gặp

- Một số lệnh AI chạy để sửa file trên máy Tài chỉ áp dụng một phần (ngày 3/12), làm file bị khai báo trùng và lỗi biên dịch; Tài báo lỗi, AI kiểm tra lại file thật trên máy và sửa.
- AI chưa chạy được giao diện Swing; các bước thử trên giao diện (lọc, sắp xếp, đăng nhập) do Tài tự thực hiện.
- Môi trường của AI không có mạng nên không tải được Spring Boot và không chạy được `mvn`; AI chỉ kiểm tra phần Spring bằng bản giả, còn biên dịch và chạy thật do Tài thực hiện (ngày 5/12). Cấu hình `pom.xml` đã qua `mvn clean package` trên máy Tài.
- Bản máy chủ đầu tiên (5/12) tin hoàn toàn vào ứng dụng: gửi cả mật khẩu băm trong danh sách người dùng và không kiểm tra quyền. AI phát hiện khi rà lại `main` và sửa; trước khi sửa, lỗ hổng này chưa bị ai khai thác vì mặc định ứng dụng chạy `mode=local`.
- AI từng viết hướng dẫn tạo file cấu hình bằng lệnh PowerShell cũ làm thêm ký tự BOM, khiến cấu hình `mode=remote` bị bỏ qua; Tài báo kết quả lệnh, AI tìm ra nguyên nhân và sửa mã đọc cấu hình.
- Ngày 9/12, một commit sửa dialog Quản lý nhóm bị đẩy thẳng lên `main` vì AI đưa lệnh git mà không nhắc kiểm tra đang ở nhánh nào; Tài quyết định giữ nguyên. Từ đó AI luôn tạo nhánh `feature/...` trước khi sửa và nhắc `git branch --show-current` trước mỗi lần commit.
- Ngày 10/12 Tài chạy `git add` từ thư mục `release` nên không có gì được commit; AI chỉ ra phải chạy git ở thư mục gốc. Ngày 10/12 Tài cũng sửa nhầm `config.local.properties` trong thư mục `.worktrees` thay vì `release`.
- AI không có Maven, thư viện PostgreSQL JDBC và Gmail trong môi trường của nó nên chưa chạy được phần ghi vào CSDL qua JDBC và gửi email thật; các phần này do Tài chạy thử trên máy mình (Quên mật khẩu qua email giả; email Gmail thật chưa thử).

### B.2. Nguyễn Đặng Hoàng Khang (24127410)

**Công cụ:** Claude (Claude Code) dùng qua một project trên claude.ai. AI đọc được repository, tạo nhánh `feature/khang-...`, commit, push và mở pull request bằng quyền GitHub Khang cấp; AI không merge vào `main` (Tài review và merge).

#### Việc đã dùng AI hỗ trợ

Các dòng dưới đây lấy từ lịch sử git và pull request; Khang rà lại cột cuối trước khi nộp.

| Ngày | Việc | Cách dùng AI | Khang kiểm tra và quyết định |
| --- | --- | --- | --- |
| 27/11 | Issue #37: câu SQL cho 8 màn admin, khung `AdminStatsDao`, `StatsService`, `GroupService`, `docs/notes/admin-queries.md` (PR #42) | AI viết code và chạy thử SQL trên MySQL với dữ liệu mẫu, gửi file cho Khang | Khang tự chép file vào máy, tự commit `bf424db` và tạo PR #42 |
| 1/12 | Issue #43: nối A2 Danh sách đăng nhập, A3 Nhóm chat với CSDL (PR #46) | AI viết code, chạy thử giao diện với MySQL, commit `96fadc9` đứng tên Khang và mở PR theo yêu cầu của Khang | Khang yêu cầu AI commit và push; AI giải thích lại từng file cho Khang |
| 3/12 | Issue #47: nối A4 Báo cáo spam (khoá tài khoản), A5 Người dùng mới, A6 Biểu đồ đăng ký; thêm hàm khoá dùng chung `UserService.setLocked` (PR #49) | Như trên, commit `b84f217` | Khang yêu cầu AI commit và push; đọc lại mô tả PR #49, chạy AdminApp thử khoá một tài khoản ở A4 và xem biểu đồ A6. |
| 7/12 | Issue #56: chuyển SQL thống kê sang PostgreSQL, màn đăng nhập admin, Đăng xuất, nối A7, A8, A9 | AI viết code, chạy thử với PostgreSQL 16 và máy chủ ở `mode=remote`, commit đứng tên Khang và mở PR | Khang yêu cầu AI làm issue #56, chạy thử đăng nhập admin, A7 lọc "> 3", A8, biểu đồ A9 và Đăng xuất trên máy mình. |
| 9/12 | Issue #60: dịch vụ nhóm chat cho người dùng (`GroupDao`, `GroupService`: tạo nhóm, đổi tên, thêm / xoá thành viên, gán admin, rời nhóm, đẩy sự kiện) và gợi ý tin nhắn bằng LLM (`LlmService`, Gemini qua chuẩn OpenAI Chat Completions) | AI đề xuất quy tắc (chỉ thêm bạn bè, admin cuối rời nhóm thì chuyển quyền), viết code, chạy SQL trên PostgreSQL 16 và chương trình thử 38 ca bằng 2 tài khoản (`khangndh`, `taitp`) qua máy chủ socket; LLM thử bằng máy chủ giả, chưa có khoá thật | Khang yêu cầu AI làm issue #60. Khang chọn Gemini làm nhà cung cấp LLM (có gói miễn phí, gọi qua chuẩn OpenAI Chat Completions), tự lấy khoá ở Google AI Studio; ngày 10/12 chạy thử với khoá thật (xem dòng 10/12). |
| 10/12 | Issue #67: mã hoá nhóm đầu cuối (`CryptoUtil`, `LocalKeyStore`, `GroupCrypto`, `GroupKeyService.rotateKey` bản thật, `ChatService.sendEncrypted / loadGroupKeys`, `UserService.savePublicKey`, ô tích mã hoá ở dialog Tạo nhóm), chỉnh câu bằng LLM (`LlmService.polishDraft`), kiểm thử màn admin qua socket | AI chọn thuật toán (RSA-OAEP 2048 bọc khoá AES-256-GCM, khoá riêng lưu ở máy người dùng), viết code, chạy chương trình thử 29 ca mã hoá với 3 tài khoản (`taitp`, `khangndh`, `nhanntt`) ở `mode=local`, thử lại bằng 4 tiến trình ứng dụng riêng qua máy chủ socket; thử 39 ca hàm admin qua socket và chụp 15 màn / dialog admin | Khang yêu cầu AI làm issue #67. Khang điền khoá Gemini (`gemini-flash-lite-latest`) vào `config.local.properties` trên máy mình, chạy thử `LlmService.polishDraft` với 2 câu nháp: cả 2 được viết lại đúng ý, lịch sự hơn. Phần mã hoá chưa chạy được trên máy Khang vì máy chưa có PostgreSQL, Khang dựa vào kết quả thử ghi trong PR #70. |
| 12/12 | Issue #74: thử Gợi ý và Chỉnh câu bằng LLM với khoá thật, thử admin cấp lại mật khẩu bằng email; sửa lỗi cấp lại mật khẩu cho email mẫu `...@example.com` (`MailSender.checkDeliverable`, PR #79) | AI dựng PostgreSQL 16 và máy chủ `mode=remote`, chạy Gợi ý / Chỉnh câu với khoá Gemini của Khang ở chat riêng, nhóm thường và nhóm mã hoá, thử các lỗi 401 / 429 / 500 / quá thời gian bằng máy chủ LLM giả, thử cấp lại mật khẩu bằng máy chủ SMTP giả, chụp 15 ảnh; phát hiện Gmail nhận cả địa chỉ `@example.com` nên mật khẩu bị đổi mà không ai nhận thư, viết sửa | Khang yêu cầu AI làm issue #74 và đồng ý cho AI chép khoá Gemini từ máy mình sang môi trường thử (không commit). Gửi thư bằng Gmail thật của dự án: ngày 15/12 Khang chạy `MailThu` trên máy mình với 5 dòng `smtp.*` của Tài, nhận được thư thử ở Gmail của Khang; địa chỉ `...@example.com` bị chặn đúng |
| 13–14/12 | Issue #82 và #83 (lỗi do Nhân tìm khi test chéo): chặn tài khoản không còn tồn tại thì báo lỗi rõ thay vì câu SQL; admin khoá tài khoản đang online thì người đó bị đẩy ra ngay (`PushEvent.ACCOUNT_LOCKED`, `ServiceServer.authorize`, `UserMainFrame.forceLogout`, PR #84) | AI đọc hai issue, chọn cách xử lý (đẩy sự kiện, chặn ở máy chủ, heartbeat trả `false` để dự phòng), viết code, thử bằng 2 kết nối socket `mode=remote` trên PostgreSQL, commit đứng tên Khang và mở PR | Khang yêu cầu AI sửa hai lỗi; Tài review và merge PR #84. Nhân test lại ở #76 (15/12): cả hai lỗi đã đạt, nhưng phát hiện lỗi mới #85 (đăng xuất 1 cửa sổ thì cửa sổ khác cùng tài khoản bị đẩy ra) do cách sửa #83 gây ra; Tài sửa #85 ở PR #86 và AI thử lại ngày 15/12: đạt |
| 12–14/12 | Issue #75: hướng dẫn sử dụng có ảnh (`docs/report/huong-dan/`), mục Điểm nổi bật (`docs/report/diem-noi-bat.md`), ảnh `git log` (`docs/report/git/khang-git-log.png`), rà phần B.2 (PR #80) | AI viết nội dung hướng dẫn theo mã nguồn của từng màn, dựng PostgreSQL 16 và máy chủ `mode=remote` từ `main` đã chốt code, viết chương trình mở từng màn thật và chụp 35 ảnh, gom ý Tài gửi vào Điểm nổi bật, tạo ảnh từ kết quả lệnh `git log` thật | Khang yêu cầu AI làm issue #75 và nhờ AI điền các ô của Khang trong bảng này theo những gì Khang đã làm; Khang tự chạy thử gửi Gmail thật (dòng 12/12), không tự sửa nội dung hướng dẫn. Ngày 15/12 theo yêu cầu của Tài, AI thêm bước điền `db.password` vào hướng dẫn, viết mục 3 Điểm nổi bật từ PR của Nhân (Nhân chưa gửi ý), rà 35 ảnh không lộ mật khẩu hay khoá, và test chéo nhanh trên `main` `7911e5f` qua socket: 19/19 ca đạt (đăng ký, đăng nhập, quên mật khẩu, chat riêng và nhóm, Gợi ý, Chỉnh câu bằng LLM giả, khoá tài khoản đang online, #85) |

#### Cách kiểm soát

- Mỗi đợt làm trên một nhánh `feature/khang-...` riêng và qua pull request; Tài đọc diff, chạy thử rồi mới merge.
- Commit AI tạo đứng tên Khang nhưng có dòng `Co-Authored-By: Claude` trong nội dung commit, nên `git log` phân biệt được phần AI làm. Commit `bf424db` (27/11) do Khang tự tạo.
- Mô tả mỗi PR ghi các file đã sửa và cách thử với dữ liệu mẫu, kèm số dòng kết quả mong đợi để người review đối chiếu.

#### Giới hạn đã gặp

- Ảnh chụp màn hình trong các lần thử do chương trình của AI chụp trong môi trường máy ảo, không phải chụp trên máy Khang.
- Issue #60: AI không có khoá API LLM nên chỉ thử được bằng máy chủ giả trả kết quả mẫu và với Gemini thật bằng khoá sai (nhận đúng lỗi 400). Câu gợi ý thật cần Khang chạy lại với khoá của mình.
- Issue #67: AI vẫn không có khoá Gemini nên `polishDraft` chỉ thử được nhánh báo lỗi (thiếu khoá, bản nháp trống). Khoá bí mật lưu ở máy người dùng nên đăng nhập máy khác sẽ tạo cặp khoá mới và không đọc lại được tin mã hoá cũ; AI ghi rõ giới hạn này trong `docs/notes/group-encryption.md`.
- Issue #74: môi trường của AI không kết nối được `smtp.gmail.com`, nên chỉ thử bằng máy chủ SMTP giả; bước gửi Gmail thật do Khang chạy. AI từng định kiểm tra thêm tên miền email bằng DNS, nhưng khi thử thì DNS trong môi trường của AI báo mọi tên miền (kể cả `gmail.com`) là không tồn tại; AI bỏ cách này vì trên mạng lạ nó có thể chặn nhầm email thật, chỉ giữ việc chặn tên miền mẫu.
- Issue #75: ảnh hướng dẫn do chương trình của AI chụp trong máy ảo (Linux, Xvfb), nên phông chữ và khung cửa sổ có thể khác một chút so với khi chạy trên Windows. Ảnh `git log` được vẽ lại từ kết quả lệnh `git log` thật trên nhánh `main`, không phải ảnh chụp cửa sổ dòng lệnh trên máy Khang.

### B.3. Nguyễn Trần Trung Nhân (24127476)

**Công cụ:** Claude Code (Claude, Anthropic), giống Phiên bản 1: chạy trong ứng dụng Claude trên máy của Nhân, được đọc và ghi thư mục repository, chạy lệnh (biên dịch, Docker để dựng CSDL thử) và dùng GitHub CLI bằng tài khoản của Nhân. Không dùng công cụ AI nào khác.

#### Việc đã dùng AI hỗ trợ

| Ngày | Việc | Cách dùng AI | Nhân kiểm tra và quyết định |
| --- | --- | --- | --- |
| 26/11 | Cột `users.last_seen` (tín hiệu còn sống) trong script, dữ liệu mẫu, ERD (issue #35, PR #38) | Claude sửa script, viết dữ liệu mẫu cho các trường hợp online / tắt ngang / chưa đăng nhập, xuất lại ảnh ERD | Chạy 2 script trên MySQL 8.4 (Docker), kiểm tra từng người mẫu online hay offline đúng quy tắc 3 phút |
| 26/11 | Câu SQL bạn bè và chat, `FriendDao`, `MessageDao`, `FriendService`, `ChatService` (issue #36, PR #39) | Claude viết SQL, chạy thử trên dữ liệu mẫu, viết DAO và service theo khuôn `AuthService` của Tài, viết chương trình thử 34 ca | Đọc `docs/notes/friends-chat-queries.md`, xem số dòng từng câu; chương trình thử 34/34 ca đúng |
| 1/12 | Màn Danh sách bạn bè nối CSDL: lọc, huỷ kết bạn, chặn, trạng thái online (issue #44, PR #45) | Claude viết mã màn hình và chương trình thử 13 ca (có tự bấm hộp thoại xác nhận) | Chạy thử trên MySQL thật, 13/13 ca đúng; yêu cầu bỏ dòng tác giả AI trong commit và PR từ đây (xem Cách kiểm soát) |
| 4/12 | Màn Lời mời kết bạn, Bạn bè đang online, nút Kết bạn ở Tìm người, khung `GroupKeyService.rotateKey` (issue #48, PR #51) | Claude viết mã, chương trình thử 20 ca | Mở lại Docker để chạy thử trên MySQL, 20/20 ca đúng; ghi kết quả vào PR |
| 6/12 | Chuyển `create_db.sql`, `sample_data.sql` sang PostgreSQL; đổi SQL trong `FriendDao`; cập nhật ERD và tài liệu (issue #57) | Claude đổi cú pháp (IDENTITY, TIMESTAMP, VARCHAR + CHECK, `unaccent`, `ON CONFLICT`, đặt lại bộ đếm), dựng PostgreSQL 14 bằng Docker, chạy 2 script và từng câu SQL của DAO với tham số không khai kiểu (giống `stringtype=unspecified` của Tài) | Đẩy 2 script lên trước 10:00 cho nhóm thử; đối chiếu số dòng từng bảng với bản MySQL, thử tìm không dấu / chữ hoa, đăng ký người mới không bị trùng `id` |
| 9/12 | Chat riêng thời gian thực: danh sách hội thoại, tạo chat riêng, chặn không gửi được, xoá tin / xoá lịch sử phía mình, tin chia theo ngày, nhận tin qua kênh đẩy của máy chủ (issue #61) | Claude viết SQL, `ChatService`, viết lại `ChatPanel` dùng dữ liệu thật; viết chương trình thử 49 ca cho service và 15 ca mở khung chat thật với 2 tài khoản (dựng `ServiceServer` trong chương trình thử để có kênh đẩy) | Xem kết quả và ảnh chụp khung chat; thử 2 chế độ: `remote` tin hiện sau khoảng 20 ms, `local` hỏi mỗi giây |
| 10/12 | Hoàn thiện chat nhóm, Gợi ý và Chỉnh câu bằng LLM, tìm trong tin nhắn thật, xoá nhiều tin, nối mã hoá nhóm vào khung chat (issue #68) | Claude viết `ChatService.searchMessages` / `hideMessages`, sửa `ChatPanel` và `MessageSearchPanel`, gộp nhánh mã hoá của Khang để dùng `GroupCrypto`; viết chương trình thử 45 ca cho service và 43 ca mở khung chat thật với 3 tài khoản qua socket | Xem kết quả và ảnh chụp; quyết định tắt Gợi ý / Chỉnh câu ở nhóm mã hoá để không gửi bản rõ lên máy chủ và LLM |
| 13/12 | Thiết kế CSDL cho báo cáo, rà `script/`, kịch bản video, ảnh `git log` (issue #76) | Claude dựng PostgreSQL 14 trống bằng Docker, chạy 2 script và đếm dữ liệu mẫu theo từng màn demo; đọc cấu trúc thật của CSDL (ràng buộc, chỉ mục) để viết `docs/report/csdl/`; so `create_db.sql` với bản Phiên bản 1 trong lịch sử git; soạn kịch bản video theo danh sách mục của issue | Đọc lại mô tả từng bảng; phát hiện cột `users.private_key_enc` không còn dùng (khoá bí mật chỉ lưu trên máy) và ghi rõ trong tài liệu; tự quay và đăng video |

#### Cách kiểm soát

- Mỗi việc bắt đầu từ issue Tài giao trên GitHub; Nhân giao việc cho AI và xem kết quả trước khi đẩy lên.
- Commit tạo trên máy của Nhân, đứng tên Nhân. 5 commit ngày 26/11 có dòng `Co-Authored-By: Claude`. Từ 1/12 Nhân yêu cầu commit và PR không ghi tài khoản AI nữa, nên việc có AI hỗ trợ được ghi đầy đủ ở bảng trên thay cho dòng đó.
- Push, tạo pull request và comment trên GitHub do AI thực hiện bằng tài khoản Nhân khi Nhân yêu cầu. Merge vào `main` do Tài làm.
- Script SQL chạy trên CSDL thật (MySQL 8.4, từ 6/12 là PostgreSQL 14, đều bằng Docker) trước khi đẩy; mã Java được biên dịch và chạy chương trình thử với CSDL.

#### Giới hạn đã gặp

- Chương trình thử do AI viết từng có kỳ vọng sai (26/11: quên rằng có lời mời theo chiều ngược lại; 4/12: quên rằng `huongvt` vừa đăng nhập thật nên đang online). Mã đúng, kỳ vọng sai; đã sửa kỳ vọng và chạy lại trên dữ liệu sạch. AI cũng từng báo nhầm số ca thử (22 thay vì 20) và đã đính chính.
- 4/12 Docker không khởi động được, AI chỉ biên dịch được chứ chưa chạy thử; PR #51 ghi rõ điều này, chạy thử sau khi Nhân mở lại Docker.
- 6/12 máy không có Maven nên AI không chạy được `mvn -q compile`; Nhân đồng ý cho tải driver PostgreSQL (kiểm tra mã SHA-1 với Maven Central) để AI biên dịch phần cần thiết bằng `javac` và chạy chương trình thử 49 ca (đăng nhập, đăng ký, bạn bè, lời mời, online, tin nhắn) trên PostgreSQL: 49/49 đúng. Giao diện Swing chưa chạy với CSDL mới.
- 9/12 AI không chạy `chat-server.jar` thật (cần Maven và Spring); kênh đẩy được thử bằng cách dựng `ServiceServer` y như `ServerConfig` trong chương trình thử. Khung chat chạy với giao diện Nimbus vì máy không có FlatLaf. Chạy bản `release` với hai tài khoản do Nhân làm.
- 10/12 máy không có khoá Gemini nên Gợi ý / Chỉnh câu được thử bằng dịch vụ LLM giả trong chương trình thử; với dịch vụ thật chỉ thử được thông báo khi thiếu khoá. Bài thử từng có kỳ vọng sai (bấm nút tìm khi thanh tìm đang mở thì thanh tìm đóng lại); mã đúng, đã sửa bài thử và chạy lại trên dữ liệu sạch.
- 13/12 AI không xuất lại được ảnh ERD (lệnh mở trình duyệt chạy ngầm bị chặn), nên tài liệu báo cáo dùng lại ảnh xuất ngày 6/12; đã đối chiếu lịch sử git: `create_db.sql` và `erd.mmd` không đổi từ hôm đó. Ảnh `git log` trong `docs/report/git/` được chương trình vẽ lại từ đúng kết quả lệnh `git log`, không phải ảnh chụp màn hình.
- Khi chạy thử phát hiện Java trên Windows báo múi giờ `Asia/Saigon` (tên cũ), PostgreSQL bản Docker (Debian) không nhận nên từ chối kết nối; chạy với `-Duser.timezone=Asia/Ho_Chi_Minh` thì được. Đã ghi vào `script/README.md` và báo Tài (phần `Db`).

## Kiểm tra trước khi nộp

- [ ] Cả 3 phần đã có công cụ, bảng việc, cách kiểm soát và giới hạn.
- [ ] Số commit, số PR ghi trong log khớp với lịch sử git.
- [ ] Phần của Khang và Nhân không còn dòng gợi ý `(... điền ...)`.
- [ ] Đã đưa file này vào thư mục nộp bài (file này đã gồm cả nhật ký Phiên bản 1).
