# ServerConnection Phase 0 — TV2 Trang

Cập nhật 01/12/2026. Phạm vi: transport client dùng chung cho UserApp/AdminApp.

## Protocol đang sử dụng

`ServerConnection` dùng `Packet` chuẩn của Thành theo [PROTOCOL_V2.md](PROTOCOL_V2.md).
`Phase0PacketCodec` giữ tên cũ để tránh thay đổi không cần thiết; lớp này đã chuyển sang
`Packet.request` / `Packet.fromJson`, không còn định nghĩa envelope riêng hoặc fallback legacy.
Không sửa `common/protocol`, dispatcher, handler xác thực, heartbeat hay DAO của thành viên khác.

## API và vòng đời

- Tạo SSLContext bằng `TlsContexts.client(truststore, password)` ngoài EDT. Không dùng trust-all.
- `ServerConnection.connect(context, host, port)` trả future; connect/handshake chạy nền,
  xác thực chứng chỉ và hostname. Connect timeout 5 giây, handshake timeout 10 giây.
- `request(command, JsonObject)` trả `CompletableFuture<Response>`, timeout mặc định 10 giây.
  Overload nhận `Duration`; deadline bao gồm thời gian chờ ghi. Payload được sao chép.
- `Response.successful()` phân biệt thành công với lỗi nghiệp vụ trong `Response.error()`.
  EOF/lỗi socket/TLS/frame/timeout làm future thất bại. Response được ghép theo UUID;
  response trễ, trùng hoặc ID lạ bị bỏ qua, không ghép vào request tiếp theo.
- `addEventListener(listener)` trả subscription `AutoCloseable`; đóng subscription để bỏ đăng ký.
  Event callback chạy trên Swing EDT; RuntimeException ở một listener không chặn listener khác.
  Payload được sao chép riêng cho từng listener.
- Không gọi `get()` / `join()` trên EDT. Callback connect/request không bảo đảm chạy trên EDT;
  cập nhật UI từ callback này phải dùng `SwingUtilities.invokeLater`.
- Request vượt giới hạn 8192 ký tự sau serialize (kể cả escape HTML) thất bại cục bộ,
  không ghi ra socket, không đóng kết nối và không làm lỗi các request khác.
- `close()` gọi lặp lại an toàn; đóng socket, dọn pending/timer/worker. Request sau close thất bại.
  Timeout/cancel không hoàn tác request đã gửi; không tự retry thao tác ghi hoặc tự reconnect.

Ví dụ dưới đây giả định `tls` đã được tạo trên worker:

```java
ServerConnection.connect(tls, "localhost", 8443).thenAccept(connection -> {
    connection.addEventListener(event -> {
        // Đang trên Swing EDT: cập nhật UI theo event.name()/event.payload().
    });
    connection.request(Commands.WHOAMI, new JsonObject()).whenComplete((response, error) -> {
        SwingUtilities.invokeLater(() -> {
            // Hiển thị kết quả, lỗi nghiệp vụ hoặc lỗi transport/timeout.
        });
    });
    // Lưu connection để dùng cho các request tiếp theo và close khi kết thúc sử dụng.
});
```

`ClientHeartbeat` do Vy cung cấp là thành phần riêng. Ứng dụng chỉ khởi tạo một heartbeat
cho mỗi connection và đóng heartbeat cùng connection; không thêm vòng PING thứ hai trong
`ServerConnection`. Theo cấu hình hiện tại của Vy: PING mỗi 10 giây, deadline 30 giây;
server giới hạn 30 giây không nhận frame hoàn chỉnh.

## Kiểm tra thực tế ngày 01/12/2026

Lệnh chạy từ project root, JDK 17+ với `java`, `javac`, `keytool` có sẵn:

```powershell
$env:JAVA_HOME = Split-Path (Split-Path (Get-Command javac).Source)
.\mvnw.cmd -B -pl server -am test-compile org.apache.maven.plugins:maven-surefire-plugin:3.5.4:test '-DforkCount=0' '-Dtest=ServerConnectionTest,Phase0IntegrationTest,TlsLoginTest' '-Dsurefire.failIfNoSpecifiedTests=false'
```

Dùng Surefire 3.5.4 qua CLI, không đổi POM. Có thể thêm `-o` khi dependency đã được tải đủ.
Test cần quyền mở socket loopback; chạy trong sandbox chặn mạng có thể báo `Permission denied`.
Chứng chỉ/truststore sinh trong thư mục tạm, cổng ephemeral; không dùng khóa thật trong repo.

| Bộ kiểm tra | Kết quả | Phạm vi |
|---|---|---|
| ServerConnectionTest | 13/13 qua | Relay TLS riêng trong test; response khác thứ tự/event xen kẽ; EDT/listener lỗi; timeout/cancel/EOF/close; packet/frame lỗi; chứng chỉ/hostname; request quá lớn và sát giới hạn; tích hợp server chung |
| Phase0IntegrationTest của Thành | 5/5 qua | Packet + dispatcher + TLS/auth mock, quyền Admin, push event, cấu hình và validation |
| TlsLoginTest hiện có | 12/12 qua | Hồi quy auth legacy, phiên, TLS và nhiều client |

Hai ca mới chạy trực tiếp với `TlsChatServer`, `Dispatcher`, `Packet` và auth mock hiện có:

1. A/B LOGIN hai tài khoản; A gửi `TEST_RELAY`, handler lấy actor từ phiên A và gọi
   `sendEventToUser` tới B; xác nhận response của A giữ nguyên ID, B nhận đúng nội dung
   trên EDT, listener lỗi không ngăn listener khác. Lệnh relay được đăng ký bởi fixture test.
2. Request trả lời chậm hết timeout; PING tiếp theo vẫn ghép đúng. Kiểm tra `ClientHeartbeat`
   gửi PING, rồi shutdown server làm mọi pending thất bại và callback mất kết nối được gọi.

Các route `TEST_RELAY`, `TEST_SLOW`, `TEST_WAIT` chỉ tồn tại trong test, không thêm vào
`Commands`, đặc tả production hoặc ServerApp. Test dùng auth mock và không kết nối PostgreSQL.
Báo cáo JUnit nằm tại `server/target/surefire-reports/` (không commit thư mục target).

## Ranh giới và công việc tiếp theo

Transport đã được kiểm tra với protocol/server chung; không còn phụ thuộc Thành cung cấp
envelope/dispatcher hay Vy cung cấp PING như ở bản nháp 29/11.
Ca A/B là kiểm tra transport qua route thử nghiệm, chưa phải chat nghiệp vụ Phase 1.
`MESSAGE_SEND`, lưu DB, kiểm tra quyền chat, tin offline/receipt và định tuyến nghiệp vụ
cần handler/EventRouter Phase 1 theo phân công. Không coi test này là bằng chứng đã chạy
chat qua ServerApp/PostgreSQL thật, tích hợp GUI chat hoặc đăng nhập AdminApp.
Giữ nguyên luồng User/heartbeat của Vy; việc AdminApp sử dụng lớp dùng chung cần được ghép
trong phạm vi đăng nhập Admin của Thành.
