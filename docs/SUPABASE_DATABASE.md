# Database chung Supabase — chuyển dữ liệu ChatMe

Người dùng yêu cầu ngày 05/12/2026: dùng Supabase làm database chung và chuyển **cả dữ liệu
hiện có trên máy**, không nạp lại bộ seed. Người dùng tự tạo project Supabase của nhóm.

## Trạng thái ngày 05/12/2026

Đã chuyển dữ liệu ứng dụng lên project Supabase của người dùng qua Session pooler 5432,
TLS `verify-full` với CA đã tải từ dashboard. PostgreSQL nguồn 16 → đích 17.
Đích chưa có bảng trước import. Đã khôi phục và đối chiếu đủ **13 bảng, 3.290 dòng, 12 sequence,
26 tài khoản**; dữ liệu tiếng Việt, BCrypt, FK/index được giữ.

Đã chạy server standalone thật với hai `ServerConnection` qua TLS 1.3: đăng ký/đăng nhập,
hồ sơ, lời mời/kết bạn, tin nhắn hai chiều, read receipt, tin offline sau đăng nhập lại,
lịch sử và ghi audit vào Supabase đều đạt. Dữ liệu kiểm thử tạm đã dọn; SHA-256 nội dung
cả 13 bảng sau dọn vẫn khớp snapshot nguồn. Sequence tăng do kiểm thử được giữ để tránh tái dùng ID.
Các enum CHECK có cách hiển thị ép kiểu khác giữa PostgreSQL 16 và 17; đã đối chiếu tương đương,
các index/PK/FK và CHECK khác khớp. RLS bật đủ 13 bảng, anon/authenticated không có quyền SELECT.

`config.properties` trên máy hiện tại đã trỏ Supabase; chỉ thay khóa DB, giữ TLS/SMTP/LLM.
Server chạy bằng lệnh `java -jar ...` mặc định đã khởi động và trả PING qua TLS 1.3.
Server kiểm thử đã dừng; khi mở lại bằng cấu hình mặc định, ứng dụng dùng Supabase.
Database local vẫn được giữ; cấu hình local cũ nằm tại
`.local/config-before-supabase-20261205.properties`. Bản sao dữ liệu nằm trong
`.local/supabase-transfer/20261205-cloud-cutover/`.

Các file cấu hình/chứng chỉ/backup riêng được Git bỏ qua. Pull code không tự tạo cấu hình
Supabase trên máy khác. Client của nhóm kết nối đến cùng một server Java đang chạy;
không phát tán cấu hình database riêng của server cho các máy client.
[Bằng chứng chuyển cloud](review/tv1/evidence/supabase-2026-12-05/cloud-cutover.txt).

## Kiến trúc và phạm vi

Client User/Admin → cùng một server Java TLS → PostgreSQL Supabase.
Server vẫn dùng Hibernate/JDBC, kiểm tra quyền và phát sự kiện bằng socket như hiện tại.
Supabase Auth/Realtime/Data API không thay cơ chế đăng nhập và chat của dự án.
Mỗi thành viên chạy server Java riêng cùng trỏ vào DB chung sẽ chưa có fan-out realtime giữa các server;
nhóm dùng một server Java đang hoạt động, client cùng kết nối đến server đó.

Công cụ mới độc lập tại `server/tools/SupabaseTransfer` và `script/supabase-database.ps1`.
Không sửa AppConfig/HibernateUtil, handler/DAO, POM, protocol hay các SQL 00–90 do thành viên khác phụ trách.
Chỉ sao lưu schema `public` của database ứng dụng; không đụng database kiểm thử, schema auth/storage
của Supabase hoặc xóa dữ liệu local. Không chạy `00_create_database.sql` trên Supabase.

## 1. Tạo project và chuẩn bị kết nối

