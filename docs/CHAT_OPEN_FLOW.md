# Mở hội thoại V2 và tải receipt theo lô

Khi chọn hội thoại đã có trong danh sách, ChatPanel dùng metadata hiện tại rồi
tải lịch sử. Nội dung được render trên EDT trước khi tải receipt và sự kiện nhóm.
Lịch sử/context không tự gọi một request receipt cho từng tin. `ChatBUS.getThread`
vẫn cung cấp snapshot đầy đủ cho caller cần đợi receipt; GUI dùng API trang.
Event/mutation vẫn làm mới metadata và kiểm quyền từ server. Kết quả tải cũ bị
loại theo lifecycle, request, revision và hội thoại đang chọn.

## Bổ sung tương thích MESSAGE_LIST

Server và UserApp phải được cập nhật cùng phiên bản. Không cần migration SQL.
Chế độ receipt một tin hiện tại được giữ nguyên. Chế độ batch mới:

```json
{"conversationId":123,"receiptsMessageIds":[901,902],"limit":50}
```

- ID là số nguyên dương, khác nhau, từ 1 đến 20 ID/lô. `limit`: 1–50 dòng receipt.
- Response giữ cấu trúc hiện có: `messages: []`, `nextCursor: null`, `receipts`
  gồm `messageId`, `recipientId`, `deliveredAt`, `readAt`; `receiptsNextCursor`.
- Trang sau gửi cùng conversationId, cùng tập ID và `receiptsCursor` đã nhận.
  Thứ tự phân trang tăng theo `(messageId, recipientId)`, không dùng offset.
- Cursor gắn actor/session/hội thoại/tập ID, TTL 5 phút, tối đa 1024 cursor server.
- Không trộn pending/history/receipt một tin với batch. Payload sai trả
  INVALID_REQUEST; cursor hết hạn trả CONFLICT; mất membership trả FORBIDDEN.
- Chỉ trả receipt của tin do actor gửi, còn hiển thị theo membership,
  cleared_before và message_deletions. ID của người khác hoặc tin đã ẩn bị loại,
  không tiết lộ trạng thái của chúng. Actor lấy từ session, kiểm ACTIVE như cũ.
- Một query lấy receipt theo lô; response vẫn chịu giới hạn 8192 ký tự. Khi đầy
  frame, trả cursor tiếp; không bỏ qua dòng. Không ghi delivered/read khi đọc.

Một trang 20 tin của actor trước đây cần ít nhất 20 request receipt. Nay thường
chỉ cần một request batch sau khi tin đã hiện; nhóm đông/frame nhỏ có phân trang.
Lỗi tải receipt được báo riêng; không thay tin bằng dữ liệu mock hoặc plaintext.
Callback live được hợp nhất để không hạ READ/DELIVERED về trạng thái cũ.

Review: Thành xem phần batch trong ChatReadService/ChatReadRepository. Phần thay
đổi A03 local có sẵn trong PROTOCOL_V2.md không được chỉnh trong lượt tối ưu này.

## Ưu tiên danh sách khi mở app — 16/12/2026

- CONVERSATION_LIST không lấy metadata/preview/unread/quyền theo từng hội thoại
  bằng các JDBC request riêng. Một query kiểm capability bảng crypto và một query
  projection PostgreSQL có lateral aggregates cho toàn bộ hội thoại hiện có quyền.
  Một query khóa membership theo conversationId trước projection để giữ nhất quán
  với remove/clear. Kiểm ACTIVE/session, DTO, frame 8192 và cursor snapshot giữ nguyên.
- Thứ tự mới nhất `(lastActivity,id)` lấy trong DB; cursor giữ tập/thứ tự ID đầu,
  trang sau lấy projection mới và loại membership đã mất, không thêm hội thoại
  mới vào snapshot cũ. Preview áp cleared_before, xóa riêng, placeholder recall
  và ciphertext; unread chỉ tính receipt chưa đọc còn quyền nhìn thấy.
- LOGIN khởi động một future tải danh sách trước. RemoteChatData đầu tiên dùng
  kết quả này thay vì gửi lại. Mutation trước lúc dùng làm snapshot mất hiệu lực.
  Swing hierarchy event không xếp thêm một refresh trùng khi đã có request đang chạy.
- ChatPanel sau khi gắn kết quả danh sách mới cho phép background delivery/E2EE
  khởi động qua invokeLater. Session không có GUI vẫn tự sync sau khi tải danh sách
  và đợi thêm 2 giây, không đòi mở chat. Không giảm bảo vệ TOFU/DPAPI hoặc ACK trước
  khi accept/lưu bền vững. Logout hủy future đang chờ, callback gắn đúng session.
- Không tăng timeout, không retry mutation, không sửa schema hoặc seed Supabase.
  Đo read-only cùng tài khoản 10 hội thoại trên Supabase: projection batch mới
  255/224/215 ms, so với 7203 ms cho các summary riêng trước đó (chưa tính sort/lock).
  Đây là timing projection, không phải tổng thời gian LOGIN hoặc GUI end-to-end.
- Thành review ChatReadRepository/ChatReadService; Vy review phần thứ tự startup
  và future lifecycle trong ClientRuntime. Các local A03/AI log được giữ nguyên.

Kiểm tra đã chạy:

- `.local/startup-final-regression.log`: 46/46 PASS, không skip, Java 17/PG17 riêng:
  PostgresChatReadTest, PostgresChatOpeningTest, PostgresDeliveryTest,
  PostgresMessageSearchTest, PostgresGroupTest, PostgresU10MutationTest.
- `.local/startup-cache-final-tests.log`: 8/8 PASS trên nguồn cuối; bổ sung ca bỏ
  startup snapshot sau gửi tin và danh sách hiện trong khi backlog bị giữ; U10
  tiếp tục PASS. Live event/recall/delete/read/membership invalidates cached startup.
- Projection mới được đối chiếu bằng JSON với summary cũ cho DIRECT/GROUP, peer
  LOCKED, xóa riêng, cleared_before, placeholder thu hồi và unread; JDBC proxy kiểm
  đúng 2 statement cho capability+projection, không tăng theo số hội thoại.
- `.local/startup-final-gui.log` và
  `.local/e2ee-v2/startup-priority-20261216/acceptance.log`: PASS gate hai/ba UserApp
  độc lập + ServerApp JAR/Java17 thật + PG17 riêng: tự mở DPAPI, TOFU/optional verify,
  restart, offline auto-delivery, U10, ADD/REMOVE/LEAVE/conflict, ciphertext-only DB
  và người rời không giải mã được khóa mới. Đây là Swing driver, chưa kiểm chuột tay.
- `.local/startup-readonly-timing.log`: 10 hội thoại Supabase, batch 263/247/254 ms
  trong lượt đo cuối; không ghi dữ liệu Supabase. Build JAR cuối trong
  `.local/e2ee-v2/startup-priority-20261216/build.log` PASS. Không tăng timeout để
  lấy PASS, không chạy lại toàn bộ suite dự án.

File mốc này: ChatReadRepository, ChatReadService, ClientRuntime, RemoteChatData,
ChatPanel; PostgresChatReadTest, PostgresChatOpeningTest; tài liệu CHAT_OPEN_FLOW.
Không commit/push hoặc ghi AI log. Khởi động lại server và hai UserApp để dùng JAR mới.

### Hiện tin ngay, cập nhật bằng event (2026-12-16)

- `RemoteChatData.sendAndGet` / `ChatBUS.sendRemoteMessage` trả ThreadMessage từ
  response MESSAGE_SEND/E2EE_MESSAGE_SEND hiện có; `send`/`sendMessage` cũ vẫn
  tương thích. TLS, framing, protocol, dispatcher và SQL nghiệp vụ không đổi.
- ChatPanel tạo bubble ID âm chỉ trong GUI trước khi chạy worker, ghi Đang gửi;
  response có ID thật thay bubble chờ và cập nhật preview tại chỗ. Không gọi
  CONVERSATION_LIST rồi MESSAGE_LIST để mới hiện tin. Không xóa bản nháp mới mà
  người dùng nhập trong khi request cũ đang chạy. ID âm không được dùng mutation
  hoặc ACK; menu pending chỉ cho copy.
- NEW_MESSAGE giải mã/đọc DTO trên worker, ghép theo messageId; RECEIPT_UPDATED
  chỉ ghép những tin liên quan, giữ timestamp đầu tiên/tên đã tải. Không reload
  lịch sử sau ACK read; chỉ cập nhật unread tại chỗ. Group gửi mới tải snapshot
  receipt riêng ở nền để tổng người nhận chính xác, không lấy lịch sử/group_events.
- Plain delivery phát event UI ngay sau chấp nhận vào inbox RAM, ACK chạy trên
  worker; không bắt tin mới chờ hết backlog/ACK. E2EE vẫn qua EpochClient và kho
  bền vững trước ACK, không có đường fallback plaintext hay bỏ xác minh khóa.
- Presence chỉ tải metadata theo nhóm request gộp, không tải thread. Search đang
  mở làm mới có debounce. Đối chiếu định kỳ V2 30s (cả nhịp đầu); mở chat, tải
  trang/context và mutation recall/delete/clear/membership vẫn đọc kiểm quyền
  từ server như trước để loại cache cũ. Background receipt/ACK lỗi không tự khóa
  composer; mất kết nối/khóa tài khoản vẫn khóa theo listener session hiện có.
- Thông tin tin nhắn hiện receipt cache trước nếu có, cập nhật nền. Lỗi cập nhật
  giữ cache kèm thông báo, không biến thành lỗi toàn bộ kết nối.

**Timeout và giới hạn:** không tự phát lại SEND. Lỗi nghiệp vụ xác định hiển thị
Không gửi được, cho người dùng chủ động gửi lại. Lỗi transport/timeout hiển thị
Chưa xác nhận, đọc lại cửa sổ lịch sử ở nền, không suy đoán ghép theo nội dung/
timestamp. Bubble chờ không được giữ như một tin thật trùng với dữ liệu đọc lại;
trạng thái chưa xác nhận ở notice và chặn cùng nội dung trong panel hiện tại.
Đóng màn hình khi đang gửi cũng giữ trạng thái chưa xác nhận, không treo sending.
Đây không phải idempotency server hay outbox durable cho plaintext: sau restart
không bảo đảm chống việc người dùng tự nhập lại một tin chưa rõ kết quả. Muốn
retry tự động/xuyên restart cần contract clientMessageId + unique constraint
riêng; mốc này không thêm schema hoặc tự sửa dispatcher của Thành.