1. Tạo project trong tài khoản/organization của nhóm tại [Supabase Dashboard](https://supabase.com/dashboard).
   Lưu database password trong trình quản lý mật khẩu. Không gửi password/API key trong chat.
2. Mở **Connect → Session pooler**, lấy đúng Host, Port (5432), User, Database từ dashboard.
   Server Java chạy lâu dài dùng session mode khi mạng chỉ có IPv4. Không dùng transaction pooler 6543.
   Nếu máy có IPv6, Direct connection cũng được hỗ trợ cho migration và server.
3. **Database Settings → SSL Configuration**: tải CA certificate, lưu `.local/supabase-ca.crt`.
   Có thể bật Enforce SSL trên project. Công cụ luôn yêu cầu `sslmode=verify-full` khi đến Supabase.
4. Điền các khóa database trong `.local/supabase.properties` đã chuẩn bị riêng:

```properties
db.url=jdbc:postgresql://YOUR_POOLER_HOST:5432/postgres?sslmode=verify-full&sslrootcert=.local/supabase-ca.crt
db.username=postgres.YOUR_PROJECT_REF
db.password=YOUR_DATABASE_PASSWORD
db.poolSize=5
db.showSql=false
```

Host và username phải chép từ Connect, không suy ra host từ Project URL hoặc tự ghép region.
Với Direct connection, host thường `db.PROJECT_REF.supabase.co`, username là `postgres`.
Database đích là `postgres`; các bảng ứng dụng nằm trong schema `public`.
Không dùng anon key/service_role key thay cho database password.
File này giữ các thiết lập TLS/SMTP/LLM hiện có và được Git bỏ qua qua `.local/`.
Giá trị chứa backslash trong Java properties cần ghi `\\` cho một ký tự `\`.

Nguồn: [chọn kết nối Supabase](https://supabase.com/docs/guides/database/connecting-to-postgres),
[CA certificate và SSL](https://supabase.com/docs/guides/platform/ssl-enforcement),
[pgJDBC SSL](https://jdbc.postgresql.org/documentation/ssl/).

## 2. Xuất toàn bộ dữ liệu hiện tại

Đóng server Java trước bản export cuối để không có dữ liệu mới phát sinh sau snapshot.
PostgreSQL cục bộ vẫn phải chạy. Từ thư mục gốc dự án:

```powershell
.\script\supabase-database.ps1 -Action Export -Offline
```

Script build công cụ rồi xuất vào thư mục `.local/supabase-transfer/YYYYMMDD-HHMMSS`.
Ghi lại đường dẫn bundle mà công cụ in ra. Lượt sau dùng `-SkipCompile` nếu code không đổi.
Không ghi đè bundle cũ; có thể chỉ định tên thư mục mới bằng `-Bundle`.
Sau lần chuyển cloud đã ghi ở trên, `config.properties` trỏ Supabase. Nếu cần xuất lại **DB local**,
thêm `-Config '.local/config-before-supabase-20261205.properties'` để chọn đúng nguồn local.
Công cụ Export này chỉ hỗ trợ nguồn local của dự án, không dùng để sao lưu database cloud đang hoạt động.

Bundle có `database.dump`, `manifest.json` và log riêng. Manifest lưu SHA-256 archive, số dòng,
SHA-256 toàn bộ nội dung từng bảng (sắp xếp theo khóa chính, timezone UTC), giá trị và is_called của sequence.
Manifest và pg_dump dùng cùng exported PostgreSQL snapshot trong một transaction readonly.
Sequence không có MVCC nên cần đóng server/writer khi export cuối.
Bundle chứa dữ liệu thật và password hash; giữ trong `.local/`, không đưa lên Git hoặc gửi trong chat.

## 3. Nhập vào project mới

Project đích cần có schema public chưa chứa bảng. Công cụ dừng nếu đã có bảng, không dùng DROP/clean,
không thêm dữ liệu lên các bảng hiện hữu. Nếu từng import thành công, dùng Verify thay vì import lần nữa.

```powershell
.\script\supabase-database.ps1 -Action Import -Bundle '.local/supabase-transfer/YYYYMMDD-HHMMSS' -SkipCompile
.\script\supabase-database.ps1 -Action Verify -Bundle '.local/supabase-transfer/YYYYMMDD-HHMMSS' -SkipCompile
```

Công cụ khôi phục schema/rows/PK/FK/index/sequence từ archive, không chạy lại `90_seed.sql`.
Bỏ owner/ACL/schema-public/extension của nguồn để giữ schema public và hệ thống role Supabase.
`pgcrypto` được bảo đảm tồn tại trong schema extensions nếu chưa cài.
Mỗi bảng ứng dụng được bật RLS; thu hồi quyền bảng/sequence của anon và authenticated.
Schema + dữ liệu + RLS/revoke chạy cùng một transaction psql `ON_ERROR_STOP`, không để cửa sổ
bảng mới có thể bị đọc ẩn danh qua Data API. Server dùng database role sở hữu bảng để đọc/ghi,
quyền user ứng dụng vẫn kiểm tra ở Java. Không thêm policy public cho password_hash/lịch sử chat.

Sau import, công cụ kiểm tra số dòng/checksum/sequence và RLS. Nếu có lỗi, chưa đổi cấu hình server.
Log chi tiết nằm trong bundle vì lỗi SQL có thể chứa nội dung bản ghi; console không in mật khẩu/dữ liệu.
Không paste `restore.sql` có COPY FROM stdin vào SQL Editor; script dùng psql đúng giao thức restore.

Nguồn: [pg_dump](https://www.postgresql.org/docs/16/app-pgdump.html),
[psql --single-transaction/ON_ERROR_STOP](https://www.postgresql.org/docs/16/app-psql.html),
[Supabase RLS](https://supabase.com/docs/guides/database/postgres/row-level-security).

## 4. Chuyển server sau khi xác minh

Chạy thử riêng bằng cấu hình Supabase để giữ nguyên config local:

```powershell
java -jar server/target/server-1.0.0-standalone.jar --config=.local/supabase.properties
```

Chỉ chạy một server; không mở đồng thời server local và cloud trên cùng cổng/cho các client cùng nhóm.
Kiểm tra LOGIN, hồ sơ, lịch sử chat, gửi/nhận giữa hai client. Server khởi động sẽ reset trạng thái
online trong DB như trước; session socket không nằm trong backup và cần đăng nhập lại.
Sau khi chạy ứng dụng, dữ liệu/audit/sequence đã thay đổi nên checksum khác snapshot cũ là bình thường.
Verify phải thực hiện trước khi bật server/writer.

Khi chốt Supabase làm DB dùng chung, sao lưu config local trong `.local/` rồi cập nhật **chỉ**
db.url/db.username/db.password/db.poolSize trong config.properties; giữ TLS/SMTP/LLM.
CHAT_DB_* nếu được đặt sẽ ghi đè config theo AppConfig hiện tại, cần kiểm tra trước khi khởi động.
Không tự động đồng bộ ngược dữ liệu cloud về local. Backup local giữ để đối chiếu/khôi phục có chủ đích.
Chỉ máy chạy server giữ database password/SMTP/LLM key. Máy client dùng địa chỉ server và cấu hình TLS
của client; không gửi file cấu hình riêng của server cho các máy client.

## Kiểm thử công cụ

`./script/test-phase1.ps1 -Test SupabaseTransferTest -Offline`.
Nguồn test là chatme_phase1_test; đích duy nhất chatme_supabase_transfer_test trên loopback:55432.
Flag local verification chỉ dùng trong test Java, không mở qua wrapper thao tác Supabase.
Các ca: giữ tất cả row/hash/sequence/FK; RLS chặn API role; không ghi đè đích có dữ liệu;
SQL restore lỗi rollback cả schema/data rồi retry; archive bị sửa; dữ liệu đích bị sửa;
khóa cổng transaction pooler/TLS sai/đích ngoài Supabase; properties có ký tự đặc biệt.

Lúc chuẩn bị công cụ chưa có project/kết nối cloud. Kết quả kiểm thử cục bộ và đối chiếu bản sao dữ liệu ứng dụng:
[bằng chứng ngày 05/12/2026](review/tv1/evidence/supabase-2026-12-05/verification.txt).
Lượt chuyển và kiểm thử cloud thật sau khi người dùng điền cấu hình/CA được ghi riêng ở mục trạng thái trên.