Kiểm chứng:

- `.local/realtime-regression.log`: 44/44 PASS Java17/PG17 riêng: ChatOpening9,
  Delivery7, Group12, MessageSearch8, TwoUserApp2, U10Mutation6. Không tuyên bố
  đã chạy toàn bộ suite dự án. Hai test mới giữ response sau commit: bubble âm
  hiện ngay, B gửi lúc A chờ vẫn hiện; không có request history phát sinh trong
  đường bình thường. Timeout thật 10s: DB có một tin, không phát lại mutation.
- `.local/realtime-final-validation.log`: 7/7 PASS chốt focused latency/timeout,
  hai UserApp và controller sau các chỉnh metadata/receipt liên quan.
- `.local/realtime-release-tests.log`: chốt bản group receipt snapshot, thêm
  assertion tin nhóm có đủ hai receipt (online + offline), không chỉ người ACK.
- `.local/realtime-draft-validation.log`: 2/2 PASS chốt giữ bản nháp mới khi
  response cũ đến, khôi phục nội dung khi timeout nếu composer trống, vẫn chỉ có
  một DB message và không phát lại SEND. Không ghi đè bản nháp người dùng mới gõ.
- `.local/e2ee-v2/realtime-fast-20261216/acceptance.log`: PASS gate GUI E2EE bằng
  Java17/standalone JAR, ServerApp và PG17 riêng: gửi/nhận, DPAPI/TOFU, restart,
  offline, U10 local, ADD/REMOVE/conflict/LEAVE, người bị loại không giải mã tin
  mới. Driver Swing, chưa thao tác chuột tay; không ghi dữ liệu Supabase chung.

File mốc tối ưu: ChatPanel, ChatBUS, RemoteChatData, ChatDeliveryController;
PostgresChatOpeningTest, TwoUserAppChatTest; tài liệu CHAT_OPEN_FLOW. Giữ toàn bộ
diff local trước đó và AI log; không commit/push. Build cuối trong
`.local/realtime-release-package.log`; mở lại UserApp bằng config.properties cũ.

### DIRECT mở tạm khi chưa từng gửi tin (2026-12-16)

- `CONVERSATION_OPEN_DIRECT` giữ cặp DIRECT trong DB để tái sử dụng ID, trả thêm
  `temporary`. Client giữ metadata ngoài danh sách chính để mở header/soạn/gửi
  được dù `CONVERSATION_LIST` chưa có dòng này. Chuyển màn hình hoặc sang nhóm
  đóng khung tạm; bản nháp còn trong RAM của phiên. Chọn hội thoại khác cũng
  bỏ lựa chọn tạm. Không xóa dữ liệu DB, không đổi schema.
- Danh sách của cả hai bên chỉ nhận DIRECT sau khi có message đầu tiên. Điều
  kiện SQL dùng EXISTS message bất kỳ, không dùng preview/unread/lịch sử nhìn
  thấy: clear, xóa riêng, thu hồi không làm mất hội thoại cũ. GROUP chưa có tin
  vẫn hiện. Event sau gửi làm mới danh sách theo luồng hiện có.
- File cho thay đổi này: ChatReadRepository, ChatReadService, RemoteChatData,
  ChatBUS, ChatPanel; PostgresChatReadTest, PostgresChatOpeningTest; ba tài liệu
  PROTOCOL_V2, CHAT_DATA_CONTRACT, CHAT_OPEN_FLOW. Các diff trước đó được giữ nguyên.
- Kiểm chứng: `.local/temporary-direct-regression.log` PASS 49/49, gồm
  ChatRead/ChatOpening/Delivery/Group/MessageSearch/U10Mutation trên Java17 và PG17
  riêng. Test mới kiểm hai TLS client không thấy DIRECT rỗng, xuất hiện sau tin
  đầu, giữ GROUP rỗng và DIRECT đã clear/xóa/thu hồi; Swing JFrame kiểm khung tạm,
  hide/show, bản nháp và đưa vào danh sách sau gửi qua ChatBUS.
- `.local/temporary-direct-two-userapps.log` PASS 1/1 `TwoUserAppChatTest`:
  ServerApp và hai UserApp độc lập trên Java17, online/offline/read, lịch sử,
  lifecycle listener, nhóm và ngắt kết nối. Driver Swing, chưa thao tác chuột tay.
  Chỉ reset fixture trong DB `chatme_phase1_test`; không ghi Supabase chung.
- Lệnh kiểm thử: `mvnw.cmd -o -B -pl server -am test -Dtest=<các class trên>
  -Dsurefire.failIfNoSpecifiedTests=false -Dmaven.compiler.release=17
  -Djvm=<Java17>/bin/java.exe`, với biến `CHAT_TEST_DB_URL` trỏ DB riêng.
